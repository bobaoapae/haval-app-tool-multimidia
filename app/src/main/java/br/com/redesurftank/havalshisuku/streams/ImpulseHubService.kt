package br.com.redesurftank.havalshisuku.streams

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.RemoteCallbackList
import android.util.Log
import android.view.Surface
import br.com.redesurftank.havalshisuku.api.ImpulseApiCallers
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.managers.ViewerPresence
import br.com.redesurftank.havalshisuku.managers.ViewerPresencePolicy
import br.com.redesurftank.havalshisuku.utils.ShizukuUtils
import java.io.File
import java.util.regex.Pattern

/**
 * Impulse's hub for registered client apps: live streams (camera, AA map) drawn into the client's
 * own surfaces, and the root actions a client would otherwise need its own Shizuku for (reboot,
 * Bluetooth share, opening the surround view). With these here, Impulse is the only app on the head
 * unit that holds Shizuku.
 *
 * Identity, on every call that grants anything:
 *  - `caller` is a PendingIntent the client created. Its creator is filled in by the system, so
 *    [ImpulseApiCallers] can check the package without trusting the client (Android 9 has no
 *    `getSentFromPackage`).
 *  - its creator uid must be the binder's calling uid, so one app cannot replay another's token.
 *  - the viewer must also declare [ViewerPresencePolicy.API_STREAMS] and pass [ViewerPresence]'s
 *    signer check, the same gate the climate hand-off uses.
 *
 * A client's attachments and subscriptions are tied to its callback binder: when its process dies
 * they are dropped and an idle camera stops on its own.
 */
class ImpulseHubService : Service() {

    private class Attachment(
        val handle: Int,
        val uid: Int,
        val stream: String,
        val token: IBinder,
        val death: IBinder.DeathRecipient,
        /** What the client asked for, 1..30; 0 = uncapped. */
        val maxFps: Int,
    )

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    private val attachments = HashMap<Int, Attachment>()
    private var nextHandle = 1
    private val callbacks = RemoteCallbackList<IImpulseHubCallback>()

    // The sources live in ImpulseStreams (process-wide: the map tee also feeds D3).
    private val fanout get() = ImpulseStreams.fanout
    private val stateListener: (String, Int) -> Unit = { stream, state -> broadcast(stream, state) }

    override fun onCreate() {
        super.onCreate()
        ImpulseStreams.onOutputLost = { handle -> drop(handle, "output lost") }
        ImpulseStreams.addStateListener(stateListener)
        Log.w(TAG, "hub up: ${ImpulseStreams.snapshot()}")
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        val all = synchronized(lock) { attachments.keys.toList() }
        all.forEach { drop(it, "service destroyed") }
        ImpulseStreams.removeStateListener(stateListener)
        ImpulseStreams.onOutputLost = null
        callbacks.kill()
        super.onDestroy()
    }

