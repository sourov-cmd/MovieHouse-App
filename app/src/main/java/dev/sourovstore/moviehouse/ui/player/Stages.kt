package dev.sourovstore.moviehouse.ui.player

import android.media.AudioManager
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MbBarFill
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * The three surfaces of the one playback in [PlaybackHost].
 * =============================================================================
 * None of them owns a player, so moving between them costs nothing and loses nothing —
 * which is the whole of the owner's *"যেখান থেকেই যেখানেই যেভাবেই যাক না কেনো … যেখান পর্যন্ত
 * ভিডিওটি চলা ছিলো সেখান থেকেই চলবে"* (2026-09-18).
 */

/** The picture itself: one SurfaceView, handed to the running player. */
@Composable
fun PlayerSurface(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = remember { SurfaceView(context) }
    DisposableEffect(view) {
        PlaybackHost.player(context)
        PlaybackHost.attach(view)
        onDispose { PlaybackHost.detach(view) }
    }
    AndroidView(factory = { view }, modifier = modifier)
}

/**
 * The player inside the watch page.
 *
 * The reference app's small player is one thin line along the bottom of the picture and
 * nothing else over it: play or pause, a hairline bar with a dot, `09:08/49:54`, then the
 * floating window and full screen. There is no close button, because closing the picture
 * and looking at a poster instead is not a thing their app does — the owner asked for that
 * one to go: *"ছোটো পর্দায় (X) করে ভিডিও বন্ধ হয়ে পোস্টার দেখানোর সিস্টেমটাও আমাদের লাগবে না"*.
 *
 * Volume, brightness, double-tap skip and sideways scrubbing work here exactly as they do
 * on the full screen (*“Moviebox এর ছোটো স্ক্রিনেরও সবকিছুই করে যায় … কিন্তু আমাদের ক্ষেত্রে
 * সেগুলো করা যায় না”*).
 */
