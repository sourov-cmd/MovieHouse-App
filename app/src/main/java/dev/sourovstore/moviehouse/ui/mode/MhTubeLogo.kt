package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path

/**
 * MH Tube's accent: the MovieHouse brand red (owner, 2026-12-10 — brand
 * colours everywhere in this system; the earlier blue placeholder is
 * rejected). The mode keeps its own logo and name, in the brand family.
 */
val MhTubeAccent = Color(0xFFE50914)

/**
 * THE MH TUBE LOGO MARK (owner, 2026-12-10 — design note step 3)
 * =============================================================================
 * A rounded screen with a play triangle, drawn — no artwork file. This is the
 * mode's ONE identity: the picker tile and the intro both draw this same mark,
 * so the logo the owner approves (or replaces) changes in exactly one place.
 *
 * PLACEHOLDER until the owner approves final artwork: approved artwork replaces
 * this drawing without touching the picker or intro mechanics.
 */
@Composable
fun MhTubeLogoMark(
    accent: Color = MhTubeAccent,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = accent,
            size = Size(w, h * 0.78f),
            topLeft = Offset(0f, h * 0.11f),
            cornerRadius = CornerRadius(14f, 14f),
        )
        val cx = w / 2f
        val cy = h / 2f
        val r = h * 0.16f
        val path = Path().apply {
            moveTo(cx - r * 0.7f, cy - r)
            lineTo(cx - r * 0.7f, cy + r)
            lineTo(cx + r, cy)
            close()
        }
        drawPath(path, Color.White)
    }
}
