package dev.sourovstore.moviehouse.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.CornerRadius
import dev.sourovstore.moviehouse.ui.theme.MhRed

/**
 * The live hand that demonstrates a player gesture, the way Facebook, Instagram and
 * YouTube demonstrate theirs: a hand that actually performs the movement on top of the
 * running picture instead of a line of text that describes it.
 *
 * The motion is pure arithmetic in [coachFrame] - it takes the loop position and returns
 * where the finger is, how hard it presses, which rings are expanding and what the drag
 * trail looks like. Nothing about it touches Android, so every millisecond of every
 * gesture is checked in unit tests, and the drawing code below only has to paint what the
 * frame says. Coordinates are fractions of the box the demo is drawn in (0..1), so the
 * same numbers work on any screen size or orientation.
 */
enum class CoachGesture { DOUBLE_TAP, HOLD, SLIDE_BRIGHTNESS, SLIDE_VOLUME, PINCH }

/**
 * Where one finger is (fraction of the box), how far it is pressed down (0..1), and
 * whether it is the mirrored hand - the second finger of a pinch comes in from the other
 * side, so the two hands face each other the way real fingers do.
 */
data class CoachTouch(val x: Float, val y: Float, val press: Float, val mirrored: Boolean = false)

/** One expanding ring left behind by a touch. [radius] is a fraction of the box width. */
data class CoachRipple(val x: Float, val y: Float, val radius: Float, val alpha: Float)

/**
 * One frame of a gesture demonstration.
 *
 * @param primary the finger that is always present
 * @param secondary the second finger, pinch only
 * @param ripples rings currently expanding, oldest first
 * @param trail the path the finger has already dragged along, empty unless dragging
 * @param badgeAlpha how visible the "what this does" badge is, 0..1
 * @param fade whole-demo opacity, dips at the loop seam so the reset is not a jump
 */
data class CoachFrame(
    val primary: CoachTouch,
    val secondary: CoachTouch? = null,
    val ripples: List<CoachRipple> = emptyList(),
    val trail: List<CoachTouch> = emptyList(),
    val badgeAlpha: Float = 0f,
    val fade: Float = 1f,
)

/** How long one demonstration of [g] takes before it starts again. */
fun coachLoopMs(g: CoachGesture): Int = when (g) {
    CoachGesture.DOUBLE_TAP -> 2200
    CoachGesture.HOLD -> 2800
    CoachGesture.SLIDE_BRIGHTNESS, CoachGesture.SLIDE_VOLUME -> 2600
    CoachGesture.PINCH -> 2800
}

/** 0 before [from], 1 after [to], linear in between. */
internal fun coachSpan(p: Float, from: Float, to: Float): Float =
    if (to <= from) (if (p >= to) 1f else 0f) else ((p - from) / (to - from)).coerceIn(0f, 1f)

