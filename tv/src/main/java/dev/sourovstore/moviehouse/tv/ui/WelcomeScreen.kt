package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.R

/**
 * WELCOME (v1.2) — the first page a signed-out TV shows.
 * ======================================================================================
 * The owner asked (2026-10-01) whether the TV should open straight on a sign-in form or show
 * the phone's intro and Get started "in a TV way, more beautifully". The big TV apps open on
 * ONE page, not a set of slides you have to click through with a remote: the catalogue
 * moving behind the brand, one line about the service and one button. That is this page.
 *
 * The wall behind is the real catalogue (the home page's first shelves, the same calls the
 * home page makes), slowly drifting; on a box with little memory it stands still. Without a
 * connection the page is the brand on a dark wash, never an error before anyone signed in.
 */
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    val startFr = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching {
            HomeStore.loadLayout()
            HomeStore.tab("home")?.let { HomeStore.loadTab(it) }
            HomeStore.shelves["home"].orEmpty().take(3).forEach { HomeStore.loadMore(it) }
        }
    }
    val posters: List<Card> = HomeStore.shelves["home"].orEmpty().take(3)
        .flatMap { HomeStore.rails[it.id]?.cards.orEmpty() }
        .filter { !it.poster.isNullOrBlank() }
        .distinctBy { cardKey(it) }
        .take(36)

    Box(Modifier.fillMaxSize().background(Mh.Page)) {
        if (posters.size >= 8) PosterWall(posters, Modifier.align(Alignment.CenterEnd))
        // Dark on the left where the words are, the wall showing through on the right.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Mh.Page, 0.36f to Mh.Page.copy(alpha = 0.94f), 0.62f to Mh.Page.copy(alpha = 0.55f), 1f to Mh.Page.copy(alpha = 0.25f),
                )
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.7f to Color.Transparent, 1f to Mh.Page)))

        Column(
            Modifier.align(Alignment.CenterStart).padding(start = 72.dp).widthIn(max = 470.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.mh_glyph), contentDescription = "MovieHouse", modifier = Modifier.height(40.dp))
                Spacer(Modifier.width(14.dp))
                Text("MovieHouse", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            }
            Spacer(Modifier.height(30.dp))
            Text(
                "Movies, series and so much more.",
                style = MaterialTheme.typography.displaySmall, color = Color.White,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Bangla, Hindi, English and many more languages, on the big screen. One account for your phone and your TV.",
                style = MaterialTheme.typography.bodyLarge, color = Mh.TextSecondary,
            )
            Spacer(Modifier.height(26.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Feature(TvIcons.NavHistory, "Continue on the TV where you stopped on your phone")
                Feature(TvIcons.Captions, "Subtitles and audio in the languages you choose")
                Feature(TvIcons.Lock, "Family Mode and a PIN for 18+")
            }
            Spacer(Modifier.height(34.dp))
            Row(Modifier.focusGroup(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                HeroButton("Get started", TvIcons.ChevronRight, solid = true, modifier = Modifier.focusRequester(startFr), onClick = onStart)
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "Sign in with your phone's camera, or with your e-mail and password.",
                style = MaterialTheme.typography.bodySmall, color = Mh.TextDim,
            )
        }
    }
    LaunchedEffect(Unit) { startFr.focusSoon() }
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(32.dp).background(Color(0x1FFFFFFF), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.titleSmall, color = Color.White)
    }
}

/** Three rows of real posters, tilted a little, drifting in opposite directions. */
@Composable
private fun PosterWall(cards: List<Card>, modifier: Modifier) {
    val still = MemoryProfile.current.tier == MemoryProfile.Tier.LOW
    val t = rememberInfiniteTransition(label = "wall")
    val drift by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Reverse), label = "drift",
    )
    val shift = if (still) 0f else drift
    val rows = 3
    val per = (cards.size / rows).coerceAtLeast(1)
    Box(
        modifier.fillMaxHeight().fillMaxWidth(0.72f)
            .graphicsLayer { rotationZ = -7f; scaleX = 1.18f; scaleY = 1.18f },
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            repeat(rows) { r ->
                val row = cards.drop(r * per).take(per)
                val dir = if (r % 2 == 0) -1f else 1f
                Row(
                    Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                        .graphicsLayer { translationX = dir * shift * 260.dp.toPx() - if (dir > 0) 260.dp.toPx() else 0f },
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { c ->
                        val url = MbImg.sized(c.poster, pxFor(120.dp)) ?: c.poster
                        CoverImage(url, c.blur, null, Modifier.width(118.dp).height(177.dp).clip(RoundedCornerShape(8.dp)))
                    }
                }
            }
        }
    }
}

/** "Press Back again to exit" — shown for 2.5 s after the first Back at the top of Home. */
@Composable
fun ExitHint(modifier: Modifier = Modifier) {
    Box(modifier.padding(bottom = 40.dp)) {
        Text(
            "Press Back again to exit MovieHouse",
            style = MaterialTheme.typography.titleSmall, color = Color.White,
            modifier = Modifier.background(Color(0xE61A1B20), RoundedCornerShape(22.dp))
                .padding(horizontal = 22.dp, vertical = 11.dp),
        )
    }
}
