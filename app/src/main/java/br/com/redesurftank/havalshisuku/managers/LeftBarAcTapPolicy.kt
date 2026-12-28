package br.com.redesurftank.havalshisuku.managers

/**
 * What a tap on the A/C icon of the car's left bar should open. Free of Android types so it can be
 * unit tested.
 *
 * SystemUI starts `com.beantechs.hvac/.MainActivity` by component name, so with that app held
 * disabled ([HvacPanelSuppressor]) the tap opens nothing and no other app can answer the intent.
 * The tap itself is an ordinary view click, which reaches our accessibility service; the car's
 * automatic popup is not a click, so it can never be mistaken for one.
 *
 * Android 9 delivers clicks of a window that is not the active one, as the car's bar never is, only
 * to a service with `canRetrieveWindowContent` and `flagRetrieveInteractiveWindows` (measured on the
 * car 2026-12-22). Without them in accessibility_service_config.xml the tap never arrives.
 */
object LeftBarAcTapPolicy {

    enum class Target {
        /** Not our tap, or the car opens its own A/C screen. */
        NONE,

        /** Impulse Home's A/C popup. */
        HOME_PANEL,

        /** The bottom bar's own A/C quick menu. */
        BAR_MENU
    }

    /** `android:contentDescription` of the icon in SystemUI's navigation bar layouts. */
    const val BUTTON_DESCRIPTION = "air_wind_button"

    private const val SYSTEM_UI_PACKAGE = "com.android.systemui"

    /** SystemUI itself ignores a second tap this soon; our popup would open and close again. */
    const val REPEAT_WINDOW_MS = 300L

    fun isAcButton(packageName: CharSequence?, description: CharSequence?): Boolean =
        packageName?.toString() == SYSTEM_UI_PACKAGE &&
            description?.toString() == BUTTON_DESCRIPTION

    /** The enabled-services setting (`pkg/class`, colon separated) without [packageName]'s entries. */
    fun withoutPackage(enabledServices: String, packageName: String): String =
        enabledServices.split(':').filterNot { it.startsWith("$packageName/") }.joinToString(":")

    fun isRepeat(nowMs: Long, lastHandledMs: Long): Boolean =
        lastHandledMs > 0L && nowMs - lastHandledMs < REPEAT_WINDOW_MS

    fun target(oemHeldOff: Boolean, homePanel: Boolean, barMenu: Boolean): Target = when {
        !oemHeldOff -> Target.NONE
        homePanel -> Target.HOME_PANEL
        barMenu -> Target.BAR_MENU
        else -> Target.NONE
    }
}
