package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import android.view.SurfaceView
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One playback, owned by the app rather than by a page.
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের ছোটো স্ক্রিনের ক্ষেত্রে স্ক্রোল করলে ভিডিও স্ক্রিনসহ স্ক্রোল
 * হয়ে উপরে চলে যাচ্ছে আর পরে … আবার লোডিং নিয়েই ভিডিও চালু হচ্ছে”*, *”যেখান থেকেই যেখানেই
 * যেভাবেই যাক না কেনো … যেখান পর্যন্ত ভিডিওটি চলা ছিলো সেখান থেকেই চলবে”*, and *”ছোটো পর্দার
 * ওইখান থেকে Back করলেই … App এর ভিতরেই PIP Screen টা আসে”*.
 *
 * All three are the same fault: until 1.2.5 the watch page's player was a *composable's*
 * player. It was created inside the page, so scrolling the page (it sat in the scrolling
 * list), leaving the page, or being shrunk into the floating window each threw the player
 * away and the next frame had to find a server and start the file again.
 *
 * This object holds the ExoPlayer, the measured server list, which server is running and
 * where the viewer has got to, for as long as the app is alive. Pages no longer own
 * playback; they only *show* it:
 *
 *   - [InlineStage]  — inside the watch page, pinned above the scrolling content
 *   - [MiniWindow]   — the floating window inside the app, after Back
 *   - [PipStage]     — the system's floating window, after Home
 *
 * Moving between the three is a change of which surface the same running player draws on,
 * which is why nothing reloads and the position cannot be lost. Only [close] (the viewer
 * dismissing the floating window) or opening a different episode ends a playback.
 */
@OptIn(UnstableApi::class)
object PlaybackHost {

    /** Exactly what is being watched, and everything needed to resolve it again. */
    data class Target(
        val type: String,
        val id: Int,
        val season: Int?,
        val episode: Int?,
        val mbId: String? = null,
        val titleHint: String = "",
        val poster: String? = null,
        val runtimeMin: Int? = null,
        /**
         * Which subject of theirs this is. An audio edition is a *different* subject in
         * their catalogue, so this is part of the identity of a playback: changing the
         * audio really does have to fetch another file, and without this in the key the
         * page would set the same target again and nothing would happen — which is the
         * owner's *“Audio পরিবর্তন করছি তখন সিলেক্ট হচ্ছে ঠিকই কিন্তু Audio পরিবর্তন হচ্ছে না”*.
         */
        val subjectId: String? = null,
        /** The edition the page asked for by name (`Hindi dub`), when it asked for one. */
        val editionName: String? = null,
    ) {
        fun sameStream(o: Target?): Boolean =
            o != null && o.type == type && o.id == id && o.season == season &&
                o.episode == episode && o.subjectId == subjectId && o.editionName == editionName
    }

    var target by mutableStateOf<Target?>(null)
        private set
    var sources by mutableStateOf<List<PlaySource>>(emptyList())
        private set
    var chosen by mutableStateOf<PlaySource?>(null)
        private set
    var status by mutableStateOf("")
        private set
    var ready by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var playing by mutableStateOf(true)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    /** The picture's own shape, so the floating windows are never the wrong size. */
    var aspect by mutableStateOf(16f / 9f)
        private set
    /** True while the floating window inside the app is showing (see [MiniWindow]). */
    var mini by mutableStateOf(false)
    /** Paused by the full screen player, which plays the same title on its own surface. */
    var handedOver by mutableStateOf(false)
        private set

    private var exo: ExoPlayer? = null
    private var attached: SurfaceView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resolveJob: Job? = null
    private var watchdog: Job? = null
    private var ticker: Job? = null
    private var attempt = 0
    private var containerAttempt = 0
    private var seekTarget = -1L
    private var wasPlaying = false

