package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Icons drawn as paths rather than pulled from an icon font, so the shapes match the
 * Netflix set and the APK carries no extra dependency.
 */

@Composable
fun IconPlay(size: Dp = 20.dp, tint: Color = Color.Black, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val p = Path().apply {
            moveTo(w * 0.18f, w * 0.08f)
            lineTo(w * 0.90f, w * 0.50f)
            lineTo(w * 0.18f, w * 0.92f)
            close()
        }
        drawPath(p, tint)
    }

@Composable
fun IconPlus(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawLine(tint, Offset(w / 2f, w * 0.10f), Offset(w / 2f, w * 0.90f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.10f, w / 2f), Offset(w * 0.90f, w / 2f), t, StrokeCap.Round)
    }

@Composable
fun IconCheck(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.11f
        drawLine(tint, Offset(w * 0.16f, w * 0.52f), Offset(w * 0.40f, w * 0.78f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.40f, w * 0.78f), Offset(w * 0.86f, w * 0.24f), t, StrokeCap.Round)
    }

@Composable
fun IconDownload(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.10f
        drawLine(tint, Offset(w / 2f, w * 0.10f), Offset(w / 2f, w * 0.64f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.26f, w * 0.40f), Offset(w / 2f, w * 0.64f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.74f, w * 0.40f), Offset(w / 2f, w * 0.64f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, w * 0.86f), Offset(w * 0.84f, w * 0.86f), t, StrokeCap.Round)
    }

@Composable
fun IconThumbUp(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        drawRect(tint, Offset(w * 0.06f, w * 0.46f), Size(w * 0.18f, w * 0.44f), style = Stroke(t))
        val p = Path().apply {
            moveTo(w * 0.34f, w * 0.90f)
            lineTo(w * 0.34f, w * 0.46f)
            lineTo(w * 0.54f, w * 0.08f)
            lineTo(w * 0.66f, w * 0.16f)
            lineTo(w * 0.58f, w * 0.42f)
            lineTo(w * 0.92f, w * 0.42f)
            lineTo(w * 0.78f, w * 0.90f)
            close()
        }
        drawPath(p, tint, style = Stroke(width = t))
    }

/**
 * A heart, drawn rather than typed.
 *
 * The reaction rail needs a heart and this app draws its own icons: no emoji anywhere in
 * the interface is the owner's own rule (guarded by NoEmojiInUiTest), and a font emoji also
 * looks different on every phone. Two arcs and two curves, filled when it is yours.
 */
@Composable
fun IconHeart(
    size: Dp = 22.dp,
    tint: Color = Color.White,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
) = Canvas(modifier.size(size)) {
    val w = this.size.width
    val t = w * 0.09f
    val p = Path().apply {
        moveTo(w * 0.50f, w * 0.86f)
        cubicTo(w * 0.06f, w * 0.58f, w * 0.10f, w * 0.20f, w * 0.30f, w * 0.18f)
        cubicTo(w * 0.42f, w * 0.17f, w * 0.48f, w * 0.26f, w * 0.50f, w * 0.32f)
        cubicTo(w * 0.52f, w * 0.26f, w * 0.58f, w * 0.17f, w * 0.70f, w * 0.18f)
        cubicTo(w * 0.90f, w * 0.20f, w * 0.94f, w * 0.58f, w * 0.50f, w * 0.86f)
        close()
    }
    if (filled) drawPath(p, tint) else drawPath(p, tint, style = Stroke(width = t))
}

@Composable
fun IconShare(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawLine(tint, Offset(w / 2f, w * 0.84f), Offset(w / 2f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.26f, w * 0.40f), Offset(w / 2f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.74f, w * 0.40f), Offset(w / 2f, w * 0.14f), t, StrokeCap.Round)
        drawArc(
            color = tint,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.08f, w * 0.30f),
            size = Size(w * 0.84f, w * 0.84f),
            style = Stroke(t)
        )
    }

@Composable
fun IconBack(size: Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawLine(tint, Offset(w * 0.62f, w * 0.16f), Offset(w * 0.30f, w * 0.50f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.30f, w * 0.50f), Offset(w * 0.62f, w * 0.84f), t, StrokeCap.Round)
    }

