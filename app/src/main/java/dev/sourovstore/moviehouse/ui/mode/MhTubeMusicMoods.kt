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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeMoodCategory
import dev.sourovstore.moviehouse.data.TubeMusicBrowsePage
import dev.sourovstore.moviehouse.data.TubeMusicBrowseShelf
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — MOODS & GENRES + THE MUSIC BROWSE PAGE (2026-12-12 — Music
 * PART re-audit)
 * =============================================================================
 * The Music re-audit found the named pieces all standing (home, artist,
 * album, full player, lyrics, queue, shuffle, search, background play)
 * and this door missing: Flow's Music part opens Moods & genres from its
 * explore shelf, and a mood button opens a generic browse page of shelves.
 * Both stand here now, in our own code on the step-4 client as WEB_REMIX:
 * [TubeMusicMoodsScreen] is the categories of buttons (each with the
 * stripe colour YouTube gives it), [TubeMusicBrowseScreen] is one mood's
 * page — songs play audio-only through the shared mini player with the
 * shelf as the queue, albums and artists open their pages, playlists open
 * the playlist screen.
 *
 * Deliberately NOT here: the rest of the re-audit's missing list —
 * cast — removed on the owner's 2026-12-03 order, so it is not built
 * here or anywhere; nothing pretends at it. (Radio, similar-to
 * sections, save/liked songs, artist see-all, crossfade, animated
 * artwork and the Song/Video switch landed in the shared player and
 * on the album/playlist/artist pages, so a mood page's songs and
 * collections get them there like everywhere else. A browse shelf's
 * own see-all door stands beside its heading here, opening the next
 * browse page the same way.)
 */

// ------------------------------------------------------------------ moods

internal object TubeMusicMoodsMemory {
    var categories: List<TubeMoodCategory>? = null
    var failed: Boolean = false
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    private var epoch: Int = -1

    /** A language/country switch drops the held mood buttons. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        categories = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}

@Composable
fun TubeMusicMoodsScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenMood: (browseId: String, params: String, title: String) -> Unit,
) {
    TubeMusicMoodsMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    var categories by remember { mutableStateOf(TubeMusicMoodsMemory.categories) }
    var loading by remember { mutableStateOf(categories == null && !TubeMusicMoodsMemory.failed) }
    var failed by remember { mutableStateOf(TubeMusicMoodsMemory.failed) }
    val scope = rememberCoroutineScope()

    suspend fun loadMoods() {
        loading = true
        failed = false
        val got = TubeClient.musicMoods()
        if (got != null) {
            categories = got
            TubeMusicMoodsMemory.categories = got
            TubeMusicMoodsMemory.failed = false
        } else {
            failed = true
            TubeMusicMoodsMemory.failed = true
        }
        loading = false
    }

    LaunchedEffect(Unit) {
        if (categories == null && !failed) loadMoods()
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeMusicMoodsMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeMusicMoodsMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeMusicMoodsMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeMusicMoodsMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        TubeMusicPageTopRow(title = "Moods & genres", topInset = topInset, onBack = onBack)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed -> TubeMusicError(
                    title = "Could not load moods & genres",
                    onRetry = { scope.launch { loadMoods() } },
                )
                categories.isNullOrEmpty() -> TubeMusicPlainEmpty(
                    title = "No moods or genres",
                    body = "YouTube Music sent no mood or genre buttons this time.",
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item { Spacer(Modifier.height(8.dp)) }
                    categories.orEmpty().forEach { category ->
                        if (category.title.isNotBlank()) {
                            item(key = "cat:" + category.title) {
                                TubeMusicSectionTitle(category.title)
                            }
                        }
                        items(
                            category.items.chunked(2),
                            key = { row -> "mood:" + row.joinToString("|") { it.browseId + it.title } },
                        ) { row ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            ) {
                                row.forEach { mood ->
                                    TubeMoodButton(
                                        title = mood.title,
                                        stripeColor = mood.stripeColor,
                                        modifier = Modifier.weight(1f),
                                        onOpen = {
                                            onOpenMood(mood.browseId, mood.params ?: "", mood.title)
                                        },
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                // An odd last button keeps its half width.
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

/** One mood/genre button: its stripe colour down the left, its title beside it. */
@Composable
private fun TubeMoodButton(
    title: String,
    stripeColor: Long?,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MhCard)
            .clickable { onOpen() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .fillMaxSize()
                .background(stripeColor?.let { Color(it.toInt()) } ?: MhTubeAccent),
        )
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

// ------------------------------------------------------------- browse page

internal object TubeMusicBrowseMemory {
    var key: String? = null
        private set
    var page: TubeMusicBrowsePage? = null
        private set
    var shelves: List<TubeMusicBrowseShelf> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        key: String,
        page: TubeMusicBrowsePage?,
        shelves: List<TubeMusicBrowseShelf>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.key = key
        this.page = page
        this.shelves = shelves
        this.continuation = continuation
        this.failed = failed
    }

