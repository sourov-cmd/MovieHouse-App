package dev.sourovstore.moviehouse.ui.live

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.R
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.data.liveStartsInText
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * THE HOME DOOR TO LIVE (owner, 2026-11-18)
 * =====================================================================
 * A round badge beside the search box — an image in a circle, the way the
 * platforms do it — turning over between LIVE SPORTS and LIVE TV so both are
 * known to live behind the one door. The owner decided (2026-11-18) that the
 * turn-over runs from the very first build: Live TV is coming to this same
 * door, the test builds are his alone, and nothing is released to users
 * until Live TV is really inside.
 */
@Composable
fun LiveEntryBadge(onOpenLive: () -> Unit) {
    var tvSide by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3500)
            tvSide = !tvSide
        }
    }
    Box(
        Modifier.size(38.dp).clip(CircleShape).clickable { onOpenLive() },
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = tvSide, animationSpec = tween(450), label = "live-badge") { tv ->
            Image(
                painter = painterResource(if (tv) R.drawable.badge_live_tv else R.drawable.badge_live_sports),
                contentDescription = if (tv) "Live TV" else "Live Sports",
                modifier = Modifier.size(38.dp).clip(CircleShape),
            )
        }
    }
}

/**
 * The service notice, in the app as on the website (owner, 2026-11-18): one slim
 * line under the hero when the gateway carries a notice, gone when it does not.
 *
 * The motion copies the moviehouse.bond ticker exactly (owner, 2026-11-19): the
 * box animates IN, the line shows and — when it is longer than the box — scrolls
 * SLOWLY sideways so every word can be read, then the box animates OUT and the
 * next line takes its turn the same way (the gateway field carries EN/BN pairs,
 * so each message is read in English, then in Bangla, then the loop restarts).
 * The old build cross-faded two ellipsised lines every six seconds, which cut
 * the long lines off mid-sentence.
 */
@Composable
fun LiveNoticeBanner() {
    val state = rememberLiveFeed()
    val raw = state.feed?.notice?.trim().orEmpty()
    // The notice is the app's status line while a problem lasts (owner, 2026-11-18):
    // it tells users plainly what is not working so nobody blames their phone or
    // gives up on the app. There is deliberately NO dismiss button — a user who
    // swiped it away on day one would meet the same broken video on day three and
    // think the app is simply broken. It lives exactly as long as the problem
    // does: clear the text at the gateway and it vanishes for everyone at once.
    // Several short lines can ride in the one field, separated by "||"; they
    // take turns, the way the website's notice cycles.
    val lines = remember(raw) { raw.split("||").map { it.trim() }.filter { it.isNotBlank() } }
    if (lines.isEmpty()) return
    var idx by remember(lines) { mutableStateOf(0) }
    var cycle by remember(lines) { mutableStateOf(0) }
    val boxAnim = remember(lines) { Animatable(0f) }
    val scrollAnim = remember(lines) { Animatable(0f) }
    var textWPx by remember(lines, idx) { mutableStateOf(0) }
    var boxWPx by remember(lines) { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // The cycle is keyed on the LINE only — never on the measured widths. The
    // 1.2.61 build keyed it on textWPx/boxWPx too, and the text was measured
    // inside the clipped box, so its "width" came back capped at the box width,
    // the overflow computed as ZERO, and the line sat still forever (owner,
    // 2026-11-22: "the text stays in one place, the whole line cannot be read").
    // The text below is now measured UNBOUNDED (wrapContentWidth), and this
    // effect waits for the measurements instead of restarting on them.
    LaunchedEffect(lines, idx, cycle) {
        boxAnim.snapTo(0f)
        scrollAnim.snapTo(0f)
        var waited = 0
        while ((textWPx == 0 || boxWPx == 0) && waited < 40) {
            delay(50)
            waited++
        }
        // Box animates in.
        boxAnim.animateTo(1f, tween(380))
        // Hold so the start of the line can be read before it moves.
        delay(1100)
        val overflowPx = (textWPx - boxWPx).coerceAtLeast(0)
        if (overflowPx > 0) {
            // The website ticker's pace: the whole line crosses in the time its
            // own length needs at ~40 dp per second — slow enough to read as
            // it passes, fast enough to finish (owner, 2026-11-22).
            val speedPxPerSec = with(density) { 40.dp.toPx() }.coerceAtLeast(1f)
            val ms = (overflowPx / speedPxPerSec * 1000f).toInt().coerceAtLeast(2500)
            scrollAnim.animateTo(overflowPx.toFloat(), tween(ms, easing = LinearEasing))
        } else {
            // Short line: nothing to scroll, just let it be read.
            delay(3400)
        }
        // Hold on the end of the line, then the box animates out.
        delay(1100)
        boxAnim.animateTo(0f, tween(320))
        if (lines.size > 1) idx = (idx + 1) % lines.size
        cycle += 1
    }
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 10.dp)
            .graphicsLayer {
                alpha = boxAnim.value
                translationY = (1f - boxAnim.value) * 10.dp.toPx()
            }
            .clip(RoundedCornerShape(9.dp)).background(Color(0xFF2A1416))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(MhRed))
        Spacer(Modifier.width(9.dp))
        Box(
            Modifier.weight(1f).clipToBounds()
                .onSizeChanged { boxWPx = it.width },
        ) {
            Text(
                lines[idx], color = Color(0xFFF3D9DB), fontSize = 12.5.sp,
                maxLines = 1, softWrap = false,
                onTextLayout = { textWPx = it.size.width },
                modifier = Modifier
                    // UNBOUNDED width: the text lays out at its TRUE full
                    // width, not capped at the box — the measurement the
                    // scroll above lives on (the 1.2.61 cap froze it still).
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .offset { IntOffset(-scrollAnim.value.roundToInt(), 0) },
            )
        }
    }
}

