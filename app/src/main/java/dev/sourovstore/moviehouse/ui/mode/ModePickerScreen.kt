package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.AppMode
import dev.sourovstore.moviehouse.data.ModeStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MODE PICKER (owner, 2026-12-10 — Netflix-style, design note step 3)
 * =============================================================================
 * Shown after login and whenever the user switches mode from Profile. A dark
 * background with a slow, quiet glow; the mode tiles rise and fade in one by
 * one; tapping a tile zooms it open (the tile grows, the rest fade) and only
 * then does the chosen mode take over — for MH Tube its own intro plays first
 * (see MhTubeIntroScreen), then the Tube home (queue step 3).
 *
 * Tile faces are PLACEHOLDERS until the owner approves the final MH Tube logo:
 * the MovieHouse tile carries the MH monogram, the MH Tube tile the shared
 * [MhTubeLogoMark] — both drawn, no artwork files. Approved artwork replaces
 * that one drawing without touching the picker mechanics.
 *
 * TV uses the same screen; focus-scale for the remote is added with the TV
 * pass, per the TV parity rule (platform differences are not gaps).
 */

private fun AppMode.accent(): Color = when (this) {
    AppMode.MOVIEHOUSE -> MhRed
    AppMode.MH_TUBE -> MhTubeAccent
}

private fun AppMode.tagline(): String = when (this) {
    AppMode.MOVIEHOUSE -> "Movies, series, live TV and sports"
    AppMode.MH_TUBE -> "Videos, music and shorts"
}

@Composable
fun ModePickerScreen(onModeChosen: (AppMode) -> Unit) {
    var chosen by remember { mutableStateOf<AppMode?>(null) }
    val zoom = remember { Animatable(1f) }

    LaunchedEffect(chosen) {
        val mode = chosen ?: return@LaunchedEffect
        launch {
            zoom.animateTo(1.6f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
        delay(430)
        ModeStore.select(mode)
        onModeChosen(mode)
    }

    Box(Modifier.fillMaxSize().background(MhBg)) {
        LivingGlow()
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "Choose Mode",
                color = MhTextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Each mode has its own world.",
                color = MhTextSecondary,
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(36.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top,
            ) {
                AppMode.entries.forEachIndexed { index, mode ->
                    ModeTile(
                        mode = mode,
                        index = index,
                        dimmed = chosen != null && chosen != mode,
                        scaleFactor = if (chosen == mode) zoom.value else 1f,
                        onClick = { if (chosen == null) chosen = mode },
                    )
                }
            }
        }
    }
}

/** A slow radial glow breathing behind the tiles — quiet, never busy. */
@Composable
private fun LivingGlow() {
    val transition = rememberInfiniteTransition(label = "pickerGlow")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pickerGlowPulse",
    )
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.maxDimension * 0.75f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFF2A2C33).copy(alpha = pulse),
                    Color.Transparent,
                ),
                center = Offset(size.width / 2f, size.height * 0.38f),
                radius = radius,
            ),
            radius = radius,
            center = Offset(size.width / 2f, size.height * 0.38f),
        )
    }
}

@Composable
private fun ModeTile(
    mode: AppMode,
    index: Int,
    dimmed: Boolean,
    scaleFactor: Float,
    onClick: () -> Unit,
) {
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L * index)
        rise.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }
    val accent = mode.accent()
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .scale(scaleFactor)
            .alpha(if (dimmed) 0.25f else rise.value)
            .padding(top = ((1f - rise.value) * 24).dp),
    ) {
        Box(
            Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MhCard)
                .border(2.dp, accent, RoundedCornerShape(20.dp))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            when (mode) {
                AppMode.MOVIEHOUSE -> Text(
                    "MH",
                    color = MhTextPrimary,
                    fontSize = 40.sp,
                    fontWeight = FontWeight.Bold,
                )
                AppMode.MH_TUBE -> MhTubeLogoMark(accent = accent, modifier = Modifier.size(64.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            mode.displayName,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            mode.tagline(),
            color = MhTextSecondary,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
