package dev.sourovstore.moviehouse.ui.welcome

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay

/**
 * The screen Netflix shows after its ident: never a sign-in form. A stack of tall
 * banners for trending titles, swipeable by hand and advancing on their own, over a
 * low-opacity wall of real poster art, with the call to action pinned at the bottom so
 * it is reachable from the very first banner (R-B2 through R-B5).
 */
private val SLIDES = listOf(
    "Unlimited films, series and more" to "Watch anywhere. Cancel anytime.",
    "Download and go" to "Save what you love and watch offline, wherever you are.",
    "Everything in one place" to "Films, series, documentaries and more, all searchable.",
    "Watch on any screen" to "Pick up on your phone exactly where you left off.",
    "No interruptions" to "Straight into the story, every time.",
    "Made for the way you watch" to "Your list, your languages, your quality.",
)

@Composable
fun WelcomeScreen(
    posters: List<Card>,
    onGetStarted: () -> Unit,
    onSignIn: () -> Unit,
) {
    // Shuffled per launch. The pool itself already changes with the live trending feed, but
    // always taking the first few off the top meant the same faces greeted the same viewer
    // every time for as long as those titles stayed on top.
    val pool = remember(posters) { posters.filter { it.poster != null }.shuffled() }
    val featured = remember(pool) { pool.take(SLIDES.size).ifEmpty { pool } }
    val pageCount = if (featured.isEmpty()) SLIDES.size else minOf(SLIDES.size, featured.size)
    val pager = rememberPagerState(pageCount = { maxOf(1, pageCount) })

    LaunchedEffect(pageCount) {
        while (true) {
            delay(4200)
            if (pager.pageCount > 1) {
                pager.animateScrollToPage((pager.currentPage + 1) % pager.pageCount)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        PosterWall(pool)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.86f),
                    0.42f to Color.Black.copy(alpha = 0.62f),
                    1f to Color.Black
                )
            )
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    colors = listOf(MhRedDark.copy(alpha = 0.22f), Color.Transparent),
                    radius = 1400f
                )
            )
        )

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 52.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MhLogo(20.dp)
                Spacer(Modifier.weight(1f))
                Text(
                    "Sign In",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clickable { onSignIn() }
                )
            }

            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                pageSpacing = 10.dp
            ) { page ->
                val card = featured.getOrNull(page)
                val (head, sub) = SLIDES[page % SLIDES.size]
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (card != null) {
                        Box(
                            Modifier.fillMaxWidth(0.66f).aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                                .background(MhCard)
                        ) {
                            AsyncImage(
                                model = MbImg.posterBig(card.posterHi ?: card.poster),
                                contentDescription = card.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                            Box(
                                Modifier.matchParentSize().background(
                                    Brush.verticalGradient(
                                        0.40f to Color.Transparent,
                                        0.74f to Color.Black.copy(alpha = 0.45f),
                                        1f to Color.Black.copy(alpha = 0.92f)
                                    )
                                )
                            )
                            Text(
                                card.title.uppercase(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp)
                            )
                        }
                        Spacer(Modifier.height(26.dp))
                    }
                    Text(
                        head,
                        color = Color.White,
                        fontSize = 25.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        sub,
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(pager.pageCount) { i ->
                    Box(
                        Modifier.padding(horizontal = 3.dp).size(if (i == pager.currentPage) 7.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (i == pager.currentPage) MhRed else Color(0xFF4A4A4A))
                    )
                }
            }

            Box(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp).height(46.dp)
                    .clip(RoundedCornerShape(4.dp)).background(MhRed)
                    .clickable { onGetStarted() },
                contentAlignment = Alignment.Center
            ) {
                Text("Get Started", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "POWERED BY SOUROVSTORE",
                color = MhTextDim,
                fontSize = 9.sp,
                letterSpacing = 2.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

/** Real poster art drifting behind everything at low opacity (R-B5). */
@Composable
private fun PosterWall(pool: List<Card>) {
    if (pool.isEmpty()) return
    val t = rememberInfiniteTransition(label = "wall")
    val shift by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(38000, easing = LinearEasing)),
        label = "shift"
    )
    Row(Modifier.fillMaxSize().alpha(0.34f)) {
        repeat(3) { col ->
            val dir = if (col % 2 == 0) 1f else -1f
            val items = remember(pool, col) {
                pool.shuffled(kotlin.random.Random(col * 31 + pool.size)).let { it + it + it }
            }
            Column(
                Modifier.weight(1f).offset(y = (((shift * dir) % 1f) * -900).dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items.take(9).forEach { c ->
                    AsyncImage(
                        model = MbImg.poster(c.poster),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                            .padding(horizontal = 3.dp).clip(RoundedCornerShape(4.dp))
                            .background(MhCard)
                    )
                }
            }
        }
    }
}
