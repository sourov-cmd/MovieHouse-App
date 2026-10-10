package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.HistoryEntry
import dev.sourovstore.moviehouse.data.HistorySync
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.launch

private const val SCREEN = "history"

/** One history row as the TV can open it (rows from the old TMDB-only sources cannot be). */
data class HistoryItem(val entry: HistoryEntry, val card: Card, val progress: Float, val leftMs: Long)

/** Pure, tested: "S1 E3 · 24m left", "1h 5m left", or "Watched". */
fun historyCaption(season: Int?, episode: Int?, posMs: Long, leftMs: Long): String {
    val ep = if (season != null && episode != null) "S$season E$episode \u00b7 " else ""
    if (posMs <= 3_000L || leftMs <= 0L) return ep + "Watched"
    val m = leftMs / 60_000L
    val t = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m.coerceAtLeast(1)}m"
    return ep + t + " left"
}

/**
 * WATCH HISTORY (v1.1, phone parity) — everything watched on this account, newest first,
 * with how far it got. Signed in, the account's rows from the phone are merged in when the
 * page opens (HistorySync), exactly like the phone's HistoryScreen. Clear asks first and also
 * clears the account's copy, or the next sync would bring every row back.
 */
@Composable
fun HistoryScreen(onResume: (HomeStore.ResumeItem) -> Unit) {
    var items by remember { mutableStateOf(historyItems()) }
    var confirm by remember { mutableStateOf(false) }
    // One row out (a viewer's ask, 2026-10-08): a long press of OK on a poster asks about
    // that title alone; Yes removes it here, its resume position, and the account's copy.
    var removing by remember { mutableStateOf<HistoryItem?>(null) }
    // The pressed button leaves the screen when the row swaps, so focus is put back by hand:
    // onto Cancel when the question opens (the safe answer), back onto "Clear history" after
    // Cancel. Without this focus fell out to the menu (seen on the CI build).
    val clearFr = remember { FocusRequester() }
    val cancelFr = remember { FocusRequester() }
    val gridFr = remember { FocusRequester() }
    var asked by remember { mutableStateOf(false) }
    // A question that came from a poster (remove one) ends on the grid, not on "Clear history":
    // the lab (2026-10-08) saw focus land on the clear-all button after "Yes, remove".
    var fromGrid by remember { mutableStateOf(false) }
    LaunchedEffect(confirm, removing) {
        if (confirm || removing != null) { asked = true; fromGrid = removing != null; cancelFr.focusSoon() }
        else if (asked && items.isNotEmpty()) { if (fromGrid) gridFr.focusSoon() else clearFr.focusSoon() }
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (runCatching { HistorySync.sync() }.getOrDefault(0) > 0) items = historyItems() }
    val byKey = items.associateBy { cardKey(it.card) }
    if (items.isEmpty()) {
        CenterMessage("Nothing watched yet. What you watch on this TV or your phone shows up here.")
        return
    }
    // BACK while the question is open answers it with Cancel, like the Cancel button.
    androidx.activity.compose.BackHandler(enabled = confirm || removing != null) { confirm = false; removing = null }
    PosterGrid(
        items.map { it.card }, SCREEN, headerHeight = 104.dp, firstFocus = gridFr,
        header = {
            Row(Modifier.fillMaxWidth().padding(top = 36.dp), verticalAlignment = Alignment.Top) {
                val target = removing
                Column(Modifier.weight(1f)) {
                    Text("Watch history", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        if (target != null) "Remove \"" + target.card.title + "\" from your history?"
                        else "Synced with your account \u00b7 hold OK on a title to remove it",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.focusGroup()) {
                    if (target != null) {
                        MhButton("Yes, remove", primary = true) {
                            Settings.removeHistory(target.entry)
                            items = items.filterNot { cardKey(it.card) == cardKey(target.card) }
                            removing = null
                            scope.launch { runCatching { HistorySync.forgetRemote(target.entry) } }
                        }
                        MhButton("Cancel", modifier = Modifier.focusRequester(cancelFr)) { removing = null }
                    } else if (!confirm) MhButton("Clear history", TvIcons.Trash, modifier = Modifier.focusRequester(clearFr)) { confirm = true }
                    else {
                        MhButton("Yes, clear all", primary = true) {
                            Settings.clearHistory(); items = emptyList(); confirm = false
                            scope.launch { runCatching { HistorySync.clearRemote() } }
                        }
                        MhButton("Cancel", modifier = Modifier.focusRequester(cancelFr)) { confirm = false }
                    }
                }
            }
        },
        progressOf = { byKey[cardKey(it)]?.progress ?: -1f },
        badgeOf = { editionBadge(it.title) },
        captionOf = { c -> byKey[cardKey(c)]?.let { historyCaption(it.entry.season, it.entry.episode, it.entry.positionMs, it.leftMs) } },
        onLongClick = { c -> byKey[cardKey(c)]?.let { removing = it } },
        onClick = { c ->
            if (removing != null) return@PosterGrid
            val h = byKey[cardKey(c)] ?: return@PosterGrid
            onResume(HomeStore.ResumeItem(h.card, h.entry.season, h.entry.episode, h.progress, h.leftMs))
        },
    )
    LaunchedEffect(Unit) { FocusMemory.arm(SCREEN) }
}

private fun historyItems(): List<HistoryItem> =
    Settings.history().asSequence()
        .filter { !it.mbId.isNullOrBlank() }
        .map { h ->
            val known = MbRegistry.get(h.id)
            val card = Card(
                id = h.id, type = h.type, title = h.title, poster = h.poster, backdrop = h.poster,
                year = known?.year, mbId = h.mbId, mbPath = known?.detailPath,
            )
            val pos = Settings.loadProgress(h.type, h.id, h.season, h.episode, h.mbId)
            val dur = Settings.loadDuration(h.type, h.id, h.season, h.episode, h.mbId)
            val p = if (pos > 0 && dur > 0) (pos.toFloat() / dur).coerceIn(0.02f, 1f) else -1f
            HistoryItem(h, card, p, if (dur > 0) (dur - pos).coerceAtLeast(0) else 0L)
        }
        .distinctBy { cardKey(it.card) }
        .take(200)
        .toList()
