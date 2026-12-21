package dev.sourovstore.moviehouse.ui.mode
import android.os.Handler
import android.os.Looper
import android.widget.Toast

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeMusicQueueEdit
import dev.sourovstore.moviehouse.data.TubeMusicAlbumCard
import dev.sourovstore.moviehouse.data.TubeMusicAlbumPage
import dev.sourovstore.moviehouse.data.TubeMusicArtistPage
import dev.sourovstore.moviehouse.data.TubeMusicBrowseShelf
import dev.sourovstore.moviehouse.data.TubeMusicRadio
import dev.sourovstore.moviehouse.data.TubeSavedCollection
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.download.TubeCollectionDownloads
import dev.sourovstore.moviehouse.download.TubeCollectionRef
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.launch

/**
 * MH TUBE — ARTIST AND ALBUM PAGES (owner, 2026-12-10 — queue step 5,
 * eleventh screen)
 * =============================================================================
 * The rest of the feature map's Music part, on the step-4 client as
 * WEB_REMIX: an artist's page ([TubeMusicArtistScreen] — header, Top songs,
 * Albums, and a See all door on every shelf whose answer published one,
 * opening the generic Music browse page) and an album's page
 * ([TubeMusicAlbumScreen] — header, the songs
 * in track order), each followed by the similar-to shelves its own answer
 * published ("Fans might also like" / "You might also like", under their
 * own titles; none is invented when the answer sent none). They open from
 * the artist and album names in a song row
 * ([TubeMusicSongRow]), when the row carries their browse ids — a name
 * with no id is just text and opens nothing.
 *
 * A song tap plays AUDIO ONLY through the shared mini player
 * ([TubeAudioMiniPlayer]) — the same player call and best-audio stream as
 * the Music tab, no picture ever. Leaving the page stops the song.
 *
 * Deliberately NOT here yet: lyrics (get_transcript), the queue (a song
 * ends and stops — nothing plays next on its own), and seeking inside the
 * mini player. The artist page's "Load more" appends songs only — an
 * album card in a later shelf is dropped, not shown as a song (see
 * [TubeClient.musicArtistMore]).
 */

// ------------------------------------------------------------------ artist