@Composable
fun IconSearch(size: Dp = 20.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.10f
        drawCircle(tint, radius = w * 0.30f, center = Offset(w * 0.42f, w * 0.42f), style = Stroke(t))
        drawLine(tint, Offset(w * 0.64f, w * 0.64f), Offset(w * 0.90f, w * 0.90f), t, StrokeCap.Round)
    }

@Composable
fun IconClose(size: Dp = 18.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.11f
        drawLine(tint, Offset(w * 0.18f, w * 0.18f), Offset(w * 0.82f, w * 0.82f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.82f, w * 0.18f), Offset(w * 0.18f, w * 0.82f), t, StrokeCap.Round)
    }

@Composable
fun IconHome(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val p = Path().apply {
            moveTo(w * 0.5f, w * 0.10f); lineTo(w * 0.93f, w * 0.46f)
            lineTo(w * 0.82f, w * 0.46f); lineTo(w * 0.82f, w * 0.90f)
            lineTo(w * 0.18f, w * 0.90f); lineTo(w * 0.18f, w * 0.46f)
            lineTo(w * 0.07f, w * 0.46f); close()
        }
        if (filled) drawPath(p, tint) else drawPath(p, tint, style = Stroke(w * 0.08f))
    }

@Composable
fun IconDownloads(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        drawCircle(tint, radius = w * 0.42f, center = Offset(w / 2f, w / 2f), style = Stroke(t))
        drawLine(tint, Offset(w / 2f, w * 0.26f), Offset(w / 2f, w * 0.66f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.33f, w * 0.50f), Offset(w / 2f, w * 0.68f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.67f, w * 0.50f), Offset(w / 2f, w * 0.68f), t, StrokeCap.Round)
    }

@Composable
fun IconProfile(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        if (filled) {
            drawCircle(tint, radius = w * 0.20f, center = Offset(w / 2f, w * 0.30f))
            drawArc(tint, 180f, 180f, true, Offset(w * 0.12f, w * 0.52f), Size(w * 0.76f, w * 0.72f))
        } else {
            drawCircle(tint, radius = w * 0.20f, center = Offset(w / 2f, w * 0.30f), style = Stroke(t))
            drawArc(tint, 180f, 180f, false, Offset(w * 0.12f, w * 0.52f), Size(w * 0.76f, w * 0.72f), style = Stroke(t))
        }
    }

@Composable
fun IconBell(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.085f
        val p = Path().apply {
            moveTo(w * 0.16f, w * 0.70f)
            lineTo(w * 0.26f, w * 0.56f); lineTo(w * 0.26f, w * 0.40f)
            cubicTo(w * 0.26f, w * 0.18f, w * 0.74f, w * 0.18f, w * 0.74f, w * 0.40f)
            lineTo(w * 0.74f, w * 0.56f); lineTo(w * 0.84f, w * 0.70f)
            close()
        }
        drawPath(p, tint, style = Stroke(t))
        drawArc(tint, 0f, 180f, false, Offset(w * 0.40f, w * 0.66f), Size(w * 0.20f, w * 0.20f), style = Stroke(t))
    }

@Composable
fun IconGear(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.085f
        drawCircle(tint, radius = w * 0.18f, center = Offset(w / 2f, w / 2f), style = Stroke(t))
        drawCircle(tint, radius = w * 0.38f, center = Offset(w / 2f, w / 2f), style = Stroke(t * 0.8f))
        for (i in 0 until 8) {
            val a = Math.toRadians((i * 45).toDouble())
            val cx = w / 2f + (w * 0.38f * kotlin.math.cos(a)).toFloat()
            val cy = w / 2f + (w * 0.38f * kotlin.math.sin(a)).toFloat()
            drawCircle(tint, radius = w * 0.055f, center = Offset(cx, cy))
        }
    }

@Composable
fun IconLock(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawArc(tint, 180f, 180f, false, Offset(w * 0.28f, w * 0.20f), Size(w * 0.44f, w * 0.44f), style = Stroke(t))
        drawRoundRect(
            tint,
            topLeft = Offset(w * 0.20f, w * 0.44f),
            size = Size(w * 0.60f, w * 0.40f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.07f)
        )
    }

