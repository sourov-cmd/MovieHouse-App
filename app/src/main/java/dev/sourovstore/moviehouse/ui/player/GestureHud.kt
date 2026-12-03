package dev.sourovstore.moviehouse.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.IconCheck
import dev.sourovstore.moviehouse.ui.common.IconFit
import dev.sourovstore.moviehouse.ui.common.TriangleDir
import dev.sourovstore.moviehouse.ui.common.TriangleGlyph
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/*
 * THE GESTURE READ-OUTS, IN WHITE (owner, 2026-09-30, round 5)
 * ---------------------------------------------------------------------------------
 * *“ভলিয়ম বড়ানো দেখাচ্ছে এখানে যে ভলিউমের progress টা দেখাচ্ছে সেটা লাল কালারে দেখাচ্ছে এটা কি
 * ঠিক বড় বড় প্লাটফর্মরাতো কোনো কালার দেখায় না … তারা সাদা কালারই ব্যাবহার করে”* — right: the
 * bars were filled with the brand-red bar colour (#E50914). YouTube, Netflix,
 * Prime Video and MX Player draw every gesture read-out in white on dark glass; the brand
 * colour is kept for the brand (buttons, the progress of the film itself), never for a
 * finger's feedback. Everything in this file is white, white at an opacity, or glass.
 *
 * Same four composables, same arguments, as before — the call sites in both players and
 * the screenshot tests are unchanged — only what they draw is new.
 */

/** The dark glass every read-out sits on. */
internal val HudGlass = Color(0xFF0E0F12).copy(alpha = 0.74f)

/**
 * Night mode's wash (owner design round, 2026-12-02): a warm veil laid over the
 * picture — and under every control and caption — that takes the blue glare out of
 * a film watched in the dark. One colour, shared by the full screen and the small
 * picture, so the film looks the same wherever it is playing.
 */
// NightWash's ARGB value lives in core (ui.player.MediaBuild); this is the phone's
// own Color built from it (core has no compose-ui artifact, so it cannot hold one).
internal val NightWash = Color(NightWashArgb)

// The TV draws the identical wash from the same core ARGB value.
/** A hairline of light round the glass, the way the big players edge their pills. */
internal val HudEdge = Color.White.copy(alpha = 0.10f)
/** An empty track. */
internal val HudTrack = Color.White.copy(alpha = 0.22f)
/** A filled track, a thumb, a number. */
internal val HudFill = Color.White

/**
 * Volume, brightness or zoom while the finger is on it: one capsule — a glyph that
 * changes with the level, a white bar that follows the finger smoothly, the number — and
 * a light tick of the phone when the level hits either end, so the edge is felt.
 */
