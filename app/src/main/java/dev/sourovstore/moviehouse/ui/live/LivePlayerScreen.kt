package dev.sourovstore.moviehouse.ui.live

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.util.Base64
import android.view.SurfaceView
import android.view.WindowManager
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
import androidx.compose.runtime.rememberUpdatedState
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
import dev.sourovstore.moviehouse.data.LiveServer
import dev.sourovstore.moviehouse.data.LiveServerRef
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.data.liveDateText
import dev.sourovstore.moviehouse.data.liveStartsInText
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconExpand
import dev.sourovstore.moviehouse.ui.common.IconGear
import dev.sourovstore.moviehouse.ui.common.IconPause
import dev.sourovstore.moviehouse.ui.common.IconPipOut
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.common.IconSkip
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.declaredMime
import dev.sourovstore.moviehouse.ui.player.httpFactory
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

/**
 * THE LIVE PLAYER (owner, 2026-11-18, second build — laid out after the source
 * app's own player page, in MovieHouse branding)
 * =====================================================================
 * The picture sits at the very top of the page, directly under the status bar —
 * no header eats the space above it. A tap on a match NEVER starts a channel on
 * its own: the channel picker opens first, exactly as the source app does, and
 * playback begins with the channel the viewer picked (a match with a single
 * channel has nothing to pick, so it starts at once). The picked channel's
 * chips stay under the picture for mid-play switching; the gear reopens the
 * picker.
 *
 * The controls live ON the picture and behave like the source app's: they
 * appear on a tap and go away on their own after a few seconds, leaving the
 * picture clean — the small red Live word among them, never a slab. The thin
 * progress line is there to be seen, not dragged: a live stream has no place
 * to seek to. Buffering always shows its spinner; a wait is never silent.
 *
 * If the playing channel fails — or stalls before its first frame — the next
 * channel of the SAME match takes over on its own, and so on down the list.
 * A channel that is playing is never touched.
 *
 * Back: from full screen it returns to the small picture; from the small
 * picture it floats the match (PiP) and the page stays exactly as it was, so
 * expanding the window lands back on this same screen; the phone's Home
 * button floats it too, through the same Frontmost door the film player uses.
 * The X in the controls is the way out for good.
 *
 * Streams are DASH with ClearKey, or plain HLS; some channels demand a
 * User-Agent or a Referer, and a few hand over a resolver recipe instead of a
 * link — all three are honoured, from that event's own links file.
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
    /**
     * Live TV (2026-11-19): a channel's servers are already in hand — no links
     * file exists to fetch — so they arrive with the page instead. Null keeps
     * the sports flow exactly as it was: fetch this event's own links file.
     */
    presetServers: List<LiveServer>? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val now = rememberLiveNow()
    val feedState = rememberLiveFeed()

    // The event on screen. Another row below can replace it in place.
    var curLinks by remember { mutableStateOf(links) }
    var curTitle by remember { mutableStateOf(title) }
    var curStart by remember { mutableStateOf(startUtc) }
    var curEnd by remember { mutableStateOf(endUtc) }
    val feedEvent = feedState.feed?.events?.firstOrNull { it.links == curLinks }
        ?: feedState.feed?.highlights?.firstOrNull { it.links == curLinks }
    val effStart = feedEvent?.startUtc?.takeIf { it > 0 } ?: curStart
    val effEnd = feedEvent?.endUtc?.takeIf { it > 0 } ?: curEnd
    val status = feedEvent?.statusAt(now) ?: when {
        effStart > 0 && now < effStart -> "upcoming"
        effEnd > 0 && now > effEnd -> "finished"
        else -> "live"
    }

    var servers by remember { mutableStateOf<List<LiveServer>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    val selectedIdxState = remember { mutableStateOf<Int?>(null) }
    var selectedIdx by selectedIdxState
    val triedState = remember { mutableStateOf<MutableSet<Int>>(mutableSetOf()) }
    var pickerOpen by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }

    LaunchedEffect(curLinks, status, reloadTick) {
        if (status == "upcoming") {
            servers = null
            selectedIdx = null
            return@LaunchedEffect
        }
        servers = null
        selectedIdx = null
        triedState.value = mutableSetOf()
        loadFailed = false
        switching = false
        if (presetServers != null) {
            // Live TV: the channel's servers came with the page. The picker's
            // rule is unchanged — a choice is never made for the viewer when
            // there is more than one channel to choose from.
            servers = presetServers
            when {
                presetServers.isEmpty() -> loadFailed = true
                presetServers.size == 1 -> selectedIdx = 0
                else -> pickerOpen = true
            }
            return@LaunchedEffect
        }
        runCatching { Api.livePlay(curLinks) }
            .onSuccess { play ->
                servers = play.servers
                when {
                    play.servers.isEmpty() -> loadFailed = true
                    play.servers.size == 1 -> selectedIdx = 0
                    else -> pickerOpen = true
                }
            }
            .onFailure { loadFailed = true }
    }

    fun pickChannel(i: Int, manual: Boolean) {
        if (manual) triedState.value.remove(i)
        selectedIdx = i
        pickerOpen = false
        switching = false
    }

    // ---- resolve the chosen channel's real URL (a resolver recipe when it carries one) ----
    var resolvedUrl by remember { mutableStateOf<String?>(null) }
    var readyForSelection by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIdx, servers) {
        resolvedUrl = null
        readyForSelection = false
        val s = servers?.getOrNull(selectedIdx ?: -1) ?: return@LaunchedEffect
        resolvedUrl = resolveLiveUrl(s)
    }

    // ---- the player, rebuilt for each channel ----
    val playerState = remember { mutableStateOf<ExoPlayer?>(null) }
    var player by playerState
    var surfaceView by remember { mutableStateOf<SurfaceView?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    val serversRef = rememberUpdatedState(servers)
    val selectedRef = rememberUpdatedState(selectedIdx)

    fun advanceAfterFailure() {
        val list = serversRef.value.orEmpty()
        val cur = selectedRef.value ?: return
        triedState.value.add(cur)
        val next = list.indices.firstOrNull { it !in triedState.value }
        if (next != null) {
            switching = true
            selectedIdxState.value = next
        } else {
            playError = true
            buffering = false
            switching = false
        }
    }
    val advanceRef = rememberUpdatedState { advanceAfterFailure() }

    DisposableEffect(selectedIdx, resolvedUrl) {
        val s = servers?.getOrNull(selectedIdx ?: -1)
        val url = resolvedUrl
        if (s == null || url == null) {
            return@DisposableEffect onDispose { }
        }
        playError = false
        buffering = true
        val headers = buildMap {
            if (s.ua.isNotBlank()) put("User-Agent", s.ua)
            if (s.referer.isNotBlank()) put("Referer", s.referer)
        }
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
                if (state == Player.STATE_READY) {
                    playError = false
                    readyForSelection = true
                    switching = false
                }
            }
            override fun onIsPlayingChanged(on: Boolean) { isPlaying = on }
            override fun onPlayerError(error: PlaybackException) {
                advanceRef.value()
            }
        }
        p.addListener(listener)
        p.setMediaItem(
            MediaItem.Builder()
                .setUri(url)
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

    // A channel that buffers before its first frame for too long is a failed channel.
    LaunchedEffect(selectedIdx, buffering, readyForSelection) {
        if (selectedIdx != null && buffering && !readyForSelection) {
            delay(15_000)
            if (buffering && !readyForSelection && selectedIdx != null) advanceAfterFailure()
        }
    }

    // The progress line + the controls' clock, once a second while a channel is chosen.
    LaunchedEffect(selectedIdx) {
        while (true) {
            val p = playerState.value
            if (p != null && p.duration > 0) {
                progress = (p.currentPosition.toFloat() / p.duration.toFloat()).coerceIn(0f, 1f)
            } else {
                progress = 1f
            }
            delay(1000)
        }
    }

    // Keep the screen awake while a match is playing.
    LaunchedEffect(isPlaying) {
        val a = activity ?: return@LaunchedEffect
        if (isPlaying) a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    // The floating window's controls are ours while this page is up (the film
    // player's own door — Home floats the match too, not only the PiP button).
    DisposableEffect(player) {
        val p = player
        if (p == null) return@DisposableEffect onDispose { }
        val ctrl = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = p.isPlaying
            override val aspect: Float get() = 16f / 9f
            override val started: Boolean get() = true
            override val wantsToPlay: Boolean get() = p.playWhenReady
            override fun playPause() { if (p.isPlaying) p.pause() else p.play() }
            override fun nudge(ms: Long) { p.seekTo((p.currentPosition + ms).coerceAtLeast(0L)) }
        }
        Pip.Frontmost.fullscreen = ctrl
        onDispose { if (Pip.Frontmost.fullscreen === ctrl) Pip.Frontmost.fullscreen = null }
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
            activity?.let {
                WindowInsetsControllerCompat(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars())
                it.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    var controlsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(3200)
            controlsVisible = false
        }
    }

    BackHandler {
        when {
            fullscreen -> fullscreen = false
            selectedIdx != null && !playError -> {
                if (!Pip.enter(context, 16f / 9f)) onBack()
            }
            else -> onBack()
        }
    }

    val inPip = Pip.active
    val selectedServer = servers?.getOrNull(selectedIdx ?: -1)

    @Composable
    fun VideoArea(modifier: Modifier) {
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
            // One tap layer: a tap shows or hides the controls, nothing else.
            Box(Modifier.fillMaxSize().clickable { controlsVisible = !controlsVisible })

            // Buffering is always honest, controls or no controls.
            if ((buffering || (selectedIdx != null && resolvedUrl == null)) && !playError) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = MhRed, modifier = Modifier.size(38.dp), strokeWidth = 3.dp)
                    if (switching) {
                        Spacer(Modifier.height(10.dp))
                        Text("Switching channel…", color = Color.White, fontSize = 12.5.sp)
                    }
                }
            }

            if (status == "upcoming") {
                Column(
                    Modifier.align(Alignment.Center).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("This match has not started yet", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    feedEvent?.let { e ->
                        Text(
                            liveStartsInText(e, now) + " · " + liveTimeText(e.startUtc) + " · " + liveDateText(e.startUtc),
                            color = MhTextSecondary, fontSize = 13.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        NotifyBell(e, 24.dp)
                    }
                }
            } else if (selectedIdx == null && servers != null && !loadFailed && !pickerOpen) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.clip(RoundedCornerShape(9.dp)).background(MhRed)
                            .clickable { pickerOpen = true }
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    ) {
                        Text("Pick a channel", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (playError) {
                Column(
                    Modifier.align(Alignment.Center).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("These channels could not play", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Your connection may be slow, or the channels are down right now.", color = MhTextSecondary, fontSize = 12.5.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier.clip(RoundedCornerShape(7.dp)).background(MhRed)
                                .clickable {
                                    playError = false
                                    triedState.value = mutableSetOf()
                                    reloadTick++
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) { Text("Retry", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                        Box(
                            Modifier.clip(RoundedCornerShape(7.dp)).background(MhCard)
                                .clickable { pickerOpen = true }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) { Text("Channels", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // The controls: on the picture, gone on their own (owner, 2026-11-18).
            if (controlsVisible && !inPip && status != "upcoming") {
                // top row
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (status == "live") {
                        LiveDotText(12.5f)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        curTitle, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.clickable { pickerOpen = true }.padding(7.dp)) { IconGear(19.dp, Color.White) }
                    Box(Modifier.clickable { Pip.enter(context, 16f / 9f) }.padding(7.dp)) { IconPipOut(19.dp, Color.White) }
                    Box(Modifier.clickable { fullscreen = !fullscreen }.padding(7.dp)) { IconExpand(19.dp, Color.White) }
                    Box(
                        Modifier.clickable {
                            player?.stop()
                            onBack()
                        }.padding(7.dp),
                    ) { IconClose(17.dp, Color.White) }
                }
                // centre transport
                if (selectedIdx != null && !playError) {
                    Row(
                        Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                .clickable { player?.let { it.seekTo((it.currentPosition - 10_000).coerceAtLeast(0L)) } },
                            contentAlignment = Alignment.Center,
                        ) { IconSkip(26.dp, Color.White, back = true) }
                        Box(
                            Modifier.size(58.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                                .clickable { player?.let { if (it.isPlaying) it.pause() else it.play() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPlaying) IconPause(26.dp, Color.White) else IconPlay(26.dp, Color.White)
                        }
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
                                .clickable { player?.let { it.seekTo((it.currentPosition + 10_000).coerceAtLeast(0L)) } },
                            contentAlignment = Alignment.Center,
                        ) { IconSkip(26.dp, Color.White, back = false) }
                    }
                }
                // the line that is seen, not dragged
                Box(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                ) {
                    Box(
                        Modifier.fillMaxWidth(progress).height(3.dp).background(MhRed),
                    )
                }
                if (fullscreen) {
                    // In full screen the channel chips ride on the picture, at its top.
                    val list = servers.orEmpty()
                    if (list.size > 1) {
                        LazyRow(
                            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(top = 52.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(list.withIndex().toList(), key = { it.index }) { (i, s) ->
                                ChannelChip(s, i == selectedIdx) { pickChannel(i, manual = true) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (fullscreen || inPip) {
        VideoArea(Modifier.fillMaxSize())
    } else {
        Column(Modifier.fillMaxSize().background(MhBg).padding(top = topInset)) {
            // The picture first — directly under the status bar, no header above it.
            VideoArea(Modifier.fillMaxWidth().aspectRatio(16f / 9f))

            // Channel chips under the picture: switch mid-play without leaving the page.
            val list = servers.orEmpty()
            if (list.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list.withIndex().toList(), key = { it.index }) { (i, s) ->
                        ChannelChip(s, i == selectedIdx) { pickChannel(i, manual = true) }
                    }
                }
            } else if (status != "upcoming") {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (loadFailed) {
                        Text("Channels could not be loaded.", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Box(
                            Modifier.clip(RoundedCornerShape(7.dp)).background(MhRed).clickable { reloadTick++ }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) { Text("Retry", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
                    } else {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Loading channels…", color = MhTextSecondary, fontSize = 13.sp)
                    }
                }
            }

            // The two sides, the state of the match, and Share — the source app's own row.
            feedEvent?.let { e ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeamFlag(e.teamAFlag, 36.dp, e.teamAName)
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (status) {
                            "live" -> {
                                LiveDotText(13f)
                                Spacer(Modifier.height(2.dp))
                                Text(liveClock(now - effStart), color = MhTextSecondary, fontSize = 12.sp)
                            }
                            "upcoming" -> {
                                Text(liveTimeText(effStart), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text(liveDateText(effStart), color = Color(0xFF35C4DC), fontSize = 11.5.sp)
                                Text(liveStartsInText(e, now), color = MhTextSecondary, fontSize = 11.sp)
                            }
                            else -> Text("Event Finished", color = MhTextDim, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TeamFlag(e.teamBFlag, 36.dp, e.teamBName)
                    Spacer(Modifier.width(14.dp))
                    Box(
                        Modifier.clickable {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$curTitle — watch it live on MovieHouse: https://moviehouse.bond")
                            }
                            context.startActivity(Intent.createChooser(send, "Share"))
                        }.padding(6.dp),
                    ) { IconShare(21.dp, Color.White) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
            }

            // More of the day, under the picture: another live one swaps in place
            // through its own picker; an upcoming one shows its start and its bell.
            // (Sports only — a TV channel's page has no other matches to offer.)
            val more = if (presetServers == null) {
                feedState.feed?.events.orEmpty().filter { it.links.isNotBlank() && it.links != curLinks }
            } else {
                emptyList()
            }
            if (more.isNotEmpty()) {
                Text(
                    "More matches",
                    color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 8.dp),
                )
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(more, key = { it.links }) { e ->
                        LiveEventCard(e, now) {
                            curLinks = e.links
                            curTitle = e.title
                            curStart = e.startUtc
                            curEnd = e.endUtc
                        }
                    }
                    item { Spacer(Modifier.height(bottomInset + 20.dp)) }
                }
            } else {
                Spacer(Modifier.height(bottomInset + 20.dp))
            }
        }
    }

    if (pickerOpen && servers != null && servers!!.size > 1) {
        ChannelPickerDialog(
            title = curTitle,
            servers = servers!!.map { LiveServerRef(it.name, it.tag, it.color) },
            current = selectedIdx ?: -1,
            onPick = { pickChannel(it, manual = true) },
            onDismiss = { pickerOpen = false },
        )
    }
}

@Composable
private fun ChannelChip(s: LiveServer, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (on) MhRed else Color(0xFF131B2E))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (on) {
            LiveEq(color = Color.White)
            Spacer(Modifier.width(7.dp))
        }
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
                    .background(if (on) Color.Black.copy(alpha = 0.35f) else liveColor(s.color).copy(alpha = 0.2f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
            ) {
                Text(
                    s.tag, color = if (on) Color.White else liveColor(s.color),
                    fontSize = 9.5.sp, fontWeight = FontWeight.Black,
                )
            }
        }
    }
}

/**
 * A channel's real URL. Most are direct; a few carry a resolver recipe (a small
 * JSON: ask this address, take the field it names) — ask, take the field, and
 * fall back to the printed link when the recipe does not answer.
 *
 * A Live TV token channel carries a mint recipe instead ({"mint":{base,key}}):
 * ask that source's token door with the exact shape its own page uses — the
 * door refuses any other shape — and take the short-lived URL it hands back.
 */
private suspend fun resolveLiveUrl(s: LiveServer): String {
    if (s.tokenApi.isBlank()) return s.url
    return runCatching {
        val cfg = Json.parseToJsonElement(s.tokenApi).jsonObject
        val mint = cfg["mint"]?.jsonObject
        if (mint != null) {
            val base = mint["base"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return s.url
            val key = mint["key"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return s.url
            val body = withContext(Dispatchers.IO) {
                val c = URL(base.trimEnd('/') + "/api/token/" + key).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("Referer", "https://www.rangdhonu.live/")
                c.setRequestProperty("Origin", "https://www.rangdhonu.live")
                c.setRequestProperty("Accept", "*/*")
                c.setRequestProperty("Sec-Fetch-Dest", "empty")
                c.setRequestProperty("Sec-Fetch-Mode", "cors")
                c.setRequestProperty("Sec-Fetch-Site", "same-site")
                c.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13; SM-A207F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                )
                c.inputStream.bufferedReader().use { it.readText() }
            }
            val el = runCatching { Json.parseToJsonElement(body) }.getOrNull()
            return el?.jsonObject?.get("url")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: s.url
        }
        val api = cfg["api"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return s.url
        val field = cfg["link_key"]?.jsonPrimitive?.content ?: "playback_url"
        val body = withContext(Dispatchers.IO) {
            val c = URL(api).openConnection() as HttpURLConnection
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.inputStream.bufferedReader().use { it.readText() }
        }
        val el = runCatching { Json.parseToJsonElement(body) }.getOrNull()
        el?.jsonObject?.get(field)?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: body.trim().takeIf { it.startsWith("http") }
            ?: s.url
    }.getOrDefault(s.url)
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