    /** The one player. Built on the application context, so no page can leak into it. */
    fun player(context: Context): ExoPlayer = exo ?: ExoPlayer.Builder(context.applicationContext)
        .setRenderersFactory(
            // Same rule as the full player: let Media3 walk to another decoder instead of
            // sitting in STATE_BUFFERING for ever on an HEVC/E-AC3 file this chip cannot
            // handle in hardware.
            DefaultRenderersFactory(context.applicationContext).setEnableDecoderFallback(true)
        )
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(20_000, 60_000, 1_500, 4_000)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()
        )
        .setTrackSelector(
            // The same lifted viewport as the full screen player: Media3's default refuses
            // any picture larger than the phone's panel, which is what kept a 1080p rung off
            // a 720p screen even on a fast line (owner, 2026-09-18). The line decides the
            // rung, not the glass.
            androidx.media3.exoplayer.trackselection.DefaultTrackSelector(context.applicationContext).apply {
                parameters = buildUponParameters()
                    .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
                    .build()
            }
        )
        .setBandwidthMeter(
            // Why a film used to OPEN blurry: with no history Media3 guesses a slow line,
            // so an adaptive stream started on its lowest rung. Assume a line that carries
            // 1080p; a genuinely slow one still adapts down within seconds.
            androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(context.applicationContext)
                .setInitialBitrateEstimate(6_000_000L)
                .build()
        )
        .build()
        .apply {
            playWhenReady = true
            addListener(listener)
            exo = this
            startTicker()
        }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            ready = state == Player.STATE_READY
            if (state == Player.STATE_READY) {
                duration = (exo?.duration ?: 0L).coerceAtLeast(0)
                status = ""
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }

        override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
            if (size.width > 0 && size.height > 0) {
                aspect = size.width.toFloat() / size.height.toFloat()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // While the full screen has borrowed this player ([lend]) that screen owns the
            // failover: two of them walking the server list on one player would fight.
            if (lent) return
            val playable = sources.filter { it.ok != false }
            val at = playable.indexOfFirst { it.url == chosen?.url }
            val ladder = containerLadder(chosen?.type, chosen?.mime)
            when {
                isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size -> {
                    containerAttempt += 1; startChosen()
                }
                attempt == 0 -> { attempt = 1; startChosen() }
                at >= 0 && at + 1 < playable.size -> {
                    chosen = playable[at + 1]; attempt = 0; containerAttempt = 0; startChosen()
                }
                else -> { failed = true; status = "" }
            }
        }
    }

    /**
     * Show this title, here. The same stream already running is left completely alone —
     * that is what makes moving between the page, the floating window and the full screen
     * free — and anything else becomes a new playback.
     */
    fun open(context: Context, want: Target, resumeFrom: Long = -1L) {
        val p = player(context)
        if (want.sameStream(target)) {
            // Back on a full page: the floating window steps aside, the film does not stop.
            mini = false
            handedOver = false
            if (resumeFrom > 3000 && kotlin.math.abs(p.currentPosition - resumeFrom) > 2500) {
                p.seekTo(resumeFrom)
            }
            if (!p.isPlaying) p.play()
            return
        }
        saveProgress()
        resolveJob?.cancel()
        watchdog?.cancel()
        target = want
        sources = emptyList()
        chosen = null
        ready = false
        failed = false
        handedOver = false
        mini = false
        attempt = 0
        containerAttempt = 0
        position = 0L
        duration = 0L
        status = "Finding the best server"
        seekTarget = resumeFrom
        p.stop()
        p.clearMediaItems()
        resolveJob = scope.launch { resolve(context, want) }
        startWatchdog()
    }

    /** The full screen player is taking over: stop making sound, keep everything else. */
    fun handOver() {
        handedOver = true
        exo?.pause()
        saveProgress()
    }

    /**
     * A PAGE IS IN FRONT OF THE VIEWER AGAIN, SO THE HAND-OVER IS OVER
     * =============================================================================
     * THE OWNER, 2026-09-20: *“একটার পর একটা লম্বা ভিডিও খুলে Back দিলে PIP আসে না, আগের ছোটো
     * পর্দার ভিডিওগুলো একটার পর একটা ফিরে আসে”*.
     *
     * [handedOver] is what the shell reads to decide whether Back shrinks the film into the
     * floating window, and the full screen player is what raises it. It used to be lowered
     * only when a new stream opened or when the full screen player handed the picture back
     * — and that hand-back runs only when the watch page coming forward is the one the note
     * was written for. Every other way home left it raised, so the next Back saw a hand-over
     * that had already finished and walked the stack back through the earlier watch pages
     * instead of shrinking the film. The page that owns the live stream now says so itself.
     */
    fun claimPage() { handedOver = false }

    /**
     * True while the full screen player is drawing on this very player — see [lend].
     *
     * Deliberately a plain field, not Compose state: [lend] is called while the full screen
     * player is being composed, and a composition must not write to state something else is
     * reading in the same pass.
     */
    @Volatile
    var lent: Boolean = false
        private set

    /**
     * ONE PLAYER FOR BOTH SCREENS, SO NEITHER DIRECTION LOADS AGAIN
     * =========================================================================
     * THE OWNER, 2026-09-18: *“ছোটো পর্দা থেকে বড় পর্দায় গেলে আবার লোডিং নিয়ে চালু হয় আর বড় পর্দা
     * থেকে ছোটো পর্দায় গেলেও একই সমস্যা কিন্তু Moviebox এ এরকম কোনো ক্ষেত্রেই লোডিং নেয় না”*.
     *
     * He is right, and the reason was structural: the full screen was a SECOND ExoPlayer. It
     * was handed the same address and the same position, so it looked seamless in code and
     * cost a full open — connect, buffer, first frame — in the hand, twice per round trip.
     * Their app has no such moment because it has one player and simply moves the picture to
     * another surface, which is exactly what this does now.
     *
     * The full screen player asks for the running player here. It gets it only when the very
     * same episode is loaded and playable; anything else (a different title, a download, a
     * failed playback) still builds its own, so nothing that worked stops working.
     */
    fun lend(type: String, id: Int, season: Int?, episode: Int?): ExoPlayer? {
        val p = exo ?: return null
        val t = target ?: return null
        if (t.type != type || t.id != id || t.season != season || t.episode != episode) return null
        if (chosen == null || failed) return null
        if (p.currentMediaItem == null) return null
        lent = true
        return p
    }

    /**
     * The full screen player is closing: the same picture comes back to this page's surface.
     *
     * Its surface is dropped (a destroyed SurfaceView must not be held), the position is
     * already this player's own, and playback simply continues — there is nothing to load.
     */
    fun takeBack() {
        lent = false
        handedOver = false
        saveProgress()
        val p = exo ?: return
        /*
         * THE PICTURE IS NEVER WIPED HERE (owner, 2026-09-21)
         * ---------------------------------------------------------------------------
         * *“বড় পর্দায় ভিডিও চালু করে Back করার কারণে যে ছোটো পর্দায় ভিডিও চালু হয়ে যায় তখন
         * পর্দাটা কেনো যেনো কালো হয়ে যায় কিন্তু সাউন্ড ঠিকই আসে.”*
         *
         * Measured off his own recording, and he is right: the picture area sits black
         * (74% of it under 18/255) from 4.0 s to the end while the audio runs on.
         *
         * This function used to clear the video surface and then put the page's surface
         * back. The two land in the same frame when Back brings the watch page forward,
         * and the order is not guaranteed: the page composes first and attaches its
         * surface, then this runs and CLEARS the surface it had just attached. The player
         * is left drawing nowhere, so sound continues and the screen is black — exactly
         * what he filmed. Nothing is cleared now; the page's own surface is simply
         * confirmed, and a surface that is gone takes care of itself, because ExoPlayer
         * drops a released surface by itself.
         */
        attached?.let { runCatching { p.setVideoSurfaceView(it) } }
        if (!p.isPlaying) p.play()
    }

    /** Back from the full screen player: carry its position onto this surface. */
    fun resumeAfterFullscreen(positionMs: Long) {
        handedOver = false
        val p = exo ?: return
        if (positionMs > 3000 && kotlin.math.abs(p.currentPosition - positionMs) > 2500) {
            p.seekTo(positionMs)
        }
        p.play()
    }

    fun playPause() {
        val p = exo ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun seekTo(ms: Long) { exo?.seekTo(ms.coerceAtLeast(0)) }

    /**
     * The app went away without the floating window: stop, remember that it was playing,
     * and continue on the way back. Nobody is watching a video they cannot see, and the
     * battery report of 2026-08-24 is why this is not left running.
     */
    fun pauseForBackground() {
        wasPlaying = exo?.isPlaying == true
        exo?.pause()
        saveProgress()
    }

    fun resumeFromBackground() {
        if (!wasPlaying || handedOver) return
        wasPlaying = false
        exo?.play()
    }

    /** The fine part of a volume drag, the same way the full screen player does it. */
    fun setVolume(gain: Float) { exo?.volume = gain.coerceIn(0f, 1f) }

    /**
     * How fast the film runs. Used by press-and-hold on the small picture, which the full
     * screen has always had and the small one did not (owner, 2026-09-18: *“ছোটো পর্দায় Tap
     * করে ধরে রাখলে যে 2X এ চলে … ছোটো পর্দায় নাই”*).
     */
    fun setSpeed(speed: Float) {
        runCatching { exo?.setPlaybackSpeed(speed.coerceIn(0.25f, 4f)) }
    }

    fun nudge(deltaMs: Long) {
        val p = exo ?: return
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0, p.duration.coerceAtLeast(0)))
    }

    /** The viewer dismissing playback: this is the only thing that ends it. */
    fun close() {
        saveProgress()
        resolveJob?.cancel(); watchdog?.cancel()
        mini = false
        handedOver = false
        target = null
        sources = emptyList(); chosen = null
        ready = false; failed = false; status = ""
        position = 0L; duration = 0L
        attached = null
        exo?.let { it.stop(); it.clearVideoSurface(); it.clearMediaItems() }
    }

    /** True when there is something to show in a floating window. */
    val live: Boolean get() = target != null && chosen != null && !failed

    /**
     * WHICH LANGUAGE EDITION IS PLAYING, BY NAME
     * -------------------------------------------------------------------------
     * THE OWNER, 2026-09-18: *“এখানে ছোটো পর্দার পেজে টাইটেল অনুযায়ী সঠিক দেখালেও ভিডিওর Audio
     * কাজ করছে অন্য ভাষায়”* (his example: `Lenin [Hindi]`).
     *
     * The name of the copy that is running — from the copy's own label when the library
     * named it, otherwise from the row's title. Every label the app shows for the audio of
     * this playback comes from here, so the page, the small player and the full screen
     * cannot disagree about what is being heard.
     */
    val editionName: String? get() = editionLanguage(chosen?.label) ?: editionOfTitle(target?.titleHint)

    // ------------------------------------------------------------------ surfaces

    fun attach(view: SurfaceView) {
        val p = exo ?: return
        attached = view
        p.setVideoSurfaceView(view)
        p.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
    }

    fun detach(view: SurfaceView) {
        if (attached === view) {
            attached = null
            runCatching { exo?.clearVideoSurface() }
        }
    }

    // ------------------------------------------------------------------ internals

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                val p = exo
                if (p != null) {
                    position = p.currentPosition
                    if (p.duration > 0) duration = p.duration
                }
                delay(500)
            }
        }
    }

    private fun saveProgress() {
        val t = target ?: return
        val p = exo ?: return
        runCatching {
            Settings.saveProgress(t.type, t.id, t.season, t.episode, p.currentPosition, p.duration, t.mbId)
        }
    }

    /** Point the player at [chosen], keeping the position it already had. */
    private fun startChosen() {
        val p = exo ?: return
        val s = chosen ?: return
        val http = httpFactory(s.headers)
        val ladder = containerLadder(s.type, s.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val item = MediaItem.Builder().setUri(s.url).apply { if (mime != null) setMimeType(mime) }.build()
        val keep = p.currentPosition
        p.setMediaSource(DefaultMediaSourceFactory(http).createMediaSource(item))
        p.prepare()
        val t = target
        val resume = when {
            seekTarget >= 0 -> seekTarget
            keep > 3000 -> keep
            t != null -> Settings.loadProgress(t.type, t.id, t.season, t.episode, t.mbId)
            else -> 0L
        }
        if (resume > 3000) p.seekTo(resume)
        seekTarget = -1L
        status = ""
        if (!handedOver) p.play()
    }

    private fun use(pick: PlaySource?) {
        if (pick == null) return
        val was = chosen?.url
        chosen = pick
        failed = false
        status = ""
        if (was != pick.url || !ready) { attempt = 0; containerAttempt = 0; startChosen() }
    }

    /**
     * Find servers for [want] — the same three-way race the watch page always ran, moved
     * here so it survives the page: the gateway's quick answer, its measured sheet, and
     * the origin library asked on the handset (the gateway's own datacentre is blocked by
     * it, measured 2026-09-03).
     */
    private suspend fun resolve(context: Context, want: Target) {
        /*
          * THE COPY THAT MATCHES THE ROW'S OWN LANGUAGE (owner, 2026-09-18)
          * -----------------------------------------------------------------------------
          * *“Lenin [Hindi] এটা যখন চালু করলাম তখন দেখি … ভিডিওর Audio কাজ করছে অন্য ভাষায়”*.
          *
          * A resolve collects every language edition of the same film, and until now this
          * player took whichever one had been PROVEN playable first (`bestOf`) — so the
          * `[Hindi]` row could open the copy the library labels English, and the audio pill
          * then honestly reported English over a row that promised Hindi. The full screen
          * player has always preferred the row's own edition (`bestOfEdition`); the app's
          * player, which is the one that starts every film since 1.2.6, did not. It does
          * now, and “something rather than nothing” is still kept: if no copy of that
          * edition plays, the best of the rest is used.
          */
        val edition = wantedEditionName(want.editionName, editionOfTitle(want.titleHint))
        /*
         * WHICH COPY IS THIS EDITION, BEYOND ARGUMENT (owner, 2026-09-24)
         * -----------------------------------------------------------------------------
         * *“যেই অডিও দেখায় সেই অনুযায়ী অডিও না চলে অন্য ভাষায় চলা”*. The edition the page
         * asked for is a subject in their catalogue, and every copy carries its subject in
         * its own id — so the choice is made on that first and on the label's wording only
         * where there is no subject to compare. Two editions the catalogue names by their
         * code alone (`esla dub`, `ptbr dub`) have no readable label at all, and those were
         * exactly the ones that used to fall back to the title's own language.
         */
        val wantSubject = want.subjectId
        val warm = PlayCache.get(want.type, want.id, want.season, want.episode)?.sources.orEmpty()
        if (warm.isNotEmpty()) {
            sources = warm
            bestOfEditionOf(warm, wantSubject, edition)?.let { use(it) }
        }
        val mbEntry = MbRegistry.get(want.id)
        val mbOnly = mbEntry != null
        /*
         * THE FIRST FRAME DOES NOT WAIT FOR THE WHOLE CATALOGUE (owner, 2026-09-24)
         * -----------------------------------------------------------------------------
         * *“Moviebox এর চেয়ে বেশি লোডিং নিয়ে ভিডিও চালু হওয়া”*. The edition that was opened
         * comes back on its own, one call deep, and starts here; its sibling editions and
         * the server race go on behind the picture. Guarded on the playback still being
         * this one, so an answer for a title the viewer has already left cannot start.
         */
        val startEarly: (List<PlaySource>) -> Unit = { quick ->
            scope.launch {
                if (want.sameStream(target) && quick.isNotEmpty()) {
                    sources = (quick + sources).distinctBy { it.url }
                    if (chosen == null) {
                        val pick = bestOfEditionOf(quick, wantSubject, edition)
                            ?: quick.firstOrNull { it.usable }
                        if (pick != null) use(pick)
                    }
                }
            }
        }
        val mbJob = scope.async(Dispatchers.IO) {
            runCatching {
                val mb = mbEntry
                if (mb != null) MovieBoxClient.resolve(
                    want.type, mb.title, mb.year, want.season, want.episode, startIndex = 1,
                    knownSubjectId = mb.subjectId, knownDetailPath = mb.detailPath,
                    expectMin = want.runtimeMin,
                    onPartial = startEarly,
                ) else if (want.titleHint.isNotBlank()) {
                    var facts = TitleFacts.get(want.type, want.id)
                    if (facts == null && want.id > 0) {
                        runCatching { Api.title(want.type, want.id) }.getOrNull()?.let { d ->
                            TitleFacts.put(want.type, want.id, d.year, d.runtime, d.originalTitle)
                            facts = TitleFacts.get(want.type, want.id)
                        }
                    }
                    MovieBoxClient.resolve(
                        want.type, want.titleHint, facts?.year, want.season, want.episode,
                        startIndex = 900,
                        expectMin = want.runtimeMin ?: facts?.runtimeMin,
                        originalTitle = facts?.originalTitle,
                        onPartial = startEarly,
                    )
                } else emptyList()
            }.getOrNull().orEmpty()
        }
        if (chosen == null && !mbOnly) {
            runCatching { Api.play(want.type, want.id, want.season, want.episode) }
                .onSuccess {
                    if (it.sources.isNotEmpty()) {
                        sources = it.sources
                        if (it.sources.any { s -> s.ok == true }) {
                            use(bestOfEditionOf(it.sources, wantSubject, edition))
                        }
                    }
                }
        }
        if (!mbOnly) runCatching { Api.play(want.type, want.id, want.season, want.episode, full = true) }
            .onSuccess { full ->
                if (full.sources.isNotEmpty()) {
                    PlayCache.put(want.type, want.id, want.season, want.episode, full)
                    sources = full.sources
                    val best = bestOfEditionOf(full.sources, wantSubject, edition)
                    // Only while nothing has been started. Swapping the source under a
                    // picture that is already opening is a reload the viewer sees, and
                    // since the edition it asked for now starts within one call, there is
                    // always something opening by the time this answer lands.
                    if (best != null && chosen == null) use(best)
                }
            }
        val found = runCatching { mbJob.await() }.getOrNull().orEmpty()
        if (found.isNotEmpty()) {
            val merged = (found + sources).distinctBy { it.url }
            sources = merged
            // Start on the edition that was asked for as soon as it is here. The race
            // below settles the ORDER the failover walks; it is no longer something the
            // viewer waits behind, because a race that takes up to three and a half
            // seconds in front of the picture is most of the gap he measured against the
            // reference app.
            if (chosen == null) {
                val first = bestOfEditionOf(merged, wantSubject, edition)
                    ?: merged.firstOrNull { it.ok != false }
                    ?: merged.firstOrNull { it.usable }
                if (first != null) use(first)
            }
            val ordered = runCatching {
                SourceRace.order(
                    merged,
                    want = SourceRace.wantedEditionOf(want.editionName, want.titleHint),
                    wantSubject = wantSubject,
                )
            }.getOrNull() ?: merged
            PlayCache.put(want.type, want.id, want.season, want.episode, PlayResponse(sources = ordered))
            sources = ordered
            val pick = bestOfEditionOf(ordered, wantSubject, edition)
                ?: ordered.firstOrNull { it.ok != false }
                ?: ordered.firstOrNull { it.usable }
            if (pick != null && chosen == null) use(pick) else if (chosen != null) {
                failed = false; status = ""
            }
        }
        if (chosen == null) {
            failed = true
            // What to say when a season or an episode was never published: the library's
            // own answer, never “could not reach” for something it simply does not hold.
            val subject = MbRegistry.get(want.id)?.subjectId ?: want.mbId
            val have = MbAvailability.seasonSummary(subject)
            // Their own season-info, asked now if it was never asked before: an episode
            // past a season's `maxEp` has no file at all, and saying “could not reach”
            // for it sends the viewer looking for a fault in their connection.
            val isSeries = want.type == "tv"
            val wantSeason: Int? = want.season
            val wantEpisode: Int? = want.episode
            var maxEp = MbAvailability.maxEpOf(subject, wantSeason)
            if (maxEp == null && isSeries && !subject.isNullOrBlank()) {
                runCatching { MovieBoxClient.seasonsOf(subject) }
                maxEp = MbAvailability.maxEpOf(subject, wantSeason)
            }
            val knownSeasons = MbAvailability.seasonsOf(subject)
            val seasonMissing = isSeries && wantSeason != null &&
                knownSeasons.isNotEmpty() && !knownSeasons.contains(wantSeason)
            val episodeMissing = isSeries && maxEp != null && wantEpisode != null &&
                wantEpisode > maxEp
            status = when {
                episodeMissing ->
                    if (maxEp == 1) "This season has one episode in the library so far."
                    else "The library has " + maxEp + " episodes in this season so far."
                seasonMissing && have.isNotEmpty() ->
                    "This season is not in the library yet. The ones it has: Season " + have + "."
                mbOnly -> "Could not reach MovieHouse"
                else -> "No server has this yet"
            }
        }
    }

    /**
     * Fail over on a silent stall, not only on a thrown error: a file whose audio this
     * device cannot decode never raises an error, it simply never becomes ready.
     */
    private fun startWatchdog() {
        watchdog?.cancel()
        watchdog = scope.launch {
            var stalledFor = 0
            while (true) {
                delay(1000)
                val p = exo ?: continue
                val stuck = !ready && p.playWhenReady && !failed && chosen != null && !handedOver
                stalledFor = if (stuck) stalledFor + 1 else 0
                val grace = chosen?.stallGraceSec ?: 9
                if (stalledFor < grace) continue
                stalledFor = 0
                val playable = sources.filter { it.ok != false }
                val at = playable.indexOfFirst { it.url == chosen?.url }
                if (at >= 0 && at + 1 < playable.size) {
                    seekTarget = p.currentPosition
                    chosen = playable[at + 1]
                    attempt = 0; containerAttempt = 0
                    startChosen()
                }
            }
        }
    }
}