@Composable
fun IconChevron(size: Dp = 18.dp, tint: Color = Color(0xFF8C8C8C), modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.10f
        drawLine(tint, Offset(w * 0.38f, w * 0.20f), Offset(w * 0.68f, w * 0.50f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, w * 0.50f), Offset(w * 0.38f, w * 0.80f), t, StrokeCap.Round)
    }

@Composable
fun IconStar(size: Dp = 12.dp, tint: Color = Color(0xFFF5C518), modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val p = Path()
        val cx = w / 2f; val cy = w / 2f; val outer = w * 0.5f; val inner = w * 0.22f
        for (i in 0 until 10) {
            val r = if (i % 2 == 0) outer else inner
            val a = Math.toRadians((-90 + i * 36).toDouble())
            val x = cx + (r * kotlin.math.cos(a)).toFloat()
            val y = cy + (r * kotlin.math.sin(a)).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        drawPath(p, tint)
    }

@Composable
fun IconPause(size: Dp = 26.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        drawRect(tint, Offset(w * 0.24f, w * 0.16f), Size(w * 0.16f, w * 0.68f))
        drawRect(tint, Offset(w * 0.60f, w * 0.16f), Size(w * 0.16f, w * 0.68f))
    }

@Composable
fun IconSkip(size: Dp = 30.dp, tint: Color = Color.White, back: Boolean = true, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.07f
        drawArc(
            color = tint,
            startAngle = if (back) 40f else 100f,
            sweepAngle = 280f,
            useCenter = false,
            topLeft = Offset(w * 0.14f, w * 0.14f),
            size = Size(w * 0.72f, w * 0.72f),
            style = Stroke(t)
        )
        val p = Path()
        if (back) {
            p.moveTo(w * 0.24f, w * 0.10f); p.lineTo(w * 0.40f, w * 0.02f); p.lineTo(w * 0.40f, w * 0.20f)
        } else {
            p.moveTo(w * 0.76f, w * 0.10f); p.lineTo(w * 0.60f, w * 0.02f); p.lineTo(w * 0.60f, w * 0.20f)
        }
        p.close()
        drawPath(p, tint)
    }

@Composable
fun IconExpand(size: Dp = 18.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.11f
        // four corner brackets
        drawLine(tint, Offset(w * 0.10f, w * 0.34f), Offset(w * 0.10f, w * 0.10f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.10f, w * 0.10f), Offset(w * 0.34f, w * 0.10f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.90f, w * 0.34f), Offset(w * 0.90f, w * 0.10f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.90f, w * 0.10f), Offset(w * 0.66f, w * 0.10f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.10f, w * 0.66f), Offset(w * 0.10f, w * 0.90f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.10f, w * 0.90f), Offset(w * 0.34f, w * 0.90f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.90f, w * 0.66f), Offset(w * 0.90f, w * 0.90f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.90f, w * 0.90f), Offset(w * 0.66f, w * 0.90f), t, StrokeCap.Round)
    }

@Composable
fun IconHistory(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawArc(
            color = tint, startAngle = 40f, sweepAngle = 280f, useCenter = false,
            topLeft = Offset(w * 0.12f, w * 0.12f), size = Size(w * 0.76f, w * 0.76f), style = Stroke(t)
        )
        drawLine(tint, Offset(w * 0.50f, w * 0.30f), Offset(w * 0.50f, w * 0.52f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.50f, w * 0.52f), Offset(w * 0.68f, w * 0.62f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, w * 0.10f), Offset(w * 0.22f, w * 0.30f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.22f, w * 0.30f), Offset(w * 0.42f, w * 0.30f), t, StrokeCap.Round)
    }

@Composable
fun IconMute(size: Dp = 20.dp, tint: Color = Color.White, muted: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        val p = Path().apply {
            moveTo(w * 0.10f, w * 0.36f); lineTo(w * 0.28f, w * 0.36f); lineTo(w * 0.50f, w * 0.16f)
            lineTo(w * 0.50f, w * 0.84f); lineTo(w * 0.28f, w * 0.64f); lineTo(w * 0.10f, w * 0.64f); close()
        }
        drawPath(p, tint)
        if (muted) {
            drawLine(tint, Offset(w * 0.62f, w * 0.36f), Offset(w * 0.90f, w * 0.64f), t, StrokeCap.Round)
            drawLine(tint, Offset(w * 0.90f, w * 0.36f), Offset(w * 0.62f, w * 0.64f), t, StrokeCap.Round)
        } else {
            drawArc(tint, -55f, 110f, false, Offset(w * 0.44f, w * 0.28f), Size(w * 0.34f, w * 0.44f), style = Stroke(t))
            drawArc(tint, -55f, 110f, false, Offset(w * 0.52f, w * 0.16f), Size(w * 0.48f, w * 0.68f), style = Stroke(t))
        }
    }

@Composable
fun IconSubtitle(size: Dp = 20.dp, tint: Color = Color.White, on: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        drawRoundRect(
            color = tint, topLeft = Offset(w * 0.08f, w * 0.20f), size = Size(w * 0.84f, w * 0.60f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f),
            style = if (on) androidx.compose.ui.graphics.drawscope.Fill else Stroke(t)
        )
        val ink = if (on) Color.Black else tint
        drawLine(ink, Offset(w * 0.22f, w * 0.45f), Offset(w * 0.46f, w * 0.45f), t, StrokeCap.Round)
        drawLine(ink, Offset(w * 0.56f, w * 0.45f), Offset(w * 0.78f, w * 0.45f), t, StrokeCap.Round)
        drawLine(ink, Offset(w * 0.22f, w * 0.62f), Offset(w * 0.38f, w * 0.62f), t, StrokeCap.Round)
        drawLine(ink, Offset(w * 0.48f, w * 0.62f), Offset(w * 0.78f, w * 0.62f), t, StrokeCap.Round)
    }

@Composable
fun IconQuality(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.085f
        drawRoundRect(
            color = tint, topLeft = Offset(w * 0.08f, w * 0.22f), size = Size(w * 0.84f, w * 0.56f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f), style = Stroke(t)
        )
        drawLine(tint, Offset(w * 0.26f, w * 0.38f), Offset(w * 0.26f, w * 0.62f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.26f, w * 0.50f), Offset(w * 0.44f, w * 0.50f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.44f, w * 0.38f), Offset(w * 0.44f, w * 0.62f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.58f, w * 0.38f), Offset(w * 0.58f, w * 0.62f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.58f, w * 0.62f), Offset(w * 0.76f, w * 0.62f), t, StrokeCap.Round)
    }

@Composable
fun IconFit(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.085f
        drawRoundRect(
            color = tint, topLeft = Offset(w * 0.08f, w * 0.24f), size = Size(w * 0.84f, w * 0.52f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.06f), style = Stroke(t)
        )
        drawLine(tint, Offset(w * 0.34f, w * 0.40f), Offset(w * 0.34f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.66f, w * 0.40f), Offset(w * 0.66f, w * 0.60f), t, StrokeCap.Round)
    }

@Composable
fun IconEpisodes(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        drawLine(tint, Offset(w * 0.16f, w * 0.28f), Offset(w * 0.84f, w * 0.28f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, w * 0.50f), Offset(w * 0.84f, w * 0.50f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.16f, w * 0.72f), Offset(w * 0.60f, w * 0.72f), t, StrokeCap.Round)
    }

/** Sun mark for the brightness read-out. Drawn, like every other icon here. */
@Composable
fun IconBrightness(size: Dp = 18.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val c = Offset(w / 2f, w / 2f)
        drawCircle(tint, radius = w * 0.20f, center = c)
        val t = w * 0.08f
        for (i in 0 until 8) {
            val a = Math.PI / 4 * i
            val inner = w * 0.30f
            val outer = w * 0.44f
            drawLine(
                tint,
                Offset(c.x + (Math.cos(a) * inner).toFloat(), c.y + (Math.sin(a) * inner).toFloat()),
                Offset(c.x + (Math.cos(a) * outer).toFloat(), c.y + (Math.sin(a) * outer).toFloat()),
                t, StrokeCap.Round
            )
        }
    }

/** Previous and next: a triangle against a bar, the way every player draws it. */
@Composable
fun IconStep(size: Dp = 22.dp, tint: Color = Color.White, forward: Boolean = true, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val bar = w * 0.085f
        val p = Path()
        if (forward) {
            p.moveTo(w * 0.14f, w * 0.16f); p.lineTo(w * 0.70f, w * 0.50f); p.lineTo(w * 0.14f, w * 0.84f); p.close()
            drawPath(p, tint)
            drawLine(tint, Offset(w * 0.80f, w * 0.16f), Offset(w * 0.80f, w * 0.84f), bar, StrokeCap.Round)
        } else {
            p.moveTo(w * 0.86f, w * 0.16f); p.lineTo(w * 0.30f, w * 0.50f); p.lineTo(w * 0.86f, w * 0.84f); p.close()
            drawPath(p, tint)
            drawLine(tint, Offset(w * 0.20f, w * 0.16f), Offset(w * 0.20f, w * 0.84f), bar, StrokeCap.Round)
        }
    }

/**
 * চোখ — পাসওয়ার্ড দেখানো/লুকানোর জন্য। মালিকের চাওয়া: আইকন দিয়েই show/hide।
 * বাইরের কোনো আইকন লাইব্রেরি টানা হয় না, তাই APK-র আকার বাড়ে না।
 */
@Composable
fun IconEye(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        val lid = Path().apply {
            // cubicTo, quadratic নয় — Compose-এর quadraticBezierTo deprecated,
            // BOM বদলালে বিল্ড ভাঙার ঝুঁকি নেওয়ার দরকার নেই।
            moveTo(w * 0.06f, w * 0.50f)
            cubicTo(w * 0.30f, w * 0.16f, w * 0.70f, w * 0.16f, w * 0.94f, w * 0.50f)
            cubicTo(w * 0.70f, w * 0.84f, w * 0.30f, w * 0.84f, w * 0.06f, w * 0.50f)
            close()
        }
        drawPath(lid, tint, style = Stroke(width = t, cap = StrokeCap.Round))
        drawCircle(tint, radius = w * 0.145f, center = Offset(w * 0.50f, w * 0.50f))
    }

/** চোখের উপর কাটা দাগ — পাসওয়ার্ড লুকানো আছে। */
@Composable
fun IconEyeOff(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        val lid = Path().apply {
            // cubicTo, quadratic নয় — Compose-এর quadraticBezierTo deprecated,
            // BOM বদলালে বিল্ড ভাঙার ঝুঁকি নেওয়ার দরকার নেই।
            moveTo(w * 0.06f, w * 0.50f)
            cubicTo(w * 0.30f, w * 0.16f, w * 0.70f, w * 0.16f, w * 0.94f, w * 0.50f)
            cubicTo(w * 0.70f, w * 0.84f, w * 0.30f, w * 0.84f, w * 0.06f, w * 0.50f)
            close()
        }
        drawPath(lid, tint, style = Stroke(width = t, cap = StrokeCap.Round))
        drawCircle(tint, radius = w * 0.145f, center = Offset(w * 0.50f, w * 0.50f))
        drawLine(tint, Offset(w * 0.14f, w * 0.86f), Offset(w * 0.86f, w * 0.14f), t * 1.15f, StrokeCap.Round)
    }

/** ছোট ফাঁকা বৃত্ত — নিয়মটা এখনো পূরণ হয়নি (টিকের বিপরীত)। */
@Composable
fun IconDot(size: Dp = 16.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        drawCircle(tint, radius = w * 0.28f, center = Offset(w / 2f, w / 2f), style = Stroke(width = w * 0.12f))
    }

/**
 * Clips: a short vertical film, the way the short-video sections mark themselves — a tall
 * frame with a play mark inside it. Drawn here rather than imported so the whole bar keeps
 * one line weight and one geometry.
 */
@Composable
fun IconClips(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        val left = w * 0.24f
        val right = w * 0.76f
        val top = w * 0.13f
        val bottom = w * 0.87f
        if (filled) {
            drawRoundRect(
                tint,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            )
        } else {
            drawRoundRect(
                tint,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
                style = Stroke(t),
            )
        }
        val play = Path().apply {
            moveTo(w * 0.43f, w * 0.36f)
            lineTo(w * 0.43f, w * 0.64f)
            lineTo(w * 0.63f, w * 0.50f)
            close()
        }
        drawPath(play, if (filled) Color.Black else tint)
    }

/** Music: one note, same weight as the rest of the bar. */
@Composable
fun IconMusic(size: Dp = 24.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.08f
        drawLine(tint, Offset(w * 0.42f, w * 0.20f), Offset(w * 0.42f, w * 0.70f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.72f, w * 0.14f), Offset(w * 0.72f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.42f, w * 0.20f), Offset(w * 0.72f, w * 0.14f), t, StrokeCap.Round)
        if (filled) {
            drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.30f, w * 0.72f))
            drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.60f, w * 0.62f))
        } else {
            drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.30f, w * 0.72f), style = Stroke(t))
            drawCircle(tint, radius = w * 0.13f, center = Offset(w * 0.60f, w * 0.62f), style = Stroke(t))
        }
    }

