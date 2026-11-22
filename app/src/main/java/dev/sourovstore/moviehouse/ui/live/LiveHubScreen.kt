package dev.sourovstore.moviehouse.ui.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.liveServers
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.common.IconStar
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

private val HubCard = Color(0xFF131B2E)
// Selected means BRAND colour (owner, 2026-11-19): the hub's old cyan accent is
// gone from every selected state — tabs, chips and the bottom nav read red.
private val HubAccent = MhRed

/**
 * THE LIVE HUB (owner, 2026-11-18, second build — laid out after the source app's
 * own Live Events screen, in MovieHouse branding)
 * =====================================================================
 * Category icons across the top with their counts, then the four state chips —
 * All / Live / Upcoming / Finished — each carrying its count, then the match
 * cards. Live Sports, Highlights and Live TV live at the BOTTOM as icons, the
 * way the source app keeps its sections, not as words across the top. Where a
 * match has not started, its card carries the Notify bell; where it is running,
 * its clock ticks. The chosen tab, filter, category and scroll all survive
 * leaving and coming back — Back from a match returns to this exact place.
 */
@Composable
fun LiveHubScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpenEvent: (LiveEvent) -> Unit,
) {
    val state = rememberLiveFeed()
    val feed = state.feed
    val now = rememberLiveNow()
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 Sports, 1 Highlights, 2 TV
    var filter by rememberSaveable { mutableStateOf("all") }
    var category by rememberSaveable { mutableStateOf("") }
    // One scroll state PER list (owner, 2026-11-19): Sports and Highlights used to
    // share a single state, so each list inherited the other's scroll position and
    // the hub looked like it had forgotten where you were.
    val sportsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val highlightsListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }

    // A tapped TV channel plays right here, in the live player, OVER the hub
    // (owner, 2026-11-22): the hub stays composed underneath — its tab, its
    // Pro/VIP source, its category, its scroll — so Back from the player lands
    // on the grid exactly as it was left. The 1.2.61 build returned early and
    // threw the whole hub away; coming back rebuilt it from the top and the
    // viewer landed on Pro Server at the start, which he reported.
    var tvTarget by remember { mutableStateOf<TvPlayTarget?>(null) }
    val target = tvTarget

    Box(Modifier.fillMaxSize().background(MhBg)) {
    Column(Modifier.fillMaxSize().padding(top = topInset)) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(10.dp)) { IconBack(22.dp, Color.White) }
            Text(
                when (tab) {
                    1 -> "Highlights"
                    2 -> "Live TV"
                    else -> "Live Events"
                },
                color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (tab == 0 && feed != null) {
                val liveCount = feed.events.count { it.statusAt(now) == "live" }
                if (liveCount > 0) {
                    LiveEq()
                    Spacer(Modifier.width(6.dp))
                    Text("$liveCount live", color = MhRed, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when {
            tab == 2 -> {
                LiveTvSection(Modifier.weight(1f)) { tvTarget = it }
            }
            state.loading && feed == null -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LiveLoading("Loading live matches…")
                }
            }
            feed == null -> {
                // The NO-INTERNET glitch screen with auto-retry (owner, 2026-11-19).
                NoInternetGlitch(Modifier.weight(1f)) { state.refresh() }
            }
            tab == 1 -> {
                if (feed.highlights.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No highlights right now", color = MhTextSecondary, fontSize = 13.5.sp)
                    }
                } else {
                    LazyColumn(
                        state = highlightsListState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(feed.highlights, key = { "hl:" + it.links }) { e ->
                            LiveEventCard(e, now) { onOpenEvent(e) }
                        }
                    }
                }
            }
            else -> {
                val events = feed.events
                val counts = mapOf(
                    "all" to events.size,
                    "live" to events.count { it.statusAt(now) == "live" },
                    "upcoming" to events.count { it.statusAt(now) == "upcoming" },
                    "finished" to events.count { it.statusAt(now) == "finished" },
                )
                val catCounts = events.groupingBy { it.category }.eachCount()
                val cats = listOf("") + catCounts.keys.sortedByDescending { catCounts[it] }
                // Category icon row
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(cats, key = { it.ifBlank { "all" } }) { cat ->
                        val selected = category == cat
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Box(
                                    Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(HubCard)
                                        .then(if (selected) Modifier.border(1.5.dp, HubAccent, RoundedCornerShape(13.dp)) else Modifier)
                                        .clickable { category = cat },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val icon = if (cat.isBlank()) "" else feed.cats[cat].orEmpty()
                                    if (icon.isNotBlank()) {
                                        AsyncImage(
                                            model = icon, contentDescription = null,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    } else {
                                        Text(
                                            if (cat.isBlank()) "All" else cat.take(1).uppercase(),
                                            color = if (selected) HubAccent else Color.White,
                                            fontSize = if (cat.isBlank()) 13.sp else 17.sp,
                                            fontWeight = FontWeight.Black,
                                        )
                                    }
                                }
                                val n = if (cat.isBlank()) events.size else (catCounts[cat] ?: 0)
                                if (n > 0) {
                                    // A pill, not a fixed circle (owner, 2026-11-19): two-
                                    // and three-digit counts were clipped by the 17.dp disc.
                                    Box(
                                        Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp)
                                            .height(17.dp).widthIn(min = 17.dp).clip(RoundedCornerShape(50))
                                            .background(MhRed).padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("$n", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black, softWrap = false)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (cat.isBlank()) "All" else cat,
                                color = if (selected) Color.White else MhTextSecondary,
                                fontSize = 10.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(58.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                // State chips with counts
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(listOf("all", "live", "upcoming", "finished"), key = { it }) { f ->
                        val selected = filter == f
                        Row(
                            Modifier.clip(RoundedCornerShape(50))
                                // Selected = solid brand red (owner, 2026-11-19).
                                .background(if (selected) MhRed else HubCard)
                                .clickable { filter = f }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Selected reads by colour and weight alone — the app's
                            // no-emoji rule (and its test) bars tick glyphs here.
                            Text(
                                when (f) {
                                    "all" -> "All"
                                    "live" -> "Live"
                                    "upcoming" -> "Upcoming"
                                    else -> "Finished"
                                },
                                color = if (selected) Color.White else MhTextSecondary,
                                fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "(${counts[f] ?: 0})",
                                color = if (selected) Color.White else MhTextDim,
                                fontSize = 12.sp, softWrap = false,
                            )
                        }
                    }
                }
                val shown = events.filter {
                    (category.isBlank() || it.category == category) &&
                        (filter == "all" || it.statusAt(now) == filter)
                }
                if (shown.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            when (filter) {
                                "live" -> "No matches are live right now"
                                "upcoming" -> "No upcoming matches here"
                                "finished" -> "No finished matches here"
                                else -> "No matches here right now"
                            },
                            color = MhTextSecondary, fontSize = 13.5.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        state = sportsListState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown, key = { it.links }) { e ->
                            LiveEventCard(e, now) { onOpenEvent(e) }
                        }
                    }
                }
            }
        }

        // Bottom section nav — icons, like the source app (owner, 2026-11-18)
        Row(
            Modifier.fillMaxWidth().background(Color(0xFF0C1322))
                .padding(top = 8.dp, bottom = bottomInset + 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            HubNavItem(tab == 0, "Live Sports", { IconBroadcast(24.dp, if (tab == 0) HubAccent else MhTextDim) }) { tab = 0 }
            HubNavItem(tab == 1, "Highlights", { IconStar(24.dp, if (tab == 1) HubAccent else MhTextDim) }) { tab = 1 }
            HubNavItem(tab == 2, "Live TV", { IconTvGlyph(24.dp, if (tab == 2) HubAccent else MhTextDim) }) { tab = 2 }
        }
    }
    if (target != null) {
        LivePlayerScreen(
            links = "tv:" + target.sourceLabel + ":" + target.channel.sid,
            title = target.channel.name,
            sub = target.sourceLabel,
            logo = target.channel.logo,
            startUtc = 0,
            endUtc = 0,
            topInset = topInset,
            bottomInset = bottomInset,
            onBack = { tvTarget = null },
            presetServers = target.channel.liveServers(),
            tvChannels = target.siblings,
            tvCurrentSid = target.channel.sid,
            tvSourceLabel = target.sourceLabel,
            tvCatNames = target.catNames,
            onTvPick = { tvTarget = it },
        )
    }
    }
}

@Composable
private fun HubNavItem(
    selected: Boolean,
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        icon()
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            color = if (selected) HubAccent else MhTextDim,
            fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