    private var epoch: Int = -1

    /** A language/country switch drops the held browse page. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        page = null
        shelves = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}

@Composable
fun TubeMusicBrowseScreen(
    browseId: String,
    params: String = "",
    titleHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
) {
    val key = browseId + "|" + params
    TubeMusicBrowseMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val restored = TubeMusicBrowseMemory.key == key
    var page by remember(key) { mutableStateOf(if (restored) TubeMusicBrowseMemory.page else null) }
    var shelves by remember(key) {
        mutableStateOf(if (restored) TubeMusicBrowseMemory.shelves else emptyList())
    }
    var continuation by remember(key) {
        mutableStateOf(if (restored) TubeMusicBrowseMemory.continuation else null)
    }
    var loading by remember(key) { mutableStateOf(false) }
    var paging by remember(key) { mutableStateOf(false) }
    var failed by remember(key) {
        mutableStateOf(if (restored) TubeMusicBrowseMemory.failed else false)
    }
    var currentSong by remember(key) { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember(key) { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember(key) { mutableStateOf(false) }
    val audioControl = remember(key) { TubeAudioControl() }
    val scope = rememberCoroutineScope()

    suspend fun loadBrowse() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.musicBrowse(browseId, params.ifBlank { null })
        if (got != null) {
            page = got
            shelves = got.shelves
            continuation = got.continuation
        } else {
            failed = true
        }
        TubeMusicBrowseMemory.put(key, page, shelves, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading) return
        paging = true
        val next = TubeClient.musicBrowseMore(token)
        if (next != null) {
            // The next shelves can repeat rows already on screen; drop
            // those by id, and a shelf left empty does not stand.
            val haveSongs = shelves.flatMap { it.songs }.map { it.videoId }.toSet()
            val haveAlbums = shelves.flatMap { it.albums }.map { it.browseId }.toSet()
            val haveArtists = shelves.flatMap { it.artists }.map { it.channelId }.toSet()
            val havePlaylists = shelves.flatMap { it.playlists }.map { it.playlistId }.toSet()
            val fresh = next.shelves.map { shelf ->
                shelf.copy(
                    songs = shelf.songs.filterNot { it.videoId in haveSongs },
                    albums = shelf.albums.filterNot { it.browseId in haveAlbums },
                    artists = shelf.artists.filterNot { it.channelId in haveArtists },
                    playlists = shelf.playlists.filterNot { it.playlistId in havePlaylists },
                )
            }.filter {
                it.songs.isNotEmpty() || it.albums.isNotEmpty() ||
                    it.artists.isNotEmpty() || it.playlists.isNotEmpty()
            }
            shelves = shelves + fresh
            continuation = next.continuation
            TubeMusicBrowseMemory.put(key, page, shelves, continuation, failed = false)
        }
        paging = false
    }

    LaunchedEffect(key) {
        if (page == null && !failed) loadBrowse()
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubeMusicBrowseMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeMusicBrowseMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeMusicBrowseMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeMusicBrowseMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    val topTitle = page?.title?.takeIf { it.isNotBlank() }
        ?: titleHint.takeIf { it.isNotBlank() } ?: "Music"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        TubeMusicPageTopRow(title = topTitle, topInset = topInset, onBack = onBack)
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading && shelves.isEmpty() ->
                    CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed && shelves.isEmpty() -> TubeMusicError(
                    title = "Could not load this page",
                    onRetry = { scope.launch { loadBrowse() } },
                )
                shelves.isEmpty() -> TubeMusicPlainEmpty(
                    title = "Nothing here yet",
                    body = "YouTube Music sent no songs, albums or playlists for this page.",
                )
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item { Spacer(Modifier.height(8.dp)) }
                    shelves.forEachIndexed { shelfIndex, shelf ->
                        if (shelf.title.isNotBlank()) {
                            item(key = "shelf:$shelfIndex:" + shelf.title) {
                                // A door back to this very page (a
                                // continuation shelf can carry one) is
                                // no door: it would reopen this page.
                                val door = shelf.seeAll?.takeUnless {
                                    it.browseId == browseId &&
                                        (it.params ?: "") == params
                                }
                                TubeMusicSectionHeaderWithSeeAll(
                                    title = shelf.title,
                                    door = door,
                                    onOpenSeeAll = onOpenSeeAll,
                                )
                            }
                        }
                        items(shelf.songs, key = { "song:" + it.videoId }) { song ->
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
                                onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                            )
                        }
                        items(shelf.albums, key = { "album:" + it.browseId }) { album ->
                            TubeMusicBrowseRow(
                                title = album.title,
                                subtitle = album.subtitle,
                                thumbnailUrl = album.thumbnailUrl,
                                round = false,
                                onOpen = { onOpenAlbum(album.browseId, album.title) },
                            )
                        }
                        items(shelf.artists, key = { "artist:" + it.channelId }) { artist ->
                            TubeMusicBrowseRow(
                                title = artist.name,
                                subtitle = artist.subscriberText ?: "",
                                thumbnailUrl = artist.thumbnailUrl,
                                round = true,
                                onOpen = { onOpenArtist(artist.channelId, artist.name) },
                            )
                        }
                        items(shelf.playlists, key = { "playlist:" + it.playlistId }) { playlist ->
                            TubeMusicBrowseRow(
                                title = playlist.title,
                                subtitle = playlist.channelName,
                                thumbnailUrl = playlist.thumbnailUrl,
                                round = false,
                                onOpen = { onOpenPlaylist(playlist.playlistId, playlist.title) },
                            )
                        }
                    }
                    if (continuation != null) {
                        item {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (paging) {
                                    CircularProgressIndicator(
                                        color = MhTubeAccent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Button(
                                        onClick = { scope.launch { loadMore() } },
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
            }
        }

        // The shared mini player bar, pinned under the list while a song
        // is set — the Music tab's own shape.
        TubeAudioMiniPlayer(
            song = currentSong,
            onClose = { currentSong = null },
            onPlayingChanged = { isPlaying = it },
            control = audioControl,
            queueSongs = queueSongs,
            onSongChange = { currentSong = it },
            onOpenArtist = { id -> onOpenArtist(id, currentSong?.artist.orEmpty()) },
            onOpenAlbum = { id -> onOpenAlbum(id, currentSong?.album.orEmpty()) },
        )
    }
}

// ------------------------------------------------------------------- shared

/** Back + title, the artist page's top row shape. */
@Composable
private fun TubeMusicPageTopRow(title: String, topInset: Dp, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = topInset)
            .height(56.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** An answer with nothing to show, said plainly. */
@Composable
private fun TubeMusicPlainEmpty(title: String, body: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            color = MhTextSecondary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

