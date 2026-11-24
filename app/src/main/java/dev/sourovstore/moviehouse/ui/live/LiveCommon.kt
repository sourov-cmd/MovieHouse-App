package dev.sourovstore.moviehouse.ui.live

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.data.LiveServerRef
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.data.liveDateText
import dev.sourovstore.moviehouse.data.liveStartsInText
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.common.LazyListScrollbar
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A second hand for the whole Live section: every countdown and elapsed clock reads this. */
@Composable
fun rememberLiveNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/** The feed's own colour for a channel tag ("#08C7D6"), or the house red when it is not a colour. */
fun liveColor(hex: String?): Color {
    if (hex.isNullOrBlank()) return MhRed
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(MhRed)
}

/**
 * The live feed, loaded once and refreshed on an interval; the last good answer stays
 * on screen while a refresh is in flight or failing (Api keeps one on disk for offline).
 */
class LiveFeedState {
    var feed by mutableStateOf<LiveFeed?>(null)
    var loading by mutableStateOf(true)
    var failed by mutableStateOf(false)
    internal var refresher: () -> Unit = {}
    fun refresh() = refresher()
}

@Composable
fun rememberLiveFeed(refreshMs: Long = 90_000L): LiveFeedState {
    val state = remember { LiveFeedState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        while (true) {
            val f = runCatching { Api.liveEvents() }.getOrNull()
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
            runCatching { Api.liveEvents() }.getOrNull()?.let { state.feed = it; state.failed = false }
        }
    }
    return state
}

/**
 * The animated bars that mean "live" on a card — the website's music-section idea the
 * owner asked for (2026-11-18): three red bars rising and falling, no badge, no words.
 */
@Composable
fun LiveEq(modifier: Modifier = Modifier, color: Color = MhRed) {
    val t = rememberInfiniteTransition(label = "live-eq")
    val phases = listOf(0, 1, 2).map { i ->
        val v by t.animateFloat(
            initialValue = 0.25f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(420 + i * 130), RepeatMode.Reverse),
            label = "live-eq-$i",
        )
        v
    }
    Canvas(modifier.size(width = 14.dp, height = 12.dp)) {
        val bw = size.width / 5f
        val maxH = size.height
        phases.forEachIndexed { i, f ->
            val h = maxH * f
            drawRoundRect(
                color = color,
                topLeft = Offset(i * bw * 1.7f, maxH - h),
                size = androidx.compose.ui.geometry.Size(bw, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 2f, bw / 2f),
            )
        }
    }
}

/** Small red "Live" — a breathing dot and the word, no background slab (owner, 2026-11-18). */
@Composable
fun LiveDotText(fontSize: Float = 12f) {
    val pulse = rememberInfiniteTransition(label = "live-dot")
    val a by pulse.animateFloat(
        initialValue = 1f, targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "live-dot-alpha",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).alpha(a).clip(CircleShape).background(MhRed))
        Spacer(Modifier.width(5.dp))
        Text("Live", color = MhRed, fontSize = fontSize.sp, fontWeight = FontWeight.Bold)
    }
}

/** A broadcast glyph for the hub's bottom nav: a dot and its two waves. Drawn, never an emoji. */
@Composable
fun IconBroadcast(size: androidx.compose.ui.unit.Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        drawCircle(color = tint, radius = w * 0.09f, center = Offset(cx, cy))
        for (r in listOf(0.26f, 0.42f)) {
            drawArc(
                color = tint, startAngle = -55f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(cx - w * r, cy - w * r),
                size = androidx.compose.ui.geometry.Size(w * r * 2, w * r * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.07f, cap = StrokeCap.Round),
            )
            drawArc(
                color = tint, startAngle = 125f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(cx - w * r, cy - w * r),
                size = androidx.compose.ui.geometry.Size(w * r * 2, w * r * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.07f, cap = StrokeCap.Round),
            )
        }
    }
}

