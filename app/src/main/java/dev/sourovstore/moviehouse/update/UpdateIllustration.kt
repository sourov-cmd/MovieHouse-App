package dev.sourovstore.moviehouse.update

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.theme.MhRed

/**
 * THE UPDATE ILLUSTRATION (owner, 2026-11-25 — the reference app's update
 * screen, measured from his own recording of it, then his own direction
 * on top): a person standing before the screen the update belongs to —
 * the phone in this app, the TV in the TV app ([tv] picks the screen) —
 * with the gears of the update beside him.
 *
 * His choreography, exactly: BEFORE the update starts he jumps for joy,
 * both hands raised, looking at the screen. WHILE the update runs he
 * does not jump — he stands at the screen and turns its gear with his
 * hand, and the big gear behind the screen turns with it. When the
 * download finishes he goes back to jumping.
 *
 * Drawn, not filmed: the whole scene is flat shapes in the app's own
 * colours, animated by Compose — no video file, no downloaded art, so it
 * weighs nothing and can never fail to load on a slow connection.
 */
@Composable
fun UpdateIllustration(working: Boolean, tv: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "update-illustration")
    // The jump: up, down, then a rest — a person celebrating, not a
    // bouncing ball. Masked to zero while he works.
    val jump by transition.animateFloat(
        initialValue = 0f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            keyframes {
                durationMillis = 1900
                0f at 0
                -15f at 280 with FastOutSlowInEasing
                0f at 560 with FastOutSlowInEasing
                0f at 1900
            },
        ),
        label = "jump",
    )
    val gearTurn by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "gear",
    )
    val blend by animateFloatAsState(
        targetValue = if (working) 1f else 0f,
        animationSpec = tween(380),
        label = "arm-blend",
    )
    val jumpNow = if (working) 0f else jump
    val gearAngle = if (working) gearTurn else 18f

    Box(
        modifier
            .fillMaxWidth()
            .height(198.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF11161F)),
    ) {
        // The still scene: the screen, the big gear behind it, the plant.
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val ground = h * 0.94f
            // The screen the update belongs to.
            if (tv) {
                val dw = w * 0.52f
                val dh = dw * 9f / 16f
                val dx = w * 0.40f
                val dy = ground - dh - h * 0.10f
                // The big gear, turning behind the screen's top-left.
                drawGear(Offset(dx + dw * 0.06f, dy + dh * 0.10f), w * 0.075f, gearAngle, Color(0xFFF6A21E))
                drawRoundRect(
                    color = Color(0xFFF4F6FB),
                    topLeft = Offset(dx, dy),
                    size = Size(dw, dh),
                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                )
                drawUpdateWord(Offset(dx + dw / 2, dy + dh * 0.54f), w * 0.040f)
                // The stand.
                drawRect(
                    color = Color(0xFFF4F6FB),
                    topLeft = Offset(dx + dw * 0.46f, dy + dh),
                    size = Size(dw * 0.08f, h * 0.055f),
                )
                drawRoundRect(
                    color = Color(0xFFF4F6FB),
                    topLeft = Offset(dx + dw * 0.30f, ground - h * 0.045f),
                    size = Size(dw * 0.40f, h * 0.018f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
            } else {
                val dw = w * 0.26f
                val dh = h * 0.80f
                val dx = w * 0.44f
                val dy = ground - dh
                drawGear(Offset(dx + dw * 0.10f, dy + dh * 0.10f), w * 0.070f, gearAngle, Color(0xFFF6A21E))
                drawRoundRect(
                    color = Color(0xFFF4F6FB),
                    topLeft = Offset(dx, dy),
                    size = Size(dw, dh),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                )
                // The notch.
                drawRoundRect(
                    color = Color(0xFF11161F),
                    topLeft = Offset(dx + dw * 0.32f, dy + dh * 0.035f),
                    size = Size(dw * 0.36f, dh * 0.035f),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
                drawUpdateWord(Offset(dx + dw / 2, dy + dh * 0.52f), w * 0.038f)
                // Two faint lines under the word, the page he is reading.
                drawRoundRect(
                    color = Color(0xFFD8DEE9),
                    topLeft = Offset(dx + dw * 0.22f, dy + dh * 0.60f),
                    size = Size(dw * 0.56f, dh * 0.016f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
                drawRoundRect(
                    color = Color(0xFFD8DEE9),
                    topLeft = Offset(dx + dw * 0.30f, dy + dh * 0.66f),
                    size = Size(dw * 0.40f, dh * 0.016f),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                )
            }
            // Little dots of machinery dust around the screen.
            val dot = Color(0xFF3A4356)
            drawCircle(dot, w * 0.012f, Offset(w * 0.80f, h * 0.30f))
            drawCircle(dot, w * 0.009f, Offset(w * 0.845f, h * 0.42f))
            drawCircle(dot, w * 0.014f, Offset(w * 0.775f, h * 0.52f))
            // The plant.
            val px = w * 0.865f
            drawLine(Color(0xFF2E7D4F), Offset(px, ground - h * 0.16f), Offset(px - w * 0.03f, ground - h * 0.30f), strokeWidth = w * 0.008f, cap = StrokeCap.Round)
            drawLine(Color(0xFF2E7D4F), Offset(px, ground - h * 0.16f), Offset(px + w * 0.028f, ground - h * 0.27f), strokeWidth = w * 0.008f, cap = StrokeCap.Round)
            drawCircle(Color(0xFF43A05F), w * 0.026f, Offset(px - w * 0.038f, ground - h * 0.315f))
            drawCircle(Color(0xFF43A05F), w * 0.022f, Offset(px + w * 0.034f, ground - h * 0.285f))
            drawCircle(Color(0xFF43A05F), w * 0.019f, Offset(px + w * 0.002f, ground - h * 0.345f))
            val potW = w * 0.085f
            drawRoundRect(
                color = Color(0xFF232B3A),
                topLeft = Offset(px - potW / 2, ground - h * 0.15f),
                size = Size(potW, h * 0.15f),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
            )
        }
        // The person — his own layer, so the jump moves him and not the
        // room. His right hand carries the small gear: raised with it in
        // joy, or extended to the screen, turning it, while he works.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = jumpNow * density },
        ) {
            val w = size.width
            val h = size.height
            val ground = h * 0.94f
            val cx = w * 0.335f // his centre line
            val skin = Color(0xFFF0BE96)
            val hair = Color(0xFF20242C)
            val pants = Color(0xFF1D2735)
            val limb = w * 0.030f
            // Legs and shoes.
            drawLine(pants, Offset(cx - w * 0.012f, ground - h * 0.30f), Offset(cx - w * 0.045f, ground - h * 0.015f), strokeWidth = limb, cap = StrokeCap.Round)
            drawLine(pants, Offset(cx + w * 0.014f, ground - h * 0.30f), Offset(cx + w * 0.052f, ground - h * 0.015f), strokeWidth = limb, cap = StrokeCap.Round)
            drawCircle(MhRed, w * 0.016f, Offset(cx - w * 0.048f, ground - h * 0.008f))
            drawCircle(MhRed, w * 0.016f, Offset(cx + w * 0.055f, ground - h * 0.008f))
            // Torso — the brand shirt.
            drawRoundRect(
                color = MhRed,
                topLeft = Offset(cx - w * 0.052f, ground - h * 0.565f),
                size = Size(w * 0.104f, h * 0.275f),
                cornerRadius = CornerRadius(w * 0.035f, w * 0.035f),
            )
            // Arms: shoulders at the torso's top corners; the hand points
            // travel with [blend] between the two poses.
            val shoulderL = Offset(cx - w * 0.045f, ground - h * 0.53f)
            val shoulderR = Offset(cx + w * 0.045f, ground - h * 0.53f)
            val handL = lerpOffset(Offset(cx - w * 0.125f, ground - h * 0.80f), Offset(cx - w * 0.085f, ground - h * 0.33f), blend)
            val handR = lerpOffset(Offset(cx + w * 0.125f, ground - h * 0.82f), Offset(cx + w * 0.148f, ground - h * 0.60f), blend)
            drawLine(MhRed, shoulderL, handL, strokeWidth = limb, cap = StrokeCap.Round)
            drawLine(MhRed, shoulderR, handR, strokeWidth = limb, cap = StrokeCap.Round)
            drawCircle(skin, w * 0.014f, handL)
            // Head, looking at the screen (a touch right of centre).
            val headC = Offset(cx + w * 0.006f, ground - h * 0.665f)
            drawCircle(skin, w * 0.040f, headC)
            drawCircle(hair, w * 0.040f, Offset(headC.x - w * 0.006f, headC.y - h * 0.018f))
            drawCircle(skin, w * 0.034f, Offset(headC.x + w * 0.004f, headC.y + h * 0.006f))
            // The small gear in his right hand — still in joy, turning at
            // the screen while he works.
            drawGear(handR, w * 0.034f, if (working) gearAngle else 0f, MhRed)
            drawCircle(skin, w * 0.013f, handR)
        }
    }
}

private fun lerpOffset(a: Offset, b: Offset, t: Float): Offset =
    Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** One gear: eight teeth around a ring with a hole — the update's own cog. */
private fun DrawScope.drawGear(centre: Offset, radius: Float, angleDeg: Float, color: Color) {
    withTransform({ rotate(angleDeg, centre) }) {
        for (i in 0 until 8) {
            withTransform({ rotate(i * 45f, centre) }) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(centre.x - radius * 0.20f, centre.y - radius * 1.28f),
                    size = Size(radius * 0.40f, radius * 0.55f),
                    cornerRadius = CornerRadius(radius * 0.10f, radius * 0.10f),
                )
            }
        }
        drawCircle(color, radius, centre)
        drawCircle(Color(0xFF11161F), radius * 0.42f, centre)
    }
}

/** The word on the screen he is looking at. */
private fun DrawScope.drawUpdateWord(centre: Offset, textSizePx: Float) {
    drawContext.canvas.nativeCanvas.apply {
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.rgb(0xE5, 0x39, 0x35)
            textSize = textSizePx
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD,
            )
            isAntiAlias = true
        }
        drawText("UPDATE", centre.x, centre.y, paint)
    }
}
