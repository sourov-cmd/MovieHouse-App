package dev.sourovstore.moviehouse.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.player.BackgroundPlay
import dev.sourovstore.moviehouse.ui.player.InlineStage
import dev.sourovstore.moviehouse.ui.player.PlaybackHost
import dev.sourovstore.moviehouse.ui.player.SPEED_STEPS
import dev.sourovstore.moviehouse.ui.player.speedRowLabel
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.pageMayAutoPlay
import dev.sourovstore.moviehouse.ui.player.adoptsRunningStream
import dev.sourovstore.moviehouse.ui.player.TrailerPlayer
import dev.sourovstore.moviehouse.ui.player.TrailerSurface
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.Handoff
import dev.sourovstore.moviehouse.download.DownloadNav
import dev.sourovstore.moviehouse.ui.downloads.DownloadSheet
import dev.sourovstore.moviehouse.ui.theme.*

private val ButtonGrey = Color(0xFF2A2A2A)
private val Divider = Color(0xFF262626)

/**
 * THE PAGE'S SUBJECT, HOWEVER THE PAGE WAS OPENED (2026-11-06)
 * -----------------------------------------------------------------------------
 * The card's own subject first, then the registry's - and when neither has one,
 * which is the normal case for a title opened from the home hero or any rail
 * that never carried a MovieBox identity, the origin is asked by name, exactly
 * as the player itself finds a subject to play. What is found is registered,
 * so the next screen (and the next start of the app) has it the cheap way.
 * Until this existed, editions and "For you" silently never loaded on those
 * pages: the same title behaved differently depending on the door it came in
 * through, which is the owner's entry-path report.
 */
private suspend fun subjectIdFor(mbCard: Card?, d: TitleDetail): String? {
    mbCard?.mbId?.takeIf { it.isNotBlank() }?.let { return it }
    MbRegistry.get(d.id)?.subjectId?.let { return it }
    MbRegistry.subjectOf(d.title)?.let { return it }
    val found = MovieBoxClient.subjectByTitle(d.type, d.title, d.year, d.originalTitle)
    if (found != null) MbRegistry.put(d.id, found, "", d.title, d.year)
    return found
}

