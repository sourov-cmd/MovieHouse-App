package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeHiddenRows
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TubeRecentSearches
import dev.sourovstore.moviehouse.data.TubeSearchDuration
import dev.sourovstore.moviehouse.data.TubeSearchFeature
import dev.sourovstore.moviehouse.data.TubeSearchFilters
import dev.sourovstore.moviehouse.data.TubeSearchSort
import dev.sourovstore.moviehouse.data.TubeSearchType
import dev.sourovstore.moviehouse.data.TubeSearchUpload
import dev.sourovstore.moviehouse.data.TubeSearchWatchFilter
import dev.sourovstore.moviehouse.data.TubeSearchWatchState
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSuggestion
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — SEARCH (owner, 2026-12-10 — queue step 5, third screen;
 * suggestions, filters and recent searches landed with the search
 * refinements)
 * =============================================================================
 * The search page over the current tab. Typing opens the panel Flow shows
 * before a search is submitted: the viewer's own recent searches first
 * (matching ones while typing, the newest few with Show all before), then
 * YouTube's typeahead suggestions under them, de-duplicated against the
 * recents already shown. A suggestion's arrow fills the field instead of
 * searching, so the words can be finished by hand. Tapping a row, or the
 * Search key, submits: the results page by continuation token as the
 * finger nears the end, and the submitted words join the recents — local
 * only, and only while the History switch is on.
 *
 * The filter button beside the field opens YouTube's own narrowing:
 * type, sort, upload date, duration and features, carried in the search
 * door's `params` token ([TubeSearchFilters]). Changing them over a
 * finished search runs that search again under the new narrowing.
 *
 * The last submitted query, its filters and its results are kept in
 * [TubeSearchMemory], so closing the page (or turning the phone) and
 * opening it again shows the same results without asking YouTube again.
 *
 * Watched/unwatched stands with the other filters but is local: YouTube
 * honours it only signed-in, so it filters the returned rows against
 * the local watch history ([TubeSearchWatchFilter]) and never enters
 * the `params` token. A page that filters down to almost nothing is
 * not "no results": the screen fetches further pages on its own
 * (bounded, then a Load more button) while a continuation stands.
 *
 * The viewer's local hides (2026-12-12, the Shorts More sheet's
 * store, shared with Home) filter the results the same way: a row's
 * menu carries Not interested / Don't show this channel, the hidden
 * rows leave at once, and an Undo bar stands under the results. A
 * page hidden down to nothing says so plainly with a Load more,
 * never "no results".
 */
