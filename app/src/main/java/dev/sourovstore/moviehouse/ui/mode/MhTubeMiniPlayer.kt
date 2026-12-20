package dev.sourovstore.moviehouse.ui.mode

import android.content.Context
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.ui.common.PauseWhenAway
import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * MH TUBE — VIDEO MINI PLAYER (owner, 2026-12-17 video; Flow's shape read
 * from its code 2026-12-18: DraggablePlayerLayout, MiniPlayerControls,
 * PlayerPreferences)
 * =============================================================================
 * Collapsing the watch page (the chevron, or a swipe down on the picture)
 * no longer kills the video: the watch page hands its own player to
 * [TubeVideoMiniSession] and the shell floats it as a small window over the
 * tabs — the same player, so playback never restarts on the way down.
 *
 * Flow's measurements, in our own code: the window is 45% of the screen
 * width (its default mini scale), keeps the video's own shape, rests 8dp
 * from the edges in a corner (bottom-right first), corners rounded 12dp,
 * draggable to any corner, dragged well past the bottom it closes. Its
 * controls are Flow's defaults: play/pause top-start and close top-end on
 * dark circles, a 2dp progress line along the foot — Flow's skip and
 * next/previous mini buttons are settings that default off there, so they
 * do not stand here either. A tap on the picture opens the watch page
 * again at the place reached; that page builds its own player and reloads
 * the stream (Flow expands the same player seamlessly — named gap).
 *
 * The session is the one video mini there is: opening another video from
 * the shell closes it first, and its close button releases the player,
 * the equalizer and the background session, and writes the recap ledger
 * for the whole sitting (watch page + mini). While a channel, playlist or
 * settings page stands over the shell the window is not drawn — playback
 * carries on and the window is back with the shell (Flow draws it over
 * every page — named gap). A finished video shows Replay; autoplay-next
 * does not advance inside the mini yet (named gap).
 */
object TubeVideoMiniSession {

    class Session(
        val player: ExoPlayer,
        var videoId: String,
        var title: String,
        var channelName: String,
        var thumbnailUrl: String?,
        var aspect: Float,
        /** Seconds actually played on the watch page before collapsing. */
        var playedSeconds: Long,
        /** What Next walks: playlist rows after this one, else related. */
        var upNext: List<TubeVideo> = emptyList(),
        /** A playlist queue plays through whether autoplay is on or not. */
        var inPlaylistQueue: Boolean = false,
    ) {
        /** Videos already left behind in this sitting, for Previous. */
        val history = mutableListOf<TubeVideo>()
    }

    var session by mutableStateOf<Session?>(null)
        private set

    /** The watch page hands its player over; any older mini closes first. */
    fun adopt(context: Context, next: Session) {
        if (session?.player !== next.player) close(context)
        session = next
    }

    /** Close for good: ledger, equalizer, background session, player. */
    fun close(context: Context) {
        val s = session ?: return
        session = null
        if (s.playedSeconds >= TubeWatchStatsStore.MIN_SECONDS &&
            TubeSettingsStore.allowsLearning()
        ) {
            TubeWatchStatsStore.record(
                s.videoId, s.title, s.channelName, s.thumbnailUrl,
                s.playedSeconds, isSong = false,
            )
        }
        TubeEq.detach(s.player)
        TubeBackgroundPlay.unregister(context, s.player)
        s.player.release()
    }

    /**
     * Expanding back to the watch page: the page builds its own player at
     * the position reached, so this one is released without a ledger
     * write — the seconds ride along in [Session.playedSeconds] and the
     * page writes the whole sitting when it goes.
     */
    fun takeForExpand(context: Context): Session? {
        val s = session ?: return null
        session = null
        TubeEq.detach(s.player)
        TubeBackgroundPlay.unregister(context, s.player)
        s.player.release()
        return s
    }
}

/**
 * The floating window over the shell's content. [onExpand] opens the watch
 * page at the position reached, carrying the played seconds with it.
 */
