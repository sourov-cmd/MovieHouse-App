package dev.sourovstore.moviehouse.ui.mode

import android.view.SurfaceView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.TubeAnimatedArtwork
import dev.sourovstore.moviehouse.data.TubeArtworkLoop
import dev.sourovstore.moviehouse.data.TubeArtworkMatch
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeSong

/**
 * MH TUBE — ANIMATED ARTWORK OVER THE POSTER (Music re-audit)
 * =============================================================================
 * The full music player's motion artwork, laid over the poster box: the
 * album's Apple Music loop or the song's Spotify Canvas, looping muted
 * on a small player of its own that never touches the song's sound.
 * Flow's arrangement, our own code.
 *
 * It only exists while the full player stands and the settings switch
 * is on, so a collapsed player never asks the artwork service
 * anything; Wi-Fi only (the standing pick) keeps it off mobile data
 * entirely — lookup and loop alike. The poster stays underneath the
 * whole time: the loop fades in over it once its first frame renders,
 * and a song with no loop, a lookup that could not answer, or a loop
 * that fails to play all leave the poster exactly as it was. A loop
 * that fails is forgotten, so the next open asks again instead of
 * replaying a dead address. The loop keeps moving while the song is
 * paused, like Flow's; closing the player releases it.
 */
@Composable
internal fun TubeAnimatedArtwork(song: TubeSong, modifier: Modifier = Modifier) {
    if (!TubeSettingsStore.animatedArtwork) return
    if (TubeSettingsStore.artworkWifiOnly && Connectivity.metered) return
    val source = TubeSettingsStore.artworkSource
    var loop by remember(song.videoId, source) { mutableStateOf<TubeArtworkLoop?>(null) }
    LaunchedEffect(song.videoId, source) {
        loop = runCatching { TubeAnimatedArtwork.loopFor(song, source) }.getOrNull()
    }
    val standing = loop ?: return
    // The poster box is square, so the square cut stands; the tall cut
    // is kept for a tall space if the player ever grows one.
    val url = standing.urlFor(tallSpace = false) ?: return
    TubeArtworkLoopView(song = song, loop = standing, url = url, modifier = modifier)
}

@Composable
private fun TubeArtworkLoopView(
    song: TubeSong,
    loop: TubeArtworkLoop,
    url: String,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val quality = TubeSettingsStore.artworkQuality
    // The poster box is 180dp; Auto sizes the loop to that space.
    val viewportPx = with(LocalDensity.current) { 180.dp.roundToPx() }
    var firstFrame by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    val player = remember(url, quality) {
        val trackSelector = DefaultTrackSelector(context).apply {
            setParameters(
                buildUponParameters().setMaxVideoSize(
                    if (loop.isCanvas) {
                        Int.MAX_VALUE
                    } else {
                        TubeArtworkMatch.qualityMaxWidth(quality, viewportPx)
                    },
                    Int.MAX_VALUE,
                ),
            )
        }
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrame = true
            }

            override fun onPlayerError(error: PlaybackException) {
                failed = true
                TubeAnimatedArtwork.forget(song)
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    if (failed) return
    val shown by animateFloatAsState(
        targetValue = if (firstFrame) 1f else 0f,
        animationSpec = tween(400),
        label = "artwork-loop",
    )
    Box(modifier.alpha(shown)) {
        AndroidView(
            factory = { ctx -> SurfaceView(ctx).also { player.setVideoSurfaceView(it) } },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
