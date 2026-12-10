package dev.sourovstore.moviehouse.ui.mode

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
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
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeNotificationStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — SUBSCRIPTIONS TAB (owner, 2026-12-10 — queue step 5, seventh screen)
 * =============================================================================
 * The followed channels ([TubeFollowStore] — a local follow, since MH Tube
 * signs into no YouTube account) and their latest videos.
 *
 * There is no subscriptions feed for a visitor: YouTube's FEsubscriptions
 * feed needs a signed-in account, so this tab builds its feed itself — one
 * [TubeClient.channel] call per followed channel, grouped by channel, with
 * each channel's own "Show more" paging ([TubeClient.channelMore]). The
 * videos are NOT merged into one chronological list: the rows carry only a
 * relative published time ("2 days ago"), which cannot be ordered reliably,
 * so grouping is the honest shape — a merged list would pretend at an order
 * it does not have.
 *
 * The top strip lists the followed channels (avatar + name, a tap opens the
 * channel screen); avatars fill in as each channel answers, since the store
 * keeps ids and names only. A channel that does not answer keeps its section
 * with a plain error and a Retry for that channel alone; the other sections
 * still show. Unfollowing a channel on its page removes it here the next
 * time the tab opens (the follow set is Compose state, so the tab notices).
 *
 * Loading a channel's first page also notes its new uploads into
 * [TubeNotificationStore] (queue step 5, notifications screen) — the first
 * check of a channel seeds silently, later checks notify what is new.
 *
 * The tab is kept in [TubeSubscriptionsMemory] so switching tabs — or
 * leaving the mode and coming back — does not reload it or lose the scroll
 * place; a changed follow set reloads.
 */
@Composable
fun TubeSubscriptionsScreen(
    onOpenVideo: (TubeVideo) -> Unit = {},
    onOpenChannel: (TubeChannel) -> Unit = {},
) {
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
                // A first page is also the moment new uploads are noticed:
                // the store seeds a channel on its first check and notifies
                // only the videos that appear after it (queue step 5,
                // notifications screen). Paging (channelMore) never notes —
                // those are older videos, not new uploads.
                if (TubeSettingsStore.notifyUploads) {
                    TubeNotificationStore.noteVideos(page.channel, page.videos)
                }
            } else {
                // The channel did not answer: keep its section, marked
                // failed, with the stored name — the rest still shows.
                val known = stored[id]
                    ?: TubeChannel(id, "", null, null, null)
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
            // The next page can repeat the last row of the page before it;
            // drop rows already on screen by their id.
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

    // Where the list stood, so a tab switch lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (idsMatch) TubeSubscriptionsMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (idsMatch) TubeSubscriptionsMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeSubscriptionsMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeSubscriptionsMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    // The strip reads the store (ids + names, always there); the fetched
    // sections supply the avatars once each channel has answered.
    val followedChannels = TubeFollowStore.followedChannels()
    val avatars = sections.associate { it.channel.channelId to it.channel.thumbnailUrl }

    Box(
        Modifier
            .fillMaxSize()
            .background(MhBg),
        contentAlignment = Alignment.Center,
    ) {
        when {
            followedSorted.isEmpty() -> TubeSubscriptionsEmpty()
            loading && sections.isEmpty() -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
            failedAll -> TubeSubscriptionsError(onRetry = { scope.launch { loadAll(followedSorted) } })
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
            ) {
                // The followed channels: avatar + name, a tap opens the channel.
                item(key = "strip") {
                    LazyRow(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 4.dp),
                    ) {
                        item { Spacer(Modifier.width(12.dp)) }
                        items(followedChannels, key = { it.channelId }) { channel ->
                            TubeSubStripItem(
                                channel = channel,
                                avatarUrl = avatars[channel.channelId],
                                onOpen = { onOpenChannel(channel) },
                            )
                        }
                        item { Spacer(Modifier.width(12.dp)) }
                    }
                }
                sections.forEach { section ->
                    val id = section.channel.channelId
                    item(key = "h:$id") {
                        TubeSubSectionHeader(section.channel) { onOpenChannel(section.channel) }
                    }
                    when {
                        section.failed -> item(key = "e:$id") {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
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
                                        onClick = { scope.launch { reloadChannel(id) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                    ) {
                                        Text("Retry", color = MhTextPrimary, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        section.videos.isEmpty() -> item(key = "n:$id") {
                            Text(
                                text = "No videos from this channel yet.",
                                color = MhTextSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        else -> items(
                            section.videos,
                            key = { video -> "v:$id:${video.videoId}" },
                        ) { video ->
                            TubeVideoRow(video) { onOpenVideo(video) }
                        }
                    }
                    if (section.continuation != null && !section.failed) {
                        item(key = "m:$id") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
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
                                        onClick = { scope.launch { loadMore(section) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                    ) {
                                        Text("Show more", color = MhTextPrimary, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}

/** One followed channel in the top strip: round avatar (or its initial), name below. */
@Composable
private fun TubeSubStripItem(channel: TubeChannel, avatarUrl: String?, onOpen: () -> Unit) {
    Column(
        Modifier
            .width(64.dp)
            .clickable { onOpen() }
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = channel.name.firstOrNull()?.uppercase() ?: "?",
                    color = MhTextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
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
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!channel.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.thumbnailUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = channel.name.firstOrNull()?.uppercase() ?: "?",
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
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

/** No followed channels yet: plain words, and where to follow one. */
@Composable
private fun TubeSubscriptionsEmpty() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No subscriptions yet",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Channels you follow will appear here. Open a channel and tap Subscribe to follow it.",
            color = MhTextSecondary,
            fontSize = 14.sp,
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

/** One followed channel's latest videos, with its next-page token and its own failed flag. */
internal data class TubeSubSection(
    val channel: TubeChannel,
    val videos: List<TubeVideo>,
    val continuation: String?,
    val failed: Boolean,
)

/**
 * What the Subscriptions tab keeps across a tab switch or a trip out of the
 * mode — the same screen-level-memory shape as the Home feed, because this
 * app has no DI graph. A changed follow set is a different list, so it
 * reloads; the same set restores its sections and scroll place.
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
}
