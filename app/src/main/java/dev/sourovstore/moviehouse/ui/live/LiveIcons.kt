package dev.sourovstore.moviehouse.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * THE LIVE PLAYER'S ICONS — CRICZ'S OWN, MEASURED FROM ITS APK (owner, 2026-11-23)
 * =====================================================================
 * His 1.2.62 verdict: "আপনার কাছে তো তাদের Apk ও আছে তারপরেও কোড দেখেও করতে
 * পারেন না" — the icons did not match because they were hand-drawn approximations
 * (the old shared IconGear was two circles and eight spokes). These are not
 * approximations: the vector paths below are the APK's own pathData, taken from
 * its extracted resources (res/CN.xml ic_settings, res/Cc.xml ic_back,
 * res/Fk.xml ic_lock, res/Dl.xml ic_unlock, res/_D1.xml pip_mode,
 * res/MX1.xml volume_up_24px, res/GV.xml volume_off_24px), and the polygon
 * glyphs are the Material shapes its PNGs rasterise, verified against the
 * PNGs' measured glyph bounds (play x32-75/y20-75 of 96, pause bars x24-39 &
 * x56-71, ffwd x16-49 & x52-85, rewind x10-43 & x46-79, fullscreen glyph
 * 3-14 of 18). Full measurement record: CRICZ-PLAYER-MEASURED.md.
 *
 * They live here, not in the shared MhIcons: the film player's icons are its
 * own settled set and do not change with these.
 */

/** Draw one of the APK's vector paths, scaled from its own viewport to the box. */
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

/** CricZ's settings gear — the Material gear path, verbatim (res/CN.xml). */
@Composable
fun LiveIconSettings(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z",
    24f, size, tint,
)

/** CricZ's back arrow — the long arrow with a shaft (res/Cc.xml, viewport 48). */
@Composable
fun LiveIconBack(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M24,40 L8,24 24,8 26.1,10.1 13.7,22.5H40V25.5H13.7L26.1,37.9Z",
    48f, size, tint,
)

/** CricZ's lock (res/Fk.xml) — shown while the controls are locked. */
@Composable
fun LiveIconLock(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M6.075,22.175Q5.125,22.175 4.463,21.513Q3.8,20.85 3.8,19.9V10.05Q3.8,9.125 4.463,8.45Q5.125,7.775 6.075,7.775H6.9V5.95Q6.9,3.825 8.387,2.337Q9.875,0.85 12,0.85Q14.125,0.85 15.613,2.337Q17.1,3.825 17.1,5.95V7.775H17.925Q18.875,7.775 19.538,8.45Q20.2,9.125 20.2,10.05V19.9Q20.2,20.85 19.538,21.513Q18.875,22.175 17.925,22.175ZM6.075,19.9H17.925V10.05H6.075V19.9ZM12,16.975Q12.825,16.975 13.413,16.387Q14,15.8 14,14.975Q14,14.15 13.413,13.562Q12.825,12.975 12,12.975Q11.175,12.975 10.588,13.562Q10,14.15 10,14.975Q10,15.8 10.588,16.387Q11.175,16.975 12,16.975ZM9.175,7.775H14.825V5.95Q14.825,4.775 14,3.95Q13.175,3.125 12,3.125Q10.825,3.125 10,3.95Q9.175,4.775 9.175,5.95Z",
    24f, size, tint,
)

/** CricZ's unlock (res/Dl.xml) — the top-row lock button at rest. */
@Composable
fun LiveIconUnlock(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M6.075,7.775H14.825V5.95Q14.825,4.775 14,3.95Q13.175,3.125 12,3.125Q10.825,3.125 10,3.95Q9.175,4.775 9.175,5.95H6.9Q6.9,3.825 8.387,2.337Q9.875,0.85 12,0.85Q14.125,0.85 15.613,2.337Q17.1,3.825 17.1,5.95V7.775H17.925Q18.875,7.775 19.538,8.45Q20.2,9.125 20.2,10.05V19.9Q20.2,20.85 19.538,21.513Q18.875,22.175 17.925,22.175H6.075Q5.125,22.175 4.463,21.513Q3.8,20.85 3.8,19.9V10.05Q3.8,9.125 4.463,8.45Q5.125,7.775 6.075,7.775ZM6.075,19.9H17.925V10.05H6.075V19.9ZM12,16.975Q12.825,16.975 13.413,16.387Q14,15.8 14,14.975Q14,14.15 13.413,13.562Q12.825,12.975 12,12.975Q11.175,12.975 10.588,13.562Q10,14.15 10,14.975Q10,15.8 10.588,16.387Q11.175,16.975 12,16.975Z",
    24f, size, tint,
)

/** CricZ's picture-in-picture glyph (res/_D1.xml, viewport 960). */
@Composable
fun LiveIconPip(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M160,800Q127,800 103.5,776.5Q80,753 80,720L80,240Q80,207 103.5,183.5Q127,160 160,160L800,160Q833,160 856.5,183.5Q880,207 880,240L880,720Q880,753 856.5,776.5Q833,800 800,800L160,800ZM160,720L800,720L800,240L160,240L160,720ZM440,680L760,680L760,440L440,440L440,680ZM520,600L520,520L680,520L680,600L520,600Z",
    960f, size, tint,
)

