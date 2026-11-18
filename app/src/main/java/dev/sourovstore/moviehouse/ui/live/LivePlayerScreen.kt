package dev.sourovstore.moviehouse.ui.live

import android.app.Activity
import android.content.pm.ActivityInfo
import android.util.Base64
import android.view.SurfaceView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveEvent
import dev.sourovstore.moviehouse.data.LiveFeed
import dev.sourovstore.moviehouse.data.LiveServer
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconExpand
import dev.sourovstore.moviehouse.ui.common.IconPipOut
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.declaredMime
import dev.sourovstore.moviehouse.ui.player.httpFactory
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * THE LIVE PLAYER (owner, 2026-11-18) — deliberately NOT the film player.
 * =====================================================================
 * A live event has no episodes, no resume point and nothing to seek through:
 * it has channels. Opening one asks the gateway for that event's own servers
 * (its own links file, fetched at tap time), offers them in a picker when
 * there is more than one — the reference app's own flow — and keeps them as
 * chips under the picture so the viewer can change channel mid-play without
 * leaving the page. Full screen and the floating window work the same way
 * they do for films.
 *
 * Streams are DASH with ClearKey, or plain HLS. ClearKey is answered locally
 * (LocalMediaDrmCallback with the key the gateway handed over for this event);
 * no licence server is involved.
 */
