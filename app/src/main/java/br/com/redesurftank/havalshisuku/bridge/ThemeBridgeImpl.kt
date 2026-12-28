package br.com.redesurftank.havalshisuku.bridge

import android.webkit.JavascriptInterface
import br.com.redesurftank.havalshisuku.utils.ClusterSpeedPolicy
import br.com.redesurftank.havalshisuku.models.CarConstants
import br.com.redesurftank.havalshisuku.diagnostics.speed.VehicleSpeed
import android.util.Log
import br.com.redesurftank.App
import br.com.redesurftank.havalshisuku.managers.ServiceManager
import br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher
import br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
import br.com.redesurftank.havalshisuku.managers.AndroidAutoTelemetryKeys
import br.com.redesurftank.havalshisuku.services.BottomBarService
import org.json.JSONArray
import org.json.JSONObject

class ThemeBridgeImpl(private val context: IBridgeContext) {
    private val TAG = "ThemeBridgeImpl"

    private val writableCarKeys = setOf(
        "car.drive_setting.esp_enable",
        "car.ev_setting.power_model_config",
        "car.ev_setting.power_reserve_config",
        "car.ev_setting.charge_soc_target_config",
        "car.drive_setting.drive_mode",
        "car.drive_setting.steering_wheel_assist_mode",
        "car.ev_setting.energy_recovery_level",
        "car.ev.setting.pedal_control_enable",
        "car.hvac.power_mode",
        "car.hvac.fan_speed",
        "car.hvac.driver_temperature",
        "car.hvac.cycle_mode",
        "car.hvac.auto_enable",
        "car.hvac.anion_enable",
        // Climate popup in com.havalh6.viewer (docs/climate-card there).
        "car.hvac.pass_temperature",
        "car.hvac.blower_mode",
        "car.hvac.sync_enable",
        "car.hvac.ac_enable",
        "car.hvac.front_defrost_enable",
        "car.hvac.rear_defrost_enable",
        "car.hvac.aqs_enable",
        "car.hvac.heating_enable",
        "car.hvac.setting.comfort_curve",
        "car.hvac.setting.auto_defrost_enable",
        "car.hvac.setting.limit_enable",
        "car.comfort_setting.driver_seat_ventilation_level",
        "car.comfort_setting.passenger_seat_ventilation_level"
    )

    private val readableContractKeys: Set<String> by lazy {
        val keys = mutableSetOf<String>()
        val available = JSONArray(getAvailableKeys())
        for (index in 0 until available.length()) {
            keys.add(available.getString(index))
        }
        keys
    }

    @JavascriptInterface
    fun heartbeat() {
        context.updateHeartbeat()
    }

    @JavascriptInterface
    fun setWarningActive(isActive: Boolean) {
        context.updateWarningUI(isActive)
    }

    @JavascriptInterface
    fun setAppDefaultDimensions(x: Int, y: Int, width: Int, height: Int) {
        val safeX = x.coerceIn(0, 1919)
        val safeY = y.coerceIn(0, 719)
        val safeWidth = width.coerceIn(1, 1920 - safeX)
        val safeHeight = height.coerceIn(1, 720 - safeY)
        val next = intArrayOf(safeX, safeY, safeWidth, safeHeight)
        // Themes call this from render() on every state tick. Same rect must be a
        // no-op: refreshDisplayBounds used to clear lastAppliedConfigs and kick
        // resizeApp → APP_GEOMETRY_CHANGED → appInDash push → render → here again,
        // which buried D3 apps under the native mask and starved Shizuku.
        val prev = DisplayAppLauncher.dynamicThemeBounds
        if (prev != null &&
            prev.size == 4 &&
            prev[0] == next[0] &&
            prev[1] == next[1] &&
            prev[2] == next[2] &&
            prev[3] == next[3]
        ) {
            return
        }
        Log.w(
            TAG,
            "setAppDefaultDimensions requested=($x,$y ${width}x$height) " +
                "applied=($safeX,$safeY ${safeWidth}x$safeHeight)"
        )
        DisplayAppLauncher.dynamicThemeBounds = next
        context.refreshDisplayBounds()
        br.com.redesurftank.havalshisuku.projectors.AaClusterVideoHost.refreshWindow()
    }

