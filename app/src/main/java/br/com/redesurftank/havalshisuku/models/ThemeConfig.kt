package br.com.redesurftank.havalshisuku.models

data class ThemeConfig(
    val id: String,
    val label: String,
    val type: String, // "boolean", "text", "number", "combo", "color"
    val defaultValue: String,
    val stateVariable: String,
    val options: List<String> = emptyList(),
    /**
     * Optional tab this setting belongs to in the settings dialog. Blank means the
     * default "Geral" tab, which is what every theme written before <group> existed
     * gets - see ThemeSettingsDialog.
     */
    val group: String = "",
    /**
     * Optional picture per option (theme.xml <optionImages>, comma separated, same
     * order as <options>, files in the theme folder; animated WebP/GIF play). When
     * every option has one, the settings dialog draws picture buttons instead of
     * text pills. Older app builds ignore the tag and keep the text pills.
     */
    val optionImages: List<String> = emptyList(),
    /**
     * Optional condition (theme.xml <disabledWhen>, "id=value") on another setting of the
     * same theme. While that setting has the value, the dialog dims this one and ignores
     * touches; the stored choice is kept. Older app builds ignore the tag.
     */
    val disabledWhen: String = ""
) {
    /** The setting that currently switches this one off, or null. [valueOf] gives a setting's current value. */
    fun disabledBy(all: List<ThemeConfig>, valueOf: (ThemeConfig) -> String): ThemeConfig? {
        val id = disabledWhen.substringBefore('=', "").trim()
        val value = disabledWhen.substringAfter('=', "").trim()
        if (id.isEmpty() || id == this.id) return null
        return all.firstOrNull { it.id == id }?.takeIf { valueOf(it) == value }
    }
}
