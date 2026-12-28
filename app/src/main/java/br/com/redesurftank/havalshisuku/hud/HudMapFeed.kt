package br.com.redesurftank.havalshisuku.hud

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import br.com.redesurftank.havalshisuku.map.LocalRoad
import br.com.redesurftank.havalshisuku.map.OsmRoadStore
import br.com.redesurftank.havalshisuku.map.OsmRoads
import br.com.redesurftank.havalshisuku.map.RoutePath
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Streets round the car for the AR layout's map (beta): GPS position and heading, the
 * OpenStreetMap roads of the tiles round it ([OsmRoadStore]), turned into the car's frame
 * (metres, x right, y ahead). Runs only while [setEnabled] is on; its own GPS listener.
 *
 * After the first drive with it (2026-10-19, owner: "not precise, confusing"):
 * - [lines] stay empty until every tile of the drawn window (ahead and to the sides, not all
 *   round the car) is loaded, so the HUD keeps the arrows instead of drawing half a street map.
 *   Once shown it stays while the window's near part ([KEEP_AHEAD_M]) is loaded: only the far,
 *   faded end can be missing;
 * - between the 1 Hz fixes the position runs on at the fix's speed ([FRAME_MS]), so the
 *   scene glides instead of jumping ~14 m a second at 50 km/h;
 * - while moving on a mapped street the heading is that street's direction when it agrees
 *   with GPS (GPS bearing lags and wobbles), so the drawn street lines up with the real one.
 */
object HudMapFeed {
    private const val TAG = "HudMapFeed"
    private const val GPS_INTERVAL_MS = 1_000L
    /** Without the location permission: try again this often (see [startGps]). */
    private const val GPS_RETRY_MS = 15_000L
    /** Roads are gathered from the tiles this far round the car; only the drawn window must be loaded. */
    private const val LOAD_RADIUS_M = 900.0
    /** The map is drawn from this far behind the car (OsmRoads.toLocal's own margin). */
    private const val BEHIND_M = 60.0
    /**
     * A map already on screen goes only when the tiles this far ahead are missing too (owner,
     * 2026-12-07: it vanished entering a Volta Redonda tunnel for 65 s; the row of tiles ahead
     * was late and the whole map, 727 roads, was thrown away). Further out it is drawn faded.
     */
    private const val KEEP_AHEAD_M = 300.0
    /** What is kept for drawing: ahead (the HUD's far end at the far map scale) and to the sides. */
    private const val AHEAD_M = 720.0
    private const val SIDE_M = 300.0
    private const val STEP_M = 6.0
    /** Below this speed GPS bearing is noise: keep the last good one. */
    private const val BEARING_MIN_MPS = 2f
    /** A moving fix's heading is trusted this long; then the road under the car gives it. */
    private const val BEARING_FRESH_MS = 20_000L
    /** Redraw period while moving (position extrapolated), and while standing. */
    private const val FRAME_MS = 200L
    private const val IDLE_MS = 5_000L
    /** Don't run on past this since the last fix (lost GPS)... */
    private const val EXTRAPOLATE_MAX_MS = 2_000L
    /**
     * ...unless the car says it is moving: then the map runs on at the car's own speed along the
     * street for up to this long (owner, 2026-10-27: in the São Francisco tunnel GPS went stale
     * and jumpy and the map froze at the entry, showing the bend after the exit as if it were
     * there). Fixes worse than [DR_MAX_ACCURACY_M] are skipped meanwhile.
     */
    private const val DR_MAX_MS = 60_000L
    private const val DR_MAX_ACCURACY_M = 25f
    /** Snap the heading to the street when it is this close to GPS's, and the street this near. */
    private const val SNAP_DEG = 20.0
    private const val SNAP_M = 15.0
    /**
     * Standing this long (parked, at home, at work): download the region round the car, so the
     * map works on the road without the servers (owner, 2026-10-19: 8 km).
     */
    private const val PREFETCH_AFTER_STILL_MS = 60_000L
    private const val PREFETCH_RADIUS_M = 8_000.0
    /**
     * While driving (owner, 2026-10-24: the map was missing on a highway out of the usual
     * area): the corridor [OsmRoads.aheadReachM] ahead of the car, [AHEAD_HALF_WIDTH_M] each
     * side, goes to the background download as one request, so the road ahead is on disk before
     * the car gets there. Only missing tiles go out. Checked every [AHEAD_CHECK_MS]: the request
     * takes ~40 s and fails half the time, so the next one must not wait for 1.5 km of driving
     * (2026-12-05: 62% of a road trip's distance had no map).
     */
    private const val AHEAD_CHECK_MS = 3_000L
    private const val AHEAD_HALF_WIDTH_M = 600.0

