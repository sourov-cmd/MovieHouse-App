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
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TubeRecentSearches
import dev.sourovstore.moviehouse.data.TubeSearchDuration
import dev.sourovstore.moviehouse.data.TubeSearchFeature
import dev.sourovstore.moviehouse.data.TubeSearchFilters
import dev.sourovstore.moviehouse.data.TubeSearchSort
import dev.sourovstore.moviehouse.data.TubeSearchType
import dev.sourovstore.moviehouse.data.TubeSearchUpload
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
 * Deliberately NOT here: a watched/unwatched filter — YouTube only honours
 * it for a signed-in account, and applying it page by page against local
 * history can empty a page that still has more behind it; that piece
 * needs its own paging care.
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
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    suspend fun runSearch(q: String, with: TubeSearchFilters) {
        if (q.length < 2) return
        val gen = ++generation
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
        if (paging || loading || items.isEmpty() || panelOpen) return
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
    LaunchedEffect(listState, items.size, panelOpen) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (items.isNotEmpty() && last >= items.size - 4) loadMore()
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
                    filters = next
                    TubeSearchMemory.put(submitted, items, continuation, failed, next)
                    if (submitted.length >= 2 && !panelOpen) {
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
                    if (suggestion.description != null) {
                        Text(
                            text = suggestion.description,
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
                        text = "Upload date, duration and features narrow videos, " +
                            "so they do not apply to a ${draft.type.label.lowercase()} search.",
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
