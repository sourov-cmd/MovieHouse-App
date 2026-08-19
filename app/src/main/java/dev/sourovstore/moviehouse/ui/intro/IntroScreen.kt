package dev.sourovstore.moviehouse.ui.intro

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MovieHouse opening ident.
 * Netflix-style motion: the wordmark is wiped in by vertical light bands on pure black.
 * ~1.1s, skippable, no sound.
 */
@Composable
fun IntroScreen(onFinished: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    val glow = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                glow.animateTo(1f, tween(300, easing = LinearOutSlowInEasing))
                glow.animateTo(0.3f, tween(520))
            }
            reveal.animateTo(1f, tween(780, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)))
        }
        delay(320)
        onFinished()
    }

    Box(Modifier.fillMaxSize().background(MhBlack), contentAlignment = Alignment.Center) {
        Text(
            text = "MOVIEHOUSE",
            fontSize = 40.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-1).sp,
            textAlign = TextAlign.Center,
            color = MhRed,
            modifier = Modifier.padding(horizontal = 24.dp).drawWithContent {
                val bands = 11
                val bw = size.width / bands
                for (i in 0 until bands) {
                    val local = ((reveal.value * (bands + 3f)) - i).coerceIn(0f, 1f)
                    if (local <= 0f) continue
                    val h = size.height * local
                    clipRect(
                        left = i * bw,
                        top = (size.height - h) / 2f,
                        right = (i + 1) * bw,
                        bottom = (size.height + h) / 2f
                    ) { this@drawWithContent.drawContent() }
                }
                if (glow.value > 0f) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(MhRed.copy(alpha = 0.20f * glow.value), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.width * 0.9f
                        )
                    )
                }
            }
        )
        Text(
            text = "POWERED BY SOUROVSTORE",
            color = MhTextDim,
            fontSize = 10.sp,
            letterSpacing = 3.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 56.dp)
        )
    }
}
