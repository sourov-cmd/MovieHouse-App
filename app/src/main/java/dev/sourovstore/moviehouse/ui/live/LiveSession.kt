package dev.sourovstore.moviehouse.ui.live

import android.content.Context
import android.view.SurfaceView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.LiveServer
import dev.sourovstore.moviehouse.data.PlayerBufferBudget
import dev.sourovstore.moviehouse.ui.player.PlaybackHost
import dev.sourovstore.moviehouse.ui.player.declaredMime
import dev.sourovstore.moviehouse.ui.player.httpFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** One selectable video quality: the stream's own rung, pinned by its track. */
data class LiveQualityOption(
    val key: String,
    val label: String,
    val group: TrackGroup,
    val trackIndex: Int,
    val height: Int,
)

/** One selectable audio track: the stream's own, pinned by its track. */
data class LiveAudioOption(
    val key: String,
    val label: String,
    val group: TrackGroup,
    val trackIndex: Int,
)

/**
 * The Live session: the ONE owner of the Live player (owner, 2026-11-24 —
 * the PiP handover round, built on the film player's own structure).
 *
 * Until 1.2.66 the player lived inside LivePlayerScreen's composition: it
 * was built by an effect on the page and released when the page disposed,
 * so the in-app floating window could only ever be a DRAWN copy of the
 * picture inside the page's own activity — never the platform window the
 * film player hands its playback to (PlaybackHost + WatchWindowActivity).
 * This object is Live's PlaybackHost: it owns the player, the channel
 * list and the pick, the surface stack, the failover and the track lists,
 * so the page, the window activity and the system window are three views
 * over ONE session — and Back can hand the match to the platform window
 * exactly the way a film is handed over.
 *
 * What it does NOT own: resolving a channel's playable URL (sports links
 * files, TV token minting) — the page installs [resolver] while it lives.
 * With no resolver installed, failover retries the URL already in hand.
 *
 * The page itself lives in LiveActivity (the player's own activity since
 * 2026-11-24), which is what gets floated into the platform window — so
 * this session never has to survive its page being destroyed for the
 * window's sake; it ends when the activity does.
 */
object LiveSession {

    // ---- the session's identity ----
    val serversState = mutableStateOf<List<LiveServer>?>(null)
    var servers by serversState
    val selectedIdxState = mutableStateOf<Int?>(null)
    var selectedIdx by selectedIdxState
    val triedState = mutableStateOf<MutableSet<Int>>(mutableSetOf())
    val tried: MutableSet<Int> get() = triedState.value
    val resolvedUrlState = mutableStateOf<String?>(null)
    var resolvedUrl by resolvedUrlState
    /** Installed by the page: server -> playable URL. */
    var resolver: (suspend (LiveServer) -> String?)? = null

    private var appCtx: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The page binds the session to the app and installs the resolver. */
    fun bind(ctx: Context, resolve: suspend (LiveServer) -> String?) {
        appCtx = ctx.applicationContext
        resolver = resolve
    }

    // ---- playback snapshot (read by the page AND the window) ----
    val playerState = mutableStateOf<ExoPlayer?>(null)
    var player by playerState
        private set
    val isPlayingState = mutableStateOf(false)
    var isPlaying by isPlayingState
    val bufferingState = mutableStateOf(false)
    var buffering by bufferingState
    val playErrorState = mutableStateOf(false)
    var playError by playErrorState
    val switchingState = mutableStateOf(false)
    var switching by switchingState
    val offlineStuckState = mutableStateOf(false)
    var offlineStuck by offlineStuckState
    val readyForSelectionState = mutableStateOf(false)
    var readyForSelection by readyForSelectionState
    val seekableState = mutableStateOf(false)
    var seekable by seekableState
    val durationMsState = mutableStateOf(0L)
    var durationMs by durationMsState
    val positionMsState = mutableStateOf(0L)
    var positionMs by positionMsState
    val behindMsState = mutableStateOf(0L)
    var behindMs by behindMsState
    val videoAspectState = mutableStateOf(16f / 9f)
    var videoAspect by videoAspectState
    val qualityOptionsState = mutableStateOf<List<LiveQualityOption>>(emptyList())
    var qualityOptions by qualityOptionsState
    val audioOptionsState = mutableStateOf<List<LiveAudioOption>>(emptyList())
    var audioOptions by audioOptionsState
    val qualityKeyState = mutableStateOf("auto")
    var qualityKey by qualityKeyState
    val audioKeyState = mutableStateOf("auto")
    var audioKey by audioKeyState
    val mutedState = mutableStateOf(false)
    var muted by mutedState
    val speedState = mutableStateOf(1f)
    var speed by speedState
    /** The page's connectivity read, kept fresh by whoever is alive. */
    var online: Boolean = true

    val live: Boolean get() = player != null && servers != null && selectedIdx != null

