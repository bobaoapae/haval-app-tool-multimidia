package br.com.redesurftank.havalshisuku.managers

import android.content.Context
import android.util.Log
import android.util.Xml
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import br.com.redesurftank.havalshisuku.models.ThemeVersionInfo
import br.com.redesurftank.havalshisuku.models.ThemeConfig
import br.com.redesurftank.havalshisuku.models.ThemeDisplayMode
import br.com.redesurftank.havalshisuku.bridge.CompatTranslationLayer
import br.com.redesurftank.havalshisuku.diagnostics.ClusterPersistentEventLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.security.MessageDigest

class ThemeManager private constructor(val context: Context) {
    private val TAG = "ThemeManager"
    private val themesDir = File(context.filesDir, "themes")

    init {
        if (!themesDir.exists()) {
            themesDir.mkdirs()
        }
    }

    companion object {
        private const val TAG = "ThemeManager"
        /** Audited package catalog published with the stable v301 integration branch. */
        const val THEME_REPO_URL = "https://github.com/bobaoapae/haval-app-tool-multimidia/tree/preview/cluster-widgets/Themes/v1.0"
        /** Legacy Sport packages stay outside v1.0 and are accepted only through the pinned allowlist below. */
        const val TRUSTED_LEGACY_SPORT_REPO_URL = "https://github.com/bobaoapae/haval-app-tool-multimidia/tree/preview/cluster-widgets/Themes"
        const val CURRENT_CONTRACT_VERSION = "v1.0"
        private const val MAX_THEME_THUMBNAILS = 5

        /** `<mapSides>`: only "soft" changes anything; any other value keeps the black sides. */
        internal fun parseSoftMapSides(raw: String): Boolean = raw.trim().equals("soft", ignoreCase = true)

        /** File names in `<thumbnails>`: comma-separated, plain names in the theme's own folder only. */
        internal fun parseThumbnailNames(raw: String): List<String> =
            raw.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith(".") && '/' !in it && '\\' !in it }
                .distinct()
                .take(MAX_THEME_THUMBNAILS)

        private data class TrustedLegacySportMetadata(
            val name: String,
            val version: String
        )

        private val TRUSTED_LEGACY_SPORT_METADATA = mapOf(
            "sportred" to TrustedLegacySportMetadata("Sport Colors", "0.16.44"),
            "sportredlite" to TrustedLegacySportMetadata("Sport Colors Leve", "0.16.44")
        )

        private val TRUSTED_LEGACY_SPORT_HASHES = mapOf(
            "sportred" to mapOf(
                "index.html" to "9bf68762d82b70338e4ccbd3150c7664da93c8dcf25202c1b13f2a988000fbba",
                "theme.xml" to "7f5e78a911346154c8b775694d73bc7d6a80342195b381645b0135ad6d04b3f1",
                "thumbnail.png" to "33b048b571cf8d6d11dc14fe328aeb3115adf0ff7b0e12f82017f29e424dd0c6"
            ),
            "sportredlite" to mapOf(
                "index.html" to "9a5ced2244f589c78fba3b3cca2b1f2c4f67739d41a251b66da93418d9c8c630",
                "theme.xml" to "f8a7330ad7dcf32bf37151a5c06483d8fc44208ad8981539d4e17e79526f2a7b",
                "thumbnail.png" to "33b048b571cf8d6d11dc14fe328aeb3115adf0ff7b0e12f82017f29e424dd0c6"
            )
        )

        /** HttpURLConnection defaults to no timeout at all, so a stalled car connection
         *  would spin the refresh indicator forever with nothing shown to the user. */
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_THEME_FILES = 128
        private const val MAX_THEME_FILE_BYTES = 15L * 1024L * 1024L
        private const val MAX_THEME_TOTAL_BYTES = 40L * 1024L * 1024L

        @Volatile
        private var instance: ThemeManager? = null

        @JvmStatic
        fun getInstance(context: Context): ThemeManager {
            return instance ?: synchronized(this) {
                instance ?: ThemeManager(context.applicationContext).also { instance = it }
            }
        }

        // GitHub Contents provides no publication time. New folders precede the
        // known releases. Keep these in most recently published package order.
        private val releaseOrder = listOf("vectorgt", "g20", "apexgt", "minimalist", "default")

        internal fun orderForDisplay(themes: List<ThemeMetadata>, selected: String): List<ThemeMetadata> =
            themes.sortedWith(
                compareByDescending<ThemeMetadata> { it.name == selected }
                    .thenBy { isDeprecatedTheme(it) }
                    .thenBy { releaseOrder.indexOf(it.folderName.lowercase()) }
                    .thenBy { it.name.lowercase() }
            )

        internal fun isTrustedLegacySportCatalogEntry(metadata: ThemeMetadata): Boolean {
            val expected = TRUSTED_LEGACY_SPORT_METADATA[metadata.folderName.lowercase()]
                ?: return false
            return metadata.name == expected.name &&
                metadata.version == expected.version &&
                metadata.mainFile == "index.html" &&
                metadata.contractVersion.equals("legacy", ignoreCase = true)
        }

        /**
         * The two Sport Colors themes are kept only for those who still use them. The catalog
         * entry carries contractVersion "legacy", but an installed copy's own theme.xml has no
         * contract at all, so the folder and the name decide here, not the catalog fields.
         */
        internal fun isDeprecatedTheme(metadata: ThemeMetadata): Boolean =
            isTrustedLegacySportCatalogEntry(metadata) ||
                TRUSTED_LEGACY_SPORT_METADATA[metadata.folderName.lowercase()]?.name == metadata.name