/** CricZ's volume-on glyph (res/MX1.xml, viewport 960). */
@Composable
fun LiveIconVolumeUp(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M560,829L560,747Q650,721 705,647Q760,573 760,479Q760,385 705,311Q650,237 560,211L560,129Q684,157 762,254.5Q840,352 840,479Q840,606 762,703.5Q684,801 560,829ZM120,600L120,360L280,360L480,160L480,800L280,600L120,600ZM560,640L560,318Q607,340 633.5,384Q660,428 660,480Q660,531 633.5,574.5Q607,618 560,640Z",
    960f, size, tint,
)

/** CricZ's volume-off glyph (res/GV.xml, viewport 960). */
@Composable
fun LiveIconVolumeOff(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M792,904L671,783Q646,799 618,810.5Q590,822 560,829L560,747Q574,742 587.5,737Q601,732 613,725L480,592L480,800L280,600L120,600L120,360L248,360L56,168L112,112L848,848L792,904ZM784,672L726,614Q743,583 751.5,549Q760,515 760,479Q760,385 705,311Q650,237 560,211L560,129Q684,157 762,254.5Q840,352 840,479Q840,532 825.5,581Q811,630 784,672ZM650,538L560,448L560,318Q607,340 633.5,384Q660,428 660,480Q660,495 657.5,509.5Q655,524 650,538ZM480,368L376,264L480,160L480,368Z",
    960f, size, tint,
)

/** A polygon glyph on the 24-grid — the shapes CricZ's PNG icons rasterise. */
@Composable
private fun PolygonGlyph(size: Dp, tint: Color, build: Path.() -> Unit) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        val path = Path().apply(build)
        withTransform({ scale(s, s, Offset.Zero) }) { drawPath(path, tint) }
    }
}

/** Play — the plain triangle (measured x32-75, y20-75 of 96 = 8-19 / 5-19 on the grid). */
@Composable
fun LiveIconPlay(size: Dp = 25.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
}

/** Pause — two bars (measured x24-39 & x56-71, y20-75 of 96). */
@Composable
fun LiveIconPause(size: Dp = 25.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    addRect(androidx.compose.ui.geometry.Rect(6f, 5f, 10f, 19f))
    addRect(androidx.compose.ui.geometry.Rect(14f, 5f, 18f, 19f))
}

/** Fast-forward — two triangles right (measured x16-49 & x52-85, y24-71 of 96). */
@Composable
fun LiveIconFfwd(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(4f, 6f); lineTo(12.5f, 12f); lineTo(4f, 18f); close()
    moveTo(13f, 6f); lineTo(21.5f, 12f); lineTo(13f, 18f); close()
}

/** Rewind — two triangles left (measured x10-43 & x46-79, y24-71 of 96). */
@Composable
fun LiveIconRew(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(11f, 6f); lineTo(2.5f, 12f); lineTo(11f, 18f); close()
    moveTo(20f, 6f); lineTo(11.5f, 12f); lineTo(20f, 18f); close()
}

/** Previous channel — bar then triangle (CricZ's centre Previous for TV). */
@Composable
fun LiveIconPrev(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    addRect(androidx.compose.ui.geometry.Rect(6f, 6f, 8f, 18f))
    moveTo(18f, 6f); lineTo(9f, 12f); lineTo(18f, 18f); close()
}

/** Next channel — triangle then bar. */
@Composable
fun LiveIconNext(size: Dp = 23.dp, tint: Color = Color.White) = PolygonGlyph(size, tint) {
    moveTo(6f, 6f); lineTo(15f, 12f); lineTo(6f, 18f); close()
    addRect(androidx.compose.ui.geometry.Rect(16f, 6f, 18f, 18f))
}

/** Fullscreen enter — four corner brackets (measured glyph 3-14 of 18). */
@Composable
fun LiveIconFullscreen(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M7,14H5v5h5v-2H7v-3zM5,10h2V7h3V5H5v5zM17,17h-3v2h5v-5h-2v3zM14,5v2h3v3h2V5h-5z",
    24f, size, tint,
)

/** Fullscreen exit — the brackets turned inward. */
@Composable
fun LiveIconFullscreenExit(size: Dp = 23.dp, tint: Color = Color.White) = VectorGlyph(
    "M5,16h3v3h2v-5H5v2zM8,8H5v2h5V5H8v3zM14,19h2v-3h3v-2h-5v5zM14,8V5h-2v5h5V8h-3z",
    24f, size, tint,
)

/**
 * CricZ's resize glyph (mode_fill, res/Bs.png 100×100, glyph bounds 12-88):
 * a rounded-square outline with four arrows pointing out of a dotted cross.
 * Redrawn from the measured PNG — proportions taken from the raster itself.
 */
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
            // head: a triangle 15 wide, 13 long, tip 31 out from the centre
            val tip = Offset((cx + dx * 31f) * u, (cy + dy * 31f) * u)
            val base = Offset((cx + dx * 18f) * u, (cy + dy * 18f) * u)
            val head = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(base.x + dy * 7.5f * u, base.y + dx * 7.5f * u)
                lineTo(base.x - dy * 7.5f * u, base.y - dx * 7.5f * u)
                close()
            }
            drawPath(head, tint)
            // a solid shaft stub under the head, then two dots to the centre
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
