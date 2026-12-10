package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadSync
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.ShelfEntry
import dev.sourovstore.moviehouse.download.ShelfGroups
import dev.sourovstore.moviehouse.download.ShelfRow
import dev.sourovstore.moviehouse.download.SyncRules
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.common.IconDownloads
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    onOpenTitle: (String, Int) -> Unit = { _, _ -> },
    onOpenCard: (dev.sourovstore.moviehouse.data.Card) -> Unit = { onOpenTitle(it.type, it.id) },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        Downloads.init(context)
        DownloadShelf.init(context)
        // Opening the shelf is also what renews a download's 30 days and lets go of
        // anything whose time is up — the same housekeeping the app does on startup.
        runCatching { DownloadShelf.sync(context) }
        Downloads.resumeAll(context)
        // …and it is the moment to tell the account what this phone holds, and to ask what
        // its other phones hold. Offline or signed out, this changes nothing.
        runCatching { DownloadSync.sync(context) }
    }

    // The engine reports changes, but a download in flight also needs a ticking clock for
    // its percentage, so the list is re-read every second while anything is moving.
    var tick by remember { mutableIntStateOf(0) }
    val revision = Downloads.revision
    val shelfRevision = DownloadShelf.revision
    // The shelf is this account's shelf: a download taken by another account stays on the
    // phone, untouched, but it is not shown to somebody who does not own it.
    val onPhone = remember(tick, revision, shelfRevision) {
        if (Downloads.ready) Downloads.forActiveProfile() else emptyList()
    }
    val viewer = DownloadShelf.viewer()
    val items = remember(onPhone, viewer, shelfRevision) { DownloadShelf.mine(onPhone, viewer) }
    val othersHere = remember(onPhone, viewer, shelfRevision) { DownloadShelf.hasOthers(onPhone, viewer) }
    val active = items.any { it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED }
    // A download that finishes while the shelf is open is told to the account at once (one
    // register + one read), so the account's other phones see it and this phone stops
    // offering it from "On your other phones" (lab, 2026-10-13: the offer stayed until reopen).
    var wasActive by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active) wasActive = true
        else if (wasActive) { wasActive = false; runCatching { DownloadSync.sync(context) } }
        while (active) { delay(1000); tick += 1 }
    }

    Column(Modifier.fillMaxSize().background(MhBg)) {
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

        // DELETE EVERYTHING AT ONCE, SAFELY (owner, 2026-10-24)
        // -----------------------------------------------------------------------------
        // *"অনেক কয়টা ভিডিও ডিলিট করা একসাথে"* crashed the old path — one service start per
        // tap, five taps in a row. One "Delete all" here walks the shelf once and hands the
        // engine one removal per file with every step caught, so a shelf-full leaves in a
        // single motion. Two taps: the first asks, the second does.
        var confirmClear by remember { mutableStateOf(false) }
        if (items.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, bottom = 2.dp)) {
                Spacer(Modifier.weight(1f))
                Text(
                    if (confirmClear) "Tap again to delete everything" else "Delete all",
                    color = MhRed, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (!confirmClear) {
                                confirmClear = true
                            } else {
                                confirmClear = false
                                for (d in items) {
                                    val meta = DownloadMeta.fromBytes(d.request.data)
                                    PosterStore.forget(context, d.request.id)
                                    Downloads.remove(context, d.request.id)
                                    if (meta != null) scope.launch {
                                        runCatching {
                                            DownloadSync.forget(meta.type, meta.tmdbId, meta.season, meta.episode, mbId = meta.mbId)
                                        }
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
            }
        }
        // Never offer from another phone what this phone already holds, even before the next sync.
        val elsewhereNow = DownloadSync.elsewhere
        val remote = remember(elsewhereNow, onPhone, viewer) {
            val here = runCatching { DownloadSync.localItems(onPhone, viewer).map { it.localKey() }.toSet() }.getOrDefault(emptySet())
            elsewhereNow.filter { SyncRules.key(it) !in here }
        }
        if (items.isEmpty() && remote.isEmpty()) {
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
            val entries = remember(items) { ShelfGroups.group(items) { DownloadMeta.fromBytes(it.request.data) } }
            var openFolders by remember { mutableStateOf(setOf<String>()) }
            val ShelfRowFor: @Composable (Download, String?) -> Unit = { d, heading ->
                    DownloadRow(
                            download = d,
                            heading = heading,
                            expiry = DownloadShelf.expiryText(d.request.id),
                            onPlay = { onPlay(d.request.id) },
                            onPause = { Downloads.pause(context, d.request.id) },
                            onResume = { Downloads.resumeWithFreshUrl(context, d.request.id) },
                            onDelete = {
                                val meta = DownloadMeta.fromBytes(d.request.data)
                                PosterStore.forget(context, d.request.id)
                                Downloads.remove(context, d.request.id)
                                // The shelf on the account's other phones should not keep offering
                                // something this phone no longer has.
                                if (meta != null) scope.launch {
                                    runCatching { DownloadSync.forget(meta.type, meta.tmdbId, meta.season, meta.episode, mbId = meta.mbId) }
                                }
                            },
                            onUseMobileData = {
                                // One tap where the waiting happens, so nobody has to hunt
                                // through Settings to spend their own data on purpose.
                                Settings.updateWifiOnlyDownloads(false)
                                runCatching { Downloads.applySettings() }
                                Downloads.resume(context, d.request.id)
                            },
                        )
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset + 90.dp)) {
                // Episodes of one show sit in one folder (see ShelfGroups); films stay rows.
                items(entries.size, key = { idx ->
                    when (val e = entries[idx]) {
                        is ShelfEntry.Single -> "d:" + e.item.request.id
                        is ShelfEntry.Folder -> "f:" + e.key
                    }
                }) { idx ->
                    when (val e = entries[idx]) {
                        is ShelfEntry.Single -> ShelfRowFor(e.item, null)
                        is ShelfEntry.Folder -> {
                            val open = e.key in openFolders
                            FolderRow(e, open) {
                                openFolders = if (open) openFolders - e.key else openFolders + e.key
                            }
                            if (open) {
                                Column(Modifier.fillMaxWidth().padding(start = 14.dp).background(Color(0xFF16171B))) {
                                    for (d in e.episodes) {
                                        androidx.compose.runtime.key(d.request.id) {
                                            ShelfRowFor(d, ShelfGroups.episodeHeading(DownloadMeta.fromBytes(d.request.data)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ---- The same account on another phone. The file cannot travel; the row can.
                if (remote.isNotEmpty()) {
                    item {
                        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)) {
                            Text(
                                "On your other phones",
                                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "These are downloaded on another phone of yours. A film cannot move from " +
                                    "one phone to another, so tap to download it here as well.",
                                color = MhTextSecondary, fontSize = 11.sp, lineHeight = 16.sp
                            )
                        }
                    }
                    items(remote.size) { i ->
                        RemoteRow(remote[i]) {
                            val r = remote[i]
                            // A MovieBox title from another phone: teach this phone what the id stands
                            // for, and open its page with the card (a bare number has no page).
                            val card = SyncRules.mbCardOf(r)
                            if (card != null) {
                                dev.sourovstore.moviehouse.data.MbRegistry.put(r.tmdb_id, card.mbId.orEmpty(), card.mbPath.orEmpty(), card.title, null)
                                onOpenCard(card)
                            } else {
                                onOpenTitle(r.type, r.tmdb_id)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One show's folder: its poster, its name, how many episodes are here and how far the ones
 * still arriving have got. A tap opens or closes it; the episodes inside are ordinary rows.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun FolderRow(folder: ShelfEntry.Folder<Download>, open: Boolean, onToggle: () -> Unit) {
    val metas = remember(folder) { folder.episodes.map { DownloadMeta.fromBytes(it.request.data) } }
    val doneCount = folder.episodes.count { it.state == Download.STATE_COMPLETED }
    val moving = folder.episodes.count { it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED }
    val bytes = folder.episodes.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
    Column(
        Modifier.fillMaxWidth().clickable { onToggle() }.padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                if (!folder.poster.isNullOrBlank()) {
                    AsyncImage(
                        model = MbImg.thumb(folder.poster),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Box(
                        Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF241416)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(folder.title.trim().take(1).uppercase(), color = MhRed, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(4.dp).clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC000000)).padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("${folder.episodes.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(folder.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(3.dp))
                Text(ShelfGroups.folderSummary(metas), color = MhTextSecondary, fontSize = 11.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    listOfNotNull(
                        "$doneCount of ${folder.episodes.size} ready",
                        if (moving > 0) "$moving downloading" else null,
                        sizeText(bytes),
                    ).joinToString("  ·  "),
                    color = MhTextDim, fontSize = 11.sp
                )
            }
            // Drawn, never a typed triangle: Android's emoji font claims those (NoEmojiInUiTest).
            dev.sourovstore.moviehouse.ui.common.IconChevron(18.dp, MhTextSecondary, Modifier.padding(start = 8.dp).rotate(if (open) -90f else 90f))
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C1C1C)))
    }
}

/**
 * One row that lives on another phone of the same account.
 * It never pretends to be playable here — the only thing offered is downloading it here too.
 */
@Composable
private fun RemoteRow(row: ShelfRow, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!row.poster.isNullOrBlank()) {
                AsyncImage(
                    model = MbImg.thumb(row.poster),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 48.dp, height = 68.dp).clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    Modifier.size(width = 48.dp, height = 68.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E1E1E))
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(SyncRules.titleText(row), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                val detail = SyncRules.detailText(row)
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(detail, color = MhTextSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    listOfNotNull(
                        SyncRules.whereText(row),
                        row.daysLeft?.let { if (it <= 1) "expires today" else "$it days left" },
                    ).joinToString("  ·  "),
                    color = MhTextDim, fontSize = 10.sp
                )
            }
            Spacer(Modifier.width(10.dp))
            SmallAction("Download here", primary = false, onClick = onOpen)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C1C1C)))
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
    heading: String? = null,
) {
    val meta = remember(download.request.id) { DownloadMeta.fromBytes(download.request.data) }
    val context = LocalContext.current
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
            /*
             * THE ARTWORK OF A DOWNLOAD, OFFLINE (owner, 2026-09-23)
             * ---------------------------------------------------------------------------------
             * *"অফলাইনে ডাউনলোড করা ভিডিওর ব্যানার দেখাচ্ছে না"*. The kept file is drawn from a
             * bitmap decoded by us — no image loader, no shared cache, no network — and if a
             * download has no kept file yet (an older one, or one whose fetch never finished)
             * it is fetched here, once, the next time this shelf is opened with a network. See
             * [PosterStore].
             */
            var art by remember(download.request.id) {
                mutableStateOf(PosterStore.stored(context, download.request.id))
            }
            LaunchedEffect(download.request.id, poster) {
                if (PosterStore.needsFetch(art != null, poster)) {
                    art = PosterStore.fetch(context, download.request.id, poster)
                }
            }
            val kept = remember(art?.absolutePath, art?.lastModified()) { art?.let { PosterStore.decode(it) } }
            when {
                kept != null -> Image(
                    bitmap = kept.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                )
                !poster.isNullOrBlank() -> AsyncImage(
                    model = MbImg.thumb(poster),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                )
                // Never an empty grey hole: the title's own initial on our red, so a shelf of
                // downloads can still be told apart with no picture and no network.
                else -> Box(
                    Modifier.size(width = 62.dp, height = 88.dp).clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF241416)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        (meta?.display ?: download.request.id).trim().take(1).uppercase(),
                        color = MhRed, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    heading ?: meta?.display ?: download.request.id,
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
    // Stopped by the viewer, or stopped by the app after four failed revivals — the same
    // state to the engine, two different things to say. See Downloads.STOP_REASON_GAVE_UP:
    // the app stops trying by itself so a dead download cannot keep waking the phone.
    Download.STATE_STOPPED ->
        if (download.stopReason == Downloads.STOP_REASON_GAVE_UP) {
            listOfNotNull(
                "Waiting for you — press Resume to carry on",
                onDisk?.let { "$it saved" },
            ).joinToString("  ·  ")
        } else {
            listOfNotNull("Paused", onDisk?.let { "$it saved" }).joinToString("  ·  ")
        }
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
