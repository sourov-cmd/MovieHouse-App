package dev.sourovstore.moviehouse.ui.mode

import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.data.TubeNoteSubject
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeStream
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — WATCH PAGE (owner, 2026-12-10 — queue step 5, second screen)
 * =============================================================================
 * The player call ([TubeClient.player]) + the related videos
 * ([TubeClient.watchNext]), on the step-4 client. A tap on a Home feed row
 * opens this page; a tap on a related row opens the next video on top of it,
 * and Back walks back through the videos to the shell.
 *
 * Playback is this page's own small ExoPlayer on a SurfaceView — the same
 * surface pattern the MovieHouse full screen player uses, but a separate
 * player: the MovieHouse player ([PlaybackHost]/PlayerScreen) is built around
 * MovieBox titles (type/id/season/episode, server lists, subtitles) and its
 * design is not to be touched, so the Tube page does not thread through it.
 * The player lives only while this page is showing: leaving the page stops
 * it. Background play and PiP land with the player work later in step 5, on
 * the feature map's VideoPlayerService shape — not here.
 *
 * Which stream plays: the best muxed file (picture + sound together) first.
 * An adaptive video-only stream plays only merged with the best audio-only
 * stream ([MergingMediaSource]) — a video-only stream on its own would play
 * in silence, and that is exactly the fault the [TubeStream.isMuxed] flag
 * exists to prevent. A ciphered stream is never offered: it has no plain URL
 * and the decipher step does not exist yet.
 *
 * Deliberately NOT here yet: speed and subtitles are not — they land with
 * the fullscreen player. Quality is a choice of the streams the play call
 * returned (Auto + each quality label), and the opening pick follows the
 * viewer's preferred quality in the Tube's settings (queue step 5,
 * settings screen) — Auto opens the best, as before. Live videos: the play
 * call returns no progressive streams for a live video (only an HLS
 * manifest, which the client does not parse yet), so a live tap honestly
 * says it cannot play instead of spinning forever. The channel name opens
 * the channel screen (queue step 5, fourth screen), where Subscribe lives
 * as a local follow.
 * Save lands here (queue step 5, playlist screen): the Save button opens
 * the sheet that adds this video to one of the viewer's own local lists.
 * Note lands here too (queue step 5, notes screen): the Note button opens
 * the editor that writes the viewer's own note on this video, stamping the
 * current play position into it; a moment tap on the Notes screen reopens
 * this page at that position ([startPositionMs]).
 * Like/dislike and comments land with their screens in step 5.
 * Equalizer lands here too (queue step 5, equalizer screen): the EQ button
 * opens the page whose pick shapes this player's sound, through
 * [TubeEq.attach] on the player's audio session.
 * Play on lands here too (queue step 5, play-on screen): the Play on button
 * opens the sheet that hands this video to another device at the place
 * reached — a QR code of the watch link, plus Share and Copy.
 */
