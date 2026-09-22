package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.download.DownloadEntry
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadStarter
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.defaultRung
import dev.sourovstore.moviehouse.download.downloadRungs
import dev.sourovstore.moviehouse.download.downloadSizeText
import dev.sourovstore.moviehouse.download.episodesAtRung
import dev.sourovstore.moviehouse.download.isMovieDownload
import dev.sourovstore.moviehouse.download.runtimeText
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MbAccent
import dev.sourovstore.moviehouse.ui.theme.MbSelected
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * The Download sheet, laid out the way the reference catalogue's own app lays it out.
 * =============================================================================
 * THE OWNER, 2026-09-22 (paraphrased; his verbatim Bengali is in the data-layer files): our
 * Download list did not hold the right copies the reference app shows, and tapping Download took a
 * lot of loading where the reference app takes none. His two videos showed it: the reference app
 * opens instantly to a resolution tab, a language dropdown and a season of episodes each with its
 * real size; ours opened onto a dump of Reading-Server-4-of-11 that probed servers one by one for
 * twelve seconds each, showed no sizes, and failed on many titles.
 *
 * The whole difference is where the list comes from. The reference app does not probe: it reads
 * ONE catalogue answer — every episode's per-resolution file with its real byte size, its length
 * and whether it is premium (`MovieBoxClient.downloadFilesOf`) — and groups it into tabs
 * ([downloadRungs]) and rows ([episodesAtRung]). The language dropdown is the same edition list the
 * player uses ([MovieBoxClient.editionsOf]); picking one re-reads that edition's files. Sizes and
 * lengths are the catalogue's own numbers, never estimated. Starting a download hands the exact
 * chosen file to the same engine as before, so nothing about "what you pick is what you get"
 * changes — only that the file is named from the list instead of found by probing.
 *
 * MovieHouse has no membership/purchase system (unlike the reference app's crown / "Unlock HD" /
 * "Free downloads: N" quota), so every quality here is simply downloadable: the action is always
 * the green Download button, nothing is locked. The layout is otherwise matched to the reference.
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
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var editions by remember { mutableStateOf<List<MovieBoxMobile.Dub>>(emptyList()) }
    var currentSubjectId by remember { mutableStateOf(subjectId.orEmpty()) }
    var files by remember { mutableStateOf<List<MovieBoxMobile.DownloadFile>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failure by remember { mutableStateOf<String?>(null) }
    var selectedRung by remember { mutableStateOf<Int?>(null) }
    var selectedKeys by remember { mutableStateOf<Set<Pair<Int, Int>>>(emptySet()) }
    var showLanguages by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }

    val close: () -> Unit = { onClose() }

    // The editions this title has, once — the same list the player's language menu uses. A title
    // with a single edition simply shows no dropdown.
    LaunchedEffect(subjectId) {
        val sid = subjectId
        if (sid.isNullOrBlank()) return@LaunchedEffect
        editions = runCatching { MovieBoxClient.editionsOf(sid) }.getOrElse { emptyList() }
    }

    // The chosen edition's files, from one read. Re-runs when the language changes, and that is the
    // only "loading" the sheet ever shows — one quick catalogue call, not a server-by-server probe.
    LaunchedEffect(currentSubjectId) {
        val sid = currentSubjectId
        if (sid.isBlank()) { loading = false; failure = "No downloads are available for this title."; return@LaunchedEffect }
        loading = true
        Downloads.init(context)
        val f = runCatching { MovieBoxClient.downloadFilesOf(sid) }.getOrElse { emptyList() }
        files = f
        val rungs = downloadRungs(f)
        selectedRung = selectedRung?.takeIf { it in rungs } ?: defaultRung(rungs)
        selectedKeys = emptySet()
        loading = false
        failure = if (f.isEmpty()) "No downloadable files are listed for this title right now." else null
    }

    val currentEditionName = editions.firstOrNull { it.subjectId == currentSubjectId }?.name
        ?: editions.firstOrNull { it.original }?.name
        ?: "Original Audio"

    val rungs = remember(files) { downloadRungs(files) }
    val isMovie = remember(files) { isMovieDownload(files) }
    val rows: List<DownloadEntry> = remember(files, selectedRung) {
        selectedRung?.let { episodesAtRung(files, it) } ?: emptyList()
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
                    .fillMaxHeight(0.74f)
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
                        movieTitle = title,
                        selectedKeys = selectedKeys,
                        episodeRuntimeMin = episodeRuntimeMin,
                        loading = loading,
                        failure = failure,
                        started = started,
                        totalBytes = totalBytes,
                        selectedCount = selectedEntries.size,
                        onClose = close,
                        onOpenLanguages = { showLanguages = true },
                        onPickRung = { selectedRung = it; selectedKeys = emptySet() },
                        onToggle = { e ->
                            val k = e.se to e.ep
                            selectedKeys = if (k in selectedKeys) selectedKeys - k else selectedKeys + k
                        },
                        onDownload = {
                            started = true
                            scope.launch {
                                startDownloads(
                                    context = context,
                                    entries = selectedEntries,
                                    type = type,
                                    tmdbId = tmdbId,
                                    title = title,
                                    poster = poster,
                                    editionSubjectId = currentSubjectId,
                                    editionCode = editions.firstOrNull { it.subjectId == currentSubjectId }?.code.orEmpty(),
                                    editionLabel = currentEditionName,
                                    seasonFallback = season,
                                    episodeFallback = episode,
                                    episodeTitle = episodeTitle,
                                    runtimeMinFallback = runtimeMin,
                                    episodeRuntimeMin = episodeRuntimeMin,
                                )
                                close()
                            }
                        },
                    )
                }
            }
        }
    }
}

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
                Row {
                    rungs.forEach { h ->
                        ResolutionTab(label = "${h}P", selected = h == selectedRung) { onPickRung(h) }
                        Spacer(Modifier.width(12.dp))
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
                        EpisodeRow(
                            entry = e,
                            isMovie = isMovie,
                            movieTitle = movieTitle,
                            fallbackDurationSec = (episodeRuntimeMin[e.ep] ?: 0) * 60,
                            selected = (e.se to e.ep) in selectedKeys,
                            onToggle = { onToggle(e) },
                        )
                    }
                }
            }
        }

        // ---- Footer: selection summary + Download CTA
        SheetDivider()
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val summary = when {
                started -> "Saving to this phone…"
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
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 11.dp),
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
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            // Real numbers only: the catalogue's size, and its length when it states one (else the
            // episode's known runtime); a row with neither shows just the size.
            val size = downloadSizeText(entry.bytes)
            val dur = runtimeText(entry.durationSec) ?: runtimeText(fallbackDurationSec)
            val line = listOfNotNull(size, dur).joinToString("  |  ")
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
            .padding(horizontal = 22.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Accent else MhTextSec,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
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
 * Starts a download for each chosen file. The file URL is already known from the catalogue, so this
 * hands it straight to the same engine the sheet always used ([DownloadStarter]) — which reads the
 * file's real tracks and writes exactly them — rather than probing for a server first.
 */
@androidx.annotation.OptIn(UnstableApi::class)
private suspend fun startDownloads(
    context: android.content.Context,
    entries: List<DownloadEntry>,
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
) {
    for (entry in entries) {
        val se = entry.se.takeIf { it > 0 } ?: seasonFallback
        val ep = entry.ep.takeIf { it > 0 } ?: episodeFallback
        val runtimeSec = when {
            entry.durationSec > 0 -> entry.durationSec
            (episodeRuntimeMin[entry.ep] ?: 0) > 0 -> episodeRuntimeMin[entry.ep]!! * 60
            else -> (runtimeMinFallback ?: 0) * 60
        }
        val src = PlaySource(
            id = "mb-dl:$editionSubjectId:${entry.se}:${entry.ep}:${entry.height}:" +
                entry.url.substringBefore("?").takeLast(24),
            provider = "",
            label = editionLabel,
            quality = "${entry.height}p",
            type = "mp4",
            url = entry.url,
            headers = entry.headers,
            mime = "video/mp4",
            codec = entry.codec,
            height = entry.height,
            bytes = entry.bytes,
            seconds = entry.durationSec,
            origin = true,
        )
        val prepared = DownloadStarter.open(context, src, runtimeSec) ?: continue
        val quality = prepared.plan.qualities.firstOrNull()
        val audio = prepared.plan.audios.firstOrNull { it.isDefault } ?: prepared.plan.audios.firstOrNull()
        val meta = DownloadMeta(
            title = title,
            poster = poster,
            type = type,
            tmdbId = tmdbId,
            // The edition's own subject id, so an expired signed URL for this exact file/language
            // can be re-resolved, and so the id below differs per language. Falls back to the
            // title's registered subject when a title has no per-edition subject.
            mbId = editionSubjectId.ifBlank { MbRegistry.get(tmdbId)?.subjectId.orEmpty() },
            season = se,
            episode = ep,
            episodeTitle = episodeTitle,
            sourceId = src.id,
            provider = "",
            sourceType = "mp4",
            chosenHeight = quality?.height ?: entry.height,
            chosenLang = editionCode,
            chosenLangLabel = editionLabel,
            estimatedBytes = entry.bytes,
            durationSec = if (entry.durationSec > 0) entry.durationSec else prepared.plan.durationSec,
            headers = entry.headers,
            createdAt = System.currentTimeMillis(),
        )
        val id = DownloadStarter.idFor(meta, quality?.height ?: entry.height, editionCode)
        PosterStore.keep(context, id, poster)
        DownloadShelf.claim(context, id)
        DownloadStarter.start(context, prepared, quality, audio, meta, id)
    }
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
