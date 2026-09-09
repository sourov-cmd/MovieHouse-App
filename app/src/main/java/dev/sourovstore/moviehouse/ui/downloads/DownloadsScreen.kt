package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay

/**
 * The shelf: what is really on this phone, with real numbers.
 * =============================================================================
 * Everything on this screen is read from Media3's own download index and the cache on disk —
 * the percentage is the engine's own count of the bytes it has written, not a timer. When a
 * download is waiting for Wi-Fi it says so; when it failed it says so and offers to try
 * again. The old version of this screen was a placeholder that said "nothing downloaded yet"
 * for everybody, forever, which is exactly the sort of thing the owner refuses to ship.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadsScreen(
    topInset: Dp,
    bottomInset: Dp,
    onPlay: (String) -> Unit = {},
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        Downloads.init(context)
        DownloadShelf.init(context)
        // Opening the shelf is also what renews a download's 30 days and lets go of
        // anything whose time is up — the same housekeeping the app does on startup.
        runCatching { DownloadShelf.sync(context) }
        Downloads.resumeAll(context)
    }

    // The engine reports changes, but a download in flight also needs a ticking clock for
    // its percentage, so the list is re-read every second while anything is moving.
    var tick by remember { mutableIntStateOf(0) }
    val revision = Downloads.revision
    val shelfRevision = DownloadShelf.revision
    // The shelf is this account's shelf: a download taken by another account stays on the
    // phone, untouched, but it is not shown to somebody who does not own it.
    val onPhone = remember(tick, revision, shelfRevision) {
        if (Downloads.ready) Downloads.all() else emptyList()
    }
    val viewer = DownloadShelf.viewer()
    val items = remember(onPhone, viewer, shelfRevision) { DownloadShelf.mine(onPhone, viewer) }
    val othersHere = remember(onPhone, viewer, shelfRevision) { DownloadShelf.hasOthers(onPhone, viewer) }
    val active = items.any { it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED }
    LaunchedEffect(active) {
        while (active) { delay(1000); tick += 1 }
    }

    Column(Modifier.fillMaxSize().background(MhBlack)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = topInset + 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Downloads", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            val free = remember(tick) { TransferRate.freeBytes(context) }
            Text(
                listOfNotNull(
                    sizeText(Downloads.bytesOnDisk())?.let { "$it used" },
                    TransferRate.freeText(free),
                ).joinToString("  ·  "),
                color = MhTextDim, fontSize = 11.sp
            )
        }

        if (items.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 34.dp).padding(bottom = bottomInset + 90.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconDownloads(44.dp, MhTextDim)
                Spacer(Modifier.height(14.dp))
                Text(
                    when {
                        othersHere -> "Nothing downloaded on this account"
                        Connectivity.online -> "Nothing downloaded yet"
                        else -> "You are offline"
                    },
                    color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (othersHere) {
                        "This phone holds downloads that belong to another account. They are safe and " +
                            "untouched — sign in with that account to see and play them."
                    } else {
                        "Open a film or an episode and press Download. It keeps going while you use the rest of " +
                            "the app, and it plays with no connection at all."
                    },
                    color = MhTextSecondary, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    if (Settings.wifiOnlyDownloads) "Wi-Fi only · change it in Settings"
                    else "Wi-Fi and mobile data · change it in Settings",
                    color = MhTextDim, fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset + 90.dp)) {
                items(items.size) { i ->
                    DownloadRow(
                        download = items[i],
                        expiry = DownloadShelf.expiryText(items[i].request.id),
                        onPlay = { onPlay(items[i].request.id) },
                        onPause = { Downloads.pause(context, items[i].request.id) },
                        onResume = { Downloads.resumeWithFreshUrl(context, items[i].request.id) },
                        onDelete = { Downloads.remove(context, items[i].request.id) },
                        onUseMobileData = {
                            // One tap where the waiting happens, so nobody has to hunt
                            // through Settings to spend their own data on purpose.
                            Settings.updateWifiOnlyDownloads(false)
                            runCatching { Downloads.applySettings() }
                            Downloads.resume(context, items[i].request.id)
                        },
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun DownloadRow(
    download: Download,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    expiry: String? = null,
    onUseMobileData: (() -> Unit)? = null,
) {
    val meta = remember(download.request.id) { DownloadMeta.fromBytes(download.request.data) }
    val done = download.state == Download.STATE_COMPLETED
    val percent = download.percentDownloaded.let { if (it.isNaN() || it < 0f) 0f else it }
    val onDisk = sizeText(download.bytesDownloaded)
    val total = meta?.estimatedBytes?.takeIf { it > 0 }
    val target = sizeText(total)
    // Speed and time left are measured here, from the bytes that really arrived between two
    // ticks of the clock. While a transfer is moving this row is re-read every second, so a
    // new sample is taken every second and nothing has to be assumed.
    val bps = if (download.state == Download.STATE_DOWNLOADING) {
        TransferRate.sample(download.request.id, download.bytesDownloaded, System.currentTimeMillis())
    } else {
        TransferRate.forget(download.request.id); null
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val poster = meta?.poster
            if (!poster.isNullOrBlank()) {
                AsyncImage(
                    model = poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E1E1E))
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    meta?.display ?: download.request.id,
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        val bits = ArrayList<String>(3)
                        meta?.chosenHeight?.takeIf { it > 0 }?.let { bits.add("${it}p") }
                        meta?.chosenLangLabel?.takeIf { it.isNotBlank() }?.let { bits.add(it) }
                        meta?.provider?.takeIf { it.isNotBlank() }?.let { bits.add(it) }
                        append(bits.joinToString("  ·  "))
                    },
                    color = MhTextSecondary, fontSize = 11.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stateLine(download, percent, onDisk, target, bps, total),
                    color = if (download.state == Download.STATE_FAILED) MhRed else MhTextDim,
                    fontSize = 11.sp
                )
                // How long this file may stay. It says the truth and nothing more: the
                // clock starts again every time the owner opens the app.
                if (done && expiry != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        "$expiry  ·  opening the app keeps it",
                        color = MhTextDim, fontSize = 10.sp
                    )
                }
                if (!done) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { (percent / 100f).coerceIn(0f, 1f) },
                        color = MhRed,
                        trackColor = Color(0xFF2A2A2A),
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            if (done) {
                SmallAction("Play", primary = true, onClick = onPlay)
            } else if (download.state == Download.STATE_STOPPED || download.state == Download.STATE_FAILED) {
                SmallAction("Resume", primary = true, onClick = onResume)
            } else {
                SmallAction("Pause", primary = false, onClick = onPause)
            }
            Spacer(Modifier.width(8.dp))
            SmallAction("Delete", primary = false, onClick = onDelete)
            if (!done && Settings.wifiOnlyDownloads && onUseMobileData != null &&
                (download.state == Download.STATE_QUEUED || download.state == Download.STATE_STOPPED)
            ) {
                Spacer(Modifier.width(8.dp))
                SmallAction("Use mobile data", primary = false, onClick = onUseMobileData)
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C1C1C)))
    }
}

/** One honest line about where this download stands. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun stateLine(
    download: Download,
    percent: Float,
    onDisk: String?,
    target: String?,
    bps: Double? = null,
    totalBytes: Long? = null,
): String = when (download.state) {
    Download.STATE_COMPLETED -> listOfNotNull("Ready to watch offline", onDisk).joinToString("  ·  ")
    Download.STATE_DOWNLOADING -> buildString {
        append(percent.toInt()).append("%")
        if (onDisk != null) append("  ·  ").append(onDisk)
        if (target != null) append(" of about ").append(target)
        TransferRate.rateText(bps)?.let { append("  ·  ").append(it) }
        val left = totalBytes?.minus(download.bytesDownloaded) ?: -1L
        if (left > 0) TransferRate.etaText(left, bps)?.let { append("  ·  ").append(it) }
    }
    Download.STATE_QUEUED ->
        if (Settings.wifiOnlyDownloads) "Waiting for Wi-Fi" else "Waiting to start"
    Download.STATE_STOPPED -> listOfNotNull("Paused", onDisk?.let { "$it saved" }).joinToString("  ·  ")
    Download.STATE_FAILED -> "Stopped by the server. Press Resume to carry on from where it got to."
    Download.STATE_REMOVING -> "Deleting"
    Download.STATE_RESTARTING -> "Restarting"
    else -> ""
}

@Composable
private fun SmallAction(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (primary) Color.White else Color(0xFF2A2A2A))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (primary) Color.Black else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
