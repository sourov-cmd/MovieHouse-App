package dev.sourovstore.moviehouse.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.HistoryEntry
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import dev.sourovstore.moviehouse.data.HistorySync
import kotlinx.coroutines.launch
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconClose
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.sourovstore.moviehouse.ui.theme.*

/**
 * Everything watched, newest first, with how far in it got. Kept in the phone's own
 * storage, so it costs the project nothing and never leaves the device.
 */
@Composable
fun HistoryScreen(
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onResume: (HistoryEntry) -> Unit,
) {
    var items by remember { mutableStateOf(Settings.history()) }
    val scope = rememberCoroutineScope()

    /*
     * অ্যাকাউন্টের ইতিহাস, এই পর্দাটা খোলার সময়েই।
     * -------------------------------------------------------------------------
     * সাইন-ইন থাকলে অন্য ফোনে দেখা সারিগুলোও এখানে আসে (নতুনটাই থাকে), আর এই ফোনের
     * সারিগুলো সার্ভারে ওঠে। সাইন-ইন না থাকলে বা নেট না থাকলে কিছুই বদলায় না — তখন
     * ইতিহাস আগের মতোই কেবল এই ফোনের।
     */
    LaunchedEffect(Unit) {
        if (HistorySync.sync() > 0) items = Settings.history()
    }

    /*
     * THE × AND ITS UNDO (lab note, 2026-10-08)
     * -------------------------------------------------------------------------
     * The × has no confirmation (one tap, like every big player's "remove from row"), so a
     * mistaken tap must be cheap to take back: the row leaves the list at once, a bar at the
     * bottom offers Undo for four seconds, and only when that time is over — or another row
     * is removed, or the page is left — is the account's copy asked to forget it. Undo puts
     * the row back exactly where it was, with its resume point, and nothing reaches the server.
     */
    var pending by remember { mutableStateOf<Pair<HistoryEntry, Settings.Removed>?>(null) }
    var pendingSince by remember { mutableStateOf(0L) }
    fun commit(p: Pair<HistoryEntry, Settings.Removed>?) { if (p != null) scope.launch { HistorySync.forgetRemote(p.first) } }
    fun removeRow(h: HistoryEntry) {
        val previous = pending
        pending = null
        commit(previous)
        val r = Settings.takeOutHistory(h)
        items = items.filterNot { Settings.historyKey(it) == Settings.historyKey(h) }
        if (r != null) { pending = h to r; pendingSince = System.currentTimeMillis() } else scope.launch { HistorySync.forgetRemote(h) }
    }
    LaunchedEffect(pendingSince) {
        if (pending == null) return@LaunchedEffect
        kotlinx.coroutines.delay(UNDO_MS)
        val p = pending
        if (p != null && pendingSince + UNDO_MS <= System.currentTimeMillis() + 50) { pending = null; commit(p) }
    }
    DisposableEffect(Unit) { onDispose { commit(pending) } }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(MhBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            Text("Watch history", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (items.isNotEmpty()) {
                Text(
                    "Clear",
                    color = MhRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        Settings.clearHistory()
                        items = emptyList()
                        // অ্যাকাউন্টেও মোছা, নইলে পরের সিঙ্কেই সব ফিরে আসত।
                        scope.launch { HistorySync.clearRemote() }
                    }
                )
            }
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("Nothing watched yet", color = MhTextSecondary, fontSize = 14.sp)
            }
        } else {
            LazyColumn {
                items(items) { h ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onResume(h) }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(74.dp)) {
                            AsyncImage(
                                model = MbImg.thumb(h.poster),
                                contentDescription = h.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(3.dp)).background(MhCard)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                h.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (h.season != null) {
                                Text("S${h.season} E${h.episode}", color = MhTextSecondary, fontSize = 11.sp)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (h.positionMs > 3000) "Resume at " + fmt(h.positionMs) else "Watched",
                                color = if (h.positionMs > 3000) MhRed else MhTextDim,
                                fontSize = 11.sp
                            )
                        }
                        // One row out (a viewer's ask, 2026-10-08): the × removes just this
                        // title — here, its resume position, and the account's copy — without
                        // touching the rest. The whole list still goes with Clear above.
                        Box(
                            Modifier.padding(start = 8.dp).size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { removeRow(h) }
                                .semantics { contentDescription = "Remove " + h.title + " from history" },
                            contentAlignment = Alignment.Center,
                        ) { IconClose(16.dp) }
                    }
                }
                item { Spacer(Modifier.height(bottomInset + 60.dp)) }
            }
        }
    }
    val p = pending
    if (p != null) {
        Row(
            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = bottomInset + 16.dp)
                .fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MhCard)
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                .semantics { contentDescription = "Removed " + p.first.title },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Removed \u00b7 " + p.first.title, color = Color.White, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(
                "Undo", color = MhRed, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                    Settings.undoHistory(p.first, p.second)
                    items = Settings.history()
                    pending = null
                }.padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
    }
}

private const val UNDO_MS = 4_000L

private fun fmt(ms: Long): String {
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