@Composable
fun InlineStage(
    onExpand: (positionMs: Long) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val audio = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    var controls by remember { mutableStateOf(true) }
    var gauge by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var gaugeSeq by remember { mutableIntStateOf(0) }
    var skipSeq by remember { mutableIntStateOf(0) }
    var skipSide by remember { mutableIntStateOf(0) }
    var skipTotal by remember { mutableIntStateOf(0) }
    var scrubTo by remember { mutableStateOf<Long?>(null) }
    var scrubFrom by remember { mutableLongStateOf(-1L) }

    val playing = PlaybackHost.playing
    val position = PlaybackHost.position
    val duration = PlaybackHost.duration

    LaunchedEffect(controls, playing) { if (controls && playing) { delay(3400); controls = false } }
    LaunchedEffect(gaugeSeq) { if (gauge != null) { delay(900); gauge = null } }

    Box(modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
        PlayerSurface(Modifier.fillMaxSize())

        val steps = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
        val volume = remember {
            FineVolume(steps, audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / steps)
        }
        Box(
            Modifier.matchParentSize().playerGestures(
                enabled = Settings.gesturesEnabled,
                onVerticalDrag = { side, upPx, heightPx ->
                    if (side == DragSide.RIGHT) {
                        val level = volume.drag(upPx, heightPx)
                        val (systemStep, gain) = volume.split()
                        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, systemStep, 0) }
                        PlaybackHost.setVolume(gain)
                        gauge = "Volume" to level
                        gaugeSeq += 1
                    } else {
                        val w = activity?.window
                        if (w != null) {
                            val a = w.attributes
                            val cur = if (a.screenBrightness < 0f) screenBrightnessNow(context) else a.screenBrightness
                            val v = brightnessAfter(cur, upPx, heightPx)
                            a.screenBrightness = v
                            w.attributes = a
                            gauge = "Brightness" to v
                            gaugeSeq += 1
                        }
                    }
                },
                onZoom = { },
                onDoubleTap = { forward ->
                    val secs = Settings.doubleTapSeconds
                    val side = if (forward) 1 else -1
                    skipTotal = if (skipSide == side) skipTotal + secs else secs
                    skipSide = side
                    skipSeq += 1
                    PlaybackHost.nudge(if (forward) secs * 1000L else -secs * 1000L)
                },
                onSingleTap = { controls = !controls },
                onHold = { },
                onGestureEnd = {
                    scrubTo?.let { PlaybackHost.seekTo(it) }
                    scrubTo = null
                    scrubFrom = -1L
                },
                onHorizontalDrag = { dx, widthPx ->
                    if (duration > 0 && widthPx > 0) {
                        if (scrubFrom < 0) scrubFrom = position
                        // A full width of the small picture is 90 seconds, the same feel as
                        // the full screen at its own size.
                        val delta = (dx / widthPx) * 90_000f
                        scrubTo = (scrubFrom + delta.toLong()).coerceIn(0, duration)
                    }
                },
            )
        )

        if (!PlaybackHost.ready && !PlaybackHost.failed) {
            Column(
                Modifier.matchParentSize().padding(8.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator(
                    color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp),
                )
                if (PlaybackHost.status.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        PlaybackHost.status, color = Color.White, fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (PlaybackHost.failed) {
            Box(Modifier.matchParentSize().padding(horizontal = 24.dp), Alignment.Center) {
                Text(
                    PlaybackHost.status.ifBlank {
                        "We tried every server and none of them would play this. " +
                            "Please tell us at support@sourovstore.dev"
                    },
                    color = Color.White, fontSize = 11.sp, textAlign = TextAlign.Center,
                )
            }
        }

        scrubTo?.let { t -> ScrubPreview(t, t - (if (scrubFrom >= 0) scrubFrom else t), duration) }
        gauge?.let { (label, value) -> GaugeReadout(label, value) }
        if (skipSeq > 0) SkipBurst(skipSide, skipTotal, skipSeq)

        if (controls && !Pip.active) {
            Box(Modifier.matchParentSize()) {
                if (onBack != null) {
                    Box(
                        Modifier.align(Alignment.TopStart)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                                )
                            )
                            .fillMaxWidth().padding(6.dp)
                    ) {
                        Box(
                            Modifier.size(30.dp).clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable { onBack() },
                            contentAlignment = Alignment.Center,
                        ) { IconBack(18.dp) }
                    }
                }
                InlineControlBar(
                    playing = playing,
                    position = position,
                    duration = duration,
                    onPlayPause = { PlaybackHost.playPause() },
                    onSeek = { PlaybackHost.seekTo(it) },
                    onPip = if (Settings.pip && Pip.supported(context)) {
                        { Pip.enter(context, PlaybackHost.aspect) }
                    } else null,
                    onExpand = { onExpand(PlaybackHost.position) },
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

/** The reference app's one line of controls: pause · bar with a dot · time · PiP · full. */
@Composable
private fun InlineControlBar(
    playing: Boolean,
    position: Long,
    duration: Long,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onPip: (() -> Unit)?,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
            )
            .padding(start = 8.dp, end = 8.dp, top = 22.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.clickable { onPlayPause() }.padding(5.dp)) {
            if (playing) IconPause(17.dp) else IconPlay(17.dp, Color.White)
        }
        Spacer(Modifier.width(6.dp))
        ScrubBar(position, duration, onSeek, Modifier.weight(1f))
        Spacer(Modifier.width(9.dp))
        Text(
            clock(position) + "/" + clock(duration.coerceAtLeast(0)),
            color = Color.White, fontSize = 10.sp, maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        if (onPip != null) {
            Box(Modifier.clickable { onPip() }.padding(5.dp)) { IconPipOut(16.dp) }
        }
        Box(Modifier.clickable { onExpand() }.padding(5.dp)) { IconExpand(16.dp) }
    }
}

/**
 * The floating window **inside the app**, after Back from the watch page.
 * =============================================================================
 * THE OWNER, 2026-09-18: *"তাদের কিন্তু ছোটো পর্দার স্ক্রিনের ওইখান থেকে Back করলেই কিন্তু PIP
 * Screen আসে … App এর ভিতরেই PIP Screen টা আসে"*.
 *
 * It is draggable, it keeps playing, tapping it opens the watch page again at the exact
 * second, and the close cross is the only thing that stops the film.
 */
@Composable
fun MiniWindow(onOpen: () -> Unit) {
    val density = LocalDensity.current
    var offset by remember { mutableStateOf<IntOffset?>(null) }
    var controls by remember { mutableStateOf(true) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = 196.dp
        val h = w * 9f / 16f
        val maxX = with(density) { (maxWidth - w - 12.dp).toPx() }.coerceAtLeast(0f)
        val maxY = with(density) { (maxHeight - h - 90.dp).toPx() }.coerceAtLeast(0f)
        val start = remember(maxX, maxY) { IntOffset(maxX.roundToInt(), maxY.roundToInt()) }
        val at = offset ?: start
        LaunchedEffect(controls) { if (controls) { delay(2600); controls = false } }
        Box(
            Modifier.offset { at }
                .size(w, h)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .pointerInput(maxX, maxY) {
                    detectDragGestures { _, drag ->
                        val next = IntOffset(
                            (at.x + drag.x).coerceIn(0f, maxX).roundToInt(),
                            (at.y + drag.y).coerceIn(0f, maxY).roundToInt(),
                        )
                        offset = next
                    }
                }
                .clickable { controls = true }
        ) {
            PlayerSurface(Modifier.fillMaxSize())
            if (!PlaybackHost.ready && !PlaybackHost.failed) {
                Box(Modifier.matchParentSize(), Alignment.Center) {
                    CircularProgressIndicator(
                        color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (controls) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.28f))) {
                    Box(
                        Modifier.align(Alignment.Center).size(34.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { PlaybackHost.playPause() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (PlaybackHost.playing) IconPause(15.dp) else IconPlay(15.dp, Color.White)
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(3.dp).size(24.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                            .clickable { PlaybackHost.close() },
                        contentAlignment = Alignment.Center,
                    ) { IconClose(12.dp, Color.White) }
                    Box(
                        Modifier.align(Alignment.TopStart).padding(3.dp).size(24.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                            .clickable { PlaybackHost.mini = false; onOpen() },
                        contentAlignment = Alignment.Center,
                    ) { IconExpand(12.dp) }
                }
            }
            // A hairline of progress, so the window says how far along the film is.
            val f = (
                if (PlaybackHost.duration > 0)
                    PlaybackHost.position.toFloat() / PlaybackHost.duration
                else 0f
                ).coerceIn(0f, 1f)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp)) {
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.22f)))
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color.White))
            }
        }
    }
}

