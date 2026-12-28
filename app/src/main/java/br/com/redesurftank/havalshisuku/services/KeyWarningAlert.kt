package br.com.redesurftank.havalshisuku.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.SharedPreferences
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import br.com.redesurftank.havalshisuku.diagnostics.KeyWarningPolicy.Phase
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys
import br.com.redesurftank.havalshisuku.radar.RadarSoundPlayer

/** Keeps the display-0 window, notification and audio acknowledgement on the main looper. */
internal object KeyWarningAlert {
    private const val TITLE = "Chave não detectada"
    private const val MESSAGE = "Confirme se a chave está com você antes de desligar o carro."
    private const val CHANNEL = "key_warning_alert"
    private const val NOTIFICATION_ID = 0x4b4559
    private const val REPEAT_MS = 5_000L
    private const val PREVIEW_MS = 15_000L
    internal const val EXTRA_EPISODE = "key_warning_episode"

    private enum class Route { OVERLAY, PREVIEW_DIALOG, NOTIFICATION, UNAVAILABLE }
    private data class Prompt(val id: Long, val context: Context, val preview: Boolean, val route: Route)
    private data class Overlay(val window: WindowManager, val view: View)

    private val main = Handler(Looper.getMainLooper())
    private var active: Prompt? = null
    private var overlay: Overlay? = null
    private var previewDialog: android.app.AlertDialog? = null
    private val repeat = object : Runnable {
        override fun run() {
            val prompt = active ?: return
            if (!canAcknowledge(prompt)) {
                dismiss(prompt.context, "ack_unavailable")
                return
            }
            if (prompt.preview || ServiceManager.getInstance().peekKeyWarningReady() == true) {
                RadarSoundPlayer.playKeyWarning(prompt.context)
            }
            main.postDelayed(this, REPEAT_MS)
        }
    }
    private val endPreview = Runnable {
        active?.takeIf { it.preview }?.let { dismiss(it.context, "preview_timeout") }
    }

    fun isEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(SharedPreferencesKeys.KEY_WARNING_ENABLED.key, false)

