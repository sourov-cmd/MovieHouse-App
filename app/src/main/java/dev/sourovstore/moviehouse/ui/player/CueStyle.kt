package dev.sourovstore.moviehouse.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import dev.sourovstore.moviehouse.data.CustomFont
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
data class CueStyle(
    val color: Color,
    val bold: Boolean,
    val bg: Boolean,
    /** The background box's own colour, its opacity already folded in. */
    val bgColor: Color,
    /** The window band behind the captions, opacity folded in; null = no band. */
    val window: Color?,
    /** The edge style name ("Outline", "Glow", ...); see [edgeShadow]. */
    val edge: String,
    /** The edge's colour, full strength (opacity is the edge's own). */
    val edgeColor: Color,
    /** How far the captions lift, as a 0..100 slider value; see [cueLiftDp]. */
    val positionPct: Int,
    /** The caption face ("Default", "Sans", "Serif", "Monospace"). */
    val font: String,
)

fun cueStyle(): CueStyle {
    val (r, g, b) = SubtitleColors.rgbOf(Settings.subtitleColor)
    val (br, bgc, bb) = SubtitleColors.rgbOf(Settings.subtitleBgColor)
    val win = if (Settings.subtitleWindowColor == "None") null else {
        val (wr, wg, wb) = SubtitleColors.rgbOf(Settings.subtitleWindowColor)
        Color(wr, wg, wb).copy(alpha = Settings.subtitleWindowOpacity / 100f)
    }
    val (er, eg, eb) = SubtitleColors.rgbOf(Settings.subtitleEdgeColor)
    return CueStyle(
        color = Color(r, g, b).copy(alpha = Settings.subtitleTextOpacity / 100f),
        bold = Settings.subtitleBold,
        bg = Settings.subtitleBg,
        bgColor = Color(br, bgc, bb).copy(alpha = Settings.subtitleBgOpacity / 100f),
        window = win,
        edge = Settings.subtitleEdge,
        edgeColor = Color(er, eg, eb),
        positionPct = Settings.subtitlePositionPct,
        font = Settings.subtitleFont,
    )
}

/** The Compose shadow for one edge style, in the edge's own colour; null = none. */
fun edgeShadow(edge: String, color: Color): Shadow? = when (edge) {
    "None" -> null
    "Drop shadow" -> Shadow(color, androidx.compose.ui.geometry.Offset(0f, 3f), 4f)
    "Raised" -> Shadow(color, androidx.compose.ui.geometry.Offset(0f, -2f), 2f)
    "Depressed" -> Shadow(color, androidx.compose.ui.geometry.Offset(0f, 2f), 1f)
    "Glow" -> Shadow(color, androidx.compose.ui.geometry.Offset(0f, 0f), 12f)
    // Outline: a tight halo in the edge colour — Compose text has no stroke,
    // and this is the reading closest to the outline the other stacks draw.
    else -> Shadow(color, androidx.compose.ui.geometry.Offset(0f, 0f), 2f)
}

/**
 * How far the captions lift off the bottom edge, in dp, for a slider value:
 * 0 sits on the bottom, 100 is the old "High" (120dp) — every stop between is
 * the viewer's own (owner, fix round 4).
 */
fun cueLiftDp(pct: Int): Int = (pct.coerceIn(0, 100) * 120 + 50) / 100

/** The Compose face for one font name. */
fun cueFontFamily(font: String): FontFamily = when (font) {
    "Sans" -> FontFamily.SansSerif
    "Serif" -> FontFamily.Serif
    "Monospace" -> FontFamily.Monospace
    else -> FontFamily.Default
}

/**
 * The face a cue actually draws with (fix round 5): the built-ins resolve by
 * name, and "Custom" resolves to the viewer's own font file, re-read whenever
 * the file is saved or removed ([Settings.customFontStamp]). A custom file
 * that has gone missing falls back to the default face — a caption in the
 * wrong face is a smaller failure than no caption at all.
 */
@Composable
fun cueFontFamilyResolved(font: String): FontFamily {
    if (font != "Custom") return cueFontFamily(font)
    val context = LocalContext.current
    val stamp = Settings.customFontStamp
    return remember(font, stamp) {
        runCatching {
            CustomFont.file(context)?.let { FontFamily(Font(it)) }
        }.getOrNull() ?: FontFamily.Default
    }
}

/** The full screen's caption point size for the "Subtitle size" setting. */
fun fullscreenCueSp(setting: String): Int = when (setting) {
    "Smallest" -> 12
    "Small" -> 14
    "Large" -> 20
    "Largest" -> 23
    else -> 17
}