/** A plain television glyph for the hub's bottom nav. Drawn, never an emoji. */
@Composable
fun IconTvGlyph(size: androidx.compose.ui.unit.Dp = 24.dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.08f
        drawLine(tint, Offset(w * 0.32f, h * 0.30f), Offset(w * 0.16f, h * 0.06f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.68f, h * 0.30f), Offset(w * 0.84f, h * 0.06f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.08f, h * 0.30f),
            size = androidx.compose.ui.geometry.Size(w * 0.84f, h * 0.56f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.08f, w * 0.08f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
        )
    }
}

/** A team's flag as the feed serves it; when there is none, a disc with the team's initial — never another app's logo. */
@Composable
fun TeamFlag(url: String, size: androidx.compose.ui.unit.Dp = 26.dp, fallback: String = "") {
    var failed by remember(url) { mutableStateOf(false) }
    if (url.isBlank() || failed) {
        Box(
            Modifier.size(size).clip(CircleShape).background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (fallback.isNotBlank()) {
                Text(
                    fallback.take(1).uppercase(),
                    color = MhTextSecondary,
                    fontSize = (size.value * 0.45f).sp,
                    fontWeight = FontWeight.Black,
                )
            }
        }
        return
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onError = { failed = true },
        modifier = Modifier.size(size).clip(CircleShape).background(MhCard),
    )
}

/**
 * The Notify bell for a match that has not started. On asks for the notification
 * permission the first time (Android 13+), then schedules the two reminders.
 */
