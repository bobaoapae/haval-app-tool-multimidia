package br.com.redesurftank.havalshisuku.services

import android.app.Notification
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import br.com.redesurftank.havalshisuku.models.BottomBarState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class BottomBarNotificationListenerService : NotificationListenerService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val workerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // The same listener receives MMI call notifications when notification access
    // is enabled. Keep only live calls in memory and restore them on reconnect.
    private val calls = linkedMapOf<String, PhoneCallSnapshot>()

    private fun updateCall(sbn: StatusBarNotification) {
        val n = sbn.notification
        val removed = calls.remove(sbn.key)
        if (n.category == Notification.CATEGORY_CALL && (n.flags and Notification.FLAG_GROUP_SUMMARY) == 0 &&
            (sbn.isOngoing || n.fullScreenIntent != null || n.extras.getInt("android.callType") in 1..3)) {
            val start = n.`when`.takeIf {
                n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) && it > 0 &&
                    it <= System.currentTimeMillis()
            }?.let { SystemClock.elapsedRealtime() - (System.currentTimeMillis() - it) }
            val person = n.extras.get("android.callPerson") as? android.app.Person
            val title = (person?.name ?: n.extras.getCharSequence(Notification.EXTRA_TITLE))
                ?.toString()?.trim()?.take(100).orEmpty()
            val number = person?.uri?.takeIf { it.startsWith("tel:") }?.removePrefix("tel:")
                ?: title.takeIf { it.matches(Regex("[+0-9 ()-]{3,32}")) }.orEmpty()
            val incoming = when (n.extras.getInt("android.callType")) {
                1 -> true
                2 -> false
                else -> start == null && n.fullScreenIntent != null
            }
            // Only accept an unambiguous end-call action from the posting dialer.
            val hangup = if (!incoming && (n.extras.getInt("android.callType") == 2 || start != null)) {
                n.actions?.singleOrNull {
                    it.actionIntent?.creatorPackage == sbn.packageName &&
                        it.title?.toString()?.trim()?.lowercase() in setOf(
                            "desligar", "encerrar chamada", "finalizar chamada", "encerrar ligação",
                            "end call", "hang up", "hangup"
                        )
                }?.actionIntent
            } else null
            val call = PhoneCallSnapshot(
                if (incoming) PhoneCallSnapshot.RINGING else PhoneCallSnapshot.ACTIVE,
                title.takeUnless { it == number }.orEmpty(), number.take(32), start,
                hangup?.let { action -> { action.send() } })
            calls[sbn.key] = call
            // Only embedded images. Never dereference notification URIs or read contacts.
            val icon = listOfNotNull(person?.icon, n.getLargeIcon()).firstOrNull {
                it.type == android.graphics.drawable.Icon.TYPE_BITMAP ||
                    it.type == android.graphics.drawable.Icon.TYPE_ADAPTIVE_BITMAP
            }
            if (icon != null) workerScope.launch {
                val thumbnail = runCatching {
                    val drawable = icon.loadDrawable(this@BottomBarNotificationListenerService)
                        ?: return@launch
                    val image = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                    val w = drawable.intrinsicWidth.coerceAtLeast(1)
                    val h = drawable.intrinsicHeight.coerceAtLeast(1)
                    val scale = 48f / minOf(w, h)
                    val dx = (w * scale).roundToInt()
                    val dy = (h * scale).roundToInt()
                    drawable.setBounds(48 - dx, 48 - dy, 48 + dx, 48 + dy)
                    drawable.draw(Canvas(image))
                    val bytes = java.io.ByteArrayOutputStream()
                    if (!image.compress(Bitmap.CompressFormat.JPEG, 80, bytes) || bytes.size() > 16384) return@launch
                    android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
                }.getOrNull() ?: return@launch
                // An update, hangup or disconnect may have happened while decoding.
                mainHandler.post {
                    if (calls[sbn.key] === call) call.photo = thumbnail
                }
            }
        } else if (removed == null) return
        publishCalls()
    }

    private fun publishCalls() {
        currentCall = calls.values.lastOrNull { it.state == PhoneCallSnapshot.RINGING } ?: calls.values.lastOrNull()
            ?: PhoneCallSnapshot.idle
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        calls.clear()
        currentCall = PhoneCallSnapshot.idle
        activeNotifications?.forEach { if (it.notification.category == Notification.CATEGORY_CALL) updateCall(it) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && calls.remove(sbn.key) != null) publishCalls()
    }

    override fun onListenerDisconnected() {
        calls.clear()
        currentCall = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val sourcePackage = sbn.packageName
        if (sourcePackage == packageName) return
        if (notification.category == Notification.CATEGORY_CALL || calls.containsKey(sbn.key)) updateCall(sbn)
        if (!isMediaNotification(notification)) return
        if (shouldPreserveProjectionMedia(sourcePackage)) return

        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
        val summary = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()

        workerScope.launch {
            val artwork = resolveNotificationArtwork(notification)
            // The session behind the notification knows if it plays and where; the notification does not.
            val session = runCatching {
                extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
                        ?.let { MediaController(this@BottomBarNotificationListenerService, it) }
            }.getOrNull()
            val playback = session?.playbackState
            val isPlaying = playback == null || playback.state == PlaybackState.STATE_PLAYING
            val durationMs = session?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    ?.coerceAtLeast(0L) ?: 0L
            val elapsedMs = playback?.position?.coerceAtLeast(0L) ?: 0L
            if (title.isNullOrBlank() && text.isNullOrBlank() && artwork == null) return@launch

            mainHandler.post {
                if (keepsCurrentMedia(BottomBarState.mediaPackageName, BottomBarState.mediaIsPlaying,
                                sourcePackage, isPlaying)) return@post
                val trackChanged =
                        BottomBarState.mediaPackageName != sourcePackage ||
                                BottomBarState.mediaTitle != title?.takeIf { it.isNotBlank() } ||
                                BottomBarState.mediaArtist != text?.takeIf { it.isNotBlank() }

                BottomBarState.mediaTitle = title?.takeIf { it.isNotBlank() }
                BottomBarState.mediaArtist = text?.takeIf { it.isNotBlank() }
                BottomBarState.mediaAlbum =
                        subText?.takeIf { it.isNotBlank() } ?: summary?.takeIf { it.isNotBlank() }
                if (artwork != null || trackChanged) {
                    BottomBarState.mediaArtwork = artwork
                }
                BottomBarState.mediaPackageName = sourcePackage
                BottomBarState.mediaIsPlaying = isPlaying
                BottomBarState.mediaDurationMs = durationMs
                BottomBarState.mediaElapsedMs = elapsedMs
                BottomBarState.mediaProgressUpdatedAtMs =
                        playback?.lastPositionUpdateTime?.takeIf { it > 0L && (durationMs > 0L || elapsedMs > 0L) } ?: 0L
                BottomBarState.mediaCanSeek = durationMs > 0L &&
                        ((playback?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO) != 0L
            }
        }
    }

    override fun onDestroy() {
        calls.clear()
        currentCall = null
        workerScope.cancel()
        super.onDestroy()
    }

    private fun isMediaNotification(notification: Notification): Boolean {
        return notification.category == Notification.CATEGORY_TRANSPORT ||
                notification.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
    }

    private fun resolveNotificationArtwork(notification: Notification): Bitmap? {
        val extras = notification.extras
        val picture = extras.get(Notification.EXTRA_PICTURE)
        if (picture is Bitmap) return normalizeArtwork(picture)

        val largeIcon = extras.get(Notification.EXTRA_LARGE_ICON)
        val largeIconBitmap =
                when (largeIcon) {
                    is Bitmap -> largeIcon
                    is android.graphics.drawable.Icon -> iconToBitmap(largeIcon)
                    else -> iconToBitmap(notification.getLargeIcon())
                }
        if (largeIconBitmap != null) return normalizeArtwork(largeIconBitmap)

        val bigLargeIcon = extras.get(Notification.EXTRA_LARGE_ICON_BIG)
        return when (bigLargeIcon) {
            is Bitmap -> normalizeArtwork(bigLargeIcon)
            is android.graphics.drawable.Icon -> iconToBitmap(bigLargeIcon)
            else -> null
        }
    }

    private fun iconToBitmap(icon: android.graphics.drawable.Icon?): Bitmap? {
        val drawable = icon?.loadDrawable(this) ?: return null
        return drawableToBitmap(drawable)
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable) {
            drawable.bitmap?.let { return normalizeArtwork(it) }
        }

        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return normalizeArtwork(bitmap)
    }

    private fun normalizeArtwork(bitmap: Bitmap): Bitmap {
        val maxDimension = 720
        if (bitmap.width <= 0 || bitmap.height <= 0) return bitmap
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val scale = maxDimension.toFloat() / largest.toFloat()
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private fun shouldPreserveProjectionMedia(candidatePackageName: String): Boolean {
        val currentPackageName = BottomBarState.mediaPackageName ?: return false
        if (!isProjectionMediaPackage(currentPackageName)) return false
        if (isProjectionMediaPackage(candidatePackageName)) return false
        return candidatePackageName in PROJECTION_MEDIA_FALLBACK_PACKAGES
    }

    private fun isProjectionMediaPackage(packageName: String): Boolean {
        return packageName == "com.ts.carplay" ||
                packageName == "com.ts.carplay.app" ||
                packageName == "com.ts.androidauto" ||
                packageName == "com.ts.androidauto.app" ||
                packageName == "com.ts.androidauto.projectionservice"
    }

    companion object {
        @Volatile internal var currentCall: PhoneCallSnapshot? = null
            private set

        /** A paused app that refreshes its notification must not replace another app that is playing. */
        internal fun keepsCurrentMedia(
                currentPackage: String?, currentPlaying: Boolean, candidate: String, candidatePlaying: Boolean
        ) = currentPlaying && !candidatePlaying && currentPackage != null && currentPackage != candidate

        private val PROJECTION_MEDIA_FALLBACK_PACKAGES =
                setOf(
                        "com.android.bluetooth",
                        "com.beantechs.mediacenter",
                        "com.beantechs.mediacenter.h5.core",
                        "com.onecar.onlinemusic"
                )
    }
}
