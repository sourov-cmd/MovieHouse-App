package dev.sourovstore.moviehouse.ui.live

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveTvFeed
import dev.sourovstore.moviehouse.data.TvChannel
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TvCard = Color(0xFF131B2E)
// Selected means BRAND colour (owner, 2026-11-19), same rule as the sports hub.
private val TvAccent = MhRed

/** What the hub hands the player when a channel is tapped: the channel, its
 * source's label, and every channel of that source (the player's under-player
 * list and Previous/Next steps walk this same list). */
data class TvPlayTarget(
    val channel: TvChannel,
    val sourceLabel: String,
    val siblings: List<TvChannel> = emptyList(),
    /** Category id → display name for this source, so the player can name a
     * channel's category the way the hub does instead of showing a raw id. */
    val catNames: Map<String, String> = emptyMap(),
)

/**
 * The TV lists, loaded once and refreshed on an interval; the last good answer
 * stays on screen while a refresh is in flight or failing (Api keeps one on
 * disk for offline, like the sports feed's).
 */
class LiveTvState {
    var feed by mutableStateOf<LiveTvFeed?>(null)
    var loading by mutableStateOf(true)
    var failed by mutableStateOf(false)
    internal var refresher: () -> Unit = {}
    fun refresh() = refresher()
}

@Composable
fun rememberLiveTv(refreshMs: Long = 300_000L): LiveTvState {
    val state = remember { LiveTvState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            val f = runCatching { Api.liveTv() }.getOrNull()
            if (f != null) {
                state.feed = f
                state.failed = false
            } else if (state.feed == null) {
                state.failed = true
            }
            state.loading = false
            delay(refreshMs)
        }
    }
    state.refresher = {
        scope.launch {
            runCatching { Api.liveTv() }.getOrNull()?.let { state.feed = it; state.failed = false }
        }
    }
    return state
}

/** A bolt for the Pro Server tab. Drawn, never an emoji. */
@Composable
fun IconBolt(size: androidx.compose.ui.unit.Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.56f, h * 0.06f)
            lineTo(w * 0.22f, h * 0.56f)
            lineTo(w * 0.44f, h * 0.56f)
            lineTo(w * 0.38f, h * 0.94f)
            lineTo(w * 0.80f, h * 0.40f)
            lineTo(w * 0.57f, h * 0.40f)
            close()
        }
        drawPath(p, tint)
    }
}

