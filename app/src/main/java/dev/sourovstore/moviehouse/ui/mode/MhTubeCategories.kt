package dev.sourovstore.moviehouse.ui.mode

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeCommunityPost
import dev.sourovstore.moviehouse.data.TubeExploreShelf
import dev.sourovstore.moviehouse.data.TubeExploreShelfStyle
import dev.sourovstore.moviehouse.data.TubeExploreTab
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeHiddenRows
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeMusicHome
import dev.sourovstore.moviehouse.data.TubeMusicShelf
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.tubeFilterRegions
import dev.sourovstore.moviehouse.data.tubeSortedRegions
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * MH TUBE — CATEGORIES (owner, 2026-12-10 — queue step 5, thirteenth screen)
 * =============================================================================
 * Flow's CategoriesScreen is a pager over YouTube's Explore destinations —
 * one tab per destination, each rendering what its own answer serves. Ours
 * is the same arrangement, our own code: a chip row of the seven
 * destinations, each loaded by [TubeClient.exploreDestination] (or the
 * music charts for Music), with the rows the Home feed already knows.
 *
 * The destinations (browse ids measured from Flow's ExploreDestinations —
 * the ids only, not their code): Live, Gaming, Music, News, Sports,
 * Learning, Fashion. FEtrending / FEexplore / FEshorts are HTTP 400 on
 * every innertube client (Flow's own probe, 2026-09-18), so there is no
 * "Trending" destination — these seven are the whole list. The channel
 * destinations (Live, Gaming, Sports, Learning, Fashion) are channel
 * browses under the skin; Gaming carries its Trending params, News
 * (FEnews_destination) publishes its own sub-tabs ("Top stories" /
 * "Sports" / "World") out of the answer, and Music is the charts on
 * YouTube Music (FEmusic_charts, WEB_REMIX).
 *
 * A destination's rows are kept in [TubeCategoriesMemory] per destination,
 * so switching between them does not reload or lose the place. Music's
 * charts are shelves of songs, played audio-only through the shared mini
 * player ([TubeAudioMiniPlayer]) like the artist and album pages — an
 * album card in a chart shelf is dropped by the parser, not shown as a
 * song. Leaving the screen stops the song.
 *
 * The News destination's community posts stand under its video rows as
 * the post cards the channel screen uses (2026-12-12): the parser
 * collects them from the selected tab and from each continuation page,
 * a card tap opens the single-post page. Their place among the videos
 * is not kept — the feed rows and the posts arrive as two lists, so
 * grouping them honestly beats pretending at an interleaved order.
 *
 * A shelf stands under its own title, and where the answer published a
 * see-all door for it (its endpoint's browse id + params) a "See all"
 * opens that shelf's paginated grid over the destination — Back returns
 * to the shelves, the destination stays selected (2026-12-12). A shelf
 * whose door is a playlist (browse id "VL...") opens the playlist screen
 * instead. Rows the answer served outside any shelf (and later pages)
 * stand after the shelves, never twice.
 *
 * Rows carry the local hides (2026-12-12, the Home/Search store):
 * Not interested / Don't show this channel on video, channel, grid
 * and chart-song rows, with the shared Undo bar under the list. The
 * hides filter every view — shelves (a shelf hidden down to nothing
 * does not stand), loose rows, the see-all grid, the Music charts
 * (the queue is the shown songs) and News posts from a hidden
 * channel. A destination hidden down to nothing says so plainly
 * with a Load more, never "nothing in this category".
 */
enum class TubeCategory(
    val label: String,
    val browseId: String,
    val params: String? = null,
) {
    LIVE("Live", "UC4R8DWoMoI7CAwX8_LjQHig"),
    GAMING("Gaming", "UCOpNcN46UbXVtpKMrmU4Abg", "Egh0cmVuZGluZw%3D%3D"),
    MUSIC("Music", "FEmusic_charts"),
    NEWS("News", "FEnews_destination"),
    SPORTS("Sports", "UCEgdi0XIXXZ-qJOFPf4JSKw"),
    LEARNING("Learning", "UCtFRv9O2AHqOZjjynzrv-xg"),
    FASHION("Fashion", "UCrpQ4p1Ql_hG8rKXIKM1MOQ"),
}

/** One video destination's loaded page, kept per destination in memory. */
internal data class TubeExploreCache(
    val items: List<TubeFeedItem> = emptyList(),
    val posts: List<TubeCommunityPost> = emptyList(),
    val shelves: List<TubeExploreShelf> = emptyList(),
    val continuation: String? = null,
    val tabs: List<TubeExploreTab> = emptyList(),
    val failed: Boolean = false,
)

internal object TubeCategoriesMemory {
    private var epoch: Int = -1

    /** A language/country switch drops every held destination. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        clear()
    }
    var selected: TubeCategory = TubeCategory.LIVE
        private set
    var explorePages: Map<TubeCategory, TubeExploreCache> = emptyMap()
        private set
    var musicShelves: List<TubeMusicShelf> = emptyList()
        private set
    var musicContinuation: String? = null
        private set
    var musicFailed: Boolean = false
        private set
    // One scroll place per destination (Flow keeps a grid state per
    // category), so swiping back lands where that destination was left
    // and returning to the screen restores each one.
    var scrollPlaces: Map<TubeCategory, Pair<Int, Int>> = emptyMap()
        private set

    fun scrollPlace(category: TubeCategory): Pair<Int, Int> =
        scrollPlaces[category] ?: (0 to 0)

    fun putScrollPlace(category: TubeCategory, index: Int, offset: Int) {
        if (scrollPlace(category) != index to offset) {
            scrollPlaces = scrollPlaces + (category to (index to offset))
        }
    }

    fun select(category: TubeCategory) {
        selected = category
    }

    fun putExplore(
        category: TubeCategory,
        items: List<TubeFeedItem>,
        continuation: String?,
        tabs: List<TubeExploreTab>,
        failed: Boolean,
        posts: List<TubeCommunityPost> = emptyList(),
        shelves: List<TubeExploreShelf> = emptyList(),
    ) {
        explorePages = explorePages +
            (category to TubeExploreCache(items, posts, shelves, continuation, tabs, failed))
    }

    /** A region change: nothing held describes the new country. */
    fun clear() {
        explorePages = emptyMap()
        musicShelves = emptyList()
        musicContinuation = null
        musicFailed = false
        scrollPlaces = emptyMap()
    }

    fun putMusic(
        shelves: List<TubeMusicShelf>,
        continuation: String?,
        failed: Boolean,
    ) {
        musicShelves = shelves
        musicContinuation = continuation
        musicFailed = failed
    }
}

@Composable
fun TubeCategoriesScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
    onOpenMusicArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenPost: (postId: String) -> Unit = {},
    onOpenMusicSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
) {
    TubeCategoriesMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    var selected by remember { mutableStateOf(TubeCategoriesMemory.selected) }
    val scope = rememberCoroutineScope()
    // Flow's destination pager: the destinations stand side by side and
    // only the settled page loads, so a swipe across several fetches
    // the last one alone; a neighbour seen mid-swipe shows what memory
    // holds for it, or the skeleton, and never loads. The first settled
    // value is the page the pager opened on.
    val pagerState = rememberPagerState(
        initialPage = TubeCategoriesMemory.selected.ordinal,
    ) { TubeCategory.entries.size }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.drop(1).collect { page ->
            selected = TubeCategory.entries[page]
        }
    }

    // --- the selected destination's page, restored from memory ----------
    val exploreCache = TubeCategoriesMemory.explorePages[selected]
    var items by remember(selected) { mutableStateOf(exploreCache?.items ?: emptyList()) }
    var posts by remember(selected) { mutableStateOf(exploreCache?.posts ?: emptyList()) }
    var shelves by remember(selected) { mutableStateOf(exploreCache?.shelves ?: emptyList()) }
    var continuation by remember(selected) { mutableStateOf(exploreCache?.continuation) }
    var tabs by remember(selected) { mutableStateOf(exploreCache?.tabs ?: emptyList()) }
    var loading by remember(selected) { mutableStateOf(false) }
    var paging by remember(selected) { mutableStateOf(false) }
    var failed by remember(selected) { mutableStateOf(exploreCache?.failed ?: false) }

    var musicShelves by remember(selected) {
        mutableStateOf(if (selected == TubeCategory.MUSIC) TubeCategoriesMemory.musicShelves else emptyList())
    }
    var musicContinuation by remember(selected) {
        mutableStateOf(if (selected == TubeCategory.MUSIC) TubeCategoriesMemory.musicContinuation else null)
    }
    var musicFailed by remember(selected) {
        mutableStateOf(if (selected == TubeCategory.MUSIC) TubeCategoriesMemory.musicFailed else false)
    }
    var musicLoading by remember(selected) { mutableStateOf(false) }
    var musicPaging by remember(selected) { mutableStateOf(false) }
    var currentSong by remember(selected) { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember(selected) { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember(selected) { mutableStateOf(false) }
    val audioControl = remember(selected) { TubeAudioControl() }

    // --- one shelf's see-all grid, over the destination -----------------
    var openShelf by remember(selected) { mutableStateOf<TubeExploreShelf?>(null) }
    var gridItems by remember(selected) { mutableStateOf<List<TubeFeedItem>>(emptyList()) }
    var gridContinuation by remember(selected) { mutableStateOf<String?>(null) }
    var gridLoading by remember(selected) { mutableStateOf(false) }
    var gridPaging by remember(selected) { mutableStateOf(false) }
    var gridFailed by remember(selected) { mutableStateOf(false) }
    var gridPagingFailed by remember(selected) { mutableStateOf(false) }
    BackHandler(enabled = openShelf != null) { openShelf = null }
    var showRegionDialog by remember { mutableStateOf(false) }

    // The last row hide, for the Undo bar under the list. It stands a
    // few seconds, then goes on its own; a new destination starts
    // without it. The hide itself stays until Undo or the settings
    // clear row.
    var hiddenNotice by remember(selected) { mutableStateOf<TubeHiddenNotice?>(null) }
    LaunchedEffect(hiddenNotice) {
        if (hiddenNotice != null) {
            delay(6_000)
            hiddenNotice = null
        }
    }

    suspend fun loadExplore(browseId: String, params: String?) {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.exploreDestination(browseId, params)
        if (got != null) {
            items = got.items
            posts = got.posts
            shelves = got.shelves
            continuation = got.continuation
            tabs = got.tabs
        } else {
            failed = true
        }
        TubeCategoriesMemory.putExplore(selected, items, continuation, tabs, failed, posts, shelves)
        loading = false
    }

    suspend fun loadMoreExplore() {
        val token = continuation ?: return
        if (paging || loading || (items.isEmpty() && posts.isEmpty())) return
        paging = true
        val feed = TubeClient.channelMore(token)
        if (feed != null) {
            // The next page can repeat the last row of the page before it;
            // drop rows already on screen by their id.
            val have = items.map { it.key() }.toSet()
            items = items + feed.items.filterNot { it.key() in have }
            val havePosts = posts.map { it.id }.toSet()
            posts = posts + feed.posts.filterNot { it.id in havePosts }
            continuation = feed.continuation
            TubeCategoriesMemory.putExplore(selected, items, continuation, tabs, failed = false, posts = posts, shelves = shelves)
        }
        paging = false
    }

    suspend fun loadShelfGrid(shelf: TubeExploreShelf) {
        val params = shelf.moreParams ?: return
        // The door's own browse id, unless it is a playlist (that opens
        // the playlist screen, never a grid) — then the destination's.
        val browseId = shelf.moreBrowseId?.takeUnless { it.startsWith("VL") }
            ?: selected.browseId
        openShelf = shelf
        gridItems = emptyList()
        gridContinuation = null
        gridFailed = false
        gridLoading = true
        val got = TubeClient.exploreShelf(browseId, params)
        if (got != null) {
            gridItems = got.items.distinctBy { it.key() }
            gridContinuation = got.continuation
        } else {
            gridFailed = true
        }
        gridLoading = false
    }

    suspend fun loadMoreShelfGrid() {
        val token = gridContinuation ?: return
        if (gridPaging || gridLoading || gridItems.isEmpty()) return
        gridPaging = true
        gridPagingFailed = false
        val feed = TubeClient.channelMore(token)
        if (feed != null) {
            val have = gridItems.map { it.key() }.toSet()
            gridItems = gridItems + feed.items.filterNot { it.key() in have }
            gridContinuation = feed.continuation
        } else {
            gridPagingFailed = true
        }
        gridPaging = false
    }

    suspend fun loadMusic() {
        if (musicLoading) return
        musicLoading = true
        musicFailed = false
        val got = TubeClient.musicCharts()
        if (got != null) {
            musicShelves = got.shelves
            musicContinuation = got.continuation
        } else {
            musicFailed = true
        }
        TubeCategoriesMemory.putMusic(musicShelves, musicContinuation, musicFailed)
        musicLoading = false
    }

    suspend fun loadMoreMusic() {
        val token = musicContinuation ?: return
        if (musicPaging || musicLoading || musicShelves.isEmpty()) return
        musicPaging = true
        val next: TubeMusicHome? = TubeClient.musicHomeMore(token)
        if (next != null) {
            // The next shelves can repeat the last songs of the page before
            // it; drop songs already on screen by their id, and a shelf
            // left empty by that.
            val have = musicShelves.flatMap { it.songs }.map { it.videoId }.toSet()
            val fresh = next.shelves.map { shelf ->
                shelf.copy(songs = shelf.songs.filterNot { it.videoId in have })
            }.filter { it.songs.isNotEmpty() }
            musicShelves = musicShelves + fresh
            musicContinuation = next.continuation
            TubeCategoriesMemory.putMusic(musicShelves, musicContinuation, failed = false)
        }
        musicPaging = false
    }

    LaunchedEffect(selected) {
        TubeCategoriesMemory.select(selected)
        if (selected == TubeCategory.MUSIC) {
            if (musicShelves.isEmpty() && !musicFailed) loadMusic()
        } else {
            if (items.isEmpty() && posts.isEmpty() && !failed) loadExplore(selected.browseId, selected.params)
        }
    }

    // One scroll state per destination, like Flow's per-category grid
    // states: each destination keeps its own place across swipes, and
    // the remembered places restore them when the screen returns. The
    // neighbour preview uses its destination's own state too, so the
    // page seen mid-swipe stands where it was left.
    val listStates = remember {
        TubeCategory.entries.associateWith { category ->
            val (index, offset) = TubeCategoriesMemory.scrollPlace(category)
            LazyListState(index, offset)
        }
    }
    val gridStates = remember {
        TubeCategory.entries.associateWith { category ->
            val (index, offset) = TubeCategoriesMemory.scrollPlace(category)
            LazyGridState(index, offset)
        }
    }
    val listState = listStates.getValue(selected)
    val categoriesGridState = gridStates.getValue(selected)
    LaunchedEffect(selected, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        if (selected == TubeCategory.MUSIC) {
            TubeCategoriesMemory.putScrollPlace(
                selected,
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
    }
    LaunchedEffect(
        selected,
        categoriesGridState.firstVisibleItemIndex,
        categoriesGridState.firstVisibleItemScrollOffset,
    ) {
        if (selected != TubeCategory.MUSIC) {
            TubeCategoriesMemory.putScrollPlace(
                selected,
                categoriesGridState.firstVisibleItemIndex,
                categoriesGridState.firstVisibleItemScrollOffset,
            )
        }
    }
    // Which shelves stand expanded past their preview (Flow's expander).
    var expandedShelves by remember(selected) {
        mutableStateOf<Set<String>>(emptySet())
    }
    // A Short tapped here opens the reel over this screen, the way the
    // channel Shorts grid does; Back returns to the destination. With
    // the Shorts player switched off (or Shorts hidden) Flow's one
    // decision sends it to the watch page instead, at this door too.
    var reelOpen by remember(selected) { mutableStateOf(false) }
    BackHandler(enabled = reelOpen) { reelOpen = false }
    val openShort: (TubeVideo) -> Unit = { video ->
        if (TubeSettingsStore.effectiveDisableShortsPlayer) {
            onOpenVideo(video.videoId, video.title)
        } else {
            TubeShortsMemory.requestOpen(video)
            reelOpen = true
        }
    }
    // One page ahead of the finger, on a video destination only — the
    // Music charts page with a Load more button instead.
    LaunchedEffect(categoriesGridState, items.size, posts.size, selected) {
        snapshotFlow {
            val info = categoriesGridState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (last, total) ->
            if (selected != TubeCategory.MUSIC && total > 0 && last >= total - 4) {
                loadMoreExplore()
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the screen's name.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (openShelf != null) openShelf = null else onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = openShelf?.title?.takeIf { it.isNotBlank() } ?: "Categories",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Flow's region button, left of the view toggle: the
            // globe opens the country picker; the pick is the
            // content country of every call, and the page reloads.
            IconButton(onClick = { showRegionDialog = true }) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = "Change trending region (current: " +
                        TubeSettingsStore.trendingRegion + ")",
                    tint = MhTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            // Flow's view toggle: thumbnail-left rows, or cards. It
            // governs the shelf see-all grid and the loading skeleton;
            // the shelf page itself follows the feed columns.
            IconButton(
                onClick = {
                    TubeSettingsStore.setCategoriesListView(
                        !TubeSettingsStore.categoriesListView,
                    )
                },
            ) {
                Icon(
                    imageVector = if (TubeSettingsStore.categoriesListView) {
                        Icons.Filled.GridView
                    } else {
                        Icons.Filled.ViewList
                    },
                    contentDescription = if (TubeSettingsStore.categoriesListView) {
                        "Switch to grid view"
                    } else {
                        "Switch to list view"
                    },
                    tint = MhTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (showRegionDialog) {
            TubeRegionDialog(
                selected = TubeSettingsStore.trendingRegion,
                onDismiss = { showRegionDialog = false },
                onSelect = { code ->
                    showRegionDialog = false
                    if (code != TubeSettingsStore.trendingRegion) {
                        TubeSettingsStore.setTrendingRegion(code)
                        // Every destination honours the region, so
                        // nothing held still describes this country.
                        TubeCategoriesMemory.clear()
                        openShelf = null
                        items = emptyList()
                        posts = emptyList()
                        shelves = emptyList()
                        continuation = null
                        tabs = emptyList()
                        failed = false
                        musicShelves = emptyList()
                        musicContinuation = null
                        musicFailed = false
                        scope.launch {
                            if (selected == TubeCategory.MUSIC) {
                                loadMusic()
                            } else {
                                loadExplore(selected.browseId, selected.params)
                            }
                        }
                    }
                },
            )
        }

        // The destinations: one pill each, the picked one in the Tube blue.
        // Hidden while a shelf grid stands over the destination.
        if (openShelf == null) LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            items(TubeCategory.entries, key = { it.name }) { category ->
                val picked = TubeCategory.entries[pagerState.currentPage] == category
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (picked) MhTubeAccent else MhCard)
                        .clickable {
                            scope.launch { pagerState.animateScrollToPage(category.ordinal) }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = category.label,
                        color = if (picked) Color.White else MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            item { Spacer(Modifier.width(12.dp)) }
        }

        // What stands after the viewer's own hides. Both hide lists
        // are Compose state, so hiding a row drops it at once and
        // Undo brings it back without a reload. A shelf hidden down
        // to nothing does not stand; News posts from a hidden
        // channel go with its videos.
        val hiddenVideoIds = TubeHiddenStore.hiddenVideoIds.toSet()
        val hiddenChannelIds = TubeHiddenStore.hiddenChannels.keys
        // Shorts switched off at the master takes every Short out of
        // the destination, shelf and loose alike (Flow's rule); a shelf
        // left with nothing does not stand.
        val shortsOn = TubeSettingsStore.shortsContent
        val displayedShelves = shelves.map { shelf ->
            shelf.copy(
                items = TubeHiddenRows.filter(
                    shelf.items, hiddenVideoIds, hiddenChannelIds,
                ).filterNot { !shortsOn && it.isShortRow() },
            )
        }.filter { it.items.isNotEmpty() }
        val inShelves = shelves.flatMap { it.items }.map { it.key() }.toSet()
        val displayedLoose = TubeHiddenRows.filter(
            items.filterNot { it.key() in inShelves },
            hiddenVideoIds, hiddenChannelIds,
        ).filterNot { !shortsOn && it.isShortRow() }
        val displayedPosts = posts.filterNot {
            TubeHiddenStore.isChannelHidden(it.authorChannelId)
        }
        val displayedMusicShelves = musicShelves.map { shelf ->
            shelf.copy(
                songs = TubeHiddenRows.filterSongs(
                    shelf.songs, hiddenVideoIds, hiddenChannelIds,
                ),
            )
        }.filter { it.songs.isNotEmpty() }
        val displayedGridItems = TubeHiddenRows.filter(
            gridItems, hiddenVideoIds, hiddenChannelIds,
        ).filterNot { !shortsOn && it.isShortRow() }

        val isMusic = selected == TubeCategory.MUSIC
        // Raw empty (the answer brought nothing) and hidden empty
        // (it brought rows, all hidden here) say different things.
        val isEmpty = if (isMusic) musicShelves.isEmpty() else items.isEmpty() && posts.isEmpty()
        val isHiddenEmpty = !isEmpty && if (isMusic) {
            displayedMusicShelves.isEmpty()
        } else {
            displayedShelves.isEmpty() && displayedLoose.isEmpty() &&
                displayedPosts.isEmpty()
        }
        val isLoading = if (isMusic) musicLoading else loading
        val isFailed = if (isMusic) musicFailed else failed
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            // A see-all grid belongs to its destination; swiping away
            // from it would lose the shelf, so the pager stands still.
            userScrollEnabled = openShelf == null,
            key = { TubeCategory.entries[it].name },
        ) { page ->
            val pageCategory = TubeCategory.entries[page]
            if (pageCategory != selected) {
                TubeCategoryPreview(
                    category = pageCategory,
                    listState = listStates.getValue(pageCategory),
                    gridState = gridStates.getValue(pageCategory),
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPlaylist = onOpenPlaylist,
                    onOpenShort = openShort,
                )
            } else Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
            when {
                openShelf != null -> TubeShelfGrid(
                    items = displayedGridItems,
                    allHidden = gridItems.isNotEmpty() &&
                        displayedGridItems.isEmpty(),
                    loading = gridLoading,
                    paging = gridPaging,
                    pagingFailed = gridPagingFailed,
                    isListView = TubeSettingsStore.categoriesListView,
                    failed = gridFailed,
                    hasMore = gridContinuation != null,
                    onRetry = { scope.launch { openShelf?.let { loadShelfGrid(it) } } },
                    onLoadMore = { scope.launch { loadMoreShelfGrid() } },
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPlaylist = onOpenPlaylist,
                    onHideNotice = { hiddenNotice = it },
                    onOpenShort = openShort,
                )
                isLoading && isEmpty -> if (isMusic) {
                    TubeRowSkeleton(Modifier.fillMaxSize())
                } else if (TubeSettingsStore.categoriesListView) {
                    TubeListRowSkeleton(Modifier.fillMaxSize())
                } else {
                    TubeFeedSkeleton(Modifier.fillMaxSize())
                }
                isFailed && isEmpty -> TubeCategoriesError(
                    onRetry = {
                        scope.launch {
                            if (isMusic) loadMusic() else loadExplore(selected.browseId, selected.params)
                        }
                    },
                )
                isEmpty -> TubeCategoriesEmpty(selected)
                // With sub-tabs standing (News) the list below keeps
                // them and carries the hidden-empty words itself, so
                // the viewer can still switch tab out of a hidden page.
                isHiddenEmpty && tabs.size <= 1 -> TubeHiddenEmpty(
                    canLoadMore = if (isMusic) {
                        musicContinuation != null
                    } else {
                        continuation != null
                    },
                    paging = if (isMusic) musicPaging else paging,
                    onLoadMore = {
                        scope.launch {
                            if (isMusic) loadMoreMusic() else loadMoreExplore()
                        }
                    },
                )
                isMusic -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    displayedMusicShelves.forEach { shelf ->
                        item(key = "shelf:${shelf.title}:${shelf.songs.firstOrNull()?.videoId}") {
                            TubeMusicSectionHeaderWithSeeAll(
                                title = shelf.title,
                                door = shelf.seeAll,
                                onOpenSeeAll = onOpenMusicSeeAll,
                            )
                        }
                        items(shelf.songs, key = { it.videoId }) { song ->
                            TubeMusicSongRow(
                                song = song,
                                playing = currentSong?.videoId == song.videoId && isPlaying,
                                onOpen = {
                                    if (currentSong?.videoId == song.videoId) {
                                        audioControl.togglePlay?.invoke()
                                    } else {
                                        queueSongs = shelf.songs
                                        currentSong = song
                                    }
                                },
                                onOpenArtist = { id -> onOpenMusicArtist(id, song.artist) },
                                onOpenAlbum = { id -> onOpenMusicAlbum(id, song.album ?: "") },
                                onHideNotice = { hiddenNotice = it },
                            )
                        }
                    }
                    if (musicContinuation != null) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (musicPaging) {
                                    CircularProgressIndicator(
                                        color = MhTubeAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Button(
                                        onClick = { scope.launch { loadMoreMusic() } },
                                        colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                    ) {
                                        Text("Load more", color = MhTextPrimary, fontSize = 14.sp)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
                else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    // Flow's shelf page: the feed plan's columns (the
                    // Home columns choice), each shelf previewing four
                    // rows on a phone or two grid rows wider, the rest
                    // behind the expander chevron. Shelf rows stand
                    // thumbnail-left; grid cells stand as cards, a
                    // partial row's trailing cards full-row.
                    val plan = tubeFeedGridPlan(
                        widthDp = maxWidth.value,
                        listMode = false,
                        spansOwnRow = emptyList(),
                        includeLastRun = true,
                    )
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(plan.columns),
                        state = categoriesGridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(
                            if (plan.columns > 1) plan.rowSpacingDp.dp else 0.dp,
                        ),
                    ) {
                        if (tabs.size > 1) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                LazyRow(modifier = Modifier.fillMaxWidth()) {
                                    items(tabs, key = { it.title }) { tab ->
                                        val picked = tab.selected
                                        Box(
                                            Modifier
                                                .padding(top = 4.dp, bottom = 8.dp, end = 12.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(if (picked) MhTubeAccent else MhCard)
                                                .clickable {
                                                    scope.launch {
                                                        loadExplore(tab.browseId ?: selected.browseId, tab.params)
                                                    }
                                                }
                                                .padding(horizontal = 14.dp, vertical = 7.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = tab.title,
                                                color = if (picked) Color.White else MhTextPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (isHiddenEmpty) {
                            item(key = "hidden-empty", span = { GridItemSpan(maxLineSpan) }) {
                                TubeHiddenEmpty(
                                    canLoadMore = continuation != null,
                                    paging = paging,
                                    onLoadMore = {
                                        scope.launch { loadMoreExplore() }
                                    },
                                )
                            }
                        }
                        displayedShelves.forEachIndexed { shelfIndex, shelf ->
                            val shelfKey = "$shelfIndex:${shelf.title}"
                            // Flow's shelf shapes: the trailer stands as
                            // one full-width card with no header, and a
                            // shelf of nothing but Shorts stands as the
                            // Shorts strip under its own heading — never
                            // as thumbnail-left rows.
                            if (shelf.style == TubeExploreShelfStyle.TRAILER) {
                                val trailer = shelf.items
                                    .filterIsInstance<TubeFeedItem.Video>()
                                    .firstOrNull()?.video
                                if (trailer != null) {
                                    item(
                                        key = "trailer:$shelfKey",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        TubeCategoryTrailer(
                                            video = trailer,
                                            columns = plan.columns,
                                            thumbnailWidthDp = plan.listThumbnailWidthDp,
                                            onOpen = {
                                                onOpenVideo(trailer.videoId, trailer.title)
                                            },
                                            onHideNotice = { hiddenNotice = it },
                                        )
                                    }
                                    if (plan.columns == 1) {
                                        item(
                                            key = "trailer-gap:$shelfKey",
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) { Spacer(Modifier.height(12.dp)) }
                                    }
                                }
                                return@forEachIndexed
                            }
                            val shelfShorts = shelf.items
                                .filterIsInstance<TubeFeedItem.Video>()
                                .map { it.video }
                            if (shelf.items.isNotEmpty() &&
                                shelfShorts.size == shelf.items.size &&
                                shelfShorts.all { it.isShort }
                            ) {
                                item(
                                    key = "shorts-shelf:$shelfKey",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    TubeCategoryShortsShelf(
                                        title = shelf.title,
                                        videos = shelfShorts,
                                        onOpenShort = openShort,
                                        onHideNotice = { hiddenNotice = it },
                                    )
                                }
                                if (plan.columns == 1) {
                                    item(
                                        key = "shorts-gap:$shelfKey",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) { Spacer(Modifier.height(12.dp)) }
                                }
                                return@forEachIndexed
                            }
                            val playlistDoor = shelf.moreBrowseId
                                ?.takeIf { it.startsWith("VL") }
                                ?.removePrefix("VL")
                            val hasDoor = playlistDoor != null || shelf.moreParams != null
                            if (!shelf.title.isNullOrBlank() || hasDoor) {
                                item(
                                    key = "shelf-head:$shelfKey",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (hasDoor) {
                                                    Modifier.clickable {
                                                        if (playlistDoor != null) {
                                                            onOpenPlaylist(
                                                                playlistDoor,
                                                                shelf.title.orEmpty(),
                                                            )
                                                        } else {
                                                            scope.launch { loadShelfGrid(shelf) }
                                                        }
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = shelf.title.orEmpty(),
                                            color = MhTextPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (hasDoor) {
                                            Icon(
                                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = MhTextSecondary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            val previewCount = if (
                                plan.columns > 1 && shelf.items.size > 1
                            ) {
                                plan.columns * 2
                            } else {
                                4
                            }
                            val expanded = shelfKey in expandedShelves
                            val visible = if (expanded) {
                                shelf.items
                            } else {
                                shelf.items.take(previewCount)
                            }
                            val partial = tubePartialRows(
                                visible.map { it is TubeFeedItem.Channel },
                                plan.columns,
                                includeLastRun = true,
                            )
                            gridItemsIndexed(
                                visible,
                                key = { _, item -> "shelf:$shelfKey:" + item.key() },
                                span = { index, item ->
                                    if (
                                        plan.columns > 1 &&
                                        item !is TubeFeedItem.Channel &&
                                        index !in partial
                                    ) {
                                        GridItemSpan(1)
                                    } else {
                                        GridItemSpan(maxLineSpan)
                                    }
                                },
                            ) { index, item ->
                                TubeCategoryShelfItem(
                                    item = item,
                                    gridCard = plan.columns > 1 &&
                                        index !in partial,
                                    thumbnailWidthDp = plan.listThumbnailWidthDp,
                                    onOpenVideo = onOpenVideo,
                                    onOpenChannel = onOpenChannel,
                                    onOpenPlaylist = onOpenPlaylist,
                                    onHideNotice = { hiddenNotice = it },
                                    onOpenShort = openShort,
                                )
                            }
                            if (shelf.items.size > previewCount) {
                                item(
                                    key = "shelf-expander:$shelfKey",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        IconButton(
                                            onClick = {
                                                expandedShelves = if (expanded) {
                                                    expandedShelves - shelfKey
                                                } else {
                                                    expandedShelves + shelfKey
                                                }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = if (expanded) {
                                                    Icons.Rounded.KeyboardArrowUp
                                                } else {
                                                    Icons.Rounded.KeyboardArrowDown
                                                },
                                                contentDescription = if (expanded) {
                                                    "Show less"
                                                } else {
                                                    "Show more"
                                                },
                                                tint = MhTextSecondary,
                                            )
                                        }
                                    }
                                }
                            }
                            if (plan.columns == 1) {
                                item(
                                    key = "shelf-gap:$shelfKey",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) { Spacer(Modifier.height(12.dp)) }
                            }
                        }
                        // Rows served outside any shelf, and later pages:
                        // after the shelves, never a second copy of a shelf row.
                        val loosePartial = tubePartialRows(
                            displayedLoose.map { it is TubeFeedItem.Channel },
                            plan.columns,
                            includeLastRun = continuation == null,
                        )
                        gridItemsIndexed(
                            displayedLoose,
                            key = { _, item -> item.key() },
                            span = { index, item ->
                                if (
                                    plan.columns > 1 &&
                                    item !is TubeFeedItem.Channel &&
                                    index !in loosePartial
                                ) {
                                    GridItemSpan(1)
                                } else {
                                    GridItemSpan(maxLineSpan)
                                }
                            },
                        ) { index, item ->
                            TubeCategoryShelfItem(
                                item = item,
                                gridCard = plan.columns > 1 &&
                                    index !in loosePartial,
                                thumbnailWidthDp = plan.listThumbnailWidthDp,
                                onOpenVideo = onOpenVideo,
                                onOpenChannel = onOpenChannel,
                                onOpenPlaylist = onOpenPlaylist,
                                onHideNotice = { hiddenNotice = it },
                                onOpenShort = openShort,
                            )
                        }
                        if (displayedPosts.isNotEmpty()) {
                            item(
                                key = "posts-heading",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Text(
                                    text = "Community posts",
                                    color = MhTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(
                                        horizontal = 4.dp, vertical = 8.dp,
                                    ),
                                )
                            }
                            if (plan.columns > 1) {
                                // Flow's post shelf on a wide page: one
                                // horizontal carousel of outlined cards,
                                // 380 wide and 440 tall, 12 apart, the
                                // compact four-line post inside. (Flow's
                                // Categories drops the post shelf; ours
                                // keeps the posts, in Flow's shape.)
                                item(
                                    key = "posts-carousel",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    LazyRow(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(440.dp),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            displayedPosts,
                                            key = { "post:" + it.id },
                                        ) { post ->
                                            Box(
                                                Modifier
                                                    .width(380.dp)
                                                    .height(440.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        1.dp,
                                                        MhCard,
                                                        RoundedCornerShape(12.dp),
                                                    ),
                                            ) {
                                                TubePostCard(
                                                    post = post,
                                                    onOpenPost = {
                                                        onOpenPost(post.id)
                                                    },
                                                    onOpenVideo = onOpenVideo,
                                                    onOpenPlaylist = onOpenPlaylist,
                                                    onOpenChannel = onOpenChannel,
                                                    compact = true,
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                gridItems(
                                    displayedPosts,
                                    key = { "post:" + it.id },
                                    span = { GridItemSpan(maxLineSpan) },
                                ) { post ->
                                    TubePostCard(
                                        post = post,
                                        onOpenPost = { onOpenPost(post.id) },
                                        onOpenVideo = onOpenVideo,
                                        onOpenPlaylist = onOpenPlaylist,
                                        onOpenChannel = onOpenChannel,
                                    )
                                }
                            }
                        }
                        if (paging) {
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
        }

        hiddenNotice?.let { notice ->
            TubeHiddenNoticeBar(notice) { hiddenNotice = null }
        }

        // The shared audio mini player, pinned under the list while a song
        // is set on the Music destination. Leaving the destination drops
        // the bar, which releases its player — the song stops.
        if (isMusic && currentSong != null) {
            TubeAudioMiniPlayer(
                song = currentSong,
                onClose = { currentSong = null },
                onPlayingChanged = { isPlaying = it },
                control = audioControl,
                queueSongs = queueSongs,
                onSongChange = { currentSong = it },
                onOpenArtist = { id -> onOpenMusicArtist(id, currentSong?.artist.orEmpty()) },
                onOpenAlbum = { id -> onOpenMusicAlbum(id, currentSong?.album.orEmpty()) },
            )
        }
    }

    // The reel over the destination: the tapped Short stands first,
    // swiping continues into the reel's own chain, Back (or the arrow)
    // returns to the destination — the channel grid's arrangement.
    if (reelOpen) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            TubeShortsScreen(
                onOpenChannel = { id, name ->
                    reelOpen = false
                    onOpenChannel(id, name)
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
                    contentDescription = "Back to categories",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** A destination beside the selected one, seen mid-swipe: what memory holds for it, or the skeleton. It never loads. */
@Composable
private fun TubeCategoryPreview(
    category: TubeCategory,
    listState: LazyListState,
    gridState: LazyGridState,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenShort: (TubeVideo) -> Unit,
) {
    if (category == TubeCategory.MUSIC) {
        val shelves = TubeCategoriesMemory.musicShelves
        if (shelves.isEmpty()) {
            TubeRowSkeleton(Modifier.fillMaxSize())
            return
        }
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            shelves.forEach { shelf ->
                item(key = "preview-shelf:" + shelf.title) {
                    Text(
                        text = shelf.title,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                items(shelf.songs, key = { "preview:" + it.videoId }) { song ->
                    TubeMusicSongRow(
                        song = song,
                        playing = false,
                        onOpen = {},
                        onOpenArtist = {},
                        onOpenAlbum = {},
                        onHideNotice = {},
                    )
                }
            }
        }
        return
    }
    val cache = TubeCategoriesMemory.explorePages[category]
    if (cache == null || (cache.items.isEmpty() && cache.shelves.isEmpty())) {
        if (TubeSettingsStore.categoriesListView) {
            TubeListRowSkeleton(Modifier.fillMaxSize())
        } else {
            TubeFeedSkeleton(Modifier.fillMaxSize())
        }
        return
    }
    val hiddenVideoIds = TubeHiddenStore.hiddenVideoIds.toSet()
    val hiddenChannelIds = TubeHiddenStore.hiddenChannels.keys
    val shortsOn = TubeSettingsStore.shortsContent
    val shelves = cache.shelves.map { shelf ->
        shelf.copy(
            items = TubeHiddenRows.filter(shelf.items, hiddenVideoIds, hiddenChannelIds)
                .filterNot { !shortsOn && it.isShortRow() },
        )
    }.filter { it.items.isNotEmpty() }
    val inShelves = cache.shelves.flatMap { it.items }.map { it.key() }.toSet()
    val loose = TubeHiddenRows.filter(
        cache.items.filterNot { it.key() in inShelves },
        hiddenVideoIds, hiddenChannelIds,
    ).filterNot { !shortsOn && it.isShortRow() }
    // The neighbour stands in the shelf page's own shape — feed-plan
    // columns, shelf previews of four rows (two grid rows wider),
    // grid cards where the page shows cards — at its own scroll place.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plan = tubeFeedGridPlan(
            widthDp = maxWidth.value,
            listMode = false,
            spansOwnRow = emptyList(),
            includeLastRun = true,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(plan.columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(
                if (plan.columns > 1) plan.rowSpacingDp.dp else 0.dp,
            ),
        ) {
            shelves.forEachIndexed { shelfIndex, shelf ->
                // The neighbour stands in the same shelf shapes as the
                // settled page: trailer card, Shorts strip, else rows.
                if (shelf.style == TubeExploreShelfStyle.TRAILER) {
                    val trailer = shelf.items
                        .filterIsInstance<TubeFeedItem.Video>()
                        .firstOrNull()?.video
                    if (trailer != null) {
                        item(
                            key = "preview-trailer:$shelfIndex",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            TubeCategoryTrailer(
                                video = trailer,
                                columns = plan.columns,
                                thumbnailWidthDp = plan.listThumbnailWidthDp,
                                onOpen = {
                                    onOpenVideo(trailer.videoId, trailer.title)
                                },
                                onHideNotice = {},
                            )
                        }
                        if (plan.columns == 1) {
                            item(
                                key = "preview-trailer-gap:$shelfIndex",
                                span = { GridItemSpan(maxLineSpan) },
                            ) { Spacer(Modifier.height(12.dp)) }
                        }
                    }
                    return@forEachIndexed
                }
                val shelfShorts = shelf.items
                    .filterIsInstance<TubeFeedItem.Video>()
                    .map { it.video }
                if (shelf.items.isNotEmpty() &&
                    shelfShorts.size == shelf.items.size &&
                    shelfShorts.all { it.isShort }
                ) {
                    item(
                        key = "preview-shorts:$shelfIndex",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        TubeCategoryShortsShelf(
                            title = shelf.title,
                            videos = shelfShorts,
                            onOpenShort = onOpenShort,
                            onHideNotice = {},
                        )
                    }
                    if (plan.columns == 1) {
                        item(
                            key = "preview-shorts-gap:$shelfIndex",
                            span = { GridItemSpan(maxLineSpan) },
                        ) { Spacer(Modifier.height(12.dp)) }
                    }
                    return@forEachIndexed
                }
                if (!shelf.title.isNullOrBlank()) {
                    item(
                        key = "preview-head:$shelfIndex:" + shelf.title,
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Text(
                            text = shelf.title.orEmpty(),
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                        )
                    }
                }
                val previewCount = if (plan.columns > 1 && shelf.items.size > 1) {
                    plan.columns * 2
                } else {
                    4
                }
                val visible = shelf.items.take(previewCount)
                val partial = tubePartialRows(
                    visible.map { it is TubeFeedItem.Channel },
                    plan.columns,
                    includeLastRun = true,
                )
                gridItemsIndexed(
                    visible,
                    key = { _, item -> "preview:$shelfIndex:" + item.key() },
                    span = { index, item ->
                        if (
                            plan.columns > 1 &&
                            item !is TubeFeedItem.Channel &&
                            index !in partial
                        ) {
                            GridItemSpan(1)
                        } else {
                            GridItemSpan(maxLineSpan)
                        }
                    },
                ) { index, item ->
                    TubeCategoryShelfItem(
                        item = item,
                        gridCard = plan.columns > 1 && index !in partial,
                        thumbnailWidthDp = plan.listThumbnailWidthDp,
                        onOpenVideo = onOpenVideo,
                        onOpenChannel = onOpenChannel,
                        onOpenPlaylist = onOpenPlaylist,
                        onHideNotice = {},
                        onOpenShort = onOpenShort,
                    )
                }
                if (plan.columns == 1) {
                    item(
                        key = "preview-gap:$shelfIndex",
                        span = { GridItemSpan(maxLineSpan) },
                    ) { Spacer(Modifier.height(12.dp)) }
                }
            }
            val loosePartial = tubePartialRows(
                loose.map { it is TubeFeedItem.Channel },
                plan.columns,
                includeLastRun = true,
            )
            gridItemsIndexed(
                loose,
                key = { _, item -> "preview-loose:" + item.key() },
                span = { index, item ->
                    if (
                        plan.columns > 1 &&
                        item !is TubeFeedItem.Channel &&
                        index !in loosePartial
                    ) {
                        GridItemSpan(1)
                    } else {
                        GridItemSpan(maxLineSpan)
                    }
                },
            ) { index, item ->
                TubeCategoryShelfItem(
                    item = item,
                    gridCard = plan.columns > 1 && index !in loosePartial,
                    thumbnailWidthDp = plan.listThumbnailWidthDp,
                    onOpenVideo = onOpenVideo,
                    onOpenChannel = onOpenChannel,
                    onOpenPlaylist = onOpenPlaylist,
                    onHideNotice = {},
                    onOpenShort = onOpenShort,
                )
            }
        }
    }
}
/** A feed row that is a Short (a plain video lockup can be one too). */
private fun TubeFeedItem.isShortRow(): Boolean =
    this is TubeFeedItem.Video && video.isShort

/**
 * A shelf of nothing but Shorts: Flow's Shorts strip — the Shorts mark
 * and heading (the shelf's own title where the answer gave one), then
 * one horizontal row of portrait 9:16 cards, title and view count
 * under each. A tap opens the reel at that Short; the card menu is the
 * row hide menu, as on the Home shelf.
 */
@Composable
private fun TubeCategoryShortsShelf(
    title: String?,
    videos: List<TubeVideo>,
    onOpenShort: (TubeVideo) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.SmartDisplay,
                contentDescription = null,
                tint = MhRed,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title?.takeIf { it.isNotBlank() } ?: "Shorts",
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(videos, key = { it.videoId }) { video ->
                Column(
                    Modifier
                        .width(148.dp)
                        .clickable { onOpenShort(video) },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(9f / 16f)
                            .clip(RoundedCornerShape(12.dp))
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
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.45f)),
                        ) {
                            TubeHideMenuButton(
                                videoId = video.videoId,
                                channelId = video.channelId,
                                channelName = video.channelName,
                                onHideNotice = onHideNotice,
                                videoTitle = video.title,
                                thumbnailUrl = video.thumbnailUrl,
                                durationText = video.durationText,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = rememberTubeDisplayTitle(video),
                        color = MhTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val views = video.viewCountText
                    if (!views.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = views,
                            color = MhTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The channel trailer: one video, no shelf header. On a phone it stands
 * as the stacked card; wider, as the thumbnail-left row — Flow's two
 * trailer shapes.
 */
@Composable
private fun TubeCategoryTrailer(
    video: TubeVideo,
    columns: Int,
    thumbnailWidthDp: Int,
    onOpen: () -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
) {
    if (columns > 1) {
        TubeCategoryListRow(video, thumbnailWidthDp, onHideNotice, onOpen)
    } else {
        TubeVideoRow(video, onHideNotice = onHideNotice, onOpen = onOpen)
    }
}

/** The destination call failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeCategoriesError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load this category",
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

/** The destination answered but brought no rows: plain words, no pretence. */
@Composable
private fun TubeCategoriesEmpty(category: TubeCategory) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Nothing in ${category.label} yet",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (category == TubeCategory.MUSIC) {
                "YouTube's answer for this category brought no songs."
            } else {
                "YouTube's answer for this category brought no videos."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** One destination row, wherever it stands — in a shelf or outside one. Video and channel rows carry the local hide menu; a playlist row stands as it is (its model names no channel id to judge by). */
@Composable
private fun TubeCategoryRow(
    item: TubeFeedItem,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
) {
    when (item) {
        is TubeFeedItem.Video -> TubeVideoRow(
            item.video,
            onOpenChannel = { onOpenChannel(it.channelId, it.name) },
            onHideNotice = onHideNotice,
        ) {
            onOpenVideo(item.video.videoId, item.video.title)
        }
        is TubeFeedItem.Channel -> TubeChannelRow(
            item.channel,
            onHideNotice = onHideNotice,
        ) {
            onOpenChannel(item.channel.channelId, item.channel.name)
        }
        is TubeFeedItem.Playlist -> TubePlaylistRow(item.playlist) {
            onOpenPlaylist(item.playlist.playlistId, item.playlist.title)
        }
        // Search strips never stand in a category shelf.
        is TubeFeedItem.Shelf -> Unit
    }
}

/**
 * One shelf-page item: a card in a grid cell, else Flow's shelf row —
 * thumbnail left at the plan's width, words beside it — with the local
 * hide menu kept. Channel rows always stand full-row.
 */
@Composable
private fun TubeCategoryShelfItem(
    item: TubeFeedItem,
    gridCard: Boolean,
    thumbnailWidthDp: Int,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onOpenShort: (TubeVideo) -> Unit = {},
) {
    // A Short opens the reel wherever it stands, as in Flow; only an
    // ordinary video opens the watch page.
    val openVideo: (TubeVideo) -> Unit = { video ->
        if (video.isShort) onOpenShort(video)
        else onOpenVideo(video.videoId, video.title)
    }
    when (item) {
        is TubeFeedItem.Video -> if (gridCard) {
            TubeShelfGridCard(item.video, onHideNotice = onHideNotice) {
                openVideo(item.video)
            }
        } else {
            TubeCategoryListRow(item.video, thumbnailWidthDp, onHideNotice) {
                openVideo(item.video)
            }
        }
        is TubeFeedItem.Playlist -> if (gridCard) {
            TubeSearchPlaylistCard(item.playlist) {
                onOpenPlaylist(item.playlist.playlistId, item.playlist.title)
            }
        } else {
            TubePlaylistRow(item.playlist) {
                onOpenPlaylist(item.playlist.playlistId, item.playlist.title)
            }
        }
        else -> TubeCategoryRow(
            item, onOpenVideo, onOpenChannel, onOpenPlaylist, onHideNotice,
        )
    }
}

/** A thumbnail-left video row with the hide menu beside the words. */
@Composable
private fun TubeCategoryListRow(
    video: TubeVideo,
    thumbnailWidthDp: Int,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onOpen: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(Modifier.weight(1f)) {
            TubeSearchListRow(video, thumbnailWidthDp, onOpen)
        }
        TubeHideMenuButton(
            videoId = video.videoId,
            channelId = video.channelId,
            channelName = video.channelName,
            onHideNotice = onHideNotice,
            videoTitle = video.title,
            thumbnailUrl = video.thumbnailUrl,
            durationText = video.durationText,
        )
    }
}

/**
 * One shelf's see-all page, paged by the answer's continuation token
 * as the finger nears the end, laid out by the feed plan the way Flow
 * lays its category grid out: cards in the plan's columns, or
 * thumbnail-left rows when the view toggle says list (a partial row's
 * trailing cards stand full-row; channel rows span). Loading shows
 * the skeleton in the standing shape; failed and empty say so plainly;
 * the foot is the shared paging footer.
 */
@Composable
private fun TubeShelfGrid(
    items: List<TubeFeedItem>,
    allHidden: Boolean,
    loading: Boolean,
    paging: Boolean,
    pagingFailed: Boolean,
    isListView: Boolean,
    failed: Boolean,
    hasMore: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onOpenShort: (TubeVideo) -> Unit = {},
) {
    when {
        loading && items.isEmpty() && !allHidden -> if (isListView) {
            TubeListRowSkeleton(Modifier.fillMaxSize())
        } else {
            TubeFeedSkeleton(Modifier.fillMaxSize())
        }
        failed && items.isEmpty() && !allHidden ->
            TubeCategoriesError(onRetry = onRetry)
        allHidden -> TubeHiddenEmpty(
            canLoadMore = hasMore,
            paging = paging,
            onLoadMore = onLoadMore,
        )
        items.isEmpty() -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = "Nothing in this shelf yet",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "YouTube's answer for this shelf brought no videos.",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        else -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val plan = tubeFeedGridPlan(
                widthDp = maxWidth.value,
                listMode = isListView,
                spansOwnRow = items.map { it is TubeFeedItem.Channel },
                includeLastRun = !hasMore,
            )
            val gridState = rememberLazyGridState()
            LaunchedEffect(gridState, items.size, hasMore) {
                snapshotFlow {
                    gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                }.collect { last ->
                    if (hasMore && items.isNotEmpty() && last >= items.size - 4) {
                        onLoadMore()
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(plan.columns),
                state = gridState,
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
                verticalArrangement = Arrangement.spacedBy(plan.rowSpacingDp.dp),
            ) {
                gridItemsIndexed(
                    items,
                    key = { _, item -> item.key() },
                    span = { index, item ->
                        if (
                            item is TubeFeedItem.Channel ||
                            index in plan.partialRows
                        ) {
                            GridItemSpan(maxLineSpan)
                        } else {
                            GridItemSpan(1)
                        }
                    },
                ) { index, item ->
                    when (item) {
                        is TubeFeedItem.Video -> {
                            val open: () -> Unit = {
                                if (item.video.isShort) {
                                    onOpenShort(item.video)
                                } else {
                                    onOpenVideo(
                                        item.video.videoId, item.video.title,
                                    )
                                }
                            }
                            when {
                                plan.isListCard(index) -> TubeCategoryListRow(
                                    item.video,
                                    plan.listThumbnailWidthDp,
                                    onHideNotice,
                                    open,
                                )
                                plan.columns == 1 -> TubeVideoRow(
                                    item.video,
                                    onOpenChannel = {
                                        onOpenChannel(it.channelId, it.name)
                                    },
                                    onHideNotice = onHideNotice,
                                    onOpen = open,
                                )
                                else -> TubeShelfGridCard(
                                    item.video,
                                    onHideNotice = onHideNotice,
                                    onOpen = open,
                                )
                            }
                        }
                        is TubeFeedItem.Playlist ->
                            if (plan.isListCard(index) || plan.columns == 1) {
                                TubePlaylistRow(item.playlist) {
                                    onOpenPlaylist(
                                        item.playlist.playlistId,
                                        item.playlist.title,
                                    )
                                }
                            } else {
                                TubeSearchPlaylistCard(item.playlist) {
                                    onOpenPlaylist(
                                        item.playlist.playlistId,
                                        item.playlist.title,
                                    )
                                }
                            }
                        else -> TubeCategoryRow(
                            item, onOpenVideo, onOpenChannel, onOpenPlaylist,
                            onHideNotice,
                        )
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    TubePagingFooter(
                        paging = paging,
                        pagingFailed = pagingFailed,
                        endReached = !hasMore,
                        onRetry = onLoadMore,
                    )
                }
            }
        }
    }
}

/** One video card of the see-all grid: poster, title, channel line, and the local hide menu beside the title. */
@Composable
private fun TubeShelfGridCard(
    video: TubeVideo,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    onOpen: () -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .clickable { onOpen() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MhCard),
        ) {
            AsyncImage(
                model = video.thumbnailUrl,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            val badge = if (video.isLive) "LIVE" else video.durationText
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (video.isLive) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.75f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Top) {
            Text(
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TubeHideMenuButton(
                videoId = video.videoId,
                channelId = video.channelId,
                channelName = video.channelName,
                onHideNotice = onHideNotice,
                videoTitle = video.title,
                thumbnailUrl = video.thumbnailUrl,
                durationText = video.durationText,
            )
        }
        val meta = listOfNotNull(
            video.channelName.takeIf { it.isNotBlank() },
            video.viewCountText?.takeIf { it.isNotBlank() },
            video.publishedText?.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
        if (meta.isNotEmpty()) {
            Text(
                text = meta,
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Flow's region picker: "Select Region", a search field over the long
 * country list (names alphabetical), the standing country checked,
 * the list capped at Flow's 260dp and opened at the standing country.
 * Picking applies and closes; Cancel is the only other way out.
 */
@Composable
private fun TubeRegionDialog(
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val visible = remember(query) { tubeFilterRegions(query) }
    val all = remember { tubeSortedRegions() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex =
            all.indexOfFirst { it.first == selected }.coerceAtLeast(0),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = {
            Text("Select Region", color = MhTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search", color = MhTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    state = listState,
                    modifier = Modifier.heightIn(max = 260.dp),
                ) {
                    items(visible, key = { it.first }) { (code, name) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(code) }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = name,
                                color = MhTextPrimary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (code == selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MhTubeAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextPrimary)
            }
        },
    )
}