    private val binder = object : IImpulseHub.Stub() {
        override fun getApiVersion(): Int = StreamProtocol.API_VERSION

        override fun subscribe(caller: PendingIntent?, callback: IImpulseHubCallback?): Bundle? {
            val pkg = authorize(caller, "subscribe") ?: return null
            if (callback != null) callbacks.register(callback, pkg)
            return Bundle().apply { ImpulseStreams.snapshot().forEach { (k, v) -> putInt(k, v) } }
        }

        override fun unsubscribe(callback: IImpulseHubCallback?) {
            if (callback != null) callbacks.unregister(callback)
        }

        override fun attach(
            caller: PendingIntent?,
            callback: IImpulseHubCallback?,
            streamId: String?,
            surface: Surface?,
            variant: String?,
            maxFps: Int,
        ): Int {
            val pkg = authorize(caller, "attach") ?: return StreamProtocol.ERR_NOT_ALLOWED
            if (callback == null || surface == null || !surface.isValid) return StreamProtocol.ERR_BAD_ARGUMENT
            val stream = streamId ?: return StreamProtocol.ERR_BAD_ARGUMENT
            val v = normalizeVariant(stream, variant) ?: return StreamProtocol.ERR_BAD_ARGUMENT
            val state = ImpulseStreams.snapshot()[stream] ?: return StreamProtocol.ERR_BAD_ARGUMENT
            if (state == StreamProtocol.STATE_UNAVAILABLE) return StreamProtocol.ERR_UNAVAILABLE

            val uid = Binder.getCallingUid()
            val token = callback.asBinder()
            val handle: Int
            synchronized(lock) { handle = nextHandle++ }
            val death = IBinder.DeathRecipient { main.post { drop(handle, "client died") } }
            try {
                token.linkToDeath(death, 0)
            } catch (e: Exception) {
                return StreamProtocol.ERR_BAD_ARGUMENT
            }
            val fps = maxFps.coerceIn(0, 30)
            synchronized(lock) { attachments[handle] = Attachment(handle, uid, stream, token, death, fps) }
            fanout.addOutput(handle, stream, surface, v, fps)
            Log.w(TAG, "attach #$handle $stream/$v for $pkg (fps cap $maxFps)")
            if (stream == StreamProtocol.STREAM_CAMERA) main.post { ImpulseStreams.useCamera(CAMERA_USER) }
            // A widget asking for the map is demand: AA is asked for the stream even if the
            // cluster theme is not showing it (AndroidAutoClusterController.streamWanted).
            if (stream == StreamProtocol.STREAM_MAP) ImpulseStreams.mapSubscriberAdded()
            return handle
        }

        override fun setVariant(handle: Int, variant: String?) {
            val a = owned(handle) ?: return
            val v = normalizeVariant(a.stream, variant) ?: return
            fanout.setVariant(handle, v)
        }

        override fun detach(handle: Int) {
            if (owned(handle) == null) return
            // Queue the GL removal NOW, on this binder thread, not from main: a client that
            // re-attaches the same Surface (a rate change) sends attach right after, and attach
            // queues its output straight onto the GL thread. Removed from main, the new output
            // reached GL first, found the Surface still connected to the old EGL surface, failed,
            // and the camera stopped (measured on the car 2026-11-27: 2 of 4 switches to 30 fps).
            fanout.removeOutput(handle)
            main.post { drop(handle, "detached") }
        }

        override fun reboot(caller: PendingIntent?): Int {
            authorize(caller, "reboot") ?: return StreamProtocol.ERR_NOT_ALLOWED
            if (!ShizukuUtils.isShizukuAvailable()) return StreamProtocol.ERR_FAILED
            Log.w(TAG, "reboot requested by a client")
            ShizukuUtils.runCommandOnBackground(arrayOf("/system/bin/reboot"), null)
            return 0
        }

        override fun shareFile(caller: PendingIntent?, component: String?, path: String?): Int {
            val pkg = authorize(caller, "shareFile") ?: return StreamProtocol.ERR_NOT_ALLOWED
            if (!isShareTarget(component, path)) return StreamProtocol.ERR_BAD_ARGUMENT
            if (!ShizukuUtils.isShizukuAvailable()) return StreamProtocol.ERR_FAILED
            // The viewer serves its zips through its own non-exported provider
            // (TripExportProvider, authority "<package>.tripexport"); the share app gets a read
            // grant for this one URI. The authority comes from the VERIFIED caller, never from it.
            val uri = "content://$pkg.tripexport/" + File(path!!).name
            val out = ShizukuUtils.runCommandAndGetOutput(arrayOf(
                "/system/bin/am", "start",
                "-f", "0x10000001", // NEW_TASK | GRANT_READ_URI_PERMISSION
                "--grant-read-uri-permission",
                "-a", "android.intent.action.SEND", "-t", "application/zip",
                "-n", component!!, "--eu", "android.intent.extra.STREAM", uri,
            )).orEmpty()
            // am prints its refusals ("Error: ...", "Security exception: ...") and may still exit 0.
            return if (out.contains("Error") || out.contains("xception")) StreamProtocol.ERR_FAILED else 0
        }

        override fun setSurroundView(caller: PendingIntent?, open: Boolean): Int {
            authorize(caller, "setSurroundView") ?: return StreamProtocol.ERR_NOT_ALLOWED
            return try {
                // The same write the voice adapter's IDvr.setAVM makes. Needs the car ON (measured
                // 2026-11-06: refused in accessory mode, preview_status stays 0).
                ServiceManager.getInstance().updateData("sys.avm.preview_control_action", if (open) "1" else "0")
                0
            } catch (t: Throwable) {
                Log.w(TAG, "surround view request failed", t)
                StreamProtocol.ERR_FAILED
            }
        }
    }

