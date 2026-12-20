package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material3.Icon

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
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
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubePlaylistPage
import dev.sourovstore.moviehouse.data.TubePlaylistQueue
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.download.TubeCollectionDownloads
import dev.sourovstore.moviehouse.download.TubeCollectionRef
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — PLAYLIST SCREEN (owner, 2026-12-10 — queue step 5, fifth screen)
 * =============================================================================
 * One playlist on the step-4 client: the header ([TubeClient.playlist] —
 * title, owner, video count, cover from the first video's thumbnail) and
 * its videos, numbered, paged by the browse continuation
 * ([TubeClient.playlistMore]) as the finger nears the end, de-duplicated
 * by id. A video row opens the watch page; Back returns to where the
 * playlist was opened from — a Home feed row or a search row.
 *
 * Playing in order (2026-12-11, playlists parity gap): "Play all" — and
 * any row tap — starts the playlist queue ([TubePlaylistQueueMemory]):
 * the watch page then moves to the next row when a video ends, Next and
 * Previous walk the list, and a list longer than the pages loaded here
 * keeps paging from the watch page as the end nears, so the whole list
 * plays, not just its first page.
 *
 * A playlist is NOT a local list: MH Tube signs into no YouTube account,
 * so there is no "create playlist" here — the viewer's own lists live
 * in the Library tab. "Save playlist" (Music save) keeps this page's
 * door in this phone's saved collections, reopened from the Music and
 * Library tabs. The page is kept in [TubePlaylistMemory] so leaving
 * the playlist and coming back does not reload it or lose the place.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubePlaylistScreen(
    playlistId: String,
    titleHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
) {
    TubePlaylistMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val restored = TubePlaylistMemory.playlistId == playlistId
    var page by remember(playlistId) { mutableStateOf(if (restored) TubePlaylistMemory.page else null) }
    var videos by remember(playlistId) { mutableStateOf(if (restored) TubePlaylistMemory.videos else emptyList()) }
    var continuation by remember(playlistId) { mutableStateOf(if (restored) TubePlaylistMemory.continuation else null) }
    var loading by remember(playlistId) { mutableStateOf(false) }
    var paging by remember(playlistId) { mutableStateOf(false) }
    var failed by remember(playlistId) { mutableStateOf(if (restored) TubePlaylistMemory.failed else false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmDownloadAll by remember(playlistId) { mutableStateOf(false) }

    suspend fun loadPlaylist() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.playlist(playlistId)
        if (got != null) {
            page = got
            videos = got.videos
            continuation = got.continuation
        } else {
            failed = true
        }
        TubePlaylistMemory.put(playlistId, page, videos, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || videos.isEmpty()) return
        paging = true
        val feed = TubeClient.playlistMore(token)
        if (feed != null) {
            // The next page can repeat the last row of the page before it;
            // drop rows already on screen by their id.
            val have = videos.map { it.videoId }.toSet()
            val fresh = feed.items.filterIsInstance<TubeFeedItem.Video>().map { it.video }
                .filterNot { it.videoId in have }
            videos = videos + fresh
            continuation = feed.continuation
            TubePlaylistMemory.put(playlistId, page, videos, continuation, failed = false)
        }
        paging = false
    }

    LaunchedEffect(playlistId) {
        if (page == null && !failed) loadPlaylist()
    }

    // Where the list stood, so leaving the playlist lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubePlaylistMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubePlaylistMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubePlaylistMemory.scrollIndex = listState.firstVisibleItemIndex
        TubePlaylistMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger.
    LaunchedEffect(listState, videos.size) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (videos.isNotEmpty() && last >= videos.size - 4) loadMore()
        }
    }

    val playlist = page?.playlist
    val topName = playlist?.title?.takeIf { it.isNotBlank() }
        ?: titleHint.takeIf { it.isNotBlank() } ?: "Playlist"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the playlist's name while it loads.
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
                TubePlaylistError(onRetry = { scope.launch { loadPlaylist() } })
            }
            playlist != null -> {
                // Header: cover (the first video's thumbnail — the header
                // carries no thumbnail of its own), title, owner, count.
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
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
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = playlist.title,
                        color = MhTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val byline = listOfNotNull(
                        playlist.channelName.takeIf { it.isNotBlank() },
                        playlist.videoCountText,
                    ).joinToString(" • ")
                    if (byline.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(byline, color = MhTextSecondary, fontSize = 13.sp, maxLines = 1)
                    }
                    // Save this playlist to this phone's collections
                    // (Music save): the cover falls back to the first
                    // video's poster, like the header above.
                    TubeSaveCollectionButton(
                        kind = TubeSavedCollectionKind.PLAYLIST,
                        id = playlistId,
                        title = playlist.title,
                        subtitle = playlist.channelName,
                        thumbnailUrl = playlist.thumbnailUrl
                            ?: videos.firstOrNull()?.thumbnailUrl,
                    )
                    if (videos.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TubePlayAllButton(onClick = {
                                val first = videos.first()
                                TubePlaylistQueueMemory.start(
                                    TubePlaylistQueue.start(topName, videos),
                                    remotePlaylistId = playlistId,
                                    continuation = continuation,
                                )
                                onOpenVideo(first.videoId, first.title)
                            })
                            Spacer(Modifier.width(4.dp))
                            // Download all (Flow's header mark): a ring
                            // while the batch runs, the done mark once
                            // every listed video stands downloaded.
                            val batch = TubeCollectionDownloads.batchFor(playlistId)
                            val running = batch != null && !batch.finished
                            IconButton(
                                onClick = { confirmDownloadAll = true },
                                enabled = !running,
                            ) {
                                if (running && batch != null) {
                                    CircularProgressIndicator(
                                        progress = { batch.fraction },
                                        color = MhTubeAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(28.dp),
                                    )
                                } else {
                                    val done = remember(videos, batch) {
                                        TubeCollectionDownloads.allPresent(context, videos)
                                    }
                                    Icon(
                                        if (done) Icons.Outlined.DownloadDone
                                        else Icons.Outlined.Download,
                                        contentDescription =
                                            if (done) "Downloaded" else "Download all",
                                        tint = MhTextPrimary,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (confirmDownloadAll) {
                        AlertDialog(
                            onDismissRequest = { confirmDownloadAll = false },
                            title = { Text("Download all") },
                            text = {
                                Text(
                                    if (videos.size == 1)
                                        "Download 1 video? This may use significant storage."
                                    else
                                        "Download all ${videos.size} videos? " +
                                            "This may use significant storage.",
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmDownloadAll = false
                                    TubeCollectionDownloads.queueAll(
                                        context,
                                        TubeCollectionRef(
                                            id = playlistId,
                                            title = topName,
                                            total = videos.size,
                                        ),
                                        videos,
                                    )
                                }) { Text("Download") }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmDownloadAll = false }) {
                                    Text("Cancel")
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        videos.isEmpty() -> TubePlaylistNoVideos()
                        else -> LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(videos, key = { _, it -> it.videoId }) { index, video ->
                                TubePlaylistVideoRow(index + 1, video, onOpen = {
                                    TubePlaylistQueueMemory.start(
                                        TubePlaylistQueue.start(topName, videos),
                                        remotePlaylistId = playlistId,
                                        continuation = continuation,
                                    )
                                    onOpenVideo(video.videoId, video.title)
                                })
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
}

/** One numbered row of the playlist: the number, a small thumbnail, title and meta.
 * Shared with the local playlist screen ([TubeLocalPlaylistScreen]), which
 * passes [onRemove] so a row's X takes that video out of the local list. */
@Composable
internal fun TubePlaylistVideoRow(
    number: Int,
    video: TubeVideo,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)? = null,
    current: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (current) MhCard else Color.Transparent)
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = number.toString(),
            color = MhTextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(28.dp),
        )
        Box(
            Modifier
                .width(120.dp)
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
            if (!video.durationText.isNullOrBlank()) {
                Text(
                    text = video.durationText.orEmpty(),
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
                text = rememberTubeDisplayTitle(video),
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                video.channelName.takeIf { it.isNotBlank() },
                video.viewCountText,
                video.publishedText,
            ).joinToString(" • ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    meta,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The playlist call failed (no network, or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubePlaylistError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load this playlist",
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

/** The playlist answered but brought no videos: plain words, no pretence. */
@Composable
private fun TubePlaylistNoVideos() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "No videos in this playlist",
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "YouTube's answer for this playlist brought no videos.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * What the playlist screen keeps across leaving and coming back — the same
 * screen-level-memory shape as the Home feed, because this app has no DI
 * graph and one playlist is open at a time. A different playlist clears it.
 */
internal object TubePlaylistMemory {
    var playlistId: String? = null
        private set
    var page: TubePlaylistPage? = null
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
        playlistId: String,
        page: TubePlaylistPage?,
        videos: List<TubeVideo>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.playlistId = playlistId
        this.page = page
        this.videos = videos
        this.continuation = continuation
        this.failed = failed
    }

    private var epoch: Int = -1

    /** A language/country switch drops the held playlist page. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        page = null
        videos = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}

/** "Play all": the whole list in order, from its first video. Shared with
 * the local playlist screen, which starts the same queue. */
@Composable
internal fun TubePlayAllButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
    ) {
        Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("Play all", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/**
 * The playlist queue the watch page is playing through — the same
 * screen-level-memory shape as the other Tube memories, because this
 * app has no DI graph and one queue plays at a time. It is Compose
 * state so the watch page redraws when a fetched page grows it.
 *
 * [remotePlaylistId]/[continuation] are set only for a YouTube playlist
 * whose later pages are not loaded yet: the watch page fetches them as
 * the queue's end nears. A local list is already whole, so both stay
 * null. Opening a related video clears the queue (the viewer left the
 * list's order); starting another playlist replaces it.
 */
internal object TubePlaylistQueueMemory {
    var queue: TubePlaylistQueue? by mutableStateOf(null)
        private set
    var remotePlaylistId: String? = null
        private set
    var continuation: String? = null
        private set

    /** Flow's queue shuffle: while it stands, [queue] holds the mixed
     * order (the playing video first when it was switched on) and the
     * list's own order is kept aside so switching it off restores it. */
    var shuffled: Boolean by mutableStateOf(false)
        private set

    /** Flow's repeat-all: at the list's true end, play wraps to its
     * first row instead of stopping (never while more pages wait). */
    var repeatAll: Boolean by mutableStateOf(false)
        private set

    private var originalVideos: List<TubeVideo> = emptyList()

    fun start(
        queue: TubePlaylistQueue?,
        remotePlaylistId: String?,
        continuation: String?,
    ) {
        this.queue = queue
        this.remotePlaylistId = remotePlaylistId
        this.continuation = continuation
        shuffled = false
        repeatAll = false
        originalVideos = queue?.videos ?: emptyList()
    }

    /** Shuffle on: the playing video stands first, the rest mixed
     * (Flow's shuffleFromCurrent). Off: the list's own order returns,
     * rows removed meanwhile staying removed. */
    fun setShuffle(currentVideoId: String, enabled: Boolean) {
        val standing = queue ?: return
        if (shuffled == enabled || standing.videos.isEmpty()) return
        if (enabled) {
            originalVideos = standing.videos
            val current = standing.videos
                .firstOrNull { it.videoId == currentVideoId }
            val rest = standing.videos
                .filterNot { it.videoId == currentVideoId }
                .shuffled()
            queue = standing.copy(
                videos = if (current != null) {
                    listOf(current) + rest
                } else {
                    rest
                },
            )
        } else {
            val present = standing.videos.map { it.videoId }.toSet()
            val restored = originalVideos
                .filter { it.videoId in present }
            val known = restored.map { it.videoId }.toSet()
            queue = standing.copy(
                videos = restored + standing.videos
                    .filterNot { it.videoId in known },
            )
        }
        shuffled = enabled
    }

    fun updateRepeatAll(enabled: Boolean) {
        repeatAll = enabled
    }

    /** One row moves to a new place (Flow's queue sheet drag and
     * its move up/down actions). While not shuffled the list's own
     * order follows the move, so a later shuffle-off keeps it. */
    fun move(fromIndex: Int, toIndex: Int) {
        val standing = queue ?: return
        if (fromIndex !in standing.videos.indices ||
            toIndex !in standing.videos.indices ||
            fromIndex == toIndex
        ) {
            return
        }
        val moved = standing.videos.toMutableList()
        moved.add(toIndex, moved.removeAt(fromIndex))
        queue = standing.copy(videos = moved)
        if (!shuffled) originalVideos = moved
    }

    /** A removed row comes back where it stood (Flow's Undo). */
    fun restore(video: TubeVideo, index: Int) {
        val standing = queue ?: return
        if (standing.videos.any { it.videoId == video.videoId }) return
        val restored = standing.videos.toMutableList()
        restored.add(index.coerceIn(0, restored.size), video)
        queue = standing.copy(videos = restored)
        if (!shuffled) {
            originalVideos = restored
        } else if (originalVideos.none { it.videoId == video.videoId }) {
            originalVideos = originalVideos + video
        }
    }

    /** One row leaves the queue (Flow's queue sheet); the playing
     * row is never offered, so the page on screen keeps its place. */
    fun remove(videoId: String) {
        val standing = queue ?: return
        originalVideos = originalVideos
            .filterNot { it.videoId == videoId }
        val kept = standing.videos.filterNot { it.videoId == videoId }
        if (kept.size != standing.videos.size) {
            queue = if (kept.isEmpty()) {
                null
            } else {
                standing.copy(videos = kept)
            }
        }
    }

    /**
     * A fetched page joins the queue; the token moves to the next
     * page. While shuffled the fresh rows are mixed into what is
     * still to play, keeping the row right after the playing one in
     * its place (Flow's mixIn); the list's own order grows behind.
     */
    fun extend(
        more: List<TubeVideo>,
        continuation: String?,
        currentVideoId: String? = null,
    ) {
        val standing = queue
        if (standing != null) {
            val have = standing.videos.map { it.videoId }.toSet()
            val fresh = more.filterNot { it.videoId in have }
                .distinctBy { it.videoId }
            if (fresh.isNotEmpty()) {
                originalVideos = originalVideos + fresh.filterNot {
                    original -> originalVideos.any {
                        it.videoId == original.videoId
                    }
                }
                queue = if (shuffled) {
                    val mixed = standing.videos.toMutableList()
                    val currentIndex = mixed.indexOfFirst {
                        it.videoId == currentVideoId
                    }
                    val firstSlot = (currentIndex + 2)
                        .coerceIn(0, mixed.size)
                    fresh.forEach { video ->
                        mixed.add(
                            kotlin.random.Random.nextInt(
                                firstSlot, mixed.size + 1,
                            ),
                            video,
                        )
                    }
                    standing.copy(videos = mixed)
                } else {
                    standing.copy(videos = standing.videos + fresh)
                }
            }
        }
        this.continuation = continuation
    }

    fun clear() {
        queue = null
        remotePlaylistId = null
        continuation = null
        shuffled = false
        repeatAll = false
        originalVideos = emptyList()
    }
}
