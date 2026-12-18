package br.com.redesurftank.havalshisuku.radar

import android.content.Context
import android.util.Log
import java.io.File

/**
 * The cameras in use: the daily download (files/radar) when there is one, else the copy shipped
 * in the APK (assets/radar). Each source is kept in its own file and merged on load, so a day
 * where only one source updates still merges cleanly.
 */
object RadarRepository {
    private const val TAG = "Radar"
    private const val DIR = "radar"

    data class Status(
        val total: Int,
        val osm: Int,
        val antt: Int,
        val osmUpdated: String,
        val anttUpdated: String,
        /** Still the copy from the APK (no successful download yet). */
        val fromApk: Boolean,
        /** Cameras tied to their OSM road (the rest use the straight-line fallback). */
        val withRoad: Int = 0,
        val roadsUpdated: String = ""
    )

    private data class Loaded(
        val osm: List<RadarCamera>,
        val antt: List<RadarCamera>,
        val index: RadarIndex,
        val status: Status
    )

    @Volatile private var loaded: Loaded? = null

    /** Sources for the monthly roads refresh, which needs every camera. */
    val osmCameras: List<RadarCamera> get() = loaded?.osm.orEmpty()
    val anttCameras: List<RadarCamera> get() = loaded?.antt.orEmpty()
    val index: RadarIndex? get() = loaded?.index
    val status: Status? get() = loaded?.status

    @Synchronized
    fun loadIfNeeded(context: Context) {
        if (loaded == null) load(context)
    }

    fun fileFor(context: Context, source: RadarCamera.Source): File =
        File(File(context.filesDir, DIR), "${source.name.lowercase()}.csv.gz")

    /** `.gzip`, not `.gz`: the build unzips `.gz` assets and renames them. */
    private fun assetFor(source: RadarCamera.Source) = "$DIR/${source.name.lowercase()}.csv.gzip"

    fun roadsFile(context: Context): File = File(File(context.filesDir, DIR), "roads.csv.gz")
    private const val ROADS_ASSET = "$DIR/roads.csv.gzip"

    /** Reads both sources and swaps the index in. Blocking; call off the main thread. */
    @Synchronized
    fun load(context: Context) {
        val osm = read(context, RadarCamera.Source.OSM)
        val antt = read(context, RadarCamera.Source.ANTT)
        check(osm != null || antt != null) { "No radar database is readable" }
        val loadedOsm = osm?.first?.cameras.orEmpty()
        val loadedAntt = antt?.first?.cameras.orEmpty()
        val merged = RadarSources.merge(loadedOsm, loadedAntt)
        val roads = readRoads(context)
        val tied = RadarRoads.tie(merged, roads?.snippets.orEmpty())
        val nextStatus = Status(
            total = merged.size,
            osm = osm?.first?.cameras?.size ?: 0,
            antt = antt?.first?.cameras?.size ?: 0,
            osmUpdated = osm?.first?.updated.orEmpty(),
            anttUpdated = antt?.first?.updated.orEmpty(),
            fromApk = osm?.second != false && antt?.second != false,
            withRoad = tied.count { it != null },
            roadsUpdated = roads?.updated.orEmpty()
        )
        loaded = Loaded(loadedOsm, loadedAntt, RadarIndex(merged, tied), nextStatus)
        Log.w(TAG, "loaded ${merged.size} cameras (osm=${status?.osm} antt=${status?.antt} apk=${status?.fromApk} road=${status?.withRoad} roads=${roads?.snippets?.size})")
        // Logcat rolls over within minutes on the car: keep a durable trace of what loaded.
        br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger.log(
            "radar_loaded",
            mapOf("total" to merged.size, "road" to status?.withRoad, "roads" to roads?.snippets?.size, "apk" to status?.fromApk)
        )
    }

    /** Saves freshly built road stretches atomically. */
    fun writeRoads(context: Context, contents: RadarRoads.Contents) = writeAtomically(roadsFile(context), RadarRoads.encode(contents))

    private fun readRoads(context: Context): RadarRoads.Contents? {
        val file = roadsFile(context)
        if (file.isFile) {
            runCatching { file.inputStream().use { RadarRoads.decode(it) } }.getOrNull()
                ?.takeIf { it.snippets.size >= RadarRoads.MIN_SNIPPETS }?.let { return it }
            Log.w(TAG, "unreadable ${file.name}, falling back to the APK copy")
        }
        return runCatching { context.assets.open(ROADS_ASSET).use { RadarRoads.decode(it) } }.getOrNull()
    }

    /** Saves a freshly downloaded source atomically (temp file, then rename). */
    fun write(context: Context, contents: RadarFile.Contents) = writeAtomically(fileFor(context, contents.source), RadarFile.encode(contents))

    private fun writeAtomically(file: File, bytes: ByteArray) = RadarCacheFiles.write(file, bytes)

    /** A corrupt/missing download must not inherit a successful cooldown or ANTT version. */
    fun hasDownloadedSource(context: Context, source: RadarCamera.Source): Boolean =
        readDownloaded(context, source) != null

    private fun readDownloaded(context: Context, source: RadarCamera.Source): RadarFile.Contents? = runCatching {
        val contents = fileFor(context, source).inputStream().use { RadarFile.decode(it) }
        val minimum = if (source == RadarCamera.Source.OSM) RadarSources.MIN_OSM_CAMERAS else RadarSources.MIN_ANTT_CAMERAS
        contents?.takeIf { it.source == source && it.cameras.size >= minimum }
    }.getOrNull()

    /** The source's contents and whether they came from the APK. */
    private fun read(context: Context, source: RadarCamera.Source): Pair<RadarFile.Contents, Boolean>? {
        val file = fileFor(context, source)
        if (file.isFile) {
            readDownloaded(context, source)?.let { return it to false }
            Log.w(TAG, "unreadable ${file.name}, falling back to the APK copy")
        }
        return runCatching { context.assets.open(assetFor(source)).use { RadarFile.decode(it) } }
            .getOrNull()?.let { it to true }
    }
}
