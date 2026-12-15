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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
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
private enum class Sheet { NONE, SERVERS, QUALITY, AUDIO, SPEED, SUBTITLES, SUBTITLE_GET, SUBTITLE_STYLE, EPISODES, MAIN, SLEEP, EQ }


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
    /** The title's BlurHash, when its card carried one — the ambient wash's local source. */
    blurHint: String? = null,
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
    var subs by remember(type, id, season, episode) {
        mutableStateOf<List<SubtitleTrack>>(
            (offlineSubs.map { it.first } +
                SubtitlePicks.get(context, SubtitlePicks.key(type, id, season, episode))).distinctBy { it.url }
        )
    }
    var subIndex by remember(type, id, season, episode) {
        mutableIntStateOf(
            // A download opens with the caption its viewer ticked for it, ahead of the
            // app-wide default; anything else (no download, no tick, an older build's
            // download) resolves exactly as it did before. See OfflineSubs.openingIndex.
            dev.sourovstore.moviehouse.download.OfflineSubs.openingIndex(
                chosenSubLangs = offlineMeta?.chosenSubLangs.orEmpty(),
                savedLanguages = offlineSubs.map { it.first.language },
                settingsLanguage = Settings.subtitlePick.ifBlank { Settings.subtitleLanguage },
            )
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
    // Their panel opens on the title exactly as their app names it, tag included
    // ("Awarapan 2 [Hindi]"), because that is the query their list is built from.
    var subQuery by remember(type, id) { mutableStateOf(titleHint.trim()) }
    var subFound by remember(type, id, season, episode) { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var subSearching by remember { mutableStateOf(false) }
    var subLang by remember { mutableStateOf(OpenSubs.defaultLang(Settings.subtitleLanguage)) }
    // Which (query, chip) the list on screen belongs to, so reopening does not search again.
    var subAsked by remember(type, id, season, episode) { mutableStateOf("") }
    var subSearchSeq by remember { mutableIntStateOf(0) }
    val picksKey = remember(type, id, season, episode) { SubtitlePicks.key(type, id, season, episode) }

    // The viewer's own file turns itself on for its title (fix round 5): it was
    // picked for THIS episode as an act, so on the next visit it outranks the
    // app-wide language default — once, at the first moment the track list
    // holds it, and only while nothing has been chosen yet. One-shot by design:
    // a later list change never re-applies it over a choice the viewer has
    // since made in this session.
    var ownPickApplied by remember(type, id, season, episode) { mutableStateOf(false) }
    LaunchedEffect(subs) {
        if (ownPickApplied || subIndex >= 0) return@LaunchedEffect
        val ownAt = subs.indexOfFirst { it.url.contains("/ownsubs/") }
        if (ownAt < 0) return@LaunchedEffect
        // A later choice for this title — another track, or Off — is the truth
        // now, not the file's mere presence on the shelf.
        val kept = SubtitleTitlePicks.get(context, picksKey)
        if (kept != null && kept != subs[ownAt].url) return@LaunchedEffect
        ownPickApplied = true
        val uri = runCatching { SubtitleCache.ensure(context, subs[ownAt]) }.getOrNull() ?: return@LaunchedEffect
        subFiles = (subFiles + (ownAt to uri)).distinctBy { it.first }
        subIndex = ownAt
    }
    var subDone by remember(type, id, season, episode) {
        mutableStateOf(SubtitlePicks.get(context, picksKey).map { it.url }.toSet())
    }
    var subLoading by remember { mutableStateOf<String?>(null) }
    var subFindNote by remember { mutableStateOf<String?>(null) }
    var cueText by remember { mutableStateOf("") }
    /*
     * SUBTITLE TIMING AND A FILE FROM THE PHONE (users via owner, 2026-10-31) — see LocalSubs.
     * subDelayMs > 0 shows captions later, < 0 earlier; kept for this film while it is open.
     * With a shift, captions are drawn from the file's own cues at (position − shift), so the
     * film never reloads for it.
     *
     * KEPT PER EPISODE (owner design round, 2026-12-02): the shift is read back from
     * [SubtitleDelays] when the episode opens and written the moment it changes, so
     * closing the film no longer throws the viewer's correction away. Picking a new
     * file from the phone still resets it below — a different file, a different timing.
     */
    var subDelayMs by remember(type, id, season, episode) {
        mutableLongStateOf(SubtitleDelays.get(context, picksKey))
    }
    LaunchedEffect(subDelayMs) { SubtitleDelays.put(context, picksKey, subDelayMs) }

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
    // Bumped by every gesture and seek (fix round 3): the auto-hide timer keys on
    // it, so touching the picture in any way while the controls are up starts
    // their 3.6 s again instead of letting them vanish mid-gesture.
    var interactSeq by remember { mutableStateOf(0) }
    // Skip Intro is REMOVED (owner, 2026-12-03): without marked intro data the
    // button could only guess, and a wrong guess is worse than no button. It
    // returns when the library lives on our own storage (R2), where an
    // ingest-time analysis can mark each episode's opening exactly, once,
    // centrally — the way the big platforms' catalogues carry it.
    // The end card's facts (see EndCard in UpNext.kt): whether this film or episode
    // has run out without anything moving on, and the More Like This list fetched
    // at that moment — never before, so a film that is still playing costs nothing.
    var ended by remember(type, id, season, episode) { mutableStateOf(false) }
    var endMore by remember(type, id, season, episode) { mutableStateOf<List<Card>>(emptyList()) }
    // The sleep timer (More page, 2026-12-02) keeps its state in PlaybackHost, not
    // here: the small picture's Settings sheet offers the same timer, and there
    // must be only one.
    var locked by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(Sheet.NONE) }
    // The page the sliding panel is showing. It follows [sheet] while the panel is
    // open and keeps the last page during the slide-out, so the panel never leaves
    // empty (owner design round 2, 2026-12-03).
    var panelFor by remember { mutableStateOf(Sheet.NONE) }
    LaunchedEffect(sheet) { if (sheet != Sheet.NONE) panelFor = sheet }
    // Flow's arrangement, at the owner's word (2026-12-03): opening the settings
    // panel does not cover the film — the picture and its controls narrow to the
    // left and keep playing, and the panel takes the freed strip on the right.
    // The width is animated, so the picture glides instead of jumping.
    val panelPad by animateDpAsState(
        if (sheet != Sheet.NONE) 340.dp else 0.dp,
        animationSpec = tween(280),
        label = "panelPad",
    )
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
    /*
     * THE NAME FOLLOWS WHAT IS PLAYING, NOT WHAT WAS OPENED (owner's video, 2026-11-27)
     * ---------------------------------------------------------------------------------
     * He opened "Nine to Six [Hindi]", picked Original Audio, then English: the sound
     * obeyed every time, and the fullscreen title and Audio pill went on saying Hindi —
     * because every place that names the language fell back to [titleEdition], the
     * edition of the title this screen was OPENED with, remembered once and never
     * updated. So the playing edition is a state of its own: it starts from the copy
     * actually in hand (the handoff copy carries the small screen's pick), an audio
     * tap sets it from the row that was tapped, and the effect below follows any
     * other copy change — a failover, a better copy arriving — whose own label names
     * a language. A copy whose label names none leaves it alone, so a server change
     * inside one edition never moves the name.
     */
    var playingEdition by remember(type, id, season, episode) {
        mutableStateOf<String?>(editionLanguage(chosen?.label) ?: titleEdition)
    }
    /** The url a language tap chose, so the follower never argues with a tap. */
    var tapChosenUrl by remember(type, id, season, episode) { mutableStateOf<String?>(null) }
    LaunchedEffect(chosen?.url) {
        val url = chosen?.url ?: return@LaunchedEffect
        if (url == tapChosenUrl) return@LaunchedEffect
        editionLanguage(chosen?.label)?.let { playingEdition = it }
    }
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
    // The Ambient wash's current frame (owner, fix round 4): sampled from the
    // playing picture itself — see sampleFrameBitmap for why the hash/poster
    // chain could not be trusted to exist. Recycled as each new frame lands.
    var frameWash by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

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
            // Audio focus, like the small player and Clips: one sound at a time (round 5).
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setRenderersFactory(
                // 4K FebBox files are HEVC, often HDR10 or Dolby Vision. When a handset's
                // hardware decoder refuses that exact profile it used to fail the whole
                // source; decoder fallback lets Media3 drop to the next decoder (including
                // software) instead of giving up, so a 4K title plays wherever it possibly
                // can. Costs nothing for the 1080p/DASH sources, which never trigger it.
                androidx.media3.exoplayer.DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(true)
                    // FFmpeg audio only when the phone has no decoder for the track (see PlaybackHost).
                    .setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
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
                    // Bytes win over time (2026-12-11, the OOM crash rows): 240 s of a
                    // heavy copy is several times a small phone's whole heap, so the
                    // deep buffer keeps its seconds only until the byte ceiling —
                    // see PlayerBufferBudget. Start/rebuffer numbers are untouched.
                    .setTargetBufferBytes(PlayerBufferBudget.targetBytes(PlayerBufferBudget.heapMb(context)))
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .setBackBuffer(PlayerBufferBudget.backBufferMs(PlayerBufferBudget.heapMb(context)), true)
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
                // 2026-10-31: the same app-wide meter as the small player (LineSpeed).
                LineSpeed.meter(context)
            )
            .build()
            .apply { playWhenReady = true }
    }
    /** Whichever of the two is real: the borrowed one, or this screen's own. */
    val player = borrowed ?: ownPlayer!!
    // The phone's own subtitle file (LocalSubs), picked from the subtitle sheet.
    var resumeAfterPick by remember { mutableStateOf(false) }
    val pickSub = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { picked ->
        val again = resumeAfterPick
        resumeAfterPick = false
        if (picked == null) { if (again) player.play(); return@rememberLauncherForActivityResult }
        scope.launch {
            val made = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val cr = context.contentResolver
                    val name = runCatching {
                        cr.query(picked, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                            if (c.moveToFirst()) c.getString(0) else null
                        }
                    }.getOrNull()
                    if (!LocalSubs.isCaptionName(name)) return@runCatching null
                    val bytes = cr.openInputStream(picked)?.use { inp ->
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(chunk); if (n < 0) break
                            buf.write(chunk, 0, n)
                            if (buf.size() > LocalSubs.MAX_BYTES) return@runCatching null
                        }
                        buf.toByteArray()
                    } ?: return@runCatching null
                    val vtt = LocalSubs.toVtt(LocalSubs.decode(bytes)) ?: return@runCatching null
                    // Kept with the title, for good (fix round 5): the file lives in
                    // the app's own files folder — never the cache, whose trim could
                    // take it — and the track is registered on the title's own shelf
                    // (SubtitlePicks), so the next visit finds it in the list exactly
                    // as a downloaded subtitle is found. Before this round the file
                    // sat in the cache and the track only in this session's memory,
                    // so closing the film threw the viewer's own subtitle away.
                    val dir = java.io.File(context.filesDir, "ownsubs").apply { mkdirs() }
                    val file = java.io.File(dir, "local_" + (picked.toString() + bytes.size).hashCode().toString().replace("-", "n") + ".vtt")
                    file.writeText(vtt)
                    val label = (name ?: "My subtitle").substringBeforeLast('.').take(40)
                    val track = SubtitleTrack(language = "und", label = "From phone · $label", url = android.net.Uri.fromFile(file).toString())
                    SubtitlePicks.add(context, picksKey, track)
                    SubtitleTitlePicks.put(context, picksKey, track.url)
                    track to android.net.Uri.fromFile(file)
                }.getOrNull()
            }
            if (made == null) {
                subNote = "That file is not a subtitle (.srt, .vtt, .ass)"
                if (again) player.play()
                return@launch
            }
            val (t, uri) = made
            val merged = if (subs.any { it.url == t.url }) subs else subs + t
            val at = merged.indexOfFirst { it.url == t.url }
            subs = merged
            subFiles = (subFiles + (at to uri)).distinctBy { it.first }
            subIndex = at
            subDelayMs = 0L
            flash = "Subtitle on"
            flashSide = 0
            flashSeq += 1
            if (again) player.play()
        }
    }

    // The viewer's own subtitle font (fix round 5), picked from the Appearance
    // page. Same leaving-and-returning care as the subtitle picker above: the
    // film is paused first so leaving for the picker cannot float it into PiP.
    var resumeAfterFontPick by remember { mutableStateOf(false) }
    val pickFont = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { picked ->
        val again = resumeAfterFontPick
        resumeAfterFontPick = false
        if (picked == null) { if (again) player.play(); return@rememberLauncherForActivityResult }
        scope.launch {
            val saved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(picked)?.use { inp ->
                        val buf = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val n = inp.read(chunk); if (n < 0) break
                            buf.write(chunk, 0, n)
                            if (buf.size() > CustomFont.MAX_BYTES) return@runCatching false
                        }
                        buf.toByteArray()
                    } ?: return@runCatching false
                    CustomFont.save(context, bytes)
                }.getOrDefault(false)
            }
            if (saved) {
                Settings.updateSubtitleFont("Custom")
                Settings.bumpCustomFontStamp()
                flash = "Custom font on"
            } else {
                flash = "That file is not a font (.ttf, .otf)"
            }
            flashSide = 0
            flashSeq += 1
            if (again) player.play()
        }
    }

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
        // The brightness the viewer last chose in a player comes back (PlayerBrightness); the phone's own
        // brightness returns when this screen closes (screenBrightness = -1 in onDispose below).
        PlayerBrightness.applyTo(window, context)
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
            PlayerBrightness.applyTo(window, context)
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
            chosen = bestOfEdition(sources, titleEdition, openingEstimateBps = LineSpeed.estimateBps(context), capRung = qualityCap) ?: sources.firstOrNull { it.usable }
            status = ""
        }
        // A MovieHouse Library title (see Lib): the gateway's files and its embeds opened on
        // this device, and nothing asked of MovieBox by name. No captions beyond the
        // stream's own (the Library's HLS copies carry theirs in the playlist).
        if (dev.sourovstore.moviehouse.data.Lib.isLib(id)) {
            if (chosen == null) {
                status = "Finding the best server"
                val answer = runCatching { Api.play(type, id, season, episode) }.getOrNull()
                val all = answer?.sources?.takeIf { it.isNotEmpty() }
                    ?.let { dev.sourovstore.moviehouse.data.LibEmbed.resolveAll(it) }.orEmpty()
                if (all.isNotEmpty()) {
                    PlayCache.put(type, id, season, episode, PlayResponse(sources = all, resolvedAt = System.currentTimeMillis(), ttlMs = 40 * 60_000L))
                    sources = all
                    chosen = bestOfEdition(all, titleEdition, openingEstimateBps = LineSpeed.estimateBps(context), capRung = qualityCap) ?: all.first()
                    failed = false; status = ""
                } else {
                    failed = true; status = "No server has this yet"
                }
            }
            return@LaunchedEffect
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
                if (Settings.familyModeEffective && it.mature) {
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
                    //
                    // PLAY FIRST, SURVEY BEHIND THE PICTURE (2026-11-06): the pick used
                    // to wait for the whole survey ([SourceRace.order] probes every
                    // copy), which is the \u201cFinding the best server\u201d pause the owner
                    // measured. The first survivor of the gateway's own order starts
                    // now \u2014 from a handset these play even when a datacentre probe
                    // refused them \u2014 and the survey runs behind the picture, settling
                    // the fallback order in `sources` for failover and the menus. It
                    // never touches `chosen`: a film that has started is not yanked.
                    val quick = it.sources
                    sources = quick
                    val pick = bestOfEdition(quick, titleEdition, openingEstimateBps = LineSpeed.estimateBps(context), capRung = qualityCap)
                        ?: quick.firstOrNull { s -> s.ok != false }
                        ?: quick.firstOrNull { s -> s.usable }
                    if (pick != null) { chosen = pick; status = "" }
                    scope.launch {
                        val raced = runCatching {
                            SourceRace.order(quick, want = SourceRace.wantedEdition(titleHint))
                        }.getOrNull()
                        // Only while the list on screen is still this list: the full
                        // gateway answer replaces `sources` wholesale when it lands.
                        if (raced != null && raced.isNotEmpty() && sources == quick) {
                            sources = raced
                        }
                    }
                }
            }
        }
        if (!mbOnly) runCatching { Api.play(type, id, season, episode, full = true) }
            .also { Perf.mark("gateway.play.full n=" + (it.getOrNull()?.sources?.size ?: -1)) }
            .onSuccess { full ->
                if (full.sources.isNotEmpty()) {
                    PlayCache.put(type, id, season, episode, full)
                    sources = full.sources
                    val best = bestOfEdition(full.sources, titleEdition, openingEstimateBps = LineSpeed.estimateBps(context), capRung = qualityCap)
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
            // PLAY FIRST, SURVEY BEHIND THE PICTURE (2026-11-06): this merge used to
            // run the full [SourceRace.order] survey before `chosen` could be set, so
            // even a catalogue title whose resolver answered in under a second waited
            // out a probe of every copy before its first frame \u2014 the \u201cFinding the
            // best server\u201d pause. The resolver's own order already puts the origin
            // first (its DASH first among its copies), so the pick is made from it at
            // once; the survey runs behind the picture and settles the fallback order
            // in `sources` and the cache, never the running film.
            PlayCache.put(type, id, season, episode, PlayResponse(sources = merged))
            sources = merged
            scope.launch {
                val raced = runCatching {
                    SourceRace.order(merged, want = SourceRace.wantedEdition(titleHint))
                }.getOrNull()
                if (raced != null && raced.isNotEmpty() && sources == merged) {
                    PlayCache.put(type, id, season, episode, PlayResponse(sources = raced))
                    sources = raced
                }
            }
            val pick = bestOfEdition(merged, titleEdition, openingEstimateBps = LineSpeed.estimateBps(context), capRung = qualityCap)
                ?: merged.firstOrNull { s -> s.ok != false }
                ?: merged.firstOrNull { s -> s.usable }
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
            val subjectNow = MbRegistry.get(id)?.subjectId ?: mbId
            val have = MbAvailability.seasonSummary(subjectNow)
            val knownSeasons = MbAvailability.seasonsOf(subjectNow)
            val seasonMissing = type == "tv" && season != null && knownSeasons.isNotEmpty() && !knownSeasons.contains(season)
            status = when {
                seasonMissing && have.isNotEmpty() ->
                    "This season is not in the library yet. The ones it has: Season " + have + "."
                else -> NoFile.episodeMessage(type == "tv", subjectNow, season, episode)
                    ?: if (dev.sourovstore.moviehouse.data.MovieBoxMobile.decoySeenRecently()) DECOY_MESSAGE
                    else if (mbOnly) "Could not reach MovieHouse" else "No server has this yet"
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
            // This title's own kept choice outranks the app-wide pick (fix round 5):
            // the viewer chose a track — or chose Off — for THIS episode, and the
            // episode opens that way until they choose again. A kept choice whose
            // track is no longer offered falls through to the app-wide pick below,
            // exactly as if it had never been kept.
            val titlePick = SubtitleTitlePicks.get(context, picksKey)
            if (titlePick != null && subIndex < 0) {
                if (titlePick == SubtitleTitlePicks.OFF) return@onSuccess
                val at = subs.indexOfFirst { it.url == titlePick }
                if (at >= 0) {
                    val uri = runCatching { SubtitleCache.ensure(context, subs[at]) }.getOrNull()
                    if (uri != null) {
                        subFiles = (subFiles + (at to uri)).distinctBy { it.first }
                        subIndex = at
                        return@onSuccess
                    }
                }
            }
            // Captions are never switched on behind the viewer's back. They used to be,
            // and because turning one on rebuilt the whole media source, the film reloaded
            // a few seconds after it started, every single time, for everybody.
            // The viewer's own last pick in the subtitle menu outranks the Settings
            // default: a pick was an act, not a default, and it is what makes the
            // caption follow the viewer between screens (2026-11-06). With no pick
            // recorded, the default decides, exactly as before.
            val wantSub = Settings.subtitlePick.ifBlank { Settings.subtitleLanguage }
            if (wantSub == "Off" || subIndex >= 0) return@onSuccess
            // A default language is a request to have it ready, not a request to interrupt.
            // It is downloaded quietly and only shown once it is a real file on disk, so
            // the picture never waits for a caption host.
            val found = runCatching {
                SubtitleCache.bestFor(context, subs, wantSub)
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
            androidx.media3.datasource.DefaultDataSource.Factory(context, http),
            extractorsFor(src.reason),
        )
        player.setMediaSource(sources.createMediaSource(builder.build()))
        player.prepare()
        val resume = when {
            seekTarget >= 0 -> seekTarget
            keep > 3000 -> keep
            else -> Settings.loadProgress(type, id, season, episode, mbId)
        }
        val from = startPosition(resume, src.startMs, src.reason)
        if (from > 0) player.seekTo(from)
        seekTarget = -1L
        player.play()
    }

    // A Drive stream cannot be seeked; its ranged copy is being made. When it is ready the film moves to it at
    // the same second (owner, 2026-10-11) — but never wakes a paused film: it waits until the viewer plays.
    LaunchedEffect(chosen?.url) {
        val drive = chosen
        if (offline != null || DriveCopy.fidOf(drive) == null || drive == null) return@LaunchedEffect
        val copy = DriveCopy.await(drive, active = { chosen?.url == drive.url }) ?: return@LaunchedEffect
        while (!player.playWhenReady) delay(1000)
        if (chosen?.url != drive.url) return@LaunchedEffect
        Perf.mark("drive.swap at=" + player.currentPosition + "ms to=" + copy.id)
        seekTarget = player.currentPosition
        sources = DriveCopy.replaced(sources, drive, copy)
        chosen = copy
        mirrorIndex = -1
        attempt = 0
        containerAttempt = 0
        pass = 0
        failed = false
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
                if (state == Player.STATE_ENDED) {
                    val nx = upNextNow
                    when {
                        // The sleep timer's end-of-title arm (2026-12-02): stop here —
                        // no next episode, no end card. The viewer asked for sleep.
                        PlaybackHost.sleepAtEnd -> PlaybackHost.sleepAtEnd = false
                        Settings.autoplayNext && nx != null && UpNext.dismissed != upNextKey -> {
                            // Leaving this episode: its card must not linger over the next one's
                            // first seconds while the old clock is still on screen.
                            UpNext.dismissed = upNextKey; upNextTick += 1
                            onEpisodeNow(nx.first, nx.second)
                        }
                        else -> {
                            // Nowhere to move on to — or the viewer turned the move away.
                            // The end card offers the way on instead (2026-12-02).
                            ended = true
                        }
                    }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
                // Playing again — a replay, a seek back into the film — puts the
                // end card away.
                if (isPlaying) ended = false
            }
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
                // With a timing shift the captions are drawn from the file instead (below).
                if (subDelayMs == 0L) cueText = CueClean.text(cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() })
            }
            override fun onPlayerError(error: PlaybackException) {
                // The copy's last segment is broken: that is the end (UpNext.isTailError).
                if (UpNext.isTailError(error.errorCode, player.currentPosition, player.duration)) {
                    Perf.mark("full.tail at=" + player.currentPosition + "/" + player.duration + "ms -> ended")
                    buffering = false
                    if (PlaybackHost.sleepAtEnd) {
                        // The tail error IS this title's end, and the sleep timer is
                        // armed for exactly that: stop, and move on to nothing.
                        PlaybackHost.sleepAtEnd = false
                        return
                    }
                    val nx = upNextNow
                    if (Settings.autoplayNext && nx != null &&
                        UpNext.dismissed != upNextKey
                    ) {
                        UpNext.dismissed = upNextKey; upNextTick += 1
                        onEpisodeNow(nx.first, nx.second)
                    } else {
                        ended = true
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

    // The end card's list, fetched only when the end actually comes: the same More
    // Like This the title's own page builds (see DetailScreen) — the catalogue's
    // recommendations first, its genre kin as the top-up; a library title asks its
    // own index; a title only the origin carries asks the origin by genre.
    LaunchedEffect(ended) {
        if (!ended || endMore.isNotEmpty()) return@LaunchedEffect
        val d = runCatching { Api.title(type, id) }.getOrNull()
        var list = ((d?.recommendations ?: emptyList()) + (d?.similar ?: emptyList()))
            .distinctBy { it.id }
        if (list.isEmpty() && Lib.isLib(id)) {
            list = runCatching { Api.libMore(id) }.getOrNull().orEmpty()
        }
        if (list.isEmpty() && !mbId.isNullOrBlank() && d != null) {
            val hits = runCatching {
                MovieBoxClient.moreLikeThis(
                    subjectId = mbId, type = type, genres = d.genres,
                    country = d.countries.firstOrNull(), title = titleHint,
                )
            }.getOrNull().orEmpty()
            if (hits.isNotEmpty()) {
                list = MovieBoxCards.cards(hits, emptySet(), false, collapseEditions = true)
            }
        }
        endMore = list
            .filter { it.id != id && !Settings.hidden(it.adult, it.mature, it.unrated) }
            .take(12)
    }

    // The sleep timer's clock: at the deadline the picture pauses where it is and
    // says so. Changing or clearing the deadline restarts or cancels this watch.
    LaunchedEffect(PlaybackHost.sleepDeadline) {
        if (PlaybackHost.sleepDeadline <= 0L) return@LaunchedEffect
        val wait = PlaybackHost.sleepDeadline - System.currentTimeMillis()
        if (wait > 0L) delay(wait)
        if (PlaybackHost.sleepDeadline > 0L) {
            player.pause()
            flash = "Sleep timer — paused"
            flashSide = 0
            flashSeq += 1
            PlaybackHost.sleepDeadline = 0L
            PlaybackHost.sleepMins = 0
        }
    }

    // The equaliser: the host owns the one on this sound (PlaybackHost.applyEq) and
    // re-applies it at every Ready; a pick made here is handed to it. Best effort by
    // design — a handset whose audio path refuses an effect plays without one.
    LaunchedEffect(Settings.eqPreset) {
        PlaybackHost.applyEq()
    }

    // A timing shift: read the caption file's cues once and draw the one due at
    // (position − shift) ten times a second. Back to 0 hands drawing back to the player.
    LaunchedEffect(subIndex, subFiles, subDelayMs) {
        if (subDelayMs == 0L || subIndex < 0) {
            if (subDelayMs == 0L) cueText = ""
            return@LaunchedEffect
        }
        val uri = subFiles.firstOrNull { it.first == subIndex }?.second ?: return@LaunchedEffect
        val cues = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { LocalSubs.parseVtt(java.io.File(uri.path ?: "").readText()) }.getOrDefault(emptyList())
        }
        while (true) {
            cueText = CueClean.text(LocalSubs.textAt(cues, player.currentPosition - subDelayMs))
            delay(100)
        }
    }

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
        editionName = playingEdition,
        editions = editions,
        // Whatever copy is carrying it, the language on screen is the one marked
        // (owner, 2026-09-27) — see AudioMenu.playingLanguage.
        playingLanguage = playingEdition,
    )

    /*
     * The pill's words. An explicit Original pick is a fact the viewer just stated,
     * so the pill says so; audioMenuPill on its own drops an "Original" edition name
     * and falls back to the running file's track tag, which is exactly how the pill
     * kept saying Hindi over the original audio in the owner's 2026-11-27 video.
     */
    fun pillText(): String =
        if (playingEdition.equals("Original", true)) "Audio · Original"
        else audioMenuPill(audioRows, audios, playingEdition)

    // What the viewer is actually being shown, written down so it can be checked against
    // MovieBox's own answer instead of argued about (owner, 2026-09-26).
    LaunchedEffect(audioRows, qualityRows, editions, chosen?.url, audios, qualityCap) {
        Perf.list("menu.editions", editions.map { it.name + " | " + it.code + " | " + it.subjectId })
        Perf.list("menu.audio", audioRows.map { it.label + " | inStream=" + it.inStream + " | sel=" + it.selected + " | " + it.provider })
        Perf.list("menu.quality", qualityRows.map { it.label + " | inStream=" + it.inStream + " | sel=" + it.selected })
        Perf.mark(
            "pills audio=“" + pillText() +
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
                if (DriveCopy.fidOf(chosen) != null) return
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
     * SHEETS DO NOT RIDE INTO THE WINDOW (owner, 2026-12-02)
     * -------------------------------------------------------------------------
     * His report: an option open in the player when PiP starts stays on top of the floating
     * window and covers it. The Live player has closed its sheets at the float since
     * 2026-11-26; this player never got the same rule — its sheet is drawn whenever
     * `sheet != Sheet.NONE`, with no regard for the window. The float closes the sheet; it
     * is still there to open again when the player comes back.
     */
    LaunchedEffect(Pip.active) {
        if (Pip.active && sheet != Sheet.NONE) sheet = Sheet.NONE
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
    // Ambient mode's frame feed (owner, fix round 4): while the switch is on,
    // the playing frame is re-copied about every second and a half, so the wash
    // in the bars follows the scene the way YouTube's does. A copy is 48px wide
    // — a handful a minute costs nothing worth measuring. Paused keeps the last
    // frame's colours, as a paused glow should.
    LaunchedEffect(Settings.ambientBars, surface, chosen?.url) {
        if (!Settings.ambientBars) return@LaunchedEffect
        // The ambient probe rides this loop (2026-12-04): two builds drew
        // nothing on the owner's phone while every line read correctly, so the
        // loop now reports its own chain home once per title — the first
        // success, or the twelfth attempt if success never comes. The report
        // names the broken link; see AmbientProbe.
        var attempts = 0
        var successes = 0
        var reported = false
        var reported2 = false
        while (true) {
            delay(1500)
            val view = surface ?: continue
            if (!playing || buffering) continue
            attempts += 1
            val bmp = sampleFrameBitmap(view)
            if (bmp != null) {
                successes += 1
                // The replaced frame is NOT recycled here: the Image still on
                // screen may be drawing it until recomposition lands, and a
                // recycled bitmap draws black. At 24px wide the old frame is
                // the garbage collector's problem, not ours.
                frameWash = bmp
            }
            // Probe v3 (the grid): v2 proved the wash is bright (avg
            // rgb(113,99,83)) while the two strips it sampled read pure
            // black — but both strips may have landed on the surface, whose
            // area always copies as black. This round maps the whole width
            // in eight columns at mid-height: the black columns show where
            // the surface truly sits, and any column carrying the wash's
            // colour proves the wash reaches the window there.
            if (reported && !reported2 && attempts >= 5) {
                reported2 = true
                val w = frameWash
                val win = activity?.window
                if (w != null && win != null) {
                    val decor = win.decorView
                    val ww = decor.width; val wh = decor.height
                    if (ww > 100 && wh > 100) {
                        val cells = StringBuilder()
                        for (i in 0 until 8) {
                            val cell = sampleWindowStrip(
                                win,
                                android.graphics.Rect(ww * i / 8, (wh * 0.44).toInt(), ww * (i + 1) / 8, (wh * 0.56).toInt()),
                            )
                            if (cell != null) {
                                val (r, g, b) = averageColour(cell)
                                cell.recycle()
                                if (cells.isNotEmpty()) cells.append('|')
                                cells.append("$r,$g,$b")
                            }
                        }
                        val (wr, wg, wb) = averageColour(w)
                        dev.sourovstore.moviehouse.AmbientProbe.report(
                            context,
                            "mode3 washAvg=rgb($wr,$wg,$wb) grid=$cells win=${ww}x$wh",
                        )
                    }
                }
            }
            if (!reported && (successes == 1 || attempts >= 12)) {
                reported = true
                val avg = frameWash?.let { w ->
                    runCatching {
                        val px = w.getPixel(w.width / 2, w.height / 2)
                        "rgb(${android.graphics.Color.red(px)},${android.graphics.Color.green(px)},${android.graphics.Color.blue(px)})"
                    }.getOrNull()
                } ?: "none"
                dev.sourovstore.moviehouse.AmbientProbe.report(
                    context,
                    "mode bars=on surface=${view.width}x${view.height} attempts=$attempts ok=$successes " +
                        "copyResult=$lastFrameCopyResult washSet=${frameWash != null} centre=$avg " +
                        "posterBlank=${posterHint.isNullOrBlank()} blurNull=${blurHint == null}",
                )
            }
        }
    }

    LaunchedEffect(controls, playing, interactSeq, sheet) {
        // Beside the open panel the essentials stay up (the panel's own rule);
        // the timer only runs on the plain picture.
        if (controls && playing && sheet == Sheet.NONE) { delay(3600); controls = false }
    }
    LaunchedEffect(flashSeq) { flash?.let { f -> delay(if (f.length > 30) 3000L else 650L); flash = null } }
    LaunchedEffect(fitNoteSeq) { if (fitNote != null) { delay(1400); fitNote = null } }
    LaunchedEffect(skipSeq) { if (skipSide != 0) { delay(750); skipSide = 0; skipTotal = 0 } }
    LaunchedEffect(gaugeSeq) { if (gauge != null) { delay(750); gauge = null } }

    BackHandler {
        when {
            // The caption search sits behind the subtitle list, so back goes there first.
            sheet == Sheet.SUBTITLE_GET -> sheet = Sheet.SUBTITLES
            // The caption Appearance page sits behind the same list, the same way.
            sheet == Sheet.SUBTITLE_STYLE -> sheet = Sheet.SUBTITLES
            // The More page's own sub-pages step back to it, not out of the player.
            sheet == Sheet.SLEEP -> sheet = Sheet.MAIN
            sheet == Sheet.EQ -> sheet = Sheet.MAIN
            sheet == Sheet.QUALITY -> sheet = Sheet.MAIN
            sheet == Sheet.AUDIO -> sheet = Sheet.MAIN
            sheet == Sheet.SPEED -> sheet = Sheet.MAIN
            sheet == Sheet.SERVERS -> sheet = Sheet.MAIN
            sheet == Sheet.EPISODES -> sheet = Sheet.MAIN
            sheet == Sheet.SUBTITLES -> sheet = Sheet.MAIN
            sheet != Sheet.NONE -> sheet = Sheet.NONE
            locked -> { locked = false; controls = true; interactSeq += 1 }
            else -> { handOver(); onBack() }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The picture is shaped to the film, and Fit never crops: whichever way round the
        // film is, it is fitted inside the screen with black at the edges rather than
        // having its sides or its top and bottom cut off.
        BoxWithConstraints(Modifier.fillMaxSize().padding(end = panelPad), contentAlignment = Alignment.Center) {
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
            // Ambient mode on the big picture (owner, 2026-12-03; reworked
            // 2026-12-11). The wash comes FIRST from the playing frame itself,
            // sampled tiny by the loop above; the hash and the poster remain,
            // in that order, for the moments before the first frame lands.
            // The 2026-12-04 probe proved this wash bright (avg rgb(113,91,84))
            // while the bars read pure black: drawn UNDER the picture, some
            // layer between it and the window ate it. It is now drawn over
            // the surface but clipped to the bar rectangles only
            // (ambientBarRects), so it cannot be buried and the picture's own
            // pixels are never touched. No bars (zoom/stretch) = no wash.
            if (Settings.ambientBars) {
                val barRects = ambientBarRects(
                    boxW, boxH,
                    picW * zoom * autoFit.scale, picH * zoom * autoFit.scale,
                    autoFit.panX * zoom, autoFit.panY * zoom,
                )
                if (barRects.isNotEmpty()) {
                    val barClip = GenericShape { _, _ ->
                        barRects.forEach { r -> addRect(Rect(r.left, r.top, r.right, r.bottom)) }
                    }
                    val fw = frameWash
                    val wash = blurPainter(blurHint)
                    when {
                        fw != null -> {
                            androidx.compose.foundation.Image(
                                bitmap = fw.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                alpha = 0.85f,
                                modifier = Modifier.fillMaxSize().clip(barClip),
                            )
                            Box(Modifier.fillMaxSize().clip(barClip).background(Color.Black.copy(alpha = 0.08f)))
                        }
                        wash != null -> {
                            androidx.compose.foundation.Image(
                                painter = wash,
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                alpha = 0.85f,
                                modifier = Modifier.fillMaxSize().clip(barClip),
                            )
                            Box(Modifier.fillMaxSize().clip(barClip).background(Color.Black.copy(alpha = 0.08f)))
                        }
                        !posterHint.isNullOrBlank() -> {
                            AsyncImage(
                                model = MbImg.poster(posterHint),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                alpha = 0.9f,
                                modifier = Modifier.fillMaxSize().clip(barClip),
                            )
                            Box(Modifier.fillMaxSize().clip(barClip).background(Color.Black.copy(alpha = 0.10f)))
                        }
                    }
                }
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
                                PlayerBrightness.keep(context, v)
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
                        interactSeq += 1
                        val secs = Settings.doubleTapSeconds
                        val side = if (forward) 1 else -1
                        val now = System.currentTimeMillis()
                        // Keep tapping and the numbers add up, as they do on every big
                        // platform; tap the other side and the count starts again.
                        skipTotal = if (skipSide == side && now - skipAt < 900) skipTotal + secs else secs
                        skipSide = side
                        skipAt = now
                        if (DriveCopy.fidOf(chosen) != null) {
                            flash = DriveCopy.HINT; flashSide = 0; flashSeq += 1
                        } else {
                            skipSeq += 1
                            if (forward) player.seekTo(player.currentPosition + secs * 1000L)
                            else player.seekTo((player.currentPosition - secs * 1000L).coerceAtLeast(0))
                        }
                    },
                    onSingleTap = { if (coachStep < 0) controls = !controls },
                    onHold = { on ->
                        interactSeq += 1
                        speedHeld = on
                        player.setPlaybackSpeed(
                            if (on) Settings.holdSpeed.removeSuffix("x").toFloatOrNull() ?: 2f else speed
                        )
                    },
                    onGestureEnd = {
                        interactSeq += 1
                        scrubTo?.let { target ->
                            if (DriveCopy.fidOf(chosen) != null) {
                                flash = DriveCopy.HINT; flashSide = 0; flashSeq += 1
                            } else {
                                player.seekTo(target)
                                flash = fmt(target); flashSide = 0; flashSeq += 1
                            }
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

        // Night mode (2026-12-02): a warm wash over the picture and under everything
        // else — captions, controls, sheets all sit above it untouched. The small
        // picture wears the same wash from the same setting (Stages).
        if (Settings.nightMode) {
            Box(Modifier.fillMaxSize().background(NightWash))
        }

        if (cueText.isNotEmpty()) {
            // The viewer's own caption look (Appearance page, 2026-12-02): their colour,
            // their weight, edge, face and height, and the background box only while
            // they keep it on. One reading of Settings via [cueStyle], shared with
            // the small picture.
            val style = cueStyle()
            Box(
                Modifier.fillMaxSize().padding(
                    end = panelPad,
                    bottom = ((if (controls) 96 else 34) + cueLiftDp(style.positionPct)).dp,
                ),
                Alignment.BottomCenter,
            ) {
                if (style.window != null) {
                    Box(Modifier.fillMaxWidth().height(72.dp).background(style.window))
                }
                Text(
                    cueText,
                    color = style.color,
                    fontSize = fullscreenCueSp(Settings.subtitleSize).sp,
                    fontFamily = cueFontFamilyResolved(style.font),
                    fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(shadow = edgeShadow(style.edge, style.edgeColor)),
                    modifier = (if (style.bg) {
                        Modifier.clip(RoundedCornerShape(4.dp))
                            .background(style.bgColor)
                    } else Modifier)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // "Stats for nerds" (owner, fix round 3): the small readout over the
        // picture — resolution and bitrates off the player itself, and how far
        // ahead it has buffered — refreshed twice a second while it is on.
        if (Settings.stats && !locked) {
            var statsTick by remember { mutableStateOf(0) }
            LaunchedEffect(Settings.stats) {
                while (Settings.stats) { kotlinx.coroutines.delay(500); statsTick += 1 }
            }
            key(statsTick) {
                val vf = player.videoFormat
                val af = player.audioFormat
                val bufferedS = ((player.bufferedPosition - player.currentPosition).coerceAtLeast(0) / 1000f)
                Box(Modifier.fillMaxSize().padding(end = panelPad, top = 64.dp, start = 16.dp), Alignment.TopStart) {
                    Column(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            "Video ${vf?.width ?: 0}×${vf?.height ?: 0} · ${vf?.bitrate?.let { "${it / 1000} kbps" } ?: "—"}",
                            color = Color.White, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                        Text(
                            "Audio ${af?.sampleRate?.let { "${it / 1000} kHz" } ?: "—"} · ${af?.bitrate?.let { "${it / 1000} kbps" } ?: "—"}",
                            color = Color.White, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                        Text(
                            "Buffered ${"%.1f".format(bufferedS)}s · ${speedPillLabel(speed)}",
                            color = Color.White, fontSize = 11.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                    }
                }
            }
        }

        // The watermark that fix round 3 added was removed again on the owner's
        // word (2026-12-04, fix round 4): the picture carries no mark for now.

        if (!speedHeld && speed != 1f && controls) {
            Box(Modifier.fillMaxSize().padding(end = panelPad, top = 28.dp), Alignment.TopCenter) {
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
            // Centred on the CURRENT picture like the burst beside it (owner,
            // fix round 4: with the panel open the pill still centred on the
            // whole screen while the picture sat shrunken on the left).
            Box(Modifier.fillMaxSize().padding(end = panelPad, top = 28.dp), Alignment.TopCenter) {
                HoldSpeedPill(Settings.holdSpeed)
            }
        }

        if (skipSide != 0) {
            // Sized to the CURRENT picture like every other preview (owner, fix
            // round 3): the burst used to span the whole screen even when the
            // panel had shrunk the picture — it takes the same end padding the
            // scrub preview already takes.
            Box(Modifier.fillMaxSize().padding(end = panelPad)) {
                SkipBurst(skipSide, skipTotal, skipSeq)
            }
        }

        scrubTo?.let { target ->
            Box(Modifier.fillMaxSize().padding(end = panelPad)) {
                ScrubPreview(target, target - scrubFrom.coerceAtLeast(0L), player.duration)
            }
        }

        flash?.let { f ->
            // Glass now, in the gauges' own language (owner design round, 2026-12-02):
            // this was plain white text on a flat black blob — the cheap-looking
            // read-out his recording called out — while the volume gauge beside it
            // was already glass. [FlashToast] is that glass, shared with the gauges.
            Box(
                Modifier.fillMaxSize().padding(horizontal = 52.dp),
                contentAlignment = if (flashSide < 0) Alignment.CenterStart else Alignment.CenterEnd
            ) { FlashToast(f) }
        }

        gauge?.let { (label, v) ->
            Box(Modifier.fillMaxSize().padding(end = panelPad), Alignment.Center) { GaugeReadout(label, v) }
        }
        fitNote?.let { (name, what) ->
            Box(Modifier.fillMaxSize().padding(top = 22.dp), Alignment.TopCenter) {
                // The same glass as every other read-out (2026-12-02), not a flat blob.
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(HudGlass)
                        .border(1.dp, HudEdge, RoundedCornerShape(50))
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
                !PlaybackHost.sleepAtEnd && !Pip.activeFor(activity)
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
                // Centred on the CURRENT picture (owner, 2026-12-03): with the
                // panel open the picture is the shrunken one on the left, so the
                // loading sits in its middle; with no panel, in the big picture's.
                // The end padding is what moves the centre — the same rule the
                // gauges, the scrub preview and the captions already follow.
                Modifier.align(Alignment.Center).padding(end = panelPad).padding(horizontal = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ONE spinner, never two (owner's recording, 2026-12-03): while the
                // controls are up, the centre Play/Pause slot IS the spinner; this
                // overlay's own spinner is only for when the controls have hidden.
                // And a spinner only when the buffer is truly empty (owner,
                // 2026-12-03: automatic, not forced) — a decoder pause with the
                // next half minute already downloaded is not a wait. A named wait
                // is a wait too (owner, fix round 4): while a server is being
                // found nothing has loaded yet, so the buffer rule alone left
                // the words sitting there with nothing turning beside them.
                if (!failed && !controls && ((buffering && player.bufferedPosition - player.currentPosition < 2_000L) || (status.isNotEmpty() && chosen == null))) Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White, modifier = Modifier.size(30.dp), strokeWidth = 3.dp) }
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
                                chosen = bestOfEdition(sources, titleEdition, capRung = qualityCap)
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
                        .clickable { locked = false; controls = true; interactSeq += 1 },
                    contentAlignment = Alignment.Center
                ) { IconLock(20.dp, Color.White) }
            }
        }

        // While the settings panel is open, the essentials stay on the picture
        // (owner's decision on Muse's recommendation, 2026-12-03): the title, the
        // centre Play/Pause and the progress bar with its clock — plus, since fix
        // round 3, the instant toggles (Mute, PiP, Lock) and the gear that closes
        // the panel. The value row is the panel's own doors, Prev/Next would
        // change the very title the panel is listing for, and Fit would change
        // the picture's shape against the panel — those hide until it closes.
        val panelOpen = sheet != Sheet.NONE
        AnimatedVisibility(
            // In the floating window the platform draws no chrome and there is no room for
            // ours either: PiP shows the picture and nothing else.
            visible = controls && !locked && coachStep < 0 && !Pip.activeFor(activity),
            enter = fadeIn(), exit = fadeOut(),
        ) {
            /*
             * Their chrome does not dim the whole picture: it lays a gradient at the top
             * and another at the foot, and the middle of the frame is left alone. Ours used
             * to drop a flat 42% black over everything, which is a large part of why the
             * owner said the full screen looked nothing like theirs.
             */
            Box(
                Modifier.fillMaxSize().padding(end = panelPad).background(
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
                    Box(Modifier.clickable { handOver(); onBack() }.padding(6.dp)) { Icon(Icons.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        // The playing copy's name, not the opened row's: switch the
                        // edition and the name follows (see PlaybackRules.headerTitle).
                        Text(headerTitle(titleHint, playingEdition), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        if (type == "tv" && episode != null) {
                            val name = episodeList.firstOrNull { it.number == episode }?.name.orEmpty()
                            Text(
                                "S${seasonNow ?: season} E$episode" + if (name.isNotBlank()) " · $name" else "",
                                color = MhTextSecondary, fontSize = 11.sp, maxLines = 1
                            )
                        }
                    }
                    // Beside the open panel the instant toggles stay alive (owner,
                    // fix round 3): Mute, PiP and Lock change nothing the panel
                    // lists and nothing about the picture's shape, so they keep
                    // working on the shrunken picture. Fit DOES change the
                    // picture's geometry against the panel, so it alone of the
                    // cluster still hides until the panel closes.
                    IconButtonBox({ muted = !muted; player.volume = if (muted) 0f else volumeGain }) {
                        Icon(if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    if (!panelOpen) {
                        IconButtonBox({
                            fit = when (fit) { Fit.FIT -> Fit.ZOOM; Fit.ZOOM -> Fit.CROP; Fit.CROP -> Fit.FIT }
                            zoom = 1f
                            gauge = null
                            fitNote = fitLabel(fit)
                            fitNoteSeq += 1
                        }) { Icon(Icons.Rounded.AspectRatio, null, tint = Color.White, modifier = Modifier.size(19.dp)) }
                    }
                    // The floating window, which the Settings switch has promised since
                    // 1.1.x and nothing implemented until now — see Pip.
                    if (Settings.pip && Pip.supported(context)) {
                        IconButtonBox({
                            controls = false
                            Pip.enter(context, videoAspect)
                        }) { Icon(Icons.Rounded.PictureInPicture, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                    IconButtonBox({ locked = true; controls = false }) {
                        Icon(Icons.Rounded.Lock, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButtonBox({ sheet = if (sheet == Sheet.NONE) Sheet.MAIN else Sheet.NONE }) {
                        Icon(Icons.Rounded.Settings, null, tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }

                // Centre row: play and pause between the previous and next episode, since
                // skipping ten seconds already lives on a double tap either side.
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(42.dp)
                ) {
                    if (hasPrev && !panelOpen) {
                        Box(
                            Modifier.clickable { handOver(); onEpisode(seasonNow ?: 1, episodeList[episodeIndex - 1].number) }
                                .padding(8.dp)
                        ) { Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    } else if (!panelOpen) {
                        Spacer(Modifier.size(46.dp))
                    }
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                            .clickable { if (playing) player.pause() else player.play() },
                        contentAlignment = Alignment.Center
                    ) { if ((buffering && player.bufferedPosition - player.currentPosition < 2_000L) || (status.isNotEmpty() && !failed && chosen == null)) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(30.dp), strokeWidth = 3.dp) else if (playing) Icon(Icons.Rounded.Pause, null, tint = Color.White, modifier = Modifier.size(28.dp)) else Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp)) }
                    if (hasNext && !panelOpen) {
                        Box(
                            Modifier.clickable { handOver(); onEpisode(seasonNow ?: 1, episodeList[episodeIndex + 1].number) }
                                .padding(8.dp)
                        ) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    } else if (hasNextUp && !panelOpen) {
                        Box(
                            Modifier.clickable { nextUp?.let { onOpenTitle(it) } }.padding(8.dp)
                        ) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(30.dp)) }
                    } else if (!panelOpen) {
                        Spacer(Modifier.size(46.dp))
                    }
                }

                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                    // Their bar, the same one the small picture has: a hairline, the played
                    // part in our red, one dot, and the clock reading `09:08/49:54` beside it.
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        ScrubBar(
                            position = position,
                            duration = duration,
                            onSeek = {
                                interactSeq += 1
                                if (DriveCopy.fidOf(chosen) != null) { flash = DriveCopy.HINT; flashSide = 0; flashSeq += 1 }
                                else player.seekTo(it)
                            },
                            modifier = Modifier.weight(1f),
                            onDragging = { interactSeq += 1; if (it) controls = true },
                            thickness = 3.dp,
                            dot = 11.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            fmt(position) + "/" + fmt(duration.coerceAtLeast(0)),
                            color = Color.White, fontSize = 11.5.sp, maxLines = 1,
                        )
                    }
                    // The doors as flat icon + value text UNDER the bar (owner, fix
                    // round 3: no pill fill — the value is the information, the
                    // filled capsule was weight the picture did not need). The same
                    // set as before, in the same order, still the panel's doors, so
                    // they still hide while the panel is open.
                    if (!panelOpen) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        if (type == "tv" && (episodeList.isNotEmpty() || seasonRefs.isNotEmpty())) {
                            FlatAction("Episodes", Icons.Rounded.PlaylistPlay) { sheet = Sheet.EPISODES }
                        }
                        // Always there, even when this title carries no subtitles at
                        // all: a missing entry reads as "this app has no subtitles"
                        // (owner, 2026-12-03). The page itself says when there are none.
                        FlatAction(if (subIndex >= 0 && subs.isNotEmpty()) "Subtitles · " + subs[subIndex].language.uppercase() else "Subtitles", Icons.Rounded.Subtitles) {
                            sheet = Sheet.SUBTITLES
                        }
                        FlatAction(speedPillLabel(speed), Icons.Rounded.Speed) { sheet = Sheet.SPEED }
                        if (audioMenuWorthShowing(audioRows)) {
                            FlatAction(pillText(), Icons.Rounded.Audiotrack) { sheet = Sheet.AUDIO }
                        }
                        FlatAction(
                            qualityPillLabel(qualityRows, qualityCap, playingRung),
                            Icons.Rounded.HighQuality,
                        ) { sheet = Sheet.QUALITY }
                        FlatAction(
                            chosen?.let { c ->
                                val n = c.provider.ifBlank { "Servers" }
                                c.vipLabel?.let { "$n · $it" } ?: n
                            } ?: "Servers",
                            Icons.Rounded.Dns,
                        ) { sheet = Sheet.SERVERS }
                    } }
                }
            }
        }

        // The end card, over the controls and under any sheet (see EndCard).
        if (ended && sheet == Sheet.NONE && coachStep < 0 && !Pip.activeFor(activity)) {
            val nxEnd = upNextSpot
            EndCard(
                more = endMore,
                nextLabel = nxEnd?.let { UpNext.label(season, it.first, it.second).let { (h, t) -> "$h · $t" } },
                onReplay = { ended = false; player.seekTo(0); player.play() },
                onNext = nxEnd?.let { nxp ->
                    {
                        UpNext.dismissed = UpNext.key(type, id, season, episode)
                        upNextTick += 1
                        ended = false
                        handOver(); onEpisode(nxp.first, nxp.second)
                    }
                },
                onOpen = { ended = false; onOpenTitle(it) },
                onClose = { ended = false },
            )
        }

        AnimatedVisibility(
            visible = sheet != Sheet.NONE,
            enter = slideInHorizontally(animationSpec = tween(280)) { it } + fadeIn(animationSpec = tween(280)),
            exit = slideOutHorizontally(animationSpec = tween(240)) { it } + fadeOut(animationSpec = tween(240)),
        ) {
            SheetPanel(onClose = { sheet = Sheet.NONE }, deep = panelFor != Sheet.MAIN) {
                when (panelFor) {
                    Sheet.MAIN -> {
                        SheetPageTitle("Settings") { sheet = Sheet.NONE }
                        SheetSectionLabel("Video & audio")
                        SheetActionRow(
                            "Quality",
                            qualityPillLabel(qualityRows, qualityCap, playingRung),
                            { Icon(Icons.Rounded.HighQuality, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.QUALITY }
                        if (audioMenuWorthShowing(audioRows)) {
                            SheetActionRow(
                                "Audio",
                                pillText().removePrefix("Audio \u00b7 "),
                                { Icon(Icons.Rounded.Audiotrack, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            ) { sheet = Sheet.AUDIO }
                        }
                        // Always listed, even when this title carries no subtitles at
                        // all — a missing row reads as "this app has no subtitles"
                        // (owner, 2026-12-03). The page itself says when there are none.
                        SheetActionRow(
                            "Subtitles",
                            if (subs.isEmpty()) "Not available for this title"
                            else if (subIndex >= 0) subtitleLanguageName(subs[subIndex].language) else "Off",
                            { Icon(Icons.Rounded.Subtitles, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.SUBTITLES }
                        SheetActionRow(
                            "Playback speed",
                            speedPillLabel(speed),
                            { Icon(Icons.Rounded.Speed, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.SPEED }
                        SheetActionRow(
                            "Servers",
                            chosen?.provider?.ifBlank { "Auto" } ?: "Auto",
                            { Icon(Icons.Rounded.Dns, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.SERVERS }
                        if (type == "tv" && (episodeList.isNotEmpty() || seasonRefs.isNotEmpty())) {
                            SheetActionRow(
                                "Episodes",
                                episode?.let { "Episode $it" } ?: "Choose episode",
                                { Icon(Icons.Rounded.PlaylistPlay, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                            ) { sheet = Sheet.EPISODES }
                        }
                        SheetSectionLabel("Playback")
                        SheetActionRow(
                            "Sleep timer",
                            when {
                                PlaybackHost.sleepAtEnd -> if (type == "tv") "At the end of this episode" else "At the end of this movie"
                                PlaybackHost.sleepDeadline > 0L -> "Off in about " +
                                    ((PlaybackHost.sleepDeadline - System.currentTimeMillis()) / 60000L).coerceAtLeast(1L) + " min"
                                else -> "Off"
                            },
                            { Icon(Icons.Rounded.Bedtime, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.SLEEP }
                        SheetActionRow(
                            "Equaliser",
                            when { Settings.eqPreset == -2 -> "Custom"; Settings.eqPreset >= 0 -> "On"; else -> "Off" },
                            { Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(18.dp)) },
                        ) { sheet = Sheet.EQ }
                        SheetToggleRow("Background play", Settings.background) {
                            val v = !Settings.background
                            Settings.updateBackground(v)
                            BackgroundPlay.onSwitch(context, v)
                        }
                        // Display (owner, fix round 3, mirroring the Flow screenshot):
                        // the picture's own comforts live together here, separate from
                        // playback. Ambient is two switches now — "mode" fills the
                        // fullscreen bars, "glow" washes the small picture — because
                        // the two live in different places and the viewer may want one
                        // without the other.
                        SheetSectionLabel("Display")
                        SheetToggleRow("Night mode", Settings.nightMode) {
                            Settings.updateNightMode(!Settings.nightMode)
                        }
                        // Ambient rows restored with the bar-rectangle fix
                        // (2026-12-11): the wash now draws over the surface
                        // clipped to the bars, so it cannot be buried. The
                        // owner's phone test is the proof.
                        SheetToggleRow("Ambient mode", Settings.ambientBars) {
                            Settings.updateAmbientBars(!Settings.ambientBars)
                        }
                        SheetToggleRow("Ambient glow", Settings.ambient) {
                            Settings.updateAmbient(!Settings.ambient)
                        }
                        SheetToggleRow("Stats for nerds", Settings.stats) {
                            Settings.updateStats(!Settings.stats)
                        }
                        Text(
                            "Night mode and the equaliser stay as you leave them. The sleep timer is for this viewing only.",
                            color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, lineHeight = 17.sp,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Sheet.SLEEP -> {
                        SheetPageTitle("Sleep timer") { sheet = Sheet.MAIN }
                        SheetRadioRow("Off", !PlaybackHost.sleepAtEnd && PlaybackHost.sleepDeadline <= 0L) {
                            PlaybackHost.sleepDeadline = 0L; PlaybackHost.sleepMins = 0; PlaybackHost.sleepAtEnd = false
                        }
                        listOf(15, 30, 60).forEach { mins ->
                            SheetRadioRow("$mins minutes", !PlaybackHost.sleepAtEnd && PlaybackHost.sleepMins == mins && PlaybackHost.sleepDeadline > 0L) {
                                PlaybackHost.sleepMins = mins
                                PlaybackHost.sleepDeadline = System.currentTimeMillis() + mins * 60000L
                                PlaybackHost.sleepAtEnd = false
                            }
                        }
                        var sleepCustomMins by remember { mutableStateOf(45) }
                        var sleepEdit by remember { mutableStateOf(false) }
                        var sleepText by remember { mutableStateOf("45") }
                        val sleepCustomActive = !PlaybackHost.sleepAtEnd && PlaybackHost.sleepDeadline > 0L &&
                            PlaybackHost.sleepMins > 0 && PlaybackHost.sleepMins !in listOf(15, 30, 60)
                        SheetRadioRow("Custom", sleepCustomActive) {
                            PlaybackHost.sleepMins = sleepCustomMins
                            PlaybackHost.sleepDeadline = System.currentTimeMillis() + sleepCustomMins * 60000L
                            PlaybackHost.sleepAtEnd = false
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Minutes", color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            for ((label, step) in listOf("−5" to -5, "+5" to 5)) {
                                Box(
                                    Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF2A2A2A))
                                        .clickable {
                                            sleepCustomMins = (sleepCustomMins + step).coerceIn(5, 240)
                                            if (sleepCustomActive) {
                                                PlaybackHost.sleepMins = sleepCustomMins
                                                PlaybackHost.sleepDeadline = System.currentTimeMillis() + sleepCustomMins * 60000L
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                            }
                            // Tap the value and TYPE the minutes (owner, fix round 3:
                            // the stepper alone forced forty taps for two hours).
                            if (sleepEdit) {
                                BasicTextField(
                                    value = sleepText,
                                    onValueChange = { sleepText = it.filter { c -> c.isDigit() }.take(3) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = {
                                        // Typing SETS the timer (owner's phone test,
                                        // 2026-12-04: with the old gate the typed
                                        // minutes only counted when Custom was
                                        // already running, so typing alone set
                                        // nothing). Done now starts the custom
                                        // timer with the typed minutes, the way
                                        // every other player's custom field does.
                                        sleepText.toIntOrNull()?.let { v ->
                                            sleepCustomMins = v.coerceIn(5, 240)
                                            PlaybackHost.sleepMins = sleepCustomMins
                                            PlaybackHost.sleepDeadline = System.currentTimeMillis() + sleepCustomMins * 60000L
                                            PlaybackHost.sleepAtEnd = false
                                        }
                                        sleepEdit = false
                                    }),
                                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                    modifier = Modifier.padding(start = 10.dp).width(56.dp)
                                        .clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
                                        .padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                            } else {
                                Text(
                                    "$sleepCustomMins min", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 10.dp).clickable { sleepText = sleepCustomMins.toString(); sleepEdit = true },
                                )
                            }
                        }
                        SheetRadioRow(
                            if (type == "tv") "At the end of this episode" else "At the end of this movie",
                            PlaybackHost.sleepAtEnd,
                        ) {
                            PlaybackHost.sleepAtEnd = true; PlaybackHost.sleepDeadline = 0L; PlaybackHost.sleepMins = 0
                        }
                    }
                    Sheet.EQ -> {
                        SheetPageTitle("Equaliser") { sheet = Sheet.MAIN }
                        val eqNames = remember { PlaybackHost.eqPresetNames() }
                        var bandData by remember { mutableStateOf(PlaybackHost.eqBandData()) }
                        // Probe again every time the page opens (owner, fix round 3):
                        // a probe taken once while the player was not ready yet used
                        // to leave the Custom row missing for the whole visit.
                        LaunchedEffect(sheet) { bandData = PlaybackHost.eqBandData() }
                        var levels by remember(bandData) { mutableStateOf(bandData?.levels ?: emptyList()) }
                        SheetRadioRow("Off", Settings.eqPreset == -1) { Settings.updateEqPreset(-1) }
                        eqNames.forEachIndexed { i, name ->
                            SheetRadioRow(name, Settings.eqPreset == i) { Settings.updateEqPreset(i) }
                        }
                        val bd = bandData
                        if (bd != null) {
                            SheetRadioRow("Custom", Settings.eqPreset == -2) {
                                PlaybackHost.activateCustom()
                                levels = PlaybackHost.eqBandData()?.levels ?: levels
                            }
                            if (Settings.eqPreset == -2) {
                                Spacer(Modifier.height(4.dp))
                                // The mix as vertical faders (owner, fix round 3):
                                // a row of tall sliders you pull with a thumb, the way
                                // a mixer's channel strip works — the horizontal rows
                                // read as a list, not as an instrument.
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    bd.freqsHz.forEachIndexed { b, hz ->
                                        EqFader(
                                            label = eqFreqLabel(hz),
                                            levelMb = levels.getOrElse(b) { 0 },
                                            minMb = bd.minMb, maxMb = bd.maxMb,
                                        ) { v ->
                                            val next = levels.toMutableList()
                                            while (next.size <= b) next.add(0)
                                            next[b] = v
                                            levels = next
                                            PlaybackHost.setCustomBand(b, v, next)
                                        }
                                    }
                                }
                                Text(
                                    "Your own mix, kept for every film. Pick a preset above to go back to one.",
                                    color = MhTextSecondary, fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                        }
                        if (eqNames.isEmpty() && bandData == null) {
                            Text(
                                "This phone is not offering its equaliser right now. The film plays as it is.",
                                color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                    Sheet.SERVERS -> {
                        SheetPageTitle("Servers") { sheet = Sheet.MAIN }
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
                        SheetPageTitle("Quality") { sheet = Sheet.MAIN }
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
                        SheetPageTitle("Audio") { sheet = Sheet.MAIN }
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
                                            editionLanguage(row.label)?.let { playingEdition = it }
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
                                                tapChosenUrl = target.url
                                                editionLanguage(row.label)?.let { playingEdition = it }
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
                                                        singleSubject = true,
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
                                                    tapChosenUrl = best.url
                                                    editionLanguage(row.label)?.let { playingEdition = it }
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
                        SheetPageTitle("Playback speed") { sheet = Sheet.MAIN }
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
                        SheetPageTitle("Subtitles") { sheet = Sheet.MAIN }
                        // The languages ARE the page (owner, fix round 3): they lead,
                        // and "Off" is the list's own first row — not a separate block
                        // floating above everything. The things you DO or GO TO
                        // (Appearance, download, add) sit below the list, where
                        // utility rows belong.
                        SheetSectionLabel("Languages")
                        SheetRow("Off", subIndex < 0) { subIndex = -1; Settings.updateSubtitlePick("Off"); SubtitleTitlePicks.put(context, picksKey, SubtitleTitlePicks.OFF); sheet = Sheet.NONE }
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(subs.size) { i ->
                                SheetRow("${subtitleLanguageName(subs[i].language)} · ${subs[i].label.take(34)}", i == subIndex) {
                                    subIndex = i; Settings.updateSubtitlePick(langBase(subs[i].language)); SubtitleTitlePicks.put(context, picksKey, subs[i].url); sheet = Sheet.NONE
                                }
                            }
                        }
                        if (subs.isEmpty()) {
                            Text("No subtitles found for this title", color = MhTextSecondary, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
                        }
                        // A file from the viewer's own phone can be taken back off the
                        // title (fix round 5): the row, the shelf entry and the file
                        // itself all go, and the captions turn off with it.
                        subs.getOrNull(subIndex)?.takeIf { it.url.contains("/ownsubs/") }?.let { own ->
                            SheetRow("Remove this subtitle file", false) {
                                val at = subIndex
                                SubtitlePicks.remove(context, picksKey, own.url)
                                runCatching { java.io.File(java.net.URI(own.url)).delete() }
                                subs = subs.filter { it.url != own.url }
                                // File pairings are by list position: everything from the
                                // removed slot on is dropped and re-resolves on next use.
                                subFiles = subFiles.filter { it.first < at }
                                subIndex = -1
                            }
                        }
                        if (subIndex >= 0) {
                            Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Subtitle timing", color = Color.White, fontSize = 14.sp)
                                    Text("+ shows them later, − earlier", color = MhTextSecondary, fontSize = 11.sp)
                                }
                                // The value is its own chip on one line (owner, fix
                                // round 3: the short "s" used to wrap onto a line of
                                // its own when it rode inside the label's text).
                                Box(
                                    Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
                                        .padding(horizontal = 10.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        LocalSubs.delayLabel(subDelayMs).replace(" ", ""),
                                        color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                    )
                                }
                                for ((label, step) in listOf("−0.5s" to -500L, "+0.5s" to 500L)) {
                                    Box(
                                        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF2A2A2A))
                                            .clickable { subDelayMs = (subDelayMs + step).coerceIn(-30_000L, 30_000L) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp)
                                    ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                                }
                                if (subDelayMs != 0L) {
                                    Box(
                                        Modifier.padding(start = 6.dp).clip(RoundedCornerShape(8.dp))
                                            .clickable { subDelayMs = 0L }
                                            .padding(horizontal = 8.dp, vertical = 7.dp)
                                    ) { Text("Reset", color = MhTextSecondary, fontSize = 13.sp) }
                                }
                            }
                        }
                        // Their app keeps a whole caption search behind this list and saves the
                        // file onto the phone; the owner asked for the same on 2026-09-18.
                        // These three DO things or GO somewhere, so they are action rows —
                        // an icon in a ring and a chevron — never plain rows that could be
                        // mistaken for one more language to tick (owner design round, 2026-12-02).
                        Spacer(Modifier.height(10.dp))
                        SheetActionRow("Appearance", "Colour, size and background", { IconEye(18.dp, Color.White) }) {
                            sheet = Sheet.SUBTITLE_STYLE
                        }
                        SheetActionRow("Download subtitle", "Search and save one for this title", { IconDownload(18.dp, Color.White) }) {
                            sheet = Sheet.SUBTITLE_GET
                        }
                        SheetActionRow("Add from phone (.srt, .vtt, .ass)", "Use a subtitle file you already have", { IconPlus(18.dp, Color.White) }) {
                            sheet = Sheet.NONE
                            // Paused first: leaving for the file picker must not float the film
                            // into a PiP window (onUserLeaveHint floats only a playing film).
                            resumeAfterPick = player.playWhenReady
                            player.pause()
                            runCatching { pickSub.launch(arrayOf("*/*")) }.onFailure {
                                resumeAfterPick = false
                                subNote = "No file picker on this phone"
                            }
                        }
                    }
                    Sheet.SUBTITLE_STYLE -> {
                        SheetPageTitle("Appearance") { sheet = Sheet.SUBTITLES }
                        /*
                         * LIVE PREVIEW (owner, 2026-12-02): a stand-in frame, and on it a
                         * caption drawn exactly as the film draws it. Every control on this
                         * page writes Settings the moment it is touched, and Settings is
                         * state — so this line, and the real captions behind the panel,
                         * change while the viewer is still deciding. Nothing here is a
                         * draft that needs an Apply button.
                         */
                        val style = cueStyle()
                        Box(
                            Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0xFF20303F), Color(0xFF07090C))
                                    )
                                ),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (style.window != null) {
                                Box(Modifier.fillMaxWidth().height(30.dp).background(style.window))
                            }
                            Text(
                                "This is how your subtitles look",
                                color = style.color,
                                fontSize = fullscreenCueSp(Settings.subtitleSize).sp,
                                fontFamily = cueFontFamilyResolved(style.font),
                                fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                                style = androidx.compose.ui.text.TextStyle(shadow = edgeShadow(style.edge, style.edgeColor)),
                                modifier = Modifier.padding(bottom = 12.dp)
                                    .then(
                                        if (style.bg) Modifier.clip(RoundedCornerShape(4.dp))
                                            .background(style.bgColor)
                                        else Modifier
                                    )
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                        // The list sections fold (owner, 2026-12-04): Size, Edge
                        // style and Font are five-to-six rows each, always listed,
                        // and together they buried the page's everyday controls.
                        // Each is now one header row carrying its current value;
                        // the options open in place and fold away on a pick.
                        var sizeOpen by remember { mutableStateOf(false) }
                        var edgeOpen by remember { mutableStateOf(false) }
                        var fontOpen by remember { mutableStateOf(false) }
                        FoldHeader("Size", Settings.subtitleSize, sizeOpen) { sizeOpen = !sizeOpen }
                        if (sizeOpen) {
                            for (s in listOf("Smallest", "Small", "Medium", "Large", "Largest")) {
                                SheetRow(s, Settings.subtitleSize == s) { Settings.updateSubtitleSize(s); sizeOpen = false }
                            }
                        }
                        SheetSectionLabel("Colour")
                        ColourPickGroup(Settings.subtitleColor, defaultValue = "White", wheel = true) { Settings.updateSubtitleColor(it) }
                        SheetSectionLabel("Background and weight")
                        SheetToggleRow("Background box", Settings.subtitleBg) {
                            Settings.updateSubtitleBg(!Settings.subtitleBg)
                        }
                        SheetToggleRow("Bold text", Settings.subtitleBold) {
                            Settings.updateSubtitleBold(!Settings.subtitleBold)
                        }
                        SheetSectionLabel("Background colour")
                        if (Settings.subtitleBg) {
                            ColourPickGroup(Settings.subtitleBgColor, defaultValue = "#000000", wheel = true) { Settings.updateSubtitleBgColor(it) }
                        } else {
                            Text(
                                "Turn the background box on to colour it",
                                color = MhTextSecondary, fontSize = 12.sp,
                                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                            )
                        }
                        SheetSectionLabel("Window colour")
                        val winNone = Settings.subtitleWindowColor == "None"
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.clip(RoundedCornerShape(50))
                                    .background(if (winNone) MbAccent.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.08f))
                                    .clickable { Settings.updateSubtitleWindowColor("None") }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) { Text("None", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                            if (winNone) {
                                Spacer(Modifier.width(10.dp))
                                Text("No band behind the captions", color = MhTextSecondary, fontSize = 12.sp)
                            }
                        }
                        // The picker is ALWAYS here now (owner, fix round 3: it used to
                        // vanish the moment "None" was picked, and "None" was the only
                        // chip on the page — there was no way back to a colour at all).
                        // Picking a swatch leaves "None" by itself; the chip above is
                        // the way back.
                        ColourPickGroup(Settings.subtitleWindowColor, defaultValue = "None", wheel = true) { Settings.updateSubtitleWindowColor(it) }
                        FoldHeader("Edge style", Settings.subtitleEdge, edgeOpen) { edgeOpen = !edgeOpen }
                        if (edgeOpen) {
                            for (e in listOf("None", "Outline", "Drop shadow", "Raised", "Depressed", "Glow")) {
                                SheetRow(e, Settings.subtitleEdge == e) { Settings.updateSubtitleEdge(e); edgeOpen = false }
                            }
                        }
                        SheetSectionLabel("Edge colour")
                        if (Settings.subtitleEdge == "None") {
                            Text(
                                "Pick an edge style above to colour it",
                                color = MhTextSecondary, fontSize = 12.sp,
                                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                            )
                        } else {
                            ColourPickGroup(Settings.subtitleEdgeColor, defaultValue = "#000000", wheel = true) { Settings.updateSubtitleEdgeColor(it) }
                        }
                        SheetSectionLabel("Position")
                        // A slider, like the progress bar (owner, fix round 4):
                        // the three fixed steps could not put the captions
                        // where a viewer actually wanted them. The captions
                        // behind the panel and the preview above move as it
                        // drags — the style is read live everywhere.
                        val posPct = Settings.subtitlePositionPct
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Slider(
                                value = posPct.toFloat(),
                                onValueChange = { Settings.updateSubtitlePositionPct(it.toInt()) },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = MbAccent,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                when {
                                    posPct <= 0 -> "Bottom"
                                    posPct >= 100 -> "Top"
                                    else -> posPct.toString() + "%"
                                },
                                color = Color.White, fontSize = 12.sp, modifier = Modifier.width(44.dp),
                            )
                        }
                        FoldHeader("Font", Settings.subtitleFont, fontOpen) { fontOpen = !fontOpen }
                        if (fontOpen) {
                            for (f in listOf("Default", "Sans", "Serif", "Monospace")) {
                                SheetRow(f, Settings.subtitleFont == f) { Settings.updateSubtitleFont(f); fontOpen = false }
                            }
                            // The viewer's own font (fix round 5): once a file is kept it
                            // is a fifth face in this list, kept for every film until it
                            // is removed — the same rule as every other row here.
                            val hasCustomFont = remember(Settings.customFontStamp) { CustomFont.file(context) != null }
                            if (hasCustomFont) {
                                SheetRow("Custom", Settings.subtitleFont == "Custom") { Settings.updateSubtitleFont("Custom"); fontOpen = false }
                            }
                            SheetRow(if (hasCustomFont) "Replace custom font (.ttf, .otf)" else "Add custom font (.ttf, .otf)", false) {
                                sheet = Sheet.NONE
                                resumeAfterFontPick = player.playWhenReady
                                player.pause()
                                runCatching { pickFont.launch(arrayOf("*/*")) }.onFailure {
                                    resumeAfterFontPick = false
                                    flash = "No file picker on this phone"
                                    flashSide = 0
                                    flashSeq += 1
                                }
                            }
                            if (hasCustomFont) {
                                SheetRow("Remove custom font", false) {
                                    CustomFont.clear(context)
                                    if (Settings.subtitleFont == "Custom") Settings.updateSubtitleFont("Default")
                                    Settings.bumpCustomFontStamp()
                                }
                            }
                        }
                        SheetSectionLabel("Opacity")
                        OpacitySlider("Text", Settings.subtitleTextOpacity) { Settings.updateSubtitleTextOpacity(it) }
                        OpacitySlider("Background", Settings.subtitleBgOpacity) { Settings.updateSubtitleBgOpacity(it) }
                        OpacitySlider("Window", Settings.subtitleWindowOpacity) { Settings.updateSubtitleWindowOpacity(it) }
                        Text(
                            "Kept for every film, on the big picture and the small one alike.",
                            color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .clickable { Settings.resetSubtitleStyle() }
                                .padding(horizontal = 6.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text("Reset all subtitle styling", color = MbAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Sheet.SUBTITLE_GET -> {
                        // Their app searches the moment the page opens and again on every chip.
                        val want = subQuery.trim() + "|" + subLang.code + "|" + subSearchSeq
                        LaunchedEffect(want) {
                            val q = subQuery.trim()
                            if (q.isBlank() || want == subAsked) return@LaunchedEffect
                            subAsked = want
                            subSearching = true
                            subFindNote = null
                            subFound = emptyList()
                            var finished = false
                            try {
                                val hits = OpenSubs.search(q, subLang, season, episode)
                                var found = hits.map { OpenSubs.track(it) }
                                if (found.isEmpty()) {
                                    // Nothing there: our own caption library, same language, as before.
                                    found = runCatching { findSubtitlesByName(subtitleQueryFor(q), season, episode) }
                                        .getOrNull().orEmpty()
                                        .filter { langBase(it.language) == langBase(subLang.code.removePrefix("in_")) }
                                }
                                subFound = found
                                finished = true
                            } finally {
                                subSearching = false
                                // Closed or re-asked half-way: forget this search, so the
                                // next opening asks again instead of showing an empty list.
                                if (!finished) subAsked = ""
                            }
                        }
                        val finderRows = subFound.map { t ->
                            SubtitleRow(
                                track = t,
                                playing = subIndex >= 0 && subs.getOrNull(subIndex)?.url == t.url,
                                done = subDone.contains(t.url),
                                loading = subLoading == t.url,
                            )
                        }
                        SubtitleFinderPanel(
                            query = subQuery,
                            onQuery = { subQuery = it },
                            onSearch = { subSearchSeq += 1 },
                            searching = subSearching,
                            langs = OpenSubs.LANGS,
                            lang = subLang.code,
                            onLang = { subLang = it },
                            rows = finderRows,
                            note = subFindNote,
                            onRow = { row ->
                                val t = row.track
                                if (subLoading == null) scope.launch {
                                    subLoading = t.url
                                    subFindNote = null
                                    SubtitleCache.retry(t)
                                    val uri = runCatching { SubtitleCache.ensure(context, t) }.getOrNull()
                                    subLoading = null
                                    if (uri == null) {
                                        subFindNote = if (OpenSubs.quotaHit)
                                            "This file is not available right now. Please pick another one."
                                        else "This file could not be downloaded. Please pick another one."
                                        return@launch
                                    }
                                    // Added to the title's own list first, with its file already
                                    // on disk, so switching it on is a track selection and the
                                    // film does not reload.
                                    val merged = if (subs.any { it.url == t.url }) subs else subs + t
                                    val at = merged.indexOfFirst { it.url == t.url }
                                    subs = merged
                                    subFiles = (subFiles + (at to uri)).distinctBy { it.first }
                                    subIndex = at
                                    subDone = subDone + t.url
                                    if (OpenSubs.isOurs(t.url)) SubtitlePicks.add(context, picksKey, t)
                                    flash = "Subtitle on"
                                    flashSide = 0
                                    flashSeq += 1
                                    sheet = Sheet.NONE
                                }
                            },
                            onBack = { sheet = Sheet.SUBTITLES },
                        )
                    }
                    Sheet.EPISODES -> {
                        SheetPageTitle("Episodes") { sheet = Sheet.MAIN }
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
            // 2026-11-03: leaving the full screen mid-tour counts as seen (it used to start again on every film).
            androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Settings.markCoachDone() } }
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
internal fun Pill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.padding(start = 7.dp)
            .clip(RoundedCornerShape(50))
            .background(MbChipOff.copy(alpha = 0.92f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A player door with no capsule around it (owner, fix round 3): a small glyph and
 * the current value as plain text — the value is the information; the filled pill
 * was weight the picture did not need. The tap area stays a full row height.
 */
@Composable
internal fun FlatAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier.padding(start = 2.dp)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/**
 * A sheet, drawn the way their “Select language” and “4 seasons” sheets are drawn (his
 * screenshots, 2026-09-18): a lifted surface, the name on the left, a close cross on the
 * right, a hairline under it, and full-width rows below. Sideways it rises from the right
 * instead of the bottom, because that is the edge a landscape hand reaches.
 */
@Composable
internal fun SheetPanel(onClose: () -> Unit, deep: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    /*
     * SEE-THROUGH, LIKE THEIRS (owner, 2026-09-29)
     * -------------------------------------------------------------------------------
     * *“এগুলো চালু করলে এর ব্যাকগ্রাউন্ডের কারনে ভিডিওর অর্ধেকটার মতো ব্লক করে রাখে … Moviebox এর
     * মতো Transparent সিস্টেমে দেখানো যায় না”* — with their screenshot. Measured on it: no
     * scrim over the picture at all, a panel on the right whose dark is about half-opaque
     * (the film reads clearly through it), plain white rows with no cards, and the one that
     * is on marked by colour and a tick. This used to lay a 55% black scrim over the WHOLE
     * film and an opaque grey slab on top of that. (Tapping the picture closed it in
     * that round; since the owner's 2026-12-03 word the picture keeps its controls
     * alive beside the panel instead — see the mount in PlayerScreen.)
     */
    // No tap-catcher beside the panel (owner, 2026-12-03): the picture at the left
    // keeps its own controls alive while the panel is open, so touches outside the
    // panel belong to the player. The panel closes from its own header cross, its
    // back arrows, the gear, or the system Back.
    Box(Modifier.fillMaxSize()) {
        // A phone held sideways gives the panel about 360 dp of height, and a full speed or
        // audio list is taller than that. Without this the last row and the line explaining
        // the sheet were simply cut off with no way to reach them, so the panel scrolls.
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(340.dp)
                .background(
                    // Two surface levels (owner, fix round 3: the panel must not
                    // read as the same black as the screen itself): the main page
                    // sits on one surface, a page INSIDE an option on a step
                    // lighter one — the option one kind, its inside another.
                    if (deep) Brush.horizontalGradient(
                        0f to Color(0xFF23252C).copy(alpha = 0.97f),
                        1f to Color(0xFF23252C),
                    ) else Brush.horizontalGradient(
                        0f to Color(0xFF1B1D21).copy(alpha = 0.97f),
                        1f to Color(0xFF1B1D21),
                    )
                )
                .drawBehind {
                    // A hairline at the panel's own left edge, so panel and
                    // picture separate cleanly even over a dark frame.
                    drawRect(
                        Color.White.copy(alpha = 0.10f),
                        size = androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height),
                    )
                }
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

/**
 * A sub-page's title: a back arrow, the name, the hairline (owner design round,
 * 2026-12-02). Pages inside a sheet step back one level, the way folders do —
 * the arrow here and the system Back button land in the same place.
 */
@Composable
internal fun SheetPageTitle(t: String, onBack: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(28.dp).clip(CircleShape).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { IconBack(17.dp) }
            Spacer(Modifier.width(8.dp))
            Text(t, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
    }
}

/**
 * An ACTION row of a sheet (owner design round, 2026-12-02): it goes somewhere or
 * does something, rather than being one choice among many. An icon in a ring, the
 * label, a one-line hint of what it does, and a chevron — never the plain text and
 * tick of a choice row, so the two can never be mistaken for each other.
 */
@Composable
internal fun SheetActionRow(
    label: String,
    hint: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp, maxLines = 1)
            Text(hint, color = MhTextSecondary, fontSize = 11.sp, maxLines = 1)
        }
        IconChevron(16.dp, MhTextSecondary)
    }
}

/** A small dim heading between groups on a sheet page. */
@Composable
internal fun SheetSectionLabel(t: String) {
    Text(
        t, color = MbAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp),
    )
}

/**
 * A section that folds (owner, 2026-12-04, the panel-wide disclosure rule):
 * the header carries the section's name and its current value, and the
 * options live behind it — the same shape as the Episodes sheet's season
 * dropdown he approved in fix round 4. A section whose whole content is a
 * list of choices (Size, Edge style, Font) folds; a section that is one
 * compact control (a slider, a toggle, a swatch row) stays as it is.
 */
@Composable
internal fun FoldHeader(label: String, value: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onToggle() }
            .padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MbAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 12.sp)
        Spacer(Modifier.width(8.dp))
        Text(if (open) "⌃" else "⌄", color = MhTextSecondary, fontSize = 13.sp)
    }
}

/** One radio row of a sheet page: the label, and a check in the brand red when picked. */
@Composable
internal fun SheetRadioRow(label: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (chosen) MbAccent.copy(alpha = 0.16f) else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (chosen) Color.White else Color.White.copy(alpha = 0.75f),
            fontSize = 14.sp,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (chosen) IconCheck(18.dp, MhRed)
    }
}

/** An on/off row: the label, and a pill switch in the accent when on. */
@Composable
internal fun SheetToggleRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label, color = Color.White.copy(alpha = 0.92f), fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.width(42.dp).height(24.dp).clip(RoundedCornerShape(12.dp))
                .background(if (on) MbAccent else Color.White.copy(alpha = 0.18f))
                .padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** One colour of the Appearance page: a filled disc, ringed in the accent while it is the pick. */
@Composable
private fun Swatch(color: Color, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(32.dp).clip(CircleShape)
            .background(if (on) MbAccent else Color.Transparent)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(color))
    }
}

/** "60 Hz" / "1 kHz" label for one equaliser band's centre frequency. */
internal fun eqFreqLabel(hz: Int): String = when {
    hz >= 1000 -> {
        val whole = hz / 1000
        if (hz % 1000 == 0) "$whole kHz" else "$whole.${hz % 1000 / 100} kHz"
    }
    else -> "$hz Hz"
}

@Composable
private fun EqBandSlider(label: String, levelMb: Int, minMb: Int, maxMb: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.width(52.dp))
        Slider(
            value = levelMb.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(minMb, maxMb)) },
            valueRange = minMb.toFloat()..maxMb.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MbAccent,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f),
            ),
            modifier = Modifier.weight(1f),
        )
        val a = kotlin.math.abs(levelMb)
        Text(
            (if (levelMb > 0) "+" else if (levelMb < 0) "-" else "") +
                if (levelMb == 0) "0 dB" else "${a / 100}.${a % 100 / 10} dB",
            color = Color.White, fontSize = 12.sp,
            textAlign = TextAlign.End, modifier = Modifier.width(52.dp),
        )
    }
}

/**
 * One colour family of the Appearance page (text, background, window): the preset
 * discs, the rainbow wheel for a mix of one's own, and the three channel sliders
 * while a mix is in hand. [current] is a preset name or a "#RRGGBB" hex, the same
 * two shapes the text colour has always been stored in.
 */
@Composable
private fun ColourPickGroup(current: String, defaultValue: String? = null, wheel: Boolean = false, onPick: (String) -> Unit) {
    // "None" is a choice, not a colour to mix: it must never open the RGB
    // sliders (the Window page's old trap — see the page itself).
    val custom = !SubtitleColors.isPreset(current) && current != "None"
    // The deep machinery stays folded until it is asked for (owner, 2026-12-04):
    // the wheel used to sit open under every colour whether anything custom
    // was set or not, and the Appearance page drowned in it. The wheel now
    // opens when the rainbow swatch is tapped — or is already open when the
    // colour is a mix of the viewer's own — and folds away again the moment a
    // preset or the Default is picked. The RGB sliders and hex field already
    // lived by the same rule (they show only for a custom colour).
    var wheelOpen by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for ((name, _) in SubtitleColors.PRESETS) {
            val (r, g, b) = SubtitleColors.rgbOf(name)
            Swatch(Color(r, g, b), current == name) { wheelOpen = false; onPick(name) }
            Spacer(Modifier.width(10.dp))
        }
        // The viewer's own mix: a wheel of hues. Tapping it keeps the colour
        // already on screen as the starting mix, so going custom never jumps
        // the captions to some other colour first.
        val (cr, cg, cb) = SubtitleColors.rgbOf(current)
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .background(if (custom) MbAccent else Color.Transparent)
                .clickable { wheelOpen = true; if (!custom) onPick(SubtitleColors.hexOf(cr, cg, cb)) },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(26.dp).clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            listOf(
                                Color.Red, Color.Yellow, Color.Green,
                                Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(11.dp).clip(CircleShape).background(Color(cr, cg, cb)))
            }
        }
    }
    if (wheel && (custom || wheelOpen)) {
        ColourWheel(current, onPick)
    }
    if (custom) {
        val (r, g, b) = SubtitleColors.rgbOf(current)
        ColourSlider("R", r) { onPick(SubtitleColors.hexOf(it, g, b)) }
        ColourSlider("G", g) { onPick(SubtitleColors.hexOf(r, it, b)) }
        ColourSlider("B", b) { onPick(SubtitleColors.hexOf(r, g, it)) }
        // Type the hex straight in (owner, fix round 3): #RRGGBB, applied on Done.
        var hexText by remember(current) { mutableStateOf(SubtitleColors.hexOf(r, g, b)) }
        BasicTextField(
            value = hexText,
            onValueChange = { hexText = it.take(7) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                val v = hexText.trim().uppercase()
                if (v.matches(Regex("#[0-9A-F]{6}"))) onPick(v)
                else hexText = SubtitleColors.hexOf(r, g, b)
            }),
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0xFF2A2A2A))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
    if (defaultValue != null && current != defaultValue) {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp, top = 6.dp)) {
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f))
                    .clickable { wheelOpen = false; onPick(defaultValue) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) { Text("Default", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

/**
 * The colour wheel (owner, fix round 3; pointer rebuilt in fix round 4): a
 * disc of hues with white at its heart, dragged with a thumb (and a brightness
 * slider under it). The angle around the centre is the hue, the distance out
 * is the saturation — the marker sits exactly where the finger is, the way a
 * real colour picker behaves.
 *
 * Round 3's wheel could not be dragged: its gesture block was keyed on the
 * current colour, so the first move of a drag changed the colour, which
 * restarted the gesture block and killed the drag it was in the middle of —
 * only taps ever landed. The gesture now keys on nothing, keeps its own HSV,
 * and consumes every move, so the sheet behind it does not scroll away
 * mid-pick either.
 */
@Composable
private fun ColourWheel(current: String, onPick: (String) -> Unit) {
    val (r, g, b) = SubtitleColors.rgbOf(current)
    val hsv = remember { FloatArray(3).also { android.graphics.Color.RGBToHSV(r, g, b, it) } }
    var dragging by remember { mutableStateOf(false) }
    // Picks made elsewhere (a preset, the RGB sliders) move the wheel too —
    // but never mid-drag, when the finger is the truth.
    SideEffect { if (!dragging) android.graphics.Color.RGBToHSV(r, g, b, hsv) }
    fun pick() {
        val c = android.graphics.Color.HSVToColor(hsv)
        onPick(SubtitleColors.hexOf(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(150.dp).clip(CircleShape)
                .nestedScroll(remember {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource) = available
                    }
                })
                .background(
                    Brush.sweepGradient(
                        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    )
                )
                .background(Brush.radialGradient(listOf(Color.White, Color.Transparent)))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        dragging = true
                        fun apply(pos: androidx.compose.ui.geometry.Offset) {
                            val dx = pos.x - size.width / 2f
                            val dy = pos.y - size.height / 2f
                            var deg = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (deg < 0) deg += 360f
                            hsv[0] = deg
                            hsv[1] = (kotlin.math.sqrt(dx * dx + dy * dy) / (size.width / 2f)).coerceIn(0f, 1f)
                            pick()
                        }
                        apply(down.position)
                        down.consume()
                        drag(down.id) { change ->
                            apply(change.position)
                            change.consume()
                        }
                        dragging = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // The marker sits on the picked point: its angle is the hue, its
            // distance from the centre the saturation.
            val rad = Math.toRadians(hsv[0].toDouble())
            val dist = (hsv[1] * 67).dp
            Box(
                Modifier.offset((kotlin.math.cos(rad) * dist.value).dp, (kotlin.math.sin(rad) * dist.value).dp)
                    .size(16.dp).clip(CircleShape)
                    .background(Color(r, g, b))
                    .border(2.dp, Color.White, CircleShape)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Brightness", color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.width(72.dp))
            Slider(
                value = hsv[2],
                onValueChange = { v ->
                    hsv[2] = v
                    pick()
                },
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MbAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f),
                ),
                modifier = Modifier.weight(1f),
            )
            Text("${(hsv[2] * 100).toInt()}%", color = MhTextSecondary, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
        }
    }
}

/**
 * One equaliser band as a vertical fader (owner, fix round 3): a tall slider
 * pulled with a thumb, the frequency under it and the gain above it.
 */
@Composable
internal fun EqFader(label: String, levelMb: Int, minMb: Int, maxMb: Int, onChange: (Int) -> Unit) {
    val db = levelMb / 100
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (db > 0) "+$db dB" else "$db dB",
            color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(48.dp, 120.dp), contentAlignment = Alignment.Center) {
            Slider(
                value = levelMb.toFloat(),
                onValueChange = { onChange(it.toInt().coerceIn(minMb, maxMb)) },
                valueRange = minMb.toFloat()..maxMb.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MbAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.rotate(-90f).width(120.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = MhTextSecondary, fontSize = 11.sp)
    }
}

/** One opacity of the Appearance page: a name, a slider, the percent it stands at. */
@Composable
private fun OpacitySlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.92f), fontSize = 13.sp, modifier = Modifier.width(86.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MbAccent,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
            modifier = Modifier.weight(1f),
        )
        Text("$value%", color = MhTextSecondary, fontSize = 12.sp, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
    }
}

/** One channel of the custom colour mix: a letter, a slider, the number. */
@Composable
private fun ColourSlider(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.width(16.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = MbAccent,
                inactiveTrackColor = Color.White.copy(alpha = 0.18f),
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            value.toString(), color = Color.White, fontSize = 12.sp,
            textAlign = TextAlign.End, modifier = Modifier.width(28.dp),
        )
    }
}

/** One row of a sheet: plain text on the see-through panel; the one that is on in our red, ticked. */
@Composable
internal fun SheetRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(if (on) MbAccent.copy(alpha = 0.16f) else Color.Transparent)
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
                    color = Color.Black.copy(alpha = frame.badgeAlpha * frame.fade),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 26.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.92f * frame.badgeAlpha * frame.fade))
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
                            .clip(CircleShape).background(if (i == step) Color.White else Color(0xFF4A4A4A))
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
