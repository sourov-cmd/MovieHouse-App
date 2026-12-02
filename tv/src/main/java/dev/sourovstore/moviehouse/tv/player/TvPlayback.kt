package dev.sourovstore.moviehouse.tv.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.NoFile
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlaySource
import android.media.audiofx.Equalizer
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.tv.TvPrefs
import dev.sourovstore.moviehouse.tv.ui.PlayRequest
import dev.sourovstore.moviehouse.ui.player.QualityOption
import dev.sourovstore.moviehouse.ui.player.audioPreferenceCode
import dev.sourovstore.moviehouse.ui.player.bestOfEdition
import dev.sourovstore.moviehouse.ui.player.containerLadder
import dev.sourovstore.moviehouse.ui.player.editionLanguage
import dev.sourovstore.moviehouse.ui.player.editionOfTitle
import dev.sourovstore.moviehouse.ui.player.failoverTarget
import dev.sourovstore.moviehouse.ui.player.isContainerProblem
import dev.sourovstore.moviehouse.ui.player.isTextTrackProblem
import dev.sourovstore.moviehouse.ui.player.readAudioTracks
import dev.sourovstore.moviehouse.ui.player.readQualities
import dev.sourovstore.moviehouse.ui.player.rungsOf
import dev.sourovstore.moviehouse.ui.player.settingsHeightCap
import dev.sourovstore.moviehouse.ui.player.snapToRung
import dev.sourovstore.moviehouse.ui.player.streamFactory
import dev.sourovstore.moviehouse.ui.player.subtitleTag
import dev.sourovstore.moviehouse.ui.player.AudioOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ONE FILM, ONE PLAYER (TV)
 * -----------------------------------------------------------------------------------------
 * The TV has no floating window and no small player, so there is exactly one ExoPlayer and it
 * lives only while the player screen is open — created on open, released on close. That alone
 * is the biggest memory rule on a 1 GB box: no second decoder, no player kept "warm".
 *
 * Which copy to play and how to fail over are the phone's own rules from :core
 * (bestOfEdition, failoverTarget, containerLadder, isTextTrackProblem, settingsHeightCap), and
 * the resolve is the same MovieBoxClient.resolve the phone's PlaybackHost makes for a library
 * title, with the subject the card already carries — never guessed back from its name.
 */
@OptIn(UnstableApi::class)
class TvPlayback(private val ctx: Context, val request: PlayRequest) {

    enum class Phase { RESOLVING, BUFFERING, PLAYING, PAUSED, ENDED, FAILED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mem = MemoryProfile.current
    private val card = request.card
    val type: String = card.type
    var season: Int? = request.season; private set
    var episode: Int? = request.episode; private set

    var phase by mutableStateOf(Phase.RESOLVING); private set
    var message by mutableStateOf(""); private set
    var positionMs by mutableLongStateOf(0L); private set
    var durationMs by mutableLongStateOf(0L); private set
    var bufferedMs by mutableLongStateOf(0L); private set
    var playingHeight by mutableIntStateOf(0); private set
    var qualities by mutableStateOf<List<QualityOption>>(emptyList()); private set
    var audios by mutableStateOf<List<AudioOption>>(emptyList()); private set
    var captions by mutableStateOf<List<SubtitleTrack>>(emptyList()); private set
    var captionOn by mutableIntStateOf(-1); private set
    var heightCap by mutableIntStateOf(0); private set
    var speed by mutableFloatStateOf(Settings.playbackSpeed); private set
    var sources by mutableStateOf<List<PlaySource>>(emptyList()); private set
    var chosen by mutableStateOf<PlaySource?>(null); private set

    private val failedUrls = HashSet<String>()
    private var containerAttempt = 0
    private var captionFile: Pair<Int, android.net.Uri>? = null
    private var ticker: Job? = null
    private var lastSaved = 0L
    private var edition: String? = request.edition ?: editionOfTitle(card.title)

    val player: ExoPlayer = buildPlayer()