    // ---- the surface stack (moved verbatim from the page, 2026-11-23) ----
    private val surfaces = mutableListOf<SurfaceView>()
    var attachedSurface by mutableStateOf<SurfaceView?>(null)
        private set

    fun attachSurface(view: SurfaceView) {
        surfaces.remove(view)
        surfaces.add(view)
        attachedSurface = view
        player?.let { runCatching { it.setVideoSurfaceView(view) } }
    }

    fun detachSurface(view: SurfaceView) {
        surfaces.remove(view)
        if (attachedSurface === view) {
            attachedSurface = null
            val back = surfaces.lastOrNull { it.isAttachedToWindow }
            val p = player
            if (back != null && p != null) {
                attachedSurface = back
                runCatching { p.setVideoSurfaceView(back) }
            } else {
                runCatching { p?.clearVideoSurface() }
            }
        }
    }

    // ---- transport (the window's buttons and the page's, one impl) ----
    fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    /** Ten seconds inside the measured window, nowhere else. */
    fun nudge(deltaMs: Long) {
        val p = player ?: return
        if (!seekable || durationMs <= 0) return
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0L, durationMs))
    }

    // ---- failover: forward from the failed one, wrapping last ----
    fun advanceAfterFailure() {
        val list = servers.orEmpty()
        val cur = selectedIdx ?: return
        tried.add(cur)
        val next = ((cur + 1 until list.size) + (0 until cur)).firstOrNull { it !in tried }
        if (next != null) {
            switching = true
            pick(next)
        } else {
            playError = true
            buffering = false
            switching = false
        }
    }

    /** A channel pick: the session resolves and builds itself, so the
     * failover runs in exactly one place whoever asked for the channel. */
    fun pick(idx: Int) {
        if (idx == selectedIdx && player != null) return
        selectedIdx = idx
        readyForSelection = false
        val prevUrl = resolvedUrl
        resolvedUrl = null
        val s = servers?.getOrNull(idx) ?: return
        val r = resolver
        val ctx = appCtx ?: return
        if (r == null) {
            // No resolver alive: the URL in hand is all there is.
            val url = prevUrl ?: return
            buildPlayer(ctx, url, s)
            return
        }
        scope.launch {
            val url = runCatching { r(s) }.getOrNull()
            // A newer pick may have landed while this resolved.
            if (selectedIdx == idx && url != null) playResolved(url)
        }
    }

    /** The resolver's answer arrived: build the player for this channel. */
    fun playResolved(url: String) {
        val ctx = appCtx ?: return
        val s = servers?.getOrNull(selectedIdx ?: -1) ?: return
        resolvedUrl = url
        buildPlayer(ctx, url, s)
    }

    private var drm: DefaultDrmSessionManager? = null

    private fun buildPlayer(appCtx: Context, url: String, s: LiveServer) {
        releasePlayer()
        playError = false
        buffering = true
        seekable = false
        val headers = buildMap {
            if (s.ua.isNotBlank()) put("User-Agent", s.ua)
            if (s.referer.isNotBlank()) put("Referer", s.referer)
        }
        val dsFactory = DefaultDataSource.Factory(appCtx, httpFactory(headers))
        val msFactory = DefaultMediaSourceFactory(appCtx).setDataSourceFactory(dsFactory)
        var d: DefaultDrmSessionManager? = null
        if (s.hasClearKey) {
            d = DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .setMultiSession(false)
                .build(LocalMediaDrmCallback(clearKeyLicenseJson(s.kid, s.key)))
            drm = d
            msFactory.setDrmSessionManagerProvider { d }
        }
        val p = ExoPlayer.Builder(appCtx).setMediaSourceFactory(msFactory)
            // The film player's own audio manners (owner, 2026-11-25):
            // audio focus held while it plays, and a pause when the
            // headphones come out. Live never asked for focus before, so
            // nothing anywhere paused it — or paused for it.
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Bytes win over time, sized from this phone's heap — the film
            // players' ceiling (PlayerBufferBudget, 2026-12-11). Live runs
            // beside a paused film player that keeps its codec and buffer,
            // and the MediaCodec crash rows are native allocation failures
            // under exactly that combined pressure; Media3's default load
            // control knows nothing of this phone's heap. Durations stay
            // Media3's defaults — only the byte ceiling is ours.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setTargetBufferBytes(PlayerBufferBudget.targetBytes(PlayerBufferBudget.heapMb(appCtx)))
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            )
            .build()
        p.addListener(listener)
        p.setMediaItem(
            MediaItem.Builder()
                .setUri(url)
                .setMimeType(
                    declaredMime(
                        when {
                            s.isDash -> "dash"
                            url.contains(".mkv", ignoreCase = true) -> "mkv"
                            url.contains(".webm", ignoreCase = true) -> "webm"
                            url.contains(".mp4", ignoreCase = true) -> "mp4"
                            url.contains(".m3u8", ignoreCase = true) -> "hls"
                            else -> "hls"
                        },
                        null,
                    )
                )
                .build(),
        )
        p.prepare()
        p.playWhenReady = true
        if (muted) p.volume = 0f
        if (speed != 1f) p.setPlaybackSpeed(speed)
        player = p
        attachedSurface?.let { p.setVideoSurfaceView(it) }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            buffering = state == Player.STATE_BUFFERING
            if (state == Player.STATE_READY) {
                playError = false
                readyForSelection = true
                switching = false
            }
        }

        override fun onIsPlayingChanged(on: Boolean) {
            isPlaying = on
            // ONE SOUND AT A TIME (owner, 2026-11-25, his choice): the
            // moment a match or channel starts sounding, the film pauses
            // — the house rule Clips already lived by (PlaybackHost's
            // pauseForClip), now kept between the two players both ways.
            // Paused, never closed: each keeps its place and resumes
            // where it left off when the viewer presses play again.
            if (on) PlaybackHost.pauseForLive()
        }

        override fun onPlayerError(error: PlaybackException) {
            // No internet is not a dead channel (owner, 2026-11-22).
            if (!online) {
                offlineStuck = true
                buffering = false
                switching = false
            } else {
                advanceAfterFailure()
            }
        }

        override fun onVideoSizeChanged(size: VideoSize) {
            if (size.width > 0 && size.height > 0) {
                videoAspect = (size.width * size.pixelWidthHeightRatio) / size.height.toFloat()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val opts = mutableListOf<LiveQualityOption>()
            val aopts = mutableListOf<LiveAudioOption>()
            for (g in tracks.groups) {
                when (g.type) {
                    C.TRACK_TYPE_VIDEO -> for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        if (f.height > 0) {
                            opts += LiveQualityOption(
                                "h${f.height}b${f.bitrate}",
                                liveTrackLabel(f.width, f.height, f.bitrate),
                                g.mediaTrackGroup, i, f.height,
                            )
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> for (i in 0 until g.length) {
                        val f = g.getTrackFormat(i)
                        val name = f.label?.takeIf { it.isNotBlank() }
                            ?: f.language?.takeIf { it.isNotBlank() }?.uppercase()
                            ?: "Audio ${aopts.size + 1}"
                        val label = if (f.bitrate > 0) {
                            name + ", " + liveMbps(f.bitrate) + " Mbps"
                        } else {
                            name
                        }
                        aopts += LiveAudioOption("a${aopts.size}", label, g.mediaTrackGroup, i)
                    }
                }
            }
            val sorted = opts.sortedByDescending { it.height }
            qualityOptions = sorted
            audioOptions = aopts
            val key = qualityKey
            if (key != "auto" && key != "none") {
                val h = key.removePrefix("h").substringBefore("b").toIntOrNull()
                val match = sorted.firstOrNull { it.height == h }
                val p = player
                if (match != null && p != null) applyQuality(p, match.key, sorted) else qualityKey = "auto"
            }
        }
    }

    /** Pin one quality (or hand the choice back to Auto) on the player. */
    fun applyQuality(p: ExoPlayer, key: String, options: List<LiveQualityOption>) {
        val b = p.trackSelectionParameters.buildUpon()
        when (key) {
            "auto" -> {
                b.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                b.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
            }
            "none" -> b.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            else -> {
                val o = options.firstOrNull { it.key == key } ?: return
                b.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                b.setOverrideForType(TrackSelectionOverride(o.group, o.trackIndex))
            }
        }
        p.trackSelectionParameters = b.build()
    }

    /** Pin one audio track (or Auto / None) — the AUDIO tab of Select Track. */
    fun applyAudio(p: ExoPlayer, key: String, options: List<LiveAudioOption>) {
        val b = p.trackSelectionParameters.buildUpon()
        when (key) {
            "auto" -> {
                b.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                b.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            }
            "none" -> b.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            else -> {
                val o = options.firstOrNull { it.key == key } ?: return
                b.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                b.setOverrideForType(TrackSelectionOverride(o.group, o.trackIndex))
            }
        }
        p.trackSelectionParameters = b.build()
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.removeListener(listener); it.release() } }
        player = null
        runCatching { drm?.release() }
        drm = null
    }

    /** The film started: Live pauses and keeps its place (the other
     * half of one sound at a time — see the listener above). */
    fun pauseForFilm() {
        val p = player ?: return
        if (p.isPlaying || p.playWhenReady) p.pause()
    }

    /** The session ends: window closed, page left for good. */
    fun close() {
        releasePlayer()
        servers = null
        selectedIdx = null
        resolvedUrl = null
        triedState.value = mutableSetOf()
        resolver = null
    }

    /** Open a fresh session on a channel list (the page's entry point). */
    fun open(list: List<LiveServer>, startIdx: Int) {
        close()
        servers = list
        selectedIdx = startIdx
        readyForSelection = false
    }
}