internal object TubeMusicArtistMemory {
    var browseId: String? = null
        private set
    var page: TubeMusicArtistPage? = null
        private set
    var songs: List<TubeSong> = emptyList()
        private set
    var albums: List<TubeMusicAlbumCard> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        browseId: String,
        page: TubeMusicArtistPage?,
        songs: List<TubeSong>,
        albums: List<TubeMusicAlbumCard>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.browseId = browseId
        this.page = page
        this.songs = songs
        this.albums = albums
        this.continuation = continuation
        this.failed = failed
    }

    private var epoch: Int = -1

    /** A language/country switch drops the held artist page. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        page = null
        songs = emptyList()
        albums = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}

@Composable
fun TubeMusicArtistScreen(
    browseId: String,
    nameHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit,
) {
    TubeMusicArtistMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val restored = TubeMusicArtistMemory.browseId == browseId
    var page by remember(browseId) { mutableStateOf(if (restored) TubeMusicArtistMemory.page else null) }
    var songs by remember(browseId) { mutableStateOf(if (restored) TubeMusicArtistMemory.songs else emptyList()) }
    var albums by remember(browseId) { mutableStateOf(if (restored) TubeMusicArtistMemory.albums else emptyList()) }
    var continuation by remember(browseId) { mutableStateOf(if (restored) TubeMusicArtistMemory.continuation else null) }
    var loading by remember(browseId) { mutableStateOf(false) }
    var paging by remember(browseId) { mutableStateOf(false) }
    var failed by remember(browseId) { mutableStateOf(if (restored) TubeMusicArtistMemory.failed else false) }
    var currentSong by remember(browseId) { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember(browseId) { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember(browseId) { mutableStateOf(false) }
    val audioControl = remember(browseId) { TubeAudioControl() }
    val scope = rememberCoroutineScope()
    // The album/playlist whose long-press menu stands (Flow's
    // collection quick actions on the artist page too).
    var collectionMenu by remember(browseId) {
        mutableStateOf<TubeSavedCollection?>(null)
    }
    val startSongRadio: (TubeSong) -> Unit = { song ->
        queueSongs = listOf(song)
        currentSong = song
        scope.launch {
            val fetched = TubeClient.musicRadio(song.videoId)?.songs.orEmpty()
            if (currentSong?.videoId == song.videoId && fetched.isNotEmpty()) {
                queueSongs = TubeMusicRadio.start(song, fetched)
            }
        }
    }

    suspend fun loadArtist() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.musicArtist(browseId)
        if (got != null) {
            page = got
            songs = got.songs
            albums = got.albums
            continuation = got.continuation
        } else {
            failed = true
        }
        TubeMusicArtistMemory.put(browseId, page, songs, albums, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || songs.isEmpty()) return
        paging = true
        val next = TubeClient.musicArtistMore(token)
        if (next != null) {
            // The next shelves can repeat the last songs of the page before
            // it; drop songs already on screen by their id.
            val have = songs.map { it.videoId }.toSet()
            val fresh = next.shelves.flatMap { it.songs }.filterNot { it.videoId in have }
            songs = songs + fresh
            continuation = next.continuation
            TubeMusicArtistMemory.put(browseId, page, songs, albums, continuation, failed = false)
        }
        paging = false
    }

    LaunchedEffect(browseId) {
        if (page == null && !failed) loadArtist()
    }

    // Where the list stood, so leaving the artist lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubeMusicArtistMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeMusicArtistMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeMusicArtistMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeMusicArtistMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    val artist = page?.artist
    val topName = artist?.name?.takeIf { it.isNotBlank() }
        ?: nameHint.takeIf { it.isNotBlank() } ?: "Artist"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the artist's name while it loads.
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

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading && page == null -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed && page == null -> TubeMusicPageError(
                    title = "Could not load this artist",
                    onRetry = { scope.launch { loadArtist() } },
                )
                artist != null -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Header: avatar, name, subscribers.
                    item {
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
                                if (!artist.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = artist.thumbnailUrl,
                                        contentDescription = artist.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = artist.name,
                                    color = MhTextPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subsText = artist.subscriberText
                                if (!subsText.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(subsText, color = MhTextSecondary, fontSize = 13.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                    // The shelves' see-all doors: the Songs and Albums
                    // doors sit beside their headings below; every other
                    // door (Singles, Videos, a similar shelf's…) stands
                    // as a row after the similar shelves. A door whose
                    // section is not on screen stays a row, never lost.
                    val seeAllDoors = page?.seeAll.orEmpty()
                    val songsDoor = if (songs.isEmpty()) null else seeAllDoors.firstOrNull {
                        it.title.contains("song", ignoreCase = true)
                    }
                    val albumsDoor = if (albums.isEmpty()) null else seeAllDoors.firstOrNull {
                        it.title.contains("album", ignoreCase = true)
                    }
                    val restDoors = seeAllDoors.filter { it !== songsDoor && it !== albumsDoor }
                    if (songs.isNotEmpty()) {
                        item {
                            TubeMusicSectionHeaderWithSeeAll(
                                title = "Top songs",
                                door = songsDoor,
                                onOpenSeeAll = onOpenSeeAll,
                            )
                        }
                        items(songs, key = { it.videoId }) { song ->
                            TubeMusicSongRow(
                                song = song,
                                playing = currentSong?.videoId == song.videoId && isPlaying,
                                onOpen = {
                                    if (currentSong?.videoId == song.videoId) {
                                        audioControl.togglePlay?.invoke()
                                    } else {
                                        queueSongs = songs
                                        currentSong = song
                                    }
                                },
                                onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                            )
                        }
                    }
                    if (albums.isNotEmpty()) {
                        item {
                            TubeMusicSectionHeaderWithSeeAll(
                                title = "Albums",
                                door = albumsDoor,
                                onOpenSeeAll = onOpenSeeAll,
                            )
                        }
                        item {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                            ) {
                                items(albums, key = { it.browseId }) { album ->
                                    TubeMusicAlbumCardView(
                                        album = album,
                                        onOpen = { onOpenAlbum(album.browseId, album.title) },
                                        onLongPress = {
                                            collectionMenu = TubeSavedCollection(
                                                kind = TubeSavedCollectionKind.ALBUM,
                                                id = album.browseId,
                                                title = album.title,
                                                subtitle = album.subtitle,
                                                thumbnailUrl = album.thumbnailUrl,
                                                savedAt = 0L,
                                            )
                                        },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                    tubeMusicSimilarShelves(
                        shelves = page?.similar.orEmpty(),
                        currentSongId = currentSong?.videoId,
                        isPlaying = isPlaying,
                        onSong = { song, shelfSongs ->
                            if (currentSong?.videoId == song.videoId) {
                                audioControl.togglePlay?.invoke()
                            } else {
                                queueSongs = shelfSongs
                                currentSong = song
                            }
                        },
                        onOpenArtist = onOpenArtist,
                        onOpenAlbum = onOpenAlbum,
                        onOpenPlaylist = onOpenPlaylist,
                        onCollectionMenu = { collectionMenu = it },
                    )
                    if (restDoors.isNotEmpty()) {
                        item {
                            Text(
                                text = "More from this artist",
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        items(restDoors, key = { "seeall:" + it.browseId + ":" + (it.params ?: "") }) { door ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenSeeAll(door.browseId, door.params, door.title)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = door.title,
                                    color = MhTextPrimary,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "See all",
                                    color = MhTubeAccent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (songs.isEmpty() && albums.isEmpty() &&
                        page?.similar.isNullOrEmpty() && seeAllDoors.isEmpty()
                    ) {
                        item {
                            Text(
                                text = "No songs or albums found for this artist",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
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
                else -> {
                    Text(
                        text = "No artist found",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
            }
        }

        // The mini player bar, pinned under the list while a song is set.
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
    collectionMenu?.let { target ->
        TubeMusicCollectionMenuSheet(
            target = target,
            onDismiss = { collectionMenu = null },
            onPlay = { songs, shuffle ->
                if (songs.isNotEmpty()) {
                    queueSongs = if (shuffle) songs.shuffled() else songs
                    currentSong = queueSongs.first()
                }
            },
            onStartRadio = startSongRadio,
            onOpen = {
                if (target.kind == TubeSavedCollectionKind.ALBUM) {
                    onOpenAlbum(target.id, target.title)
                } else {
                    onOpenPlaylist(target.id, target.title)
                }
            },
        )
    }
}

/** One album card: square poster, title, subtitle — a tap opens the album,
 *  a long press opens its collection menu (Flow). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TubeMusicAlbumCardView(
    album: TubeMusicAlbumCard,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .width(140.dp)
            .combinedClickable(
                onClick = { onOpen() },
                onLongClick = onLongPress,
            ),
    ) {
        Box(
            Modifier
                .size(140.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            if (!album.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = album.thumbnailUrl,
                    contentDescription = album.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = album.title,
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (album.subtitle.isNotBlank()) {
            Text(
                text = album.subtitle,
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ------------------------------------------------------------------- album

internal object TubeMusicAlbumMemory {
    var browseId: String? = null
        private set
    var page: TubeMusicAlbumPage? = null
        private set
    var songs: List<TubeSong> = emptyList()
        private set
    var continuation: String? = null
        private set
    var failed: Boolean = false
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(
        browseId: String,
        page: TubeMusicAlbumPage?,
        songs: List<TubeSong>,
        continuation: String?,
        failed: Boolean,
    ) {
        this.browseId = browseId
        this.page = page
        this.songs = songs
        this.continuation = continuation
        this.failed = failed
    }

    private var epoch: Int = -1

    /** A language/country switch drops the held album page. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        page = null
        songs = emptyList()
        continuation = null
        failed = false
        scrollIndex = 0
        scrollOffset = 0
    }
}

@Composable
fun TubeMusicAlbumScreen(
    browseId: String,
    titleHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
) {
    TubeMusicAlbumMemory.clearIfStale(TubeSettingsStore.contentEpoch)
    val restored = TubeMusicAlbumMemory.browseId == browseId
    var page by remember(browseId) { mutableStateOf(if (restored) TubeMusicAlbumMemory.page else null) }
    var songs by remember(browseId) { mutableStateOf(if (restored) TubeMusicAlbumMemory.songs else emptyList()) }
    var continuation by remember(browseId) { mutableStateOf(if (restored) TubeMusicAlbumMemory.continuation else null) }
    var loading by remember(browseId) { mutableStateOf(false) }
    var paging by remember(browseId) { mutableStateOf(false) }
    var failed by remember(browseId) { mutableStateOf(if (restored) TubeMusicAlbumMemory.failed else false) }
    var currentSong by remember(browseId) { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember(browseId) { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember(browseId) { mutableStateOf(false) }
    // Flow's select mode: null = not selecting, else the picked ids.
    var selectedIds by remember(browseId) {
        mutableStateOf<Set<String>?>(null)
    }
    // The picked songs standing in the Add to playlist sheet.
    var savePicked by remember(browseId) {
        mutableStateOf<List<TubeSong>?>(null)
    }
    val audioControl = remember(browseId) { TubeAudioControl() }
    val scope = rememberCoroutineScope()
    // The album/playlist whose long-press menu stands on a similar
    // shelf (Flow's collection quick actions on the album page too).
    var collectionMenu by remember(browseId) {
        mutableStateOf<TubeSavedCollection?>(null)
    }
    val startSongRadio: (TubeSong) -> Unit = { song ->
        queueSongs = listOf(song)
        currentSong = song
        scope.launch {
            val fetched = TubeClient.musicRadio(song.videoId)?.songs.orEmpty()
            if (currentSong?.videoId == song.videoId && fetched.isNotEmpty()) {
                queueSongs = TubeMusicRadio.start(song, fetched)
            }
        }
    }
    BackHandler(enabled = selectedIds != null) { selectedIds = null }

    suspend fun loadAlbum() {
        if (loading) return
        loading = true
        failed = false
        val got = TubeClient.musicAlbum(browseId)
        if (got != null) {
            page = got
            songs = got.songs
            continuation = got.continuation
        } else {
            failed = true
        }
        TubeMusicAlbumMemory.put(browseId, page, songs, continuation, failed)
        loading = false
    }

    suspend fun loadMore() {
        val token = continuation ?: return
        if (paging || loading || songs.isEmpty()) return
        paging = true
        val (freshSongs, nextToken) = TubeClient.musicAlbumMore(token)
        if (freshSongs.isNotEmpty()) {
            // The next page can repeat the last songs of the page before it;
            // drop songs already on screen by their id.
            val have = songs.map { it.videoId }.toSet()
            songs = songs + freshSongs.filterNot { it.videoId in have }
            continuation = nextToken
            TubeMusicAlbumMemory.put(browseId, page, songs, continuation, failed = false)
        } else {
            // No more songs, even with a token left: stop offering the page.
            continuation = null
            TubeMusicAlbumMemory.put(browseId, page, songs, continuation, failed = false)
        }
        paging = false
    }

    LaunchedEffect(browseId) {
        if (page == null && !failed) loadAlbum()
    }

    // Where the list stood, so leaving the album lands back on the same track.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubeMusicAlbumMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeMusicAlbumMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeMusicAlbumMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeMusicAlbumMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    val topName = page?.title?.takeIf { it.isNotBlank() }
        ?: titleHint.takeIf { it.isNotBlank() } ?: "Album"

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the album's title while it loads.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    if (selectedIds != null) selectedIds = null else onBack()
                },
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = selectedIds?.let { it.size.toString() + " selected" }
                    ?: topName,
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selectedIds != null) {
                val allPicked = songs.isNotEmpty() &&
                    selectedIds!!.containsAll(songs.map { it.videoId })
                IconButton(
                    onClick = {
                        val ids = songs.map { it.videoId }.toSet()
                        selectedIds = if (allPicked) {
                            selectedIds!! - ids
                        } else {
                            selectedIds!! + ids
                        }
                    },
                ) {
                    Icon(
                        if (allPicked) Icons.Filled.CheckBox
                        else Icons.Filled.SelectAll,
                        contentDescription = if (allPicked) {
                            "Deselect all"
                        } else {
                            "Select all"
                        },
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else if (songs.isNotEmpty()) {
                IconButton(onClick = { selectedIds = emptySet() }) {
                    Icon(
                        Icons.Filled.Checklist,
                        contentDescription = "Select songs",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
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
                loading && page == null -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed && page == null -> TubeMusicPageError(
                    title = "Could not load this album",
                    onRetry = { scope.launch { loadAlbum() } },
                )
                page != null -> {
                    val albumPage = page!!
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Header: poster, title, the artist (tappable),
                        // year • song count.
                        item {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MhCard),
                                ) {
                                    if (!albumPage.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = albumPage.thumbnailUrl,
                                            contentDescription = albumPage.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = albumPage.title,
                                        color = MhTextPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    if (albumPage.artistName.isNotBlank()) {
                                        // The artist name opens the artist
                                        // page when the header carries its id;
                                        // without one it is just text.
                                        val artistId = albumPage.artistBrowseId
                                        if (artistId != null) {
                                            Text(
                                                text = albumPage.artistName,
                                                color = MhTubeAccent,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.clickable {
                                                    onOpenArtist(artistId, albumPage.artistName)
                                                },
                                            )
                                        } else {
                                            Text(
                                                text = albumPage.artistName,
                                                color = MhTextSecondary,
                                                fontSize = 14.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (albumPage.subtitle.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = albumPage.subtitle,
                                            color = MhTextSecondary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    // Save this album to this phone's
                                    // collections (Music save): the
                                    // Music/Library lists reopen it.
                                    TubeSaveCollectionButton(
                                        kind = TubeSavedCollectionKind.ALBUM,
                                        id = albumPage.browseId,
                                        title = albumPage.title,
                                        subtitle = albumPage.artistName,
                                        thumbnailUrl = albumPage.thumbnailUrl,
                                    )
                                    // Download all, as Flow's music
                                    // header: a ring while the batch
                                    // runs, the done mark once every
                                    // song stands downloaded, and a
                                    // tap that loads every page then
                                    // queues what is new.
                                    val albumContext = LocalContext.current
                                    val albumBatch = TubeCollectionDownloads
                                        .batchFor(albumPage.browseId)
                                    val albumRunning = albumBatch != null &&
                                        !albumBatch.finished
                                    val albumAllIn = remember(
                                        albumPage.browseId, songs.size,
                                        albumBatch?.finished,
                                    ) {
                                        TubeCollectionDownloads
                                            .allPresentSongs(albumContext, songs)
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                var guard = 0
                                                while (continuation != null &&
                                                    guard++ < 20
                                                ) {
                                                    loadMore()
                                                }
                                                val list = songs
                                                if (list.isEmpty()) {
                                                    return@launch
                                                }
                                                Toast.makeText(
                                                    albumContext,
                                                    "Downloading " + list.size +
                                                        if (list.size == 1) {
                                                            " song"
                                                        } else {
                                                            " songs"
                                                        },
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                                TubeCollectionDownloads
                                                    .queueSongs(
                                                        albumContext,
                                                        TubeCollectionRef(
                                                            albumPage.browseId,
                                                            albumPage.title,
                                                            list.size,
                                                        ),
                                                        list,
                                                    ) { queued ->
                                                        Handler(
                                                            Looper
                                                                .getMainLooper(),
                                                        ).post {
                                                            Toast.makeText(
                                                                albumContext,
                                                                if (queued > 0) {
                                                                    queued.toString() +
                                                                        if (queued == 1) {
                                                                            " song queued for download"
                                                                        } else {
                                                                            " songs queued for download"
                                                                        }
                                                                } else {
                                                                    "Everything here is already downloaded or unavailable"
                                                                },
                                                                Toast.LENGTH_LONG,
                                                            ).show()
                                                        }
                                                    }
                                            }
                                        },
                                        enabled = !albumRunning &&
                                            songs.isNotEmpty(),
                                    ) {
                                        if (albumRunning) {
                                            CircularProgressIndicator(
                                                progress = {
                                                    albumBatch!!.fraction
                                                },
                                                modifier = Modifier.size(28.dp),
                                                color = MhTubeAccent,
                                                strokeWidth = 2.dp,
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (albumAllIn) {
                                                    Icons.Filled.DownloadDone
                                                } else {
                                                    Icons.Filled.Download
                                                },
                                                contentDescription =
                                                    if (albumAllIn) {
                                                        "Downloaded"
                                                    } else {
                                                        "Download all"
                                                    },
                                                tint = MhTextPrimary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (songs.isEmpty()) {
                            item {
                                Text(
                                    text = "No songs found on this album",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
                                )
                            }
                        } else {
                            items(songs.size, key = { songs[it].videoId }) { i ->
                                val song = songs[i]
                                TubeMusicSongRow(
                                    song = song,
                                    playing = currentSong?.videoId == song.videoId && isPlaying,
                                    onOpen = {
                                        val picked = selectedIds
                                        if (picked != null) {
                                            selectedIds = if (song.videoId in picked) {
                                                picked - song.videoId
                                            } else {
                                                picked + song.videoId
                                            }
                                        } else if (currentSong?.videoId == song.videoId) {
                                            audioControl.togglePlay?.invoke()
                                        } else {
                                            queueSongs = songs
                                            currentSong = song
                                        }
                                    },
                                    number = i + 1,
                                    onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                    selected = selectedIds?.let {
                                        song.videoId in it
                                    },
                                )
                            }
                        }
                        tubeMusicSimilarShelves(
                            shelves = albumPage.similar,
                            currentSongId = currentSong?.videoId,
                            isPlaying = isPlaying,
                            onSong = { song, shelfSongs ->
                                if (currentSong?.videoId == song.videoId) {
                                    audioControl.togglePlay?.invoke()
                                } else {
                                    queueSongs = shelfSongs
                                    currentSong = song
                                }
                            },
                            onOpenArtist = onOpenArtist,
                            onOpenAlbum = onOpenAlbum,
                            onOpenPlaylist = onOpenPlaylist,
                            onOpenSeeAll = onOpenSeeAll,
                            onCollectionMenu = { collectionMenu = it },
                        )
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
                else -> {
                    Text(
                        text = "No album found",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
            }
        }

        // Flow's floating selection toolbar: count, then Play next,
        // Add to queue, Add to playlist, Download for the picked
        // songs only, inverse colours over the list. An album offers
        // no Remove/Unlike (Flow shows those only on own/liked).
        val pickedSongs = songs.filter {
            selectedIds?.contains(it.videoId) == true
        }
        if (pickedSongs.isNotEmpty()) {
            val toolbarContext = LocalContext.current
            Row(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MhTextPrimary)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = pickedSongs.size.toString() + " selected",
                    color = MhBg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                IconButton(
                    onClick = {
                        val list = pickedSongs
                        selectedIds = null
                        queueSongs = TubeMusicQueueEdit.playNextAll(
                            queueSongs, currentSong?.videoId, list,
                        )
                        // Nothing playing: the picked list starts, as
                        // the single-song Play next does here.
                        if (currentSong == null) {
                            currentSong = queueSongs.firstOrNull()
                        }
                        Toast.makeText(
                            toolbarContext,
                            "Playing next",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Icon(
                        Icons.Rounded.QueuePlayNext,
                        contentDescription = "Play next",
                        tint = MhBg,
                    )
                }
                IconButton(
                    onClick = {
                        val list = pickedSongs
                        selectedIds = null
                        queueSongs = TubeMusicQueueEdit.addAllToQueue(
                            queueSongs, currentSong?.videoId, list,
                        )
                        if (currentSong == null) {
                            currentSong = queueSongs.firstOrNull()
                        }
                        Toast.makeText(
                            toolbarContext,
                            "Added to queue",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Icon(
                        Icons.Rounded.AddToQueue,
                        contentDescription = "Add to queue",
                        tint = MhBg,
                    )
                }
                IconButton(
                    onClick = { savePicked = pickedSongs },
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = MhBg,
                    )
                }
                IconButton(
                    onClick = {
                        val list = pickedSongs
                        selectedIds = null
                        Toast.makeText(
                            toolbarContext,
                            "Downloading " + list.size +
                                if (list.size == 1) " song" else " songs",
                            Toast.LENGTH_SHORT,
                        ).show()
                        TubeCollectionDownloads.queueSongs(
                            toolbarContext,
                            TubeCollectionRef(
                                browseId,
                                topName,
                                songs.size,
                            ),
                            list,
                        ) { queued ->
                            Handler(Looper.getMainLooper()).post {
                                Toast.makeText(
                                    toolbarContext,
                                    if (queued > 0) {
                                        queued.toString() +
                                            if (queued == 1) {
                                                " song queued for download"
                                            } else {
                                                " songs queued for download"
                                            }
                                    } else {
                                        "Everything here is already downloaded or unavailable"
                                    },
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    },
                ) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Download",
                        tint = MhBg,
                    )
                }
            }
        }

        // The mini player bar, pinned under the list while a song is set.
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
    savePicked?.let { picked ->
        TubeSaveSongsSheet(
            songs = picked,
            onDismiss = {
                savePicked = null
                selectedIds = null
            },
        )
    }
    collectionMenu?.let { target ->
        TubeMusicCollectionMenuSheet(
            target = target,
            onDismiss = { collectionMenu = null },
            onPlay = { songs, shuffle ->
                if (songs.isNotEmpty()) {
                    queueSongs = if (shuffle) songs.shuffled() else songs
                    currentSong = queueSongs.first()
                }
            },
            onStartRadio = startSongRadio,
            onOpen = {
                if (target.kind == TubeSavedCollectionKind.ALBUM) {
                    onOpenAlbum(target.id, target.title)
                } else {
                    onOpenPlaylist(target.id, target.title)
                }
            },
        )
    }
}

/**
 * The similar-to shelves an artist or album answer published, under
 * their own titles, in the mood browse page's row shapes: songs play
 * (the shelf is the queue), artists and albums and playlists open
 * their pages. Nothing stands when the answer published no such
 * shelf — the caller passes the page's own list, never a stand-in.
 */
