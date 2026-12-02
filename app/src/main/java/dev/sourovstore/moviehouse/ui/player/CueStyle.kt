package dev.sourovstore.moviehouse.ui.player

import androidx.compose.ui.graphics.Color
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.SubtitleColors

/**
 * The viewer's caption look, read from [Settings] in one place (owner design round,
 * 2026-12-02). Every surface that draws a cue — the full screen, the small picture,
 * the floating window — takes its colour, weight and background from here, so a
 * choice made on the subtitle Appearance page is the same choice everywhere.
 * Because the values are Compose state, changing one recomposes every cue on
 * screen at once: that is what makes the Appearance page's preview live, and it
 * makes the real captions behind the panel change while the viewer is deciding.
 */
data class CueStyle(val color: Color, val bold: Boolean, val bg: Boolean)

fun cueStyle(): CueStyle {
    val (r, g, b) = SubtitleColors.rgbOf(Settings.subtitleColor)
    return CueStyle(color = Color(r, g, b), bold = Settings.subtitleBold, bg = Settings.subtitleBg)
}

/** The full screen's caption point size for the "Subtitle size" setting. */
fun fullscreenCueSp(setting: String): Int = when (setting) {
    "Large" -> 20
    "Small" -> 14
    else -> 17
}