@Composable
fun GaugeReadout(label: String, value: Float) {
    val v = value.coerceIn(0f, 1f)
    val shown by animateFloatAsState(v, spring(dampingRatio = 0.9f, stiffness = 900f), label = "gauge")
    val haptic = LocalHapticFeedback.current
    val edge = when { v <= 0f -> -1; v >= 1f -> 1; else -> 0 }
    val lastEdge = remember(label) { mutableIntStateOf(edge) }
    LaunchedEffect(edge) {
        if (edge != 0 && edge != lastEdge.intValue) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
        }
        lastEdge.intValue = edge
    }
    // A circle now, at the owner's word (2026-12-03): the level runs as a white
    // arc around the rim, the glyph and the number sit in the middle.
    Box(
        Modifier.size(106.dp).clip(CircleShape).background(HudGlass)
            .border(1.dp, HudEdge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val stroke = 5.dp.toPx()
            drawArc(Color.White.copy(alpha = 0.18f), -90f, 360f, false, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(HudFill, -90f, 360f * shown, false, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                when (label) {
                    "Volume" -> VolumeGlyph(shown, 20.dp)
                    "Brightness" -> SunGlyph(shown, 20.dp)
                    else -> IconFit(18.dp, HudFill)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                if (label == "Zoom") String.format(java.util.Locale.US, "%.1fx", 1f + v * 2f)
                else (v * 100).toInt().toString() + "%",
                color = HudFill, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/** A rounded white bar on a faint track, with a small white thumb at its end. */
@Composable
internal fun HudBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    BoxWithConstraints(modifier.height(12.dp), contentAlignment = Alignment.CenterStart) {
        val f = fraction.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(HudTrack))
        Box(Modifier.fillMaxWidth(f).height(height).clip(RoundedCornerShape(50)).background(HudFill))
        val thumb = 10.dp
        // A thumb can never sit left of the track's start (owner's phone,
        // 2026-12-04: two "Padding must be non-negative" crashes on his A207F):
        // on a first or transitional measure the bar can be narrower than its
        // own thumb, and the subtraction then goes negative — the Live
        // player's own bar already coerces this the same way.
        Box(
            Modifier.padding(start = ((maxWidth - thumb) * f).coerceAtLeast(0.dp)).size(thumb)
                .clip(RoundedCornerShape(50)).background(HudFill)
        )
    }
}

/** A speaker whose waves come and go with the level, crossed out at zero. */
@Composable
internal fun VolumeGlyph(level: Float, size: Dp, tint: Color = HudFill) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val body = Path().apply {
            moveTo(s * 0.10f, s * 0.38f); lineTo(s * 0.28f, s * 0.38f); lineTo(s * 0.50f, s * 0.18f)
            lineTo(s * 0.50f, s * 0.82f); lineTo(s * 0.28f, s * 0.62f); lineTo(s * 0.10f, s * 0.62f); close()
        }
        drawPath(body, tint)
        val stroke = Stroke(width = s * 0.085f, cap = StrokeCap.Round)
        if (level <= 0.001f) {
            drawLine(tint, Offset(s * 0.64f, s * 0.36f), Offset(s * 0.92f, s * 0.64f), s * 0.085f, StrokeCap.Round)
            drawLine(tint, Offset(s * 0.92f, s * 0.36f), Offset(s * 0.64f, s * 0.64f), s * 0.085f, StrokeCap.Round)
            return@Canvas
        }
        val small = ((level - 0.0f) / 0.35f).coerceIn(0f, 1f)
        val big = ((level - 0.45f) / 0.35f).coerceIn(0f, 1f)
        drawArc(
            tint.copy(alpha = tint.alpha * (0.35f + 0.65f * small)), -45f, 90f, false,
            topLeft = Offset(s * 0.40f, s * 0.32f), size = Size(s * 0.36f, s * 0.36f), style = stroke,
        )
        if (big > 0f) drawArc(
            tint.copy(alpha = tint.alpha * big), -50f, 100f, false,
            topLeft = Offset(s * 0.36f, s * 0.14f), size = Size(s * 0.72f, s * 0.72f), style = stroke,
        )
    }
}

/** A sun whose rays grow with the level. */
@Composable
internal fun SunGlyph(level: Float, size: Dp, tint: Color = HudFill) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val c = Offset(s / 2f, s / 2f)
        drawCircle(tint, s * 0.18f, c)
        val inner = s * 0.29f
        val outer = inner + s * (0.06f + 0.13f * level.coerceIn(0f, 1f))
        for (i in 0 until 8) {
            val a = (i * 45.0) * PI / 180.0
            drawLine(
                tint,
                Offset(c.x + (inner * cos(a)).toFloat(), c.y + (inner * sin(a)).toFloat()),
                Offset(c.x + (outer * cos(a)).toFloat(), c.y + (outer * sin(a)).toFloat()),
                s * 0.075f, StrokeCap.Round,
            )
        }
    }
}

/**
 * A double tap, the way YouTube answers it: the tapped side lights up behind a curved
 * edge, a ripple spreads from the middle of it, three arrows run in the direction of the
 * jump, and the seconds keep adding up while the taps keep coming ([seconds] is the running
 * total the caller keeps; every tap bumps [seq] and restarts the animation).
 */
@Composable
fun SkipBurst(side: Int, seconds: Int, seq: Int) {
    val t = remember(seq) { Animatable(0f) }
    LaunchedEffect(seq) { t.animateTo(1f, tween(750, easing = LinearEasing)) }
    SkipBurstFrame(side, seconds, t.value)
}