@Composable
fun LivePlayerScreen(
    links: String,
    title: String,
    sub: String,
    logo: String?,
    startUtc: Long,
    endUtc: Long,
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    // The event on screen. Another live row below can replace it in place.
    var curLinks by remember { mutableStateOf(links) }
    var curTitle by remember { mutableStateOf(title) }
    var curSub by remember { mutableStateOf(sub) }
    var curStart by remember { mutableStateOf(startUtc) }
    var curEnd by remember { mutableStateOf(endUtc) }

    var servers by remember { mutableStateOf<List<LiveServer>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<LiveServer?>(null) }
    var showPicker by remember { mutableStateOf(false) }

    LaunchedEffect(curLinks) {
        servers = null
        selected = null
        loadFailed = false
        runCatching { Api.livePlay(curLinks) }
            .onSuccess { play ->
                servers = play.servers
                selected = play.servers.firstOrNull()
                showPicker = play.servers.size > 1
                if (play.servers.isEmpty()) loadFailed = true
            }
            .onFailure { loadFailed = true }
    }

    // ---- the player itself, rebuilt for each channel (a channel change is a new stream) ----
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var playError by remember { mutableStateOf(false) }
    DisposableEffect(selected) {
        val s = selected
        if (s == null) {
            player = null
            return@DisposableEffect onDispose { }
        }
        playError = false
        buffering = true
        val headers = if (s.ua.isNotBlank()) mapOf("User-Agent" to s.ua) else emptyMap()
        val dsFactory = DefaultDataSource.Factory(context, httpFactory(headers))
        val msFactory = DefaultMediaSourceFactory(context).setDataSourceFactory(dsFactory)
        var drm: DefaultDrmSessionManager? = null
        if (s.hasClearKey) {
            val d = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(false)
                .build(LocalMediaDrmCallback(clearKeyLicenseJson(s.kid, s.key)))
            drm = d
            msFactory.setDrmSessionManagerProvider { d }
        }
        val p = ExoPlayer.Builder(context).setMediaSourceFactory(msFactory).build()
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) playError = false
            }
            override fun onIsPlayingChanged(on: Boolean) { isPlaying = on }
            override fun onPlayerError(error: PlaybackException) {
                playError = true
                buffering = false
            }
        }
        p.addListener(listener)
        p.setMediaItem(
            MediaItem.Builder()
                .setUri(s.url)
                .setMimeType(declaredMime(if (s.isDash) "dash" else "hls", null))
                .build(),
        )
        p.prepare()
        p.playWhenReady = true
        player = p
        surfaceView?.let { p.setVideoSurfaceView(it) }
        val drmRef = drm
        onDispose {
            p.removeListener(listener)
            p.release()
            drmRef?.release()
            if (player === p) player = null
        }
    }

    // ---- full screen: landscape, bars away; leaving restores both ----
    var fullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(fullscreen) {
        val a = activity ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(a.window, a.window.decorView)
        if (fullscreen) {
            a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.let { WindowInsetsControllerCompat(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars()) }
        }
    }
    BackHandler {
        if (fullscreen) fullscreen = false else onBack()
    }

    val inPip = Pip.active
    val now = rememberLiveNow()
    val isLive = curStart > 0 && now >= curStart && (curEnd <= 0 || now <= curEnd)

    @Composable
    fun Surface(modifier: Modifier) {
        Box(modifier.background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { sv ->
                        surfaceView = sv
                        player?.setVideoSurfaceView(sv)
                    }
                },
                update = { sv ->
                    surfaceView = sv
                    player?.setVideoSurfaceView(sv)
                },
                modifier = Modifier.fillMaxSize(),
            )
            // Tap toggles play/pause; the middle button shows the state honestly.
            Box(
                Modifier.fillMaxSize().clickable {
                    player?.let { if (it.isPlaying) it.pause() else it.play() }
                },
            )
            if (!isPlaying && !playError && selected != null) {
                Box(
                    Modifier.align(Alignment.Center).size(62.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { player?.play() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (buffering) CircularProgressIndicator(color = MhRed, modifier = Modifier.size(30.dp))
                    else IconPlay(28.dp, Color.White)
                }
            }
            if (playError) {
                Column(
                    Modifier.align(Alignment.Center).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("This channel could not play", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Retry",
                            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MhRed)
                                .clickable {
                                    playError = false
                                    player?.prepare()
                                    player?.play()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                        val list = servers.orEmpty()
                        val idx = list.indexOf(selected)
                        if (idx >= 0 && idx < list.lastIndex) {
                            Text(
                                "Next channel",
                                color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MhCard)
                                    .clickable { selected = list[idx + 1]; showPicker = false }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                }
            }
            // Corner controls: PiP and full screen, the same pair the film player offers.
            if (!inPip) {
                Row(
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                            .clickable { Pip.enter(context, 16f / 9f) },
                        contentAlignment = Alignment.Center,
                    ) { IconPipOut(18.dp, Color.White) }
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                            .clickable { fullscreen = !fullscreen },
                        contentAlignment = Alignment.Center,
                    ) { IconExpand(18.dp, Color.White) }
                }
            }
            if (isLive && !inPip) {
                Box(Modifier.align(Alignment.TopStart).padding(10.dp)) { LiveBadge() }
            }
        }
    }

    if (fullscreen || inPip) {
        Surface(Modifier.fillMaxSize())
    } else {
        Column(Modifier.fillMaxSize().background(MhBg).padding(top = topInset)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.clickable { onBack() }.padding(10.dp)) { IconBack(22.dp, Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(
                        curTitle,
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (curSub.isNotBlank()) {
                        Text(curSub, color = MhTextDim, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (isLive) {
                    Text(
                        liveClock(now - curStart),
                        color = Color(0xFFFF5A63), fontSize = 12.5.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
            }

            Surface(Modifier.fillMaxWidth().aspectRatio(16f / 9f))

            when {
                servers == null && !loadFailed -> {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Loading channels…", color = MhTextSecondary, fontSize = 13.sp)
                    }
                }
                loadFailed -> {
                    Text(
                        "Channels could not be loaded. Check your connection and try again.",
                        color = MhTextSecondary, fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    )
                }
                else -> {
                    val list = servers.orEmpty()
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Channels",
                        color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list, key = { it.name + it.url }) { s ->
                            ChannelChip(s, s == selected) {
                                selected = s
                                showPicker = false
                            }
                        }
                    }
                    selected?.let { s ->
                        Text(
                            "Now playing: ${s.name}",
                            color = MhTextDim, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }

            // More of the day's matches under the picture, as in the reference app:
            // another live one swaps in place; the rest show their start.
            var feed by remember { mutableStateOf<LiveFeed?>(null) }
            LaunchedEffect(Unit) { runCatching { Api.liveEvents() }.onSuccess { feed = it } }
            val more = feed?.events.orEmpty().filter { it.links.isNotBlank() && it.links != curLinks }
            if (more.isNotEmpty()) {
                Text(
                    "More matches",
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 4.dp),
                )
                LazyColumn(Modifier.fillMaxSize()) {
                    items(more, key = { it.links }) { e ->
                        LiveEventRow(e, now) {
                            if (e.statusAt(now) == "live") {
                                curLinks = e.links
                                curTitle = e.title
                                curSub = e.category + if (e.eventName.isNotBlank() && e.eventName != e.title) " · " + e.eventName else ""
                                curStart = e.startUtc
                                curEnd = e.endUtc
                            }
                        }
                    }
                    item { Spacer(Modifier.height(bottomInset + 24.dp)) }
                }
            } else {
                Spacer(Modifier.height(bottomInset + 24.dp))
            }
        }
    }

    if (showPicker && servers != null && servers!!.size > 1) {
        Dialog(onDismissRequest = { showPicker = false }) {
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF1C1D21))
                    .padding(vertical = 10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Multiple streams available",
                        color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.clickable { showPicker = false }.padding(4.dp)) {
                        IconClose(18.dp, Color.White)
                    }
                }
                servers.orEmpty().forEach { s ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { selected = s; showPicker = false }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            s.name,
                            color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (s.tag.isNotBlank()) {
                            Box(
                                Modifier.clip(RoundedCornerShape(4.dp)).background(liveColor(s.color))
                                    .padding(horizontal = 7.dp, vertical = 2.5.dp),
                            ) {
                                Text(s.tag, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun ChannelChip(s: LiveServer, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (on) MhRed else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            s.name,
            color = Color.White, fontSize = 12.5.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
        if (s.tag.isNotBlank()) {
            Spacer(Modifier.width(7.dp))
            Box(
                Modifier.clip(RoundedCornerShape(3.dp))
                    .background(if (on) Color.Black.copy(alpha = 0.35f) else liveColor(s.color))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
            ) {
                Text(s.tag, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

/** The ClearKey licence answer, built locally from the gateway's kid/key pair (hex -> base64url JWK). */
private fun clearKeyLicenseJson(kidHex: String, keyHex: String): ByteArray {
    fun b64Url(hex: String): String {
        val bytes = ByteArray(hex.length / 2) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
    val json = "{\"keys\":[{\"kty\":\"oct\",\"k\":\"" + b64Url(keyHex) +
        "\",\"kid\":\"" + b64Url(kidHex) + "\"}],\"type\":\"temporary\"}"
    return json.toByteArray(Charsets.UTF_8)
}