@Composable
fun DetailScreen(
    type: String,
    id: Int,
    topInset: Dp,
    bottomInset: Dp,
    /**
     * Set only when the viewer opened a card that exists in MovieBox's catalogue and not
     * in TMDB's. There is no /v1/title for such a title, so the page is built from what
     * the search result already carried and playback resolves by title, exactly as the
     * MovieBox merge below does for TMDB titles.
     */
    mbCard: Card? = null,
    onBack: () -> Unit,
    /** The rationed feedback asking's door (2026-12-02): opens the Feedback screen. */
    onFeedback: () -> Unit = {},
    /** "View downloads": the host activity takes the viewer to the shelf (see WatchActivity.showDownloads). */
    onViewDownloads: () -> Unit = { DownloadNav.openShelf = true },
    onOpen: (Card) -> Unit,
    onPlay: (TitleDetail, Int?, Int?) -> Unit,
    onEpisodesLoaded: (List<Episode>) -> Unit = {},
    onDetailLoaded: (TitleDetail) -> Unit = {},
    onFullscreen: (TitleDetail, Int?, Int?) -> Unit = { _, _, _ -> },
    /**
     * True when the viewer walked FORWARD onto this page — tapped a poster, a For-you card,
     * a search result — rather than uncovering it with Back. A page the viewer asked for
     * starts its film even while the floating window is up, and the window steps aside for
     * it (owner, 2026-09-27). See [pageMayAutoPlay].
     */
    openedByViewer: Boolean = false,
    /** Continue watching / Watch history: the episode this page opens on. See [Screen.Detail]. */
    startSeason: Int? = null,
    startEpisode: Int? = null,
) {
    /*
     * BACK FROM A FILM LANDS WHERE IT STARTED (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"যদি কথাও থেকে কোনো ভিডিও চালু করা হয় আর কোনো কারনে ভিডিও থেকে বের হয়ে যাওয়া হয় তখন অনেক
     * ক্ষেত্রে … সেই আগের সেই যায়গায় ফিরিয়ে দেওয়া হয় না"*
     *
     * The scroll position of this page was always saved (the navigator holds it per title),
     * but it could not be *applied*: coming back from the player, this page started with no
     * detail at all, so its list had one row in it, and a saved offset of "1400 pixels down"
     * was clamped to the top before the real rows arrived a second later. The page was
     * remembering correctly and landing wrongly.
     *
     * So the page it already had is kept in [DetailMemory] and drawn immediately, and the
     * network answer still arrives and replaces it. Nothing is stale for longer than a
     * round trip, and the offset now has rows to land on.
     */
    var detail by remember(type, id) { mutableStateOf(DetailMemory.get(type, id)) }
    // Download asks two questions before it starts anything, and both answers come out of
    // the stream itself — see DownloadSheet.
    // Which thing the download sheet is for: a film, or one exact episode with its own name.
    var downloadFor by remember(type, id) { mutableStateOf<DownloadTarget?>(null) }
    var error by remember(type, id) { mutableStateOf<String?>(null) }
    // Where this viewer last left this series (owner, 2026-12-03: watched to
    // Season 5 Episode 2, came back later, and the page opened at Season 1
    // Episode 1). The page never consulted the watch history unless the route
    // itself came from Continue Watching; the TV page has always looked it up
    // itself. Now this page does too: the latest history row for THIS title
    // (matched by its library id when it has one, else by its route id) names
    // the season and episode to open on. An explicit route still outranks it.
    val resumeEntry = remember(type, id, mbCard?.mbId) {
        if (type != "tv") null else Settings.history().firstOrNull {
            it.type == type &&
                (if (!mbCard?.mbId.isNullOrBlank()) it.mbId == mbCard?.mbId else it.id == id)
        }
    }
    var season by remember(type, id) { mutableStateOf(startSeason ?: resumeEntry?.season ?: 1) }
    var episodes by remember(type, id) { mutableStateOf<SeasonDetail?>(null) }
    var tab by remember(type, id) { mutableStateOf(0) }
    // The account's own list (MyList) — kept, synced, and the same tick on every page.
    var inList by remember(type, id) {
        mutableStateOf(dev.sourovstore.moviehouse.data.MyList.contains(type, id, mbCard?.mbId))
    }
    // Coming back from the full screen player, the small player picks the film up where
    // it was left, with the same server and no loading.
    /*
     * THE PAGE OPENS PLAYING (owner, 2026-09-17)
     * -------------------------------------------------------------------------
     * *"আমাদের এখানে ভিডিও চালু করতে গেলে একটা Details Page আসে কিন্তু [reference app] এ তেমন
     * না ... সিস্টেমটা পরিবর্তন করা দরকার"*.
     *
     * So the small player starts with the page instead of waiting for a second tap. This
     * costs no extra resolve: the page has always started resolving on load (the PlayCache
     * warm-up below, which is why Play felt instant), and that resolve is now simply used.
     * `false` only for a title with nothing to play, where a player would be a lie.
     */
    /**
     * WHY THERE IS NO `inline` FLAG ANY MORE (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *"ছোটো পর্দায় (X) করে ভিডিও বন্ধ হয়ে পোস্টার দেখানোর সিস্টেমটাও আমাদের লাগবে না আর ওই
     * সিস্টেমটা [reference] এও নাই"*. The page plays; there is no second state in which it
     * shows a poster with a play badge on it. The only page that still draws artwork
     * instead of a player is a title the library has no file for at all (Coming Soon).
     */
    /** Which of their sheets is open: the audio edition, or the season. */
    var sheet by remember(type, id) { mutableStateOf<WatchSheet?>(null) }
    /** The small picture's Settings sheet page: 0 main, 1 speed, 2 sleep, 3 equaliser. */
    var settingsPage by remember(type, id) { mutableStateOf(0) }
    // The rationed feedback asking (2026-12-02): leaving this page after a real
    // watch — three minutes with the picture playing — is the one moment the app
    // asks. The first time, then at most once a month (Settings.feedbackPromptAt);
    // the asking itself stamps the time, so even closing the ask starts the month.
    var stageSince by remember(type, id) { mutableLongStateOf(0L) }
    var feedbackAsk by remember(type, id) { mutableStateOf(false) }
    LaunchedEffect(PlaybackHost.playing) {
        if (PlaybackHost.playing && stageSince == 0L) stageSince = System.currentTimeMillis()
    }
    val leavePage: () -> Unit = {
        val last = Settings.feedbackPromptAt
        val due = last == 0L || System.currentTimeMillis() - last > 30L * 24 * 3600 * 1000
        if (due && stageSince > 0L && System.currentTimeMillis() - stageSince > 3 * 60 * 1000L) {
            Settings.updateFeedbackPromptAt(System.currentTimeMillis())
            feedbackAsk = true
        } else {
            onBack()
        }
    }
    val sheetContext = androidx.compose.ui.platform.LocalContext.current
    // The sleep timer's clock, watched here too (its state is PlaybackHost's, shared
    // with the full screen): at the deadline the page's picture pauses where it is.
    // Whichever screen is alive when the deadline lands does the pausing and clears
    // it, so the other screen's watch simply finds nothing left to do.
    LaunchedEffect(PlaybackHost.sleepDeadline) {
        if (PlaybackHost.sleepDeadline <= 0L) return@LaunchedEffect
        val wait = PlaybackHost.sleepDeadline - System.currentTimeMillis()
        if (wait > 0L) kotlinx.coroutines.delay(wait)
        if (PlaybackHost.sleepDeadline > 0L) {
            PlaybackHost.player(sheetContext).pause()
            PlaybackHost.sleepDeadline = 0L
            PlaybackHost.sleepMins = 0
        }
    }
    var trailer by remember(type, id) { mutableStateOf<String?>(null) }
    /** Everything the old page shouted — description, cast, crew, trailers — behind `Info ›`. */
    var infoOpen by remember(type, id) { mutableStateOf(false) }
    /**
     * Which episode chip is picked. `null` is the "All" chip, which opens the list of
     * episodes underneath exactly as the reference app does.
     */
    var epChip by remember(type, id) {
        mutableStateOf<Int?>(
            if (type == "tv") startEpisode
                ?: resumeEntry?.episode?.takeIf { startSeason == null || startSeason == resumeEntry?.season }
            else null
        )
    }
    /** The library's language editions of this title, for the Resources audio picker. */
    var editions by remember(type, id) { mutableStateOf<List<MovieBoxMobile.Dub>>(emptyList()) }
    var editionAt by remember(type, id) { mutableStateOf(0) }
    var editionsLoading by remember(type, id) { mutableStateOf(false) }
    /**
     * Where the pinned picture really ends, in dp from the top of the window.
     *
     * Measured rather than assumed, because the download sheet docks exactly there and must never
     * climb over the video (owner, 2026-09-22 — see [dev.sourovstore.moviehouse.ui.downloads.SheetDock]).
     */
    var playerBottomDp by remember(type, id) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current

    /*
     * NOT RELEASED YET: NO PLAY, NO DOWNLOAD, NO EPISODE LIST (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"Coming Soon গুলোর ক্ষেত্রে যেনো কখনোই Play ও Download Option না থাকে নাহলে বেকার
     * ইউজাররা বিভ্রান্ত হবে"*
     *
     * The mark is the origin's own `hasResource`, carried onto the card untouched, and it
     * was checked against real playback for all 41 titles in their release calendar on
     * 2026-09-16: the 39 marked have no stream at all, flat or by episode, and the 2
     * unmarked ones really play. So this is not a guess about what might work — it is the
     * one case where the library itself says there is no file, and the page says so too.
     */
    val comingSoon = mbCard?.comingSoon == true
    LaunchedEffect(type, id) {
        // A MovieBox-only title has no TMDB record, so asking /v1/title for it would
        // 404. Everything the page needs already came back with the search result.
        if (mbCard != null) {
            // Register before anything can navigate away, so the players can find this
            // subject from the placeholder id alone.
            MbRegistry.put(
                id, mbCard.mbId.orEmpty(), mbCard.mbPath.orEmpty(), mbCard.title, mbCard.year,
            )
            // Which seasons MovieBox actually has, and how many episodes are in each.
            // Their own answer, never a guess: past a season's `maxEp` they return no
            // stream at all, so an invented episode would be an episode that cannot play.
            val seasonMap = if (mbCard.type == "tv") {
                runCatching { MovieBoxClient.seasonsOf(mbCard.mbId.orEmpty()) }.getOrNull().orEmpty()
            } else emptyMap()
            val synthetic = TitleDetail(
                id = id,
                type = mbCard.type,
                title = mbCard.title,
                year = mbCard.year,
                overview = mbCard.overview,
                score = mbCard.score,
                poster = mbCard.poster,
                backdrop = mbCard.backdrop,
                genres = mbCard.mbGenres,
                countries = listOfNotNull(mbCard.mbCountry),
                certification = mbCard.cert,
                mature = mbCard.mature,
                adult = mbCard.adult,
                seasons = seasonMap.keys.sorted().map { se ->
                    SeasonRef(number = se, name = "Season $se", episodes = seasonMap[se] ?: 0)
                },
            )
            detail = synthetic
            if (synthetic.type == "tv") season = openingSeason(synthetic.seasons.map { it.number }, startSeason ?: resumeEntry?.season)
            onDetailLoaded(synthetic)

            // The rest of their record, which the search row does not carry.
            // ----------------------------------------------------------------------
            // The owner asked why a title only they carry shows so much less than one of
            // ours. This is why: the page above is built from a search result, and a search
            // result has a poster, a title, a year and an overview in it. Their detail
            // answer has the runtime, the IMDb rating, the whole cast and crew with
            // photographs, the languages, the certificate, the subtitle languages and the
            // alternative title, and none of it was ever asked for.
            //
            // It is fetched after the page is already on screen and merged into it, so the
            // page appears at the same moment it does today and fills in rather than making
            // the viewer wait. If the call fails the page stays exactly as it is.
            //
            // Their `trailer` field is not read, on purpose — see MovieBoxMobile.Detail.
            val more = runCatching { MovieBoxClient.detailOf(mbCard.mbId.orEmpty()) }.getOrNull()
            if (more != null) {
                val filled = synthetic.copy(
                    // Only ever fill a gap: what the card already proved is not overwritten.
                    overview = synthetic.overview?.takeIf { it.isNotBlank() } ?: more.overview,
                    releaseDate = more.releaseDate.ifBlank { null },
                    runtime = more.runtimeMinutes,
                    score = synthetic.score ?: more.imdbRating,
                    certification = synthetic.certification?.takeIf { it.isNotBlank() }
                        ?: more.certificate.ifBlank { null },
                    genres = synthetic.genres.ifEmpty { more.genres },
                    countries = synthetic.countries.ifEmpty { listOfNotNull(more.country.ifBlank { null }) },
                    languages = more.languages,
                    originalTitle = more.alsoKnownAs.ifBlank { null },
                    backdrop = synthetic.backdrop ?: more.still.ifBlank { null },
                    cast = more.cast.map { CastMember(name = it.name, character = it.role, photo = it.photo) },
                    crew = more.crew.groupBy { it.role.ifBlank { "Crew" } }
                        .map { (job, people) -> CrewGroup(job = job, names = people.map { it.name }) },
                )
                detail = filled
                TitleFacts.put(type, id, filled.year, filled.runtime, null)
                onDetailLoaded(filled)
            }
            // Captions only: the same film in TMDB, if the gateway's search is sure about
            // it. Nothing on this page and nothing about playback uses this match.
            runCatching {
                val plain = MovieBoxCards.plainTitle(mbCard.title)
                val hit = Api.search(plain).results.firstOrNull { c ->
                    c.id > 0 && c.type == mbCard.type &&
                        MovieBoxCards.norm(c.title) == MovieBoxCards.norm(plain) &&
                        (mbCard.year == null || c.year == null || c.year == mbCard.year)
                }
                if (hit != null) MbTmdb.put(id, hit.id)
            }
            return@LaunchedEffect
        }
        runCatching { Api.title(type, id) }
            .onSuccess {
                detail = it
                // The year, the runtime and the original-language title are what prove a
                // source belongs to THIS film and not to another of the same name, so they
                // are written down the moment they arrive and the player reads them
                // without a round trip of its own.
                TitleFacts.put(type, id, it.year, it.runtime, it.originalTitle)
                onDetailLoaded(it)
                if (it.type == "tv") season = openingSeason(it.seasons.map { s -> s.number }, startSeason ?: resumeEntry?.season)
            }
            .onFailure { error = it.message }
    }
    LaunchedEffect(detail?.id, season) {
        val d = detail ?: return@LaunchedEffect
        if (d.type != "tv" || comingSoon) return@LaunchedEffect
        episodes = null
        // A MovieBox-only series has no TMDB id, so its placeholder would send the
        // gateway a negative id and take a 404 back. Asking at all leaves the list
        // spinning for ever, so stand in a single episode for the season we are on
        // and let MovieBox resolve the actual stream for it.
        if (mbCard != null) {
            // Every episode MovieBox lists for this season, so a long-running series is
            // watchable to the end instead of stopping at the first one.
            val count = d.seasons.firstOrNull { it.number == season }?.episodes ?: 0
            val list = if (count > 0) (1..count).map { Episode(number = it, name = "Episode $it") }
            else listOf(Episode(number = 1, name = "Episode 1"))
            val stand = SeasonDetail(season = season, name = "Season $season", episodes = list)
            episodes = stand
            onEpisodesLoaded(stand.episodes)
            return@LaunchedEffect
        }
        runCatching { Api.season(d.id, season) }.onSuccess { episodes = it; onEpisodesLoaded(it.episodes) }
    }

    // Resolve in the background while the user is still reading, so Play is instant.
    //
    // Three things happen here, all before the viewer has pressed anything: the quick
    // answer, the complete measured sheet, and then the device's own race over that sheet.
    // The race is the part that matters, and it has to happen here rather than on the tap.
    // Cloudflare's datacentre is not this phone: of 240 sources surveyed on 2026-08-22, 79
    // that the edge could not open played perfectly from an ordinary network. Settling that
    // while the page is being read means Play has a server this handset has already pulled
    // real video bytes out of, and the first frame costs no round trip at all.
    LaunchedEffect(detail?.id, season) {
        val d = detail ?: return@LaunchedEffect
        // Nothing to resolve for a title the library holds no file for: measured, all 39
        // of those answer with no stream, so this would be 39 round trips for nothing.
        if (comingSoon) return@LaunchedEffect
        val ep = if (d.type == "tv") 1 else null
        val sn = if (d.type == "tv") season else null
        if (PlayCache.get(d.type, d.id, sn, ep) != null) return@LaunchedEffect
        // MovieBox-only: the gateway has nothing to offer for this title, so the handset
        // is the only source of servers. Resolve by title and race what comes back.
        if (mbCard != null) {
            val mbOnly = runCatching {
                // This card came out of MovieBox's own catalogue, so it already knows
                // which subject it is. Passing that through plays exactly this row
                // rather than asking MovieBox to find it again by name, which fails
                // for a series whose card title carries its season and for titles
                // MovieBox's search will not return even when asked for them.
                MovieBoxClient.resolve(
                    d.type, d.title, d.year, sn, ep, startIndex = 1,
                    knownSubjectId = mbCard.mbId, knownDetailPath = mbCard.mbPath,
                    expectMin = if (d.type == "tv") null else d.runtime,
                )
            }.getOrNull().orEmpty()
            if (mbOnly.isNotEmpty()) {
                val raced = runCatching { SourceRace.order(mbOnly, want = SourceRace.wantedEdition(d.title)) }.getOrNull() ?: mbOnly
                PlayCache.put(d.type, d.id, sn, ep, PlayResponse(sources = raced))
            }
            return@LaunchedEffect
        }
        // A MovieHouse Library title: the gateway's answer, with its embeds opened on this
        // device (see Lib / LibEmbed), and nothing asked of MovieBox by name — a Library row
        // is never to be mixed with a MovieBox row (owner, 2026-09-16).
        if (dev.sourovstore.moviehouse.data.Lib.isLib(d.id)) {
            val answer = runCatching { Api.play(d.type, d.id, sn, ep) }.getOrNull() ?: return@LaunchedEffect
            if (answer.sources.isEmpty()) return@LaunchedEffect
            val all = dev.sourovstore.moviehouse.data.LibEmbed.resolveAll(answer.sources)
            if (all.isNotEmpty()) PlayCache.put(d.type, d.id, sn, ep, PlayResponse(sources = all, resolvedAt = System.currentTimeMillis(), ttlMs = 40 * 60_000L))
            return@LaunchedEffect
        }
        // Three things at once, because they do not depend on one another: the gateway's
        // quick answer, the gateway's complete measured sheet, and the extra catalogue
        // resolved here on the handset (the gateway itself is blocked by it — measured
        // 2026-09-03). Up to 1.1.8 the extra catalogue was only asked *after* the deep
        // pass came back, which takes 13 to 26 seconds cold, so a title whose own sources
        // were all dead sat there failing for that whole time even though a working server
        // for it existed. Now whichever arrives first is playable, and every later arrival
        // is merged in and raced. Nothing is ever replaced by less than it had.
        coroutineScope {
            val mbCall = async {
                runCatching {
                    MovieBoxClient.resolve(
                        d.type, d.title, d.year, sn, ep, startIndex = 900,
                        expectMin = if (d.type == "tv") null else d.runtime,
                        originalTitle = d.originalTitle,
                    )
                }.getOrNull().orEmpty()
            }
            val quick = async { runCatching { Api.play(d.type, d.id, sn, ep) }.getOrNull() }
            val deep = async { runCatching { Api.play(d.type, d.id, sn, ep, full = true) }.getOrNull() }

            quick.await()?.let { PlayCache.put(d.type, d.id, sn, ep, it) }
            val mb = mbCall.await()
            if (mb.isNotEmpty()) {
                val soFar = PlayCache.get(d.type, d.id, sn, ep)?.sources.orEmpty()
                val merged = soFar + mb.filter { m -> soFar.none { it.url == m.url } }
                val raced = runCatching { SourceRace.order(merged, want = SourceRace.wantedEdition(d.title)) }.getOrNull() ?: merged
                PlayCache.put(d.type, d.id, sn, ep, PlayResponse(sources = raced))
            }
            val full = deep.await()
            if (full != null && full.sources.isNotEmpty()) {
                val merged = full.sources + mb.filter { m -> full.sources.none { it.url == m.url } }
                val raced = runCatching { SourceRace.order(merged, want = SourceRace.wantedEdition(d.title)) }.getOrNull() ?: merged
                PlayCache.put(d.type, d.id, sn, ep, full.copy(sources = raced))
            }
        }
    }

    LaunchedEffect(detail) { detail?.let { DetailMemory.put(type, id, it) } }

    val d = detail
    if (d == null) {
        if (error == null) {
            // The page's skeleton (owner, fix round 3): the player's shape, the
            // title's lines and a row of chips, breathing while the title
            // loads — the lone spinner in the middle said nothing about what
            // was coming or where it would land.
            Column(Modifier.fillMaxSize().background(MhBg)) {
                Spacer(Modifier.height(topInset))
                dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                )
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(16.dp))
                    dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                        Modifier.fillMaxWidth(0.6f).height(20.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                        Modifier.fillMaxWidth(0.4f).height(13.dp)
                    )
                    Spacer(Modifier.height(18.dp))
                    Row {
                        repeat(3) {
                            dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                                Modifier.padding(end = 9.dp).size(54.dp, 44.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Box(Modifier.fillMaxSize().background(MhBg), contentAlignment = Alignment.Center) {
                Text(error!!, color = MhTextSecondary, fontSize = 13.sp)
            }
        }
        Box(Modifier.padding(start = 12.dp, top = topInset + 8.dp)) { BackChip(leavePage) }
        return
    }

    val isTv = d.type == "tv"
    val shareContext = androidx.compose.ui.platform.LocalContext.current
    /*
     * Their language editions, for the Resources audio picker. Asked once per title, and
     * only for a title we have a subject for — there is nothing to ask about otherwise.
     */
    LaunchedEffect(d.id, mbCard?.mbId) {
        val sid = subjectIdFor(mbCard, d) ?: return@LaunchedEffect
        if (sid.isBlank() || editions.isNotEmpty()) return@LaunchedEffect
        editionsLoading = true
        val got = runCatching { MovieBoxClient.editionsOf(sid) }.getOrNull().orEmpty()
        editions = if (got.size > 1) got else emptyList()
        editionAt = got.indexOfFirst { it.subjectId == sid }.coerceAtLeast(0)
        editionsLoading = false
    }
    // recommendations is TMDB's behaviour-based list; similar is genre/keyword and
    // regularly surfaces titles with nothing in common (measured 2026-09-04: Fight
    // Club's `similar` opened with four unrelated dramas). recommendations goes first
    // and similar only tops up the row when recommendations runs short.
    val tmdbMore = (d.recommendations + d.similar).distinctBy { it.id }
    /*
     * When our own catalogue has no "like this" for this title, the library it came from
     * does (see MovieBoxClient.moreLikeThis). That is the case for every title only they
     * carry, which is what the owner reported as "More Like This does not work here".
     */
    var mbMore by remember(d.id) { mutableStateOf<List<Card>>(emptyList()) }
    LaunchedEffect(d.id, mbCard?.mbId, tmdbMore.size) {
        if (tmdbMore.isNotEmpty()) return@LaunchedEffect
        // A Library title: its own index's like-this list (see Api.libMore).
        if (dev.sourovstore.moviehouse.data.Lib.isLib(d.id)) {
            mbMore = runCatching { Api.libMore(d.id) }.getOrNull().orEmpty()
                .filter { it.id != d.id && !Settings.hidden(it.adult, it.mature, it.unrated) }
            return@LaunchedEffect
        }
        val sid = subjectIdFor(mbCard, d) ?: return@LaunchedEffect
        val hits = runCatching {
            MovieBoxClient.moreLikeThis(
                subjectId = sid,
                type = d.type,
                genres = d.genres.ifEmpty { mbCard?.mbGenres.orEmpty() },
                country = d.countries.firstOrNull() ?: mbCard?.mbCountry,
                title = d.title,
            )
        }.getOrNull().orEmpty()
        if (hits.isNotEmpty()) {
            mbMore = MovieBoxCards.cards(hits, emptySet(), false, collapseEditions = true)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        }
    }
    val more = if (tmdbMore.isNotEmpty()) tmdbMore else mbMore

    /*
     * THE TAG BESIDE THE TITLE IS THE AUDIO THAT IS PLAYING (owner, 2026-09-22)
     * -------------------------------------------------------------------------
     * *"এখানে Audio পরিবর্তন করলেতো এখানে টাইটেলটার পাশে দেওয়া দরকার সেটা কোন ভাষায় [Hindi],
     * [Tamil] এরকম করে কিন্তু এখানে পরিবর্তন হচ্ছে না"* — one rule, one place: [EditionTitle].
     * The page title, the download sheet, what the player is told and what a download is filed
     * under all read this same value, so they cannot disagree.
     */
    val shownTitle = EditionTitle.display(d.title, editions.getOrNull(editionAt))

    /*
     * WHERE EVERY SHEET ON THIS PAGE BEGINS (owner, 2026-09-22 and 2026-09-23)
     * -------------------------------------------------------------------------
     * One number, used by all three of them — the download sheet AND the two small-screen pickers
     * (audio, season) — because his rule is about all of them: a sheet never goes over the picture.
     * Measured where the pinned player really ends, with the layout's own 16:9 arithmetic as the
     * first-frame fallback. See ui.downloads.SheetDock.
     */
    val sheetDockTop: androidx.compose.ui.unit.Dp = (
        if (playerBottomDp > 0f) {
            dev.sourovstore.moviehouse.ui.downloads.SheetDock.clampTopDp(
                playerBottomDp, configuration.screenHeightDp.toFloat(),
            )
        } else {
            dev.sourovstore.moviehouse.ui.downloads.SheetDock.topDp(
                topInset.value,
                configuration.screenWidthDp.toFloat(),
                configuration.screenHeightDp.toFloat(),
            )
        }
        ).dp

    /*
     * WHAT IS PLAYING, AND WHERE IT LIVES (owner, 2026-09-18)
     * =========================================================================
     * *"ছোটো স্ক্রিনের ক্ষেত্রে স্ক্রোল করলে ভিডিও স্ক্রিনসহ স্ক্রোল হয়ে উপরে চলে যাচ্ছে … আবার
     * লোডিং নিয়েই ভিডিও চালু হচ্ছে"* and *"যখনই আমি কোনো Episode পরিবর্তন করছি তখন বড় পর্দায়
     * চালু হয়ে যাচ্ছে"*.
     *
     * Both were the same two mistakes. The player was an item *inside* the scrolling list,
     * so scrolling took the picture off the top of the screen and threw the player away
     * with it; and an episode chip navigated to the full screen player, because that was
     * the only thing in the app that could change episode. Now:
     *
     *   - the picture is pinned above the list, which scrolls under it. It cannot leave.
     *   - the running playback belongs to [PlaybackHost], not to this page, so scrolling,
     *     leaving the page, the floating window and the full screen all show the same
     *     player. Nothing reloads and the position cannot be lost.
     *   - an episode chip changes what the pinned player is playing, in the page.
     */
    val playContext = androidx.compose.ui.platform.LocalContext.current
    /** Their subject for this page, which changes when the audio edition changes. */
    var subjectKey by remember(type, id) {
        mutableStateOf(mbCard?.mbId ?: MbRegistry.get(id)?.subjectId)
    }
    /**
     * Where the film had got to when the viewer changed the audio, so the other language
     * starts at the same second instead of at the beginning. A different edition is a
     * different file, so this is the only way the second can survive the change.
     */
    var editionResume by remember(type, id) { mutableLongStateOf(-1L) }
    /**
     * THE LANGUAGE THE VIEWER ASKED FOR WITH THEIR FINGER (owner, 2026-09-28)
     * -----------------------------------------------------------------------------
     * *“ছোটো পর্দার ক্ষেত্রে আবার Audio পরিবর্তন করলে কাজ হয় না এটা কেমন কথা?”* — measured the
     * same day: the chip and the title changed to English and the Hindi stream ran on
     * untouched for the whole 32 s that was traced, because [adoptsRunningStream] cannot
     * tell two language editions of one episode apart and stopped the page re-resolving.
     *
     * This is the "who asked" bit that tells them apart. It is set ONLY by a tap on the
     * language row, so an ordinary page coming forward (out of the full screen, or because
     * a runtime arrived late) still adopts the running film and still cannot revert the
     * language — the 2026-09-22 fault stays fixed.
     */
    var askedSubject by remember(type, id) { mutableStateOf<String?>(null) }
    /**
     * The picture size the viewer was on when they changed the language, so the other
     * language opens at that rung rather than at whatever answers first (owner, 2026-09-28:
     * *“বাকি সবকিছুই ঠিক রেখে”*). 0 when nothing was playing.
     */
    var editionRung by remember(type, id) { mutableIntStateOf(0) }
    /*
     * THE PAGE NAMES THE LANGUAGE THAT IS PLAYING, NOT THE ONE IT OPENED WITH
     * =============================================================================
     * THE OWNER, 2026-09-27: *“ছোটো পর্দা থেকে কোনো Audio পরিবর্তন করে বড় পর্দায় যাইতেছি তারপর
     * যখন বড় পর্দা থেকে ছোটো পর্দা করতেছি তখন দেখি কি আগে যেটা দিয়ে ভিডিও চালু হয়েছিলো সেটাই
     * আবার এসেছি”*.
     *
     * Measured on the fixed build, 2026-09-28 (t45, screenshot `45_03_full_to_small`): the
     * Tamil edition was chosen on the small screen, the full screen was entered and left
     * again — and the STREAM was still Tamil, with no reload at all (0 `prepare` lines
     * across the transition), while the page's chip read `Hindi dub` and its line read
     * `Don't Be Shy [Hindi] · Hindi dub`. The film was right and the page was lying about
     * it, because the page is composed afresh after the full screen and `editionAt` went
     * back to the subject the TITLE opened with.
     *
     * So the page reads its language off the playback whenever the host is holding this
     * page's own film. Nothing is restarted by this — [adoptsRunningStream] answers true
     * for the subject that is already playing — and a language the viewer has just asked
     * for is never overwritten by the one still running ([askedSubject]).
     */
    LaunchedEffect(editions, PlaybackHost.target?.subjectId, PlaybackHost.live) {
        if (!PlaybackHost.live) return@LaunchedEffect
        val t = PlaybackHost.target ?: return@LaunchedEffect
        if (t.id != d.id || t.type != d.type) return@LaunchedEffect
        val sid = t.subjectId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (askedSubject != null && askedSubject != sid) return@LaunchedEffect
        if (subjectKey != sid) subjectKey = sid
        val at = editions.indexOfFirst { it.subjectId == sid }
        if (at >= 0 && at != editionAt) editionAt = at
    }

    /**
     * Whether this composition of the page has already decided, once, whether to adopt the
     * running film or start its own — see [adoptsRunningStream]. Reset with the page (a fresh
     * composition after the full screen player closes is exactly when the film must be
     * adopted, not re-resolved), so it never blocks a later episode or edition the viewer taps.
     */

    /*
     * EACH LANGUAGE EDITION HAS ITS OWN EPISODE COUNT (owner, 2026-09-18)
     * -------------------------------------------------------------------------
     * *"কিছু কিছুর ক্ষেত্রে প্রথম Episode বাদে আর পরেরগুলো চলে না"* — and this is one of the
     * two reasons for it. An audio edition is a different subject in their catalogue, and
     * their seasons do NOT carry over: measured on their own `season-info` (2026-09-16),
     * `Aah Se Aaha Tak` has six episodes and its `[Hindi]` edition has two. Until now the
     * page kept the season map of the subject it was opened with, so after switching the
     * audio it went on offering episodes three to six — chips that cannot play, because
     * past a season's `maxEp` the library answers with no stream at all.
     *
     * So the map follows the chosen edition. The season and the episode are clamped into
     * what the new edition really holds, which is also why changing the audio never
     * strands the viewer on an episode that has just stopped existing.
     */
    LaunchedEffect(subjectKey, isTv) {
        val sid = subjectKey
        if (!isTv || sid.isNullOrBlank()) return@LaunchedEffect
        val map = runCatching { MovieBoxClient.seasonsOf(sid) }.getOrNull().orEmpty()
        if (map.isEmpty()) return@LaunchedEffect
        val refs = map.keys.sorted().map { se ->
            SeasonRef(number = se, name = "Season $se", episodes = map[se] ?: 0)
        }
        if (refs.map { it.number to it.episodes } != d.seasons.map { it.number to it.episodes }) {
            detail = d.copy(seasons = refs)
        }
        val keepSeason = if (map.containsKey(season)) season else refs.first().number
        if (keepSeason != season) season = keepSeason
        val maxEp = (map[keepSeason] ?: 0).coerceAtLeast(1)
        epChip?.let { if (it > maxEp) epChip = maxEp }
    }
    val epNow = if (isTv) (epChip ?: 1) else null
    val snNow = if (isTv) season else null
    val episodeRuntime =
        if (isTv) episodes?.episodes?.firstOrNull { it.number == epNow }?.runtime else d.runtime

    // The player's notification (BackgroundPlay) asks this page what "previous" and "next"
    // episode mean; its answer follows the chip.
    val epCount = if (isTv) (episodes?.episodes?.size ?: d.seasons.firstOrNull { it.number == season }?.episodes ?: 0) else 0
    val seasonCounts = d.seasons.associate { it.number to it.episodes }
    LaunchedEffect(d.type, d.id, snNow, epNow, epCount, seasonCounts) {
        dev.sourovstore.moviehouse.ui.player.MediaNav.set(d.type, d.id, snNow, epNow, epCount, seasonCounts) { sn, n ->
            if (sn != season) season = sn
            epChip = n
        }
    }

    // Coming back from the full screen player: it wrote down where it got to and which
    // episode it ended on, so the page follows it rather than the other way round.
    LaunchedEffect(Unit) {
        if (Handoff.matchesTitle(d.type, d.id)) {
            val (hsSeason, hsEpisode) = Handoff.seasonEpisode()
            if (isTv) {
                hsSeason?.let { if (it != season) season = it }
                hsEpisode?.let { if (it != epChip) epChip = it }
            }
            if (PlaybackHost.target?.id == d.id) PlaybackHost.resumeAfterFullscreen(Handoff.positionMs)
        }
        // Whichever way this page came forward — from the full screen player, from another
        // page, or from a title opened over it — it is the page in front of the viewer now,
        // so it owns the picture and the full screen player's hand-over is over. Without
        // this, a hand-over whose note did not match this page left the shell thinking the
        // full screen player still owned the film, and Back walked the stack of earlier
        // pages instead of shrinking the film into the window (owner, 2026-09-20).
        if (PlaybackHost.target?.id == d.id) PlaybackHost.claimPage()
    }

    /** This page's own film, started by the page itself or by the viewer's finger. */
    val startHere: () -> Unit = {
        val resume = when {
            editionResume > 0 -> editionResume
            Handoff.matches(d.type, d.id, snNow, epNow) -> Handoff.positionMs
            else -> -1L
        }
        editionResume = -1L
        PlaybackHost.open(
            playContext,
            PlaybackHost.Target(
                type = d.type,
                id = d.id,
                season = snNow,
                episode = epNow,
                mbId = mbCard?.mbId,
                titleHint = shownTitle,
                poster = d.poster,
                runtimeMin = episodeRuntime,
                subjectId = subjectKey,
                // The viewer's chip choice, when there was one — see wantedEditionName.
                editionName = editions.getOrNull(editionAt)?.name,
            ),
            resumeFrom = resume,
            // A language change keeps the picture it was watching — see PlaybackHost.wantRung.
            keepRung = editionRung,
        )
        editionRung = 0
    }
    /*
     * A PAGE THAT COMES FORWARD DOES NOT TAKE THE FILM OFF THE FLOATING WINDOW
     * ===============================================================================
     * THE OWNER, 2026-09-21 — the measurement is on [pageMayAutoPlay]. Back brings the page he
     * came from forward, and that page used to start its own film the moment it was composed,
     * so the film he had just shrunk into the window was replaced by the PREVIOUS title and
     * the loop began.
     */
    /*
     * A DISMISSED WINDOW IS A REASON TO ASK AGAIN (owner, 2026-09-28)
     * -----------------------------------------------------------------------------
     * *“শুধু PIP টা কেটে দিলেই Video চলতে হবে”* — [PlaybackHost.closedSeq] is the only thing
     * that changes when the window is closed, so it is a key here. Without it this effect
     * had nothing to re-run on and the page stayed on its poster with nothing playing
     * anywhere (measured 2026-09-28: `host.state=IDLE`, no audio players at all).
     */
    LaunchedEffect(
        d.id, d.type, snNow, epNow, subjectKey, comingSoon, episodeRuntime,
        PlaybackHost.closedSeq,
    ) {
        if (comingSoon) return@LaunchedEffect
        /*
         * THE PAGE THAT WAS CLOSED DOES NOT START AGAIN (lab, 2026-09-29). The window's close
         * cross ends the film (closedSeq goes up) and then finishes this very page; the page is
         * still composed for a few frames, saw the new closedSeq and started its film again —
         * measured: `watch.pip closed by the cross` → `host.state=IDLE` → 170 ms later
         * `begin host movie/…` and the sound playing with no page on screen. closedSeq is meant
         * for the OTHER page, the one left in front; a page on its way out never asks.
         */
        if (generateSequence(playContext) { (it as? android.content.ContextWrapper)?.baseContext }
                .filterIsInstance<android.app.Activity>().firstOrNull()?.isFinishing == true
        ) return@LaunchedEffect
        // Coming forward onto a film that is already this page's — most often straight out of
        // the full screen player — keeps the exact stream the viewer left running, audio and
        // all, instead of re-resolving the title's opening edition and reloading (owner,
        // 2026-09-22). Decided once per composition so a later episode/edition tap still starts.
        if (adoptsRunningStream(
                // A download playing from the phone is not this online page's stream.
                hostLive = PlaybackHost.live && PlaybackHost.offlineId == null,
                hostType = PlaybackHost.target?.type,
                hostId = PlaybackHost.target?.id,
                hostSeason = PlaybackHost.target?.season,
                hostEpisode = PlaybackHost.target?.episode,
                pageType = d.type,
                pageId = d.id,
                pageSeason = snNow,
                pageEpisode = epNow,
                hostSubjectId = PlaybackHost.target?.subjectId,
                askedSubjectId = askedSubject,
            )
        ) {
            return@LaunchedEffect
        }
        if (!pageMayAutoPlay(
                floatingLive = (PlaybackHost.mini || Pip.windowUp) && PlaybackHost.live,
                floatingId = PlaybackHost.target?.id,
                pageId = d.id,
                openedByViewer = openedByViewer,
            )
        ) {
            return@LaunchedEffect
        }
        startHere()
    }

    // The ambient probe, glow half (2026-12-04): when the glow switch is on,
    // this page reports its own chain home once per title — the poster it had
    // to draw, whether a hash existed, and the height the wash was given.
    val probeCtx = LocalContext.current
    LaunchedEffect(Settings.ambient, d.id) {
        if (!Settings.ambient) return@LaunchedEffect
        delay(4000)
        dev.sourovstore.moviehouse.AmbientProbe.report(
            probeCtx,
            "glow on posterBlank=${mbCard?.poster.isNullOrBlank()} blurNull=${mbCard?.blur == null} " +
                "bottomDp=${playerBottomDp.toInt()} comingSoon=$comingSoon",
        )
        // Probe v3 (the ladder): v2's single strip read rgb(6,6,6) —
        // darker than the page itself — which may mean it landed on the
        // picture, not the bleed. Three strips down the bleed zone map
        // where the wash lives, if it lives anywhere: just below the
        // picture, mid-bleed, and deep bleed, beside the page colour
        // rgb(28,29,34) an untouched strip would read.
        delay(3000)
        val act = run {
            var c: android.content.Context? = probeCtx
            while (c != null && c !is android.app.Activity) c = (c as? android.content.ContextWrapper)?.baseContext
            c as? android.app.Activity
        } ?: return@LaunchedEffect
        val win = act.window
        val decor = win.decorView
        val ww = decor.width
        if (ww > 100 && playerBottomDp > 0f) {
            val den = density.density
            suspend fun stripAt(fromDp: Float, toDp: Float): String {
                val rect = android.graphics.Rect(
                    (12 * den).toInt(),
                    ((playerBottomDp + fromDp) * den).toInt(),
                    ww - (12 * den).toInt(),
                    ((playerBottomDp + toDp) * den).toInt(),
                )
                val strip = dev.sourovstore.moviehouse.ui.player.sampleWindowStrip(win, rect) ?: return "none"
                val (r, g, b) = dev.sourovstore.moviehouse.ui.player.averageColour(strip)
                strip.recycle()
                return "rgb($r,$g,$b)"
            }
            dev.sourovstore.moviehouse.AmbientProbe.report(
                probeCtx,
                "glow3 s1=${stripAt(8f, 30f)} s2=${stripAt(64f, 86f)} s3=${stripAt(118f, 140f)} page=rgb(28,29,34) bottomDp=${playerBottomDp.toInt()} winW=$ww",
            )
        }
    }

    Box(Modifier.fillMaxSize().background(WatchSurface)) {
        // Ambient glow (2026-12-02): the title's own poster colours washed softly
        // onto the page around the picture, bleeding a little way past the
        // picture and fading into the surface before the words begin. The wash
        // first choice is the card's BlurHash — but the home feed's cards carry
        // no hash at all (measured live 2026-12-04, fix round 4: 210 titles,
        // zero blur fields), so for anything opened from Home the glow drew
        // nothing and the owner could not tell whether it worked at all. The
        // card's own poster, asked for tiny — the downscale is the blur — is
        // the fallback that exists for every title. (The stage's own flat
        // background steps aside while this is on, below.)
        if (Settings.ambient && !comingSoon) {
            val wash = blurPainter(mbCard?.blur)
            val glowPoster = mbCard?.poster?.takeIf { it.isNotBlank() }
            if (wash != null || glowPoster != null) {
                Box(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .height(playerBottomDp.dp + 170.dp)
                ) {
                    if (wash != null) {
                        androidx.compose.foundation.Image(
                            painter = wash,
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            alpha = 0.65f,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        // The poster's proven loading path (MbImg, as WideArtwork
                        // uses), blurred like the hero's own backdrop: the raw
                        // URL asked for at 16x24 never reached the page on the
                        // owner's phone (probe v3 strips read the page colour
                        // exactly), so the glow had no source to draw.
                        AsyncImage(
                            model = MbImg.poster(glowPoster),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            alpha = 0.65f,
                            modifier = Modifier.fillMaxSize().blur(22.dp),
                        )
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.75f to Color.Transparent,
                                    1f to WatchSurface,
                                )
                            )
                        )
                    )
                }
            }
        }
        Column(Modifier.fillMaxSize()) {
            // The picture, pinned. Everything else scrolls under it.
            if (comingSoon) {
                Box(Modifier.padding(top = topInset)) { Hero(d, playable = false) { } }
            } else {
                Box(
                    Modifier
                        .background(
                            if (Settings.ambient) Color.Transparent
                            else dev.sourovstore.moviehouse.ui.theme.MhPage
                        )
                        .padding(top = topInset)
                        .onGloballyPositioned { c ->
                            val b = c.boundsInWindow().bottom
                            if (b > 0f) playerBottomDp = b / density.density
                        }
                ) {
                    /*
                     * THE PAGE ONLY DRAWS A PLAYER WHEN THERE IS A PLAYBACK TO DRAW
                     * ---------------------------------------------------------------
                     * THE OWNER, 2026-09-27: *“Don't Be Shy চালু করেছি … For you থেকে Modha
                     * Ratri চালু করেছি … PIP টা কেটে দেই তখন দেখি আবার সেই যায়গা থেকে Don't Be
                     * Shy টা চলে না খালি লোডিং নেয়”*.
                     *
                     * The spinner inside [InlineStage] is drawn whenever the host is neither
                     * ready nor failed — which is also its state when it is holding NOTHING
                     * at all, because closing the floating window clears ready, failed,
                     * target and sources together. This page chose between artwork and a
                     * player by asking only whether the WINDOW was up, so the moment the
                     * window was dismissed it drew a player over a host with no film in it:
                     * a spinner that can never finish, exactly as he describes.
                     *
                     * The question is now the right one — is the host actually holding THIS
                     * page's film, in this page — and anything else is artwork with a play
                     * button, which resumes from where he left off (`Settings.loadProgress`,
                     * see PlaybackHost.open) rather than spinning.
                     */
                    val hostIsOnThisPage =
                        PlaybackHost.target?.id == d.id && !PlaybackHost.mini &&
                            PlaybackHost.offlineId == null
                    if (!hostIsOnThisPage) {
                        Hero(d, playable = true) { startHere() }
                    } else {
                    InlineStage(
                        onExpand = {
                            PlaybackHost.handOver()
                            Handoff.put(
                                d.type, d.id, snNow, epNow, it,
                                PlaybackHost.sources, PlaybackHost.chosen?.url,
                            )
                            onFullscreen(d, snNow, epNow)
                        },
                        onBack = leavePage,
                        onSettings = { settingsPage = 0; sheet = WatchSheet.SETTINGS },
                    )
                    }
                }
            }
        /*
         * THE LIBRARY'S COPY WHEN MOVIEBOX HAS NONE (owner, 2026-10-08)
         * -----------------------------------------------------------------------------
         * *"Pressure Cooker, Happily Married"* — MovieBox lists them and holds no file, so the
         * page ended at "No server has this yet". When the MovieHouse Library (see Lib) carries
         * the same work — same name, same kind, year within one, same language, and exactly one
         * such title, or nothing — the page says so under the title and opens the Library's own
         * page, which is a different page for a different copy, never this page playing that
         * file. Asked only once the host has given up or the title is Coming Soon.
         */
        val hostGaveUp = PlaybackHost.failed && PlaybackHost.target?.id == d.id
        var libCopy by remember(d.id) { mutableStateOf<dev.sourovstore.moviehouse.data.Card?>(null) }
        var libAsked by remember(d.id) { mutableStateOf(false) }
        LaunchedEffect(d.id, hostGaveUp, comingSoon) {
            if (libAsked || dev.sourovstore.moviehouse.data.Lib.isLib(d.id) || !Sources.library) return@LaunchedEffect
            if (!hostGaveUp && !comingSoon) return@LaunchedEffect
            libAsked = true
            val lang = mbCard?.mbLang ?: mbCard?.corner ?: d.languages.firstOrNull()
            libCopy = runCatching {
                Api.libMatch(MovieBoxCards.plainTitle(d.title), d.type, d.year, lang)
            }.getOrNull()
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(12.dp))
                    WatchTitleRow(shownTitle, infoOpen) { infoOpen = !infoOpen }
                    Spacer(Modifier.height(7.dp))
                    MetaRow(d)
                    Spacer(Modifier.height(13.dp))
                }
            }
            libCopy?.let { lib ->
                item(key = "lib-copy") {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp)).background(Color(0xFF1E1E22))
                            .clickable { onOpen(lib) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("This title is in the MovieHouse Library", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                listOfNotNull(lib.title, lib.year, lib.corner).joinToString(" \u2022 "),
                                color = Color(0xFF9A9AA0), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Watch from Library", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MhRed).padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (comingSoon && mbCard != null) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        ComingSoonPanel(
                            subjectId = mbCard.mbId.orEmpty(),
                            title = d.title,
                            poster = d.poster,
                            // Their published date, or none: a year on its own is not a
                            // release date and must not be shown as one.
                            releaseDate = d.releaseDate,
                            year = d.year,
                            type = d.type,
                            onOpen = onOpen,
                        )
                        Spacer(Modifier.height(14.dp))
                    }
                }
            } else {
                item {
                    WatchActionRow(
                        inList = inList,
                        onList = {
                            // What the list keeps: the card this page was opened with when it is
                            // an origin title (its editions and ids live on it), otherwise one
                            // made from the page itself. Opening it later is the same as here.
                            val card = mbCard ?: dev.sourovstore.moviehouse.data.Card(
                                id = d.id, type = d.type, title = d.title, year = d.year,
                                poster = d.poster, backdrop = d.backdrop, score = d.score,
                                overview = d.overview,
                            )
                            inList = dev.sourovstore.moviehouse.data.MyList.toggle(card)
                            android.widget.Toast.makeText(
                                shareContext,
                                if (inList) "Added to My List" else "Removed from My List",
                                android.widget.Toast.LENGTH_SHORT,
                            ).show()
                        },
                        onShare = {
                            // A link to the title, like theirs — see ShareLink.
                            val reg = MbRegistry.get(d.id)
                            dev.sourovstore.moviehouse.share.ShareLink.send(
                                shareContext, d.type, d.id,
                                title = mbCard?.title?.takeIf { it.isNotBlank() } ?: d.title,
                                year = d.year,
                                poster = mbCard?.poster ?: d.poster,
                                mbId = mbCard?.mbId ?: reg?.subjectId,
                                mbPath = mbCard?.mbPath ?: reg?.detailPath,
                            )
                        },
                        onDownload = {
                            downloadFor = if (isTv) {
                                val want = epChip ?: 1
                                val e = episodes?.episodes?.firstOrNull { it.number == want }
                                DownloadTarget(season, want, e?.name, e?.runtime)
                            } else DownloadTarget(null, null, null, null)
                        },
                        onViewDownloads = onViewDownloads,
                    )
                }
                item {
                    Spacer(Modifier.height(18.dp))
                    ResourcesBlock(
                        editions = editions.map { it.name },
                        edition = editionAt,
                        seasons = d.seasons.map { it.number },
                        season = season,
                        episodes = if (isTv) {
                            episodes?.episodes?.size
                                ?: d.seasons.firstOrNull { it.number == season }?.episodes ?: 0
                        } else 0,
                        episode = epNow,
                        // An episode chip changes what the pinned player is playing. It does
                        // not open the full screen: *"যখনই আমি কোনো Episode পরিবর্তন করছি তখন
                        // বড় পর্দায় চালু হয়ে যাচ্ছে এটা কোনো কথা হলো"* (owner, 2026-09-18).
                        onEpisode = { n -> epChip = n },
                        fileLabel = if (isTv) null else {
                            editions.getOrNull(editionAt)?.let { e ->
                                if (editions.size > 1) d.title + " · " + e.name else d.title
                            } ?: d.title
                        },
                        loading = editionsLoading,
                        onSheet = { sheet = it },
                        onAllEpisodes = if (isTv) ({ sheet = WatchSheet.EPISODES }) else null,
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
            /*
             * `Info ›` — everything the Netflix-shaped page used to put between the viewer
             * and the video: the description, the people, the trailers.
             */
            if (infoOpen) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Spacer(Modifier.height(12.dp))
                        d.tagline?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = MhTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(6.dp))
                        }
                        d.overview?.let { Text(it, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp) }
                        Spacer(Modifier.height(12.dp))
                        if (d.cast.isNotEmpty()) {
                            CreditLine(
                                "Cast",
                                d.cast.take(4).joinToString(", ") { it.name } +
                                    if (d.cast.size > 4) ", more" else "",
                            )
                        }
                        d.crew.take(3).forEach { g -> CreditLine(g.job, g.names.joinToString(", ")) }
                        if (d.watchOn.isNotEmpty()) CreditLine("Also on", d.watchOn.take(3).joinToString(", "))
                    }
                    if (d.cast.isNotEmpty()) CastRail(d.cast)
                    TrailersAndAbout(d) { trailer = it }
                }
            }
            /*
             * NO LIST OF EPISODES UNDER THE CHIPS (owner, 2026-09-18)
             * -----------------------------------------------------------------
             * *"এখানে Episode গুলো লাইন এক লাইনে দেখিয়েছেনই তাহলে বেকার আবার গিয়ে আগেরমতো
             * নিচে ওইগুলো আবার নেওয়ার কোনো দরকার আছে বলেন"* — and he is right: the chips and
             * the list were the same season written twice, and the reference app draws only
             * the chips (his screenshots of their page go straight from the chip row to the
             * next section). Downloading one exact episode still works: pick its chip and
             * the Download pill is for that episode.
             */
            item {
                Spacer(Modifier.height(20.dp))
                ForYouRow(more) { onOpen(it) }
            }
            item { Spacer(Modifier.height(bottomInset + 40.dp)) }
        }
        }
        // On a Coming Soon page there is no player to put a back arrow over.
        if (comingSoon) {
            Box(Modifier.padding(start = 12.dp, top = topInset + 8.dp)) { BackChip(leavePage) }
        }

        // Always in reach, the way the reference app has it.
        if (!comingSoon) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset + 16.dp),
            ) {
                DownloadPill {
                    downloadFor = if (isTv) {
                        val want = epNow ?: 1
                        val e = episodes?.episodes?.firstOrNull { it.number == want }
                        DownloadTarget(season, want, e?.name, e?.runtime)
                    } else DownloadTarget(null, null, null, null)
                }
            }
        }

        // Their sheets: the audio edition, and the season. Over the page, from the bottom.
        when (sheet) {
            WatchSheet.AUDIO -> PickSheet(
                title = "Select language",
                options = editions.map { it.name },
                selected = editionAt,
                onPick = { i ->
                    val pick = editions.getOrNull(i)
                    if (pick != null && pick.subjectId != subjectKey) {
                        editionAt = i
                        // The same second in the other language, not the beginning.
                        editionResume = PlaybackHost.position
                        // The viewer asked for this one: the page may re-resolve even though
                        // the host is holding the same title, season and episode.
                        askedSubject = pick.subjectId
                        // …and the picture they were watching is the picture they keep.
                        editionRung = PlaybackHost.rungNow
                        MbRegistry.put(
                            d.id, pick.subjectId,
                            mbCard?.mbPath ?: MbRegistry.get(d.id)?.detailPath.orEmpty(),
                            d.title, d.year,
                        )
                        PlayCache.clear()
                        Handoff.clear()
                        subjectKey = pick.subjectId
                    }
                    sheet = null
                },
                onClose = { sheet = null },
                dockTop = sheetDockTop,
            )
            WatchSheet.SEASON -> {
                val list = d.seasons.map { it.number }
                PickSheet(
                    title = if (list.size == 1) "1 season" else "${list.size} seasons",
                    options = list.map { "Season " + it.toString().padStart(2, '0') },
                    selected = list.indexOf(season).coerceAtLeast(0),
                    onPick = { i ->
                        list.getOrNull(i)?.let { season = it; epChip = 1 }
                        sheet = null
                    },
                    onClose = { sheet = null },
                    dockTop = sheetDockTop,
                )
            }
            WatchSheet.EPISODES -> DockSheet(
                title = "Episodes",
                onClose = { sheet = null },
                onBack = { sheet = null },
                dockTop = sheetDockTop,
            ) {
                // The whole list (owner, fix round 3): the season picker and
                // every episode of it as a grid, the playing one marked — the
                // strip on the page is a swipe, this is the full shelf. A pick
                // plays in the pinned player, the same as a chip tap.
                EpisodesSheetContent(
                    seasons = d.seasons.map { it.number },
                    season = season,
                    onSeason = { season = it; epChip = 1 },
                    episodes = episodes?.episodes?.size
                        ?: d.seasons.firstOrNull { it.number == season }?.episodes ?: 0,
                    episode = epNow,
                    onEpisode = { n -> epChip = n; sheet = null },
                )
            }
            WatchSheet.SETTINGS -> {
                // The small picture's own Settings (owner design round, 2026-12-02):
                // the comfort options, driven through the same shared state the full
                // screen uses — PlaybackHost for the timer and the equaliser, Settings
                // for everything kept — so a pick made here is the pick the full
                // screen finds, never a second copy of it. Quality, Audio and
                // Subtitles keep their homes in the full player's menus, one expand
                // away: their pick machinery is the full player's own, and a second,
                // divergent copy of it on this page is how the two screens would
                // start disagreeing about what is playing.
                when (settingsPage) {
                    1 -> DockSheet(
                        title = "Playback speed",
                        onClose = { sheet = null },
                        onBack = { settingsPage = 0 },
                        dockTop = sheetDockTop,
                    ) {
                        SPEED_STEPS.forEach { v ->
                            WatchRadioRow(speedRowLabel(v), Settings.playbackSpeed == v) {
                                Settings.updatePlaybackSpeed(v)
                                PlaybackHost.player(sheetContext).setPlaybackSpeed(v)
                                settingsPage = 0
                            }
                        }
                    }
                    2 -> DockSheet(
                        title = "Sleep timer",
                        onClose = { sheet = null },
                        onBack = { settingsPage = 0 },
                        dockTop = sheetDockTop,
                    ) {
                        WatchRadioRow("Off", !PlaybackHost.sleepAtEnd && PlaybackHost.sleepDeadline <= 0L) {
                            PlaybackHost.sleepDeadline = 0L; PlaybackHost.sleepMins = 0; PlaybackHost.sleepAtEnd = false
                            settingsPage = 0
                        }
                        listOf(15, 30, 60).forEach { mins ->
                            WatchRadioRow(
                                "$mins minutes",
                                !PlaybackHost.sleepAtEnd && PlaybackHost.sleepMins == mins && PlaybackHost.sleepDeadline > 0L,
                            ) {
                                PlaybackHost.sleepMins = mins
                                PlaybackHost.sleepDeadline = System.currentTimeMillis() + mins * 60000L
                                PlaybackHost.sleepAtEnd = false
                                settingsPage = 0
                            }
                        }
                        var sleepCustomMins by remember { mutableStateOf(45) }
                        var sleepEdit by remember { mutableStateOf(false) }
                        var sleepText by remember { mutableStateOf("45") }
                        val sleepCustomActive = !PlaybackHost.sleepAtEnd && PlaybackHost.sleepDeadline > 0L &&
                            PlaybackHost.sleepMins > 0 && PlaybackHost.sleepMins !in listOf(15, 30, 60)
                        WatchRadioRow("Custom", sleepCustomActive) {
                            PlaybackHost.sleepMins = sleepCustomMins
                            PlaybackHost.sleepDeadline = System.currentTimeMillis() + sleepCustomMins * 60000L
                            PlaybackHost.sleepAtEnd = false
                            settingsPage = 0
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Minutes", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp, modifier = Modifier.weight(1f))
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
                        WatchRadioRow(
                            if (isTv) "At the end of this episode" else "At the end of this movie",
                            PlaybackHost.sleepAtEnd,
                        ) {
                            PlaybackHost.sleepAtEnd = true; PlaybackHost.sleepDeadline = 0L; PlaybackHost.sleepMins = 0
                            settingsPage = 0
                        }
                    }
                    3 -> DockSheet(
                        title = "Equaliser",
                        onClose = { sheet = null },
                        onBack = { settingsPage = 0 },
                        dockTop = sheetDockTop,
                    ) {
                        val names = remember { PlaybackHost.eqPresetNames() }
                        var bandData by remember { mutableStateOf(PlaybackHost.eqBandData()) }
                        // Probe again every time the page opens (owner, fix round 3):
                        // a probe taken once while the player was not ready yet used
                        // to leave the Custom row missing for the whole visit.
                        LaunchedEffect(settingsPage) { bandData = PlaybackHost.eqBandData() }
                        var levels by remember(bandData) { mutableStateOf(bandData?.levels ?: emptyList()) }
                        WatchRadioRow("Off", Settings.eqPreset == -1) {
                            Settings.updateEqPreset(-1); PlaybackHost.applyEq(); settingsPage = 0
                        }
                        names.forEachIndexed { i, name ->
                            WatchRadioRow(name, Settings.eqPreset == i) {
                                Settings.updateEqPreset(i); PlaybackHost.applyEq(); settingsPage = 0
                            }
                        }
                        if (bandData != null) {
                            WatchRadioRow("Custom", Settings.eqPreset == -2) {
                                PlaybackHost.activateCustom()
                                levels = PlaybackHost.eqBandData()?.levels ?: levels
                            }
                            if (Settings.eqPreset == -2) {
                                Spacer(Modifier.height(8.dp))
                                // The same vertical faders as the big picture (owner,
                                // fix round 3) — the small sheet used to carry only the
                                // row, no way to mix at all.
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    bandData!!.freqsHz.forEachIndexed { b, hz ->
                                        dev.sourovstore.moviehouse.ui.player.EqFader(
                                            label = dev.sourovstore.moviehouse.ui.player.eqFreqLabel(hz),
                                            levelMb = levels.getOrElse(b) { 0 },
                                            minMb = bandData!!.minMb, maxMb = bandData!!.maxMb,
                                        ) { v ->
                                            val next = levels.toMutableList()
                                            while (next.size <= b) next.add(0)
                                            next[b] = v
                                            levels = next
                                            PlaybackHost.setCustomBand(b, v, next)
                                        }
                                    }
                                }
                            }
                        }
                        if (names.isEmpty() && bandData == null) {
                            Text(
                                "This phone is not offering its equaliser right now. The film plays as it is.",
                                color = MhTextSecondary, fontSize = 12.sp, lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                    else -> DockSheet(
                        title = "Settings",
                        onClose = { sheet = null },
                        dockTop = sheetDockTop,
                    ) {
                        WatchSettingsRow("Playback speed", speedRowLabel(Settings.playbackSpeed)) { settingsPage = 1 }
                        WatchSettingsRow(
                            "Sleep timer",
                            when {
                                PlaybackHost.sleepAtEnd -> if (isTv) "End of episode" else "End of movie"
                                PlaybackHost.sleepDeadline > 0L -> "About " +
                                    ((PlaybackHost.sleepDeadline - System.currentTimeMillis()) / 60000L).coerceAtLeast(1L) + " min left"
                                else -> "Off"
                            },
                        ) { settingsPage = 2 }
                        WatchSettingsRow("Equaliser", when { Settings.eqPreset == -2 -> "Custom"; Settings.eqPreset >= 0 -> "On"; else -> "Off" }) { settingsPage = 3 }
                        WatchToggleRow("Night mode", Settings.nightMode) {
                            Settings.updateNightMode(!Settings.nightMode)
                        }
                        // Ambient rows hidden in 1.2.71 — see PlayerScreen.
                        WatchToggleRow("Background play", Settings.background) {
                            val v = !Settings.background
                            Settings.updateBackground(v)
                            BackgroundPlay.onSwitch(sheetContext, v)
                        }
                    }
                }
            }
            null -> {}
        }

        trailer?.let { url ->
            TrailerPlayer(youtubeUrl = url, onClose = { trailer = null })
        }

        // The rationed ask itself (see leavePage): an invitation, never a wall —
        // "Not now" and a tap outside both simply finish the leaving.
        if (feedbackAsk) {
            AlertDialog(
                onDismissRequest = { feedbackAsk = false; onBack() },
                containerColor = Color(0xFF1C1D22),
                title = { Text("How was it?", color = Color.White, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Tell us how MovieHouse is doing — what worked, what did not. It goes straight to the team.",
                        color = MhTextSecondary, fontSize = 14.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = { feedbackAsk = false; onFeedback() }) {
                        Text("Give feedback", color = MhRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { feedbackAsk = false; onBack() }) {
                        Text("Not now", color = Color.White)
                    }
                },
            )
        }
    }

    // A Library title has no MovieBox subject: its own plain files (ui.downloads.LibraryDownloadSheet).
    if (dev.sourovstore.moviehouse.data.Lib.isLib(d.id)) downloadFor?.let { t ->
        dev.sourovstore.moviehouse.ui.downloads.LibraryDownloadSheet(
            type = d.type, id = d.id, title = shownTitle, poster = d.poster,
            runtimeMin = t.runtimeMin ?: d.runtime, season = t.season, episode = t.episode,
            episodeTitle = t.episodeTitle, dockTop = sheetDockTop, onClose = { downloadFor = null },
        )
    } else downloadFor?.let { t ->
        DownloadSheet(
            type = d.type,
            tmdbId = d.id,
            title = shownTitle,
            year = d.year,
            poster = d.poster,
            runtimeMin = t.runtimeMin ?: d.runtime,
            season = t.season,
            episode = t.episode,
            episodeTitle = t.episodeTitle,
            // MovieBox's own subject for this title, so the sheet reads the catalogue's download
            // list (every episode's real per-resolution size) instead of probing servers.
            subjectId = mbCard?.mbId ?: MbRegistry.get(d.id)?.subjectId,
            // Each episode's known runtime, a fallback for the row's duration when a file states none.
            episodeRuntimeMin = episodes?.episodes.orEmpty()
                .mapNotNull { e -> e.runtime?.let { e.number to it } }.toMap(),
            // Docked under the picture, on the one measurement the whole page shares.
            dockTop = sheetDockTop,
            onClose = { downloadFor = null },
        )
    }
}

/** A Settings sheet row that opens a sub-page: the name, its current value, a caret. */
@Composable
private fun WatchSettingsRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = MhTextSecondary, fontSize = 13.sp)
        Spacer(Modifier.width(6.dp))
        IconChevron(15.dp, MhTextSecondary)
    }
}