    @JavascriptInterface
    fun setNativeMaskState(maskName: String, visible: Boolean) {
        if (maskName.lowercase() !in setOf("fuel", "battery", "speed", "info", "topcenter")) {
            Log.w(TAG, "Blocked unknown native mask name: $maskName")
            return
        }
        Log.d(TAG, "setNativeMaskState: maskName=$maskName visible=$visible")
        context.setNativeMaskState(maskName, visible)
    }

    @JavascriptInterface
    fun setNativeMasksConfig(jsonConfig: String) {
        Log.d(TAG, "setNativeMasksConfig: json=$jsonConfig")
        context.setNativeMasksConfig(jsonConfig)
    }

    @JavascriptInterface
    fun saveSetting(key: String, value: String) {
        if (key == "display" ||
            key == br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CURRENT_CLUSTER_DISPLAY.key
        ) {
            context.saveClusterDisplay(value)
        } else {
            Log.w(TAG, "Blocked unsupported cluster setting: $key")
        }
    }

    @JavascriptInterface
    fun updateCarData(key: String, value: String) {
        if (key == "display") {
            context.saveClusterDisplay(value)
            return
        }
        val canonicalKey = BridgeContractTranslator.translateThemeKeyToCanonical(key)
        if (canonicalKey !in writableCarKeys) {
            Log.w(TAG, "Blocked theme write to non-allowlisted vehicle key: $key")
            return
        }
        ServiceManager.getInstance().updateData(canonicalKey, value.take(64))
    }

    @JavascriptInterface
    fun triggerSystemAction(action: String) {
        triggerSystemAction(action, "")
    }

    @JavascriptInterface
    fun triggerSystemAction(action: String, payload: String) {
        Log.d(TAG, "triggerSystemAction action=$action payload=$payload")
        when (action) {
            "CANCEL_MAX_AC" -> ServiceManager.getInstance().cancelMaxAcMode()
            "TRIGGER_AVM_CAMERA" -> {
                // fromKey matches the key ("open_avm_once"); the enum name never matched, so this did nothing
                // (found 2026-12-12). Button 0 has no per-button view, so the car keeps its own view.
                ServiceManager.getInstance().handleSteeringWheelCustomButton(
                    br.com.redesurftank.havalshisuku.models.SteeringWheelCustomActionType.OPEN_AVM_ONCE.key,
                    0
                )
            }
            "DISMISS_WARNINGS" -> {
                context.dismissWarnings()
            }
            "RESET_DRIVE_INFO" -> {
                ServiceManager.getInstance().resetDriveInfo()
            }
            // The same choice as the bottom bar's phone tile: CarPlay, Android Auto, or the phone connection screen.
            "OPEN_PROJECTION" -> {
                context.runOnUiThread {
                    if (!context.isWarningActive) {
                        br.com.redesurftank.havalshisuku.ui.components.openLinkedProjection(App.getContext())
                    }
                }
            }
            "MEDIA_CONTROL" -> {
                val theme = context.preferences.getString(
                    br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key,
                    ""
                )
                if (!theme.equals("VectorGT", ignoreCase = true) ||
                    "app.media.state" !in context.subscribedKeys
                ) return
                context.runOnUiThread {
                    if (!context.isWarningActive) {
                        when (payload) {
                            "VectorGT:previous" -> BottomBarService.skipCurrentMediaPrevious()
                            "VectorGT:next" -> BottomBarService.skipCurrentMediaNext()
                            "VectorGT:toggle" -> BottomBarService.toggleCurrentMediaPlayback()
                        }
                    }
                }
            }
            "PHONE_CONTROL" -> {
                Log.i(TAG, "Phone action: $payload")
            }
            else -> {
                Log.w(TAG, "Blocked unsupported theme system action: $action")
            }
        }
    }

    @JavascriptInterface
    fun savePreference(key: String, value: String) {
        val safeKey = key.trim()
        if (!safeKey.matches(Regex("[A-Za-z0-9_.-]{1,80}"))) {
            Log.w(TAG, "Blocked invalid theme preference key")
            return
        }
        val activeCustomTheme = context.preferences.getString(
            br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key,
            ""
        ).orEmpty()
        val activeTheme = activeCustomTheme.ifBlank { "Default" }
        val scopedKey = "theme_config_${activeTheme}_$safeKey"
        context.preferences.edit().putString(scopedKey, value.take(4096)).apply()
    }

