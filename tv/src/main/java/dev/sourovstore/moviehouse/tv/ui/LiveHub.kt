package dev.sourovstore.moviehouse.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.data.LiveTvFeed
import dev.sourovstore.moviehouse.data.TvChannel
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.data.liveDateText
import dev.sourovstore.moviehouse.data.liveServers
import dev.sourovstore.moviehouse.data.liveStartsInText
import dev.sourovstore.moviehouse.data.liveStatusLine
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.tv.player.TvLiveChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * THE LIVE HUB ON TV (owner, 2026-11-25 — the phone's Live hub, television-shaped).
 * -----------------------------------------------------------------------------------------
 * One section, two tabs inside it, as on the phone: Live Sports (the gateway's CricZ
 * feed — live now, upcoming, highlights) and Live TV (the two house sources behind
 * generic Pro / VIP labels; no source branding anywhere, the owner's rule). Everything
 * here is read from :core's Api, the same answers the phone draws.
 *
 * A sports event is never played blind: tapping it opens its own channel list and the
 * viewer picks the channel first (the owner's rule on the phone, kept here). A TV
 * channel plays at once, and the player keeps the whole source as its dial.
 */
/** Where the hub was, kept across visits (owner, 2026-11-26: coming
 *  back must find things as they were, as on the phone). The hub
 *  leaves composition while a channel plays, so its tab, source,
 *  category and loaded feeds live here, not in `remember` alone. */
private object LiveHubMemory {
    var feed: LiveFeed? = null
    var tvFeed: LiveTvFeed? = null
    var tab: Int = 0
    var source: Int = 0
    var catId: String = ""
    var guide: Boolean = false
    var sportsCat: String = ""
    // The lists' own places, kept with the rest (owner, 2026-11-26: the
    // exact scroll position too, not only the tab and the filters).
    // The states live here because the hub leaves composition in play.
    val sportsListState = LazyListState()
    val tvGridState = LazyGridState()
    val tvGuideState = LazyListState()
    private val rowStates = mutableMapOf<String, LazyListState>()
    fun rowState(key: String): LazyListState = rowStates.getOrPut(key) { LazyListState() }
}

@Composable
fun LiveHubScreen(onPlay: (Route.LivePlay) -> Unit) {
    var feed by remember { mutableStateOf(LiveHubMemory.feed) }
    var tvFeed by remember { mutableStateOf(LiveHubMemory.tvFeed) }
    var failed by remember { mutableStateOf(false) }
    var tvFailed by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(LiveHubMemory.tab) } // 0 = Sports, 1 = TV
    var source by remember { mutableStateOf(LiveHubMemory.source) } // 0 = Pro, 1 = VIP
    var catId by remember { mutableStateOf(LiveHubMemory.catId) }
    var guide by remember { mutableStateOf(LiveHubMemory.guide) }
    var sportsCat by remember { mutableStateOf(LiveHubMemory.sportsCat) }
    var pickFor by remember { mutableStateOf<LiveEvent?>(null) }
    var pickVod by remember { mutableStateOf(false) }
    var resolving by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val scope = rememberCoroutineScope()

    fun load() {
        scope.launch {
            runCatching { Api.liveEvents() }
                .onSuccess { feed = it; failed = false }
                .onFailure { if (feed == null) failed = true }
        }
        scope.launch {
            runCatching { Api.liveTv() }
                .onSuccess { tvFeed = it; tvFailed = false }
                .onFailure { if (tvFeed == null) tvFailed = true }
        }
    }

    LaunchedEffect(feed) { LiveHubMemory.feed = feed }
    LaunchedEffect(tvFeed) { LiveHubMemory.tvFeed = tvFeed }
    LaunchedEffect(tab) { LiveHubMemory.tab = tab }
    LaunchedEffect(source) { LiveHubMemory.source = source }
    LaunchedEffect(catId) { LiveHubMemory.catId = catId }
    LaunchedEffect(guide) { LiveHubMemory.guide = guide }
    LaunchedEffect(sportsCat) { LiveHubMemory.sportsCat = sportsCat }
    LaunchedEffect(Unit) {
        load()
        while (true) { delay(1_000); now = System.currentTimeMillis() }
    }

    BackHandler(enabled = pickFor != null) { pickFor = null }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 40.dp, end = 48.dp, top = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Live", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(28.dp))
                HubChip("Sports", tab == 0) { tab = 0 }
                Spacer(Modifier.width(10.dp))
                HubChip("TV", tab == 1) { tab = 1 }
            }
            Spacer(Modifier.height(18.dp))
            when {
                tab == 0 && feed == null && !failed -> CenterMessage("Loading live…")
                tab == 0 && feed == null && failed -> TvGlitch(Modifier.fillMaxSize(), focusButtons = true) { load() }
                tab == 0 -> SportsTab(feed!!, now, sportsCat, onCat = { sportsCat = it }, onEvent = { e, vod -> pickFor = e; pickVod = vod })
                else -> {
                    val f = tvFeed
                    if (f == null) {
                        if (tvFailed) TvGlitch(Modifier.fillMaxSize(), focusButtons = true) { load() }
                        else CenterMessage("Loading channels…")
                    } else TvTab(f, source, catId, guide, now, onSource = { source = it; catId = "" }, onCat = { catId = it }, onGuide = { guide = it }, onChannel = { ch, all ->
                        onPlay(
                            Route.LivePlay(
                                title = ch.name,
                                channels = all.map { c ->
                                    TvLiveChannel(name = c.name, logo = c.logo ?: "", servers = c.liveServers())
                                },
                                at = all.indexOf(ch).coerceAtLeast(0),
                            )
                        )
                    })
                }
            }
        }

        // The event's own channels: pick first, then play (never a blind auto-play).
        val ev = pickFor
        if (ev != null) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.width(520.dp).background(Mh.Card, RoundedCornerShape(16.dp)).padding(24.dp),
                ) {
                    Text(ev.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (resolving) "Opening…" else "Pick a channel",
                        color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(14.dp))
                    val firstReq = remember { FocusRequester() }
                    LaunchedEffect(ev) { runCatching { firstReq.requestFocus() } }
                    ev.servers.forEachIndexed { i, ref ->
                        Surface(
                            onClick = {
                                if (resolving) return@Surface
                                resolving = true
                                scope.launch {
                                    val play = runCatching { Api.livePlay(ev.links) }.getOrNull()
                                    resolving = false
                                    pickFor = null
                                    if (play != null && play.servers.isNotEmpty()) {
                                        onPlay(
                                            Route.LivePlay(
                                                title = ev.title,
                                                channels = listOf(
                                                    TvLiveChannel(name = ev.title, logo = ev.eventLogo, servers = play.servers)
                                                ),
                                                at = 0,
                                                startServer = i.coerceIn(0, play.servers.lastIndex),
                                                vod = pickVod,
                                                sports = true,
                                            )
                                        )
                                    }
                                }
                            },
                            modifier = (if (i == 0) Modifier.focusRequester(firstReq) else Modifier).fillMaxWidth().padding(vertical = 3.dp),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Surface, focusedContainerColor = Color.White, focusedContentColor = Color.Black),
                        ) {
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(ref.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                if (ref.tag.isNotBlank()) {
                                    Spacer(Modifier.width(10.dp))
                                    Text(ref.tag, color = Mh.Red, fontWeight = FontWeight.Black, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    if (ev.servers.isEmpty()) {
                        Text("Channels open closer to the start.", color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun HubChip(label: String, on: Boolean, click: () -> Unit) {
    Surface(
        onClick = click,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (on) Mh.Red else Mh.Surface,
            contentColor = Color.White,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun SportsTab(feed: LiveFeed, now: Long, cat: String, onCat: (String) -> Unit, onEvent: (LiveEvent, Boolean) -> Unit) {
    val inCat = { e: LiveEvent -> cat.isBlank() || e.category == cat }
    val live = feed.events.filter { it.statusAt(now) == "live" && inCat(it) }
    val upcoming = feed.events.filter { it.statusAt(now) == "upcoming" && inCat(it) }.sortedBy { it.startUtc }
    val finished = feed.events.filter { it.statusAt(now) == "finished" && inCat(it) }.sortedByDescending { it.startUtc }
    val catCounts = feed.events.groupingBy { it.category }.eachCount()
    val cats = catCounts.keys.filter { it.isNotBlank() }.sortedByDescending { catCounts[it] }
    LazyColumn(Modifier.fillMaxSize(), state = LiveHubMemory.sportsListState, verticalArrangement = Arrangement.spacedBy(26.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
        if (cats.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                    item { HubChip("All (${feed.events.size})", cat.isBlank()) { onCat("") } }
                    items(cats, key = { it }) { c -> HubChip("$c (${catCounts[c]})", cat == c) { onCat(c) } }
                }
            }
        }
        if (live.isNotEmpty()) {
            item { SectionTitle("Live now") }
            item { EventRow(live, feed, now, rowKey = "live") { onEvent(it, false) } }
        }
        if (upcoming.isNotEmpty()) {
            item { SectionTitle("Upcoming") }
            item { EventRow(upcoming, feed, now, rowKey = "upcoming") { onEvent(it, false) } }
        }
        if (finished.isNotEmpty()) {
            item { SectionTitle("Finished") }
            item { EventRow(finished, feed, now, rowKey = "finished") { onEvent(it, false) } }
        }
        if (feed.highlights.isNotEmpty()) {
            item { SectionTitle("Highlights") }
            item { EventRow(feed.highlights, feed, now, vod = true, rowKey = "highlights") { onEvent(it, true) } }
        }
        if (live.isEmpty() && upcoming.isEmpty() && finished.isEmpty() && feed.highlights.isEmpty()) {
            item { CenterMessage("No matches right now. Check back soon.") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

/** A team's flag in a circle, the phone's way; a letter stands in
 *  when the feed carries no flag or the image fails. */
@Composable
private fun TvTeamFlag(url: String, name: String) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(
        Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Mh.Surface),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isBlank() || failed) {
            Text(name.take(1).uppercase(), color = Mh.TextSecondary, fontWeight = FontWeight.Black, fontSize = 17.sp)
        } else {
            AsyncImage(
                model = url, contentDescription = null,
                contentScale = ContentScale.Crop, // not-a-poster: a flag fills its circle — the phone's TeamFlag crops the same way
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().clip(androidx.compose.foundation.shape.CircleShape),
            )
        }
    }
}

@Composable
private fun EventRow(events: List<LiveEvent>, feed: LiveFeed, now: Long, vod: Boolean = false, rowKey: String, onEvent: (LiveEvent) -> Unit) {
    LazyRow(state = LiveHubMemory.rowState(rowKey), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(events, key = { it.links + it.eventName }) { e ->
            Surface(
                onClick = { onEvent(e) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            ) {
                TvEventCard(e, now, vod)
            }
        }
    }
}

/**
 * One event, the phone's card shape at TV size (owner, 2026-11-26):
 * the competition line on top, the two sides with their flags, and
 * the middle given to the state of the match — centred, as on the
 * phone: a ticking elapsed clock while it runs, the start time, the
 * date in red and "Starts in …" before it, "Event Finished" after.
 * A highlight is a recording: REPLAY chip, and the day it was played
 * in the middle — never a fake live clock.
 * The Home page's Live shelf draws this same card (owner, 2026-11-26:
 * the main Homepage shows the same card design as the hub).
 */
@Composable
fun TvEventCard(e: LiveEvent, now: Long, vod: Boolean) {
    val status = e.statusAt(now)
    Column(Modifier.width(376.dp).height(178.dp).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (e.eventLogo.isNotBlank()) {
                AsyncImage(model = e.eventLogo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                (e.category.uppercase() + if (e.eventName.isNotBlank() && e.eventName != e.title) " | " + e.eventName.uppercase() else ""),
                color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (vod) {
                Box(Modifier.background(Mh.Surface, RoundedCornerShape(4.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("REPLAY", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            } else if (status == "live") {
                Box(Modifier.background(Mh.Red, RoundedCornerShape(4.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("LIVE", color = Color.White, fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            } else if (e.isHot || e.priority >= 10) {
                Box(Modifier.background(Color(0xFF08C7D6), RoundedCornerShape(4.dp)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("HOT", color = Color(0xFF06222B), fontWeight = FontWeight.Black, fontSize = 11.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (e.teamAName.isNotBlank() && e.teamBName.isNotBlank()) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    TvTeamFlag(e.teamAFlag, e.teamAName)
                    Spacer(Modifier.height(5.dp))
                    Text(e.teamAName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(
                    Modifier.weight(1.15f).padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        vod -> {
                            Text(liveTimeText(e.startUtc), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(liveDateText(e.startUtc), color = Mh.Red, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        status == "live" -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Mh.Red))
                                Spacer(Modifier.width(5.dp))
                                Text("LIVE", color = Mh.Red, fontSize = 12.sp, fontWeight = FontWeight.Black)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(liveClock(now - e.startUtc), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        status == "upcoming" -> {
                            Text(liveTimeText(e.startUtc), color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(liveDateText(e.startUtc), color = Mh.Red, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(2.dp))
                            Text(liveStartsInText(e, now), color = Mh.TextSecondary, fontSize = 11.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                        else -> {
                            Text(liveTimeText(e.startUtc), color = Mh.TextSecondary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Text(liveDateText(e.startUtc), color = Mh.Red, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Spacer(Modifier.height(2.dp))
                            Text("Event Finished", color = Mh.TextDim, fontSize = 11.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    TvTeamFlag(e.teamBFlag, e.teamBName)
                    Spacer(Modifier.height(5.dp))
                    Text(e.teamBName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
        } else {
            // No two sides in the feed entry: the title carries it, the
            // state stays centred under it.
            Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.weight(1f))
            Text(
                if (vod) highlightDateLine(e) else liveStatusLine(e, now),
                color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1,
            )
        }
    }
}

/** A highlight card's date line: the day the match was played, in
 *  the viewer's own time (kept for the title-only card shape). */
private fun highlightDateLine(e: LiveEvent): String {
    if (e.startUtc <= 0L) return "Highlights"
    val fmt = java.text.SimpleDateFormat("d MMM · HH:mm", java.util.Locale.ENGLISH)
    return fmt.format(java.util.Date(e.startUtc))
}

@Composable
private fun TvTab(
    feed: LiveTvFeed,
    source: Int,
    catId: String,
    guide: Boolean,
    now: Long,
    onSource: (Int) -> Unit,
    onCat: (String) -> Unit,
    onGuide: (Boolean) -> Unit,
    onChannel: (TvChannel, List<TvChannel>) -> Unit,
) {
    val src = if (source == 0) feed.pro else feed.vip
    val shown = src.channels.filter { catId.isBlank() || it.cat == catId }
    Column(Modifier.fillMaxSize()) {
        // The sources get their own row inside the TV tab (owner,
        // 2026-11-26: not on the same line as the Sports/TV tabs —
        // as on the phone, where Pro/VIP live inside the TV section).
        Row(verticalAlignment = Alignment.CenterVertically) {
            HubChip("Pro", source == 0) { onSource(0) }
            Spacer(Modifier.width(10.dp))
            HubChip("VIP", source == 1) { onSource(1) }
            Spacer(Modifier.weight(1f))
            // Channels (the released grid) stays the default; the guide
            // is the phone's now/next rows at TV size (queue step 7).
            HubChip("Channels", !guide) { onGuide(false) }
            Spacer(Modifier.width(10.dp))
            HubChip("Guide", guide) { onGuide(true) }
        }
        Spacer(Modifier.height(14.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
            item { HubChip("All", catId.isBlank()) { onCat("") } }
            items(src.cats, key = { it.id }) { c -> HubChip(c.name, catId == c.id) { onCat(c.id) } }
        }
        Spacer(Modifier.height(16.dp))
        if (shown.isEmpty()) {
            CenterMessage("No channels here right now.")
        } else if (guide) {
            TvEpgGuide(
                channels = shown,
                now = now,
                state = LiveHubMemory.tvGuideState,
                modifier = Modifier.fillMaxSize(),
            ) { ch -> onChannel(ch, src.channels) }
        } else {
            LazyVerticalGrid(
                state = LiveHubMemory.tvGridState,
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 40.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(shown, key = { it.sid }) { ch ->
                    TvChannelCard(ch) { onChannel(ch, src.channels) }
                }
            }
        }
    }
}

/**
 * The channel card, the owner's measured recipe from the reference app: a dark
 * card, the logo on a fixed white stage in the middle, the name inside at the
 * bottom. A paid source channel wears our own red VIP chip — never the source's
 * word for it.
 */
@Composable
private fun TvChannelCard(ch: TvChannel, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = ch.servers.isNotEmpty(),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF14161C), focusedContainerColor = Color(0xFF14161C)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Box(Modifier.height(118.dp).padding(10.dp)) {
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(62.dp).background(Color.White, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (!ch.logo.isNullOrBlank()) {
                    AsyncImage(
                        model = ch.logo, contentDescription = ch.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                    )
                }
            }
            Text(
                ch.name,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                color = Color.White, style = MaterialTheme.typography.bodyMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (ch.plus) {
                Box(
                    Modifier.align(Alignment.TopEnd).background(Mh.Red, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                ) { Text("VIP", color = Color.White, fontWeight = FontWeight.Black, fontSize = 10.sp) }
            }
        }
    }
}