@Composable
fun NotifyBell(e: LiveEvent, iconSize: androidx.compose.ui.unit.Dp = 20.dp) {
    val ctx = LocalContext.current
    var on by remember(e.links) { mutableStateOf(LiveNotify.isOn(ctx, e)) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        on = LiveNotify.toggle(ctx, e)
    }
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(if (on) MhRed.copy(alpha = 0.16f) else Color.Transparent)
            .clickable {
                if (!on && Build.VERSION.SDK_INT >= 33 &&
                    ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    on = LiveNotify.toggle(ctx, e)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        IconBell(size = iconSize, tint = if (on) MhRed else MhTextSecondary)
    }
}

/**
 * One event as the source app draws it: a card with the competition on top, the two
 * sides with their flags, and the middle given to the state of the match — a ticking
 * elapsed clock while it runs, the start time, date and "Starts in …" before it, and
 * "Event Finished" after. The whole card is the tap; upcoming cards carry the bell.
 */
@Composable
fun LiveEventCard(e: LiveEvent, now: Long, onClick: () -> Unit) {
    val status = e.statusAt(now)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFF131B2E))
            .clickable(enabled = e.links.isNotBlank()) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (e.eventLogo.isNotBlank()) {
                AsyncImage(
                    model = e.eventLogo, contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(7.dp))
            }
            Text(
                (e.category.uppercase() + if (e.eventName.isNotBlank() && e.eventName != e.title) " | " + e.eventName.uppercase() else ""),
                color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (e.isHot || e.priority >= 10) {
                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF08C7D6)).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("HOT", color = Color(0xFF06222B), fontSize = 9.5.sp, fontWeight = FontWeight.Black)
                }
            }
            if (status == "upcoming" && e.links.isNotBlank()) {
                NotifyBell(e, 17.dp)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                TeamFlag(e.teamAFlag, 34.dp, e.teamAName)
                Spacer(Modifier.height(5.dp))
                Text(
                    e.teamAName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                Modifier.weight(1.1f).padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (status) {
                    "live" -> {
                        LiveDotText(12f)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            liveClock(now - e.startUtc),
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                    "upcoming" -> {
                        Text(
                            liveTimeText(e.startUtc),
                            color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            liveDateText(e.startUtc),
                            color = MhRed, fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            liveStartsInText(e, now),
                            color = MhTextSecondary, fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                    else -> {
                        Text(
                            liveTimeText(e.startUtc),
                            color = MhTextSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            liveDateText(e.startUtc),
                            color = MhRed, fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text("Event Finished", color = MhTextDim, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TeamFlag(e.teamBFlag, 34.dp, e.teamBName)
                Spacer(Modifier.height(5.dp))
                Text(
                    e.teamBName, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                )
            }
        }
    }
}

/**
 * The channel picker, shown BEFORE anything plays (owner, 2026-11-18: a tap must
 * never start a channel the viewer did not choose). Names and quality tags are the
 * event's own, from its own links file; the pick is an index into that same list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelPickerDialog(
    title: String,
    servers: List<LiveServerRef>,
    current: Int = -1,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    // MovieHouse's own colours throughout (owner, 2026-11-23): the sheet,
    // the rows and the channel marks wear the app's surface, card and brand
    // red — never the source app's navy or its per-channel colours.
    // A BOTTOM SHEET NOW, CAPPED AND SCROLLING (owner, 2026-11-24, his
    // 1.2.67 test): the centred dialog grew over the whole screen on a
    // many-channel event and nothing told the viewer the list went on.
    // The sheet rises from the bottom, stops at its cap with a row cut
    // mid-way — the visible proof there is more — and the list scrolls.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MhSurface,
    ) {
        // Capped by the height the sheet is actually given (owner,
        // 2026-11-25): lying down in full screen the old fixed shape could
        // push its Close row off the bottom, exactly as the track sheet
        // did. The list takes the room that is left, and carries the
        // scroll line at its right edge so the viewer can see it goes on.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cap = if (maxHeight < 500.dp) maxHeight else 560.dp
            Column(Modifier.padding(horizontal = 20.dp).heightIn(max = cap)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text("Multiple streams available — pick a channel", color = MhTextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            val listState = rememberLazyListState()
            Box(Modifier.weight(1f, fill = false)) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().heightIn(max = 352.dp)) {
                itemsIndexed(servers, key = { i, _ -> i }) { i, s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                            .background(if (i == current) MhRed.copy(alpha = 0.14f) else MhCard)
                            .clickable { onPick(i) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(MhRed))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            s.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        if (s.tag.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(MhRed).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(s.tag, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (i == current) {
                            Spacer(Modifier.width(8.dp))
                            LiveEq()
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }
            }
            LazyListScrollbar(
                listState,
                Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
            )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Close", color = MhTextSecondary) }
            }
            Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** A centred loading spinner with a line under it — shown wherever a wait is real, never a silent freeze. */
@Composable
fun LiveLoading(label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
        if (label.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(label, color = MhTextSecondary, fontSize = 12.5.sp)
        }
    }
}

/**
 * The GLITCH screen (owner, 2026-11-19, after the reference app's own;
 * rebuilt 2026-11-23): the broadcast colour bars, torn and snowing, FILLING
 * whatever area it is given and MOVING — the bars slip sideways in slices,
 * tear bands jump, and static rolls through the frame, re-drawn every 90 ms.
 * The 1.2.62 drawing was a single still frame in a 168dp strip; he measured
 * it against the reference's full, living screen and it failed.
 *
 * One screen serves three failures, with its own words for each: no internet
 * (the defaults), a match whose channels could not be loaded, and channels
 * that could not play (with a Channels button beside Retry). It retries on
 * its own every few seconds unless [autoRetry] is off.
 */
@Composable
fun NoInternetGlitch(
    modifier: Modifier = Modifier,
    title: String = "NO INTERNET",
    sub: String = "plays again when the phone is back online",
    hint: String = "Please check your connection. The app will keep retrying on its own.",
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    autoRetry: Boolean = true,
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
                        size = androidx.compose.ui.geometry.Size(bw + 1f, sh + 1f),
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
                size = androidx.compose.ui.geometry.Size(w, h * (0.02f + rnd2() * 0.04f)),
            )
            drawRect(
                Color.White.copy(alpha = 0.20f), topLeft = Offset(0f, rnd2() * h * 0.9f),
                size = androidx.compose.ui.geometry.Size(w, h * (0.015f + rnd2() * 0.03f)),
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
                    size = androidx.compose.ui.geometry.Size(s, s),
                )
            }
        }
        Column(
            Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(3.dp))
                Text(
                    sub,
                    color = Color.White.copy(alpha = 0.75f), fontSize = 11.5.sp, textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                hint,
                color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(MhRed).clickable { onRetry() }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                ) { Text("Retry", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                if (secondaryLabel != null && onSecondary != null) {
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(MhCard).clickable { onSecondary() }
                            .padding(horizontal = 22.dp, vertical = 10.dp),
                    ) { Text(secondaryLabel, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
