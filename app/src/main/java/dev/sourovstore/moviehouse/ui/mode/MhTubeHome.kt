package dev.sourovstore.moviehouse.ui.mode

import android.content.Intent

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.filled.SmartDisplay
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeArtworkMatch
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeDeArrow
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeDeArrowResult
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHiddenRows
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeInterestStore
import dev.sourovstore.moviehouse.data.TubeHomeChip
import dev.sourovstore.moviehouse.data.TubeHomeChips
import dev.sourovstore.moviehouse.data.TubeHomeMix
import dev.sourovstore.moviehouse.data.TubeHomeMixes
import dev.sourovstore.moviehouse.data.TubeHomeRow
import dev.sourovstore.moviehouse.data.TubeHomeRows
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubeOriginalTitles
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeTopic
import dev.sourovstore.moviehouse.data.TubeTopics
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.TubeWatchedLine
import dev.sourovstore.moviehouse.data.tubePlaylistCountText
import dev.sourovstore.moviehouse.data.tubePlaylistThumbnailBadgeText
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — HOME FEED (owner, 2026-12-10 — queue step 5, first screen)
 * =============================================================================
 * The Home tab's real feed on the step-4 innertube client: the first page of
 * FEwhat_to_watch, then continuation pages as the finger nears the end
 * (one page ahead, like the MovieHouse search list). The feed is kept in
 * [TubeHomeMemory] so switching tabs — or leaving the mode and coming back —
 * does not reload it or lose the scroll place.
 *
 * A tap on a video row opens the watch page ([TubeWatchScreen]); a tap on
 * a channel row opens the channel screen ([TubeChannelScreen]).
 *
 * A Shorts row tapped here opens the vertical reel at that video
 * (2026-12-11, the shell's door); when the viewer hid the Shorts tab
 * it keeps the watch page instead.
 * Each video row carries the channel avatar beside its title and a
 * three-dot menu (Flow parity gap 1, 2026-12-11): the avatar URL comes
 * from the row's own renderer ([TubeVideo.channelAvatarUrl] — no extra
 * call per video; a row without one draws the channel's initial), and
 * the menu holds only real actions — Save to playlist, Share, and View
 * channel where the host can open one. On Home and Search the menu
 * also carries the local hides (2026-12-12, the Shorts More sheet's
 * store): Not interested drops that video, Don't show this channel
 * drops the channel's videos and its channel row, both on this phone
 * only ([TubeHiddenStore] / [TubeHiddenRows]), with an Undo bar so a
 * wrong tap is one tap back. The watch page's related rows and
 * Categories offer the same hides through the shared
 * [TubeHideMenuButton]; rows elsewhere (a channel page,
 * Subscriptions, Library) pass no hide callback and never offer it —
 * a place the viewer went on purpose is exempt.
 *
 * A failed first load says so plainly with a Retry button; a feed that comes
 * back with no rows says so too. Nothing here pretends at content.
 *
 * Above the feed sits the filter chip row (Flow parity, 2026-12-10 night
 * queue 1): All / New to you / Recently uploaded / Live / Watched, in the
 * arrangement the owner saw in Flow. The chips filter the loaded feed
 * ([TubeHomeChips] — New to you and Watched read the local history);
 * they do not ask YouTube for a different feed. Flow's interest chips
 * are not faked without a recommendation source; the Mix chips after
 * the topics are built from this phone's own history and follows
 * ([TubeHomeMixes]) and load through the search door, already-watched
 * videos dropped. A chip
 * showing almost nothing pages the feed on a bounded number of times
 * looking for more, then says so plainly with a Load more button.
 *
 * After the filter chips sit the viewer's onboarding topics (night queue
 * 1): a picked topic is a chip of its own, and tapping it loads that
 * topic's videos through the search door ([TubeTopic.query]) with its own
 * paging — the honest visitor shape of personalisation, since there is no
 * YouTube-side taste profile to teach. Tapping a filter chip returns to
 * the home feed. Topic pages are kept per topic in [TubeHomeMemory].
 *
 * The Shorts the feed carries stand together in one horizontal shelf
 * of portrait cards under a "Shorts" heading, as Flow's Home shows
 * them (Home polish round 2, 2026-12-12) — a run of two or more
 * consecutive Shorts groups into the shelf ([TubeHomeRows]); a lone
 * Short stays an ordinary row. A card tap opens the reel at that
 * Short, through the same door a Short row always used.
 *
 * When YouTube serves this network an empty home (a fresh visitor on some
 * networks gets zero videos — measured 2026-12-10), [TubeClient.homeFeed]
 * falls back to the Explore destinations and marks the feed; the flag is
 * kept in [TubeHomeMemory], and the next pages then come from
 * [TubeClient.channelMore], because a fallback page's token is a browse
 * continuation, not a home one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TubeHomeFeed(
    reselectTick: Int = 0,
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPlaylist: (TubePlaylist) -> Unit = {},
) {
    TubeHomeMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    var items by remember { mutableStateOf(TubeHomeMemory.items) }
    var continuation by remember { mutableStateOf(TubeHomeMemory.continuation) }
    var fallback by remember { mutableStateOf(TubeHomeMemory.fallback) }
    var loading by remember { mutableStateOf(false) }
    // Pull-to-refresh (Flow): its own flag, so the feed stays on
    // screen under the indicator instead of the skeleton.
    var refreshing by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(TubeHomeMemory.failed) }
    // The picked filter chip, kept across tab switches like the feed.
    var chip by remember { mutableStateOf(TubeHomeMemory.chip) }
    // Extra pages fetched only to fill a thin chip view, per chip pick —
    // bounded, so a chip with nothing to show never pages forever.
    var chipPages by remember { mutableStateOf(0) }
    // The picked onboarding topic, when its chip is the one showing. A topic
    // removed later in Settings stops showing here at once.
    var topic by remember { mutableStateOf(TubeHomeMemory.topic) }
    val pickedTopics = TubeTopics.inOrder(TubeOnboardingStore.topics)
    val activeTopic = topic?.takeIf { it in pickedTopics }
    val topicCache = activeTopic?.let { TubeHomeMemory.topicPages[it] }
    var topicItems by remember(activeTopic) { mutableStateOf(topicCache?.items ?: emptyList()) }
    var topicContinuation by remember(activeTopic) { mutableStateOf(topicCache?.continuation) }
    var topicLoading by remember(activeTopic) { mutableStateOf(false) }
    var topicPaging by remember(activeTopic) { mutableStateOf(false) }
    var topicFailed by remember(activeTopic) { mutableStateOf(topicCache?.failed ?: false) }
    // The viewer's own mixes, from the local history and follows. Both
    // stores are Compose state, so watching or following rebuilds the
    // chips without a reload; a fresh phone simply has none.
    val mixes = TubeHomeMixes.build(
        history = TubeHistoryStore.history,
        followedNames = TubeFollowStore.followedChannels().map { it.name },
        interestedCounts = TubeInterestStore.interests,
    )
    var mixId by remember { mutableStateOf(TubeHomeMemory.mixId) }
    val activeMix = mixes.firstOrNull { it.id == mixId }
    val mixCache = activeMix?.let { TubeHomeMemory.mixPages[it.id] }
    var mixItems by remember(activeMix?.id) { mutableStateOf(mixCache?.items ?: emptyList()) }
    var mixContinuation by remember(activeMix?.id) { mutableStateOf(mixCache?.continuation) }
    var mixLoading by remember(activeMix?.id) { mutableStateOf(false) }
    var mixPaging by remember(activeMix?.id) { mutableStateOf(false) }
    var mixFailed by remember(activeMix?.id) { mutableStateOf(mixCache?.failed ?: false) }
    val scope = rememberCoroutineScope()
    // The last row hide, for the Undo bar under the feed. It stands a
    // few seconds, then goes on its own; the hide itself stays until
    // Undo or the settings clear row.
    var hiddenNotice by remember { mutableStateOf<TubeHiddenNotice?>(null) }
    LaunchedEffect(hiddenNotice) {
        if (hiddenNotice != null) {
            delay(6_000)
            hiddenNotice = null
        }
    }

    suspend fun loadFirst() {
        if (loading || items.isNotEmpty()) return
        loading = true
        val feed = TubeClient.homeFeed()
        if (feed != null) {
            items = feed.items
            continuation = feed.continuation
            fallback = feed.fallback
            failed = false
        } else {
            failed = true
        }
        TubeHomeMemory.put(items, continuation, failed, fallback)
        loading = false
    }

    // Reselect refresh (Flow): a fresh first page replaces the feed;
    // a failed refresh keeps what is already showing.
    suspend fun refreshFirst() {
        if (loading || refreshing) return
        refreshing = true
        val feed = TubeClient.homeFeed()
        if (feed != null) {
            items = feed.items
            continuation = feed.continuation
            fallback = feed.fallback
            failed = false
            chipPages = 0
            TubeHomeMemory.put(items, continuation, failed, fallback)
        }
        refreshing = false
    }

    // Pull on a topic or mix chip refreshes that chip's page (Flow
    // refreshSelectedChip); a failed refresh keeps what is showing.
    suspend fun refreshTopic(wanted: TubeTopic) {
        if (topicLoading || refreshing) return
        refreshing = true
        val got = TubeClient.search(wanted.query)
        if (got != null) {
            TubeHomeMemory.putTopic(wanted, got.items, got.continuation, failed = false)
            if (TubeHomeMemory.topic == wanted) {
                topicItems = got.items
                topicContinuation = got.continuation
                topicFailed = false
            }
        }
        refreshing = false
    }

    suspend fun refreshMix(wanted: TubeHomeMix) {
        if (mixLoading || refreshing) return
        refreshing = true
        val got = TubeClient.search(wanted.query)
        if (got != null) {
            TubeHomeMemory.putMix(wanted.id, got.items, got.continuation, failed = false)
            if (TubeHomeMemory.mixId == wanted.id) {
                mixItems = got.items
                mixContinuation = got.continuation
                mixFailed = false
            }
        }
        refreshing = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || items.isEmpty()) return
        paging = true
        // A fallback page's token is a browse continuation, not a home
        // one — it pages with channelMore, like the Categories screen.
        val feed = if (fallback) TubeClient.channelMore(token) else TubeClient.homeFeed(token)
        if (feed != null) {
            // Continuation pages sometimes repeat the last row of the page
            // before them; drop rows already on screen by their id.
            val have = items.map { it.key() }.toSet()
            val fresh = feed.items.filterNot { it.key() in have }
            items = items + fresh
            continuation = feed.continuation
            TubeHomeMemory.put(items, continuation, failed = false, fallback = fallback)
        }
        paging = false
    }

    suspend fun loadTopic(wanted: TubeTopic) {
        if (topicLoading || topicItems.isNotEmpty()) return
        topicLoading = true
        topicFailed = false
        val got = TubeClient.search(wanted.query)
        val rows = got?.items ?: emptyList()
        val token = got?.continuation
        TubeHomeMemory.putTopic(wanted, rows, token, failed = got == null)
        // The viewer may have moved to another chip while this loaded;
        // the cache above keeps the page either way.
        if (TubeHomeMemory.topic == wanted) {
            topicItems = rows
            topicContinuation = token
            topicFailed = got == null
        }
        topicLoading = false
    }

    suspend fun loadTopicMore(wanted: TubeTopic) {
        val token = topicContinuation ?: return
        if (topicPaging || topicLoading || topicItems.isEmpty()) return
        topicPaging = true
        val got = TubeClient.search(wanted.query, token)
        if (got != null) {
            val have = topicItems.map { it.key() }.toSet()
            val rows = topicItems + got.items.filterNot { it.key() in have }
            TubeHomeMemory.putTopic(wanted, rows, got.continuation, failed = false)
            if (TubeHomeMemory.topic == wanted) {
                topicItems = rows
                topicContinuation = got.continuation
            }
        }
        topicPaging = false
    }

    suspend fun loadMix(wanted: TubeHomeMix) {
        if (mixLoading || mixItems.isNotEmpty()) return
        mixLoading = true
        mixFailed = false
        val got = TubeClient.search(wanted.query)
        val rows = got?.items ?: emptyList()
        val token = got?.continuation
        TubeHomeMemory.putMix(wanted.id, rows, token, failed = got == null)
        // The viewer may have moved to another chip while this loaded;
        // the cache above keeps the page either way.
        if (TubeHomeMemory.mixId == wanted.id) {
            mixItems = rows
            mixContinuation = token
            mixFailed = got == null
        }
        mixLoading = false
    }

    suspend fun loadMixMore(wanted: TubeHomeMix) {
        val token = mixContinuation ?: return
        if (mixPaging || mixLoading || mixItems.isEmpty()) return
        mixPaging = true
        val got = TubeClient.search(wanted.query, token)
        if (got != null) {
            val have = mixItems.map { it.key() }.toSet()
            val rows = mixItems + got.items.filterNot { it.key() in have }
            TubeHomeMemory.putMix(wanted.id, rows, got.continuation, failed = false)
            if (TubeHomeMemory.mixId == wanted.id) {
                mixItems = rows
                mixContinuation = got.continuation
            }
        }
        mixPaging = false
    }

    // What the picked chip shows out of the loaded feed. The history ids
    // are Compose state, so watching a video moves it between New to you
    // and Watched without a reload.
    val watchedIds = TubeWatchedLine.watchedIds(TubeHistoryStore.history)
    // The standing content filters from Settings (hide Shorts / live /
    // watched) sit over whichever rows are showing; an explicit Live or
    // Watched chip pick wins over its own filter (see TubeHomeChips).
    val beforeHidden = TubeHomeChips.applyContentFilters(
        items = when {
            activeTopic != null -> topicItems
            // A mix offers more from channels already returned to, so
            // it shows videos only and never one already watched here.
            activeMix != null -> mixItems.filterIsInstance<TubeFeedItem.Video>()
                .filter { it.video.videoId !in watchedIds }
            else -> TubeHomeChips.filter(items, chip, watchedIds)
        },
        chip = if (activeTopic != null || activeMix != null) null else chip,
        watchedIds = watchedIds,
        hideShorts = TubeSettingsStore.effectiveHideShortsInFeed,
        hideLive = TubeSettingsStore.hideLiveInFeed,
        hideWatched = TubeSettingsStore.hideWatchedInFeed,
    )
    // The viewer's own hides sit over every Home view (chip, topic and
    // mix alike). Both lists are Compose state, so hiding a row drops
    // it at once and Undo brings it back without a reload.
    val displayed = TubeHiddenRows.filter(
        beforeHidden,
        TubeHiddenStore.hiddenVideoIds.toSet(),
        TubeHiddenStore.hiddenChannels.keys,
    )
    // How the shown rows stand: a run of Shorts is one shelf row, so
    // the list (and its paging count below) counts shelf rows, not
    // the Shorts inside them.
    val homeRows = TubeHomeRows.group(displayed)

    LaunchedEffect(Unit) { loadFirst() }
    LaunchedEffect(activeTopic) {
        val wanted = activeTopic ?: return@LaunchedEffect
        if (topicItems.isEmpty() && !topicFailed) loadTopic(wanted)
    }
    LaunchedEffect(activeMix?.id) {
        val wanted = activeMix ?: return@LaunchedEffect
        if (mixItems.isEmpty() && !mixFailed) loadMix(wanted)
    }

    // A thin chip view pages the feed on, at most three extra pages per
    // pick, looking for rows the chip can show (a Live row, a recent
    // upload). The counter is spent before the fetch, so a failed page
    // cannot loop.
    LaunchedEffect(chip, displayed.size, continuation) {
        if (activeTopic == null && activeMix == null && chip != TubeHomeChip.ALL && displayed.size < 3 &&
            continuation != null && chipPages < 3 && !loading
        ) {
            chipPages++
            loadMore()
        }
    }

    // Where the list stood, so a tab switch lands back on the same row.
    val listState = rememberLazyGridState(
        initialFirstVisibleItemIndex = TubeHomeMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeHomeMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeHomeMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeHomeMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger: the next page is fetched while four rows
    // are still unread rather than when the list ends. Counted on the rows
    // as they stand (a Shorts shelf is one row), so a filtered view pages
    // too and a shelf-heavy feed still reaches the trigger.
    LaunchedEffect(listState, homeRows.size, activeTopic, activeMix?.id) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (homeRows.isNotEmpty() && last >= homeRows.size - 4) {
                val wantedTopic = activeTopic
                val wantedMix = activeMix
                when {
                    wantedTopic != null -> loadTopicMore(wantedTopic)
                    wantedMix != null -> loadMixMore(wantedMix)
                    else -> loadMore()
                }
            }
        }
    }
    // Tab reselect (Flow): down the feed it only scrolls back up; at
    // the top it refreshes, while the setting allows.
    LaunchedEffect(reselectTick) {
        if (reselectTick == 0) return@LaunchedEffect
        val atTop = listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset == 0
        if (!atTop) {
            listState.animateScrollToItem(0)
        } else if (TubeSettingsStore.refreshHomeOnReselect) {
            refreshFirst()
        }
    }
    // A new chip starts at the top — the list is shared, so the old scroll
    // place would otherwise carry over into the filtered rows. Only on a
    // change, never on the first composition (the Categories pattern).
    var previousChip by remember { mutableStateOf<TubeHomeChip?>(null) }
    var previousTopic by remember { mutableStateOf<TubeTopic?>(null) }
    var topicSeen by remember { mutableStateOf(false) }
    var previousMixId by remember { mutableStateOf<String?>(null) }
    var mixSeen by remember { mutableStateOf(false) }
    LaunchedEffect(chip, activeTopic, activeMix?.id) {
        if ((previousChip != null && previousChip != chip) ||
            (topicSeen && previousTopic != activeTopic) ||
            (mixSeen && previousMixId != activeMix?.id)
        ) {
            listState.scrollToItem(0)
        }
        previousChip = chip
        previousTopic = activeTopic
        topicSeen = true
        previousMixId = activeMix?.id
        mixSeen = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The filter chips, in Flow's arrangement and Flow's colours
        // (Home polish round 1, 2026-12-12, measured from the Flow
        // screenshot): the picked chip is grey-filled, the rest are
        // outlined on the page colour, white text on both — never the
        // red accent the first version wore.
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, top = 4.dp, bottom = 10.dp),
        ) {
            items(TubeHomeChip.entries, key = { it.name }) { entry ->
                TubeHomeChipPill(
                    label = entry.label,
                    picked = activeTopic == null && activeMix == null && chip == entry,
                ) {
                    chip = entry
                    TubeHomeMemory.chip = entry
                    topic = null
                    TubeHomeMemory.topic = null
                    mixId = null
                    TubeHomeMemory.mixId = null
                    chipPages = 0
                }
            }
            items(pickedTopics, key = { "topic:" + it.name }) { entry ->
                TubeHomeChipPill(
                    label = entry.label,
                    picked = activeTopic == entry,
                ) {
                    topic = entry
                    TubeHomeMemory.topic = entry
                    mixId = null
                    TubeHomeMemory.mixId = null
                }
            }
            items(mixes, key = { it.id }) { entry ->
                TubeHomeChipPill(
                    label = entry.label,
                    picked = activeMix?.id == entry.id,
                ) {
                    mixId = entry.id
                    TubeHomeMemory.mixId = entry.id
                    topic = null
                    TubeHomeMemory.topic = null
                }
            }
            item { Spacer(Modifier.width(12.dp)) }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                activeTopic != null && topicLoading -> TubeHomeSkeleton()
                activeTopic != null && topicFailed -> TubeFeedError(
                    onRetry = { scope.launch { loadTopic(activeTopic) } },
                )
                activeTopic != null && displayed.isEmpty() && beforeHidden.isEmpty() -> TubeTopicEmpty(activeTopic)
                activeMix != null && mixLoading -> TubeHomeSkeleton()
                activeMix != null && mixFailed -> TubeFeedError(
                    onRetry = { scope.launch { loadMix(activeMix) } },
                )
                activeMix != null && displayed.isEmpty() && beforeHidden.isEmpty() -> TubeMixEmpty(
                    mix = activeMix,
                    canLoadMore = mixContinuation != null,
                    paging = mixPaging,
                    onLoadMore = { scope.launch { loadMixMore(activeMix) } },
                )
                loading && activeTopic == null && activeMix == null -> TubeHomeSkeleton()
                failed && activeTopic == null && activeMix == null ->
                    TubeFeedError(onRetry = { scope.launch { loadFirst() } })
                items.isEmpty() && activeTopic == null && activeMix == null -> TubeFeedEmpty()
                displayed.isEmpty() && beforeHidden.isNotEmpty() -> TubeHiddenEmpty(
                    canLoadMore = when {
                        activeTopic != null -> topicContinuation != null
                        activeMix != null -> mixContinuation != null
                        else -> continuation != null
                    },
                    paging = paging || topicPaging || mixPaging,
                    onLoadMore = {
                        scope.launch {
                            val wantedTopic = activeTopic
                            val wantedMix = activeMix
                            when {
                                wantedTopic != null -> loadTopicMore(wantedTopic)
                                wantedMix != null -> loadMixMore(wantedMix)
                                else -> loadMore()
                            }
                        }
                    },
                )
                displayed.isEmpty() -> TubeChipEmpty(
                    chip = chip,
                    canLoadMore = continuation != null,
                    paging = paging,
                    onLoadMore = { scope.launch { loadMore() } },
                )
                else -> PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        scope.launch {
                            val wantedTopic = activeTopic
                            val wantedMix = activeMix
                            when {
                                wantedTopic != null -> refreshTopic(wantedTopic)
                                wantedMix != null -> refreshMix(wantedMix)
                                else -> refreshFirst()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // The feed stands by the same plan Flow gives every
                    // feed: Grid fills as many columns as the width and
                    // the Feed columns setting say (one on a phone),
                    // List is thumbnail-left rows; a Shorts shelf and a
                    // channel row span their row, and a grid row that
                    // cannot be filled gives its trailing cards a full
                    // thumbnail-left row each.
                    val plan = tubeFeedGridPlan(
                        widthDp = maxWidth.value,
                        listMode = TubeSettingsStore.homeViewMode ==
                            TubeSettingsStore.HOME_VIEW_LIST,
                        spansOwnRow = homeRows.map { row ->
                            row is TubeHomeRow.Shorts ||
                                (row is TubeHomeRow.Item &&
                                    (row.item is TubeFeedItem.Channel ||
                                        row.item is TubeFeedItem.Shelf))
                        },
                        includeLastRun = (activeTopic?.let { topicContinuation }
                            ?: activeMix?.let { mixContinuation }
                            ?: continuation) == null,
                    )
                    val sidePadding = when {
                        plan.dense -> 4.dp
                        plan.columns == 1 && plan.isCompact && !plan.listMode -> 0.dp
                        else -> 12.dp
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(plan.columns),
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = sidePadding,
                            end = sidePadding,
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
                            homeRows,
                            key = { _, row ->
                                when (row) {
                                    is TubeHomeRow.Item -> row.item.key()
                                    is TubeHomeRow.Shorts ->
                                        "shorts:" + row.videos.first().videoId
                                }
                            },
                            span = { index, row ->
                                if (
                                    row is TubeHomeRow.Shorts ||
                                    index in plan.partialRows ||
                                    (row is TubeHomeRow.Item &&
                                        (row.item is TubeFeedItem.Channel ||
                                            row.item is TubeFeedItem.Shelf))
                                ) {
                                    GridItemSpan(maxLineSpan)
                                } else {
                                    GridItemSpan(1)
                                }
                            },
                        ) { index, row ->
                            when (row) {
                                is TubeHomeRow.Shorts -> TubeShortsShelf(
                                    videos = row.videos,
                                    onHideNotice = { hiddenNotice = it },
                                    onOpen = onOpenVideo,
                                )
                                is TubeHomeRow.Item -> when (val item = row.item) {
                                    is TubeFeedItem.Video -> when {
                                        plan.isListCard(index) -> TubeSearchListRow(
                                            video = item.video,
                                            thumbnailWidthDp =
                                                plan.listThumbnailWidthDp,
                                        ) { onOpenVideo(item.video) }
                                        plan.columns == 1 -> TubeVideoRow(
                                            item.video,
                                            onOpenChannel = onOpenChannel,
                                            onHideNotice = { hiddenNotice = it },
                                        ) { onOpenVideo(item.video) }
                                        else -> TubeSearchGridCard(item.video) {
                                            onOpenVideo(item.video)
                                        }
                                    }
                                    is TubeFeedItem.Channel -> TubeChannelRow(
                                        item.channel,
                                        onHideNotice = { hiddenNotice = it },
                                    ) { onOpenChannel(item.channel) }
                                    is TubeFeedItem.Playlist ->
                                        if (plan.isListCard(index) ||
                                            plan.columns == 1
                                        ) {
                                            TubePlaylistRow(item.playlist) {
                                                onOpenPlaylist(item.playlist)
                                            }
                                        } else {
                                            TubeSearchPlaylistCard(item.playlist) {
                                                onOpenPlaylist(item.playlist)
                                            }
                                        }
                                    // Search strips never stand on Home.
                                    is TubeFeedItem.Shelf -> Unit
                                }
                            }
                        }
                        if (paging || topicPaging || mixPaging) {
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
    }
}

/** First-load placeholders in the same plan the Home feed will land in. */
@Composable
private fun TubeHomeSkeleton() {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val plan = tubeFeedGridPlan(
            widthDp = maxWidth.value,
            listMode = TubeSettingsStore.homeViewMode ==
                TubeSettingsStore.HOME_VIEW_LIST,
            spansOwnRow = emptyList(),
            includeLastRun = true,
        )
        when {
            plan.listMode || (plan.columns == 1 && !plan.isCompact) ->
                TubeListRowSkeleton()
            plan.columns > 1 -> TubeGridSkeleton(columns = plan.columns)
            else -> TubeFeedSkeleton()
        }
    }
}

/**
 * One Home chip — filter or topic, one shape so the two can never drift
 * apart. Picked is grey-filled, unpicked outlined on the page colour,
 * white text on both, as Flow's Home row shows it (Home polish
 * round 1, 2026-12-12).
 */
@Composable
private fun TubeHomeChipPill(label: String, picked: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (picked) Color(0xFF3D3D3D) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (picked) Color(0xFF3D3D3D) else Color(0xFF3A3A3A),
                shape = RoundedCornerShape(8.dp),
            )
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = MhTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** The picked chip has nothing to show in the loaded feed: plain words, and a way to look deeper. */
@Composable
private fun TubeChipEmpty(
    chip: TubeHomeChip,
    canLoadMore: Boolean,
    paging: Boolean,
    onLoadMore: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = when (chip) {
                TubeHomeChip.LIVE -> "No live videos in this feed"
                TubeHomeChip.WATCHED -> "Nothing watched from this feed yet"
                TubeHomeChip.RECENTLY_UPLOADED -> "Nothing uploaded this week in this feed"
                else -> "Nothing here yet"
            },
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (canLoadMore) {
                "Load more of the feed to keep looking."
            } else {
                "The feed has no more pages to look through."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        if (canLoadMore) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onLoadMore,
                enabled = !paging,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
            ) {
                Text(
                    if (paging) "Loading" else "Load more",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The feed row's stable key: kind + id, so a repeated row is one row. Shared with the search page, which shows the same rows. */
internal fun TubeFeedItem.key(): String = when (this) {
    is TubeFeedItem.Video -> "v:${video.videoId}"
    is TubeFeedItem.Channel -> "c:${channel.channelId}"
    is TubeFeedItem.Playlist -> "p:${playlist.playlistId}"
    is TubeFeedItem.Shelf -> id
}

/**
 * The Shorts shelf: a "Shorts" heading over one horizontal row of
 * portrait cards, as Flow's Home shows the Shorts its feed carries
 * (Home polish round 2, 2026-12-12). A card is the Short's poster at
 * 9:16, its title under it, and its view count when the row carries
 * one — never invented. A tap opens the reel at that Short (the
 * shell's door for a Short, unchanged). The card's three-dot menu is
 * the row hide menu, so Not interested / Don't show this channel and
 * the host's Undo bar work from the shelf exactly as from a row.
 */
@Composable
internal fun TubeShortsShelf(
    videos: List<TubeVideo>,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    title: String? = null,
    onOpen: (TubeVideo) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            Modifier.padding(start = 12.dp, top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.SmartDisplay,
                contentDescription = null,
                tint = MhRed,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = title?.takeIf { it.isNotBlank() } ?: "Shorts",
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        LazyRow(Modifier.fillMaxWidth()) {
            item { Spacer(Modifier.width(12.dp)) }
            items(videos, key = { it.videoId }) { video ->
                Column(
                    Modifier
                        .width(148.dp)
                        .padding(end = 10.dp)
                        .clickable { onOpen(video) },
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
                                .clip(CircleShape)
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
            item { Spacer(Modifier.width(2.dp)) }
        }
    }
}

/**
 * A video row: 16:9 thumbnail with its duration (or LIVE) badge, then the
 * channel avatar beside the title and meta, and a three-dot menu at the
 * right (Flow parity gap 1, 2026-12-11). Shared with the search page.
 * The menu holds only actions that really work from a row: Save to
 * playlist (the watch page's own sheet), Share (the plain watch link),
 * and View channel when the host passes [onOpenChannel] and the row
 * carries a channel id. When the host passes [onHideNotice] (Home and
 * Search only) the menu also carries the local hides — Not interested,
 * and Don't show this channel when the row names its channel — and
 * reports the hide back so the host can stand the Undo bar. A row
 * whose renderer brought no avatar draws the channel's initial —
 * never a borrowed picture.
 *
 * Home polish round 3 (2026-12-12): the card's measures follow Flow's
 * stacked card as measured from their Home screenshot and design
 * tokens — 40 dp avatar at a 12 dp inset, title 16 sp on a 20 sp line,
 * meta 12 sp on a 16 sp line (two lines allowed), 12 dp above and
 * below the text row, no extra row padding of our own. Our own code;
 * only the arrangement and measures are Flow's.
 */
/**
 * The title a card stands with: the video's own, when Flow's Original
 * titles switch is on and YouTube's oEmbed answer has named it; the
 * feed's title until then, and whenever the switch is off.
 */
@Composable
internal fun rememberTubeDisplayTitle(video: TubeVideo): String =
    rememberTubeDisplayTitle(video.videoId, video.title)

/**
 * The same rule by id, for the watch page and cards that hold only a
 * stored title: Flow's watch page picks up the title a card already
 * looked up, and a page opened with the switch on asks for it here.
 */
@Composable
internal fun rememberTubeDisplayTitle(videoId: String, fallback: String): String {
    // DeArrow's community title stands first while its switch is
    // on (Flow); the original-title rule stands under it.
    val deArrowOn = TubeSettingsStore.deArrowEnabled &&
        videoId.isNotBlank()
    var deArrowTitle by remember(videoId, deArrowOn) {
        mutableStateOf(
            if (deArrowOn) {
                TubeDeArrow.cached(videoId)?.title
            } else {
                null
            },
        )
    }
    LaunchedEffect(videoId, deArrowOn) {
        if (deArrowOn) {
            deArrowTitle = TubeDeArrow.branding(
                videoId = videoId,
                durationSeconds = 0,
                useRandomFrame =
                    TubeSettingsStore.deArrowRandomFrame ||
                        TubeSettingsStore.deArrowThumbnailsOnly,
                isLive = false,
            )?.title
        }
    }
    val enabled = TubeSettingsStore.originalTitles && videoId.isNotBlank()
    var title by remember(videoId, enabled) {
        mutableStateOf(
            if (enabled) TubeOriginalTitles.cached(videoId) ?: fallback else fallback,
        )
    }
    LaunchedEffect(videoId, enabled) {
        if (enabled) {
            TubeOriginalTitles.originalTitle(videoId)?.let { title = it }
        }
    }
    return deArrowTitle ?: title
}

/**
 * Flow's video quick-actions bottom sheet, in our own code: header
 * with thumbnail, title and channel, then Save, Share, and the feed
 * rows in Flow's order — I want more like this, Not interested, Mark
 * as watched, Don't show this channel, View channel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeVideoQuickActionsSheet(
    video: TubeVideo,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onOpenChannel: ((TubeChannel) -> Unit)? = null,
    onHideNotice: ((TubeHiddenNotice) -> Unit)? = null,
    // Flow's host that can drop the video from its collection
    // (the queue) passes this with its label; the row stands
    // destructive at the sheet's foot, in Flow's Options order.
    onRemoveFromCollection: (() -> Unit)? = null,
    removeFromCollectionLabel: String? = null,
) {
    val context = LocalContext.current
    val channelId = video.channelId?.takeIf { it.isNotBlank() }
    var showDetails by remember(video.videoId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MhSurface,
    ) {
        if (showDetails) {
            // Flow's Details page, the same page the song menu
            // stands, inside this sheet; back returns to actions.
            Column(
                Modifier.verticalScroll(rememberScrollState()),
            ) {
                TubeMusicDetailsPage(
                    song = TubeSong(
                        videoId = video.videoId,
                        title = video.title,
                        artist = video.channelName,
                        album = null,
                        thumbnailUrl = video.thumbnailUrl,
                        durationText = video.durationText,
                        artistBrowseId = channelId,
                    ),
                    onBack = { showDetails = false },
                    onClose = onDismiss,
                )
                Spacer(Modifier.height(24.dp))
            }
        } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!video.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = video.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 96.dp, height = 54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhCard),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = video.channelName,
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TubeQuickActionGroupTitle("Options")
        TubeQuickActionRow("Save to playlist", Icons.Outlined.PlaylistAdd) { onSave() }
        TubeQuickActionGroupTitle("Feed")
        TubeQuickActionRow("I want more like this", Icons.Outlined.ThumbUp) {
            onDismiss()
            TubeInterestStore.markInterested(video.channelName)
            android.widget.Toast.makeText(
                context,
                "Got it! You'll see more content like this.",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
        if (onHideNotice != null) {
            TubeQuickActionRow("Not interested", Icons.Outlined.ThumbDown) {
                onDismiss()
                TubeHiddenStore.hideVideo(video.videoId)
                onHideNotice(
                    TubeHiddenNotice(
                        text = "Video hidden on this phone",
                        videoId = video.videoId,
                    ),
                )
            }
        }
        val watched = TubeHistoryStore.isWatched(video.videoId)
        TubeQuickActionRow(
            if (watched) "Mark as unwatched" else "Mark as watched",
            if (watched) Icons.Outlined.VisibilityOff
            else Icons.Outlined.Visibility,
        ) {
            onDismiss()
            if (watched) {
                TubeHistoryStore.markUnwatched(video.videoId)
                android.widget.Toast.makeText(
                    context, "Marked as unwatched",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            } else {
                TubeHistoryStore.markWatched(
                    videoId = video.videoId,
                    title = video.title,
                    channelName = video.channelName,
                    thumbnailUrl = video.thumbnailUrl,
                    durationMs = TubeArtworkMatch
                        .durationSeconds(video.durationText) * 1000L,
                )
                android.widget.Toast.makeText(
                    context, "Marked as watched",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        if (onHideNotice != null && channelId != null) {
            TubeQuickActionRow("Don't show this channel", Icons.Outlined.Block) {
                onDismiss()
                TubeHiddenStore.hideChannel(channelId, video.channelName)
                onHideNotice(
                    TubeHiddenNotice(
                        text = "Channel hidden on this phone",
                        channelId = channelId,
                    ),
                )
            }
        }
        if (onOpenChannel != null && channelId != null) {
            TubeQuickActionRow("View channel") {
                onDismiss()
                onOpenChannel(
                    TubeChannel(
                        channelId = channelId,
                        name = video.channelName,
                        thumbnailUrl = video.channelAvatarUrl,
                        subscriberText = null,
                        videoCountText = null,
                    ),
                )
            }
        }
        // Flow's More group: Share, Copy link, Details.
        TubeQuickActionGroupTitle("More")
        TubeQuickActionRow("Share", Icons.Outlined.Share) {
            onDismiss()
            val link = if (video.isShort) {
                "https://www.youtube.com/shorts/${video.videoId}"
            } else {
                "https://www.youtube.com/watch?v=${video.videoId}"
            }
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, link)
            }
            context.startActivity(Intent.createChooser(share, "Share video"))
        }
        TubeQuickActionRow(
            "Copy link",
            Icons.Outlined.ContentCopy,
        ) {
            val link = if (video.isShort) {
                "https://www.youtube.com/shorts/${video.videoId}"
            } else {
                "https://www.youtube.com/watch?v=${video.videoId}"
            }
            val cm = context.getSystemService(
                android.content.Context.CLIPBOARD_SERVICE,
            ) as android.content.ClipboardManager
            cm.setPrimaryClip(
                android.content.ClipData.newPlainText(
                    video.title, link,
                ),
            )
            if (android.os.Build.VERSION.SDK_INT <
                android.os.Build.VERSION_CODES.TIRAMISU
            ) {
                android.widget.Toast.makeText(
                    context, "Link copied",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            onDismiss()
        }
        TubeQuickActionRow("Details", Icons.Outlined.Info) {
            showDetails = true
        }
        if (TubeSettingsStore.aiReportEnabled &&
            TubeSettingsStore.aiReportName.isNotBlank() &&
            channelId != null
        ) {
            TubeQuickActionRow(
                "Report AI channel", Icons.Outlined.Flag,
            ) {
                scope.launch {
                    val handle = TubeClient.channel(channelId)
                        ?.channel?.handle
                    val sent = handle?.let {
                        TubeAiList.report(
                            it, video.videoId,
                            TubeSettingsStore.aiReportName,
                        )
                    } ?: false
                    android.widget.Toast.makeText(
                        context,
                        if (sent) {
                            "Report sent"
                        } else {
                            "Report failed"
                        },
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
                onDismiss()
            }
        }
        if (onRemoveFromCollection != null &&
            removeFromCollectionLabel != null
        ) {
            TubeQuickActionRow(
                removeFromCollectionLabel,
                Icons.Outlined.PlaylistRemove,
                destructive = true,
            ) {
                onDismiss()
                onRemoveFromCollection()
            }
        }
        Spacer(Modifier.height(24.dp))
        }
    }
}

/**
 * DeArrow's answer for this video while its switch is on (Flow):
 * community title and thumbnail replace the uploader's; the
 * cached answer stands on the first frame.
 */
@Composable
internal fun rememberTubeDeArrow(video: TubeVideo): TubeDeArrowResult? {
    val enabled = TubeSettingsStore.deArrowEnabled &&
        video.videoId.isNotBlank()
    var result by remember(video.videoId, enabled) {
        mutableStateOf(
            if (enabled) TubeDeArrow.cached(video.videoId) else null,
        )
    }
    LaunchedEffect(video.videoId, enabled) {
        if (enabled) {
            result = TubeDeArrow.branding(
                videoId = video.videoId,
                durationSeconds = TubeArtworkMatch
                    .durationSeconds(video.durationText),
                useRandomFrame =
                    TubeSettingsStore.deArrowRandomFrame ||
                        TubeSettingsStore.deArrowThumbnailsOnly,
                isLive = video.isLive,
            )
        }
    }
    return result
}

@Composable
internal fun TubeVideoRow(
    video: TubeVideo,
    onOpenChannel: ((TubeChannel) -> Unit)? = null,
    onHideNotice: ((TubeHiddenNotice) -> Unit)? = null,
    onOpen: () -> Unit,
) {
    var menuOpen by remember(video.videoId) { mutableStateOf(false) }
    var saveOpen by remember(video.videoId) { mutableStateOf(false) }
    val deArrow = rememberTubeDeArrow(video)
    // AiSList (Flow): blocked channels hide, warned ones label.
    val aiVerdict = TubeAiList.verdict(video.channelId, null)
    LaunchedEffect(
        TubeSettingsStore.aiListBlock,
        TubeSettingsStore.aiListWarn,
    ) {
        if (TubeSettingsStore.aiListBlock ||
            TubeSettingsStore.aiListWarn
        ) {
            TubeAiList.refreshIfDue()
        }
    }
    if (TubeSettingsStore.aiListBlock && aiVerdict == 2) {
        TubeAiList.recordChannel(video.channelId, video.channelName)
        return
    }
    val context = LocalContext.current
    val channelId = video.channelId?.takeIf { it.isNotBlank() }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MhCard),
        ) {
            val thumbUrl = deArrow?.thumbnailUrl
                ?: video.thumbnailUrl.takeUnless {
                    TubeSettingsStore.deArrowEnabled &&
                        TubeSettingsStore.deArrowThumbnailsOnly
                }
            if (!thumbUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = video.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (TubeSettingsStore.aiListWarn && aiVerdict >= 1) {
                Text(
                    text = "Suspected AI",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            if (TubeSettingsStore.deArrowEnabled &&
                TubeSettingsStore.deArrowBadge &&
                deArrow?.thumbnailUrl != null
            ) {
                Text(
                    text = "DeArrow",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            val badge = if (video.isLive) "LIVE" else video.durationText
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = if (video.isLive) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (video.isLive) MhRed else Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // The channel avatar; a tap opens the channel where the host
            // can, and never opens the video underneath it.
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MhCard)
                    .then(
                        if (onOpenChannel != null && channelId != null) {
                            Modifier.clickable {
                                onOpenChannel(
                                    TubeChannel(
                                        channelId = channelId,
                                        name = video.channelName,
                                        thumbnailUrl = video.channelAvatarUrl,
                                        subscriberText = null,
                                        videoCountText = null,
                                    ),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!video.channelAvatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = video.channelAvatarUrl,
                        contentDescription = video.channelName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (video.channelName.isNotBlank()) {
                    Text(
                        text = video.channelName.trim().first().uppercase(),
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = deArrow?.title
                        ?: rememberTubeDisplayTitle(video),
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = listOfNotNull(
                        video.channelName.takeIf { it.isNotBlank() },
                        video.viewCountText,
                        video.publishedText,
                    ).joinToString(" • "),
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "More options",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (menuOpen) {
                    TubeVideoQuickActionsSheet(
                        video = video,
                        onDismiss = { menuOpen = false },
                        onSave = {
                            menuOpen = false
                            saveOpen = true
                        },
                        onOpenChannel = onOpenChannel,
                        onHideNotice = onHideNotice,
                    )
                }
            }
        }
    }
    if (saveOpen) {
        TubeSaveSheet(video = video, onDismiss = { saveOpen = false })
    }
}

/** A channel row: round avatar, name, subscribers — a tap opens the channel screen. Shared with the search page. On Home and Search ([onHideNotice] passed) it also carries a three-dot menu with the local Don't show this channel hide. */
@Composable
internal fun TubeChannelRow(
    channel: TubeChannel,
    onHideNotice: ((TubeHiddenNotice) -> Unit)? = null,
    onOpen: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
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
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = MhTextPrimary,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(channel.subscriberText, channel.videoCountText)
                .joinToString(" • ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(sub, color = MhTextSecondary, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
            }
        }
        if (onHideNotice != null) {
            TubeHideMenuButton(
                videoId = null,
                channelId = channel.channelId,
                channelName = channel.name,
                onHideNotice = onHideNotice,
            )
        }
    }
}

/**
 * A playlist in a list, drawn as Flow draws it: the cover under two
 * sheets that peek out above it, the bare count with the playlist
 * mark on the cover, then the title, the worded count and the
 * byline with its details. A tap opens the playlist screen. Shared
 * with Search, Channel, Categories and post attachments.
 */
@Composable
internal fun TubePlaylistRow(playlist: TubePlaylist, onOpen: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TubePlaylistArtwork(playlist, Modifier.width(160.dp))
        TubePlaylistCardText(playlist, compact = false, modifier = Modifier.weight(1f))
    }
}

/**
 * The playlist cover as a stack: two sheets peek 5dp each above the
 * cover, each narrower than the one in front, so the artwork reads
 * as a pile. Once the cover has loaded the sheets take its colour,
 * blended into the surface tones at Flow's amounts (near sheet 0.55
 * toward the cover colour, far sheet 0.35) and eased in, so they
 * stay visible on the dark theme; until then they stand plain. The
 * badge at the cover's bottom end carries the playlist mark and the
 * bare count (or "Mix"); a cover with no picture stands the
 * outlined mark in its place.
 */
@Composable
internal fun TubePlaylistArtwork(playlist: TubePlaylist, coverModifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    var coverLoaded by remember(playlist.thumbnailUrl) { mutableStateOf(false) }
    val accent = rememberTubeArtworkAccent(playlist.thumbnailUrl.takeIf { coverLoaded })
    val nearSheet by animateColorAsState(
        targetValue = if (accent == null) MhCard else lerp(MhCard, accent, 0.55f),
        animationSpec = tween(300),
        label = "playlistNearSheet",
    )
    val farSheet by animateColorAsState(
        targetValue = if (accent == null) MhSurface else lerp(MhSurface, accent, 0.35f),
        animationSpec = tween(300),
        label = "playlistFarSheet",
    )
    Box {
        Box(
            Modifier
                .matchParentSize()
                .padding(horizontal = 20.dp)
                .background(farSheet, shape),
        )
        Box(
            Modifier
                .matchParentSize()
                .padding(start = 10.dp, end = 10.dp, top = 5.dp)
                .background(nearSheet, shape),
        )
        Box(
            Modifier
                .padding(top = 10.dp)
                .then(coverModifier)
                .aspectRatio(16f / 9f)
                .clip(shape)
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { coverLoaded = true },
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.PlaylistPlay,
                    contentDescription = null,
                    tint = MhTextSecondary,
                    modifier = Modifier.size(30.dp),
                )
            }
            val badge = tubePlaylistThumbnailBadgeText(playlist)
            if (!badge.isNullOrBlank()) {
                Row(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * The words beside (or under) a playlist cover, in Flow's order:
 * semibold title, the worded count as the metadata line, then the
 * byline joined with the details YouTube sent. The shelf form is
 * the compact one: one title line, smaller metadata, and the
 * byline alone under it.
 */
@Composable
internal fun TubePlaylistCardText(
    playlist: TubePlaylist,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = playlist.title,
            color = MhTextPrimary,
            fontSize = if (compact) 14.sp else 16.sp,
            lineHeight = if (compact) 18.sp else 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        val count = tubePlaylistCountText(playlist)
        if (count != null) {
            Text(
                text = count,
                color = MhTextSecondary,
                fontSize = if (compact) 12.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val byline = playlist.channelName.takeIf { it.isNotBlank() }
        val details = playlist.detailsText?.takeIf { it.isNotBlank() }
        val description = if (compact) {
            byline
        } else {
            listOfNotNull(byline, details?.takeIf { it != count })
                .joinToString(" \u2022 ")
                .takeIf { it.isNotEmpty() }
        }
        if (description != null) {
            Text(
                text = description,
                color = MhTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A topic chip answered with no rows: plain words, no pretence. */
@Composable
private fun TubeTopicEmpty(topic: TubeTopic) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No videos for ${topic.label}",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "YouTube answered, but this topic came back empty.",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
    }
}

/** A mix with nothing new to show: plain words, and a way to look deeper. */
@Composable
private fun TubeMixEmpty(
    mix: TubeHomeMix,
    canLoadMore: Boolean,
    paging: Boolean,
    onLoadMore: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Nothing new in ${mix.label}",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (canLoadMore) {
                "Everything loaded so far is already in your history. Load more to keep looking."
            } else {
                "Everything this mix found is already in your history."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        if (canLoadMore) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onLoadMore,
                enabled = !paging,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
            ) {
                Text(
                    if (paging) "Loading" else "Load more",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/**
 * Flow's "I want more like this" quick action, shared by every video
 * row menu: the mark counts one stated interest in the channel for
 * the Home mixes, and the toast answers in Flow's words.
 */
@Composable
internal fun TubeQuickActionGroupTitle(title: String) {
    Text(
        text = title,
        color = MhTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(
            start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp,
        ),
    )
}

@Composable
internal fun TubeQuickActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (destructive) MhRed else MhTextSecondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Text(
            label,
            color = if (destructive) MhRed else MhTextPrimary,
            fontSize = 15.sp,
        )
    }
}

@Composable
internal fun TubeInterestedMenuItem(channelName: String, onDone: () -> Unit) {
    val context = LocalContext.current
    DropdownMenuItem(
        text = { Text("I want more like this", color = MhTextPrimary, fontSize = 14.sp) },
        onClick = {
            onDone()
            TubeInterestStore.markInterested(channelName)
            android.widget.Toast.makeText(
                context,
                "Got it! You'll see more content like this.",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        },
    )
}

/**
 * Flow's Mark as watched / Mark as unwatched quick action, shared by
 * every video row menu: the label flips at 90% of the kept progress,
 * marking writes the whole length into history (a never-opened video
 * gains its row from the card), unmarking clears the progress and
 * keeps the row, and the toast says which way it went.
 */
@Composable
internal fun TubeMarkWatchedMenuItem(
    videoId: String,
    title: String,
    channelName: String,
    thumbnailUrl: String?,
    durationText: String?,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val watched = TubeHistoryStore.isWatched(videoId)
    DropdownMenuItem(
        text = {
            Text(
                if (watched) "Mark as unwatched" else "Mark as watched",
                color = MhTextPrimary,
                fontSize = 14.sp,
            )
        },
        onClick = {
            onDone()
            if (watched) {
                TubeHistoryStore.markUnwatched(videoId)
                android.widget.Toast.makeText(
                    context, "Marked as unwatched", android.widget.Toast.LENGTH_SHORT,
                ).show()
            } else {
                TubeHistoryStore.markWatched(
                    videoId = videoId,
                    title = title,
                    channelName = channelName,
                    thumbnailUrl = thumbnailUrl,
                    durationMs = TubeArtworkMatch.durationSeconds(durationText) * 1000L,
                )
                android.widget.Toast.makeText(
                    context, "Marked as watched", android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        },
    )
}

/**
 * The three-dot hide menu for a row whose menu holds only the local
 * hides: a channel row, a watch page related row, a Categories grid
 * card, a Categories chart song. Not interested stands when the row
 * is a video ([videoId]); Don't show this channel when the row names
 * its channel ([channelId]). The hide writes [TubeHiddenStore] at
 * once and reports back through [onHideNotice], so the host can
 * stand the Undo bar; the row leaves through Compose state.
 */
@Composable
internal fun TubeHideMenuButton(
    videoId: String?,
    channelId: String?,
    channelName: String,
    onHideNotice: (TubeHiddenNotice) -> Unit,
    videoTitle: String = "",
    thumbnailUrl: String? = null,
    durationText: String? = null,
) {
    var menuOpen by remember(videoId, channelId) { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable { menuOpen = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = "More options",
                tint = MhTextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (menuOpen) {
            TubeHideQuickActionsSheet(
                videoId = videoId,
                channelId = channelId,
                channelName = channelName,
                videoTitle = videoTitle,
                thumbnailUrl = thumbnailUrl,
                durationText = durationText,
                onDismiss = { menuOpen = false },
                onHideNotice = onHideNotice,
            )
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeHideQuickActionsSheet(
    videoId: String?,
    channelId: String?,
    channelName: String,
    videoTitle: String,
    thumbnailUrl: String?,
    durationText: String?,
    onDismiss: () -> Unit,
    onHideNotice: (TubeHiddenNotice) -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MhSurface,
    ) {
        if (videoTitle.isNotBlank()) {
            Text(
                text = videoTitle,
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        if (videoId != null) {
            TubeQuickActionRow("I want more like this", Icons.Outlined.ThumbUp) {
                onDismiss()
                TubeInterestStore.markInterested(channelName)
                android.widget.Toast.makeText(
                    context,
                    "Got it! You'll see more content like this.",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            TubeQuickActionRow("Not interested", Icons.Outlined.ThumbDown) {
                onDismiss()
                TubeHiddenStore.hideVideo(videoId)
                onHideNotice(
                    TubeHiddenNotice(
                        text = "Video hidden on this phone",
                        videoId = videoId,
                    ),
                )
            }
            val watched = TubeHistoryStore.isWatched(videoId)
            TubeQuickActionRow(
                if (watched) "Mark as unwatched" else "Mark as watched",
                if (watched) Icons.Outlined.VisibilityOff
                else Icons.Outlined.Visibility,
            ) {
                onDismiss()
                if (watched) {
                    TubeHistoryStore.markUnwatched(videoId)
                } else {
                    TubeHistoryStore.markWatched(
                        videoId = videoId,
                        title = videoTitle,
                        channelName = channelName,
                        thumbnailUrl = thumbnailUrl,
                        durationMs = TubeArtworkMatch
                            .durationSeconds(durationText) * 1000L,
                    )
                }
                android.widget.Toast.makeText(
                    context,
                    if (watched) "Marked as unwatched" else "Marked as watched",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        if (!channelId.isNullOrBlank()) {
            TubeQuickActionRow("Don't show this channel", Icons.Outlined.Block) {
                onDismiss()
                TubeHiddenStore.hideChannel(channelId, channelName)
                onHideNotice(
                    TubeHiddenNotice(
                        text = "Channel hidden on this phone",
                        channelId = channelId,
                    ),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * One row hide, as the host's Undo bar needs it: what to say, and the
 * one id Undo forgets again. Exactly one of [videoId] / [channelId]
 * stands.
 */
internal data class TubeHiddenNotice(
    val text: String,
    val videoId: String? = null,
    val channelId: String? = null,
)

/**
 * The Undo bar after a row hide, shared by Home, Search, the
 * watch page and Categories. Undo
 * forgets exactly that hide and the row returns where it stood (the
 * lists filter on Compose state, nothing reloads); the bar's own
 * close, or the host's few-seconds timer, just puts the bar away.
 */
@Composable
internal fun TubeHiddenNoticeBar(notice: TubeHiddenNotice, onDismiss: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MhSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = notice.text,
            color = MhTextPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "Undo",
            color = MhTubeAccent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable {
                    notice.videoId?.let { TubeHiddenStore.unhideVideo(it) }
                    notice.channelId?.let { TubeHiddenStore.unhideChannel(it) }
                    onDismiss()
                }
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/** Every row this view loaded is hidden on this phone: plain words, and a way to look deeper. */
@Composable
internal fun TubeHiddenEmpty(
    canLoadMore: Boolean,
    paging: Boolean,
    onLoadMore: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Everything here is hidden",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (canLoadMore) {
                "The rows loaded so far are hidden on this phone. " +
                    "Load more to keep looking, or forget the hides in Settings."
            } else {
                "The rows loaded are hidden on this phone. " +
                    "Forget the hides in Settings to see them again."
            },
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
        if (canLoadMore) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onLoadMore,
                enabled = !paging,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
            ) {
                Text(
                    if (paging) "Loading" else "Load more",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** The first load failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeFeedError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load the feed",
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

/** The feed answered but brought no rows: plain words, no pretence. */
@Composable
private fun TubeFeedEmpty() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No videos in the feed",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "YouTube answered, but the home feed came back empty.",
            color = MhTextSecondary,
            fontSize = 14.sp,
        )
    }
}

/**
 * What the Home tab keeps across a tab switch or a trip out of the mode —
 * the same screen-level-memory shape as the MovieHouse search page, because
 * this app has no DI graph and one Home feed.
 */
internal object TubeHomeMemory {
    private var epoch: Int = -1

    /** A language/country switch drops every held page. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        items = emptyList()
        continuation = null
        fallback = false
        failed = false
        topicPages = emptyMap()
        mixPages = emptyMap()
        scrollIndex = 0
        scrollOffset = 0
    }
    var items: List<TubeFeedItem> = emptyList()
        private set
    var continuation: String? = null
        private set
    /** True when the feed on screen came from the Explore fallback — its token pages with channelMore. */
    var fallback: Boolean = false
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    /** The picked filter chip, so a tab switch keeps the same view. */
    var chip: TubeHomeChip = TubeHomeChip.ALL
    /** The picked onboarding topic chip, when one is showing instead. */
    var topic: TubeTopic? = null
    /** Loaded topic pages, kept per topic like the Categories destinations. */
    var topicPages: Map<TubeTopic, TubeTopicCache> = emptyMap()
        private set
    /** The picked mix chip's id, when one is showing instead. */
    var mixId: String? = null
    /** Loaded mix pages, kept per mix id like the topic pages. */
    var mixPages: Map<String, TubeTopicCache> = emptyMap()
        private set

    fun putTopic(topic: TubeTopic, items: List<TubeFeedItem>, continuation: String?, failed: Boolean) {
        topicPages = topicPages + (topic to TubeTopicCache(items, continuation, failed))
    }

    fun putMix(id: String, items: List<TubeFeedItem>, continuation: String?, failed: Boolean) {
        mixPages = mixPages + (id to TubeTopicCache(items, continuation, failed))
    }

    fun put(items: List<TubeFeedItem>, continuation: String?, failed: Boolean, fallback: Boolean = false) {
        this.items = items
        this.continuation = continuation
        this.failed = failed
        this.fallback = fallback
    }
}

/** One topic chip's loaded page, kept per topic in [TubeHomeMemory]. */
internal data class TubeTopicCache(
    val items: List<TubeFeedItem> = emptyList(),
    val continuation: String? = null,
    val failed: Boolean = false,
)

