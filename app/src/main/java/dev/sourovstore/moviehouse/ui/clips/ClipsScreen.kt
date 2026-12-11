package dev.sourovstore.moviehouse.ui.clips

import android.content.Intent
import android.view.SurfaceView
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.offline.DownloadRequest
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MbRegion
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlayerBufferBudget
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconDownload
import dev.sourovstore.moviehouse.ui.common.IconHeart
import dev.sourovstore.moviehouse.ui.common.PauseWhenAway
import dev.sourovstore.moviehouse.ui.common.rememberResumed
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconShare
import dev.sourovstore.moviehouse.ui.player.AudioLabels
import dev.sourovstore.moviehouse.ui.player.ScrubBar
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhPage
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.animateScrollBy

/**
 * Clips: the short vertical films, as their own full player.
 * =============================================================================
 * The owner asked for this with a screenshot of Netflix's own Clips tab, and then, on
 * 2026-09-16, held it against the original short-video player feature by feature. What
 * that player really offers was measured live the same day, against his own examples:
 *
 *  - `video.addressList` carries every rung the clip is published in — Delivery King
 *    EP1: 1080/720/480/360 — and the old feed read only the single default file, so
 *    there was no quality choice at all;
 *  - a dubbed short is its own subject, named in `dubs` (Where is Home [Kannada] lists
 *    `Original Audio` and `Bengali dub → 1011335773633364112`), so an audio switch is a
 *    jump to the sibling subject's same episode;
 *  - each feed row carries its own share `link`.
 *
 * So this screen is a player, not just a feed: tap to pause, a draggable progress line,
 * quality, audio, speed, share, download, an episode picker — and the picture held to its
 * own measured shape, never stretched (the old raw SurfaceView let a 1:1 short fill a
 * 9:16 screen, which is the owner's “ভিডিও লাম্বাটে করে দেওয়া হয়েছে”).
 *
 * Ordering is [ClipTaste]: a shuffle for a viewer nothing is known about, then the genres
 * they actually watch through come first. One ExoPlayer follows the current page —
 * a player per page runs a phone out of decoders within a dozen swipes.
 */
/**
 * HOW LONG A THING CAN BE AND STILL BE A CLIP
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আর এখন এগুলো কোন ধরনের শর্টস হলো এতো সময়ের কেনো?”*
 *
 * Measured on their own feed the same day: a short-drama episode runs about three minutes
 * (`Where is Home [Bengali]` EP01 = 3:10), and their whole short catalogue is built of
 * episodes of that order. What he caught in ours was `Summer Love Letter` Episode 1 at
 * 1:56:16 — a subject filed under their short-drama type whose “episode” is a feature film.
 *
 * Fifteen minutes is the line: four times the longest ordinary short-drama episode measured,
 * so nothing genuine is thrown out of the feed, and far below anything that is really a film.
 * A length of 0 means the feed did not publish one, and then the file's own clock decides
 * once it is known (see the reader in ClipsScreen).
 */
const val CLIP_MAX_SECONDS: Int = 15 * 60

/**
 * True when this length belongs in the ordinary player rather than in the swipe feed.
 *
 * The owner re-opened this on 2026-09-20: *"শর্টস এখনো চলে না … ১.২.৪ এ যে ভাবে চলত ঠিক সেই
 * ভাবে ফিরিয়ে আনুন"*. The feed no longer applies this line — a title now enters with the
 * clip their own feed gives it, so the four Bangladeshi subjects whose only file runs past
 * fifteen minutes are no longer thrown out. Kept as a named rule because the owner has not
 * yet said whether those long files should stay in the shelf (asked 2026-09-20), and the
 * player's own readout still uses it to decide when a file is a film rather than a short.
 */
fun clipTooLong(seconds: Int): Boolean = seconds > CLIP_MAX_SECONDS

/**
 * WHY A SPINNER MUST NEVER BE THE ANSWER
 * =============================================================================
 * THE OWNER, 2026-09-18: *“এবার আবার কোনো শর্টস চলেই না বলতে খালি লোডিং নেয় যা সত্যিই
 * হাস্যকর”* — and he is right to laugh at it. This screen had exactly one way of saying
 * anything at all: a red ring, for ever, whenever the feed ended up empty. Every reason it
 * can end up empty led to the same ring, so the screen told him nothing and told me nothing.
 *
 * Measured from here the same evening, against their own library: their short section holds
 * seven subjects for Bangladesh, of which three carry real short episodes (130 s, 146 s,
 * 59 s) and four carry a single file 35 to 115 minutes long — and the 15-minute line added in
 * 1.2.8 throws those four away, correctly. So a page of their catalogue CAN be all-long, and
 * when it is, the old loop spent its whole budget on it and left the feed empty with no word
 * about why.
 *
 * From now on the screen says which of the four things happened, offers Retry, and the same
 * line is posted to our gateway ([MovieBoxClient.noteClips]) so the next report is evidence
 * rather than a guess.
 */
enum class ClipsTrouble { NONE, OFFLINE, FAMILY_MODE, NO_SHORTS }

/**
 * Pure, so it is tested rather than believed: which of the four states the feed is in.
 *
 * @param answered whether the origin's shorts section answered at all
 * @param subjects how many titles the walk produced (after Family Mode filtered)
 * @param filteredByFamily how many titles Family Mode removed
 * @param kept how many clips ended up in the feed
 */
fun clipsTrouble(
    answered: Boolean,
    subjects: Int,
    filteredByFamily: Int,
    kept: Int,
): ClipsTrouble = when {
    kept > 0 -> ClipsTrouble.NONE
    !answered -> ClipsTrouble.OFFLINE
    subjects == 0 && filteredByFamily > 0 -> ClipsTrouble.FAMILY_MODE
    else -> ClipsTrouble.NO_SHORTS
}

/**
 * The rung below the one that will not start, or null when there is nothing lower.
 *
 * A short is published in up to four files (measured 2026-09-18 on their own feed:
 * 360/480/720/1080 for one Bangladeshi episode), and the feed opens the best of them. When
 * that file will not begin at all — a phone on a thin line, a decoder that refuses this
 * profile — waiting is the one thing that must not happen: the viewer sees a black page and
 * calls it loading, which is exactly the owner's report of 2026-09-18. So the feed steps
 * down a rung, and only when there is no rung left does it leave the clip behind.
 */
fun nextClipRung(rungs: List<String>, playing: String?): String? {
    val ladder = rungs.mapNotNull { r -> r.trim().toIntOrNull()?.let { it to r } }
        .sortedByDescending { it.first }
    if (ladder.isEmpty()) return null
    val cur = playing?.trim()?.toIntOrNull() ?: ladder.first().first
    return ladder.firstOrNull { it.first < cur }?.second
}

/** What the viewer reads when the feed has nothing. No guessing, no blame, and a way on. */
fun clipsTroubleLine(trouble: ClipsTrouble): String = when (trouble) {
    ClipsTrouble.NONE -> ""
    ClipsTrouble.OFFLINE -> "Shorts could not be reached. Check the connection and try again."
    ClipsTrouble.FAMILY_MODE -> "Family Mode is on, and it hides every short we could show here."
    ClipsTrouble.NO_SHORTS -> "No short episodes came back this time. Try again."
}

