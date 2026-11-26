package dev.sourovstore.moviehouse.tv.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.sourovstore.moviehouse.data.LiveServer
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.TvPrefs
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.readAudioTracks
import dev.sourovstore.moviehouse.ui.player.snapToRung
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.coroutines.resume

/** One stop on the TV's live dial: a channel of one sports event, or one Live TV channel. */
data class TvLiveChannel(
    val name: String,
    val tag: String = "",
    val logo: String = "",
    val servers: List<LiveServer>,
)

/**
 * LIVE ON THE TV (owner, 2026-11-25 — the phone's Live, rebuilt for a television).
 * -----------------------------------------------------------------------------------------
 * The phone's live player (LiveSession in the app module) is built around a floating
 * window and a small player; a TV has neither, so this class takes the same proven
 * playback rules — the gateway's own server list, per-server user-agent/headers, ClearKey
 * opened locally from the gateway's kid/key, failover to the next server when one never
 * renders — and puts them on the TV's one-player discipline from [TvPlayback]: a player
 * exists only while the live screen is open, and switching a server rebuilds it rather
 * than keeping two decoders alive on a 1 GB box.
 *
 * Highlights are recordings, not broadcasts (the phone learned this in 1.2.70): with
 * [vod] set, playback starts at the beginning and the seek bar is real; without it, the
 * player joins at the live edge and there is nothing to seek.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class TvLivePlayback(
    private val ctx: Context,
    val channels: List<TvLiveChannel>,
    startIndex: Int = 0,
    private val startServer: Int = 0,
    val vod: Boolean = false,
    /** Sports event (or highlight): the window can be scrubbed and
     *  GO LIVE exists. Live TV (false): no scrub, no chips, the
     *  progress sits at the live edge (owner, 2026-11-26). */
    val sports: Boolean = false,
) {

    enum class Phase { RESOLVING, BUFFERING, PLAYING, PAUSED, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mem = MemoryProfile.current
    private val mainHandler = Handler(Looper.getMainLooper())

    var phase by mutableStateOf(Phase.RESOLVING); private set
    var message by mutableStateOf(""); private set
    var channelIdx by mutableIntStateOf(startIndex.coerceIn(0, (channels.size - 1).coerceAtLeast(0))); private set
    var serverIdx by mutableIntStateOf(0); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    /** Whether the skip keys/buttons can bite right now — the bar
     *  dims the ones that cannot (owner, 2026-11-26): at the live
     *  edge there is no forward, in Preview there is; a windowless
     *  Live TV stream takes neither. */
    var canSeekBack by mutableStateOf(false); private set
    var canSeekForward by mutableStateOf(false); private set
    /** How long the viewer has been watching this channel — the one
     *  clock a Live TV bar shows (owner, 2026-11-26). */
    var elapsedMs by mutableLongStateOf(0L); private set
    private val joinedAtMs = System.currentTimeMillis()
    var player by mutableStateOf<ExoPlayer?>(null); private set
    /** True once the current attempt has actually rendered a frame — the spinner's off-switch. */
    var firstFrame by mutableStateOf(false); private set

    // The film player's track furniture, mirrored (owner's parity order):
    // a buffered figure for the seek line, the playing rung, a quality
    // ceiling the viewer can set, and the stream's own audio tracks.
    var bufferedMs by mutableLongStateOf(0L); private set
    var playingHeight by mutableIntStateOf(0); private set
    var heightCap by mutableIntStateOf(0); private set
    var qualityHeights by mutableStateOf<List<Int>>(emptyList()); private set
    var audios by mutableStateOf<List<AudioOption>>(emptyList()); private set

    val channel: TvLiveChannel? get() = channels.getOrNull(channelIdx)
    private val tried = HashSet<Int>()
    private var attemptSeq = 0
    private var gotFirstFrame = false
    private var joinedLive = false
    private var ticker: Job? = null
    private var released = false

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            val p = player ?: return
            when (state) {
                Player.STATE_BUFFERING -> if (phase != Phase.FAILED && phase != Phase.PAUSED) phase = Phase.BUFFERING
                Player.STATE_READY -> {
                    if (!vod && !joinedLive && p.duration != C.TIME_UNSET && p.isCurrentMediaItemLive) {
                        // Join at the live edge ONCE per attempt — a viewer who
                        // has scrubbed back into the window (Preview) must not
                        // be yanked forward again on the next rebuffer.
                        runCatching { p.seekTo(p.duration) }
                        joinedLive = true
                    }
                    phase = if (p.isPlaying) Phase.PLAYING else Phase.PAUSED
                }
                Player.STATE_ENDED -> phase = Phase.PAUSED
            }
            syncClock(p)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            phase = if (isPlaying) Phase.PLAYING else if (phase == Phase.PLAYING) Phase.PAUSED else phase
        }

        override fun onTracksChanged(tracks: Tracks) {
            audios = readAudioTracks(tracks)
            val heights = ArrayList<Int>()
            for (g in tracks.groups) {
                if (g.type != C.TRACK_TYPE_VIDEO) continue
                for (i in 0 until g.length) {
                    val h = g.getTrackFormat(i).height
                    if (h > 0) heights += snapToRung(g.getTrackFormat(i).width, h)
                }
            }
            qualityHeights = heights.distinct().sortedDescending()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.height > 0) playingHeight = snapToRung(videoSize.width, videoSize.height)
        }

        override fun onRenderedFirstFrame() {
            gotFirstFrame = true
            firstFrame = true
        }

        override fun onPlayerError(error: PlaybackException) {
            // A server that never rendered is a dead server, not a dead channel:
            // step to the next one, exactly as the phone does.
            if (!gotFirstFrame) failOverOrFail("This channel is not answering. Try another channel.")
            else {
                phase = Phase.FAILED
                message = "Playback stopped. Try another channel."
            }
        }
    }

    fun start() {
        if (channels.isEmpty()) {
            phase = Phase.FAILED
            message = "No channels."
            return
        }
        playChannel(channelIdx, startServer)
        ticker = scope.launch {
            while (true) {
                delay(500)
                player?.let { syncClock(it) }
            }
        }
    }

    /** The viewer's Retry on the glitch screen: start the channel over
     *  from its first server, the phone's rule. */
    fun retry() {
        if (channels.isEmpty()) return
        playChannel(channelIdx, 0)
    }

    /** 0 = Auto (no ceiling), the film player's setQuality rule. */
    fun setQuality(height: Int) {
        heightCap = height
        val p = player ?: return
        runCatching {
            val b = p.trackSelectionParameters.buildUpon()
            if (height > 0) b.setMaxVideoSize(Int.MAX_VALUE, height) else b.clearVideoSizeConstraints()
            p.trackSelectionParameters = b.build()
        }
    }

    /** Playback speed (sports only, the phone gear's Speed row). Kept
     *  here and re-applied to every new player startPlayback builds,
     *  so a pick survives a server switch or a zap. */
    var speed: Float = 1f
        private set

    fun setSpeed(value: Float) {
        speed = value
        runCatching { player?.setPlaybackSpeed(value) }
    }

    /** In-stream audio track pick, the film player's setAudio rule. */
    fun setAudio(option: AudioOption) {
        val p = player ?: return
        runCatching {
            val g = p.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.getOrNull(option.group) ?: return
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, option.track))
                .build()
        }
    }

    private fun syncClock(p: ExoPlayer) {
        positionMs = p.currentPosition.coerceAtLeast(0)
        durationMs = if (p.duration == C.TIME_UNSET) 0 else p.duration.coerceAtLeast(0)
        val seekable = vod || (sports && durationMs > 0)
        canSeekBack = seekable && positionMs > 1_000
        canSeekForward = seekable && durationMs > 0 && durationMs - positionMs > 1_000
        elapsedMs = System.currentTimeMillis() - joinedAtMs
        bufferedMs = p.bufferedPosition.coerceAtLeast(0)
    }

    fun pick(index: Int) {
        if (index == channelIdx || index !in channels.indices) return
        playChannel(index)
    }

    fun next() = pick((channelIdx + 1) % channels.size.coerceAtLeast(1))
    fun prev() = pick((channelIdx - 1 + channels.size) % channels.size.coerceAtLeast(1))

    fun toggle() {
        val p = player ?: return
        // Judge by INTENT (playWhenReady), not by the moment's isPlaying:
        // mid-rebuffer isPlaying is false while the viewer's intent is
        // still "playing", and a pause pressed then was silently dropped
        // (walk v6, CHECK2). Set the phase with the intent too, so the
        // bar says Paused at once instead of whenever the buffer refills.
        if (p.playWhenReady) {
            p.pause()
            if (phase != Phase.FAILED) phase = Phase.PAUSED
        } else {
            // A Live TV channel has no timeshift here: resuming goes
            // back to the live edge, never to where it was paused
            // (owner, 2026-11-26 — Live TV progress is never behind).
            if (!sports && !vod) runCatching { p.seekToDefaultPosition() }
            p.play()
            if (phase == Phase.PAUSED) phase = Phase.BUFFERING
        }
    }

    /** A sports chip pick: play this event channel (server) now. */
    fun pickServer(index: Int) {
        if (index == serverIdx) return
        playChannel(channelIdx, index)
    }

    /** Pause without failover or state games (the screen calls this when the TV goes Home). */
    fun pause() {
        player?.pause()
    }

    fun seekBy(deltaMs: Long) {
        val p = player ?: return
        // A recording seeks freely; a broadcast seeks inside its window
        // (the phone's Preview rule) — with no window there is nowhere to go.
        if (!vod && (!sports || durationMs <= 0)) return
        val max = if (durationMs > 0) durationMs else Long.MAX_VALUE
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0, max))
    }

    /** Back to the live edge after scrubbing into the window. */
    fun goLive() {
        val p = player ?: return
        if (durationMs > 0) runCatching { p.seekTo(durationMs) }
    }

    fun seekTo(ms: Long) {
        if (!vod) return
        player?.seekTo(ms.coerceAtLeast(0))
    }

    private fun playChannel(index: Int, server: Int = 0) {
        channelIdx = index
        tried.clear()
        val ch = channel
        playServer(if (ch != null && server in ch.servers.indices) server else 0)
    }

    private fun playServer(idx: Int) {
        val ch = channel ?: return
        if (idx !in ch.servers.indices) {
            phase = Phase.FAILED
            message = "This channel is not answering. Try another channel."
            return
        }
        serverIdx = idx
        tried += idx
        phase = Phase.RESOLVING
        message = ""
        gotFirstFrame = false
        firstFrame = false
        joinedLive = false
        val attempt = ++attemptSeq
        val server = ch.servers[idx]
        scope.launch {
            val url = runCatching { resolveLiveUrl(server, ctx) }.getOrDefault(server.url)
            if (released || attempt != attemptSeq) return@launch
            if (url.isBlank()) {
                failOverOrFail("This channel is not answering. Try another channel.")
                return@launch
            }
            openPlayer(server, url)
        }
        // A box is slower than a phone: give a server twelve seconds to render
        // before stepping on (the phone allows six).
        mainHandler.postDelayed({
            if (!released && attempt == attemptSeq && !gotFirstFrame && phase != Phase.FAILED) {
                failOverOrFail("This channel is not answering. Try another channel.")
            }
        }, 12_000)
    }

    private fun failOverOrFail(failMessage: String) {
        val ch = channel ?: return
        val nextIdx = ch.servers.indices.firstOrNull { it !in tried }
        if (nextIdx != null) playServer(nextIdx) else {
            phase = Phase.FAILED
            message = failMessage
        }
    }

    private fun openPlayer(server: LiveServer, url: String) {
        player?.let { old ->
            old.removeListener(listener)
            old.release()
        }
        val headers = LinkedHashMap<String, String>()
        if (server.referer.isNotBlank()) headers["Referer"] = server.referer
        val ua = server.ua.ifBlank {
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(ua)
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
        val selector = DefaultTrackSelector(ctx, AdaptiveTrackSelection.Factory(10_000, 25_000, 25_000, 0.75f)).apply {
            parameters = buildUponParameters()
                .setViewportSizeToPhysicalDisplaySize(ctx, true)
                .setTunnelingEnabled(TvPrefs.tunneling(ctx))
                .build()
        }
        val builder = ExoPlayer.Builder(ctx)
            .setRenderersFactory(
                DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            )
            .setTrackSelector(selector)
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(mem.bufferMinMs, mem.bufferMaxMs, 2_500, 4_000)
                    .setTargetBufferBytes(mem.videoBufferBytes)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .setBackBuffer(mem.backBufferMs, true)
                    .build()
            )
        val p = builder.build()
        val item = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { if (server.isDash) setMimeType(MimeTypes.APPLICATION_MPD) }
            .build()
        // The DRM provider hangs off the media-source factory, not the player
        // builder — the phone's LiveSession shape (Media3 1.11 has no builder call).
        val msFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(ctx)
            .setDataSourceFactory(DefaultDataSource.Factory(ctx, http))
        if (server.hasClearKey) {
            val drmManager = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(false)
                .build(LocalMediaDrmCallback(clearKeyLicenseJson(server.kid, server.key)))
            msFactory.setDrmSessionManagerProvider { drmManager }
        }
        p.setMediaSource(msFactory.createMediaSource(item))
        p.addListener(listener)
        if (speed != 1f) runCatching { p.setPlaybackSpeed(speed) }
        p.playWhenReady = true
        p.prepare()
        player = p
        phase = Phase.BUFFERING
    }

    fun release() {
        released = true
        attemptSeq++
        ticker?.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        player?.let {
            it.removeListener(listener)
            it.release()
        }
        player = null
        scope.cancel()
    }
}

/**
 * A channel's real URL — the phone live player's own resolver, kept beside this
 * class until the two can share one home in :core: most links are direct; a few
 * carry a resolver recipe; a Live TV token channel carries a mint recipe, asked
 * at tap time with the exact shape the source's own page uses.
 */
private suspend fun resolveLiveUrl(s: LiveServer, context: Context): String {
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

/** Ask a token door from inside a real browser engine (the phone's own fallback). */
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
