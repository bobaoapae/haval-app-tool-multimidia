package br.com.redesurftank.havalshisuku.models

/**
 * Views the car's 360° camera unit (HAP) can be asked for while its screen is open
 * (`docs/avm-camera-commands.md`, measured on the car 2026-12-11/12):
 * `HUT6_SGL_VIEW_SEL` 1..4 picks one camera (readback `HAP_FD2_SIGVIEWINDCN` 9..12) and
 * `HUT6_VIEW_SOFTSWITCHCMD` = 1 shows both sides at once (readback 20, the OEM "vista auxiliar").
 *
 * Left/right for 3/4 is inferred from the side-by-side picture (3 is its left half), not confirmed.
 */
enum class CameraView(val key: String, val label: String, val sel: Int, val indication: Int) {
    DEFAULT("default", "Padrão do carro", 0, -1),
    FRONT("front", "Frente", 1, 9),
    REAR("rear", "Traseira", 2, 10),
    LEFT("left", "Lateral esquerda", 3, 11),
    RIGHT("right", "Lateral direita", 4, 12),
    SIDES("sides", "Laterais lado a lado", 0, 20);

    companion object {
        /** car.basic.gear_status for R. */
        const val GEAR_REVERSE = "4"

        @JvmStatic
        fun fromKey(key: String?): CameraView = entries.firstOrNull { it.key == key } ?: DEFAULT

        /** Per wheel-button slot (button 1/2, SHORT/DOUBLE/LONG) view of "Abrir a camera sem interrupções". */
        @JvmStatic
        fun slotPrefKey(button: Int, tapType: String): String =
            "steeringAvmView_b${button}_${tapType.lowercase()}"

        /**
         * The view to ask for when the 360° screen opens: only the wheel button's own choice ([buttonView] is null
         * when the car opened the screen by itself, which keeps the car's view). Never in reverse: the car's rear
         * view stays as the car shows it.
         */
        @JvmStatic
        fun resolve(buttonView: CameraView?, gear: String?): CameraView {
            if (gear == GEAR_REVERSE) return DEFAULT
            return buttonView ?: DEFAULT
        }
    }
}