    /**
     * Theme → native bridge: set the Display-1 cluster wallpaper.
     *
     * Types:
     *  - "THEME"      value = relative path inside the active theme package (e.g. "car-bg.png");
     *                 empty value uses `<background>` from theme.xml
     *  - "PRESET"     value = asset filename under assets/backgrounds/
     *  - "IMAGE_URL"  value = http(s) URL
     *  - "FILE"       value = absolute filesystem path
     *  - "COLOR"      value = cor sólida com vinheta opcional, ex. "#101820|V45"
     *  - "WEB_URL"    value = page URL rendered in a WebView
     *
     * Enables custom background automatically. Safe no-op when type is blank.
     */
    @JavascriptInterface
    fun setClusterBackground(type: String, value: String) {
        val normalizedType = type.trim().uppercase().ifBlank { "THEME" }
        val normalizedValue = value.trim()
        if (normalizedType != "THEME" || !isSafeThemeRelativePath(normalizedValue)) {
            Log.w(TAG, "Blocked theme background request type=$normalizedType value=$normalizedValue")
            return
        }
        Log.d(TAG, "setClusterBackground type=$normalizedType value=$normalizedValue")
        try {
            context.preferences.edit()
                .putBoolean(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key, true)
                .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key, normalizedType)
                .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key, normalizedValue)
                .apply()
        } catch (e: Exception) {
            Log.e(TAG, "setClusterBackground failed", e)
        }
    }

    /**
     * Convenience: announce the theme package's wallpaper path without changing
     * the user's selected mode. Only applies when mode is THEME (or unset).
     */
    @JavascriptInterface
    fun setThemeBackground(relativePath: String) {
        val path = relativePath.trim()
        if (!isSafeThemeRelativePath(path)) return
        Log.d(TAG, "setThemeBackground path=$path")
        try {
            val prefs = context.preferences
            val currentType = prefs.getString(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key,
                "THEME"
            ) ?: "THEME"
            // Always remember the theme-declared path as value when in THEME mode
            if (currentType.equals("THEME", ignoreCase = true)) {
                prefs.edit()
                    .putBoolean(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key, true)
                    .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key, "THEME")
                    .putString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key, path)
                    .apply()
            }
        } catch (e: Exception) {
            Log.e(TAG, "setThemeBackground failed", e)
        }
    }

    /**
     * Theme → native: where the Display-1 wallpaper comes from, so a theme can repaint a
     * slice of it from display 3.
     *
     * The cluster panel composites display 1 *under* the car's own fuel/battery gauge
     * layer and display 3 (this WebView) *over* it, so the theme's opaque bottom bar is
     * what hides those native gauges today — take the bar away and they show through.
     * Redrawing the wallpaper's own bottom strip over them, from display 3 where we
     * outrank them, hides the gauges again without putting the black bar back.
     *
     * Returns a JSON object, or `{}` when there is no still image to slice (background
     * disabled, or a live WEB_URL page) and the theme should keep its solid bar:
     *
     *     {"kind":"IMAGE","url":"file:///…/car-bg.png"}
     *     {"kind":"COLOR","color":"#101820","vignette":45}
     *
     * An IMAGE must be painted into a 1920x720 box with `background-size: cover` and
     * `background-position: center`, then clipped. That is exactly the CENTER_CROP fit
     * InstrumentProjector's ImageView applies, so the copy lines up with display 1 pixel
     * for pixel — which is the whole trick: the slice is invisible everywhere except
     * where it covers something that was drawn on top of the wallpaper.
     *
     * Whether the wallpaper is what is actually behind the strip is the caller's call:
     * while an app or a projection owns display 1 it is showing that app, not this. The
     * theme already tracks that, and asking here would cost a task-list shell-out on
     * every render.
     */
    // Themes poll this on render, and resolving a THEME wallpaper re-parses the active
    // theme.xml off disk — too expensive to repeat per wheel press on the cluster's UI
    // thread. The three preferences below are the entire input, and reading them is
    // in-memory, so cache the answer against them.
    private var backdropCacheKey: String? = null
    private var backdropCacheValue: String = "{}"

    @JavascriptInterface
    fun getClusterBackdropSource(): String {
        return try {
            val prefs = context.preferences
            val enabled = prefs.getBoolean(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ENABLE_CUSTOM_BACKGROUND_D1.key,
                true
            )
            val type = (prefs.getString(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_TYPE_D1.key,
                "THEME"
            ) ?: "THEME").trim().uppercase()
            val value = (prefs.getString(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.CUSTOM_BACKGROUND_VALUE_D1.key,
                ""
            ) ?: "").trim()
            // The active theme decides which folder a THEME wallpaper resolves in.
            val theme = prefs.getString(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key,
                ""
            ) ?: ""

            val cacheKey = "$enabled|$type|$value|$theme"
            if (cacheKey != backdropCacheKey) {
                backdropCacheValue = resolveClusterBackdropSource(enabled, type, value)
                backdropCacheKey = cacheKey
            }
            backdropCacheValue
        } catch (e: Exception) {
            Log.e(TAG, "getClusterBackdropSource failed", e)
            "{}"
        }
    }

    private fun resolveClusterBackdropSource(enabled: Boolean, type: String, value: String): String {
        return try {
            if (!enabled) return "{}"
            val json = JSONObject()

            when (type) {
                "THEME" -> {
                    val file = br.com.redesurftank.havalshisuku.managers.ThemeManager
                        .getInstance(App.getContext())
                        .getActiveThemeBackgroundFile(value.ifBlank { null })
                        ?: return "{}"
                    json.put("kind", "IMAGE").put("url", "file://${file.absolutePath}")
                }
                "FILE" -> {
                    val file = java.io.File(value)
                    if (value.isEmpty() || !file.exists()) return "{}"
                    json.put("kind", "IMAGE").put("url", "file://${file.absolutePath}")
                }
                "PRESET" -> {
                    if (value.isEmpty()) return "{}"
                    json.put("kind", "IMAGE").put("url", "file:///android_asset/backgrounds/$value")
                }
                "IMAGE_URL" -> {
                    if (value.isEmpty()) return "{}"
                    json.put("kind", "IMAGE").put("url", value)
                }
                br.com.redesurftank.havalshisuku.models.SolidBackgroundSpec.TYPE -> {
                    val spec = br.com.redesurftank.havalshisuku.models.SolidBackgroundSpec.parse(value)
                        ?: return "{}"
                    json.put("kind", "COLOR")
                        .put("color", "#%06X".format(spec.color and 0x00FFFFFF))
                        .put("vignette", spec.vignette)
                }
                // WEB_URL renders a live page, so there is no still image to slice.
                else -> return "{}"
            }
            json.toString()
        } catch (e: Exception) {
            Log.e(TAG, "resolveClusterBackdropSource failed for type=$type", e)
            "{}"
        }
    }

    /**
     * Optional additive bridge API (1.0.3): who draws the turn-by-turn card on this page,
     * `{"v":1,"owner":"host"|"theme"|"none","enabled":bool}`. A theme that declares
     * `<TurnByTurn owner="host"/>` mounts its own card only when this method is missing.
     * See docs/architecture/tbt-host-card.md.
     */
    @JavascriptInterface
    fun getTurnByTurnHost(): String = context.turnByTurnHostJson()

    /** Optional additive bridge API: persisted UI focus only, never HVAC commands. */
    @JavascriptInterface
    fun getClusterAcFocus(): String = ClusterAcFocusPreference.read {
        context.preferences.getString(
            br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.LAST_CLUSTER_AC_CONFIG.key,
            null
        )
    }

    @JavascriptInterface
    fun saveClusterAcFocus(focus: String?): Boolean = ClusterAcFocusPreference.save(focus) { stored ->
        context.preferences.edit().putString(
            br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.LAST_CLUSTER_AC_CONFIG.key,
            stored
        ).apply()
    }

    @JavascriptInterface
    fun getPreference(key: String, defaultValue: String): String {
        if (key in ClusterSpeedPolicy.RETIRED_PREFERENCES) return defaultValue
        // Must match the identifier ThemeSettingsDialog scopes its saves with
        // (theme.folderName, e.g. "minimalist"), NOT VIRTUAL_CLUSTER_THEME
        // (theme.name display label, e.g. "Minimalist") — those differ in case
        // for every non-Default theme, so scoped config lookups always missed.
        val activeCustomTheme = context.preferences.getString(br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, "") ?: ""
        val activeTheme = activeCustomTheme.ifBlank { "Default" }
        val scopedKey = "theme_config_${activeTheme}_$key"

        // Transparent theme-scoped lookup fallback
        if (context.preferences.contains(scopedKey)) {
            val result = context.preferences.getString(scopedKey, defaultValue) ?: defaultValue
            Log.w(TAG, "getPreference: key=$key scopedKey=$scopedKey (HIT) -> $result")
            return result
        }
        Log.w(TAG, "getPreference: key=$key scopedKey=$scopedKey (MISS, activeCustomTheme='$activeCustomTheme') -> unscoped fallback")
        return context.preferences.getString(key, defaultValue) ?: defaultValue
    }

    /**
     * Per-display-mode app bounds declared by the active theme's theme.xml, as
     * `[{"name":"Mapa","x":0,"y":0,"width":1920,"height":720}, ...]`.
     *
     * The theme cannot read its own theme.xml at runtime: the built-in Default is
     * served from res/raw with no sibling file to fetch. Returns `[]` when the
     * theme declares no <DisplayModes>, which means "use AppDefaultPosition".
     */
    @JavascriptInterface
    fun getThemeDisplayModes(): String {
        return try {
            val activeCustomTheme = context.preferences.getString(
                br.com.redesurftank.havalshisuku.models.SharedPreferencesKeys.ACTIVE_CUSTOM_THEME.key, ""
            ) ?: ""
            val themeManager = br.com.redesurftank.havalshisuku.managers.ThemeManager.getInstance(App.getContext())
            val metadata = if (activeCustomTheme.isBlank()) {
                themeManager.getEmbeddedDefaultTheme()
            } else {
                themeManager.getThemeMetadata(activeCustomTheme) ?: themeManager.getEmbeddedDefaultTheme()
            }
            val array = JSONArray()
            metadata.displayModes.forEach { mode ->
                array.put(
                    JSONObject()
                        .put("name", mode.name)
                        .put("x", mode.x)
                        .put("y", mode.y)
                        .put("width", mode.width)
                        .put("height", mode.height)
                )
            }
            Log.d(TAG, "getThemeDisplayModes: theme='${activeCustomTheme.ifBlank { "Default" }}' -> $array")
            array.toString()
        } catch (e: Exception) {
            Log.e(TAG, "getThemeDisplayModes failed", e)
            "[]"
        }
    }

    @JavascriptInterface
    fun subscribe(keysJson: String) {
        try {
            val jsonArray = JSONArray(keysJson)
            val keysToMonitor = mutableListOf<String>()
            val pendingInitialVehicleKeys = mutableListOf<Pair<String, String>>()
            var subscriptionsChanged = false
            val serviceManager = ServiceManager.getInstance()
            for (i in 0 until jsonArray.length()) {
                val rawKey = jsonArray.getString(i)
                val canonicalKey = BridgeContractTranslator.translateThemeKeyToCanonical(rawKey)
                if (!isReadableContractKey(canonicalKey)) {
                    Log.w(TAG, "Blocked subscription to undeclared theme key: $rawKey")
                    continue
                }
                subscriptionsChanged = context.subscribedKeys.add(rawKey) || subscriptionsChanged

                if (canonicalKey == "warningActive") {
                    pushValueToTheme(rawKey, context.isWarningActive.toString())
                } else if (canonicalKey == "warningDismissed") {
                    pushValueToTheme(rawKey, context.isWarningDismissed.toString())
                } else if (canonicalKey in ThemeTelemetryKeys.tirePressureKeys) {
                    context.getExtendedTelemetryValue(canonicalKey)?.let { currentValue ->
                        pushValueToTheme(rawKey, currentValue)
                    }
                } else if (canonicalKey.startsWith("app.preferences.")) {
                    // Initial value already delivered via getPreference() at theme init
                    // (see ThemeBridgeAdapter.bindThemeSetting). VirtualTelemetryManager has
                    // no notion of scoped preferences, so pushing its value here (always "")
                    // would clobber the correct value with an empty string right after load —
                    // this is only registering for future PreferencePushListener pushes.
                } else if (canonicalKey.startsWith("app.")) {
                    val virtualVal = readAppTelemetry(canonicalKey)
                    pushValueToTheme(rawKey, virtualVal)
                } else {
                    keysToMonitor.add(canonicalKey)
                    val currentValue = serviceManager.getData(canonicalKey)
                    if (currentValue != null) {
                        pushValueToTheme(rawKey, currentValue)
                    } else {
                        pendingInitialVehicleKeys.add(rawKey to canonicalKey)
                    }
                }
            }
            if (keysToMonitor.isNotEmpty()) {
                serviceManager.ensureKeysMonitored(keysToMonitor)
                pendingInitialVehicleKeys.forEach { (rawKey, canonicalKey) ->
                    serviceManager.getData(canonicalKey)?.let { currentValue ->
                        pushValueToTheme(rawKey, currentValue)
                    }
                }
            }
            if (subscriptionsChanged) context.onThemeSubscriptionsChanged()
            Log.d(TAG, "Subscribed to keys: $keysJson")
        } catch (e: Exception) {
            Log.e(TAG, "subscribe failed: $keysJson", e)
        }
    }

    @JavascriptInterface
    fun unsubscribe(keysJson: String) {
        try {
            val jsonArray = JSONArray(keysJson)
            var subscriptionsChanged = false
            for (i in 0 until jsonArray.length()) {
                val key = jsonArray.getString(i)
                subscriptionsChanged = context.subscribedKeys.remove(key) || subscriptionsChanged
            }
            if (subscriptionsChanged) context.onThemeSubscriptionsChanged()
            Log.d(TAG, "Unsubscribed from keys: $keysJson")
        } catch (e: Exception) {
            Log.e(TAG, "unsubscribe failed: $keysJson", e)
        }
    }

    @JavascriptInterface
    fun getCarData(key: String): String {
        val canonicalKey = BridgeContractTranslator.translateThemeKeyToCanonical(key)
        if (!isReadableContractKey(canonicalKey)) {
            Log.w(TAG, "Blocked read of undeclared theme key: $key")
            return ""
        }
        if (canonicalKey == "warningActive") {
            return context.isWarningActive.toString()
        }
        if (canonicalKey == "warningDismissed") {
            return context.isWarningDismissed.toString()
        }
        if (canonicalKey in ThemeTelemetryKeys.tirePressureKeys) {
            return context.getExtendedTelemetryValue(canonicalKey).orEmpty()
        }
        if (canonicalKey.startsWith("app.")) {
            return readAppTelemetry(canonicalKey)
        }
        return forTheme(canonicalKey, ServiceManager.getInstance().getData(canonicalKey) ?: "")
    }

    /**
     * Theme → native: show or hide the car camera on display 3 (additive, bridge 1.0.4).
     * [view] is `birdseye` (the 360 top view), `camera` (the view the car's AVM has selected) or
     * `full` (both side by side).
     * The rect is in the 1920x720 cluster; the picture sits under the theme, which must leave it
     * transparent. The host answers with `control('clusterCameraState', off|starting|live|unavailable)`
     * and hides the camera on its own during warnings, with the main screen off and on page reload.
     */
    @JavascriptInterface
    fun setClusterCamera(visible: Boolean, view: String, x: Int, y: Int, width: Int, height: Int) {
        Log.w(TAG, "setClusterCamera visible=$visible view=$view rect=($x,$y ${width}x$height)")
        context.setClusterCamera(visible, view, x, y, width, height)
    }

    /**
     * Theme → native: the camera's image options (additive, bridge 1.0.5). [enhance]: night
     * enhancement (brightness, contrast and glare); [detect]: highlight people, animals and
     * vehicles on the rear camera. They apply to every camera picture Impulse draws and persist;
     * a theme sends its saved values when it loads and whenever the driver changes them.
     */
    @JavascriptInterface
    fun setClusterCameraVision(enhance: Boolean, detect: Boolean) {
        Log.w(TAG, "setClusterCameraVision enhance=$enhance detect=$detect")
        br.com.redesurftank.havalshisuku.streams.CameraVisionSettings.set(enhance, detect)
    }

    /**
     * Theme → native: show or hide the CarPlay map on display 3 (additive, v1). Same contract as
     * [setAaClusterMapEnabled]: ask on `app.carplay.session` = active; it does not persist across
     * disconnects. The map shows only while CarPlay is guiding and owns navigation.
     */
    @JavascriptInterface
    fun setCarPlayClusterMapEnabled(enabled: Boolean) {
        Log.w(TAG, "setCarPlayClusterMapEnabled enabled=$enabled")
        br.com.redesurftank.havalshisuku.navigation.CarPlayClusterController
            .setClusterMapEnabled(enabled, "theme")
    }

    /**
     * Theme → native: show or hide the Android Auto CLUSTER map on display 3.
     * MAIN Android Auto stays on display 0. Does not persist across disconnects.
     */
    @JavascriptInterface
    fun setAaClusterMapEnabled(enabled: Boolean) {
        Log.w(TAG, "setAaClusterMapEnabled enabled=$enabled")
        br.com.redesurftank.havalshisuku.managers.AndroidAutoClusterController
            .setClusterMapEnabled(enabled, "theme")
    }

    private fun readAppTelemetry(canonicalKey: String): String {
        val cached = ServiceManager.getInstance().peekCachedData(canonicalKey)
        if (!cached.isNullOrEmpty()) return forTheme(canonicalKey, cached)
        return forTheme(canonicalKey, VirtualTelemetryManager.getVirtualValue(App.getContext(), canonicalKey))
    }

    /**
     * What the theme may see of [canonicalKey]: with CLUSTER_SHOW_NAVIGATION off
     * (owner, 2026-10-25) the directions read as inactive, the existing "no navigation" value,
     * so every theme hides its turn-by-turn card. Only the theme: radar and HUD keep the real ones.
     * Same while the host card replaces the theme's own (IBridgeContext.themeTurnByTurnReplaced).
     * The speed is the gauge's, in the form the theme's own formula expects (ClusterSpeedPolicy.themeInput).
     */
    private fun forTheme(canonicalKey: String, value: String): String =
        if (canonicalKey == AndroidAutoTelemetryKeys.DIRECTIONS &&
            (!AndroidAutoClusterController.navigationShownOnTheme() || context.themeTurnByTurnReplaced()))
            AndroidAutoClusterController.INACTIVE_DIRECTIONS_JSON
        else if (canonicalKey == CarConstants.CAR_BASIC_VEHICLE_SPEED.value)
            VehicleSpeed.shownKmh(value.toDoubleOrNull())?.let { ClusterSpeedPolicy.themeInput(it) } ?: value
        else value

    @JavascriptInterface
    fun launchApp(packageName: String, displayId: Int) {
        Log.w(TAG, "Blocked direct theme launchApp request package=$packageName display=$displayId")
    }

    @JavascriptInterface
    fun killApp(packageName: String) {
        Log.w(TAG, "Blocked direct theme killApp request package=$packageName")
    }

    private fun isSafeThemeRelativePath(value: String): Boolean {
        if (value.isBlank()) return true
        if (value.length > 160 || value.contains("..") || value.startsWith('/') || value.contains('\\')) {
            return false
        }
        return value.matches(Regex("[A-Za-z0-9_./-]+"))
    }

    private fun isReadableContractKey(canonicalKey: String): Boolean =
        canonicalKey in readableContractKeys || canonicalKey.startsWith("app.preferences.")

    @JavascriptInterface
    fun getAvailableKeys(): String {
        val keys = listOf(
            "car.basic.vehicle_speed",
            "car.basic.engine_speed",
            "car.basic.instant_fuel_consumption",
            "car.basic.total_odometer",
            "car.basic.gear_status",
            "car.basic.inside_temp",
            "car.basic.outside_temp",
            "car.basic.remain_fuel_percentage",
            "car.basic.cur_journey_odometer",
            "car.basic.cur_journey_drivetime",
            "car.basic.cur_journey_avg_fuel_consume",
            "car.basic.avg_vehicle_speed_since_startup",
            "car.basic.accumulated_odometer",
            "car.basic.accumulated_drivetime",
            "car.basic.avg_fuel_consumption",
            "car.basic.vehicle_speed_since_reset",
            "car.ev_info.avg_energy_consume_info_since_startup",
            "car.ev_info.avg_energy_consume_info_since_reset",
            "car.basic.tire_pressure_front_left",
            "car.basic.tire_pressure_front_right",
            "car.basic.tire_pressure_rear_left",
            "car.basic.tire_pressure_rear_right",
            // Read-only: lets a theme react to a turn (Minimalist's camera "Em curvas").
            "car.basic.left_turn_light_status",
            "car.basic.right_turn_light_status",
            "car.basic.hazard_light_status",
            "car.basic.steering_wheel_angle",
            "car.ev_info.cur_battery_power_percentage",
            "car.ev_info.fuel_mode_remain_odometer",
            "car.ev_info.electric_mode_remain_odometer",
            "car.configure.default_temp_unit",
            // Drive/EV settings: already in ServiceManager.DEFAULT_KEYS (continuously
            // monitored), but were missing here, so ThemeBridgeAdapter.hasKey() silently
            // rejected any theme's Android.subscribe() call for them — the values only
            // ever reached themes via a one-shot card-entry snapshot push, never live.
            "car.drive_setting.esp_enable",
            "car.ev_setting.power_model_config",
            "car.drive_setting.drive_mode",
            "car.drive_setting.steering_wheel_assist_mode",
            "car.ev_setting.energy_recovery_level",
            "car.ev.setting.pedal_control_enable",
            "car.ev_setting.power_reserve_config",
            "car.ev_setting.charge_soc_target_config",
            "car.ev_info.energy_output_percentage",
            "car.ev_info.cur_charge_current",
            "car.ev_info.power_battery_voltage",
            "car.ev_info.Instant_energy_consumption",
            "car.ev_info.energy_drive_state",
            "car.ev_info.charging_state",
            "haval.power.flow",
            "haval.power.ice",
            "car.hvac.power_mode",
            "car.hvac.fan_speed",
            "car.hvac.driver_temperature",
            "car.hvac.cycle_mode",
            "car.hvac.auto_enable",
            "car.hvac.anion_enable",
            "app.display.1.active_app",
            "app.display.1.active_app_label",
            "app.display.1.active_app_icon",
            "app.display.3.active_app",
            "app.display.3.active_app_label",
            "app.display.3.active_app_icon",
            "app.launcher.apps",
            "app.androidauto.session",
            "app.carplay.session",
            "app.navigation.directions",
            "app.navigation.radar",
            br.com.redesurftank.havalshisuku.managers.WeatherFeed.KEY,
            "app.media.state",
            "app.media.title",
            "app.media.artwork",
            "app.media.artist",
            "app.media.album",
            "app.media.duration",
            "app.media.position",
            "app.media.album_art",
            "app.phone.state",
            "app.phone.caller_name",
            "app.phone.caller_number",
            "app.phone.caller_photo",
            "app.phone.can_hangup",
            "app.phone.call_duration",
            "bsdLeft",
            "bsdRight",
            "carPlayInDash",
            "projectionMirrorInDash",
            "aaClusterInDash",
            "carPlayClusterInDash",
            "projectionPreparingD3",
            "projectionCardOverlayAllowed",
            "warningActive",
            "warningDismissed"
        )
        return JSONArray(keys).toString()
    }

    fun pushOnDataChanged(key: String, rawValue: String) {
        val value = forTheme(BridgeContractTranslator.translateThemeKeyToCanonical(key), rawValue)
        val quotedValue = JSONObject.quote(value)
        val webView = context.webView ?: return
        if (!key.startsWith("app.phone.") && key != "app.media.artwork") Log.d(TAG, "[DIAG] pushOnDataChanged: key=$key value=$value")
        context.runOnUiThread {
            webView.evaluateJavascript("javascript:if (window.onDataChanged) window.onDataChanged('$key', $quotedValue);", null)
        }
    }

    private fun pushValueToTheme(key: String, value: String) {
        pushOnDataChanged(key, value)
    }
}
