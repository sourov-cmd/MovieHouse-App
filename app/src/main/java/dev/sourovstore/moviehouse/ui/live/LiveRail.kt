package dev.sourovstore.moviehouse.ui.live

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LIVE_TV_AVAILABLE
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.data.liveStatusLine
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * The Home entry to the Live hub, beside search and the bell (owner, 2026-11-18):
 * one pill, one place — its words turn over between LIVE SPORTS and LIVE TV so a
 * viewer learns both live behind the same door. Until Live TV exists the pill
 * honestly says SPORTS only ([LIVE_TV_AVAILABLE] is the one switch).
 */
@Composable
fun LiveEntryPill(onClick: () -> Unit) {
    var alt by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!LIVE_TV_AVAILABLE) return@LaunchedEffect
        while (true) {
            delay(2800)
            alt = !alt
        }
    }
    val pulse = rememberInfiniteTransition(label = "live-pill")
    val a by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "live-pill-dot",
    )
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MhRed)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).alpha(a).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(6.dp))
        AnimatedContent(
            targetState = alt,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "live-pill-words",
        ) { tv ->
            Text(
                if (tv) "LIVE TV" else "LIVE SPORTS",
                color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Black,
            )
        }
    }
}

/**
 * The Home rail of live banners (owner, 2026-11-18): what is on now first, then what
 * starts next, wide cards like the reference app's own Live row. Draws nothing at all
 * until the feed has answered with something to show, so the page never waits on it.
 */
@Composable
fun LiveRail(onSeeAll: () -> Unit, onOpen: (LiveEvent) -> Unit) {
    var feed by remember { mutableStateOf<LiveFeed?>(null) }
    LaunchedEffect(Unit) { runCatching { Api.liveEvents() }.onSuccess { feed = it } }
    val f = feed ?: return
    val now = rememberLiveNow()
    val shown = remember(f, now / 60_000L) {
        f.events.filter { it.statusAt(now) != "finished" }.take(10)
    }
    if (shown.isEmpty()) return
    Column(Modifier.padding(top = 18.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(MhRed))
            Spacer(Modifier.width(8.dp))
            Text("Live Sports", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text(
                "See All",
                color = MhTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onSeeAll() }.padding(4.dp),
            )
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown, key = { it.links.ifBlank { it.title + it.startUtc } }) { e ->
                LiveBannerCard(e, now) { onOpen(e) }
            }
        }
    }
}

/** One wide live banner: the two sides and their flags over the event's own art. */
@Composable
private fun LiveBannerCard(e: LiveEvent, now: Long, onClick: () -> Unit) {
    val status = e.statusAt(now)
    Box(
        Modifier.width(272.dp).height(152.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MhCard)
            .clickable(enabled = e.links.isNotBlank()) { onClick() },
    ) {
        if (e.eventLogo.isNotBlank()) {
            AsyncImage(
                model = e.eventLogo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().alpha(0.38f),
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.88f)),
                ),
            ),
        )
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(e.category, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                if (status == "live") LiveBadge()
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamFlag(e.teamAFlag, 30.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    e.teamAName.ifBlank { e.title },
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, false),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TeamFlag(e.teamBFlag, 30.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    e.teamBName,
                    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, false),
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                if (e.links.isBlank()) "No channels yet" else liveStatusLine(e, now),
                color = if (status == "live") Color(0xFFFF5A63) else MhTextSecondary,
                fontSize = 12.sp, fontWeight = if (status == "live") FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}