@Composable
fun TubeWatchScreen(
    videoId: String,
    titleHint: String = "",
    startPositionMs: Long = 0,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
    onOpenEqualizer: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var playback by remember(videoId) { mutableStateOf<TubePlayback?>(null) }
    var related by remember(videoId) { mutableStateOf<List<TubeVideo>>(emptyList()) }
    var relatedToken by remember(videoId) { mutableStateOf<String?>(null) }
    var loading by remember(videoId) { mutableStateOf(true) }
    var failed by remember(videoId) { mutableStateOf(false) }
    var relatedPaging by remember(videoId) { mutableStateOf(false) }
    // Null = Auto (best muxed, else best video + audio); otherwise the picked video stream.
    var chosenQuality by remember(videoId) { mutableStateOf<TubeStream?>(null) }
    // The Save sheet: which of the viewer's own local lists this video sits in.
    var saveOpen by remember(videoId) { mutableStateOf(false) }
    // The Note editor: the viewer's own note on this video, with the
    // current play position to stamp into it (queue step 5, notes screen).
    var noteOpen by remember(videoId) { mutableStateOf(false) }
    // The Play on sheet: hand this video to another device at the place
    // reached (queue step 5, play-on screen). The position is captured
    // when the button is tapped, so the QR code does not change under
    // the scanner while this phone keeps playing.
    var playOnOpen by remember(videoId) { mutableStateOf(false) }
    var playOnPositionMs by remember(videoId) { mutableLongStateOf(0L) }

    suspend fun loadWatch() {
        loading = true
        failed = false
        val (got, next) = coroutineScope {
            val pb = async { TubeClient.player(videoId) }
            val nx = async { TubeClient.watchNext(videoId) }
            pb.await() to nx.await()
        }
        if (got != null) {
            playback = got
            related = next?.related.orEmpty()
            relatedToken = next?.continuation
            // The opening quality is the viewer's setting (TubeSettingsStore):
            // the first stream at the preferred height, or Auto (null) when
            // the viewer asked for Auto or the answer has no such stream —
            // the player then opens the best it has, as it always did. A
            // quality chip tap after this still wins for this video.
            chosenQuality = TubeSettingsStore.preferredStream(got)
            // The viewer opened this video: it goes into the local watch
            // history (Library tab), newest first — unless the viewer
            // switched history off in the Tube's settings. Recorded on the
            // player answer, not on play — a live video with no playable
            // stream was still opened, and a Retry re-records it at the front.
            if (TubeSettingsStore.saveHistory) {
                TubeHistoryStore.record(videoId, got.title, got.channelName, got.thumbnailUrl)
            }
        } else {
            failed = true
        }
        loading = false
    }

    suspend fun loadMoreRelated() {
        val token = relatedToken ?: return
        if (relatedPaging) return
        relatedPaging = true
        val next = TubeClient.watchNext(videoId, token)
        if (next != null) {
            val have = related.map { it.videoId }.toSet()
            related = related + next.related.filterNot { it.videoId in have }
            relatedToken = next.continuation
        }
        relatedPaging = false
    }

    LaunchedEffect(videoId) { loadWatch() }

    // This page's own player: built for this video, released when the page goes.
    val player = remember(videoId) { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf(false) }

    // The recap's ledger (queue step 5, recap screen): how long this video
    // actually played — counted while it plays, written when the page goes.
    // The refs keep the dispose block reading the latest answer and count,
    // not the ones from when the player was built.
    var playedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(1000)
            playedSeconds++
        }
    }
    val playbackRef = rememberUpdatedState(playback)
    val playedRef = rememberUpdatedState(playedSeconds)

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) { isPlaying = v }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playError = false
                    // The equalizer (queue step 5, equalizer screen): the
                    // session is real now, so the picked shape can ride
                    // on it — attach is a no-op when shaping is off, or
                    // when this player already carries an effect.
                    TubeEq.attach(player)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                playError = true
                buffering = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // The equalizer goes with the player — its effect is released
            // here, before the player itself.
            TubeEq.detach(player)
            // The video was watched: its played seconds go into the recap's
            // ledger — unless the viewer switched history off in the Tube's
            // settings, which stops the recording as well as the History list.
            val pb = playbackRef.value
            if (pb != null && playedRef.value >= TubeWatchStatsStore.MIN_SECONDS &&
                TubeSettingsStore.saveHistory
            ) {
                TubeWatchStatsStore.record(
                    videoId, pb.title, pb.channelName, pb.thumbnailUrl,
                    playedRef.value, isSong = false,
                )
            }
            player.release()
        }
    }

    // The clock under the picture: position and length, refreshed twice a second.
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(player, isPlaying) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            delay(500)
        }
    }

    // A new answer, or a new quality pick, (re)starts the player — from where
    // it had got to when only the quality changed.
    LaunchedEffect(playback, chosenQuality) {
        val pb = playback ?: return@LaunchedEffect
        val source = tubeMediaSource(pb, chosenQuality) ?: run {
            playError = true
            return@LaunchedEffect
        }
        val resumeAt = player.currentPosition.takeIf { it > 0 } ?: startPositionMs
        playError = false
        player.setMediaSource(source)
        player.prepare()
        if (resumeAt > 0) player.seekTo(resumeAt)
        player.playWhenReady = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // The picture, pinned above the scrolling content like the MovieHouse
        // watch page's small player — it never scrolls away with the list.
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { player.setVideoSurfaceView(it) }
                },
                update = { it.keepScreenOn = isPlaying },
                modifier = Modifier.fillMaxSize(),
            )
            if (buffering && !playError) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp),
                )
            }
            if (playError) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                ) {
                    Text(
                        text = "This video could not be played",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { scope.launch { loadWatch() } },
                        colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                    ) {
                        Text("Retry", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (!isPlaying && !loading) {
                // Paused: the big play mark in the middle, like the picture itself.
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { player.play() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }
            // Back, top-left over the picture.
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // The control bar: play/pause, the time, and the seek line.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MhTextPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Text(
                text = fmtTime(positionMs),
                color = MhTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 4.dp),
            )
            var seeking by remember { mutableStateOf(false) }
            var seekTo by remember { mutableLongStateOf(0L) }
            Slider(
                value = if (seeking) seekTo.toFloat() else positionMs.toFloat(),
                onValueChange = { seeking = true; seekTo = it.toLong() },
                onValueChangeFinished = {
                    player.seekTo(seekTo)
                    seeking = false
                },
                valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                colors = SliderDefaults.colors(
                    thumbColor = MhTubeAccent,
                    activeTrackColor = MhTubeAccent,
                    inactiveTrackColor = MhCard,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = fmtTime(durationMs),
                color = MhTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(end = 8.dp),
            )
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> CircularProgressIndicator(color = MhTubeAccent, strokeWidth = 2.dp)
                failed -> TubeWatchError(onRetry = { scope.launch { loadWatch() } })
                else -> {
                    val pb = playback
                    LazyColumn(Modifier.fillMaxSize()) {
                        if (pb != null) {
                            item {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    Text(
                                        text = pb.title.ifBlank { titleHint },
                                        color = MhTextPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = listOfNotNull(
                                            pb.channelName.takeIf { it.isNotBlank() },
                                            formatViews(pb.viewCount),
                                            if (pb.isLive) "LIVE" else null,
                                        ).joinToString(" • "),
                                        color = MhTextSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    // The channel itself: a tap opens the
                                    // channel screen (queue step 5, fourth
                                    // screen), where Subscribe lives as a
                                    // local follow. No channel id, no row —
                                    // the name is already in the line above.
                                    val channelId = pb.channelId
                                    if (!channelId.isNullOrBlank() && pb.channelName.isNotBlank()) {
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenChannel(channelId, pb.channelName) },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = pb.channelName,
                                                color = MhTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = "View channel",
                                                color = MhTubeAccent,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                    // Quality: Auto first, then every playable
                                    // picture the play call returned, best first.
                                    val qualities = pb.videoStreams
                                        .sortedByDescending { it.height }
                                    if (qualities.isNotEmpty()) {
                                        Spacer(Modifier.height(10.dp))
                                        TubeQualityRow(
                                            qualities = qualities,
                                            chosen = chosenQuality,
                                            onPick = { chosenQuality = it },
                                        )
                                    }
                                    // Save: this video into one of the viewer's
                                    // own local lists (queue step 5, playlist
                                    // screen) — the sheet holds the lists.
                                    // Note: the viewer's own note on this video
                                    // (queue step 5, notes screen) — the editor
                                    // stamps the current play position into it.
                                    // EQ: the equalizer page (queue step 5,
                                    // equalizer screen) — its pick shapes this
                                    // player's sound.
                                    // Play on: hand this video to another
                                    // device at the place reached (queue
                                    // step 5, play-on screen) — the sheet
                                    // holds the QR code and the link.
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                    ) {
                                        Button(
                                            onClick = { saveOpen = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("Save", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                            onClick = { noteOpen = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("Note", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                            onClick = onOpenEqualizer,
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("EQ", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Button(
                                            onClick = {
                                                playOnPositionMs = positionMs
                                                playOnOpen = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("Play on", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                            item {
                                Text(
                                    text = "Up next",
                                    color = MhTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                        items(related, key = { it.videoId }) { video ->
                            TubeRelatedRow(video) { onOpenVideo(video.videoId, video.title) }
                        }
                        if (relatedToken != null) {
                            item {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (relatedPaging) {
                                        CircularProgressIndicator(
                                            color = MhTubeAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    } else {
                                        Button(
                                            onClick = { scope.launch { loadMoreRelated() } },
                                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                                        ) {
                                            Text("Load more", color = MhTextPrimary, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                        if (pb != null && related.isEmpty()) {
                            item {
                                Text(
                                    text = "No related videos for this one.",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }
                        item { Spacer(Modifier.height(8.dp)) }
                    }
                }
            }
        }

        // The Save sheet, over the page: the video as the play call knows
        // it. It only opens once the answer has arrived, so pb is set.
        val pbForSave = playback
        if (saveOpen && pbForSave != null) {
            TubeSaveSheet(
                video = TubeVideo(
                    videoId = videoId,
                    title = pbForSave.title,
                    channelName = pbForSave.channelName,
                    channelId = pbForSave.channelId,
                    thumbnailUrl = pbForSave.thumbnailUrl,
                    durationText = null,
                    viewCountText = null,
                    publishedText = null,
                ),
                onDismiss = { saveOpen = false },
            )
        }

        // The Note editor, over the page: the video as the play call knows
        // it, with the position the player has reached. It only opens once
        // the answer has arrived, so pb is set. Saving blank text deletes
        // the note — the store's rule, stated in the editor itself.
        val pbForNote = playback
        if (noteOpen && pbForNote != null) {
            TubeNoteEditorDialog(
                title = pbForNote.title.ifBlank { titleHint },
                initialText = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, videoId)?.text.orEmpty(),
                currentPositionMs = positionMs,
                onSave = { text ->
                    TubeNoteStore.save(
                        TubeNoteKind.VIDEO,
                        videoId,
                        text,
                        TubeNoteSubject(
                            title = pbForNote.title,
                            channelName = pbForNote.channelName,
                            channelId = pbForNote.channelId.orEmpty(),
                            thumbnailUrl = pbForNote.thumbnailUrl.orEmpty(),
                            durationSeconds = pbForNote.lengthSeconds,
                        ),
                    )
                    noteOpen = false
                },
                onDismiss = { noteOpen = false },
            )
        }

        // The Play on sheet, over the page: the video at the position
        // captured when the button was tapped. It only opens once the
        // answer has arrived, so pb is set.
        val pbForPlayOn = playback
        if (playOnOpen && pbForPlayOn != null) {
            TubePlayOnSheet(
                videoId = videoId,
                title = pbForPlayOn.title.ifBlank { titleHint },
                positionMs = playOnPositionMs,
                onDismiss = { playOnOpen = false },
            )
        }
    }
}

/**
 * What the player opens for this answer and this quality pick. A muxed
 * stream opens alone; a picture-only stream opens merged with the best
 * sound-only stream. Null when nothing playable exists at all (a live
 * video, or an answer with only ciphered streams). Shared with the Shorts
 * reel, which plays the same answers one short at a time.
 */
internal fun tubeMediaSource(pb: TubePlayback, chosen: TubeStream?): androidx.media3.exoplayer.source.MediaSource? {
    val factory = ProgressiveMediaSource.Factory(DefaultHttpDataSource.Factory())
    fun single(url: String) = factory.createMediaSource(MediaItem.fromUri(url))
    val video = chosen ?: pb.bestMuxed
    if (video != null && video.playable) {
        val videoSource = single(video.url!!)
        if (video.isMuxed) return videoSource
        val audio = pb.bestAudio ?: return videoSource
        return MergingMediaSource(videoSource, single(audio.url!!))
    }
    // No muxed stream at all: best separate picture + sound.
    val v = pb.bestVideoOnly ?: return null
    val videoSource = single(v.url!!)
    val audio = pb.bestAudio ?: return videoSource
    return MergingMediaSource(videoSource, single(audio.url!!))
}

/** Quality chips: Auto, then each playable picture quality, best first. */
@Composable
private fun TubeQualityRow(
    qualities: List<TubeStream>,
    chosen: TubeStream?,
    onPick: (TubeStream?) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        TubeQualityChip(label = "Auto", selected = chosen == null) { onPick(null) }
        // One chip per quality label — two streams at the same height are one chip.
        qualities.mapNotNull { it.qualityLabel }.distinct().forEach { label ->
            val stream = qualities.first { it.qualityLabel == label }
            TubeQualityChip(
                label = label,
                selected = chosen?.itag == stream.itag,
            ) { onPick(stream) }
        }
    }
}

@Composable
private fun TubeQualityChip(label: String, selected: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MhTubeAccent else MhCard)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** One related video: small thumbnail, title, channel and views — tap opens it. */
@Composable
private fun TubeRelatedRow(video: TubeVideo, onOpen: () -> Unit) {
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
            Text(
                text = listOfNotNull(
                    video.channelName.takeIf { it.isNotBlank() },
                    video.viewCountText,
                    video.publishedText,
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The play call answered nothing playable (or YouTube did not answer): plain words + Retry. */
@Composable
private fun TubeWatchError(onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = "Could not load this video",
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

private fun fmtTime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

private fun formatViews(n: Long): String? = when {
    n <= 0 -> null
    n >= 1_000_000 -> "%.1fM views".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK views".format(n / 1_000.0)
    else -> "$n views"
}
