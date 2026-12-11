package dev.sourovstore.moviehouse.ui.mode

import android.content.Intent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeHomeChip
import dev.sourovstore.moviehouse.data.TubeHomeChips
import dev.sourovstore.moviehouse.data.TubeOnboardingStore
import dev.sourovstore.moviehouse.data.TubePlaylist
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeTopic
import dev.sourovstore.moviehouse.data.TubeTopics
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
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
 * Deliberately NOT here yet: Shorts rows still open the watch page — the
 * vertical reel lives on the Shorts tab (step 5, sixth screen); tapping a
 * Shorts row into the reel at that video is a later piece.
 * Each video row carries the channel avatar beside its title and a
 * three-dot menu (Flow parity gap 1, 2026-12-11): the avatar URL comes
 * from the row's own renderer ([TubeVideo.channelAvatarUrl] — no extra
 * call per video; a row without one draws the channel's initial), and
 * the menu holds only real actions — Save to playlist, Share, and View
 * channel where the host can open one.
 *
 * A failed first load says so plainly with a Retry button; a feed that comes
 * back with no rows says so too. Nothing here pretends at content.
 *
 * Above the feed sits the filter chip row (Flow parity, 2026-12-10 night
 * queue 1): All / New to you / Recently uploaded / Live / Watched, in the
 * arrangement the owner saw in Flow. The chips filter the loaded feed
 * ([TubeHomeChips] — New to you and Watched read the local history);
 * they do not ask YouTube for a different feed, and Flow's interest
 * chips and Mixes are not faked without a recommendation source. A chip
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
 * When YouTube serves this network an empty home (a fresh visitor on some
 * networks gets zero videos — measured 2026-12-10), [TubeClient.homeFeed]
 * falls back to the Explore destinations and marks the feed; the flag is
 * kept in [TubeHomeMemory], and the next pages then come from
 * [TubeClient.channelMore], because a fallback page's token is a browse
 * continuation, not a home one.
 */
