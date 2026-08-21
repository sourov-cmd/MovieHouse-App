package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.abs

private enum class Fit { FIT, FILL, STRETCH }
private enum class Sheet { NONE, SERVERS, QUALITY, SUBTITLES, EPISODES }

/**
 * The player.
 *
 * Startup is the thing that matters most, so the gateway answers the Play tap from the
 * two sub-second resolvers and warms the rest at the edge; a second viewer of the same
 * title is served from cache in about a tenth of a second. The app also asks for the
 * sources while the detail page is still open, so by the time Play is pressed the answer
 * is usually already in hand.
 *
 * Controls follow the YouTube grammar the owner asked for: double tap either side to
 * skip, hold to run at speed, drag the left half for brightness and the right half for
 * volume, pinch to zoom. Gesture read-outs appear only while the gesture is happening.
 * Everything else lives behind a tap and fades on its own.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    type: String,
    id: Int,
    season: Int?,
    episode: Int?,
    titleHint: String,
    posterHint: String?,
    preloaded: PlayResponse?,
    episodes: List<Episode>,
    onEpisode: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val config = LocalConfiguration.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var sources by remember { mutableStateOf(preloaded?.sources ?: emptyList()) }
    // What is actually loaded, held separately from the list so that the list growing in
    // the background can never yank the stream out from under the viewer. This was the
    // cause of servers being marked dead that in fact played when picked by hand.
    var chosen by remember { mutableStateOf<PlaySource?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var cycled by remember { mutableStateOf(false) }
    var mirrorIndex by remember { mutableIntStateOf(-1) }
    val index by remember { derivedStateOf { sources.indexOfFirst { it.url == chosen?.url } } }
    var status by remember { mutableStateOf(if (sources.isEmpty()) "Finding a server" else "") }
    var failed by remember { mutableStateOf(false) }

    var subs by remember { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var subIndex by remember { mutableIntStateOf(-1) }
    var cueText by remember { mutableStateOf("") }

    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var fit by remember { mutableStateOf(Fit.FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var speedHeld by remember { mutableStateOf(false) }
    var maxHeight by remember { mutableIntStateOf(0) }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }

    var flash by remember { mutableStateOf<String?>(null) }
    var flashSide by remember { mutableIntStateOf(0) }
    var gauge by remember { mutableStateOf<Pair<String, Float>?>(null) }
    // Bumped on every read-out update and once more when the finger leaves, so the
    // hide timer is always restarted by the latest event and can never be left behind
    // by a value that happens to repeat. The read-out used to stay on screen because
    // an identical value is not a state change and so never restarted the timer.
    var gaugeSeq by remember { mutableIntStateOf(0) }
    var flashSeq by remember { mutableIntStateOf(0) }
    // Which container this attempt is treating the stream as. 0 is what the gateway
    // measured; the rest are the fallbacks.
    var containerAttempt by remember { mutableIntStateOf(0) }

    var coachStep by remember { mutableIntStateOf(if (Settings.coachDone) -1 else 0) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    // Deep buffers: the complaint was mid-playback stalling, and these
                    // upstream CDNs are bursty rather than steady.
                    .setBufferDurationsMs(30_000, 120_000, 1_500, 4_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build()
            .apply { playWhenReady = true }
    }

    // Full immersive: the phone's status and navigation bars get out of the way.
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.apply { screenBrightness = -1f }
            Settings.saveProgress(type, id, season, episode, player.currentPosition, player.duration)
            player.release()
        }
    }

    fun firstPlayable(list: List<PlaySource>) = list.firstOrNull { it.ok != false }

    fun switchTo(src: PlaySource?) {
        chosen = src; mirrorIndex = -1; attempt = 0; containerAttempt = 0
    }

    LaunchedEffect(type, id, season, episode) {
        Settings.recordHistory(type, id, titleHint, posterHint, season, episode)
        if (sources.isEmpty()) {
            runCatching { Api.play(type, id, season, episode) }
                .onSuccess {
                    sources = it.sources
                    if (it.sources.isEmpty()) { failed = true; status = "No server has this yet" }
                }
                .onFailure { failed = true; status = "Could not reach MovieHouse" }
        }
        if (chosen == null) chosen = firstPlayable(sources)
        // Fill out the rest of the measured list quietly. Never touches what is playing.
        runCatching { Api.play(type, id, season, episode, full = true) }
            .onSuccess { if (it.sources.size > sources.size) sources = it.sources }
        if (chosen == null) chosen = firstPlayable(sources)
        runCatching { Api.subtitles(type, id, season, episode) }.onSuccess { subs = it.subtitles }
    }

    LaunchedEffect(chosen?.url, mirrorIndex, subIndex, attempt, containerAttempt) {
        val src = chosen ?: return@LaunchedEffect
        val url = if (mirrorIndex >= 0) src.mirrors.getOrNull(mirrorIndex) ?: return@LaunchedEffect else src.url
        status = ""
        val http = httpFactory(src.headers)

        // State the container outright. Left to guess from a URL with no file extension,
        // Media3 runs the progressive extractor over an HLS playlist and fails, which is
        // why every HLS server was dead in the app while DASH played.
        val ladder = containerLadder(src.type, src.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val builder = MediaItem.Builder().setUri(url)
        if (mime != null) builder.setMimeType(mime)
        subs.getOrNull(subIndex)?.let { t ->
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(t.url))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(t.language.take(8))
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        val keep = player.currentPosition
        player.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(builder.build()))
        player.prepare()
        val resume = if (keep > 3000) keep else Settings.loadProgress(type, id, season, episode)
        if (resume > 3000) player.seekTo(resume)
        player.play()
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) duration = player.duration.coerceAtLeast(0L)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoAspect = size.width * size.pixelWidthHeightRatio / size.height
                }
            }
            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() }.trim()
            }
            override fun onPlayerError(error: PlaybackException) {
                val src = chosen
                val playable = sources.filter { it.ok != false }
                val at = playable.indexOfFirst { it.url == src?.url }
                val ladder = containerLadder(src?.type, src?.mime)
                when {
                    // Read the wrong way rather than dead: try the same bytes as the next
                    // container before writing the server off. Costs one prepare.
                    src != null && isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size -> {
                        containerAttempt += 1
                    }
                    // One retry on the same server: these CDNs drop the odd connection.
                    src != null && attempt == 0 -> attempt = 1
                    src != null && mirrorIndex + 1 < src.mirrors.size -> {
                        mirrorIndex += 1; attempt = 0; containerAttempt = 0
                    }
                    at >= 0 && at + 1 < playable.size -> switchTo(playable[at + 1])
                    !cycled && playable.isNotEmpty() -> {
                        // Only after the end of the list is reached does it start over,
                        // and only once, so a manual pick is never dragged back to the top.
                        cycled = true; switchTo(playable.first())
                    }
                    else -> { failed = true; status = "Every server failed" }
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            position = player.currentPosition
            if (player.duration > 0) duration = player.duration
            Settings.saveProgress(type, id, season, episode, position, duration)
            delay(1000)
        }
    }
    LaunchedEffect(controls, playing, sheet) {
        if (controls && playing && sheet == Sheet.NONE) { delay(3600); controls = false }
    }
    // Keyed on the counter, not the value: two identical values in a row are not a state
    // change, so keying on the value left the timer running from the first one and, when
    // a gesture ended on a repeated value, left the read-out on screen for good.
    LaunchedEffect(flashSeq) { if (flash != null) { delay(650); flash = null } }
    LaunchedEffect(gaugeSeq) { if (gauge != null) { delay(750); gauge = null } }

    BackHandler {
        when {
            sheet != Sheet.NONE -> sheet = Sheet.NONE
            locked -> locked = false
            else -> onBack()
        }
    }

    fun seekBy(ms: Long) {
        player.seekTo((player.currentPosition + ms).coerceIn(0, if (duration > 0) duration else Long.MAX_VALUE))
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The surface is shaped to the film, not the phone, so nothing is ever sliced off
        // the sides and the picture is never stretched out of shape. Fit letterboxes,
        // Zoom fills the screen by scaling evenly, Crop fills by cropping deliberately.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val base = when (fit) {
                Fit.FIT -> Modifier.fillMaxWidth().aspectRatio(videoAspect)
                Fit.FILL -> Modifier.fillMaxSize()
                Fit.STRETCH -> Modifier.fillMaxSize()
            }
            Box(
                base.graphicsLayer {
                    val extra = if (fit == Fit.FILL) 1.12f else 1f
                    scaleX = zoom * extra
                    scaleY = zoom * extra
                }
            ) {
                AndroidView(
                    factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
                    update = {
                        player.videoScalingMode =
                            if (fit == Fit.STRETCH) C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                            else C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // One gesture engine, one finger stream, in PlayerGestures.kt where it can be
        // driven by a test. This block only decides what each gesture means.
        if (!locked) {
            val volume = remember { VolumeAccumulator(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)) }
            Box(
                Modifier.fillMaxSize().playerGestures(
                    enabled = Settings.gesturesEnabled,
                    onVerticalDrag = { side, upPx, heightPx ->
                        if (side == DragSide.RIGHT) {
                            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                            val move = volume.consume(upPx, heightPx)
                            if (move != 0) {
                                val v = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + move).coerceIn(0, max)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0)
                                muted = v == 0
                            }
                            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                            gauge = "Volume" to now.toFloat() / max.coerceAtLeast(1)
                            gaugeSeq += 1
                        } else {
                            val w = activity?.window
                            if (w != null) {
                                val a = w.attributes
                                val cur = if (a.screenBrightness < 0f) systemBrightness(context) else a.screenBrightness
                                val v = brightnessAfter(cur, upPx, heightPx)
                                a.screenBrightness = v
                                w.attributes = a
                                gauge = "Brightness" to v
                                gaugeSeq += 1
                            }
                        }
                    },
                    onZoom = { factor ->
                        zoom = zoomAfter(zoom, factor)
                        if (zoom > 1.01f) fit = Fit.FIT
                        gauge = "Zoom" to (zoom - 1f) / 2f
                        gaugeSeq += 1
                    },
                    onDoubleTap = { forward ->
                        val secs = Settings.doubleTapSeconds
                        if (forward) {
                            player.seekTo(player.currentPosition + secs * 1000L)
                            flashSide = 1; flash = "+" + secs + "s"
                        } else {
                            player.seekTo((player.currentPosition - secs * 1000L).coerceAtLeast(0))
                            flashSide = -1; flash = "-" + secs + "s"
                        }
                        flashSeq += 1
                    },
                    onSingleTap = { if (coachStep < 0) controls = !controls },
                    onHold = { on ->
                        speedHeld = on
                        player.setPlaybackSpeed(
                            if (on) Settings.holdSpeed.removeSuffix("x").toFloatOrNull() ?: 2f else 1f
                        )
                    },
                    onGestureEnd = {
                        volume.reset()
                        // Let go and the read-out starts its own countdown from now, so it
                        // can never be left on screen by a value that happened to repeat.
                        if (gauge != null) gaugeSeq += 1
                    },
                )
            )
        }

        // subtitles
        if (cueText.isNotEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = if (controls) 96.dp else 34.dp), Alignment.BottomCenter) {
                Text(
                    cueText,
                    color = Color.White,
                    fontSize = if (Settings.subtitleSize == "Large") 20.sp else if (Settings.subtitleSize == "Small") 14.sp else 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        if (speedHeld) {
            Box(Modifier.fillMaxSize().padding(top = 28.dp), Alignment.TopCenter) {
                Text(
                    "${Settings.holdSpeed} speed",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        flash?.let { f ->
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = if (flashSide < 0) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    f,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 52.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }
        }

        // Shown only while the gesture is happening, and it says how far it went, which
        // is the part that was missing: a bar with no number tells the viewer nothing.
        gauge?.let { (label, v) ->
            Box(Modifier.fillMaxSize(), Alignment.Center) { GaugeReadout(label, v) }
        }

        if ((buffering && !failed) || status.isNotEmpty() || failed) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!failed) CircularProgressIndicator(color = MhRed, strokeWidth = 3.dp)
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(status, color = Color.White, fontSize = 13.sp)
                }
                if (failed) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Try again",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                            .clickable {
                                failed = false; cycled = false; attempt = 0; mirrorIndex = -1
                                chosen = sources.firstOrNull { it.ok != false } ?: sources.firstOrNull()
                                status = "Finding a server"
                            }
                            .padding(horizontal = 22.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (locked) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 18.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .clickable { locked = false },
                    contentAlignment = Alignment.Center
                ) { IconLock(20.dp, Color.White) }
            }
        }

        AnimatedVisibility(visible = controls && !locked && coachStep < 0, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f))) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clickable { onBack() }.padding(6.dp)) { IconBack(24.dp) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(titleHint, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (season != null) Text("S$season E$episode", color = MhTextSecondary, fontSize = 11.sp)
                    }
                    IconButtonBox({ muted = !muted; player.volume = if (muted) 0f else 1f }) {
                        IconMute(19.dp, Color.White, muted)
                    }
                    IconButtonBox({
                        fit = when (fit) { Fit.FIT -> Fit.FILL; Fit.FILL -> Fit.STRETCH; Fit.STRETCH -> Fit.FIT }
                        zoom = 1f
                    }) { IconFit(19.dp) }
                    IconButtonBox({ locked = true; controls = false }) { IconLock(18.dp, Color.White) }
                }

                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(42.dp)
                ) {
                    Box(Modifier.clickable { seekBy(-Settings.doubleTapSeconds * 1000L) }.padding(8.dp)) {
                        IconSkip(32.dp, back = true)
                    }
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                            .clickable { if (playing) player.pause() else player.play() },
                        contentAlignment = Alignment.Center
                    ) { if (playing) IconPause(28.dp) else IconPlay(28.dp, Color.White) }
                    Box(Modifier.clickable { seekBy(Settings.doubleTapSeconds * 1000L) }.padding(8.dp)) {
                        IconSkip(32.dp, back = false)
                    }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Slider(
                        value = if (duration > 0) position.toFloat() / duration else 0f,
                        onValueChange = { f -> if (duration > 0) player.seekTo((f * duration).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = MhRed, activeTrackColor = MhRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                        ),
                        interactionSource = remember { MutableInteractionSource() }
                    )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(fmt(position), color = Color.White, fontSize = 11.sp)
                        Spacer(Modifier.width(10.dp))
                        Text("-" + fmt((duration - position).coerceAtLeast(0)), color = MhTextSecondary, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        if (type == "tv" && episodes.isNotEmpty()) {
                            IconButtonBox({ sheet = Sheet.EPISODES }) { IconEpisodes(19.dp) }
                        }
                        IconButtonBox({ sheet = Sheet.SUBTITLES }) { IconSubtitle(19.dp, Color.White, subIndex >= 0) }
                        IconButtonBox({ sheet = Sheet.QUALITY }) { IconQuality(19.dp) }
                        Pill(chosen?.provider ?: "Servers") { sheet = Sheet.SERVERS }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        if (sheet != Sheet.NONE) {
            SheetPanel(onClose = { sheet = Sheet.NONE }) {
                when (sheet) {
                    Sheet.SERVERS -> {
                        SheetTitle("Servers")
                        LazyColumn(Modifier.heightIn(max = 300.dp)) {
                            items(sources) { s ->
                                val mark = when (s.ok) { true -> "checked"; false -> "unreachable"; else -> "not checked" }
                                SheetRow(
                                    "${s.provider} · ${s.quality} · ${s.type.uppercase()}" +
                                        (s.ttfbMs?.let { " · ${it}ms" } ?: "") + " · $mark",
                                    s.url == chosen?.url
                                ) {
                                    // A hand-picked server starts its own run: no wrapping
                                    // back to the top behind the viewer's back.
                                    chosen = s; mirrorIndex = -1; attempt = 0; cycled = true
                                    failed = false; sheet = Sheet.NONE
                                }
                            }
                        }
                    }
                    Sheet.QUALITY -> {
                        SheetTitle("Quality")
                        // Never offer more than the running server carries: a 720p source
                        // cannot become 1080p by asking.
                        val cap = sourceCeiling(chosen?.quality)
                        val options = listOf(0 to "Auto", 1080 to "1080p", 720 to "720p", 480 to "480p", 360 to "360p")
                            .filter { it.first == 0 || it.first <= cap }
                        options.forEach { (h, label) ->
                            SheetRow(label, maxHeight == h) {
                                maxHeight = h
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                                    .setMaxVideoSize(if (h == 0) Int.MAX_VALUE else 10000, if (h == 0) Int.MAX_VALUE else h)
                                    .build()
                                sheet = Sheet.NONE
                            }
                        }
                        Text(
                            "This server carries up to ${chosen?.quality ?: "?"}. Pick another server for more.",
                            color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Sheet.SUBTITLES -> {
                        SheetTitle("Subtitles")
                        SheetRow("Off", subIndex < 0) { subIndex = -1; sheet = Sheet.NONE }
                        subs.forEachIndexed { i, t ->
                            SheetRow("${t.language} · ${t.label.take(38)}", i == subIndex) { subIndex = i; sheet = Sheet.NONE }
                        }
                        if (subs.isEmpty()) {
                            Text("No subtitles found for this title", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                        }
                    }
                    Sheet.EPISODES -> {
                        SheetTitle("Episodes")
                        LazyColumn(Modifier.heightIn(max = 260.dp)) {
                            items(episodes) { e ->
                                SheetRow("${e.number}. ${e.name}", e.number == episode) {
                                    sheet = Sheet.NONE; onEpisode(e.number)
                                }
                            }
                        }
                    }
                    Sheet.NONE -> Unit
                }
            }
        }

        if (coachStep >= 0) {
            CoachOverlay(step = coachStep) {
                if (coachStep >= 4) { Settings.markCoachDone(); coachStep = -1 } else coachStep += 1
            }
        }
    }
}

private fun systemBrightness(context: Context): Float {
    return try {
        val v = android.provider.Settings.System.getInt(
            context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS
        )
        (v / 255f).coerceIn(0.01f, 1f)
    } catch (_: Throwable) { 0.5f }
}

/** Highest picture height this server actually offers. */
private fun sourceCeiling(quality: String?): Int {
    val q = (quality ?: "").uppercase()
    return when {
        q.contains("2160") || q.contains("4K") || q == "ORG" -> 2160
        q.contains("1440") -> 1440
        q.contains("1080") || q.contains("FHD") -> 1080
        q.contains("720") -> 720
        q.contains("480") -> 480
        q.contains("360") -> 360
        else -> 2160
    }
}