@OptIn(UnstableApi::class)
@Composable
fun ClipsScreen(
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    /**
     * Whether the shell must clear its bottom bar.
     *
     * THIS IS NOW ALWAYS TRUE WHILE CLIPS IS ON SCREEN (owner, 2026-09-16)
     * *“আমি চাই শর্টসে ওই অপশনটা কখনোই আসবেই না কারন সেটার কারনে কেউ যখন Episode,Quality
     * ইত্যাদিগুলো পরিবর্তন করার জন্য ক্লিক করতেছি তখন ভাই নিচের ওই বারটা এসে ঢেকে দিচ্ছে”* —
     * it used to come back on a pause and on every sheet, which is exactly when the sheet it
     * covered was open. A clip owns the whole screen; the way out is the arrow top-left.
     */
    onImmersive: (Boolean) -> Unit = {},
    /** Out of Clips, the way the original does it: an arrow in the top-left corner. */
    onBack: () -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    /*
     * WHERE THE FEED LIVES (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *“কোনো কারনে ভিডিও থেকে বের হয়ে যাওয়া হয় তখন অনেক ক্ষেত্রে … সেই আগের সেই যায়গায় ফিরিয়ে
     * দেওয়া হয় না”* — and Clips was one of those places. Opening a title from a clip unmounts
     * this screen, and `remember` does not survive that (only `rememberSaveable` does, and a
     * feed of parsed clips is not a Bundle). So the whole feed — the titles, the clips, how
     * far in the viewer was — is held in [ClipsMemory], and coming back resumes on the same
     * clip instead of loading a fresh feed from the top.
     */
    var subjects by remember { mutableStateOf(ClipsMemory.subjects) }
    var feed by remember { mutableStateOf(ClipsMemory.feed) }
    var page by remember { mutableIntStateOf(ClipsMemory.page) }
    var more by remember { mutableStateOf(ClipsMemory.more) }
    var nextSubject by remember { mutableIntStateOf(ClipsMemory.nextSubject) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    /*
     * WHAT THE SCREEN KNOWS WHEN IT HAS NOTHING (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * Three counters and a flag, so an empty feed can name its reason instead of spinning:
     * whether their section answered at all, how many titles the walk produced, and how
     * many Family Mode took away. See [clipsTrouble].
     */
    var answered by remember { mutableStateOf(false) }
    var familyHid by remember { mutableIntStateOf(0) }
    var working by remember { mutableStateOf(true) }
    var retries by remember { mutableIntStateOf(0) }
    var featuredDone by remember { mutableStateOf(ClipsMemory.featuredDone) }
    /** Each title's own episode list, as their endpoint gave it, for the picker and the next episode. */
    val episodes = ClipsMemory.episodes
    /** Clips whose next episode has already been queued, so it is queued once and not per loop. */
    val advanced = ClipsMemory.advanced
    /** How many people reacted to a clip, by our own gateway, and which reaction is this phone's. */
    val reactions = remember { mutableStateMapOf<String, Int>() }
    var myReaction by remember { mutableStateOf<String?>(null) }

    // The viewer's picks, per feed item where it matters and once for the session where
    // it does not: quality and speed hold across clips (the way the original does it),
    // the audio edition belongs to the subject it was picked on.
    var qualityPick by remember { mutableStateOf<String?>(null) }  // "720" or null = best
    var speed by remember { mutableFloatStateOf(1f) }
    var paused by remember { mutableStateOf(false) }
    // Whether the file is still filling its buffer, so the page can say so.
    var buffering by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(ClipSheet.NONE) }
    val dubsCache = remember { mutableStateMapOf<String, List<MovieBoxMobile.Dub>>() }
    // Captions, per episode of a subject, asked only when the sheet is opened. The chosen
    // track belongs to the clip on screen; a swipe starts the next clip without captions.
    val capsCache = remember { mutableStateMapOf<String, List<SubtitleTrack>>() }
    var subChoice by remember { mutableStateOf<SubtitleTrack?>(null) }
    var subUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var cueText by remember { mutableStateOf("") }

    /*
     * ONE SOUND AT A TIME (owner, 2026-09-30: *“শর্টস মানে Clips এবংকি অন্যান্য ভিডিওগুলো একই
     * সাথে চালানো যায় মনে হয় তাই না”*). Yes, they could: a film left playing in the floating
     * window went on talking under a clip, because this player never asked Android for audio
     * focus and the film's player (PlaybackHost, which does) was therefore never told to
     * stop. Now this one asks too, the way every media app does — starting a clip pauses
     * the film, and a call or another app pauses the clip — and the film is also paused
     * directly the moment a clip really starts, so it never depends on one mechanism alone.
     */
    val player = remember {
        ExoPlayer.Builder(ctx)
            .setAudioAttributes(
                androidx.media3.common.AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Bytes win over time, sized from this phone's heap — the film
            // players' ceiling (PlayerBufferBudget, 2026-12-11). A clip
            // starts beside a paused film player that keeps its codec and
            // buffer, and the MediaCodec crash rows are native allocation
            // failures under exactly that combined pressure; Media3's
            // default load control knows nothing of this phone's heap.
            // Durations stay Media3's defaults — only the ceiling is ours.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setTargetBufferBytes(PlayerBufferBudget.targetBytes(PlayerBufferBudget.heapMb(ctx)))
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            )
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 1f
            }
    }
    DisposableEffect(Unit) { onDispose { player.release(); onImmersive(false) } }

    /*
     * THE CLIPS PAGE KEEPS THE SCREEN ON WHILE THERE IS SOMETHING TO WATCH (owner, 2026-10-24:
     * *"এখন clips গুলো দেখতে গেলে কিছুক্ষণ পরে স্ক্রিন বন্ধ হয়ে যাচ্ছে … ইউজাররা কি সবসময়
     * স্ক্রিনের উপর ক্লিক করবে নাকি যেনো স্ক্রিন বন্ধ হয়ে না যায় হাস্যকর সিস্টেম"*).
     * -----------------------------------------------------------------------------
     * This page never held FLAG_KEEP_SCREEN_ON: only the big player did ([PlayerScreen]).
     * So a clip running with nobody touching the screen was treated like a still page, and
     * Android put the display to sleep after the system timeout while the sound went on.
     * The same rule the big player lives by applies here: awake while a clip is playing or
     * still filling its buffer, asleep the moment the viewer pauses. No touching needed.
     */
    DisposableEffect(paused, buffering) {
        val window = ctx.findActivityClips()?.window
        val keep = !paused || buffering
        if (keep) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(player) {
        // The picture is drawn on a plain SurfaceView, which renders no text, so the
        // player's cues are read out and drawn by hand — same approach as the big player.
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) dev.sourovstore.moviehouse.ui.player.PlaybackHost.pauseForClip()
            }

            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.joinToString("\n") { it.text?.toString().orEmpty() }.trim()
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    /**
     * The shelves the library is featuring itself — kept, but behind the local feed.
     *
     * These shelves are not country-filtered (measured: their short-drama shelves are
     * Indian, their plain section 96% foreign), so prepending them was exactly what the
     * owner saw on 2026-09-18: *“আমাদের এখনো কিন্তু শর্ট ভিডিওতে অন্য ভাষার শর্টসগুলো আসতেছে”*.
     * The feed now starts with MovieBoxClient.clipsShelf, which walks this viewer's own
     * country first, and these shelves are appended only when that walk has nothing left —
     * so nothing that used to be reachable became unreachable, it just comes later, and
     * inside it the viewer's own language and country come first.
     */
    suspend fun loadFeatured() {
        if (featuredDone) return
        featuredDone = true
        val hits = runCatching { MovieBoxClient.clipsFeatured() }.getOrNull().orEmpty()
        if (hits.isEmpty()) return
        val here = MbRegion.countryName()
        val mine = MbRegion.languageCode()
        val ordered = MbRegion.speakersFirst(
            hits.sortedBy { if (!here.isBlank() && it.country == here) 0 else 1 }, mine,
        ) { it.language }
        val made = MovieBoxCards.cards(
            ordered, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
        )
        val shown = made.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        familyHid += made.size - shown.size
        subjects = subjects + clipsTaste(shown)
    }

    /** Their next page of shorts, ordered for this viewer, adult titles routed away. */
    suspend fun loadSubjects() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.clipsShelf(next) }.getOrNull()
        if (got == null) {
            failed = feed.isEmpty()
        } else {
            answered = true
            val made = MovieBoxCards.cards(
                got.hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
            )
            val shown = made.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            familyHid += made.size - shown.size
            subjects = subjects + clipsTaste(shown)
            page = next
            more = got.hasMore
        }
        loading = false
    }

    /*
     * ONE CLIP PER TITLE, NOT TEN (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *“যেকোনো টাইটেলের ক্ষেত্রেই সেটার ১০ টা পর্যন্ত Episode দেখানোর পরেই অন্য টাইটেলের ভিডিও আসে এটা
     * কোনো সিস্টেম হলো … তাহলে টাইটেলকেই জোড় করে Episode দেখানোর কোনো দরকার আছে বলেন”*
     *
     * He is right, and the old behaviour was mine: the feed appended a title's whole first
     * page — up to ten episodes — before moving on, so ten swipes were spent on one story
     * whether or not the viewer liked it. Now each title enters the feed once, with its
     * first episode. Whoever likes it gets the next episode inserted right behind the one
     * they watched through ([advanceFrom]) and can jump anywhere from the episode sheet;
     * whoever does not, meets a different title on the next swipe.
     */
    /*
     * SIX AT A TIME, AND A BUDGET THAT DOES NOT RUN OUT ON THE LONG ONES
     * -------------------------------------------------------------------------
     * THE OWNER, 2026-09-18: *“কোনো শর্টস চলেই না বলতে খালি লোডিং নেয়”*.
     *
     * The old loop asked their server for one title's episodes, waited, asked for the next,
     * and gave itself eight of those waits in total. Measured against their own catalogue on
     * 2026-09-18: four of Bangladesh's seven short subjects carry a single 35-to-115-minute
     * file, which the 15-minute line correctly refuses — so four of the eight waits could be
     * spent on titles that can never enter the feed, and a page of their catalogue that is
     * all-long emptied the budget and left the ring spinning.
     *
     * Now six titles are asked at once and the budget counts ROUNDS of six, so a first
     * playable short arrives in about one round trip instead of up to eight, and an all-long
     * page costs one round rather than the whole budget.
     */
    /**
     * THE SAME LOOP, OVER A SHELF'S OWN SUBJECTS (owner, 2026-09-20)
     *
     * [fillFeed]'s rule is the one the owner gave for Clips: one clip per title, the title's
     * first episode, and the next title on the next swipe. A shelf seeded from the front page
     * is the same loop over a shorter list — the only difference is that this list is the
     * shelf and not the library.
     */
    suspend fun fillSeeded() {
        var rounds = 0
        while (feed.size < 24 && rounds < 6) {
            rounds++
            if (nextSubject >= subjects.size) return
            val card = subjects[nextSubject]
            nextSubject++
            val id = card.mbId ?: continue
            val clips = runCatching { MovieBoxClient.clipsOf(id) }.getOrNull().orEmpty()
            if (clips.isEmpty()) continue
            episodes[id] = clips
            /*
             * A TITLE ENTERS WITH ITS FIRST FILE THAT IS REALLY A SHORT (owner, 2026-09-21)
             * ============================================================================
             * *“শর্টস অনেক লম্বা লম্বা আসে”* — and measured inside MovieBox's own API from
             * this sandbox the same day, he is right: their short section serves whole
             * films. On the Bangladeshi shelf 4 of 47 files run past fifteen minutes, and
             * the longest is 1.92 hours.
             *
             * The earlier fix removed the cap for the opposite complaint (the feed went
             * short because a title whose ONLY file is long was dropped whole). Both are
             * answered at once here: the title is still kept, and only the FILE is
             * chosen — its first file that fits, not blindly its first. A title whose
             * every file is a film is the one case that still leaves the feed, which is
             * the honest answer: it has no short in it.
             *
             * A length of 0 means their feed published none; the player's own readout
             * decides then, so those are taken rather than lost.
             */
            val short = clips.firstOrNull { it.seconds <= 0 || !clipTooLong(it.seconds) } ?: continue
            feed = feed + ClipItem(card, short)
        }
    }

    suspend fun fillFeed() {
        var rounds = 0
        while (feed.size < 24 && rounds < 6) {
            rounds++
            if (nextSubject >= subjects.size) {
                loadSubjects()
                // Only when their country-filtered pages are exhausted do the library's
                // own featured shelves join the feed — see loadFeatured.
                if (nextSubject >= subjects.size) loadFeatured()
                if (nextSubject >= subjects.size) return
            }
            /*
             * ONE CLIP ASK AT A TIME, WHICH IS HOW 1.2.4 DID IT (owner, 2026-09-20)
             * ==========================================================================
             * *"শর্টস মানে Clips এরও … ১.২.৪ এ যে ভাবে চলত ঠিক সেই ভাবে ফিরিয়ে আনুন"*.
             *
             * This is 1.2.4's own loop, restored line for line. The build that worked asked
             * for one title's clips, waited for them, and moved to the next; the later build
             * asked six at once and, when a handset lost the whole batch, re-asked the same
             * six — six simultaneous asks either way. Measured on the origin the same
             * evening, six at once is fine there, so the phone is the only thing left that
             * can tell the difference, and the owner's own words settle it: ask the way the
             * build that played asked.
             *
             * The length cap is gone from this loop with it. Measured on the Bangladeshi
             * shelf, four of the thirty subjects carry only single files longer than fifteen
             * minutes; under the cap they were dropped and the feed went short. A title now
             * enters the feed with its first clip, whatever length their own feed gives it.
             */
            val card = subjects[nextSubject]
            nextSubject++
            val id = card.mbId ?: continue
            val clips = runCatching { MovieBoxClient.clipsOf(id) }.getOrNull().orEmpty()
            if (clips.isEmpty()) continue
            // Their own page order is the story order; the first is where a stranger starts.
            episodes[id] = clips
            feed = feed + ClipItem(card, clips.first())
        }
    }

    LaunchedEffect(Settings.familyModeEffective, retries) {
        if (feed.isEmpty()) {
            working = true
            // A SHELF'S OWN FEED IS LEFT ALONE (owner, 2026-09-20)
            // ClipsSeed has already put that shelf's subjects in place, and every request
            // below is the library-wide one — so when a shelf is loaded, the seed's subjects
            // are filled directly and nothing wider is asked for. Only the shelf's own
            // subjects are used, and `more` is false, so loadFeatured's library shelves can
            // never be appended behind them.
            if (ClipsSeed.active) {
                fillSeeded()
            } else {
                if (subjects.isEmpty()) loadSubjects()
                fillFeed()
            }
            working = false
            // The one line that turns the next report into evidence: what this handset
            // really got back, kept for a week by our own gateway.
            if (feed.isEmpty()) {
                MovieBoxClient.noteClips(
                    subjects = subjects.size, kept = feed.size, familyHid = familyHid,
                    answered = answered,
                )
            }
        }
    }

    if (feed.isEmpty()) {
        Box(Modifier.fillMaxSize().background(dev.sourovstore.moviehouse.ui.theme.MhPage), Alignment.Center) {
            if (working) {
                CircularProgressIndicator(color = MhRed)
            } else {
                // NEVER A RING WITH NO END (owner, 2026-09-18): the reason, then a way on.
                Column(
                    Modifier.padding(horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (failed) "Shorts could not be reached. Check the connection and try again."
                        else clipsTroubleLine(
                            clipsTrouble(answered, subjects.size, familyHid, feed.size)
                        ),
                        color = Color.White, fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(MhRed)
                            .clickable {
                                failed = false
                                nextSubject = 0
                                featuredDone = false
                                more = true
                                page = 0
                                subjects = emptyList()
                                familyHid = 0
                                retries += 1
                            }
                            .padding(horizontal = 22.dp, vertical = 9.dp),
                    ) { Text("Try again", color = Color.White, fontSize = 13.sp) }
                }
            }
        }
        return
    }

    val pager = rememberPagerState(
        initialPage = ClipsMemory.at.coerceIn(0, (feed.size - 1).coerceAtLeast(0)),
        pageCount = { feed.size },
    )
    LaunchedEffect(pager.currentPage, feed.size) {
        if (pager.currentPage >= feed.size - 4) fillFeed()
    }
    // Everything worth resuming, written back as it changes.
    LaunchedEffect(feed, subjects, page, nextSubject, more, featuredDone) {
        ClipsMemory.subjects = subjects
        ClipsMemory.feed = feed
        ClipsMemory.page = page
        ClipsMemory.nextSubject = nextSubject
        ClipsMemory.more = more
        ClipsMemory.featuredDone = featuredDone
    }
    LaunchedEffect(pager.currentPage) { ClipsMemory.at = pager.currentPage }

    // What is on this page, and which file of it the picks select.
    val current = feed.getOrNull(pager.currentPage)
    val chosenUrl = current?.let { pickUrl(it.clip, qualityPick) }

    // The player follows the page and the picked file. Position survives a quality
    // switch on the same clip; a new clip starts at the top.
    var lastMini by remember { mutableStateOf("") }
    LaunchedEffect(chosenUrl, subUri) {
        val item = current ?: return@LaunchedEffect
        val url = chosenUrl ?: return@LaunchedEffect
        val keep = if (item.clip.miniId == lastMini) player.currentPosition else 0L
        lastMini = item.clip.miniId
        runCatching {
            val mi = MediaItem.Builder().setUri(url).apply {
                val u = subUri
                if (u != null) setSubtitleConfigurations(
                    listOf(
                        MediaItem.SubtitleConfiguration.Builder(u)
                            .setMimeType(MimeTypes.TEXT_VTT)
                            .setLanguage(subChoice?.language?.takeIf { it.isNotBlank() })
                            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                            .build()
                    )
                )
            }.build()
            player.setMediaItem(mi)
            player.prepare()
            if (keep > 0) player.seekTo(keep)
            player.playWhenReady = true
            paused = false
        }
    }
    LaunchedEffect(pager.currentPage) {
        paused = false
        sheet = ClipSheet.NONE
        subChoice = null
        subUri = null
        cueText = ""
        // The editions of this subject, asked once. The menu appears only when they exist.
        val id = current?.clip?.subjectId
        if (id != null && id !in dubsCache) {
            dubsCache[id] = runCatching { MovieBoxClient.dubsOf(id) }.getOrNull().orEmpty()
        }
    }
    /*
     * A FILE THAT WILL NOT OPEN IS NOT A BLACK PAGE
     * -------------------------------------------------------------------------
     * Their clip addresses are signed and they expire (measured 2026-09-18: `Expires=` a
     * week out), and any single file can be gone. Until now that meant the feed sat on a
     * black page with a spinner and the viewer had to guess whether to swipe. Now the dead
     * clip leaves the feed and the next one starts, which is what their own feed does.
     */
    DisposableEffect(player, feed.size) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val at = pager.currentPage
                if (feed.getOrNull(at) == null) return
                feed = feed.filterIndexed { i, _ -> i != at }
                lastMini = ""
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    /*
     * TWELVE SECONDS, THEN A LOWER RUNG, THEN THE NEXT CLIP
     * -------------------------------------------------------------------------
     * THE OWNER, 2026-09-18: *“কোনো শর্টস চলেই না বলতে খালি লোডিং নেয়”*. Whatever the cause of
     * a file that will not begin — a thin line, a refused profile, an address that has
     * expired — the answer is never to sit there. Twelve seconds without a first frame steps
     * down to the rung below ([nextClipRung]); with no rung left the clip leaves the feed and
     * the next one starts.
     */
    LaunchedEffect(chosenUrl, pager.currentPage) {
        val item = current ?: return@LaunchedEffect
        if (chosenUrl == null) return@LaunchedEffect
        delay(12_000)
        if (player.playbackState == Player.STATE_READY || player.currentPosition > 0) {
            return@LaunchedEffect
        }
        val lower = nextClipRung(item.clip.variants.map { it.resolution }, qualityPick)
        if (lower != null) {
            qualityPick = lower
            return@LaunchedEffect
        }
        val at = pager.currentPage
        if (feed.getOrNull(at) != null) {
            feed = feed.filterIndexed { i, _ -> i != at }
            lastMini = ""
        }
    }
    LaunchedEffect(speed, chosenUrl) { player.setPlaybackSpeed(speed) }
    LaunchedEffect(paused) { player.playWhenReady = !paused }
    // Asked for once, and again after any tab change puts this screen back: the shell keeps
    // its bar hidden the whole time Clips is on screen.
    LaunchedEffect(Unit) { onImmersive(true) }
    LaunchedEffect(sheet, pager.currentPage) {
        if (sheet != ClipSheet.SUBS) return@LaunchedEffect
        val c = current?.clip ?: return@LaunchedEffect
        val key = c.subjectId + ":" + c.se + ":" + c.ep
        if (key !in capsCache) {
            capsCache[key] = runCatching { MovieBoxClient.clipCaptions(c.subjectId, c.se, c.ep) }
                .getOrNull().orEmpty()
        }
    }

    // The progress line: read while playing, written by a drag.
    var progress by remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    // How far in and how long: *“এখানে কেনো যেনো শর্টসটা কত সময়ের ইত্যাদি ওইগুলো দেখাচ্ছে না”*
    // (owner, 2026-09-16). Read from the player itself, so it is the real clock of the file
    // that is playing rather than the length the feed claims.
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(0L) }
    val resumed = rememberResumed()
    PauseWhenAway(player)
    LaunchedEffect(chosenUrl, resumed) {
        if (!resumed) return@LaunchedEffect
        while (true) {
            val d = player.duration
            val at = player.currentPosition
            if (d > 0) durMs = d
            if (!scrubbing) {
                posMs = at
                progress = if (d > 0) at.toFloat() / d else 0f
            }
            delay(250)
        }
    }

    /*
     * What teaches the taste is watching, not appearing: a clip counts only once the
     * viewer stayed for most of it (60% of its own stated length, capped sanely).
     */
    LaunchedEffect(pager.currentPage, feed.size) {
        val item = feed.getOrNull(pager.currentPage) ?: return@LaunchedEffect
        val seconds = if (item.clip.seconds > 0) item.clip.seconds else 13
        delay((seconds * 600L).coerceIn(4000L, 45000L))
        ClipTaste.watched(item.card.mbGenres)
        /*
         * Watched through, so this story earned the next swipe: the following episode of the
         * same title is put right behind this one, once. Nobody is made to watch episode two
         * of something they swiped past in three seconds.
         */
        if (advanced.add(item.clip.miniId)) {
            val at = pager.currentPage
            val list = episodes[item.clip.subjectId]
                ?: runCatching { MovieBoxClient.clipsOf(item.clip.subjectId) }.getOrNull()
                    .orEmpty().also { if (it.isNotEmpty()) episodes[item.clip.subjectId] = it }
            val next = list.filter { it.se == item.clip.se && it.ep > item.clip.ep }.minByOrNull { it.ep }
                ?: list.filter { it.se > item.clip.se }.minByOrNull { it.se * 10000 + it.ep }
            if (next != null && feed.none { it.clip.miniId == next.miniId }) {
                val out = feed.toMutableList()
                out.add((at + 1).coerceAtMost(out.size), ClipItem(item.card, next))
                feed = out
            }
        }
    }

    /*
     * The reactions for what is coming: asked for the next stretch of the feed in one call,
     * never one call per swipe. Ours, from our own gateway — the origin has no such API.
     */
    LaunchedEffect(pager.currentPage, feed.size) {
        val window = feed.drop(pager.currentPage).take(20).map { it.clip.miniId }
            .filter { it !in reactions }
        if (window.isEmpty()) return@LaunchedEffect
        val got = runCatching { Api.clipReactions(window) }.getOrNull().orEmpty()
        for (id in window) reactions[id] = got[id]?.get("like") ?: 0
    }
    LaunchedEffect(pager.currentPage) {
        myReaction = current?.clip?.miniId?.let { Settings.clipReaction(it) }
    }

    /*
     * A SHORT HAS A FLOATING WINDOW TOO, AT A SHORT'S OWN SHAPE
     * -------------------------------------------------------------------------
     * THE OWNER, 2026-09-18: *“আমাদের শোর্টসের কোনো PIP নাই এখনো শর্টসের সাইজ অনুযায়ী”* — and
     * he was right twice over: this section runs its own player, so the app never even asked
     * the platform for a window while a short was playing, and the window would have been
     * 16:9 if it had.
     *
     * Registered here as the frontmost player, so the same three buttons the film's window
     * carries (back 10 · play-pause · forward 10) act on this player, and the window is asked
     * for at THIS clip's measured shape — a tall window for a 9:16 short.
     */
    val clipAspect = remember { mutableFloatStateOf(9f / 16f) }
    LaunchedEffect(pager.currentPage, feed.size) {
        val c = feed.getOrNull(pager.currentPage)?.clip ?: return@LaunchedEffect
        if (c.width > 0 && c.height > 0) clipAspect.floatValue = c.width.toFloat() / c.height
    }
    DisposableEffect(player) {
        val controls = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = player.isPlaying || player.playWhenReady
            override val aspect: Float get() = clipAspect.floatValue
            // Through the same flag the tap uses, so the window and the page never disagree
            // about whether this clip is paused.
            override fun playPause() { paused = !paused }
            override fun nudge(ms: Long) {
                runCatching { player.seekTo((player.currentPosition + ms).coerceAtLeast(0L)) }
            }
        }
        Pip.Frontmost.clips = controls
        onDispose { if (Pip.Frontmost.clips === controls) Pip.Frontmost.clips = null }
    }

    // While the app is in the floating window this section draws the clip's picture and
    // nothing else: no rail, no captions, no bar. The platform draws no chrome of its own in
    // there, so anything of ours would be covering a two-inch picture.
    if (Pip.activeFor(LocalContext.current as? android.app.Activity)) {
        Box(Modifier.fillMaxSize().background(dev.sourovstore.moviehouse.ui.theme.MhPage), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { c -> SurfaceView(c) },
                update = { sv ->
                    player.setVideoSurfaceView(sv)
                    player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                },
                modifier = Modifier.fillMaxWidth().aspectRatio(clipAspect.floatValue),
            )
        }
        return
    }

    VerticalPager(state = pager, modifier = Modifier.fillMaxSize().background(dev.sourovstore.moviehouse.ui.theme.MhPage)) { index ->
        val item = feed[index]
        Box(Modifier.fillMaxSize()) {
            // The picture in its own measured shape, centred — never stretched. The feed
            // states each file's width and height; a portrait short fills the phone on
            // its own, a square or landscape one gets bars instead of losing its shape.
            val w = item.clip.width
            val h = item.clip.height
            val frame = if (w > 0 && h > 0) {
                Modifier.align(Alignment.Center).fillMaxWidth().aspectRatio(w.toFloat() / h)
            } else {
                Modifier.matchParentSize()
            }
            if (index == pager.currentPage) {
                AndroidView(
                    factory = { c -> SurfaceView(c) },
                    update = { sv ->
                        player.setVideoSurfaceView(sv)
                        player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                    },
                    modifier = frame,
                )
            } else if (item.clip.cover != null) {
                AsyncImage(
                    model = item.clip.cover,
                    contentDescription = item.card.title,
                    contentScale = ContentScale.Fit,
                    modifier = frame,
                )
            }
            // Tap anywhere: pause and resume, like every short-video player.
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { paused = !paused }
            )
            // Waiting is said out loud, not left as a black page (owner, 2026-09-18).
            if (index == pager.currentPage && !paused && buffering) {
                Box(Modifier.align(Alignment.Center)) {
                    CircularProgressIndicator(
                        color = Color.White, strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            if (paused && index == pager.currentPage) {
                Box(
                    Modifier.align(Alignment.Center).size(64.dp)
                        .background(Color(0x66000000), CircleShape),
                    Alignment.Center,
                ) { IconPlay(size = 30.dp, tint = Color.White) }
            }
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(0.70f to Color.Transparent, 1f to Color(0xCC000000))
                )
            )

            // The right-hand rail: the player's own controls, top to bottom.
            if (index == pager.currentPage) {
                val dubs = dubsCache[item.clip.subjectId].orEmpty()
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = bottomInset + 96.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    /*
                     * The reaction, at the top of the rail where a thumb reaches it.
                     *
                     * *“এখানে যদি Reaction দেওয়ার সিস্টেম থাকতো তাহলে ষোলোকলা পূর্ণ হতো ভাই”* —
                     * so this is a real one: the count is every MovieHouse viewer's, kept by our
                     * own gateway, and the number moves the moment it is tapped rather than
                     * after a round trip. Tapping again takes it back.
                     */
                    val mine = myReaction == "like"
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = 4.dp),
                    ) {
                        Box(
                            Modifier.size(40.dp)
                                .background(Color(0x59000000), CircleShape)
                                .clickable {
                                    val id = item.clip.miniId
                                    val on = !mine
                                    myReaction = if (on) "like" else null
                                    Settings.setClipReaction(id, if (on) "like" else null)
                                    reactions[id] = ((reactions[id] ?: 0) + if (on) 1 else -1)
                                        .coerceAtLeast(0)
                                    scope.launch {
                                        val counts = Api.clipReact(id, "like", on)
                                        counts["like"]?.let { reactions[id] = it }
                                    }
                                },
                            Alignment.Center,
                        ) {
                            IconHeart(
                                size = 21.dp,
                                tint = if (mine) MhRed else Color.White,
                                filled = mine,
                            )
                        }
                        val n = reactions[item.clip.miniId] ?: 0
                        Text(
                            if (n > 0) countLabel(n) else "Like",
                            color = Color.White, fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    val best = item.clip.variants.firstOrNull()
                    if (item.clip.variants.size > 1 || best != null) {
                        RailButton(railQualityLabel(item.clip, qualityPick)) { sheet = ClipSheet.QUALITY }
                    }
                    if (dubs.size > 1) {
                        RailButton("Audio") { sheet = ClipSheet.AUDIO }
                    }
                    RailButton(if (speed == 1f) "Speed" else speedName(speed)) { sheet = ClipSheet.SPEED }
                    RailButton(subChoice?.let { subName(it) } ?: "Subs") { sheet = ClipSheet.SUBS }
                    if (item.clip.link != null) {
                        RailIcon({ IconShare(size = 20.dp) }) {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, item.clip.link)
                            }
                            runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
                        }
                    }
                    RailIcon({ IconDownload(size = 20.dp) }) {
                        val v = pickVariant(item.clip, qualityPick)
                        val url = v?.url ?: item.clip.url
                        val meta = DownloadMeta(
                            title = MovieBoxCards.plainTitle(item.card.title),
                            poster = item.clip.cover ?: item.card.poster,
                            type = "clip",
                            mbId = item.clip.subjectId,
                            season = item.clip.se,
                            episode = item.clip.ep,
                            chosenHeight = v?.resolution?.toIntOrNull() ?: 0,
                            estimatedBytes = v?.bytes ?: 0L,
                            durationSec = item.clip.seconds,
                            createdAt = System.currentTimeMillis(),
                        )
                        val request = DownloadRequest.Builder("clip:" + item.clip.miniId, android.net.Uri.parse(url))
                            .setMimeType("video/mp4")
                            .setData(meta.toBytes())
                            .setCustomCacheKey("clip:" + item.clip.miniId)
                            .build()
                        PosterStore.keep(ctx, "clip:" + item.clip.miniId, meta.poster)
                        runCatching { Downloads.add(ctx, request) }
                    }
                    RailButton("EP " + item.clip.ep) { sheet = ClipSheet.EPISODES }
                }
            }

            if (index == pager.currentPage && cueText.isNotEmpty()) {
                Text(
                    cueText,
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .padding(start = 24.dp, end = 24.dp, bottom = bottomInset + 148.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Row(
                Modifier.align(Alignment.BottomStart)
                    .padding(start = 16.dp, end = 76.dp, bottom = bottomInset + 40.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                /*
                 * THE TITLE'S OWN POSTER, BESIDE ITS NAME (owner, 2026-09-16)
                 * *“Clips এ কেনো যেনো সেই টাইটেলের Poster টা দেখাচ্ছে না যেটা দেখালে আরো ভালো
                 * লাগতো”* — the feed knew the poster all along and drew only the name. It is a
                 * door as well as a picture: tapping it opens the title, like the name does.
                 */
                val art = item.card.poster ?: item.clip.cover
                if (art != null) {
                    AsyncImage(
                        model = MbImg.thumb(art),
                        contentDescription = MovieBoxCards.plainTitle(item.card.title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.width(38.dp).aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF1A1A1A))
                            .clickable { onOpen(item.card) },
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column {
                    Text(
                        MovieBoxCards.plainTitle(item.card.title),
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { onOpen(item.card) },
                    )
                    // Episode, season when the story has more than one, and the clock.
                    val where = buildList {
                        if (item.clip.se > 1) add("S" + item.clip.se)
                        if (item.clip.ep > 0) add("Episode " + item.clip.ep)
                        if (index == pager.currentPage && durMs > 0) {
                            add(clock(posMs) + " / " + clock(durMs))
                        } else if (item.clip.seconds > 0) {
                            add(clock(item.clip.seconds * 1000L))
                        }
                    }
                    if (where.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            where.joinToString("  \u00B7  "),
                            color = Color(0xFFBDBDBD), fontSize = 11.sp, maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                            .clickable { onOpen(item.card) }
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                    ) {
                        Text("Watch all", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // The progress line, draggable, on the current page only.
            if (index == pager.currentPage) {
                /*
                 * THEIR HAIRLINE, NOT A MATERIAL SLIDER (owner, 2026-09-18)
                 * -----------------------------------------------------------------
                 * *“এখানে শোর্টস যে কাটা-কাটি করে দেখার Progress টা সেটাও Moviebox এর মতো চিকন
                 * নয় আমাদেরটা অনেক মোটা”* — Material's slider draws a 4 dp track and a 20 dp
                 * thumb; theirs is a 2 dp line with a small dot, which is the same bar the
                 * film player already draws (see ScrubBar), so both feeds now share one.
                 */
                ScrubBar(
                    position = (progress.coerceIn(0f, 1f) * player.duration.coerceAtLeast(0)).toLong(),
                    duration = player.duration.coerceAtLeast(0),
                    onSeek = { ms ->
                        val d = player.duration
                        if (d > 0) {
                            progress = (ms.toFloat() / d).coerceIn(0f, 1f)
                            player.seekTo(ms)
                        }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .padding(bottom = bottomInset.coerceAtLeast(2.dp)),
                    thickness = 2.dp,
                    dot = 7.dp,
                )
            }
            Spacer(Modifier.height(topInset))
        }
    }

    /*
     * THE WAY OUT (owner, 2026-09-16)
     * *“Back করার জন্যে … উপরে বামদিকে কোর্নারে একটা অপশন রাখেন যেনো সেটাতে ক্লিক করলে যেনো আগের
     * যায়গায় ফিরত যায়”* — with the bottom bar gone for good, this arrow is the exit, and it sits
     * where the original keeps it. Drawn over the pager so it is on every clip.
     */
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(Alignment.TopStart)
                .padding(start = 6.dp, top = topInset + 6.dp)
                .size(40.dp)
                .clickable { onBack() },
            Alignment.Center,
        ) { IconBack(size = 24.dp, tint = Color.White) }
    }

    /*
     * FIRST VISIT: HOW TO GET THE NEXT VIDEO (owner, 2026-09-30, round 5) — see ClipsCoach.kt.
     * While the hand swipes, the feed itself lifts by a sixth of the screen and settles
     * back, so the next clip's cover peeks in from below exactly as it will on a real swipe.
     * Shown once; a swipe, a tap or a page change by any other means ends it for good.
     */
    val coachOn = !Settings.clipsCoachDone && feed.size >= 2 && sheet == ClipSheet.NONE
    if (coachOn) {
        val coachScope = rememberCoroutineScope()
        val startPage = remember { pager.currentPage }
        val peekPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.16f).toPx()
        }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(500)
            /*
             * THE HAND STEPS ASIDE BY ITSELF (owner, 2026-10-24)
             * -----------------------------------------------------------------------------
             * *"Preview দেখায় সেটা মনে হয় বারবার দেখাতেই থাকে"* — the hand used to loop until the
             * viewer tapped something, and a viewer who only wanted to watch read that as a bug.
             * Now it plays twice — enough to learn the gesture — and then closes itself exactly
             * as a tap would, one time, for ever.
             */
            repeat(2) {
                // In step with the hand: it presses at 14% of a cycle and is at the top by 62%.
                kotlinx.coroutines.delay((CLIPS_COACH_CYCLE_MS * 0.14f).toLong())
                runCatching { pager.animateScrollBy(peekPx, androidx.compose.animation.core.tween((CLIPS_COACH_CYCLE_MS * 0.46f).toInt())) }
                runCatching { pager.animateScrollBy(-peekPx, androidx.compose.animation.core.tween((CLIPS_COACH_CYCLE_MS * 0.30f).toInt())) }
                kotlinx.coroutines.delay((CLIPS_COACH_CYCLE_MS * 0.10f).toLong())
            }
            Settings.markClipsCoachDone()
        }
        LaunchedEffect(pager.currentPage) { if (pager.currentPage != startPage) Settings.markClipsCoachDone() }
        ClipsSwipeCoach(
            onSwipeUp = {
                Settings.markClipsCoachDone()
                coachScope.launch { runCatching { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(feed.size - 1)) } }
            },
            onTap = { Settings.markClipsCoachDone() },
        )
    }

    // The sheets, over everything.
    val item = current
    if (sheet != ClipSheet.NONE && item != null) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { sheet = ClipSheet.NONE }
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                    .background(Color(0xF2141414))
                    .padding(16.dp)
                    .padding(bottom = bottomInset)
            ) {
                when (sheet) {
                    ClipSheet.QUALITY -> {
                        SheetHeading("Quality")
                        val rungs = item.clip.variants
                        if (rungs.isEmpty()) {
                            Text("This clip is published in one file only.", color = MhTextSecondary, fontSize = 12.sp)
                        }
                        rungs.forEach { v ->
                            SheetLine(
                                v.resolution + "P" + (if (v.bytes > 0) "  ·  " + mb(v.bytes) else ""),
                                selected = pickVariant(item.clip, qualityPick)?.url == v.url,
                            ) { qualityPick = v.resolution; sheet = ClipSheet.NONE }
                        }
                    }
                    ClipSheet.AUDIO -> {
                        SheetHeading("Audio")
                        val dubs = dubsCache[item.clip.subjectId].orEmpty()
                        dubs.forEach { d ->
                            SheetLine(
                                AudioLabels.display(AudioLabels.code(d.name.removeSuffix(" dub")) ?: "")
                                    .takeIf { d.name.endsWith(" dub") && !d.original } ?: d.name,
                                selected = d.subjectId == item.clip.subjectId,
                            ) {
                                sheet = ClipSheet.NONE
                                if (d.subjectId != item.clip.subjectId) {
                                    scope.launch {
                                        switchEdition(item, d, pager.currentPage, feed) { feed = it }
                                    }
                                }
                            }
                        }
                        Text(
                            "Languages are this title's own editions; switching keeps your place.",
                            color = MhTextSecondary, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    ClipSheet.SUBS -> {
                        SheetHeading("Subtitles")
                        val key = item.clip.subjectId + ":" + item.clip.se + ":" + item.clip.ep
                        val caps = capsCache[key]
                        when {
                            caps == null ->
                                Text("Looking\u2026", color = MhTextSecondary, fontSize = 12.sp)
                            caps.isEmpty() ->
                                Text("This clip has no subtitles.", color = MhTextSecondary, fontSize = 12.sp)
                            else -> {
                                SheetLine("Off", selected = subChoice == null) {
                                    subChoice = null; subUri = null; cueText = ""; sheet = ClipSheet.NONE
                                }
                                caps.forEach { t ->
                                    SheetLine(subName(t), selected = subChoice == t) {
                                        sheet = ClipSheet.NONE
                                        scope.launch {
                                            val u = runCatching { SubtitleCache.ensure(ctx, t) }.getOrNull()
                                            if (u != null) { subChoice = t; subUri = u }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    ClipSheet.SPEED -> {
                        SheetHeading("Speed")
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { s ->
                            SheetLine(speedName(s), selected = speed == s) {
                                speed = s; sheet = ClipSheet.NONE
                            }
                        }
                    }
                    ClipSheet.EPISODES -> {
                        SheetHeading("Episodes")
                        EpisodePicker(item, pager.currentPage, feed,
                            onFeed = { feed = it },
                            onJump = { scope.launch { pager.scrollToPage(it) } },
                            onClose = { sheet = ClipSheet.NONE })
                    }
                    ClipSheet.NONE -> {}
                }
            }
        }
    }
}

// ------------------------------------------------------------------ helpers

private enum class ClipSheet { NONE, QUALITY, AUDIO, SPEED, SUBS, EPISODES }

/** What a caption track is called on the sheet and on the rail. */
private fun subName(t: SubtitleTrack): String =
    t.label.ifBlank { t.language.ifBlank { "Subtitles" } }

/** One page of the feed: the short it belongs to, and the file that plays. */
internal class ClipItem(val card: Card, val clip: MovieBoxMobile.Clip)

/**
 * The feed, across an open-and-come-back.
 *
 * Screen-level and deliberately not a ViewModel: this app has no DI graph, and what must
 * survive is exactly one feed. Dropped with the process, which is the right lifetime for a
 * shuffled feed — a new session deserves a new shuffle.
 */
internal object ClipsMemory {
    var subjects: List<Card> = emptyList()
    var feed: List<ClipItem> = emptyList()
    var page: Int = 0
    var nextSubject: Int = 0
    var more: Boolean = true
    /** True once the featured shelves have been read: they are read once per app run. */
    var featuredDone: Boolean = false
    /** Which clip the viewer was on. */
    var at: Int = 0
    val episodes = mutableStateMapOf<String, List<MovieBoxMobile.Clip>>()
    val advanced = mutableSetOf<String>()
}

/** The viewer's rung if this clip has it, else the best the clip is published in. */
private fun pickVariant(clip: MovieBoxMobile.Clip, pick: String?): MovieBoxMobile.ClipVariant? {
    if (clip.variants.isEmpty()) return null
    if (pick != null) clip.variants.firstOrNull { it.resolution == pick }?.let { return it }
    return clip.variants.first()
}

private fun pickUrl(clip: MovieBoxMobile.Clip, pick: String?): String =
    pickVariant(clip, pick)?.url ?: clip.url

private fun railQualityLabel(clip: MovieBoxMobile.Clip, pick: String?): String {
    val v = pickVariant(clip, pick)
    return if (v != null && v.resolution.isNotBlank()) v.resolution + "P" else "Auto"
}

/** m:ss, and h:mm:ss only when a clip really is that long. */
private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** 1.2K rather than 1234, the way a count is read at a glance. */
private fun countLabel(n: Int): String = when {
    n >= 1_000_000 -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}

private fun speedName(s: Float): String =
    (if (s == s.toLong().toFloat()) s.toLong().toString() else s.toString()) + "x"

private fun mb(bytes: Long): String {
    val m = bytes / 1_048_576.0
    return if (m >= 100) "${m.toInt()} MB" else String.format("%.1f MB", m)
}

/**
 * Swap this page (and this subject's neighbouring pages) to another language edition:
 * the sibling subject's same episodes, fetched fresh. The viewer's place in the feed
 * stays; a sibling that turns out to hold nothing changes nothing.
 */
private suspend fun switchEdition(
    item: ClipItem,
    dub: MovieBoxMobile.Dub,
    at: Int,
    feed: List<ClipItem>,
    onFeed: (List<ClipItem>) -> Unit,
) {
    val page = ((item.clip.ep - 1).coerceAtLeast(0) / 10) + 1
    val got = runCatching { MovieBoxClient.clipsOf(dub.subjectId, page) }.getOrNull().orEmpty()
    if (got.isEmpty()) return
    val byEp = got.associateBy { it.ep }
    val out = feed.toMutableList()
    for (i in out.indices) {
        val it = out[i]
        if (it.clip.subjectId == item.clip.subjectId) {
            val swap = byEp[it.clip.ep] ?: continue
            out[i] = ClipItem(it.card, swap)
        }
    }
    // The tapped page must switch even when the sibling numbers its episodes differently.
    if (out.getOrNull(at)?.clip?.subjectId == item.clip.subjectId && byEp[item.clip.ep] == null && got.isNotEmpty()) {
        out[at] = ClipItem(item.card, got.first())
    }
    onFeed(out)
}

@Composable
private fun RailButton(label: String, onTap: () -> Unit) {
    Box(
        Modifier.padding(vertical = 7.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Color(0x59000000))
            .clickable(onClick = onTap)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RailIcon(icon: @Composable () -> Unit, onTap: () -> Unit) {
    Box(
        Modifier.padding(vertical = 7.dp).size(38.dp)
            .background(Color(0x59000000), CircleShape)
            .clickable(onClick = onTap),
        Alignment.Center,
    ) { icon() }
}

@Composable
private fun SheetHeading(text: String) {
    Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp))
}

@Composable
private fun SheetLine(label: String, selected: Boolean, onTap: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick = onTap)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (selected) MhRed else Color.White, fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * Every episode of the current short, paged the way their endpoint pages, jumping the
 * feed to the one tapped. Episodes this feed already holds are jumped to in place;
 * others are fetched and appended right after the current page.
 */
@Composable
private fun EpisodePicker(
    item: ClipItem,
    at: Int,
    feed: List<ClipItem>,
    onFeed: (List<ClipItem>) -> Unit,
    onJump: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var eps by remember(item.clip.subjectId) { mutableStateOf<List<MovieBoxMobile.Clip>>(emptyList()) }
    var loaded by remember(item.clip.subjectId) { mutableStateOf(false) }
    LaunchedEffect(item.clip.subjectId) {
        val all = mutableListOf<MovieBoxMobile.Clip>()
        var p = 1
        while (p <= 20) {
            val got = runCatching { MovieBoxClient.clipsOf(item.clip.subjectId, p) }.getOrNull().orEmpty()
            if (got.isEmpty()) break
            all.addAll(got)
            if (got.size < 10) break
            p++
        }
        eps = all.distinctBy { it.se to it.ep }.sortedWith(compareBy({ it.se }, { it.ep }))
        loaded = true
    }
    if (!loaded) {
        CircularProgressIndicator(color = MhRed, modifier = Modifier.padding(12.dp))
        return
    }
    /*
     * SEASONS, WHEN A SHORT HAS THEM (owner, 2026-09-16)
     * *“আর ভাই এখানে যদি কয়েকটা Season ও থাকে সেক্ষেত্রে কি হবে?”*
     *
     * Measured the same day: of twenty shorts checked live, every one numbered its episodes
     * inside a single season, so nothing was visibly broken — but “nothing I checked has
     * two“ is not ”there cannot be two”. Each clip states its own season, so they are read
     * from the clips themselves: one season and the list is a plain list of episodes, more
     * than one and a chip row appears above it and the list follows the chosen season.
     */
    val seasons = eps.map { it.se }.distinct().sorted()
    var season by remember(item.clip.subjectId) { mutableIntStateOf(item.clip.se) }
    LaunchedEffect(seasons) { if (season !in seasons) season = seasons.firstOrNull() ?: 1 }
    if (seasons.size > 1) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        ) {
            items(seasons.size) { i ->
                val se = seasons[i]
                val on = se == season
                Text(
                    "Season " + se,
                    color = if (on) Color.Black else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clip(RoundedCornerShape(14.dp))
                        .background(if (on) Color.White else Color(0x33FFFFFF))
                        .clickable { season = se }
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                )
            }
        }
    }
    val shown = if (seasons.size > 1) eps.filter { it.se == season } else eps
    LazyColumn(Modifier.heightIn(max = 320.dp)) {
        items(shown.size) { i ->
            val c = shown[i]
            SheetLine(
                "Episode " + c.ep,
                selected = c.ep == item.clip.ep && c.se == item.clip.se,
            ) {
                onClose()
                val inFeed = feed.indexOfFirst {
                    it.clip.subjectId == item.clip.subjectId &&
                        it.clip.se == c.se && it.clip.ep == c.ep
                }
                if (inFeed >= 0) {
                    onJump(inFeed)
                } else {
                    val out = feed.toMutableList()
                    out.add(at + 1, ClipItem(item.card, c))
                    onFeed(out)
                    scope.launch { onJump(at + 1) }
                }
            }
        }
    }
}

/**
 * Their taste ordering, applied inside a language group rather than across the feed.
 *
 * ClipTaste shuffles so the feed is never the same twice; on its own that shuffle threw
 * away the country-and-language order the client had just built, which is the order the
 * owner asked for. So the viewer's own language keeps its block at the front, and the
 * shuffle happens inside each block.
 */
private fun clipsTaste(cards: List<Card>): List<Card> {
    val mine = MbRegion.languageCode()
    if (mine.isBlank()) return ClipTaste.order(cards)
    val (ours, rest) = cards.partition { MbRegion.language(it.mbLang) == mine }
    return ClipTaste.order(ours) + ClipTaste.order(rest)
}

/** The Activity behind a Compose context (2026-11-03: the plain cast missed ContextWrappers, so Clips never kept the screen on). */
private fun android.content.Context.findActivityClips(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}
