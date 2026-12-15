package dev.sourovstore.moviehouse.ui.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import dev.sourovstore.moviehouse.ui.common.IconChevron
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconDownload
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.EditionTitle
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.download.DownloadEntry
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadNotices
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadStarter
import dev.sourovstore.moviehouse.download.OfflineSubs
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.player.langBase
import dev.sourovstore.moviehouse.ui.player.subtitleLanguageName
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.download.catalogueIndex
import dev.sourovstore.moviehouse.download.catalogueRungs
import dev.sourovstore.moviehouse.download.catalogueStatesSize
import dev.sourovstore.moviehouse.download.defaultRung
import dev.sourovstore.moviehouse.download.downloadRungs
import dev.sourovstore.moviehouse.download.downloadSizeText
import dev.sourovstore.moviehouse.download.episodesAtRung
import dev.sourovstore.moviehouse.download.fileAtRung
import dev.sourovstore.moviehouse.download.isMovieDownload
import dev.sourovstore.moviehouse.download.isReady
import dev.sourovstore.moviehouse.download.missingAt
import dev.sourovstore.moviehouse.download.rowLine
import dev.sourovstore.moviehouse.download.rowsFromAnswers
import dev.sourovstore.moviehouse.download.rowTitle
import dev.sourovstore.moviehouse.download.seasonLabel
import dev.sourovstore.moviehouse.download.seasonNumbers
import dev.sourovstore.moviehouse.download.seasonEpisodeKeys
import dev.sourovstore.moviehouse.download.seasonRows
import dev.sourovstore.moviehouse.download.seasonRungs
import dev.sourovstore.moviehouse.download.seasonSheetTitle
import dev.sourovstore.moviehouse.download.withAnswers
import dev.sourovstore.moviehouse.download.withCatalogue
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MbAccent
import dev.sourovstore.moviehouse.ui.theme.MbSelected
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch

