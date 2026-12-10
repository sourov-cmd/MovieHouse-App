package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay

/**
 * The handle a host holds to its mini player's play/pause: the player
 * itself lives inside [TubeAudioMiniPlayer], so a host's rows toggle
 * through this — a tap on the playing song pauses it, like the Music tab.
 */
class TubeAudioControl {
    internal var togglePlay: (() -> Unit)? = null
}

/**
 * MH TUBE — THE SHARED AUDIO MINI PLAYER (owner, 2026-12-10 — queue step 5,
 * eleventh screen: the artist and album pages)
 * =============================================================================
 * One audio-only player for every place a song plays outside the Music tab:
 * the artist page's Top songs and the album page's track list. It is the
 * Music tab's own mini player, lifted out unchanged in behaviour — the same
 * player call ([TubeClient.player], ANDROID_VR), only the audio stream —
 * the best, or the lightest when the viewer picked Data saver in the
 * Tube's settings (queue step 5, settings screen) — no picture ever, the
 * bar pinned under the list: poster, title/artist, the
 * time, a progress line, play/pause and a close that stops it.
 *
 * The host owns which song is current ([song]) and is told, through
 * [onPlayingChanged], when playback starts and stops, so its rows can show
 * which song is playing. The player itself lives here and is released when
 * this bar goes — leaving the page stops the song, like the Music tab.
 * A played song goes into the local watch history (Library tab), on the
 * player answer, like the watch page's. A song with no audio stream says so
 * in the bar instead of spinning.
 *
 * The Music tab keeps its own copy of this same behaviour (it was proven
 * first and is not touched); this shared one serves the pages that came
 * after it, so the third copy is not written again.
 */
@Composable
fun TubeAudioMiniPlayer(
    song: TubeSong?,
    onClose: () -> Unit,
    onPlayingChanged: (Boolean) -> Unit = {},
    control: TubeAudioControl? = null,
) {
    val context = LocalContext.current

    var songLoading by remember { mutableStateOf(false) }
    var songError by remember { mutableStateOf(false) }

    // This bar's own audio player: no surface, sound only. Built once for
    // the bar and released when the bar goes, so leaving the page stops it.
    val player = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }

    // The recap's ledger (queue step 5, recap screen): how long this song
    // actually played — counted while it plays. The refs keep the flush
    // reading the latest song and count, not the ones from when the bar was
    // built; a song change flushes the one before it, and the bar going
    // flushes the last one.
    var playedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(1000)
            playedSeconds++
        }
    }
    val songRef = rememberUpdatedState(song)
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
            override fun onIsPlayingChanged(v: Boolean) {
                isPlaying = v
                onPlayingChanged(v)
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    songError = false
                    // The equalizer (queue step 5, equalizer screen): the
                    // session is real now, so the picked shape can ride
                    // on it — a no-op when shaping is off, or when this
                    // bar's player already carries an effect.
                    TubeEq.attach(player)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                songError = true
                buffering = false
            }
        }
        player.addListener(listener)
        control?.togglePlay = { if (player.isPlaying) player.pause() else player.play() }
        onDispose {
            player.removeListener(listener)
            control?.togglePlay = null
            flushSession()
            TubeEq.detach(player)
            player.release()
        }
    }

    // The clock for the bar, refreshed twice a second.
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
    LaunchedEffect(song) {
        flushSession()
        val s = song ?: return@LaunchedEffect
        songLoading = true
        songError = false
        val pb = TubeClient.player(s.videoId)
        val audio = pb?.let { TubeSettingsStore.preferredAudio(it) }
        val audioUrl = audio?.url
        if (pb != null && audioUrl != null) {
            if (TubeSettingsStore.saveHistory) {
                TubeHistoryStore.record(s.videoId, s.title, s.artist, s.thumbnailUrl)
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

    // Nothing to show until a song is picked.
    val s = song ?: return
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
                if (!s.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = s.thumbnailUrl,
                        contentDescription = s.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (songError) "Could not play this song" else s.title,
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
                            s.artist.takeIf { it.isNotBlank() },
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
            IconButton(onClick = { player.stop(); onClose() }) {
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