    private fun buildPlayer(): ExoPlayer {
        val selector = DefaultTrackSelector(
            ctx,
            AdaptiveTrackSelection.Factory(10_000, 25_000, 25_000, 0.75f),
        ).apply {
            parameters = buildUponParameters()
                // A TV is the screen: let the selector see its real size, so a 720p panel is
                // never fed 4K bytes it cannot show (decode and memory saved on weak boxes).
                .setViewportSizeToPhysicalDisplaySize(ctx, true)
                .setTunnelingEnabled(TvPrefs.tunneling(ctx))
                .build()
        }
        return ExoPlayer.Builder(ctx)
            .setRenderersFactory(
                // FFmpeg audio only when the TV has no decoder for the track (E-AC3/DTS/TrueHD 4K files).
                DefaultRenderersFactory(ctx).setEnableDecoderFallback(true)
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
            )
            .setTrackSelector(selector)
            .setBandwidthMeter(DefaultBandwidthMeter.Builder(ctx).build())
            .setSeekParameters(SeekParameters.CLOSEST_SYNC)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(mem.bufferMinMs, mem.bufferMaxMs, 2_500, 4_000)
                    // Bytes win over time: on a long 1080p/4K stream "60 seconds" can be
                    // 150 MB. The ceiling comes from the box's own memory (MemoryProfile).
                    .setTargetBufferBytes(mem.videoBufferBytes)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .setBackBuffer(mem.backBufferMs, true)
                    .build()
            )
            .build()
            // The remembered speed (Settings.playbackSpeed, the phone's
            // own store) rides from the first frame, not only after a
            // menu pick — a new TvPlayback per title used to reset it.
            .also { it.setPlaybackSpeed(speed) }
    }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> if (phase != Phase.RESOLVING) phase = Phase.BUFFERING
                Player.STATE_READY -> { phase = if (player.playWhenReady) Phase.PLAYING else Phase.PAUSED; durationMs = player.duration.coerceAtLeast(0); applyEq() }
                Player.STATE_ENDED -> { saveProgress(force = true); phase = Phase.ENDED }
                else -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (player.playbackState == Player.STATE_READY) phase = if (isPlaying) Phase.PLAYING else Phase.PAUSED
            if (!isPlaying) saveProgress(force = true)
        }

        override fun onTracksChanged(tracks: Tracks) {
            qualities = readQualities(tracks)
            audios = readAudioTracks(tracks)
        }

        override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
            if (videoSize.height > 0) playingHeight = snapToRung(videoSize.width, videoSize.height)
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)
    }

    // After [listener] exists: property initialisers run top to bottom (lab crash 2026-10-01).
    init {
        player.addListener(listener)
        if (dev.sourovstore.moviehouse.tv.BuildConfig.DEBUG) player.addAnalyticsListener(SeekProbe())
    }

    /**
     * LAB ONLY (debug builds): what happens in the first moments after a seek — when the
     * audio starts moving, when the first picture is shown, how many frames were dropped.
     * `adb logcat -s MHTV.seek`. Owner 2026-10-04: "10 সেকেন্ড স্কিপ করলে সাউন্ড আসার পরেও
     * একটু ভিডিও স্থির থাকে" — this is how the claim is measured instead of guessed.
     */
    private inner class SeekProbe : androidx.media3.exoplayer.analytics.AnalyticsListener {
        private var seekAt = 0L
        private fun t() = android.os.SystemClock.elapsedRealtime()
        private fun since() = if (seekAt == 0L) -1 else t() - seekAt
        override fun onPositionDiscontinuity(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK) seekAt = t()
                Log.i("MHTV.seek", "discontinuity reason=$reason from=${old.positionMs} to=${new.positionMs} +${since()}ms")
            }
        }
        override fun onPlaybackStateChanged(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, state: Int) {
            Log.i("MHTV.seek", "state=$state +${since()}ms")
        }
        override fun onAudioPositionAdvancing(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, playoutStartSystemTimeMs: Long) {
            Log.i("MHTV.seek", "AUDIO advancing +${since()}ms")
        }
        override fun onRenderedFirstFrame(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, output: Any, renderTimeMs: Long) {
            Log.i("MHTV.seek", "VIDEO first frame +${since()}ms")
        }
        override fun onDroppedVideoFrames(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, dropped: Int, elapsedMs: Long) {
            Log.i("MHTV.seek", "dropped=$dropped in ${elapsedMs}ms +${since()}ms")
        }
        override fun onVideoFrameProcessingOffset(e: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, totalProcessingOffsetUs: Long, frameCount: Int) {
            Log.i("MHTV.seek", "frames=$frameCount avgOffset=${if (frameCount > 0) totalProcessingOffsetUs / frameCount / 1000 else 0}ms +${since()}ms")
        }
    }

    // ------------------------------------------------------------------ start / resolve

    fun start() {
        phase = Phase.RESOLVING
        message = ""
        Settings.recordHistory(type, card.id, card.title, card.poster, season, episode, card.mbId)
        scope.launch { resolveAndPlay() }
        startTicker()
    }

    private suspend fun resolveAndPlay() {
        val sid = card.mbId.orEmpty()
        val entry = MbRegistry.get(card.id)
        val found = if (dev.sourovstore.moviehouse.data.Lib.isLib(card.id)) withContext(Dispatchers.IO) {
            // A MovieHouse Library title: the gateway's files, proven there, and its embeds opened
            // on this device (LibEmbed) — never a MovieBox resolve by name.
            runCatching {
                val answer = dev.sourovstore.moviehouse.data.Api.play(type, card.id, season, episode)
                dev.sourovstore.moviehouse.data.LibEmbed.resolveAll(answer.sources)
            }.getOrNull().orEmpty()
        } else withContext(Dispatchers.IO) {
            runCatching {
                MovieBoxClient.resolve(
                    type, entry?.title ?: card.title, entry?.year ?: card.year, season, episode, startIndex = 1,
                    knownSubjectId = sid.ifBlank { null },
                    knownDetailPath = (entry?.detailPath ?: card.mbPath)?.ifBlank { null },
                    expectMin = request.runtimeMin,
                )
            }.getOrNull().orEmpty()
        }
        Log.i(TAG, "resolve n=${found.size} for ${card.title} s=$season e=$episode")
        if (found.isEmpty()) {
            // A hole inside a season is the library's own gap, said as such (owner, 2026-10-08).
            val gap = withContext(Dispatchers.IO) { NoFile.episodeMessage(type == "tv", sid.ifBlank { entry?.subjectId }, season, episode) }
            fail(gap ?: "This title can not be played right now. Please try again in a moment.")
            return
        }
        // The same first ordering the phone's host makes before its race finishes.
        val want = SourceRace.wantedEdition(card.title)
        val shaped = found.sortedWith(
            compareBy(
                { SourceRace.editionRank(it, want) },
                { SourceRace.originRank(it) },
                { SourceRace.shapeRank(it) },
                { -(it.height ?: 0) },
            )
        )
        sources = shaped
        heightCap = settingsHeightCap(0)
        val first = bestOfEdition(editionPool(shaped, edition).ifEmpty { shaped }, edition, heightCap) ?: shaped.firstOrNull { it.ok != false } ?: shaped.first()
        use(first, resumeFrom = if (request.startOver) 0L else Settings.loadProgress(type, card.id, season, episode, card.mbId))
        // Race in the background, exactly like the phone: the ordering only changes what a
        // failover moves to, never what is already playing.
        scope.launch(Dispatchers.IO) {
            val ordered = runCatching { SourceRace.order(found, want = want) }.getOrNull()
            if (!ordered.isNullOrEmpty()) withContext(Dispatchers.Main) { sources = ordered }
        }
        scope.launch {
            val list = withContext(Dispatchers.IO) { gatherCaptions(first, shaped) }
            captions = list
            val wanted = Settings.subtitleLanguage
            if (list.isNotEmpty() && wanted != "Off" && wanted.isNotBlank()) {
                val got = withContext(Dispatchers.IO) { runCatching { SubtitleCache.bestFor(ctx, list, wanted) }.getOrNull() }
                if (got != null) attachCaption(got.first, got.second)
            }
        }
    }

    /**
     * Captions exactly as the phone's PlayerScreen gathers them: the playing file first, and
     * when it has none, up to two sibling origin editions (their captions are the captions
     * of the same film — measured 2026-09-15, one resource answered ten tracks and its
     * sibling none), then our own gateway's list when a TMDB id is known. Lab 2026-10-01:
     * the TV asked only the playing file, so The Punisher S1E3 (Original) showed no
     * Subtitles button at all.
     */
    private suspend fun gatherCaptions(first: PlaySource, all: List<PlaySource>): List<SubtitleTrack> {
        val origin = buildList {
            val tried = mutableSetOf<String>()
            for (c in listOf(first) + all.filter { it.origin && it.url != first.url }) {
                if (!c.origin) continue
                if (!tried.add(MovieBoxClient.originKey(c.id)?.subjectId ?: c.id)) continue
                val got = runCatching { MovieBoxClient.captionsFor(c) }.getOrNull().orEmpty()
                Log.i(TAG, "captions ${c.label} -> ${got.size}")
                addAll(got)
                if (isNotEmpty() || tried.size >= 3) break
            }
        }
        val subsId = if (card.id > 0) card.id else dev.sourovstore.moviehouse.data.MbTmdb.get(card.id) ?: -1
        val ours = if (subsId > 0) runCatching {
            dev.sourovstore.moviehouse.data.Api.subtitles(type, subsId, season, episode).subtitles
        }.getOrNull().orEmpty() else emptyList()
        Log.i(TAG, "captions tmdb=$subsId ours=${ours.size} total=${(origin + ours).distinctBy { it.url }.size}")
        return (origin + ours).distinctBy { it.url }
    }

    private fun use(s: PlaySource, resumeFrom: Long) {
        chosen = s
        containerAttempt = 0
        prepare(resumeFrom)
    }

    private fun prepare(resumeFrom: Long) {
        val s = chosen ?: return
        val ladder = containerLadder(s.type, s.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val item = MediaItem.Builder().setUri(s.url).apply {
            if (mime != null) setMimeType(mime)
            captionFile?.let { (i, uri) ->
                val t = captions.getOrNull(i)
                if (t != null) setSubtitleConfigurations(listOf(
                    MediaItem.SubtitleConfiguration.Builder(uri)
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(subtitleTag(i, t.language))
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                ))
            }
        }.build()
        // DefaultDataSource around the stream factory, as on the phone: captions are local
        // file:// copies (SubtitleCache) and a bare HTTP data source cannot open them — the
        // lab TV showed "FileURLConnection cannot be cast to HttpURLConnection" and no text.
        val data = androidx.media3.datasource.DefaultDataSource.Factory(ctx, streamFactory(s.headers))
        player.setMediaSource(DefaultMediaSourceFactory(data).createMediaSource(item))
        applyTrackPrefs()
        player.prepare()
        val from = dev.sourovstore.moviehouse.ui.player.startPosition(resumeFrom, s.startMs, s.reason)
        if (from > 0) player.seekTo(from)
        player.playWhenReady = true
        if (phase == Phase.RESOLVING || phase == Phase.FAILED) phase = Phase.BUFFERING
        Log.i(TAG, "prepare ${s.provider} ${s.type} ${s.height}p mime=$mime at=$resumeFrom")
    }

    private fun applyTrackPrefs() {
        runCatching {
            val b = player.trackSelectionParameters.buildUpon()
            if (heightCap > 0) b.setMaxVideoSize(Int.MAX_VALUE, heightCap) else b.clearVideoSizeConstraints()
            b.setPreferredAudioLanguage(audioPreferenceCode(edition, Settings.audioLanguage, Settings.preferredAudio))
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, captionFile == null)
            player.trackSelectionParameters = b.build()
        }
    }

    // ------------------------------------------------------------------ errors / failover

    private fun handleError(e: PlaybackException) {
        val pos = player.currentPosition
        val dur = player.duration
        Log.w(TAG, "error ${e.errorCode} ${e.errorCodeName} at=$pos/$dur src=${chosen?.provider}", e)
        // The last seconds of a copy that cannot be read ARE the end (UpNext.isTailError on the phone).
        if (e.errorCode in 2000..2999 && dur > 60_000 && pos > 0 && dur - pos in 0..20_000) {
            saveProgress(force = true); phase = Phase.ENDED; return
        }
        if (isTextTrackProblem(e) && captionFile != null) {
            captionFile = null; captionOn = -1; prepare(pos); return
        }
        val s = chosen
        if (s != null && isContainerProblem(e.errorCode) && containerAttempt < containerLadder(s.type, s.mime).lastIndex) {
            containerAttempt++; prepare(pos); return
        }
        s?.let { failedUrls += it.url }
        val next = failoverTarget(sources, s, playingHeight.takeIf { it > 0 } ?: heightCap, failedUrls)
        if (next != null) {
            message = "Switching server…"
            use(next, pos)
            scope.launch { delay(2500); if (message == "Switching server…") message = "" }
        } else {
            fail("This title can not be played right now. Please try again in a moment.")
        }
    }

    private fun fail(why: String) {
        phase = Phase.FAILED
        message = why
    }

    fun retry() {
        failedUrls.clear()
        val s = chosen
        if (s == null) start() else { phase = Phase.BUFFERING; message = ""; use(s, player.currentPosition) }
    }

    // ------------------------------------------------------------------ controls

    fun playPause() { if (player.isPlaying) player.pause() else { if (phase == Phase.ENDED) player.seekTo(0); player.play() } }
    /** The TV left the app (Home, sleep): stop the sound now and keep the second (PlayerScreen). */
    fun pause() { if (player.playWhenReady) { player.pause(); saveProgress(force = true) } }
    fun seekBy(ms: Long) {
        val d = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        player.seekTo((player.currentPosition + ms).coerceIn(0, d - 1000))
        positionMs = player.currentPosition
    }
    fun seekTo(ms: Long) { player.seekTo(ms.coerceAtLeast(0)); positionMs = ms }

    /** Playback speed (owner, 2026-11-26 — the phone's film player
     *  has it, TV's did not). One player serves the whole session, so
     *  a pick holds across episodes on its own; the pick is also
     *  written to Settings.playbackSpeed (the phone's store), so it
     *  survives the app closing, exactly like the phone. */
    fun applySpeed(value: Float) {
        speed = value
        Settings.updatePlaybackSpeed(value)
        runCatching { player.setPlaybackSpeed(value) }
    }

    /** 0 = Auto (no ceiling). Re-uses the phone rule: a copy that carries the rung is taken. */
    fun setQuality(height: Int) {
        heightCap = height
        Settings.updateStreamQuality(when (height) { 0 -> "Auto"; 480 -> "Low"; 720 -> "Medium"; 1080 -> "High"; else -> "Auto" })
        val inStream = qualities.any { it.height == height } || height == 0
        if (!inStream) {
            val other = sources.filter { it.url != chosen?.url && height in rungsOf(it) && it.url !in failedUrls }
            // Only a copy of the SAME language may serve the new rung; otherwise the cap is
            // applied inside the stream that is playing (never a silent language change).
            bestOfEdition(editionPool(other, edition), edition, height)?.let { use(it, player.currentPosition); return }
        }
        applyTrackPrefs()
    }

    /** In-stream audio track, or another language edition (another copy). */
    fun setAudio(option: AudioOption) {
        Settings.updateAudioLanguage(option.language)
        runCatching {
            val g = player.currentTracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.getOrNull(option.group) ?: return
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, option.track))
                .build()
        }
    }

    /** The other language editions the resolve found (each is its own copy). */
    fun editions(): List<String> =
        sources.mapNotNull { editionLanguage(it.label) }.distinct()

    fun currentEdition(): String? = chosen?.let { editionLanguage(it.label) }

    fun setEdition(name: String) {
        edition = name
        val pick = bestOfEdition(editionPool(sources.filter { it.url !in failedUrls }, name), name, playingHeight.takeIf { it > 0 } ?: heightCap)
        if (pick != null && pick.url != chosen?.url) {
            captionFile = null; captionOn = -1
            use(pick, player.currentPosition)
        }
    }

    fun setCaption(index: Int) {
        if (index < 0) {
            captionFile = null; captionOn = -1
            Settings.updateSubtitleLanguage("Off")
            applyTrackPrefs(); return
        }
        val t = captions.getOrNull(index) ?: return
        message = "Loading subtitles…"
        scope.launch {
            val uri = withContext(Dispatchers.IO) { runCatching { SubtitleCache.ensure(ctx, t) }.getOrNull() }
            if (uri == null) { message = "These subtitles could not be loaded."; delay(2500); message = ""; return@launch }
            Settings.updateSubtitleLanguage(t.language)
            attachCaption(index, uri)
            message = ""
        }
    }

    private fun attachCaption(index: Int, uri: android.net.Uri) {
        captionFile = index to uri
        captionOn = index
        prepare(player.currentPosition)
    }

    // ------------------------------------------------------------------ progress

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                positionMs = player.currentPosition
                bufferedMs = player.bufferedPosition
                if (player.duration > 0) durationMs = player.duration
                saveProgress()
                delay(500)
            }
        }
    }

    private fun saveProgress(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastSaved < 10_000) return
        val d = player.duration
        val p = player.currentPosition
        if (d <= 0 || p <= 0) return
        lastSaved = now
        Settings.saveProgress(type, card.id, season, episode, p, d, card.mbId)
        HistorySync.pushLater()
    }

    /** The next episode, if the library has one (this season, then the next season's first). */
    fun nextEpisode(): Pair<Int, Int>? {
        if (type != "tv") return null
        val s = season ?: return null
        val e = episode ?: return null
        val count = request.seasons[s] ?: 0
        if (e < count) return s to e + 1
        val nextSeason = request.seasons.keys.sorted().firstOrNull { it > s } ?: return null
        return nextSeason to 1
    }

    fun playEpisode(s: Int, e: Int) {
        saveProgress(force = true)
        season = s; episode = e
        failedUrls.clear(); captionFile = null; captionOn = -1
        sources = emptyList(); chosen = null; qualities = emptyList(); audios = emptyList()
        player.stop()
        start()
    }

    fun release() {
        saveProgress(force = true)
        ticker?.cancel()
        scope.cancel()
        runCatching { eq?.release() }
        eq = null
        player.removeListener(listener)
        player.release()
    }

    /**
     * The equaliser riding on this player's sound (design round, 2026-12-02), the
     * phone's contract mirrored: [applyEq] (re)builds it from Settings' picked preset
     * when a film becomes ready and whenever the More menu changes the pick. Best
     * effort by design — a TV whose audio path refuses an effect simply plays
     * without one, never fails for it.
     */
    private var eq: Equalizer? = null

    fun applyEq() {
        runCatching { eq?.release() }
        eq = null
        val preset = Settings.eqPreset
        if (preset < 0) return
        eq = runCatching {
            Equalizer(0, player.audioSessionId).apply {
                enabled = true
                usePreset(preset.toShort())
            }
        }.getOrNull()
    }

    /** The TV's own equaliser preset names, for the More menu; empty when refused. */
    fun eqPresetNames(): List<String> = runCatching {
        val probe = Equalizer(0, player.audioSessionId)
        val names = (0 until probe.numberOfPresets).map { probe.getPresetName(it.toShort()) }
        probe.release()
        names
    }.getOrDefault(emptyList())

    companion object { private const val TAG = "MHTV.play" }
}