    /** @return the verified caller package, or null. Runs on the binder thread of the call. */
    private fun authorize(caller: PendingIntent?, what: String): String? {
        val pkg = caller?.creatorPackage
        if (pkg == null || !ImpulseApiCallers.isAllowedPackage(pkg)) {
            Log.w(TAG, "$what refused: '$pkg' is not a registered client")
            return null
        }
        if (caller.creatorUid != Binder.getCallingUid()) {
            Log.w(TAG, "$what refused: token of $pkg presented by uid ${Binder.getCallingUid()}")
            return null
        }
        if (pkg == ViewerPresence.VIEWER_PACKAGE && !ViewerPresence.supports(ViewerPresencePolicy.API_STREAMS)) {
            Log.w(TAG, "$what refused: ${ViewerPresence.status()}")
            return null
        }
        return pkg
    }

    /** The attachment, if the calling uid owns it. */
    private fun owned(handle: Int): Attachment? {
        val a = synchronized(lock) { attachments[handle] } ?: return null
        return a.takeIf { it.uid == Binder.getCallingUid() }
    }

    /** Main thread. Idempotent. */
    private fun drop(handle: Int, why: String) {
        val a = synchronized(lock) { attachments.remove(handle) } ?: return
        runCatching { a.token.unlinkToDeath(a.death, 0) }
        fanout.removeOutput(handle)
        Log.w(TAG, "detach #$handle ${a.stream} ($why)")
        val cameraLeft = synchronized(lock) { attachments.values.any { it.stream == StreamProtocol.STREAM_CAMERA } }
        // The last hub viewer left: stop, unless the cluster is still watching.
        if (a.stream == StreamProtocol.STREAM_CAMERA && !cameraLeft) ImpulseStreams.releaseCamera(CAMERA_USER)
        if (a.stream == StreamProtocol.STREAM_MAP) ImpulseStreams.mapSubscriberRemoved()
    }

    /** Main thread (ImpulseStreams posts its listeners there). */
    private fun broadcast(stream: String, state: Int) {
        val n = callbacks.beginBroadcast()
        try {
            for (i in 0 until n) runCatching { callbacks.getBroadcastItem(i).onStreamState(stream, state) }
        } finally {
            callbacks.finishBroadcast()
        }
    }

    private fun normalizeVariant(stream: String, variant: String?): String? = when (stream) {
        StreamProtocol.STREAM_CAMERA -> when (variant) {
            null, "", StreamProtocol.VARIANT_CAMERA -> StreamProtocol.VARIANT_CAMERA
            StreamProtocol.VARIANT_BIRDSEYE, StreamProtocol.VARIANT_FULL -> variant
            else -> null
        }
        StreamProtocol.STREAM_MAP -> StreamProtocol.VARIANT_FULL
        else -> null
    }

    /**
     * Only the viewer's trip export may be shared: a share activity, and a zip under the export
     * directory. Same rules the viewer's own Shizuku service enforced before this moved here.
     */
    private fun isShareTarget(component: String?, path: String?): Boolean {
        if (component == null || path == null || !SHARE_COMPONENT.matcher(component).matches()) return false
        // Patterns only, no isFile: Impulse may not hold storage permission, and the exact
        // directory + name already rule out anything else. A missing file just fails in the share app.
        val zip = File(path)
        val parent = zip.parent ?: return false
        return EXPORT_DIR.matcher(parent).matches() && EXPORT_ZIP.matcher(zip.name).matches()
    }

    companion object {
        // WARN: this head unit drops Log.i/Log.d (persist.log.tag=WARN).
        private const val TAG = "ImpulseHub"
        private const val CAMERA_USER = "hub"
        private val SHARE_COMPONENT = Pattern.compile("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")
        private val EXPORT_DIR = Pattern.compile("/(storage/emulated/0|sdcard)/HavalH6Viewer/exports")
        private val EXPORT_ZIP = Pattern.compile("viagens-\\d{8}-\\d{6}\\.zip")
    }
}