/**
 * The floating-window icon: a screen with a smaller screen dropping into its corner.
 * Drawn rather than shipped, like every other icon here, so it scales and tints with the
 * rest of the player chrome.
 */
@Composable
fun IconPipOut(size: Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.09f)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.06f, h * 0.12f),
            size = Size(w * 0.88f, h * 0.76f),
            cornerRadius = CornerRadius(w * 0.1f, w * 0.1f),
            style = stroke,
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.46f, h * 0.44f),
            size = Size(w * 0.44f, h * 0.38f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
        )
    }
}

/**
 * The share mark the Live source app uses (owner, 2026-11-22): three nodes joined
 * by two lines — the Android share glyph — NOT the upload arrow of [IconShare].
 * Drawn here so the Live player can carry the source's own icon.
 */
@Composable
fun IconShareNodes(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.075f
        val left = Offset(w * 0.22f, w * 0.50f)
        val topRight = Offset(w * 0.76f, w * 0.20f)
        val bottomRight = Offset(w * 0.76f, w * 0.80f)
        drawLine(tint, left, topRight, t, StrokeCap.Round)
        drawLine(tint, left, bottomRight, t, StrokeCap.Round)
        for (c in listOf(left, topRight, bottomRight)) {
            drawCircle(tint, radius = w * 0.115f, center = c, style = Stroke(t))
            drawCircle(color = Color.Black.copy(alpha = 0f), radius = w * 0.115f, center = c)
        }
    }