    @Volatile var lines: List<LocalRoad> = emptyList()
        private set
    private var onChange: (() -> Unit)? = null
    private var thread: HandlerThread? = null
    private var handler: android.os.Handler? = null

    // Last fix (GPS thread; read by the frame loop on the same thread).
    private var lat = Double.NaN
    private var lon = Double.NaN
    private var speedMps = 0f
    private var fixAtMs = 0L
    private var bearing = 0.0
    /** When [bearing] last came from a moving fix (elapsed ms); 0 = never. */
    private var bearingAtMs = 0L
    private var ready = false
    /** Since when the car has stood still (elapsed ms); 0 = moving. */
    private var stillSinceMs = 0L
    private var prefetchedThisStop = false
    /** When the area ahead was last checked (elapsed ms). */
    private var aheadCheckedAtMs = 0L

    /**
     * Where the last drawn map put the car (the fix run on at its speed, the heading after the
     * street snap) and the raw GPS speed (m/s) and fix age: for the drive trace (hud_trace).
     */
    @Volatile var poseLat = Double.NaN
        private set
    @Volatile var poseLon = Double.NaN
        private set
    @Volatile var poseHeading = Double.NaN
        private set
    @Volatile var gpsBearing = Double.NaN
        private set
    /** The last fix's accuracy (m, NaN unknown), and whether the map is running on without GPS. */
    @Volatile var lastAccuracyM = Float.NaN
        private set
    @Volatile var deadReckoning = false
        private set

    /** The car's own speed (km/h, from the car): for running on without GPS. Any thread. */
    fun setCarSpeed(kmh: Double) {
        carSpeedMps = (kmh / 3.6).toFloat()
    }
    @Volatile private var carSpeedMps = 0f
    // Dead reckoning: where the map last put the car, its heading, and when (feed thread).
    private var drLat = Double.NaN
    private var drLon = Double.NaN
    private var drHeading = 0.0
    private var drAtMs = 0L

    private fun carMoving() = carSpeedMps >= BEARING_MIN_MPS
    /** GPS is stale but the car moves and the last good pose is recent enough to run on from. */
    private fun reckoning(now: Long) = demo == null && carMoving() && !drLat.isNaN() &&
        now - fixAtMs > EXTRAPOLATE_MAX_MS && now - fixAtMs <= DR_MAX_MS
    fun gpsSpeedMps(): Float = speedMps
    fun fixAgeMs(): Long = if (fixAtMs == 0L) -1L else SystemClock.elapsedRealtime() - fixAtMs

    /** Share (0..1) of the tiles round the car that are loaded, for the HUD's loading bar. */
    @Volatile var progress = 0f
        private set

    // ---- map demo (debug `--es hudDemo map`): a virtual drive along real streets ----
    private const val DEMO_SPEED_MPS = 11f
    /** The planned drive as lat/lon with distances along it; null = no demo. */
    private class DemoRun(val lat: DoubleArray, val lon: DoubleArray, val cum: DoubleArray, val plan: RoutePath.DemoPlan, var startMs: Long)
    @Volatile private var demo: DemoRun? = null
    @Volatile private var demoWanted = false

    /** Metres to the demo's turn, its bend and street; null when no demo runs. */
    class DemoState(val toTurnM: Float, val turnDeg: Float, val street: String, val leftM: Float)
    @Volatile var demoState: DemoState? = null
        private set

    /** Main thread. Starts the demo once the area round the car is loaded (retried meanwhile). */
    fun startDemo() {
        demoWanted = true
        handler?.post { planDemo() }
    }

