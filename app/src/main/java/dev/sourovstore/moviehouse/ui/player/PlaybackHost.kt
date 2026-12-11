package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import android.media.audiofx.Equalizer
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
import dev.sourovstore.moviehouse.ui.live.LiveSession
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
/** What the viewer reads when MovieBox answered with only its "Update now" advert (1.2.49). */
internal const val DECOY_MESSAGE =
    "Right now this one sends only an advert instead of the video, so it cannot play. " +
        "Try another language version of this title, or try again later."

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
        /**
         * The same playback, allowing for a page that does not know everything yet.
         *
         * A page coming forward out of the floating window is composed from nothing: its
         * subject and its edition are read from the network and are null for the first
         * frames of its life. Comparing those nulls as differences is what made the host
         * stop the running film and start it again at 0:00 when the window was expanded
         * (owner, 2026-09-25). An unknown on either side means “this title, as it is
         * playing”; an explicit edition switch always states its subject, so it still
         * counts as a different stream.
         */
        fun sameStream(o: Target?): Boolean =
            o != null && o.type == type && o.id == id && o.season == season &&
                o.episode == episode &&
                (subjectId == null || o.subjectId == null || o.subjectId == subjectId) &&
                (editionName == null || o.editionName == null || o.editionName == editionName)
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
    /**
     * The buffer ahead is (nearly) empty while the player waits — the one state a
     * loading wheel honestly means. A surface hand-over (big picture back to
     * small) flips the player through BUFFERING with half a minute of film
     * already downloaded; that is not a wait, and no wheel should say it is.
     * Read off the buffer itself, never a timer (owner, 2026-12-03: a spinner
     * must be automatic, not forced). Kept current by the ticker.
     */
    var starved by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    /**
     * The film played to its end. Not "loading": every spinner reads `!ready`, and an ended
     * film is not ready, so the finished film sat under a spinner that never went away
     * (lab, 2026-09-29, a download watched to its last second).
     */
    var ended by mutableStateOf(false)
        private set
    /**
     * The sleep timer (owner design round, 2026-12-02), held here rather than in either
     * player screen because BOTH screens offer it — the full screen's More page and the
     * small picture's Settings sheet — and a timer set on one must be the timer the
     * other sees. A clock deadline ([sleepDeadline], epoch ms, 0 = none), the minutes
     * it was set with ([sleepMins], for the sheets' picked row), or armed to stop at
     * this title's end ([sleepAtEnd]). A timer is for tonight, never a preference, so
     * none of this is written to Settings.
     */
    var sleepDeadline by mutableLongStateOf(0L)
    var sleepMins by mutableIntStateOf(0)
    var sleepAtEnd by mutableStateOf(false)

    /**
     * The equaliser riding on this player's sound (2026-12-02), owned here for the
     * same reason as the timer: both player screens offer the pick, and an audio
     * session can carry only one. [applyEq] (re)builds it from Settings' picked
     * preset; it is called when a film becomes ready (a live session at last) and
     * whenever a sheet changes the pick. Best effort by design — a handset whose
     * audio path refuses an effect simply plays without one, never fails for it.
     */
    private var eq: Equalizer? = null
    private var eqIsCustom = false

    fun applyEq() {
        runCatching { eq?.release() }
        eq = null
        eqIsCustom = false
        val preset = Settings.eqPreset
        val px = exo ?: return
        if (preset < 0 && preset != -2) return
        eq = runCatching {
            Equalizer(0, px.audioSessionId).apply {
                enabled = true
                if (preset == -2) {
                    val levels = parseEqCustom()
                    eqIsCustom = true
                    for (b in 0 until minOf(numberOfBands.toInt(), levels.size)) {
                        setBandLevel(b.toShort(), levels[b])
                    }
                } else {
                    usePreset(preset.toShort())
                }
            }
        }.getOrNull()
        if (eq == null) eqIsCustom = false
    }

    private fun parseEqCustom(): List<Short> =
        Settings.eqCustom.split(",").mapNotNull { it.trim().toShortOrNull() }

    /** The equaliser's shape and the levels Custom starts from. */
    data class EqBandData(val freqsHz: List<Int>, val minMb: Int, val maxMb: Int, val levels: List<Int>)

    /**
     * Band count, level range and centre frequencies, plus the levels the Custom
     * sliders should open with: the saved mix when Custom is on, the playing
     * preset's own band levels when a preset is on (so switching over continues
     * from what the viewer already hears instead of jumping to flat), or flat
     * when off. Null when this phone offers no equaliser.
     */
    fun eqBandData(): EqBandData? {
        val px = exo ?: return null
        return runCatching {
            val probe = Equalizer(0, px.audioSessionId)
            try {
                val bands = probe.numberOfBands.toInt()
                if (bands <= 0) return@runCatching null
                val range = probe.bandLevelRange
                val preset = Settings.eqPreset
                if (preset >= 0) probe.usePreset(preset.toShort())
                val stored = parseEqCustom()
                val levels = (0 until bands).map { b ->
                    when {
                        preset == -2 && b < stored.size -> stored[b].toInt()
                        preset >= 0 -> probe.getBandLevel(b.toShort()).toInt()
                        else -> 0
                    }
                }
                EqBandData(
                    freqsHz = (0 until bands).map { probe.getCenterFreq(it.toShort()) / 1000 },
                    minMb = range[0].toInt(), maxMb = range[1].toInt(), levels = levels,
                )
            } finally {
                probe.release()
            }
        }.getOrNull()
    }

    /** Switch to the viewer's own mix, seeded from whatever is playing now. */
    fun activateCustom() {
        val d = eqBandData() ?: return
        Settings.updateEqCustom(d.levels.joinToString(","))
        Settings.updateEqPreset(-2)
        applyEq()
    }

    /**
     * One band of the custom mix moved: the levels are kept, and the change is
     * pushed to the live equaliser when there is one — a drag must be heard at
     * once, not on the next film.
     */
    fun setCustomBand(band: Int, levelMb: Int, all: List<Int>) {
        Settings.updateEqCustom(all.joinToString(","))
        if (Settings.eqPreset != -2) { Settings.updateEqPreset(-2); applyEq(); return }
        val e = eq
        if (e != null && eqIsCustom) {
            runCatching { e.setBandLevel(band.toShort(), levelMb.toShort()) }
        } else {
            applyEq()
        }
    }

    /** The phone's own equaliser preset names, for the pick sheets; empty when refused. */
    fun eqPresetNames(): List<String> {
        val px = exo ?: return emptyList()
        return runCatching {
            val probe = Equalizer(0, px.audioSessionId)
            val names = (0 until probe.numberOfPresets).map { probe.getPresetName(it.toShort()) }
            probe.release()
            names
        }.getOrDefault(emptyList())
    }
    /**
     * False until the player really is playing. It used to start life as `true`, which is
     * how Home pressed during the wait before the first frame opened a floating window over
     * a black rectangle (owner, 2026-09-25).
     */
    var playing by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    /** The picture's own shape, so the floating windows are never the wrong size. */
    var aspect by mutableStateOf(16f / 9f)
        private set
    /** The subtitle line on screen this second, for every surface of this playback. */
    var cueText by mutableStateOf("")
        private set
    /**
     * True once this playback has really begun — the player reached READY and there is a
     * picture. Everything that follows the viewer out of the page (both floating windows)
     * is gated on it: *“ভিডিও শুরু না হওয়া অবধি যেনো কখনোই Back করলে PIP ও চালু না হয়”*
     * (owner, 2026-09-25). Cleared whenever a new stream is opened.
     */
    var started by mutableStateOf(false)
        private set

    /** Playing, or rebuffering with "play" still on: the film is running as far as the viewer is concerned. */
    val wantsToPlay: Boolean
        get() = exo?.let { it.isPlaying || (it.playWhenReady && it.playbackState == Player.STATE_BUFFERING) } ?: false

    /** True while the floating window inside the app is showing (see [MiniWindow]). */
    var mini by mutableStateOf(false)
    /** Paused by the full screen player, which plays the same title on its own surface. */
    var handedOver by mutableStateOf(false)
        private set

    private var exo: ExoPlayer? = null
    /** Kept from the first [player] call, for what has to happen without a page (BackgroundPlay). */
    private var appContext: Context? = null
    private var attached: SurfaceView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var resolveJob: Job? = null
    private var watchdog: Job? = null
    /** Copies that raised a real player error this playback: a stall is not one of these. */
    private val errored = HashSet<String>()
    /**
     * Copies whose every error this playback was the LINE (2xxx: connection, timeout, bad
     * HTTP answer) — the copy itself was never shown to be bad. See the exhausted branch of
     * [onPlayerError]: measured 2026-09-29 (p24), one 2001 on Server 1's DASH wrote it off,
     * the two mp4 copies then failed to decode, and the floating window closed with the
     * DASH — the one copy that had played for ten minutes — never tried again.
     */
    private val lineOnly = HashSet<String>()
    private var lineRetries = 0
    private val hardErrored = HashSet<String>()
    private var lastLineRetryAt = 0L
    /** Set once failover has run out, so the last hope is left alone to finish loading. */
    private var lastHope = false
    private var ticker: Job? = null
    private var attempt = 0
    private var containerAttempt = 0
    /**
     * When the viewer last moved the film themselves.
     *
     * A SEEK IS NOT A STALL (owner, 2026-09-28: *“ভিডিও কাটাকাটি করে দেখতে গেলে তাূের চেয়ে বেশি
     * লোডিং নেয় নাকি”*). Measured on the lab handset over four titles, two scrubs each: the
     * buffer a scrub empties on purpose arrived here as a rebuffer, two scrubs inside half a
     * minute counted as “this line cannot carry this copy”, and the app then moved the whole
     * playback to another server — 13,954 ms of black for one scrub, with
     * `host.rescue … -> Server 2 mp4 1080p` in the trace. Filling a buffer the viewer
     * emptied is the normal cost of a scrub, not evidence against the server.
     */
    @Volatile private var lastSeekAt = 0L

    /** Rebuffers seen since this copy started playing, and when the last one was. */
    private var rebuffers = 0
    private var lastRebufferMs = 0L
    /** Set once this playback has already been rescued onto a single-file copy. */
    private var escaped = false
    /** True while the adaptive stream has no lower rung left to step down to. */
    @Volatile private var onLowestRung = true
    /** The rung the picture on screen really is, for failover to defend. */
    @Volatile private var playingRung = 0

    /**
     * The rung on screen, readable by the pages.
     *
     * A page that starts a new playback of the SAME film in another language hands this
     * back in as [open]'s `keepRung`, so the picture the viewer was watching survives the
     * language change (owner, 2026-09-28: *“যেকোনোকিছু … পরিবর্তন করুক … বাকি সবকিছুই ঠিক
     * রেখে”*).
     */
    val rungNow: Int get() = playingRung

    /**
     * The picture size this playback must keep if it can — 0 for "no preference".
     *
     * Set only when a page asks for one, and used by every copy choice this playback makes
     * (the warm cache, the gateway's two answers and the origin's own list), so the film
     * cannot open on a 480p copy of the language that was asked for while a 1080p copy of
     * it sits in the same sheet.
     */
    @Volatile private var wantRung = 0

    /** The line's current best number, for an opening pick (see PlaybackRules.openingFile). */
    private fun openingEstimate(): Long = appContext?.let { LineSpeed.estimateBps(it) } ?: 0L
    /** Rungs this playback has already been rescued at: one rescue per rung, never a loop. */
    private val rescuedRungs = HashSet<Int>()
    private var seekTarget = -1L
    private var wasPlaying = false

    private val LINE_WAITS = longArrayOf(1500, 3000, 5000, 10_000, 15_000, 20_000)

    /** The copy to go back to when everything else failed for real — see [lineOnly]. */
    private fun lineRetryTarget(playable: List<PlaySource>, rung: Int): PlaySource? {
        if (android.os.SystemClock.elapsedRealtime() - lastLineRetryAt > 120_000L) lineRetries = 0
        if (lineRetries >= LINE_WAITS.size) return null
        return failoverTarget(playable.filter { it.url in lineOnly && it.url !in hardErrored }, null, rung)
    }

    /** The one player. Built on the application context, so no page can leak into it. */
    fun player(context: Context): ExoPlayer = exo ?: ExoPlayer.Builder(context.applicationContext)
        .setRenderersFactory(
            // Same rule as the full player: let Media3 walk to another decoder instead of
            // sitting in STATE_BUFFERING for ever on an HEVC/E-AC3 file this chip cannot
            // handle in hardware.
            // EXTENSION_RENDERER_MODE_ON: the phone's own decoders first, the bundled FFmpeg audio
            // decoder only for a track nothing on the phone can play (E-AC3/AC-3/DTS/TrueHD on most
            // 4K files; measured 2026-10-10: the 2160p copy played its picture in silence).
            DefaultRenderersFactory(context.applicationContext).setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        )
        /*
         * SCRUBBING (owner, 2026-09-28: "কাটাকাটি করে দেখতে গেলে তাদের চেয়ে বেশি লোডিং নেয় নাকি")
         * ---------------------------------------------------------------------------
         * Measured on the lab handset, four titles, one seek each: 6,803 / 4,521 / 4,020 /
         * 118 ms of black before the picture came back. Media3's default is an EXACT seek:
         * it fetches from the keyframe before the target and then decodes forward to the
         * frame the finger asked for, silently, before showing anything. Every player a
         * viewer compares us with (theirs included) shows the nearest keyframe instead —
         * the picture is back at once and at most a couple of seconds off where the finger
         * landed, which is what a scrub is for.
         */
        .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        /*
         * BACKGROUND PLAY (owner, 2026-09-29 — see BackgroundPlay). A film that may go on
         * playing with the screen off needs what every media app has: audio focus (a call
         * or another player pauses it), a pause when the headphones come out, and a wake
         * lock while it streams. ±10 s is what the notification's seek buttons move.
         */
        .setAudioAttributes(
            androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(androidx.media3.common.C.WAKE_MODE_NETWORK)
        .setSeekBackIncrementMs(10_000)
        .setSeekForwardIncrementMs(10_000)
        .setLoadControl(
            DefaultLoadControl.Builder()
                /*
                 * MEASURED, NOT ASSUMED (2026-09-27)
                 * -----------------------------------------------------------------
                 * 1.2.25 — the build the owner says never stalled — ran 20/60 s with a
                 * 1.5 s start and a 4 s rebuffer, and on the lab handset it opened with
                 * 31.2 SECONDS of video already buffered and stalled zero times in 150 s.
                 * The 30/90 s pair written on 2026-09-26 rested on a 3 Mbit/s throttle
                 * that, re-checked the next day, had never actually been applied, so the
                 * proven pair comes back. `2_500` is the one number raised from 1.2.25's
                 * (1_500): measured 2026-09-27, starting on a second and a half of video
                 * let the picture appear at 8.4 s and then stop for 2.1 s while the rest
                 * of the first segment landed. Two and a half seconds of video in hand
                 * before the first frame is what removes that, and `4_000` is what keeps
                 * a stall from turning into a second one.
                 */
                .setBufferDurationsMs(20_000, 60_000, 2_500, 4_000)
                // Bytes win over time (2026-12-11, the OOM crash rows): the durations
                // above are the measured pair and stay, but they may no longer fill a
                // small phone's whole heap — see PlayerBufferBudget.
                .setTargetBufferBytes(PlayerBufferBudget.targetBytes(PlayerBufferBudget.heapMb(context)))
                .setPrioritizeTimeOverSizeThresholds(false)
                /*
                 * −10 s WITHOUT A RELOAD (owner, 2026-09-29: *“PIP তে ১০ সেকেন্ড করে কাটাকাটি
                 * করে দেখা হচ্ছে তখন … ভিডিও একটু থেমে থাকে”*). Media3 throws away every
                 * byte it has played, so each step BACK fetched the segment again from the
                 * origin — the silent pause he saw in the window. The full screen player has
                 * kept the last 30 s since 1.2.2x; this one, which plays the page and both
                 * floating windows, never did. About 8 MB at 1080p.
                 */
                .setBackBuffer(PlayerBufferBudget.backBufferMs(PlayerBufferBudget.heapMb(context)), true)
                .build()
        )
        .setTrackSelector(
            // The same lifted viewport as the full screen player: Media3's default refuses
            // any picture larger than the phone's panel, which is what kept a 1080p rung off
            // a 720p screen even on a fast line (owner, 2026-09-18). The line decides the
            // rung, not the glass.
            androidx.media3.exoplayer.trackselection.DefaultTrackSelector(
                context.applicationContext,
                /*
                 * HOW FAST THE RUNG MAY CLIMB (owner, 2026-09-26)
                 * ---------------------------------------------------------------------
                 * *“চলতে চলতেই লোডিং নেয় মানে আটকে আটকে চলে”*. Measured at 3 Mbit/s on the
                 * lab handset: the film opened, Media3 measured the first segments as fast,
                 * climbed to the 1080 rung (2.2 Mbit/s of video plus audio) and the next
                 * 10-second segment then took longer to fetch than it lasts — the buffer
                 * drained and the picture stopped, twice in the first minute.
                 *
                 * RE-MEASURED 2026-09-27, and the diagnosis above was wrong twice over.
                 * Their segments are 6.0 s, not 10 s, and the real fault was never the
                 * climb: their DASH host caps ONE connection at ~0.53 Mbit/s, so the
                 * 1080p rung (1.6 Mbit/s) could not arrive however slowly it was climbed
                 * — raising the estimate to 6 Mbit/s produced a 30.7 s stall, the proof
                 * that this knob was the wrong one. LaneDataSource fetches each segment
                 * in several ranges at once (4.2-5.5 Mbit/s measured), so the line really
                 * does carry the top rung and the selector may trust what it measures:
                 * 10 s of evidence before a climb, 75% of the measured rate.
                 */
                androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection.Factory(
                    10_000, 25_000, 25_000, 0.75f,
                ),
            ).apply {
                parameters = buildUponParameters()
                    .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
                    .build()
            }
        )
        .setBandwidthMeter(
            // Why a film used to OPEN blurry: with no history Media3 guesses a slow line,
            // so an adaptive stream started on its lowest rung. 2.5 Mbit/s is not a wish:
            // it is the lower end of what six lanes measured against the origin's own DASH
            // host on 2026-09-27 (2.38 Mbit/s at six, 4.22 at twelve), from Bangladesh as
            // well as from here. A genuinely slow line still adapts down within seconds.
            // 2026-10-31: one app-wide meter whose first guess is this line's own last
            // measurement (LineSpeed / StartRate); 2.5 Mbit/s only when nothing is known yet.
            LineSpeed.meter(context)
        )
        .build()
        .apply {
            playWhenReady = true
            addListener(listener)
            exo = this
            appContext = context.applicationContext
            startTicker()
        }

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            Perf.mark("host.state=" + when (state) {
                Player.STATE_IDLE -> "IDLE"; Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"; else -> "ENDED"
            } + " pos=" + (exo?.currentPosition ?: -1) + " buf=" + (exo?.bufferedPosition ?: -1))
            ready = state == Player.STATE_READY
            ended = state == Player.STATE_ENDED
            // A live audio session at last: (re)apply the equaliser's picked preset.
            if (state == Player.STATE_READY) applyEq()
            // "Delete finished downloads" (Settings): a download watched to its end frees its space.
            if (state == Player.STATE_ENDED) offlineId?.let { id -> appContext?.let { deleteWatchedDownload(it, id) } }
            // A series moves on by itself on the page's picture and in the floating window
            // too, not only on the full screen (which runs its own copy while it holds the
            // player, hence !lent). See UpNext. The sleep timer's end-of-title arm stands
            // in front of all of it: armed means this title's end is where playback stops.
            if (state == Player.STATE_ENDED && sleepAtEnd && !lent) {
                // Not lent: this listener owns the end. (While the player is lent to the
                // full screen, ITS listener owns the arm — both fire on the same event,
                // and the arm must be spent exactly once, by the owner.)
                sleepAtEnd = false
            } else if (state == Player.STATE_ENDED && !lent && !handedOver && offlineId == null) {
                appContext?.let { UpNext.onHostEnded(it) }
            }
            if (state == Player.STATE_BUFFERING && started && !handedOver && !lent) {
                val now = System.currentTimeMillis()
                // The viewer emptied this buffer themselves a moment ago (see lastSeekAt).
                if (now - lastSeekAt < 12_000) {
                    Perf.mark("host.seekbuffer at=" + (exo?.currentPosition ?: -1) +
                        "ms buf=" + (exo?.bufferedPosition ?: -1) + "ms — a scrub, not a stall")
                    return
                }
                // A LONG BUFFER AHEAD IS NOT A NETWORK STALL. Measured on the test rig
                // (1.2.34, emulator): the picture stepped up to 1080p and the decoder paused to
                // reconfigure with 28.6 s of film already downloaded — two such pauses 130 ms
                // apart were counted as "this server cannot carry the film", the app moved the
                // playback to Server 2 and the film died there. Another server cannot help a
                // renderer that already has the next half minute in memory.
                val ahead = (exo?.bufferedPosition ?: 0L) - (exo?.currentPosition ?: 0L)
                if (ahead >= 5_000L) {
                    Perf.mark("host.renderpause at=" + (exo?.currentPosition ?: -1) +
                        "ms ahead=" + ahead + "ms — the film is downloaded, not a network stall")
                    return
                }
                // Two rebuffers within half a minute is a line that cannot carry this
                // copy; one on its own is the ordinary dip every mobile network has.
                if (now - lastRebufferMs > 30_000) rebuffers = 0
                lastRebufferMs = now
                rebuffers += 1
                Perf.mark("host.rebuffer #" + rebuffers + " at=" + (exo?.currentPosition ?: -1) +
                    "ms buf=" + (exo?.bufferedPosition ?: -1) + "ms")
                // The picture the viewer is on is defended before the size comes down.
                if (rebuffers >= 2) rescueFromStall()
            }
            if (state == Player.STATE_READY) {
                if (!started) Perf.mark("host.READY " + (chosen?.let { c -> c.provider + " " + c.type + " " + c.height + "p “" + c.label + "”" } ?: ""))
                started = true
                duration = (exo?.duration ?: 0L).coerceAtLeast(0)
                status = ""
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing = isPlaying
            // Background play on: the first sound of a film brings its notification up.
            if (isPlaying) appContext?.let { BackgroundPlay.onHostPlaying(it) }
            // ONE SOUND AT A TIME (owner, 2026-11-25, his choice): a film
            // starting pauses the Live match or channel, the mirror of
            // LiveSession pausing this host when IT starts. Paused, never
            // closed — the match keeps its place.
            if (isPlaying) LiveSession.pauseForFilm()
        }

        /**
         * SUBTITLES BELONG TO THE PLAYBACK, NOT TO ONE SCREEN.
         *
         * The reference app's floating window carries its subtitles inside it — their own
         * `view_video_float.xml` has a `SimpleSubtitleView` in the window, 12sp white with a
         * shadow — and ours could not, because the cues were read by a listener the watch
         * page added and kept in that page's own state. The window draws from this object,
         * so a line of dialogue was simply missing for as long as the window was up.
         * Read here instead, once, so every surface of the one playback shows the same line.
         */
        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            cueText = CueClean.text(cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() })
        }

        override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
            if (size.width > 0 && size.height > 0) {
                aspect = size.width.toFloat() / size.height.toFloat()
                Perf.mark("host.video ${size.width}x${size.height}")
            }
        }

        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            val v = tracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_VIDEO }
            val sel = (0 until (v?.length ?: 0)).firstOrNull { v!!.isTrackSelected(it) }
            val f = sel?.let { v!!.getTrackFormat(it) }
            if (f != null) Perf.mark("host.track video ${f.width}x${f.height} ${f.bitrate}bps ${f.codecs}")
            /*
             * IS THE STREAM ALREADY AS LOW AS IT GOES?
             *
             * An adaptive stream answers a slow line by stepping DOWN a rung — that is what
             * it is for, and it is the whole of how the reference app survives a bad minute
             * without ever changing file (measured 2026-09-27: 92 of 100 titles are one
             * manifest with 480/720/1080 inside it and one audio set beside them).
             *
             * 1.2.29 abandoned the adaptive copy on two rebuffers whatever rung was playing,
             * and abandoned it for the BIGGEST whole file there is — on a line that had just
             * proven it could not carry the ladder's top. Observed on the lab handset on
             * 2026-09-27: two dips at 1080 and the player left a working 2592x1080 adaptive
             * stream for a 1920x800 file, after which every quality change is a reload.
             *
             * This flag is one of the two facts [rescueFromStall] needs, and it is only the
             * SECOND question it asks. The first is the owner's rule of 2026-09-27 — whether
             * anyone else has the rung the viewer is watching — see BestCopy.stallRescue.
             */
            val heights = (0 until (v?.length ?: 0)).mapNotNull { i ->
                v!!.getTrackFormat(i).height.takeIf { it > 0 }
            }
            val playing = f?.height ?: 0
            onLowestRung = heights.isEmpty() || playing <= 0 || playing <= heights.min()
            // The rung on screen, named the way the sheet names it, so failover can defend
            // the very picture the viewer asked for (see BestCopy.stallRescue).
            playingRung = if (f != null && f.width > 0 && f.height > 0) {
                snapToRung(f.width, f.height)
            } else {
                chosen?.height ?: 0
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            Perf.mark("host.ERROR code=${error.errorCode} ${error.errorCodeName} ${error.message}")
            // A broken last segment is the end of the film, not a bad server (UpNext.isTailError).
            val px = exo
            if (px != null && UpNext.isTailError(error.errorCode, px.currentPosition, px.duration)) {
                Perf.mark("host.tail at=" + px.currentPosition + "/" + px.duration + "ms -> ended")
                if (lent) return
                watchdog?.cancel()
                ended = true; ready = false; playing = false
                if (!handedOver && offlineId == null) appContext?.let { UpNext.onHostEnded(it) }
                return
            }
            chosen?.url?.let {
                errored.add(it)
                if (error.errorCode in 2000..2999) {
                    if (it !in hardErrored) lineOnly.add(it)
                } else { lineOnly.remove(it); hardErrored.add(it) }
            }
            // While the full screen has borrowed this player ([lend]) that screen owns the
            // failover: two of them walking the server list on one player would fight.
            if (lent) return
            // A download has no other copy to move to: say so rather than walk a server list.
            if (offlineId != null) {
                failed = true
                /*
                 * Say WHICH failure it is. A decoder error (4xxx) means the file on the phone is
                 * whole but this phone's own decoder refused it — measured in the lab on
                 * 2026-09-29: a complete 725 MB download that ffmpeg decodes end to end was refused
                 * by the emulator's AAC decoder (6-channel audio with a custom channel layout).
                 * Deleting and downloading again would only fetch the same bytes, so that advice
                 * is kept for a file that is really missing or damaged (source / IO errors).
                 */
                status = if (error.errorCode in 4000..4999)
                    "This phone cannot play this file's sound or picture. Try another quality or language of this title."
                else
                    "This download could not be played. Delete it and download it again."
                return
            }
            // Only this language edition's own copies — see EditionLock.
            val playable = EditionLock.siblingsOf(sources.filter { it.ok != false }, chosen)
            val ladder = containerLadder(chosen?.type, chosen?.mime)
            when {
                isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size -> {
                    containerAttempt += 1; startChosen()
                }
                attempt == 0 -> { attempt = 1; startChosen() }
                else -> {
                    /*
                     * THE SAME PICTURE SOMEWHERE ELSE, BEFORE A SMALLER ONE (owner, 2026-09-27)
                     * ---------------------------------------------------------------
                     * *“DASH এই হোক বা MP4 এই হোক সমস্যা হলেই সেইটার বিকপ্লটাতে যাবে না পারলে
                     * তবেই নিচে নামবে”*. This used to be “the next row in the sheet”, which is
                     * only the order the resolver happened to return them in — so a 1080 that
                     * failed was answered with a 480 while another 1080 sat two rows further
                     * down. [failoverTarget] asks for the rung first and for the container
                     * never.
                     *
                     * A copy that merely STALLED is still a candidate here — it is not in
                     * [errored] — which is what keeps the origin's DASH, slow to fill its
                     * buffer, from being written off before it ever got to play (owner,
                     * 2026-09-26: *“এখানে DASH গুলো কেনো যেনো চলে না”*).
                     */
                    val rung = playingRung.takeIf { it > 0 } ?: chosen?.height ?: 0
                    val next = failoverTarget(playable, chosen, rung, errored)
                    if (next != null) {
                        Perf.mark(
                            "host.failover " + rung + "p -> “" + next.provider + " " +
                                next.type + " " + next.height + "p”"
                        )
                        // The last candidate there is gets left alone to finish loading:
                        // nothing may interrupt a copy there is no successor for.
                        lastHope = failoverTarget(
                            playable, next, rung, errored + next.url,
                        ) == null
                        chosen = next; attempt = 0; containerAttempt = 0; startChosen()
                    } else if (lineRetryTarget(playable, rung) != null) {
                        /*
                         * A LINE THAT DROPPED IS NOT A DEAD COPY. Every other copy has failed
                         * for real, but one failed only because the connection did: give it
                         * the film back, after a breath that grows (1.5, 3, 5, 10, 15, 20 s —
                         * a phone that lost its signal for most of a minute still gets its
                         * film back, a dead line is not hammered). Without this the
                         * film ended — and a floating window with it, which is the window
                         * “গায়েব হয়ে যায়” the owner filmed.
                         */
                        val back = lineRetryTarget(playable, rung)!!
                        lineRetries += 1; lastLineRetryAt = android.os.SystemClock.elapsedRealtime()
                        errored.remove(back.url)
                        Perf.mark("host.line.retry " + back.provider + " " + back.type + " " + back.height + "p try=" + lineRetries)
                        status = "Reconnecting"
                        val forTarget = target
                        val wait = LINE_WAITS[(lineRetries - 1).coerceIn(0, LINE_WAITS.lastIndex)]
                        scope.launch {
                            kotlinx.coroutines.delay(wait)
                            if (target !== forTarget || failed) return@launch
                            chosen = back; attempt = 0; containerAttempt = 0; startChosen()
                        }
                    } else {
                        Perf.mark("host.edition.exhausted “${chosen?.label}” tried=${playable.size}")
                        failed = true
                        status = if (EditionLock.multiEdition(sources)) EditionLock.exhaustedMessage(chosen) else ""
                    }
                }
            }
        }
    }

    /**
     * Show this title, here. The same stream already running is left completely alone —
     * that is what makes moving between the page, the floating window and the full screen
     * free — and anything else becomes a new playback.
     */
    /**
     * The download being played, when the film comes off this phone instead of a server.
     *
     * OFFLINE FILMS GET THE SMALL SCREEN AND THE WINDOW TOO (owner, 2026-09-29)
     * ---------------------------------------------------------------------------
     * *“Offline ভিডিওর ক্ষেত্রে কোনো PIP নেই এবংকি ছোটো পর্দায়ো দেখা যায় না”*. A download used
     * to open straight into a full screen player of its own, outside this object, so none of
     * what makes the page, the floating window and the full screen one playback could reach
     * it. It now plays HERE, like any other film — from the download cache and nowhere else —
     * so the same small picture, the same Back-into-a-window and the same free trip to the
     * full screen all apply.
     */
    /*
     * A snapshot state, not a plain field (offline switch fix, 2026-11-29). The
     * download page draws its picture only while `offlineId == downloadId`, a read
     * made during composition. As a plain field the page never re-read it: switching
     * downloads started the new film (its sound played) and left the page sitting on
     * its loading spinner until an unrelated change — entering PiP and coming back —
     * forced a recomposition and the picture appeared. Every other flag that page
     * reads (ready, mini, …) is a state; this one now is too.
     */
    var offlineId by mutableStateOf<String?>(null)
        private set
    private var offlineRequest: androidx.media3.exoplayer.offline.DownloadRequest? = null

    /** Play a finished download on this player. False when it is not on the phone any more. */
    fun openOffline(context: Context, downloadId: String): Boolean {
        val p = player(context)
        dev.sourovstore.moviehouse.download.Downloads.init(context.applicationContext)
        val d = dev.sourovstore.moviehouse.download.Downloads.byId(downloadId) ?: return false
        if (offlineId == downloadId && target != null && !failed) {
            mini = false
            handedOver = false
            if (!p.isPlaying) p.play()
            return true
        }
        val m = dev.sourovstore.moviehouse.download.DownloadMeta.fromBytes(d.request.data)
        val type = m?.type?.takeIf { it == "tv" || it == "movie" } ?: "movie"
        val mb = m?.mbId?.takeIf { it.isNotBlank() }
        val id = m?.tmdbId?.takeIf { it > 0 } ?: mb?.let { MovieBoxCards.idFor(it) } ?: -(downloadId.hashCode() and 0x3fffffff)
        val want = Target(
            type = type, id = id, season = m?.season, episode = m?.episode, mbId = mb,
            titleHint = m?.title.orEmpty(), poster = m?.poster, subjectId = "download:$downloadId",
        )
        Perf.begin("host offline $downloadId “${want.titleHint}”")
        if (mini) WatchWindow.requestClose()
        saveProgress()
        resetFor(want, Settings.loadProgress(type, id, want.season, want.episode, mb))
        offlineId = downloadId
        offlineRequest = d.request
        val src = PlaySource(
            id = "download:$downloadId", provider = "Downloaded",
            label = m?.chosenLangLabel.orEmpty(), type = "offline",
            url = d.request.uri.toString(), height = m?.chosenHeight?.takeIf { it > 0 }, ok = true,
        )
        sources = listOf(src)
        chosen = src
        status = ""
        // A download watched on its page is a viewing as much as one watched full screen
        // (see open): the same row the full-screen player writes for it.
        Settings.recordHistory(want.type, want.id, want.titleHint, want.poster, want.season, want.episode, want.mbId)
        p.stop()
        p.clearMediaItems()
        startChosen()
        return true
    }

    fun open(context: Context, want: Target, resumeFrom: Long = -1L, keepRung: Int = 0) {
        val p = player(context)
        // A download playing from the phone is never "the same stream" as the title's online
        // page, even for the same film: that page must stream its own copy (see openOffline).
        if (offlineId == null && want.sameStream(target)) {
            // Back on a full page: the floating window steps aside, the film does not stop.
            mini = false
            handedOver = false
            if (resumeFrom > 3000 && kotlin.math.abs(p.currentPosition - resumeFrom) > 2500) {
                p.seekTo(resumeFrom)
            }
            if (!p.isPlaying) p.play()
            return
        }
        Perf.begin("host ${want.type}/${want.id} s=${want.season} e=${want.episode} “${want.titleHint}” edition=${want.editionName}")
        /*
         * ANOTHER FILM MEANS THE WINDOW GOES (owner, 2026-09-28)
         * -------------------------------------------------------------------------
         * *“PIP থাকা অবস্থায় অন্য ভিডিও চালু করলে PIP বন্ধ হয়ে ভিডিও চালু হবে এরকমটাইতো
         * স্বাভাবিক তাই না”*. The floating window is the platform's own now, held by its
         * own activity ([WatchWindowActivity]), so it cannot simply stop being drawn: it
         * is told, here, at the one place a different stream can begin. It goes without
         * ending anything — this playback is the one that carries on.
         */
        if (mini) WatchWindow.requestClose()
        saveProgress()
        resetFor(want, resumeFrom, keepRung)
        if (blockedByWifiOnly()) {
            failed = true
            status = "Wi-Fi only streaming is on. Connect to Wi-Fi, or turn it off in Settings."
            p.stop()
            p.clearMediaItems()
            Perf.mark("host.blocked wifi-only")
            return
        }
        status = "Finding the best server"
        /*
         * THE PAGE'S OWN PLAYER IS A VIEWING TOO (measured 2026-10-08)
         * -------------------------------------------------------------------------
         * Watch history was written by the full-screen player alone (PlayerScreen), so a
         * film watched on its page — where playback begins since 1.2.3x — kept its resume
         * point but never a history row: "Pressure Cooker [Bengali]" at 5:10 was absent from
         * Watch history on the emulator. Recorded here, at the one place a stream begins,
         * the same way and at the same moment the full-screen player records it.
         */
        Settings.recordHistory(want.type, want.id, want.titleHint, want.poster, want.season, want.episode, want.mbId)
        p.stop()
        p.clearMediaItems()
        resolveJob = scope.launch { resolve(context, want) }
        startWatchdog()
    }

    private fun resetFor(want: Target, resumeFrom: Long, keepRung: Int = 0) {
        resolveJob?.cancel()
        watchdog?.cancel()
        offlineId = null
        offlineRequest = null
        target = want
        sources = emptyList()
        chosen = null
        ready = false; ended = false
        started = false
        failed = false
        handedOver = false
        mini = false
        attempt = 0
        containerAttempt = 0
        rebuffers = 0
        lastRebufferMs = 0L
        escaped = false
        onLowestRung = true
        playingRung = 0
        wantRung = keepRung.coerceAtLeast(0)
        rescuedRungs.clear()
        errored.clear()
        lineOnly.clear(); hardErrored.clear(); lineRetries = 0; lastLineRetryAt = 0L
        lastHope = false
        position = 0L
        duration = 0L
        seekTarget = resumeFrom
        // A new film on this player: any position the pages still hold belongs to the old one.
        pictureWasLent = false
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
     * True from the moment this player was lent out until a different stream replaces it.
     *
     * [lent] is lowered the instant the full screen gives the picture back, which is too
     * early for the page: the page composes afterwards and has to know whether the position
     * it was handed belongs to this player or to another one. This stays raised across that
     * whole round trip and is lowered only when the picture really is a new one.
     */
    @Volatile
    var pictureWasLent: Boolean = false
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
    /** The same hand-over for a download playing here — see [openOffline]. */
    fun lendOffline(downloadId: String): ExoPlayer? {
        val p = exo ?: return null
        if (offlineId != downloadId || chosen == null || failed || p.currentMediaItem == null) return null
        lent = true
        pictureWasLent = true
        return p
    }

    fun lend(type: String, id: Int, season: Int?, episode: Int?): ExoPlayer? {
        val p = exo ?: return null
        val t = target ?: return null
        if (t.type != type || t.id != id || t.season != season || t.episode != episode) return null
        if (chosen == null || failed) return null
        if (p.currentMediaItem == null) return null
        lent = true
        pictureWasLent = true
        return p
    }

    /**
     * The full screen player is closing: the same picture comes back to this page's surface.
     *
     * Its surface is dropped (a destroyed SurfaceView must not be held), the position is
     * already this player's own, and playback simply continues — there is nothing to load.
     */
    fun takeBack(nowChosen: PlaySource? = null, nowSources: List<PlaySource> = emptyList()) {
        lent = false
        handedOver = false
        /*
         * WHAT THE FULL SCREEN CHANGED COMES BACK WITH THE PICTURE (owner, 2026-09-29)
         * ---------------------------------------------------------------------------
         * *“বড় পর্দা থেকে Audio পরিবর্তন করে ছোটো পর্দায় ফিরলে সেটা আর থাকে না মানে যেটা দিয়ে
         * ভিডিও চালু হয়েছে সেটাই থেকে”*.
         *
         * Reproduced on the lab rig (p31, 1.2.34 debug): Don't Be Shy opened in Hindi, the full
         * screen switched to English (Server 7 · English dub, prepared on THIS player), Back —
         * and the page still said `Hindi dub`, because this object still held the Hindi copy
         * as [chosen] and the Hindi subject in [target]. The next trip to the full screen was
         * handed that stale copy, found it was not what the player was running and PREPARED
         * the Hindi file again (7.4 s of loading, the language gone). Any stall rescue would
         * have done the same, since failover is locked to [chosen]'s edition.
         *
         * The full screen switches copies on this very player, so the copy it ends on is
         * the truth: it is adopted here — copy, list and the subject it belongs to — before
         * anything else reads this object again.
         */
        if (offlineId == null && nowChosen != null && nowChosen.url.isNotBlank() && nowChosen.url != chosen?.url) {
            val was = chosen
            if (nowSources.isNotEmpty()) sources = (nowSources + sources).distinctBy { it.url }
            chosen = nowChosen
            failed = false
            attempt = 0; containerAttempt = 0; rebuffers = 0
            val sid = MovieBoxClient.originKey(nowChosen.id)?.subjectId
            target = target?.let { t ->
                if (sid.isNullOrBlank() || sid == t.subjectId) t
                else t.copy(subjectId = sid, editionName = nowChosen.label.takeIf { it.isNotBlank() })
            }
            Perf.mark("host.adopt.fullscreen “" + was?.label.orEmpty() + "” -> “" + nowChosen.label +
                "” " + nowChosen.provider + " subject=" + sid.orEmpty())
        }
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

    /**
     * Back from the full screen player: carry its position onto this surface.
     *
     * NOTHING IS SOUGHT WHEN THE FULL SCREEN DREW ON THIS VERY PLAYER (owner, 2026-09-27)
     * -----------------------------------------------------------------------------
     * *“বর্তমানে যখন বড় পর্দা থেকে ছোটো পর্দা করছি এবংকি ছোটো পর্দা থেকে PIP আর তারপর যখন PIP
     * থেকে ছোটো পর্দায় যাচ্ছে তখন লোডিং নিচ্ছে”*.
     *
     * The note this is given (`Handoff.positionMs`) is written when the picture LEAVES a
     * surface — and on the PiP route it is the note written at expand time, minutes old by
     * the time the viewer comes back. Since [lend] the full screen has been drawing on this
     * same ExoPlayer, so its position is already this player's own position, and obeying the
     * stale note meant seeking backwards on a player that was never interrupted: buffer
     * flushed, decoder reset, spinner — the loading he filmed.
     *
     * A position is therefore only news when it comes from a DIFFERENT player, which is
     * exactly the case [pictureWasLent] is false for (a download, a different episode, a
     * failed lend — the paths where the full screen really did build its own). Then, and
     * only then, is a seek both correct and unavoidable.
     */
    fun resumeAfterFullscreen(positionMs: Long) {
        handedOver = false
        val p = exo ?: return
        if (!pictureWasLent &&
            positionMs > 3000 && kotlin.math.abs(p.currentPosition - positionMs) > 2500
        ) {
            p.seekTo(positionMs)
        }
        if (!p.isPlaying) p.play()
    }

    fun playPause() {
        val p = exo ?: return
        if (p.isPlaying) p.pause() else p.play()
    }

    fun seekTo(ms: Long) {
        if (refuseSeek()) return
        lastSeekAt = System.currentTimeMillis()
        exo?.seekTo(ms.coerceAtLeast(0))
    }

    /** True while a Drive stream plays: it cannot be seeked until its ranged copy arrives (see [DriveCopy]). */
    val unseekable: Boolean get() = DriveCopy.fidOf(chosen) != null
    private var seekHintAt = 0L

    /**
     * A seek on a Drive stream would read the film again from byte 0 and land at 0:00, so it is refused with
     * one line saying why (at most every 4 s) — the copy this player moves to by itself is seekable.
     */
    private fun refuseSeek(): Boolean {
        if (!unseekable) return false
        val now = System.currentTimeMillis()
        if (now - seekHintAt > 4000) {
            seekHintAt = now
            appContext?.let { runCatching { android.widget.Toast.makeText(it, DriveCopy.HINT, android.widget.Toast.LENGTH_LONG).show() } }
        }
        return true
    }

    /**
     * The app went away without the floating window: stop, remember that it was playing,
     * and continue on the way back. Nobody is watching a video they cannot see, and the
     * battery report of 2026-08-24 is why this is not left running.
     */
    /**
     * SETTINGS THAT NOW REACH THE SMALL SCREEN (owner, 2026-09-29: *"Settings এর সাথে সবকিছুই
     * ঠিকঠাক আছে কি না"*). "Streaming quality" was only ever applied by the full screen
     * player (settingsHeightCap), and "Data saver" by nothing at all. The page, both floating
     * windows and background play all run on this player, so the viewer's ceiling is set
     * here too, before every prepare: their explicit choice, and 480p on mobile data when
     * Data saver is on. "Auto" / "Highest available" set no ceiling, exactly as before.
     */
    private fun applyQualityCap(p: ExoPlayer) {
        runCatching {
            val ctx = appContext
            val cap = settingsHeightCap(if (ctx != null) screenPictureHeight(ctx) else 0)
            val b = p.trackSelectionParameters.buildUpon()
            if (cap > 0) b.setMaxVideoSize(Int.MAX_VALUE, cap) else b.clearVideoSizeConstraints()
            p.trackSelectionParameters = b.build()
        }
    }

    /**
     * The same ceiling as a rung for the COPY pick (settings audit, 2026-11-29):
     * [applyQualityCap] caps the tracks inside a stream, but a whole-file copy is
     * chosen by [bestOfEdition], which never knew the ceiling existed — see the
     * note there. 0 when the viewer set no ceiling ("Auto" / "Highest available",
     * and Data saver away from mobile data).
     */
    private fun settingsCapRung(): Int =
        settingsHeightCap(appContext?.let { screenPictureHeight(it) } ?: 0)

    /**
     * "PREFERRED AUDIO" NOW REACHES THE SMALL SCREEN TOO (round 5, settings audit). It was
     * read by the full screen player only (PlayerScreen's audioPick), while every film
     * STARTS on this player — so a viewer who chose e.g. Bangla heard the file's default
     * track until they went full screen. The same choice is now a track preference here,
     * before every prepare: the language they last picked in the audio menu, else the
     * Settings choice; "Original" asks for nothing. A row that names its language
     * (`Lenin [Hindi]`, the edition lock — owner, 2026-09-18) keeps that language: the row's
     * promise outranks a general preference. A file without that language simply plays
     * its own default, exactly as before.
     */
    private fun applyAudioPreference(p: ExoPlayer) {
        runCatching {
            val code = audioPreferenceCode(
                edition = editionName,
                lastPicked = Settings.audioLanguage,
                setting = Settings.preferredAudio,
            )
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(code)
                .build()
        }
    }

    /**
     * THE SUBTITLE CHOICE NOW REACHES THE SMALL SCREEN AND PiP TOO (2026-11-06).
     *
     * The audio preference has been applied here since the settings audit; the subtitle
     * choice never was, so captions a viewer switched on in the full screen were gone
     * the moment the film played on this player - the owner's "can the subtitle stay in
     * the small player and in PiP?" The same standing choice is now set before every
     * prepare: the viewer's last pick in the subtitle menu, else their Settings
     * default; "Off" disables the text type outright. It is a preference, not a
     * promise: a film whose tracks carry no such caption simply plays without one,
     * and the full screen's own per-film choice still overrides it while it runs.
     */
    private fun applySubtitlePreference(p: ExoPlayer) {
        runCatching {
            val want = Settings.subtitlePick.ifBlank { Settings.subtitleLanguage }
            val b = p.trackSelectionParameters.buildUpon()
            if (want == "Off") {
                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            } else {
                b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                b.setPreferredTextLanguage(langBase(want))
            }
            p.trackSelectionParameters = b.build()
        }
    }

    /** "Wi-Fi only streaming" (Settings): no film starts over mobile data. Downloads still play. */
    private fun blockedByWifiOnly(): Boolean =
        Settings.wifiOnlyStreaming && dev.sourovstore.moviehouse.data.Connectivity.online &&
            dev.sourovstore.moviehouse.data.Connectivity.metered

        /** The switch existed and did nothing until 1.2.36; the shelf's own delete does the same two things. */
    private fun deleteWatchedDownload(context: Context, id: String) {
        if (!Settings.deleteWatched) return
        val d = dev.sourovstore.moviehouse.download.Downloads.byId(id) ?: return
        val m = dev.sourovstore.moviehouse.download.DownloadMeta.fromBytes(d.request.data)
        Perf.mark("host.offline ended -> delete $id (Delete finished downloads)")
        scope.launch {
            kotlinx.coroutines.delay(1_500)
            runCatching { dev.sourovstore.moviehouse.download.PosterStore.forget(context, id) }
            runCatching { dev.sourovstore.moviehouse.download.Downloads.remove(context, id) }
            if (m != null) runCatching {
                dev.sourovstore.moviehouse.download.DownloadSync.forget(m.type, m.tmdbId, m.season, m.episode, mbId = m.mbId)
            }
        }
    }

    /** The player if one was ever built — never builds one. */
    fun exoOrNull(): ExoPlayer? = exo

    fun pauseForBackground() {
        wasPlaying = exo?.isPlaying == true
        exo?.pause()
        saveProgress()
    }

    /**
     * A clip started playing in Clips: the film stops talking under it (round 5, "one sound
     * at a time"). Paused, not closed — the viewer's place is kept and the window stays, so
     * the film carries on from the same second when they press play again.
     */
    /**
     * A Live match or channel started playing: the film stops talking
     * under it (owner, 2026-11-25 — one sound at a time, both ways).
     * Paused, not closed — the viewer's place is kept, exactly like
     * [pauseForClip].
     */
    fun pauseForLive() {
        val p = exo ?: return
        if (p.isPlaying || p.playWhenReady) {
            p.pause()
            saveProgress()
        }
    }

    fun pauseForClip() {
        val p = exo ?: return
        if (p.isPlaying || p.playWhenReady) {
            p.pause()
            saveProgress()
        }
    }

    /**
     * The profile's daily watch-time limit ran out (owner, 2026-12-10):
     * paused, not closed — the place is kept, exactly like [pauseForClip].
     */
    fun pauseForLimit() {
        val p = exo ?: return
        if (p.isPlaying || p.playWhenReady) {
            p.pause()
            saveProgress()
        }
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
        if (refuseSeek()) return
        val p = exo ?: return
        lastSeekAt = System.currentTimeMillis()
        p.seekTo((p.currentPosition + deltaMs).coerceIn(0, p.duration.coerceAtLeast(0)))
    }

    /**
     * HOW MANY TIMES A FLOATING WINDOW HAS BEEN CLOSED (owner, 2026-09-28)
     * -------------------------------------------------------------------------
     * *“শুধু PIP টা কেটে দিলেই Video চলতে হবে নাহলে নয় … For You থেকে কোনো ভিডিওতে গিয়ে Back
     * করলে PIP এসে আগেরটা বন্ধ থাকবে এটাই স্বাভাবিক শুধু যখন সেক্ষেত্রে PIP টা কেটে দিবে তখনই
     * ভিডিও চলবে”*.
     *
     * So the page underneath is right to stay silent while the window is up, and right to
     * start the moment the window is dismissed. It could not: the page's own start effect
     * is keyed on the film it shows, none of which changes when a window elsewhere closes,
     * so nothing re-asked the question. Measured the same day — window closed, `host.state
     * = IDLE`, `dumpsys audio` with no players at all, and the page underneath left on its
     * poster with the film's position known to the app all along.
     *
     * This counter is that missing signal: the page reads it as one of its keys, so a
     * dismissed window makes exactly one page — the one in front of the viewer — ask again
     * whether it should be playing, and it resumes its own film at its own saved second.
     */
    var closedSeq by mutableIntStateOf(0)
        private set

    /** The viewer dismissing playback: this is the only thing that ends it. */
    fun close() {
        saveProgress()
        appContext?.let { BackgroundPlay.stop(it) }
        resolveJob?.cancel(); watchdog?.cancel(); copyJob?.cancel(); copyFor = null
        mini = false
        handedOver = false
        pictureWasLent = false
        target = null
        offlineId = null; offlineRequest = null
        sources = emptyList(); chosen = null
        ready = false; ended = false; started = false; failed = false; status = ""
        position = 0L; duration = 0L
        attached = null
        exo?.let { it.stop(); it.clearVideoSurface(); it.clearMediaItems() }
        // Last, so that anything watching it sees a host that is already clear.
        closedSeq += 1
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

    /**
     * EVERY SURFACE THAT IS STILL ON SCREEN, NEWEST LAST (1.2.34)
     * -------------------------------------------------------------------------
     * The watch page now floats as itself: when its activity becomes the platform's window
     * the page stays composed (so nothing reloads on expand) and a picture-only stage is
     * drawn over it with its own surface. When the window is expanded again that stage goes
     * away — and until now its [detach] cleared the player's surface outright, leaving the
     * page's own picture, still on screen, showing nothing. The previous surface that is
     * still alive gets the picture back instead.
     */
    private val surfaces = ArrayList<SurfaceView>()

    fun attach(view: SurfaceView) {
        surfaces.remove(view)
        surfaces.add(view)
        val p = exo ?: return
        attached = view
        p.setVideoSurfaceView(view)
        p.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
    }

    fun detach(view: SurfaceView) {
        surfaces.remove(view)
        if (attached === view) {
            attached = null
            // Not asked whether its surface is valid: ExoPlayer listens to the holder and
            // picks the surface up the moment it is (re)created.
            val back = surfaces.lastOrNull { it.isAttachedToWindow }
            val p = exo
            if (back != null && p != null) {
                attached = back
                runCatching { p.setVideoSurfaceView(back) }
            } else {
                runCatching { exo?.clearVideoSurface() }
            }
        }
    }

    // ------------------------------------------------------------------ internals

    private var lineTicks = 0

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                val p = exo
                if (p != null) {
                    position = p.currentPosition
                    if (p.duration > 0) duration = p.duration
                    starved = p.playbackState == Player.STATE_BUFFERING &&
                        p.bufferedPosition - p.currentPosition < 2_000L
                }
                // Keep the line's measured speed for the next film's first seconds (StartRate).
                lineTicks += 1
                if (lineTicks % 30 == 0) LineSpeed.save()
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
        // streamFactory, not httpFactory: see LaneDataSource — the origin's DASH folders
        // cap a single connection at about half a megabit, measured on 2026-09-27.
        val http = streamFactory(s.headers)
        val ladder = containerLadder(s.type, s.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        Perf.mark("host.url " + s.url)   // debug builds only (Perf), for probing a copy by hand
        Perf.mark("host.prepare ${s.provider} ${s.type} ${s.height}p “${s.label}” " + runCatching { java.net.URI(s.url).host }.getOrDefault("?"))
        val item = MediaItem.Builder().setUri(s.url).apply { if (mime != null) setMimeType(mime) }.build()
        val keep = p.currentPosition
        val off = offlineRequest
        if (off != null && s.id.startsWith("download:")) {
            // Straight out of the download cache with the download's own stream keys, and
            // never the network: this is the file that was saved, nothing else.
            // With the captions saved beside the download (download/OfflineSubs.kt), tagged
            // as the full screen tags them, so a full screen that adopts this player can
            // switch them on by track selection alone.
            val ac = appContext
            p.setMediaSource(
                if (ac == null) DefaultMediaSourceFactory(dev.sourovstore.moviehouse.download.Downloads.readFactory(offlineOnly = true))
                    .createMediaSource(off.toMediaItem())
                else DefaultMediaSourceFactory(dev.sourovstore.moviehouse.download.OfflineSubs.readFactory(ac))
                    .createMediaSource(dev.sourovstore.moviehouse.download.OfflineSubs.attach(ac, off.id, off.toMediaItem()))
            )
        } else p.setMediaSource(DefaultMediaSourceFactory(http, extractorsFor(s.reason)).createMediaSource(item))
        applyQualityCap(p)
        applyAudioPreference(p)
        applySubtitlePreference(p)
        p.prepare()
        val t = target
        val resume = when {
            seekTarget >= 0 -> seekTarget
            keep > 3000 -> keep
            t != null -> Settings.loadProgress(t.type, t.id, t.season, t.episode, t.mbId)
            else -> 0L
        }
        val from = if (s.id.startsWith("download:")) resume.takeIf { it > 3000 } ?: 0L else startPosition(resume, s.startMs, s.reason)
        if (from > 0) p.seekTo(from)
        seekTarget = -1L
        status = ""
        if (!handedOver) p.play()
        if (copyFor != s.url) { copyFor = s.url; watchCopy() }
    }

    private var copyJob: Job? = null
    private var copyFor: String? = null

    /**
     * A Drive stream's ranged copy, moved to by itself at the same second once it is ready (owner, 2026-10-11;
     * see [DriveCopy]). While the full screen has borrowed this player it is the one asking, so this waits; a
     * paused film is never woken for it.
     */
    private fun watchCopy() {
        copyJob?.cancel()
        val drive = chosen ?: return
        if (DriveCopy.fidOf(drive) == null) return
        copyJob = scope.launch {
            val copy = DriveCopy.await(drive, active = { chosen?.url == drive.url }, hold = { lent }) ?: return@launch
            while (lent || exo?.playWhenReady != true) {
                if (chosen?.url != drive.url) return@launch
                delay(1000)
            }
            val p = exo ?: return@launch
            if (chosen?.url != drive.url) return@launch
            Perf.mark("host.drive.swap at=" + p.currentPosition + "ms to=" + copy.id)
            seekTarget = p.currentPosition
            sources = DriveCopy.replaced(sources, drive, copy)
            use(copy)
        }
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
        val warm = PlayCache.get(want.type, want.id, want.season, want.episode)?.sources.orEmpty()
        Perf.mark("host.resolve.begin edition=$edition warm=${warm.size}")
        if (warm.isNotEmpty()) {
            sources = warm
            bestOfEdition(warm, edition, wantRung, openingEstimate(), capRung = settingsCapRung())?.let { use(it) }
        }
        // A MovieHouse Library title (id >= 2,000,000,000, see Lib): the gateway's answer and the
        // device's own opening of its embeds, and nothing asked of MovieBox by name.
        if (dev.sourovstore.moviehouse.data.Lib.isLib(want.id)) {
            // The page already opened this one's embeds (DetailScreen); those links are signed
            // for this network and good for hours, so they are not opened a second time.
            if (warm.isEmpty() || chosen == null) resolveLibrary(want, edition)
            return
        }
        val mbEntry = MbRegistry.get(want.id)
        val mbOnly = mbEntry != null
        Perf.mark("host.route mbOnly=$mbOnly subject=${mbEntry?.subjectId.orEmpty()}")
        val mbJob = scope.async(Dispatchers.IO) {
            runCatching {
                val mb = mbEntry
                if (mb != null) MovieBoxClient.resolve(
                    want.type, mb.title, mb.year, want.season, want.episode, startIndex = 1,
                    knownSubjectId = mb.subjectId, knownDetailPath = mb.detailPath,
                    expectMin = want.runtimeMin,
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
                    )
                } else emptyList()
            }.getOrNull().orEmpty()
        }
        if (chosen == null && !mbOnly) {
            runCatching { Api.play(want.type, want.id, want.season, want.episode) }
                .onSuccess {
                    if (it.sources.isNotEmpty()) {
                        sources = it.sources
                        if (it.sources.any { s -> s.ok == true }) use(bestOfEdition(it.sources, edition, wantRung, openingEstimate(), capRung = settingsCapRung()))
                    }
                }
        }
        if (!mbOnly) runCatching { Api.play(want.type, want.id, want.season, want.episode, full = true) }
            .onSuccess { full ->
                if (full.sources.isNotEmpty()) {
                    PlayCache.put(want.type, want.id, want.season, want.episode, full)
                    sources = full.sources
                    val best = bestOfEdition(full.sources, edition, wantRung, openingEstimate(), capRung = settingsCapRung())
                    if (best != null && (chosen == null || !ready)) use(best)
                }
            }
        val found = runCatching { mbJob.await() }.getOrNull().orEmpty()
        Perf.list("host.origin.resolve", found.map { "${it.provider} | ${it.label} | ${it.type} | ${it.height}p | " + (MovieBoxClient.originKey(it.id)?.subjectId.orEmpty()) })
        if (found.isNotEmpty()) {
            // By the copy, not the url: files are re-signed on every resolve (copyKey).
            val merged = (found + sources).distinctBy { it.copyKey }
            /*
             * THE TAP IS NOT HELD WHILE SERVERS ARE SURVEYED (owner, 2026-09-26)
             * -------------------------------------------------------------------------
             * *“আগের(1.2.25) চেয়ে বেশি লোডিং নিচ্ছে ভিডিও চালু হতে”*. Measured on the lab
             * handset at 3 Mbit/s, 2026-09-26: the copies were in hand 1.4 s after the tap
             * and the player was not asked for a picture until 4.0 s — the 2.4 s in between
             * was [SourceRace.order] contacting up to 24 servers before anything was played.
             * The race is worth keeping (it is what stops a dead server being the one the
             * viewer waits on), but it belongs BEHIND the picture, not in front of it.
             *
             * So the best copy of the asked-for edition is played the moment it is known,
             * and the race runs on after it, only re-ordering what failover will try next.
             * Nothing that is already playing is ever restarted by the race's answer.
             */
            val shaped = merged.sortedWith(
                compareBy(
                    { SourceRace.editionRank(it, SourceRace.wantedEdition(want.titleHint)) },
                    { SourceRace.originRank(it) },
                    { SourceRace.shapeRank(it) },
                    { -(it.height ?: 0) },
                )
            )
            sources = shaped
            val first = bestOfEdition(shaped, edition, wantRung, openingEstimate(), capRung = settingsCapRung())
                ?: shaped.firstOrNull { it.ok != false }
                ?: shaped.firstOrNull { it.usable }
            if (first != null && (chosen == null || !ready)) use(first)
            scope.launch(Dispatchers.IO) {
                val ordered = runCatching {
                    SourceRace.order(merged, want = SourceRace.wantedEdition(want.titleHint))
                }.getOrNull() ?: shaped
                PlayCache.put(want.type, want.id, want.season, want.episode, PlayResponse(sources = ordered))
                // The list failover walks is updated; the copy on screen is left alone.
                sources = ordered
                Perf.mark("host.race.done n=${ordered.size} playing=“${chosen?.provider}”")
            }
            if (chosen != null) { failed = false; status = "" }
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
                else -> NoFile.episodeMessage(isSeries, subject, wantSeason, wantEpisode)
                    ?: if (dev.sourovstore.moviehouse.data.MovieBoxMobile.decoySeenRecently()) DECOY_MESSAGE
                    else if (mbOnly) "Could not reach MovieHouse" else "No server has this yet"
            }
        }
    }

    /**
     * MOVIEHOUSE LIBRARY (2026-10-08, see [dev.sourovstore.moviehouse.data.Lib])
     * -------------------------------------------------------------------------
     * `/v1/play` answers with the source's direct files already proven by the gateway and its
     * HLS embeds as `type: "embed"`; those are opened on this device ([LibEmbed.resolveAll]),
     * because the host signs the playlist to the network that opened the page. The proven
     * files are played the moment they are known — the embeds are added behind the picture,
     * for the server sheet and for failover, exactly as the MovieBox race runs behind a tap.
     */
    private suspend fun resolveLibrary(want: Target, edition: String?) {
        val answer = runCatching { Api.play(want.type, want.id, want.season, want.episode) }.getOrNull()
        val raw = answer?.sources.orEmpty()
        Perf.mark("host.lib.answer n=${raw.size} embeds=${raw.count { it.type == "embed" }}")
        if (raw.isEmpty()) {
            if (chosen == null) { failed = true; status = "No server has this yet" }
            return
        }
        val files = raw.filter { it.type != "embed" }.sortedByDescending { it.height ?: 0 }
        if (files.isNotEmpty()) {
            sources = files
            if (chosen == null || !ready) use(bestOfEdition(files, edition, wantRung, openingEstimate(), capRung = settingsCapRung()) ?: files.first())
        }
        val all = dev.sourovstore.moviehouse.data.LibEmbed.resolveAll(raw)
        Perf.list("host.lib.resolved", all.map { "${it.id} | ${it.type} | ${it.height}p | ok=${it.ok}" })
        if (all.isNotEmpty()) {
            PlayCache.put(want.type, want.id, want.season, want.episode, PlayResponse(sources = all, resolvedAt = System.currentTimeMillis(), ttlMs = 40 * 60_000L))
            sources = all
            if (chosen == null || !ready) use(bestOfEdition(all, edition, wantRung, openingEstimate(), capRung = settingsCapRung()) ?: all.first())
        }
        if (chosen == null) { failed = true; status = "No server has this yet" }
    }

    /**
     * Fail over on a silent stall, not only on a thrown error: a file whose audio this
     * device cannot decode never raises an error, it simply never becomes ready.
     */
    /**
     * THE PICTURE MUST NEVER KEEP STOPPING (owner, 2026-09-26)
     * =========================================================================
     * *“চলতে চলতেই লোডিং নেয় মানে আটকে আটকে চলে ... আগের 1.2.25 এ ছিলো না”*.
     *
     * [LaneDataSource] is the cure for the cause — the origin's half-megabit cap on a
     * single connection — and it was measured to lift the same folder from 0.53 to
     * 4.2-5.5 Mbit/s. This is the net below it: if, in spite of that, the film has
     * stopped twice inside half a minute, the adaptive copy is abandoned for the same
     * edition's biggest single file, which measured 33.8 Mbit/s on its own host and
     * carries the 5.1 audio track as well. It happens once per playback, silently, from
     * the exact second the viewer had reached.
     *
     * 1.2.25 — the release he remembers as smooth — had nothing BUT single files
     * (measured 2026-09-27: 22 sources, every one MP4), so this is that behaviour kept
     * as a fallback rather than as the default.
     */
    private fun rescueFromStall() {
        if (lent || handedOver || offlineId != null) return
        val cur = chosen ?: return
        val p = exo ?: return
        val rung = playingRung.takeIf { it > 0 } ?: cur.height ?: 0
        // One rescue per rung per playback: a line that is bad for 1080 must not be
        // allowed to walk the whole sheet one copy at a time.
        if (!rescuedRungs.add(rung)) return
        val siblings = EditionLock.siblingsOf(sources.filter { it.ok != false }, cur)
        when (val move = stallRescue(siblings, cur, rung, !onLowestRung, errored)) {
            is StallMove.MoveTo -> {
                val to = move.source
                escaped = true
                rebuffers = 0
                Perf.mark(
                    "host.rescue " + rung + "p “" + cur.provider + " " + cur.type + "” -> “" +
                        to.provider + " " + to.type + " " + to.height + "p” at=" +
                        p.currentPosition + "ms"
                )
                seekTarget = p.currentPosition
                chosen = to
                attempt = 0
                containerAttempt = 0
                startChosen()
            }
            StallMove.LetTheLadderAdapt -> {
                rebuffers = 0
                Perf.mark("host.rescue " + rung + "p: the stream still has a lower rung, left alone")
            }
            StallMove.NothingLeft ->
                Perf.mark("host.rescue " + rung + "p: nothing else carries this title")
        }
    }

    private fun startWatchdog() {
        watchdog?.cancel()
        watchdog = scope.launch {
            var stalledFor = 0
            var lastBuffered = -1L
            while (true) {
                delay(1000)
                val p = exo ?: continue
                /*
                 * A COPY THAT IS STILL ARRIVING IS NOT A COPY THAT HAS STALLED.
                 * ---------------------------------------------------------------------
                 * The old rule was a stopwatch: nine seconds of buffering and the server
                 * was abandoned, whatever it was doing. An origin DASH resumed an hour and
                 * a half into a film spends those nine seconds fetching a manifest, an
                 * initialisation segment per track and then media — measured 2026-09-26,
                 * its buffer was growing the whole time and it was dropped anyway, which
                 * is the whole of *“DASH গুলো চলে না”*. Progress now resets the count: only
                 * a buffer that stops filling counts as a stall.
                 */
                val buffered = p.bufferedPosition
                val moving = buffered > lastBuffered
                lastBuffered = buffered
                // Film already downloaded well ahead of the picture is a renderer pause,
                // never the server's fault (see host.renderpause above).
                val downloadedAhead = buffered - p.currentPosition >= 5_000L
                val stuck = !ready && p.playWhenReady && !failed && chosen != null &&
                    !handedOver && !lastHope && !moving && !downloadedAhead
                stalledFor = if (stuck) stalledFor + 1 else 0
                val grace = chosen?.stallGraceSec ?: 9
                if (stalledFor < grace) continue
                stalledFor = 0
                val playable = EditionLock.siblingsOf(sources.filter { it.ok != false }, chosen)
                val at = playable.indexOfFirst { it.url == chosen?.url }
                if (at >= 0 && at + 1 < playable.size) {
                    Perf.mark("host.watchdog.swap grace=$grace from=“${chosen?.provider} ${chosen?.type}” to=“${playable[at + 1].provider} ${playable[at + 1].type}” at=${p.currentPosition}ms buffered=${p.bufferedPosition}ms")
                    seekTarget = p.currentPosition
                    chosen = playable[at + 1]
                    attempt = 0; containerAttempt = 0
                    startChosen()
                }
            }
        }
    }
}