@Composable
private fun IconButtonBox(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.padding(start = 6.dp).size(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun Pill(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 6.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.15f))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun SheetPanel(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable { onClose() }) {
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(320.dp)
                .background(Color(0xF2101010)).padding(18.dp),
            content = content
        )
    }
}

@Composable
private fun SheetTitle(t: String) {
    Text(t, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 10.dp))
}

@Composable
private fun SheetRow(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (on) MhRed else Color.White,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 9.dp)
    )
}

/**
 * Shown once per install, the first time anybody presses play. The film keeps running
 * underneath; a tap anywhere moves to the next tip and the last one dismisses it.
 */
@Composable
private fun CoachOverlay(step: Int, onNext: () -> Unit) {
    val tips = listOf(
        Triple("Double tap to skip", "Tap twice on the left or right edge to jump back or forward. You can change how far in Settings.", Alignment.Center),
        Triple("Hold for speed", "Press and hold anywhere to run at speed. Let go and it returns to normal.", Alignment.Center),
        Triple("Slide for brightness", "Drag up and down on the left half of the screen.", Alignment.CenterStart),
        Triple("Slide for volume", "Drag up and down on the right half of the screen.", Alignment.CenterEnd),
        Triple("Pinch to zoom", "Pinch to fill the screen, or use the Fit button in the corner.", Alignment.Center),
    )
    val (title, body, align) = tips[step.coerceIn(0, tips.lastIndex)]
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable { onNext() },
        contentAlignment = align
    ) {
        Column(
            Modifier.padding(34.dp).widthIn(max = 300.dp)
                .clip(RoundedCornerShape(10.dp)).background(Color(0xF21C1C1C)).padding(16.dp)
        ) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(body, color = MhTextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(5) { i ->
                    Box(
                        Modifier.padding(end = 5.dp).size(if (i == step) 7.dp else 6.dp)
                            .clip(CircleShape).background(if (i == step) MhRed else Color(0xFF4A4A4A))
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(if (step >= 4) "Got it" else "Next", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun fmt(ms: Long): String {
    if (ms <= 0) return "0:00"
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}


/**
 * The read-out that appears while a volume, brightness or zoom gesture is running, and
 * disappears with it. Kept as its own composable so it can be rendered and captured in a
 * test rather than described.
 */
@Composable
fun GaugeReadout(label: String, value: Float) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.66f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (label) {
                "Volume" -> IconMute(15.dp, Color.White, value <= 0f)
                "Brightness" -> IconBrightness(15.dp, Color.White)
                else -> IconFit(15.dp)
            }
            Spacer(Modifier.width(7.dp))
            Text(label, color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.width(10.dp))
            Text(
                if (label == "Zoom") String.format("%.1fx", 1f + value * 2f)
                else (value.coerceIn(0f, 1f) * 100).toInt().toString() + "%",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(Modifier.width(140.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(MhRed))
        }
    }
}
