package dev.sourovstore.moviehouse.ui.downloads

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.runtimeText
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadStarter
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import kotlinx.coroutines.launch

/**
 * DOWNLOADING A MOVIEHOUSE LIBRARY TITLE (owner, 2026-10-10)
 * =============================================================================
 * The owner asked (2026-10-10) why shelf videos did not download like the main catalogue's — the download sheet is built on
 * MovieBox's per-edition file lists (a subject id), and a Library title has none, so it said "No downloads
 * are available" for a title that plays a normal 1.1 GB file. A Library title's files ARE plain files: this
 * sheet lists the ones the gateway proved for this film or episode (best picture first, as the player orders
 * them) and saves the one tapped, whole, through the same engine, shelf and notification as every download.
 *
 * Only ranged copies are offered. A Drive copy (`reason = "no-range"`) cannot resume after a dropped
 * connection, so a 1 GB download would restart from zero on every hiccup; the gateway asks the host for a
 * permanent copy the first time one is played, and the sheet says so instead of offering a fragile file.
 */
@UnstableApi
@Composable
fun LibraryDownloadSheet(
    type: String,
    id: Int,
    title: String,
    poster: String?,
    runtimeMin: Int?,
    season: Int?,
    episode: Int?,
    episodeTitle: String?,
    dockTop: Dp = 0.dp,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var files by remember { mutableStateOf<List<PlaySource>>(emptyList()) }
    var driveOnly by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(type, id, season, episode) {
        loading = true
        val answer = runCatching { Api.play(type, id, if (type == "tv") season ?: 1 else null, if (type == "tv") episode ?: 1 else null) }.getOrNull()
        val all = answer?.sources.orEmpty()
        files = libraryDownloadable(all)
        driveOnly = files.isEmpty() && all.isNotEmpty()
        loading = false
    }

    /*
     * IN THE PAGE, NOT IN A DIALOG (owner, 2026-12-02) — the same change as the catalogue
     * DownloadSheet, for the same measured reason: a Dialog's own dim covers the whole screen,
     * the playing video included, while the reference app's sheet leaves the player completely
     * untouched. The scrim here exists only below the player's bottom edge ([dockTop]); a tap
     * on it closes, and the panel's place and size never depend on how many files it holds.
     */
    androidx.activity.compose.BackHandler { onClose() }
    Box(
        Modifier.fillMaxSize().padding(top = dockTop).background(Color.Black.copy(alpha = 0.55f))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(Color(0xFF141519))
                .clickable(enabled = false) { }
                .padding(horizontal = 18.dp).navigationBarsPadding().padding(top = 12.dp, bottom = 12.dp)
        ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Download", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text(
                            listOfNotNull(title, if (type == "tv") "S${season ?: 1} E${episode ?: 1}" else null).joinToString(" · "),
                            color = Color(0xFFB3B3B3), fontSize = 12.sp, maxLines = 1,
                        )
                    }
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { onClose() }, Alignment.Center) { IconClose() }
                }
                Spacer(Modifier.height(10.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    when {
                        loading -> Box(Modifier.fillMaxWidth().padding(30.dp), Alignment.Center) {
                            CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        }
                        driveOnly -> Text(
                            "This title plays now, but its file is being moved to a faster server before it can be " +
                                "downloaded. Please try the download again in about 15 minutes.",
                            color = Color(0xFFB3B3B3), fontSize = 13.sp,
                        )
                        files.isEmpty() -> Text("No downloadable file for this title right now.", color = Color(0xFFB3B3B3), fontSize = 13.sp)
                        else -> files.forEach { f ->
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF23242B))
                                    .clickable(enabled = !busy) {
                                        busy = true
                                        scope.launch {
                                            if (Build.VERSION.SDK_INT >= 33) runCatching { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
                                            message = startLibraryDownload(context, type, id, title, poster, runtimeMin, season, episode, episodeTitle, f)
                                            busy = false
                                            if (message == null) onClose()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(f.quality.ifBlank { "File" }, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        // The length too, as the catalogue sheet prints it: the file's own
                                        // seconds when the gateway sent them, else the title's runtime -
                                        // a library file IS the whole film or episode, so the title's
                                        // length is the file's (2026-11-06; the sheet used to show only
                                        // quality and size, which read as a lesser download).
                                        listOfNotNull(
                                            sizeText(f.bytes.takeIf { it > 0 }),
                                            runtimeText(if (f.seconds > 0) f.seconds else (runtimeMin ?: 0) * 60),
                                            f.label.substringAfter(" · ", "").takeIf { it.isNotBlank() },
                                        ).joinToString(" · "),
                                        color = Color(0xFF9A9AA0), fontSize = 11.sp, maxLines = 1,
                                    )
                                }
                                Text(
                                    "Download", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clip(RoundedCornerShape(20.dp))
                                        .background(Brush.horizontalGradient(listOf(MhRed, MhRedDark)))
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    message?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp)
                    }
                }
        }
    }
}

/** The copies a Library download may use: ranged files only, in the order the gateway gave (best first), one per height. */
fun libraryDownloadable(sources: List<PlaySource>): List<PlaySource> =
    sources.filter { it.url.isNotBlank() && it.reason != "no-range" && DownloadStarter.progressiveFile(it) }
        .distinctBy { it.height ?: 0 }

/** Queues one Library file; null when it started, else what to tell the viewer. */
@UnstableApi
suspend fun startLibraryDownload(
    context: android.content.Context,
    type: String, id: Int, title: String, poster: String?, runtimeMin: Int?,
    season: Int?, episode: Int?, episodeTitle: String?, f: PlaySource,
): String? {
    Downloads.init(context)
    val height = f.height ?: 0
    val se = if (type == "tv") season ?: 1 else null
    val ep = if (type == "tv") episode ?: 1 else null
    val meta = DownloadMeta(
        title = title, poster = poster, type = type, tmdbId = id, mbId = "",
        season = se, episode = ep, episodeTitle = episodeTitle,
        sourceId = f.id, provider = "library", sourceType = f.type,
        chosenHeight = height, estimatedBytes = f.bytes, durationSec = (runtimeMin ?: 0) * 60,
        headers = f.headers, createdAt = System.currentTimeMillis(),
    )
    val did = DownloadStarter.idFor(meta, height, "")
    val free = TransferRate.freeBytes(context)
    if (!TransferRate.fitsOnDisk(f.bytes.takeIf { it > 0 }, free)) {
        return "Not enough space on this phone (needs about " + (sizeText(f.bytes) ?: "?") + ", " +
            (sizeText(free) ?: "0 MB") + " free). Delete a download or free some space, then try again."
    }
    PosterStore.keep(context, did, poster)
    DownloadShelf.claim(context, did)
    return if (DownloadStarter.startFile(context, f, meta, did) != null) null
    else "The download could not be started. Please try again."
}