@Composable
fun TubeVideoMiniPlayer(
    session: TubeVideoMiniSession.Session,
    onExpand: (videoId: String, title: String, positionMs: Long, playedSeconds: Long) -> Unit,
) {
    val context = LocalContext.current
    val player = session.player
    var isPlaying by remember(session) { mutableStateOf(player.isPlaying) }
    var buffering by remember(session) {
        mutableStateOf(player.playbackState == Player.STATE_BUFFERING)
    }
    var ended by remember(session) {
        mutableStateOf(player.playbackState == Player.STATE_ENDED)
    }
    val scope = rememberCoroutineScope()
    var advancing by remember(session) { mutableStateOf(false) }
    var positionMs by remember(session) { mutableLongStateOf(0L) }
    var durationMs by remember(session) { mutableLongStateOf(0L) }

    DisposableEffect(session) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) { isPlaying = v }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                ended = state == Player.STATE_ENDED
            }
            override fun onVideoSizeChanged(
                videoSize: androidx.media3.common.VideoSize,
            ) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    session.aspect = videoSize.width.toFloat() *
                        videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }
        }
        player.addListener(listener)
        // The floating window's buttons act on this player while it is
        // the frontmost Tube picture, as the watch page's did.
        val controls = object : Pip.Frontmost.Controls {
            override val playing: Boolean get() = player.isPlaying
            override val aspect: Float get() = session.aspect
            override val wantsToPlay: Boolean
                get() = player.isPlaying || player.playWhenReady
            override fun playPause() {
                if (player.isPlaying || player.playWhenReady) player.pause()
                else player.play()
            }
            override fun nudge(ms: Long) {
                runCatching {
                    val d = player.duration
                    val to = (player.currentPosition + ms).coerceAtLeast(0L)
                    player.seekTo(if (d > 0) to.coerceAtMost(d - 1_000) else to)
                }
            }
        }
        Pip.Frontmost.tube = controls
        // The shared sleep timer follows the picture into the mini
        // window, so a timer set on the watch page still fires.
        val sleepToken = TubeSleepTimer.attach(
            pause = { player.pause() },
            exit = {
                (context as? android.app.Activity)?.finish()
            },
        )
        onDispose {
            player.removeListener(listener)
            if (Pip.Frontmost.tube === controls) Pip.Frontmost.tube = null
            TubeSleepTimer.detach(sleepToken)
        }
    }
    // The recap ledger keeps counting while the mini plays.
    LaunchedEffect(session, isPlaying) {
        while (isPlaying) {
            delay(1000)
            session.playedSeconds++
        }
    }
    LaunchedEffect(session) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            delay(500)
        }
    }
    // Next/Previous and autoplay advance inside the mini itself (Flow's
    // mini walks the same queue): the same player loads the next video,
    // the finished one's seconds go to the ledger, and the new video's
    // related rows become the road onward. A playlist queue plays
    // through whether autoplay-next is on or not, as on the watch page.
    fun loadInMini(target: TubeVideo, rememberCurrent: Boolean) {
        if (advancing) return
        advancing = true
        scope.launch {
            val pbDeferred = async { TubeClient.player(target.videoId) }
            val nxDeferred = async { TubeClient.watchNext(target.videoId) }
            val pb = pbDeferred.await()
            val source = pb?.let { tubeMediaSource(it, null, context = context) }
            if (pb == null || source == null) {
                advancing = false
                return@launch
            }
            if (rememberCurrent) {
                session.history.add(
                    TubeVideo(
                        videoId = session.videoId,
                        title = session.title,
                        channelName = session.channelName,
                        channelId = null,
                        thumbnailUrl = session.thumbnailUrl,
                        durationText = null,
                        viewCountText = null,
                        publishedText = null,
                    ),
                )
            }
            if (session.playedSeconds >= TubeWatchStatsStore.MIN_SECONDS &&
                TubeSettingsStore.allowsLearning()
            ) {
                TubeWatchStatsStore.record(
                    session.videoId, session.title, session.channelName,
                    session.thumbnailUrl, session.playedSeconds,
                    isSong = false,
                )
            }
            val nx = nxDeferred.await()
            session.videoId = target.videoId
            session.title = pb.title.ifBlank { target.title }
            session.channelName = pb.channelName
            session.thumbnailUrl = pb.thumbnailUrl
            session.playedSeconds = 0
            if (!session.inPlaylistQueue) {
                session.upNext = nx?.related.orEmpty()
                    .filter { it.videoId != target.videoId }
            } else {
                session.upNext = session.upNext
                    .dropWhile { it.videoId != target.videoId }.drop(1)
            }
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
            advancing = false
        }
    }
    fun goNextInMini() {
        session.upNext.firstOrNull { it.videoId != session.videoId }
            ?.let { loadInMini(it, rememberCurrent = true) }
    }
    fun goPreviousInMini() {
        val prev = session.history.lastOrNull()
        if (prev == null) {
            player.seekTo(0)
            player.play()
        } else {
            session.history.removeAt(session.history.lastIndex)
            // The video being left goes back to the head of the road.
            session.upNext = listOf(
                TubeVideo(
                    videoId = session.videoId,
                    title = session.title,
                    channelName = session.channelName,
                    channelId = null,
                    thumbnailUrl = session.thumbnailUrl,
                    durationText = null,
                    viewCountText = null,
                    publishedText = null,
                ),
            ) + session.upNext
            loadInMini(prev, rememberCurrent = false)
        }
    }
    LaunchedEffect(ended, session) {
        if (ended && TubeSleepTimer.endOfMedia) {
            // Sleep timer, end of this video: stop in the mini too.
            TubeSleepTimer.fireEndOfMedia()
        } else if (ended && (session.inPlaylistQueue ||
                TubeSettingsStore.autoplayNext)
        ) {
            goNextInMini()
        }
    }
    // With Background play off, leaving the app pauses the mini too.
    PauseWhenAway(
        player,
        keepPlaying = { TubeSettingsStore.backgroundPlay || Pip.active },
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val marginPx = with(density) { 8.dp.toPx() }
        val miniWidth = maxWidth * 0.45f
        val aspect = session.aspect.coerceIn(0.5f, 2.4f)
        val miniHeight = miniWidth / aspect
        val maxXPx = with(density) { (maxWidth - miniWidth).toPx() } - marginPx
        val maxYPx = with(density) { (maxHeight - miniHeight).toPx() } - marginPx
        // Resting corner, bottom-right first (Flow's default corner).
        var offsetX by remember(session) { mutableFloatStateOf(Float.NaN) }
        var offsetY by remember(session) { mutableFloatStateOf(Float.NaN) }
        if (offsetX.isNaN()) offsetX = maxXPx
        if (offsetY.isNaN()) offsetY = maxYPx

        Box(
            Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .width(miniWidth)
                .height(miniHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black)
        ) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { player.setVideoSurfaceView(it) }
                },
                update = { it.keepScreenOn = isPlaying },
                modifier = Modifier.fillMaxSize(),
            )
            // Tap expands, drag moves between corners; this layer sits
            // under the buttons so their taps never expand the window.
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(session) {
                    detectTapGestures {
                        val at = player.currentPosition.coerceAtLeast(0)
                        val played = session.playedSeconds
                        val taken = TubeVideoMiniSession.takeForExpand(context)
                        if (taken != null) {
                            onExpand(taken.videoId, taken.title, at, played)
                        }
                    }
                }
                    .pointerInput(session, maxXPx, maxYPx) {
                    detectDragGestures(
                        onDragEnd = {
                            // Dragged well past the bottom: close, as a
                            // swipe down off the screen does in Flow.
                            if (offsetY > maxYPx + with(density) { 72.dp.toPx() }) {
                                TubeVideoMiniSession.close(context)
                            } else {
                                offsetX = if (offsetX < maxXPx / 2f) marginPx else maxXPx
                                offsetY = if (offsetY < maxYPx / 2f) marginPx else maxYPx
                            }
                        },
                    ) { change, drag ->
                        change.consume()
                        offsetX = (offsetX + drag.x).coerceIn(marginPx, maxXPx)
                        offsetY = (offsetY + drag.y)
                            .coerceIn(marginPx, maxYPx + with(density) { 120.dp.toPx() })
                    }
                },
            )
            // Play/pause, top-start on its dark circle (Flow's mini).
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(42.dp)
                    .clickable {
                        if (ended) {
                            player.seekTo(0)
                            player.play()
                        } else if (player.isPlaying || player.playWhenReady) {
                            player.pause()
                        } else {
                            player.play()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (buffering && !ended) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(24.dp),
                        )
                    } else {
                        Icon(
                            imageVector = when {
                                ended -> Icons.Rounded.Replay
                                isPlaying -> Icons.Rounded.Pause
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = when {
                                ended -> "Replay"
                                isPlaying -> "Pause"
                                else -> "Play"
                            },
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
            // Close, top-end on its dark circle.
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(42.dp)
                    .clickable { TubeVideoMiniSession.close(context) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close mini player",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
            // Foot row in Flow's order: Previous, skip back, skip
            // forward, Next — each pair behind its own setting, both
            // defaulting off there (36dp touch, 24dp circle and mark).
            if (TubeSettingsStore.miniSkipControls ||
                TubeSettingsStore.miniNextPrevControls
            ) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val buttons = buildList {
                        if (TubeSettingsStore.miniNextPrevControls) {
                            add(
                                Triple(
                                    Icons.Rounded.SkipPrevious,
                                    "Previous",
                                ) { goPreviousInMini() },
                            )
                        }
                        if (TubeSettingsStore.miniSkipControls) {
                            add(
                                Triple(
                                    Icons.Rounded.Replay10,
                                    "Skip back 10 seconds",
                                ) {
                                    runCatching {
                                        val d = player.duration
                                        val to = (player.currentPosition -
                                            10_000L).coerceAtLeast(0L)
                                        player.seekTo(
                                            if (d > 0) {
                                                to.coerceAtMost(d - 1_000)
                                            } else {
                                                to
                                            },
                                        )
                                    }
                                    Unit
                                },
                            )
                            add(
                                Triple(
                                    Icons.Rounded.Forward10,
                                    "Skip forward 10 seconds",
                                ) {
                                    runCatching {
                                        val d = player.duration
                                        val to = (player.currentPosition +
                                            10_000L).coerceAtLeast(0L)
                                        player.seekTo(
                                            if (d > 0) {
                                                to.coerceAtMost(d - 1_000)
                                            } else {
                                                to
                                            },
                                        )
                                    }
                                    Unit
                                },
                            )
                        }
                        if (TubeSettingsStore.miniNextPrevControls) {
                            add(
                                Triple(
                                    Icons.Rounded.SkipNext,
                                    "Next",
                                ) { goNextInMini() },
                            )
                        }
                    }
                    buttons.forEach { (icon, label, action) ->
                        Box(
                            Modifier
                                .size(36.dp)
                                .clickable { action() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }
            // The 2dp progress line along the foot.
            val fraction = if (durationMs > 0) {
                (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .background(MhRed),
                )
            }
        }
    }
}
