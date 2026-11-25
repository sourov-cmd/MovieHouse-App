package dev.sourovstore.moviehouse.tv.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The Live player's icons for TV — the PHONE Live player's own set,
 * ported glyph for glyph (owner, 2026-11-26: the TV Live player's
 * icons, design and working follow the phone's Live TV / Live Sports
 * player, never the film player's). The phone's set is itself CricZ's,
 * measured from its APK (see the phone's LiveIcons.kt, 2026-11-23).
 * Only the glyphs TV uses live here: no PiP, no fullscreen, no lock —
 * those are the phone's own (platform, not a gap).
 */

@Composable
private fun VectorGlyph(pathData: String, viewport: Float, size: Dp, tint: Color) {
    Canvas(Modifier.size(size)) {
        val path = PathParser().parsePathString(pathData).toPath()
        val s = this.size.width / viewport
        withTransform({ scale(s, s, Offset.Zero) }) {
            drawPath(path, tint)
        }
    }
}

@Composable
private fun PolygonGlyph(size: Dp, tint: Color, build: Path.() -> Unit) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        val path = Path().apply(build)
        withTransform({ scale(s, s, Offset.Zero) }) { drawPath(path, tint) }
    }
}

/** The settings gear — the Material gear path, verbatim (phone LiveIcons). */
@Composable
fun LiveIconSettings(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z",
    24f, size, tint,
)

/** Play — the plain triangle (phone LiveIcons, measured). */
@Composable
fun LiveIconPlay(size: Dp = 25.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
}

/** Pause — two bars (phone LiveIcons, measured). */
@Composable
fun LiveIconPause(size: Dp = 25.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    addRect(Rect(6f, 5f, 10f, 19f))
    addRect(Rect(14f, 5f, 18f, 19f))
}

/** Fast-forward — two triangles right (phone LiveIcons, measured). */
@Composable
fun LiveIconFfwd(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(4f, 6f); lineTo(12.5f, 12f); lineTo(4f, 18f); close()
    moveTo(13f, 6f); lineTo(21.5f, 12f); lineTo(13f, 18f); close()
}

/** Rewind — two triangles left (phone LiveIcons, measured). */
@Composable
fun LiveIconRew(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(11f, 6f); lineTo(2.5f, 12f); lineTo(11f, 18f); close()
    moveTo(20f, 6f); lineTo(11.5f, 12f); lineTo(20f, 18f); close()
}

/** Previous channel — bar then triangle (phone LiveIcons). */
@Composable
fun LiveIconPrev(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    addRect(Rect(6f, 6f, 8f, 18f))
    moveTo(18f, 6f); lineTo(9f, 12f); lineTo(18f, 18f); close()
}

/** Next channel — triangle then bar (phone LiveIcons). */
@Composable
fun LiveIconNext(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(6f, 6f); lineTo(15f, 12f); lineTo(6f, 18f); close()
    addRect(Rect(16f, 6f, 18f, 18f))
}

/** The resize / picture-fit glyph (phone LiveIcons, redrawn from CricZ's measured PNG). */
@Composable
fun LiveIconResize(size: Dp = 23.dp, tint: Color = Color.White) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val u = w / 100f
        drawRoundRect(
            tint, topLeft = Offset(12 * u, 12 * u), size = Size(76 * u, 76 * u),
            cornerRadius = CornerRadius(9 * u, 9 * u), style = Stroke(4.5f * u),
        )
        fun arrow(dx: Float, dy: Float) {
            val cx = 50f; val cy = 50f
            val tip = Offset((cx + dx * 31f) * u, (cy + dy * 31f) * u)
            val base = Offset((cx + dx * 18f) * u, (cy + dy * 18f) * u)
            val head = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(base.x + dy * 7.5f * u, base.y + dx * 7.5f * u)
                lineTo(base.x - dy * 7.5f * u, base.y - dx * 7.5f * u)
                close()
            }
            drawPath(head, tint)
            drawLine(
                tint,
                Offset((cx + dx * 16f) * u, (cy + dy * 16f) * u),
                Offset((cx + dx * 12.5f) * u, (cy + dy * 12.5f) * u),
                strokeWidth = 3.2f * u,
            )
            drawCircle(tint, radius = 1.7f * u, center = Offset((cx + dx * 8.5f) * u, (cy + dy * 8.5f) * u))
            drawCircle(tint, radius = 1.7f * u, center = Offset((cx + dx * 3.5f) * u, (cy + dy * 3.5f) * u))
        }
        arrow(0f, -1f)
        arrow(0f, 1f)
        arrow(-1f, 0f)
        arrow(1f, 0f)
    }
}