private fun LazyListScope.tubeMusicSimilarShelves(
    shelves: List<TubeMusicBrowseShelf>,
    currentSongId: String?,
    isPlaying: Boolean,
    onSong: (song: TubeSong, shelfSongs: List<TubeSong>) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
    onCollectionMenu: ((TubeSavedCollection) -> Unit)? = null,
) {
    shelves.forEachIndexed { shelfIndex, shelf ->
        if (shelf.title.isNotBlank()) {
            item(key = "similar:$shelfIndex:" + shelf.title) {
                TubeMusicSectionHeaderWithSeeAll(
                    title = shelf.title,
                    door = shelf.seeAll,
                    onOpenSeeAll = onOpenSeeAll,
                )
            }
        }
        items(shelf.songs, key = { "similar:$shelfIndex:song:" + it.videoId }) { song ->
            TubeMusicSongRow(
                song = song,
                playing = currentSongId == song.videoId && isPlaying,
                onOpen = { onSong(song, shelf.songs) },
                onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
            )
        }
        items(shelf.albums, key = { "similar:$shelfIndex:album:" + it.browseId }) { album ->
            TubeMusicBrowseRow(
                title = album.title,
                subtitle = album.subtitle,
                thumbnailUrl = album.thumbnailUrl,
                round = false,
                onOpen = { onOpenAlbum(album.browseId, album.title) },
                onLongPress = onCollectionMenu?.let { menu ->
                    {
                        menu(
                            TubeSavedCollection(
                                kind = TubeSavedCollectionKind.ALBUM,
                                id = album.browseId,
                                title = album.title,
                                subtitle = album.subtitle,
                                thumbnailUrl = album.thumbnailUrl,
                                savedAt = 0L,
                            ),
                        )
                    }
                },
            )
        }
        items(shelf.artists, key = { "similar:$shelfIndex:artist:" + it.channelId }) { artist ->
            TubeMusicBrowseRow(
                title = artist.name,
                subtitle = artist.subscriberText ?: "",
                thumbnailUrl = artist.thumbnailUrl,
                round = true,
                onOpen = { onOpenArtist(artist.channelId, artist.name) },
            )
        }
        items(shelf.playlists, key = { "similar:$shelfIndex:playlist:" + it.playlistId }) { playlist ->
            TubeMusicBrowseRow(
                title = playlist.title,
                subtitle = playlist.channelName,
                thumbnailUrl = playlist.thumbnailUrl,
                round = false,
                onOpen = { onOpenPlaylist(playlist.playlistId, playlist.title) },
                onLongPress = onCollectionMenu?.let { menu ->
                    {
                        menu(
                            TubeSavedCollection(
                                kind = TubeSavedCollectionKind.PLAYLIST,
                                id = playlist.playlistId,
                                title = playlist.title,
                                subtitle = playlist.channelName,
                                thumbnailUrl = playlist.thumbnailUrl,
                                savedAt = 0L,
                            ),
                        )
                    }
                },
            )
        }
    }
}

/** A music page did not answer: plain words + Retry. */
@Composable
private fun TubeMusicPageError(title: String, onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = title,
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

