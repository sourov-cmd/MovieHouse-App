package dev.sourovstore.moviehouse.ui.clips

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.TriangleDir
import dev.sourovstore.moviehouse.ui.common.TriangleGlyph

/*
 * "SWIPE UP FOR THE NEXT VIDEO" (owner, 2026-09-30, round 5)
 * ---------------------------------------------------------------------------------
 * *“শর্টসের জন্যও মানে Clips এর জন্য একটা Gesture বানান সেটাতে শুধু দেখাবে কিভাবে পরের ভিডিওটা
 * আনবে মানে উপরে যে উঠিয়ে দিলে(scroll) পরের ভিডিও আসে”*. Clips had no hint at all.
 *
 * What TikTok, Reels and Shorts do on a first visit, and so what this does, once:
 *  - the page dims a little and a white hand swipes from low to high, leaving a trail;
 *  - the feed itself lifts a little and settles back (ClipsScreen drives the pager), so
 *    the next video peeks in from below — the hint shows the real thing, not a drawing;
 *  - "Swipe up" / "for the next video" under it.
 * A real swipe on it moves to the next video; a tap just closes it. Either way it is
 * never shown again (Settings.clipsCoachDone).
 */

/** Length of one swipe of the hand, and so of one lift of the feed. */
const val CLIPS_COACH_CYCLE_MS = 1800

/** Where the hand is at [p] (0..1 of a cycle): fingertip height (fraction of the screen) and opacity. */
internal data class SwipeFrame(val y: Float, val alpha: Float, val trailFrom: Float, val press: Float)

internal fun swipeFrame(p: Float): SwipeFrame {
    val start = 0.60f
    val end = 0.28f
    return when {
        p < 0.14f -> SwipeFrame(start, p / 0.14f, start, (p / 0.14f))
        p < 0.62f -> {
            val t = (p - 0.14f) / 0.48f
            val e = t * t * (3 - 2 * t)
            SwipeFrame(start + (end - start) * e, 1f, start, 1f)
        }
        p < 0.82f -> {
            val t = (p - 0.62f) / 0.20f
            SwipeFrame(end, 1f - t, start, 1f - t)
        }
        else -> SwipeFrame(start, 0f, start, 0f)
    }
}

/** The coach, running. [onSwipeUp] when the viewer swipes up on it, [onTap] when they tap it. */
@Composable
fun ClipsSwipeCoach(onSwipeUp: () -> Unit, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val clock = rememberInfiniteTransition(label = "clipsCoach")
    val p by clock.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(CLIPS_COACH_CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "clipsCoachP",
    )
    val drag = remember { floatArrayOf(0f) }
    ClipsSwipeCoachFrame(
        p,
        modifier
            .pointerInput(Unit) { detectTapGestures { onTap() } }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { drag[0] = 0f },
                    onVerticalDrag = { change, dy -> drag[0] += dy; change.consume() },
                    onDragEnd = { if (drag[0] < -40f) onSwipeUp() else onTap() },
                )
            },
    )
}

/** One fixed moment of the coach; separate so a test can render chosen moments. */
@Composable
fun ClipsSwipeCoachFrame(progress: Float, modifier: Modifier = Modifier) {
    val f = swipeFrame(progress)
    Box(modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.25f),
                    0.5f to Color.Black.copy(alpha = 0.45f),
                    1f to Color.Black.copy(alpha = 0.60f),
                )
            )
        )
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            val tip = Offset(w * 0.5f, h * f.y)
            if (f.alpha > 0.01f && f.trailFrom > f.y + 0.01f) {
                // The trail the finger leaves: widest and brightest right under the finger.
                drawLine(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.55f * f.alpha), Color.White.copy(alpha = 0f)),
                        startY = tip.y, endY = h * f.trailFrom,
                    ),
                    tip, Offset(tip.x, h * f.trailFrom),
                    strokeWidth = w * 0.035f, cap = StrokeCap.Round,
                )
            }
            if (f.alpha > 0.01f) swipeHand(tip, w * 0.19f, f.alpha, f.press)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 96.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    TriangleGlyph(TriangleDir.Down, 10.dp, Color.White, modifier = Modifier.rotate(180f))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Swipe up", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "for the next video",
                color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** A white hand with a dark edge (readable on a bright frame), fingertip on [tip]. */
private fun DrawScope.swipeHand(tip: Offset, s: Float, alpha: Float, press: Float) {
    val discR = s * 0.20f * (1f + 0.15f * press)
    drawCircle(Color.Black.copy(alpha = 0.22f * alpha), discR * 1.45f, tip)
    drawCircle(Color.White.copy(alpha = 0.34f * alpha), discR, tip)
    drawCircle(Color.White.copy(alpha = 0.55f * alpha * press), discR * 1.22f, tip, style = Stroke(width = s * 0.035f))
    handShape(tip, s, Color.Black.copy(alpha = 0.62f * alpha), 1.26f)
    handShape(tip, s, Color.White.copy(alpha = alpha), 1f)
}

private fun DrawScope.handShape(tip: Offset, s: Float, color: Color, bulk: Float) {
    drawLine(
        color, Offset(tip.x + s * 0.02f, tip.y + s * 0.13f), Offset(tip.x + s * 0.10f, tip.y + s * 0.46f),
        strokeWidth = s * 0.175f * bulk, cap = StrokeCap.Round,
    )
    val pw = s * 0.46f * bulk
    val ph = s * 0.48f * bulk
    val cx = tip.x + s * 0.20f
    val cy = tip.y + s * 0.68f
    drawRoundRect(
        color, topLeft = Offset(cx - pw / 2f, cy - ph / 2f), size = Size(pw, ph),
        cornerRadius = CornerRadius(s * 0.20f * bulk, s * 0.20f * bulk),
    )
    drawLine(
        color, Offset(tip.x - s * 0.07f, tip.y + s * 0.78f), Offset(tip.x + s * 0.07f, tip.y + s * 0.60f),
        strokeWidth = s * 0.155f * bulk, cap = StrokeCap.Round,
    )
}