/**
 * The Live source app's first player icon (owner, 2026-11-22): four diagonal
 * arrows pointing OUT at the corners — one tap cycles Fit / Zoom / Stretch,
 * no pop-up ever. Drawn, like every icon here.
 */
@Composable
fun IconZoomArrows(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // top-left arrow: shaft out to the corner, head along both edges
        drawLine(tint, Offset(w * 0.42f, w * 0.42f), Offset(w * 0.14f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, w * 0.34f), Offset(w * 0.14f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, w * 0.14f), Offset(w * 0.34f, w * 0.14f), t, StrokeCap.Round)
        // top-right
        drawLine(tint, Offset(w * 0.58f, w * 0.42f), Offset(w * 0.86f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.86f, w * 0.34f), Offset(w * 0.86f, w * 0.14f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.86f, w * 0.14f), Offset(w * 0.66f, w * 0.14f), t, StrokeCap.Round)
        // bottom-left
        drawLine(tint, Offset(w * 0.42f, w * 0.58f), Offset(w * 0.14f, w * 0.86f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, w * 0.66f), Offset(w * 0.14f, w * 0.86f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.14f, w * 0.86f), Offset(w * 0.34f, w * 0.86f), t, StrokeCap.Round)
        // bottom-right
        drawLine(tint, Offset(w * 0.58f, w * 0.58f), Offset(w * 0.86f, w * 0.86f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.86f, w * 0.66f), Offset(w * 0.86f, w * 0.86f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.86f, w * 0.86f), Offset(w * 0.66f, w * 0.86f), t, StrokeCap.Round)
    }

