package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * THE WEBSITE'S ICONS, DRAWN HERE (2026-10-03)
 * ---------------------------------------------------------------------------------------------
 * The platform and channel glyphs are the very paths moviehouse.bond draws (its 24×24 stroke
 * set, 1.75 px, round caps), so a device looks the same on the site's "Pick your screen" and on
 * the app's. Vector data only — the app still ships no brand bitmaps.
 */
private class Glyph(val strokes: List<String>, val fills: List<String> = emptyList())

private val GLYPHS: Map<String, Glyph> = mapOf(
    "phone" to Glyph(listOf("M8.5 2.5h7a2.5 2.5 0 0 1 2.5 2.5v14a2.5 2.5 0 0 1 -2.5 2.5h-7a2.5 2.5 0 0 1 -2.5 -2.5v-14a2.5 2.5 0 0 1 2.5 -2.5z", "M10.5 18.5h3")),
    "tv" to Glyph(listOf("M4.5 4h15a2 2 0 0 1 2 2v9a2 2 0 0 1 -2 2h-15a2 2 0 0 1 -2 -2v-9a2 2 0 0 1 2 -2z", "M8 21h8M12 17v4")),
    "android" to Glyph(
        listOf("M5 16.5a7 7 0 0 1 14 0z", "m7 7.5-1.5-2.5M17 7.5l1.5-2.5"),
        listOf("M8.6 13a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0z", "M13.6 13a0.9 0.9 0 1 0 1.8 0a0.9 0.9 0 1 0 -1.8 0z"),
    ),
    "apple" to Glyph(listOf(
        "M15.5 7.6c-1.6 0-2.3.8-3.4.8s-2-.8-3.4-.8C6.8 7.6 5 9.4 5 12.6c0 3.3 2.4 7.4 4.1 7.4 1 0 1.5-.7 2.9-.7s1.8.7 2.9.7c1.8 0 4.1-4.2 4.1-5.7-2.6-1.2-2.8-5.1.5-6.2-.8-1.3-2.3-1.6-4-1.5z",
        "M12.2 7c-.2-1.9 1.3-3.6 3-3.8.2 1.9-1.4 3.7-3 3.8z",
    )),
    "windows" to Glyph(listOf("M3.5 5.5 11 4.5v7H3.5zM12.5 4.3 20.5 3v8.5h-8zM3.5 12.5H11v7l-7.5-1zM12.5 12.5h8V21l-8-1.3z")),
    "linux" to Glyph(listOf(
        "M12 3c-2.6 0-4 2.2-4 5 0 1.4-.6 2.3-1.5 3.6C5.5 13 5 14.6 5 16c0 .9.6 1.3 1.3 1.3.5 1.8 1.9 3.2 3.3 3.2h4.8c1.4 0 2.8-1.4 3.3-3.2.7 0 1.3-.4 1.3-1.3 0-1.4-.5-3-1.5-4.4C16.6 10.3 16 9.4 16 8c0-2.8-1.4-5-4-5z",
        "M10 8.5h.01M14 8.5h.01M10.5 11.5h3",
    )),
    "globe" to Glyph(listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M3 12h18M12 3a14 14 0 0 1 0 18M12 3a14 14 0 0 0 0 18")),
    "desktop" to Glyph(listOf("M6 5h12a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2z", "M2 19h20")),
    "mail" to Glyph(listOf("M5 5h14a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2z", "m3.5 7 8.5 6 8.5-6")),
    "tiktok" to Glyph(listOf("M14.5 3v11.2a3.3 3.3 0 1 1-3.3-3.3", "M14.5 3c.4 2.6 2 4.2 4.5 4.5")),
    "facebook" to Glyph(listOf("M14 21v-7.5h2.6l.4-3H14V8.6c0-.9.3-1.5 1.5-1.5H17V4.4c-.3 0-1.2-.1-2.3-.1-2.3 0-3.8 1.4-3.8 3.9v2.3H8.4v3h2.5V21")),
    "telegram" to Glyph(listOf("m3.5 11.5 17-8-5 17-3.5-6.5z", "m12 14 8.5-10.5")),
    "youtube" to Glyph(
        listOf("M21 8.2c-.2-1.3-.9-2.1-2.2-2.3C17 5.6 12 5.6 12 5.6s-5 0-6.8.3C3.9 6.1 3.2 6.9 3 8.2 2.7 9.6 2.7 12 2.7 12s0 2.4.3 3.8c.2 1.3.9 2.1 2.2 2.3 1.8.3 6.8.3 6.8.3s5 0 6.8-.3c1.3-.2 2-1 2.2-2.3.3-1.4.3-3.8.3-3.8s0-2.4-.3-3.8z"),
        listOf("m10.2 9.4 4.6 2.6-4.6 2.6z"),
    ),
    "shield" to Glyph(listOf("M12 3 5 6v5.5c0 4.2 3 7.6 7 8.5 4-.9 7-4.3 7-8.5V6z", "m9.2 12 2 2 3.8-4")),
    "doc" to Glyph(listOf("M7 3h7l4 4v14H7z", "M14 3v4h4M9.5 12h5M9.5 15.5h5")),
    "copyright" to Glyph(listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M14.6 9.8a3.2 3.2 0 1 0 0 4.4")),
    "screens" to Glyph(listOf("M3 6h12a1.5 1.5 0 0 1 1.5 1.5v7A1.5 1.5 0 0 1 15 16H3a1.5 1.5 0 0 1-1.5-1.5v-7A1.5 1.5 0 0 1 3 6z", "M19 9h2.5a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H19a1 1 0 0 1-1-1v-9a1 1 0 0 1 1-1z", "M6 20h6")),
    "music" to Glyph(listOf("M9 18V6l10-2.5V16", "M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z", "M14 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z")),
    "check" to Glyph(listOf("m5 12.5 4.5 4.5L19 7.5")),
    "clock" to Glyph(listOf("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z", "M12 7.5V12l3 2")),
)

/** The names [Glyph] can draw — what `platforms.json` may put in `icon`. */
internal fun hasGlyph(name: String): Boolean = GLYPHS.containsKey(name)

/** One of the site's 24×24 stroke icons at [size]; an unknown [name] draws nothing. */
@Composable
fun Glyph(name: String, size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    val g = GLYPHS[name]
    val strokes = remember(name) { g?.strokes?.map { PathParser().parsePathString(it).toPath() } ?: emptyList() }
    val fills = remember(name) { g?.fills?.map { PathParser().parsePathString(it).toPath() } ?: emptyList() }
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 24f
        scale(s, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val stroke = Stroke(width = 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            strokes.forEach { p: Path -> drawPath(p, tint, style = stroke) }
            fills.forEach { p: Path -> drawPath(p, tint, style = Fill) }
        }
    }
}
