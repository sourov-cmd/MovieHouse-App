package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeLikeStore
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeSavedCollectionKind
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeRecapPeriod
import dev.sourovstore.moviehouse.data.TubeWatchStats
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — LIBRARY TAB (owner, 2026-12-10 — queue step 5, eighth screen)
 * =============================================================================
 * What the viewer has kept, all of it local — MH Tube signs into no YouTube
 * account, so nothing here comes from YouTube's side:
 *
 * - History ([TubeHistoryStore]): the videos opened on the watch page,
 *   newest first, capped at 100. A row opens the video again; the X removes
 *   that one video, "Clear all" empties the list. Shorts are NOT in here:
 *   the reel never opens the watch page, and recording every swipe would
 *   flood the list (see the store's header).
 * - Liked Shorts ([TubeLikeStore]): the Shorts liked on the reel, as real
 *   rows with the title and poster kept when they were liked. A tap opens
 *   the short on the watch page — Home's Shorts rows do the same. The X
 *   unlikes it. In id order: the store keeps no liked-at time, so no
 *   recency order is pretended.
 * - Liked songs + Saved ([TubeMusicSaveStore], Music save): the songs
 *   liked in the full music player, newest first — a tap plays audio
 *   only in this tab's own mini player, the liked list as the queue,
 *   and unliking is the full player's Like again — and the albums /
 *   playlists saved from their own pages, a tap reopening them.
 * - Your playlists ([TubePlaylistStore]): the viewer's own local lists,
 *   newest first — created on the watch page's Save action or from here
 *   ("New playlist"), a tap opens the list's own detail screen. There is
 *   no YouTube-side list to create while signed out, and no list to show
 *   until a video can be saved into one.
 * - Notes ([TubeNoteStore]): the viewer's own notes about a video or a
 *   channel, written on the watch page or a channel page — a tap opens the
 *   Notes screen, where the full text and its moments live.
 * - Recap ([TubeWatchStatsStore]): what was actually watched and
 *   listened to, folded from the local watch-time ledger — a tap opens
 *   the Recap screen; the line shows this month so far.
 * - Downloads ([TubeDownloadsSection], night queue 1): videos saved for
 *   offline through the app's own download engine, with the engine's own
 *   progress and Pause / Resume / Delete; a finished one opens on the
 *   watch page and plays from the saved copy without the network.
 *
 * The scroll place survives a tab switch ([TubeLibraryMemory], the Home
 * feed's shape); the rows themselves come from the stores' Compose state,
 * so watching, liking or removing shows here without a reload.
 */
internal object TubeLibraryMemory {
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}

@Composable
fun TubeLibraryScreen(
    onOpenVideo: (video: TubeVideo) -> Unit,
    onOpenLocalPlaylist: (playlistId: String, name: String) -> Unit = { _, _ -> },
    onOpenNotes: () -> Unit = {},
    onOpenRecap: () -> Unit = {},
    onOpenMusicArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenMusicAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
    onOpenPlaylist: (playlistId: String, title: String) -> Unit = { _, _ -> },
) {
    val history = TubeHistoryStore.history
    val liked = TubeLikeStore.likedVideos()
    val likedSongs = TubeMusicSaveStore.likedSongs
    val savedCollections = TubeMusicSaveStore.collections
    val playlists = TubePlaylistStore.playlists
    val notes = TubeNoteStore.notes
    // This month's recap, folded here so the row recomposes with the ledger.
    val monthRecap = TubeWatchStats.summarize(
        TubeWatchStatsStore.sessions, TubeRecapPeriod.MONTH,
    )
    var createOpen by remember { mutableStateOf(false) }
    // The liked song now playing in this tab's mini player, if any.
    var currentSong by remember { mutableStateOf<TubeSong?>(null) }
    var queueSongs by remember { mutableStateOf<List<TubeSong>>(emptyList()) }
    var isPlaying by remember { mutableStateOf(false) }
    val audioControl = remember { TubeAudioControl() }

    if (createOpen) {
        TubeCreatePlaylistDialog(onDismiss = { createOpen = false })
    }

    // Where the list stood, so a tab switch lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeLibraryMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeLibraryMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeLibraryMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeLibraryMemory.scrollOffset = listState.firstVisibleItemScrollOffset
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
    ) {
        item { Spacer(Modifier.height(8.dp)) }

        // History, newest first.
        item {
            TubeLibrarySectionHeader(
                title = "History",
                actionLabel = if (history.isNotEmpty()) "Clear all" else null,
                onAction = { TubeHistoryStore.clear() },
            )
        }
        if (history.isEmpty()) {
            item {
                TubeLibraryEmptyLine("No history yet — videos you watch will appear here.")
            }
        } else {
            items(history, key = { it.videoId }) { entry ->
                val video = entry.toVideo(formatWatchedAt(entry.watchedAt))
                TubeLibraryVideoRow(
                    video = video,
                    onOpen = { onOpenVideo(video) },
                    onRemove = { TubeHistoryStore.remove(entry.videoId) },
                )
            }
        }

        // Liked Shorts, from the reel.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(title = "Liked Shorts")
        }
        if (liked.isEmpty()) {
            item {
                TubeLibraryEmptyLine("No liked Shorts yet — tap Like on a Short to keep it here.")
            }
        } else {
            items(liked, key = { it.videoId }) { video ->
                TubeLibraryVideoRow(
                    video = video,
                    onOpen = { onOpenVideo(video) },
                    onRemove = { TubeLikeStore.toggle(video.videoId) },
                )
            }
        }

        // Liked songs (Music save): newest first, a tap plays audio
        // only with the liked list as the queue.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(title = "Liked songs")
        }
        if (likedSongs.isEmpty()) {
            item {
                TubeLibraryEmptyLine("No liked songs yet — tap Like in the music player to keep a song here.")
            }
        } else {
            items(likedSongs, key = { "likedsong:" + it.videoId }) { song ->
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
                    onOpenArtist = { id -> onOpenMusicArtist(id, song.artist) },
                    onOpenAlbum = { id -> onOpenMusicAlbum(id, song.album ?: "") },
                )
            }
        }

        // Saved albums and playlists (Music save): a tap reopens the page.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(title = "Saved")
        }
        if (savedCollections.isEmpty()) {
            item {
                TubeLibraryEmptyLine("Nothing saved yet — tap Save on an album or playlist page to keep it here.")
            }
        } else {
            items(
                savedCollections,
                key = { "saved:" + it.kind.name + ":" + it.id },
            ) { collection ->
                TubeSavedCollectionRow(
                    collection = collection,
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

        // The viewer's own local lists (queue step 5, playlist screen):
        // newest first, a tap opens the list's own detail screen.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(
                title = "Your playlists",
                actionLabel = "New playlist",
                onAction = { createOpen = true },
            )
        }
        if (playlists.isEmpty()) {
            item {
                TubeLibraryEmptyLine("No playlists yet — save a video from the watch page, or create one here.")
            }
        } else {
            items(playlists, key = { it.playlistId }) { list ->
                TubeLibraryPlaylistRow(
                    name = list.name,
                    count = TubePlaylistStore.videoCount(list.playlistId),
                    onOpen = { onOpenLocalPlaylist(list.playlistId, list.name) },
                )
            }
        }

        // The viewer's own notes (queue step 5, notes screen): written on
        // the watch page or a channel page — a tap opens the Notes screen.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(
                title = "Notes",
                actionLabel = if (notes.isNotEmpty()) "Open" else null,
                onAction = onOpenNotes,
            )
        }
        if (notes.isEmpty()) {
            item {
                TubeLibraryEmptyLine("No notes yet — tap Note on a video or a channel page to write one.")
            }
        } else {
            item {
                TubeLibraryNotesRow(
                    total = notes.size,
                    videoCount = notes.count { it.kind == TubeNoteKind.VIDEO },
                    channelCount = notes.count { it.kind == TubeNoteKind.CHANNEL },
                    onOpen = onOpenNotes,
                )
            }
        }

        // The viewer's own recap (queue step 5, recap screen): what was
        // actually watched and listened to, folded from the local
        // watch-time ledger — a tap opens the Recap screen. The line shows
        // this month so far; with no sessions yet it says so plainly.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(
                title = "Recap",
                actionLabel = "Open",
                onAction = onOpenRecap,
            )
        }
        item {
            val recapLine = if (monthRecap.sessions == 0) {
                "No watch time yet — your recap builds as you watch."
            } else {
                "This month: ${TubeWatchStats.formatWatchTime(monthRecap.totalSeconds)} watched • " +
                    "${monthRecap.distinctVideos} ${if (monthRecap.distinctVideos == 1) "video" else "videos"}" +
                    if (monthRecap.distinctSongs > 0) " • ${monthRecap.distinctSongs} songs" else ""
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpenRecap() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Your recap",
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = recapLine,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Downloads (night queue 1): the Tube's own shelf on the app's
        // download engine — progress, pause/resume/delete, offline play.
        item {
            Spacer(Modifier.height(24.dp))
            TubeLibrarySectionHeader(title = "Downloads")
            TubeDownloadsSection(onOpenVideo = onOpenVideo)
            Spacer(Modifier.height(24.dp))
        }
    }

    // The mini player bar for a liked song, pinned under the list;
    // leaving the tab stops it, like every music surface.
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

/** A section title, with an optional small action at its right end. */
@Composable
private fun TubeLibrarySectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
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

/** The viewer's notes: how many, split by what they are about — a tap opens the Notes screen. */
@Composable
private fun TubeLibraryNotesRow(
    total: Int,
    videoCount: Int,
    channelCount: Int,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "$total notes",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    "$videoCount on videos".takeIf { videoCount > 0 },
                    "$channelCount on channels".takeIf { channelCount > 0 },
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

/** One local playlist: its name and how many videos it holds — a tap opens it. */
@Composable
private fun TubeLibraryPlaylistRow(
    name: String,
    count: Int,
    onOpen: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$count videos",
                color = MhTextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

/** One honest line under a section that has nothing to show yet. */
@Composable
private fun TubeLibraryEmptyLine(body: String) {
    Text(
        text = body,
        color = MhTextSecondary,
        fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/**
 * One kept video: small thumbnail, title, channel and watched time — a tap
 * opens it, the X removes it from the list it sits in. The watch page's
 * related row in miniature, so the Library reads like the rest of the mode.
 */
@Composable
private fun TubeLibraryVideoRow(
    video: TubeVideo,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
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
        Spacer(Modifier.width(12.dp))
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
            val sub = listOfNotNull(
                video.channelName.takeIf { it.isNotBlank() },
                video.viewCountText,
                video.publishedText,
            ).joinToString(" • ")
                .ifBlank { if (video.isShort) "Short" else "" }
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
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

/** "Watched 5m ago" — relative, from the stored watched-at time. */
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