/**
 * The same four arrows pointing IN — the way the source app's full-screen
 * picture offers to shrink back (owner, 2026-11-22).
 */
@Composable
fun IconShrinkArrows(size: Dp = 22.dp, tint: Color = Color.White, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.09f
        // top-left arrow pointing in (down-right)
        drawLine(tint, Offset(w * 0.14f, w * 0.14f), Offset(w * 0.40f, w * 0.40f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.20f, w * 0.40f), Offset(w * 0.40f, w * 0.40f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.40f, w * 0.20f), Offset(w * 0.40f, w * 0.40f), t, StrokeCap.Round)
        // top-right pointing in (down-left)
        drawLine(tint, Offset(w * 0.86f, w * 0.14f), Offset(w * 0.60f, w * 0.40f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.80f, w * 0.40f), Offset(w * 0.60f, w * 0.40f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.60f, w * 0.20f), Offset(w * 0.60f, w * 0.40f), t, StrokeCap.Round)
        // bottom-left pointing in (up-right)
        drawLine(tint, Offset(w * 0.14f, w * 0.86f), Offset(w * 0.40f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.20f, w * 0.60f), Offset(w * 0.40f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.40f, w * 0.80f), Offset(w * 0.40f, w * 0.60f), t, StrokeCap.Round)
        // bottom-right pointing in (up-left)
        drawLine(tint, Offset(w * 0.86f, w * 0.86f), Offset(w * 0.60f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.80f, w * 0.60f), Offset(w * 0.60f, w * 0.60f), t, StrokeCap.Round)
        drawLine(tint, Offset(w * 0.60f, w * 0.80f), Offset(w * 0.60f, w * 0.60f), t, StrokeCap.Round)
    }