/** Slow in, slow out. Keeps the hand from starting and stopping abruptly. */
internal fun coachEase(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

/** Press profile of a single tap that starts at [at] - down fast, up a little slower. */
internal fun tapPress(p: Float, at: Float): Float {
    val down = coachSpan(p, at - 0.03f, at)
    val up = coachSpan(p, at + 0.04f, at + 0.13f)
    return (down * (1f - up)).coerceIn(0f, 1f)
}

/** The ring a tap at [at] leaves behind, or null once it has finished expanding. */
internal fun tapRipple(p: Float, at: Float, x: Float, y: Float, life: Float = 0.30f): CoachRipple? {
    if (p < at || p > at + life) return null
    val age = coachSpan(p, at, at + life)
    return CoachRipple(x, y, 0.025f + 0.085f * coachEase(age), (1f - age) * 0.9f)
}

private const val EDGE_X = 0.78f
private const val LEFT_X = 0.22f
private const val MID_Y = 0.36f

/** Hand height as a fraction of the shorter side of the box. */
const val COACH_HAND_FRACTION = 0.26f

/**
 * How far down a fingertip may sit. The hand hangs below its own fingertip, so a tip any
 * lower than this would have its palm cut off by the bottom of the screen - which is
 * exactly what a first draft of this did on a 1560x720 phone in landscape.
 */
const val COACH_TIP_MAX_Y = 0.70f

/** Where the tip card starts, as a fraction of the height. */
const val COACH_CARD_TOP_Y = 0.62f

/** Left and right edge of that card, as fractions of the width. */
const val COACH_CARD_LEFT_X = 0.28f
const val COACH_CARD_RIGHT_X = 0.72f

/**
 * The lowest a fingertip may sit while it is in front of the tip card. Any lower and the
 * card covers the palm, which is what the first cut of the animation did on the "Hold for
 * speed" page.
 */
const val COACH_TIP_CARD_Y = 0.38f

/**
 * The whole animation of one gesture, as a function of the loop position [p] (0..1).
 * Deterministic: the same p always gives the same frame, and p = 0 and p = 1 match, so
 * the loop has no seam.
 */
fun coachFrame(gesture: CoachGesture, p: Float): CoachFrame {
    val t = p.coerceIn(0f, 1f)
    val fade = coachSpan(t, 0f, 0.07f) * (1f - coachSpan(t, 0.93f, 1f))
    return when (gesture) {
        CoachGesture.DOUBLE_TAP -> {
            val first = 0.16f
            val second = 0.34f
            val press = maxOf(tapPress(t, first), tapPress(t, second))
            CoachFrame(
                primary = CoachTouch(EDGE_X, MID_Y, press),
                ripples = listOfNotNull(
                    tapRipple(t, first, EDGE_X, MID_Y),
                    tapRipple(t, second, EDGE_X, MID_Y),
                ),
                badgeAlpha = coachSpan(t, second, second + 0.08f) * (1f - coachSpan(t, 0.82f, 0.93f)),
                fade = fade,
            )
        }
        CoachGesture.HOLD -> {
            val down = 0.16f
            val up = 0.80f
            val press = coachSpan(t, down - 0.06f, down) * (1f - coachSpan(t, up, up + 0.09f))
            // While the finger stays down a ring leaves it every 0.20 of the loop, so the
            // hold reads as "still pressing" and not as a hand that froze.
            val pulses = listOf(down, down + 0.20f, down + 0.40f, down + 0.60f)
                .filter { it <= up }
                .mapNotNull { tapRipple(t, it, 0.50f, MID_Y, life = 0.34f) }
            CoachFrame(
                primary = CoachTouch(0.50f, MID_Y, press),
                ripples = pulses,
                badgeAlpha = press,
                fade = fade,
            )
        }
        CoachGesture.SLIDE_BRIGHTNESS, CoachGesture.SLIDE_VOLUME -> {
            val x = if (gesture == CoachGesture.SLIDE_BRIGHTNESS) LEFT_X else EDGE_X
            val startY = COACH_TIP_MAX_Y
            val endY = 0.20f
            val press = coachSpan(t, 0.10f, 0.16f) * (1f - coachSpan(t, 0.80f, 0.88f))
            val travel = coachEase(coachSpan(t, 0.18f, 0.72f))
            val y = startY + (endY - startY) * travel
            val trail = if (press <= 0f || travel <= 0f) emptyList() else
                (0..8).map { i ->
                    val f = i / 8f
                    CoachTouch(x, startY + (y - startY) * f, press * (0.25f + 0.75f * f))
                }
            CoachFrame(
                primary = CoachTouch(x, y, press),
                trail = trail,
                badgeAlpha = press,
                fade = fade,
            )
        }
        CoachGesture.PINCH -> {
            val press = coachSpan(t, 0.10f, 0.16f) * (1f - coachSpan(t, 0.86f, 0.94f))
            val out = coachEase(coachSpan(t, 0.18f, 0.60f))
            val back = coachEase(coachSpan(t, 0.72f, 0.90f))
            val open = (out - back).coerceIn(0f, 1f)
            // Mostly sideways: on a landscape screen that is where the room is, and the
            // two hands stay clear of the tip card at the bottom.
            val sepX = 0.055f + 0.115f * open
            val sepY = 0.028f + 0.047f * open
            val centerY = 0.30f
            CoachFrame(
                primary = CoachTouch(0.50f - sepX, centerY - sepY, press),
                secondary = CoachTouch(0.50f + sepX, centerY + sepY, press, mirrored = true),
                badgeAlpha = press * open,
                fade = fade,
            )
        }
    }
}

/** The loop position that [coachFrame] wants, driven by the compose clock. */
@Composable
fun rememberCoachProgress(gesture: CoachGesture): Float {
    val transition = rememberInfiniteTransition(label = "coach")
    val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = coachLoopMs(gesture), easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "coachProgress",
    )
    return p
}

/**
 * Paints a frame produced by [coachFrame]. [handSize] is the hand height in pixels of the
 * box, worked out from the box so the hand is the same physical size everywhere.
 */
