package br.com.redesurftank.havalshisuku.services

import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.util.Log
import br.com.redesurftank.havalshisuku.api.ImpulseApiCallers
import br.com.redesurftank.havalshisuku.managers.HvacPanelSuppressor
import br.com.redesurftank.havalshisuku.managers.HvacSuppressionPolicy
import br.com.redesurftank.havalshisuku.managers.ViewerPresence
import br.com.redesurftank.havalshisuku.managers.ViewerPresencePolicy

/**
 * The seam the H6 3D viewer binds to in order to own the A/C popup.
 *
 * While the viewer holds the lease, [HvacPanelSuppressor] keeps the OEM climate app disabled, so
 * the car's own popup never appears; the viewer shows its own on
 * `car.hvac.panel_display_notify`, which still fires (measured on the car 2026-09-22).
 *
 * The one thing this service exists to get right is **giving the OEM popup back**. `onUnbind` is
 * not enough on its own — a killed viewer never unbinds cleanly — so the client hands over a token
 * and we link to its death. That is an OS callback, not a poll: nothing here runs on a timer.
 *
 * Identity is checked the way the rest of the Impulse API checks it ([ImpulseApiCallers]): the
 * client sends a PendingIntent it created, and `creatorPackage` cannot be forged. `onBind` itself
 * cannot do this — it is called by the system, so the calling uid there is the system's, not the
 * client's — which is why the lease is taken by a MESSAGE and not by binding.
 */
class ViewerClimateBridgeService : Service() {

    companion object {
        private const val TAG = "VIEWER_CLIMATE_BRIDGE"

        /** Lease tag used with [HvacPanelSuppressor]. */
        private const val HOLDER = "viewer"

        /** Client -> Impulse: take the lease. `EXTRA_CALLER` + [KEY_TOKEN] required. */
        const val MSG_TAKE_CLIMATE_CONTROL = 1

        /** Client -> Impulse: drop it. Normal shutdown; death of [KEY_TOKEN] does the same. */
        const val MSG_RELEASE_CLIMATE_CONTROL = 2

        /**
         * Client -> Impulse: let the car's own A/C app run for a minute, even under the user's "hide
         * the A/C screen" option (the viewer's OEM button). `EXTRA_CALLER` required; no token, no
         * lease change - the client releases its own lease separately.
         */
        const val MSG_OPEN_OEM_CLIMATE = 5

        /** Binder the client owns. Impulse links to its death and releases the lease when it dies. */
        const val KEY_TOKEN = "token"

        /**
         * Impulse -> client: whether the OEM A/C app is actually being held disabled right now
         * (`arg1` 1/0). Sent in reply to a request and whenever the state changes afterwards. A
         * viewer that assumed its
         * request was granted would show its popup on top of the car's own.
         */
        const val MSG_CLIMATE_CONTROL_STATE = 3

        /** Impulse -> client: a fan button was tapped; open (or close) the client's A/C panel. */
        const val MSG_SHOW_PANEL = 4

        /** Client's take request: true when it answers [MSG_SHOW_PANEL]. */
        const val KEY_SHOW_PANEL = "showPanel"

        /** The lease holder, while it can open a panel on request. Main thread writes. */
        @Volatile
        private var panelTarget: Messenger? = null

        /**
         * Asks the lease holder for its A/C panel. False when nobody holds the lease or the
         * holder predates [MSG_SHOW_PANEL]: the caller then keeps its own menu.
         */
        fun hasPanel(): Boolean = panelTarget != null

        fun requestPanel(): Boolean {
            val target = panelTarget ?: return false
            return runCatching { target.send(Message.obtain(null, MSG_SHOW_PANEL)) }
                .onFailure { Log.w(TAG, "Could not ask the viewer for its A/C panel", it) }
                .isSuccess
        }
    }

    private var clientToken: IBinder? = null
    private var client: Messenger? = null
    private var unsubscribe: (() -> Unit)? = null

    private val deathRecipient = IBinder.DeathRecipient {
        Log.w(TAG, "Viewer died while holding the climate lease; restoring the OEM A/C app")
        releaseLease("client_death")
    }

    private val messenger = Messenger(
        Handler(Looper.getMainLooper()) { message -> handle(message) }
    )

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onUnbind(intent: Intent?): Boolean {
        // Ordinary teardown. A crash does not come through here, hence the death recipient.
        releaseLease("unbind")
        return false
    }

