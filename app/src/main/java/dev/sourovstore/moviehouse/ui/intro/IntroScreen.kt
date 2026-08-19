package dev.sourovstore.moviehouse.ui.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.R
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlin.math.max
import kotlin.math.sin

/**
 * MovieHouse opening ident.
 *
 * Built on the measured mechanics of the Netflix ident rather than an approximation.
 * The Netflix "N" is assembled by ribbon strokes that wipe bottom to top over 550 ms,
 * linear with no easing, in three equal 183 ms phases. This ident uses the identical
 * clock and the identical stroke order on the MH mark: both left stems, then the M
 * diagonals and the H crossbar, then both right stems. Because the strokes are cut out
 * of the real icon artwork, the ident resolves into exactly the launcher icon.
 *
 * After the mark lands: a red bloom, the vertical light bars of the 2019 Netflix ident
 * sweeping behind it, the MOVIEHOUSE wordmark wiping in left to right, a hold, then a
 * slow push-in fade to black.
 *
 * Silent, always (R-A6). Tap anywhere to skip.
 */
private const val T_LEAD = 140f
private const val T_DRAW = 550f
private const val T_PHASE = T_DRAW / 3f
private const val T_MARK_END = T_LEAD + T_DRAW
private const val T_BARS_IN = 620f
private const val T_BARS_OUT = 1350f
private const val T_WORD_IN = 820f
private const val T_WORD_END = 1420f
private const val T_TAG_IN = 1500f
private const val T_OUT = 2350f
private const val T_TOTAL = 2760f

private val PHASE_1 = listOf(0.052f to 0.166f, 0.578f to 0.703f)
private val PHASE_2 = listOf(0.166f to 0.414f, 0.703f to 0.869f)
private val PHASE_3 = listOf(0.414f to 0.528f, 0.869f to 0.994f)

private fun norm(t: Float, from: Float, to: Float): Float =
    ((t - from) / (to - from)).coerceIn(0f, 1f)

@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val clock = remember { Animatable(0f) }
    var done by remember { mutableStateOf(false) }
    val glyph = ImageBitmap.imageResource(R.drawable.mh_glyph)

    fun finishOnce() {
        if (!done) { done = true; onFinished() }
    }

    LaunchedEffect(Unit) {
        clock.animateTo(T_TOTAL, tween(T_TOTAL.toInt(), easing = LinearEasing))
        finishOnce()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MhBlack)
            .pointerInput(Unit) { detectTapGestures { finishOnce() } },
        contentAlignment = Alignment.Center
    ) {
        val t = clock.value
        val outP = norm(t, T_OUT, T_TOTAL)
        val fade = 1f - outP
        val markWidthDp = maxWidth * 0.56f
        val markHeightDp = markWidthDp * 806f / 900f
        val wordOffsetDp = markHeightDp / 2f + maxHeight * 0.012f
        val wordSize = (markWidthDp.value * 0.088f).coerceIn(11f, 30f)

        Canvas(Modifier.fillMaxSize()) {
            if (fade <= 0f) return@Canvas
            val markW = size.width * 0.56f
            val markH = markW * glyph.height / glyph.width
            val left = (size.width - markW) / 2f
            val top = (size.height - markH) / 2f - size.height * 0.04f

            scale(1f + 0.05f * outP, pivot = Offset(size.width / 2f, size.height / 2f)) {
                drawLightBars(t, fade)

                val bloom = if (t < T_MARK_END - 120f) {
                    norm(t, T_LEAD, T_MARK_END - 120f) * 0.35f
                } else {
                    (1f - norm(t, T_MARK_END - 120f, T_MARK_END + 420f)) * 0.8f + 0.2f
                }
                if (bloom > 0f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MhRed.copy(alpha = 0.26f * bloom * fade),
                                MhRed.copy(alpha = 0.07f * bloom * fade),
                                Color.Transparent
                            ),
                            center = Offset(size.width / 2f, top + markH / 2f),
                            radius = markW * 0.95f
                        )
                    )
                }

                val phases = listOf(
                    PHASE_1 to norm(t, T_LEAD, T_LEAD + T_PHASE),
                    PHASE_2 to norm(t, T_LEAD + T_PHASE, T_LEAD + 2f * T_PHASE),
                    PHASE_3 to norm(t, T_LEAD + 2f * T_PHASE, T_MARK_END)
                )
                phases.forEach { (bands, p) ->
                    if (p <= 0f) return@forEach
                    bands.forEach { band ->
                        val x0 = left + markW * band.first
                        val x1 = left + markW * band.second
                        val revealed = markH * p
                        clipRect(
                            left = x0 - 1f,
                            top = top + markH - revealed,
                            right = x1 + 1f,
                            bottom = top + markH
                        ) {
                            drawImage(
                                image = glyph,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(glyph.width, glyph.height),
                                dstOffset = IntOffset(left.toInt(), top.toInt()),
                                dstSize = IntSize(markW.toInt(), markH.toInt()),
                                alpha = fade
                            )
                        }
                    }
                }
            }
        }

        val wordP = norm(t, T_WORD_IN, T_WORD_END)
        if (wordP > 0f) {
            Text(
                text = "MOVIEHOUSE",
                color = MhRed.copy(alpha = fade),
                fontSize = wordSize.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (wordSize * 0.20f).sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = wordOffsetDp)
                    .drawWithContent {
                        clipRect(right = size.width * wordP) { this@drawWithContent.drawContent() }
                    }
            )
        }

        val tagAlpha = norm(t, T_TAG_IN, T_TAG_IN + 380f) * fade
        if (tagAlpha > 0f) {
            Text(
                text = "POWERED BY SOUROVSTORE",
                color = Color(0xFFB3B3B3).copy(alpha = 0.85f * tagAlpha),
                fontSize = 10.sp,
                letterSpacing = 3.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 56.dp)
            )
        }
    }
}

/** The vertical light bars of the 2019 Netflix ident, sweeping in behind the mark. */
private fun DrawScope.drawLightBars(t: Float, fade: Float) {
    val p = norm(t, T_BARS_IN, T_BARS_OUT)
    if (p <= 0f || p >= 1f) return
    val strength = sin(p * Math.PI).toFloat()
    val count = 22
    val slot = size.width / count
    for (i in 0 until count) {
        val phase = (i * 0.37f) % 1f
        val h = size.height * (0.18f + 0.5f * (((i * 7919) % 100) / 100f))
        val drift = (1f - p) * size.width * 0.12f * (if (i % 2 == 0) 1f else -1f)
        val x = i * slot + drift
        val a = 0.05f * strength * fade * (0.4f + 0.6f * phase)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, MhRed.copy(alpha = a), Color.Transparent),
                startY = (size.height - h) / 2f,
                endY = (size.height + h) / 2f
            ),
            topLeft = Offset(x, (size.height - h) / 2f),
            size = Size(max(1f, slot * 0.34f), h)
        )
    }
}
