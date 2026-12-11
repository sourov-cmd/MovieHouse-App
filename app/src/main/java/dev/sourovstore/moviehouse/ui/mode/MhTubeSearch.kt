package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — SEARCH (owner, 2026-12-10 — queue step 5, third screen)
 * =============================================================================
 * The search page over the current tab: a field at the top (the MovieHouse
 * search page's own shape — BasicTextField, Search key, clear button), live
 * results on the step-4 client's `search` call, paged by continuation token
 * as the finger nears the end. A tap on a video row opens the watch page;
 * a tap on a channel row opens the channel screen ([TubeChannelScreen]);
 * playlist rows are not tappable yet — their screen is the next piece of
 * step 5.
 *
 * The search runs 300 ms after the last keystroke, so a fast typist makes
 * one request, not eight (the MovieHouse search page waits 140 ms; a
 * YouTube search is a heavier call, so this one waits a little longer).
 * Two letters are the minimum — one letter never finds anything worth
 * asking for. Pressing the Search key runs it at once instead of waiting.
 * A result that arrives after the words changed is thrown away, never shown
 * under the wrong query.
 *
 * The last query and its results are kept in [TubeSearchMemory], so closing
 * the page (or turning the phone) and opening it again shows the same
 * results without asking YouTube again.
 *
 * Deliberately NOT here yet: search suggestions while typing, search
 * filters (type / upload date / duration), and recent searches — those land
 * with the search refinements later in step 5.
 */
@Composable
fun TubeSearchScreen(
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPlaylist: (TubePlaylist) -> Unit = {},
    onBack: () -> Unit = {},
) {
    var query by remember { mutableStateOf(TubeSearchMemory.query) }
    var items by remember { mutableStateOf(TubeSearchMemory.items) }
    var continuation by remember { mutableStateOf(TubeSearchMemory.continuation) }
    var loading by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(TubeSearchMemory.failed) }
    // The words the results on screen actually belong to: the debounce only
    // runs a search when the words changed since this one.
    var lastSearched by remember { mutableStateOf(TubeSearchMemory.query) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    suspend fun runSearch(q: String) {
        if (q.length < 2 || loading) return
        loading = true
        val result = TubeClient.search(q)
        if (query.trim() == q) {
            if (result != null) {
                items = result.items
                continuation = result.continuation
                failed = false
            } else {
                failed = true
            }
            lastSearched = q
            TubeSearchMemory.put(query, items, continuation, failed)
        }
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || items.isEmpty()) return
        paging = true
        val result = TubeClient.search(lastSearched, token)
        if (result != null && query.trim() == lastSearched) {
            val have = items.map { it.key() }.toSet()
            val fresh = result.items.filterNot { it.key() in have }
            items = items + fresh
            continuation = result.continuation
            TubeSearchMemory.put(query, items, continuation, failed = false)
        }
        paging = false
    }

    // Live search, debounced: new words clear the old results at once, then
    // the call goes out 300 ms after the last keystroke. Words already
    // searched (the restored query, or a Search-key press) are not asked
    // for again.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            if (q.isEmpty()) {
                items = emptyList()
                continuation = null
                failed = false
                lastSearched = ""
                TubeSearchMemory.put("", emptyList(), null, failed = false)
            }
            return@LaunchedEffect
        }
        if (q == lastSearched) return@LaunchedEffect
        items = emptyList()
        continuation = null
        failed = false
        delay(300)
        if (query.trim() == q) runSearch(q)
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeSearchMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeSearchMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeSearchMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeSearchMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    LaunchedEffect(listState, items.size) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (items.isNotEmpty() && last >= items.size - 4) loadMore()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The field row: back out of search, the field, clear.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search MH Tube",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            focusManager.clearFocus()
                            scope.launch { runSearch(query.trim()) }
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.clickable { query = "" }) { Icon(Icons.Filled.Close, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(16.dp)) }
                }
            }
            Spacer(Modifier.width(8.dp))
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading && items.isEmpty() -> CircularProgressIndicator(
                    color = MhTubeAccent,
                    strokeWidth = 2.dp,
                )
                failed -> TubeSearchError(onRetry = { scope.launch { runSearch(query.trim()) } })
                query.trim().length < 2 -> TubeSearchIdle(tooShort = query.trim().length == 1)
                items.isEmpty() -> TubeSearchEmpty(query.trim())
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(items, key = { it.key() }) { item ->
                        when (item) {
                            is TubeFeedItem.Video -> TubeVideoRow(item.video, onOpenChannel = onOpenChannel) { onOpenVideo(item.video) }
                            is TubeFeedItem.Channel -> TubeChannelRow(item.channel) { onOpenChannel(item.channel) }
                            is TubeFeedItem.Playlist -> TubePlaylistRow(item.playlist) { onOpenPlaylist(item.playlist) }
                        }
                    }
                    if (paging) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = MhTubeAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

/** Nothing typed yet (or one letter): plain words, no pretence of results. */
@Composable
private fun TubeSearchIdle(tooShort: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = if (tooShort) "Keep typing" else "Search MH Tube",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (tooShort) "Search starts at two letters."
            else "Search videos, channels and playlists.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The search answered but brought nothing back for these words. */
@Composable
private fun TubeSearchEmpty(query: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No results",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Nothing found for \"$query\". Try different words.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The search failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeSearchError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not search",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Check your connection and try again.",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
        ) {
            Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * What the search page keeps across a close or a rotation — the same
 * screen-level-memory shape as the Home feed, because this app has no DI
 * graph and there is one search page.
 */
internal object TubeSearchMemory {
    var query: String = ""
        private set
    var items: List<TubeFeedItem> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(query: String, items: List<TubeFeedItem>, continuation: String?, failed: Boolean) {
        this.query = query
        this.items = items
        this.continuation = continuation
        this.failed = failed
    }
}