        internal fun defaultRepositoryUrlFor(metadata: ThemeMetadata): String =
            if (isTrustedLegacySportCatalogEntry(metadata)) {
                TRUSTED_LEGACY_SPORT_REPO_URL
            } else {
                THEME_REPO_URL
            }
    }

    /**
     * A plain file shipped inside an installed theme's folder (e.g. a settings preview
     * named by <optionImages>), or null when the theme isn't installed, the name tries
     * to leave the folder, or the file is missing.
     */
    fun getInstalledThemeFile(folderName: String, fileName: String): File? {
        if (folderName.isBlank() || fileName.isBlank() || File(fileName).name != fileName) return null
        return File(File(themesDir, folderName), fileName).takeIf { it.isFile }
    }

    fun getLocalThemes(): List<ThemeMetadata> {
        val results = mutableListOf<ThemeMetadata>()

        // Scan for subdirectories in themesDir
        themesDir.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }?.forEach { dir ->
            val xmlFile = File(dir, "theme.xml")
            if (xmlFile.exists()) {
                val metadata = parseThemeXml(xmlFile.inputStream(), dir.name, true)
                if (metadata != null && isThemeSupported(metadata)) {
                    results.add(
                        metadata.copy(
                            isLocal = true,
                            isDownloaded = true,
                            thumbnails = metadata.thumbnails.filter { File(it).isFile }
                        )
                    )
                }
            }
        }

        // Handle legacy flat HTML files if any (fallback)
        themesDir.listFiles { file -> file.extension == "html" }?.forEach { file ->
            val metadata = ThemeMetadata(
                name = file.nameWithoutExtension,
                description = "Arraste e solte para instalar",
                version = "1.0.0",
                thumbnailUrl = "",
                mainFile = file.name,
                folderName = "",
                isLocal = true,
                isDownloaded = true,
                contractVersion = "legacy"
            )
            if (isContractCompatible(metadata.contractVersion)) {
                results.add(metadata)
            }
        }

        return results
    }

    fun getThemeMetadata(folderName: String): ThemeMetadata? {
        val dir = resolveThemeDirectory(folderName) ?: return null
        if (!dir.exists()) return null
        val xmlFile = File(dir, "theme.xml")
        return if (xmlFile.exists()) {
            parseThemeXml(xmlFile.inputStream(), folderName, true)
        } else null
    }

    /**
     * Reads and parses theme.xml for the embedded Default theme directly from assets/Default/theme.xml.
     */
    fun getEmbeddedDefaultTheme(): ThemeMetadata {
        return try {
            val inputStream = context.assets.open("Default/theme.xml")
            // Embedded Default lives in assets/, not files/themes/Default/. Prefer the
            // on-disk themes copy when present (sideload/debug), else the APK asset.
            val localThumb = File(File(themesDir, "Default"), "thumbnail.png")
            val thumbUrl = when {
                localThumb.isFile -> localThumb.absolutePath
                runCatching { context.assets.open("Default/thumbnail.png").close() }.isSuccess ->
                    "file:///android_asset/Default/thumbnail.png"
                else -> ""
            }
            val assetNames = context.assets.list("Default").orEmpty()
            parseThemeXml(inputStream, "Default", true)?.let { parsed ->
                parsed.copy(
                    isLocal = true,
                    isDownloaded = true,
                    hasUpdate = false,
                    thumbnailUrl = thumbUrl,
                    thumbnails = parsed.thumbnails.map { File(it).name }
                        .filter { it in assetNames }
                        .map { "file:///android_asset/Default/$it" }
                )
            } ?: fallbackDefaultTheme().copy(thumbnailUrl = thumbUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing embedded assets/Default/theme.xml resource, falling back", e)
            fallbackDefaultTheme()
        }
    }

    private fun fallbackDefaultTheme(): ThemeMetadata {
        return ThemeMetadata(
            name = "Default",
            description = "Tema principal com o novo design Sport e suporte completo a telemetria descentralizada.",
            version = "1.4.42",
            thumbnailUrl = "",
            mainFile = "index.html",
            folderName = "Default",
            isLocal = true,
            isDownloaded = true,
            hasUpdate = false,
            contractVersion = "v1.0",
            // Mirrors assets/Default/theme.xml - same entries, same order, same option
            // order. Only reached when that descriptor fails to parse.
            configurations = listOf(
                ThemeConfig("theme_mode", "Modo Visual", "combo", "Dark", "mode", listOf("Dark", "Light"), "Geral"),
                ThemeConfig("gauge_style", "Estilo dos Marcadores", "combo", "Esportivo", "gaugeStyle", listOf("Esportivo", "Clássico"), "Geral"),
                ThemeConfig("accent_color", "Cor de Destaque", "color", "#00A0FF", "accentColor", listOf("#00A0FF", "#FF0033", "#00E676", "#FF6D00", "#0033CC", "#000000", "#FFFFFF", "#808080"), "Cores"),
                ThemeConfig("icon_color", "Cor dos Ícones", "color", "#00A0E0", "iconColor", listOf("#00A0E0", "#FF0033", "#00E676", "#FF6D00", "#FFC400", "#B388FF", "#FFFFFF", "#808080"), "Cores"),
                ThemeConfig("drive_mode_colors", "Cor por Modo de Condução", "boolean", "false", "driveModeColors", emptyList(), "Cores"),
                ThemeConfig("fuel_color", "Cor do Medidor de Combustível", "color", "#3B82F6", "fuelColor", listOf("#3B82F6", "#00A0FF", "#00E676", "#FFC400", "#FF6D00", "#FF0033", "#FFFFFF", "#808080"), "Cores"),
                ThemeConfig("battery_color", "Cor do Medidor de Bateria", "color", "#10B981", "batteryColor", listOf("#10B981", "#00E676", "#00A0FF", "#FFC400", "#FF6D00", "#FF0033", "#FFFFFF", "#808080"), "Cores"),
                ThemeConfig("bar_images", "Imagens das Barras", "boolean", "true", "barImages", emptyList(), "Barras"),
                ThemeConfig("hidden_bars", "Ocultar Barras", "combo", "Nenhuma", "hiddenBars", listOf("Nenhuma", "Superior", "Inferior", "Ambas"), "Barras"),
                ThemeConfig("hidden_bars_on_projection", "Ocultar Barras na Projeção", "combo", "Nenhuma", "hiddenBarsOnProjection", listOf("Nenhuma", "Superior", "Inferior", "Ambas"), "Barras"),
                ThemeConfig("navigation_display_mode", "Modo de Exibição na Navegação", "combo", "Mapa", "navigationDisplayMode", listOf("Normal", "Reduzido", "Clean", "Mapa"), "Exibição"),
                ThemeConfig("app_display_mode", "Modo de Exibição de Outros Apps", "combo", "Normal", "appDisplayMode", listOf("Normal", "Reduzido", "Clean", "Mapa"), "Exibição")
            )
        )
    }

    fun isContractCompatible(contractVersion: String?): Boolean {
        if (contractVersion.isNullOrBlank() || contractVersion.equals("legacy", ignoreCase = true)) return false
        val normalized = contractVersion.trim().lowercase().let {
            if (it.startsWith("v")) it else "v$it"
        }
        return normalized == CURRENT_CONTRACT_VERSION || normalized == "v1.0" || normalized == "1.0"
    }

    fun isThemeSupported(metadata: ThemeMetadata): Boolean {
        if (isTrustedLegacySportCatalogEntry(metadata)) {
            return !metadata.isLocal || isTrustedLegacySportThemeFolder(metadata.folderName)
        }
        return isContractCompatible(metadata.contractVersion) &&
            CompatTranslationLayer.isBridgeVersionSupported(metadata.minBridgeVersion)
    }

    fun isTrustedLegacySportThemeFolder(folderName: String?): Boolean {
        if (folderName.isNullOrBlank()) return false
        val expectedFiles = TRUSTED_LEGACY_SPORT_HASHES[folderName.lowercase()] ?: return false
        val themeDir = resolveThemeDirectory(folderName) ?: return false
        return hasTrustedLegacySportFiles(themeDir, expectedFiles)
    }

    private fun hasTrustedLegacySportFiles(
        themeDir: File,
        expectedFiles: Map<String, String>
    ): Boolean {
        if (!themeDir.isDirectory) return false
        val actualFiles = themeDir.listFiles()
            ?.filter { it.isFile }
            ?.map { it.name }
            ?.toSet()
            ?: return false
        if (actualFiles != expectedFiles.keys) return false
        return expectedFiles.all { (relativePath, expectedHash) ->
            val file = File(themeDir, relativePath)
            file.isFile && sha256(file).equals(expectedHash, ignoreCase = true)
        }
    }

    private fun resolveThemeDirectory(folderName: String): File? {
        if (folderName.isBlank() || File(folderName).name != folderName) return null
        val root = themesDir.canonicalFile
        val candidate = File(root, folderName).canonicalFile
        return candidate.takeIf { it.parentFile == root }
    }

    private fun sha256(file: File): String =
        file.inputStream().use { input ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }

    private fun themePrefs() =
            App.getDeviceProtectedContext().getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)

    /**
     * Selects the APK-bundled Default theme (empty [SharedPreferencesKeys.ACTIVE_CUSTOM_THEME]).
     * Downloaded theme folders are left on disk so the user can re-select them later.
     */
    fun applyBundledDefaultTheme(bumpReloadNonce: Boolean = true) {
        val editor = themePrefs().edit()
            .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, "")
            .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.VIRTUAL_CLUSTER_THEME.key, "Default")
        if (bumpReloadNonce) {
            editor.putLong(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.THEME_RELOAD_NONCE.key,
                System.currentTimeMillis()
            )
        }
        editor.apply()
    }

    /**
     * True when [folderName] is a non-Default selection that is missing on disk or
     * not contract-compatible (legacy / blank contractVersion).
     */
    fun isLegacyOrIncompatibleThemeFolder(folderName: String?): Boolean {
        if (folderName.isNullOrBlank() || folderName.equals("Default", ignoreCase = true)) return false
        val metadata = getThemeMetadata(folderName) ?: return true
        return !isThemeSupported(metadata)
    }

    /**
     * True once credential-protected storage is readable. [themesDir] lives in CE storage
     * (/data/user/0/...) while the prefs this class writes live in DE storage
     * (/data/user_de/0/...), so between LOCKED_BOOT_COMPLETED and user unlock every theme
     * folder reads as absent even though it is on disk and perfectly valid.
     */
    private fun isCredentialStorageUnlocked(): Boolean {
        val userManager = context.getSystemService(android.os.UserManager::class.java) ?: return true
        return userManager.isUserUnlocked
    }

    /**
     * Startup pass (before the cluster projector loads): if the active theme is
     * legacy / missing / contract-incompatible, switch to the APK-bundled Default.
     * Compatible custom themes (e.g. Minimalist) are left alone.
     *
     * Returns false when the pass was skipped because CE storage was still locked; the
     * caller is then responsible for re-running it on ACTION_USER_UNLOCKED. Running it
     * anyway would reset a valid theme on every boot that wins the race — the app process
     * starts ~15s after boot and user unlock lands at roughly the same moment.
     */
    fun runStartupThemeMigrations(): Boolean {
        if (!isCredentialStorageUnlocked()) {
            Log.w(TAG, "Deferring startup theme migration: credential-protected storage is locked")
            ClusterPersistentEventLogger.log(
                "theme_migration_deferred",
                mapOf("reason" to "credential_storage_locked")
            )
            return false
        }
        sanitizeActiveThemeContract()
        return true
    }

    fun sanitizeActiveThemeContract(@Suppress("UNUSED_PARAMETER") context: Context? = null) {
        val prefs = themePrefs()
        val activeFolder = prefs.getString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, "") ?: ""
        val virtualTheme = prefs.getString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.VIRTUAL_CLUSTER_THEME.key, "Default") ?: "Default"

        // Second line of defence for any other early caller: a locked themesDir makes every
        // theme look missing, which is indistinguishable from "legacy" to the checks below.
        if (!isCredentialStorageUnlocked()) {
            Log.w(
                TAG,
                "Skipping theme contract sanitize (folder='$activeFolder', virtual='$virtualTheme'): " +
                    "credential-protected storage is locked, themes are unreadable"
            )
            ClusterPersistentEventLogger.log(
                "theme_sanitize_skipped",
                mapOf(
                    "reason" to "credential_storage_locked",
                    "activeFolder" to activeFolder,
                    "virtualTheme" to virtualTheme
                )
            )
            return
        }

        val isFolderInvalid = isLegacyOrIncompatibleThemeFolder(activeFolder)

        // VIRTUAL_CLUSTER_THEME is UI bookkeeping. Invalid when it names something other
        // than Default that is not among the compatible local themes (legacy / missing).
        val isVirtualInvalid =
            !virtualTheme.equals("Default", ignoreCase = true) &&
                getLocalThemes().none { it.name.equals(virtualTheme, ignoreCase = true) }

        if (isFolderInvalid || isVirtualInvalid) {
            Log.w(
                TAG,
                "Active theme (folder='$activeFolder', virtual='$virtualTheme') is legacy or " +
                    "incompatible with contract $CURRENT_CONTRACT_VERSION. Falling back to Default."
            )
            // Persisted because this decision is usually made seconds after boot, long before
            // anyone can attach to logcat, and it silently rewrites the user's theme choice.
            ClusterPersistentEventLogger.log(
                "theme_sanitize_reset_to_default",
                mapOf(
                    "activeFolder" to activeFolder,
                    "virtualTheme" to virtualTheme,
                    "folderInvalid" to isFolderInvalid,
                    "virtualInvalid" to isVirtualInvalid,
                    "localThemeCount" to getLocalThemes().size
                )
            )
            applyBundledDefaultTheme(bumpReloadNonce = true)
        }
    }

    private fun parseThemeXml(inputStream: InputStream, folderName: String, isLocal: Boolean): ThemeMetadata? {
        try {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(inputStream, null)

            var name = ""
            var description = ""
            var version = ""
            var thumbnail = ""
            var thumbnails = emptyList<String>()
            var mainFile = "index.html"
            var background = ""
            var x: Int? = null
            var y: Int? = null
            var width: Int? = null
            var height: Int? = null
            var decentralized = false
            var softMapSides = false
            var minBridgeVersion: String? = null
            var contractVersion = ""
            val configurations = mutableListOf<ThemeConfig>()
            val displayModes = mutableListOf<ThemeDisplayMode>()

            var inConfigurations = false
            var inConfiguration = false
            var inAppDefaultPosition = false

            var configId = ""
            var configLabel = ""
            var configType = ""
            var configDefault = ""
            var configStateVar = ""
            var configOptions = ""
            var configGroup = ""
            var configOptionImages = ""
            var configDisabledWhen = ""

            var fuelMask = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(x = 0, y = 520, width = 380, height = 200)
            var batteryMask = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(x = 1540, y = 520, width = 380, height = 200)
            var speedMask = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(x = 0, y = 0, width = 600, height = 720)
            var infoMask = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(x = 1320, y = 0, width = 600, height = 720)
            var topCenterMask = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(x = 710, y = 0, width = 500, height = 67)
            var hasNativeMasks = false
            var turnByTurn: br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn? = null

            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                val eventType = parser.eventType
                val tagName = parser.name

                if (eventType == XmlPullParser.START_TAG) {
                    when (tagName) {
                        "name" -> name = parser.nextText()
                        "description" -> description = parser.nextText()
                        "version" -> version = parser.nextText()
                        "thumbnail" -> thumbnail = parser.nextText()
                        "thumbnails" -> thumbnails = parseThumbnailNames(parser.nextText())
                        "mainFile" -> mainFile = parser.nextText()
                        "background" -> background = parser.nextText().trim()
                        "AppDefaultPosition" -> inAppDefaultPosition = true
                        // Attributes, not child elements, on purpose: this parser matches bare
                        // tag names globally, so a <name> child here would overwrite the theme's
                        // own <name> and <width>/<height> would collide with AppDefaultPosition.
                        "DisplayMode" -> {
                            val modeName = parser.getAttributeValue(null, "name")?.trim().orEmpty()
                            val modeX = parser.getAttributeValue(null, "x")?.trim()?.toIntOrNull()
                            val modeY = parser.getAttributeValue(null, "y")?.trim()?.toIntOrNull()
                            val modeWidth = parser.getAttributeValue(null, "width")?.trim()?.toIntOrNull()
                            val modeHeight = parser.getAttributeValue(null, "height")?.trim()?.toIntOrNull()
                            if (modeName.isNotEmpty() && modeX != null && modeY != null && modeWidth != null && modeHeight != null) {
                                displayModes.add(ThemeDisplayMode(modeName, modeX, modeY, modeWidth, modeHeight))
                            } else {
                                Log.w(TAG, "Ignoring <DisplayMode> in $folderName: needs name, x, y, width and height attributes")
                            }
                        }
                        // Who draws the turn-by-turn card (docs/architecture/tbt-host-card.md).
                        // Attributes for the same reason as DisplayMode above.
                        "TurnByTurn" -> turnByTurn =
                            br.com.redesurftank.havalshisuku.models.ThemeTurnByTurn.fromAttributes(
                                owner = parser.getAttributeValue(null, "owner"),
                                x = parser.getAttributeValue(null, "x"),
                                y = parser.getAttributeValue(null, "y"),
                                scale = parser.getAttributeValue(null, "scale")
                            )
                        "fuelMask", "batteryMask", "speedMask", "infoMask", "topCenterMask" -> {
                            hasNativeMasks = true
                            val enabled = (parser.getAttributeValue(null, "enabled") ?: "true").trim().lowercase() == "true"
                            val image = parser.getAttributeValue(null, "image")?.trim().orEmpty()
                            val opacity = (parser.getAttributeValue(null, "opacity")?.toFloatOrNull() ?: 1.0f)
                                .coerceIn(0.0f, 1.0f)
                            val defaultX = when (tagName) { "batteryMask" -> 1540; "infoMask" -> 1320; "topCenterMask" -> 710; else -> 0 }
                            val defaultY = when (tagName) { "fuelMask", "batteryMask" -> 520; else -> 0 }
                            val defaultW = when (tagName) { "fuelMask", "batteryMask" -> 380; "topCenterMask" -> 500; else -> 600 }
                            val defaultH = when (tagName) { "fuelMask", "batteryMask" -> 200; "topCenterMask" -> 67; else -> 720 }
                            val maskX = (parser.getAttributeValue(null, "x")?.trim()?.toIntOrNull() ?: defaultX)
                                .coerceIn(0, 1919)
                            val maskY = (parser.getAttributeValue(null, "y")?.trim()?.toIntOrNull() ?: defaultY)
                                .coerceIn(0, 719)
                            val maskW = (parser.getAttributeValue(null, "width")?.trim()?.toIntOrNull() ?: defaultW)
                                .coerceIn(1, 1920 - maskX)
                            val maskH = (parser.getAttributeValue(null, "height")?.trim()?.toIntOrNull() ?: defaultH)
                                .coerceIn(1, 720 - maskY)
                            val spec = br.com.redesurftank.havalshisuku.models.NativeMaskSpec(enabled, image, maskX, maskY, maskW, maskH, opacity)
                            when (tagName) {
                                "fuelMask" -> fuelMask = spec
                                "batteryMask" -> batteryMask = spec
                                "speedMask" -> speedMask = spec
                                "infoMask" -> infoMask = spec
                                "topCenterMask" -> topCenterMask = spec
                            }
                        }
                        "x" -> if (inAppDefaultPosition) x = parser.nextText().toIntOrNull()
                        "y" -> if (inAppDefaultPosition) y = parser.nextText().toIntOrNull()
                        "width" -> if (inAppDefaultPosition) width = parser.nextText().toIntOrNull()
                        "height" -> if (inAppDefaultPosition) height = parser.nextText().toIntOrNull()
                        "decentralized" -> decentralized = parser.nextText().trim().lowercase() == "true"
                        "mapSides" -> softMapSides = parseSoftMapSides(parser.nextText())
                        "minBridgeVersion" -> minBridgeVersion = parser.nextText().trim()
                        "contractVersion" -> contractVersion = parser.nextText().trim()

                        "configurations" -> inConfigurations = true
                        "configuration" -> {
                            inConfiguration = true
                            configId = ""; configLabel = ""; configType = ""; configDefault = ""; configStateVar = ""; configOptions = ""; configGroup = ""; configOptionImages = ""; configDisabledWhen = ""
                        }
                        "id" -> if (inConfiguration) configId = parser.nextText().trim()
                        "label" -> if (inConfiguration) configLabel = parser.nextText().trim()
                        "type" -> if (inConfiguration) configType = parser.nextText().trim().lowercase()
                        "default" -> if (inConfiguration) configDefault = parser.nextText().trim()
                        "stateVariable" -> if (inConfiguration) configStateVar = parser.nextText().trim()
                        "options" -> if (inConfiguration) configOptions = parser.nextText().trim()
                        // Optional. Themes written before this existed simply omit it and
                        // land in the default "Geral" tab.
                        "group" -> if (inConfiguration) configGroup = parser.nextText().trim()
                        // Optional preview picture per option; see ThemeConfig.optionImages.
                        "optionImages" -> if (inConfiguration) configOptionImages = parser.nextText().trim()
                        // Optional "id=value" on another setting; see ThemeConfig.disabledWhen.
                        "disabledWhen" -> if (inConfiguration) configDisabledWhen = parser.nextText().trim()
                    }
                } else if (eventType == XmlPullParser.END_TAG) {
                    when (tagName) {
                        "AppDefaultPosition" -> inAppDefaultPosition = false
                        "configurations" -> inConfigurations = false
                        "configuration" -> {
                            inConfiguration = false
                            if (configId.isNotEmpty() && configStateVar.isNotEmpty()) {
                                val opts = if (configOptions.isNotEmpty()) configOptions.split(",").map { it.trim() } else emptyList()
                                val optImages = if (configOptionImages.isNotEmpty()) configOptionImages.split(",").map { it.trim() } else emptyList()
                                configurations.add(ThemeConfig(configId, configLabel, configType, configDefault, configStateVar, opts, configGroup, optImages, configDisabledWhen))
                            }
                        }
                    }
                }
            }

            if (name.isEmpty()) return null

            // Resolve thumbnail path
            val resolvedThumbnail = if (isLocal && !thumbnail.startsWith("http")) {
                File(File(themesDir, folderName), thumbnail).absolutePath
            } else {
                thumbnail
            }

            val resolvedThumbnails = if (isLocal) {
                thumbnails.map { File(File(themesDir, folderName), it).absolutePath }
            } else {
                thumbnails
            }

            val resolvedBackgroundAbs = if (isLocal && background.isNotEmpty()) {
                File(File(themesDir, folderName), background).takeIf { it.exists() }?.absolutePath ?: ""
            } else {
                ""
            }

            val resolvedContractVersion = contractVersion.ifBlank { "legacy" }

            val nativeMasksConfig = if (hasNativeMasks) {
                br.com.redesurftank.havalshisuku.models.NativeMaskConfig(fuelMask, batteryMask, speedMask, infoMask, topCenterMask)
            } else null

            return ThemeMetadata(
                name = name,
                description = description,
                version = version,
                thumbnailUrl = resolvedThumbnail,
                thumbnails = resolvedThumbnails,
                mainFile = mainFile,
                folderName = folderName,
                isLocal = isLocal,
                x = x,
                y = y,
                width = width,
                height = height,
                decentralized = decentralized,
                softMapSides = softMapSides,
                minBridgeVersion = minBridgeVersion,
                contractVersion = resolvedContractVersion,
                configurations = configurations,
                displayModes = displayModes,
                background = background,
                backgroundAbsolutePath = resolvedBackgroundAbs,
                nativeMasks = nativeMasksConfig,
                turnByTurn = turnByTurn
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing theme.xml in $folderName", e)
            return null
        } finally {
            inputStream.close()
        }
    }

    /**
     * Raised when the theme catalogue cannot be read. Carries a message meant for the
     * user: previously every failure here collapsed into an empty list, so a rate-limited
     * or timed-out refresh looked identical to "no themes available".
     */
    class ThemeFetchException(val userMessage: String, cause: Throwable? = null) :
            Exception(userMessage, cause)

    /**
     * Builds the production catalogue from two deliberately separate sources:
     * contract-v1 themes and the two immutable legacy Sport packages. A partial
     * source failure must not hide themes returned successfully by the other source.
     */
    suspend fun fetchPublishedThemes(): List<ThemeMetadata> {
        val results = mutableListOf<ThemeMetadata>()
        var successfulSources = 0
        var firstError: ThemeFetchException? = null

        try {
            results += fetchThemesFromGithub(THEME_REPO_URL)
            successfulSources++
        } catch (e: ThemeFetchException) {
            firstError = e
            Log.e(TAG, "Contract-v1 theme catalogue unavailable", e)
        }

        try {
            results += fetchThemesFromGithub(
                TRUSTED_LEGACY_SPORT_REPO_URL,
                TRUSTED_LEGACY_SPORT_METADATA.keys
            ).filter(::isTrustedLegacySportCatalogEntry)
            successfulSources++
        } catch (e: ThemeFetchException) {
            if (firstError == null) firstError = e
            Log.e(TAG, "Trusted legacy Sport catalogue unavailable", e)
        }

        if (successfulSources == 0) {
            throw firstError ?: ThemeFetchException("Falha ao consultar o catálogo de temas.")
        }

        return results.distinctBy { it.folderName.lowercase() }
    }

    suspend fun fetchThemesFromGithub(
        repoUrl: String,
        allowedFolderNames: Set<String>? = null
    ): List<ThemeMetadata> {
        return withContext(Dispatchers.IO) {
            try {
                val apiUrl = convertToGithubApiUrl(repoUrl)
                Log.i(TAG, "Fetching themes from API: $apiUrl")
                val normalizedAllowedFolders = allowedFolderNames?.map { it.lowercase() }?.toSet()

                val url = URL(apiUrl)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS

                if (conn.responseCode != 200) {
                    val errorBody = conn.errorStream?.bufferedReader()?.use { it.readText() }
                    Log.e(TAG, "Failed to fetch themes: ${conn.responseCode} - $errorBody")
                    throw ThemeFetchException(
                            when (conn.responseCode) {
                                // The API is called unauthenticated: 60 req/h per IP, and one
                                // refresh costs 1 + one request per theme folder.
                                403, 429 -> "Limite de consultas do GitHub atingido. Aguarde alguns minutos e tente de novo."
                                404 -> "Repositório de temas não encontrado."
                                in 500..599 -> "GitHub indisponível no momento (${conn.responseCode})."
                                else -> "GitHub respondeu ${conn.responseCode}."
                            }
                    )
                }

                val jsonString = conn.inputStream.bufferedReader().use { it.readText() }
                val array = JSONArray(jsonString)
                val results = mutableListOf<ThemeMetadata>()

                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    if (obj.getString("type") == "dir") {
                        val folderName = obj.getString("name")
                        if (normalizedAllowedFolders != null &&
                            folderName.lowercase() !in normalizedAllowedFolders
                        ) {
                            continue
                        }
                        val folderUrl = obj.getString("url")

                        // Fetch theme.xml for this folder
                        val metadata = fetchThemeMetadataFromGithub(folderUrl, folderName)
                        if (metadata != null) {
                            results.add(metadata)
                        }
                    }
                }
                results
            } catch (e: ThemeFetchException) {
                throw e
            } catch (e: SocketTimeoutException) {
                Log.e(TAG, "Timeout fetching themes from GitHub", e)
                throw ThemeFetchException(
                        "Tempo esgotado ao consultar o GitHub. Verifique a conexão do carro.", e)
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching themes from GitHub", e)
                throw ThemeFetchException(
                        "Falha ao consultar atualizações: ${e.message ?: e.javaClass.simpleName}", e)
            }
        }
    }

    private suspend fun fetchThemeMetadataFromGithub(folderApiUrl: String, folderName: String): ThemeMetadata? {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL(folderApiUrl)
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS

                if (conn.responseCode != 200) return@withContext null

                val jsonString = conn.inputStream.bufferedReader().use { it.readText() }
                val array = JSONArray(jsonString)
                var themeXmlDownloadUrl = ""

                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    if (obj.getString("name") == "theme.xml") {
                        themeXmlDownloadUrl = obj.getString("download_url")
                        break
                    }
                }

                if (themeXmlDownloadUrl.isEmpty()) return@withContext null

                // Fetch the theme.xml content
                val xmlUrl = URL(themeXmlDownloadUrl)
                val xmlConn = xmlUrl.openConnection() as HttpURLConnection
                xmlConn.connectTimeout = CONNECT_TIMEOUT_MS
                xmlConn.readTimeout = READ_TIMEOUT_MS
                val metadata = parseThemeXml(xmlConn.inputStream, folderName, false)

                if (metadata != null) {
                    // Resolve relative thumbnail URL to absolute GitHub raw URL if needed
                    val resolvedThumbnail = if (!metadata.thumbnailUrl.startsWith("http")) {
                        // Assuming thumbnail is in the same folder
                        themeXmlDownloadUrl.replace("theme.xml", metadata.thumbnailUrl)
                    } else {
                        metadata.thumbnailUrl
                    }

                    // Only pictures the folder really has, straight from its listing.
                    val downloadUrls = (0 until array.length()).map { array.getJSONObject(it) }
                        .associate { it.getString("name") to it.optString("download_url", "") }
                    val resolvedThumbnails = metadata.thumbnails.mapNotNull { name ->
                        downloadUrls[name]?.takeIf { it.startsWith("https://") }
                    }

                    var mainFileSha = ""
                    var mainFileSize = 0L
                    val mainFileName = metadata.mainFile.ifEmpty { "index.html" }

                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        if (obj.getString("name") == mainFileName) {
                            mainFileSha = obj.optString("sha", "")
                            mainFileSize = obj.optLong("size", 0L)
                            break
                        }
                    }

                    return@withContext metadata.copy(
                        thumbnailUrl = resolvedThumbnail,
                        thumbnails = resolvedThumbnails,
                        remoteSha = mainFileSha,
                        remoteSize = mainFileSize
                    )
                }
                null
            } catch (e: Exception) {
                Log.e(TAG, "Error fetching metadata for $folderName", e)
                null
            }
        }
    }

    fun isEmbeddedDifferent(remoteSha: String?, remoteSize: Long?): Boolean {
        if (remoteSha.isNullOrEmpty() || remoteSize == null || remoteSize <= 0) return false
        return try {
            val inputStream = context.resources.openRawResource(br.com.redesurftank.havalshisuku.R.raw.app)
            val bytes = inputStream.readBytes()
            val localSize = bytes.size.toLong()
            if (localSize != remoteSize) {
                Log.d("ThemeManager", "Embedded size ($localSize) differs from remote ($remoteSize)")
                return true
            }

            // Calculate Git SHA-1 of local bytes: SHA-1("blob " + size + "\0" + content)
            val header = "blob $localSize\u0000".toByteArray(Charsets.UTF_8)
            val gitBytes = ByteArray(header.size + bytes.size)
            System.arraycopy(header, 0, gitBytes, 0, header.size)
            System.arraycopy(bytes, 0, gitBytes, header.size, bytes.size)

            val messageDigest = java.security.MessageDigest.getInstance("SHA-1")
            val hashBytes = messageDigest.digest(gitBytes)
            val localSha = hashBytes.joinToString("") { "%02x".format(it) }

            val matches = localSha.equals(remoteSha, ignoreCase = true)
            Log.d("ThemeManager", "Embedded SHA-1: $localSha, Remote SHA-1: $remoteSha. Matches: $matches")
            !matches
        } catch (e: Exception) {
            Log.e("ThemeManager", "Error comparing embedded app with remote", e)
            false
        }
    }

    data class GithubRepoInfo(
        val owner: String,
        val repo: String,
        val branch: String,
        val path: String
    )

    fun parseGithubUrl(webUrl: String): GithubRepoInfo? {
        var url = webUrl.trim()
        if (url.endsWith("/")) url = url.substring(0, url.length - 1)
        if (!url.startsWith("https://github.com/")) return null

        val parts = url.replace("https://github.com/", "").split("/")
        if (parts.size < 2) return null

        val owner = parts[0]
        val repo = parts[1]

        var branch = "main"
        var path = ""

        if (parts.size >= 5 && parts[2] == "tree") {
            if (parts.size >= 6 && (parts[3] == "feature" || parts[3] == "fix" || parts[3] == "release")) {
                branch = "${parts[3]}/${parts[4]}"
                path = parts.subList(5, parts.size).joinToString("/")
            } else {
                branch = parts[3]
                path = parts.subList(4, parts.size).joinToString("/")
            }
        }

        return GithubRepoInfo(owner, repo, branch, path)
    }

    private fun convertToGithubApiUrl(webUrl: String): String {
        val info = parseGithubUrl(webUrl) ?: return webUrl
        return if (info.path.isNotEmpty()) {
            "https://api.github.com/repos/${info.owner}/${info.repo}/contents/${info.path}?ref=${info.branch}"
        } else {
            "https://api.github.com/repos/${info.owner}/${info.repo}/contents?ref=${info.branch}"
        }
    }

    suspend fun downloadTheme(metadata: ThemeMetadata): Boolean {
        return withContext(Dispatchers.IO) {
            val destDir = resolveThemeDirectory(metadata.folderName)
                ?: return@withContext false
            val stagingDir = File(
                themesDir,
                ".staging-${metadata.folderName}-${System.nanoTime()}"
            )
            val backupDir = File(
                themesDir,
                ".backup-${metadata.folderName}-${System.nanoTime()}"
            )
            try {
                if (!stagingDir.mkdirs()) return@withContext false

                // Read preference for custom theme repo or use defaults
                val sharedPrefs = context.getSharedPreferences("MainPrefs", Context.MODE_PRIVATE)
                val customUrl = sharedPrefs.getString("customThemeRepoUrlProd", null)
                val repoUrl = if (!customUrl.isNullOrBlank()) {
                    customUrl
                } else {
                    defaultRepositoryUrlFor(metadata)
                }

                val info = parseGithubUrl(repoUrl)
                val apiUrl = if (info != null) {
                    val fullPath = if (info.path.isNotEmpty()) "${info.path}/${metadata.folderName}" else metadata.folderName
                    "https://api.github.com/repos/${info.owner}/${info.repo}/contents/$fullPath?ref=${info.branch}"
                } else {
                    "https://api.github.com/repos/bobaoapae/haval-app-tool-multimidia/contents/cluster-widgets/Themes/v1.0/${metadata.folderName}?ref=preview"
                }

                Log.d(TAG, "Downloading theme from API: $apiUrl")
                val url = URL(apiUrl)
                val conn = url.openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github.v3+json")
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS

                if (conn.responseCode != 200) {
                    Log.e(TAG, "Download failed with status: ${conn.responseCode}")
                    return@withContext false
                }

                val jsonString = conn.inputStream.bufferedReader().use { it.readText() }
                val array = JSONArray(jsonString)
                if (array.length() == 0 || array.length() > MAX_THEME_FILES) {
                    Log.e(TAG, "Theme package has invalid file count: ${array.length()}")
                    return@withContext false
                }

                var totalBytes = 0L
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    if (obj.optString("type") != "file") {
                        Log.e(TAG, "Nested/non-file theme entry is not supported: ${obj.optString("name")}")
                        return@withContext false
                    }
                    val fileName = obj.getString("name")
                    val downloadUrl = obj.getString("download_url")
                    val declaredSize = obj.optLong("size", -1L)
                    if (File(fileName).name != fileName ||
                        fileName.startsWith('.') ||
                        declaredSize !in 0L..MAX_THEME_FILE_BYTES ||
                        !downloadUrl.startsWith("https://raw.githubusercontent.com/")
                    ) {
                        Log.e(TAG, "Rejected unsafe theme entry: $fileName")
                        return@withContext false
                    }
                    totalBytes += declaredSize
                    if (totalBytes > MAX_THEME_TOTAL_BYTES) {
                        Log.e(TAG, "Theme package exceeds total size limit")
                        return@withContext false
                    }

                    val destFile = File(stagingDir, fileName)
                    val fileUrl = URL(downloadUrl)
                    val fileConn = fileUrl.openConnection() as HttpURLConnection
                    fileConn.connectTimeout = CONNECT_TIMEOUT_MS
                    fileConn.readTimeout = READ_TIMEOUT_MS
                    if (fileConn.responseCode != 200) {
                        Log.e(TAG, "Theme file download failed: $fileName status=${fileConn.responseCode}")
                        return@withContext false
                    }
                    BufferedInputStream(fileConn.inputStream).use { input ->
                        FileOutputStream(destFile).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var written = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                written += count
                                if (written > MAX_THEME_FILE_BYTES) {
                                    throw IllegalStateException("Theme file exceeds size limit: $fileName")
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                }

                val stagedXml = File(stagingDir, "theme.xml")
                if (!stagedXml.isFile) {
                    Log.e(TAG, "Downloaded theme has no theme.xml")
                    return@withContext false
                }
                val stagedMetadata = parseThemeXml(
                    stagedXml.inputStream(),
                    metadata.folderName,
                    true
                ) ?: return@withContext false
                val isCompatibleContractTheme =
                    isContractCompatible(stagedMetadata.contractVersion) &&
                        CompatTranslationLayer.isBridgeVersionSupported(stagedMetadata.minBridgeVersion)
                val expectedLegacyFiles =
                    TRUSTED_LEGACY_SPORT_HASHES[stagedMetadata.folderName.lowercase()]
                val isTrustedLegacySportPackage =
                    isTrustedLegacySportCatalogEntry(stagedMetadata) &&
                        expectedLegacyFiles != null &&
                        hasTrustedLegacySportFiles(stagingDir, expectedLegacyFiles)
                if (!isCompatibleContractTheme && !isTrustedLegacySportPackage) {
                    Log.e(TAG, "Downloaded theme is incompatible with the active contract/bridge")
                    return@withContext false
                }
                val stagedRoot = stagingDir.canonicalFile
                val stagedMain = File(
                    stagedRoot,
                    stagedMetadata.mainFile.ifBlank { "index.html" }
                ).canonicalFile
                if (stagedMain.parentFile != stagedRoot || !stagedMain.isFile) {
                    Log.e(TAG, "Downloaded theme mainFile is missing or escapes its package")
                    return@withContext false
                }

                if (destDir.exists() && !destDir.renameTo(backupDir)) {
                    Log.e(TAG, "Unable to stage current theme for atomic replacement")
                    return@withContext false
                }
                if (!stagingDir.renameTo(destDir)) {
                    if (backupDir.exists()) backupDir.renameTo(destDir)
                    Log.e(TAG, "Unable to atomically activate downloaded theme")
                    return@withContext false
                }
                if (backupDir.exists()) backupDir.deleteRecursively()
                true
            } catch (e: Exception) {
                Log.e(TAG, "Error downloading theme: ${metadata.name}", e)
                false
            } finally {
                if (stagingDir.exists()) stagingDir.deleteRecursively()
            }
        }
    }

    fun getThemeFile(folderName: String, filename: String): File? {
        val themeDir = resolveThemeDirectory(folderName) ?: return null
        if (filename.isBlank()) return null
        val file = File(themeDir, filename).canonicalFile
        val allowedPrefix = themeDir.canonicalPath + File.separator
        return if (file.isFile && file.canonicalPath.startsWith(allowedPrefix)) file else null
    }

    /**
     * Resolve the active virtual-cluster theme's background image file, if any.
     * [relativeHint] is an optional relative path (e.g. car-bg.png) from prefs or the bridge.
     */
    fun getActiveThemeBackgroundFile(relativeHint: String? = null): File? {
        val prefs = App.getDeviceProtectedContext()
            .getSharedPreferences("haval_prefs", Context.MODE_PRIVATE)
        val folder = prefs.getString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, "")
            ?.takeIf { it.isNotBlank() && !it.equals("Default", ignoreCase = true) }
            ?: return null

        val meta = getThemeMetadata(folder)
        val relative = relativeHint?.takeIf { it.isNotBlank() }
            ?: meta?.background?.takeIf { it.isNotBlank() }
            ?: return null

        // Allow only relative paths inside the theme folder (no path traversal)
        val safeName = relative
            .replace('\\', '/')
            .removePrefix("./")
            .substringAfterLast('/') // flatten nested hints to basename if needed
        if (safeName.isBlank() || safeName.contains("..")) return null

        // Prefer exact relative path first, then basename fallback
        getThemeFile(folder, relative.replace('\\', '/').removePrefix("./"))?.let { return it }
        return getThemeFile(folder, safeName)
    }

    fun getThemeBackgroundAbsolutePath(folderName: String): String {
        if (folderName.isBlank() || folderName.equals("Default", ignoreCase = true)) return ""
        val meta = getThemeMetadata(folderName) ?: return ""
        return meta.backgroundAbsolutePath
    }

    fun isNewerVersion(current: String, remote: String): Boolean {
        if (current == remote) return false
        val currentParts = current.split(".").mapNotNull { it.toIntOrNull() }
        val remoteParts = remote.split(".").mapNotNull { it.toIntOrNull() }

        for (i in 0 until maxOf(currentParts.size, remoteParts.size)) {
            val c = currentParts.getOrElse(i) { 0 }
            val r = remoteParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (c > r) return false
        }
        return false
    }

    fun deleteTheme(folderName: String): Boolean {
        val dir = File(themesDir, folderName)
        return if (dir.exists()) dir.deleteRecursively() else false
    }
}
