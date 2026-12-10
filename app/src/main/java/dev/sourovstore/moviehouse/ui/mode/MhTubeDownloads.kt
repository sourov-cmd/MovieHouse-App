package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * MH TUBE — DOWNLOADS (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * Saving a video for offline, on the app's own download engine
 * ([TubeDownloads]) — the same cache, service and Wi-Fi-only setting as a
 * MovieHouse film, on the Tube's own shelf in the Library tab.
 *
 * - [TubeDownloadSheet]: the watch page's Download action. The qualities
 *   offered are the muxed ones (picture + sound in one file) with their
 *   estimated sizes, and the sheet says why the list stops where it does:
 *   the taller adaptive streams are picture-only, and saving one alone
 *   would be a silent file. A quality already saved or saving says so on
 *   its row instead of queueing a second copy.
 * - [TubeDownloadsSection]: the Library tab's Downloads section — every
 *   saved or saving video with the engine's own progress, Pause / Resume /
 *   Delete, and a tap on a finished one opens it on the watch page, which
 *   plays the saved copy without the network. A finished download keeps
 *   for 30 days, renewed by opening the app — the row prints the days
 *   left, the same rule as the MovieHouse shelf.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubeDownloadSheet(
    playback: TubePlayback,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val revision = Downloads.revision
    val existing = remember(revision, playback.videoId) {
        TubeDownloads.forVideo(context, playback.videoId)
    }
    // Best first, one row per height — two muxed streams at one height are
    // one choice, and the higher bitrate is the better of the two.
    val choices = playback.muxedStreams
        .groupBy { it.height }
        .values.map { same -> same.maxByOrNull { it.bitrate }!! }
        .sortedByDescending { it.height }
    var refused by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard)
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = "Download for offline",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (choices.isEmpty()) {
                Text(
                    text = "This video cannot be downloaded — YouTube offered no " +
                        "file with picture and sound together for it.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                choices.forEach { stream ->
                    val already = existing.firstOrNull {
                        TubeDownloadRules.itagOf(it.request.id) == stream.itag
                    }
                    val size = sizeText(
                        TubeDownloadRules.estimateBytes(stream.bitrate, playback.lengthSeconds),
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = already == null) {
                                if (TubeDownloads.start(context, playback, stream) != null) {
                                    onDismiss()
                                } else {
                                    refused = true
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stream.qualityLabel ?: "${stream.height}p",
                                color = MhTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            val sub = when {
                                already == null -> size?.let { "About $it" }
                                already.state == Download.STATE_COMPLETED -> "Already downloaded"
                                else -> "Already downloading"
                            }
                            if (sub != null) {
                                Text(text = sub, color = MhTextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Text(
                    text = "Only qualities with sound built in can be saved, so " +
                        "the list stops at the best of those. Downloads live in " +
                        "Library and keep for 30 days, renewed by opening the app.",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (refused) {
                Text(
                    text = "The download could not be started. Try again.",
                    color = MhTubeAccent,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("Close", color = MhTextPrimary, fontSize = 14.sp)
                }
            }
        }
    }
}

/** The Library tab's Downloads section: the Tube's own shelf. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubeDownloadsSection(
    onOpenVideo: (video: TubeVideo) -> Unit,
) {
    val context = LocalContext.current
    val revision = Downloads.revision
    // The engine reports changes, but a transfer in flight also needs a
    // ticking clock for its percentage — the MovieHouse shelf's shape.
    var tick by remember { mutableIntStateOf(0) }
    val downloads = remember(revision, tick) { TubeDownloads.all(context) }
    val active = downloads.any {
        it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED
    }
    LaunchedEffect(active) {
        while (active) {
            delay(1000)
            tick++
        }
    }
    var deleteTarget by remember { mutableStateOf<Download?>(null) }

    deleteTarget?.let { target ->
        val meta = DownloadMeta.fromBytes(target.request.data)
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete download?", color = MhTextPrimary) },
            text = {
                Text(
                    "\"${meta?.title.orEmpty()}\" will be removed from this phone.",
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    Downloads.remove(context, target.request.id)
                    PosterStore.forget(context, target.request.id)
                    deleteTarget = null
                }) { Text("Delete", color = MhTubeAccent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Keep", color = MhTextPrimary)
                }
            },
            containerColor = MhCard,
        )
    }

    if (downloads.isEmpty()) {
        Text(
            text = "No downloads yet — tap Download on a video to save it for offline.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        return
    }
    downloads.forEach { download ->
        TubeDownloadRow(
            download = download,
            onOpen = {
                val meta = DownloadMeta.fromBytes(download.request.data)
                val videoId = meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                    ?: TubeDownloadRules.videoIdOf(download.request.id)
                if (videoId != null) {
                    onOpenVideo(
                        TubeVideo(
                            videoId = videoId,
                            title = meta?.title.orEmpty(),
                            channelName = meta?.tubeChannel.orEmpty(),
                            channelId = null,
                            thumbnailUrl = meta?.poster,
                            durationText = null,
                            viewCountText = null,
                            publishedText = null,
                        ),
                    )
                }
            },
            onPause = { Downloads.pause(context, download.request.id) },
            onResume = { Downloads.resumeWithFreshUrl(context, download.request.id) },
            onDelete = { deleteTarget = download },
        )
    }
}

/** One saved or saving video: poster, title, the engine's own state, its actions. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TubeDownloadRow(
    download: Download,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val meta = DownloadMeta.fromBytes(download.request.data)
    val done = download.state == Download.STATE_COMPLETED
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = done) { onOpen() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(120.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard),
            ) {
                // The poster kept beside the download first, so the row has
                // its picture offline; the saved URL is the fallback.
                val art: Any? = PosterStore.stored(context, download.request.id)
                    ?: meta?.poster?.takeIf { it.isNotBlank() }
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = meta?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = meta?.title?.ifBlank { null } ?: "Downloaded video",
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val sub = listOfNotNull(
                    meta?.tubeChannel?.takeIf { it.isNotBlank() },
                    TubeDownloads.stateText(download),
                ).joinToString(" • ")
                Text(
                    text = sub,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (download.state == Download.STATE_DOWNLOADING ||
            download.state == Download.STATE_QUEUED
        ) {
            val pct = download.percentDownloaded
            Spacer(Modifier.height(6.dp))
            if (!pct.isNaN() && pct >= 0f) {
                LinearProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    color = MhTubeAccent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(
                    color = MhTubeAccent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            when (download.state) {
                Download.STATE_DOWNLOADING, Download.STATE_QUEUED ->
                    TextButton(onClick = onPause) {
                        Text("Pause", color = MhTextPrimary, fontSize = 13.sp)
                    }
                Download.STATE_STOPPED, Download.STATE_FAILED ->
                    TextButton(onClick = onResume) {
                        Text("Resume", color = MhTubeAccent, fontSize = 13.sp)
                    }
            }
            TextButton(onClick = onDelete) {
                Text("Delete", color = MhTextSecondary, fontSize = 13.sp)
            }
        }
    }
}
