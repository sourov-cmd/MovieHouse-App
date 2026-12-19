package dev.sourovstore.moviehouse.ui.mode

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeCommunityPost
import dev.sourovstore.moviehouse.data.TubeRelativeAge
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — SUBSCRIPTIONS TAB, shaped like Flow's (2026-12-18 round).
 * =============================================================================
 * Flow's screen (read first: SubscriptionsScreen, SubscriptionsFeedHeader,
 * SubscriptionsQuickAccessRow, SubscriptionAvatars, SubscriptionsManageContent,
 * SubscriptionManagerItem, SubscriptionChannelMenu, SubscriptionsEmptyState,
 * SubscriptionsSorting): a "Quick access" row of channel avatars (pinned
 * first, a divider after them, an "All" arrow item at the end opening manage
 * mode, long-press to pin/unpin or open), a divider, then group chips
 * (All, each group, Ungrouped) with an edit button for managing groups, then
 * the feed. Manage mode is a search bar ("Search subscriptions ...") with a
 * Sort channels menu (Default, Name (A–Z), Recently updated, Most watched),
 * a channels count, and one row per channel with its bell and unsubscribe;
 * unsubscribing offers Undo. The empty state is Flow's: big Subscriptions
 * mark, "No Subscriptions Yet", "Subscribe to channels to see their latest
 * videos here".
 *
 * The feed is merged chronologically (Flow): rows carry only a relative
 * published time, read as an approximate age, so the merge claims that
 * order and no exact time. No Posts chip, no music pill and no
 * Shorts shelf yet: no posts/music-subscription/shorts-shelf data layer
 * behind them. The shell's own top bar stands above this screen, so
 * Flow's "Subscriptions" title bar is not duplicated here; its view
 * toggle stands at the end of the group chip row instead — rows by
 * default, full-width cards when picked, columns from the feed plan.
 *
 * Data: one [TubeClient.channel] call per followed channel, each section
 * paging with [TubeClient.channelMore]; new uploads are noted into
 * [TubeNotificationStore]; the tab is kept in [TubeSubscriptionsMemory].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TubeSubscriptionsScreen(
    reselectTick: Int = 0,
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
    onOpenPost: (postId: String) -> Unit = {},
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
) {
    TubeSubscriptionsMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val followedSorted = TubeFollowStore.followedIds.sorted()
    val idsMatch = TubeSubscriptionsMemory.followedIds == followedSorted
    var sections by remember {
        mutableStateOf(if (idsMatch) TubeSubscriptionsMemory.sections else emptyList())
    }
    var loading by remember { mutableStateOf(false) }
    var pagingChannelId by remember { mutableStateOf<String?>(null) }
    var failedAll by remember {
        mutableStateOf(if (idsMatch) TubeSubscriptionsMemory.failed else false)
    }
    val scope = rememberCoroutineScope()

    // Flow's screen state: manage mode, its search and sort, the picked
    // group chip (null = All, UNGROUPED = no group), the groups dialog,
    // and the undo offer after an unsubscribe.
    var managing by remember { mutableStateOf(false) }
    var manageQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(TubeSubSort.DEFAULT) }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    var groupsDialog by remember { mutableStateOf(false) }
    // Flow's Posts view: every followed channel's community posts,
    // merged newest first by their printed relative time.
    var posts by remember {
        mutableStateOf(
            TubeSubsPostsMemory.posts?.takeIf {
                System.currentTimeMillis() - TubeSubsPostsMemory.at <
                    30 * 60_000L
            },
        )
    }
    var postsLoading by remember { mutableStateOf(false) }
    var postsRefreshing by remember { mutableStateOf(false) }
    suspend fun loadPosts() {
        if (postsLoading) return
        postsLoading = true
        val all = mutableListOf<TubeCommunityPost>()
        for (channel in TubeFollowStore.followedChannels()) {
            TubeClient.communityPosts(
                channel.channelId,
                channel.name,
                channel.thumbnailUrl,
            )?.posts?.let { all += it }
        }
        posts = all.sortedBy {
            TubeRelativeAge.minutesAgo(it.publishedTimeText)
                ?: Long.MAX_VALUE
        }
        TubeSubsPostsMemory.posts = posts
        TubeSubsPostsMemory.at = System.currentTimeMillis()
        postsLoading = false
        postsRefreshing = false
    }
    LaunchedEffect(selectedGroup) {
        if (selectedGroup == POSTS && posts == null && !postsLoading) {
            loadPosts()
        }
    }
    var undo by remember { mutableStateOf<TubeSubUndo?>(null) }
    LaunchedEffect(undo) {
        if (undo != null) {
            delay(5000)
            undo = null
        }
    }
    BackHandler(enabled = managing) {
        managing = false
        manageQuery = ""
    }

    suspend fun loadAll(ids: List<String>) {
        if (loading) return
        loading = true
        failedAll = false
        val stored = TubeFollowStore.followedChannels().associateBy { it.channelId }
        val fresh = mutableListOf<TubeSubSection>()
        for (id in ids) {
            val page = TubeClient.channel(id)
            if (page != null) {
                fresh += TubeSubSection(page.channel, page.videos, page.continuation, failed = false)
                if (TubeSettingsStore.notifyUploads) {
                    TubeNotificationStore.noteVideos(page.channel, page.videos)
                }
            } else {
                val known = stored[id] ?: TubeChannel(id, "", null, null, null)
                fresh += TubeSubSection(known, emptyList(), null, failed = true)
            }
            sections = fresh.toList()
            TubeSubscriptionsMemory.put(ids, sections, failed = false)
        }
        failedAll = fresh.isNotEmpty() && fresh.all { it.failed }
        TubeSubscriptionsMemory.put(ids, sections, failedAll)
        loading = false
    }

    suspend fun reloadChannel(id: String) {
        if (loading || pagingChannelId != null) return
        pagingChannelId = id
        val page = TubeClient.channel(id)
        if (page != null) {
            sections = sections.map {
                if (it.channel.channelId == id) {
                    TubeSubSection(page.channel, page.videos, page.continuation, failed = false)
                } else it
            }
            if (TubeSettingsStore.notifyUploads) {
                TubeNotificationStore.noteVideos(page.channel, page.videos)
            }
            failedAll = sections.isNotEmpty() && sections.all { it.failed }
            TubeSubscriptionsMemory.put(followedSorted, sections, failedAll)
        }
        pagingChannelId = null
    }

    suspend fun loadMore(section: TubeSubSection) {
        val token = section.continuation ?: return
        if (loading || pagingChannelId != null) return
        pagingChannelId = section.channel.channelId
        val feed = TubeClient.channelMore(token)
        if (feed != null) {
            val have = section.videos.map { it.videoId }.toSet()
            val fresh = feed.items.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                .filterNot { it.videoId in have }
            sections = sections.map {
                if (it.channel.channelId == section.channel.channelId) {
                    it.copy(videos = it.videos + fresh, continuation = feed.continuation)
                } else it
            }
            TubeSubscriptionsMemory.put(followedSorted, sections, failedAll)
        }
        pagingChannelId = null
    }

    LaunchedEffect(followedSorted) {
        when {
            followedSorted.isEmpty() -> {
                sections = emptyList()
                failedAll = false
                TubeSubscriptionsMemory.put(emptyList(), emptyList(), failed = false)
            }
            !idsMatch -> {
                sections = emptyList()
                loadAll(followedSorted)
            }
            sections.isEmpty() && !TubeSubscriptionsMemory.failed -> loadAll(followedSorted)
        }
    }

    val listState = rememberLazyGridState(
        initialFirstVisibleItemIndex = if (idsMatch) TubeSubscriptionsMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (idsMatch) TubeSubscriptionsMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeSubscriptionsMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeSubscriptionsMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // Tab reselect (Flow): back to the top, then refresh the feed.
    // Manage mode keeps its own place.
    LaunchedEffect(reselectTick) {
        if (reselectTick == 0 || managing || followedSorted.isEmpty()) {
            return@LaunchedEffect
        }
        listState.animateScrollToItem(0)
        loadAll(followedSorted)
    }

    val followedChannels = TubeFollowStore.followedChannels()
    val avatars = sections.associate { it.channel.channelId to it.channel.thumbnailUrl }
    val groups = TubeFollowStore.groups
    // A picked group that was deleted falls back to All.
    val pickedGroup = selectedGroup?.takeIf { it == UNGROUPED || it == POSTS || it in groups }
    val groupedSections = when (pickedGroup) {
        null -> sections
        UNGROUPED -> sections.filter { sec ->
            groups.values.none { sec.channel.channelId in it }
        }
        else -> sections.filter { it.channel.channelId in (groups[pickedGroup] ?: emptySet()) }
    }
    // Shorts among subscription uploads follow the master switch and
    // their own switch (Flow): hidden Shorts leave every section, the
    // sections themselves and their paging stay.
    val visibleSections = if (TubeSettingsStore.effectiveSubscriptionShowShorts) {
        groupedSections
    } else {
        groupedSections.map { sec ->
            sec.copy(videos = sec.videos.filterNot { it.isShort })
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        when {
            followedSorted.isEmpty() && !managing -> TubeSubscriptionsEmpty()
            managing -> TubeSubscriptionsManage(
                channels = followedChannels,
                avatars = avatars,
                sections = sections,
                query = manageQuery,
                onQuery = { manageQuery = it },
                sortMode = sortMode,
                onSortMode = { sortMode = it },
                onClose = {
                    managing = false
                    manageQuery = ""
                },
                onOpenChannel = onOpenChannel,
                onUnsubscribe = { channel ->
                    undo = TubeSubUndo(
                        channel = channel,
                        bellWasOn = channel.channelId in TubeFollowStore.notifyIds,
                        wasPinned = channel.channelId in TubeFollowStore.pinnedIds,
                    )
                    TubeFollowStore.toggle(channel.channelId, channel.name)
                },
            )
            loading && sections.isEmpty() -> TubeFeedSkeleton()
            failedAll -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TubeSubscriptionsError(onRetry = { scope.launch { loadAll(followedSorted) } })
            }
            pickedGroup == POSTS -> PullToRefreshBox(
                isRefreshing = postsRefreshing,
                onRefresh = {
                    // Flow forgets the cached posts on pull.
                    postsRefreshing = true
                    TubeSubsPostsMemory.posts = null
                    TubeSubsPostsMemory.at = 0L
                    scope.launch { loadPosts() }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    TubeSubsFeedHeader(
                        channels = followedChannels,
                        avatars = avatars,
                        groups = groups,
                        pickedGroup = pickedGroup,
                        onPickGroup = { selectedGroup = it },
                        onOpenChannel = onOpenChannel,
                        onViewAll = { managing = true },
                        onManageGroups = { groupsDialog = true },
                    )
                }
                when {
                    postsLoading && posts == null -> item {
                        Box(
                            Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MhTubeAccent)
                        }
                    }
                    posts.isNullOrEmpty() -> item {
                        Text(
                            text = "No posts from your subscriptions yet.",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                    else -> items(posts.orEmpty(), key = { it.id }) { post ->
                        TubePostCard(
                            post = post,
                            onOpenPost = { onOpenPost(post.id) },
                            onOpenVideo = { videoId, title ->
                                onOpenVideo(
                                    dev.sourovstore.moviehouse.data.TubeVideo(
                                        videoId = videoId,
                                        title = title,
                                        channelName = post.authorName,
                                        channelId = post.authorChannelId,
                                        thumbnailUrl = null,
                                        durationText = null,
                                        viewCountText = null,
                                        publishedText = null,
                                    ),
                                )
                            },
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenChannel = { channelId, name ->
                                onOpenChannel(
                                    dev.sourovstore.moviehouse.data.TubeChannel(
                                        channelId = channelId,
                                        name = name,
                                        thumbnailUrl = post.authorAvatarUrl,
                                        subscriberText = null,
                                        videoCountText = null,
                                    ),
                                )
                            },
                        )
                        HorizontalDivider(color = MhCard)
                    }
                }
            }
            }
            else -> PullToRefreshBox(
                isRefreshing = loading && sections.isNotEmpty(),
                onRefresh = { scope.launch { loadAll(followedSorted) } },
                modifier = Modifier.fillMaxSize(),
            ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // One flattened grid by Flow's subscriptions plan: rows
                // by default, full-width cards when the toggle says so;
                // the header, each channel's heading and its Show more
                // span their row, and a grid row a section cannot fill
                // gives its trailing cards a full thumbnail-left row.
                val entries = buildList<TubeSubEntry> {
                    add(TubeSubEntry.Header)
                    if (visibleSections.isEmpty() && sections.isNotEmpty()) {
                        add(TubeSubEntry.GroupEmpty)
                    }
                    // The merged feed (Flow): every followed channel's
                    // uploads together, newest first by the printed
                    // relative time read as an approximate age; rows
                    // naming no age stand last. Failed channels and
                    // each channel's Show more follow the feed.
                    val merged = visibleSections
                        .flatMap { section ->
                            section.videos.map { section to it }
                        }
                        .sortedBy { (_, video) ->
                            dev.sourovstore.moviehouse.data.TubeRelativeAge
                                .minutesAgo(video.publishedText)
                                ?: Long.MAX_VALUE
                        }
                    merged.forEach { (section, video) ->
                        add(TubeSubEntry.Video(section, video))
                    }
                    visibleSections.forEach { section ->
                        when {
                            section.failed -> add(TubeSubEntry.Failed(section))
                            section.videos.isEmpty() && !section.failed ->
                                add(TubeSubEntry.NoVideos(section))
                            else -> Unit
                        }
                        if (section.continuation != null && !section.failed) {
                            add(TubeSubEntry.More(section))
                        }
                    }
                }
                val plan = tubeFeedGridPlan(
                    widthDp = maxWidth.value,
                    listMode = !TubeSettingsStore.subsFullWidthView,
                    spansOwnRow = entries.map { it !is TubeSubEntry.Video },
                    includeLastRun = true,
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(plan.columns),
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (plan.dense) 4.dp else 12.dp,
                        end = if (plan.dense) 4.dp else 12.dp,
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
                        entries,
                        key = { _, entry -> entry.key() },
                        span = { index, entry ->
                            if (
                                entry !is TubeSubEntry.Video ||
                                index in plan.partialRows
                            ) {
                                GridItemSpan(maxLineSpan)
                            } else {
                                GridItemSpan(1)
                            }
                        },
                    ) { index, entry ->
                        when (entry) {
                            TubeSubEntry.Header -> TubeSubsFeedHeader(
                                channels = followedChannels,
                                avatars = avatars,
                                groups = groups,
                                pickedGroup = pickedGroup,
                                onPickGroup = { selectedGroup = it },
                                onOpenChannel = onOpenChannel,
                                onViewAll = { managing = true },
                                onManageGroups = { groupsDialog = true },
                            )
                            TubeSubEntry.GroupEmpty -> Text(
                                text = "No channels in this group yet.",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = 16.dp,
                                ),
                            )
                            is TubeSubEntry.SectionHead ->
                                TubeSubSectionHeader(entry.section.channel) {
                                    onOpenChannel(entry.section.channel)
                                }
                            is TubeSubEntry.Failed -> {
                                val id = entry.section.channel.channelId
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = 16.dp,
                                            vertical = 8.dp,
                                        ),
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Could not load this channel.",
                                        color = MhTextSecondary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (pagingChannelId == id) {
                                        CircularProgressIndicator(
                                            color = MhTubeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    reloadChannel(id)
                                                }
                                            },
                                            colors = ButtonDefaults
                                                .buttonColors(
                                                    containerColor = MhCard,
                                                ),
                                        ) {
                                            Text(
                                                "Retry",
                                                color = MhTextPrimary,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                }
                            }
                            is TubeSubEntry.NoVideos -> Text(
                                text = "No videos from this channel yet.",
                                color = MhTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(
                                    horizontal = 16.dp,
                                    vertical = 8.dp,
                                ),
                            )
                            is TubeSubEntry.Video -> when {
                                plan.isListCard(index) -> TubeSearchListRow(
                                    video = entry.video,
                                    thumbnailWidthDp =
                                        plan.listThumbnailWidthDp,
                                ) { onOpenVideo(entry.video) }
                                plan.columns == 1 ->
                                    TubeVideoRow(entry.video) {
                                        onOpenVideo(entry.video)
                                    }
                                else -> TubeSearchGridCard(entry.video) {
                                    onOpenVideo(entry.video)
                                }
                            }
                            is TubeSubEntry.More -> {
                                val section = entry.section
                                val id = section.channel.channelId
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(
                                            horizontal = 16.dp,
                                            vertical = 8.dp,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (pagingChannelId == id) {
                                        CircularProgressIndicator(
                                            color = MhTubeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    } else {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    loadMore(section)
                                                }
                                            },
                                            colors = ButtonDefaults
                                                .buttonColors(
                                                    containerColor = MhCard,
                                                ),
                                        ) {
                                            Text(
                                                "Show more from " +
                                                    section.channel.name,
                                                color = MhTextPrimary,
                                                fontSize = 13.sp,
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

        // Flow's unsubscribe snackbar: "Unsubscribed from X" with Undo.
        val offer = undo
        if (offer != null) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Unsubscribed from ${offer.channel.name.ifBlank { "channel" }}",
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    TubeFollowStore.toggle(offer.channel.channelId, offer.channel.name)
                    if (offer.bellWasOn) {
                        TubeFollowStore.setNotify(offer.channel.channelId, true)
                    }
                    if (offer.wasPinned &&
                        offer.channel.channelId !in TubeFollowStore.pinnedIds
                    ) {
                        TubeFollowStore.togglePin(offer.channel.channelId)
                    }
                    undo = null
                }) {
                    Text("Undo", color = MhTubeAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (groupsDialog) {
        TubeSubsGroupsDialog(onDismiss = { groupsDialog = false })
    }
}

private const val UNGROUPED = "__ungrouped__"
private const val POSTS = "__posts__"

/** Flow keeps each channel's posts thirty minutes; the merged list
 *  keeps the same thirty minutes here. */
internal object TubeSubsPostsMemory {
    var posts: List<TubeCommunityPost>? = null
    var at: Long = 0L
}

/** One flattened row of the subscriptions grid. */
private sealed interface TubeSubEntry {
    data object Header : TubeSubEntry
    data object GroupEmpty : TubeSubEntry
    data class SectionHead(val section: TubeSubSection) : TubeSubEntry
    data class Failed(val section: TubeSubSection) : TubeSubEntry
    data class NoVideos(val section: TubeSubSection) : TubeSubEntry
    data class Video(
        val section: TubeSubSection,
        val video: TubeVideo,
    ) : TubeSubEntry
    data class More(val section: TubeSubSection) : TubeSubEntry

    fun key(): String = when (this) {
        Header -> "header"
        GroupEmpty -> "group-empty"
        is SectionHead -> "h:${section.channel.channelId}"
        is Failed -> "e:${section.channel.channelId}"
        is NoVideos -> "n:${section.channel.channelId}"
        is Video ->
            "v:${section.channel.channelId}:${video.videoId}"
        is More -> "m:${section.channel.channelId}"
    }
}

private data class TubeSubUndo(
    val channel: TubeChannel,
    val bellWasOn: Boolean,
    val wasPinned: Boolean,
)

/** Flow's Sort channels menu, in Flow's order. */
private enum class TubeSubSort(val label: String) {
    DEFAULT("Default"),
    NAME_ASC("Name (A–Z)"),
    RECENTLY_UPDATED("Recently updated"),
    MOST_WATCHED("Most watched"),
}

/**
 * Flow's feed header: "Quick access" avatar row (pinned first, divider,
 * "All" arrow at the end), a divider, then the group chip row with the
 * edit button that manages groups.
 */
@Composable
private fun TubeSubsFeedHeader(
    channels: List<TubeChannel>,
    avatars: Map<String, String?>,
    groups: Map<String, Set<String>>,
    pickedGroup: String?,
    onPickGroup: (String?) -> Unit,
    onOpenChannel: (TubeChannel) -> Unit,
    onViewAll: () -> Unit,
    onManageGroups: () -> Unit,
) {
    val pinnedIds = TubeFollowStore.pinnedIds.filter { id -> channels.any { it.channelId == id } }
    val byId = channels.associateBy { it.channelId }
    val pinned = pinnedIds.mapNotNull { byId[it] }
    val rest = channels.filter { it.channelId !in pinnedIds }

    Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
        Text(
            text = "Quick access",
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        LazyRow(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.width(0.dp)) }
            items(pinned, key = { "pin:${it.channelId}" }) { channel ->
                TubeSubStripItem(
                    channel = channel,
                    avatarUrl = avatars[channel.channelId],
                    isPinned = true,
                    onOpen = { onOpenChannel(channel) },
                )
            }
            if (pinned.isNotEmpty() && rest.isNotEmpty()) {
                item(key = "pin-divider") {
                    VerticalDivider(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .height(40.dp),
                        color = MhCard,
                    )
                }
            }
            items(rest, key = { it.channelId }) { channel ->
                TubeSubStripItem(
                    channel = channel,
                    avatarUrl = avatars[channel.channelId],
                    isPinned = false,
                    onOpen = { onOpenChannel(channel) },
                )
            }
            item(key = "view-all") {
                Column(
                    Modifier
                        .width(64.dp)
                        .clickable { onViewAll() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MhCard),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "All",
                            tint = MhTextSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "All",
                        color = MhTextPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            item { Spacer(Modifier.width(0.dp)) }
        }
    }
    HorizontalDivider(color = MhCard)
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TubeSubsChip("All", picked = pickedGroup == null) { onPickGroup(null) }
        TubeSubsChip("Posts", picked = pickedGroup == POSTS) { onPickGroup(POSTS) }
        groups.keys.forEach { name ->
            TubeSubsChip(name, picked = pickedGroup == name) { onPickGroup(name) }
        }
        val anyUngrouped = channels.any { ch -> groups.values.none { ch.channelId in it } }
        if (groups.isNotEmpty() && anyUngrouped) {
            TubeSubsChip("Ungrouped", picked = pickedGroup == UNGROUPED) {
                onPickGroup(UNGROUPED)
            }
        }
        IconButton(onClick = onManageGroups, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = "Manage Groups",
                tint = MhTextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        // Flow's view toggle (its title bar stands in the shell here):
        // full-width cards, or thumbnail-left rows — rows are the
        // default, as Flow opens the tab.
        IconButton(
            onClick = {
                TubeSettingsStore.setSubsFullWidthView(
                    !TubeSettingsStore.subsFullWidthView,
                )
            },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = if (TubeSettingsStore.subsFullWidthView) {
                    Icons.Filled.ViewList
                } else {
                    Icons.Filled.GridView
                },
                contentDescription = "Toggle view mode",
                tint = MhTextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** One group chip, the Home chip shape: picked grey-filled, else outlined. */
@Composable
private fun TubeSubsChip(label: String, picked: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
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
            maxLines = 1,
        )
    }
}

/** Manage groups: create a group, see each group's size, delete one. */
@Composable
private fun TubeSubsGroupsDialog(onDismiss: () -> Unit) {
    var newName by remember { mutableStateOf("") }
    val groups = TubeFollowStore.groups
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhSurface,
        title = { Text("Manage Groups", color = MhTextPrimary, fontSize = 17.sp) },
        text = {
            Column {
                if (groups.isEmpty()) {
                    Text(
                        "No groups yet",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                groups.forEach { (name, ids) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = name,
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${ids.size}",
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                        )
                        IconButton(onClick = { TubeFollowStore.deleteGroup(name) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete group $name",
                                tint = MhTextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("New Group", color = MhTextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    TubeFollowStore.createGroup(newName)
                    newName = ""
                },
                enabled = newName.isNotBlank(),
            ) {
                Text("Create", color = MhTubeAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = MhTextPrimary)
            }
        },
    )
}

/**
 * Flow's manage mode: search bar with the Sort channels menu, the channels
 * count, then one row per channel (48dp avatar, name, bell, unsubscribe).
 */
@Composable
private fun TubeSubscriptionsManage(
    channels: List<TubeChannel>,
    avatars: Map<String, String?>,
    sections: List<TubeSubSection>,
    query: String,
    onQuery: (String) -> Unit,
    sortMode: TubeSubSort,
    onSortMode: (TubeSubSort) -> Unit,
    onClose: () -> Unit,
    onOpenChannel: (TubeChannel) -> Unit,
    onUnsubscribe: (TubeChannel) -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    val sorted = remember(channels, sortMode, sections) {
        when (sortMode) {
            TubeSubSort.DEFAULT -> channels
            TubeSubSort.NAME_ASC -> channels.sortedBy { it.name.lowercase() }
            TubeSubSort.RECENTLY_UPDATED -> {
                val ageById = sections.associate { sec ->
                    sec.channel.channelId to
                        (sec.videos.firstOrNull()?.publishedText?.let(::tubePublishedAgeMinutes)
                            ?: Long.MAX_VALUE)
                }
                channels.sortedBy { ageById[it.channelId] ?: Long.MAX_VALUE }
            }
            TubeSubSort.MOST_WATCHED -> {
                val counts = TubeHistoryStore.history.groupingBy { it.channelName }.eachCount()
                channels.sortedByDescending { counts[it.name] ?: 0 }
            }
        }
    }
    val filtered = if (query.isBlank()) {
        sorted
    } else {
        sorted.filter { it.name.contains(query, ignoreCase = true) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MhTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MhCard)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MhTextSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            "Search subscriptions ...",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MhTubeAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Clear",
                            tint = MhTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Box {
                IconButton(onClick = { sortMenu = true }) {
                    Icon(
                        Icons.AutoMirrored.Filled.Sort,
                        contentDescription = "Sort channels",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = sortMenu,
                    onDismissRequest = { sortMenu = false },
                    modifier = Modifier.background(MhSurface),
                ) {
                    Text(
                        text = "Sort channels",
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    TubeSubSort.entries.forEach { mode ->
                        DropdownMenuItem(
                            text = { Text(mode.label, color = MhTextPrimary, fontSize = 14.sp) },
                            onClick = {
                                onSortMode(mode)
                                sortMenu = false
                            },
                            trailingIcon = if (sortMode == mode) {
                                {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MhTextPrimary,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "count") {
                Text(
                    text = if (filtered.size == 1) "1 channel" else "${filtered.size} channels",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            items(filtered, key = { it.channelId }) { channel ->
                TubeSubManageRow(
                    channel = channel,
                    avatarUrl = avatars[channel.channelId],
                    onOpen = { onOpenChannel(channel) },
                    onUnsubscribe = { onUnsubscribe(channel) },
                )
            }
            if (filtered.isEmpty()) {
                item(key = "none") {
                    Text(
                        text = "No subscriptions found",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }
        }
    }
}

/** One manage row: 48dp avatar, semibold name, bell toggle, unsubscribe. */
@Composable
private fun TubeSubManageRow(
    channel: TubeChannel,
    avatarUrl: String?,
    onOpen: () -> Unit,
    onUnsubscribe: () -> Unit,
) {
    val bellOn = channel.channelId in TubeFollowStore.notifyIds
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MhSurface)
            .clickable { onOpen() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TubeSubAvatar(channel.name, avatarUrl, 48)
        Spacer(Modifier.width(16.dp))
        Text(
            text = channel.name.ifBlank { "Channel" },
            color = MhTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = { TubeFollowStore.setNotify(channel.channelId, !bellOn) }) {
            Icon(
                if (bellOn) Icons.Filled.Notifications else Icons.Outlined.NotificationsOff,
                contentDescription = if (bellOn) "Notifications on" else "Notifications off",
                tint = if (bellOn) MhTextPrimary else MhTextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onUnsubscribe) {
            Icon(
                Icons.Filled.PersonRemove,
                contentDescription = "Unsubscribe",
                tint = MhTextSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Round avatar, or the channel's initial while no picture is known. */
@Composable
private fun TubeSubAvatar(name: String, avatarUrl: String?, sizeDp: Int) {
    Box(
        Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(MhCard),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = name.firstOrNull()?.uppercase() ?: "?",
                color = MhTextPrimary,
                fontSize = (sizeDp / 3).sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * One quick-access channel: 56dp avatar, name below. A long press opens
 * Flow's channel menu (Pin/Unpin, Open channel).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TubeSubStripItem(
    channel: TubeChannel,
    avatarUrl: String?,
    isPinned: Boolean,
    onOpen: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(
        Modifier
            .width(64.dp)
            .combinedClickable(onClick = onOpen, onLongClick = { menuOpen = true }),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            TubeSubAvatar(channel.name, avatarUrl, 56)
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.background(MhSurface),
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            if (isPinned) "Unpin channel" else "Pin channel",
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Outlined.PushPin,
                            contentDescription = null,
                            tint = MhTextPrimary,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        TubeFollowStore.togglePin(channel.channelId)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Open channel", color = MhTextPrimary, fontSize = 14.sp) },
                    onClick = {
                        menuOpen = false
                        onOpen()
                    },
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = channel.name.ifBlank { "Channel" },
            color = MhTextPrimary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** A channel's section header: avatar, name, subscribers — a tap opens the channel. */
@Composable
private fun TubeSubSectionHeader(channel: TubeChannel, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TubeSubAvatar(channel.name, channel.thumbnailUrl, 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name.ifBlank { "Channel" },
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subsText = channel.subscriberText
            if (!subsText.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subsText, color = MhTextSecondary, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

/** Flow's empty state: the Subscriptions mark, then its two lines. */
@Composable
private fun TubeSubscriptionsEmpty() {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Filled.Subscriptions,
            contentDescription = null,
            tint = MhTubeAccent.copy(alpha = 0.5f),
            modifier = Modifier
                .size(80.dp)
                .padding(bottom = 16.dp),
        )
        Text(
            text = "No Subscriptions Yet",
            color = MhTextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Subscribe to channels to see their latest videos here",
            color = MhTextSecondary,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Every followed channel failed to answer: plain words + Retry. */
@Composable
private fun TubeSubscriptionsError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load subscriptions",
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
 * A relative published time ("3 days ago", "Streamed 2 hours ago") as an
 * age in minutes, for ranking channels by their newest upload. Unknown
 * shapes rank last.
 */
private fun tubePublishedAgeMinutes(text: String): Long {
    val match = Regex("""(\d+)\s+(minute|hour|day|week|month|year)""").find(text.lowercase())
        ?: return Long.MAX_VALUE
    val amount = match.groupValues[1].toLongOrNull() ?: return Long.MAX_VALUE
    val unitMinutes = when (match.groupValues[2]) {
        "minute" -> 1L
        "hour" -> 60L
        "day" -> 60L * 24
        "week" -> 60L * 24 * 7
        "month" -> 60L * 24 * 30
        else -> 60L * 24 * 365
    }
    return amount * unitMinutes
}

/** One followed channel's latest videos, with its next-page token and its own failed flag. */
internal data class TubeSubSection(
    val channel: TubeChannel,
    val videos: List<TubeVideo>,
    val continuation: String?,
    val failed: Boolean,
)

/**
 * What the Subscriptions tab keeps across a tab switch or a trip out of the
 * mode. A changed follow set reloads; the same set restores its sections
 * and scroll place.
 */
internal object TubeSubscriptionsMemory {
    var followedIds: List<String> = emptyList()
        private set
    var sections: List<TubeSubSection> = emptyList()
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(followedIds: List<String>, sections: List<TubeSubSection>, failed: Boolean) {
        this.followedIds = followedIds
        this.sections = sections
        this.failed = failed
    }

    private var epoch: Int = -1

    /**
     * A language/country switch drops the held sections; clearing the
     * followed ids too is what makes the screen load them again.
     */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        followedIds = emptyList()
        sections = emptyList()
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}
