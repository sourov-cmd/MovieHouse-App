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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.defaultRung
import dev.sourovstore.moviehouse.download.downloadRungs
import dev.sourovstore.moviehouse.download.downloadSizeText
import dev.sourovstore.moviehouse.download.episodesAtRung
import dev.sourovstore.moviehouse.download.fileAtRung
import dev.sourovstore.moviehouse.download.isMovieDownload
import dev.sourovstore.moviehouse.download.isReady
import dev.sourovstore.moviehouse.download.runtimeText
import dev.sourovstore.moviehouse.download.seasonRows
import dev.sourovstore.moviehouse.download.seasonRungs
import dev.sourovstore.moviehouse.download.withResolved
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MbAccent
import dev.sourovstore.moviehouse.ui.theme.MbSelected
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    var showLanguages by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }
    var rows by remember { mutableStateOf<List<DownloadEntry>>(emptyList()) }
    /** Episodes being asked about right now, so the row can show it without a whole-sheet spinner. */
    var resolving by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    /** Episodes MovieBox turned out to have no file for at this rung — said out loud, not hidden. */
    var missing by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    /** What went wrong when the viewer pressed Download, per episode. Never a silent skip. */
    var problems by remember { mutableStateOf<List<String>>(emptyList()) }

    /** Everything already asked of MovieBox for this edition, keyed season/episode. */
    val episodeCache = remember(currentSubjectId) {
        mutableMapOf<Pair<Int, Int>, List<MovieBoxMobile.DownloadFile>>()
    }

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
        missing = emptySet()
        Downloads.init(context)
        val (f, p) = coroutineScope {
            val a = async { runCatching { MovieBoxClient.downloadFilesOf(sid) }.getOrElse { emptyList() } }
            val b = async {
                if (isSeries) runCatching { MovieBoxClient.seasonPlansOf(sid) }.getOrElse { emptyList() }
                else emptyList()
            }
            a.await() to b.await()
        }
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
        val rungs = if (p.isNotEmpty()) seasonRungs(p, seasonOf(p, season)) else downloadRungs(all)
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

    val seasonNow = remember(plans, season) { seasonOf(plans, season) }
    val rungs = remember(files, plans, seasonNow) {
        if (plans.isNotEmpty()) seasonRungs(plans, seasonNow).ifEmpty { downloadRungs(files) }
        else downloadRungs(files)
    }
    val isMovie = remember(files, plans) { plans.isEmpty() && isMovieDownload(files) }

    // The rows: a movie's single row, or the season's episodes from MovieBox's own count, each one
    // carrying whatever is already known about its file.
    LaunchedEffect(files, plans, seasonNow, selectedRung) {
        val h = selectedRung ?: run { rows = emptyList(); return@LaunchedEffect }
        val base = if (plans.isNotEmpty()) seasonRows(plans, files, seasonNow, h) else episodesAtRung(files, h)
        // Anything already resolved in this sheet stays resolved when the tab changes back.
        rows = base.map { r ->
            if (isReady(r)) r
            else episodeCache[r.se to r.ep]?.let { got -> fileAtRung(got, h)?.let { entryOf(r, it) } } ?: r
        }
        missing = emptySet()
    }

    /*
     * A SIZE ON THE ROW IS MEASURED OR ABSENT (owner's rule: "আনুমানিকভাবে কিছু করা যাবে না")
     * -------------------------------------------------------------------------------------------
     * For the titles whose subject answer carries per-episode files, every row already has its own
     * byte count and this does nothing. For a series like his Neagley — where that list is empty and
     * only `season-info` knows the season — each row's file is asked for in the background, three at
     * a time, and its size is the file's own (`Content-Range`) when MovieBox publishes none. The
     * rows and the tabs are on screen before any of this starts, which is why the sheet no longer
     * waits on a spinner.
     */
    LaunchedEffect(currentSubjectId, seasonNow, selectedRung, rows.size) {
        val h = selectedRung ?: return@LaunchedEffect
        val sid = currentSubjectId.ifBlank { return@LaunchedEffect }
        // Capped on purpose: a season of forty episodes must not open forty resolves on a phone's
        // line (and its battery). The first dozen fill themselves; anything below that is resolved
        // the moment the viewer selects it, on the way to starting the download.
        val want = rows.filter { !isReady(it) }.map { it.se to it.ep }.take(12)
        if (want.isEmpty()) return@LaunchedEffect
        for (batch in want.chunked(3)) {
            coroutineScope {
                batch.map { key ->
                    async {
                        resolving = resolving + key
                        val got = episodeCache[key] ?: runCatching {
                            MovieBoxClient.episodeFilesOf(
                                sid, key.first, key.second,
                                episodeRuntimeMin[key.second] ?: runtimeMin,
                            )
                        }.getOrElse { emptyList() }
                        episodeCache[key] = got
                        val pick = fileAtRung(got, h)
                        if (pick == null) {
                            missing = missing + key
                        } else {
                            val bytes = if (pick.bytes > 0) pick.bytes
                            else runCatching { MovieBoxClient.measuredBytes(pick.url, pick.headers) }
                                .getOrDefault(0L)
                            val row = rows.firstOrNull { it.se == key.first && it.ep == key.second }
                            if (row != null) {
                                rows = withResolved(rows, entryOf(row, pick).copy(bytes = bytes))
                            }
                        }
                        resolving = resolving - key
                    }
                }.forEach { it.await() }
            }
            if (selectedRung != h || currentSubjectId != sid) return@LaunchedEffect
        }
    }

    // A movie has nothing to choose between, so its single row is selected from the start.
    LaunchedEffect(rows, isMovie) {
        if (isMovie && rows.size == 1) selectedKeys = setOf(rows[0].se to rows[0].ep)
    }

    val selectedEntries = rows.filter { (it.se to it.ep) in selectedKeys }
    val totalBytes = selectedEntries.sumOf { it.bytes }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    // Docked: the sheet begins exactly where the video ends and reaches the bottom
                    // of the screen. The list inside it scrolls; the picture is never covered.
                    .padding(top = dockTop)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(SheetBg)
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp, bottom = 12.dp)
            ) {
                if (showLanguages) {
                    SelectLanguage(
                        editions = editions,
                        currentSubjectId = currentSubjectId,
                        onPick = { ed ->
                            if (ed.subjectId != currentSubjectId) currentSubjectId = ed.subjectId
                            showLanguages = false
                        },
                        onClose = { showLanguages = false },
                    )
                } else {
                    DownloadSheetBody(
                        editionName = currentEditionName,
                        hasMultipleEditions = editions.size > 1,
                        rungs = rungs,
                        selectedRung = selectedRung,
                        rows = rows,
                        isMovie = isMovie,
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
                        onOpenLanguages = { showLanguages = true },
                        onPickRung = { selectedRung = it; selectedKeys = emptySet(); problems = emptyList() },
                        onToggle = { e ->
                            val k = e.se to e.ep
                            selectedKeys = if (k in selectedKeys) selectedKeys - k else selectedKeys + k
                        },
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
                                    cache = episodeCache,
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
}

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
    onPickRung: (Int) -> Unit,
    onToggle: (DownloadEntry) -> Unit,
    onDownload: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        // ---- Header: Download + close
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Download", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            IconClose(size = 20.dp, tint = MhDim, modifier = Modifier.clickable { onClose() })
        }
        Spacer(Modifier.height(14.dp))

        // ---- Resources card: uploader line + language dropdown + resolution tabs
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CardBg)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Resources", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text("Uploaded by MovieHouse", color = MhDim, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text("?", color = MhDim, fontSize = 14.sp)
            }

            if (hasMultipleEditions) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(PillBg)
                        .border(1.dp, PillBorder, RoundedCornerShape(8.dp))
                        .clickable { onOpenLanguages() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(editionName, color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.width(8.dp))
                    IconChevron(size = 16.dp, tint = MhTextSec, modifier = Modifier.rotate(90f))
                }
            }

            if (rungs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SheetDivider()
                Spacer(Modifier.height(12.dp))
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
            }
        }

        Spacer(Modifier.height(14.dp))

        // ---- Episode list (or the single movie row), the part that fills the sheet
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> LoadingBadge()
                failure != null -> Text(
                    failure, color = MhTextSec, fontSize = 13.sp, lineHeight = 19.sp,
                    modifier = Modifier.align(Alignment.TopStart)
                )
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    rows.forEach { e ->
                        val key = e.se to e.ep
                        EpisodeRow(
                            entry = e,
                            isMovie = isMovie,
                            movieTitle = movieTitle,
                            fallbackDurationSec = (episodeRuntimeMin[e.ep] ?: 0) * 60,
                            selected = key in selectedKeys,
                            asking = key in resolving,
                            unavailable = key in missing,
                            onToggle = { onToggle(e) },
                        )
                    }
                }
            }
        }

        // ---- Footer: selection summary + Download CTA
        SheetDivider()
        Spacer(Modifier.height(10.dp))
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

