package dev.sourovstore.moviehouse.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * THE LIVE HUB (owner, 2026-11-18) — one place for everything live.
 * =====================================================================
 * Sports today: every event the feed carries, under Live / Upcoming / Finished,
 * with the feed's own category icons (never emoji) and a Highlights shelf of its
 * own. Live TV joins this same page as its second tab when a source exists —
 * one door, so nobody has to learn a second place to look.
 */
@Composable
fun LiveHubScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpenEvent: (LiveEvent) -> Unit,
) {
    var feed by remember { mutableStateOf<LiveFeed?>(null) }
    var failed by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("sports") }
    var status by remember { mutableStateOf("live") }
    var category by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }

    LaunchedEffect(retry) {
        while (true) {
            runCatching { Api.liveEvents() }
                .onSuccess { feed = it; failed = false }
                .onFailure { if (feed == null) failed = true }
            delay(90_000)
        }
    }

    val now = rememberLiveNow()
    Column(Modifier.fillMaxSize().background(MhBg).padding(top = topInset)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(10.dp)) { IconBack(22.dp, Color.White) }
            Text("Live", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(10.dp))
            val f0 = feed
            if (f0 != null) {
                val liveCount = f0.events.count { it.statusAt(now) == "live" }
                if (liveCount > 0) LiveBadge()
            }
        }
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HubTab("Live Sports", tab == "sports") { tab = "sports" }
            HubTab("Live TV", tab == "tv") { tab = "tv" }
        }
        Spacer(Modifier.height(10.dp))

        if (tab == "tv") {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopCenter) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Live TV is coming soon", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Channels will live right here, beside Live Sports — one place for everything live.",
                        color = MhTextSecondary, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            return@Column
        }

        // Status filter: what their own app leads with (Live first), Highlights its own shelf.
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { FilterChip("Live", status == "live") { status = "live" } }
            item { FilterChip("Upcoming", status == "upcoming") { status = "upcoming" } }
            item { FilterChip("Finished", status == "finished") { status = "finished" } }
            item { FilterChip("All", status == "all") { status = "all" } }
            item { FilterChip("Highlights", status == "highlights") { status = "highlights" } }
        }
        Spacer(Modifier.height(8.dp))

        val f = feed
        if (f == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (failed) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Could not load live events", color = MhTextSecondary, fontSize = 14.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Try again",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MhRed)
                                .clickable { failed = false; retry++ }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                } else {
                    CircularProgressIndicator(color = MhRed)
                }
            }
            return@Column
        }

        // Category chips with the feed's own icons.
        if (status != "highlights" && f.cats.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { CategoryChip(null, "All", category == null) { category = null } }
                items(f.cats.entries.toList(), key = { it.key }) { (name, icon) ->
                    CategoryChip(icon, name, category == name) { category = name }
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        val shown = remember(f, status, category, now / 30_000L) {
            val base = if (status == "highlights") f.highlights
            else f.events.filter { status == "all" || it.statusAt(now) == status }
            if (status == "highlights" || category == null) base
            else base.filter { it.category.equals(category, ignoreCase = true) }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.TopCenter) {
                Text(
                    when (status) {
                        "live" -> "Nothing is live right now — check Upcoming."
                        "highlights" -> "No highlights yet."
                        else -> "Nothing here right now."
                    },
                    color = MhTextSecondary, fontSize = 13.5.sp,
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.links.ifBlank { it.title + it.startUtc } }) { e ->
                    LiveEventRow(e, now) { onOpenEvent(e) }
                    Box(Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 14.dp).background(Color(0x14FFFFFF)))
                }
                item { Spacer(Modifier.height(bottomInset + 24.dp)) }
            }
        }
    }
}

@Composable
private fun HubTab(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (on) MhRed else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FilterChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (on) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.35f))
            .border(1.dp, if (on) Color.Transparent else Color(0x59FFFFFF), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 5.dp),
    ) {
        Text(
            label,
            color = if (on) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun CategoryChip(icon: String?, label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (on) MhRed else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!icon.isNullOrBlank()) {
            AsyncImage(
                model = icon,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(17.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}