/**
 * The Live source app's skip (owner, 2026-11-22): TWO filled triangles, not the
 * circular 10-second rewind arrow of [IconSkip].
 */
@Composable
fun IconSkipDouble(size: Dp = 24.dp, tint: Color = Color.White, back: Boolean = true, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        fun tri(x0: Float): Path = Path().apply {
            if (back) {
                moveTo(x0 + w * 0.20f, w * 0.18f); lineTo(x0, w * 0.50f); lineTo(x0 + w * 0.20f, w * 0.82f)
            } else {
                moveTo(x0, w * 0.18f); lineTo(x0 + w * 0.20f, w * 0.50f); lineTo(x0, w * 0.82f)
            }
            close()
        }
        if (back) {
            drawPath(tri(w * 0.52f), tint)
            drawPath(tri(w * 0.26f), tint)
        } else {
            drawPath(tri(w * 0.28f), tint)
            drawPath(tri(w * 0.54f), tint)
        }
    }

/** A heart for Live TV favourites — the reference app's own mark (owner, 2026-11-22). */
@Composable
fun IconHeart(size: Dp = 22.dp, tint: Color = Color.White, filled: Boolean = false, modifier: Modifier = Modifier) =
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val t = w * 0.085f
        val p = Path().apply {
            moveTo(w * 0.50f, w * 0.86f)
            cubicTo(w * 0.06f, w * 0.58f, w * 0.10f, w * 0.20f, w * 0.30f, w * 0.18f)
            cubicTo(w * 0.42f, w * 0.17f, w * 0.48f, w * 0.26f, w * 0.50f, w * 0.32f)
            cubicTo(w * 0.52f, w * 0.26f, w * 0.58f, w * 0.17f, w * 0.70f, w * 0.18f)
            cubicTo(w * 0.90f, w * 0.20f, w * 0.94f, w * 0.58f, w * 0.50f, w * 0.86f)
            close()
        }
        if (filled) drawPath(p, tint) else drawPath(p, tint, style = Stroke(width = t, cap = StrokeCap.Round))
    }
