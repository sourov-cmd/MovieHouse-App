package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MbAccent
import dev.sourovstore.moviehouse.ui.theme.MbBarFill
import dev.sourovstore.moviehouse.ui.theme.MbChipOff
import dev.sourovstore.moviehouse.ui.theme.MbHairline
import dev.sourovstore.moviehouse.ui.theme.MbSelected
import dev.sourovstore.moviehouse.ui.theme.MbSheetSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private typealias Fit = PictureFit
private enum class Sheet { NONE, SERVERS, QUALITY, AUDIO, SPEED, SUBTITLES, SUBTITLE_GET, EPISODES }

/** One picture quality the running stream genuinely carries. */
data class QualityOption(val height: Int, val label: String, val bitrate: Int)

/**
 * The player.
 *
 * Choosing a server. Every candidate has already been contacted by the gateway, followed
 * down to real media bytes, and ordered best first: proven before unproven, a codec every
 * device can decode before one that not every device can, then resolution, then how fast
 * the first bytes arrived. The player takes the top of that order, never “whichever
 * answered first”. If the measured list has not landed yet it says so and waits for it,
 * because starting on a weak server and making the viewer find a better one by hand is
 * worse than a second of honest waiting (R-P1, R-P10, R-P12).
 */
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    type: String,
    id: Int,
    season: Int?,
    episode: Int?,
    titleHint: String,
    posterHint: String?,
    preloaded: PlayResponse?,
    /**
     * The extra catalogue's own id, when this title came from there. Only the resume
     * position uses it, and that is the point: the numeric id of such a title is a local
     * invention, and a position must belong to the title and not to the number.
     */
    mbId: String? = null,
    /**
     * Set when the viewer pressed Play on the Downloads shelf. Everything then comes off
     * this phone: the cache is the only source, there is no sheet to fail over to, and the
     * tracks the player reports are the tracks that were really written to disk — which is
     * how a download can be checked against what was asked for instead of promised.
     */
    offlineId: String? = null,
    seasons: List<SeasonRef>,
    episodes: List<Episode>,
    nextUp: Card?,
    onEpisode: (season: Int, episode: Int) -> Unit,
    onOpenTitle: (Card) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    // Whether this screen is the one in front: the tick loops below hang on it.
    val resumed = rememberResumed()
    val view = LocalView.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val handoff = remember(type, id, season, episode) { Handoff.matches(type, id, season, episode) }
    val offline = remember(offlineId) {
        if (offlineId.isNullOrBlank()) null
        else runCatching { Downloads.init(context); Downloads.byId(offlineId) }.getOrNull()
    }
    val offlineMeta = remember(offlineId) { offline?.let { DownloadMeta.fromBytes(it.request.data) } }

    // Everything about which stream is running is keyed to the episode, so changing
    // episode really does change the film rather than leaving the old one loaded.
    var sources by remember(type, id, season, episode) {
        mutableStateOf(
            when {
                handoff -> Handoff.sources
                preloaded != null -> preloaded.sources
                else -> emptyList()
            }
        )
    }
    var chosen by remember(type, id, season, episode) {
        mutableStateOf(
            when {
                offline != null -> PlaySource(
                    id = offline.request.id,
                    provider = "On this phone",
                    label = offlineMeta?.chosenLangLabel.orEmpty(),
                    quality = offlineMeta?.chosenHeight?.takeIf { it > 0 }?.let { "${it}p" } ?: "Downloaded",
                    type = offlineMeta?.sourceType.orEmpty(),
                    url = "download://" + offline.request.id,
                )
                handoff -> Handoff.sources.firstOrNull { it.url == Handoff.chosenUrl } ?: bestOf(Handoff.sources)
                else -> null
            }
        )
    }
    var attempt by remember(type, id, season, episode) { mutableIntStateOf(0) }
    var pass by remember(type, id, season, episode) { mutableIntStateOf(0) }
    var mirrorIndex by remember(type, id, season, episode) { mutableIntStateOf(-1) }
    var containerAttempt by remember(type, id, season, episode) { mutableIntStateOf(0) }
    /**
     * The copies that have already thrown an error during THIS playback.
     *
     * Failover asks for the rung on screen rather than for the next row (see
     * `onPlayerError`), so the list is no longer walked in a fixed direction and "have I
     * been here already" cannot be answered by an index. It is answered by this set, which
     * is also what the app's own player has always used ([PlaybackHost.errored]).
     */
    val errored = remember(type, id, season, episode) { mutableSetOf<String>() }
    var status by remember(type, id, season, episode) { mutableStateOf(if (chosen == null) "Finding the best server" else "") }
    // Audio measured in the other servers of this same title, so the audio list can offer a
    // language that lives in another file — and only ever a language a manifest really stated.
    var shapes by remember(type, id, season, episode) { mutableStateOf<Map<String, StreamShape>>(emptyMap()) }
    // Set when the viewer taps a language that needs a server change, cleared once the new
    // file's own tracks have been read and compared with what was asked for.
    var audioAsked by remember(type, id, season, episode) { mutableStateOf<String?>(null) }
    var failed by remember(type, id, season, episode) { mutableStateOf(false) }
    var startedOnce by remember(type, id, season, episode) { mutableStateOf(handoff) }
    var seekTarget by remember(type, id, season, episode) { mutableLongStateOf(if (handoff) Handoff.positionMs else -1L) }
    // When this stream was prepared, so time to the first frame is measured and not guessed,
    // and which URL has already been reported, so one start is reported once.
    var preparedAt by remember(type, id, season, episode) { mutableLongStateOf(0L) }
    var reportedUrl by remember(type, id, season, episode) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // A download plays with the captions that were saved beside it, from the first frame
    // and with no network (download/OfflineSubs.kt).
    val offlineSubs = remember(offlineId) {
        if (offline == null) emptyList() else dev.sourovstore.moviehouse.download.OfflineSubs.tracks(context, offlineId)
    }
    var subs by remember(type, id, season, episode) { mutableStateOf<List<SubtitleTrack>>(offlineSubs.map { it.first }) }
    var subIndex by remember(type, id, season, episode) {
        mutableIntStateOf(
            if (offlineSubs.isEmpty() || Settings.subtitleLanguage == "Off") -1
            else offlineSubs.indexOfFirst { langBase(it.first.language) == langBase(Settings.subtitleLanguage) }
        )
    }
    // Captions already on disk, as file:// URIs paired with the language they carry. Only
    // these are ever attached to the media item, so the caption host can never become part
    // of playback, and switching between two that are already here is a track selection
    // rather than a reload.
    var subFiles by remember(type, id, season, episode) {
        mutableStateOf<List<Pair<Int, android.net.Uri>>>(offlineSubs.mapIndexed { i, p -> i to p.second })
    }
    var subNote by remember(type, id, season, episode) { mutableStateOf<String?>(null) }
    // The “Download subtitle” panel: what was typed, what came back, which files are
    // already on the phone, and which one is being written at this moment. Their app keeps
    // this behind the subtitle list and so do we (see SubtitleFinder.kt).
    var subQuery by remember(type, id) { mutableStateOf(subtitleQueryFor(titleHint)) }
    var subFound by remember(type, id, season, episode) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var subSearching by remember { mutableStateOf(false) }
    var subFilterLang by remember { mutableStateOf("") }
    var subSaved by remember { mutableStateOf(setOf<String>()) }
    var subSaving by remember { mutableStateOf<String?>(null) }
    var subFindNote by remember { mutableStateOf<String?>(null) }
    var cueText by remember { mutableStateOf("") }

    var seasonNow by remember(type, id) { mutableStateOf(season) }
    /**
     * The seasons of this series, and never a shorter list than the series really has.
     *
     * They used to arrive only as an argument, filled in by whoever had a detail page
     * loaded. Reach the player another way and the list was empty, so the same series
     * showed a season strip on one route and none on another, and the button changed its
     * own name between “Seasons” and “Episodes” depending on nothing the viewer did. The
     * player now asks for them itself when it was handed nothing.
     */
    var seasonRefs by remember(type, id) { mutableStateOf(seasons) }
    LaunchedEffect(type, id) {
        if (type == "tv" && seasonRefs.isEmpty()) {
            runCatching { Api.title(type, id) }.onSuccess { seasonRefs = it.seasons }
        }
    }
    var episodeList by remember(type, id) { mutableStateOf(episodes) }

    var playing by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    var fit by remember { mutableStateOf(Fit.FIT) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var speedHeld by remember { mutableStateOf(false) }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }
    var qualities by remember(type, id, season, episode) { mutableStateOf<List<QualityOption>>(emptyList()) }
    var qualityCap by remember { mutableIntStateOf(settingsHeightCap(screenPictureHeight(context))) }
    /** The picture height Media3 reports for the running stream. 0 until the first frame. */
    var playingHeight by remember(type, id, season, episode) { mutableIntStateOf(0) }
    /**
     * And its width, which is what tells a 1080P scope film (1920×816) apart from a 816-line
     * picture. Without it the pill reported the shape of the film instead of its rung —
     * the owner's “816p” of 2026-09-25. See [snapToRung].
     */
    var playingWidth by remember(type, id, season, episode) { mutableIntStateOf(0) }
    /**
     * The language this row names, if it names one: MovieBox files each dub as its own
     * title and puts the language in the name (”... [Bengali]”). Used to open on that
     * edition's copy and to label the audio pill honestly. Null for an untagged title.
     */
    val titleEdition = remember(titleHint) { editionOfTitle(titleHint) }
    // Audio the file really carries, re-read on every source: a 4K REMUX often has
    // Hindi/Tamil/Telugu/Bengali where the 1080p mirror of the same film has one track.
    var audios by remember(type, id, season, episode) { mutableStateOf<List<AudioOption>>(emptyList()) }
    var audioTrackGroups by remember(type, id, season, episode) { mutableStateOf<List<Tracks.Group>>(emptyList()) }
    // The language survives a server change; an explicit tap only applies to the file in
    // front of the viewer, because track numbers mean nothing on the next server.
    var audioPick by remember {
        mutableStateOf(Settings.audioLanguage.ifBlank { null } ?: AudioLabels.code(Settings.preferredAudio))
    }
    var audioForce by remember(chosen?.url) { mutableStateOf<Pair<Int, Int>?>(null) }
    var speed by remember { mutableFloatStateOf(Settings.playbackSpeed) }
    // Black bars that are part of the file: read off the running picture, a few frames at
    // a time, and thrown away the moment the source changes because the next file may be
    // shaped differently (R-P2).
    var surface by remember { mutableStateOf<SurfaceView?>(null) }
    var barSamples by remember(chosen?.url) { mutableStateOf<List<ContentRect>>(emptyList()) }

    var flash by remember { mutableStateOf<String?>(null) }
    /** The picture-fit mode just chosen, shown as a small pill at the top (see fitLabel). */
    var fitNote by remember { mutableStateOf<Pair<String, String>?>(null) }
    var fitNoteSeq by remember { mutableIntStateOf(0) }
    var flashSide by remember { mutableIntStateOf(0) }
    var flashSeq by remember { mutableIntStateOf(0) }
    var gauge by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var gaugeSeq by remember { mutableIntStateOf(0) }
    /* A double tap now reads like it does everywhere else: the seconds accumulate while
     * the viewer keeps tapping, and the burst is drawn on the side they tapped instead of
     * a bare “+10s” appearing and vanishing. */
    var skipSide by remember { mutableIntStateOf(0) }
    var skipTotal by remember { mutableIntStateOf(0) }
    var skipSeq by remember { mutableIntStateOf(0) }
    var skipAt by remember { mutableLongStateOf(0L) }
    /* Swipe across the picture to move through the film. Null while no scrub is running;
     * the seek is committed when the finger lifts, so a drag can be taken back. */
    var scrubFrom by remember { mutableLongStateOf(-1L) }
    var scrubTo by remember { mutableStateOf<Long?>(null) }
    /* The fraction of gain the player applies under the system volume step, so the volume
     * can move in fractions of a step instead of whole ones. */
    var volumeGain by remember { mutableFloatStateOf(1f) }

    /*
     * The small picture now teaches the gestures it shares with this screen (owner,
     * 2026-09-29 — see InlineCoach). What is left to show here is the one gesture only the
     * full screen has: pinch to zoom, step 4 of the tour.
     */
    val coachFirst = if (Settings.inlineCoachDone) PINCH_STEP else 0
    var coachStep by remember { mutableIntStateOf(if (Settings.coachDone) -1 else coachFirst) }

    /*
     * THE RUNNING PLAYER, BORROWED (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *“ছোটো পর্দা থেকে বড় পর্দায় গেলে আবার লোডিং নিয়ে চালু হয় … কিন্তু Moviebox এ এরকম কোনো
     * ক্ষেত্রেই লোডিং নেয় না”*. When the watch page is already playing this exact episode, the
     * full screen takes over THAT player instead of opening a second one, so going in and
     * coming back are a change of surface and cost nothing. A download, a different title or
     * a failed playback still builds its own player below — see [PlaybackHost.lend].
     */
    val borrowed = remember(type, id, season, episode, offlineId) {
        if (offlineId.isNullOrBlank()) PlaybackHost.lend(type, id, season, episode)
        // A download playing on the small screen comes here on the same player (2026-09-29).
        else PlaybackHost.lendOffline(offlineId)
    }
    /*
     * TWO EPISODES PLAYING AT ONCE (owner, 2026-09-27)
     * -----------------------------------------------------------------------------
     * *“কোনো সিরিজের একটা Season এর Episode চালু করে পরে যখন ওইটা চলা অবস্থায় অন্য আরেকটা
     * Episode চালু করি তখন দেখি ওই আগেরটাও বাজতেছে নতুনটার সাথে … ছোটো পর্দায় মনে হয় এরকম হয়
     * না কিন্তু বড় পর্দায় আবার ঠিকই এই সমস্যা হয়.”*
     *
     * Exactly so, and the full screen is where it had to happen: [PlaybackHost.lend] hands
     * the running player over ONLY for the very same episode, so choosing a different one
     * correctly refuses — and this screen then built a second ExoPlayer and started it while
     * the watch page's player was still running the first episode, untouched. Two decoders,
     * two audio tracks, one pair of ears. The small screen never showed it because there is
     * only ever one player there.
     *
     * A refused lend while the host still holds a live picture can only mean the viewer has
     * moved on, so the previous playback ends here — its progress saved first, exactly as
     * closing it by hand would.
     */
    LaunchedEffect(type, id, season, episode) {
        if (borrowed == null && PlaybackHost.live) PlaybackHost.close()
    }
    /** True until the first prepare decides whether the borrowed player needs one at all. */
    var adopting by remember { mutableStateOf(borrowed != null) }
    val ownPlayer = remember(borrowed) {
        if (borrowed != null) null else ExoPlayer.Builder(context)
            .setRenderersFactory(
                // 4K FebBox files are HEVC, often HDR10 or Dolby Vision. When a handset's
                // hardware decoder refuses that exact profile it used to fail the whole
                // source; decoder fallback lets Media3 drop to the next decoder (including
                // software) instead of giving up, so a 4K title plays wherever it possibly
                // can. Costs nothing for the 1080p/DASH sources, which never trigger it.
                androidx.media3.exoplayer.DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(true)
            )
            // The same scrub rule as the small player: the nearest keyframe, not an
            // exact frame fetched and decoded in the dark (measured 2026-09-28).
            .setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
            .setLoadControl(
                // Start on very little so the first frame is not held back, then keep a
                // deep buffer so the film does not stall later, and come back from a
                // rebuffer without waiting for a full four seconds of video first. The old
                // 1500/4000 pair is what made scrubbing spin: every seek left the buffer
                // empty and then refused to resume until it was four seconds deep again.
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(50_000, 240_000, 700, 3_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .setBackBuffer(30_000, true)
                    .build()
            )
            .setTrackSelector(
                // The same rung policy as the small player. Re-measured 2026-09-27: their
                // segments are 6.0 s (not ten), and the reason the top rung never held was
                // a per-connection cap at the origin, which LaneDataSource now defeats. So
                // the selector may act on what it measures: 10 s of evidence, 75% of it.
                androidx.media3.exoplayer.trackselection.DefaultTrackSelector(
                    context,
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
                // Why films used to OPEN blurry on Auto: with no history, Media3's default
                // bandwidth guess is a slow connection, so an adaptive stream's first
                // seconds came from its lowest rung and only climbed afterwards (the
                // owner's 2026-09-16 report). Assume a connection that carries 1080p
                // instead; a genuinely slow network still adapts down within the first
                // measured seconds, which costs one short rebuffer at worst — the trade
                // every major player makes. Non-adaptive mp4 sources never consult this.
                androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(context)
                    .setInitialBitrateEstimate(2_500_000L)
                    .build()
            )
            .build()
            .apply { playWhenReady = true }
    }
    /** Whichever of the two is real: the borrowed one, or this screen's own. */
    val player = borrowed ?: ownPlayer!!

    val episodeIndex = episodeList.indexOfFirst { it.number == episode }
    val hasPrev = type == "tv" && episodeIndex > 0
    val hasNext = type == "tv" && episodeIndex >= 0 && episodeIndex + 1 < episodeList.size
    val hasNextUp = type != "tv" && nextUp != null
    // Up next (see UpNext): the next episode, or episode 1 of the next season after a
    // season's last one. Read through rememberUpdatedState in the player listener below,
    // which is created once: it used to test a `hasNext` frozen at its first composition,
    // before the episode list had loaded, so it could stay false for the whole episode.
    val onPlayingSeason = (seasonNow ?: season) == season
    val nextSeasonNo =
        if (type == "tv" && season != null && onPlayingSeason && episodeIndex >= 0 && !hasNext)
            seasonRefs.map { it.number }.filter { it > season }.minOrNull() else null
    val upNextSpot: Pair<Int, Int>? = when {
        hasNext && onPlayingSeason -> (season ?: 1) to episodeList[episodeIndex + 1].number
        nextSeasonNo != null -> nextSeasonNo to 1
        else -> null
    }
    val upNextNow by rememberUpdatedState(upNextSpot)
    val onEpisodeNow by rememberUpdatedState(onEpisode)
    var upNextTick by remember { mutableIntStateOf(0) }
    // The listeners below are created once; the episode they belong to is read fresh.
    val upNextKey by rememberUpdatedState(UpNext.key(type, id, season, episode))

    fun handOver() {
        Handoff.put(type, id, season, episode, player.currentPosition, sources, chosen?.url)
    }

    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        // FLAG_KEEP_SCREEN_ON is NOT set here any more. It used to be added the moment this
        // screen opened and removed only when it closed, so a title that would not play left
        // the display burning behind an error message for as long as the viewer left it
        // there. Measured on the owner's handset on 2026-08-24, an evening when nothing
        // played: 26% battery at 00:55, 12% at 01:22, 9% at 01:26, and App info attributing
        // 80% of everything spent since the last full charge to this app. The flag is now
        // held by the effect below, and only while there is really a picture to watch.
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.apply { screenBrightness = -1f }
            Settings.saveProgress(type, id, season, episode, player.currentPosition, player.duration, mbId)
            // যা দেখা হলো তা অ্যাকাউন্টেও উঠুক — মিনিটে একবারের বেশি নয়, তাই এটা
            // দেখা বন্ধ করে না আর ডেটাও খায় না। সাইন-ইন না থাকলে কিছুই যায় না।
            HistorySync.pushLater()
            // A borrowed player belongs to the watch page: it is handed back still playing,
            // which is why coming out of the full screen no longer reloads anything either.
            if (borrowed != null) PlaybackHost.takeBack(
                chosen?.let { c -> c.mirrors.getOrNull(mirrorIndex)?.let { m -> c.copy(url = m) } ?: c },
                sources,
            ) else player.release()
        }
    }

    /**
     * The display is kept awake for playback and for the wait immediately before it, and
     * for nothing else. Paused, failed, or sitting on the server sheet, the phone is
     * allowed to sleep exactly as it would in any other app.
     */
    DisposableEffect(playing, buffering, failed) {
        val window = activity?.window
        val keep = playing || (buffering && !failed)
        if (keep) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { }
    }

    // Resolve. A measured list is used the moment it exists; otherwise the full measured
    // list is asked for, because that is the one that is ordered best first.
    LaunchedEffect(type, id, season, episode) {
        Perf.begin("$type/$id s=$season e=$episode “$titleHint” edition=$titleEdition")
        Settings.recordHistory(type, id, titleHint, posterHint, season, episode, mbId)
        // A download needs nothing resolved: it is already here.
        if (offline != null) return@LaunchedEffect
        if (chosen == null && sources.any { it.usable }) {
            // Never narrow this to ok != false. A sheet where the gateway could reach
            // nothing is not a sheet with nothing playable in it: of 240 sources surveyed
            // on 2026-08-22, 79 that the edge recorded as dead served real video from an
            // ordinary network. Starting on the first usable one and letting failover walk
            // the rest is always better than refusing to start.
            chosen = bestOfEdition(sources, titleEdition) ?: sources.firstOrNull { it.usable }
            status = ""
        }
        // The extra library is now asked for EVERY title and EVERY episode, at the same
        // time as the gateway — not only for the cards that came out of its own catalogue.
        // ---------------------------------------------------------------------------
        // Up to 1.1.9 it was asked only when `MbRegistry` already held an entry for this
        // id, which is true only of titles opened from that catalogue, and the detail page
        // filled the registry for episode 1 alone. So every episode after the first of
        // every TMDB series had exactly one chance of playing: the gateway. Measured on
        // 2026-09-14 over twenty episodes of five series, six of them came back with no
        // working server at all — Game of Thrones S1E1, Wednesday S2E1 and S1E8, The Last
        // of Us S1E1, S1E4 and S2E1 — and all six had a live 1080p HEVC copy here. The
        // gateway cannot close that gap itself: the library answers a Cloudflare Worker
        // 429 from every colo, so only the handset can ask.
        //
        // It runs concurrently with the gateway rather than after it, because it is the
        // quicker of the two by a wide margin (about 100 ms against 12-24 s cold), and
        // the owner's requirement is that a title starts on the tap.
        /*
         * Their identity for this title: from the registry, and failing that from the id
         * the screen was opened with. Watch History passes it, which is what makes a row
         * from a previous run play instead of falling back to a search by name.
         */
        val mbEntry = MbRegistry.get(id)
            ?: mbId?.takeIf { it.isNotBlank() }?.let {
                MbRegistry.Entry(it, "", titleHint, null)
            }
        val mbOnly = mbEntry != null
        Perf.mark("route mbOnly=$mbOnly subject=${mbEntry?.subjectId.orEmpty()} cached=${sources.size}")
        // What our own catalogue says this runs for, in minutes: a film's runtime, or this
        // episode's. Used only to refuse an answer of grossly the wrong length, so one
        // title's video can never be played under another title's name.
        val epRuntime = if (type == "tv") episodeList.firstOrNull { it.number == episode }?.runtime else null
        val mbJob = async {
            val mb = mbEntry
            runCatching {
                if (mb != null) MovieBoxClient.resolve(
                    type, mb.title, mb.year, season, episode, startIndex = 1,
                    knownSubjectId = mb.subjectId, knownDetailPath = mb.detailPath,
                    expectMin = epRuntime,
                )
                else if (titleHint.isNotBlank()) {
                    // The year and the running time are what tell two films of one name
                    // apart, so they are looked up before anything is matched. Usually
                    // they are already here, put down by the detail page or the row this
                    // title was tapped on; when they are not, they are fetched inside this
                    // same parallel branch, where the wait costs nothing because the
                    // gateway is being asked at the same moment.
                    var facts = TitleFacts.get(type, id)
                    if (facts == null && id > 0) {
                        runCatching { Api.title(type, id) }.getOrNull()?.let { d ->
                            TitleFacts.put(type, id, d.year, d.runtime, d.originalTitle)
                            facts = TitleFacts.get(type, id)
                        }
                    }
                    MovieBoxClient.resolve(
                        type, titleHint, facts?.year, season, episode, startIndex = 900,
                        expectMin = epRuntime ?: facts?.runtimeMin,
                        originalTitle = facts?.originalTitle,
                    )
                }
                else emptyList()
            }.getOrNull().orEmpty()
        }
        if (chosen == null && !mbOnly) {
            status = "Finding the best server"
            runCatching { Api.play(type, id, season, episode) }.onSuccess {
                // The last gate before an adult title reaches the screen.
                //
                // Family Mode already keeps these out of the rows, and a blocked card
                // cannot be tapped, but a title can still be arrived at from history, from
                // a search made before the switch was turned on, or from a handoff. The
                // certificate travels with the play answer, so it is checked here too, and
                // this check is the one nothing can walk around.
                if (Settings.familyMode && it.mature) {
                    failed = true
                    status = "This title is rated " + (it.certification ?: "adult") +
                        ".\nFamily Mode is on, so it will not play."
                    return@onSuccess
                }
                if (it.sources.isNotEmpty() && chosen == null) {
                    // The gateway has ordered these from Cloudflare's datacentre. The
                    // phone settles the top of that order for itself, because these CDNs
                    // treat a datacentre and a handset on a mobile network very
                    // differently, and because a signed URL can expire between the two.
                    val ordered = runCatching { SourceRace.order(it.sources, want = SourceRace.wantedEdition(titleHint)) }.getOrDefault(it.sources)
                    sources = ordered
                    // The race has just told us which of these this phone can really open,
                    // so the first survivor is started even when the gateway proved none of
                    // them: from Cloudflare's datacentre most of these answer 429 or refuse
                    // the connection outright, and from a handset they play.
                    val pick = bestOfEdition(ordered, titleEdition)
                        ?: ordered.firstOrNull { s -> s.ok != false }
                        ?: ordered.firstOrNull { s -> s.usable }
                    if (pick != null) { chosen = pick; status = "" }
                }
            }
        }
        if (!mbOnly) runCatching { Api.play(type, id, season, episode, full = true) }
            .also { Perf.mark("gateway.play.full n=" + (it.getOrNull()?.sources?.size ?: -1)) }
            .onSuccess { full ->
                if (full.sources.isNotEmpty()) {
                    PlayCache.put(type, id, season, episode, full)
                    sources = full.sources
                    val best = bestOfEdition(full.sources, titleEdition)
                        ?: full.sources.firstOrNull { it.ok != false }
                        ?: full.sources.firstOrNull { it.usable }
                    // Upgrade to the genuinely best server only while nothing has started
                    // playing yet, so a running film is never yanked out from under anyone.
                    if (best != null && (chosen == null || (!startedOnce && best.url != chosen?.url))) {
                        chosen = best
                        mirrorIndex = -1; attempt = 0; containerAttempt = 0
                        status = ""
                    }
                }
                // No failure is declared here any more. The origin is still being asked
                // at this moment, and it answers for titles and episodes the gateway has
                // nothing for, so announcing “No server has this yet” now put an error on
                // screen in front of a title that was about to play. The one report is
                // made below, after every source has had its turn.
            }
        // The origin's answer, merged with whatever the gateway found.
        // ---------------------------------------------------------------------------
        // It is added to the list rather than replacing it, so nothing the app could
        // already play is ever taken away — if the origin is rate limited, blocked in
        // some region, or simply down, the older servers are still sitting underneath
        // and the picture does not stop. Ordering then puts the origin first (see
        // SourceRace.originRank), which is the owner's “VIP plays first” with automatic
        // fallback, and both halves of that are one mechanism rather than two.
        val mbFound = runCatching { mbJob.await() }.getOrNull().orEmpty()
        Perf.list(
            "origin.resolve",
            mbFound.map { "${it.provider} | ${it.label} | ${it.type} | ${it.height}p | " + (MovieBoxClient.originKey(it.id)?.subjectId.orEmpty()) },
        )
        if (mbFound.isNotEmpty()) {
            // Deduplicated by the COPY, not by the url: a progressive file is signed
            // afresh on every resolve, so the same file arrives with a different query
            // string and used to survive as a second row (owner, 2026-09-27 — see
            // PlaySource.copyKey).
            val merged = (mbFound + sources).distinctBy { it.copyKey }
            val ordered = runCatching { SourceRace.order(merged, want = SourceRace.wantedEdition(titleHint)) }.getOrNull() ?: merged
            PlayCache.put(type, id, season, episode, PlayResponse(sources = ordered))
            sources = ordered
            val pick = bestOfEdition(ordered, titleEdition)
                ?: ordered.firstOrNull { s -> s.ok != false }
                ?: ordered.firstOrNull { s -> s.usable }
            // A film already running is never yanked out from under the viewer; the
            // upgrade only applies while nothing has started.
            if (pick != null && (chosen == null || (!startedOnce && pick.url != chosen?.url))) {
                chosen = pick; failed = false; status = ""
                mirrorIndex = -1; attempt = 0; containerAttempt = 0
            } else if (chosen != null) {
                failed = false; status = ""
            }
        }
        // Report a failure only now that every source has had its turn, so a title that
        // does play never flashes an error first.
        if (chosen == null) {
            failed = true
            /*
             * WHAT TO SAY WHEN A SEASON WAS NEVER PUBLISHED (owner, 2026-09-17)
             * -------------------------------------------------------------------------
             * Bigg Boss [Hindi] is the case: the library holds seasons 14 to 20 and our
             * catalogue starts at 1, so season 1 episode 1 cannot play — and “could not
             * reach“ is not what happened. The resolver records the seasons that do exist
             * (MbAvailability), and the viewer is told which they are instead of being told
             * something untrue. Playing season 14 in season 1's place is never an option.
             */
            val have = MbAvailability.seasonSummary(MbRegistry.get(id)?.subjectId ?: mbId)
            status = when {
                have.isNotEmpty() && type == "tv" ->
                    "This season is not in the library yet. The ones it has: Season " + have + "."
                mbOnly -> "Could not reach MovieHouse"
                else -> "No server has this yet"
            }
        }
        // A MovieBox-only title has a negative placeholder id, which no subtitle route
        // knows. When the gateway's search matched it to a TMDB entry (see MbTmdb) the
        // captions are asked for under that id instead; with no match, none are asked for
        // at all rather than a wrong film's being fetched.
        val subsId = if (id > 0) id else MbTmdb.get(id) ?: -1
        // The origin library's own captions, which the app never used to ask for.
        // ---------------------------------------------------------------------------
        // PlayCache.kt recorded, for two releases, that this library publishes no captions
        // anywhere reachable — “their four caption endpoints all answer 404, extCaptions
        // came back empty on all fifteen titles probed”. That was measured against their
        // web flow, which is dead. Asked properly on 2026-09-14, with the resource id that
        // resolve already has in hand, the mobile API answers with real signed .srt files:
        // Game of Thrones season 1 episode 1 carries English and বাংলা, Animal carries ten.
        // These are ADDED to whatever our own service returns, never instead of it.
        //
        // Asked of more than one of their files, too. They keep every dubbed edition as
        // its own subject with its own resource, and the caption sets are per resource —
        // measured 2026-09-15: the same film answered with ten tracks under one resource
        // and with nothing under another. The captions of a sibling edition are the
        // captions of the same film, so when the playing file has none, the next two
        // origin files in the list are asked as well before giving up on subtitles.
        val originSubs = buildList {
            val tried = mutableSetOf<String>()
            val order = listOfNotNull(chosen) + sources.filter { it.origin && it.url != chosen?.url }
            for (c in order) {
                if (!c.origin) continue
                if (!tried.add(MovieBoxClient.originKey(c.id)?.subjectId ?: c.id)) continue
                addAll(runCatching { MovieBoxClient.captionsFor(c) }.getOrNull().orEmpty())
                if (isNotEmpty() || tried.size >= 3) break
            }
        }.distinctBy { it.url }
        Perf.list("subs.origin", originSubs.map { it.language + " | " + it.label })
        if (originSubs.isNotEmpty()) subs = (subs + originSubs).distinctBy { it.url }
        if (subsId > 0) runCatching { Api.subtitles(type, subsId, season, episode) }.onSuccess { list ->
            Perf.list("subs.gateway", list.subtitles.map { it.language + " | " + it.label })
            subs = (subs + originSubs + list.subtitles).distinctBy { it.url }
            // Captions are never switched on behind the viewer's back. They used to be,
            // and because turning one on rebuilt the whole media source, the film reloaded
            // a few seconds after it started, every single time, for everybody.
            if (Settings.subtitleLanguage == "Off" || subIndex >= 0) return@onSuccess
            // A default language is a request to have it ready, not a request to interrupt.
            // It is downloaded quietly and only shown once it is a real file on disk, so
            // the picture never waits for a caption host.
            val found = runCatching {
                SubtitleCache.bestFor(context, subs, Settings.subtitleLanguage)
            }.getOrNull()
            if (found != null) {
                subFiles = (subFiles + (found.first to found.second)).distinctBy { it.first }
                subIndex = found.first
            }
        }
    }

    // Episodes for whichever season is showing, so the picker is real on every season.
    LaunchedEffect(type, id, seasonNow) {
        if (type != "tv") return@LaunchedEffect
        val s = seasonNow ?: return@LaunchedEffect
        if (s == season && episodes.isNotEmpty()) { episodeList = episodes; return@LaunchedEffect }
        runCatching { Api.season(id, s) }.onSuccess { episodeList = it.episodes }
    }

    // subIndex is deliberately NOT a key here.
    //
    // It used to be, and that single line was the “subtitles make it load forever” bug.
    // Every caption change tore the media source down and called prepare() again, so the
    // film reloaded from scratch the moment the caption list arrived and auto-selected a
    // language. Worse, the caption was side-loaded straight off the network, so ExoPlayer
    // merged a text track that was answering 429 into the video and sat in
    // STATE_BUFFERING waiting for it. Changing server could not help, because the same
    // dead caption was reattached every time; turning captions off did help, because that
    // rebuilt without it. That is exactly the behaviour that was reported.
    //
    // Now: the video is prepared for its own reasons only, captions are attached as local
    // files that are already on disk, and choosing between them is track selection.
    LaunchedEffect(chosen?.url, mirrorIndex, attempt, containerAttempt, subFiles) {
        if (offline != null && adopting && borrowed != null) {
            // The download is already playing on this very player (the small screen lent it):
            // only the surface changes, nothing is prepared again.
            adopting = false
            status = ""
            preparedAt = System.currentTimeMillis()
            startedOnce = true
            seekTarget = -1L
            buffering = player.playbackState == Player.STATE_BUFFERING
            duration = player.duration.coerceAtLeast(0L)
            position = player.currentPosition.coerceAtLeast(0L)
            playing = player.isPlaying || player.playWhenReady
            player.videoSize.let { sz ->
                if (sz.width > 0 && sz.height > 0) {
                    videoAspect = sz.width.toFloat() / sz.height
                    playingWidth = sz.width
                    playingHeight = sz.height
                }
            }
            player.currentTracks.let { t ->
                qualities = readQualities(t)
                audios = readAudioTracks(t)
                audioTrackGroups = audioGroups(t)
            }
            player.play()
            return@LaunchedEffect
        }
        if (offline != null) {
            // Straight out of the cache, with the download's own stream keys, so the
            // representation that plays is the representation that was written to disk.
            status = ""
            preparedAt = System.currentTimeMillis()
            val item = dev.sourovstore.moviehouse.download.OfflineSubs.attach(context, offline.request.id, offline.request.toMediaItem())
            val factory = DefaultMediaSourceFactory(dev.sourovstore.moviehouse.download.OfflineSubs.readFactory(context))
            player.setMediaSource(factory.createMediaSource(item))
            player.prepare()
            val resume = if (seekTarget >= 0) seekTarget
            else Settings.loadProgress(type, id, season, episode, mbId)
            if (resume > 3000) player.seekTo(resume)
            seekTarget = -1L
            player.play()
            return@LaunchedEffect
        }
        val src = chosen ?: return@LaunchedEffect
        val url = if (mirrorIndex >= 0) src.mirrors.getOrNull(mirrorIndex) ?: return@LaunchedEffect else src.url
        /*
         * A BORROWED PLAYER IS ALREADY PLAYING THIS (owner, 2026-09-18)
         * ---------------------------------------------------------------------
         * The one thing that must NOT happen on the way in: preparing the very file that is
         * already open on this very player. That is the loading he sees. So when the watch
         * page handed its player over and the address matches, this screen adopts what is
         * running — no source, no prepare, no seek — and only the surface changes.
         */
        if (adopting) {
            adopting = false
            val running = player.currentMediaItem?.localConfiguration?.uri?.toString()
            if (running == url && subFiles.isEmpty()) {
                status = ""
                preparedAt = System.currentTimeMillis()
                startedOnce = true
                seekTarget = -1L
                // An adopted player is already READY, so it may never send this screen a
                // state change: everything the listeners would have set is read once, here,
                // or the screen would sit behind its own spinner over a playing film.
                buffering = player.playbackState == Player.STATE_BUFFERING
                duration = player.duration.coerceAtLeast(0L)
                position = player.currentPosition.coerceAtLeast(0L)
                playing = player.isPlaying || player.playWhenReady
                player.videoSize.let { s ->
                    if (s.width > 0 && s.height > 0) {
                        videoAspect = s.width.toFloat() / s.height
                        // The rung the bar and the sheet are both named from. Without these
                        // two numbers an adopted player reports no picture at all, and the
                        // menus fall back to whatever the catalogue declared — which is how
                        // the bar and the sheet came to say two different things.
                        playingWidth = s.width
                        playingHeight = s.height
                    }
                }
                /*
                 * AND ITS TRACKS — the lists the menus are made of.
                 *
                 * `onTracksChanged` has already fired on this player, on the screen that
                 * lent it. A screen that adopts it is never told again, so Quality and
                 * Audio were built from empty lists over a film whose tracks were sitting
                 * right there on the player. Read once, here, exactly as the listener does.
                 */
                player.currentTracks.let { t ->
                    qualities = readQualities(t)
                    audios = readAudioTracks(t)
                    audioTrackGroups = audioGroups(t)
                }
                player.play()
                return@LaunchedEffect
            }
        }
        status = ""
        // streamFactory, not httpFactory: the origin caps ONE connection at ~0.5 Mbit/s,
        // so its DASH segments are fetched in several byte ranges at once (LaneDataSource).
        val http = streamFactory(src.headers)
        val ladder = containerLadder(src.type, src.mime)
        val mime = ladder.getOrNull(containerAttempt.coerceIn(0, ladder.lastIndex))
        val builder = MediaItem.Builder().setUri(url)
        if (mime != null) builder.setMimeType(mime)
        if (subFiles.isNotEmpty()) {
            builder.setSubtitleConfigurations(
                subFiles.mapNotNull { (i, uri) ->
                    val t = subs.getOrNull(i) ?: return@mapNotNull null
                    MediaItem.SubtitleConfiguration.Builder(uri)
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(subtitleTag(i, t.language))
                        .build()
                }
            )
        }
        // Where the viewer had got to survives a server change, a container retry and the
        // hand over from the small player. It is never restarted from the beginning.
        val keep = player.currentPosition
        preparedAt = System.currentTimeMillis()
        Perf.mark("prepare ${src.provider} ${src.type} ${src.height}p “${src.label}” ${java.net.URI(url).host}")
        reportedUrl = null
        // DefaultDataSource, not the raw HTTP factory: captions are local files now, and an
        // HttpDataSource cannot open a file:// URI. It also stops the video CDN's Referer,
        // Origin and signed Cookie being sent to a caption host, which they never wanted.
        val sources = DefaultMediaSourceFactory(
            androidx.media3.datasource.DefaultDataSource.Factory(context, http)
        )
        player.setMediaSource(sources.createMediaSource(builder.build()))
        player.prepare()
        val resume = when {
            seekTarget >= 0 -> seekTarget
            keep > 3000 -> keep
            else -> Settings.loadProgress(type, id, season, episode, mbId)
        }
        if (resume > 3000) player.seekTo(resume)
        seekTarget = -1L
        player.play()
    }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    duration = player.duration.coerceAtLeast(0L)
                    startedOnce = true
                    pass = 0
                    // Tell the gateway this host really worked, from a real phone on a
                    // real network, with how long it took to the first frame. That is the
                    // measurement no edge check can make for us.
                    val u = chosen?.url
                    if (u != null && u != reportedUrl) {
                        reportedUrl = u
                        val ms = (System.currentTimeMillis() - preparedAt).toInt()
                        Perf.mark("READY prepare->ready=${ms}ms " + (chosen?.let { c -> c.provider + " " + c.type + " " + c.height + "p " + c.label } ?: ""))
                        scope.launch { Api.report(u, true, ms, "first-frame") }
                    }
                }
                if (state == Player.STATE_ENDED && Settings.autoplayNext) {
                    val nx = upNextNow
                    if (nx != null && UpNext.dismissed != upNextKey) {
                        // Leaving this episode: its card must not linger over the next one's
                        // first seconds while the old clock is still on screen.
                        UpNext.dismissed = upNextKey; upNextTick += 1
                        onEpisodeNow(nx.first, nx.second)
                    }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoAspect = size.width * size.pixelWidthHeightRatio / size.height
                    // The one number that cannot be argued with: what is being decoded.
                    playingHeight = size.height
                    playingWidth = size.width
                }
            }
            override fun onTracksChanged(tracks: Tracks) {
                // The quality list is what this stream really carries, read off its own
                // tracks. Nothing is offered that the server cannot actually deliver.
                qualities = readQualities(tracks)
                audios = readAudioTracks(tracks)
                audioTrackGroups = audioGroups(tracks)
            }
            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() }.trim()
            }
            override fun onPlayerError(error: PlaybackException) {
                // The copy's last segment is broken: that is the end (UpNext.isTailError).
                if (UpNext.isTailError(error.errorCode, player.currentPosition, player.duration)) {
                    Perf.mark("full.tail at=" + player.currentPosition + "/" + player.duration + "ms -> ended")
                    buffering = false
                    val nx = upNextNow
                    if (Settings.autoplayNext && nx != null &&
                        UpNext.dismissed != upNextKey
                    ) {
                        UpNext.dismissed = upNextKey; upNextTick += 1
                        onEpisodeNow(nx.first, nx.second)
                    }
                    return
                }
                if (offline != null) {
                    failed = true
                    status = "This download will not open.\nDelete it on the Downloads tab and take it again."
                    return
                }
                // A caption is never a reason to abandon a server. If a text track is what
                // broke, drop the captions and keep the picture: the viewer came for the
                // film. This is what used to send the player round the whole server list
                // twice, failing identically each time, because the same dead caption was
                // reattached to every server it tried.
                if (subFiles.isNotEmpty() && isTextTrackProblem(error)) {
                    subFiles = emptyList()
                    subIndex = -1
                    subNote = "Subtitles turned off so the film can play"
                    return
                }
                val src = chosen
                src?.url?.let { u ->
                    errored.add(u)
                    scope.launch { Api.report(u, false, null, "player-" + error.errorCode) }
                }
                // Every server, in the order the sheet already put them, and never a
                // filtered subset. Measured 2026-08-22 over 240 live sources: 79 that the
                // gateway had recorded as not playable served real video when contacted
                // from an ordinary network, and skipping them is why a title whose sheet
                // said “0 working” would not play at all when a dozen of its servers did.
                // Failover stays inside the language edition the viewer chose — see EditionLock.
                val playable = EditionLock.siblingsOf(sources, src)
                val ladder = containerLadder(src?.type, src?.mime)
                /*
                 * THE SAME PICTURE SOMEWHERE ELSE, BEFORE A SMALLER ONE (owner, 2026-09-27,
                 * measured on this screen 2026-09-28)
                 * -------------------------------------------------------------------------
                 * *“সমস্যা হলেই সেইটার বিকপ্লটাতে যাবে না পারলে তবেই নিচে নামবে”* — and the
                 * app's own player has obeyed that since round 4 ([failoverTarget]). THIS
                 * screen was left behind on "the next row in the sheet", and the difference
                 * is not theoretical. Traced on the lab handset, 2026-09-28, his own title,
                 * with `Server 2 · MP4 1080p` picked BY HAND:
                 *
                 *   prepare S2 mp4 1080p → ERROR 4003
                 *   prepare S2 mp4 1080p → ERROR 4003      (the second attempt)
                 *   prepare S3 mp4 480p  → ERROR 4003      ← the next ROW, two rungs down
                 *   prepare S3 mp4 480p  → ERROR 4003
                 *   prepare S1 dash 1080p → READY          13,499 ms after the tap
                 *
                 * Servers 8, 5 and 1 were all 1080p and all sat further down the same list.
                 * The viewer asked for 1080p, was sent to 480p, and waited 13.5 s for it.
                 *
                 * One rule for both players now, out of one function: whoever else has the
                 * rung on screen, in whatever container, and only then the nearest rung
                 * below. `errored` is the copies that have already raised an error this
                 * playback, so nothing is tried twice and the walk still terminates.
                 */
                val rung = snapToRung(playingWidth, playingHeight).takeIf { it > 0 }
                    ?: (src?.height ?: 0)
                val nextCopy = if (src != null) {
                    failoverTarget(playable, src, rung, errored + src.url)
                } else null
                when {
                    src != null && isContainerProblem(error.errorCode) && containerAttempt + 1 < ladder.size ->
                        containerAttempt += 1
                    src != null && attempt == 0 -> attempt = 1
                    src != null && mirrorIndex + 1 < src.mirrors.size -> {
                        mirrorIndex += 1; attempt = 0; containerAttempt = 0
                    }
                    nextCopy != null -> {
                        Perf.mark(
                            "failover " + rung + "p -> “" + nextCopy.provider + " " +
                                nextCopy.type + " " + nextCopy.height + "p”"
                        )
                        chosen = nextCopy; mirrorIndex = -1; attempt = 0; containerAttempt = 0
                    }
                    pass < 1 && playable.isNotEmpty() -> {
                        // Second and final pass over the whole list, then we stop and say so.
                        //
                        // A pause before it, because the first pass has just contacted every
                        // server on the sheet and failed at all of them. Going straight round
                        // again turns a dead title into a loop of sockets and buffering with
                        // the screen lit, which is the shape of the battery drain reported on
                        // 2026-08-24. A second and a half costs the viewer nothing and gives a
                        // rate-limited or briefly unhappy CDN time to answer differently.
                        pass += 1
                        status = "Trying every server once more"
                        scope.launch {
                            kotlinx.coroutines.delay(1500)
                            // A fresh pass, so the copies that failed a minute ago are
                            // candidates again — otherwise the rung rule above would have
                            // nothing left to choose from and this pass could not happen.
                            errored.clear()
                            chosen = playable.first(); mirrorIndex = -1; attempt = 0; containerAttempt = 0
                        }
                    }
                    else -> {
                        failed = true
                        status = if (EditionLock.multiEdition(sources)) {
                            EditionLock.exhaustedMessage(src)
                        } else {
                            "We tried every server twice and none of them would play this.\n" +
                                "Please tell us at support@sourovstore.dev"
                        }
                    }
                }
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    /**
     * Turning a caption on, off, or swapping languages.
     *
     * If the file is already on disk this is a track selection and nothing else: no
     * reload, no rebuffer, no chance of the caption host being able to stall the film.
     * If it is not on disk yet it is fetched first, and only a caption that arrived whole
     * is ever attached. A caption that cannot be had says so and playback carries on.
     */
    LaunchedEffect(subIndex, subs) {
        if (subIndex < 0) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            return@LaunchedEffect
        }
        val chosenSub = subs.getOrNull(subIndex) ?: return@LaunchedEffect
        if (subFiles.none { it.first == subIndex }) {
            subNote = "Fetching subtitles"
            val uri = runCatching { SubtitleCache.ensure(context, chosenSub) }.getOrNull()
            if (uri == null) {
                // Six of twenty titles surveyed have a broken first English entry, and for
                // three of them the very next one is a complete caption. So the next few
                // of the same language are tried before anyone is told there are none.
                val alt = runCatching {
                    SubtitleCache.bestFor(context, subs, chosenSub.language)
                }.getOrNull()
                if (alt == null) {
                    subNote = "That subtitle could not be loaded"
                    subIndex = -1
                    return@LaunchedEffect
                }
                subFiles = (subFiles + alt).distinctBy { it.first }
                subIndex = alt.first
                subNote = null
                return@LaunchedEffect
            }
            subFiles = (subFiles + (subIndex to uri)).distinctBy { it.first }
        }
        subNote = null
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(subtitleTag(subIndex, chosenSub.language))
            .build()
    }

    LaunchedEffect(subNote) { if (subNote != null) { delay(2600); subNote = null } }

    /**
     * Reading what the other servers of this title carry.
     *
     * A MovieBox edition holds one audio track, and the film's other languages are other
     * editions entirely (measured 2026-09-09). So the audio list can only be complete if the
     * app looks at the other servers' manifests — a few kilobytes each, read in the
     * background while the film is already playing, and only ever used to name a language the
     * manifest itself stated.
     */
    LaunchedEffect(sources, chosen?.url) {
        if (offline != null || sources.isEmpty()) return@LaunchedEffect
        val todo = sources.filter { StreamProbe.readable(it) && it.url != chosen?.url }.take(10)
        for (src in todo) {
            val shape = StreamProbe.cached(src) ?: StreamProbe.measure(src) ?: continue
            if (shape.statedLanguages.isEmpty()) continue
            shapes = shapes + (src.url to shape)
        }
    }

    /*
     * THE CATALOGUE'S EDITIONS, SO THE FULL SCREEN OFFERS WHAT THE SMALL SCREEN DOES
     * -----------------------------------------------------------------------------------
     * The small screen's Resources picker reads the subject's own `dubs` (editionsOf) and lists
     * every language edition; the full screen used to read only the servers measured for this
     * episode, so on the many titles whose sibling editions were not in this sheet it had no Audio
     * option at all (owner, 2026-09-22). Asked once here, the same way the detail page asks, and
     * only used to fill in languages no measured server already carries — see [buildAudioMenu].
     */
    val playSubjectId = remember(type, id) { mbId ?: MbRegistry.get(id)?.subjectId }
    var editions by remember(type, id) { mutableStateOf<List<MovieBoxMobile.Dub>>(emptyList()) }
    LaunchedEffect(playSubjectId) {
        val sid = playSubjectId
        if (sid.isNullOrBlank() || editions.isNotEmpty() || offline != null) return@LaunchedEffect
        val got = runCatching { MovieBoxClient.editionsOf(sid) }.getOrNull().orEmpty()
        if (got.size > 1) editions = got
    }

    /*
     * The quality list a viewer sees: the Representations the running stream carries, and
     * the sibling per-rung files of the same subject, season, episode and language edition —
     * see QualityMenu.kt for what was measured on MovieBox's own answer.
     */
    /*
     * ONE RUNG, READ ONCE, GIVEN TO BOTH (owner, 2026-09-27 — see [adaptiveOf]).
     * The bar and the sheet are two views of the same fact, so the fact is computed here,
     * above both of them, and neither is allowed to work it out again for itself.
     */
    val adaptiveNow = adaptiveOf(qualities.map { it.height }, chosen)
    val playingRung = advertisedRung(chosen?.height, playingWidth, playingHeight, adaptiveNow)

    val qualityRows = buildQualityMenu(
        inStreamHeights = qualities.map { it.height },
        sources = sources,
        current = chosen,
        cap = qualityCap,
        playingRung = playingRung,
    )

    // The audio list a viewer sees: this file's own tracks, then languages measured elsewhere,
    // then any edition the catalogue lists that no server here carried.
    val audioRows = buildAudioMenu(
        audios, sources, shapes, chosen?.url,
        editionName = editionLanguage(chosen?.label) ?: titleEdition,
        editions = editions,
        // Whatever copy is carrying it, the language on screen is the one marked
        // (owner, 2026-09-27) — see AudioMenu.playingLanguage.
        playingLanguage = editionLanguage(chosen?.label) ?: titleEdition,
    )

    // What the viewer is actually being shown, written down so it can be checked against
    // MovieBox's own answer instead of argued about (owner, 2026-09-26).
    LaunchedEffect(audioRows, qualityRows, editions, chosen?.url, audios, qualityCap) {
        Perf.list("menu.editions", editions.map { it.name + " | " + it.code + " | " + it.subjectId })
        Perf.list("menu.audio", audioRows.map { it.label + " | inStream=" + it.inStream + " | sel=" + it.selected + " | " + it.provider })
        Perf.list("menu.quality", qualityRows.map { it.label + " | inStream=" + it.inStream + " | sel=" + it.selected })
        Perf.mark(
            "pills audio=“" + audioMenuPill(audioRows, audios, editionLanguage(chosen?.label) ?: titleEdition) +
                "” quality=“" + qualityPillLabel(qualityRows, qualityCap, playingRung) +
                "” chosenLabel=“" + chosen?.label.orEmpty() + "” titleEdition=“" + titleEdition.orEmpty() + "”"
        )
    }

    /**
     * A download, checked against what was ordered.
     *
     * This is the owner's rule made into code: a copy that plays at a different size, or in a
     * different language, than the one the viewer asked for must say so out loud rather than
     * pass quietly. The comparison is between the metadata written when the download started
     * and the tracks the file on disk actually turned out to have.
     */
    LaunchedEffect(audios, qualities, offlineId) {
        val m = offlineMeta ?: return@LaunchedEffect
        if (qualities.isEmpty() && audios.isEmpty()) return@LaunchedEffect
        val gotHeight = qualities.maxOfOrNull { it.height } ?: 0
        val wantHeight = m.chosenHeight
        val gotLang = audios.firstOrNull { it.selected }?.language
        val wantLang = m.chosenLang
        val problems = ArrayList<String>(2)
        if (wantHeight > 0 && gotHeight > 0 && gotHeight != wantHeight) {
            problems.add("this copy is ${gotHeight}p, not ${wantHeight}p")
        }
        if (wantLang.isNotBlank() && !gotLang.isNullOrBlank() && !AudioLabels.matches(gotLang, AudioLabels.code(AudioLabels.display(wantLang)))) {
            problems.add("its audio is " + AudioLabels.display(gotLang) + ", not " + AudioLabels.display(wantLang))
        }
        if (problems.isNotEmpty()) subNote = problems.joinToString(" and ").replaceFirstChar { it.uppercase() }
    }

    /**
     * The check that keeps a language honest: after a switch made to get one, the new file's
     * tracks are read and compared with the ask, and the viewer is told the truth either way.
     */
    LaunchedEffect(audios, chosen?.url) {
        val asked = audioAsked ?: return@LaunchedEffect
        if (audios.isEmpty()) return@LaunchedEffect
        val note = audioSwitchNote(asked, audios)
        audioAsked = null
        if (note != null) subNote = note
    }

    /*
     * Left the app with a film running? It pauses, and picks up where it was on return.
     *
     * Nothing did this before 1.2.4: pressing Home kept the decoder and the network going
     * against a screen that was off, which is the most expensive thing this app can possibly
     * do to a battery and is not what the viewer asked for. Written as its own tool so the
     * inline player and Clips behave the same way — see PauseWhenAway.
     */
    // Background play (Settings, see BackgroundPlay) keeps the host's film going; a player
    // of this screen's own has no notification behind it, so it still waits.
    PauseWhenAway(player, keepPlaying = { borrowed != null && BackgroundPlay.keepsPlaying() }) {
        Settings.saveProgress(type, id, season, episode, player.currentPosition, duration, mbId)
    }

    /*
     * THE FLOATING WINDOW WORKS FROM HERE TOO (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *“আমাদের বড় পর্দা থেকে ইউজার সরাসরি ফোনের Home দিয়ে Back করলে বাইরের দিকে PIP চালু হয়
     * না কেনো?”* — the activity asks Pip.Frontmost who is playing when the viewer leaves,
     * and while this screen is up the answer has to be this player, not the watch page's.
     * Registered for exactly as long as the screen lives, and the window's three buttons
     * then move THIS film.
     */
    DisposableEffect(player) {
        Pip.Frontmost.fullscreen = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = player.isPlaying
            override val wantsToPlay: Boolean get() = player.isPlaying ||
                (player.playWhenReady && player.playbackState == androidx.media3.common.Player.STATE_BUFFERING)
            override val aspect: Float get() = videoAspect
            // Nothing floats before the first frame (owner, 2026-09-25).
            override val started: Boolean get() = startedOnce
            override fun playPause() { if (player.isPlaying) player.pause() else player.play() }
            override fun nudge(ms: Long) {
                player.seekTo((player.currentPosition + ms).coerceIn(0, player.duration.coerceAtLeast(0)))
            }
        }
        onDispose { Pip.Frontmost.fullscreen = null }
    }

    // The middle button of the floating window says what the film is doing, not what it was
    // doing when the window opened. It is handed to whichever activity is the window (Pip).
    LaunchedEffect(playing, videoAspect, Pip.active) {
        Pip.update(videoAspect, playing)
    }

    /*
     * THE PICTURE CAP — AND THE CAP NOBODY ASKED FOR (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *“এখানে দেখেন সার্ভারে দেখাচ্ছে 1080p যেটা দিয়ে চালু হয়েছে সেটা ছিলো 1080p কিন্তু আমাদের
     * এখানে দেখাচ্ছে 720p”* — measured against his 720 × 1560 handset, and he is right that
     * something was holding the film down.
     *
     * Media3's own default is to refuse any video track larger than the phone's PANEL
     * (`Parameters.getDefaults(context)` sets the viewport to the display), so on a 720p
     * screen a 1080p rung was never selected however fast the line was and whatever the
     * server offered. That default is a data saver, not a truth, and it is not what the
     * owner asked for: a film opens at the best it has, and the LINE decides after that.
     *
     * So the viewport limit is lifted whenever there is no explicit choice, and an explicit
     * choice is applied as a real ceiling on both sides.
     */
    LaunchedEffect(qualityCap, qualities) {
        /*
         * The ceiling is a RUNG, and a rung is not always the stored height: the 1080 rung
         * of a 2.35:1 film is 1920×816, and plenty of encoders round 1080 up to 1088 for
         * macroblock alignment. Capping at the bare number would exclude the very track the
         * row stands for and silently drop the viewer a rung. The ladder's own snapping
         * tolerance (±8, see [snapToRung]) is therefore allowed here too.
         */
        val ceiling = if (qualityCap <= 0) Int.MAX_VALUE else qualityCap + 8
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, ceiling)
            .setViewportSize(Int.MAX_VALUE, Int.MAX_VALUE, false)
            .build()
    }

    // The chosen language, applied to the running file. An override is used rather than
    // only a preference so the switch happens on the track the viewer actually tapped,
    // and it is cleared when the file has nothing in that language — the file's own
    // choice is then left alone instead of forcing a language nobody asked for.
    LaunchedEffect(audioPick, audioForce, audios, audioTrackGroups) {
        val groups = audioTrackGroups
        val target = audioForce?.let { (g, t) -> audios.firstOrNull { it.group == g && it.track == t } }
            ?: pickAudio(audios, audioPick)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().let { b ->
            if (target != null && target.group < groups.size) {
                b.setOverrideForType(
                    TrackSelectionOverride(groups[target.group].mediaTrackGroup, listOf(target.track))
                )
            } else {
                b.clearOverridesOfType(C.TRACK_TYPE_AUDIO)
            }
        }.build()
    }

    // Speed is the viewer's, not the film's: it holds across episodes and survives the
    // press-and-hold gesture, which returns to this speed instead of snapping to 1x.
    LaunchedEffect(speed, chosen?.url) { if (!speedHeld) player.setPlaybackSpeed(speed) }

    /*
     * The clock, and the resume point, once a second — but only while somebody is looking.
     *
     * Gated on the lifecycle (owner asked about battery, 2026-09-16): pressing Home used to
     * leave this loop reading the player and writing SharedPreferences every second for as
     * long as the app stayed in memory. The position is written once on the way out instead,
     * so nothing is lost, and the loop starts again on the way back in.
     */
    LaunchedEffect(resumed) {
        if (!resumed) {
            Settings.saveProgress(type, id, season, episode, position, duration, mbId)
            return@LaunchedEffect
        }
        while (true) {
            position = player.currentPosition
            if (player.duration > 0) duration = player.duration
            Settings.saveProgress(type, id, season, episode, position, duration, mbId)
            delay(1000)
        }
    }

    // A film that stalls in the middle is the same complaint as one that will not start,
    // and it never used to be handled: the player only changed server on an error, and a
    // server that simply stops delivering never raises one, so the spinner turned for as
    // long as the viewer was willing to watch it.
    //
    // So a stall is now treated as a failure of that server. Nine seconds of buffering
    // while the viewer is trying to watch, and playback moves to the next server at the
    // very same second of the film. The seek target carries the position across, so
    // nothing restarts from the beginning.
    LaunchedEffect(chosen?.url, resumed) {
        if (offline != null) return@LaunchedEffect
        // Nothing to fail over to while the app is away, and playback there is paused by
        // PauseWhenAway, so a “stall” while away is not a stall. The watchdog restarts with
        // a clean count the moment the viewer is back.
        if (!resumed) return@LaunchedEffect
        var stalledFor = 0
        // How long to let this exact source buffer before failing over. 1080p and below keep
        // the original 9 s; a 4K source is given 25 s and a 4K REMUX 30 s, because a heavier
        // stream legitimately takes longer to fill its buffer and dropping it early is what
        // made hand-picked 4K “not play”. The grace is read from the source, not hardcoded.
        val grace = chosen?.stallGraceSec ?: 9
        while (true) {
            delay(1000)
            val stuck = buffering && player.playWhenReady && !failed
            stalledFor = if (stuck) stalledFor + 1 else 0
            if (stalledFor < grace) continue
            stalledFor = 0
            val src = chosen ?: continue
            val at = player.currentPosition
            src.url.let { u -> scope.launch { Api.report(u, false, null, "stall") } }
            // A stall moves to another SERVER, never to another language — see EditionLock.
            val family = EditionLock.siblingsOf(sources, src)
            val here = family.indexOfFirst { it.url == src.url }
            val next = when {
                mirrorIndex + 1 < src.mirrors.size -> null
                here >= 0 && here + 1 < family.size -> family[here + 1]
                else -> family.firstOrNull { it.url != src.url }
            }
            seekTarget = at
            if (next == null) {
                mirrorIndex += 1; containerAttempt = 0
            } else {
                chosen = next; mirrorIndex = -1; attempt = 0; containerAttempt = 0
            }
        }
    }
    // Fill the screen (R-P2): a few frames of the running picture are copied small and
    // measured, and only when BAR_MIN_SAMPLES of them agree is the picture moved. Sampling
    // stops there, so a source costs a handful of 160 px bitmap copies and nothing after.
    LaunchedEffect(chosen?.url, Settings.fillScreen, fit, surface) {
        if (!Settings.fillScreen || fit != Fit.FIT) return@LaunchedEffect
        if (surface == null || barSamples.size >= BAR_MIN_SAMPLES) return@LaunchedEffect
        var tries = 0
        while (barSamples.size < BAR_MIN_SAMPLES && tries < 14) {
            delay(if (tries == 0) 1500 else 900)
            tries += 1
            // A stalled or paused picture tells us nothing new, and a fade to black would
            // be read as bars if it were trusted, so only live frames are sampled.
            if (!playing || buffering) continue
            val view = surface ?: break
            val r = sampleContentRect(view) ?: continue
            barSamples = barSamples + r
        }
    }
    LaunchedEffect(controls, playing, sheet) {
        if (controls && playing && sheet == Sheet.NONE) { delay(3600); controls = false }
    }
    LaunchedEffect(flashSeq) { if (flash != null) { delay(650); flash = null } }
    LaunchedEffect(fitNoteSeq) { if (fitNote != null) { delay(1400); fitNote = null } }
    LaunchedEffect(skipSeq) { if (skipSide != 0) { delay(750); skipSide = 0; skipTotal = 0 } }
    LaunchedEffect(gaugeSeq) { if (gauge != null) { delay(750); gauge = null } }

    BackHandler {
        when {
            // The caption search sits behind the subtitle list, so back goes there first.
            sheet == Sheet.SUBTITLE_GET -> sheet = Sheet.SUBTITLES
            sheet != Sheet.NONE -> sheet = Sheet.NONE
            locked -> locked = false
            else -> { handOver(); onBack() }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The picture is shaped to the film, and Fit never crops: whichever way round the
        // film is, it is fitted inside the screen with black at the edges rather than
        // having its sides or its top and bottom cut off.
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val screenAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 16f / 9f
            val wide = fitByWidth(videoAspect, screenAspect, fit)
            val base =
                if (fit == Fit.CROP) Modifier.fillMaxSize()
                else if (wide) Modifier.fillMaxWidth().aspectRatio(videoAspect)
                else Modifier.fillMaxHeight().aspectRatio(videoAspect)

            // Black bars baked into the file are removed by growing the picture just enough
            // for them to leave the screen. Everything is in pixels here, so the pan the
            // maths returns drops straight into graphicsLayer.
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val picW = if (wide) boxW else boxH * videoAspect
            val picH = if (wide) boxW / videoAspect else boxH
            val autoFit =
                if (Settings.fillScreen && barSamples.size >= BAR_MIN_SAMPLES)
                    autoFill(mergeContentRects(barSamples), fit, picW, picH, boxW, boxH)
                else PictureTransform.NONE

            LaunchedEffect(barsRemoved(autoFit), chosen?.url) {
                if (barsRemoved(autoFit)) {
                    flash = "Black bars removed"; flashSide = 0; flashSeq += 1
                }
            }

            Box(
                base.graphicsLayer {
                    scaleX = zoom * autoFit.scale
                    scaleY = zoom * autoFit.scale
                    translationX = autoFit.panX * zoom
                    translationY = autoFit.panY * zoom
                }
            ) {
                AndroidView(
                    factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it); surface = it } },
                    update = {
                        // CROP is "Stretch" now: the picture's box fills the screen and the
                        // decoder scales the frame to it. It used to crop here as well, which
                        // made it the same picture as Zoom ("Fill") under another name.
                        player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    },
                    // Home pressed on the full screen must shrink the PICTURE into the
                    // floating window, not the screen with its bar and its sheets — see
                    // [Pip.sourceRect]. The full screen's picture reports its own bounds
                    // for the same reason the page's picture does.
                    modifier = Modifier.fillMaxSize().onGloballyPositioned { c ->
                        val o = c.boundsInWindow()
                        if (o.width > 1f && o.height > 1f) {
                            Pip.sourceRect = android.graphics.Rect(
                                o.left.toInt(), o.top.toInt(), o.right.toInt(), o.bottom.toInt(),
                            )
                        }
                    },
                )
            }
        }

        if (!locked) {
            val volumeSteps = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val volume = remember {
                FineVolume(
                    volumeSteps,
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / volumeSteps,
                )
            }
            Box(
                Modifier.fillMaxSize().playerGestures(
                    enabled = Settings.gesturesEnabled,
                    onVerticalDrag = { side, upPx, heightPx ->
                        if (side == DragSide.RIGHT) {
                            // The level is continuous; the device gets the nearest step and
                            // the player makes up the difference, so a slow drag is heard as
                            // a slow change instead of five notches at once.
                            val level = volume.drag(upPx, heightPx)
                            val (systemStep, gain) = volume.split()
                            runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, systemStep, 0) }
                            volumeGain = gain
                            player.volume = gain
                            muted = level <= 0f
                            gauge = "Volume" to level
                            gaugeSeq += 1
                        } else {
                            val w = activity?.window
                            if (w != null) {
                                val a = w.attributes
                                val cur = if (a.screenBrightness < 0f) systemBrightness(context) else a.screenBrightness
                                val v = brightnessAfter(cur, upPx, heightPx)
                                a.screenBrightness = v
                                w.attributes = a
                                gauge = "Brightness" to v
                                gaugeSeq += 1
                            }
                        }
                    },
                    onZoom = { factor ->
                        zoom = zoomAfter(zoom, factor)
                        gauge = "Zoom" to (zoom - 1f) / 2f
                        gaugeSeq += 1
                    },
                    onDoubleTap = { forward ->
                        val secs = Settings.doubleTapSeconds
                        val side = if (forward) 1 else -1
                        val now = System.currentTimeMillis()
                        // Keep tapping and the numbers add up, as they do on every big
                        // platform; tap the other side and the count starts again.
                        skipTotal = if (skipSide == side && now - skipAt < 900) skipTotal + secs else secs
                        skipSide = side
                        skipAt = now
                        skipSeq += 1
                        if (forward) player.seekTo(player.currentPosition + secs * 1000L)
                        else player.seekTo((player.currentPosition - secs * 1000L).coerceAtLeast(0))
                    },
                    onSingleTap = { if (coachStep < 0) controls = !controls },
                    onHold = { on ->
                        speedHeld = on
                        player.setPlaybackSpeed(
                            if (on) Settings.holdSpeed.removeSuffix("x").toFloatOrNull() ?: 2f else speed
                        )
                    },
                    onGestureEnd = {
                        scrubTo?.let { target ->
                            player.seekTo(target)
                            flash = fmt(target); flashSide = 0; flashSeq += 1
                        }
                        scrubTo = null
                        scrubFrom = -1L
                        if (gauge != null) gaugeSeq += 1
                    },
                    onHorizontalDrag = { dx, widthPx ->
                        val duration = player.duration.takeIf { it > 0 } ?: 0L
                        if (duration > 0L) {
                            if (scrubFrom < 0L) scrubFrom = player.currentPosition
                            scrubTo = seekTargetMs(scrubFrom, dx, widthPx, duration)
                        }
                    },
                )
            )
        }

        if (cueText.isNotEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = if (controls) 96.dp else 34.dp), Alignment.BottomCenter) {
                Text(
                    cueText,
                    color = Color.White,
                    fontSize = if (Settings.subtitleSize == "Large") 20.sp else if (Settings.subtitleSize == "Small") 14.sp else 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        if (!speedHeld && speed != 1f && controls) {
            Box(Modifier.fillMaxSize().padding(top = 28.dp), Alignment.TopCenter) {
                Text(
                    speedRowLabel(speed),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        if (speedHeld) {
            Box(Modifier.fillMaxSize().padding(top = 28.dp), Alignment.TopCenter) {
                HoldSpeedPill(Settings.holdSpeed)
            }
        }

        if (skipSide != 0) {
            SkipBurst(skipSide, skipTotal, skipSeq)
        }

        scrubTo?.let { target ->
            ScrubPreview(target, target - scrubFrom.coerceAtLeast(0L), player.duration)
        }

        flash?.let { f ->
            Box(
                Modifier.fillMaxSize(),
                contentAlignment = if (flashSide < 0) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Text(
                    f,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 52.dp)
                        .clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                )
            }
        }

        gauge?.let { (label, v) ->
            Box(Modifier.fillMaxSize(), Alignment.Center) { GaugeReadout(label, v) }
        }
        fitNote?.let { (name, what) ->
            Box(Modifier.fillMaxSize().padding(top = 22.dp), Alignment.TopCenter) {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("  ·  $what", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                }
            }
        }

        // Up next, bottom-right, see-through like the settings panels (see UpNext).
        run {
            val nx = upNextSpot
            val k = UpNext.key(type, id, season, episode)
            if (nx != null && upNextTick >= 0 && UpNext.dismissed != k && Settings.autoplayNext &&
                UpNext.due(position, duration) && sheet == Sheet.NONE && coachStep < 0 &&
                !Pip.activeFor(activity)
            ) {
                val (heading, title) = UpNext.label(season, nx.first, nx.second)
                Box(Modifier.fillMaxSize(), Alignment.BottomEnd) {
                    UpNextCard(
                        heading, title, UpNext.secondsLeft(position, duration), compact = false,
                        onPlay = { UpNext.dismissed = k; upNextTick += 1; handOver(); onEpisode(nx.first, nx.second) },
                        onDismiss = { UpNext.dismissed = k; upNextTick += 1 },
                        modifier = Modifier.navigationBarsPadding()
                            .padding(end = 24.dp, bottom = if (controls && !locked) 96.dp else 24.dp),
                    )
                }
            }
        }

        if ((buffering && !failed) || status.isNotEmpty() || failed) {
            Column(
                Modifier.align(Alignment.Center).padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!failed) CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                if (status.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(status, color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 19.sp)
                }
                if (failed) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "Try again",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                            .clickable {
                                failed = false; pass = 0; attempt = 0; mirrorIndex = -1; containerAttempt = 0
                                chosen = bestOfEdition(sources, titleEdition)
                                status = "Finding the best server"
                            }
                            .padding(horizontal = 22.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (locked) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 18.dp)) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                        .clickable { locked = false },
                    contentAlignment = Alignment.Center
                ) { IconLock(20.dp, Color.White) }
            }
        }

        AnimatedVisibility(
            // In the floating window the platform draws no chrome and there is no room for
            // ours either: PiP shows the picture and nothing else.
            // A settings panel open is the panel over the picture and nothing else, like theirs
            // (owner's screenshot, 2026-09-29): the bars and chips stood under the panel and its
            // footnote was drawn across Speed / Audio / Quality (lab, 1.2.36).
            visible = controls && !locked && coachStep < 0 && !Pip.activeFor(activity) && sheet == Sheet.NONE,
            enter = fadeIn(), exit = fadeOut(),
        ) {
            /*
             * Their chrome does not dim the whole picture: it lays a gradient at the top
             * and another at the foot, and the middle of the frame is left alone. Ours used
             * to drop a flat 42% black over everything, which is a large part of why the
             * owner said the full screen looked nothing like theirs.
             */
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.58f),
                        0.22f to Color.Transparent,
                        0.70f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.72f),
                    )
                )
            ) {
                Row(
                    Modifier.align(Alignment.TopStart).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.clickable { handOver(); onBack() }.padding(6.dp)) { IconBack(24.dp) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(titleHint, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (type == "tv" && episode != null) {
                            val name = episodeList.firstOrNull { it.number == episode }?.name.orEmpty()
                            Text(
                                "S${seasonNow ?: season} E$episode" + if (name.isNotBlank()) " · $name" else "",
                                color = MhTextSecondary, fontSize = 11.sp, maxLines = 1
                            )
                        }
                    }
                    IconButtonBox({ muted = !muted; player.volume = if (muted) 0f else volumeGain }) {
                        IconMute(19.dp, Color.White, muted)
                    }
                    IconButtonBox({
                        fit = when (fit) { Fit.FIT -> Fit.ZOOM; Fit.ZOOM -> Fit.CROP; Fit.CROP -> Fit.FIT }
                        zoom = 1f
                        gauge = null
                        fitNote = fitLabel(fit)
                        fitNoteSeq += 1
                    }) { IconFit(19.dp) }
                    // The floating window, which the Settings switch has promised since
                    // 1.1.x and nothing implemented until now — see Pip.
                    if (Settings.pip && Pip.supported(context)) {
                        IconButtonBox({
                            controls = false
                            Pip.enter(context, videoAspect)
                        }) { IconPipOut(18.dp) }
                    }
                    IconButtonBox({ locked = true; controls = false }) { IconLock(18.dp, Color.White) }
                }

                // Centre row: play and pause between the previous and next episode, since
                // skipping ten seconds already lives on a double tap either side.
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(42.dp)
                ) {
                    if (hasPrev) {
                        Box(
                            Modifier.clickable { handOver(); onEpisode(seasonNow ?: 1, episodeList[episodeIndex - 1].number) }
                                .padding(8.dp)
                        ) { IconStep(30.dp, Color.White, forward = false) }
                    }
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                            .clickable { if (playing) player.pause() else player.play() },
                        contentAlignment = Alignment.Center
                    ) { if (playing) IconPause(28.dp) else IconPlay(28.dp, Color.White) }
                    if (hasNext) {
                        Box(
                            Modifier.clickable { handOver(); onEpisode(seasonNow ?: 1, episodeList[episodeIndex + 1].number) }
                                .padding(8.dp)
                        ) { IconStep(30.dp, Color.White, forward = true) }
                    } else if (hasNextUp) {
                        Box(
                            Modifier.clickable { nextUp?.let { onOpenTitle(it) } }.padding(8.dp)
                        ) { IconStep(30.dp, Color.White, forward = true) }
                    }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    // Their bar, the same one the small picture has: a hairline, the played
                    // part in our red, one dot, and the clock reading `09:08/49:54` beside it.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ScrubBar(
                            position = position,
                            duration = duration,
                            onSeek = { player.seekTo(it) },
                            modifier = Modifier.weight(1f),
                            thickness = 3.dp,
                            dot = 11.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            fmt(position) + "/" + fmt(duration.coerceAtLeast(0)),
                            color = Color.White, fontSize = 11.5.sp, maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.weight(1f))
                        // Named in words, like the server, so nobody has to guess an icon.
                        // Always the same word for the same thing. The seasons live inside
                        // this sheet, so the button is “Episodes” on every series, on every
                        // route into the player.
                        if (type == "tv" && (episodeList.isNotEmpty() || seasonRefs.isNotEmpty())) {
                            Pill("Episodes") { sheet = Sheet.EPISODES }
                        }
                        if (subs.isNotEmpty()) {
                            Pill(if (subIndex >= 0) "Subtitles · " + subs[subIndex].language.uppercase() else "Subtitles") {
                                sheet = Sheet.SUBTITLES
                            }
                        }
                        Pill(speedPillLabel(speed)) { sheet = Sheet.SPEED }
                        if (audioMenuWorthShowing(audioRows)) {
                            Pill(
                                audioMenuPill(
                                    audioRows, audios,
                                    editionLanguage(chosen?.label) ?: titleEdition,
                                )
                            ) { sheet = Sheet.AUDIO }
                        }
                        Pill(
                            qualityPillLabel(qualityRows, qualityCap, playingRung)
                        ) { sheet = Sheet.QUALITY }
                        Pill(
                            chosen?.let { c ->
                                val n = c.provider.ifBlank { "Servers" }
                                c.vipLabel?.let { "$n · $it" } ?: n
                            } ?: "Servers"
                        ) { sheet = Sheet.SERVERS }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        if (sheet != Sheet.NONE) {
            SheetPanel(onClose = { sheet = Sheet.NONE }) {
                when (sheet) {
                    Sheet.SERVERS -> {
                        SheetTitle("Servers, best first")
                        LazyColumn(Modifier.heightIn(max = 300.dp)) {
                            items(sources) { s ->
                                /*
                                 * The word must be true at the moment it is read. An
                                 * origin copy is `edgeBlind` — the gateway is refused by
                                 * that library from every colo, so nothing is checking it
                                 * and nothing ever will — and the sheet said “checking”
                                 * for ever (seen on the lab handset, 2026-09-27). The
                                 * copy that is playing needs no adjective at all.
                                 */
                                val mark = when {
                                    s.url == chosen?.url -> "playing now"
                                    s.depth == "segment" || s.depth == "media" -> "video verified"
                                    s.ok == true -> "answered"
                                    s.ok == null && s.edgeBlind -> "not checked"
                                    s.ok == null -> "checking"
                                    else -> "unreachable"
                                }
                                SheetRow(
                                    // The origin badge, and the only place it is ever
                                    // shown. Plain text, no symbol: this app draws no
                                    // emoji anywhere — even the skip and speed arrows are
                                    // drawn shapes — and the library's own name must not
                                    // appear on screen at all, which is why the badge says
                                    // VIP and not where the server came from.
                                    "${s.provider}" + (s.vipLabel?.let { " · $it" } ?: "") +
                                        " · ${s.quality} · ${s.type.uppercase()}" +
                                        (s.ttfbMs?.let { " · ${it}ms" } ?: "") + " · $mark",
                                    s.url == chosen?.url
                                ) {
                                    chosen = s; mirrorIndex = -1; attempt = 0; containerAttempt = 0
                                    pass = 1; failed = false; sheet = Sheet.NONE
                                }
                            }
                        }
                    }
                    Sheet.QUALITY -> {
                        SheetTitle("Quality")
                        if (qualityRows.isEmpty()) {
                            Text(
                                "This copy is published at one picture size, so there is nothing to switch between.",
                                color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            /*
                             * No Auto row, and one mark. Their sheet is three rungs and
                             * nothing else — see buildQualityMenu for the measurement and
                             * for the owner's report of two rows lit at once.
                             */
                            qualityRows.forEach { q ->
                                SheetRow(q.label, q.selected) {
                                    /*
                                     * NOTHING BUT THE PICTURE CHANGES (owner, 2026-09-25)
                                     * -----------------------------------------------------
                                     * A rung inside the running stream is a track-selection
                                     * ceiling: the audio track, the position, the subtitles and
                                     * the speed are not touched at all, which is why theirs
                                     * switches with no reload and no silence.
                                     *
                                     * A rung that is its own file is moved to at the very second
                                     * the viewer is on ([seekTarget]); the language they chose,
                                     * their subtitles and their speed are re-applied to the new
                                     * file by this screen's own effects, so only the picture
                                     * changes there too.
                                     */
                                    if (q.inStream || q.candidates.isEmpty()) {
                                        qualityCap = q.height
                                    } else {
                                        /*
                                         * WHICH COPY OF THIS RUNG (owner, 2026-09-27)
                                         * -------------------------------------------
                                         * Not the one that was first in the list when the
                                         * sheet was drawn — the best one there is NOW, out
                                         * of every copy that carries this rung, in whatever
                                         * container. See BestCopy.copyFromCandidates.
                                         */
                                        val target = copyFromCandidates(
                                            q.candidates, sources, q.height, chosen?.url,
                                        )
                                        if (target != null) {
                                            seekTarget = player.currentPosition
                                            // The rung asked for is the rung played, even
                                            // when the file that has it carries others too.
                                            qualityCap = q.height
                                            chosen = target
                                            mirrorIndex = -1
                                            attempt = 0
                                            containerAttempt = 0
                                            pass = 0
                                            failed = false
                                        }
                                    }
                                    flash = q.label
                                    flashSide = 0
                                    flashSeq += 1
                                    sheet = Sheet.NONE
                                }
                            }
                            Text(
                                "Read from the stream itself and from the library's own copies of this " +
                                    "title, so every choice here is one that really exists.",
                                color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                    Sheet.AUDIO -> {
                        SheetTitle("Audio")
                        if (audioRows.isEmpty()) {
                            Text(
                                "This file carries one audio track, so there is nothing to switch between.",
                                color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                                items(audioRows.size) { i ->
                                    val row = audioRows[i]
                                    /*
                                     * A LANGUAGE, AND NOTHING ELSE (owner, 2026-09-27)
                                     * ---------------------------------------------------
                                     * *“Moviebox অডিওতেও কোনো সার্ভার নাম না দেখিয়ে … কিভাবে
                                     * কাজ করে”* — because in their catalogue one language is
                                     * one copy (290 manifests measured, every one with a
                                     * single audio set). Ours has several copies per
                                     * language; which one is used is the app's business,
                                     * not the viewer's, so the row says the language and
                                     * the app picks the copy when it is tapped.
                                     */
                                    SheetRow(row.label, row.selected) {
                                        if (row.selected && !row.inStream && row.sourceUrl.isBlank()) {
                                            // Already playing this language: nothing moves.
                                            sheet = Sheet.NONE
                                            return@SheetRow
                                        }
                                        if (row.inStream) {
                                            // Inside this file: a track change, instant, nothing reloads.
                                            audioForce = row.group to row.track
                                            audioPick = row.langCode
                                            Settings.updateAudioLanguage(row.langCode ?: "")
                                            flash = row.label.substringBefore(" · ")
                                            flashSide = 0
                                            flashSeq += 1
                                        } else if (row.candidates.isNotEmpty()) {
                                            /*
                                             * The language lives in other copies, so the film moves
                                             * to the BEST of them at the very same second — and is
                                             * then checked. Which one that is depends on what the
                                             * probes know by now and on the rung the viewer is
                                             * watching, so it is decided here, not when the sheet
                                             * was drawn (owner, 2026-09-27: *“ধরাবাঁধা একটা সার্ভারে
                                             * গিয়ে পরতেছে … এতে Better টাকেও হাড়াতে পারে”*).
                                             */
                                            val target = copyFromCandidates(
                                                row.candidates, sources, playingRung, chosen?.url,
                                            )
                                            if (target != null) {
                                                seekTarget = player.currentPosition
                                                audioForce = null
                                                audioPick = row.langCode
                                                audioAsked = row.langCode
                                                Settings.updateAudioLanguage(row.langCode ?: "")
                                                chosen = target
                                                mirrorIndex = -1
                                                attempt = 0
                                                containerAttempt = 0
                                                pass = 0
                                                failed = false
                                                flash = row.label
                                                flashSide = 0
                                                flashSeq += 1
                                            }
                                        } else if (row.editionSubjectId.isNotBlank()) {
                                            // A language edition the catalogue lists but no server here
                                            // carried yet: resolve that subject's same episode and move
                                            // the film there — the same switch the small screen makes.
                                            seekTarget = player.currentPosition
                                            audioForce = null
                                            audioPick = row.langCode
                                            audioAsked = row.langCode
                                            Settings.updateAudioLanguage(row.langCode ?: "")
                                            flash = row.label
                                            flashSide = 0
                                            flashSeq += 1
                                            val sid = row.editionSubjectId
                                            scope.launch {
                                                val found = runCatching {
                                                    MovieBoxClient.resolve(
                                                        type, titleHint,
                                                        TitleFacts.get(type, id)?.year,
                                                        season, episode,
                                                        startIndex = 1, knownSubjectId = sid,
                                                    )
                                                }.getOrNull().orEmpty()
                                                val best = bestOf(found)
                                                if (best != null) {
                                                    sources = (found + sources).distinctBy { it.copyKey }
                                                    mirrorIndex = -1
                                                    attempt = 0
                                                    containerAttempt = 0
                                                    pass = 0
                                                    failed = false
                                                    chosen = best
                                                }
                                            }
                                        }
                                        sheet = Sheet.NONE
                                    }
                                }
                            }
                            val checking = sources.count { StreamProbe.readable(it) && it.url != chosen?.url } >
                                shapes.size
                            if (checking) {
                                Text(
                                    "Still checking the other servers for more languages.",
                                    color = MhTextSecondary, fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            Text(
                                "Read from the files themselves. Switching language keeps the second you " +
                                    "are on, and the app takes the best copy of it.",
                                color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                    Sheet.SPEED -> {
                        SheetTitle("Playback speed")
                        SPEED_STEPS.forEach { v ->
                            SheetRow(speedRowLabel(v), speed == v) {
                                speed = v
                                Settings.updatePlaybackSpeed(v)
                                flash = speedRowLabel(v)
                                flashSide = 0
                                flashSeq += 1
                                sheet = Sheet.NONE
                            }
                        }
                        Text(
                            "Kept for the next film. Hold the picture for " + Settings.holdSpeed + ".",
                            color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    Sheet.SUBTITLES -> {
                        SheetTitle("Subtitles")
                        SheetRow("Off", subIndex < 0) { subIndex = -1; sheet = Sheet.NONE }
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(subs.size) { i ->
                                SheetRow("${subtitleLanguageName(subs[i].language)} · ${subs[i].label.take(34)}", i == subIndex) {
                                    subIndex = i; sheet = Sheet.NONE
                                }
                            }
                        }
                        if (subs.isEmpty()) {
                            Text("No subtitles found for this title", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                        }
                        // Their app keeps a whole caption search behind this list and saves the
                        // file onto the phone; the owner asked for the same on 2026-09-18.
                        SheetRow("Download subtitle", false) { sheet = Sheet.SUBTITLE_GET }
                    }
                    Sheet.SUBTITLE_GET -> {
                        val finderBase = if (subFound.isEmpty()) subs else subFound
                        val finderRows = finderBase
                            .filter { subtitleMatchesLanguage(it, subFilterLang) }
                            .map { t ->
                                SubtitleRow(
                                    track = t,
                                    index = subs.indexOfFirst { it.url == t.url },
                                    playing = subIndex >= 0 && subs.getOrNull(subIndex)?.url == t.url,
                                    saved = subSaved.contains(t.url),
                                    saving = subSaving == t.url,
                                )
                            }
                        SubtitleFinderPanel(
                            query = subQuery,
                            onQuery = { subQuery = it },
                            onSearch = {
                                val q = subQuery.trim()
                                if (q.isNotBlank() && !subSearching) scope.launch {
                                    subSearching = true
                                    subFindNote = null
                                    val found = findSubtitlesByName(q, season, episode)
                                    subSearching = false
                                    subFound = found
                                    subFilterLang = ""
                                    if (found.isEmpty()) subFindNote = "Nothing found for “" + q + "”"
                                }
                            },
                            searching = subSearching,
                            language = subFilterLang,
                            languages = subtitleLanguages(finderBase),
                            onLanguage = { subFilterLang = it },
                            rows = finderRows,
                            note = subFindNote,
                            onPlay = { row ->
                                // A row from a search is not in the playing title's list yet.
                                // It is added there first, so the one mechanism that fetches a
                                // caption and attaches it as a local file is the one used here.
                                val merged = if (subs.any { it.url == row.track.url }) subs else subs + row.track
                                subs = merged
                                subIndex = merged.indexOfFirst { it.url == row.track.url }
                                sheet = Sheet.NONE
                            },
                            onSave = { row ->
                                if (subSaving == null) scope.launch {
                                    subSaving = row.track.url
                                    val name = runCatching {
                                        SubtitleSaver.saveToDownloads(context, row.track, titleHint, season, episode)
                                    }.getOrNull()
                                    subSaving = null
                                    if (name != null) {
                                        subSaved = subSaved + row.track.url
                                        subFindNote = "Saved to " + SubtitleSaver.FOLDER + " as " + name
                                    } else {
                                        subFindNote = "That caption file could not be saved"
                                    }
                                }
                            },
                            onBack = { sheet = Sheet.SUBTITLES },
                        )
                    }
                    Sheet.EPISODES -> {
                        SheetTitle("Episodes")
                        // The seasons were a two-and-a-half row window: heightIn(max = 92.dp)
                        // over rows about 37 dp tall. It scrolled, but a series with eight or
                        // thirty-eight seasons looked like a series with two, which is exactly
                        // how it was reported. They are a row of chips now, the way Netflix
                        // does it, so the whole run is visible at a glance and a sideways swipe
                        // reaches the rest.
                        if (seasonRefs.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            ) {
                                items(seasonRefs) { sn ->
                                    val on = sn.number == (seasonNow ?: season)
                                    Text(
                                        sn.name.ifBlank { "Season ${sn.number}" },
                                        color = if (on) Color.White else MhTextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (on) MbAccent else Color.White.copy(alpha = 0.10f))
                                            .clickable { seasonNow = sn.number }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        if (episodeList.isEmpty()) {
                            Text(
                                "Loading episodes",
                                color = MhTextSecondary, fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        LazyColumn(Modifier.heightIn(max = 300.dp)) {
                            items(episodeList) { e ->
                                val here = e.number == episode && (seasonNow ?: season) == season
                                SheetRow(
                                    "${e.number}. ${e.name}" + (if (here) "  ·  now playing" else ""),
                                    here
                                ) {
                                    sheet = Sheet.NONE
                                    handOver()
                                    onEpisode(seasonNow ?: 1, e.number)
                                }
                            }
                        }
                    }
                    Sheet.NONE -> Unit
                }
            }
        }

        if (coachStep >= 0) {
            CoachOverlay(step = coachStep, first = coachFirst) {
                if (coachStep >= 4) { Settings.markCoachDone(); coachStep = -1 } else coachStep += 1
            }
        }
    }
}

/**
 * The best server is the top of the order the gateway measured: proven down to real media
 * bytes first, then a codec every device decodes, then resolution, then first byte time.
 * Anything genuinely proven always beats anything merely plausible.
 */
/**
 * Which server to start on.
 *
 * The list arrives already ranked by evidence, so this is only the final filter: proven
 * down to real video bytes first, then anything that merely answered, then anything not
 * measured yet. A link upstream handed us broken is never offered, because there is
 * nothing there to fail over to and trying it only costs the viewer a wait.
 */
/**
 * A language tag unique to one entry in the sheet.
 *
 * A title routinely lists fifteen English captions. Tagging them all “en” makes them one
 * track as far as track selection is concerned, so picking the third would silently show
 * the first. The index rides along in the tag's subtag so each one is its own track.
 */
fun subtitleTag(index: Int, language: String): String = langBase(language) + "-x-" + index

/**
 * The ISO code for a caption's language.
 *
 * The resolvers give a display name, not a code, so the old `take(2)` turned “Bengali”
 * into “be”, which is Belarusian, and “Hindi” into “hi” only by luck. Track selection
 * still worked because both sides used the same wrong string, but the player was
 * announcing the wrong language to the system and to anyone reading the track list.
 */
fun langBase(language: String): String {
    val n = language.trim().lowercase()
    if (n.isEmpty()) return "un"
    LANG_CODES[n]?.let { return it }
    // Already a code, e.g. “en” or “pt-BR”.
    if (n.length <= 3 || n[2] == '-' || n[2] == '_') return n.take(2)
    return n.take(2)
}

private val LANG_CODES = mapOf(
    "english" to "en", "bengali" to "bn", "bangla" to "bn", "hindi" to "hi",
    "tamil" to "ta", "telugu" to "te", "urdu" to "ur", "malayalam" to "ml",
    "kannada" to "kn", "marathi" to "mr", "gujarati" to "gu", "punjabi" to "pa",
    "arabic" to "ar", "persian" to "fa", "farsi" to "fa", "turkish" to "tr",
    "spanish" to "es", "portuguese" to "pt", "brazillian portuguese" to "pt",
    "brazilian portuguese" to "pt", "french" to "fr", "german" to "de",
    "italian" to "it", "dutch" to "nl", "polish" to "pl", "romanian" to "ro",
    "russian" to "ru", "ukrainian" to "uk", "greek" to "el", "hebrew" to "he",
    "swedish" to "sv", "norwegian" to "no", "danish" to "da", "finnish" to "fi",
    "czech" to "cs", "slovak" to "sk", "hungarian" to "hu", "bulgarian" to "bg",
    "serbian" to "sr", "croatian" to "hr", "chinese" to "zh", "japanese" to "ja",
    "korean" to "ko", "thai" to "th", "vietnamese" to "vi", "indonesian" to "id",
    "malay" to "ms", "filipino" to "tl", "tagalog" to "tl", "nepali" to "ne",
    "sinhala" to "si", "burmese" to "my", "khmer" to "km", "swahili" to "sw",
)

/** True when what failed was a caption, not the video. */
fun isTextTrackProblem(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED) return false
    var c: Throwable? = error.cause
    var depth = 0
    while (c != null && depth < 6) {
        val n = c.javaClass.simpleName
        val m = c.message.orEmpty()
        if (n.contains("SubtitleDecoder", true) || n.contains("Subrip", true) ||
            m.contains("vtt", true) || m.contains("subtitle", true) || m.contains("/subs/", true)
        ) return true
        c = c.cause
        depth += 1
    }
    return false
}

fun bestOf(list: List<PlaySource>): PlaySource? {
    val usable = list.filterNot { it.brokenUpstream }
    return usable.firstOrNull { it.proven }
        ?: usable.firstOrNull { it.ok == true }
        ?: usable.firstOrNull { it.ok == null }
}

/**
 * The same choice, but a title that names its language gets that language's copy.
 *
 * THE OWNER'S REPORT, 2026-09-17: *“কিছু কিছু ভিডিওতে ভিডিওর টাইটেলে যে Audio এর কথা বলা
 * হচ্ছে, ভিডিও চালু করলে সেই audio দিয়ে চালু হচ্ছে না, অন্য Audio দিয়ে চালু হচ্ছে”*.
 *
 * A resolve collects every language edition of a title at once (that is what fills the
 * Audio menu), and all of them are the same film, so any of them “works” — which meant
 * the `[Hindi]` card could open on the Telugu edition's file simply because that one
 * answered first. When the row names an edition, that edition's copies are tried first
 * and the others only if nothing of it plays at all; the pill then says what is really
 * playing, so the viewer is never told something untrue either way.
 */
/**
 * The language a row's own title names, if it names one: `Lenin [Hindi]` → Hindi.
 *
 * A title can carry more than one bracket (`Alpha [Hindi] [HD]`), so every bracket is read
 * and the first one that is a language wins — a print marker like `[HD]` is not an edition.
 */
internal fun editionOfTitle(title: String?): String? =
    Regex("\\[([^\\]]+)\\]").findAll(title.orEmpty())
        .mapNotNull { editionLanguage(it.groupValues[1].trim()) }
        .firstOrNull()

/**
 * WHAT ELSE A LANGUAGE CHANGE IS ALLOWED TO CHANGE: NOTHING (owner, 2026-09-28)
 * -----------------------------------------------------------------------------
 * *“কখনো অটোমেটিক হোক বা ইউজার মেনুয়ালিই পরিবর্তন করুক যেকোনোকিছু(Quality,Audio ইত্যাদি) সেই
 * অনুযায়ীই চলবেতো বাকি সবকিছুই ঠিক রেখে নাকি আবার ওলট-পালট হবে আবার?”*
 *
 * A language edition is a different FILE, so a language change has to choose a copy — and
 * choosing it on playability alone is how a viewer watching 1080p asked for Hindi and was
 * given the 480p Hindi copy, with the picture quietly changed underneath the thing they
 * actually asked for. [wantRung] is the picture they are on: a copy that carries it is
 * taken first, and only when no copy of that language has it does the size move. The
 * position, the subtitles and the speed are re-applied by the screen's own effects, so the
 * language is the only thing that changes.
 */
fun bestOfEdition(list: List<PlaySource>, wantLanguage: String?, wantRung: Int = 0): PlaySource? {
    val want = editionLanguage(wantLanguage)
    val pool = if (want == null || want.equals("Original", true)) list
    else list.filter { editionLanguage(it.label)?.equals(want, true) == true }
        .ifEmpty { list }
    if (wantRung > 0) {
        val sameRung = pool.filterNot { it.brokenUpstream }.filter { carriesRung(it, wantRung) }
        bestCopy(sameRung, wantRung)?.let { return it }
    }
    return bestOf(pool) ?: bestOf(list)
}

/**
 * What the running stream really offers, read from its own tracks.
 *
 * THE OWNER, 2026-09-27: *“প্রথমে কোয়ালিটিতে ধরেন ছিলো না 816p … কিন্তু কয়েকবার কোয়ালিটি
 * পরিবর্তন করলে দেখি আবার এরকম 816p বা এরকম কিছু ভুলভাল কোয়ালিটিও দেখাচ্ছে কিন্তু Moviebox
 * এ তো এমন কোনোকিছু নেই”*.
 *
 * He is right, and the number was ours, not the library's. Measured on MovieBox's own
 * answer, 2026-09-27 (`play-info/v2` with a fresh device, then the signed DASH folder):
 *
 *   Fight Club   displayResolutions "480,720"        manifest heights 480
 *   Avatar TWOW  displayResolutions "480,720,1080"   manifest heights 1080, 720, 480
 *   Iron Man     displayResolutions "480,720,1080"   manifest heights 1080, 720, 480
 *   Goodfellas   displayResolutions "480,720"        manifest heights 720, 480
 *
 * Every rung they publish is a rung on the ladder. An 816 never appears anywhere in their
 * answer, because 816 is not a quality — it is the height of a 2.35:1 frame at the 1080
 * rung, where the black bars are not stored in the file. This read the decoded height
 * straight out of the Format, so a 1920×816 Representation became a row called “816P” and,
 * next to a true 1080 row, a second row for the same rung.
 *
 * The rung is now taken with [snapToRung] — the same function the pill has used since
 * 1.2.26 — so the sheet can only ever contain rungs the library really publishes, and one
 * row per rung. Bitrate is kept from the largest track of the rung, which is the one the
 * selector will choose for it.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun readQualities(tracks: Tracks): List<QualityOption> {
    val out = ArrayList<QualityOption>()
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val f = group.getTrackFormat(i)
            if (f.height <= 0) continue
            val rung = snapToRung(f.width, f.height)
            if (rung <= 0) continue
            out.add(QualityOption(rung, rungLabel(rung), if (f.bitrate > 0) f.bitrate else 0))
        }
    }
    return out.groupBy { it.height }
        .map { (h, l) -> QualityOption(h, rungLabel(h), l.maxOf { it.bitrate }) }
        .sortedByDescending { it.height }
}

/**
 * What the button says, and it now says what is actually on the screen.
 *
 * THE OWNER'S REPORT, 2026-09-17: *“Quality System টা মনে হয় কাজই করে না আর যদি Video
 * Quality আলাদা হয় তারপরেও সবসময় শুধু 720p এই দেখায়”*. Both halves had the same cause.
 * The label used to be the CAP, and on Auto the cap was this phone's screen height — 720
 * on his CPH1937 — so every title, whatever it carried, was labelled “720p”, and it was
 * also really being limited to 720. The cap no longer comes from the screen (see
 * [settingsHeightCap]) and the label no longer comes from the cap: with no explicit
 * choice it reports [playingHeight], the height Media3 says it is decoding right now.
 */
fun qualityLabel(list: List<QualityOption>, cap: Int, playingHeight: Int = 0): String = when {
    cap > 0 -> cap.toString() + "p"
    // The number is the picture that is really on the screen this second, which is also how
    // the reference player words it (his screenshot of theirs: a plain 720P). What was wrong
    // was never the wording but the number: see the lifted viewport limit above.
    playingHeight > 0 -> playingHeight.toString() + "p"
    list.isEmpty() -> "Quality"
    else -> "Auto"
}

/** The ceiling the viewer set in Settings, honoured until they choose otherwise. */
/**
 * The picture cap in pixels of height, 0 meaning “no cap at all”.
 *
 * AUTO IS NOW THE PHONE'S OWN SCREEN (owner asked about battery, 2026-09-16)
 * -----------------------------------------------------------------------------
 * *“অ্যাপটা ব্যাবহার করলে খুব দ্রুতই ফোনের চার্জ খেয়ে ফেলতেছে নাকি এটা আমার ভুল ধারণা?”*
 *
 * It was not a wrong impression, and this was one honest cause: on “Auto” this returned 0,
 * which asked the track selector for the largest picture the file has. A 1080p handset was
 * being handed 4K where a title had it — four times the bytes over the radio, four times
 * the decode, and not one extra pixel a viewer can see, because the panel cannot draw them.
 *
 * So Auto now means “as good as this screen can actually show”: the smaller side of the
 * display in pixels (a 1080×2400 phone shows a landscape film 1080 tall), with a 720 floor
 * so a small or oddly-reported screen never drops a film below what it could play before.
 * Low/Medium/High stay exactly as they were — a viewer's explicit choice is never widened.
 */
fun settingsHeightCap(screenHeightPx: Int = 0): Int {
    val base = chosenHeightCap(screenHeightPx)
    // "Data saver" (Settings → Data): 480p at most while on mobile data (owner, 2026-09-29 —
    // the switch was there and did nothing). On Wi-Fi the viewer's own choice stands.
    return if (Settings.dataSaver && dev.sourovstore.moviehouse.data.Connectivity.metered && (base == 0 || base > 480)) 480 else base
}

private fun chosenHeightCap(screenHeightPx: Int): Int = when (Settings.streamQuality) {
    "Data saver", "Low" -> 480
    "Medium" -> 720
    "High" -> 1080
    // The battery-saving cap the note above describes. It is now a choice the viewer
    // makes on purpose (“Match my screen”), never the default: the owner's instruction of
    // 2026-09-17 is that a film opens at the best quality it has until someone says
    // otherwise. The old behaviour capped everybody's Auto — and ALSO caught the two
    // settings that mean the opposite (“Data saver” and “Highest available” both fell into
    // this branch), which is why “Highest available” on a 720p panel still gave 720p.
    "Match my screen" -> if (screenHeightPx > 0) screenHeightPx.coerceAtLeast(720) else 0
    // “Auto” and “Highest available”: no ceiling. Auto still adapts to the line, it just
    // is no longer forbidden to reach the top rung.
    else -> 0
}

/** The smaller side of this phone's display in pixels: what a landscape film is drawn into. */
fun screenPictureHeight(context: Context): Int = runCatching {
    val m = context.resources.displayMetrics
    minOf(m.widthPixels, m.heightPixels)
}.getOrDefault(0)

private fun systemBrightness(context: Context): Float {
    return try {
        val v = android.provider.Settings.System.getInt(
            context.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS
        )
        (v / 255f).coerceIn(0.01f, 1f)
    } catch (_: Throwable) { 0.5f }
}

@Composable
private fun IconButtonBox(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.padding(start = 6.dp).size(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

/** Their pill: fully rounded, on the lifted grey their own Share / Download pills use. */
@Composable
internal fun Pill(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier.padding(start = 7.dp)
            .clip(RoundedCornerShape(50))
            .background(MbChipOff.copy(alpha = 0.92f))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 7.dp)
    )
}

/**
 * A sheet, drawn the way their “Select language” and “4 seasons” sheets are drawn (his
 * screenshots, 2026-09-18): a lifted surface, the name on the left, a close cross on the
 * right, a hairline under it, and full-width rows below. Sideways it rises from the right
 * instead of the bottom, because that is the edge a landscape hand reaches.
 */
@Composable
internal fun SheetPanel(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    /*
     * SEE-THROUGH, LIKE THEIRS (owner, 2026-09-29)
     * -------------------------------------------------------------------------------
     * *“এগুলো চালু করলে এর ব্যাকগ্রাউন্ডের কারনে ভিডিওর অর্ধেকটার মতো ব্লক করে রাখে … Moviebox এর
     * মতো Transparent সিস্টেমে দেখানো যায় না”* — with their screenshot. Measured on it: no
     * scrim over the picture at all, a panel on the right whose dark is about half-opaque
     * (the film reads clearly through it), plain white rows with no cards, and the one that
     * is on marked by colour and a tick. This used to lay a 55% black scrim over the WHOLE
     * film and an opaque grey slab on top of that. Tapping the picture still closes it.
     */
    Box(Modifier.fillMaxSize().clickable(
        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        indication = null,
    ) { onClose() }) {
        // A phone held sideways gives the panel about 360 dp of height, and a full speed or
        // audio list is taller than that. Without this the last row and the line explaining
        // the sheet were simply cut off with no way to reach them, so the panel scrolls.
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(340.dp)
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Black.copy(alpha = 0.30f),
                        0.12f to Color.Black.copy(alpha = 0.58f),
                        1f to Color.Black.copy(alpha = 0.66f),
                    )
                )
                // Taps inside the panel belong to the panel, not to the picture behind it.
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) { }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            content = content
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 16.dp).size(28.dp)
                .clip(CircleShape).clickable { onClose() },
            contentAlignment = Alignment.Center,
        ) { IconClose(17.dp) }
    }
}

@Composable
internal fun SheetTitle(t: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
    }
}

/** One row of a sheet: plain text on the see-through panel; the one that is on in our red, ticked. */
@Composable
internal fun SheetRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (on) MbAccent else Color.White.copy(alpha = 0.92f),
            fontSize = 15.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        if (on) {
            Spacer(Modifier.width(10.dp))
            IconCheck(18.dp, MbAccent)
        }
    }
}

/** Where pinch-to-zoom sits in [coachTips]: the one gesture the small picture does not have. */
internal const val PINCH_STEP = 4

/** One page of the coach: the gesture that is demonstrated, and what to call it. */
internal data class CoachTip(
    val gesture: CoachGesture,
    val title: String,
    val body: String,
    val badge: String,
)

/** The five tips, in the order they are shown. Badges read out of the live settings. */
internal fun coachTips(skipSeconds: Int, holdSpeed: String): List<CoachTip> = listOf(
    CoachTip(
        CoachGesture.DOUBLE_TAP, "Double tap to skip",
        "Tap twice on the right edge to jump forward, on the left edge to jump back. How far is up to you in Settings.",
        "+$skipSeconds s",
    ),
    CoachTip(
        CoachGesture.HOLD, "Hold for speed",
        "Press and hold anywhere on the picture to run faster. Let go and it goes back to normal.",
        holdSpeed,
    ),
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
    CoachTip(
        CoachGesture.PINCH, "Pinch to zoom",
        "Pinch to fill the screen, or use the Fit button in the corner.",
        "Zoom",
    ),
)

/**
 * Shown once per install, the first time anybody presses play. The film keeps running
 * underneath and a hand performs the gesture live on top of it, the way the big apps
 * teach theirs - it is not a description of the movement, it is the movement. A tap
 * anywhere moves to the next tip and the last one dismisses it for good.
 */
@Composable
private fun CoachOverlay(step: Int, first: Int = 0, onNext: () -> Unit) {
    val tips = coachTips(Settings.doubleTapSeconds, Settings.holdSpeed)
    val tip = tips[step.coerceIn(0, tips.lastIndex)]
    CoachOverlayContent(
        tip = tip,
        step = (step - first).coerceIn(0, tips.lastIndex),
        total = tips.size - first.coerceIn(0, tips.lastIndex),
        progress = rememberCoachProgress(tip.gesture),
        onNext = onNext,
    )
}

/**
 * The overlay at one moment of the loop. Split out from [CoachOverlay] only so a test can
 * hold the clock still and capture chosen moments of the hand.
 */
@Composable
internal fun CoachOverlayContent(
    tip: CoachTip,
    step: Int,
    total: Int,
    progress: Float,
    onNext: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).clickable { onNext() }
    ) {
        // The hand, drawn across the whole picture: each gesture puts itself where it
        // really happens - left half, right half or the middle.
        CoachGestureFrame(tip.gesture, progress, Modifier.fillMaxSize())
        val frame = coachFrame(tip.gesture, progress)
        if (frame.badgeAlpha > 0.01f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Text(
                    tip.badge,
                    color = Color.White.copy(alpha = frame.badgeAlpha * frame.fade),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 26.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MbAccent.copy(alpha = 0.85f * frame.badgeAlpha * frame.fade))
                        .padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).widthIn(max = 340.dp)
                .clip(RoundedCornerShape(12.dp)).background(Color(0xE8121212)).padding(16.dp)
        ) {
            Text(tip.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(tip.body, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                repeat(total) { i ->
                    Box(
                        Modifier.padding(end = 5.dp).size(if (i == step) 7.dp else 6.dp)
                            .clip(CircleShape).background(if (i == step) MbAccent else Color(0xFF4A4A4A))
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    if (step >= total - 1) "Got it" else "Next",
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * What the picture does when the viewer double taps.
 *
 * The complaint was fair: a “+10s” that simply appeared and disappeared looks unfinished
 * next to the arc of light every big platform draws. So this grows out of the side that
 * was tapped, counts up while the tapping continues, and fades — and because it is keyed
 * on the tap sequence, a second tap restarts the animation instead of freezing it.
 */
@Composable
fun SkipBurst(side: Int, seconds: Int, seq: Int) {
    val grow = remember(seq) { Animatable(0f) }
    LaunchedEffect(seq) { grow.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    val p = grow.value
    Box(
        Modifier.fillMaxSize(),
        contentAlignment = if (side < 0) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.42f)
                .fillMaxHeight()
                .graphicsLayer { alpha = (1f - p) * 0.85f }
                .background(Color.White.copy(alpha = 0.10f + 0.06f * (1f - p))),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    // Three chevrons, each one catching up a beat after the last, so the
                    // burst reads as movement in a direction rather than a static badge.
                    for (i in 0..2) {
                        val lag = (p * 3f - i).coerceIn(0f, 1f)
                        TriangleGlyph(
                            if (side < 0) TriangleDir.Left else TriangleDir.Right,
                            13.dp,
                            Color.White.copy(alpha = 0.35f + 0.65f * lag),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    (if (side < 0) "-" else "+") + seconds + "s",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The 2x pill, with the arrows actually moving while the finger is held down. */
@Composable
fun HoldSpeedPill(label: String) {
    val pulse = rememberInfiniteTransition(label = "hold")
    val t by pulse.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(760, easing = LinearEasing), RepeatMode.Restart),
        label = "holdPulse",
    )
    Row(
        Modifier.clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.68f))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(7.dp))
        for (i in 0..1) {
            val on = ((t * 2f).toInt() % 2) == i
            TriangleGlyph(
                TriangleDir.Right, 9.dp,
                Color.White.copy(alpha = if (on) 1f else 0.35f),
            )
        }
    }
}

/**
 * Where a sideways drag would land, shown before it lands there.
 *
 * A scrub that seeks as the finger moves is unusable on a long film — every step costs a
 * buffer — so the drag only draws this, and the seek happens once, when the finger lifts.
 */
@Composable
fun ScrubPreview(targetMs: Long, deltaMs: Long, durationMs: Long) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(fmt(targetMs), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (durationMs > 0L) {
                    Text(
                        "  /  " + fmt(durationMs),
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                (if (deltaMs >= 0) "+" else "-") + fmt(kotlin.math.abs(deltaMs)),
                color = if (deltaMs >= 0) MbAccent else Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            if (durationMs > 0L) {
                Spacer(Modifier.height(9.dp))
                Box(
                    Modifier.width(180.dp).height(3.dp).clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        Modifier.fillMaxWidth((targetMs.toFloat() / durationMs).coerceIn(0f, 1f))
                            .fillMaxHeight().background(MbBarFill)
                    )
                }
            }
        }
    }
}

/**
 * The read-out that appears while a volume, brightness or zoom gesture is running, and
 * disappears with it. Kept as its own composable so it can be rendered and captured in a
 * test rather than described.
 */
@Composable
fun GaugeReadout(label: String, value: Float) {
    Column(
        Modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.66f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (label) {
                "Volume" -> IconMute(15.dp, Color.White, value <= 0f)
                "Brightness" -> IconBrightness(15.dp, Color.White)
                else -> IconFit(15.dp)
            }
            Spacer(Modifier.width(7.dp))
            Text(label, color = Color.White, fontSize = 12.sp)
            Spacer(Modifier.width(10.dp))
            Text(
                if (label == "Zoom") String.format("%.1fx", 1f + value * 2f)
                else (value.coerceIn(0f, 1f) * 100).toInt().toString() + "%",
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(Modifier.width(140.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).fillMaxHeight().background(MbBarFill))
        }
    }
}

private fun fmt(ms: Long): String {
    if (ms <= 0) return "0:00"
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) String.format("%d:%02d:%02d", h, m, s) else String.format("%d:%02d", m, s)
}

/** What each picture-fit mode is called and does, in the words the big players use. */
internal fun fitLabel(fit: PictureFit): Pair<String, String> = when (fit) {
    PictureFit.FIT -> "Fit" to "Whole picture"
    PictureFit.ZOOM -> "Fill" to "Edges cropped"
    PictureFit.CROP -> "Stretch" to "Fills the screen"
}