/**
 * The Home rail: ONE row of compact cards, side by side the way the reference
 * app lays its live banners (owner, 2026-11-18 — the first build stacked them
 * tall and pushed the whole page down). Live matches come first; when fewer
 * than three are running, upcoming matches fill the row, each with its start
 * and its Notify bell. The rail draws nothing until the feed answers, so the
 * page never waits on it and is unchanged when the feed is silent.
 */
@Composable
fun LiveRail(onOpenLiveHub: () -> Unit, onOpenLiveEvent: (LiveEvent) -> Unit) {
    val state = rememberLiveFeed()
    val feed = state.feed ?: return
    val now = rememberLiveNow()
    val live = feed.events.filter { it.statusAt(now) == "live" && it.links.isNotBlank() }
    val upcoming = feed.events.filter { it.statusAt(now) == "upcoming" && it.links.isNotBlank() }
    val cards = (live + upcoming).take(10)
    if (cards.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Live Sports", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold)
            if (live.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                LiveEq()
                Spacer(Modifier.width(6.dp))
                Text("${live.size} live", color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Text(
                "See All",
                color = MhTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { onOpenLiveHub() }.padding(6.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(cards, key = { it.links }) { e ->
                LiveRailCard(e, now, onOpenLiveEvent, onOpenLiveHub)
            }
        }
    }
}

@Composable
private fun LiveRailCard(
    e: LiveEvent,
    now: Long,
    onOpenLiveEvent: (LiveEvent) -> Unit,
    onOpenLiveHub: () -> Unit,
) {
    val status = e.statusAt(now)
    Column(
        Modifier.width(196.dp).height(104.dp).clip(RoundedCornerShape(11.dp))
            .background(Color(0xFF131B2E))
            .clickable { if (status == "live") onOpenLiveEvent(e) else onOpenLiveHub() }
            .padding(horizontal = 11.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                e.category.uppercase(),
                color = MhTextDim, fontSize = 9.5.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (status == "live") {
                LiveEq()
            } else {
                NotifyBell(e, 15.dp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamFlag(e.teamAFlag, 19.dp, e.teamAName)
            Spacer(Modifier.width(6.dp))
            Text(
                e.teamAName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Text(
                "vs", color = MhTextDim, fontSize = 10.sp,
                modifier = Modifier.padding(horizontal = 5.dp),
            )
            Text(
                e.teamBName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            TeamFlag(e.teamBFlag, 19.dp, e.teamBName)
        }
        Spacer(Modifier.height(5.dp))
        // The countdown is its own text now (owner, 2026-11-19): as one ellipsised
        // line it was the first thing the card cut off. The label may shrink; the
        // clock itself never ellipsises, and the taller card gives the line its
        // full line height so nothing is clipped top or bottom either.
        // Centred on the card (owner, 2026-11-25): the line sat at the left
        // edge of the Home cards; the middle is where the eye lands.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                when (status) {
                    "live" -> "Live"
                    "upcoming" -> liveStartsInText(e, now)
                    else -> "Finished"
                },
                color = if (status == "live") MhRed else MhTextSecondary,
                fontSize = 11.sp, lineHeight = 14.sp,
                fontWeight = if (status == "live") FontWeight.Bold else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, false),
            )
            if (status == "live" || status == "upcoming") {
                Text(
                    " · " + if (status == "live") liveClock(now - e.startUtc) else liveTimeText(e.startUtc),
                    color = if (status == "live") MhRed else MhTextSecondary,
                    fontSize = 11.sp, lineHeight = 14.sp,
                    fontWeight = if (status == "live") FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1, softWrap = false,
                )
            }
        }
    }
}