/**
 * The system's floating window: **the picture, and nothing else**.
 * =============================================================================
 * THE OWNER, 2026-09-18: *"আমাদের PIP Screen টা কেমন যেনো হয়েছে পার্ফেক্ট হয় নাই একদমই"* —
 * and his screenshot shows why: the whole page was being shrunk into the window, so what
 * the window held was a black page with the Download pill across the middle of it. The
 * platform draws no chrome of its own in there, so anything of ours in the window is
 * something covering a two-inch picture. This is the picture, edge to edge, alone.
 */
@Composable
fun PipStage() {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        PlayerSurface(Modifier.fillMaxSize())
    }
}

internal fun screenBrightnessNow(context: android.content.Context): Float = runCatching {
    android.provider.Settings.System.getInt(
        context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS,
    ) / 255f
}.getOrDefault(0.5f).coerceIn(0f, 1f)

private fun clock(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    return if (h > 0) String.format("%d:%02d:%02d", h, (t % 3600) / 60, t % 60)
    else String.format("%d:%02d", t / 60, t % 60)
}

/**
 * THEIR PROGRESS BAR, AND THE ONLY ONE IN THE APP
 * -----------------------------------------------------------------------------
 * A hairline, the played part in their cyan, one round dot on it — no Material slider with
 * its thick track and its big thumb. Drawn once here and used by the small picture and by
 * the full screen alike, so the same film cannot have two different bars (the owner's
 * point of 2026-09-18 about the two screens not matching).
 */
@Composable
internal fun ScrubBar(
    position: Long,
    duration: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    thickness: Dp = 2.5.dp,
    dot: Dp = 9.dp,
) {
    Box(
        modifier.height(20.dp)
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val f = (change.position.x / size.width).coerceIn(0f, 1f)
                    onSeek((f * duration).toLong())
                }
            }
            .pointerInput(duration) {
                if (duration <= 0) return@pointerInput
                detectTapGestures { o ->
                    val f = (o.x / size.width).coerceIn(0f, 1f)
                    onSeek((f * duration).toLong())
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val f = (if (duration > 0) position.toFloat() / duration else 0f).coerceIn(0f, 1f)
        Box(
            Modifier.fillMaxWidth().height(thickness).clip(RoundedCornerShape(thickness))
                .background(Color.White.copy(alpha = 0.30f))
        )
        Box(
            Modifier.fillMaxWidth(f).height(thickness).clip(RoundedCornerShape(thickness))
                .background(MbBarFill)
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val x = (maxWidth - dot) * f
            Box(Modifier.padding(start = x).size(dot).clip(CircleShape).background(Color.White))
        }
    }
}