fun DrawScope.drawCoachFrame(frame: CoachFrame, handSize: Float) {
    val w = size.width
    val h = size.height
    if (frame.fade <= 0f) return
    val a = frame.fade

    // The path the finger has dragged along.
    if (frame.trail.size > 1) {
        for (i in 0 until frame.trail.size - 1) {
            val p1 = frame.trail[i]
            val p2 = frame.trail[i + 1]
            drawLine(
                color = Color.White.copy(alpha = 0.40f * p1.press * a),
                start = Offset(p1.x * w, p1.y * h),
                end = Offset(p2.x * w, p2.y * h),
                strokeWidth = handSize * 0.09f,
                cap = StrokeCap.Round,
            )
        }
    }

    // Rings left by taps and by a sustained hold.
    frame.ripples.forEach { r ->
        drawCircle(
            color = Color.White.copy(alpha = r.alpha * a),
            radius = r.radius * w.coerceAtMost(h) * 1.6f,
            center = Offset(r.x * w, r.y * h),
            style = Stroke(width = handSize * 0.055f),
        )
    }

    listOfNotNull(frame.secondary, frame.primary).forEach { touch ->
        drawFinger(Offset(touch.x * w, touch.y * h), handSize, touch.press, a, touch.mirrored)
    }
}

/**
 * One hand. The disc under the fingertip is the same idea as Facebook's blue dot - it is
 * what makes the hand readable on top of a bright picture - and the hand itself is a solid
 * white silhouette built out of a finger, a palm and a thumb, so it stays crisp at any size
 * without a bitmap.
 */
private fun DrawScope.drawFinger(tip: Offset, s: Float, press: Float, alpha: Float, mirrored: Boolean = false) {
    val discR = s * 0.20f * (1f + 0.18f * press)
    // White, like every other gesture cue (round 5): a soft shade first so the white
    // touch reads on a bright picture too, then a frosted white disc.
    drawCircle(Color.Black.copy(alpha = 0.22f * alpha), discR * 1.45f, tip)
    drawCircle(Color.White.copy(alpha = 0.34f * alpha), discR, tip)
    drawCircle(
        Color.White.copy(alpha = 0.55f * alpha * press),
        discR * 1.22f,
        tip,
        style = Stroke(width = s * 0.035f),
    )
    val squash = 1f - 0.07f * press
    scale(if (mirrored) -squash else squash, squash, pivot = tip) {
        // A dark body first, wider than the white one, so the hand keeps its shape over a
        // bright picture. Weaker than this and it disappears on a white frame - which is
        // what the first version of this did.
        hand(tip, s, Color.Black.copy(alpha = 0.62f * alpha), 1.26f)
        hand(tip, s, Color.White.copy(alpha = alpha), 1f)
    }
}

private fun DrawScope.hand(tip: Offset, s: Float, color: Color, bulk: Float) {
    val fingerW = s * 0.175f * bulk
    // Index finger, from just under the disc down into the palm.
    drawLine(
        color = color,
        start = Offset(tip.x + s * 0.02f, tip.y + s * 0.13f),
        end = Offset(tip.x + s * 0.10f, tip.y + s * 0.46f),
        strokeWidth = fingerW,
        cap = StrokeCap.Round,
    )
    // Palm.
    val pw = s * 0.46f * bulk
    val ph = s * 0.48f * bulk
    val cx = tip.x + s * 0.20f
    val cy = tip.y + s * 0.68f
    drawRoundRect(
        color = color,
        topLeft = Offset(cx - pw / 2f, cy - ph / 2f),
        size = Size(pw, ph),
        cornerRadius = CornerRadius(s * 0.20f * bulk, s * 0.20f * bulk),
    )
    // Thumb, tucked along the left edge of the palm.
    drawLine(
        color = color,
        start = Offset(tip.x - s * 0.07f, tip.y + s * 0.78f),
        end = Offset(tip.x + s * 0.07f, tip.y + s * 0.60f),
        strokeWidth = s * 0.155f * bulk,
        cap = StrokeCap.Round,
    )
}

/** The demo on its own, with the clock running. Used by the coach overlay. */
@Composable
fun CoachGestureDemo(gesture: CoachGesture, modifier: Modifier = Modifier) {
    val p = rememberCoachProgress(gesture)
    CoachGestureFrame(gesture = gesture, progress = p, modifier = modifier)
}

/** The demo at one fixed moment. Kept separate so a test can capture chosen moments. */
@Composable
fun CoachGestureFrame(gesture: CoachGesture, progress: Float, modifier: Modifier = Modifier) {
    val frame = coachFrame(gesture, progress)
    Canvas(modifier) {
        drawCoachFrame(frame, handSize = size.height.coerceAtMost(size.width) * COACH_HAND_FRACTION)
    }
}
