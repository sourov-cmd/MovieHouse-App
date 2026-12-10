package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeChannelPage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubeNoteSubject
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
 *
 * Subscribe is a LOCAL follow ([TubeFollowStore]): MH Tube signs into no
 * YouTube account, so there is no YouTube-side subscription to make. The
 * followed channels are what the Subscriptions tab reads later. Note lands
 * here too (queue step 5, notes screen): the Note button under Subscribe
 * writes the viewer's own note on this channel — why they followed it, or
 * why they left — read on the Notes screen.
 *
 * Deliberately NOT here yet: in-channel search — it needs the channel
 * search browse params, which are their own piece. The page is kept in
 * [TubeChannelMemory] so leaving the channel and coming back does not
 * reload it or lose the scroll place.
 */
private enum class TubeChannelTab { VIDEOS, COMMUNITY }

private fun TubeChannelTab.label(): String = when (this) {
    TubeChannelTab.VIDEOS -> "Videos"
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
    val scope = rememberCoroutineScope()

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

    LaunchedEffect(channelId) {
        if (page == null && !failed) loadChannel()
    }

    // Where the list stood, so leaving the channel lands back on the same row.
    val listState = rememberLazyListState(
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

    val channel = page?.channel
    val topName = channel?.name?.takeIf { it.isNotBlank() }
        ?: nameHint.takeIf { it.isNotBlank() } ?: "Channel"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the channel's name while it loads.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = topName,
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            loading && page == null -> Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
            }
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

                // Tabs: Videos is the list; Community is the channel's
                // posts, on the same client (fourteenth screen).
                Row(Modifier.fillMaxWidth()) {
                    TubeChannelTab.entries.forEach { entry ->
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
                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(videos, key = { it.videoId }) { video ->
                                TubeVideoRow(video) { onOpenVideo(video.videoId, video.title) }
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

    fun put(
        channelId: String,
        page: TubeChannelPage?,
        videos: List<TubeVideo>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.channelId = channelId
        this.page = page
        this.videos = videos
        this.continuation = continuation
        this.failed = failed
    }
}
