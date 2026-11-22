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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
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
                            color = Color(0xFF35C4DC), fontSize = 11.5.sp,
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
                            color = Color(0xFF35C4DC), fontSize = 11.5.sp,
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
@Composable
fun ChannelPickerDialog(
    title: String,
    servers: List<LiveServerRef>,
    current: Int = -1,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141C30),
        title = {
            Column {
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("Multiple streams available — pick a channel", color = MhTextSecondary, fontSize = 12.sp)
            }
        },
        text = {
            Column {
                servers.forEachIndexed { i, s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
                            .background(if (i == current) MhRed.copy(alpha = 0.14f) else Color(0xFF0D1424))
                            .clickable { onPick(i) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(liveColor(s.color)))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            s.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        if (s.tag.isNotBlank()) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(4.dp)).background(liveColor(s.color).copy(alpha = 0.18f)).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(s.tag, color = liveColor(s.color), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = MhTextSecondary) }
        },
    )
}

/** A centred loading spinner with a line under it — shown wherever a wait is real, never a silent freeze. */
@Composable
fun LiveLoading(label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MhRed, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
        if (label.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(label, color = MhTextSecondary, fontSize = 12.5.sp)
        }
    }
}

/**
 * The NO-INTERNET glitch screen (owner, 2026-11-19, after the reference app's own):
 * a glitched TV — drawn, never an emoji — with the plain words and an automatic
 * retry every few seconds, so a dropped connection heals itself on screen the
 * moment it comes back instead of stranding the user on a dead page. The manual
 * Retry button stays for anyone who does not want to wait for the next pass.
 */
@Composable
fun NoInternetGlitch(modifier: Modifier = Modifier, onRetry: () -> Unit) {
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000)
            onRetry()
        }
    }
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The reference app's own no-signal screen (owner, 2026-11-22, after his
        // Bongo screenshot): the broadcast colour bars, torn by noise bands,
        // with the plain words in a dark pill in the middle — NO INTERNET, and
        // it plays again when the phone is back online.
        Box(
            Modifier.fillMaxWidth().height(168.dp).clip(RoundedCornerShape(10.dp)),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bars = listOf(
                    Color(0xFFC0C0C0), Color(0xFFC0C000), Color(0xFF00C0C0), Color(0xFF00C000),
                    Color(0xFFC000C0), Color(0xFFC00000), Color(0xFF0000C0),
                )
                val bw = w / bars.size
                bars.forEachIndexed { i, col ->
                    drawRect(col, topLeft = Offset(bw * i, 0f), size = androidx.compose.ui.geometry.Size(bw + 1f, h))
                }
                // The glitch: three horizontal tears where the bars slip sideways
                // and a band of static snow across the lower third.
                drawRect(Color.Black.copy(alpha = 0.22f), topLeft = Offset(0f, h * 0.30f), size = androidx.compose.ui.geometry.Size(w, h * 0.045f))
                drawRect(Color.White.copy(alpha = 0.20f), topLeft = Offset(0f, h * 0.55f), size = androidx.compose.ui.geometry.Size(w, h * 0.03f))
                drawRect(Color.Black.copy(alpha = 0.30f), topLeft = Offset(0f, h * 0.78f), size = androidx.compose.ui.geometry.Size(w, h * 0.22f))
                var seed = 7919
                fun rnd(): Float {
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    return (seed % 1000) / 1000f
                }
                repeat(260) {
                    val x = rnd() * w
                    val y = h * 0.72f + rnd() * h * 0.28f
                    drawRect(
                        if (rnd() > 0.5f) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.5f),
                        topLeft = Offset(x, y),
                        size = androidx.compose.ui.geometry.Size(2.2f, 2.2f),
                    )
                }
            }
            Column(
                Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.82f))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("NO INTERNET", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(3.dp))
                Text(
                    "plays again when the phone is back online",
                    color = Color.White.copy(alpha = 0.75f), fontSize = 11.5.sp, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Please check your connection. The app will keep retrying on its own.",
            color = MhTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.clip(RoundedCornerShape(8.dp)).background(MhRed).clickable { onRetry() }
                .padding(horizontal = 22.dp, vertical = 10.dp),
        ) { Text("Retry", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
    }
}