    fun stopDemo() {
        demoWanted = false
        demo = null
        demoState = null
    }

    private fun planDemo() {
        if (!demoWanted || demo != null) return
        if (lat.isNaN()) { handler?.postDelayed({ planDemo() }, 1_000L); return }
        val near = OsmRoadStore.roadsNear(lat, lon, LOAD_RADIUS_M) {}
        if (!near.complete) { handler?.postDelayed({ planDemo() }, 1_000L); return }
        val heading = OsmRoads.roadBearing(near.roads, lat, lon, bearing) ?: bearing
        val local = OsmRoads.toLocal(near.roads, lat, lon, heading, AHEAD_M, SIDE_M, STEP_M)
        val plan = RoutePath.demoPlan(local) ?: run {
            Log.w(TAG, "demo: no street under the car")
            ClusterPersistentEventLogger.log("hud_map_demo", mapOf("ok" to false))
            return
        }
        // Car frame (x right, y ahead) back to lat/lon, inverse of OsmRoads.toLocal.
        val b = Math.toRadians(heading)
        val mLat = 110_540.0
        val mLon = 111_320.0 * cos(Math.toRadians(lat))
        val n = plan.pts.size / 2
        val la = DoubleArray(n)
        val lo = DoubleArray(n)
        val cum = DoubleArray(n)
        for (k in 0 until n) {
            val x = plan.pts[2 * k].toDouble()
            val y = plan.pts[2 * k + 1].toDouble()
            val east = x * cos(b) + y * sin(b)
            val north = -x * sin(b) + y * cos(b)
            la[k] = lat + north / mLat
            lo[k] = lon + east / mLon
            if (k > 0) cum[k] = cum[k - 1] + Math.hypot(x - plan.pts[2 * k - 2], y - plan.pts[2 * k - 1])
        }
        demo = DemoRun(la, lo, cum, plan, SystemClock.elapsedRealtime())
        ClusterPersistentEventLogger.log("hud_map_demo", mapOf("ok" to true, "turn_m" to plan.junctionM.toInt(), "turn_deg" to plan.turnDeg.toInt(), "street" to plan.street))
        rebuild()
    }

    /** Position and heading on the demo drive now (looping), and the AA-like state for it. */
    private fun demoPose(run: DemoRun, now: Long): Triple<Double, Double, Double> {
        val total = run.cum.last()
        var s = DEMO_SPEED_MPS * (now - run.startMs) / 1000.0
        if (s > total) { run.startMs = now; s = 0.0 }
        var i = 1
        while (i < run.cum.size - 1 && run.cum[i] < s) i++
        val seg = (run.cum[i] - run.cum[i - 1]).coerceAtLeast(1e-6)
        val t = ((s - run.cum[i - 1]) / seg).coerceIn(0.0, 1.0)
        val pLat = run.lat[i - 1] + (run.lat[i] - run.lat[i - 1]) * t
        val pLon = run.lon[i - 1] + (run.lon[i] - run.lon[i - 1]) * t
        val dn = (run.lat[i] - run.lat[i - 1]) * 110_540.0
        val de = (run.lon[i] - run.lon[i - 1]) * 111_320.0 * cos(Math.toRadians(pLat))
        val heading = Math.toDegrees(kotlin.math.atan2(de, dn))
        demoState = DemoState((run.plan.junctionM - s).toFloat(), run.plan.turnDeg, run.plan.street, (total - s).toFloat())
        return Triple(pLat, pLon, heading)
    }

    /** True while the map option is on but the area round the car isn't loaded yet. */
    @Volatile var pending: Boolean = false
        private set

