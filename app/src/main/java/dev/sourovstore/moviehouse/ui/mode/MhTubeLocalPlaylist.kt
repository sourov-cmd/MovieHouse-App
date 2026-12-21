package dev.sourovstore.moviehouse.ui.mode

import android.widget.Toast

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import dev.sourovstore.moviehouse.data.TubePlaylistQueue
import dev.sourovstore.moviehouse.data.TubeLocalPlaylistItem
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeWatchLaterCleanup
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — LOCAL PLAYLISTS (owner, 2026-12-10 — queue step 5, playlist screen)
 * =============================================================================
 * The viewer's own lists, on [TubePlaylistStore] — NOT YouTube playlists:
 * MH Tube signs into no YouTube account, so there is no YouTube-side list
 * to create or save into. Three pieces in this file:
 *
 * - [TubeSaveSheet]: the watch page's Save action. Every local list with a
 *   check where this video already sits; a tap adds or removes it. Below,
 *   a name field + Create makes a new list and saves the video into it.
 * - [TubeCreatePlaylistDialog]: the same create, from the Library tab —
 *   a plain dialog with a name field, no video attached.
 * - [TubeLocalPlaylistScreen]: one local list opened from the Library tab —
 *   its videos numbered in the order they were added (the remote playlist
 *   row, [TubePlaylistVideoRow]), an X on a row removes that video, and
 *   "Delete playlist" removes the list itself (the videos stay watchable).
 *   "Play all" — and any row tap — starts the playlist queue
 *   ([TubePlaylistQueueMemory]), so the list plays through in order on
 *   the watch page, the same as a YouTube playlist.
 *
 * The rows come from the store's Compose state, so saving on the watch
 * page shows in the Library tab without a reload. The scroll place is
 * kept in [TubeLocalPlaylistMemory], the Home feed's shape.
 */