// ---- The "Select language" subsheet, one row per edition, selected row in the accent gradient.
@Composable
private fun SelectLanguage(
    editions: List<MovieBoxMobile.Dub>,
    currentSubjectId: String,
    onPick: (MovieBoxMobile.Dub) -> Unit,
    onClose: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Select language", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        IconClose(size = 20.dp, tint = MhDim, modifier = Modifier.clickable { onClose() })
    }
    Spacer(Modifier.height(12.dp))
    SheetDivider()
    Spacer(Modifier.height(12.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
        editions.forEach { ed ->
            val selected = ed.subjectId == currentSubjectId
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (selected) Modifier.background(AccentBrush) else Modifier.background(RowBg))
                    .clickable { onPick(ed) }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ed.name,
                    color = if (selected) Accent else MhTextSec,
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    entry: DownloadEntry,
    isMovie: Boolean,
    movieTitle: String,
    fallbackDurationSec: Int,
    selected: Boolean,
    asking: Boolean = false,
    unavailable: Boolean = false,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = !unavailable, onClick = onToggle).padding(vertical = 11.dp),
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
                if (isMovie) movieTitle else "E%02d".format(entry.ep),
                color = if (unavailable) MhDim else Color.White,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            // Real numbers only: the catalogue's size or the file's own measured one, and its
            // length when it states one (else the episode's known runtime). A row still being
            // asked about says so; a row MovieBox has no copy of at this rung says that.
            val size = downloadSizeText(entry.bytes)
            val dur = runtimeText(entry.durationSec) ?: runtimeText(fallbackDurationSec)
            val line = when {
                unavailable -> "Not available at ${entry.height}P"
                size == null && asking -> listOfNotNull(dur, "checking size…").joinToString("  |  ")
                else -> listOfNotNull(size, dur).joinToString("  |  ")
            }
            if (line.isNotBlank()) Text(line, color = MhTextSec, fontSize = 12.sp)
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
            .padding(horizontal = 16.dp, vertical = 9.dp),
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
    cache: MutableMap<Pair<Int, Int>, List<MovieBoxMobile.DownloadFile>>,
): List<String> {
    val problems = mutableListOf<String>()
    for (entry in entries) {
        val name = if (entry.ep > 0) "E%02d".format(entry.ep) else title
        // Not resolved yet (the viewer was quicker than the background fill): ask now.
        var row = entry
        if (!isReady(row)) {
            val key = row.se to row.ep
            val got = cache[key] ?: runCatching {
                MovieBoxClient.episodeFilesOf(
                    editionSubjectId, row.se, row.ep, episodeRuntimeMin[row.ep] ?: runtimeMinFallback,
                )
            }.getOrElse { emptyList() }
            cache[key] = got
            val pick = fileAtRung(got, row.height)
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
        val src = PlaySource(
            id = "mb-dl:$editionSubjectId:${row.se}:${row.ep}:$height:" +
                row.url.substringBefore("?").takeLast(24),
            provider = "",
            label = editionLabel,
            quality = "${height}p",
            type = "mp4",
            url = row.url,
            headers = row.headers,
            mime = "video/mp4",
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
            sourceType = "mp4",
            chosenHeight = height,
            chosenLang = editionCode,
            chosenLangLabel = editionLabel,
            estimatedBytes = row.bytes,
            durationSec = runtimeSec,
            headers = row.headers,
            createdAt = System.currentTimeMillis(),
        )
        val id = DownloadStarter.idFor(meta, height, editionCode)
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