    private val frame = object : Runnable {
        override fun run() {
            rebuild()
            handler?.postDelayed(this, if (moving()) FRAME_MS else IDLE_MS)
        }
    }

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = onLocation(location)
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    /**
     * GPS on, retried every [GPS_RETRY_MS] while the permission is missing (granted through
     * Shizuku once it is up): it was tried once, so after a fresh install the map never came
     * (owner, 2026-11-24). Feed thread.
     */
    private val startGps = object : Runnable {
        @SuppressLint("MissingPermission")
        override fun run() {
            val t = thread ?: return
            val lm = App.getDeviceProtectedContext().getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            try {
                if (!br.com.redesurftank.havalshisuku.utils.LocationPermission.ensure(App.getContext(), "hud_map")) {
                    throw SecurityException("not granted yet")
                }
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { onLocation(it) }
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, GPS_INTERVAL_MS, 0f, listener, t.looper)
                if (gpsRetries > 0) ClusterPersistentEventLogger.log("hud_map_gps", mapOf("state" to "on", "retries" to gpsRetries))
                Log.w(TAG, "map on")
            } catch (e: SecurityException) {
                if (gpsRetries == 0) ClusterPersistentEventLogger.log("hud_map_gps", mapOf("state" to "no_permission"))
                gpsRetries++
                Log.w(TAG, "no location permission: ${e.message}")
                handler?.postDelayed(this, GPS_RETRY_MS)
            }
        }
    }
    private var gpsRetries = 0

    /** Main thread. [changed] runs (any thread) when the lines change. */
    @SuppressLint("MissingPermission")
    fun setEnabled(enabled: Boolean, changed: () -> Unit) {
        onChange = changed
        if (enabled == (thread != null)) return
        val lm = App.getDeviceProtectedContext().getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        if (enabled) {
            val t = HandlerThread("HudMapFeed").also { it.start() }
            thread = t
            val h = android.os.Handler(t.looper)
            handler = h
            h.post {
                startGps.run()
                h.postDelayed(frame, FRAME_MS)
            }
        } else {
            runCatching { lm.removeUpdates(listener) }
            handler?.removeCallbacksAndMessages(null)
            gpsRetries = 0
            handler = null
            thread?.quitSafely()
            thread = null
            lines = emptyList()
            ready = false
            pending = false
            demo = null
            demoState = null
            Log.w(TAG, "map off")
        }
    }

    private fun moving(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return demo != null || (speedMps >= BEARING_MIN_MPS && now - fixAtMs < EXTRAPOLATE_MAX_MS) || reckoning(now)
    }

    private fun onLocation(location: Location) {
        lastAccuracyM = if (location.hasAccuracy()) location.accuracy else Float.NaN
        // A poor fix while the car moves and a good pose is recent: keep running on instead.
        val now = SystemClock.elapsedRealtime()
        if (location.hasAccuracy() && location.accuracy > DR_MAX_ACCURACY_M && carMoving() &&
            !drLat.isNaN() && now - fixAtMs <= DR_MAX_MS
        ) {
            rebuild()
            return
        }
        lat = location.latitude
        lon = location.longitude
        speedMps = if (location.hasSpeed()) location.speed else 0f
        fixAtMs = SystemClock.elapsedRealtime()
        if (speedMps >= BEARING_MIN_MPS) {
            stillSinceMs = 0L
            prefetchedThisStop = false
        } else if (stillSinceMs == 0L) {
            stillSinceMs = fixAtMs
        }
        if (location.hasBearing() && location.hasSpeed() && location.speed >= BEARING_MIN_MPS) {
            bearing = location.bearing.toDouble()
            bearingAtMs = fixAtMs
        }
        rebuild()
    }

    private fun rebuild() {
        if (lat.isNaN()) return
        val now = SystemClock.elapsedRealtime()
        // GPS stale and a recent pose: run on from it at the car's speed (held there when the car
        // stops, not back at the last fix before the tunnel).
        val dr = demo == null && !drLat.isNaN() && now - fixAtMs > EXTRAPOLATE_MAX_MS && now - fixAtMs <= DR_MAX_MS
        deadReckoning = dr
        if (!prefetchedThisStop && stillSinceMs != 0L && now - stillSinceMs >= PREFETCH_AFTER_STILL_MS) {
            prefetchedThisStop = true
            OsmRoadStore.prefetch(lat, lon, PREFETCH_RADIUS_M)
        }
        val driving = moving() && demo == null
        OsmRoadStore.setDriving(driving)
        if (driving) prefetchAhead(now)
        val cLat = if (dr) drLat else lat
        val cLon = if (dr) drLon else lon
        val window = OsmRoads.windowTiles(cLat, cLon, bearing, AHEAD_M, SIDE_M, BEHIND_M)
        val keep = OsmRoads.windowTiles(cLat, cLon, bearing, KEEP_AHEAD_M, SIDE_M, BEHIND_M)
        val near = OsmRoadStore.roadsNear(cLat, cLon, LOAD_RADIUS_M, window, keep) { handler?.post { rebuild() } }
        val share = if (near.total > 0) near.loaded.toFloat() / near.total else 0f
        val progressChanged = share != progress
        progress = share
        // A map on screen stays while its near part is loaded; a new one needs the whole window.
        val show = near.complete || (lines.isNotEmpty() && near.nearComplete)
        if (show != ready) {
            ready = show
            ClusterPersistentEventLogger.log("hud_map_ready", mapOf("ready" to ready, "roads" to near.roads.size, "whole" to near.complete))
        }
        if (!show) {
            // Part of the area is missing: a note on the HUD, not half a street map.
            val changed = lines.isNotEmpty() || !pending || progressChanged
            lines = emptyList()
            pending = true
            if (changed) onChange?.invoke()
            return
        }
        pending = false
        // Where the car is now: the last fix run on at its speed along its heading.
        var heading = bearing
        val fresh = bearingAtMs != 0L && now - bearingAtMs <= BEARING_FRESH_MS
        if (!fresh) {
            // Standing still (no heading for a while): face along the road the car is on.
            heading = OsmRoads.roadBearing(near.roads, lat, lon, bearing) ?: bearing
        }
        var pLat = lat
        var pLon = lon
        if (dr) {
            // No GPS (tunnel): on from the last pose at the car's speed, turning with the street.
            val d = (if (carMoving()) carSpeedMps else 0f) * (now - drAtMs) / 1000.0
            val rad = Math.toRadians(drHeading)
            pLat = drLat + d * cos(rad) / 110_540.0
            pLon = drLon + d * sin(rad) / (111_320.0 * cos(Math.toRadians(drLat)))
            heading = drHeading
            OsmRoads.roadBearing(near.roads, pLat, pLon, heading, SNAP_M)?.let { street ->
                if (abs(((street - heading) % 360 + 540) % 360 - 180) <= SNAP_DEG) heading = street
            }
        } else if (moving()) {
            val d = speedMps * (now - fixAtMs).coerceAtMost(EXTRAPOLATE_MAX_MS) / 1000.0
            val rad = Math.toRadians(heading)
            pLat += d * cos(rad) / 110_540.0
            pLon += d * sin(rad) / (111_320.0 * cos(Math.toRadians(lat)))
            // On a mapped street that agrees with GPS: its direction, steadier than GPS's.
            OsmRoads.roadBearing(near.roads, pLat, pLon, heading, SNAP_M)?.let { street ->
                if (abs(((street - heading) % 360 + 540) % 360 - 180) <= SNAP_DEG) heading = street
            }
        }
        demo?.let { run ->
            val (dLat, dLon, dHeading) = demoPose(run, now)
            pLat = dLat; pLon = dLon; heading = dHeading
        }
        if (demo == null) {
            drLat = pLat
            drLon = pLon
            drHeading = heading
            drAtMs = now
        }
        poseLat = pLat
        poseLon = pLon
        poseHeading = heading
        gpsBearing = bearing
        lines = OsmRoads.toLocal(near.roads, pLat, pLon, heading, AHEAD_M, SIDE_M, STEP_M)
        onChange?.invoke()
    }

    /** The background download of the corridor ahead, checked every [AHEAD_CHECK_MS]. */
    private fun prefetchAhead(now: Long) {
        if (now - aheadCheckedAtMs < AHEAD_CHECK_MS) return
        aheadCheckedAtMs = now
        val reach = OsmRoads.aheadReachM(maxOf(speedMps, carSpeedMps))
        OsmRoadStore.prefetchTiles(OsmRoads.corridorTiles(lat, lon, bearing, 0.0, reach, AHEAD_HALF_WIDTH_M))
    }
}
