package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