/** A Settings sub-page's radio row: the label, and a check in the brand red when picked. */
@Composable
private fun WatchRadioRow(label: String, chosen: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (chosen) Color.White else Color(0xFFD8D8D8),
            fontSize = 15.sp,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (chosen) IconCheck(18.dp, MhRed)
    }
}

/** A Settings sheet's switch row, drawn the same way the full screen draws its own. */
@Composable
private fun WatchToggleRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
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

@Composable
private fun BackChip(onBack: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
            .clickable { onBack() },
        contentAlignment = Alignment.Center
    ) { IconBack(20.dp) }
}

@Composable
private fun Hero(d: TitleDetail, playable: Boolean = true, onPlayHere: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(16f / 10f)
            .then(if (playable) Modifier.clickable { onPlayHere() } else Modifier)
    ) {
        WideArtwork(
            backdrop = d.backdrop,
            poster = d.posterOrNull(),
            contentDescription = d.title,
            modifier = Modifier.fillMaxSize(),
            // The hero already carries two gradients over it, so its own scrim is lighter.
            scrim = 0.22f,
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    0.30f to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.55f),
                    1f to MhBg
                )
            )
        )
        // The play badge is drawn only where there is something to play.
        if (playable) {
            Box(Modifier.align(Alignment.Center).size(58.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f)), contentAlignment = Alignment.Center) {
                IconPlay(24.dp, Color.White)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (d.logo != null) {
                AsyncImage(
                    model = d.logo,
                    contentDescription = d.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.72f).heightIn(max = 86.dp).align(Alignment.BottomStart)
                )
            } else {
                Text(
                    d.title.uppercase(),
                    color = Color.White,
                    fontSize = 26.sp,
                    lineHeight = 29.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.BottomStart)
                )
            }
        }
    }
}