@Composable
fun TubeHomeFeed(
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPlaylist: (TubePlaylist) -> Unit = {},
) {
    var items by remember { mutableStateOf(TubeHomeMemory.items) }
    var continuation by remember { mutableStateOf(TubeHomeMemory.continuation) }
    var fallback by remember { mutableStateOf(TubeHomeMemory.fallback) }
    var loading by remember { mutableStateOf(false) }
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
    val scope = rememberCoroutineScope()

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

    // What the picked chip shows out of the loaded feed. The history ids
    // are Compose state, so watching a video moves it between New to you
    // and Watched without a reload.
    val watchedIds = TubeHistoryStore.history.map { it.videoId }.toSet()
    // The standing content filters from Settings (hide Shorts / live /
    // watched) sit over whichever rows are showing; an explicit Live or
    // Watched chip pick wins over its own filter (see TubeHomeChips).
    val displayed = TubeHomeChips.applyContentFilters(
        items = if (activeTopic != null) topicItems
            else TubeHomeChips.filter(items, chip, watchedIds),
        chip = if (activeTopic != null) null else chip,
        watchedIds = watchedIds,
        hideShorts = TubeSettingsStore.hideShortsInFeed,
        hideLive = TubeSettingsStore.hideLiveInFeed,
        hideWatched = TubeSettingsStore.hideWatchedInFeed,
    )

    LaunchedEffect(Unit) { loadFirst() }
    LaunchedEffect(activeTopic) {
        val wanted = activeTopic ?: return@LaunchedEffect
        if (topicItems.isEmpty() && !topicFailed) loadTopic(wanted)
    }

    // A thin chip view pages the feed on, at most three extra pages per
    // pick, looking for rows the chip can show (a Live row, a recent
    // upload). The counter is spent before the fetch, so a failed page
    // cannot loop.
    LaunchedEffect(chip, displayed.size, continuation) {
        if (activeTopic == null && chip != TubeHomeChip.ALL && displayed.size < 3 &&
            continuation != null && chipPages < 3 && !loading
        ) {
            chipPages++
            loadMore()
        }
    }

    // Where the list stood, so a tab switch lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeHomeMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeHomeMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeHomeMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeHomeMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger: the next page is fetched while four rows
    // are still unread rather than when the list ends. Counted on the rows
    // the chip shows, so a filtered view pages too.
    LaunchedEffect(listState, displayed.size, activeTopic) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (displayed.isNotEmpty() && last >= displayed.size - 4) {
                val wanted = activeTopic
                if (wanted != null) loadTopicMore(wanted) else loadMore()
            }
        }
    }
    // A new chip starts at the top — the list is shared, so the old scroll
    // place would otherwise carry over into the filtered rows. Only on a
    // change, never on the first composition (the Categories pattern).
    var previousChip by remember { mutableStateOf<TubeHomeChip?>(null) }
    var previousTopic by remember { mutableStateOf<TubeTopic?>(null) }
    var topicSeen by remember { mutableStateOf(false) }
    LaunchedEffect(chip, activeTopic) {
        if ((previousChip != null && previousChip != chip) ||
            (topicSeen && previousTopic != activeTopic)
        ) {
            listState.scrollToItem(0)
        }
        previousChip = chip
        previousTopic = activeTopic
        topicSeen = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The filter chips, in Flow's arrangement; the picked one wears
        // the Tube accent (the Categories pill shape).
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            items(TubeHomeChip.entries, key = { it.name }) { entry ->
                val picked = activeTopic == null && chip == entry
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (picked) MhTubeAccent else MhCard)
                        .clickable {
                            chip = entry
                            TubeHomeMemory.chip = entry
                            topic = null
                            TubeHomeMemory.topic = null
                            chipPages = 0
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = entry.label,
                        color = if (picked) Color.White else MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
            items(pickedTopics, key = { "topic:" + it.name }) { entry ->
                val picked = activeTopic == entry
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (picked) MhTubeAccent else MhCard)
                        .clickable {
                            topic = entry
                            TubeHomeMemory.topic = entry
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = entry.label,
                        color = if (picked) Color.White else MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (picked) FontWeight.Bold else FontWeight.Normal,
                    )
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
                activeTopic != null && topicLoading ->
                    CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                activeTopic != null && topicFailed -> TubeFeedError(
                    onRetry = { scope.launch { loadTopic(activeTopic) } },
                )
                activeTopic != null && displayed.isEmpty() -> TubeTopicEmpty(activeTopic)
                loading && activeTopic == null ->
                    CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed && activeTopic == null ->
                    TubeFeedError(onRetry = { scope.launch { loadFirst() } })
                items.isEmpty() && activeTopic == null -> TubeFeedEmpty()
                displayed.isEmpty() -> TubeChipEmpty(
                    chip = chip,
                    canLoadMore = continuation != null,
                    paging = paging,
                    onLoadMore = { scope.launch { loadMore() } },
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(displayed, key = { it.key() }) { item ->
                        when (item) {
                            is TubeFeedItem.Video -> TubeVideoRow(item.video, onOpenChannel = onOpenChannel) { onOpenVideo(item.video) }
                            is TubeFeedItem.Channel -> TubeChannelRow(item.channel) { onOpenChannel(item.channel) }
                            is TubeFeedItem.Playlist -> TubePlaylistRow(item.playlist) { onOpenPlaylist(item.playlist) }
                        }
                    }
                    if (paging || topicPaging) {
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
}

/**
 * A video row: 16:9 thumbnail with its duration (or LIVE) badge, then the
 * channel avatar beside the title and meta, and a three-dot menu at the
 * right (Flow parity gap 1, 2026-12-11). Shared with the search page.
 * The menu holds only actions that really work from a row: Save to
 * playlist (the watch page's own sheet), Share (the plain watch link),
 * and View channel when the host passes [onOpenChannel] and the row
 * carries a channel id. A row whose renderer brought no avatar draws
 * the channel's initial — never a borrowed picture.
 */
@Composable
internal fun TubeVideoRow(
    video: TubeVideo,
    onOpenChannel: ((TubeChannel) -> Unit)? = null,
    onOpen: () -> Unit,
) {
    var menuOpen by remember(video.videoId) { mutableStateOf(false) }
    var saveOpen by remember(video.videoId) { mutableStateOf(false) }
    val context = LocalContext.current
    val channelId = video.channelId?.takeIf { it.isNotBlank() }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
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
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            // The channel avatar; a tap opens the channel where the host
            // can, and never opens the video underneath it.
            Box(
                Modifier
                    .size(36.dp)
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = video.title,
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = listOfNotNull(
                        video.channelName.takeIf { it.isNotBlank() },
                        video.viewCountText,
                        video.publishedText,
                    ).joinToString(" • "),
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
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
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    modifier = Modifier.background(MhSurface),
                ) {
                    DropdownMenuItem(
                        text = { Text("Save to playlist", color = MhTextPrimary, fontSize = 14.sp) },
                        onClick = {
                            menuOpen = false
                            saveOpen = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Share", color = MhTextPrimary, fontSize = 14.sp) },
                        onClick = {
                            menuOpen = false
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
                        },
                    )
                    if (onOpenChannel != null && channelId != null) {
                        DropdownMenuItem(
                            text = { Text("View channel", color = MhTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                menuOpen = false
                                onOpenChannel(
                                    TubeChannel(
                                        channelId = channelId,
                                        name = video.channelName,
                                        thumbnailUrl = video.channelAvatarUrl,
                                        subscriberText = null,
                                        videoCountText = null,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
    if (saveOpen) {
        TubeSaveSheet(video = video, onDismiss = { saveOpen = false })
    }
}

/** A channel row: round avatar, name, subscribers — a tap opens the channel screen. Shared with the search page. */
@Composable
internal fun TubeChannelRow(channel: TubeChannel, onOpen: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(channel.subscriberText, channel.videoCountText)
                .joinToString(" • ")
            if (sub.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(sub, color = MhTextSecondary, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/** A playlist row: thumbnail with its video count, then title and channel — a tap opens the playlist screen. Shared with the search page. */
@Composable
internal fun TubePlaylistRow(playlist: TubePlaylist, onOpen: () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            if (!playlist.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.thumbnailUrl,
                    contentDescription = playlist.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!playlist.videoCountText.isNullOrBlank()) {
                Text(
                    text = playlist.videoCountText.orEmpty(),
                    color = Color.White,
                    fontSize = 11.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.channelName.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    playlist.channelName,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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

    fun putTopic(topic: TubeTopic, items: List<TubeFeedItem>, continuation: String?, failed: Boolean) {
        topicPages = topicPages + (topic to TubeTopicCache(items, continuation, failed))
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
