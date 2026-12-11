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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeCommunityPost
import dev.sourovstore.moviehouse.data.TubeExploreTab
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeMusicHome
import dev.sourovstore.moviehouse.data.TubeMusicShelf
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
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
 * Deliberately NOT here yet: a shelf's "see all" grid (the answer's
 * moreParams open a paginated grid of their own — that lands with the
 * watch refinements).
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
    val continuation: String? = null,
    val tabs: List<TubeExploreTab> = emptyList(),
    val failed: Boolean = false,
)

internal object TubeCategoriesMemory {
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
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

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
    ) {
        explorePages = explorePages + (category to TubeExploreCache(items, posts, continuation, tabs, failed))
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
) {
    var selected by remember { mutableStateOf(TubeCategoriesMemory.selected) }
    val scope = rememberCoroutineScope()

    // --- the selected destination's page, restored from memory ----------
    val exploreCache = TubeCategoriesMemory.explorePages[selected]
    var items by remember(selected) { mutableStateOf(exploreCache?.items ?: emptyList()) }
    var posts by remember(selected) { mutableStateOf(exploreCache?.posts ?: emptyList()) }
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

    suspend fun loadExplore(browseId: String, params: String?) {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.exploreDestination(browseId, params)
        if (got != null) {
            items = got.items
            posts = got.posts
            continuation = got.continuation
            tabs = got.tabs
        } else {
            failed = true
        }
        TubeCategoriesMemory.putExplore(selected, items, continuation, tabs, failed, posts)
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
            TubeCategoriesMemory.putExplore(selected, items, continuation, tabs, failed = false, posts = posts)
        }
        paging = false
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

    // Where the list stood, so leaving the screen lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeCategoriesMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeCategoriesMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeCategoriesMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeCategoriesMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger, on a video destination only — the
    // Music charts page with a Load more button instead.
    LaunchedEffect(listState, items.size, posts.size, selected) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            val rows = items.size + posts.size
            if (selected != TubeCategory.MUSIC && rows > 0 && last >= rows - 3) {
                loadMoreExplore()
            }
        }
    }
    // A new destination starts at the top — the list is shared, so the old
    // scroll place would otherwise carry over into the new rows. Only on a
    // change, never on the first composition: returning to the screen must
    // land back on the remembered row, not the top.
    var previousSelected by remember { mutableStateOf<TubeCategory?>(null) }
    LaunchedEffect(selected) {
        if (previousSelected != null && previousSelected != selected) {
            listState.scrollToItem(0)
        }
        previousSelected = selected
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
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = "Categories",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // The destinations: one pill each, the picked one in the Tube blue.
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            items(TubeCategory.entries, key = { it.name }) { category ->
                val picked = selected == category
                Box(
                    Modifier
                        .padding(start = 12.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (picked) MhTubeAccent else MhCard)
                        .clickable { selected = category }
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

        val isMusic = selected == TubeCategory.MUSIC
        val isEmpty = if (isMusic) musicShelves.isEmpty() else items.isEmpty() && posts.isEmpty()
        val isLoading = if (isMusic) musicLoading else loading
        val isFailed = if (isMusic) musicFailed else failed
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading && isEmpty -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                isFailed && isEmpty -> TubeCategoriesError(
                    onRetry = {
                        scope.launch {
                            if (isMusic) loadMusic() else loadExplore(selected.browseId, selected.params)
                        }
                    },
                )
                isEmpty -> TubeCategoriesEmpty(selected)
                isMusic -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    musicShelves.forEach { shelf ->
                        item(key = "shelf:${shelf.title}:${shelf.songs.firstOrNull()?.videoId}") {
                            Text(
                                text = shelf.title,
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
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
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // The destination's own sub-tabs (News): the answer
                    // marks the selected one; a tap re-browses with that
                    // tab's browse id and params.
                    if (tabs.size > 1) {
                        item {
                            LazyRow(modifier = Modifier.fillMaxWidth()) {
                                items(tabs, key = { it.title }) { tab ->
                                    val picked = tab.selected
                                    Box(
                                        Modifier
                                            .padding(start = 12.dp, top = 4.dp, bottom = 8.dp)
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
                                item { Spacer(Modifier.width(12.dp)) }
                            }
                        }
                    }
                    items(items, key = { it.key() }) { item ->
                        when (item) {
                            is TubeFeedItem.Video -> TubeVideoRow(
                                item.video,
                                onOpenChannel = { onOpenChannel(it.channelId, it.name) },
                            ) {
                                onOpenVideo(item.video.videoId, item.video.title)
                            }
                            is TubeFeedItem.Channel -> TubeChannelRow(item.channel) {
                                onOpenChannel(item.channel.channelId, item.channel.name)
                            }
                            is TubeFeedItem.Playlist -> TubePlaylistRow(item.playlist) {
                                onOpenPlaylist(item.playlist.playlistId, item.playlist.title)
                            }
                        }
                    }
                    if (posts.isNotEmpty()) {
                        item(key = "posts-heading") {
                            Text(
                                text = "Community posts",
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(posts, key = { "post:" + it.id }) { post ->
                            TubePostCard(
                                post = post,
                                onOpenPost = { onOpenPost(post.id) },
                                onOpenVideo = onOpenVideo,
                                onOpenPlaylist = onOpenPlaylist,
                                onOpenChannel = onOpenChannel,
                            )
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
            )
        }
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
