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
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeMusicHome
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — MUSIC TAB (owner, 2026-12-10 — queue step 5, tenth screen)
 * =============================================================================
 * The first music piece, on the step-2 study's music route: the Music home
 * ([TubeClient.musicHome]) as WEB_REMIX on music.youtube.com, browseId
 * FEmusic_home. The shelves are songs only — artist and album pages are
 * the next music pieces, and lyrics (get_transcript), the queue and the
 * full player land with them.
 *
 * A song tap plays AUDIO ONLY: the same player call as the watch page
 * ([TubeClient.player], ANDROID_VR) but opening only the audio stream —
 * the best, or the lightest when the viewer picked Data saver in the
 * Tube's settings (queue step 5, settings screen) — no picture is ever
 * shown for a song. The player is this tab's
 * own small ExoPlayer with no surface, and the mini player bar is pinned
 * under the list: poster, title/artist, play/pause, the time, and a
 * close button that stops it. Leaving the tab (or the mode) releases the
 * player, so a song stops — background play is the player work later in
 * step 5, not here. A played song goes into the local watch history
 * (Library tab), on the player answer, like the watch page's.
 *
 * Deliberately NOT here yet: lyrics, the queue (a song ends and stops —
 * nothing plays next on its own), seeking inside the mini player (the bar
 * shows the progress line and the time only), and search inside Music (the
 * shell's search searches videos, not songs). Artist and album pages
 * ([TubeMusicArtistScreen], [TubeMusicAlbumScreen]) open from the artist
 * and album names in a song row, when the row carries their browse ids.
 */
internal object TubeMusicMemory {
    var home: TubeMusicHome? = null
    var failed: Boolean = false
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}

@Composable
fun TubeMusicScreen(
    onOpenArtist: (browseId: String, name: String) -> Unit = { _, _ -> },
    onOpenAlbum: (browseId: String, title: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var home by remember { mutableStateOf(TubeMusicMemory.home) }
    var loading by remember { mutableStateOf(home == null && !TubeMusicMemory.failed) }
    var failed by remember { mutableStateOf(TubeMusicMemory.failed) }
    var paging by remember { mutableStateOf(false) }

    // The song now playing (or trying to): the bar shows while this is set.
    var currentSong by remember { mutableStateOf<TubeSong?>(null) }
    var songLoading by remember { mutableStateOf(false) }
    var songError by remember { mutableStateOf(false) }

    suspend fun loadMusic() {
        loading = true
        failed = false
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
            }.filter { it.songs.isNotEmpty() }
            val merged = TubeMusicHome(
                shelves = (home?.shelves.orEmpty() + fresh),
                continuation = next.continuation,
            )
            home = merged
            TubeMusicMemory.home = merged
        }
        paging = false
    }

    LaunchedEffect(Unit) {
        if (home == null && !failed) loadMusic()
    }

    // This tab's own audio player: no surface, sound only. Built once for
    // the tab and released when the tab goes, so leaving the tab stops it.
    val player = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }

    // The recap's ledger (queue step 5, recap screen): how long this song
    // actually played — counted while it plays. The refs keep the flush
    // reading the latest song and count, not the ones from when the tab was
    // built; a song change flushes the one before it, and the tab going
    // flushes the last one. The shared mini player does the same, in its
    // own file — this tab keeps its own proven copy, untouched in behaviour.
    var playedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(1000)
            playedSeconds++
        }
    }
    val songRef = rememberUpdatedState(currentSong)
    val playedRef = rememberUpdatedState(playedSeconds)
    fun flushSession() {
        val s = songRef.value
        val secs = playedRef.value
        if (s != null && secs >= TubeWatchStatsStore.MIN_SECONDS && TubeSettingsStore.saveHistory) {
            TubeWatchStatsStore.record(s.videoId, s.title, s.artist, s.thumbnailUrl, secs, isSong = true)
        }
        playedSeconds = 0
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) { isPlaying = v }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    songError = false
                    // The equalizer (queue step 5, equalizer screen): the
                    // session is real now, so the picked shape can ride
                    // on it — a no-op when shaping is off, or when this
                    // tab's player already carries an effect.
                    TubeEq.attach(player)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                songError = true
                buffering = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            flushSession()
            TubeEq.detach(player)
            player.release()
        }
    }

    // The clock for the mini player bar, refreshed twice a second.
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            delay(500)
        }
    }

    // A new song: the song before it is written into the recap's ledger
    // first (see flushSession above), then the player call, then only its
    // audio stream — the best, or the lightest when the viewer picked Data
    // saver in the Tube's settings. A song with no audio stream says so in
    // the bar instead of spinning.
    LaunchedEffect(currentSong) {
        flushSession()
        val song = currentSong ?: return@LaunchedEffect
        songLoading = true
        songError = false
        val pb = TubeClient.player(song.videoId)
        val audio = pb?.let { TubeSettingsStore.preferredAudio(it) }
        val audioUrl = audio?.url
        if (pb != null && audioUrl != null) {
            if (TubeSettingsStore.saveHistory) {
                TubeHistoryStore.record(song.videoId, song.title, song.artist, song.thumbnailUrl)
            }
            val source = ProgressiveMediaSource.Factory(DefaultHttpDataSource.Factory())
                .createMediaSource(MediaItem.fromUri(audioUrl))
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
        } else {
            songError = true
        }
        songLoading = false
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

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed -> TubeMusicError(onRetry = { scope.launch { loadMusic() } })
                home == null || home?.shelves.isNullOrEmpty() -> {
                    Text(
                        text = "No music found",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
                else -> {
                    val shelves = home?.shelves.orEmpty()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item { Spacer(Modifier.height(8.dp)) }
                        shelves.forEach { shelf ->
                            item {
                                Text(
                                    text = shelf.title,
                                    color = MhTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                            items(shelf.songs, key = { it.videoId }) { song ->
                                TubeMusicSongRow(
                                    song = song,
                                    playing = currentSong?.videoId == song.videoId && isPlaying,
                                    onOpen = {
                                        if (currentSong?.videoId == song.videoId) {
                                            if (player.isPlaying) player.pause() else player.play()
                                        } else {
                                            currentSong = song
                                        }
                                    },
                                    onOpenArtist = { id -> onOpenArtist(id, song.artist) },
                                    onOpenAlbum = { id -> onOpenAlbum(id, song.album ?: "") },
                                )
                            }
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

        // The mini player bar, pinned under the list while a song is set:
        // poster, title/artist, the time, play/pause, and close.
        val song = currentSong
        if (song != null) {
            Column(Modifier.fillMaxWidth().background(MhCard)) {
                // The progress line: how far through the song, no seek yet.
                val fraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(MhBg),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(fraction)
                            .height(2.dp)
                            .background(MhTubeAccent),
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MhBg),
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
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (songError) "Could not play this song" else song.title,
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (songError) {
                                "Try another song"
                            } else if (songLoading || buffering) {
                                "Loading…"
                            } else {
                                listOfNotNull(
                                    song.artist.takeIf { it.isNotBlank() },
                                    "${fmtMusicTime(positionMs)} / ${fmtMusicTime(durationMs)}",
                                ).joinToString(" • ")
                            },
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { if (player.isPlaying) player.pause() else player.play() },
                        enabled = !songLoading && !songError,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    IconButton(onClick = { player.stop(); currentSong = null }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Stop",
                            tint = MhTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * One song: square poster, title, artist • album • length — a tap plays it.
 * The artist and album names are tappable when the row carries their browse
 * ids ([TubeSong.artistBrowseId] / [albumBrowseId]) and a callback is given:
 * a name with no id, or no callback, is just text. [number] puts the track
 * number in front of the poster (the album page's track list); null hides it.
 * Shared with the artist and album pages — one row, not three copies.
 */
@Composable
internal fun TubeMusicSongRow(
    song: TubeSong,
    playing: Boolean,
    onOpen: () -> Unit,
    number: Int? = null,
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text(
                text = "$number",
                color = MhTextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp),
            )
        }
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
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
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (playing) MhTubeAccent else MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            // The subtitle's parts, in order, with the tappable ones marked.
            val segments = listOf(
                Triple(song.artist.takeIf { it.isNotBlank() }, "artist", song.artistBrowseId?.takeIf { onOpenArtist != null }),
                Triple(song.album, "album", song.albumBrowseId?.takeIf { onOpenAlbum != null }),
                Triple(song.durationText, null, null),
            ).mapNotNull { (text, tag, id) -> text?.let { Triple(it, tag, id) } }
            if (segments.isNotEmpty()) {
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
                        style = TextStyle(color = MhTextSecondary, fontSize = 12.sp),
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
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The Music home did not answer: plain words + Retry. */
@Composable
private fun TubeMusicError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load music",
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
