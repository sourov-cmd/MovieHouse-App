package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath

/**
 * MH Tube's accent: the MovieHouse brand red (owner, 2026-12-10 — brand
 * colours everywhere in this system; the earlier blue placeholder is
 * rejected). The mode keeps its own logo and name, in the brand family.
 */
val MhTubeAccent = Color(0xFFE50914)

/**
 * THE MH TUBE LOGO (owner, 2026-12-10 — a professional mark, also the
 * mode's intro ident): a deep-red gradient screen with a lit top edge, a
 * soft gloss sweep and the white play triangle seated with its own shadow.
 * One drawing, used by the My Space tile, the intro and the Tube shell, so
 * the identity is the same everywhere it appears.
 */
@Composable
fun MhTubeLogoMark(
    accent: Color = MhTubeAccent,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val screenW = w * 0.92f
        val screenH = h * 0.70f
        val left = (w - screenW) / 2f
        val top = (h - screenH) / 2f
        val corner = CornerRadius(screenH * 0.30f, screenH * 0.30f)

        // Soft shadow under the screen.
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.45f),
            topLeft = Offset(left, top + screenH * 0.07f),
            size = Size(screenW, screenH),
            cornerRadius = corner,
        )
        // The screen: brand-red gradient, lit from the top-left.
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFF2E3B),
                    accent,
                    Color(0xFF8F040D),
                ),
                start = Offset(left, top),
                end = Offset(left + screenW, top + screenH),
            ),
            topLeft = Offset(left, top),
            size = Size(screenW, screenH),
            cornerRadius = corner,
        )
        // Gloss sweep across the upper half.
        val gloss = Path().apply {
            moveTo(left, top + screenH * 0.34f)
            quadraticBezierTo(
                left + screenW * 0.5f, top - screenH * 0.10f,
                left + screenW, top + screenH * 0.30f,
            )
            lineTo(left + screenW, top)
            lineTo(left, top)
            close()
        }
        val screenClip = Path().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = left, top = top,
                    right = left + screenW, bottom = top + screenH,
                    cornerRadius = corner,
                ),
            )
        }
        clipPath(screenClip) {
            drawPath(gloss, color = Color.White.copy(alpha = 0.16f))
        }
        // Lit top edge.
        drawRoundRect(
            color = Color.White.copy(alpha = 0.35f),
            topLeft = Offset(left, top),
            size = Size(screenW, screenH),
            cornerRadius = corner,
            style = Stroke(width = h * 0.012f),
        )
        // The play triangle, with its own soft shadow.
        val cx = w / 2f
        val cy = h / 2f
        val triH = screenH * 0.44f
        val triW = triH * 0.82f
        val shadow = Path().apply {
            moveTo(cx - triW * 0.38f, cy - triH / 2f + h * 0.018f)
            lineTo(cx - triW * 0.38f, cy + triH / 2f + h * 0.018f)
            lineTo(cx + triW * 0.62f, cy + h * 0.018f)
            close()
        }
        drawPath(shadow, color = Color.Black.copy(alpha = 0.35f))
        val tri = Path().apply {
            moveTo(cx - triW * 0.38f, cy - triH / 2f)
            lineTo(cx - triW * 0.38f, cy + triH / 2f)
            lineTo(cx + triW * 0.62f, cy)
            close()
        }
        drawPath(tri, color = Color.White)
    }
}