    fun publish(context: Context, phase: Phase, ready: Boolean?, speed: Double?, source: String,
                endReason: String, isCurrent: () -> Boolean) {
        main.post {
            if (!isCurrent()) return@post
            if (phase != Phase.IDLE && !isEnabled(context.createDeviceProtectedStorageContext()
                    .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE))) return@post
            if (phase != Phase.IDLE && ServiceManager.getInstance().peekKeyWarningReady() != true) return@post
            when (phase) {
                Phase.IDLE -> if (active?.preview != true) dismiss(context, endReason)
                Phase.URGENT -> showUrgent(context)
            }
        }
    }

    fun stop(context: Context) {
        main.post { dismiss(context, "service_stopped") }
    }

    /** Simulates the moving-car warning from Settings on the main looper. */
    fun preview(context: Context): String? {
        if (active?.preview == false) return "Há um alerta real aguardando confirmação."
        return when (showUrgent(context.applicationContext, previewContext = context)) {
            Route.OVERLAY, Route.PREVIEW_DIALOG -> null
            Route.NOTIFICATION -> "Sobreposição indisponível. Toque em OK na notificação."
            Route.UNAVAILABLE -> "Som acionado uma vez. Popup e notificação indisponíveis."
        }
    }

    fun stopPreview() {
        active?.takeIf { it.preview }?.let { dismiss(it.context, "preview_cancelled") }
    }

    fun acknowledge(episode: Long) {
        val prompt = active ?: return
        if (prompt.id == episode) dismiss(prompt.context, "ok")
    }

    private fun showUrgent(context: Context, previewContext: Context? = null): Route {
        if (active != null) dismiss(context, "replaced")
        val preview = previewContext != null
        val id = SystemClock.elapsedRealtimeNanos()
        val title = if (preview) "Teste · $TITLE" else TITLE
        val route = when {
            runCatching { Settings.canDrawOverlays(context) && showOverlay(context, id, title) }
                .getOrDefault(false) -> Route.OVERLAY
            previewContext != null && runCatching {
                previewDialog = android.app.AlertDialog.Builder(previewContext)
                    .setTitle(title)
                    .setMessage(MESSAGE)
                    .setPositiveButton("OK") { _, _ -> acknowledge(id) }
                    .setOnDismissListener { acknowledge(id) }
                    .show()
                true
            }.getOrDefault(false) -> Route.PREVIEW_DIALOG
            runCatching { showNotification(context, id, title) }.getOrDefault(false) -> Route.NOTIFICATION
            else -> Route.UNAVAILABLE
        }
        RadarSoundPlayer.playKeyWarning(context)
        if (route != Route.UNAVAILABLE) {
            active = Prompt(id, context, preview, route)
            main.postDelayed(repeat, REPEAT_MS)
            if (preview) main.postDelayed(endPreview, PREVIEW_MS)
        }
        return route
    }

    private fun dismiss(context: Context, reason: String) {
        val ended = active
        active = null
        main.removeCallbacks(repeat)
        main.removeCallbacks(endPreview)
        RadarSoundPlayer.stopKeyWarning(context)
        overlay?.let { runCatching { it.window.removeViewImmediate(it.view) } }
        overlay = null
        val dialog = previewDialog
        previewDialog = null
        dialog?.dismiss()
        if (ended?.route == Route.NOTIFICATION) {
            runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
        }
    }

    private fun canAcknowledge(prompt: Prompt): Boolean = runCatching {
        when (prompt.route) {
            Route.OVERLAY -> Settings.canDrawOverlays(prompt.context) && overlay?.view?.isAttachedToWindow == true
            Route.PREVIEW_DIALOG -> previewDialog?.isShowing == true
            Route.NOTIFICATION -> prompt.context.getSystemService(NotificationManager::class.java)?.let {
                val channel = it.getNotificationChannel(CHANNEL)
                it.areNotificationsEnabled() && channel != null &&
                    channel.importance != NotificationManager.IMPORTANCE_NONE
            } == true
            Route.UNAVAILABLE -> false
        }
    }.getOrDefault(false)

    private fun showOverlay(context: Context, id: Long, title: String): Boolean {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return false
        val displayContext = context.createDisplayContext(display)
        val windows = displayContext.getSystemService(WindowManager::class.java) ?: return false
        val metrics = displayContext.resources.displayMetrics
        fun dp(value: Int) = (value * metrics.density).toInt()
        val width = minOf(dp(440), metrics.widthPixels - dp(32))
        if (width <= 0) return false

        val panel = LinearLayout(displayContext).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(18), dp(24), dp(12))
            background = GradientDrawable().apply {
                setColor(Color.rgb(33, 29, 24))
                setStroke(dp(2), Color.rgb(255, 183, 85))
                cornerRadius = dp(14).toFloat()
            }
            addView(TextView(displayContext).apply {
                text = title
                textSize = 22f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(TextView(displayContext).apply {
                text = MESSAGE
                textSize = 17f
                setTextColor(Color.rgb(240, 233, 224))
                setPadding(0, dp(8), 0, dp(6))
            })
            addView(Button(displayContext).apply {
                text = "OK"
                setOnClickListener { acknowledge(id) }
            }, LinearLayout.LayoutParams(dp(104), dp(52)).apply { gravity = Gravity.END })
        }
        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(28)
        }
        windows.addView(panel, params)
        overlay = Overlay(windows, panel)
        return true
    }

    private fun showNotification(context: Context, id: Long, title: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(NotificationChannel(CHANNEL, TITLE, NotificationManager.IMPORTANCE_HIGH)
            .apply { setSound(null, null) })
        if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val ack = PendingIntent.getBroadcast(context, NOTIFICATION_ID,
            Intent(context, KeyWarningAcknowledgementReceiver::class.java).putExtra(EXTRA_EPISODE, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_CANCEL_CURRENT)
        manager.notify(NOTIFICATION_ID, Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(MESSAGE)
            .setStyle(Notification.BigTextStyle().bigText(MESSAGE))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                "OK", ack).build())
            .build())
        return true
    }

}

class KeyWarningAcknowledgementReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        KeyWarningAlert.acknowledge(intent.getLongExtra(KeyWarningAlert.EXTRA_EPISODE, -1L))
    }
}
