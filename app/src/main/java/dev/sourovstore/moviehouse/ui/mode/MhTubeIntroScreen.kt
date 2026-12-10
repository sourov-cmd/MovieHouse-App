package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE INTRO (owner, 2026-12-10 — design note step 3, queue step 2)
 * =============================================================================
 * The mode's own intro, played ONLY when entering MH Tube — the picker routes
 * here, never the shell — so moving around inside the mode never replays it.
 * Per the design note it is short (~1.8 s, inside the 1.5–2 s band) and light,
 * like a Netflix-style ident: the logo grows in with a glow, the "MH Tube"
 * name rises and fades in under it, a short hold, then the whole screen fades
 * out and [onIntroFinished] fires exactly once. A tap anywhere skips to the
 * end at once, so it can never feel long.
 *
 * The logo is the shared [MhTubeLogoMark] — the same mark as the picker tile —
 * and the intro is shown to the owner on a test build before release (design
 * note section (ঙ)); if he dislikes it, only this file changes.
 */
@Composable
fun MhTubeIntroScreen(onIntroFinished: () -> Unit) {
    val logoScale = remember { Animatable(0.72f) }
    val logoAlpha = remember { Animatable(0f) }
    val nameAlpha = remember { Animatable(0f) }
    val nameRise = remember { Animatable(16f) } // dp the name still has to rise; settles to 0
    val exitAlpha = remember { Animatable(1f) }
    var finished by remember { mutableStateOf(false) }
    val finish: () -> Unit = {
        if (!finished) {
            finished = true
            onIntroFinished()
        }
    }

    // Timeline: logo in 0–0.6 s, name in 0.6–1.1 s, hold to 1.5 s, fade out
    // 1.5–1.8 s, then finish. Total ~1.8 s.
    LaunchedEffect(Unit) {
        launch { logoScale.animateTo(1f, tween(durationMillis = 550, easing = FastOutSlowInEasing)) }
        launch { logoAlpha.animateTo(1f, tween(durationMillis = 450, easing = LinearEasing)) }
        delay(600)
        launch { nameAlpha.animateTo(1f, tween(durationMillis = 450, easing = LinearEasing)) }
        launch { nameRise.animateTo(0f, tween(durationMillis = 500, easing = FastOutSlowInEasing)) }
        delay(900)
        exitAlpha.animateTo(0f, tween(durationMillis = 300, easing = LinearEasing))
        finish()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MhBg)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = finish,
            )
            .alpha(exitAlpha.value),
        contentAlignment = Alignment.Center,
    ) {
        IntroGlow(strength = logoAlpha.value)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(120.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value),
            ) {
                MhTubeLogoMark()
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = "MH Tube",
                color = MhTextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .alpha(nameAlpha.value)
                    .padding(top = nameRise.value.dp),
            )
        }
    }
}

/** A quiet blue glow behind the logo, fading in with it. */
@Composable
private fun IntroGlow(strength: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.maxDimension * 0.55f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    MhTubeAccent.copy(alpha = 0.35f * strength),
                    Color.Transparent,
                ),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }
}
