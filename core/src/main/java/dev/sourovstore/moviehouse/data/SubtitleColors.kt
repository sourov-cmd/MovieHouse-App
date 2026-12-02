package dev.sourovstore.moviehouse.data

/**
 * The caption colours the viewer can pick, as plain data (owner design round,
 * 2026-12-02). [Settings.subtitleColor] stores either a preset NAME from here or a
 * custom "#RRGGBB" the viewer mixed themselves; this object is the one place that
 * turns either form into RGB, so the phone player, the small picture and the TV —
 * three different drawing stacks — all agree on what "Yellow" means.
 */
object SubtitleColors {

    /** Preset name → hex. White first: it is the default and the classic caption colour. */
    val PRESETS: List<Pair<String, String>> = listOf(
        "White" to "#FFFFFF",
        "Yellow" to "#FFD54F",
        "Cyan" to "#4DD0E1",
        "Green" to "#81C784",
        "Pink" to "#F48FB1",
        "Orange" to "#FFB74D",
    )

    /** True when [setting] names one of the presets (anything else is a custom hex or junk). */
    fun isPreset(setting: String): Boolean = PRESETS.any { it.first == setting }

    /** The "#RRGGBB" a stored setting means; white for anything unrecognised. */
    fun hexOf(setting: String): String {
        PRESETS.firstOrNull { it.first == setting }?.let { return it.second }
        return if (isHex(setting)) setting.uppercase() else "#FFFFFF"
    }

    /** (red, green, blue), each 0–255, for the stored setting. */
    fun rgbOf(setting: String): Triple<Int, Int, Int> {
        val v = hexOf(setting).removePrefix("#").toLongOrNull(16) ?: return Triple(255, 255, 255)
        return Triple(((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt(), (v and 0xFF).toInt())
    }

    /** "#RRGGBB" for three 0–255 channels — how a custom mix is written back to [Settings]. */
    fun hexOf(r: Int, g: Int, b: Int): String =
        "#%02X%02X%02X".format(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    private fun isHex(s: String): Boolean =
        s.length == 7 && s.startsWith("#") && s.drop(1).all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
}
