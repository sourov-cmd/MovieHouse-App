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
                                .clickable {
                                    Settings.removeHistory(h)
                                    items = items.filterNot { Settings.historyKey(it) == Settings.historyKey(h) }
                                    scope.launch { HistorySync.forgetRemote(h) }
                                }
                                .semantics { contentDescription = "Remove " + h.title + " from history" },
                            contentAlignment = Alignment.Center,
                        ) { IconClose(16.dp) }
                    }
                }
                item { Spacer(Modifier.height(bottomInset + 60.dp)) }
            }
        }
    }
}

private fun fmt(ms: Long): String {
    val t = ms / 1000
    val h = t / 3600; val m = (t % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