/**
 * The Download sheet, laid out the way the reference catalogue's own app lays it out.
 * =============================================================================
 * THE OWNER, 2026-09-22 (his verbatim Bengali sits above each rule in the files that hold it): our
 * Download list did not hold the right copies the reference app shows, tapping Download took a lot
 * of loading where the reference app takes none, a series answered *"No downloadable files are
 * listed for this title right now."*, the `1080P` tab's letters stacked on top of each other, the
 * sheet was tall enough to climb over the video, and — worst of all — nothing actually downloaded:
 * no notification, nothing in Downloads.
 *
 * Every one of those has its own rule, in its own file, with a test:
 *
 *  - the files a season really has: [MovieBoxMobile.seasonPlansFrom] + [seasonRows]
 *    (MovieBox's own `season-info`, so the list is there the instant the sheet opens);
 *  - one episode's real file and its measured size: [MovieBoxClient.episodeFilesOf] +
 *    [MovieBoxClient.measuredBytes];
 *  - a download that actually starts: [DownloadStarter.progressiveFile] / [DownloadStarter.startFile];
 *  - the notification and its permission: [DownloadNotices];
 *  - the `[Hindi]`/`[Tamil]` tag that follows the chosen audio: [EditionTitle];
 *  - the tabs that cannot break their labels: [ResolutionTab] in a scrolling row;
 *  - the sheet docked under the player: [SheetDock].
 *
 * MovieHouse has no membership/purchase system (unlike the reference app's crown / "Unlock HD" /
 * "Free downloads: N" quota), so every quality here is simply downloadable: the action is always
 * the red Download button, nothing is locked. The layout is otherwise matched to the reference.
 *
 * The visible layout lives in [DownloadSheetBody], stateless, so the What's-new page can screenshot
 * the very same UI with measured sample data — the picture cannot drift from what ships.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadSheet(
    type: String,
    tmdbId: Int,
    title: String,
    year: String?,
    poster: String?,
    runtimeMin: Int?,
    season: Int?,
    episode: Int?,
    episodeTitle: String?,
    subjectId: String?,
    episodeRuntimeMin: Map<Int, Int> = emptyMap(),
    /**
     * Where the pinned player's bottom edge is, so the sheet can dock directly under it and never
     * cover the picture (owner, 2026-09-22). 0 when there is no player above the sheet.
     */
    dockTop: Dp = 0.dp,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isSeries = type == "tv"

    var editions by remember { mutableStateOf<List<MovieBoxMobile.Dub>>(emptyList()) }
    var currentSubjectId by remember { mutableStateOf(subjectId.orEmpty()) }
    var files by remember { mutableStateOf<List<MovieBoxMobile.DownloadFile>>(emptyList()) }
    var plans by remember { mutableStateOf<List<MovieBoxMobile.SeasonPlan>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    var selectedRung by remember { mutableStateOf<Int?>(null) }
    var selectedKeys by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    /** Which subsheet is open, if any: the language list or the season list. Theirs has both. */
    var picker by remember { mutableStateOf<Picker?>(null) }
    var started by remember { mutableStateOf(false) }
    /** The season the sheet is showing, once the viewer picks one from the season list. */
    var chosenSeason by remember(currentSubjectId) { mutableStateOf<Int?>(null) }
    /** What went wrong when the viewer pressed Download, per episode. Never a silent skip. */
    var problems by remember { mutableStateOf<List<String>>(emptyList()) }

    /**
     * Every answer this edition has given, keyed season/episode — and each answer holds EVERY rung
     * the catalogue publishes for that episode. State, not a plain map, because the rows are built
     * from it: a new answer redraws the rows it belongs to, and a tab change redraws them all from
     * what is already here, with no ask at all (owner, 2026-09-23).
     */
    var answers by remember(currentSubjectId) {
        mutableStateOf<Map<Pair<Int, Int>, List<MovieBoxMobile.DownloadFile>>>(emptyMap())
    }
    /** Byte counts measured off the files themselves, for entries the catalogue publishes none for. */
    var measured by remember(currentSubjectId) { mutableStateOf<Map<String, Long>>(emptyMap()) }

    /**
     * What the origin's own per-rung listing publishes for this edition: every episode's size and
     * length at every rung it carries. The row's numbers come from here first — see
     * [withCatalogue] and [MovieBoxMobile.resourceCatalogue] for why ours used to differ from theirs.
     */
    var catalogue by remember(currentSubjectId) {
        mutableStateOf<List<MovieBoxMobile.CatalogueRung>>(emptyList())
    }
    val catalogued = remember(catalogue) { catalogueIndex(catalogue) }

    /*
     * THE PERMISSION NOBODY EVER ASKED FOR (owner, 2026-09-22)
     * -------------------------------------------------------------------------
     * *"এখানে ডাউনলোড দিলে আগেরমতো করে নোটিফিকেশনও দেখাচ্ছে না"*. `POST_NOTIFICATIONS` was in the
     * manifest and never requested, so on Android 13+ the progress line could not be shown at all.
     * It is asked here, once, at the moment the viewer starts a download — and the download starts
     * either way: a refused permission is a quieter phone, never a refused download.
     */
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val close: () -> Unit = { onClose() }

    // The editions this title has, once — the same list the player's language menu uses. A title
    // with a single edition simply shows no dropdown.
    LaunchedEffect(subjectId) {
        val sid = subjectId
        if (sid.isNullOrBlank()) return@LaunchedEffect
        editions = runCatching { MovieBoxClient.editionsOf(sid) }.getOrElse { emptyList() }
    }

    // The chosen edition's own list, from one read, plus (for a series) the season shape MovieBox
    // publishes. Re-runs when the language changes, and that is the only "loading" the sheet shows.
    LaunchedEffect(currentSubjectId) {
        val sid = currentSubjectId
        if (sid.isBlank()) { loading = false; failure = "No downloads are available for this title."; return@LaunchedEffect }
        loading = true
        problems = emptyList()
        Downloads.init(context)
        val (f, p, cat) = coroutineScope {
            val a = async { runCatching { MovieBoxClient.downloadFilesOf(sid) }.getOrElse { emptyList() } }
            val b = async {
                if (isSeries) runCatching { MovieBoxClient.seasonPlansOf(sid) }.getOrElse { emptyList() }
                else emptyList()
            }
            // Their own published numbers for this edition, in the same round of asks, so the
            // rows can be right the first time they are drawn (owner, 2026-09-24).
            val c = async { runCatching { MovieBoxClient.catalogueOf(sid) }.getOrElse { emptyList() } }
            Triple(a.await(), b.await(), c.await())
        }
        catalogue = cat
        /*
         * A FILM WHOSE SUBJECT ANSWER LISTS NOTHING IS STILL ASKED THE OTHER WAY
         * ---------------------------------------------------------------------------------
         * `subject-api/get` is one of three families MovieBox publishes files in, and for some
         * titles it is empty while `play-info`'s own `resources[]` holds the whole film (measured
         * in this codebase on 39 movies: two had files in only one of the families). The sheet
         * used to stop at the first empty answer and tell the viewer there was nothing. It now
         * asks the same path that PLAYS the title — so "what plays can be saved" is true rather
         * than hoped for.
         */
        val film = if (f.isEmpty() && p.isEmpty() && !isSeries) {
            runCatching { MovieBoxClient.episodeFilesOf(sid, 0, 0, runtimeMin) }.getOrElse { emptyList() }
        } else emptyList()
        files = f.ifEmpty { film }
        plans = p
        val all = files
        // A tab is a rung the origin itself publishes: their listing first (it is the list the
        // reference app's own tabs are built from), then the season's, then whatever a file names.
        val openingSeason = seasonOf(p, season)
        val rungs = catalogueRungs(
            cat.filter { p.isEmpty() || it.se == openingSeason || it.se == 0 }
        ).ifEmpty {
            if (p.isNotEmpty()) seasonRungs(p, openingSeason) else downloadRungs(all)
        }
        selectedRung = selectedRung?.takeIf { it in rungs } ?: defaultRung(rungs)
        selectedKeys = emptySet()
        loading = false
        failure = if (all.isEmpty() && p.isEmpty()) {
            "No downloadable files are listed for this title right now."
        } else null
    }

    val currentEdition = editions.firstOrNull { it.subjectId == currentSubjectId }
        ?: editions.firstOrNull { it.original }
    val currentEditionName = currentEdition?.name ?: "Original Audio"
    /** The title with the chosen edition's language on it — `Irumudi [Tamil]` (owner, 2026-09-22). */
    val editionTitle = remember(title, currentEdition?.subjectId) {
        if (currentEdition == null) title else EditionTitle.display(title, currentEdition)
    }

    /** The season on screen: the one the viewer picked, else the one the page opened with. */
    val seasonNow = remember(plans, season, chosenSeason) { seasonOf(plans, chosenSeason ?: season) }
    /** Every season the catalogue publishes for this edition — the season picker's own list. */
    val seasonList = remember(plans) { seasonNumbers(plans) }
    /*
     * A TAB THE OTHER DOOR FOUND IS STILL A TAB (2026-09-23)
     * ---------------------------------------------------------------------------------------------
     * A film's tabs used to come only from the subject-level list. When that one family answers
     * nothing — which is exactly what happens to a film whose phone-door read fails — the sheet had
     * no tabs at all and therefore no rows, while the TV door was holding 360p/480p/1080p for the
     * same film (measured across 74 films and 125 episodes on 2026-09-23: every one of them
     * answered there). The rungs a per-episode answer names are therefore tabs too.
     */
    val rungs = remember(files, plans, seasonNow, answers, catalogue) {
        val fromAnswers = answers.values.flatten().mapNotNull { it.height?.takeIf { h -> h > 0 } }
        /*
         * THE TABS ARE THEIR TABS (owner, 2026-09-24)
         * -----------------------------------------------------------------------------------
         * The catalogue names the rungs it really carries (Neagley: 480 and 1080; Irumudi:
         * 360/480/720/1080 — both exactly the tabs his recordings show in the reference app).
         * A DASH manifest, on the other hand, advertises every representation it happens to
         * hold, which is how a tab with no size at all could appear where the origin lists no
         * such rung (measured 2026-09-24 on Mandaadi 480P and Hanuman Ansh 720P). So when the
         * catalogue answers, the catalogue decides; when it does not, nothing changes.
         */
        // A rung of another season is not this season's tab: their listing carries the whole
        // subject, so it is read for the season on screen (a film's rows are se 0).
        val here = catalogue.filter { plans.isEmpty() || it.se == seasonNow || it.se == 0 }
        (catalogueRungs(here) + fromAnswers).distinct().sorted().ifEmpty {
            if (plans.isNotEmpty()) seasonRungs(plans, seasonNow).ifEmpty { downloadRungs(files) }
            else downloadRungs(files)
        }
    }
    // A film with no subject-level list at all is still a film: its single row is named after the
    // title rather than being drawn as "E00" (see [rowsFromAnswers]).
    val isMovie = remember(files, plans, isSeries) {
        plans.isEmpty() && (isMovieDownload(files) || (files.isEmpty() && !isSeries))
    }

    // A rung that does not exist in the season now showing is not a rung: their own `season-info`
    // gives each season its own list (a season can carry 360/480/1080 and the next only 480).
    LaunchedEffect(rungs) {
        if (rungs.isEmpty()) return@LaunchedEffect
        if (selectedRung !in rungs) selectedRung = defaultRung(rungs)
    }

    /*
     * THE ROWS ARE BUILT FROM WHAT IS KNOWN, NOT FROM WHAT WAS JUST ASKED (owner, 2026-09-23)
     * -------------------------------------------------------------------------------------------
     * One pure expression: the season's episodes as `season-info` counts them, with every answered
     * episode's copy AT THIS RUNG merged in ([withAnswers]) and its measured size if the catalogue
     * published none. Changing the tab re-runs only this — no network, so the size and the length
     * are there the instant the tab changes, which is the flicker he filmed.
     */
    val rows: List<DownloadEntry> = remember(
        files, plans, seasonNow, selectedRung, answers, measured, catalogued,
    ) {
        val h = selectedRung
        if (h == null) emptyList() else {
            val base = if (plans.isNotEmpty()) seasonRows(plans, files, seasonNow, h)
            else episodesAtRung(files, h).ifEmpty { rowsFromAnswers(answers, h) }
            // The file comes from whichever door answered; the NUMBERS come from the origin's own
            // per-rung listing whenever it states them (owner, 2026-09-24).
            withCatalogue(withAnswers(base, answers, h, measured), catalogued, h)
        }
    }
    /** Episodes whose answer arrived and holds no copy at this rung — said out loud, not hidden. */
    val missing = remember(rows, answers, selectedRung) {
        selectedRung?.let { missingAt(rows, answers, it) }.orEmpty()
    }
    /**
     * Every row still waiting for its answer. Derived, not a set that a loop keeps adding to and
     * removing from: a row is "being asked about" exactly while there is no answer for it, which is
     * also exactly when it has no size to show.
     */
    val resolving = remember(rows, answers) {
        rows.map { it.se to it.ep }.filter { it !in answers.keys }.toSet()
    }

    /*
     * EVERY EPISODE OF THE SEASON IS ASKED ABOUT, ONCE, WITH EVERY RUNG IN THE ANSWER
     * -------------------------------------------------------------------------------------------
     * *"এখানে কেনো যেনো কত Size এর ডাউনলোড হবে মানে MB/GB তা দেখায় না"* — the old loop asked for one
     * rung per episode and stopped at twelve episodes, so a tab change threw its answers away and a
     * long season never filled at all. This asks each episode of the season exactly once, four at a
     * time, and each answer carries every rung ([MovieBoxClient.episodeRungsOf]); a size the
     * catalogue does not publish is measured on the file itself. Nothing here depends on which tab
     * is selected, so switching tabs costs nothing.
     */
    LaunchedEffect(currentSubjectId, seasonNow, plans, files) {
        val sid = currentSubjectId.ifBlank { return@LaunchedEffect }
        if (selectedRung == null) return@LaunchedEffect
        val want = (if (plans.isNotEmpty()) seasonEpisodeKeys(plans, seasonNow)
        else episodesAtRung(files, selectedRung ?: 0).map { it.se to it.ep })
            .filter { it !in answers.keys }
        if (want.isEmpty()) return@LaunchedEffect
        for (batch in want.chunked(4)) {
            if (currentSubjectId != sid) return@LaunchedEffect
            coroutineScope {
                batch.map { key ->
                    async {
                        /*
                         * "checking size…" NEVER LASTS FOR EVER (owner, 2026-09-23)
                         * -------------------------------------------------------------------
                         * His 1.2.23 recording: E01 and E03 sat on "checking size…" while the
                         * others already said "Not available at 480P". That line is shown for a
                         * row with no ANSWER yet, so a round of asks that never returns leaves
                         * the row spinning silently. Every ask is bounded, and the result — even
                         * an empty one — is always written down, so a row ends up with numbers
                         * or with an honest "Not available", never with a permanent spinner.
                         *
                         * (2026-12-02: the per-row "checking size…" text itself is no longer
                         * drawn — the list carries one sheet-level progress line instead. The
                         * bound and the always-write rule stay exactly as they are: the rows'
                         * numbers and that line's completion both depend on every ask
                         * settling, one way or the other.)
                         */
                        val got = withTimeoutOrNull(25_000) {
                            runCatching {
                                MovieBoxClient.episodeRungsOf(
                                    sid, key.first, key.second,
                                    // What the season itself publishes, so a rung the app door
                                    // does not answer with is looked for at their other door too.
                                    wantRungs = rungs,
                                    detailPath = MbRegistry.get(tmdbId)?.detailPath.orEmpty(),
                                )
                            }.getOrElse { emptyList() }
                        } ?: emptyList()
                        answers = answers + (key to got)
                        // A copy whose own answer states no size is measured on the file itself,
                        // once — never estimated, and never asked for twice.
                        for (f in got) {
                            if (f.bytes > 0) continue
                            // Their listing already states this rung's size: measuring the copy we
                            // happen to hold would put a different number on the row than the one
                            // the origin publishes, which is the whole fault being fixed here.
                            if (catalogueStatesSize(catalogued, key.first, key.second, f.height ?: 0)) continue
                            // A manifest is not a file: a Range probe on `index.mpd` would answer
                            // with the few kilobytes of XML and the row would read "0.0MB", which
                            // is worse than no size at all. A dash rung shows its length only.
                            if (f.kind == "dash") continue
                            val ident = MovieBoxMobile.fileIdentity(f.url)
                            if (ident.isBlank() || measured.containsKey(ident)) continue
                            val bytes = runCatching { MovieBoxClient.measuredBytes(f.url, f.headers) }
                                .getOrDefault(0L)
                            if (bytes > 0) measured = measured + (ident to bytes)
                        }
                    }
                }.forEach { it.await() }
            }
        }
    }

    // A movie has nothing to choose between, so its single row is selected from the start.
    LaunchedEffect(rows, isMovie) {
        if (isMovie && rows.size == 1) selectedKeys = setOf(rows[0].se to rows[0].ep)
    }

    val selectedEntries = rows.filter { (it.se to it.ep) in selectedKeys }
    val totalBytes = selectedEntries.sumOf { it.bytes }

    /*
     * SUBTITLES SAVED WITH THE VIDEO (owner, 2026-09-29) — see download/OfflineSubs.kt.
     * The languages are the ones the origin publishes for the first file on the sheet (an
     * edition's episodes carry the same set); each download then fetches its own file's
     * captions in the ticked languages. Default: the viewer's subtitle language, if any.
     */
    val subProbe = rows.firstOrNull()
    var subOptions by remember(currentSubjectId) { mutableStateOf<List<SubtitleTrack>?>(null) }
    var subPicked by remember(currentSubjectId) { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(currentSubjectId, subProbe?.se, subProbe?.ep, subProbe?.resourceId) {
        val row = subProbe ?: return@LaunchedEffect
        if (subOptions?.isNotEmpty() == true) return@LaunchedEffect
        subOptions = OfflineSubs.languagesOf(
            runCatching { MovieBoxClient.captionsForFile(currentSubjectId, row.resourceId, row.se, row.ep) }
                .getOrDefault(emptyList())
        )
    }
    val subChosen: Set<String> = subPicked ?: run {
        val want = Settings.subtitleLanguage
        if (want == "Off") emptySet()
        else subOptions.orEmpty().filter { langBase(it.language) == langBase(want) }.map { langBase(it.language) }.toSet()
    }
    val subSummary = when {
        subOptions == null -> "Checking…"
        subOptions!!.isEmpty() -> "None published"
        subChosen.isEmpty() -> "Off"
        else -> subOptions!!.filter { langBase(it.language) in subChosen }
            .joinToString(", ") { subtitleLanguageName(it.language) }
    }

    /*
     * NEVER INSIDE THE PiP WINDOW (found in the lab, 2026-09-30). The sheet is drawn in the
     * watch page itself; when that page shrank into picture-in-picture the sheet shrank with
     * it and the floating window showed the Download sheet instead of the
     * film. While the page floats the sheet is simply not drawn; its choices are kept, and it
     * is back as it was when the window is opened full size again.
     */
    val floatingPage = run {
        var c: android.content.Context? = LocalContext.current
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        (c as? dev.sourovstore.moviehouse.ui.player.WatchActivity)?.inPip == true
    }
    if (floatingPage) return

    /*
     * IN THE PAGE, NOT IN A DIALOG (owner, 2026-12-02)
     * -------------------------------------------------------------------------
     * His recording of our own app: opening Download darkened the whole screen, the playing
     * video included — while in the reference app the sheet leaves the player completely
     * untouched, and it arrives the same way whether it holds one option or many. The dim was
     * the Dialog's own: a Dialog is a separate window, and its scrim covers everything behind
     * it, the picture included. The language picker on this same page is not a Dialog — its
     * scrim starts where the player ends — which is why the picture stayed bright there.
     *
     * So the sheet is drawn in the page, exactly like the pickers: the scrim exists only below
     * the player's bottom edge, a tap on it closes, and the panel's place and size come from
     * [dockTop] alone — never from how much content the sheet happens to hold.
     */
    androidx.activity.compose.BackHandler {
        if (picker != null) picker = null else close()
    }
    Box(
        Modifier.fillMaxSize().padding(top = dockTop).background(Color.Black.copy(alpha = 0.55f))
            .clickable { close() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(SheetBg)
                .clickable(enabled = false) { }
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 12.dp)
        ) {
                when (picker) {
                    Picker.SUBTITLES -> SubtitlePickList(
                        options = subOptions.orEmpty().map { langBase(it.language) to subtitleLanguageName(it.language) },
                        checked = subChosen,
                        onToggle = { code -> subPicked = if (code in subChosen) subChosen - code else subChosen + code },
                        onClose = { picker = null },
                    )
                    Picker.LANGUAGE -> PickList(
                        title = "Select language",
                        options = editions.map { it.name },
                        selected = editions.indexOfFirst { it.subjectId == currentSubjectId },
                        onPick = { i ->
                            val ed = editions.getOrNull(i)
                            if (ed != null && ed.subjectId != currentSubjectId) currentSubjectId = ed.subjectId
                            picker = null
                        },
                        onClose = { picker = null },
                    )
                    /*
                     * THE SEASON DROPDOWN (owner, 2026-09-23)
                     * -----------------------------------------------------------------------
                     * *"যেগুলোর Season আছে সেগুলোর Season এর Dropdown ও থাকবে [reference app] এর মতো
                     * করে"* — his Game of Thrones recording: a second pill beside the language,
                     * and a list titled "8 seasons" holding `Season 01` … `Season 08`. The
                     * seasons are the ones their own `season-info` publishes for this edition,
                     * so a season that is not in the catalogue cannot be picked.
                     */
                    Picker.SEASON -> PickList(
                        title = seasonSheetTitle(seasonList.size),
                        options = seasonList.map { seasonLabel(it) },
                        selected = seasonList.indexOf(seasonNow),
                        onPick = { i ->
                            seasonList.getOrNull(i)?.let { se ->
                                if (se != seasonNow) {
                                    chosenSeason = se
                                    selectedKeys = emptySet()
                                    problems = emptyList()
                                }
                            }
                            picker = null
                        },
                        onClose = { picker = null },
                    )
                    null -> DownloadSheetBody(
                        editionName = currentEditionName,
                        hasMultipleEditions = editions.size > 1,
                        seasonName = if (seasonList.size > 1) seasonLabel(seasonNow) else null,
                        multiSeason = seasonList.size > 1,
                        rungs = rungs,
                        selectedRung = selectedRung,
                        rows = rows,
                        isMovie = isMovie,
                        // THE TITLE STAYS ON THE MOVIE'S ROW (owner, 2026-12-02 16:07 — his final
                        // word, over Muse's no-title recommendation): what the Download sheet
                        // shows is correct as it is, and this round does not touch it.
                        movieTitle = editionTitle,
                        selectedKeys = selectedKeys,
                        episodeRuntimeMin = episodeRuntimeMin,
                        resolving = resolving,
                        missing = missing,
                        problems = problems,
                        loading = loading,
                        failure = failure,
                        started = started,
                        totalBytes = totalBytes,
                        selectedCount = selectedEntries.size,
                        onClose = close,
                        onOpenLanguages = { picker = Picker.LANGUAGE },
                        onOpenSeasons = { picker = Picker.SEASON },
                        subtitleSummary = subSummary,
                        onOpenSubtitles = if (subOptions.isNullOrEmpty()) null else ({ picker = Picker.SUBTITLES }),
                        onPickRung = { selectedRung = it; selectedKeys = emptySet(); problems = emptyList() },
                        onToggle = { e ->
                            val k = e.se to e.ep
                            selectedKeys = if (k in selectedKeys) selectedKeys - k else selectedKeys + k
                        },
                        onSelectAll = {
                            // The rows the sheet is showing, not only the ones
                            // already resolved: every row of this season.
                            val keys = rows.map { it.se to it.ep }.toSet()
                            selectedKeys = if (keys.all { it in selectedKeys }) selectedKeys - keys else selectedKeys + keys
                        },
                        allSelected = rows.isNotEmpty() && rows.all { (it.se to it.ep) in selectedKeys },
                        onDownload = {
                            started = true
                            problems = emptyList()
                            if (DownloadNotices.permissionNeeded(
                                    android.os.Build.VERSION.SDK_INT, DownloadNotices.granted(context),
                                )
                            ) {
                                runCatching { askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
                            }
                            scope.launch {
                                // Storage first (owner, fix round 3): a season is
                                // gigabytes, and a batch that runs out of room
                                // halfway leaves half a season and no error. The
                                // downloads live in filesDir/downloads, so that
                                // volume is the one that has to hold the total.
                                val free = android.os.StatFs(
                                    java.io.File(context.filesDir, "downloads").absolutePath
                                ).availableBytes
                                if (totalBytes > 0 && free < totalBytes) {
                                    started = false
                                    problems = listOf(
                                        "Not enough space on this phone — this selection needs " +
                                            (downloadSizeText(totalBytes) ?: "more space") + ", " +
                                            (downloadSizeText(free) ?: "none") + " free"
                                    )
                                    return@launch
                                }
                                val failures = startDownloads(
                                    context = context,
                                    entries = selectedEntries,
                                    rung = selectedRung ?: 0,
                                    type = type,
                                    tmdbId = tmdbId,
                                    title = editionTitle,
                                    poster = poster,
                                    editionSubjectId = currentSubjectId,
                                    editionCode = currentEdition?.code.orEmpty(),
                                    editionLabel = currentEditionName,
                                    seasonFallback = season,
                                    episodeFallback = episode,
                                    episodeTitle = episodeTitle,
                                    runtimeMinFallback = runtimeMin,
                                    episodeRuntimeMin = episodeRuntimeMin,
                                    known = answers,
                                    subLangs = subChosen,
                                )
                                started = false
                                if (failures.isEmpty()) close() else problems = failures
                            }
                        },
                    )
                }
        }
    }
}

/** Which of the sheet's two lists is open. Theirs has exactly these two (language, season). */
private enum class Picker { LANGUAGE, SEASON, SUBTITLES }

/** The season this sheet is about: the one the page asked for, clamped into what MovieBox has. */
private fun seasonOf(plans: List<MovieBoxMobile.SeasonPlan>, asked: Int?): Int {
    if (plans.isEmpty()) return asked ?: 0
    val want = asked ?: plans.first().se
    return if (plans.any { it.se == want }) want else plans.first().se
}

/** One resolved file put onto its row, keeping the row's own episode identity. */
private fun entryOf(row: DownloadEntry, f: MovieBoxMobile.DownloadFile): DownloadEntry =
    row.copy(
        bytes = f.bytes,
        url = f.url,
        codec = f.codec,
        vip = f.vip,
        resourceId = f.resourceId,
        durationSec = if (f.durationSec > 0) f.durationSec else row.durationSec,
        headers = f.headers,
        kind = f.kind,
    )

/**
 * The Download sheet's visible layout, with no network and no state of its own — every value is
 * passed in. Kept apart from [DownloadSheet] so the What's-new page can render this exact UI with
 * measured sample rows, the same way the audio menu and the shelf rows are shot.
 */
@Composable
internal fun DownloadSheetBody(
    editionName: String,
    hasMultipleEditions: Boolean,
    /** `Season 01` beside the language, on a title that has more than one season. Null hides it. */
    seasonName: String? = null,
    /** Whether the rows carry their season (`S01 E01`), which is what they do on such a title. */
    multiSeason: Boolean = false,
    rungs: List<Int>,
    selectedRung: Int?,
    rows: List<DownloadEntry>,
    isMovie: Boolean,
    movieTitle: String,
    selectedKeys: Set<Pair<Int, Int>>,
    episodeRuntimeMin: Map<Int, Int>,
    resolving: Set<Pair<Int, Int>> = emptySet(),
    missing: Set<Pair<Int, Int>> = emptySet(),
    problems: List<String> = emptyList(),
    loading: Boolean,
    failure: String?,
    started: Boolean,
    totalBytes: Long,
    selectedCount: Int,
    onClose: () -> Unit,
    onOpenLanguages: () -> Unit,
    onOpenSeasons: () -> Unit = {},
    onPickRung: (Int) -> Unit,
    onToggle: (DownloadEntry) -> Unit,
    /** Selects (or clears) every episode row; null hides the row (films). */
    onSelectAll: (() -> Unit)? = null,
    /** True when every episode row is already selected. */
    allSelected: Boolean = false,
    onDownload: () -> Unit,
    /** "English, বাংলা" / "Off" / "Checking…". Null hides the row (the What's-new render). */
    subtitleSummary: String? = null,
    onOpenSubtitles: (() -> Unit)? = null,
) {
    // Interior spacing is deliberately compact (owner, 2026-12-15): the sheet's size and
    // dock position are unchanged, but fixed header/card/footer space must leave the
    // episode list clearly visible on short screens as well as tall ones.
    Column(Modifier.fillMaxSize()) {
        // ---- Header: Download + close
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Download", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            IconClose(size = 20.dp, tint = MhDim, modifier = Modifier.clickable { onClose() })
        }
        Spacer(Modifier.height(6.dp))

        // ---- Resources card: uploader line + language dropdown + resolution tabs
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CardBg)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Resources", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text("Uploaded by MovieHouse", color = MhDim, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("?", color = MhDim, fontSize = 14.sp)
            }

            // The language pill and, on a title with more than one season, the season pill beside
            // it — the two dropdowns the reference app puts on this card, in that order.
            if (hasMultipleEditions || seasonName != null) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasMultipleEditions) {
                        SheetPill(label = editionName, onClick = onOpenLanguages)
                    }
                    if (seasonName != null) {
                        if (hasMultipleEditions) Spacer(Modifier.width(10.dp))
                        SheetPill(label = seasonName, onClick = onOpenSeasons)
                    }
                }
            }

            if (rungs.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                SheetDivider()
                Spacer(Modifier.height(6.dp))
                /*
                 * THE `1080P` TAB DOES NOT BREAK ITS LETTERS ANY MORE (owner, 2026-09-22)
                 * -----------------------------------------------------------------------
                 * *"আর ভাই এখানে দেখেন 1080p অপশনটা কেমন যেনো দেখাচ্ছে মানে পার্ফেক্টভাবে সিস্টেমটা
                 * করতে পারেন না"* — his video shows `1 0 8 0 P` stacked one character per line.
                 *
                 * Four tabs at 22.dp of padding on each side plus 12.dp between them is wider than
                 * a 360.dp phone, so the last tab was squeezed until its text wrapped. The row now
                 * scrolls sideways, the padding is measured to fit, and a label is one line by
                 * contract ([ResolutionTab]) — five rungs would scroll rather than break.
                 */
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    rungs.forEachIndexed { i, h ->
                        if (i > 0) Spacer(Modifier.width(10.dp))
                        ResolutionTab(label = "${h}P", selected = h == selectedRung) { onPickRung(h) }
                    }
                }
                if (subtitleSummary != null) {
                    Spacer(Modifier.height(8.dp))
                    SheetDivider()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .then(if (onOpenSubtitles != null) Modifier.clickable { onOpenSubtitles() } else Modifier)
                            .padding(top = 6.dp, bottom = 0.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Subtitles", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            subtitleSummary, color = MhTextSec, fontSize = 13.sp, maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        if (onOpenSubtitles != null) IconChevron(size = 16.dp, tint = MhTextSec)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ---- Episode list (or the single movie row), the part that fills the sheet
        Column(Modifier.weight(1f).fillMaxWidth()) {
            /*
             * ONE CALM SIGNAL FOR THE WHOLE LIST (owner design round, 2026-12-02)
             * -------------------------------------------------------------------------
             * His recording of the old sheet: every row carried its own "checking size…",
             * and as the per-episode answers landed at different moments the rows swapped
             * their second lines one by one — text flipping, and rows jumping as a line
             * appeared where there had been none. The asks themselves are NOT touched here
             * (same episodes, same order, same bounds — the download engine is correct and
             * stays exactly as it was); only what is DRAWN changed. While any row of the
             * view on screen still waits for its answer, this one slim line above the list
             * fills with the share of rows already answered, and a row itself shows its
             * real numbers or nothing at all — never a per-row spinner text.
             */
            if (!loading && failure == null && rows.isNotEmpty() && resolving.isNotEmpty()) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(RowBg)) {
                    Box(
                        Modifier
                            .fillMaxWidth((rows.size - resolving.size).toFloat() / rows.size)
                            .fillMaxHeight()
                            .background(Accent),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Snap the list to whole episode rows: a half-cut row at the
                // foot reads as broken (owner, 2026-12-15), so the viewport
                // ends exactly after a full row and scrolls by whole rows.
                val headerDp = if (!isMovie && rows.isNotEmpty() && onSelectAll != null) 37f else 0f
                val fitRows = ((maxHeight.value - headerDp) / 56f).toInt().coerceAtLeast(1)
                val snappedDp = if (rows.size <= fitRows) maxHeight.value else headerDp + fitRows * 56f
                when {
                    loading -> LoadingBadge()
                    failure != null -> Text(
                        failure, color = MhTextSec, fontSize = 13.sp, lineHeight = 19.sp,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    else -> Column(Modifier.fillMaxWidth().height(snappedDp.dp).verticalScroll(rememberScrollState())) {
                        // "Download all episodes" (owner, fix round 3): one tap
                        // ticks every row of this season at the sheet's chosen
                        // quality and dub — the batch rides the same per-episode
                        // path as a single tap, internals untouched. The footer
                        // already totals the selection's count and size.
                        if (!isMovie && rows.isNotEmpty() && onSelectAll != null) {
                            Row(
                                Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectAll() }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (allSelected) "Deselect all episodes" else "Download all episodes",
                                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "${rows.size} episodes",
                                    color = MhTextSec, fontSize = 12.sp,
                                )
                            }
                            SheetDivider()
                        }
                        rows.forEach { e ->
                            val key = e.se to e.ep
                            EpisodeRow(
                                entry = e,
                                isMovie = isMovie,
                                movieTitle = movieTitle,
                                multiSeason = multiSeason,
                                fallbackDurationSec = (episodeRuntimeMin[e.ep] ?: 0) * 60,
                                selected = key in selectedKeys,
                                unavailable = key in missing,
                                onToggle = { onToggle(e) },
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }

        // ---- Footer: selection summary + Download CTA
        SheetDivider()
        Spacer(Modifier.height(8.dp))
        if (problems.isNotEmpty()) {
            // Not one silent skip: whatever did not start is named here, in the sheet, and the
            // sheet stays open so the viewer can pick another rung or another language.
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                problems.take(4).forEach {
                    Text(it, color = MhRed, fontSize = 12.sp, lineHeight = 17.sp)
                }
                if (problems.size > 4) {
                    Text("+${problems.size - 4} more", color = MhRed, fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val summary = when {
                started -> "Starting…"
                selectedCount == 0 -> if (isMovie) "Select to download" else "Select episodes"
                else -> {
                    val sz = downloadSizeText(totalBytes)
                    if (isMovie) (sz ?: "")
                    else "$selectedCount selected" + (sz?.let { "  ·  $it" } ?: "")
                }
            }
            Text(summary, color = MhTextSec, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            DownloadCta(enabled = !started && selectedCount > 0, onClick = onDownload)
        }
    }
}

/**
 * One of the sheet's two lists — "Select language" and "N seasons" — drawn the same way, because
 * the reference app draws them the same way: a title, a close cross, and one full-width row per
 * option with the chosen one in the accent gradient. It scrolls, so eight seasons or ten dubs fit
 * on any screen while the sheet stays docked under the video.
 */
@Composable
internal fun PickList(
    title: String,
    options: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        IconClose(size = 20.dp, tint = MhDim, modifier = Modifier.clickable { onClose() })
    }
    Spacer(Modifier.height(12.dp))
    SheetDivider()
    Spacer(Modifier.height(12.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (on) Modifier.background(AccentBrush) else Modifier.background(RowBg))
                    .clickable { onPick(i) }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    color = if (on) Accent else MhTextSec,
                    fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The caption languages to save with the video: tick any number, a check on the ticked rows. */
@Composable
private fun ColumnScope.SubtitlePickList(
    options: List<Pair<String, String>>,
    checked: Set<String>,
    onToggle: (String) -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Subtitles", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        IconClose(size = 20.dp, tint = MhDim, modifier = Modifier.clickable { onClose() })
    }
    Spacer(Modifier.height(6.dp))
    Text(
        "Saved with the video, so they play without internet.",
        color = MhTextSec, fontSize = 12.sp,
    )
    Spacer(Modifier.height(12.dp))
    SheetDivider()
    Spacer(Modifier.height(12.dp))
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        options.forEach { (code, label) ->
            val on = code in checked
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (on) Modifier.background(AccentBrush) else Modifier.background(RowBg))
                    .clickable { onToggle(code) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label, color = if (on) Accent else MhTextSec, fontSize = 15.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                if (on) dev.sourovstore.moviehouse.ui.common.IconCheck(size = 18.dp, tint = Accent)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CtaBrush)
            .clickable { onClose() }
            .padding(vertical = 13.dp),
        contentAlignment = Alignment.Center,
    ) { Text("Done", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
}

/** A dropdown pill on the Resources card: the language, or the season. */
@Composable
private fun SheetPill(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PillBg)
            .border(1.dp, PillBorder, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White, fontSize = 13.sp, maxLines = 1, softWrap = false)
        Spacer(Modifier.width(8.dp))
        IconChevron(size = 16.dp, tint = MhTextSec, modifier = Modifier.rotate(90f))
    }
}

@Composable
private fun EpisodeRow(
    entry: DownloadEntry,
    isMovie: Boolean,
    movieTitle: String,
    multiSeason: Boolean = false,
    fallbackDurationSec: Int,
    selected: Boolean,
    unavailable: Boolean = false,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).clickable(enabled = !unavailable, onClick = onToggle).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Selection circle: a bordered ring when off, the accent filled with a dot when on.
        Box(
            Modifier.size(22.dp).clip(RoundedCornerShape(11.dp))
                .then(
                    if (selected) Modifier.background(MhRed)
                    else Modifier.border(2.dp, MhDim, RoundedCornerShape(11.dp))
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(Color.White))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                if (isMovie) movieTitle else rowTitle(entry.se, entry.ep, multiSeason),
                color = if (unavailable) MhDim else Color.White,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            // Real numbers only, in their own layout: `149.3MB | 57:22` — the catalogue's size (or
            // the file's own measured one) and the copy's length. A row still being asked about
            // shows nothing, the way their list is blank until it is filled; a row the origin turns
            // out to have no copy of at this rung says exactly that. See [rowLine].
            //
            // The line's slot is ONE FIXED HEIGHT whether the numbers have landed or not
            // (owner design round, 2026-12-02): the old row drew no line at all until it could
            // draw "checking size…", then swapped that for the numbers — so every answer that
            // landed grew or shrank its row and the list jumped under the viewer's thumb.
            // Now the slot is always there and only its text changes.
            val line = rowLine(
                bytes = entry.bytes,
                durationSec = entry.durationSec,
                fallbackDurationSec = fallbackDurationSec,
                height = entry.height,
                unavailable = unavailable,
            )
            Text(
                line, color = MhTextSec, fontSize = 12.sp, lineHeight = 17.sp, maxLines = 1,
                modifier = Modifier.height(19.dp),
            )
        }
    }
}

@Composable
private fun ResolutionTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(if (selected) Modifier.background(AccentBrush) else Modifier.background(PillBg))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Accent else MhTextSec,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            // The label is one line, by contract: this is the `1080P` bug the owner filmed.
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DownloadCta(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .then(if (enabled) Modifier.background(CtaBrush) else Modifier.background(Color(0xFF2A2B31)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconDownload(size = 18.dp, tint = if (enabled) Color.White else MhDim)
            Spacer(Modifier.width(8.dp))
            Text(
                "Download",
                color = if (enabled) Color.White else MhDim,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun LoadingBadge() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Accent, modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
            Spacer(Modifier.height(10.dp))
            Text("Loading…", color = MhTextSec, fontSize = 13.sp)
        }
    }
}

@Composable
private fun SheetDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF262730)))
}

/**
 * Starts a download for each chosen row, and returns what did NOT start.
 *
 * Three things are different from the version the owner tested, and each of them was a reason
 * nothing appeared in Downloads:
 *
 * ১. A whole file is queued as a whole file ([DownloadStarter.startFile]) instead of being pushed
 *    through [DownloadHelper], which cannot read a progressive mp4 at all in Media3 1.11.0.
 * ২. What is written down is what the viewer tapped: `chosenHeight` is the rung of the row, never a
 *    height read back out of an empty plan, and `chosenLang` is the edition they chose.
 * ৩. A row whose file is not known yet is resolved here, and anything that still has no file is
 *    RETURNED as a problem instead of being skipped in silence.
 */
@androidx.annotation.OptIn(UnstableApi::class)
private suspend fun startDownloads(
    context: android.content.Context,
    entries: List<DownloadEntry>,
    rung: Int,
    type: String,
    tmdbId: Int,
    title: String,
    poster: String?,
    editionSubjectId: String,
    editionCode: String,
    editionLabel: String,
    seasonFallback: Int?,
    episodeFallback: Int?,
    episodeTitle: String?,
    runtimeMinFallback: Int?,
    episodeRuntimeMin: Map<Int, Int>,
    /** The rungs already answered for, per episode — the sheet's own answers, not asked again. */
    known: Map<Pair<Int, Int>, List<MovieBoxMobile.DownloadFile>>,
    /** Caption languages (ISO base codes) to save beside each video. */
    subLangs: Set<String> = emptySet(),
): List<String> {
    val problems = mutableListOf<String>()
    for (entry in entries) {
        val name = if (entry.ep > 0) "E%02d".format(entry.ep) else title
        // Not resolved yet (the viewer was quicker than the background fill): ask now — and this
        // time down the deep path, which also looks where the player looks.
        var row = entry
        if (!isReady(row)) {
            val key = row.se to row.ep
            val cached = known[key]?.let { fileAtRung(it, row.height) }
            val pick = cached ?: runCatching {
                MovieBoxClient.episodeFilesOf(
                    editionSubjectId, row.se, row.ep, episodeRuntimeMin[row.ep] ?: runtimeMinFallback,
                )
            }.getOrElse { emptyList() }.let { fileAtRung(it, row.height) }
            if (pick == null) {
                problems.add("$name — no ${row.height}P copy is published for this episode")
                continue
            }
            row = entryOf(row, pick)
        }
        val se = row.se.takeIf { it > 0 } ?: seasonFallback
        val ep = row.ep.takeIf { it > 0 } ?: episodeFallback
        val runtimeSec = when {
            row.durationSec > 0 -> row.durationSec
            (episodeRuntimeMin[row.ep] ?: 0) > 0 -> episodeRuntimeMin[row.ep]!! * 60
            else -> (runtimeMinFallback ?: 0) * 60
        }
        // The rung the viewer tapped is the rung that is taken and the rung that is recorded.
        val height = row.height.takeIf { it > 0 } ?: rung
        /*
         * A RUNG THAT LIVES INSIDE THE MANIFEST IS STILL A REAL DOWNLOAD (2026-09-23)
         * -------------------------------------------------------------------------------------
         * Neagley publishes ONE progressive copy per episode and an adaptive manifest holding
         * 1080/720/480. Marking the manifest's rungs as "mp4" would hand `index.mpd` to the
         * whole-file path, which cannot read it; saying they do not exist is what 1.2.23 did.
         * A dash rung therefore goes down Media3's DownloadHelper path, where the exact
         * representation is pinned with StreamKeys — the rung tapped is the rung stored.
         */
        val isDash = row.kind == "dash"
        /*
         * THE SHELF COUNTS THE FILE IT IS ACTUALLY SAVING (owner, 2026-09-24)
         * -------------------------------------------------------------------------------------
         * A row now prints the size the origin's own listing publishes for that rung, which is
         * the number the reference app prints. For a film the two are the same file and the same
         * number. For a series episode the copy any door will hand over can be their OTHER copy
         * of the same rung (their 480p h264, 261,957,899 B, where the listing describes their
         * 480p h265, 156,550,284 B — measured 2026-09-24; the listed copy's own URL is published
         * nowhere). "0% of about 149 MB" on a 262 MB transfer would be a wrong number on screen,
         * so the shelf is given the file's real length, asked of the file itself, and only falls
         * back to the row's number when the file will not say (a manifest never does).
         */
        val shelfBytes = if (isDash) {
            row.bytes
        } else {
            val onTheWire = runCatching { MovieBoxClient.measuredBytes(row.url, row.headers) }
                .getOrDefault(0L)
            if (onTheWire > 0) onTheWire else row.bytes
        }
        val src = PlaySource(
            id = "mb-dl:$editionSubjectId:${row.se}:${row.ep}:$height:" +
                row.url.substringBefore("?").takeLast(24),
            provider = "",
            label = editionLabel,
            quality = "${height}p",
            type = if (isDash) "dash" else "mp4",
            url = row.url,
            headers = row.headers,
            mime = if (isDash) "application/dash+xml" else "video/mp4",
            codec = row.codec,
            height = height,
            bytes = row.bytes,
            seconds = row.durationSec,
            origin = true,
        )
        val meta = DownloadMeta(
            title = title,
            poster = poster,
            type = type,
            tmdbId = tmdbId,
            // The edition's own subject id, so an expired signed URL for this exact file/language
            // can be re-resolved, and so the id below differs per language.
            mbId = editionSubjectId.ifBlank { MbRegistry.get(tmdbId)?.subjectId.orEmpty() },
            season = se,
            episode = ep,
            episodeTitle = episodeTitle,
            sourceId = src.id,
            provider = "",
            sourceType = if (isDash) "dash" else "mp4",
            chosenHeight = height,
            chosenLang = editionCode,
            chosenLangLabel = editionLabel,
            // The captions ticked on this sheet, so the downloaded copy opens with the
            // first of them on - the fetch below saves the files; this is what makes
            // the player choose one (see OfflineSubs.openingIndex).
            chosenSubLangs = subLangs.toList(),
            estimatedBytes = shelfBytes,
            durationSec = runtimeSec,
            headers = row.headers,
            createdAt = System.currentTimeMillis(),
        )
        val id = DownloadStarter.idFor(meta, height, editionCode)
        /*
         * NOT ENOUGH ROOM IS SAID BEFORE, NOT DISCOVERED AFTER (owner, 2026-09-29: *“ইউজারের Device
         * এর Storage কম থাকলে কি হবে”*). The check existed (TransferRate.fitsOnDisk) and nothing
         * called it, so a phone without room started the file and failed part-way. Now the size
         * is compared with the phone's real free space first, with Android's own headroom kept.
         */
        val free = TransferRate.freeBytes(context)
        if (!TransferRate.fitsOnDisk(shelfBytes.takeIf { it > 0 }, free)) {
            problems.add(
                "$name — not enough space on this phone (needs about " +
                    (sizeText(shelfBytes) ?: "?") + ", " + (sizeText(free) ?: "0 MB") + " free). " +
                    "Delete a download or free some space, then try again."
            )
            continue
        }
        PosterStore.keep(context, id, poster)
        DownloadShelf.claim(context, id)

        val queued = if (DownloadStarter.progressiveFile(src)) {
            // One file, no track selection to make: the whole file IS the download.
            DownloadStarter.startFile(context, src, meta, id) != null
        } else {
            val prepared = DownloadStarter.open(context, src, runtimeSec)
            if (prepared == null) false
            else {
                val quality = prepared.plan.qualities.firstOrNull { it.height == height }
                    ?: prepared.plan.qualities.firstOrNull()
                val audio = prepared.plan.audios.firstOrNull { it.isDefault }
                    ?: prepared.plan.audios.firstOrNull()
                DownloadStarter.start(context, prepared, quality, audio, meta, id) != null
            }
        }
        if (!queued) problems.add("$name — could not be started, try another language or rung")
        else OfflineSubs.fetchLater(context, id, editionSubjectId, row.resourceId, row.se, row.ep, subLangs)
    }
    return problems
}

// ---- Palette. THEIR SYSTEM, OUR COLOURS: the sheet copies the reference app's layout, but every
// accent is MovieHouse red on MovieHouse grey — never their cyan-green (see Theme.kt / PlayerLook.kt).
// Owner, 2026-09-22: "আমাদেরতো লাল কালার ... তাদের কালার নিলে আমাদের ব্রান্ডিং নষ্ট হয়". The selected-
// state tokens are reused from the player so the whole app reads as one.
private val SheetBg = Color(0xFF141519)
private val CardBg = Color(0xFF1E1F25)
private val RowBg = Color(0xFF23242B)
private val PillBg = Color(0xFF2A2B31)
private val PillBorder = Color(0xFF3A3B42)
private val MhTextSec = Color(0xFFB3B3B3)
private val MhDim = Color(0xFF6D6D6D)
// The text of a selected tab / language row and the loading spinner: our red, bright enough to read.
private val Accent = MbAccent
// The selected tab / language row fill: the player's deep-red selection gradient.
private val AccentBrush = MbSelected
// The Download button: our brand red with white text, in the reference app's pill shape.
private val CtaBrush = Brush.horizontalGradient(listOf(MhRed, MhRedDark))
