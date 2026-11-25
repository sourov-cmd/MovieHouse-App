package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import kotlinx.coroutines.delay

/**
 * The GLITCH screen, ported from the phone (owner, 2026-11-19; rebuilt
 * 2026-11-23; TV port 2026-11-25 on his parity order): the broadcast
 * colour bars, torn and snowing, FILLING whatever area it is given and
 * MOVING — the bars slip sideways in slices, tear bands jump, and static
 * rolls through the frame, re-drawn every 90 ms.
 *
 * One screen serves the failures, with the phone's own words for each:
 * no internet (the defaults), channels that could not load, and channels
 * that could not play (with a Channels button beside Retry). It retries
 * on its own every few seconds unless [autoRetry] is off.
 *
 * In the hub the buttons take real focus ([focusButtons]); in the player
 * the screen's own keys drive (OK retries), so the buttons stay visual.
 */
@Composable
fun TvGlitch(
    modifier: Modifier = Modifier,
    title: String = "NO INTERNET",
    sub: String = "plays again when the TV is back online",
    hint: String = "Please check your connection. The app will keep retrying on its own.",
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    autoRetry: Boolean = true,
    focusButtons: Boolean = false,
    onRetry: () -> Unit,
) {
    if (autoRetry) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(4000)
                onRetry()
            }
        }
    }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            tick++
            delay(90)
        }
    }
    val retryReq = remember { FocusRequester() }
    if (focusButtons) {
        LaunchedEffect(Unit) { runCatching { retryReq.requestFocus() } }
    }
    Box(modifier.background(Color.Black)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bars = listOf(
                Color(0xFFC0C0C0), Color(0xFFC0C000), Color(0xFF00C0C0), Color(0xFF00C000),
                Color(0xFFC000C0), Color(0xFFC00000), Color(0xFF0000C0),
            )
            val bw = w / bars.size
            // The bars in horizontal slices; a slice slips sideways when its
            // number comes up, and the numbers change every frame — that is
            // the tear. Seeded per slice per frame, so it never repeats.
            val slices = 18
            val sh = h / slices
            for (i in 0 until slices) {
                var seed = (tick * 1103515245 + i * 7919 + 12345) and 0x7fffffff
                fun rnd(): Float {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    return (seed % 1000) / 1000f
                }
                val dx = if (rnd() < 0.22f) (rnd() - 0.5f) * w * 0.18f else 0f
                bars.forEachIndexed { bi, col ->
                    drawRect(
                        col, topLeft = Offset(bw * bi + dx, sh * i),
                        size = Size(bw + 1f, sh + 1f),
                    )
                }
            }
            // Two tear bands jump around the frame, one dark, one bright.
            var seed2 = (tick * 22695477 + 97) and 0x7fffffff
            fun rnd2(): Float {
                seed2 = (seed2 * 1103515245 + 12345) and 0x7fffffff
                return (seed2 % 1000) / 1000f
            }
            drawRect(
                Color.Black.copy(alpha = 0.28f), topLeft = Offset(0f, rnd2() * h * 0.9f),
                size = Size(w, h * (0.02f + rnd2() * 0.04f)),
            )
            drawRect(
                Color.White.copy(alpha = 0.20f), topLeft = Offset(0f, rnd2() * h * 0.9f),
                size = Size(w, h * (0.015f + rnd2() * 0.03f)),
            )
            // Static snow over the whole frame, denser in a band that rolls
            // slowly downward — a set with no signal, alive.
            val bandY = h * ((tick % 44) / 44f)
            var seed3 = (tick * 1013904223 + 555) and 0x7fffffff
            fun rnd3(): Float {
                seed3 = (seed3 * 1103515245 + 12345) and 0x7fffffff
                return (seed3 % 1000) / 1000f
            }
            repeat(430) {
                val inBand = rnd3() < 0.45f
                val x = rnd3() * w
                val y = if (inBand) bandY + (rnd3() - 0.5f) * h * 0.22f else rnd3() * h
                val s = 1.6f + rnd3() * 1.8f
                drawRect(
                    if (rnd3() > 0.5f) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.55f),
                    topLeft = Offset(x, y.coerceIn(0f, h)),
                    size = Size(s, s),
                )
            }
        }
        Column(
            Modifier.align(Alignment.Center).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 28.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(4.dp))
                Text(
                    sub,
                    color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                hint,
                color = Color.White, fontSize = 16.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                if (focusButtons) {
                    Surface(
                        onClick = onRetry,
                        modifier = Modifier.focusRequester(retryReq),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = Mh.Red,
                            focusedContainerColor = Color.White,
                            focusedContentColor = Color.Black,
                        ),
                    ) {
                        Text(
                            "Retry", fontSize = 17.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 30.dp, vertical = 12.dp),
                        )
                    }
                    if (secondaryLabel != null && onSecondary != null) {
                        Surface(
                            onClick = onSecondary,
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Mh.Card,
                                focusedContainerColor = Color.White,
                                focusedContentColor = Color.Black,
                            ),
                        ) {
                            Text(
                                secondaryLabel, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 30.dp, vertical = 12.dp),
                            )
                        }
                    }
                } else {
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Mh.Red)
                            .padding(horizontal = 30.dp, vertical = 12.dp),
                    ) { Text("Retry", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    if (secondaryLabel != null && onSecondary != null) {
                        Spacer(Modifier.width(12.dp))
                        Box(
                            Modifier.clip(RoundedCornerShape(8.dp)).background(Mh.Card)
                                .padding(horizontal = 30.dp, vertical = 12.dp),
                        ) { Text(secondaryLabel, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}