/** A crown for the VIP Server tab. Drawn, never an emoji. */
@Composable
fun IconCrown(size: androidx.compose.ui.unit.Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.075f
        val p = Path().apply {
            moveTo(w * 0.10f, h * 0.72f)
            lineTo(w * 0.16f, h * 0.34f)
            lineTo(w * 0.36f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.26f)
            lineTo(w * 0.64f, h * 0.52f)
            lineTo(w * 0.84f, h * 0.34f)
            lineTo(w * 0.90f, h * 0.72f)
            close()
        }
        drawPath(p, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        drawLine(tint, Offset(w * 0.14f, h * 0.84f), Offset(w * 0.86f, h * 0.84f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** A magnifier for the channel search. Drawn, never an emoji. */
@Composable
fun IconSearch(size: androidx.compose.ui.unit.Dp = 20.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.09f
        drawCircle(tint, radius = w * 0.29f, center = Offset(w * 0.42f, h * 0.42f), style = Stroke(width = stroke))
        drawLine(tint, Offset(w * 0.63f, h * 0.63f), Offset(w * 0.88f, h * 0.88f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/** A small x that clears the search. Drawn, never an emoji. */
@Composable
fun IconClose(size: androidx.compose.ui.unit.Dp = 12.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.14f
        drawLine(tint, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.82f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.18f, h * 0.82f), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

/**
 * THE LIVE TV SECTION (owner, 2026-11-19)
 * =====================================================================
 * Two sources behind two tabs with icons — Pro Server and VIP Server, the
 * only names the app ever shows (the sources' own brands and plan systems
 * never appear; every channel here plays open for everyone). Under the tabs,
 * the source's categories as letter squares with counts — the sports hub's
 * own pattern — then the channels as a grid of logo cards. A channel the
 * source flags down stays in the grid, dimmed: it leaves only when the
 * owner names its replacement. A tap opens the channel in the live player;
 * its server picker appears there first whenever there is a choice to make.
 */
@Composable
fun LiveTvSection(
    modifier: Modifier = Modifier,
    onOpenChannel: (TvPlayTarget) -> Unit,
) {
    val state = rememberLiveTv()
    val feed = state.feed
    var source by rememberSaveable { mutableIntStateOf(0) } // 0 Pro Server, 1 VIP Server
    // Channels grid (the released look, the default) or the EPG guide.
    var guide by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf("") }
    // Channel search (owner, 2026-11-19): a name query searches EVERY
    // category of the current source; it clears neither on a tab switch
    // nor on leaving for a channel, like the grid's scroll below.
    var query by rememberSaveable { mutableStateOf("") }
    // The grid's scroll survives leaving for a channel and coming back
    // (owner, 2026-11-19: the hub forgot where you were). ONE STATE PER
    // SOURCE (owner, 2026-11-23): Pro and VIP used to share a single state,
    // so each grid opened scrolled to wherever the OTHER had been left.
    val proGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }
    val vipGridState = rememberSaveable(saver = LazyGridState.Saver) { LazyGridState() }

    when {
        state.loading && feed == null -> {
            Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                LiveLoading("Loading channels…")
            }
        }
        feed == null -> {
            // The NO-INTERNET glitch screen with auto-retry (owner, 2026-11-19).
            NoInternetGlitch(modifier) { state.refresh() }
        }
        else -> {
            val src = if (source == 0) feed.pro else feed.vip
            val sourceLabel = if (source == 0) "Pro Server" else "VIP Server"
            val catCounts = src.channels.groupingBy { it.cat.orEmpty() }.eachCount()
            val q = query.trim()
            val shown = if (q.isNotBlank()) {
                src.channels.filter { it.name.contains(q, ignoreCase = true) }
            } else {
                src.channels.filter { category.isBlank() || it.cat.orEmpty() == category }
            }
            // The other source's match count for the same query: search stays
            // per-source (owner's pick, 2026-11-19), but a match hiding in the
            // other tab is announced under the search box, one tap away.
            val other = if (source == 0) feed.vip else feed.pro
            val otherLabel = if (source == 0) "VIP Server" else "Pro Server"
            val otherMatches = if (q.isNotBlank()) {
                other.channels.count { it.name.contains(q, ignoreCase = true) }
            } else 0
            Column(modifier.fillMaxWidth()) {
                // The two sources, as tabs with icons
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SourceTab(
                        selected = source == 0,
                        label = "Pro Server",
                        count = feed.pro.channels.size,
                        icon = { tint -> IconBolt(21.dp, tint) },
                        modifier = Modifier.weight(1f),
                    ) { source = 0; category = "" }
                    SourceTab(
                        selected = source == 1,
                        label = "VIP Server",
                        count = feed.vip.channels.size,
                        icon = { tint -> IconCrown(21.dp, tint) },
                        modifier = Modifier.weight(1f),
                    ) { source = 1; category = "" }
                }
                // Channel search: one box for both sources; while a query
                // stands, the grid below shows matches from every category.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(12.dp)).background(TvCard)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconSearch(19.dp, MhTextDim)
                    Spacer(Modifier.width(9.dp))
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(TvAccent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (query.isEmpty()) {
                                    Text("Search channels", color = MhTextDim, fontSize = 14.sp)
                                }
                                inner()
                            }
                        },
                    )
                    if (query.isNotEmpty()) {
                        Box(
                            Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF1D2A44))
                                .clickable { query = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            IconClose(11.dp, Color.White)
                        }
                    }
                }
                // Cross-source hint: the same name may also live in the other
                // server — say so, and let one tap carry the query over.
                if (q.isNotBlank() && otherMatches > 0) {
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A1416))
                            .clickable { source = if (source == 0) 1 else 0 }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            if (shown.isEmpty()) {
                                "No match in $sourceLabel — $otherMatches ${if (otherMatches == 1) "channel" else "channels"} in $otherLabel. Tap to view."
                            } else {
                                "$otherMatches ${if (otherMatches == 1) "channel" else "channels"} also match in $otherLabel. Tap to view."
                            },
                            color = TvAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                // Channels grid or EPG guide — the grid stays the default,
                // so the released flow is unchanged until Guide is tapped.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    listOf(false to "Channels", true to "Guide").forEach { (isGuide, label) ->
                        val selected = guide == isGuide
                        Box(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(0xFF2A1416) else TvCard)
                                .then(if (selected) Modifier.border(1.dp, TvAccent, RoundedCornerShape(12.dp)) else Modifier)
                                .clickable { guide = isGuide }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (selected) Color.White else MhTextSecondary,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                if (guide) {
                    if (shown.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                if (q.isNotBlank()) "No channels match your search" else "No channels here right now",
                                color = MhTextSecondary, fontSize = 13.5.sp,
                            )
                        }
                    } else {
                        LiveEpgGuide(shown, Modifier.weight(1f)) { ch ->
                            onOpenChannel(
                                TvPlayTarget(
                                    ch, sourceLabel, src.channels,
                                    src.cats.associate { it.id to it.name },
                                ),
                            )
                        }
                    }
                } else {
                // Category squares with counts — the sports hub's own pattern
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(listOf("") + src.cats.map { it.id }.filter { it.isNotBlank() }, key = { it.ifBlank { "all" } }) { catId ->
                        val selected = category == catId
                        val name = if (catId.isBlank()) "All" else (src.cats.firstOrNull { it.id == catId }?.name ?: catId)
                        val n = if (catId.isBlank()) src.channels.size else (catCounts[catId] ?: 0)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box {
                                Box(
                                    Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(TvCard)
                                        .then(if (selected) Modifier.border(1.5.dp, TvAccent, RoundedCornerShape(13.dp)) else Modifier)
                                        .clickable { category = catId },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (catId.isBlank()) "All" else name.take(1).uppercase(),
                                        color = if (selected) TvAccent else Color.White,
                                        fontSize = if (catId.isBlank()) 13.sp else 17.sp,
                                        fontWeight = FontWeight.Black,
                                    )
                                }
                                if (n > 0) {
                                    // A pill, not a fixed circle: wider counts (171 on
                                    // All) were clipped by the 17.dp disc.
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
                                name,
                                color = if (selected) Color.White else MhTextSecondary,
                                fontSize = 10.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(58.dp), textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                if (shown.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (q.isNotBlank()) "No channels match your search" else "No channels here right now",
                            color = MhTextSecondary, fontSize = 13.5.sp,
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        state = if (source == 0) proGridState else vipGridState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(shown, key = { sourceLabel + ":" + it.sid }) { ch ->
                            TvChannelCard(ch, number = src.channels.indexOf(ch) + 1) {
                                onOpenChannel(
                                    TvPlayTarget(
                                        ch, sourceLabel, src.channels,
                                        src.cats.associate { it.id to it.name },
                                    ),
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SourceTab(
    selected: Boolean,
    label: String,
    count: Int,
    icon: @Composable (Color) -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp))
            .background(if (selected) Color(0xFF2A1416) else TvCard)
            .then(if (selected) Modifier.border(1.dp, TvAccent, RoundedCornerShape(12.dp)) else Modifier)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(if (selected) TvAccent else MhTextDim)
        Spacer(Modifier.width(9.dp))
        Column {
            Text(
                label, color = if (selected) Color.White else MhTextSecondary,
                fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            )
            Text(
                "$count channels", color = if (selected) TvAccent else MhTextDim,
                fontSize = 10.5.sp, maxLines = 1,
            )
        }
    }
}

/** One channel (owner, 2026-11-22 — the reference app's grid, mirrored):
 * its logo in ONE uniform rounded square tile — light background, logo fitted
 * inside, same size and shape for every channel, nothing cropped — and under
 * it the channel's number and name ("01. Channel I"). Four to a row. A down
 * channel stays, dimmed — never silently dropped. Server counts are NEVER
 * shown on a card (owner, 2026-11-19). */
@Composable
private fun TvChannelCard(ch: TvChannel, number: Int, onClick: () -> Unit) {
    var logoFailed by remember(ch.sid) { mutableStateOf(false) }
    val dim = if (ch.down) 0.45f else 1f
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(TvCard)
            .clickable(enabled = ch.servers.isNotEmpty()) { onClick() }
            .padding(start = 15.dp, end = 15.dp, top = 9.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // THE STAGE (measured from the source app's own grid, owner,
        // 2026-11-23): every logo, whatever its own shape, is presented on
        // the same fixed white stage - about 60 percent of the card width,
        // 47:44 - inside a dark card, with the name inside the card under
        // the stage. The old card let the logo fill a square tile edge to
        // edge, so a logo with a baked-in background bled to the edges and
        // a padded one floated small; the grid read uneven though every
        // tile was the same size.
        Box(
            Modifier.fillMaxWidth().aspectRatio(47f / 44f).alpha(dim)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xFFF2F3F5)),
            contentAlignment = Alignment.Center,
        ) {
            val logo = ch.logo
            if (!logo.isNullOrBlank() && !logoFailed) {
                AsyncImage(
                    model = logo, contentDescription = null,
                    contentScale = ContentScale.Fit,
                    onError = { logoFailed = true },
                    modifier = Modifier.fillMaxSize().padding(5.dp),
                )
            } else {
                // No logo of its own (or one that failed to load): the
                // stage carries OUR logo, never a bare letter (owner,
                // 2026-11-24).
                MhLogo(30.dp)
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            "%02d. %s".format(number, ch.name),
            color = Color.White.copy(alpha = dim), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        // The source's premium tier under the app's own name (owner,
        // 2026-11-23): the card says VIP — never the source's Paid/Plus word.
        if (ch.plus || ch.down) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (ch.plus) {
                    Text("VIP", color = TvAccent, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                if (ch.down) {
                    Text("Down", color = MhTextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
