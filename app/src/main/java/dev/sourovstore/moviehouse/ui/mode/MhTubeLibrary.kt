package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.PermMedia
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.StickyNote2
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.asComposePath
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — LIBRARY TAB, Flow-shaped (2026-12-18 round)
 * =============================================================================
 * Flow's Library (LibraryScreen / LibraryShelf / LibraryShelfCards /
 * LibraryNavigationRow, read first; own code, no GPL copy) is not a stack of
 * full lists: a Recap entry card on top, then one horizontal shelf per
 * section — 20dp accent icon + bold title + chevron header, 220dp video
 * cards (16:9 art, duration badge, one-line semibold title, channel under
 * it), square album cards for music, an empty shelf as a surface card with
 * the message inside — and a "Settings & Data" block of navigation rows
 * (48dp circle icon, semibold title, subtitle, chevron).
 *
 * Our sections in Flow's order, from the stores we have: History,
 * Playlists (the viewer's local lists plus saved albums/playlists),
 * Liked music, Downloads, Saved Shorts (the Shorts liked on the reel),
 * then Settings & Data with Notes. Flow also has Watch Later, Liked
 * videos and Local media shelves; we have no such stores yet, so those
 * shelves are a named gap, not faked. Shelf headers carry no chevron
 * where we have no section page to open (History/Playlists keep their
 * Clear all / New playlist actions instead).
 */
internal object TubeLibraryMemory {
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}

@Composable
fun TubeLibraryScreen(
    reselectTick: Int = 0,
    onOpenVideo: (video: TubeVideo) -> Unit,
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit = { _, _ -> },
    onOpenNotes: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenMusicArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
) {
    val history = TubeHistoryStore.history
    val savedShorts = TubePlaylistStore.videosOf(
        TubePlaylistStore.SAVED_SHORTS_ID,
    )
    val likedSongs = TubeMusicSaveStore.likedSongs
    val savedCollections = TubeMusicSaveStore.collections
    val playlists = TubePlaylistStore.videoPlaylists
    val watchLater = TubePlaylistStore.videosOf(
        TubePlaylistStore.WATCH_LATER_ID,
    )
    val likedVideos = TubePlaylistStore.videosOf(
        TubePlaylistStore.LIKED_VIDEOS_ID,
    )
    val libraryContext = LocalContext.current
    val downloadsRevision = Downloads.revision
    val libraryDownloads = remember(downloadsRevision) {
        TubeDownloads.all(libraryContext)
    }
    // Flow: the library is empty only when every section count is
    // zero, downloads included; then no shelves stand at all.
    val libraryEmpty = history.isEmpty() && playlists.isEmpty() &&
        savedCollections.isEmpty() && watchLater.isEmpty() &&
        likedVideos.isEmpty() && likedSongs.isEmpty() &&
        libraryDownloads.isEmpty() && savedShorts.isEmpty()
    val notes = TubeNoteStore.notes
    var createOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var playlistsOpen by remember { mutableStateOf(false) }
    var localMediaOpen by remember { mutableStateOf(false) }
    var downloadsOpen by remember { mutableStateOf(false) }
    var savedShortsOpen by remember { mutableStateOf(false) }
    // Flow's shelves stand as placeholders while their rows land
    // (its flows start empty); ours read local stores, so the
    // placeholder stands for the first frame only, no timer.
    var shelvesReady by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shelvesReady = true }
    var currentSong by remember { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember { mutableStateOf(false) }
    val audioControl = remember { TubeAudioControl() }

    if (createOpen) {
        TubeCreatePlaylistDialog(onDismiss = { createOpen = false })
    }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeLibraryMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeLibraryMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeLibraryMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeLibraryMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // Tab reselect (Flow): Library only goes back to its top.
    LaunchedEffect(reselectTick) {
        if (reselectTick == 0) return@LaunchedEffect
        listState.animateScrollToItem(0)
    }

    if (historyOpen) {
        TubeHistoryPage(
            onBack = { historyOpen = false },
            onOpenVideo = onOpenVideo,
        )
        return
    }
    if (localMediaOpen) {
        TubeLocalMediaPage(onBack = { localMediaOpen = false })
        return
    }
    if (savedShortsOpen) {
        TubeSavedShortsPage(
            onBack = { savedShortsOpen = false },
            onOpenVideo = onOpenVideo,
        )
        return
    }
    if (downloadsOpen) {
        TubeDownloadsPage(
            onBack = { downloadsOpen = false },
            onOpenVideo = onOpenVideo,
        )
        return
    }
    if (playlistsOpen) {
        TubePlaylistsPage(
            onBack = { playlistsOpen = false },
            onNewPlaylist = { createOpen = true },
            onOpenLocalPlaylist = onOpenLocalPlaylist,
            onOpenMusicAlbum = onOpenMusicAlbum,
            onOpenPlaylist = onOpenPlaylist,
        )
        if (createOpen) {
            TubeCreatePlaylistDialog(onDismiss = { createOpen = false })
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Recap entry card, Flow's top card.
            item {
                val recapLine =
                    "What you watched and listened to, month by month"
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(MhCard)
                        .clickable { onOpenRecap() }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(recapBadgeShape())
                            .background(MhTubeAccent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Insights,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "MH Tube Recap",
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = recapLine,
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MhTextSecondary,
                    )
                }
            }

            if (!TubeSettingsStore.libraryPreviews) {
                // Flow with previews off: no shelves, no empty state,
                // the "Your Content" section list with counts.
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = "Your Content",
                            color = MhTubeAccent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(
                                horizontal = 8.dp, vertical = 8.dp,
                            ),
                        )
                        if (TubeSettingsStore.showHistoryShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.History,
                                title = "History",
                                subtitle = when (history.size) {
                                    1 -> "1 item"
                                    else -> "${history.size} items"
                                },
                                onClick = { historyOpen = true },
                            )
                        }
                        if (TubeSettingsStore.showPlaylistsShelf) {
                            val count = playlists.size +
                                savedCollections.size
                            TubeLibraryNavRow(
                                icon = Icons.AutoMirrored.Outlined
                                    .PlaylistPlay,
                                title = "Playlists",
                                subtitle = when (count) {
                                    1 -> "1 playlist"
                                    else -> "$count playlists"
                                },
                                onClick = { playlistsOpen = true },
                            )
                        }
                        if (TubeSettingsStore.showWatchLaterShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.WatchLater,
                                title = "Watch Later",
                                subtitle = when (watchLater.size) {
                                    1 -> "1 video"
                                    else -> "${watchLater.size} videos"
                                },
                                onClick = {
                                    onOpenLocalPlaylist(
                                        TubePlaylistStore.WATCH_LATER_ID,
                                        "Watch Later",
                                    )
                                },
                            )
                        }
                        if (TubeSettingsStore.showLikedVideosShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.ThumbUp,
                                title = "Liked videos",
                                subtitle = when (likedVideos.size) {
                                    1 -> "1 video"
                                    else -> "${likedVideos.size} videos"
                                },
                                onClick = {
                                    onOpenLocalPlaylist(
                                        TubePlaylistStore.LIKED_VIDEOS_ID,
                                        "Liked videos",
                                    )
                                },
                            )
                        }
                        if (TubeSettingsStore.showLikedMusicShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.FavoriteBorder,
                                title = "Liked music",
                                subtitle = when (likedSongs.size) {
                                    1 -> "1 song"
                                    else -> "${likedSongs.size} songs"
                                },
                                onClick = {
                                    if (likedSongs.isNotEmpty()) {
                                        queueSongs = likedSongs
                                        currentSong = likedSongs.first()
                                    }
                                },
                            )
                        }
                        if (TubeSettingsStore.showDownloadsShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.Download,
                                title = "Downloads",
                                subtitle = when (libraryDownloads.size) {
                                    0 -> "No downloads yet"
                                    1 -> "1 item"
                                    else -> "${libraryDownloads.size} items"
                                },
                                onClick = { downloadsOpen = true },
                            )
                        }
                        if (TubeSettingsStore.effectiveSavedShortsShelf) {
                            TubeLibraryNavRow(
                                icon = Icons.Outlined.VideoLibrary,
                                title = "Saved Shorts",
                                subtitle = when (savedShorts.size) {
                                    1 -> "1 Short"
                                    else -> "${savedShorts.size} Shorts"
                                },
                                onClick = { savedShortsOpen = true },
                            )
                        }
                    }
                }
            } else if (!shelvesReady && !libraryEmpty) {
                if (TubeSettingsStore.showHistoryShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.Outlined.History,
                        title = "History",
                    )
                    TubeLibraryShelfSkeleton()
                }
                if (TubeSettingsStore.showPlaylistsShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.AutoMirrored.Outlined.PlaylistPlay,
                        title = "Playlists",
                    )
                    TubeLibraryShelfSkeleton()
                }
                if (TubeSettingsStore.showWatchLaterShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.Outlined.WatchLater,
                        title = "Watch Later",
                    )
                    TubeLibraryShelfSkeleton()
                }
                if (TubeSettingsStore.showLikedVideosShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.Outlined.ThumbUp,
                        title = "Liked videos",
                    )
                    TubeLibraryShelfSkeleton()
                }
                if (TubeSettingsStore.showLikedMusicShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = "Liked music",
                    )
                    TubeLibraryShelfSkeleton()
                }
                if (TubeSettingsStore.effectiveSavedShortsShelf) item {
                    TubeLibraryShelfHeader(
                        icon = Icons.Outlined.VideoLibrary,
                        title = "Saved Shorts",
                    )
                    TubeLibraryShelfSkeleton(portrait = true)
                }
            } else if (libraryEmpty) {
                item { TubeLibraryEmptyState() }
            } else {
            // History shelf.
            if (TubeSettingsStore.showHistoryShelf && history.isNotEmpty()) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.History,
                    title = "History",
                    actionLabel = if (history.isNotEmpty()) "Clear all" else null,
                    onAction = { TubeHistoryStore.clear() },
                    onOpenPage = { historyOpen = true },
                )
                if (history.isEmpty()) {
                    TubeLibraryEmptyShelf("Videos you watch will collect here.")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(history, key = { it.videoId }) { entry ->
                            val video = entry.toVideo(formatWatchedAt(entry.watchedAt))
                            TubeLibraryVideoCard(
                                video = video,
                                subtitle = video.channelName.ifBlank { formatWatchedAt(entry.watchedAt) },
                                onOpen = { onOpenVideo(video) },
                                onRemove = { TubeHistoryStore.remove(entry.videoId) },
                            )
                        }
                    }
                }
            }

            // Playlists shelf: local lists first, then saved albums/playlists.
            if (TubeSettingsStore.showPlaylistsShelf &&
                (playlists.isNotEmpty() || savedCollections.isNotEmpty())
            ) item {
                TubeLibraryShelfHeader(
                    icon = Icons.AutoMirrored.Outlined.PlaylistPlay,
                    title = "Playlists",
                    actionLabel = "New playlist",
                    onAction = { createOpen = true },
                    onOpenPage = { playlistsOpen = true },
                )
                if (playlists.isEmpty() && savedCollections.isEmpty()) {
                    TubeLibraryEmptyShelf("Playlists you create or save will collect here.")
                } else {
                    val firstArt = remember(playlists) {
                        TubePlaylistStore.allItems()
                            .groupBy { it.playlistId }
                            .mapValues { (_, items) -> items.firstOrNull()?.thumbnailUrl }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(playlists, key = { "list:" + it.playlistId }) { list ->
                            val count = TubePlaylistStore.videoCount(list.playlistId)
                            TubeLibraryArtCard(
                                title = list.name,
                                subtitle = "$count ${if (count == 1) "video" else "videos"}",
                                thumbnailUrl = firstArt[list.playlistId],
                                width = 220.dp,
                                aspect = 16f / 9f,
                                badge = count.toString(),
                                onOpen = { onOpenLocalPlaylist(list.playlistId, list.name) },
                            )
                        }
                        items(
                            savedCollections,
                            key = { "saved:" + it.kind.name + ":" + it.id },
                        ) { collection ->
                            TubeLibraryArtCard(
                                title = collection.title,
                                subtitle = if (collection.kind == TubeSavedCollectionKind.ALBUM) {
                                    "Album"
                                } else {
                                    "Playlist"
                                },
                                thumbnailUrl = collection.thumbnailUrl,
                                width = 124.dp,
                                aspect = 1f,
                                badge = null,
                                onOpen = {
                                    if (collection.kind == TubeSavedCollectionKind.ALBUM) {
                                        onOpenMusicAlbum(collection.id, collection.title)
                                    } else {
                                        onOpenPlaylist(collection.id, collection.title)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Watch Later shelf (Flow's order: after Playlists).
            if (TubeSettingsStore.showWatchLaterShelf &&
                watchLater.isNotEmpty()
            ) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.WatchLater,
                    title = "Watch Later",
                    actionLabel = if (watchLater.isNotEmpty()) "See all" else null,
                    onAction = {
                        onOpenLocalPlaylist(
                            TubePlaylistStore.WATCH_LATER_ID, "Watch Later",
                        )
                    },
                )
                if (watchLater.isEmpty()) {
                    TubeLibraryEmptyShelf(
                        "Save a video to Watch Later and it will stand here.",
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(watchLater, key = { "wl:" + it.videoId }) { video ->
                            TubeLibraryVideoCard(
                                video = video,
                                subtitle = video.channelName,
                                onOpen = { onOpenVideo(video) },
                                onRemove = {
                                    TubePlaylistStore.remove(
                                        TubePlaylistStore.WATCH_LATER_ID,
                                        video.videoId,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // Liked videos shelf (Flow's order: before Liked music).
            if (TubeSettingsStore.showLikedVideosShelf &&
                likedVideos.isNotEmpty()
            ) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.ThumbUp,
                    title = "Liked videos",
                    actionLabel = if (likedVideos.isNotEmpty()) "See all" else null,
                    onAction = {
                        onOpenLocalPlaylist(
                            TubePlaylistStore.LIKED_VIDEOS_ID, "Liked videos",
                        )
                    },
                )
                if (likedVideos.isEmpty()) {
                    TubeLibraryEmptyShelf(
                        "Videos you like on the watch page will collect here.",
                    )
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(likedVideos, key = { "ll:" + it.videoId }) { video ->
                            TubeLibraryVideoCard(
                                video = video,
                                subtitle = video.channelName,
                                onOpen = { onOpenVideo(video) },
                                onRemove = {
                                    dev.sourovstore.moviehouse.data
                                        .TubeReactionStore.unlike(video.videoId)
                                },
                            )
                        }
                    }
                }
            }

            // Liked music shelf: square album cards, a tap plays audio only.
            if (TubeSettingsStore.showLikedMusicShelf &&
                likedSongs.isNotEmpty()
            ) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = "Liked music",
                )
                if (likedSongs.isEmpty()) {
                    TubeLibraryEmptyShelf("Songs you like in the music player will collect here.")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(likedSongs, key = { "likedsong:" + it.videoId }) { song ->
                            TubeLibraryArtCard(
                                title = song.title,
                                subtitle = song.artist,
                                thumbnailUrl = song.thumbnailUrl,
                                width = 124.dp,
                                aspect = 1f,
                                badge = song.durationText,
                                playing = currentSong?.videoId == song.videoId && isPlaying,
                                onOpen = {
                                    if (currentSong?.videoId == song.videoId) {
                                        audioControl.togglePlay?.invoke()
                                    } else {
                                        queueSongs = likedSongs
                                        currentSong = song
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Downloads: the engine's own rows (progress, pause/resume/delete).
            if (TubeSettingsStore.showDownloadsShelf) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.Download,
                    title = "Downloads",
                    onOpenPage = { downloadsOpen = true },
                )
                TubeDownloadsSection(onOpenVideo = onOpenVideo)
            }

            // Saved Shorts shelf: portrait cards.
            if (TubeSettingsStore.effectiveSavedShortsShelf &&
                savedShorts.isNotEmpty()
            ) item {
                TubeLibraryShelfHeader(
                    icon = Icons.Outlined.VideoLibrary,
                    title = "Saved Shorts",
                )
                if (savedShorts.isEmpty()) {
                    TubeLibraryEmptyShelf("No saved shorts yet")
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(savedShorts, key = { it.videoId }) { video ->
                            TubeLibraryArtCard(
                                title = rememberTubeDisplayTitle(video),
                                subtitle = video.channelName,
                                thumbnailUrl = video.thumbnailUrl,
                                width = 128.dp,
                                aspect = 9f / 16f,
                                badge = null,
                                titleLines = 2,
                                onOpen = { onOpenVideo(video) },
                                onRemove = {
                                    TubePlaylistStore.remove(
                                        TubePlaylistStore.SAVED_SHORTS_ID,
                                        video.videoId,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            }
            // Settings & Data (Flow): Local media, Notes, Settings;
            // an empty library also keeps its Downloads door here.
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        text = "Settings & Data",
                        color = MhTubeAccent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                    if (libraryEmpty &&
                        TubeSettingsStore.libraryPreviews &&
                        TubeSettingsStore.showDownloadsShelf
                    ) {
                        TubeLibraryNavRow(
                            icon = Icons.Outlined.Download,
                            title = "Downloads",
                            subtitle = "No downloads yet",
                            onClick = { downloadsOpen = true },
                        )
                    }
                    TubeLibraryNavRow(
                        icon = Icons.Outlined.PermMedia,
                        title = "Local media",
                        subtitle = "Play videos and music on this device",
                        onClick = { localMediaOpen = true },
                    )
                    TubeLibraryNavRow(
                        icon = Icons.Outlined.StickyNote2,
                        title = "Notes",
                        subtitle = if (notes.isEmpty()) {
                            "Your notes on videos and channels"
                        } else {
                            "${notes.size} ${if (notes.size == 1) "note" else "notes"}"
                        },
                        onClick = onOpenNotes,
                    )
                    TubeLibraryNavRow(
                        icon = Icons.Outlined.Settings,
                        title = "Settings",
                        subtitle = "Playback, downloads, appearance and data",
                        onClick = onOpenSettings,
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        TubeAudioMiniPlayer(
            song = currentSong,
            onClose = { currentSong = null },
            onPlayingChanged = { isPlaying = it },
            control = audioControl,
            queueSongs = queueSongs,
            onSongChange = { currentSong = it },
            onOpenArtist = { id -> onOpenMusicArtist(id, currentSong?.artist.orEmpty()) },
            onOpenAlbum = { id -> onOpenMusicAlbum(id, currentSong?.album.orEmpty()) },
        )
    }
}

/** Flow's whole-library empty state: 96dp icon container, centred words. */
@Composable
private fun TubeLibraryEmptyState() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MhCard),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = MhTextSecondary,
                    modifier = Modifier.size(44.dp),
                )
            }
            Text(
                text = "Your library is empty",
                color = MhTextSecondary,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Videos and music you watch, like, save or " +
                    "download will collect here.",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Flow's shelf header: 20dp accent icon, bold title, action or chevron at the end. */
@Composable
private fun TubeLibraryShelfHeader(
    icon: ImageVector,
    title: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    onOpenPage: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MhTubeAccent,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onOpenPage != null) {
                        Modifier.clickable { onOpenPage() }
                    } else {
                        Modifier
                    },
                ),
        )
        if (onOpenPage != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = Modifier.clickable { onOpenPage() },
            )
        }
        if (actionLabel != null) {
            Text(
                text = actionLabel,
                color = MhTubeAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { onAction() },
            )
        }
    }
}

/** An empty shelf: Flow's surface card with the message inside. */
@Composable
private fun TubeLibraryEmptyShelf(message: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MhCard),
    ) {
        Text(
            text = message,
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(16.dp),
        )
    }
}

/** Flow's 220dp shelf video card: 16:9 art, badge, one-line title, channel. */
@Composable
private fun TubeLibraryVideoCard(
    video: TubeVideo,
    subtitle: String,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    TubeLibraryArtCard(
        title = rememberTubeDisplayTitle(video),
        subtitle = subtitle,
        thumbnailUrl = video.thumbnailUrl,
        width = 220.dp,
        aspect = 16f / 9f,
        badge = if (video.isLive) "LIVE" else video.durationText,
        badgeRed = video.isLive,
        onOpen = onOpen,
        onRemove = onRemove,
    )
}

@Composable
private fun TubeLibraryArtCard(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    width: androidx.compose.ui.unit.Dp,
    aspect: Float,
    badge: String?,
    badgeRed: Boolean = false,
    titleLines: Int = 1,
    playing: Boolean = false,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Column(
        Modifier
            .width(width)
            .clickable { onOpen() }
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(12.dp))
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
            if (playing) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        listOf(10.dp, 18.dp, 14.dp, 8.dp).forEach { bar ->
                            Box(
                                Modifier
                                    .width(3.dp)
                                    .height(bar)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White),
                            )
                        }
                    }
                }
            }
            if (!badge.isNullOrBlank()) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = if (badgeRed) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (badgeRed) MhRed else Color.Black.copy(alpha = 0.8f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                )
            }
            if (onRemove != null) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { onRemove() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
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

/** Flow's navigation row: 48dp circle icon, semibold title, subtitle, chevron. */
@Composable
private fun TubeLibraryNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MhTextPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = MhTextSecondary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MhTextSecondary,
        )
    }
}

/** "Watched 5m ago" — relative, from the stored watched-at time. */
/**
 * The Playlists section page (Flow): back, title, New playlist, a
 * search field, then every local list and saved album/playlist as a
 * row opening its page.
 */
@Composable
private fun TubePlaylistsPage(
    onBack: () -> Unit,
    onNewPlaylist: () -> Unit,
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit,
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit,
    onOpenPlaylist: (playlistId: String, title: String) -> Unit,
) {
    val playlists = TubePlaylistStore.videoPlaylists
    val savedCollections = TubeMusicSaveStore.collections
    var query by remember { mutableStateOf("") }
    androidx.activity.compose.BackHandler { onBack() }
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier
                    .clickable { onBack() }
                    .padding(8.dp),
            )
            Text(
                text = "Playlists",
                color = MhTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "New playlist",
                color = MhTubeAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable { onNewPlaylist() }
                    .padding(8.dp),
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search playlists") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val shownLists = playlists.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true)
        }
        val shownSaved = savedCollections.filter {
            query.isBlank() || it.title.contains(query, ignoreCase = true)
        }
        if (shownLists.isEmpty() && shownSaved.isEmpty()) {
            Text(
                text = if (playlists.isEmpty() && savedCollections.isEmpty()) {
                    "Playlists you create or save will collect here."
                } else {
                    "No playlists match your search."
                },
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        } else {
            val firstArt = remember(playlists) {
                TubePlaylistStore.allItems()
                    .groupBy { it.playlistId }
                    .mapValues { (_, items) -> items.firstOrNull()?.thumbnailUrl }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(shownLists, key = { "list:" + it.playlistId }) { list ->
                    val count = TubePlaylistStore.videoCount(list.playlistId)
                    TubeLibraryPageRow(
                        title = list.name,
                        subtitle = "$count " +
                            if (count == 1) "video" else "videos",
                        thumbnailUrl = firstArt[list.playlistId],
                        onOpen = {
                            onOpenLocalPlaylist(list.playlistId, list.name)
                        },
                    )
                }
                items(
                    shownSaved,
                    key = { "saved:" + it.kind.name + ":" + it.id },
                ) { collection ->
                    TubeLibraryPageRow(
                        title = collection.title,
                        subtitle = if (
                            collection.kind == TubeSavedCollectionKind.ALBUM
                        ) {
                            "Album"
                        } else {
                            "Playlist"
                        },
                        thumbnailUrl = collection.thumbnailUrl,
                        onOpen = {
                            if (
                                collection.kind ==
                                TubeSavedCollectionKind.ALBUM
                            ) {
                                onOpenMusicAlbum(
                                    collection.id, collection.title,
                                )
                            } else {
                                onOpenPlaylist(collection.id, collection.title)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** One row on a Library section page: art, title, subtitle. */
@Composable
private fun TubeLibraryPageRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(128.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MhCard),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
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

/**
 * The Saved Shorts section page: back, title, every saved short as a
 * row opening the video, like the shelf cards do.
 */
@Composable
private fun TubeSavedShortsPage(
    onBack: () -> Unit,
    onOpenVideo: (video: dev.sourovstore.moviehouse.data.TubeVideo) -> Unit,
) {
    val savedShorts = TubePlaylistStore.videosOf(
        TubePlaylistStore.SAVED_SHORTS_ID,
    )
    androidx.activity.compose.BackHandler { onBack() }
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier
                    .clickable { onBack() }
                    .padding(8.dp),
            )
            Text(
                text = "Saved Shorts",
                color = MhTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        if (savedShorts.isEmpty()) {
            TubeLibraryEmptyShelf("No saved shorts yet")
        } else {
            LazyColumn(Modifier.fillMaxWidth()) {
                items(savedShorts, key = { it.videoId }) { video ->
                    TubeLibraryPageRow(
                        title = rememberTubeDisplayTitle(video),
                        subtitle = video.channelName,
                        thumbnailUrl = video.thumbnailUrl,
                        onOpen = { onOpenVideo(video) },
                    )
                }
            }
        }
    }
}

/**
 * The History section page (Flow): back, title, a search field over the
 * watched rows, Clear all behind a confirmation, and every row with
 * its remove. Rows open the video like the shelf cards do.
 */
@Composable
private fun TubeHistoryPage(
    onBack: () -> Unit,
    onOpenVideo: (video: dev.sourovstore.moviehouse.data.TubeVideo) -> Unit,
) {
    val history = TubeHistoryStore.history
    var query by remember { mutableStateOf("") }
    var clearOpen by remember { mutableStateOf(false) }
    var removed by remember {
        mutableStateOf<dev.sourovstore.moviehouse.data.TubeHistoryEntry?>(null)
    }
    androidx.activity.compose.BackHandler { onBack() }
    if (clearOpen) {
        AlertDialog(
            onDismissRequest = { clearOpen = false },
            title = { Text("Clear all history?") },
            text = { Text("Every watched video leaves your history.") },
            confirmButton = {
                TextButton(onClick = {
                    TubeHistoryStore.clear()
                    clearOpen = false
                }) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { clearOpen = false }) { Text("Cancel") }
            },
        )
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier
                    .clickable { onBack() }
                    .padding(8.dp),
            )
            Text(
                text = "History",
                color = MhTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (history.isNotEmpty()) {
                Text(
                    text = "Clear all",
                    color = MhTubeAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable { clearOpen = true }
                        .padding(8.dp),
                )
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search history") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val shown = history.filter { entry ->
            query.isBlank() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.channelName.contains(query, ignoreCase = true)
        }
        if (shown.isEmpty()) {
            Text(
                text = if (history.isEmpty()) {
                    "Videos you watch will collect here."
                } else {
                    "No history matches your search."
                },
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.videoId }) { entry ->
                    val video = entry.toVideo(formatWatchedAt(entry.watchedAt))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onOpenVideo(video) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(128.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MhCard),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = video.title,
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOf(
                                    video.channelName,
                                    formatWatchedAt(entry.watchedAt),
                                ).filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                color = MhTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Remove from history",
                            tint = MhTextSecondary,
                            modifier = Modifier
                                .clickable {
                                    removed = entry
                                    TubeHistoryStore.remove(entry.videoId)
                                }
                                .padding(8.dp),
                        )
                    }
                }
            }
        }
        removed?.let { entry ->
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
                    text = "Removed from history",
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
                        .clickable {
                            TubeHistoryStore.restore(entry)
                            removed = null
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private fun formatWatchedAt(watchedAt: Long): String {
    val minutes = (System.currentTimeMillis() - watchedAt).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "Watched just now"
        minutes < 60 -> "Watched ${minutes}m ago"
        minutes < 60 * 24 -> "Watched ${minutes / 60}h ago"
        minutes < 60 * 24 * 2 -> "Watched yesterday"
        else -> "Watched ${minutes / (60 * 24)}d ago"
    }
}

/** Flow's Recap badge wears Material's 12-sided cookie shape. Our
 *  material3 does not publish MaterialShapes, so the same shape is
 *  built with the graphics-shapes library Flow carries, at Material's
 *  published cookie measures, and normalised to the unit square. */
private val recapCookiePolygon: RoundedPolygon by lazy {
    RoundedPolygon.star(
        numVerticesPerRadius = 12,
        innerRadius = 0.8f,
        rounding = CornerRounding(radius = 0.5f, smoothing = 1f),
    ).normalized()
}

private fun recapBadgeShape() = GenericShape { size, _ ->
    val path = recapCookiePolygon.toPath()
    path.transform(
        android.graphics.Matrix().apply { setScale(size.width, size.height) },
    )
    addPath(path.asComposePath())
}
