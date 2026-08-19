package dev.sourovstore.moviehouse.ui.welcome

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay

private data class Slide(val headline: String, val sub: String)

private val SLIDES = listOf(
    Slide("Unlimited movies,\nseries and more", "Watch anywhere. In full HD."),
    Slide("Download and\nwatch offline", "Save titles to your phone and watch with no internet."),
    Slide("New titles\nevery single day", "The library updates itself. You never run out."),
    Slide("No interruptions\non premium", "Skip the ads. Play in the background. Use picture in picture."),
    Slide("Everything you\nwant to know", "Full cast, crew, ratings, trailers and episode guides."),
    Slide("One account,\nyour whole house", "Watch on multiple devices with a single subscription."),
)

@Composable
fun WelcomeScreen(posters: List<Card>, onGetStarted: () -> Unit, onSignIn: () -> Unit) {
    val pager = rememberPagerState(pageCount = { SLIDES.size })

    LaunchedEffect(pager) {
        while (true) {
            delay(5000)
            if (!pager.isScrollInProgress) {
                pager.animateScrollToPage((pager.currentPage + 1) % SLIDES.size, animationSpec = tween(650))
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        PosterWall(posters)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.94f),
                    0.30f to Color.Black.copy(alpha = 0.42f),
                    0.72f to Color.Black.copy(alpha = 0.90f),
                    1f to Color.Black
                )
            )
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp)) {
            Spacer(Modifier.height(28.dp))
            Text(
                "MOVIEHOUSE",
                color = MhRed,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp
            )
            Spacer(Modifier.weight(1f))

            HorizontalPager(state = pager) { page ->
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        SLIDES[page].headline,
                        color = Color.White,
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        SLIDES[page].sub,
                        color = MhTextSecondary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(Modifier.height(26.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(SLIDES.size) { i ->
                    val on = pager.currentPage == i
                    Box(
                        Modifier.padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (on) 18.dp else 6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (on) MhRed else Color(0xFF4A4A4A))
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onGetStarted,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(5.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MhRed, contentColor = Color.White)
            ) {
                Text("GET STARTED", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, letterSpacing = 0.5.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                Text("Already have an account? ", color = MhTextSecondary, fontSize = 14.sp)
                Text(
                    "Sign In",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onSignIn() }
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "POWERED BY SOUROVSTORE",
                color = MhTextDim,
                fontSize = 9.sp,
                letterSpacing = 2.5.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PosterWall(posters: List<Card>) {
    if (posters.isEmpty()) return
    val drift = rememberInfiniteTransition(label = "drift")
    val y by drift.animateFloat(
        initialValue = 0f, targetValue = -60f,
        animationSpec = infiniteRepeatable(tween(26000, easing = LinearEasing), RepeatMode.Reverse),
        label = "y"
    )
    Row(
        Modifier.fillMaxSize().alpha(0.16f).rotate(-8f).scale(1.35f),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(3) { col ->
            Column(
                Modifier.weight(1f).offset(y = (if (col % 2 == 0) y else -y).dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                posters.drop(col * 7).take(7).forEach { c ->
                    AsyncImage(
                        model = c.poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(4.dp))
                    )
                }
            }
        }
    }
}
