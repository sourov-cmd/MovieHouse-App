package dev.sourovstore.moviehouse.ui.mode

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.Button
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.JoinInner
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.asComposePath
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeAiList
import dev.sourovstore.moviehouse.data.TubeMediaDetails
import dev.sourovstore.moviehouse.data.TubeHiddenStore
import dev.sourovstore.moviehouse.data.TubeMusicQueueEdit
import dev.sourovstore.moviehouse.data.TubeMusicRadio
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.download.TubeCollectionDownloads
import dev.sourovstore.moviehouse.download.TubeCollectionRef
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.data.TubeMusicBrowseDoor
import dev.sourovstore.moviehouse.data.TubeMusicHome
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeMusicSearchResult
import dev.sourovstore.moviehouse.data.TubeSavedCollection
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * MH TUBE — MUSIC TAB (owner, 2026-12-10 — queue step 5, tenth screen)
 * =============================================================================
 * The first music piece, on the step-2 study's music route: the Music home
 * ([TubeClient.musicHome]) as WEB_REMIX on music.youtube.com, browseId
 * FEmusic_home. Artist and album pages ([TubeMusicArtistScreen],
 * [TubeMusicAlbumScreen]) open from the artist and album names in a song
 * row, when the row carries their browse ids.
 *
 * A song tap plays AUDIO ONLY through the shared [TubeAudioMiniPlayer]
 * (the same player call as the watch page, only the audio stream, no
 * picture ever): the mini bar pinned under the list, and tapping it
 * opens the full player with seek, previous/next, shuffle, repeat,
 * synced lyrics
 * and the queue. The queue is the shelf the song was tapped in, so a
 * song ending plays the next song on that shelf. Leaving the tab (or the
 * mode) releases the player, so a song stops; leaving the app keeps it
 * playing under the Background play switch, through the shared mini
 * player's own registration (see MhTubeAudioPlayer).
 *
 * Search inside Music lives here too: the header's search button opens
 * a field over the shelves ([TubeClient.musicSearch] as WEB_REMIX —
 * the shell's search searches videos, not songs), grouped Songs /
 * Albums / Artists as the answer groups them. A song tap plays it with
 * the result songs as its queue; an album or artist tap opens its
 * page. The last query and its results are kept in [TubeMusicMemory],
 * so leaving the tab and coming back shows them without asking again.
 *
 * Under the header, the Moods & genres door ([TubeMusicMoodsScreen]) —
 * Flow's Music part reaches the same categories from its explore shelf;
 * here the door stands on the tab itself, always in reach.
 *
 * This phone's keeps stand above the shelves (Music save): Liked songs
 * (the full player's Like, newest first, playing audio-only with the
 * liked list as the queue) and Saved albums/playlists (saved from
 * their own pages, a tap reopening them) — each section only while it
 * holds something, so a fresh phone's tab is shelves alone.
 *
 * A shelf whose answer published a see-all door stands "See all" beside
 * its heading, opening the generic Music browse page under the shelf's
 * own title — the artist page's doors, on the home shelves too. A shelf
 * with no published door shows no See all; none is invented.
 */
internal object TubeMusicMemory {
    var home: TubeMusicHome? = null
    /** The charts page's songs for the home's Charts shelf (Flow). */
    var chartSongs: List<TubeSong> = emptyList()
    /** The charts page's playlists ("Charts in <country>", Flow). */
    var chartPlaylists:
        List<dev.sourovstore.moviehouse.data.TubePlaylist> = emptyList()
    /** The charts page's artists ("Top artists in <country>", Flow). */
    var chartArtists:
        List<dev.sourovstore.moviehouse.data.TubeChannel> = emptyList()
    /** The charts answer has landed (songs or none), so the Trending
     *  fallback may stand without flashing home songs first. */
    var chartsLoaded: Boolean = false
    /** Flow's last Trending leg: search songs, asked once per load
     *  only when charts and home both brought no songs. */
    var trendingSearchSongs: List<TubeSong> = emptyList()
    var trendingSearchTried: Boolean = false
    var failed: Boolean = false
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    var searchOpen: Boolean = false
    var searchQuery: String = ""
    var searchResult: TubeMusicSearchResult? = null
    var searchFailed: Boolean = false
    /** A song a YouTube Music link asked for (video id, queue list id),
     * waiting for the Music screen to open it in the player (Flow). */
    var pendingSong by mutableStateOf<Pair<String, String?>?>(null)
    /** An LM link asked for the Liked music page (Flow). */
    var pendingLikedMusic by mutableStateOf(false)
    private var epoch: Int = -1

    /** A language/country switch drops the held home and search. */
    fun clearIfStale(currentEpoch: Int) {
        if (epoch == currentEpoch) return
        epoch = currentEpoch
        home = null
        chartSongs = emptyList()
        chartPlaylists = emptyList()
        chartArtists = emptyList()
        chartsLoaded = false
        trendingSearchSongs = emptyList()
        trendingSearchTried = false
        failed = false
        scrollIndex = 0
        scrollOffset = 0
        searchOpen = false
        searchResult = null
        searchFailed = false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TubeMusicScreen(
    reselectTick: Int = 0,
    onOpenArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenRecognition: () -> Unit = {},
    onOpenMoods: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onSwitchMode: () -> Unit = {},
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit =
        { _, _ -> },
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit =
        { _, _, _ -> },
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
) {
    val scope = rememberCoroutineScope()
    TubeMusicMemory.clearIfStale(TubeSettingsStore.contentEpoch)

    var home by remember { mutableStateOf(TubeMusicMemory.home) }
    var chartSongs by remember { mutableStateOf(TubeMusicMemory.chartSongs) }
    var chartPlaylists by remember {
        mutableStateOf(TubeMusicMemory.chartPlaylists)
    }
    var chartArtists by remember {
        mutableStateOf(TubeMusicMemory.chartArtists)
    }
    var chartsLoaded by remember {
        mutableStateOf(TubeMusicMemory.chartsLoaded)
    }
    var trendingSearchSongs by remember {
        mutableStateOf(TubeMusicMemory.trendingSearchSongs)
    }
    var loading by remember { mutableStateOf(home == null && !TubeMusicMemory.failed) }
    var failed by remember { mutableStateOf(TubeMusicMemory.failed) }
    var paging by remember { mutableStateOf(false) }
    // The moods tiles on the home (Flow): every category's buttons
    // flattened, distinct by title, in the feed's moods shelf.
    var moodTiles by remember {
        mutableStateOf<List<dev.sourovstore.moviehouse.data.TubeMoodItem>>(
            emptyList(),
        )
    }
    LaunchedEffect(Unit) {
        if (moodTiles.isEmpty()) {
            moodTiles = TubeClient.musicMoods().orEmpty()
                .flatMap { it.items }.distinctBy { it.title }
        }
    }

    // The song now playing (or trying to): the bar shows while this is
    // set. The queue is the shelf it was tapped in.
    var currentSong by remember { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember { mutableStateOf<List<TubeSong>>(emptyList()) }
    // The album/playlist whose long-press menu stands (Flow's
    // collection quick actions); null closes it.
    var collectionMenu by remember {
        mutableStateOf<TubeSavedCollection?>(null)
    }

    // A song menu's queue rows (Flow's Play next / Add to queue / Start
    // radio). With nothing playing there is no queue to stand in, so
    // the song itself starts — Flow queues it silently in its player
    // manager; ours has no queue apart from the playing one (named
    // difference). Start radio replaces the queue with the station
    // YouTube Music builds around the song.
    val playNextSong: (TubeSong) -> Unit = { song ->
        queueSongs = TubeMusicQueueEdit.playNext(
            queueSongs, currentSong?.videoId, song,
        )
        if (currentSong == null) currentSong = song
    }
    val addSongToQueue: (TubeSong) -> Unit = { song ->
        queueSongs = TubeMusicQueueEdit.addToQueue(
            queueSongs, currentSong?.videoId, song,
        )
        if (currentSong == null) currentSong = song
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

    // A music link's song: the link names only the id (and maybe its
    // list), so the song's own words are fetched before it plays —
    // from its list when the link carried one (that list is the
    // queue, Flow), else from the radio panel YouTube builds around
    // it, else from the player answer itself. Nothing found anywhere
    // still plays by id; the player says plainly if it cannot.
    LaunchedEffect(TubeMusicMemory.pendingSong) {
        val (videoId, playlistId) = TubeMusicMemory.pendingSong
            ?: return@LaunchedEffect
        TubeMusicMemory.pendingSong = null
        var queue: List<TubeSong> = emptyList()
        var seed: TubeSong? = null
        if (playlistId != null) {
            queue = TubeClient.musicAlbum("VL" + playlistId)?.songs.orEmpty()
            seed = queue.firstOrNull { it.videoId == videoId }
        }
        if (seed == null) {
            val radio = TubeClient.musicRadio(videoId)?.songs.orEmpty()
            seed = radio.firstOrNull { it.videoId == videoId }
            if (seed != null && queue.isEmpty()) queue = radio
        }
        if (seed == null) {
            val playback = TubeClient.player(videoId)
            seed = TubeSong(
                videoId = videoId,
                title = playback?.title.orEmpty(),
                artist = playback?.channelName.orEmpty(),
                album = null,
                thumbnailUrl = playback?.thumbnailUrl,
                durationText = null,
                artistBrowseId = playback?.channelId,
            )
        }
        queueSongs = if (queue.any { it.videoId == videoId }) queue
            else listOf(seed)
        currentSong = seed
    }
    // This phone's keeps (Music save), read here so the sections
    // recompose the moment a Like/Save changes them.
    val likedSongs = TubeMusicSaveStore.likedSongs
    val savedCollections = TubeMusicSaveStore.collections
    // The viewer's own music lists (Flow's Your playlists),
    // read here so the shelf recomposes when a list changes.
    val musicPlaylists = TubePlaylistStore.musicPlaylists
    var isPlaying by remember { mutableStateOf(false) }
    val audioControl = remember { TubeAudioControl() }
    // The Liked music page an LM link opened; Back returns to the shelves.
    var likedMusicOpen by remember { mutableStateOf(false) }
    LaunchedEffect(TubeMusicMemory.pendingLikedMusic) {
        if (TubeMusicMemory.pendingLikedMusic) {
            TubeMusicMemory.pendingLikedMusic = false
            likedMusicOpen = true
        }
    }
    BackHandler(enabled = likedMusicOpen) { likedMusicOpen = false }
    // Flow's select mode on the Liked music page: null = not
    // selecting, else the picked ids; Back leaves selection first.
    var likedSelectedIds by remember { mutableStateOf<Set<String>?>(null) }
    var saveLikedPicked by remember { mutableStateOf<List<TubeSong>?>(null) }
    BackHandler(enabled = likedMusicOpen && likedSelectedIds != null) {
        likedSelectedIds = null
    }
    val focusManager = LocalFocusManager.current

    // Music search, over the shelves: the field, its results, and the
    // words those results belong to (the shell search page's shape).
    var searchOpen by remember { mutableStateOf(TubeMusicMemory.searchOpen) }
    var searchQuery by remember { mutableStateOf(TubeMusicMemory.searchQuery) }
    var searchResult by remember { mutableStateOf(TubeMusicMemory.searchResult) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchPaging by remember { mutableStateOf(false) }
    var searchFailed by remember { mutableStateOf(TubeMusicMemory.searchFailed) }
    var lastSearched by remember { mutableStateOf(TubeMusicMemory.searchQuery) }
    var searchGeneration by remember { mutableStateOf(0) }

    fun rememberSearch() {
        TubeMusicMemory.searchOpen = searchOpen
        TubeMusicMemory.searchQuery = searchQuery
        TubeMusicMemory.searchResult = searchResult
        TubeMusicMemory.searchFailed = searchFailed
    }

    suspend fun runMusicSearch(q: String) {
        if (q.length < 2) return
        val generation = ++searchGeneration
        searchLoading = true
        val result = TubeClient.musicSearch(q)
        // Words changed while asking: this answer belongs to the old
        // words and is thrown away, never shown under the new ones.
        if (generation != searchGeneration || searchQuery.trim() != q) {
            if (generation == searchGeneration) searchLoading = false
            return
        }
        if (result != null) {
            searchResult = result
            searchFailed = false
        } else {
            searchFailed = true
        }
        lastSearched = q
        searchLoading = false
        rememberSearch()
    }

    suspend fun loadMoreMusicSearch() {
        val token = searchResult?.continuation ?: return
        if (searchPaging || searchLoading) return
        searchPaging = true
        val next = TubeClient.musicSearch(lastSearched, token)
        if (next != null && searchQuery.trim() == lastSearched) {
            val have = searchResult
            searchResult = TubeMusicSearchResult(
                songs = (have?.songs.orEmpty() + next.songs).distinctBy { it.videoId },
                albums = (have?.albums.orEmpty() + next.albums).distinctBy { it.browseId },
                artists = (have?.artists.orEmpty() + next.artists).distinctBy { it.channelId },
                continuation = next.continuation,
            )
            rememberSearch()
        }
        searchPaging = false
    }

    // Live search, debounced like the shell's: 300 ms after the last
    // keystroke, two letters minimum, words already searched not asked
    // for again.
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            if (q.isEmpty()) {
                searchGeneration++
                searchLoading = false
                searchResult = null
                searchFailed = false
                lastSearched = ""
                rememberSearch()
            }
            return@LaunchedEffect
        }
        if (q == lastSearched) return@LaunchedEffect
        searchResult = null
        searchFailed = false
        delay(300)
        if (searchQuery.trim() == q) runMusicSearch(q)
    }

    // Back closes Music search before the shell's Back leaves the tab.
    BackHandler(enabled = searchOpen) {
        searchOpen = false
        TubeMusicMemory.searchOpen = false
    }

    var refreshing by remember { mutableStateOf(false) }

    LaunchedEffect(chartsLoaded, home, chartSongs, failed) {
        if (!chartsLoaded || chartSongs.isNotEmpty()) {
            return@LaunchedEffect
        }
        if (home == null && !failed) return@LaunchedEffect
        val homeSongs = home?.shelves.orEmpty()
            .flatMap { it.songs }
        if (homeSongs.isNotEmpty()) return@LaunchedEffect
        if (TubeMusicMemory.trendingSearchTried) {
            return@LaunchedEffect
        }
        TubeMusicMemory.trendingSearchTried = true
        val found = TubeClient
            .musicSearch("official music video 2025")
            ?.songs.orEmpty()
            .distinctBy { it.videoId }
            .take(100)
        if (found.isNotEmpty()) {
            trendingSearchSongs = found
            TubeMusicMemory.trendingSearchSongs = found
        }
    }

    suspend fun loadMusic(keepContent: Boolean = false) {
        TubeMusicMemory.trendingSearchTried = false
        // Pull-to-refresh (Flow) keeps the shelves on screen under the
        // indicator; only a first load shows the skeleton.
        if (keepContent) refreshing = true else loading = true
        failed = false
        scope.launch {
            val charts = withTimeoutOrNull(8_000L) {
                TubeClient.musicCharts()
            }
            val songs = charts?.shelves.orEmpty()
                .flatMap { it.songs }
                .distinctBy { it.videoId }
            if (songs.isNotEmpty()) {
                chartSongs = songs
                TubeMusicMemory.chartSongs = songs
            }
            val playlists = charts?.shelves.orEmpty()
                .flatMap { it.playlists }
                .distinctBy { it.playlistId }
            if (playlists.isNotEmpty()) {
                chartPlaylists = playlists
                TubeMusicMemory.chartPlaylists = playlists
            }
            val artists = charts?.shelves.orEmpty()
                .flatMap { it.artists }
                .distinctBy { it.channelId }
            if (artists.isNotEmpty()) {
                chartArtists = artists
                TubeMusicMemory.chartArtists = artists
            }
            chartsLoaded = true
            TubeMusicMemory.chartsLoaded = true
        }
        val got = TubeClient.musicHome()
        if (got != null) {
            home = got
            TubeMusicMemory.home = got
            TubeMusicMemory.failed = false
        } else {
            failed = true
            TubeMusicMemory.failed = true
        }
        loading = false
        refreshing = false
    }

    // The home's filter chips (Flow): the picked chip's shelves stand
    // in place of the home's; picking it again returns to the home.
    var pickedChip by remember {
        mutableStateOf<dev.sourovstore.moviehouse.data.TubeMusicChip?>(null)
    }
    var chipShelves by remember {
        mutableStateOf<List<dev.sourovstore.moviehouse.data.TubeMusicShelf>?>(null)
    }

    fun pickChip(chip: dev.sourovstore.moviehouse.data.TubeMusicChip) {
        if (pickedChip == chip) {
            pickedChip = null
            chipShelves = null
            return
        }
        pickedChip = chip
        chipShelves = null
        scope.launch {
            val page = TubeClient.musicChipPage(chip)
            if (pickedChip == chip) chipShelves = page?.shelves.orEmpty()
        }
    }

    suspend fun loadMoreShelves() {
        val token = home?.continuation ?: return
        if (paging) return
        paging = true
        val next = TubeClient.musicHomeMore(token)
        if (next != null) {
            val have = home?.shelves?.flatMap { it.songs }?.map { it.videoId }?.toSet().orEmpty()
            val fresh = next.shelves.map { shelf ->
                shelf.copy(songs = shelf.songs.filterNot { it.videoId in have })
            }.filter { it.isNotEmpty }
            val merged = TubeMusicHome(
                shelves = (home?.shelves.orEmpty() + fresh),
                continuation = next.continuation,
                chips = home?.chips.orEmpty(),
            )
            home = merged
            TubeMusicMemory.home = merged
        }
        paging = false
    }

    LaunchedEffect(Unit) {
        if (home == null && !failed) loadMusic()
    }

    // Where the list stood, so a tab switch lands back on the same shelf.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeMusicMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeMusicMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeMusicMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeMusicMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // Tab reselect (Flow): back to the top, then refresh the shelves.
    // While Music search is open the reselect leaves it alone.
    LaunchedEffect(reselectTick) {
        if (reselectTick == 0 || searchOpen) return@LaunchedEffect
        listState.animateScrollToItem(0)
        if (!loading) loadMusic()
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            // No shell bar over Music, so the header itself steps
            // below the status bar (the b21a2b62 photo showed the
            // title riding over the clock).
            .statusBarsPadding(),
    ) {
        // The tab's own header: search inside Music and the microphone
        // (Recognize music, night queue 1) sit on the Music screen, in
        // Flow's arrangement — not in the shell's top bar. While search
        // is open the header is the field row, the shell search page's
        // own shape.
        if (searchOpen) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    searchOpen = false
                    TubeMusicMemory.searchOpen = false
                }) {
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
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MhTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search songs, albums, artists",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                            cursorBrush = SolidColor(MhTubeAccent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                focusManager.clearFocus()
                                scope.launch { runMusicSearch(searchQuery.trim()) }
                            }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(Modifier.clickable { searchQuery = "" }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Clear",
                                tint = MhTextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Flow's Music root bar: MUSIC title, then search
                // and the global bell, gear and avatar.
                Text(
                    text = "MUSIC",
                    color = MhTextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = {
                    searchOpen = true
                    TubeMusicMemory.searchOpen = true
                }) {
                    Icon(
                        Icons.Outlined.Search,
                        contentDescription = "Search music",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                TubeNotificationsButton(onOpenNotifications)
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = MhTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                TubeProfileAvatar(onOpenCategories, onSwitchMode)
                Spacer(Modifier.width(8.dp))
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                likedMusicOpen -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = {
                                if (likedSelectedIds != null) {
                                    likedSelectedIds = null
                                } else {
                                    likedMusicOpen = false
                                }
                            }) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MhTextPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = likedSelectedIds?.let {
                                    it.size.toString() + " selected"
                                } ?: "Liked music",
                                color = MhTextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (likedSelectedIds != null) {
                                val allPicked = likedSongs.isNotEmpty() &&
                                    likedSelectedIds!!.containsAll(
                                        likedSongs.map { it.videoId },
                                    )
                                IconButton(onClick = {
                                    val ids = likedSongs.map { it.videoId }.toSet()
                                    likedSelectedIds = if (allPicked) {
                                        likedSelectedIds!! - ids
                                    } else {
                                        likedSelectedIds!! + ids
                                    }
                                }) {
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
                            } else if (likedSongs.isNotEmpty()) {
                                IconButton(onClick = {
                                    likedSelectedIds = emptySet()
                                }) {
                                    Icon(
                                        Icons.Filled.Checklist,
                                        contentDescription = "Select songs",
                                        tint = MhTextPrimary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (likedSongs.isEmpty()) {
                        item {
                            Text(
                                text = "Songs you like in the music player " +
                                    "will collect here.",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                    } else {
                        items(likedSongs, key = { "lm:" + it.videoId }) { song ->
                            TubeMusicSongRow(
                                song = song,
                                playing = currentSong?.videoId == song.videoId &&
                                    isPlaying,
                                onOpen = {
                                    val picked = likedSelectedIds
                                    if (picked != null) {
                                        likedSelectedIds =
                                            if (song.videoId in picked) {
                                                picked - song.videoId
                                            } else {
                                                picked + song.videoId
                                            }
                                    } else if (
                                        currentSong?.videoId == song.videoId
                                    ) {
                                        audioControl.togglePlay?.invoke()
                                    } else {
                                        queueSongs = likedSongs
                                        currentSong = song
                                    }
                                },
                                selected = likedSelectedIds?.let {
                                    song.videoId in it
                                },
                                onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                onOpenAlbum = { id ->
                                    onOpenAlbum(id, song.album ?: "")
                                },
                                onPlayNext = playNextSong,
                                onAddToQueue = addSongToQueue,
                                onStartRadio = startSongRadio,
                                onWatchVideo = {
                                    onOpenVideo(song.videoId, song.title)
                                },
                            )
                        }
                    }
                }
                searchOpen -> TubeMusicSearchBody(
                    query = searchQuery.trim(),
                    result = searchResult,
                    loading = searchLoading,
                    paging = searchPaging,
                    failed = searchFailed,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    onRetry = { scope.launch { runMusicSearch(searchQuery.trim()) } },
                    onLoadMore = { scope.launch { loadMoreMusicSearch() } },
                    onOpenSong = { song ->
                        if (currentSong?.videoId == song.videoId) {
                            audioControl.togglePlay?.invoke()
                        } else {
                            queueSongs = searchResult?.songs.orEmpty()
                            currentSong = song
                        }
                    },
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    onPlayNext = playNextSong,
                    onAddToQueue = addSongToQueue,
                    onStartRadio = startSongRadio,
                    onWatchVideo = { song -> onOpenVideo(song.videoId, song.title) },
                    onCollectionMenu = { collectionMenu = it },
                )
                loading -> TubeMusicSkeleton(Modifier.fillMaxSize())
                failed -> TubeMusicError(onRetry = { scope.launch { loadMusic() } })
                home == null || home?.shelves.isNullOrEmpty() -> {
                    // The chip row is its own feed item in Flow: it
                    // stands even when no shelf came back.
                    val emptyChips = home?.chips.orEmpty()
                    if (emptyChips.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            items(emptyChips, key = { it.title }) { chip ->
                                TubeFlowFilterChip(
                                    label = chip.title,
                                    selected = pickedChip == chip,
                                    onClick = { pickChip(chip) },
                                )
                            }
                        }
                    }
                    if (moodTiles.isEmpty()) Text(
                        text = "No music found",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    ) else Column(Modifier.fillMaxSize()) {
                        TubeMusicMoodsShelf(moodTiles, onOpenMoods, onOpenSeeAll)
                    }
                }
                else -> {
                    val shelves = chipShelves ?: home?.shelves.orEmpty()
                    PullToRefreshBox(
                        isRefreshing = refreshing,
                        onRefresh = { scope.launch { loadMusic(keepContent = true) } },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item { Spacer(Modifier.height(8.dp)) }
                        // The home's filter chips (Flow), above the shelves.
                        val chips = home?.chips.orEmpty()
                        if (chips.isNotEmpty()) {
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(vertical = 8.dp),
                                ) {
                                    items(chips, key = { it.title }) { chip ->
                                        TubeFlowFilterChip(
                                            label = chip.title,
                                            selected = pickedChip == chip,
                                            onClick = { pickChip(chip) },
                                        )
                                    }
                                }
                            }
                        }
                        // Speed dial (Flow): three rows of compact tiles
                        // led by a shuffle tile, from the songs this
                        // phone reaches for. Flow leads with listening
                        // history; the keeps this phone holds are its
                        // liked songs, at most eighteen. The home
                        // shelves' songs belong to Quick picks below,
                        // never eaten by the dial.
                        val speedDial = likedSongs
                            .distinctBy { it.videoId }
                            .take(18)
                        if (speedDial.isNotEmpty() && pickedChip == null) {
                            item { TubeMusicSectionTitle("Speed dial") }
                            item {
                                LazyHorizontalGrid(
                                    rows = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(
                                        horizontal = 16.dp,
                                    ),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp * 3 + 8.dp * 2),
                                ) {
                                    item(key = "speed_dial_shuffle") {
                                        Row(
                                            Modifier
                                                .width(220.dp)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MhCard)
                                                .clickable {
                                                    val shuffled =
                                                        speedDial.shuffled()
                                                    queueSongs = shuffled
                                                    currentSong =
                                                        shuffled.first()
                                                }
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                            horizontalArrangement =
                                                Arrangement.spacedBy(12.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.Shuffle,
                                                contentDescription = null,
                                                tint = MhTextPrimary,
                                            )
                                            Text(
                                                text = "Shuffle",
                                                color = MhTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                            )
                                        }
                                    }
                                    gridItems(
                                        speedDial,
                                        key = { "speed_dial:" + it.videoId },
                                    ) { song ->
                                        Row(
                                            Modifier
                                                .width(220.dp)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MhCard)
                                                .clickable {
                                                    queueSongs = speedDial
                                                    currentSong = song
                                                },
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                        ) {
                                            AsyncImage(
                                                model = song.thumbnailUrl,
                                                contentDescription = null,
                                                contentScale =
                                                    ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .background(MhBg),
                                            )
                                            Column(
                                                Modifier.padding(
                                                    horizontal = 12.dp,
                                                ),
                                            ) {
                                                Text(
                                                    text = song.title,
                                                    color = MhTextPrimary,
                                                    fontSize = 14.sp,
                                                    fontWeight =
                                                        FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = song.artist,
                                                    color = MhTextSecondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        // Your playlists (Flow): the Liked music
                        // card first while it has songs, then this
                        // phone's own music lists, each card its
                        // track count; a tap opens that list.
                        if (likedSongs.isNotEmpty() ||
                            musicPlaylists.isNotEmpty()
                        ) {
                            item {
                                TubeMusicSectionTitle("Your playlists")
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                    ),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(
                                        bottom = 12.dp,
                                    ),
                                ) {
                                    if (likedSongs.isNotEmpty()) {
                                        item(key = "your:liked") {
                                            TubeMusicCollectionCard(
                                                title = "Liked music",
                                                subtitle =
                                                    likedSongs.size
                                                        .toString() +
                                                        " tracks",
                                                thumbnailUrl =
                                                    likedSongs
                                                        .firstOrNull()
                                                        ?.thumbnailUrl,
                                                round = false,
                                                onOpen = {
                                                    likedMusicOpen = true
                                                },
                                            )
                                        }
                                    }
                                    items(
                                        musicPlaylists,
                                        key = {
                                            "your:" + it.playlistId
                                        },
                                    ) { list ->
                                        TubeMusicCollectionCard(
                                            title = list.name,
                                            subtitle =
                                                TubePlaylistStore
                                                    .videoCount(
                                                        list.playlistId,
                                                    ).toString() +
                                                    " tracks",
                                            thumbnailUrl =
                                                TubePlaylistStore
                                                    .videosOf(
                                                        list.playlistId,
                                                    ).firstOrNull()
                                                    ?.thumbnailUrl,
                                            round = false,
                                            onOpen = {
                                                onOpenLocalPlaylist(
                                                    list.playlistId,
                                                    list.name,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        // This phone's keeps, above YouTube's shelves.
                        if (likedSongs.isNotEmpty()) {
                            item { TubeMusicSectionTitle("Liked songs") }
                            items(likedSongs, key = { "liked:" + it.videoId }) { song ->
                                TubeMusicSongRow(
                                    song = song,
                                    playing = currentSong?.videoId == song.videoId && isPlaying,
                                    onOpen = {
                                        if (currentSong?.videoId == song.videoId) {
                                            audioControl.togglePlay?.invoke()
                                        } else {
                                            queueSongs = likedSongs
                                            currentSong = song
                                        }
                                    },
                                    onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                    onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                                    onPlayNext = playNextSong,
                                    onAddToQueue = addSongToQueue,
                                    onStartRadio = startSongRadio,
                                    onWatchVideo = {
                                        onOpenVideo(song.videoId, song.title)
                                    },
                                )
                            }
                        }
                        // Quick picks (Flow): a four-row lane of
                        // compact track rows from the home feed's
                        // songs, twenty of them, so the lane stands
                        // full instead of trailing blank rows.
                        // Flow sectionOrder: a cold phone (no
                        // liked songs, no saved collections)
                        // leads Charts, then Moods, then the
                        // rest; Quick picks leads only once
                        // the phone holds its own keeps.
                        val coldStart = likedSongs.isEmpty() &&
                            savedCollections.isEmpty()
                        val quickPicks = shelves.flatMap { it.songs }
                            .distinctBy { it.videoId }
                            .take(20)
                        val emitQuickPicks:
                            androidx.compose.foundation.lazy
                                .LazyListScope.() -> Unit = {
                        if (quickPicks.isNotEmpty() && pickedChip == null) {
                            item {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.weight(1f)) {
                                        TubeMusicSectionTitle("Quick picks")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            queueSongs = quickPicks
                                            currentSong = quickPicks.first()
                                        },
                                        contentPadding = PaddingValues(
                                            horizontal = 12.dp,
                                            vertical = 0.dp,
                                        ),
                                        modifier = Modifier.height(32.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            "Play all",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                            item {
                              BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val laneWidth = (maxWidth - 24.dp - 48.dp)
                                    .coerceIn(240.dp, 360.dp)
                                LazyHorizontalGrid(
                                    rows = GridCells.Fixed(4),
                                    contentPadding = PaddingValues(
                                        horizontal = 12.dp,
                                    ),
                                    horizontalArrangement =
                                        Arrangement.spacedBy(8.dp),
                                    verticalArrangement =
                                        Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp * 4 + 2.dp * 3),
                                ) {
                                    gridItems(
                                        quickPicks,
                                        key = { "quick_picks:" + it.videoId },
                                    ) { song ->
                                        Row(
                                            Modifier
                                                .width(laneWidth)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MhCard)
                                                .clickable {
                                                    queueSongs = quickPicks
                                                    currentSong = song
                                                }
                                                .padding(
                                                    horizontal = 12.dp,
                                                    vertical = 8.dp,
                                                ),
                                            verticalAlignment =
                                                Alignment.CenterVertically,
                                        ) {
                                            AsyncImage(
                                                model = song.thumbnailUrl,
                                                contentDescription = null,
                                                contentScale =
                                                    ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(
                                                        RoundedCornerShape(
                                                            8.dp,
                                                        ),
                                                    )
                                                    .background(MhBg),
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    text = song.title,
                                                    style = MaterialTheme
                                                        .typography.bodyLarge,
                                                    fontWeight =
                                                        FontWeight.Medium,
                                                    color = MhTextPrimary,
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis,
                                                )
                                                Spacer(
                                                    Modifier.height(4.dp),
                                                )
                                                Text(
                                                    text = song.artist,
                                                    style = MaterialTheme
                                                        .typography.bodySmall,
                                                    color = MhTextPrimary
                                                        .copy(alpha = 0.6f),
                                                    maxLines = 1,
                                                    overflow =
                                                        TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                              }
                                Spacer(Modifier.height(8.dp))
                            }
                        }
                        }
                        if (!coldStart) emitQuickPicks()
                        if (savedCollections.isNotEmpty()) {
                            item { TubeMusicSectionTitle("Saved") }
                            items(
                                savedCollections,
                                key = { "saved:" + it.kind.name + ":" + it.id },
                            ) { collection ->
                                TubeSavedCollectionRow(
                                    collection = collection,
                                    onOpen = {
                                        if (collection.kind ==
                                            TubeSavedCollectionKind.ALBUM
                                        ) {
                                            onOpenAlbum(collection.id, collection.title)
                                        } else {
                                            onOpenPlaylist(collection.id, collection.title)
                                        }
                                    },
                                )
                            }
                        }
                        // Flow cold-start order: Charts, then the
                        // moods shelf, then the rest; with no charts
                        // shelf it stands after the last shelf. The
                        // charts page's songs stand as the Charts
                        // shelf unless a home shelf already carries
                        // the chart under its own title.
                        val homeHasChart = shelves.any {
                            it.title.equals("Trending", true) ||
                                it.title.equals("Charts", true)
                        }
                        // Flow's CHARTS order: the ranked songs,
                        // then "Charts in <country>" playlists,
                        // then "Top artists in <country>".
                        val chartCountry =
                            dev.sourovstore.moviehouse.data
                                .tubeRegionName(
                                    TubeSettingsStore.trendingRegion,
                                )
                        // Flow: charts songs first; when the
                        // charts answer carries no song section
                        // (playlists + artists only, as it stands
                        // today), the home shelves' songs flattened
                        // stand as Trending instead of no shelf.
                        val trendingSongs = chartSongs.ifEmpty {
                            if (chartsLoaded) {
                                home?.shelves.orEmpty()
                                    .flatMap { it.songs }
                                    .distinctBy { it.videoId }
                                    .take(100)
                                    .ifEmpty { trendingSearchSongs }
                            } else {
                                emptyList()
                            }
                        }
                        val chartBlock = buildList {
                            if (trendingSongs.isNotEmpty() &&
                                !homeHasChart
                            ) {
                                add(
                                    dev.sourovstore.moviehouse.data
                                        .TubeMusicShelf(
                                            title = "Trending",
                                            songs = trendingSongs,
                                        ),
                                )
                            }
                            if (chartPlaylists.isNotEmpty()) {
                                add(
                                    dev.sourovstore.moviehouse.data
                                        .TubeMusicShelf(
                                            title = if (
                                                chartCountry.isBlank()
                                            ) {
                                                "Global charts"
                                            } else {
                                                "Charts in " +
                                                    chartCountry
                                            },
                                            songs = emptyList(),
                                            playlists = chartPlaylists,
                                        ),
                                )
                            }
                            if (chartArtists.isNotEmpty()) {
                                add(
                                    dev.sourovstore.moviehouse.data
                                        .TubeMusicShelf(
                                            title = if (
                                                chartCountry.isBlank()
                                            ) {
                                                "Top artists worldwide"
                                            } else {
                                                "Top artists in " +
                                                    chartCountry
                                            },
                                            songs = emptyList(),
                                            artists = chartArtists,
                                        ),
                                )
                            }
                        }
                        val displayShelves =
                            if (chartBlock.isNotEmpty() &&
                                pickedChip == null
                            ) {
                                chartBlock + shelves
                            } else {
                                shelves
                            }
                        // Flow cold anchors: the whole CHARTS
                        // block (Trending, Charts in <country>,
                        // Top artists) stands first, Moods after
                        // it -- never split by the Moods shelf.
                        val chartBlockLastIndex =
                            if (chartBlock.isNotEmpty() &&
                                pickedChip == null
                            ) {
                                chartBlock.lastIndex
                            } else {
                                -1
                            }
                        val moodsAfterIndex =
                            if (chartBlockLastIndex >= 0) {
                                chartBlockLastIndex
                            } else {
                                displayShelves.indexOfFirst {
                                    it.title.equals("Trending", true) ||
                                        it.title.equals("Charts", true)
                                }.let {
                                    if (it >= 0) {
                                        it
                                    } else {
                                        displayShelves.lastIndex
                                    }
                                }
                            }
                        displayShelves.forEachIndexed { shelfIndex, shelf ->
                            item {
                                TubeMusicSectionHeaderWithSeeAll(
                                    title = shelf.title,
                                    door = shelf.seeAll,
                                    onOpenSeeAll = onOpenSeeAll,
                                )
                            }
                            val rankedShelf =
                                shelf.title.equals("Trending", true) ||
                                    shelf.title.equals("Charts", true)
                            if (rankedShelf && shelf.songs.isNotEmpty()) {
                                item {
                                  BoxWithConstraints(
                                      Modifier.fillMaxWidth(),
                                  ) {
                                    val laneWidth =
                                        (maxWidth - 24.dp - 56.dp)
                                            .coerceIn(240.dp, 320.dp)
                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(4),
                                        contentPadding = PaddingValues(
                                            horizontal = 12.dp,
                                        ),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(8.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(2.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(64.dp * 4 + 2.dp * 3),
                                    ) {
                                        gridItems(
                                            shelf.songs.take(20)
                                                .withIndex().toList(),
                                            key = {
                                                "charts:" +
                                                    it.value.videoId
                                            },
                                        ) { (index, song) ->
                                            Row(
                                                Modifier
                                                    .width(laneWidth)
                                                    .fillMaxHeight()
                                                    .clip(
                                                        RoundedCornerShape(
                                                            12.dp,
                                                        ),
                                                    )
                                                    .background(MhCard)
                                                    .clickable {
                                                        queueSongs =
                                                            shelf.songs
                                                        currentSong = song
                                                    }
                                                    .padding(
                                                        horizontal = 12.dp,
                                                        vertical = 8.dp,
                                                    ),
                                                verticalAlignment =
                                                    Alignment
                                                        .CenterVertically,
                                            ) {
                                                Text(
                                                    text = "#" +
                                                        (index + 1),
                                                    style = MaterialTheme
                                                        .typography
                                                        .labelSmall,
                                                    fontWeight =
                                                        FontWeight.Bold,
                                                    color = if (index < 3) {
                                                        MhTubeAccent
                                                    } else {
                                                        MhTextSecondary
                                                    },
                                                    modifier = Modifier
                                                        .padding(end = 4.dp),
                                                )
                                                Spacer(
                                                    Modifier.width(8.dp),
                                                )
                                                AsyncImage(
                                                    model =
                                                        song.thumbnailUrl,
                                                    contentDescription =
                                                        null,
                                                    contentScale =
                                                        ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .clip(
                                                            RoundedCornerShape(
                                                                8.dp,
                                                            ),
                                                        )
                                                        .background(MhBg),
                                                )
                                                Spacer(
                                                    Modifier.width(16.dp),
                                                )
                                                Column(
                                                    Modifier.weight(1f),
                                                ) {
                                                    Text(
                                                        text = song.title,
                                                        style =
                                                            MaterialTheme
                                                                .typography
                                                                .bodyLarge,
                                                        fontWeight =
                                                            FontWeight
                                                                .Medium,
                                                        color =
                                                            MhTextPrimary,
                                                        maxLines = 1,
                                                        overflow =
                                                            TextOverflow
                                                                .Ellipsis,
                                                    )
                                                    Spacer(
                                                        Modifier
                                                            .height(4.dp),
                                                    )
                                                    Text(
                                                        text = song.artist,
                                                        style =
                                                            MaterialTheme
                                                                .typography
                                                                .bodySmall,
                                                        color =
                                                            MhTextPrimary
                                                                .copy(
                                                                    alpha =
                                                                        0.6f,
                                                                ),
                                                        maxLines = 1,
                                                        overflow =
                                                            TextOverflow
                                                                .Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                  }
                                }
                            } else {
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
                                    onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                    onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                                    onPlayNext = playNextSong,
                                    onAddToQueue = addSongToQueue,
                                    onStartRadio = startSongRadio,
                                    onWatchVideo = {
                                        onOpenVideo(song.videoId, song.title)
                                    },
                                )
                            }
                            }
                            // Albums, artists and playlists stand as
                            // Flow's card lane under the shelf header:
                            // 12dp sides, 12dp spacing, 128dp square
                            // cards, artist portraits 84dp centred.
                            if (shelf.albums.isNotEmpty() ||
                                shelf.artists.isNotEmpty() ||
                                shelf.playlists.isNotEmpty()
                            ) {
                                item {
                                    LazyRow(
                                        contentPadding = PaddingValues(
                                            horizontal = 12.dp,
                                        ),
                                        horizontalArrangement =
                                            Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.padding(
                                            bottom = 12.dp,
                                        ),
                                    ) {
                                        items(
                                            shelf.albums,
                                            key = { "album:" + it.browseId },
                                        ) { album ->
                                            TubeMusicCollectionCard(
                                                title = album.title,
                                                subtitle = album.subtitle,
                                                thumbnailUrl =
                                                    album.thumbnailUrl,
                                                round = false,
                                                onOpen = {
                                                    onOpenAlbum(
                                                        album.browseId,
                                                        album.title,
                                                    )
                                                },
                                                onLongPress = {
                                                    collectionMenu =
                                                        TubeSavedCollection(
                                                            kind =
                                                                TubeSavedCollectionKind.ALBUM,
                                                            id = album.browseId,
                                                            title = album.title,
                                                            subtitle =
                                                                album.subtitle,
                                                            thumbnailUrl =
                                                                album.thumbnailUrl,
                                                            savedAt = 0L,
                                                        )
                                                },
                                            )
                                        }
                                        items(
                                            shelf.playlists,
                                            key = {
                                                "playlist:" + it.playlistId
                                            },
                                        ) { playlist ->
                                            TubeMusicCollectionCard(
                                                title = playlist.title,
                                                subtitle =
                                                    playlist.channelName,
                                                thumbnailUrl =
                                                    playlist.thumbnailUrl,
                                                round = false,
                                                onOpen = {
                                                    onOpenPlaylist(
                                                        playlist.playlistId,
                                                        playlist.title,
                                                    )
                                                },
                                                onLongPress = {
                                                    collectionMenu =
                                                        TubeSavedCollection(
                                                            kind =
                                                                TubeSavedCollectionKind.PLAYLIST,
                                                            id =
                                                                playlist.playlistId,
                                                            title =
                                                                playlist.title,
                                                            subtitle =
                                                                playlist.channelName,
                                                            thumbnailUrl =
                                                                playlist.thumbnailUrl,
                                                            savedAt = 0L,
                                                        )
                                                },
                                            )
                                        }
                                        items(
                                            shelf.artists,
                                            key = { "artist:" + it.channelId },
                                        ) { artist ->
                                            TubeMusicCollectionCard(
                                                title = artist.name,
                                                subtitle = "",
                                                thumbnailUrl =
                                                    artist.thumbnailUrl,
                                                round = true,
                                                onOpen = {
                                                    onOpenArtist(
                                                        artist.channelId,
                                                        artist.name,
                                                    )
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            if (shelfIndex == moodsAfterIndex &&
                                pickedChip == null && moodTiles.isNotEmpty()
                            ) {
                                item {
                                    TubeMusicMoodsShelf(
                                        moodTiles, onOpenMoods, onOpenSeeAll,
                                    )
                                }
                            }
                            // Cold phone: Quick picks stands
                            // after Charts and Moods, like
                            // Flow's cold_start anchors.
                            if (shelfIndex == moodsAfterIndex &&
                                pickedChip == null && coldStart
                            ) {
                                emitQuickPicks()
                            }
                        }
                        if (coldStart && displayShelves.isEmpty()) {
                            emitQuickPicks()
                        }
                        if (home?.continuation != null) {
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
                                            onClick = { scope.launch { loadMoreShelves() } },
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
            }
            if (!searchOpen && likedSelectedIds == null) {
                FloatingActionButton(
                    onClick = onOpenRecognition,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                ) {
                    Icon(
                        Icons.Rounded.Mic,
                        contentDescription = "Recognize music",
                    )
                }
            }
        }

        // Flow's floating selection toolbar on Liked music: count,
        // then Play next, Add to queue, Add to playlist, Download
        // and Unlike for the picked songs only, inverse colours.
        val pickedLiked = likedSongs.filter {
            likedSelectedIds?.contains(it.videoId) == true
        }
        if (likedMusicOpen && pickedLiked.isNotEmpty()) {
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
                    text = pickedLiked.size.toString() + " selected",
                    color = MhBg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                IconButton(onClick = {
                    val list = pickedLiked
                    likedSelectedIds = null
                    queueSongs = TubeMusicQueueEdit.playNextAll(
                        queueSongs, currentSong?.videoId, list,
                    )
                    if (currentSong == null) {
                        currentSong = queueSongs.firstOrNull()
                    }
                    Toast.makeText(
                        toolbarContext, "Playing next", Toast.LENGTH_SHORT,
                    ).show()
                }) {
                    Icon(
                        Icons.Rounded.QueuePlayNext,
                        contentDescription = "Play next",
                        tint = MhBg,
                    )
                }
                IconButton(onClick = {
                    val list = pickedLiked
                    likedSelectedIds = null
                    queueSongs = TubeMusicQueueEdit.addAllToQueue(
                        queueSongs, currentSong?.videoId, list,
                    )
                    if (currentSong == null) {
                        currentSong = queueSongs.firstOrNull()
                    }
                    Toast.makeText(
                        toolbarContext, "Added to queue", Toast.LENGTH_SHORT,
                    ).show()
                }) {
                    Icon(
                        Icons.Rounded.AddToQueue,
                        contentDescription = "Add to queue",
                        tint = MhBg,
                    )
                }
                IconButton(onClick = { saveLikedPicked = pickedLiked }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = MhBg,
                    )
                }
                IconButton(onClick = {
                    val list = pickedLiked
                    likedSelectedIds = null
                    Toast.makeText(
                        toolbarContext,
                        "Downloading " + list.size +
                            if (list.size == 1) " song" else " songs",
                        Toast.LENGTH_SHORT,
                    ).show()
                    TubeCollectionDownloads.queueSongs(
                        toolbarContext,
                        TubeCollectionRef(
                            "LM", "Liked music", likedSongs.size,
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
                                    "Everything here is already " +
                                        "downloaded or unavailable"
                                },
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) {
                    Icon(
                        Icons.Filled.Download,
                        contentDescription = "Download",
                        tint = MhBg,
                    )
                }
                IconButton(onClick = {
                    val list = pickedLiked
                    likedSelectedIds = null
                    list.forEach { TubeMusicSaveStore.toggleLiked(it) }
                    Toast.makeText(
                        toolbarContext,
                        "Removed from likes",
                        Toast.LENGTH_SHORT,
                    ).show()
                }) {
                    Icon(
                        Icons.Rounded.HeartBroken,
                        contentDescription = "Unlike",
                        tint = MhBg,
                    )
                }
            }
        }

        // The shared mini player bar, pinned under the list while a song
        // is set; tapping it opens the full player (seek, queue, lyrics).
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
    saveLikedPicked?.let { picked ->
        TubeSaveSongsSheet(
            songs = picked,
            onDismiss = {
                saveLikedPicked = null
                likedSelectedIds = null
            },
        )
    }
}

/**
 * One song: square poster, title, artist • album • length — a tap plays it.
 * The artist and album names are tappable when the row carries their browse
 * ids ([TubeSong.artistBrowseId] / [albumBrowseId]) and a callback is given:
 * a name with no id, or no callback, is just text. [number] puts the track
 * number in front of the poster (the album page's track list); null hides it.
 * Shared with the artist and album pages — one row, not three copies.
 * When the host passes [onHideNotice] (the Categories Music charts
 * only) the row also carries the local hide menu; everywhere else —
 * artist, album, Library, queue — no callback, no menu: a place the
 * viewer went on purpose is exempt.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun TubeMusicSongRow(
    song: TubeSong,
    playing: Boolean,
    onOpen: () -> Unit,
    number: Int? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onHideNotice: ((TubeHiddenNotice) -> Unit)? = null,
    onPlayNext: ((TubeSong) -> Unit)? = null,
    onAddToQueue: ((TubeSong) -> Unit)? = null,
    onStartRadio: ((TubeSong) -> Unit)? = null,
    onWatchVideo: (() -> Unit)? = null,
    // Flow's collection selection: null = not selecting; true/false =
    // this row stands picked or not, checkbox leading, tap toggles.
    selected: Boolean? = null,
) {
    // Hide AI music (Flow): listed artists' songs do not stand.
    if (TubeSettingsStore.aiMusicBlock &&
        TubeAiList.musicBlocked(song.artistBrowseId)
    ) {
        TubeAiList.recordArtist(song.artistBrowseId, song.artist)
        return
    }
    var showMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Flow: the playing row takes its container and text colours from
    // its own cover, so the highlight is the record's colour rather
    // than the theme's. The colour is read from the image cache, so
    // it is asked for only once the cover itself has loaded.
    var coverLoaded by remember(song.thumbnailUrl) { mutableStateOf(false) }
    val highlight = if (playing) {
        rememberTubeArtworkColors(song.thumbnailUrl.takeIf { coverLoaded })
    } else {
        null
    }
    val titleColor = highlight?.onContainer ?: MhTextPrimary
    val subtitleColor = highlight?.onContainer?.copy(alpha = 0.8f) ?: MhTextSecondary
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .background(
                when {
                    selected == true -> MhTubeAccent.copy(alpha = 0.22f)
                    highlight != null -> highlight.container
                    playing -> MhCard
                    else -> Color.Transparent
                },
            )
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { if (selected != null) onOpen() else showMenu = true },
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected != null) {
            androidx.compose.material3.Checkbox(
                checked = selected,
                onCheckedChange = { onOpen() },
                colors = androidx.compose.material3.CheckboxDefaults.colors(
                    checkedColor = MhTubeAccent,
                    uncheckedColor = MhTextSecondary,
                    checkmarkColor = Color.White,
                ),
            )
        } else if (number != null) {
            Text(
                text = "$number",
                color = highlight?.accent ?: MhTextSecondary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(32.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Box(
            Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!song.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = song.thumbnailUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { coverLoaded = true },
                )
            }
            if (playing) {
                // Flow's now-playing mark: dark scrim + waveform bars.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(10, 20, 14, 24).forEach { barHeight ->
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(barHeight.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(highlight?.accent ?: MhTubeAccent),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = if (playing) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            // The subtitle's parts, in order, with the tappable ones marked.
            val segments = listOf(
                Triple(song.artist.takeIf { it.isNotBlank() }, "artist", song.artistBrowseId?.takeIf { onOpenArtist != null }),
                Triple(song.album, "album", song.albumBrowseId?.takeIf { onOpenAlbum != null }),
                Triple(song.durationText, null, null),
            ).mapNotNull { (text, tag, id) -> text?.let { Triple(it, tag, id) } }
            val downloaded = remember(song.videoId) {
                TubeDownloads.completedFor(context, song.videoId) != null
            }
            if (segments.isNotEmpty() || downloaded) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                val annotated = buildAnnotatedString {
                    segments.forEachIndexed { i, (text, tag, id) ->
                        if (i > 0) append(" • ")
                        if (tag != null && id != null) {
                            pushStringAnnotation(tag, id)
                            append(text)
                            pop()
                        } else {
                            append(text)
                        }
                    }
                }
                val hasLink = segments.any { it.second != null && it.third != null }
                if (hasLink) {
                    ClickableText(
                        text = annotated,
                        style = TextStyle(color = subtitleColor, fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        onClick = { offset ->
                            annotated.getStringAnnotations("artist", offset, offset)
                                .firstOrNull()?.let { onOpenArtist?.invoke(it.item) }
                                ?: annotated.getStringAnnotations("album", offset, offset)
                                    .firstOrNull()?.let { onOpenAlbum?.invoke(it.item) }
                        },
                    )
                } else {
                    Text(
                        text = annotated.text,
                        color = subtitleColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (downloaded) {
                    // Flow's downloaded badge: OfflinePin, 18dp,
                    // accent, 8dp after the subtitle.
                    Icon(
                        Icons.Rounded.OfflinePin,
                        contentDescription = "Downloaded",
                        tint = highlight?.accent ?: MhTubeAccent,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(18.dp),
                    )
                }
                }
            }
        }
        if (selected != null) {
            // Flow hides the row menu while selecting.
        } else if (onHideNotice != null) {
            TubeHideMenuButton(
                videoId = song.videoId,
                channelId = song.artistBrowseId,
                channelName = song.artist,
                onHideNotice = onHideNotice,
                videoTitle = song.title,
                thumbnailUrl = song.thumbnailUrl,
                durationText = song.durationText,
            )
        } else {
            IconButton(onClick = { showMenu = true }) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "More options",
                    tint = highlight?.onContainer ?: MhTextSecondary,
                )
            }
        }
    }
    if (showMenu) {
        TubeMusicSongMenuSheet(
            song = song,
            onOpen = onOpen,
            onDismiss = { showMenu = false },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onStartRadio = onStartRadio,
            onWatchVideo = onWatchVideo,
        )
    }
}

/**
 * A song's quick-actions sheet, Flow's MusicQuickActionsSheet shape:
 * artwork header, Add to playlist / Download / Share, then Playback,
 * Go to and Recommendations groups. The player's own rows (Audio
 * Effects, Sleep Timer) stand only when the player passes them, as
 * in Flow. Shared by the song row and the mini player's Options
 * long press — one sheet, not two copies. Own code.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeMusicSongMenuSheet(
    song: TubeSong,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
    onPlayNext: ((TubeSong) -> Unit)? = null,
    onAddToQueue: ((TubeSong) -> Unit)? = null,
    onStartRadio: ((TubeSong) -> Unit)? = null,
    onWatchVideo: (() -> Unit)? = null,
    onAudioEffects: (() -> Unit)? = null,
    onSleepTimer: (() -> Unit)? = null,
    crossfadePaused: Boolean? = null,
    onToggleCrossfadePause: (() -> Unit)? = null,
) {
    var showSave by remember { mutableStateOf(false) }
    var showDetails by remember(song.videoId) {
        mutableStateOf(false)
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The song's quick actions, Flow's sheet shape: header with the
    // artwork, then the rows our systems can honour today.
    val liked = TubeMusicSaveStore.isLiked(song.videoId)
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MhBg,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            if (showDetails) {
                TubeMusicDetailsPage(
                    song = song,
                    onBack = { showDetails = false },
                    onClose = onDismiss,
                )
            } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhCard),
                ) {
                    if (!song.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = song.thumbnailUrl,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (song.artist.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = song.artist,
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            // Flow's primary row: Add to playlist, Download (or
            // Downloaded, checked, doing nothing), Share.
            val downloaded = remember(song.videoId) {
                TubeDownloads.completedFor(context, song.videoId) != null
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TubeMusicPrimaryAction(
                    Icons.AutoMirrored.Outlined.PlaylistAdd,
                    "Add to playlist",
                ) {
                    onDismiss()
                    showSave = true
                }
                TubeMusicPrimaryAction(
                    if (downloaded) Icons.Filled.DownloadDone
                    else Icons.Outlined.Download,
                    if (downloaded) "Downloaded" else "Download",
                ) {
                    if (!downloaded) {
                        onDismiss()
                        Toast.makeText(
                            context, "Download started…",
                            Toast.LENGTH_SHORT,
                        ).show()
                        scope.launch {
                            val playback = TubeClient.player(song.videoId)
                            val stream = playback?.let {
                                TubeSettingsStore.downloadAudioStream(it)
                            }
                            val started =
                                if (playback != null && stream != null) {
                                    TubeDownloads.start(
                                        context, playback, stream,
                                        album = song.album.orEmpty(),
                                        lyrics = TubeDownloads
                                            .lyricsText(playback),
                                    ) != null
                                } else {
                                    false
                                }
                            if (!started) {
                                Toast.makeText(
                                    context,
                                    "The download could not be started. " +
                                        "Try again.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    }
                }
                TubeMusicPrimaryAction(Icons.Outlined.Share, "Share") {
                    onDismiss()
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            "https://music.youtube.com/watch?v=" +
                                song.videoId,
                        )
                    }
                    context.startActivity(
                        Intent.createChooser(send, song.title),
                    )
                }
            }
            TubeMusicMenuGroup("Playback")
            TubeMusicMenuRow(Icons.Filled.PlayArrow, "Play") {
                onDismiss()
                onOpen()
            }
            TubeMusicMenuRow(
                if (liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                if (liked) "Liked" else "Like",
            ) {
                TubeMusicSaveStore.toggleLiked(song)
                onDismiss()
            }
            if (onStartRadio != null) {
                TubeMusicMenuRow(
                    Icons.Outlined.Radio, "Start radio",
                    "Play a station based on this song",
                ) {
                    onDismiss()
                    onStartRadio(song)
                }
            }
            if (onPlayNext != null) {
                TubeMusicMenuRow(
                    Icons.Outlined.QueuePlayNext, "Play next",
                    "Plays after the current song",
                ) {
                    onDismiss()
                    onPlayNext(song)
                    Toast.makeText(
                        context, "Will play next", Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            if (onAddToQueue != null) {
                TubeMusicMenuRow(
                    Icons.AutoMirrored.Outlined.PlaylistPlay,
                    "Add to queue", "Add to end of queue",
                ) {
                    onDismiss()
                    onAddToQueue(song)
                    Toast.makeText(
                        context, "Added to queue", Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            if (onWatchVideo != null) {
                TubeMusicMenuRow(
                    Icons.Outlined.SmartDisplay, "Watch video",
                    "Open the music video in the video player",
                ) {
                    onDismiss()
                    onWatchVideo()
                }
            }
            // Flow's player-only rows, in its order after Watch
        // video (Cast is the accepted exception): Audio Effects
        // and Sleep Timer, shown only when the player passes them.
        if (onAudioEffects != null) {
            TubeMusicMenuRow(
                Icons.Outlined.GraphicEq, "Audio Effects",
            ) {
                onDismiss()
                onAudioEffects()
            }
        }
        if (onSleepTimer != null) {
            TubeMusicMenuRow(
                Icons.Outlined.Bedtime, "Sleep Timer",
            ) {
                onDismiss()
                onSleepTimer()
            }
        }
        // Flow's crossfade pause row, full player only (the mini
        // Options sheet never passes it): session-only, saved
        // pick untouched.
        if (crossfadePaused != null && onToggleCrossfadePause != null) {
            TubeMusicMenuRow(
                Icons.Outlined.JoinInner,
                if (crossfadePaused) "Resume crossfade"
                else "Pause crossfade",
                if (crossfadePaused) null
                else "Until MovieHouse restarts",
            ) {
                onDismiss()
                onToggleCrossfadePause()
            }
        }
        val artistId = song.artistBrowseId
            val albumId = song.albumBrowseId
            if ((artistId != null && onOpenArtist != null) ||
                (albumId != null && onOpenAlbum != null)
            ) {
                TubeMusicMenuGroup("Go to")
            }
            if (artistId != null && onOpenArtist != null) {
                TubeMusicMenuRow(
                    Icons.Outlined.Person,
                    song.artist.ifBlank { "Go to artist" },
                ) {
                    onDismiss()
                    onOpenArtist(artistId)
                }
            }
            if (albumId != null && onOpenAlbum != null) {
                TubeMusicMenuRow(
                    Icons.Outlined.Album,
                    song.album?.ifBlank { null } ?: "View album",
                ) {
                    onDismiss()
                    onOpenAlbum(albumId)
                }
            }
            // Flow's Recommendations rows, on this phone's own
            // hide store (no YouTube account to signal): Not
            // interested hides this song, Don't recommend hides
            // the artist's channel. Both undoable in Settings.
            TubeMusicMenuGroup("Recommendations")
            TubeMusicMenuRow(
                Icons.Outlined.ThumbDown, "Not interested",
                "Show less from this artist for a while",
            ) {
                onDismiss()
                TubeHiddenStore.hideVideo(song.videoId)
                Toast.makeText(
                    context,
                    "You'll see less of " +
                        song.artist.ifBlank { "this artist" },
                    Toast.LENGTH_SHORT,
                ).show()
            }
            if (!artistId.isNullOrBlank() && song.artist.isNotBlank()) {
                TubeMusicMenuRow(
                    Icons.Outlined.Block,
                    "Don't recommend " + song.artist,
                    "Never suggest this artist again",
                ) {
                    onDismiss()
                    TubeHiddenStore.hideChannel(artistId, song.artist)
                    Toast.makeText(
                        context,
                        song.artist + " won't be recommended anymore",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
            // Flow's More group: its one row opens Details.
            TubeMusicMenuGroup("More")
            TubeMusicMenuRow(Icons.Outlined.Info, "Details") {
                showDetails = true
            }
            }
        }
    }
    if (showSave) {
    TubeSaveSheet(
        video = TubeVideo(
            videoId = song.videoId,
            title = song.title,
            channelName = song.artist,
            channelId = song.artistBrowseId,
            thumbnailUrl = song.thumbnailUrl,
            durationText = song.durationText,
            viewCountText = null,
            publishedText = null,
        ),
            onDismiss = { showSave = false },
        )
    }
}


/** Details already gathered this run, so reopening asks nothing again
 * (Flow keeps its MediaInfo the same way). */
private val tubeMediaDetailsCache = mutableMapOf<String, TubeMediaDetails>()

/**
 * A song's Details page inside its quick-actions sheet, Flow's page:
 * a back-and-close header, then each fact as a row (value over its
 * label, copy mark at the end) that copies its value when tapped.
 * The rows stand in Flow's order and only where a fact stands; while
 * the answers load, the song's own known facts already show and a
 * spinner stands under them.
 */
@Composable
internal fun TubeMusicDetailsPage(
    song: TubeSong,
    onBack: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var details by remember(song.videoId) {
        mutableStateOf(tubeMediaDetailsCache[song.videoId])
    }
    var loading by remember(song.videoId) {
        mutableStateOf(details == null)
    }
    LaunchedEffect(song.videoId) {
        if (details == null) {
            val loaded = TubeClient.mediaDetails(song.videoId)
            tubeMediaDetailsCache[song.videoId] = loaded
            details = loaded
            loading = false
        }
    }
    // Flow's sheet header measures: start/end 16dp, bottom 6dp,
    // back button with 4dp end padding, titleLarge bold title,
    // 40dp close button, divider at 0.2 alpha under it.
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.padding(end = 4.dp),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
            )
        }
        Text(
            text = "Details",
            color = MhTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Close",
                tint = MhTextPrimary,
            )
        }
    }
    HorizontalDivider(
        color = MhTextSecondary.copy(alpha = 0.2f),
    )
    val numbers = java.text.NumberFormat.getIntegerInstance()
    val info = details
    val duration = info?.durationSeconds?.let { total ->
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val secs = total % 60
        if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, secs)
        } else {
            "%d:%02d".format(minutes, secs)
        }
    } ?: song.durationText
    val lines = listOf(
        "Title" to (info?.title ?: song.title),
        "Artist" to (info?.author ?: song.artist),
        "Album" to song.album?.takeIf { it.isNotBlank() },
        "Views" to info?.viewCount?.let { numbers.format(it) },
        "Likes" to info?.likeCount?.let { numbers.format(it) },
        "Dislikes" to info?.dislikeCount?.let { numbers.format(it) },
        "Subscribers" to info?.subscribers,
        "Duration" to duration,
        "Uploaded" to info?.uploadDate,
        "Video ID" to song.videoId,
        "Channel ID" to (info?.authorId ?: song.artistBrowseId),
        "Quality" to info?.qualityLabel,
        "iTag" to info?.itag?.toString(),
        "Mime Type" to info?.mimeType,
        "Bitrate" to info?.bitrate?.let {
            numbers.format(it / 1000) + " kbps"
        },
        "Sample Rate" to info?.sampleRate?.let {
            numbers.format(it.toLong()) + " Hz"
        },
        "File Size" to info?.contentLength?.let {
            android.text.format.Formatter.formatShortFileSize(context, it)
        },
    )
    // Flow's segmented group: 12dp side padding, 2dp gap, outer
    // corners 16dp and inner corners 4dp (Material's segmented
    // list measures), row padding 16dp by 14dp, value over label.
    val shown = lines.filter { !it.second.isNullOrBlank() }
    Column(
        Modifier.padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        shown.forEachIndexed { index, (label, value) ->
            val top = if (index == 0) 16.dp else 4.dp
            val bottom = if (index == shown.lastIndex) 16.dp else 4.dp
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(
                        RoundedCornerShape(
                            topStart = top, topEnd = top,
                            bottomStart = bottom, bottomEnd = bottom,
                        ),
                    )
                    .background(MhCard)
                    .clickable {
                        val cm = context.getSystemService(
                            android.content.Context.CLIPBOARD_SERVICE,
                        ) as android.content.ClipboardManager
                        cm.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                label, value,
                            ),
                        )
                        if (android.os.Build.VERSION.SDK_INT <
                            android.os.Build.VERSION_CODES.TIRAMISU
                        ) {
                            Toast.makeText(
                                context, "Copied " + label,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = value!!,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                    )
                    Text(
                        text = label,
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = null,
                    tint = MhTextSecondary,
                )
            }
        }
    }
    if (loading) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(color = MhTubeAccent)
        }
    }
}

/**
 * An album or playlist's long-press menu, Flow's
 * MusicCollectionQuickActionsSheet shape: header, Play / Shuffle /
 * Start radio, then Add to library (Saved to library once kept),
 * Share, Open. Play and Shuffle fetch the collection's songs;
 * radio starts from its first song. Own code.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeMusicCollectionMenuSheet(
    target: TubeSavedCollection,
    onDismiss: () -> Unit,
    onPlay: (List<TubeSong>, Boolean) -> Unit,
    onStartRadio: (TubeSong) -> Unit,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = TubeMusicSaveStore.isSaved(target.kind, target.id)
    fun play(shuffle: Boolean, radio: Boolean) {
        onDismiss()
        scope.launch {
            val browseId = if (
                target.kind == TubeSavedCollectionKind.ALBUM
            ) {
                target.id
            } else {
                "VL" + target.id
            }
            val songs = TubeClient.musicAlbum(browseId)?.songs.orEmpty()
            if (songs.isEmpty()) {
                Toast.makeText(
                    context,
                    "Could not load this collection. Try again.",
                    Toast.LENGTH_LONG,
                ).show()
            } else if (radio) {
                onStartRadio(songs.first())
            } else {
                onPlay(songs, shuffle)
            }
        }
    }
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
        ),
        containerColor = MhBg,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhCard),
                ) {
                    if (!target.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = target.thumbnailUrl,
                            contentDescription = target.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = target.title,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (target.subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = target.subtitle,
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                TubeMusicPrimaryAction(
                    Icons.Filled.PlayArrow, "Play",
                ) { play(shuffle = false, radio = false) }
                TubeMusicPrimaryAction(
                    Icons.Outlined.Shuffle, "Shuffle",
                ) { play(shuffle = true, radio = false) }
                TubeMusicPrimaryAction(
                    Icons.Outlined.Radio, "Start radio",
                ) { play(shuffle = false, radio = true) }
            }
            TubeMusicMenuRow(
                if (saved) Icons.Filled.Bookmark
                else Icons.Outlined.BookmarkBorder,
                if (saved) "Saved to library" else "Add to library",
            ) {
                TubeMusicSaveStore.toggleCollection(
                    target.kind, target.id, target.title,
                    target.subtitle, target.thumbnailUrl,
                )
                onDismiss()
            }
            TubeMusicMenuRow(Icons.Outlined.Share, "Share") {
                onDismiss()
                val url = if (
                    target.kind == TubeSavedCollectionKind.ALBUM
                ) {
                    "https://music.youtube.com/browse/" + target.id
                } else {
                    "https://music.youtube.com/playlist?list=" +
                        target.id
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                }
                context.startActivity(
                    Intent.createChooser(send, target.title),
                )
            }
            TubeMusicMenuRow(
                Icons.AutoMirrored.Outlined.OpenInNew, "Open",
            ) {
                onDismiss()
                onOpen()
            }
        }
    }
}

/** One row of the song quick-actions sheet. */
@Composable
private fun TubeMusicMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    supporting: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextPrimary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = label, color = MhTextPrimary, fontSize = 16.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (supporting != null) {
                Text(
                    text = supporting, color = MhTextSecondary,
                    fontSize = 12.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A group title in the song menu (Flow: Playback, Go to, ...). */
@Composable
private fun TubeMusicMenuGroup(title: String) {
    Text(
        text = title,
        color = MhTextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

/** One of the song menu's three primary actions (Flow's top row). */
@Composable
private fun TubeMusicPrimaryAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard)
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(text = label, color = MhTextPrimary, fontSize = 12.sp)
    }
}

/**
 * Music search's body: idle / loading / failed / no-results in plain
 * words, else the answer's own grouping — Songs (a tap plays, the
 * result songs are the queue), Albums and Artists (a tap opens the
 * page) — with Load more while a next page exists.
 */
@Composable
private fun TubeMusicSearchBody(
    query: String,
    result: TubeMusicSearchResult?,
    loading: Boolean,
    paging: Boolean,
    failed: Boolean,
    currentSong: TubeSong?,
    isPlaying: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenSong: (TubeSong) -> Unit,
    onOpenArtist: (browseId: String, name: String) -> Unit,
    onOpenAlbum: (browseId: String, title: String) -> Unit,
    onPlayNext: ((TubeSong) -> Unit)? = null,
    onAddToQueue: ((TubeSong) -> Unit)? = null,
    onStartRadio: ((TubeSong) -> Unit)? = null,
    onWatchVideo: ((TubeSong) -> Unit)? = null,
    onCollectionMenu: ((TubeSavedCollection) -> Unit)? = null,
) {
    val empty = result == null ||
        (result.songs.isEmpty() && result.albums.isEmpty() && result.artists.isEmpty())
    when {
        loading && empty -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
        failed -> TubeMusicError(title = "Could not search music", onRetry = onRetry)
        query.length < 2 -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = if (query.length == 1) "Keep typing" else "Search music",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (query.length == 1) "Search starts at two letters."
                else "Search songs, albums and artists.",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        empty -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = "No results",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Nothing found for \"$query\". Try different words.",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        else -> {
            val found = result ?: return
            LazyColumn(Modifier.fillMaxSize()) {
                if (found.songs.isNotEmpty()) {
                    item { TubeMusicSectionTitle("Songs") }
                    items(found.songs, key = { "song:" + it.videoId }) { song ->
                        TubeMusicSongRow(
                            song = song,
                            playing = currentSong?.videoId == song.videoId && isPlaying,
                            onOpen = { onOpenSong(song) },
                            onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                            onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                            onPlayNext = onPlayNext,
                            onAddToQueue = onAddToQueue,
                            onStartRadio = onStartRadio,
                            onWatchVideo = onWatchVideo?.let { watch ->
                                { watch(song) }
                            },
                        )
                    }
                }
                if (found.albums.isNotEmpty()) {
                    item { TubeMusicSectionTitle("Albums") }
                    items(found.albums, key = { "album:" + it.browseId }) { album ->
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
                }
                if (found.artists.isNotEmpty()) {
                    item { TubeMusicSectionTitle("Artists") }
                    items(found.artists, key = { "artist:" + it.channelId }) { artist ->
                        TubeMusicBrowseRow(
                            title = artist.name,
                            subtitle = artist.subscriberText ?: "",
                            thumbnailUrl = artist.thumbnailUrl,
                            round = true,
                            onOpen = { onOpenArtist(artist.channelId, artist.name) },
                        )
                    }
                }
                if (found.continuation != null) {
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
                                    onClick = onLoadMore,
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
}

/** A Music search section heading ("Songs", "Albums", "Artists"). */
@Composable
internal fun TubeMusicSectionTitle(title: String) {
    Text(
        text = title,
        color = MhTextPrimary,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
    )
}

/**
 * A section heading with its shelf's See all door beside it, when the
 * answer published one — the door opens the generic Music browse page
 * under the shelf's own title. No door, just the heading. Shared by
 * every Music shelf: home, browse, artist, album and charts alike.
 */
@Composable
internal fun TubeMusicSectionHeaderWithSeeAll(
    title: String,
    door: TubeMusicBrowseDoor?,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (door != null) {
            IconButton(onClick = { onOpenSeeAll(door.browseId, door.params, door.title) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "See all",
                    tint = MhTextSecondary,
                )
            }
        }
    }
}

/**
 * One collection card in a Music home shelf lane, Flow's measures:
 * 128dp square artwork (the BIG grid default) with large corners, or
 * an 84dp round artist portrait centred over its name; 6dp from
 * artwork to title, title one line, subtitle one line under it.
 */
/** Flow's artist portrait wears Material's 9-sided cookie shape
 *  (flowArtistShape). Our material3 does not publish MaterialShapes,
 *  so the same shape is built with the graphics-shapes library at
 *  the published cookie measures, normalised to the unit square. */
private val tubeArtistCookiePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(
        numVerticesPerRadius = 9,
        innerRadius = 0.8f,
        rounding = CornerRounding(radius = 0.5f, smoothing = 1f),
    ).normalized()
}

private fun tubeArtistCookieShape() = GenericShape { size, _ ->
    val path = tubeArtistCookiePolygon.toPath()
    path.transform(
        android.graphics.Matrix().apply { setScale(size.width, size.height) },
    )
    addPath(path.asComposePath())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TubeMusicCollectionCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    round: Boolean,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val artSize = if (round) 84.dp else 128.dp
    Column(
        horizontalAlignment = if (round) {
            Alignment.CenterHorizontally
        } else {
            Alignment.Start
        },
        modifier = Modifier
            .width(artSize)
            .combinedClickable(
                onClick = { onOpen() },
                onLongClick = onLongPress,
            ),
    ) {
        Box(
            Modifier
                .size(artSize)
                .clip(
                    if (round) {
                        tubeArtistCookieShape()
                    } else {
                        RoundedCornerShape(16.dp)
                    },
                )
                .background(MhCard),
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (round) TextAlign.Center else TextAlign.Start,
        )
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (round) TextAlign.Center else TextAlign.Start,
            )
        }
    }
}

/** One album or artist from Music search: poster (round for an artist), name, subtitle.
 *  An album/playlist row long-presses into the collection menu
 *  (Flow); an artist row is given none. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TubeMusicBrowseRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    round: Boolean,
    onOpen: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .combinedClickable(
                onClick = { onOpen() },
                onLongClick = onLongPress,
            )
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(if (round) CircleShape else RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The Music home (or a Music search) did not answer: plain words + Retry. */
@Composable
internal fun TubeMusicError(title: String = "Could not load music", onRetry: () -> Unit) {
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

/** The mini player clock: ms → m:ss (or h:mm:ss). Shared with the audio mini player. */
internal fun fmtMusicTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * Flow's moods shelf in the Music feed: navigate header (12dp sides
 * and vertical, arrow at the end, whole row opens the moods page),
 * then a three-row horizontal grid of 56dp tiles, two columns wide
 * on a phone, 12dp gaps and side padding. Tiles keep our card with
 * the server stripe; Flow cycles tonal containers we do not have.
 */
@Composable
private fun TubeMusicMoodsShelf(
    moodTiles: List<dev.sourovstore.moviehouse.data.TubeMoodItem>,
    onOpenMoods: () -> Unit,
    onOpenSeeAll: (browseId: String, params: String?, title: String) -> Unit,
) {
    if (moodTiles.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpenMoods() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Moods & genres",
            color = MhTextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = "Moods & genres",
            tint = MhTextSecondary,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellWidth = (maxWidth - 12.dp * 2 - 12.dp) / 2
        LazyHorizontalGrid(
            rows = GridCells.Fixed(3),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp * 3 + 12.dp * 2),
        ) {
            gridItems(moodTiles, key = { it.browseId + it.title }) { mood ->
                Row(
                    Modifier
                        .width(cellWidth)
                        .height(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhCard)
                        .clickable {
                            onOpenSeeAll(mood.browseId, mood.params, mood.title)
                        }
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(
                                mood.stripeColor
                                    ?.let { Color(it.toInt()) }
                                    ?: MhTubeAccent,
                            ),
                    )
                    Text(
                        text = mood.title,
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
    }
}