private fun TitleDetail.posterOrNull() = poster

/**
 * One line of facts, in the reference app's order and spelling:
 * `(star) 7.7 | 2024 | United States | Biography | 4 seasons`.
 *
 * It replaces a two-line arrangement of badges (a boxed HD, a boxed certificate, the
 * genres on a line of their own) that the owner's screenshots show their page does not
 * have. Every piece is drawn only when the library really published it.
 */
@Composable
private fun MetaRow(d: TitleDetail) {
    val bits = buildList {
        d.year?.let { add(it) }
        d.countries.firstOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        d.genres.firstOrNull()?.takeIf { it.isNotBlank() }?.let { add(it) }
        val length = if (d.type == "tv") {
            (d.numberOfSeasons ?: d.seasons.size.takeIf { it > 0 })
                ?.let { n -> if (n == 1) "1 season" else "$n seasons" }
        } else d.runtime?.let { r -> "${r / 60}h ${r % 60}m" }
        length?.let { add(it) }
    }
    val score = d.score?.takeIf { it > 0.0 }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (score != null) {
            // A drawn star, never the character: Android's emoji font claims U+2605.
            IconStar(12.dp)
            Spacer(Modifier.width(3.dp))
            Text(
                String.format("%.1f", score),
                color = Color(0xFFF5C518), fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (bits.isNotEmpty()) {
                Text("  |  ", color = Color(0xFF4A4A4A), fontSize = 12.sp)
            }
        }
        Text(
            bits.joinToString("  |  "),
            color = MhTextSecondary, fontSize = 12.5.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BigButton(
    label: String,
    bg: Color,
    fg: Color,
    download: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(4.dp)).background(bg)
            .clickable { onClick() },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (download) Icon(Icons.Rounded.Download, null, tint = fg, modifier = Modifier.size(19.dp)) else Icon(Icons.Rounded.PlayArrow, null, tint = fg, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CreditLine(label: String, value: String) {
    Text(
        "$label: $value",
        color = Color(0xFF777777),
        fontSize = 11.sp,
        lineHeight = 16.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun ActionRow(inList: Boolean, onList: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        ActionItem(if (inList) "My List" else "My List", inList, onList) {
            if (inList) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(23.dp)) else Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(23.dp))
        }
        Spacer(Modifier.width(34.dp))
        ActionItem("Rate", false, {}) { Icon(Icons.Rounded.ThumbUp, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(34.dp))
        ActionItem("Share", false, {}) { Icon(Icons.Rounded.Share, null, tint = Color.White, modifier = Modifier.size(21.dp)) }
    }
}

@Composable
private fun ActionItem(label: String, on: Boolean, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }.padding(horizontal = 4.dp)
    ) {
        icon()
        Spacer(Modifier.height(5.dp))
        Text(label, color = if (on) Color.White else MhTextSecondary, fontSize = 10.sp)
    }
}

@Composable
private fun TabBar(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column {
        HorizontalDivider(color = Divider, thickness = 1.dp)
        Row(Modifier.fillMaxWidth().padding(start = 12.dp)) {
            tabs.forEachIndexed { i, t ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSelect(i) }.padding(horizontal = 10.dp)
                ) {
                    Box(
                        Modifier.height(3.dp).width(48.dp)
                            .background(if (i == selected) MhRed else Color.Transparent)
                    )
                    Spacer(Modifier.height(11.dp))
                    Text(
                        t,
                        color = if (i == selected) Color.White else MhTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Spacer(Modifier.height(11.dp))
                }
            }
        }
    }
}

/**
 * Which season is being read, said out loud.
 *
 * It used to be the words "Season 1" with a small arrow after them, which is a control
 * only somebody who already knows it is a control will press. A series with eight seasons
 * therefore read as a series with one. It is a framed button now, the way Netflix draws
 * it, carrying the season's own name and how many episodes are in it, and the list it
 * opens marks where you are and counts every season it offers.
 */
@Composable
private fun SeasonPicker(d: TitleDetail, season: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val here = d.seasons.firstOrNull { it.number == season }
    val label = here?.name?.ifBlank { null } ?: "Season $season"
    val count = here?.episodes ?: 0
    Box(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 8.dp)) {
        Row(
            Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.10f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                .clickable { open = true }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (count > 0) {
                Spacer(Modifier.width(8.dp))
                Text(
                    if (count == 1) "1 episode" else "$count episodes",
                    color = MhTextSecondary, fontSize = 12.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            TriangleGlyph(TriangleDir.Down, 11.dp, Color.White)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(MhSurface)) {
            d.seasons.forEach { s ->
                val on = s.number == season
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                s.name.ifBlank { "Season ${s.number}" },
                                color = if (on) MhRed else Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal
                            )
                            if (s.episodes > 0) {
                                Spacer(Modifier.width(8.dp))
                                Text("${s.episodes}", color = MhTextSecondary, fontSize = 12.sp)
                            }
                        }
                    },
                    onClick = { onPick(s.number); open = false }
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(e: Episode, onPlay: () -> Unit, onDownload: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { onPlay() }.padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                AsyncImage(
                    model = MbImg.thumb(e.still),
                    contentDescription = e.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.width(126.dp).aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(3.dp)).background(MhCard)
                )
                Box(
                    Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) { IconPlay(12.dp, Color.White) }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "${e.number}. ${e.name}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                e.runtime?.let { Text("${it}m", color = MhTextSecondary, fontSize = 11.sp) }
            }
            // Every episode can be taken on its own — the same thing Netflix puts beside
            // each row, and the reason a series is worth downloading at all.
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { onDownload() },
                contentAlignment = Alignment.Center
            ) { IconDownloads(18.dp, Color.White) }
        }
        e.overview?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(7.dp))
            Text(it, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Trailer plus the deep metadata block: this is where MovieHouse goes past the big platforms. */
@Composable
private fun TrailersAndAbout(d: TitleDetail, onTrailer: (String?) -> Unit) {
    // The trailer starts where its artwork is, exactly as a film or an episode does from
    // the hero (R-P8). It used to take over the whole screen, and the picture never
    // arrived at all.
    var playingTrailer by remember(d.id) { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
        if (d.trailer != null) {
            Text("Trailer", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(3.dp)).background(MhCard)
            ) {
                if (playingTrailer) {
                    TrailerSurface(youtubeUrl = d.trailer.orEmpty(), modifier = Modifier.matchParentSize(), poster = d.backdrop)
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp)
                            .clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                            .clickable { playingTrailer = false },
                        contentAlignment = Alignment.Center
                    ) { IconClose(13.dp, Color.White) }
                } else {
                    AsyncImage(
                        model = MbImg.wide(d.backdrop),
                        contentDescription = "Trailer",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        Modifier.matchParentSize().clickable { playingTrailer = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                            contentAlignment = Alignment.Center
                        ) { IconPlay(20.dp, Color.White) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Text("About ${d.title}", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        d.cast.takeIf { it.isNotEmpty() }?.let { About("Cast", it.joinToString(", ") { c -> c.name }) }
        d.crew.forEach { g -> About(g.job, g.names.joinToString(", ")) }
        d.networks.takeIf { it.isNotEmpty() }?.let { About("Network", it.joinToString(", ")) }
        d.watchOn.takeIf { it.isNotEmpty() }?.let { About("Also streaming on", it.joinToString(", ")) }
        if (d.score != null) About("Score", String.format("%.1f / 10 from %,d votes", d.score, d.votes ?: 0))
        d.genres.takeIf { it.isNotEmpty() }?.let { About("Genres", it.joinToString(", ")) }
        d.keywords.takeIf { it.isNotEmpty() }?.let { About("This title is", it.joinToString(", ")) }
        d.releaseDate?.let { About("Released", it) }
        d.status?.let { About("Status", it) }
        d.originalTitle?.takeIf { it != d.title }?.let { About("Original title", it) }
        d.languages.takeIf { it.isNotEmpty() }?.let { About("Languages", it.joinToString(", ")) }
        d.countries.takeIf { it.isNotEmpty() }?.let { About("Country", it.joinToString(", ")) }
        d.companies.takeIf { it.isNotEmpty() }?.let { About("Studio", it.joinToString(", ") { c -> c.name }) }
        d.budget?.takeIf { it > 0 }?.let { About("Budget", money(it)) }
        d.revenue?.takeIf { it > 0 }?.let { About("Box office", money(it)) }
        d.numberOfEpisodes?.let { About("Episodes", it.toString()) }
        d.collection?.let { About("Part of", it.name) }
        d.imdbId?.let { About("IMDb", it) }
        d.lastAirDate?.let { About("Last aired", it) }
        Spacer(Modifier.height(8.dp))
        Text(
            "Maturity rating: ${d.certification ?: "NR"}",
            color = MhTextSecondary,
            fontSize = 11.sp
        )
    }
}

/** Faces, names and the roles they actually played. Nothing here is filled in by guesswork. */
@Composable
private fun CastRail(cast: List<CastMember>) {
    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) {
        Text(
            "Cast",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(cast.take(25)) { c ->
                Column(Modifier.width(74.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (c.photo != null) {
                        AsyncImage(
                            model = MbImg.thumb(c.photo),
                            contentDescription = c.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(64.dp).clip(CircleShape).background(MhCard)
                        )
                    } else {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).background(MhCard),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                c.name.take(1).uppercase(),
                                color = MhTextSecondary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        c.name,
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    if (c.character.isNotBlank()) {
                        Text(
                            c.character,
                            color = Color(0xFF777777),
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                    c.episodes?.takeIf { it > 0 }?.let {
                        Text("$it eps", color = Color(0xFF5A5A5A), fontSize = 9.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun About(label: String, value: String) {
    Row(Modifier.padding(bottom = 7.dp)) {
        Text("$label: ", color = Color(0xFF777777), fontSize = 12.sp)
        Text(value, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
    }
}

private fun money(v: Long): String = when {
    v >= 1_000_000_000 -> String.format("$%.2fB", v / 1_000_000_000.0)
    v >= 1_000_000 -> String.format("$%.1fM", v / 1_000_000.0)
    else -> "$$v"
}

/** What a download sheet was opened for. A film has nulls; an episode carries its own name. */
internal data class DownloadTarget(
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val runtimeMin: Int?,
)

/**
 * The last few title pages, as they were last drawn.
 *
 * Twelve of them, oldest dropped: enough that a viewer moving between a title, its player and
 * back finds the page instantly, small enough that it can never be the reason this app is
 * holding memory. Process-lifetime on purpose — a new session should ask the gateway again.
 */
internal object DetailMemory {
    private const val MAX = 12
    private val byKey = LinkedHashMap<String, TitleDetail>()

    private fun key(type: String, id: Int) = "$type:$id"

    fun get(type: String, id: Int): TitleDetail? = synchronized(byKey) { byKey[key(type, id)] }

    fun put(type: String, id: Int, detail: TitleDetail) = synchronized(byKey) {
        val k = key(type, id)
        byKey.remove(k)
        byKey[k] = detail
        while (byKey.size > MAX) byKey.remove(byKey.keys.first())
    }
}

/**
 * The season a series page lands on once the title's seasons are known: the one the viewer
 * was watching (Continue watching / Watch history) when the title really has it, else the
 * first season listed — which is what the page always did.
 */
internal fun openingSeason(seasons: List<Int>, wanted: Int?): Int =
    wanted?.takeIf { it in seasons } ?: seasons.firstOrNull() ?: 1
