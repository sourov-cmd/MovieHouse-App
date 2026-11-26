package dev.sourovstore.moviehouse.ui.live

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Base64
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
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
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LiveServer
import dev.sourovstore.moviehouse.data.LiveServerRef
import dev.sourovstore.moviehouse.data.TvChannel
import dev.sourovstore.moviehouse.data.liveClock
import dev.sourovstore.moviehouse.data.liveDateText
import dev.sourovstore.moviehouse.data.liveStartsInText
import dev.sourovstore.moviehouse.data.liveTimeText
import dev.sourovstore.moviehouse.ui.common.IconBrightness
import dev.sourovstore.moviehouse.ui.common.IconHeart
import dev.sourovstore.moviehouse.ui.common.IconMute
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.common.ScrollStateScrollbar
import dev.sourovstore.moviehouse.ui.common.IconShareNodes
import dev.sourovstore.moviehouse.ui.player.FloatingActions
import dev.sourovstore.moviehouse.ui.player.CoachGesture
import dev.sourovstore.moviehouse.ui.player.CoachOverlayContent
import dev.sourovstore.moviehouse.ui.player.CoachTip
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.WatchWindow
import dev.sourovstore.moviehouse.ui.player.rememberCoachProgress
import dev.sourovstore.moviehouse.ui.player.declaredMime
import dev.sourovstore.moviehouse.ui.player.httpFactory
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlin.math.roundToInt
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
 * picture clean. The 2026-11-19 layout is the owner's own spec: Back + title +
 * Lock + Mute along the top (the Live word never sits up there), one row of
 * white icons along the bottom — play/pause, channel picker, PiP, settings,
 * picture fit, full screen — and under it the RED progress line with its
 * round knob, the Live word at its left and the live clock at its right.
 * Settings carry the source app's quality system: Auto, or a rung the playing
 * stream itself carries. Vertical drags drive brightness (left half) and
 * volume (right half), like the film player; the first visit teaches them.
 * Buffering always shows its spinner; a wait is never silent.
 *
 * If the playing channel fails — or stalls before its first frame — the next
 * channel of the SAME match takes over on its own, and so on down the list.
 * A channel that is playing is never touched. Live TV fails over the same
 * way, server by server.
 *
 * Back: from full screen it returns to the small picture; from the small
 * picture it floats the match (PiP) and the page stays exactly as it was, so
 * expanding the window lands back on this same screen; the phone's Home
 * button floats it too, through the same Frontmost door the film player uses.
 * The on-screen Back arrow runs the same rule — there is no separate X.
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
    /**
     * Live TV (owner, 2026-11-19): every channel of the same source, for the
     * channel list under the player and the Previous/Next steps; a pick hands
     * the new channel back to the hub, which reopens this page on it.
     */
    tvChannels: List<TvChannel> = emptyList(),
    tvCurrentSid: String? = null,
    tvSourceLabel: String = "",
    tvCatNames: Map<String, String> = emptyMap(),
    onTvPick: (TvPlayTarget) -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val now = rememberLiveNow()
    val feedState = rememberLiveFeed()

    // The event on screen. Another row below can replace it in place.
    // KEYED on the inputs (owner, 2026-11-22): unkeyed remembers kept the FIRST
    // channel's links forever, so a Live TV channel pick recomposed this page
    // with the new channel and the page went on playing the old one — the
    // "channel switching does not work" he reported. Keyed, a new channel's
    // links/title/start/end land the moment the hub hands them over.
    var curLinks by remember(links) { mutableStateOf(links) }
    var curTitle by remember(links, title) { mutableStateOf(title) }
    var curStart by remember(links) { mutableStateOf(startUtc) }
    var curEnd by remember(links) { mutableStateOf(endUtc) }
    val feedEvent = feedState.feed?.events?.firstOrNull { it.links == curLinks }
        ?: feedState.feed?.highlights?.firstOrNull { it.links == curLinks }
    // A shared link lands here with no title of its own (LiveNav carries only
    // the links file): the feed's title fills the blank once it arrives.
    LaunchedEffect(feedEvent?.title) {
        if (curTitle.isBlank()) {
            feedEvent?.title?.takeIf { it.isNotBlank() }?.let { curTitle = it }
        }
    }
    val effStart = feedEvent?.startUtc?.takeIf { it > 0 } ?: curStart
    val effEnd = feedEvent?.endUtc?.takeIf { it > 0 } ?: curEnd
    val status = feedEvent?.statusAt(now) ?: when {
        effStart > 0 && now < effStart -> "upcoming"
        effEnd > 0 && now > effEnd -> "finished"
        else -> "live"
    }
    // A RECORDING IS NOT A MATCH (owner, 2026-11-25, his 1.2.69 test): a
    // Highlights item arrives from the feed's highlights list, and those
    // entries carry a start time but no end and no status — so statusAt
    // above calls them "live" forever, the player sought to the END of
    // the recording on open (the live-edge rule), the header wore a Live
    // badge over an elapsed clock that had run for months, and scrubbing
    // back raised Go Live over a video that was never live. A highlight —
    // and any event already finished — is a recording: it starts at the
    // beginning, scrubs like one, and wears no live furniture at all.
    val isVod = status == "finished" ||
        (feedState.feed?.highlights?.any { it.links == curLinks } == true)

    var servers by LiveSession.serversState
    var loadFailed by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableStateOf(0) }
    val selectedIdxState = LiveSession.selectedIdxState
    var selectedIdx by selectedIdxState
    val triedState = LiveSession.triedState
    var pickerOpen by remember { mutableStateOf(false) }
    var switching by LiveSession.switchingState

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
            // Live TV: the channel's servers came with the page, already
            // sorted working-first by the gateway. NO server pop-up here
            // (owner, 2026-11-22 — the pop-up on every TV channel was one of
            // his rejections): the best server starts at once, and the picker
            // stays one tap away on the player's channel button, like sports.
            servers = presetServers
            when {
                presetServers.isEmpty() -> loadFailed = true
                else -> LiveSession.pick(0)
            }
            return@LaunchedEffect
        }
        runCatching { Api.livePlay(curLinks) }
            .onSuccess { play ->
                servers = play.servers
                when {
                    play.servers.isEmpty() -> loadFailed = true
                    play.servers.size == 1 -> LiveSession.pick(0)
                    else -> pickerOpen = true
                }
            }
            .onFailure { loadFailed = true }
    }

    fun pickChannel(i: Int, manual: Boolean) {
        if (manual) triedState.value.remove(i)
        LiveSession.pick(i)
        pickerOpen = false
        switching = false
    }

    // ---- resolve the chosen channel's real URL (a resolver recipe when it carries one) ----
    var resolvedUrl by LiveSession.resolvedUrlState
    var readyForSelection by LiveSession.readyForSelectionState
    // Resolving a channel's URL is the session's job now (inside pick):
    // the page installs resolveLiveUrl as the session's resolver below,
    // and the window activity installs the same one while IT is alive —
    // so a failover resolves and rebuilds even with the page closed.

    // ---- the player, rebuilt for each channel ----
    val playerState = LiveSession.playerState
    var player by playerState
    fun togglePlay() {
        val p = playerState.value ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    // THE SURFACE STACK (owner, 2026-11-23): the film host's discipline
    // (PlaybackHost), word for word in behaviour. Every VideoArea the page
    // shows - normal, full screen, mini, the PiP stage - attaches its surface
    // here; the player is pointed at the newest one the moment it appears,
    // and when one is destroyed the picture falls back to the previous
    // surface still alive instead of pointing at a dead one. Live used to
    // hold a single surface with no detach handling at all: on the PiP
    // transition the old surface died under the player, the new one was
    // never handed over in time, and the system window opened on a picture
    // that never arrived - the white box with the logo his phone showed.
    // The surface stack lives in LiveSession (owner, 2026-11-24 — the
    // handover round): the page's surfaces and the window activity's
    // surface are ONE stack over ONE player, so the picture can move
    // between them without the player ever pointing at a dead surface.
    // A local property cannot carry a custom getter (compile error), so
    // this is a plain function instead.
    fun liveAttachedSurface(): SurfaceView? = LiveSession.attachedSurface
    fun attachLiveSurface(view: SurfaceView) = LiveSession.attachSurface(view)
    fun detachLiveSurface(view: SurfaceView) = LiveSession.detachSurface(view)
    var isPlaying by LiveSession.isPlayingState
    var buffering by LiveSession.bufferingState
    var playError by LiveSession.playErrorState
    var progress by remember { mutableStateOf(0f) }
    // The ADVANCED set (owner, 2026-11-19, sports only): a stream earns seek,
    // Preview mode and speed only when it carries a real DVR window — measured
    // from the player itself, never assumed. No window, no seek: the controls
    // fall back to plain live on their own, and playback is never touched.
    var seekable by LiveSession.seekableState
    var durationMs by LiveSession.durationMsState

    /** The floating window's steppers: ten seconds inside the measured
     * window, nowhere else - a plain live edge has nothing to step in. */
    fun nudgeLive(deltaMs: Long) {
        val p = playerState.value ?: return
        if (!seekable || durationMs <= 0) return
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0L, durationMs))
    }
    var positionMs by LiveSession.positionMsState
    var behindMs by LiveSession.behindMsState
    var speed by LiveSession.speedState
    val speedRef = rememberUpdatedState(speed)
    var zoomScale by remember { mutableStateOf(1f) }
    var panX by remember { mutableStateOf(0f) }
    var panY by remember { mutableStateOf(0f) }
    var pinchActive by remember { mutableStateOf(false) }
    var boxW by remember { mutableStateOf(0) }
    var boxH by remember { mutableStateOf(0) }
    // The page column's measured height, for the live diag below.
    var pageColH by remember { mutableStateOf(0) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubFrac by remember { mutableStateOf(0f) }
    // Whether this player has already been put on the live edge (owner,
    // 2026-11-23): a DVR stream starts wherever the window begins, which the
    // app then called "Preview Mode" from the first second.
    var liveEdgeDone by remember { mutableStateOf(false) }
    val previewMode = seekable && behindMs > 10_000 && !isVod

    /** Keep a pinch pan inside the zoomed picture — no empty edges, ever. */
    fun clampPan() {
        val mx = ((zoomScale - 1f) / 2f * boxW).coerceAtLeast(0f)
        val my = ((zoomScale - 1f) / 2f * boxH).coerceAtLeast(0f)
        panX = panX.coerceIn(-mx, mx)
        panY = panY.coerceIn(-my, my)
    }
    val serversRef = rememberUpdatedState(servers)
    val selectedRef = rememberUpdatedState(selectedIdx)

    fun advanceAfterFailure() = LiveSession.advanceAfterFailure()
    val advanceRef = rememberUpdatedState { advanceAfterFailure() }

    // Control-set state the player listener itself reads — declared before the
    // player is built: mute, the video's own aspect, and the quality pick.
    var muted by LiveSession.mutedState
    val mutedRef = rememberUpdatedState(muted)
    var videoAspect by LiveSession.videoAspectState
    var qualityOptions by LiveSession.qualityOptionsState
    var qualityKey by LiveSession.qualityKeyState
    val qualityKeyRef = rememberUpdatedState(qualityKey)
    var audioOptions by LiveSession.audioOptionsState
    var audioKey by LiveSession.audioKeyState
    val audioKeyRef = rememberUpdatedState(audioKey)

    /** Pin one quality (or hand the choice back to Auto) on the playing player. */
    fun applyQuality(p: ExoPlayer, key: String, options: List<LiveQualityOption>) =
        LiveSession.applyQuality(p, key, options)

    // ---- connectivity: the glitch screen's eyes (owner, 2026-11-22) ----
    var online by remember { mutableStateOf(liveIsOnline(context)) }
    val onlineRef = rememberUpdatedState(online)
    // Sports or TV, kept current for the one gesture layer: presetServers is a
    // parameter, and a pointerInput that never restarts would freeze the first
    // value it saw (a TV player opened after a match would answer to pinch).
    val sportsRef = rememberUpdatedState(presetServers == null)
    var offlineStuck by LiveSession.offlineStuckState
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) return@DisposableEffect onDispose { }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { online = true }
            override fun onLost(network: Network) { online = liveIsOnline(context) }
            override fun onUnavailable() { online = false }
        }
        runCatching {
            cm.registerNetworkCallback(
                NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(),
                cb,
            )
        }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
    // Back online after a drop: retry the SAME channel from a clean slate.
    LaunchedEffect(online) {
        LiveSession.online = online
        if (online && offlineStuck) {
            offlineStuck = false
            triedState.value = mutableSetOf()
            playError = false
            reloadTick++
        }
    }

    /** Pin one audio track (or Auto / None) — the AUDIO tab of Select Track. */
    fun applyAudio(p: ExoPlayer, key: String, options: List<LiveAudioOption>) =
        LiveSession.applyAudio(p, key, options)

    // THE SESSION OWNS THE PLAYER (owner, 2026-11-24 — the handover
    // round): the page binds the session to the app, installs the URL
    // resolver, and from here the session builds and rebuilds the player
    // itself (pick / failover / the window's own steps all land there).
    // The page closing no longer releases anything — unless the match
    // was handed to the platform window, the session ends with the page;
    // handed over, it lives on in LiveWindowActivity.
    DisposableEffect(Unit) {
        LiveSession.bind(context) { s -> resolveLiveUrl(s, context) }
        onDispose { LiveSession.close() }
    }
    // A new channel starts with a clean view: no leftover pinch.
    LaunchedEffect(selectedIdx) {
        zoomScale = 1f
        panX = 0f
        panY = 0f
    }

    // A channel that buffers before its first frame for too long is a failed channel.
    LaunchedEffect(selectedIdx, buffering, readyForSelection) {
        if (selectedIdx != null && buffering && !readyForSelection) {
            delay(15_000)
            if (buffering && !readyForSelection && selectedIdx != null) advanceAfterFailure()
        }
    }

    // The progress line, the controls' clock and the DVR measurement, twice a
    // second while a channel is chosen. Seekability is MEASURED here: a live
    // stream whose window is longer than a few seconds can be scrubbed; one
    // with no window reports no duration and stays plain live.
    LaunchedEffect(player) { liveEdgeDone = false }
    LaunchedEffect(selectedIdx) {
        while (true) {
            val p = playerState.value
            if (p != null) {
                val d = p.duration
                val pos = p.currentPosition.coerceAtLeast(0L)
                seekable = presetServers == null && d != C.TIME_UNSET && d > 20_000
                durationMs = if (d != C.TIME_UNSET && d > 0) d else 0L
                positionMs = pos
                // START ON THE LIVE EDGE (owner, 2026-11-23): the moment a
                // window first measures seekable, jump to its live end, once
                // per player. Playback used to begin at the window's start —
                // minutes behind — and wear the Preview Mode label from the
                // first second; now Preview means the viewer really sought
                // back, and only then.
                // A recording never takes this jump (owner, 2026-11-25):
                // the live edge is a live idea, and a highlight starts at
                // its beginning. The highlights list is read live here —
                // the feed can land after this loop starts.
                val vodNow = status == "finished" ||
                    (feedState.feed?.highlights?.any { it.links == curLinks } == true)
                if (seekable && !liveEdgeDone && durationMs > 0 && !vodNow) {
                    liveEdgeDone = true
                    // To the window's END, not the player's default position
                    // (owner's phone test, 2026-11-23): on these streams the
                    // default position is NOT the live edge — playback stayed
                    // in Preview Mode from the first second and Go Live,
                    // which sought to the same default, never arrived in one
                    // tap. The end of the seekable window IS the live edge,
                    // the same number behindMs is measured against.
                    runCatching { p.seekTo(durationMs) }
                }
                behindMs = if (seekable && durationMs > 0) (durationMs - pos).coerceAtLeast(0L) else 0L
                progress = when {
                    scrubbing -> scrubFrac
                    // Live TV is display-only: its line sits at the live end
                    // whatever duration the stream reports (owner, 2026-11-23).
                    presetServers != null -> 1f
                    durationMs > 0 -> (pos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    else -> 1f
                }
            } else {
                progress = if (scrubbing) scrubFrac else 1f
            }
            delay(500)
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
    // The window is asked for at the PICTURE's shape, not a hard 16:9 (owner,
    // 2026-11-23): videoAspect is measured from the stream itself.
    val liveAspectRef = rememberUpdatedState(videoAspect)
    DisposableEffect(player) {
        val p = player
        if (p == null) return@DisposableEffect onDispose { }
        val ctrl = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = p.isPlaying
            override val aspect: Float get() = liveAspectRef.value
            override val started: Boolean get() = true
            override val wantsToPlay: Boolean get() = p.playWhenReady
            override fun playPause() { if (p.isPlaying) p.pause() else p.play() }
            override fun nudge(ms: Long) { p.seekTo((p.currentPosition + ms).coerceAtLeast(0L)) }
        }
        Pip.Frontmost.fullscreen = ctrl
        onDispose { if (Pip.Frontmost.fullscreen === ctrl) Pip.Frontmost.fullscreen = null }
    }

    // ---- the 2026-11-19 control set (owner's redesign): lock, mute, fit,
    // quality the source app's way, volume/brightness gestures, the coach ----
    var locked by remember { mutableStateOf(false) }
    var fitMode by remember { mutableStateOf(0) } // 0 Fit, 1 Zoom, 2 Stretch
    // The resize button speaks (owner, 2026-11-23): a tap cycled Fit, Zoom,
    // Stretch in silence and the viewer could not tell which one was on.
    // The new mode's name floats at the centre for a moment, then goes.
    var fitLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(fitLabel) {
        if (fitLabel != null) {
            delay(1300)
            fitLabel = null
        }
    }
    var settingsOpen by remember { mutableStateOf(false) }
    var gestureLabel by remember { mutableStateOf<String?>(null) }
    var gestureValue by remember { mutableStateOf(0f) }
    // A fit change starts the picture framing over — pinch zoom resets with it.
    LaunchedEffect(fitMode) {
        zoomScale = 1f
        panX = 0f
        panY = 0f
    }
    var sessionStart by remember { mutableStateOf(0L) }
    var favTick by remember { mutableStateOf(0) }
    val coachPrefs = remember { context.getSharedPreferences("live_player", Context.MODE_PRIVATE) }
    // A fresh key for the animated coach (owner, 2026-11-23): whoever saw the
    // old text list still meets the real demonstration once.
    var coachSeen by remember { mutableStateOf(coachPrefs.getBoolean("coach2_seen", false)) }
    var liveCoachStep by remember { mutableIntStateOf(if (coachSeen) -1 else 0) }
    LaunchedEffect(now) { if (sessionStart == 0L) sessionStart = now }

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

    // THE MINI WINDOW (owner, 2026-11-22): the PiP button and Back shrink the
    // picture into a small floating window INSIDE the app — the page below
    // stays alive and browsable, the app never leaves. The SYSTEM floating
    // window is only for the phone's Home button (MainActivity's
    // onUserLeaveHint, through the Frontmost door above). The 1.2.61 build
    // sent Back straight into the system window — the app vanished and the
    // sound kept playing over the home screen; that is exactly what he
    // rejected, and it is gone.
    var mini by remember { mutableStateOf(false) }
    var miniControls by remember { mutableStateOf(true) }
    var miniDragX by remember { mutableStateOf<Float?>(null) }
    var miniDragY by remember { mutableStateOf<Float?>(null) }

    /** The last step out: stop the player first, so no sound outlives the page. */
    fun exitPlayer() {
        playerState.value?.let { runCatching { it.stop() } }
        onBack()
    }

    // THE BACK RULE (owner, 2026-11-22): full screen steps down to the small
    // picture; the small picture steps down to the in-app mini window; the
    // mini window's Back leaves the page — player stopped, no background
    // sound. The on-screen arrow runs this same rule.
    // AT THE ROOT (2026-11-23) the handler stands down while the window is
    // mini: the window then floats over other pages, and Back belongs to the
    // page underneath (the hub's Back takes the viewer Home with the match
    // still playing — the owner's 1.2.62 complaint was the window DYING on
    // that walk). The mini window's own close button still closes it, stopped.
    // ONE WINDOW (owner, 2026-11-24): the step down from the small player
    // floats THIS activity into the platform's window — the very window
    // Home gives outside the app, because the player is its own activity
    // now (LiveActivity, the film watch page's shape). If the platform
    // refuses, or the phone has no platform window at all, the drawn mini
    // is the fallback — the only place it still exists.
    fun stepDownToWindow() {
        val act = activity
        if (act == null || !WatchWindow.platformWindow(act) || !Pip.enter(act, videoAspect)) {
            mini = true
        } else {
            // Back is "into the app", not "out of it" (owner, 2026-11-24,
            // his 1.2.67 test): a page last expanded from a window over
            // the launcher has the launcher under it, so the float landed
            // outside the app and the in-app behaviour never came back.
            // The film watch page restores home under its window on this
            // same step (Watch.homeToFront); Live does the same now.
            // Home's own float never comes through here.
            LiveHost.homeToFront(act)
        }
    }

    fun handleBack() {
        when {
            fullscreen -> fullscreen = false
            mini -> exitPlayer()
            selectedIdx != null && !playError -> stepDownToWindow()
            else -> exitPlayer()
        }
    }
    BackHandler(enabled = !mini) { handleBack() }

    val inPip = Pip.active
    // Coming back from the system window means coming back to the PLAYER
    // (owner, 2026-11-23): the mini flag used to survive the whole PiP
    // round-trip, so a match shrunk to the in-app mini, floated out with
    // Home and tapped back in landed as the little mini window floating
    // over Home - not as the player he asked to return to. The window
    // closing back into the app clears the mini; the player page returns.
    val wasInPip = remember { mutableStateOf(false) }
    LaunchedEffect(inPip) {
        if (inPip) {
            wasInPip.value = true
            // SHEETS DO NOT RIDE INTO THE WINDOW (owner, 2026-11-26, his
            // 1.2.70 test): the Select Track sheet was open when Home
            // floated the match, and the window showed the SHEET — its
            // title, tabs and all — instead of the clean picture the one
            // window is allowed to carry. A sheet or picker open at the
            // float closes as the window takes over; both are still
            // there to open again when the player comes back.
            settingsOpen = false
            pickerOpen = false
        } else if (wasInPip.value) {
            wasInPip.value = false
            mini = false
        }
    }
    // The floating window's controls rest after a moment, as the film
    // window's do; a tap on the window calls them back.
    LaunchedEffect(mini, miniControls) {
        if (mini && miniControls) {
            delay(2600)
            miniControls = false
        }
    }
    // While the system window is up, keep its middle button honest: it shows
    // pause while the match plays and play while it waits (Pip.update talks
    // to whichever activity IS the window and no-ops otherwise).
    LaunchedEffect(isPlaying, inPip) {
        if (inPip) Pip.update(videoAspect, isPlaying)
    }
    val selectedServer = servers?.getOrNull(selectedIdx ?: -1)

    @Composable
    fun VideoArea(modifier: Modifier) {
        BoxWithConstraints(
            modifier.background(Color.Black)
                .onSizeChanged { boxW = it.width; boxH = it.height },
        ) {
            // Fit / Zoom / Stretch (owner, 2026-11-19): the surface scales from
            // the video's own aspect into this box — Fit keeps it whole, Zoom
            // fills and crops, Stretch fills both axes exactly.
            val cAspect = (maxWidth.value / maxHeight.value).takeIf { it > 0f } ?: (16f / 9f)
            val fitW = if (videoAspect >= cAspect) 1f else videoAspect / cAspect
            val fitH = if (videoAspect >= cAspect) cAspect / videoAspect else 1f
            val zoomS = maxOf(1f / fitW, 1f / fitH)
            // THE PICTURE IS FITTED, NOT JUST SCALED (owner, 2026-11-24,
            // his 1.2.65 test): the surface used to fill the whole stage
            // with the fit left as a graphics scale of 1 in Fit mode, so
            // in a tall full-screen stage the video rendered in its own
            // strip at the TOP and the rest of the stage stood black.
            // The film player fits the surface itself (FittedPicture);
            // now Live does the same - the surface gets the fitted size
            // and sits centred, Zoom scales that fitted picture up to
            // cover, Stretch takes the whole stage.
            val fitScale = if (fitMode == 1) zoomS else 1f
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { sv -> attachLiveSurface(sv) }
                },
                onRelease = { sv -> detachLiveSurface(sv) },
                update = { sv ->
                    if (liveAttachedSurface() !== sv) attachLiveSurface(sv)
                },
                modifier = (if (fitMode == 2) Modifier.fillMaxSize()
                    else Modifier.align(Alignment.Center).size(maxWidth * fitW, maxHeight * fitH))
                    .graphicsLayer(
                    scaleX = fitScale * zoomScale,
                    scaleY = fitScale * zoomScale,
                    translationX = panX,
                    translationY = panY,
                ).onGloballyPositioned { c ->
                    // The picture reports its own bounds, exactly as the film
                    // player's does (PlayerScreen): the floating window grows
                    // out of the picture, not out of the whole page. Live
                    // never reported them, so its window shrank the page.
                    val o = c.boundsInWindow()
                    if (o.width > 1f && o.height > 1f) {
                        Pip.sourceRect = android.graphics.Rect(
                            o.left.toInt(), o.top.toInt(), o.right.toInt(), o.bottom.toInt(),
                        )
                    }
                },
            )
            // ONE GESTURE LAYER (owner, 2026-11-23 — his 1.2.62 test: the
            // controls vanished and a tap did NOT bring them back). The old
            // stack — a tap detector under a drag detector under pinch and
            // hold detectors, four pointerInput blocks deep — let the blocks
            // eat each other's events, and a plain tap could die inside a
            // drag detector that never reported it. Everything the picture
            // answers to now runs in this ONE state machine, so a tap is
            // always a tap:
            //   tap             → show/hide the controls (mini: grow back)
            //   vertical drag   → brightness (left half) / volume (right)
            //   horizontal drag → seek (Sports, while the stream can seek)
            //   drag zoomed / two fingers → pan / pinch (Sports only)
            //   hold still      → 2x speed until the finger lifts (Sports)
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (Pip.active) return@awaitEachGesture
                        if (locked) {
                            // Swallow the whole touch — a locked player
                            // answers nothing, not even a tap.
                            while (true) {
                                val e = awaitPointerEvent()
                                if (e.changes.none { it.pressed }) break
                            }
                            return@awaitEachGesture
                        }
                        if (mini) {
                            // THE WINDOW'S OWN TOUCH (the film window's
                            // recipe): a tap calls the window's controls up;
                            // drags belong to the window frame, which moves
                            // the window - no slide, seek or hold is read here.
                            var upX = down.position.x
                            var upY = down.position.y
                            while (true) {
                                val e = awaitPointerEvent()
                                val ch = e.changes.firstOrNull { it.id == down.id }
                                    ?: e.changes.firstOrNull()
                                if (ch != null) {
                                    upX = ch.position.x
                                    upY = ch.position.y
                                }
                                if (e.changes.none { it.pressed }) break
                            }
                            val mdx = upX - down.position.x
                            val mdy = upY - down.position.y
                            val slopPx = viewConfiguration.touchSlop
                            if (mdx * mdx + mdy * mdy < 4f * slopPx * slopPx) {
                                miniControls = true
                            }
                            return@awaitEachGesture
                        }
                        val sports = sportsRef.value
                        var mode = 0 // 0 undecided · 1 vol/bright · 2 seek · 3 pan · 4 pinch · 5 hold
                        var isVolume = false
                        var startFrac = 0f
                        var seekStartFrac = 0f
                        var lastX = down.position.x
                        var lastY = down.position.y
                        var pinchDist = 0f
                        var pinchMid = Offset.Zero
                        var holdFired = false
                        var endTime = down.uptimeMillis
                        val slop = viewConfiguration.touchSlop
                        try {
                            while (true) {
                                val event = withTimeoutOrNull(50L) { awaitPointerEvent() }
                                if (event == null) {
                                    // A still finger, Sports only: hold-to-speed.
                                    if (sports && mode == 0 && !holdFired &&
                                        android.os.SystemClock.uptimeMillis() - down.uptimeMillis >=
                                        viewConfiguration.longPressTimeoutMillis
                                    ) {
                                        holdFired = true
                                        mode = 5
                                        playerState.value?.setPlaybackSpeed(2f)
                                    }
                                    continue
                                }
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    endTime = event.changes.firstOrNull()?.uptimeMillis ?: endTime
                                    break
                                }
                                if (pressed.size >= 2) {
                                    // Two fingers: pinch (Sports). Any one-finger
                                    // business is cancelled, never half-applied.
                                    if (mode == 2) scrubbing = false
                                    if (mode == 1) gestureLabel = null
                                    if (holdFired) {
                                        playerState.value?.setPlaybackSpeed(speedRef.value)
                                        holdFired = false
                                    }
                                    mode = 4
                                    if (sports) {
                                        val a = pressed[0]
                                        val b = pressed[1]
                                        val dist = (a.position - b.position).getDistance()
                                        val mid = (a.position + b.position) / 2f
                                        if (pinchDist > 0f) {
                                            zoomScale = (zoomScale * (dist / pinchDist)).coerceIn(1f, 4f)
                                            if (zoomScale <= 1.01f) {
                                                panX = 0f
                                                panY = 0f
                                            } else {
                                                panX += mid.x - pinchMid.x
                                                panY += mid.y - pinchMid.y
                                                clampPan()
                                            }
                                        }
                                        pinchDist = dist
                                        pinchMid = mid
                                        pinchActive = true
                                    }
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                    continue
                                }
                                val ch = pressed[0]
                                if (mode == 4) {
                                    // The pinch ended with one finger left: it pans.
                                    mode = if (sports && zoomScale > 1.01f) 3 else 0
                                    lastX = ch.position.x
                                    lastY = ch.position.y
                                    pinchDist = 0f
                                    pinchActive = false
                                    continue
                                }
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                if (mode == 0) {
                                    if (kotlin.math.abs(dx) > slop || kotlin.math.abs(dy) > slop) {
                                        mode = when {
                                            sports && zoomScale > 1.01f -> 3
                                            sports && seekable &&
                                                kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.25f -> {
                                                seekStartFrac = if (durationMs > 0) {
                                                    positionMs.toFloat() / durationMs.toFloat()
                                                } else 0f
                                                scrubbing = true
                                                2
                                            }
                                            else -> {
                                                isVolume = down.position.x > size.width / 2
                                                startFrac = if (isVolume) {
                                                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                                    am.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
                                                } else {
                                                    activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
                                                }
                                                gestureLabel = if (isVolume) "Volume" else "Brightness"
                                                gestureValue = startFrac
                                                1
                                            }
                                        }
                                        lastX = ch.position.x
                                        lastY = ch.position.y
                                    }
                                }
                                when (mode) {
                                    1 -> {
                                        val frac = (startFrac - dy / (size.height * 0.55f)).coerceIn(0f, 1f)
                                        gestureValue = frac
                                        if (isVolume) {
                                            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                            am.setStreamVolume(AudioManager.STREAM_MUSIC, (frac * max).roundToInt(), 0)
                                        } else {
                                            activity?.let { a ->
                                                val attrs = a.window.attributes
                                                attrs.screenBrightness = frac
                                                a.window.attributes = attrs
                                            }
                                        }
                                        ch.consume()
                                    }
                                    2 -> {
                                        scrubFrac = (seekStartFrac + dx / size.width).coerceIn(0f, 1f)
                                        ch.consume()
                                    }
                                    3 -> {
                                        panX += ch.position.x - lastX
                                        panY += ch.position.y - lastY
                                        lastX = ch.position.x
                                        lastY = ch.position.y
                                        clampPan()
                                        ch.consume()
                                    }
                                }
                            }
                        } finally {
                            pinchActive = false
                            if (holdFired) playerState.value?.setPlaybackSpeed(speedRef.value)
                            if (mode == 2 && scrubbing) {
                                playerState.value?.seekTo((scrubFrac * durationMs).toLong())
                            }
                            if (scrubbing) scrubbing = false
                            if (gestureLabel != null) gestureLabel = null
                        }
                        // A tap: never moved, never held. (Reached only when the
                        // gesture ended with every finger up.)
                        if (mode == 0 &&
                            endTime - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                        ) {
                            if (mini) mini = false else controlsVisible = !controlsVisible
                        }
                    }
                },
            )

            // The gesture readout, centre picture, while a drag is alive.
            if (gestureLabel != null) {
                Column(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (gestureLabel == "Volume") IconMute(21.dp, Color.White, muted = gestureValue <= 0.01f)
                    else IconBrightness(20.dp, Color.White)
                    Spacer(Modifier.height(6.dp))
                    Text("${(gestureValue * 100).roundToInt()}%", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(90.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
                        // All white (owner, 2026-11-23): the volume and
                        // brightness readout is a white preview, no red.
                        Box(Modifier.fillMaxWidth(gestureValue).height(3.dp).background(Color.White))
                    }
                }
            }


            // The viewport preview while zoomed: the whole frame as a faint
            // box, the part on screen as the red window inside it.
            if (zoomScale > 1.01f && (pinchActive || controlsVisible) && !inPip) {
                val z = zoomScale
                val fracW = 1f / z
                val fracH = 1f / z
                val leftFrac = ((z - 1f) / 2f - if (boxW > 0) panX / boxW else 0f) / z
                val topFrac = ((z - 1f) / 2f - if (boxH > 0) panY / boxH else 0f) / z
                Canvas(
                    Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 76.dp)
                        .size(86.dp, 50.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    drawRect(
                        Color.White.copy(alpha = 0.5f),
                        topLeft = Offset(size.width * 0.06f, size.height * 0.06f),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.88f, size.height * 0.88f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
                    )
                    drawRect(
                        MhRed,
                        topLeft = Offset(
                            size.width * (0.06f + 0.88f * leftFrac.coerceIn(0f, 1f - fracW)),
                            size.height * (0.06f + 0.88f * topFrac.coerceIn(0f, 1f - fracH)),
                        ),
                        size = androidx.compose.ui.geometry.Size(size.width * 0.88f * fracW, size.height * 0.88f * fracH),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f),
                    )
                }
            }

            // The scrub readout while the red line is being dragged.
            if (scrubbing && durationMs > 0) {
                val scrubPos = (scrubFrac * durationMs).toLong()
                Column(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(liveClock(scrubPos), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (isVod) "of " + liveClock(durationMs)
                        else "-" + liveClock(durationMs - scrubPos) + " behind live",
                        color = MhTextSecondary, fontSize = 11.sp,
                    )
                }
            }

            // Preview Mode has NO standing label any more (owner, 2026-11-23):
            // the pill sat on the picture permanently, controls or no
            // controls, and ruined the match. Being behind is now told inside
            // the controls alone — the "-mm:ss" at the bar's left and the
            // Go Live button above the button row — and nowhere else.

            // Buffering is always honest, controls or no controls. (Offline
            // the glitch screen speaks instead — no spinner over the bars.)
            if ((buffering || (selectedIdx != null && resolvedUrl == null)) && !playError && online) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(38.dp), strokeWidth = 3.dp)
                    if (switching) {
                        Spacer(Modifier.height(10.dp))
                        Text("Switching channel…", color = Color.White, fontSize = 12.5.sp)
                    }
                }
            }

            // The resize mode's name, centre screen, briefly (owner,
            // 2026-11-23): Fit, Zoom or Stretch — whichever the tap landed on.
            if (fitLabel != null && !inPip) {
                Box(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(fitLabel!!, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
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

            // CHANNELS THAT COULD NOT PLAY — the glitch screen, not plain
            // text (owner, 2026-11-23, his own suggestion: "সেম টু সেম এরকম
            // করে দিলে ভালো হয়"). No auto-retry here: every server has
            // already had its turn through the failover; Retry is the
            // viewer's call, and Sports keeps its Channels button (TV picks
            // its channels from the grid under the player instead).
            if (playError && !mini) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    NoInternetGlitch(
                        Modifier.fillMaxSize(),
                        title = "COULD NOT PLAY",
                        sub = "these channels could not play",
                        hint = "Your connection may be slow, or the channels are down right now.",
                        secondaryLabel = if (presetServers == null) "Channels" else null,
                        onSecondary = if (presetServers == null) ({ pickerOpen = true }) else null,
                        autoRetry = false,
                    ) {
                        playError = false
                        triedState.value = mutableSetOf()
                        reloadTick++
                    }
                }
            }

            // NO INTERNET over the picture (owner, 2026-11-22, the Bongo
            // screen): the connection dropped mid-play — the colour bars take
            // the picture, and the same channel resumes on its own the moment
            // the phone is back online (the retry lives in the online effect).
            if (!online && selectedIdx != null && !inPip && !mini) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    NoInternetGlitch(Modifier.fillMaxSize()) { }
                }
            }

            // A MATCH WHOSE CHANNELS NEVER ARRIVED (owner, 2026-11-23):
            // entering a match with no connection used to strand the viewer
            // on a black picture over a line of grey text — the overlay above
            // needs a chosen channel, and offline at the door there is none.
            // The failed load takes the picture itself, glitch and all, and
            // its own retry keeps asking for the channels.
            if (loadFailed && presetServers == null && selectedIdx == null && !inPip && !mini) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    NoInternetGlitch(
                        Modifier.fillMaxSize(),
                        title = if (online) "COULD NOT LOAD" else "NO INTERNET",
                        sub = if (online) "the channels could not be loaded" else "plays again when the phone is back online",
                        hint = if (online) {
                            "The app will keep retrying on its own."
                        } else {
                            "Please check your connection. The app will keep retrying on its own."
                        },
                    ) { reloadTick++ }
                }
            }

            // The mini window's own chrome: grow back, or close for good.
            if (mini && !inPip) {
                if (buffering) {
                    CircularProgressIndicator(
                        color = Color.White, modifier = Modifier.size(18.dp).align(Alignment.Center), strokeWidth = 2.dp,
                    )
                }
                if (miniControls) {
                    // THE FILM WINDOW'S OWN CHROME - Stages.FloatingActions
                    // itself, not a copy drawn to look like it (owner,
                    // 2026-11-24). The very composable the Movie/Series
                    // floating window renders - its 20% scrim, its three
                    // round controls, expand top-left, close top-right -
                    // fed here with Live's own player.
                    FloatingActions(
                        playing = isPlaying,
                        onBack10 = { nudgeLive(-10_000L) },
                        onToggle = { togglePlay() },
                        onForward10 = { nudgeLive(10_000L) },
                        onExpand = { mini = false },
                        onClose = { exitPlayer() },
                    )
                }
                // A hairline of progress, as the film window draws - a
                // seekable stream only; a plain live edge has no fraction.
                if (seekable && durationMs > 0) {
                    val f = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    Box(
                        Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(MhRed))
                    }
                }
            }

            // Locked: nothing on the picture but the way back out of the lock.
            if (locked && !inPip) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp).clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { locked = false }.padding(9.dp),
                ) { LiveIconLock(18.dp, Color.White) }
            }

            // The controls: on the picture, gone on their own. Their layout is
            // CricZ's own, measured from its APK (owner, 2026-11-23): ONE even
            // film (#6E000000 — its controller's own background) over the whole
            // picture, never a separate dark band behind the top row; on top
            // Back · title · Mute · Lock as 30dp buttons with the title at
            // 16sp; at the bottom the centred button row over the timer bar.
            if (controlsVisible && !inPip && !locked && !mini && status != "upcoming") {
                Box(Modifier.fillMaxSize().background(Color(0x6E000000)))
                // top row
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth()
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(30.dp).clickable { handleBack() },
                        contentAlignment = Alignment.Center,
                    ) { LiveIconBack(23.dp, Color.White) }
                    Spacer(Modifier.width(17.dp))
                    Text(
                        curTitle, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier.size(30.dp).clickable {
                            val nowMuted = !muted
                            muted = nowMuted
                            player?.volume = if (nowMuted) 0f else 1f
                        },
                        contentAlignment = Alignment.Center,
                    ) { if (muted) LiveIconVolumeOff(23.dp, Color.White) else LiveIconVolumeUp(23.dp, Color.White) }
                    Spacer(Modifier.width(5.dp))
                    Box(
                        Modifier.size(30.dp).clickable {
                            locked = true
                            controlsVisible = false
                        },
                        contentAlignment = Alignment.Center,
                    ) { LiveIconUnlock(23.dp, Color.White) }
                }
                // The bottom block — CricZ's own layout, measured from its
                // APK (owner, 2026-11-23): the button row is a CENTRED cluster
                // (its bottom_controller gravity is CENTER — the earlier
                // SpaceBetween reading came from screenshots and was wrong),
                // every button 30dp with a 5dp margin, in its order — Resize
                // (cycles directly, no pop-up), PiP, Rewind, Play/Pause,
                // Fast-forward, Settings (Select Track), Fullscreen. Live TV
                // swaps the two skips for Previous / Next CHANNEL (it gets no
                // seek, ever). Under the row, the timer bar the same way:
                // position at its left, duration at its right, 14sp bold
                // #BEBEBE, the bar's touch strip 26dp tall.
                Column(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .padding(horizontal = 5.dp).padding(bottom = 3.dp),
                ) {
                    // One tap back to Live from Preview (owner, 2026-11-19).
                    if (previewMode) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(MhRed)
                                    .clickable {
                                        // One tap, all the way to the live edge:
                                        // the window's end (see the start seek).
                                        val p = player
                                        val d = p?.duration ?: C.TIME_UNSET
                                        if (p != null && d != C.TIME_UNSET && d > 0) {
                                            runCatching { p.seekTo(d) }
                                        } else {
                                            runCatching { p?.seekToDefaultPosition() }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text("Go Live", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        // Resize — cycles Fit, Zoom, Stretch in place, and
                        // names the mode it landed on (owner, 2026-11-23).
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(30.dp)
                                .clickable {
                                    fitMode = (fitMode + 1) % 3
                                    fitLabel = listOf("Fit", "Zoom", "Stretch")[fitMode]
                                },
                            contentAlignment = Alignment.Center,
                        ) { LiveIconResize(23.dp, Color.White) }
                        // The mini window — in-app, never the system window.
                        // From fullscreen it steps down first (owner,
                        // 2026-11-23): mini was set while the fullscreen
                        // layout still won, so the tap looked dead on TV and
                        // painted mini chrome over the fullscreen picture on
                        // Sports.
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(30.dp)
                                .clickable {
                                    if (fullscreen) fullscreen = false
                                    stepDownToWindow()
                                },
                            contentAlignment = Alignment.Center,
                        ) { LiveIconPip(23.dp, Color.White) }
                        if (presetServers != null) {
                            // Live TV: Previous channel.
                            val idx = tvChannels.indexOfFirst { it.sid == tvCurrentSid }
                            Box(
                                Modifier.padding(horizontal = 5.dp).size(30.dp)
                                    .clickable(enabled = tvChannels.size > 1 && idx >= 0) {
                                        val prev = tvChannels[(idx - 1 + tvChannels.size) % tvChannels.size]
                                        onTvPick(TvPlayTarget(prev, tvSourceLabel, tvChannels, tvCatNames))
                                    },
                                contentAlignment = Alignment.Center,
                            ) { LiveIconPrev(23.dp, Color.White) }
                        } else {
                            Box(
                                Modifier.padding(horizontal = 5.dp).size(30.dp)
                                    .clickable(enabled = seekable) {
                                        player?.let { it.seekTo((it.currentPosition - 10_000).coerceAtLeast(0L)) }
                                    }.alpha(if (seekable) 1f else 0.35f),
                                contentAlignment = Alignment.Center,
                            ) { LiveIconRew(23.dp, Color.White) }
                        }
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(30.dp)
                                .clickable { player?.let { if (it.isPlaying) it.pause() else it.play() } },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isPlaying) LiveIconPause(25.dp, Color.White) else LiveIconPlay(25.dp, Color.White)
                        }
                        if (presetServers != null) {
                            // Live TV: Next channel.
                            val idx = tvChannels.indexOfFirst { it.sid == tvCurrentSid }
                            Box(
                                Modifier.padding(horizontal = 5.dp).size(30.dp)
                                    .clickable(enabled = tvChannels.size > 1 && idx >= 0) {
                                        val next = tvChannels[(idx + 1) % tvChannels.size]
                                        onTvPick(TvPlayTarget(next, tvSourceLabel, tvChannels, tvCatNames))
                                    },
                                contentAlignment = Alignment.Center,
                            ) { LiveIconNext(23.dp, Color.White) }
                        } else {
                            // Forward skip at the live edge: visible but DISABLED
                            // (owner, 2026-11-19) — there is nothing ahead of live.
                            val fwdEnabled = seekable && behindMs > 5_000
                            Box(
                                Modifier.padding(horizontal = 5.dp).size(30.dp)
                                    .clickable(enabled = fwdEnabled) {
                                        player?.let { it.seekTo((it.currentPosition + 10_000).coerceAtLeast(0L)) }
                                    }.alpha(if (fwdEnabled) 1f else 0.35f),
                                contentAlignment = Alignment.Center,
                            ) { LiveIconFfwd(23.dp, Color.White) }
                        }
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(30.dp)
                                .clickable { settingsOpen = true },
                            contentAlignment = Alignment.Center,
                        ) { LiveIconSettings(23.dp, Color.White) }
                        Box(
                            Modifier.padding(horizontal = 5.dp).size(30.dp)
                                .clickable { fullscreen = !fullscreen },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (fullscreen) LiveIconFullscreenExit(23.dp, Color.White) else LiveIconFullscreen(23.dp, Color.White)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The timer bar's own texts (CricZ, measured): 14sp
                        // bold, #BEBEBE, position at the left of the bar and
                        // duration at its right.
                        if (seekable && durationMs > 0) {
                            // The source app's own numbers: where you are, of
                            // how much window there is (04:01 / 05:00).
                            Text(
                                liveClock(if (scrubbing) (scrubFrac * durationMs).toLong() else positionMs),
                                color = Color(0xFFBEBEBE), fontSize = 14.sp, fontWeight = FontWeight.Bold, softWrap = false,
                            )
                        } else if (isVod) {
                            Text("Replay", color = MhTextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold, softWrap = false)
                        } else if (status == "live") {
                            if (previewMode) {
                                Text(
                                    "-" + liveClock(behindMs), color = Color(0xFFBEBEBE),
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold, softWrap = false,
                                )
                            } else {
                                Text("Live", color = MhRed, fontSize = 14.sp, fontWeight = FontWeight.Black, softWrap = false)
                            }
                        } else {
                            Text("Replay", color = MhTextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold, softWrap = false)
                        }
                        Spacer(Modifier.width(10.dp))
                        // The WHITE progress line with its round knob (owner,
                        // 2026-11-22 — white like the source's screenshots).
                        // Its touch strip is the source's own 26dp (owner,
                        // 2026-11-23: at 14dp the line was barely scrub-able,
                        // and a drag on the picture changed the volume
                        // instead — the picture now seeks on a flat drag too).
                        // On a seekable sports stream the line can be dragged
                        // and tapped; on Live TV the line is display-only and
                        // sits pinned at the live end, always (owner,
                        // 2026-11-23: a TV stream that reports a duration drew
                        // the knob mid-line, looking draggable and behind).
                        val displayFrac = when {
                            scrubbing -> scrubFrac
                            presetServers != null -> 1f
                            else -> progress
                        }
                        BoxWithConstraints(Modifier.weight(1f).height(26.dp)) {
                            Box(
                                Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f)),
                            ) {
                                Box(Modifier.fillMaxWidth(displayFrac).height(4.dp).background(Color.White))
                            }
                            Box(
                                Modifier.align(Alignment.CenterStart)
                                    .offset(x = (maxWidth * displayFrac - 7.dp).coerceIn(0.dp, (maxWidth - 13.dp).coerceAtLeast(0.dp)))
                                    .size(13.dp).clip(CircleShape).background(Color.White),
                            )
                            if (seekable) {
                                Box(
                                    Modifier.fillMaxSize().pointerInput(durationMs) {
                                        detectTapGestures { off ->
                                            val f = (off.x / size.width).coerceIn(0f, 1f)
                                            playerState.value?.seekTo((f * durationMs).toLong())
                                        }
                                    },
                                )
                                Box(
                                    Modifier.fillMaxSize().pointerInput(durationMs) {
                                        detectDragGestures(
                                            onDragStart = { off ->
                                                scrubbing = true
                                                scrubFrac = (off.x / size.width).coerceIn(0f, 1f)
                                            },
                                            onDrag = { change, _ ->
                                                scrubFrac = (change.position.x / size.width).coerceIn(0f, 1f)
                                            },
                                            onDragEnd = {
                                                playerState.value?.seekTo((scrubFrac * durationMs).toLong())
                                                scrubbing = false
                                            },
                                            onDragCancel = { scrubbing = false },
                                        )
                                    },
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when {
                                seekable && durationMs > 0 -> liveClock(durationMs)
                                status == "live" && !isVod && effStart > 0 -> liveClock(now - effStart)
                                sessionStart > 0 -> liveClock(now - sessionStart)
                                else -> ""
                            },
                            color = Color(0xFFBEBEBE), fontSize = 14.sp, fontWeight = FontWeight.Bold, softWrap = false,
                        )
                    }
                }
                if (fullscreen) {
                    // In full screen the channel chips ride on the picture, under the top bar.
                    // Sports only (owner, 2026-11-23): a TV channel's servers are
                    // never the viewer's business — it plays on its first server
                    // and fails over silently.
                    val list = servers.orEmpty()
                    if (presetServers == null && list.size > 1) {
                        LazyRow(
                            Modifier.align(Alignment.TopStart).fillMaxWidth().padding(top = 54.dp),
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

    // THE PICTURE'S CALL SITES (owner, 2026-11-25): until 1.2.64 the picture
    // was composed at three call sites - full screen, mini, and the page
    // column. The 1.2.65 round merged them into ONE overlay over the page
    // so mode switches stopped recreating the SurfaceView - and on the
    // owner's phone the whole page under that overlay stopped drawing
    // (header, chips and grid all black), while a clean emulator drew it
    // fully and every measured state on his phone read healthy. The three
    // call sites are back, in the 1.2.64 shape his phone drew fine; what
    // makes the old reload cost go away is that the session owns the
    // player now (LiveSession): a mode switch re-attaches the surface to
    // the new call site's view, and the stream itself plays on. In mini
    // mode the page under the window is not drawn at all (the window
    // floats over the app at the root, LiveHost) and the root draws no
    // background, so the app beneath stays visible around the window.
    BoxWithConstraints(Modifier.fillMaxSize().then(if (mini) Modifier else Modifier.background(MhBg))) {
        // The floating window is the OUTSIDE window's size on this phone
        // (Pip.windowSizeDp - the film window's own measure), so a match is
        // one shape inside the app and the same shape outside it. It used to
        // be a fixed 216dp wide: another size, another kind.
        val winDensity = LocalDensity.current
        val winConf = LocalConfiguration.current
        val (miniW, miniH) = Pip.windowSizeDp(videoAspect, winConf.screenWidthDp, winConf.screenHeightDp)
        val miniMaxX = with(winDensity) { (maxWidth - miniW.dp - 12.dp).toPx() }.coerceAtLeast(0f)
        val miniMaxY = with(winDensity) { (maxHeight - miniH.dp - bottomInset - 12.dp).toPx() }.coerceAtLeast(0f)
        // The page is composed whenever the window is not the little
        // floating one - NEVER gated on the picture's own flags (owner,
        // 2026-11-24, his 1.2.65 test: the restructure tied the page to
        // `!fullscreen && !inPip`, and on his phone the whole page under
        // the picture came up black - no channels, no cards - while in
        // 1.2.64, where the page stood on its own, it was fine). In full
        // screen and in the system window the picture covers the page
        // completely anyway; in the small player the page is the page.
        // THE PAGE'S OWN WITNESS (owner, 2026-11-24): his phone draws this
        // page black under the picture while a clean emulator draws it
        // fully, so the page reports its state home at open and once
        // settled - the flags and the measured sizes. See LiveDiag.
        val diagContext = context
        fun snap(phase: String) = dev.sourovstore.moviehouse.LiveDiag.report(
            diagContext,
            mapOf(
                "kind" to if (feedEvent != null) "sports" else "tv",
                "phase" to phase,
                "mini" to mini,
                "inPip" to Pip.active,
                "fs" to fullscreen,
                "hasEvent" to (feedEvent != null),
                "preset" to (presetServers != null),
                "servers" to (servers?.size ?: -1),
                "sel" to (selectedIdx ?: -1),
                "status" to status,
                "pageW" to with(winDensity) { maxWidth.toPx() }.toInt(),
                "pageH" to with(winDensity) { maxHeight.toPx() }.toInt(),
                "colH" to pageColH,
                "vidW" to boxW,
                "vidH" to boxH,
                "sibs" to tvChannels.size,
            ),
        )
        LaunchedEffect(Unit) {
            snap("open")
            delay(6000)
            snap("settled")
            delay(20000)
            snap("late")
        }
        // The moments the first witness could not see (owner, 2026-11-25):
        // his phone's open and settled reports are healthy, yet the page
        // still draws black under the picture - so the page also reports
        // the moment it comes back from the window and the moment it
        // leaves fullscreen, with the sibling count that gates the grid
        // below the picture.
        val diagWasInPip = remember { mutableStateOf(false) }
        LaunchedEffect(Pip.active) {
            if (Pip.active) {
                diagWasInPip.value = true
            } else if (diagWasInPip.value) {
                diagWasInPip.value = false
                snap("pipback")
            }
        }
        val diagWasFs = remember { mutableStateOf(false) }
        LaunchedEffect(fullscreen) {
            if (fullscreen) {
                diagWasFs.value = true
            } else if (diagWasFs.value) {
                diagWasFs.value = false
                snap("fsexit")
            }
        }
        if (!mini) {
        Column(Modifier.fillMaxSize().padding(top = topInset).onSizeChanged { pageColH = it.height }) {
            // The picture stands IN the page (owner, 2026-11-25): the
            // 1.2.65 restructure composed it once as an overlay sibling
            // over this column, and on the owner's phone everything under
            // that overlay stopped drawing - header, chips and grid, all
            // black - while the same page drew fully in 1.2.64, where the
            // picture was the column's first child. The session owns the
            // player now, so a mode switch only re-attaches the surface
            // to the new VideoArea; the stream is not loaded again. In
            // fullscreen and in the system window the root's own
            // VideoArea covers the page, so the column keeps the space
            // reserved with a spacer of the same shape.
            if (!fullscreen && !inPip) {
                VideoArea(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            } else {
                Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            }

            // Channel chips under the picture: switch mid-play without leaving
            // the page. SPORTS ONLY (owner, 2026-11-23): the TV player showed
            // this same "Server 1" row, and a TV channel is never the viewer's
            // to pick a server for — it starts on its first and fails over
            // silently (advanceAfterFailure).
            val list = servers.orEmpty()
            if (presetServers == null && list.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list.withIndex().toList(), key = { it.index }) { (i, s) ->
                        ChannelChip(s, i == selectedIdx) { pickChannel(i, manual = true) }
                    }
                }
            } else if (presetServers == null && status != "upcoming" && !loadFailed) {
                // (A failed load says nothing here — the glitch screen has
                // taken the picture, with its own words and Retry.)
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
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(17.dp), strokeWidth = 2.dp)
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
                        when {
                            // A recording's header (owner, 2026-11-25):
                            // no Live dot, no elapsed clock — it finished.
                            isVod -> Text("Event Finished", color = MhTextDim, fontSize = 12.sp)
                            status == "live" -> {
                                LiveDotText(13f)
                                Spacer(Modifier.height(2.dp))
                                Text(liveClock(now - effStart), color = MhTextSecondary, fontSize = 12.sp)
                            }
                            status == "upcoming" -> {
                                Text(liveTimeText(effStart), color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text(liveDateText(effStart), color = MhRed, fontSize = 11.5.sp)
                                Text(liveStartsInText(e, now), color = MhTextSecondary, fontSize = 11.sp)
                            }
                            else -> Text("Event Finished", color = MhTextDim, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    TeamFlag(e.teamBFlag, 36.dp, e.teamBName)
                    // The source app's own punctuation (owner, 2026-11-22):
                    // the two sides, then a "|" bar, then ITS share icon —
                    // the three-node Android share glyph, not our upload arrow.
                    Spacer(Modifier.width(14.dp))
                    Box(Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.3f)))
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clickable {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "$curTitle — watch it live on MovieHouse: " + LiveShareLink.urlFor(curLinks))
                            }
                            context.startActivity(Intent.createChooser(send, "Share"))
                        }.padding(6.dp),
                    ) { IconShareNodes(21.dp, Color.White) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.07f)))
            }

            // LIVE TV under the player (owner, 2026-11-22 — the reference
            // app's own page, mirrored): the playing channel's header first —
            // logo in a uniform rounded tile, its number, a "|" bar, its name
            // in bold with its category faint under it, and a heart to
            // favourite it. Then the source's categories as chips WITH
            // counts, then ALL the channels as a grid, four to a row, every
            // tile the same size and shape — never one channel per row.
            if (presetServers != null && tvChannels.isNotEmpty()) {
                val favs = remember(favTick) { tvFavKeys(context) }
                val curCh = tvChannels.firstOrNull { it.sid == tvCurrentSid }
                // The category starts on the PLAYING channel's own (owner,
                // 2026-11-23): the page opened on "All" every time, wherever
                // the channel lived. Afterwards it is the viewer's — and a
                // channel stepped to from another category takes it along, so
                // the grid below always holds the channel that is playing.
                var tvCat by remember { mutableStateOf(curCh?.cat.orEmpty()) }
                LaunchedEffect(tvCurrentSid) {
                    val c = tvChannels.firstOrNull { it.sid == tvCurrentSid }?.cat.orEmpty()
                    if (c.isNotBlank()) tvCat = c
                }
                Spacer(Modifier.height(12.dp))
                if (curCh != null) {
                    val num = tvChannels.indexOf(curCh) + 1
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TvLogoBox(curCh, Modifier.size(52.dp))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "%02d".format(num), color = Color.White,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold, softWrap = false,
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.width(1.dp).height(34.dp).background(Color.White.copy(alpha = 0.25f)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                curCh.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            val catName = curCh.cat?.takeIf { it.isNotBlank() }?.let { tvCatNames[it] ?: it }
                            if (catName != null) {
                                Text(
                                    catName.uppercase(), color = MhTextDim, fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                                )
                            }
                        }
                        if (curCh.sid == tvCurrentSid) {
                            LiveEq()
                            Spacer(Modifier.width(8.dp))
                        }
                        val favKey = "$tvSourceLabel:${curCh.sid}"
                        Box(
                            Modifier.clickable { tvFavToggle(context, favKey); favTick++ }.padding(6.dp),
                        ) {
                            IconHeart(21.dp, if (favKey in favs) MhRed else MhTextDim, filled = favKey in favs)
                        }
                    }
                }
                // Categories with counts — a tap filters the grid below.
                val tvCatCounts = tvChannels.groupingBy { it.cat.orEmpty() }.eachCount()
                if (tvCatCounts.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(listOf("") + tvCatCounts.keys.filter { it.isNotBlank() }.sortedByDescending { tvCatCounts[it] }, key = { it.ifBlank { "all" } }) { cat ->
                            val selected = tvCat == cat
                            val n = if (cat.isBlank()) tvChannels.size else (tvCatCounts[cat] ?: 0)
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (selected) MhRed else MhCard)
                                    .clickable { tvCat = cat }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (cat.isBlank()) "All" else (tvCatNames[cat] ?: cat),
                                    color = if (selected) Color.White else MhTextSecondary,
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, softWrap = false,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "$n",
                                    color = if (selected) Color.White else MhTextDim,
                                    fontSize = 11.5.sp, fontWeight = FontWeight.Bold, softWrap = false,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val shownTv = tvChannels.filter { tvCat.isBlank() || it.cat.orEmpty() == tvCat }
                // The grid opens ON the playing channel (owner, 2026-11-23):
                // it started at the top every time, so a channel picked from
                // the bottom of the list had to be hunted for on return.
                val tvGridState = rememberLazyGridState()
                LaunchedEffect(tvCurrentSid, tvCat) {
                    val list = tvChannels.filter { tvCat.isBlank() || it.cat.orEmpty() == tvCat }
                    val i = list.indexOfFirst { it.sid == tvCurrentSid }
                    if (i >= 0) tvGridState.scrollToItem(i)
                }
                LazyVerticalGrid(
                    state = tvGridState,
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    gridItems(shownTv, key = { it.sid }) { ch ->
                        TvGridCell(
                            ch = ch,
                            number = tvChannels.indexOf(ch) + 1,
                            current = ch.sid == tvCurrentSid,
                            fav = "$tvSourceLabel:${ch.sid}" in favs,
                        ) { onTvPick(TvPlayTarget(ch, tvSourceLabel, tvChannels, tvCatNames)) }
                    }
                    item { Spacer(Modifier.height(bottomInset + 8.dp)) }
                }
            }

            // The day's categories WITH their counts, under the picture — the
            // source app shows them under its small player too (owner,
            // 2026-11-22). A tap filters the matches below to that category.
            var moreCat by remember { mutableStateOf("") }
            if (presetServers == null) {
                val feedCats = feedState.feed?.events.orEmpty()
                    .groupingBy { it.category }.eachCount()
                if (feedCats.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(listOf("") + feedCats.keys.filter { it.isNotBlank() }.sortedByDescending { feedCats[it] }, key = { it.ifBlank { "all" } }) { cat ->
                            val selected = moreCat == cat
                            val n = if (cat.isBlank()) feedState.feed?.events?.size ?: 0 else (feedCats[cat] ?: 0)
                            Row(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (selected) MhRed else MhCard)
                                    .clickable { moreCat = cat }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (cat.isBlank()) "All" else cat,
                                    color = if (selected) Color.White else MhTextSecondary,
                                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold, softWrap = false,
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    "$n",
                                    color = if (selected) Color.White else MhTextDim,
                                    fontSize = 11.5.sp, fontWeight = FontWeight.Bold, softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            // More of the day, under the picture: another live one swaps in place
            // through its own picker; an upcoming one shows its start and its bell.
            // (Sports only — a TV channel's page has no other matches to offer.)
            val more = if (presetServers == null) {
                feedState.feed?.events.orEmpty().filter {
                    it.links.isNotBlank() && it.links != curLinks &&
                        (moreCat.isBlank() || it.category == moreCat)
                }
            } else {
                emptyList()
            }
            if (presetServers == null && more.isNotEmpty()) {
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
        // Fullscreen and the system window: the picture takes the whole
        // root, over the page (which keeps its space reserved under it).
        if (fullscreen || inPip) {
            VideoArea(Modifier.fillMaxSize())
        }
        // The drawn mini, only where no platform window can run: it
        // floats over the app at the root, draggable; the page under it
        // is not drawn at all, and this box takes no taps outside the
        // window, so the app beneath stays usable around it.
        if (mini) {
            Box(Modifier.fillMaxSize()) {
                VideoArea(
                    Modifier
                        .offset {
                            IntOffset(
                                (miniDragX ?: miniMaxX).coerceIn(0f, miniMaxX).roundToInt(),
                                (miniDragY ?: miniMaxY).coerceIn(0f, miniMaxY).roundToInt(),
                            )
                        }
                        .size(miniW.dp, miniH.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(miniMaxX, miniMaxY) {
                            detectDragGestures(
                                onDragStart = {
                                    if (miniDragX == null) miniDragX = miniMaxX
                                    if (miniDragY == null) miniDragY = miniMaxY
                                },
                            ) { change, drag ->
                                change.consume()
                                miniDragX = ((miniDragX ?: miniMaxX) + drag.x).coerceIn(0f, miniMaxX)
                                miniDragY = ((miniDragY ?: miniMaxY) + drag.y).coerceIn(0f, miniMaxY)
                            }
                        }
                )
            }
        }
        // The gesture coach lives INSIDE the picture (owner, 2026-11-23):
        // it used to overlay the whole screen, so the hand performed over
        // the page around the small player too. Bounded to the picture's own
        // bounds in every mode - the small picture when small, the full
        // screen when full screen.
        if (liveCoachStep >= 0 && !inPip && !mini) {
            Box(
                if (fullscreen) Modifier.fillMaxSize()
                else Modifier.align(Alignment.TopStart).padding(top = topInset)
                    .fillMaxWidth().aspectRatio(16f / 9f),
            ) {
                val tips = liveCoachTips(sports = presetServers == null)
                val tip = tips[liveCoachStep.coerceIn(0, tips.lastIndex)]
                CoachOverlayContent(
                    tip = tip,
                    step = liveCoachStep.coerceIn(0, tips.lastIndex),
                    total = tips.size,
                    progress = rememberCoachProgress(tip.gesture),
                ) {
                    if (liveCoachStep >= tips.lastIndex) {
                        coachPrefs.edit().putBoolean("coach2_seen", true).apply()
                        coachSeen = true
                        liveCoachStep = -1
                    } else {
                        liveCoachStep += 1
                    }
                }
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

    if (settingsOpen) {
        SelectTrackDialog(
            videoOptions = qualityOptions,
            videoKey = qualityKey,
            audioOptions = audioOptions,
            audioKey = audioKey,
            onApply = { vKey, aKey ->
                qualityKey = vKey
                audioKey = aKey
                player?.let {
                    applyQuality(it, vKey, qualityOptions)
                    applyAudio(it, aKey, audioOptions)
                }
                settingsOpen = false
            },
            speed = speed,
            showSpeed = presetServers == null,
            onSpeed = { s2 ->
                speed = s2
                player?.setPlaybackSpeed(s2)
            },
            onDismiss = { settingsOpen = false },
        )
    }

    // The gesture coach is composed with the picture, inside the root box
    // above - never over the whole screen (owner, 2026-11-23).
}

/** The Live coach's pages: the gestures this player really has, in show order. */
private fun liveCoachTips(sports: Boolean): List<CoachTip> {
    val base = listOf(
        CoachTip(
            CoachGesture.SLIDE_BRIGHTNESS, "Slide for brightness",
            "Drag up and down on the left half of the picture.",
            "Brightness",
        ),
        CoachTip(
            CoachGesture.SLIDE_VOLUME, "Slide for volume",
            "Drag up and down on the right half of the picture.",
            "Volume",
        ),
    )
    if (!sports) return base
    return base + listOf(
        CoachTip(
            CoachGesture.HOLD, "Hold for speed",
            "Press and hold anywhere on the picture to run at 2x. Let go and it goes back to normal.",
            "2x",
        ),
        CoachTip(
            CoachGesture.PINCH, "Pinch to zoom",
            "Pinch to fill the screen, or use the Fit button in the corner.",
            "Zoom",
        ),
    )
}

// The track option types (LiveQualityOption / LiveAudioOption) live in
// LiveSession.kt — the session builds the track lists now.



/** A bitrate the source app's way: "2.25" from 2_250_000. */
internal fun liveMbps(bitrate: Int): String =
    String.format(java.util.Locale.US, "%.2f", bitrate / 1_000_000.0)

/** A video track's label the source app's way: "1280 × 720, 2.25 Mbps". */
internal fun liveTrackLabel(width: Int, height: Int, bitrate: Int): String = when {
    width > 0 && bitrate > 0 -> "$width × $height, ${liveMbps(bitrate)} Mbps"
    width > 0 -> "$width × $height"
    bitrate > 0 -> "${height}p, ${liveMbps(bitrate)} Mbps"
    else -> "${height}p"
}

/** Is any network up and internet-capable right now? The glitch screen's test. */
private fun liveIsOnline(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull() ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** Live TV favourites, kept on the phone (owner, 2026-11-19). Key: "source:sid". */
private fun tvFavKeys(ctx: Context): Set<String> =
    ctx.getSharedPreferences("live_tv_favs", Context.MODE_PRIVATE)
        .getStringSet("keys", emptySet()) ?: emptySet()

private fun tvFavToggle(ctx: Context, key: String) {
    val sp = ctx.getSharedPreferences("live_tv_favs", Context.MODE_PRIVATE)
    val cur = (sp.getStringSet("keys", emptySet()) ?: emptySet()).toMutableSet()
    if (!cur.add(key)) cur.remove(key)
    sp.edit().putStringSet("keys", cur).apply()
}

/** A channel's logo in ONE uniform tile (owner, 2026-11-22): a rounded
 * square, light background, the logo fitted inside with the same padding on
 * every channel — whatever shape a logo arrives in, every tile reads the
 * same size and shape, nothing cropped. No logo: the channel's initial.
 * The caller sets the size through [modifier]. */
@Composable
private fun TvLogoBox(ch: TvChannel, modifier: Modifier = Modifier) {
    var failed by remember(ch.sid) { mutableStateOf(false) }
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(Color(0xFFF2F3F5)),
        contentAlignment = Alignment.Center,
    ) {
        val logo = ch.logo
        if (!logo.isNullOrBlank() && !failed) {
            AsyncImage(
                model = logo, contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize().padding(5.dp),
            )
        } else {
            // No logo of its own (or one that failed to load): OUR logo
            // stands in, never a bare letter (owner, 2026-11-24).
            MhLogo(28.dp)
        }
    }
}

/** One cell of the channel grid under a Live TV player - the SAME card as
 * the Live TV hub grid (owner, 2026-11-23: the player page kept the old
 * light tile with the name under it while the hub got the new card, because
 * the two grids were two different composables): a dark card, the logo on a
 * fixed white stage inside it, the number and name inside the card under
 * the stage. The playing channel wears a red ring. */
@Composable
private fun TvGridCell(
    ch: TvChannel,
    number: Int,
    current: Boolean,
    fav: Boolean,
    onClick: () -> Unit,
) {
    val dim = if (ch.down) 0.45f else 1f
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF131B2E))
            .clickable(enabled = ch.servers.isNotEmpty()) { onClick() }
            .then(if (current) Modifier.border(2.dp, MhRed, RoundedCornerShape(12.dp)) else Modifier)
            .padding(start = 15.dp, end = 15.dp, top = 9.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(47f / 44f).alpha(dim)) {
            TvLogoBox(ch, Modifier.fillMaxSize())
            if (fav) {
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                    IconHeart(13.dp, MhRed, filled = true)
                }
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            "%02d. %s".format(number, ch.name),
            color = Color.White.copy(alpha = dim),
            fontSize = 10.5.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (ch.plus || ch.down) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (ch.plus) {
                    Text("VIP", color = MhRed, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                if (ch.down) {
                    Text("Down", color = MhTextDim, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * SELECT TRACK (owner, 2026-11-22 — the source app's own dialog, mirrored from
 * his screenshot): a "Select Track" title, VIDEO and AUDIO tabs, and under
 * each the rows None / Auto / one row per track the stream itself carries —
 * video rows labelled "1280 × 720, 2.25 Mbps". Picks are STAGED: nothing
 * changes until OK; CANCEL throws them away, exactly like the source.
 * Playback speed (sports only) rides at the bottom and applies at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectTrackDialog(
    videoOptions: List<LiveQualityOption>,
    videoKey: String,
    audioOptions: List<LiveAudioOption>,
    audioKey: String,
    onApply: (String, String) -> Unit,
    speed: Float,
    showSpeed: Boolean,
    onSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableStateOf(0) } // 0 VIDEO, 1 AUDIO
    var vKey by remember { mutableStateOf(videoKey) }
    var aKey by remember { mutableStateOf(audioKey) }
    // MovieHouse's own colours (owner, 2026-11-23): this dialog shipped in
    // the source app's cyan and navy — the accent is the brand red and the
    // sheet is the app's own surface now, like every other MovieHouse dialog.
    val accent = MhRed
    // A BOTTOM SHEET (owner, 2026-11-24, his 1.2.67 test): like the channel
    // picker, this rises from the bottom instead of covering the screen.
    // IT FITS EVERY SCREEN NOW (owner, 2026-11-25, his 1.2.69 test): in
    // full screen the phone lies down and is only ~360dp tall, and the old
    // shape — title, tabs, a list capped at a fixed 300dp, the speed row
    // and the buttons in ONE unscrollable column — ran past the bottom of
    // the sheet, so CANCEL and OK were cut off and could not be pressed,
    // while the same sheet in the small (portrait) player fit and showed
    // them. The column is now capped by the height the sheet is actually
    // given, the middle (tracks, then speed) takes whatever room is left
    // and scrolls, and CANCEL / OK are pinned under it — always in view,
    // on every screen. The middle carries the scroll line at its right
    // edge (owner, same test): the viewer's proof the list goes on.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MhSurface,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cap = if (maxHeight < 500.dp) maxHeight else 560.dp
            Column(
                Modifier.padding(horizontal = 20.dp).heightIn(max = cap),
            ) {
                Text("Select Track", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("VIDEO", "AUDIO").forEachIndexed { i, label ->
                        Column(
                            Modifier.weight(1f).clickable { tab = i },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                label,
                                color = if (tab == i) accent else MhTextDim,
                                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier.fillMaxWidth().height(2.dp)
                                    .background(if (tab == i) accent else Color.White.copy(alpha = 0.10f)),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                val listScroll = rememberScrollState()
                Box(Modifier.weight(1f, fill = false)) {
                    // The rows keep a gutter at the right edge (owner,
                    // 2026-11-26, his 1.2.70 screenshot): the scroll line
                    // rides that edge, and without the gutter it crossed
                    // the rows' own radio and tick boxes.
                    Column(Modifier.fillMaxWidth().padding(end = 12.dp).verticalScroll(listScroll)) {
                        if (tab == 0) {
                            TrackRow("None", vKey == "none", radio = true, accent = accent) { vKey = "none" }
                            TrackRow("Auto", vKey == "auto", radio = true, accent = accent) { vKey = "auto" }
                            for (o in videoOptions) {
                                TrackRow(o.label, vKey == o.key, radio = false, accent = accent) { vKey = o.key }
                            }
                            if (videoOptions.isEmpty()) {
                                Text(
                                    "The channel's qualities appear here once it is playing.",
                                    color = MhTextDim, fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        } else {
                            TrackRow("None", aKey == "none", radio = true, accent = accent) { aKey = "none" }
                            TrackRow("Auto", aKey == "auto", radio = true, accent = accent) { aKey = "auto" }
                            for (o in audioOptions) {
                                TrackRow(o.label, aKey == o.key, radio = false, accent = accent) { aKey = o.key }
                            }
                            if (audioOptions.isEmpty()) {
                                Text(
                                    "This channel carries one audio track.",
                                    color = MhTextDim, fontSize = 12.sp,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                )
                            }
                        }
                        if (showSpeed) {
                            Spacer(Modifier.height(14.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                            Spacer(Modifier.height(10.dp))
                            Text("Speed", color = MhTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f), key = { it }) { s2 ->
                                    Box(
                                        Modifier.clip(RoundedCornerShape(50))
                                            .background(if (speed == s2) accent else Color(0xFF0D1424))
                                            .clickable { onSpeed(s2) }
                                            .padding(horizontal = 13.dp, vertical = 7.dp),
                                    ) {
                                        Text(
                                            if (s2 == 1f) "1x" else "${s2}x",
                                            color = if (speed == s2) Color(0xFF06222B) else Color.White,
                                            fontSize = 12.5.sp, fontWeight = FontWeight.Bold, softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    ScrollStateScrollbar(
                        listScroll,
                        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCEL", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { onApply(vKey, aKey) }) {
                        Text("OK", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/** One row of Select Track: the label, and at its right the source app's mark —
 * a radio ring for None / Auto, a square box for a single track. */
@Composable
private fun TrackRow(label: String, selected: Boolean, radio: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White, fontSize = 14.sp,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(10.dp))
        if (radio) {
            Box(
                Modifier.size(19.dp).clip(CircleShape)
                    .border(2.dp, if (selected) accent else Color.White.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(accent))
                }
            }
        } else {
            Box(
                Modifier.size(19.dp).clip(RoundedCornerShape(3.dp))
                    .then(
                        if (selected) Modifier.background(accent)
                        else Modifier.border(2.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(3.dp)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Canvas(Modifier.size(11.dp)) {
                        val w = size.width
                        val t = w * 0.16f
                        drawLine(Color(0xFF06222B), Offset(w * 0.08f, w * 0.52f), Offset(w * 0.38f, w * 0.82f), t, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(Color(0xFF06222B), Offset(w * 0.38f, w * 0.82f), Offset(w * 0.94f, w * 0.16f), t, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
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
internal suspend fun resolveLiveUrl(s: LiveServer, context: Context): String {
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
            val direct = el?.jsonObject?.get("url")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            if (direct != null) return direct
            // The token door refuses every non-browser client shape tried so
            // far (the plain connection above included) — so ask again from
            // inside a real browser engine, on the source's own page, which
            // is the one shape the door has ever answered.
            val woven = mintViaWebView(context, base, key)
            val el2 = runCatching { Json.parseToJsonElement(woven) }.getOrNull()
            return el2?.jsonObject?.get("url")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: s.url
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

/**
 * Ask a token door from inside a real browser engine: load the source's own
 * page in a WebView, then run the same fetch its page runs and hand the raw
 * answer back. Returns "" when the door does not answer in time.
 */
private suspend fun mintViaWebView(context: Context, base: String, key: String): String {
    val target = base.trimEnd('/') + "/api/token/" + key
    val page = "https://www.rangdhonu.live/"
    val text = withTimeoutOrNull(15_000) {
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val wv = WebView(context.applicationContext)
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                val bridge = object {
                    @JavascriptInterface
                    fun cb(t: String) {
                        wv.post { wv.destroy() }
                        if (cont.isActive) cont.resume(t)
                    }
                }
                wv.addJavascriptInterface(bridge, "__mhMint")
                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, u: String?) {
                        val js = "fetch('" + target + "',{credentials:'include'})" +
                            ".then(function(r){return r.text()})" +
                            ".then(function(t){__mhMint.cb(t)})" +
                            ".catch(function(e){__mhMint.cb('')})"
                        v?.evaluateJavascript(js, null)
                    }
                }
                cont.invokeOnCancellation { wv.post { wv.destroy() } }
                wv.loadUrl(page)
            }
        }
    }
    return text ?: ""
}

/** The ClearKey licence answer, built locally from the gateway's kid/key pair (hex -> base64url JWK). */
internal fun clearKeyLicenseJson(kidHex: String, keyHex: String): ByteArray {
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
