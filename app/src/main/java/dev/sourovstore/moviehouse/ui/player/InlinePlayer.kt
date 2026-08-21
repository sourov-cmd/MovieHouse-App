package dev.sourovstore.moviehouse.ui.player

import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay

/**
 * Playback inside the detail page's artwork, the way Netflix starts a title in place
 * rather than throwing you straight into a full screen. The picture is fitted, never
 * cropped. The expand control hands the same position over to the full player.
 */
@OptIn(UnstableApi::class)
@Composable
fun InlinePlayer(
    type: String,
    id: Int,
    season: Int?,
    episode: Int?,
    onExpand: (positionMs: Long) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var sources by remember { mutableStateOf(PlayCache.get(type, id, season, episode)?.sources ?: emptyList()) }
    var chosen by remember { mutableStateOf<PlaySource?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var containerAttempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var muted by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 120_000, 1_500, 4_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .build().apply { playWhenReady = true }
    }

    DisposableEffect(Unit) {
        onDispose {
            Settings.saveProgress(type, id, season, episode, player.currentPosition, player.duration)
            player.release()
        }
    }

    LaunchedEffect(Unit) {
        if (sources.isEmpty()) {
            runCatching { Api.play(type, id, season, episode) }
                .onSuccess { sources = it.sources; if (it.sources.isEmpty()) failed = true }
                .onFailure { failed = true }
        }
        if (chosen == null) chosen = sources.firstOrNull { it.ok != false } ?: sources.firstOrNull()
        if (chosen == null) {
            runCatching { Api.play(type, id, season, episode, full = true) }
                .onSuccess {
                    sources = it.sources
                    chosen = it.sources.firstOrNull { s2 -> s2.ok != false }
                    if (chosen == null) failed = true
                }
                .onFailure { failed = true }
        }
    }

    LaunchedEffect(chosen?.url, attempt, containerAttempt) {
        val s = chosen ?: return@LaunchedEffect
        val http = httpFactory(s.headers)
        // Same rule as the full player: say what the container is instead of leaving
        // Media3 to guess it from a URL that carries no file extension.
        val ladder = containerLadder(s.type, s.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val item = MediaItem.Builder().setUri(s.url).apply { if (mime != null) setMimeType(mime) }.build()
        player.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(item))
        player.prepare()
        val resume = Settings.loadProgress(type, id, season, episode)
        if (resume > 3000) player.seekTo(resume)
        player.play()
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                ready = state == Player.STATE_READY
                if (state == Player.STATE_READY) duration = player.duration.coerceAtLeast(0)
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                val playable = sources.filter { it.ok != false }
                val at = playable.indexOfFirst { it.url == chosen?.url }
                val ladder = containerLadder(chosen?.type, chosen?.mime)
                when {
                    isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size -> containerAttempt += 1
                    attempt == 0 -> attempt = 1
                    at >= 0 && at + 1 < playable.size -> { chosen = playable[at + 1]; attempt = 0; containerAttempt = 0 }
                    else -> failed = true
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    LaunchedEffect(Unit) {
        while (true) { position = player.currentPosition; delay(800) }
    }
    LaunchedEffect(controls, playing) { if (controls && playing) { delay(3000); controls = false } }

    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)
            .clickable { controls = !controls }
    ) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).also {
                    player.setVideoSurfaceView(it)
                    player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (!ready && !failed) {
            Box(Modifier.matchParentSize(), Alignment.Center) {
                CircularProgressIndicator(color = MhRed, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
            }
        }
        if (failed) {
            Box(Modifier.matchParentSize(), Alignment.Center) {
                Text("No server has this right now", color = Color.White, fontSize = 12.sp)
            }
        }

        if (controls) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.28f))) {
                Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Round { onClose() } // close
                    Round(expand = true) { onExpand(player.currentPosition) }
                }
                Box(
                    Modifier.align(Alignment.Center).size(46.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { if (playing) player.pause() else player.play() },
                    contentAlignment = Alignment.Center
                ) { if (playing) IconPause(20.dp) else IconPlay(20.dp, Color.White) }

                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(fmtShort(position), color = Color.White, fontSize = 10.sp)
                    Spacer(Modifier.width(8.dp))
                    // Draggable, because scrubbing is the one control this small player
                    // genuinely needs.
                    Box(
                        Modifier.weight(1f).height(22.dp)
                            .pointerInput(duration) {
                                if (duration <= 0) return@pointerInput
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                    player.seekTo((f * duration).toLong())
                                }
                            }
                            .pointerInput(duration) {
                                if (duration <= 0) return@pointerInput
                                detectTapGestures { o ->
                                    val f = (o.x / size.width).coerceIn(0f, 1f)
                                    player.seekTo((f * duration).toLong())
                                }
                            },
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.3f)))
                        val f = if (duration > 0) position.toFloat() / duration else 0f
                        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(3.dp).clip(RoundedCornerShape(2.dp)).background(MhRed))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (muted) "Unmute" else "Mute",
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.clickable { muted = !muted; player.volume = if (muted) 0f else 1f }
                    )
                }
            }
        }
    }
}

@Composable
private fun Round(expand: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { if (expand) IconExpand(16.dp) else IconClose(14.dp, Color.White) }
}

private fun fmtShort(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    return String.format("%d:%02d", t / 60, t % 60)
}
