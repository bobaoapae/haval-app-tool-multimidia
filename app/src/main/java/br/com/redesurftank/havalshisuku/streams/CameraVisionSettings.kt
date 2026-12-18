package br.com.redesurftank.havalshisuku.streams

import android.content.Context
import android.content.SharedPreferences
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys

/**
 * The two camera options, read live by [GlFanout]'s GL thread:
 *  - [enhance]: night tone curves in the camera shader ([CameraToneCurves]);
 *  - [detect]: the rear camera's people/animal/vehicle highlight ([CameraDetector]).
 * Set by the cluster theme (`window.Android.setClusterCameraVision`, bridge 1.0.5: Minimalist's
 * Câmera > Avançado), not in the app's settings. Both off until a theme says otherwise, and with
 * both off GlFanout draws exactly as before (same programs, no readback).
 */
object CameraVisionSettings {
    @Volatile var enhance = false
        private set
    @Volatile var detect = false
        private set

    private var prefs: SharedPreferences? = null
    // Held: SharedPreferences keeps its listeners weakly.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
        if (key == SharedPreferencesKeys.CAMERA_ENHANCE.key || key == SharedPreferencesKeys.CAMERA_DETECT.key) read(p)
    }

    @Synchronized
    fun start() {
        if (prefs != null) return
        val p = runCatching {
            App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        }.getOrNull() ?: return
        read(p) // before [prefs] is set: no warm-up from here, the boot one below instead
        prefs = p
        // On at boot: load the detector once the boot rush is over (it costs seconds of CPU).
        if (detect) CameraDetector.shared.warmUp(BOOT_WARMUP_DELAY_MS)
        p.registerOnSharedPreferenceChangeListener(listener)
    }

    /** From the theme: saved, and taken up through the listener (no-op when unchanged). */
    fun set(enhance: Boolean, detect: Boolean) {
        val p = prefs ?: runCatching {
            App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        }.getOrNull() ?: return
        p.edit()
            .putBoolean(SharedPreferencesKeys.CAMERA_ENHANCE.key, enhance)
            .putBoolean(SharedPreferencesKeys.CAMERA_DETECT.key, detect)
            .apply()
    }

    /** Off-app harness only (no prefs there): scripts/experimental/camera-detection-probe/harness. */
    fun overrideForHarness(enhance: Boolean, detect: Boolean) {
        this.enhance = enhance
        this.detect = detect
        if (detect) CameraDetector.shared.warmUp()
    }

    private fun read(p: SharedPreferences) {
        enhance = p.getBoolean(SharedPreferencesKeys.CAMERA_ENHANCE.key, false)
        val was = detect
        // Off for now (owner 2026-12-11: unreliable at speed). The saved choice is kept but ignored.
        detect = DETECTION_ENABLED && p.getBoolean(SharedPreferencesKeys.CAMERA_DETECT.key, false)
        if (prefs != null && was != detect) {
            if (detect) CameraDetector.shared.warmUp() else CameraDetector.shared.release()
        }
    }

    private const val BOOT_WARMUP_DELAY_MS = 45_000L

    /** Rear-camera detection is parked: false turns it off whatever the theme sends. */
    const val DETECTION_ENABLED = false
}