    override fun onDestroy() {
        releaseLease("service_destroyed")
        super.onDestroy()
    }

    private fun handle(message: Message): Boolean {
        when (message.what) {
            MSG_TAKE_CLIMATE_CONTROL -> takeLease(message)
            MSG_RELEASE_CLIMATE_CONTROL -> releaseLease("client_request")
            MSG_OPEN_OEM_CLIMATE -> openOemWindow(message)
            else -> return false
        }
        return true
    }

    private fun reportState(active: Boolean) {
        val target = client ?: return
        runCatching {
            target.send(Message.obtain(null, MSG_CLIMATE_CONTROL_STATE, if (active) 1 else 0, 0))
        }.onFailure {
            // The viewer went away without unbinding; the death recipient handles the lease.
            Log.w(TAG, "Could not report climate state to the viewer", it)
        }
    }

    private fun takeLease(message: Message) {
        val data: Bundle? = message.data
        client = message.replyTo
        val caller = data?.getParcelable<PendingIntent>(ImpulseApiCallers.EXTRA_CALLER)
        val pkg = caller?.creatorPackage
        if (pkg == null || pkg != ViewerPresence.VIEWER_PACKAGE) {
            Log.w(TAG, "Climate lease refused: caller is '$pkg'")
            // Every refusal is answered, so the viewer knows the OEM popup is still the car's job.
            reportState(false)
            return
        }
        // Declared-API + signer gate, so a viewer that predates the hand-off - or one
        // signed by a key we do not accept - cannot take the OEM A/C app away.
        if (!ViewerPresence.supports(
                br.com.redesurftank.havalshisuku.managers.ViewerPresencePolicy.API_CLIMATE_HANDOFF
            )
        ) {
            Log.w(TAG, "Climate lease refused: ${ViewerPresence.status()}")
            reportState(false)
            return
        }
        // No separate user toggle since 2026-11-27 (owner): a viewer that declares the hand-off
        // and asks for the lease is the opt-in. Impulse Home configures it through this API.

        val token = data.getBinder(KEY_TOKEN)
        if (token == null) {
            // Without a token a dead viewer would leave the OEM app disabled until the next
            // reconcile. Refusing is better than taking a lease we cannot reliably drop.
            Log.w(TAG, "Climate lease refused: no death token supplied")
            reportState(false)
            return
        }

        releaseLease("release_before_retake")
        clientToken = token
        runCatching { token.linkToDeath(deathRecipient, 0) }
            .onFailure {
                // The client died between sending and here.
                Log.w(TAG, "Viewer token was already dead; not taking the lease", it)
                clientToken = null
                return
            }

        if (data.getBoolean(KEY_SHOW_PANEL, false)) panelTarget = client

        Log.w(TAG, "Climate lease granted to $pkg")
        // Follow the real suppression state from here on, so the viewer learns of any change.
        unsubscribe?.invoke()
        unsubscribe = HvacPanelSuppressor.addListener { active -> reportState(active) }
        HvacPanelSuppressor.acquire(HOLDER)
    }

    private fun openOemWindow(message: Message) {
        val caller = message.data?.getParcelable<PendingIntent>(ImpulseApiCallers.EXTRA_CALLER)
        val pkg = caller?.creatorPackage
        if (pkg == null || pkg != ViewerPresence.VIEWER_PACKAGE) {
            Log.w(TAG, "OEM window refused: caller is '$pkg'")
            return
        }
        if (!ViewerPresence.supports(ViewerPresencePolicy.API_CLIMATE_HANDOFF)) {
            Log.w(TAG, "OEM window refused: ${ViewerPresence.status()}")
            return
        }
        HvacPanelSuppressor.openOemWindow(HvacSuppressionPolicy.OEM_WINDOW_MS)
    }

    private fun releaseLease(reason: String) {
        val token = clientToken
        if (token != null) {
            runCatching { token.unlinkToDeath(deathRecipient, 0) }
            clientToken = null
        }
        unsubscribe?.invoke()
        unsubscribe = null
        panelTarget = null
        HvacPanelSuppressor.release(HOLDER)
        Log.w(TAG, "Climate lease released ($reason)")
        // A viewer that asked to release is still alive and wants to know it may stop assuming it
        // owns the popup; one that died cannot be told, which costs nothing.
        reportState(false)
        if (reason != "release_before_retake") client = null
    }
}