/** [SkipBurst] at one moment [p] (0..1) of its animation — what a screenshot test renders. */
@Composable
fun SkipBurstFrame(side: Int, seconds: Int, p: Float) {
    // Up at once, held, then gone in the last third — a tap that is followed by another
    // restarts from full, so a run of taps never flickers.
    val alpha = if (p < 0.66f) 1f else ((1f - p) / 0.34f).coerceIn(0f, 1f)
    val ripple = FastOutSlowInEasing.transform((p / 0.8f).coerceIn(0f, 1f))
    val left = side < 0
    /*
     * CLIPPED TO THE PICTURE (owner, 2026-10-03)
     * ---------------------------------------------------------------------------------
     * *"ছোটো পর্দায় যখন ডাবল ট্যাব করে করে কেটে দেখা হয় এখানে যে এনিমেশনটা দেখায় সেটা ছোটো
     * পর্দার ভিডিও স্ক্রিন পার হয়েও যায়"* — his recording shows the half-moon spilling
     * below the small player, over the title and the action row. The Canvas below draws a
     * circle whose radius is 0.95× the band's HEIGHT (or more), centred on the band's outer
     * edge, so above and below the band it reaches ~0.45× the height past each edge. A
     * Compose Canvas does not clip by itself; in the full screen the spill lands outside
     * the display and nobody sees it, on the small player it lands on the page. Clipping
     * the whole burst to its own bounds — the player slot it is drawn into — ends that
     * on both screens without changing a pixel inside the picture.
     */
    Box(
        Modifier.fillMaxSize().clipToBounds(),
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Box(
            Modifier.fillMaxWidth(0.40f).fillMaxHeight().graphicsLayer { this.alpha = alpha },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                // A circle much larger than the band, centred beyond the screen edge, so
                // only its curved rim shows on the inside — the YouTube half-moon.
                val r = max(h * 0.95f, w * 1.15f)
                val cx = if (left) w - r else r
                drawCircle(Color.White.copy(alpha = 0.13f), r, Offset(cx, h / 2f))
                drawCircle(
                    Color.White.copy(alpha = 0.16f * (1f - ripple)),
                    w * 0.18f + w * 0.42f * ripple,
                    Offset(w / 2f, h / 2f),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy((-1).dp)) {
                    val order = if (left) listOf(2, 1, 0) else listOf(0, 1, 2)
                    for (i in order) {
                        val phase = ((p * 2.4f) - i * 0.28f).let { it - kotlin.math.floor(it) }
                        val lit = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
                        TriangleGlyph(
                            if (left) TriangleDir.Left else TriangleDir.Right,
                            12.dp,
                            Color.White.copy(alpha = 0.30f + 0.70f * lit),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "$seconds seconds",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/** The 2x capsule while a finger holds the picture, its arrows running. */
@Composable
fun HoldSpeedPill(label: String) {
    val pulse = rememberInfiniteTransition(label = "hold")
    val t by pulse.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "holdPulse",
    )
    HoldSpeedPillFrame(label, t)
}

/** [HoldSpeedPill] at one moment [t] (0..1) of its arrow run. */
@Composable
fun HoldSpeedPillFrame(label: String, t: Float) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(HudGlass)
            .border(1.dp, HudEdge, RoundedCornerShape(50))
            .padding(horizontal = 15.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = HudFill, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy((-2).dp)) {
            for (i in 0..2) {
                val phase = (t * 3f - i).let { it - kotlin.math.floor(it / 3f) * 3f }
                val lit = (1f - kotlin.math.abs(phase - 0.5f) * 1.4f).coerceIn(0f, 1f)
                TriangleGlyph(TriangleDir.Right, 9.dp, Color.White.copy(alpha = 0.30f + 0.70f * lit))
            }
        }
    }
}

/**
 * Where a sideways drag would land, shown before it lands there: the target time large,
 * the jump beside it, and a white bar with a thumb where the film would be.
 */
@Composable
fun ScrubPreview(targetMs: Long, deltaMs: Long, durationMs: Long) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(16.dp)).background(HudGlass)
                .border(1.dp, HudEdge, RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(hudTime(targetMs), color = HudFill, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                if (durationMs > 0L) {
                    Text(
                        " / " + hudTime(durationMs),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                (if (deltaMs >= 0) "+" else "−") + hudTime(kotlin.math.abs(deltaMs)),
                color = Color.White.copy(alpha = 0.80f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            if (durationMs > 0L) {
                Spacer(Modifier.height(8.dp))
                HudBar((targetMs.toFloat() / durationMs).coerceIn(0f, 1f), Modifier.width(190.dp), height = 3.dp)
            }
        }
    }
}

/**
 * A change the viewer just made, announced at the picture's edge — a quality, a
 * language, a speed (owner design round, 2026-12-02). His recording showed these as
 * plain white text on a flat black blob while the volume gauge beside them was
 * already glass; they are glass now too, the same [HudGlass] and hairline as every
 * other read-out in this file. A short text — a pick being confirmed — carries a
 * tick; a long one (a hint) is text alone, because a tick would promise a thing it
 * does not mean.
 */
@Composable
fun FlashToast(text: String) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(HudGlass)
            .border(1.dp, HudEdge, RoundedCornerShape(50))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (text.length <= 30) {
            IconCheck(15.dp, HudFill)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = HudFill, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

internal fun hudTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(java.util.Locale.US, "%d:%02d", m, s)
}
