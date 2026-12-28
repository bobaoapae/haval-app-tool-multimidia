package br.com.redesurftank.havalshisuku.services

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.IInterface
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import kotlin.concurrent.thread

/**
 * Calls from the car's own hands-free service, the one the car's phone app listens to. It covers
 * every call that reaches the car over Bluetooth HFP, also with Android Auto connected. CarPlay
 * calls do not use HFP and never show up here.
 *
 * The service pushes; nothing here polls. It is bound only while someone holds it ([acquire]).
 * Caller data stays in memory: never log a name, number or address.
 *
 * Codes and parcel layout: IBluetoothPhoneManager / IBluetoothPhoneCallback in the car's
 * TsBluetoothService.apk, see docs/architecture/car-phone-calls.md.
 */
internal object CarPhoneCallMonitor {
    private const val TAG = "CarPhoneCall"
    private const val PACKAGE = "com.ts.car.bluetooth.service"
    private const val SERVICE = "com.ts.car.bluetooth.service.phone.BluetoothPhoneService"
    private const val ACTION = "ts.car.bluetooth.sdk.phone.IBluetoothPhoneManager"
    private const val MANAGER_DESCRIPTOR = "ts.car.bluetooth.sdk.phone.IBluetoothPhoneManager"
    private const val CALLBACK_DESCRIPTOR = "ts.car.bluetooth.sdk.phone.IBluetoothPhoneCallback"
    private const val REGISTER_CALLBACK = 1
    private const val UNREGISTER_CALLBACK = 2
    private const val TERMINATE_CALL = 5
    private const val ON_CONNECTION_STATE_CHANGED = 1
    private const val ON_CURRENT_CALLS = 9
    private const val LAST_CALLBACK = 10
    private const val STATE_DISCONNECTED = 0

    /** Null while the car's service is not connected. */
    @Volatile var currentCall: PhoneCallSnapshot? = null
        private set

    private val handler = Handler(Looper.getMainLooper())
    private val holders = mutableSetOf<Any>()
    private val callback = CallbackBinder()
    private val tracker = CarCallTracker(::terminate)
    private var context: Context? = null
    private var binder: IBinder? = null
    private var bound = false
    private var lastEvent: Any? = null

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (!bound || service == null) return
            binder = service
            val registered = transactCallback(service, REGISTER_CALLBACK)
            ClusterPersistentEventLogger.log("car_call_service", mapOf("registered" to registered))
            if (registered) publish(tracker.clear())
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            // Android reconnects this binding when the service comes back.
            binder = null
            reset()
        }

        override fun onBindingDied(name: ComponentName?) {
            unbind()
            bind()
        }

        override fun onNullBinding(name: ComponentName?) = unbind()
    }

    /** Main thread. Safe to repeat; a holder counts once. */
    fun acquire(holder: Any, context: Context) {
        holders.add(holder)
        this.context = context.applicationContext
        bind()
    }

    /** Main thread. */
    fun release(holder: Any) {
        if (holders.remove(holder) && holders.isEmpty()) unbind()
    }

    private fun bind() {
        val ctx = context ?: return
        if (bound || holders.isEmpty()) return
        val intent = Intent(ACTION).setClassName(PACKAGE, SERVICE)
        bound = runCatching { ctx.bindService(intent, connection, Context.BIND_AUTO_CREATE) }
                .getOrDefault(false)
        if (!bound) {
            runCatching { ctx.unbindService(connection) }
            Log.w(TAG, "Car phone service refused the binding")
        }
    }

    private fun unbind() {
        if (!bound) return
        bound = false
        binder?.let { transactCallback(it, UNREGISTER_CALLBACK) }
        binder = null
        runCatching { context?.unbindService(connection) }
        reset()
    }

    private fun reset() {
        tracker.clear()
        currentCall = null
        lastEvent = null
    }

    private fun publish(snapshot: PhoneCallSnapshot) {
        currentCall = snapshot
        val call = tracker.selected
        val event = mapOf(
                "state" to snapshot.state,
                "hfp_state" to call?.state,
                "outgoing" to call?.outgoing,
                "app_call" to call?.appCall,
                "has_name" to snapshot.name.isNotEmpty(),
                "has_number" to snapshot.number.isNotEmpty()
        )
        if (event == lastEvent) return
        lastEvent = event
        ClusterPersistentEventLogger.log("car_call", event)
    }

    private fun transactCallback(service: IBinder, code: Int): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(MANAGER_DESCRIPTOR)
            data.writeStrongBinder(callback)
            service.transact(code, data, reply, 0).also { reply.readException() }
        } catch (e: Exception) {
            Log.w(TAG, "Car phone callback transaction $code failed: ${e.javaClass.simpleName}")
            false
        } finally {
            reply.recycle()
            data.recycle()
        }
    }

    /** terminateCall(out CallResult, address, index): an out argument is not on the wire. */
    private fun terminate(address: String, index: Int) {
        val service = binder ?: return
        thread(name = "CarCallHangup") {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            val accepted = try {
                data.writeInterfaceToken(MANAGER_DESCRIPTOR)
                data.writeString(address)
                data.writeInt(index)
                service.transact(TERMINATE_CALL, data, reply, 0)
                reply.readException()
                reply.readInt() != 0
            } catch (e: Exception) {
                Log.w(TAG, "Hang-up failed: ${e.javaClass.simpleName}")
                false
            } finally {
                reply.recycle()
                data.recycle()
            }
            ClusterPersistentEventLogger.log("car_call_hangup", mapOf("accepted" to accepted))
        }
    }

    private class CallbackBinder : Binder() {
        init {
            attachInterface(object : IInterface {
                override fun asBinder(): IBinder = this@CallbackBinder
            }, CALLBACK_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code !in 1..LAST_CALLBACK) return super.onTransact(code, data, reply, flags)
            data.enforceInterface(CALLBACK_DESCRIPTOR)
            when (code) {
                ON_CURRENT_CALLS -> {
                    val address = data.readString().orEmpty()
                    val calls = runCatching { readCalls(data) }.getOrElse {
                        Log.w(TAG, "Unreadable call list: ${it.javaClass.simpleName}")
                        return true
                    }
                    post { tracker.update(address, calls, SystemClock.elapsedRealtime()) }
                }
                ON_CONNECTION_STATE_CHANGED -> {
                    val address = data.readString().orEmpty()
                    if (data.readInt() == STATE_DISCONNECTED) {
                        post { tracker.update(address, emptyList(), SystemClock.elapsedRealtime()) }
                    }
                }
            }
            return true
        }

        private fun post(update: () -> PhoneCallSnapshot) {
            handler.post { if (binder != null) publish(update()) }
        }

        /** A typed list: size, then a non-null flag before each item. Size -1 is a null list. */
        private fun readCalls(parcel: Parcel): List<CarCallItem> {
            val reader = object : CarCallItem.Reader {
                override fun readInt() = parcel.readInt()
                override fun readLong() = parcel.readLong()
                override fun readString() = parcel.readString()
            }
            val items = mutableListOf<CarCallItem>()
            repeat(parcel.readInt().coerceIn(0, 16)) {
                if (parcel.readInt() != 0) items += CarCallItem.read(reader)
            }
            return items
        }
    }
}