@Composable
fun TubeSearchScreen(
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPlaylist: (TubePlaylist) -> Unit = {},
    onBack: () -> Unit = {},
) {
    var query by remember { mutableStateOf(TubeSearchMemory.query) }
    var submitted by remember { mutableStateOf(TubeSearchMemory.query) }
    var items by remember { mutableStateOf(TubeSearchMemory.items) }
    var continuation by remember { mutableStateOf(TubeSearchMemory.continuation) }
    var filters by remember { mutableStateOf(TubeSearchMemory.filters) }
    var loading by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(TubeSearchMemory.failed) }
    var panelOpen by remember { mutableStateOf(TubeSearchMemory.query.isEmpty()) }
    var suggestions by remember { mutableStateOf<List<TubeSuggestion>>(emptyList()) }
    var showAllRecent by remember { mutableStateOf(false) }
    var showFilters by remember { mutableStateOf(false) }
    var confirmClearRecent by remember { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var autoPages by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    // The rows the watch-state filter lets through; everything else
    // (paging, memory) works on the raw rows YouTube returned.
    val watchedIds = TubeHistoryStore.history.map { it.videoId }.toSet()
    val beforeHidden = TubeSearchWatchFilter.apply(items, filters.watchState, watchedIds)
    // The viewer's own hides over the results, as on Home. Both lists
    // are Compose state, so hiding a row drops it at once and Undo
    // brings it back without searching again.
    val displayed = TubeHiddenRows.filter(
        beforeHidden,
        TubeHiddenStore.hiddenVideoIds.toSet(),
        TubeHiddenStore.hiddenChannels.keys,
    )
    // The last row hide, for the Undo bar under the results.
    var hiddenNotice by remember { mutableStateOf<TubeHiddenNotice?>(null) }
    LaunchedEffect(hiddenNotice) {
        if (hiddenNotice != null) {
            delay(6_000)
            hiddenNotice = null
        }
    }

    suspend fun runSearch(q: String, with: TubeSearchFilters) {
        if (q.length < 2) return
        val gen = ++generation
        autoPages = 0
        loading = true
        failed = false
        items = emptyList()
        continuation = null
        val result = TubeClient.search(q, filters = with)
        if (gen != generation) return
        loading = false
        if (result != null) {
            items = result.items
            continuation = result.continuation
            failed = false
        } else {
            failed = true
        }
        TubeSearchMemory.put(q, items, continuation, failed, with)
    }

    fun submit(raw: String) {
        val q = raw.trim()
        if (q.length < 2) return
        query = q
        submitted = q
        panelOpen = false
        showAllRecent = false
        focusManager.clearFocus()
        if (TubeSettingsStore.saveHistory) TubeRecentSearchStore.record(q)
        scope.launch { runSearch(q, filters) }
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || panelOpen) return
        val gen = generation
        paging = true
        val result = TubeClient.search(submitted, token)
        if (result != null && gen == generation && !panelOpen) {
            val have = items.map { it.key() }.toSet()
            val fresh = result.items.filterNot { it.key() in have }
            items = items + fresh
            continuation = result.continuation
            TubeSearchMemory.put(submitted, items, continuation, failed = false, filters)
        }
        paging = false
    }

    // Typeahead, debounced a little: the suggest host is a light call, so
    // it waits less than a search would. An answer for words already typed
    // past is thrown away, never shown under the new words.
    LaunchedEffect(query, panelOpen) {
        val q = query.trim()
        if (!panelOpen || q.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(150)
        if (query.trim() != q || !panelOpen) return@LaunchedEffect
        val got = TubeClient.searchSuggestions(q)
        if (query.trim() == q && panelOpen) suggestions = got
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeSearchMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeSearchMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeSearchMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeSearchMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    LaunchedEffect(listState, displayed.size, panelOpen) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (displayed.isNotEmpty() && last >= displayed.size - 4) loadMore()
        }
    }
    // A filtered page can shrink to almost nothing while more pages
    // stand behind it: keep fetching (bounded) until a screenful shows
    // or the pages run out, instead of calling that "no results".
    // paging is deliberately not a key, and the fetch runs in the
    // screen scope: keying on it would restart this effect the moment
    // paging flips and cancel the very fetch it started.
    // displayed.size is a key so returning from watching a result
    // (history grew, rows shrank) refills the same way.
    LaunchedEffect(items, continuation, filters, panelOpen, loading, failed, displayed.size) {
        if (panelOpen || loading || failed || paging) return@LaunchedEffect
        // The same bounded filling when the viewer's hides, not the
        // watch-state filter, thinned the page to nothing.
        val hiddenThin = displayed.isEmpty() && beforeHidden.isNotEmpty() &&
            continuation != null && autoPages < TubeSearchWatchFilter.MAX_AUTO_PAGES
        if (hiddenThin || TubeSearchWatchFilter.needsMore(
                filters.watchState, displayed.size, continuation != null, autoPages,
            )
        ) {
            autoPages++
            scope.launch { loadMore() }
        }
    }

    if (showFilters) {
        TubeSearchFilterDialog(
            initial = filters,
            onDismiss = { showFilters = false },
            onApply = { picked ->
                showFilters = false
                val next = picked.normalized()
                if (next != filters) {
                    val serverChanged = next.serverPart() != filters.serverPart()
                    filters = next
                    autoPages = 0
                    TubeSearchMemory.put(submitted, items, continuation, failed, next)
                    // A watch-state-only change filters the rows already
                    // here; only YouTube's own narrowing needs a new search.
                    if (serverChanged && submitted.length >= 2 && !panelOpen) {
                        scope.launch { runSearch(submitted, next) }
                    }
                }
            },
        )
    }
    if (confirmClearRecent) {
        AlertDialog(
            onDismissRequest = { confirmClearRecent = false },
            containerColor = MhCard,
            title = { Text("Clear recent searches?", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Your recent searches in MH Tube will be removed. This cannot be undone.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TubeRecentSearchStore.clear()
                    confirmClearRecent = false
                }) {
                    Text("Clear", color = MhTubeAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearRecent = false }) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The field row: back out of search, the field, clear, filters.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MhCard)
                    .padding(start = 12.dp, end = 4.dp),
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
                        onValueChange = {
                            query = it
                            panelOpen = true
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit(query) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { if (it.isFocused) panelOpen = true },
                    )
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.clickable {
                        query = ""
                        panelOpen = true
                    }) { Icon(Icons.Filled.Close, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(16.dp)) }
                }
            }
            Box {
                IconButton(onClick = { showFilters = true }) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = "Search filters",
                        tint = if (filters.activeCount > 0) MhTubeAccent else MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                if (filters.activeCount > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 4.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(MhTubeAccent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = filters.activeCount.toString(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                panelOpen -> TubeSearchPanel(
                    query = query.trim(),
                    recent = TubeRecentSearches.matching(TubeRecentSearchStore.recent, query),
                    suggestions = suggestions,
                    showAllRecent = showAllRecent,
                    onShowAllRecent = { showAllRecent = true },
                    onSubmit = { submit(it) },
                    onFill = { query = it },
                    onRemoveRecent = { TubeRecentSearchStore.remove(it) },
                    onClearRecent = { confirmClearRecent = true },
                )
                loading && items.isEmpty() -> CircularProgressIndicator(
                    color = MhTubeAccent,
                    strokeWidth = 2.dp,
                )
                failed -> TubeSearchError(onRetry = { scope.launch { runSearch(submitted, filters) } })
                items.isEmpty() -> TubeSearchEmpty(submitted)
                displayed.isEmpty() && beforeHidden.isNotEmpty() -> TubeHiddenEmpty(
                    canLoadMore = continuation != null,
                    paging = paging,
                    onLoadMore = {
                        autoPages = 0
                        scope.launch { loadMore() }
                    },
                )
                displayed.isEmpty() -> TubeSearchFilteredEmpty(
                    state = filters.watchState,
                    searchingFurther = paging || TubeSearchWatchFilter.needsMore(
                        filters.watchState, 0, continuation != null, autoPages,
                    ),
                    canLoadMore = continuation != null && !paging,
                    onLoadMore = {
                        autoPages = 0
                        scope.launch { loadMore() }
                    },
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(displayed, key = { it.key() }) { item ->
                        when (item) {
                            is TubeFeedItem.Video -> TubeVideoRow(
                                item.video,
                                onOpenChannel = onOpenChannel,
                                onHideNotice = { hiddenNotice = it },
                            ) { onOpenVideo(item.video) }
                            is TubeFeedItem.Channel -> TubeChannelRow(
                                item.channel,
                                onHideNotice = { hiddenNotice = it },
                            ) { onOpenChannel(item.channel) }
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
                    } else if (
                        continuation != null &&
                        filters.watchState != TubeSearchWatchState.ALL &&
                        displayed.size < TubeSearchWatchFilter.MIN_VISIBLE
                    ) {
                        // Automatic filling stopped at its bound with
                        // pages still behind: the viewer decides.
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                TextButton(onClick = {
                                    autoPages = 0
                                    scope.launch { loadMore() }
                                }) {
                                    Text(
                                        "Load more",
                                        color = MhTubeAccent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
        hiddenNotice?.let { notice ->
            TubeHiddenNoticeBar(notice) { hiddenNotice = null }
        }
    }
}

/**
 * Before a search is submitted: recent searches first, then suggestions.
 * Before typing, only the newest few recents stand, with Show all for the
 * rest; while typing, the matching recents stand and the suggestions
 * follow, minus any already shown as a recent.
 */
@Composable
private fun TubeSearchPanel(
    query: String,
    recent: List<String>,
    suggestions: List<TubeSuggestion>,
    showAllRecent: Boolean,
    onShowAllRecent: () -> Unit,
    onSubmit: (String) -> Unit,
    onFill: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
) {
    val shownRecent = if (query.isEmpty() && !showAllRecent) recent.take(5) else recent
    val shownKeys = shownRecent.map { it.lowercase() }.toSet()
    val shownSuggestions = suggestions.filterNot { it.text.lowercase() in shownKeys }
    if (shownRecent.isEmpty() && shownSuggestions.isEmpty()) {
        TubeSearchIdle(tooShort = query.length == 1)
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        if (shownRecent.isNotEmpty()) {
            item(key = "recent-header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent searches",
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearRecent) {
                        Text("Clear", color = MhTubeAccent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(shownRecent, key = { "recent:$it" }) { text ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSubmit(text) }
                        .padding(start = 16.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = text,
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onRemoveRecent(text) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = MhTextSecondary, modifier = Modifier.size(16.dp))
                    }
                }
            }
            if (shownRecent.size < recent.size) {
                item(key = "recent-show-all") {
                    TextButton(onClick = onShowAllRecent, modifier = Modifier.padding(start = 8.dp)) {
                        Text("Show all", color = MhTubeAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        items(shownSuggestions, key = { "suggestion:${it.text}" }) { suggestion ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSubmit(suggestion.text) }
                    .padding(start = 16.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (suggestion.thumbnailUrl != null) {
                    AsyncImage(
                        model = suggestion.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MhCard),
                    )
                } else {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = suggestion.text,
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    suggestion.description?.let { description ->
                        Text(
                            text = description,
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = { onFill(suggestion.text) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.NorthWest, contentDescription = "Fill search", tint = MhTextSecondary, modifier = Modifier.size(16.dp))
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

/** YouTube's narrowing, as chips: one choice per section, features toggle. */
@Composable
private fun TubeSearchFilterDialog(
    initial: TubeSearchFilters,
    onDismiss: () -> Unit,
    onApply: (TubeSearchFilters) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    val videoish = draft.type != TubeSearchType.CHANNELS && draft.type != TubeSearchType.PLAYLISTS
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = { Text("Search filters", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                TubeFilterSection("Type") {
                    TubeSearchType.entries.forEach { type ->
                        TubeFilterChip(type.label, draft.type == type) {
                            draft = draft.copy(type = type).normalized()
                        }
                    }
                }
                TubeFilterSection("Sort by") {
                    TubeSearchSort.entries.forEach { sort ->
                        TubeFilterChip(sort.label, draft.sort == sort) {
                            draft = draft.copy(sort = sort)
                        }
                    }
                }
                if (videoish) {
                    TubeFilterSection("Upload date") {
                        TubeSearchUpload.entries.forEach { upload ->
                            TubeFilterChip(upload.label, draft.upload == upload) {
                                draft = draft.copy(upload = upload)
                            }
                        }
                    }
                    TubeFilterSection("Duration") {
                        TubeSearchDuration.entries.forEach { duration ->
                            TubeFilterChip(duration.label, draft.duration == duration) {
                                draft = draft.copy(duration = duration)
                            }
                        }
                    }
                    TubeFilterSection("Watch state") {
                        TubeSearchWatchState.entries.forEach { state ->
                            TubeFilterChip(state.label, draft.watchState == state) {
                                draft = draft.copy(watchState = state)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Watched and unwatched read your MH Tube history " +
                            "on this device.",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                    )
                    TubeFilterSection("Features") {
                        TubeSearchFeature.entries
                            .filterNot { it == TubeSearchFeature.LIVE }
                            .forEach { feature ->
                                TubeFilterChip(feature.label, feature in draft.features) {
                                    draft = draft.copy(
                                        features = if (feature in draft.features) {
                                            draft.features - feature
                                        } else {
                                            draft.features + feature
                                        },
                                    )
                                }
                            }
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Upload date, duration, watch state and features " +
                            "narrow videos, so they do not apply to a " +
                            "${draft.type.label.lowercase()} search.",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(draft) }) {
                Text("Apply", color = MhTubeAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { draft = TubeSearchFilters.DEFAULT }) {
                    Text("Clear all", color = MhTextPrimary)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = MhTextPrimary)
                }
            }
        },
    )
}

@Composable
private fun TubeFilterSection(title: String, chips: @Composable () -> Unit) {
    Spacer(Modifier.height(14.dp))
    Text(
        text = title.uppercase(),
        color = MhTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.height(8.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips()
    }
}

@Composable
private fun TubeFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) MhTubeAccent else MhBg)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/**
 * The search answered, but the watch-state filter let nothing through
 * yet. While further pages are being fetched that is said plainly;
 * when the pages run out (or automatic filling hit its bound) it is
 * still not the plain "No results" — the words did find videos.
 */
@Composable
private fun TubeSearchFilteredEmpty(
    state: TubeSearchWatchState,
    searchingFurther: Boolean,
    canLoadMore: Boolean,
    onLoadMore: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        if (searchingFurther) {
            CircularProgressIndicator(
                color = MhTubeAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(14.dp))
        }
        Text(
            text = if (searchingFurther) "Looking further" else "Nothing ${state.label.lowercase()} yet",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when {
                searchingFurther ->
                    "Checking more results for ${state.label.lowercase()} videos."
                canLoadMore ->
                    "No ${state.label.lowercase()} videos in the results checked " +
                        "so far. More results stand behind them."
                else ->
                    "No ${state.label.lowercase()} videos in these results. " +
                        "Try different words or filters."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        if (!searchingFurther && canLoadMore) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onLoadMore,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
            ) {
                Text("Load more", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Nothing typed yet (or one letter), and no recents to show. */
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
            text = "Nothing found for \"$query\". Try different words or filters.",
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
    var filters: TubeSearchFilters = TubeSearchFilters.DEFAULT
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        query: String,
        items: List<TubeFeedItem>,
        continuation: String?,
        failed: Boolean,
        filters: TubeSearchFilters = TubeSearchFilters.DEFAULT,
    ) {
        this.query = query
        this.items = items
        this.continuation = continuation
        this.failed = failed
        this.filters = filters
    }
}
