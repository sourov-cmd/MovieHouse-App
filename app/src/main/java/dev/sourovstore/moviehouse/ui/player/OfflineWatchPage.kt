package dev.sourovstore.moviehouse.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import dev.sourovstore.moviehouse.ui.theme.WatchSurface

/**
 * A DOWNLOAD'S OWN WATCH PAGE (owner, 2026-09-29)
 * =============================================================================
 * *“Offline ভিডিওর ক্ষেত্রে কোনো PIP নেই এবংকি ছোটো পর্দায়ো দেখা যায় না এখন Moviebox কে দেখে
 * বা আপনার রিকমেন্ড অনুযায়ী কি করা উচিৎ তাই করেন”*.
 *
 * A download now opens the way every other film does: the small picture pinned on top
 * (the same [InlineStage], the same gestures, the same full-screen button), what it is
 * underneath, and the viewer's other downloads to go on to. Back floats this page into the
 * window exactly as a title page floats; the full screen borrows the same player, so going
 * in and out costs nothing. It needs no network at all — nothing here asks for one.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun OfflineWatchPage(
    downloadId: String,
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onExpand: () -> Unit,
    onSwitch: (String) -> Unit,
) {
    val context = LocalContext.current
    var missing by remember(downloadId) { mutableStateOf(false) }
    LaunchedEffect(downloadId) {
        if (!PlaybackHost.openOffline(context, downloadId)) missing = true
    }
    val meta = remember(downloadId) {
        runCatching { Downloads.byId(downloadId)?.request?.data?.let { DownloadMeta.fromBytes(it) } }.getOrNull()
    }
    val rev = Downloads.revision
    val others = remember(downloadId, rev) {
        runCatching { Downloads.all() }.getOrDefault(emptyList())
            .filter { it.state == Download.STATE_COMPLETED && it.request.id != downloadId }
            .map { it to DownloadMeta.fromBytes(it.request.data) }
            // Same series first (the next episodes), then everything else, newest first.
            .sortedWith(
                compareByDescending<Pair<Download, DownloadMeta?>> {
                    meta != null && it.second?.title == meta.title
                }.thenBy { it.second?.season ?: 0 }.thenBy { it.second?.episode ?: 0 }
                    .thenByDescending { it.first.updateTimeMs }
            )
    }

    Column(Modifier.fillMaxSize().background(WatchSurface)) {
        Box(Modifier.background(Color.Black).padding(top = topInset)) {
            val mine = PlaybackHost.offlineId == downloadId && !PlaybackHost.mini
            if (mine) {
                InlineStage(
                    onExpand = { PlaybackHost.handOver(); onExpand() },
                    onBack = onBack,
                )
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), Alignment.Center) {
                    if (missing) {
                        Text("This download is no longer on the phone.", color = Color.White, fontSize = 12.sp)
                    } else {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        meta?.display ?: "Downloaded video", color = Color.White, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    val facts = listOfNotNull(
                        "Downloaded",
                        meta?.chosenHeight?.takeIf { it > 0 }?.let { "${it}p" },
                        meta?.chosenLangLabel?.takeIf { it.isNotBlank() },
                        Downloads.byId(downloadId)?.bytesDownloaded?.takeIf { it > 0 }?.let { sizeLabel(it) },
                    )
                    Text(facts.joinToString("  ·  "), color = MhTextSecondary, fontSize = 12.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.07f))
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(7.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF3DDC84)))
                        Spacer(Modifier.width(8.dp))
                        Text("Playing from your phone — no internet or data used", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                    }
                }
            }
            if (others.isNotEmpty()) {
                item {
                    Text(
                        "More downloads", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                    )
                }
                items(others, key = { it.first.request.id }) { (d, m) ->
                    OtherDownloadRow(d.request.id, m, d.bytesDownloaded) { onSwitch(d.request.id) }
                }
            }
            item { Spacer(Modifier.height(bottomInset + 24.dp)) }
        }
    }
}

@Composable
private fun OtherDownloadRow(id: String, m: DownloadMeta?, bytes: Long, onClick: () -> Unit) {
    val context = LocalContext.current
    val art = remember(id) { PosterStore.stored(context, id)?.let { PosterStore.decode(it) } }
    Row(
        Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 96.dp, height = 56.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF241416)),
            Alignment.Center,
        ) {
            if (art != null) {
                Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text((m?.title ?: "?").trim().take(1).uppercase(), color = MhRed, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m?.display ?: id, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(m?.chosenHeight?.takeIf { it > 0 }?.let { "${it}p" }, sizeLabel(bytes).takeIf { bytes > 0 })
                    .joinToString("  ·  "),
                color = MhTextSecondary, fontSize = 11.sp,
            )
        }
    }
}

private fun sizeLabel(b: Long): String = when {
    b >= 1_000_000_000L -> String.format("%.1f GB", b / 1e9)
    b >= 1_000_000L -> String.format("%.0f MB", b / 1e6)
    else -> String.format("%.0f KB", b / 1e3)
}
