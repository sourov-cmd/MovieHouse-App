package dev.sourovstore.moviehouse.ui.mode

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannelPage
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubeNoteSubject
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — CHANNEL SCREEN (owner, 2026-12-10 — queue step 5, fourth screen)
 * =============================================================================
 * One channel on the step-4 client: the header ([TubeClient.channel] —
 * avatar, name, subscribers, video count) and its videos, paged by the
 * browse continuation ([TubeClient.channelMore]) as the finger nears the
 * end, de-duplicated by id. A video row opens the watch page; Back returns
 * to where the channel was opened from — a Home feed row, a search row, or
 * a watch page's channel name.
 *
 * Tabs (per the feature map's ChannelScreen: Videos, Community): Videos is
 * the list above; Community is the channel's posts ([TubeCommunityList],
 * queue step 5, fourteenth screen) — a tap on a post opens its own page.
 * Between them stands Shorts, like Flow: only when the channel answer
 * itself published a Shorts tab ([TubeChannelPage.shortsParams]) and the
 * viewer's Shorts switches allow it (master, or the channel keep switch —
 * [TubeSettingsStore.effectiveChannelShortsTab]). It is Flow's fixed
 * portrait grid (adaptive 160dp columns, 12dp padding and spacing, 9:16
 * cards), with no in-channel search and no list controls; a tap opens the
 * reel at that short over the channel, Back returns to the grid.
 *
 * Subscribe is a LOCAL follow ([TubeFollowStore]): MH Tube signs into no
 * YouTube account, so there is no YouTube-side subscription to make. The
 * followed channels are what the Subscriptions tab reads later. Note lands
 * here too (queue step 5, notes screen): the Note button under Subscribe
 * writes the viewer's own note on this channel — why they followed it, or
 * why they left — read on the Notes screen.
 *
 * The search button in the top row searches INSIDE this channel
 * ([TubeClient.channelSearch] — the channel's own Search tab): the field
 * replaces the top row, Back closes the search before it leaves the
 * channel, and the results page by continuation like the Videos list.
 * The words, the results and the open search are kept in
 * [TubeChannelMemory] with the page, so leaving the channel and coming
 * back does not reload it or lose the scroll place — and a different
 * channel never inherits another channel's search.
 */
private enum class TubeChannelTab { VIDEOS, SHORTS, COMMUNITY }

private fun TubeChannelTab.label(): String = when (this) {
    TubeChannelTab.VIDEOS -> "Videos"
    TubeChannelTab.SHORTS -> "Shorts"
    TubeChannelTab.COMMUNITY -> "Community"
}

@Composable
fun TubeChannelScreen(
    channelId: String,
    nameHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenPost: (postId: String) -> Unit = {},
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
) {
    val searchStale = remember(channelId) {
        TubeChannelMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    }
    val restored = TubeChannelMemory.channelId == channelId
    var page by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.page else null) }
    var videos by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.videos else emptyList()) }
    var continuation by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.continuation else null) }
    var loading by remember(channelId) { mutableStateOf(false) }
    var paging by remember(channelId) { mutableStateOf(false) }
    var failed by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.failed else false) }
    var tab by remember(channelId) { mutableStateOf(TubeChannelTab.VIDEOS) }
    // The Note editor: the viewer's own note on this channel (queue step 5,
    // notes screen). A channel note has no play position to stamp.
    var noteOpen by remember(channelId) { mutableStateOf(false) }
    // In-channel search: the field, the submitted words and their results.
    var searchOpen by remember(channelId) { mutableStateOf(restored && TubeChannelMemory.searchOpen) }
    var searchQuery by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.searchQuery else "") }
    var searchSubmitted by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.searchSubmitted else "") }
    var searchItems by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.searchItems else emptyList()) }
    var searchContinuation by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.searchContinuation else null) }
    var searchLoading by remember(channelId) { mutableStateOf(false) }
    var searchPaging by remember(channelId) { mutableStateOf(false) }
    var searchFailed by remember(channelId) { mutableStateOf(restored && TubeChannelMemory.searchFailed) }
    // A search answer that lands after the words changed is thrown away,
    // never shown under the wrong query (the search page's guard).
    var searchGeneration by remember(channelId) { mutableIntStateOf(0) }
    // The Shorts tab's grid: its shorts, the next page's token, and
    // whether the tab has been asked at all (an empty answer is a real
    // answer — "No Shorts found" — never re-asked on every return).
    var shorts by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.shorts else emptyList()) }
    var shortsContinuation by remember(channelId) { mutableStateOf(if (restored) TubeChannelMemory.shortsContinuation else null) }
    var shortsLoaded by remember(channelId) { mutableStateOf(restored && TubeChannelMemory.shortsLoaded) }
    var shortsLoading by remember(channelId) { mutableStateOf(false) }
    var shortsPaging by remember(channelId) { mutableStateOf(false) }
    var shortsFailed by remember(channelId) { mutableStateOf(restored && TubeChannelMemory.shortsFailed) }
    // A tapped short opens the reel over the channel; Back closes it.
    var reelOpen by remember(channelId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun keepSearch() {
        TubeChannelMemory.putSearch(
            channelId, searchOpen, searchQuery, searchSubmitted,
            searchItems, searchContinuation, searchFailed,
        )
    }

    suspend fun runChannelSearch(words: String) {
        val trimmed = words.trim()
        if (trimmed.isEmpty()) return
        val generation = ++searchGeneration
        searchSubmitted = trimmed
        searchLoading = true
        searchFailed = false
        val feed = TubeClient.channelSearch(channelId, trimmed)
        if (generation != searchGeneration) return
        if (feed != null) {
            searchItems = feed.items.distinctBy { it.key() }
            searchContinuation = feed.continuation
        } else {
            searchItems = emptyList()
            searchContinuation = null
            searchFailed = true
        }
        searchLoading = false
        keepSearch()
    }

    suspend fun loadMoreSearch() {
        val token = searchContinuation ?: return
        if (searchPaging || searchLoading || searchItems.isEmpty()) return
        val generation = searchGeneration
        searchPaging = true
        val feed = TubeClient.channelSearch(channelId, searchSubmitted, token)
        if (generation == searchGeneration && feed != null) {
            val have = searchItems.map { it.key() }.toSet()
            searchItems = searchItems + feed.items.filterNot { it.key() in have }
            searchContinuation = feed.continuation
            keepSearch()
        }
        searchPaging = false
    }

    fun closeSearch() {
        searchOpen = false
        keepSearch()
    }

    suspend fun loadChannel() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.channel(channelId)
        if (got != null) {
            page = got
            videos = got.videos
            continuation = got.continuation
        } else {
            failed = true
        }
        TubeChannelMemory.put(channelId, page, videos, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || videos.isEmpty()) return
        paging = true
        val feed = TubeClient.channelMore(token)
        if (feed != null) {
            // The next page can repeat the last row of the page before it;
            // drop rows already on screen by their id.
            val have = videos.map { it.videoId }.toSet()
            val fresh = feed.items.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                .filterNot { it.videoId in have }
            videos = videos + fresh
            continuation = feed.continuation
            TubeChannelMemory.put(channelId, page, videos, continuation, failed = false)
        }
        paging = false
    }

    fun keepShorts() {
        TubeChannelMemory.putShorts(
            channelId, shorts, shortsContinuation, shortsLoaded, shortsFailed,
        )
    }

    suspend fun loadShorts() {
        if (shortsLoading || shortsLoaded) return
        shortsLoading = true
        shortsFailed = false
        val feed = TubeClient.channelShorts(channelId, page?.shortsParams)
        if (feed != null) {
            shorts = feed.items.filterIsInstance<TubeFeedItem.Video>()
                .map { it.video }.distinctBy { it.videoId }
            shortsContinuation = feed.continuation
            shortsLoaded = true
        } else {
            shortsFailed = true
        }
        keepShorts()
        shortsLoading = false
    }

    suspend fun loadMoreShorts() {
        val token = shortsContinuation ?: return
        if (shortsPaging || shortsLoading || shorts.isEmpty()) return
        shortsPaging = true
        val feed = TubeClient.channelMore(token)
        if (feed != null) {
            val have = shorts.map { it.videoId }.toSet()
            val fresh = feed.items.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                .filterNot { it.videoId in have }
            shorts = shorts + fresh
            shortsContinuation = feed.continuation
            keepShorts()
        }
        shortsPaging = false
    }

    LaunchedEffect(channelId) {
        if (page == null && !failed) loadChannel()
        // The held search results were dropped for a language/country
        // switch: the same words are asked again in the new language.
        if (searchStale && searchOpen && searchSubmitted.isNotBlank()) {
            runChannelSearch(searchSubmitted)
        }
    }
    // The Shorts tab is asked when it is first opened, not before.
    LaunchedEffect(tab, page) {
        if (tab == TubeChannelTab.SHORTS && page != null) loadShorts()
    }

    // Where the list stood, so leaving the channel lands back on the same row.
    val listState = rememberLazyGridState(
        initialFirstVisibleItemIndex = if (restored) TubeChannelMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeChannelMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeChannelMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeChannelMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger, on the Videos tab only.
    LaunchedEffect(listState, videos.size, tab) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (tab == TubeChannelTab.VIDEOS && videos.isNotEmpty() && last >= videos.size - 4) loadMore()
        }
    }

    val searchListState = rememberLazyGridState(
        initialFirstVisibleItemIndex = if (restored) TubeChannelMemory.searchScrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeChannelMemory.searchScrollOffset else 0,
    )
    LaunchedEffect(searchListState.firstVisibleItemIndex, searchListState.firstVisibleItemScrollOffset) {
        TubeChannelMemory.searchScrollIndex = searchListState.firstVisibleItemIndex
        TubeChannelMemory.searchScrollOffset = searchListState.firstVisibleItemScrollOffset
    }
    LaunchedEffect(searchListState, searchItems.size, searchOpen) {
        snapshotFlow {
            searchListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (searchOpen && searchItems.isNotEmpty() && last >= searchItems.size - 4) loadMoreSearch()
        }
    }
    val shortsGridState = rememberLazyGridState()
    LaunchedEffect(shortsGridState, shorts.size, tab) {
        snapshotFlow {
            shortsGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (tab == TubeChannelTab.SHORTS && shorts.isNotEmpty() &&
                last >= shorts.size - 6
            ) {
                loadMoreShorts()
            }
        }
    }
    // Back closes the search first; only then does it leave the channel.
    BackHandler(enabled = searchOpen) { closeSearch() }
    // Back closes the reel over the channel before it leaves the channel.
    BackHandler(enabled = reelOpen) { reelOpen = false }

    val channel = page?.channel
    val topName = channel?.name?.takeIf { it.isNotBlank() }
        ?: nameHint.takeIf { it.isNotBlank() } ?: "Channel"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, the channel's name, and the in-channel search
        // button. While the search is open the field stands in the row
        // instead (the search page's field shape), and its back arrow
        // closes the search, not the channel.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (searchOpen) closeSearch() else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            if (searchOpen) {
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
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search this channel",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(MhTubeAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { scope.launch { runChannelSearch(searchQuery) } },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(Modifier.clickable {
                            // Clearing returns to the hint: the old results
                            // go with the words, and a search still in
                            // flight is discarded by the generation guard.
                            searchGeneration++
                            searchQuery = ""
                            searchSubmitted = ""
                            searchItems = emptyList()
                            searchContinuation = null
                            searchFailed = false
                            searchLoading = false
                            keepSearch()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.width(4.dp))
            } else {
                Text(
                    text = topName,
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (tab == TubeChannelTab.VIDEOS) {
                    // Flow's layout toggle: grid cards or thumbnail-left
                    // rows, remembered (rows are Flow's channel default).
                    IconButton(onClick = {
                        TubeSettingsStore.setChannelGridView(
                            !TubeSettingsStore.channelGridView,
                        )
                    }) {
                        Icon(
                            imageVector = if (TubeSettingsStore.channelGridView) {
                                Icons.Filled.ViewList
                            } else {
                                Icons.Filled.GridView
                            },
                            contentDescription = if (
                                TubeSettingsStore.channelGridView
                            ) {
                                "List view"
                            } else {
                                "Grid view"
                            },
                            tint = MhTextPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                if (tab != TubeChannelTab.SHORTS) {
                    IconButton(onClick = {
                        searchOpen = true
                        keepSearch()
                    }) {
                        Icon(Icons.Filled.Search, contentDescription = "Search this channel", tint = MhTextPrimary, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }

        // AiSList banner (Flow): a listed channel says so, and
        // "Show its videos" allows it from then on.
        val aiVerdict = TubeAiList.verdict(channelId, null)
        if (aiVerdict != 0 &&
            (TubeSettingsStore.aiListBlock ||
                TubeSettingsStore.aiListWarn)
        ) {
            var allowed by remember(channelId) {
                mutableStateOf(false)
            }
            if (!allowed) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MhCard)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (aiVerdict == 2) {
                            "This channel is on the AiSList " +
                                "block list"
                        } else {
                            "This channel is on the AiSList " +
                                "warn list"
                        },
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Show its videos",
                        color = MhTubeAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            TubeAiList.allow(channelId)
                            allowed = true
                        },
                    )
                }
            }
        }

        when {
            searchOpen -> Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    searchLoading && searchItems.isEmpty() ->
                        TubeFeedSkeleton(Modifier.fillMaxSize())
                    searchFailed -> TubeChannelSearchError(
                        onRetry = { scope.launch { runChannelSearch(searchSubmitted) } },
                    )
                    searchSubmitted.isBlank() -> TubeChannelSearchHint(channelName = topName)
                    searchItems.isEmpty() -> TubeChannelSearchEmpty(words = searchSubmitted)
                    else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        // The same feed plan Flow gives channel search:
                        // rows by default, grid cards when the toggle
                        // says so, channel rows spanning their row.
                        val plan = tubeFeedGridPlan(
                            widthDp = maxWidth.value,
                            listMode = !TubeSettingsStore.channelGridView,
                            spansOwnRow = searchItems.map {
                                it is TubeFeedItem.Channel ||
                                    it is TubeFeedItem.Shelf
                            },
                            includeLastRun = searchContinuation == null,
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(plan.columns),
                            state = searchListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = if (plan.dense) 4.dp else 12.dp,
                                end = if (plan.dense) 4.dp else 12.dp,
                                top = 4.dp,
                                bottom = 8.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(
                                if (plan.dense) 8.dp else 12.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(
                                plan.rowSpacingDp.dp,
                            ),
                        ) {
                            gridItemsIndexed(
                                searchItems,
                                key = { _, item -> item.key() },
                                span = { index, item ->
                                    if (
                                        item is TubeFeedItem.Channel ||
                                        item is TubeFeedItem.Shelf ||
                                        index in plan.partialRows
                                    ) {
                                        GridItemSpan(maxLineSpan)
                                    } else {
                                        GridItemSpan(1)
                                    }
                                },
                            ) { index, item ->
                                when (item) {
                                    is TubeFeedItem.Video -> when {
                                        plan.isListCard(index) ->
                                            TubeSearchListRow(
                                                video = item.video,
                                                thumbnailWidthDp =
                                                    plan.listThumbnailWidthDp,
                                            ) {
                                                onOpenVideo(
                                                    item.video.videoId,
                                                    item.video.title,
                                                )
                                            }
                                        plan.columns == 1 ->
                                            TubeVideoRow(item.video) {
                                                onOpenVideo(
                                                    item.video.videoId,
                                                    item.video.title,
                                                )
                                            }
                                        else -> TubeSearchGridCard(item.video) {
                                            onOpenVideo(
                                                item.video.videoId,
                                                item.video.title,
                                            )
                                        }
                                    }
                                    is TubeFeedItem.Channel ->
                                        TubeChannelRow(item.channel) {
                                            if (
                                                item.channel.channelId !=
                                                channelId
                                            ) {
                                                onOpenChannel(
                                                    item.channel.channelId,
                                                    item.channel.name,
                                                )
                                            }
                                        }
                                    is TubeFeedItem.Playlist ->
                                        if (
                                            plan.isListCard(index) ||
                                            plan.columns == 1
                                        ) {
                                            TubePlaylistRow(item.playlist) {
                                                onOpenPlaylist(
                                                    item.playlist.playlistId,
                                                    item.playlist.title,
                                                )
                                            }
                                        } else {
                                            TubeSearchPlaylistCard(
                                                item.playlist,
                                            ) {
                                                onOpenPlaylist(
                                                    item.playlist.playlistId,
                                                    item.playlist.title,
                                                )
                                            }
                                        }
                                    // Search strips never stand here.
                                    is TubeFeedItem.Shelf -> Unit
                                }
                            }
                            if (searchPaging) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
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
                        }
                    }
                }
            }
            loading && page == null -> TubeFeedSkeleton(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            failed && page == null -> Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                TubeChannelError(onRetry = { scope.launch { loadChannel() } })
            }
            channel != null -> {
                // Header: avatar, name, subscribers and video count.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MhCard),
                    ) {
                        if (!channel.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.thumbnailUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = channel.name,
                            color = MhTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val counts = listOfNotNull(channel.subscriberText, channel.videoCountText)
                            .joinToString(" • ")
                        if (counts.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(counts, color = MhTextSecondary, fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }

                // Subscribe: a local follow (TubeFollowStore) — no YouTube
                // account, so no YouTube-side subscription exists to make.
                val followed = channel.channelId in TubeFollowStore.followedIds
                Button(
                    onClick = { TubeFollowStore.toggle(channel.channelId, channel.name) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (followed) MhCard else MhTubeAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = if (followed) "Following" else "Subscribe",
                        color = if (followed) MhTextPrimary else Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(8.dp))

                // Note: the viewer's own note on this channel (queue step 5,
                // notes screen) — the editor opens over the page.
                Button(
                    onClick = { noteOpen = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Text(
                        text = if (TubeNoteStore.noteFor(TubeNoteKind.CHANNEL, channel.channelId) != null) {
                            "Edit note"
                        } else {
                            "Note"
                        },
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(8.dp))

                // Tabs: Videos is the list; Shorts stands only when the
                // channel published that tab and the viewer's switches
                // allow it; Community is the channel's posts, on the
                // same client (fourteenth screen).
                val showShortsTab = page?.shortsParams != null &&
                    TubeSettingsStore.effectiveChannelShortsTab
                Row(Modifier.fillMaxWidth()) {
                    TubeChannelTab.entries
                        .filter { it != TubeChannelTab.SHORTS || showShortsTab }
                        .forEach { entry ->
                        val selected = tab == entry
                        Column(
                            Modifier
                                .weight(1f)
                                .clickable { tab = entry }
                                .padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = entry.label(),
                                color = if (selected) MhTextPrimary else MhTextSecondary,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .background(if (selected) MhTubeAccent else Color.Transparent),
                            )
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
                        tab == TubeChannelTab.SHORTS -> when {
                            shortsLoading && shorts.isEmpty() ->
                                CircularProgressIndicator(
                                    color = MhTubeAccent,
                                    strokeWidth = 2.dp,
                                )
                            shortsFailed && shorts.isEmpty() ->
                                TubeChannelShortsError(
                                    onRetry = { scope.launch { loadShorts() } },
                                )
                            shorts.isEmpty() -> TubeChannelNoShorts()
                            else -> LazyVerticalGrid(
                                columns = GridCells.Adaptive(160.dp),
                                state = shortsGridState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                gridItems(shorts, key = { it.videoId }) { video ->
                                    TubeChannelShortCard(video) {
                                        // Flow's one decision at every door:
                                        // with the Shorts player switched off
                                        // (or Shorts hidden) a Short opens on
                                        // the watch page, not the reel.
                                        if (TubeSettingsStore.effectiveDisableShortsPlayer) {
                                            onOpenVideo(video.videoId, video.title)
                                        } else {
                                            TubeShortsMemory.requestOpen(video)
                                            reelOpen = true
                                        }
                                    }
                                }
                                if (shortsPaging) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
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
                            }
                        }
                        tab == TubeChannelTab.COMMUNITY -> TubeCommunityList(
                            channelId = channel.channelId,
                            channelName = channel.name,
                            avatarUrl = channel.thumbnailUrl,
                            postsParams = page?.postsParams,
                            onOpenPost = onOpenPost,
                            onOpenVideo = onOpenVideo,
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenChannel = onOpenChannel,
                        )
                        videos.isEmpty() -> TubeChannelNoVideos()
                        else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                            // Flow's channel plan: thumbnail-left rows
                            // by default, grid cards when the top-bar
                            // toggle says so, columns from the width
                            // and the Feed columns setting.
                            val plan = tubeFeedGridPlan(
                                widthDp = maxWidth.value,
                                listMode = !TubeSettingsStore.channelGridView,
                                spansOwnRow = videos.map { false },
                                includeLastRun = continuation == null,
                            )
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(plan.columns),
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = if (plan.dense) 4.dp else 12.dp,
                                    end = if (plan.dense) 4.dp else 12.dp,
                                    top = 4.dp,
                                    bottom = 8.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(
                                    if (plan.dense) 8.dp else 12.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(
                                    plan.rowSpacingDp.dp,
                                ),
                            ) {
                                gridItemsIndexed(
                                    videos,
                                    key = { _, video -> video.videoId },
                                    span = { index, _ ->
                                        if (index in plan.partialRows) {
                                            GridItemSpan(maxLineSpan)
                                        } else {
                                            GridItemSpan(1)
                                        }
                                    },
                                ) { index, video ->
                                    when {
                                        plan.isListCard(index) ->
                                            TubeSearchListRow(
                                                video = video,
                                                thumbnailWidthDp =
                                                    plan.listThumbnailWidthDp,
                                            ) {
                                                onOpenVideo(
                                                    video.videoId,
                                                    video.title,
                                                )
                                            }
                                        plan.columns == 1 ->
                                            TubeVideoRow(video) {
                                                onOpenVideo(
                                                    video.videoId,
                                                    video.title,
                                                )
                                            }
                                        else -> TubeSearchGridCard(video) {
                                            onOpenVideo(
                                                video.videoId,
                                                video.title,
                                            )
                                        }
                                    }
                                }
                                if (paging) {
                                    item(
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 14.dp),
                                            contentAlignment =
                                                Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                color = MhTubeAccent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // The Note editor, over the page: the channel as the call knows it.
    // A channel note has no play position to stamp. Saving blank text
    // deletes the note — the store's rule, stated in the editor itself.
    val channelForNote = channel
    if (noteOpen && channelForNote != null) {
        TubeNoteEditorDialog(
            title = channelForNote.name,
            initialText = TubeNoteStore.noteFor(TubeNoteKind.CHANNEL, channelForNote.channelId)?.text.orEmpty(),
            currentPositionMs = null,
            onSave = { text ->
                TubeNoteStore.save(
                    TubeNoteKind.CHANNEL,
                    channelForNote.channelId,
                    text,
                    TubeNoteSubject(
                        title = channelForNote.name,
                        channelName = channelForNote.name,
                        channelId = channelForNote.channelId,
                        thumbnailUrl = channelForNote.thumbnailUrl.orEmpty(),
                        durationSeconds = 0,
                    ),
                )
                noteOpen = false
            },
            onDismiss = { noteOpen = false },
        )
    }

    // The reel over the channel: the tapped short stands first, swiping
    // continues into the reel's own chain, Back (or the arrow) returns
    // to this channel's Shorts grid.
    if (reelOpen) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            TubeShortsScreen(
                onOpenChannel = { id, name ->
                    reelOpen = false
                    if (id != channelId) onOpenChannel(id, name)
                },
            )
            IconButton(
                onClick = { reelOpen = false },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = topInset, start = 4.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to channel",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/**
 * One portrait reel card on the channel Shorts grid: 9:16 poster with
 * large corners, an 8dp gap, the title in two semibold lines, then the
 * view count under it — the same card the Search Shorts grid draws.
 */
@Composable
private fun TubeChannelShortCard(video: TubeVideo, onOpen: () -> Unit) {
    Column(Modifier.clickable { onOpen() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard),
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (video.title.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        video.viewCountText?.takeIf { it.isNotBlank() }?.let { views ->
            Text(
                text = views,
                color = MhTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The Shorts tab answered with nothing: Flow's words, no pretence. */
@Composable
private fun TubeChannelNoShorts() {
    Text(
        text = "No Shorts found",
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 32.dp),
    )
}

/** The Shorts tab call failed: plain words + a Retry that really reruns it. */
@Composable
private fun TubeChannelShortsError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load Shorts",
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

/** The search is open but nothing submitted yet: plain words, no pretence. */
@Composable
private fun TubeChannelSearchHint(channelName: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Search this channel",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Type words and press Search to find videos and playlists from $channelName.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The channel search answered with nothing: plain words, not a failure. */
@Composable
private fun TubeChannelSearchEmpty(words: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No results",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Nothing in this channel matches \"$words\".",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** The channel search call failed: plain words + a Retry that really reruns it. */
@Composable
private fun TubeChannelSearchError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not search this channel",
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

/** The channel call failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeChannelError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load this channel",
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

/** The channel answered but brought no videos: plain words, no pretence. */
@Composable
private fun TubeChannelNoVideos() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No videos here",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "YouTube's answer for this channel brought no videos.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * What the channel screen keeps across leaving and coming back — the same
 * screen-level-memory shape as the Home feed, because this app has no DI
 * graph and one channel is open at a time. A different channel clears it.
 */
internal object TubeChannelMemory {
    var channelId: String? = null
        private set
    var page: TubeChannelPage? = null
        private set
    var videos: List<TubeVideo> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    var searchOpen: Boolean = false
        private set
    var searchQuery: String = ""
        private set
    var searchSubmitted: String = ""
        private set
    var searchItems: List<TubeFeedItem> = emptyList()
        private set
    var searchContinuation: String? = null
        private set
    var searchFailed: Boolean = false
        private set
    var searchScrollIndex: Int = 0
    var searchScrollOffset: Int = 0
    var shorts: List<TubeVideo> = emptyList()
        private set
    var shortsContinuation: String? = null
        private set
    var shortsLoaded: Boolean = false
        private set
    var shortsFailed: Boolean = false
        private set

    fun put(
        channelId: String,
        page: TubeChannelPage?,
        videos: List<TubeVideo>,
        continuation: String?,
        failed: Boolean,
    ) {
        // A different channel never inherits the last channel's search
        // or its Shorts grid.
        if (this.channelId != channelId) {
            shorts = emptyList()
            shortsContinuation = null
            shortsLoaded = false
            shortsFailed = false
            searchOpen = false
            searchQuery = ""
            searchSubmitted = ""
            searchItems = emptyList()
            searchContinuation = null
            searchFailed = false
            searchScrollIndex = 0
            searchScrollOffset = 0
        }
        this.channelId = channelId
        this.page = page
        this.videos = videos
        this.continuation = continuation
        this.failed = failed
    }

    fun putSearch(
        channelId: String,
        open: Boolean,
        query: String,
        submitted: String,
        items: List<TubeFeedItem>,
        continuation: String?,
        failed: Boolean,
    ) {
        if (this.channelId != channelId) {
            // Searching before the channel itself loaded: the search is
            // this channel's, so the last channel's page goes with it.
            this.channelId = channelId
            page = null
            videos = emptyList()
            this.continuation = null
            this.failed = false
            scrollIndex = 0
            scrollOffset = 0
            searchScrollIndex = 0
            searchScrollOffset = 0
            shorts = emptyList()
            shortsContinuation = null
            shortsLoaded = false
            shortsFailed = false
        }
        searchOpen = open
        searchQuery = query
        searchSubmitted = submitted
        searchItems = items
        searchContinuation = continuation
        searchFailed = failed
    }

    fun putShorts(
        channelId: String,
        shorts: List<TubeVideo>,
        continuation: String?,
        loaded: Boolean,
        failed: Boolean,
    ) {
        if (this.channelId != channelId) return
        this.shorts = shorts
        shortsContinuation = continuation
        shortsLoaded = loaded
        shortsFailed = failed
    }

    private var epoch: Int = -1

    /**
     * A language/country switch drops the held page, videos, Shorts
     * grid and search results, keeping the search words. True when it
     * dropped a finished in-channel search, so the screen asks again
     * in the new language at once.
     */
    fun clearIfStale(currentEpoch: Int): Boolean {
        if (epoch == currentEpoch) return false
        epoch = currentEpoch
        val hadSearch = searchOpen && searchSubmitted.isNotBlank() &&
            (searchItems.isNotEmpty() || searchFailed)
        page = null
        videos = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
        searchItems = emptyList()
        searchContinuation = null
        searchFailed = false
        searchScrollIndex = 0
        searchScrollOffset = 0
        shorts = emptyList()
        shortsContinuation = null
        shortsLoaded = false
        shortsFailed = false
        return hadSearch
    }
}
