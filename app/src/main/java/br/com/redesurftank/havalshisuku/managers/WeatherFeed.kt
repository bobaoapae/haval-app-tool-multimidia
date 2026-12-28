package br.com.redesurftank.havalshisuku.managers

import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

/**
 * Current sky for the cluster themes, one word on [KEY]; empty = unknown (docs/architecture/themes-contract-v1.md).
 * Idle unless the active theme subscribes to [KEY]; no switch (owner, 2026-12-22). Reads the last known GPS
 * position (never asks for updates) and sends it to Open-Meteo rounded to 0.1 degree, about 11 km.
 */
object WeatherFeed {
    const val KEY = "app.weather.current"

    private const val TAG = "WeatherFeed"
    /** Short tick, long refresh: a retry comes soon after a failure or after the car wakes up. */
    private const val TICK_MS = 2 * 60_000L
    private const val REFRESH_MS = 30 * 60_000L
    private const val EXPIRY_MS = 2 * 60 * 60_000L
    private const val TIMEOUT_MS = 15_000

    private val handler by lazy { Handler(HandlerThread("WeatherFeed").apply { start() }.looper) }
    private val tick = Runnable { run() }

    @Volatile private var wanted = false
    @Volatile private var current = ""
    private var fetchedAt = 0L

    fun snapshot(): String = current

    /** The active theme started or stopped using [KEY]. Any thread. */
    fun setWanted(value: Boolean) {
        if (wanted == value) return
        wanted = value
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun run() {
        handler.removeCallbacks(tick)
        if (!wanted) return
        // elapsedRealtime counts sleep, so a sky from before the car slept is not kept.
        val age = SystemClock.elapsedRealtime() - fetchedAt
        if (fetchedAt == 0L || age >= REFRESH_MS) {
            val sky = runCatching { fetch() }
                .onFailure { Log.w(TAG, "fetch failed: ${it.javaClass.simpleName}") } // the message may carry the URL
                .getOrNull()
            if (sky != null) {
                fetchedAt = SystemClock.elapsedRealtime()
                publish(sky)
            } else if (age >= EXPIRY_MS) publish("")
        }
        handler.postDelayed(tick, TICK_MS)
    }

    private fun publish(sky: String) {
        if (sky == current) return
        current = sky
        Log.w(TAG, "sky=$sky")
        ServiceManager.getInstance().dispatchTelemetryOnly(KEY, sky)
    }

    /** Null when there is no position yet. Throws on a network or server failure. */
    @SuppressLint("MissingPermission")
    private fun fetch(): String? {
        val lm = App.getContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val here = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) ?: return null
        val conn = URL(
            "https://api.open-meteo.com/v1/forecast?latitude=${coarse(here.latitude)}" +
                "&longitude=${coarse(here.longitude)}&current=weather_code,is_day"
        ).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "Impulse")
            check(conn.responseCode == HttpURLConnection.HTTP_OK)
            return parse(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    internal fun coarse(degrees: Double): Double = (degrees * 10).roundToInt() / 10.0

    internal fun parse(json: String): String {
        val now = JSONObject(json).getJSONObject("current")
        return sky(now.getInt("weather_code"), now.getInt("is_day") == 1)
    }

    /** WMO weather code to theme word. Snow has no word: it reads as unknown. */
    internal fun sky(code: Int, day: Boolean): String = when (code) {
        0, 1 -> if (day) "clear" else "clear_night"
        2, 3 -> "cloud"
        45, 48 -> "fog"
        in 51..67, in 80..82 -> "rain"
        in 95..99 -> "storm"
        else -> ""
    }
}