@Composable
fun TubeSaveSheet(
    video: TubeVideo,
    onDismiss: () -> Unit,
) {
    val lists = TubePlaylistStore.videoPlaylists
    var name by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard)
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = "Save to playlist",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            // Watch Later stands first, always (Flow's Save sheet): the
            // fixed list, above the viewer's own playlists.
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (TubePlaylistStore.contains(
                                TubePlaylistStore.WATCH_LATER_ID, video.videoId,
                            )
                        ) {
                            TubePlaylistStore.remove(
                                TubePlaylistStore.WATCH_LATER_ID, video.videoId,
                            )
                        } else {
                            TubePlaylistStore.add(
                                TubePlaylistStore.WATCH_LATER_ID, video,
                            )
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Watch Later",
                        color = MhTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${TubePlaylistStore.videoCount(TubePlaylistStore.WATCH_LATER_ID)} videos",
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                if (TubePlaylistStore.contains(
                        TubePlaylistStore.WATCH_LATER_ID, video.videoId,
                    )
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = MhTubeAccent, modifier = Modifier.size(20.dp))
                }
            }
            if (lists.isEmpty()) {
                Text(
                    text = "No playlists yet — create one below.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    items(lists, key = { it.playlistId }) { list ->
                        val inList = TubePlaylistStore.contains(list.playlistId, video.videoId)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (inList) TubePlaylistStore.remove(list.playlistId, video.videoId)
                                    else TubePlaylistStore.add(list.playlistId, video)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = list.name,
                                    color = MhTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${TubePlaylistStore.videoCount(list.playlistId)} videos",
                                    color = MhTextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            if (inList) Icon(Icons.Filled.Check, contentDescription = null, tint = MhTubeAccent, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (TubePlaylistStore.isFull()) {
                Text(
                    text = "You have 50 playlists — delete one to make a new list.",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            TubeNewPlaylistRow(
                name = name,
                onNameChange = { name = it },
                canCreate = !TubePlaylistStore.isFull(),
                onCreate = {
                    val made = TubePlaylistStore.create(name)
                    if (made != null) {
                        TubePlaylistStore.add(made.playlistId, video)
                        name = ""
                    }
                },
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

/**
 * Flow's selection Add to playlist: the picked songs go into one of
 * the viewer's own lists (Watch Later first, then their playlists),
 * or into a new list made here. Songs already in the chosen list
 * stay once; the sheet closes on the pick and says how many landed.
 */
@Composable
fun TubeSaveSongsSheet(
    songs: List<TubeSong>,
    onDismiss: () -> Unit,
) {
    val lists = TubePlaylistStore.musicPlaylists
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }

    fun addAll(playlistId: String, listName: String) {
        var added = 0
        for (song in songs) {
            if (!TubePlaylistStore.contains(playlistId, song.videoId)) {
                TubePlaylistStore.add(
                    playlistId,
                    TubeVideo(
                        videoId = song.videoId,
                        title = song.title,
                        channelName = song.artist,
                        channelId = song.artistBrowseId,
                        thumbnailUrl = song.thumbnailUrl,
                        durationText = song.durationText,
                        viewCountText = null,
                        publishedText = null,
                    ),
                )
                if (TubePlaylistStore.contains(playlistId, song.videoId)) {
                    added++
                }
            }
        }
        Toast.makeText(
            context,
            if (added > 0) {
                "Added " + added +
                    (if (added == 1) " song to " else " songs to ") +
                    listName
            } else {
                "Already in " + listName
            },
            Toast.LENGTH_SHORT,
        ).show()
        onDismiss()
    }

    @Composable
    fun listRow(playlistId: String, listName: String) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { addAll(playlistId, listName) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = listName,
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${TubePlaylistStore.videoCount(playlistId)} videos",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard)
                .padding(vertical = 8.dp),
        ) {
            Text(
                text = "Add to playlist",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Text(
                text = songs.size.toString() +
                    if (songs.size == 1) " song selected" else " songs selected",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            listRow(TubePlaylistStore.WATCH_LATER_ID, "Watch Later")
            if (lists.isEmpty()) {
                Text(
                    text = "No playlists yet — create one below.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    items(lists, key = { it.playlistId }) { list ->
                        listRow(list.playlistId, list.name)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (TubePlaylistStore.isFull()) {
                Text(
                    text = "You have 50 playlists — delete one to make a new list.",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            TubeNewPlaylistRow(
                name = name,
                onNameChange = { name = it },
                canCreate = !TubePlaylistStore.isFull(),
                onCreate = {
                    val made = TubePlaylistStore.create(name, isMusic = true)
                    if (made != null) {
                        name = ""
                        addAll(made.playlistId, made.name)
                    }
                },
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** A name field + Create button, shared by the Save sheet and the Library dialog. */
@Composable
private fun TubeNewPlaylistRow(
    name: String,
    onNameChange: (String) -> Unit,
    canCreate: Boolean = true,
    onCreate: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MhBg)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (name.isEmpty()) {
                Text(
                    text = "New playlist name",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = name,
                onValueChange = onNameChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(MhTubeAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onCreate() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onCreate,
            enabled = name.isNotBlank() && canCreate,
            colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
        ) {
            Text("Create", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Create a list from the Library tab — no video attached, just the name. */
@Composable
fun TubeCreatePlaylistDialog(onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = { Text("New playlist", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                if (TubePlaylistStore.isFull()) {
                    Text(
                        text = "You have 50 playlists — delete one to make a new list.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
                TubeNewPlaylistRow(
                    name = name,
                    onNameChange = { name = it },
                    canCreate = !TubePlaylistStore.isFull(),
                    onCreate = {
                        if (TubePlaylistStore.create(name) != null) onDismiss()
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = MhTubeAccent, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun TubeLocalPlaylistScreen(
    playlistId: String,
    nameHint: String = "",
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
) {
    val list = TubePlaylistStore.playlistOf(playlistId)
    val videos = TubePlaylistStore.videosOf(playlistId)
    val name = list?.name?.takeIf { it.isNotBlank() }
        ?: nameHint.takeIf { it.isNotBlank() } ?: "Playlist"
    var confirmDelete by remember { mutableStateOf(false) }
    // Opening Watch Later sweeps out the already-watched ones (Flow),
    // once per opening, and says so with an Undo.
    var swept by remember(playlistId) {
        mutableStateOf<List<TubeLocalPlaylistItem>>(emptyList())
    }
    LaunchedEffect(playlistId) {
        if (playlistId == TubePlaylistStore.WATCH_LATER_ID) {
            swept = TubeWatchLaterCleanup.sweep()
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = MhCard,
            title = { Text("Delete this playlist?", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "The list goes away; the videos stay watchable in your history.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TubePlaylistStore.delete(playlistId)
                    confirmDelete = false
                    onBack()
                }) {
                    Text("Delete", color = MhRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
        )
    }

    // Where the list stood, so leaving the playlist lands back on the same row.
    // A different list starts at the top and replaces the remembered one.
    val restored = TubeLocalPlaylistMemory.playlistId == playlistId
    LaunchedEffect(playlistId) {
        if (TubeLocalPlaylistMemory.playlistId != playlistId) {
            TubeLocalPlaylistMemory.scrollIndex = 0
            TubeLocalPlaylistMemory.scrollOffset = 0
            TubeLocalPlaylistMemory.put(playlistId)
        }
    }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = if (restored) TubeLocalPlaylistMemory.scrollIndex else 0,
        initialFirstVisibleItemScrollOffset = if (restored) TubeLocalPlaylistMemory.scrollOffset else 0,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeLocalPlaylistMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeLocalPlaylistMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the list's name.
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
                text = name,
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (list != null && !TubePlaylistStore.isFixedList(playlistId)) {
                Text(
                    text = "Delete playlist",
                    color = MhRed,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable { confirmDelete = true }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        if (swept.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MhCard)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (swept.size == 1) {
                        "Removed 1 watched video"
                    } else {
                        "Removed ${swept.size} watched videos"
                    },
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "Undo",
                    color = MhRed,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            TubePlaylistStore.restoreItems(swept)
                            swept = emptyList()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${videos.size} videos",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            if (list != null && videos.isNotEmpty()) {
                TubePlayAllButton(onClick = {
                    val first = videos.first()
                    TubePlaylistQueueMemory.start(
                        TubePlaylistQueue.start(name, videos),
                        remotePlaylistId = null,
                        continuation = null,
                    )
                    onOpenVideo(first.videoId, first.title)
                })
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                list == null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = "This playlist is gone",
                        color = MhTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "It was deleted — the videos are still in your history.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                videos.isEmpty() -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = when (playlistId) {
                            TubePlaylistStore.WATCH_LATER_ID ->
                                "Nothing saved for later yet"
                            TubePlaylistStore.LIKED_VIDEOS_ID ->
                                "No liked videos yet"
                            else -> "No videos in this playlist yet"
                        },
                        color = MhTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when (playlistId) {
                            TubePlaylistStore.WATCH_LATER_ID ->
                                "Save a video to Watch Later and it will stand here."
                            TubePlaylistStore.LIKED_VIDEOS_ID ->
                                "Videos you like on the watch page will collect here."
                            else ->
                                "Save videos from the watch page and they will appear here."
                        },
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(videos, key = { _, it -> it.videoId }) { index, video ->
                        TubePlaylistVideoRow(
                            number = index + 1,
                            video = video,
                            onOpen = {
                                TubePlaylistQueueMemory.start(
                                    TubePlaylistQueue.start(name, videos),
                                    remotePlaylistId = null,
                                    continuation = null,
                                )
                                onOpenVideo(video.videoId, video.title)
                            },
                            onRemove = {
                                // Taking a video out of Liked videos is
                                // taking its like back (Flow).
                                if (playlistId == TubePlaylistStore.LIKED_VIDEOS_ID) {
                                    dev.sourovstore.moviehouse.data.TubeReactionStore
                                        .unlike(video.videoId)
                                } else {
                                    TubePlaylistStore.remove(playlistId, video.videoId)
                                }
                            },
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
                }
            }
        }
    }
}

/**
 * What the local playlist screen keeps across leaving and coming back —
 * the same screen-level-memory shape as the Home feed, because this app
 * has no DI graph and one local playlist is open at a time. A different
 * list clears it; the rows themselves come from the store's state.
 */
internal object TubeLocalPlaylistMemory {
    var playlistId: String? = null
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0

    fun put(playlistId: String) {
        this.playlistId = playlistId
    }
}
