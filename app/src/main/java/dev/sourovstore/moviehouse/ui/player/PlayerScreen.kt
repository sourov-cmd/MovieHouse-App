package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * The player.
 *
 * The gateway races five resolvers and hands back a ranked list where every entry is a
 * direct CDN URL plus the exact headers that CDN requires. A native player can set
 * Cookie and Referer itself, so no relay sits in the path and no third-party worker
 * quota can take playback down.
 *
 * If a source fails, its mirrors are tried, then the next source, automatically. The
 * position is saved as it plays and restored on the next visit.
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    type: String,
    id: Int,
    season: Int?,
    episode: Int?,
    titleHint: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    var sources by remember { mutableStateOf<List<PlaySource>>(emptyList()) }
    var index by remember { mutableIntStateOf(0) }
    var mirrorIndex by remember { mutableIntStateOf(-1) }
    var status by remember { mutableStateOf("Finding the best server") }
    var failed by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }

    // landscape while the player owns the screen, and the screen stays awake
    DisposableEffect(Unit) {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            Settings.saveProgress(type, id, season, episode, player.currentPosition, player.duration)
            player.release()
        }
    }

    LaunchedEffect(type, id, season, episode) {
        status = "Finding the best server"
        runCatching { Api.play(type, id, season, episode) }
            .onSuccess {
                sources = it.sources
                index = 0; mirrorIndex = -1
                if (it.sources.isEmpty()) { failed = true; status = "No playable source right now" }
            }
            .onFailure { failed = true; status = "Could not reach the server" }
    }

    // Load whichever source is current; advance automatically when one dies.
    LaunchedEffect(sources, index, mirrorIndex) {
        val src = sources.getOrNull(index) ?: return@LaunchedEffect
        val url = if (mirrorIndex >= 0) src.mirrors.getOrNull(mirrorIndex) ?: return@LaunchedEffect else src.url
        status = "Starting ${src.provider} ${src.quality}"
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(20000)
            .apply { if (src.headers.isNotEmpty()) setDefaultRequestProperties(src.headers) }
        // The factory is built per source because each one needs its own header set.
        val source = DefaultMediaSourceFactory(http).createMediaSource(MediaItem.fromUri(url))
        player.setMediaSource(source)
        player.prepare()
        val resume = Settings.loadProgress(type, id, season, episode)
        if (resume > 3000) player.seekTo(resume)
        player.play()
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0L)
                    status = ""
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                val src = sources.getOrNull(index)
                when {
                    src != null && mirrorIndex + 1 < src.mirrors.size -> mirrorIndex += 1
                    index + 1 < sources.size -> { index += 1; mirrorIndex = -1 }
                    else -> { failed = true; status = "Every server failed. Tap retry." }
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

    LaunchedEffect(controls, playing) {
        if (controls && playing) { delay(3800); controls = false }
    }

    BackHandler { onBack() }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { controls = !controls } }
    ) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
            modifier = Modifier.fillMaxSize()
        )

        if (buffering || status.isNotEmpty()) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!failed) CircularProgressIndicator(color = MhRed, strokeWidth = 3.dp)
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(status, color = Color.White, fontSize = 13.sp)
                }
                if (failed) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Retry",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp))
                            .background(Color.White)
                            .clickable {
                                failed = false; index = 0; mirrorIndex = -1
                                status = "Finding the best server"
                            }
                            .padding(horizontal = 22.dp, vertical = 8.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = controls, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clickable { onBack() }.padding(6.dp)) { IconBack(24.dp) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(titleHint, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        if (season != null) {
                            Text("S$season E$episode", color = MhTextSecondary, fontSize = 12.sp)
                        }
                    }
                    sources.getOrNull(index)?.let { s ->
                        Row(
                            Modifier.clip(RoundedCornerShape(4.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable { showPicker = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${s.provider} · ${s.quality}", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(38.dp)
                ) {
                    Skip("10", back = true) { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) }
                    Box(
                        Modifier.size(62.dp).clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable { if (playing) player.pause() else player.play() },
                        contentAlignment = Alignment.Center
                    ) {
                        if (playing) IconPause(26.dp) else IconPlay(26.dp, Color.White)
                    }
                    Skip("10", back = false) { player.seekTo(player.currentPosition + 10_000) }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Slider(
                        value = if (duration > 0) position.toFloat() / duration else 0f,
                        onValueChange = { f -> if (duration > 0) player.seekTo((f * duration).toLong()) },
                        colors = SliderDefaults.colors(
                            thumbColor = MhRed,
                            activeTrackColor = MhRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.30f)
                        ),
                        interactionSource = remember { MutableInteractionSource() }
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(fmt(position), color = Color.White, fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        Text("-" + fmt((duration - position).coerceAtLeast(0)), color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }

        if (showPicker) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.92f))
                    .clickable { showPicker = false }
            ) {
                Column(Modifier.align(Alignment.Center).padding(20.dp)) {
                    Text(
                        "Servers",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    sources.take(12).forEachIndexed { i, s ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { index = i; mirrorIndex = -1; showPicker = false; failed = false }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(
                                "${s.provider} · ${s.quality} · ${s.type.uppercase()}" + if (s.label.isNotBlank()) " · ${s.label}" else "",
                                color = if (i == index) MhRed else Color.White,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Skip(label: String, back: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(8.dp)
    ) {
        IconSkip(30.dp, back = back)
        Text(label, color = Color.White, fontSize = 10.sp)
    }
}

private fun fmt(ms: Long): String {
    if (ms <= 0) return "0:00"
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}
