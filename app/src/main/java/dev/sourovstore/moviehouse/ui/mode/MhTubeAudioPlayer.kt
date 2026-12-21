package dev.sourovstore.moviehouse.ui.mode

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.withFrameMillis
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import android.view.SurfaceView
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeCrossfade
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeLyricLine
import dev.sourovstore.moviehouse.data.TubeLyrics
import dev.sourovstore.moviehouse.data.TubeMusicQueue
import dev.sourovstore.moviehouse.data.TubeMusicVideoLookup
import dev.sourovstore.moviehouse.data.TubeMusicRadio
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeRepeatMode
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeScrobble
import dev.sourovstore.moviehouse.data.TubeWatchStatsStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.ui.common.PauseWhenAway
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The handle a host holds to its mini player's play/pause: the player
 * itself lives inside [TubeAudioMiniPlayer], so a host's rows toggle
 * through this — a tap on the playing song pauses it, like the Music tab.
 */
class TubeAudioControl {
    internal var togglePlay: (() -> Unit)? = null
}

/**
 * Crossfade's working state for one mini player: the next song
 * prepared on the standby player, the answer it was prepared from
 * (its lyrics are owed at the handover), whether the overlap is
 * running, the pair whose preparation already failed once (never
 * retried in a loop — the plain change stands for it), the audio
 * pick the prepared stream was chosen under, and the song a handover
 * just adopted, so its song effect does not fetch it again. A plain
 * holder, not Compose state: the monitor loop and both players'
 * listeners act on it between compositions.
 */
private class TubeCrossfadeRun {
    var target: TubeSong? = null
    var playback: TubePlayback? = null
    var fading: Boolean = false
    // Each player's Normalize-volume level for the song it holds
    // (1 when the answer named no loudness); the switch decides
    // whether it sounds, the crossfade gains multiply over it.
    var loudnessVolumeA: Float = 1f
    var loudnessVolumeB: Float = 1f
    var failedPair: String? = null
    var audioOption: String? = null
    var adoptedId: String? = null
    var adoptedPlayback: TubePlayback? = null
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
 * Leaving the APP is different (2026-12-11): with the Tube's Background
 * play switch on, the song registers with [TubeBackgroundPlay] — media
 * notification and lock-screen player, next/previous walking this queue —
 * and keeps playing; with it off, leaving pauses the song and coming back
 * resumes it only if it was playing, the watch page's manners.
 * A played song goes into the local watch history (Library tab), on the
 * player answer, like the watch page's. A song with no audio stream says so
 * in the bar instead of spinning.
 *
 * Queue + full player + lyrics (night queue 1): the host passes the list
 * the song was tapped in ([queueSongs] — a shelf, top songs, an album's
 * tracks) and is told through [onSongChange] when the queue moves, so a
 * song ending plays the next in that list instead of stopping. Tapping
 * the bar opens the full player: seek, previous/next, shuffle, repeat
 * (off/all/one), the synced lyrics read from the song's own caption
 * track ([TubeClient.lyrics] — no track, no lyrics, said plainly), and
 * the queue list itself. The Music tab now uses this same player, so
 * there is one music player, not two.
 *
 * Radio (start radio / autoplay similar): the full player's Start radio
 * asks YouTube Music for the similar songs behind the playing song
 * ([TubeClient.musicRadio]) and the queue becomes that radio — seed
 * current, similar songs behind it, the next page fetched as the queue
 * runs low, so a song ending keeps playing similar songs instead of
 * stopping at the tapped list's end. Stopping the radio returns to the
 * host's list at whatever song is playing; tapping a song outside the
 * radio (a host row) ends the radio the same way. Starting a radio
 * turns shuffle off: the radio's own order is the point. A radio that
 * cannot start, or a page that cannot load, says so in the full player
 * and never pretends the tapped list was a radio.
 *
 * Crossfade (Music re-audit): with a crossfade length picked in the
 * Tube's settings (Off by default, so the plain change between songs
 * stands until the viewer asks), the next song in the queue — shuffle,
 * repeat-all and radio order included, repeat-one excluded, since that
 * song replays itself — is fetched and prepared on a second, silent
 * player ahead of the ending song's last seconds, then the two overlap
 * on [TubeCrossfade]'s equal-power curve and the prepared player
 * becomes the player: the bar, the full player, the background session
 * and the equalizer all move to it, and the song the host shows changes
 * at the handover, already a fade-length in. A manual Next, Previous,
 * queue jump or seek is still immediate (Next mid-fade finishes the
 * move at once); pausing — bar, full player, notification or leaving
 * the app with background play off — pauses both songs, and resuming
 * resumes both. A next song that cannot be prepared, is too short to
 * fade into, or is not ready in time simply gets the plain change at
 * the end, exactly as with crossfade off; nothing pretends a fade
 * happened. The radio's still-unfetched next page cannot fade either —
 * it is fetched at the queue's end as before, though the radio
 * prefetch in the last three songs usually has it standing in time.
 *
 * Song/Video switch (Music re-audit): the full player's Song | Video
 * row. Video looks up the song's official music video
 * ([TubeClient.musicVideoFor] — itself when the row already is a
 * video, otherwise the strict match out of one Music search) and
 * swaps this same player to its picture at the same place, keeping
 * the play/pause choice; Song swaps back to the audio stream at the
 * same place. The queue, history, lyrics, Like/Save and the
 * background session keep naming the song, never its video. A song
 * with no official video says so and keeps playing as a song; only
 * the flip the viewer just made falls back to Song — later songs
 * without a video keep the mode on and show the poster. Crossfade
 * stands down while Video is on (its prepared next song is an audio
 * stream; the plain change stands, then the next song's video is
 * looked up). Closing the full player leaves the video's sound
 * playing in the bar; the picture returns with the player.
 *
 * Like + Save (Music save): the full player's Like keeps the song in
 * the local liked songs ([TubeMusicSaveStore] — the Music and Library
 * tabs list them); Save opens the watch page's own local-playlist
 * sheet ([TubeSaveSheet]) with the song as the video it is under the
 * skin. Both are this phone's keeps only — no YouTube account stands
 * behind either, and neither pretends otherwise.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TubeAudioMiniPlayer(
    song: TubeSong?,
    onClose: () -> Unit,
    onPlayingChanged: (Boolean) -> Unit = {},
    control: TubeAudioControl? = null,
    queueSongs: List<TubeSong> = emptyList(),
    onSongChange: (TubeSong) -> Unit = {},
    onOpenArtist: ((String) -> Unit)? = null,
    onOpenAlbum: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current

    var songLoading by remember { mutableStateOf(false) }
    var songError by remember { mutableStateOf(false) }
    // The song whose audio is actually in the player — what the background
    // session may name. A song still loading, or one that could not play,
    // is never named while the previous song is what would be heard.
    var loadedSong by remember { mutableStateOf<TubeSong?>(null) }
    var fullOpen by remember { mutableStateOf(false) }
    var fullOpenQueue by remember { mutableStateOf(false) }
    var saveOpen by remember { mutableStateOf(false) }
    var optionsOpen by remember { mutableStateOf(false) }
    var fullOptionsOpen by remember { mutableStateOf(false) }
    var audioSettingsOpen by remember { mutableStateOf(false) }
    var sleepOpen by remember { mutableStateOf(false) }
    var repeat by remember { mutableStateOf(TubeRepeatMode.OFF) }
    var shuffle by remember { mutableStateOf(false) }
    var shuffledSongs by remember { mutableStateOf<List<TubeSong>?>(null) }
    var lyricLines by remember { mutableStateOf<List<TubeLyricLine>>(emptyList()) }
    var lyricsLoading by remember { mutableStateOf(false) }
    // Radio state: on only once a page has actually landed, so the queue
    // below never swaps to an empty promise while the fetch runs.
    var radioOn by remember { mutableStateOf(false) }
    var radioSongs by remember { mutableStateOf<List<TubeSong>>(emptyList()) }
    var radioContinuation by remember { mutableStateOf<String?>(null) }
    var radioLoading by remember { mutableStateOf(false) }
    var radioFailed by remember { mutableStateOf(false) }
    // Song/Video switch state: the mode the viewer picked, whether a
    // lookup is running, the video actually in the player for the
    // current song (null = the song form is what plays), and the
    // plain line saying why no picture stands, when there is one.
    var videoMode by remember { mutableStateOf(false) }
    var videoLoading by remember { mutableStateOf(false) }
    var videoSongId by remember { mutableStateOf<String?>(null) }
    var videoNote by remember { mutableStateOf<String?>(null) }
    // Crossfade's working state, in a plain holder rather than Compose
    // state: the monitor loop, both players' listeners and the controls
    // all read and write it between compositions, and none of them may
    // act on a stale copy. Nothing on screen draws from it directly.
    val fadeRun = remember { TubeCrossfadeRun() }
    val scope = rememberCoroutineScope()

    // The queue the current song sits in: the host's list, or itself
    // alone. With shuffle on it is that list's shuffled order (playing
    // song first, made when shuffle was turned on); a different list
    // tapped while shuffle stays on owes a fresh shuffle, made by the
    // effect below — until it lands, the host's own order shows, never a
    // stale shuffle of some other shelf.
    // Play next / Add to queue from the mini Options sheet edit
    // this bar's own copy of the queue (Flow edits the player's
    // queue); a fresh host list starts clean.
    var queueOverride by remember(queueSongs) {
        mutableStateOf<List<TubeSong>?>(null)
    }
    val baseQueue = queueOverride ?: queueSongs
    val effectiveSongs = if (radioOn && radioSongs.isNotEmpty()) {
        radioSongs
    } else if (shuffle) {
        shuffledSongs?.takeIf {
            TubeMusicQueue.sameSongs(it, baseQueue)
        } ?: baseQueue
    } else {
        baseQueue
    }
    // A radio page still to fetch is a Next waiting to happen, even at
    // the last loaded song — the mini bar, the full player and the
    // background session all offer it on this.
    val radioHasMore = radioOn && radioContinuation != null
    val queue = song?.let { TubeMusicQueue.of(effectiveSongs, it) }
    LaunchedEffect(shuffle, baseQueue, song?.videoId) {
        val s = song
        if (shuffle && s != null &&
            shuffledSongs?.let {
                TubeMusicQueue.sameSongs(it, baseQueue)
            } != true
        ) {
            shuffledSongs = TubeMusicQueue.shuffledOrder(baseQueue, s)
        }
    }

    // This bar's own audio players: no surface, sound only. Two stand
    // ready so a crossfade can overlap the ending song with the next
    // one; [player] is the one the bar, the session and the controls
    // speak to, the other is the silent standby a fade prepares on.
    // Both are built once for the bar and released when the bar goes,
    // so leaving the page stops the sound.
    val playerA = remember { ExoPlayer.Builder(context).build() }
    val playerB = remember { ExoPlayer.Builder(context).build() }
    var activePlayer by remember { mutableStateOf(playerA) }
    val player = activePlayer
    val standbyPlayer = if (player === playerA) playerB else playerA

    // The volume a player stands at outside a fade: its song's
    // Normalize-volume level while that switch is on, else full.
    fun baseVolume(p: ExoPlayer): Float =
        if (!TubeSettingsStore.musicNormalizeVolume) {
            1f
        } else if (p === playerA) {
            fadeRun.loudnessVolumeA
        } else {
            fadeRun.loudnessVolumeB
        }

    fun setLoudnessVolume(p: ExoPlayer, volume: Float) {
        if (p === playerA) fadeRun.loudnessVolumeA = volume
        else fadeRun.loudnessVolumeB = volume
    }

    // Tempo & Pitch (Flow's Audio Settings): both players carry the
    // pick, so a crossfade handover never changes the sound's speed
    // or pitch mid-song. Pitch semitones become the player's ratio.
    val musicSpeed = TubeSettingsStore.musicSpeed
    val musicPitch = TubeSettingsStore.musicPitchSemitones
    LaunchedEffect(musicSpeed, musicPitch) {
        val pitch = Math.pow(2.0, musicPitch / 12.0).toFloat()
        playerA.playbackParameters = PlaybackParameters(musicSpeed, pitch)
        playerB.playbackParameters = PlaybackParameters(musicSpeed, pitch)
    }

    // Normalize volume toggled mid-song: the standing song levels
    // (or unlevels) at once; mid-fade the monitor's next tick
    // multiplies the fade gains over the new base.
    val musicNormalize = TubeSettingsStore.musicNormalizeVolume
    LaunchedEffect(musicNormalize) {
        if (!fadeRun.fading) {
            player.volume = baseVolume(player)
            standbyPlayer.volume = baseVolume(standbyPlayer)
        }
    }

    // Audio offload (Flow's switch): allowed only while the
    // equalizer leaves the sound untouched, tempo and pitch stand
    // at Normal, and no crossfade will overlap songs — offloaded
    // audio bypasses every processor. Gapless stays required.
    val musicOffload = TubeSettingsStore.musicAudioOffload
    val eqPreset = TubeEqStore.preset
    val crossfadePick = TubeSettingsStore.crossfade
    val crossfadePaused = TubeSettingsStore.crossfadePaused
    LaunchedEffect(
        musicOffload, eqPreset, musicSpeed, musicPitch,
        crossfadePick, crossfadePaused,
    ) {
        val allowed = musicOffload &&
            eqPreset == TubeEqStore.PRESET_OFF &&
            kotlin.math.abs(musicSpeed - 1f) < 0.0001f &&
            kotlin.math.abs(musicPitch) < 0.0001f &&
            TubeSettingsStore.crossfadeActiveMs() == 0L
        for (p in listOf(playerA, playerB)) {
            p.trackSelectionParameters = p.trackSelectionParameters
                .buildUpon()
                .setAudioOffloadPreferences(
                    TrackSelectionParameters.AudioOffloadPreferences
                        .Builder()
                        .setAudioOffloadMode(
                            if (allowed) {
                                TrackSelectionParameters
                                    .AudioOffloadPreferences
                                    .AUDIO_OFFLOAD_MODE_ENABLED
                            } else {
                                TrackSelectionParameters
                                    .AudioOffloadPreferences
                                    .AUDIO_OFFLOAD_MODE_DISABLED
                            },
                        )
                        .setIsGaplessSupportRequired(true)
                        .build(),
                )
                .build()
        }
    }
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
        if (s != null && secs >= TubeWatchStatsStore.MIN_SECONDS &&
            TubeSettingsStore.allowsLearning()
        ) {
            TubeWatchStatsStore.record(s.videoId, s.title, s.artist, s.thumbnailUrl, secs, isSong = true)
        }
        playedSeconds = 0
    }

    // Moving in the queue. The refs keep the player's ended-callback
    // reading the latest queue/repeat, not the ones from when the bar was
    // built. Repeat-one on its own end seeks back to 0 here; every other
    // move is the host's song change, which reloads through the effect
    // below exactly like a row tap.
    val queueRef = rememberUpdatedState(queue)
    val repeatRef = rememberUpdatedState(repeat)
    val onSongChangeRef = rememberUpdatedState(onSongChange)
    // The player's ended-callback and the background session captured
    // advance() when the bar was built, so radio state is read through
    // refs here, never the captured composition's values.
    val radioOnRef = rememberUpdatedState(radioOn)
    val radioSongsRef = rememberUpdatedState(radioSongs)
    val radioContinuationRef = rememberUpdatedState(radioContinuation)
    val radioLoadingRef = rememberUpdatedState(radioLoading)
    val playerRef = rememberUpdatedState(player)
    val standbyRef = rememberUpdatedState(standbyPlayer)
    val loadedSongRef = rememberUpdatedState(loadedSong)
    val videoModeRef = rememberUpdatedState(videoMode)

    // Drop a prepared or fading next song: the standby stops, both
    // volumes come back to full, and the ending song carries on alone
    // to its plain change. Every interruption of a fade — a seek, a
    // Previous, a queue jump, a row tap, the pick turned off, the next
    // song changing under it — goes through here.
    fun discardCrossfade() {
        standbyRef.value.stop()
        standbyRef.value.volume = baseVolume(standbyRef.value)
        playerRef.value.volume = baseVolume(playerRef.value)
        fadeRun.target = null
        fadeRun.playback = null
        fadeRun.fading = false
    }

    // The fade is over (or the ending song ended under it, or Next was
    // tapped mid-fade): the prepared player becomes the player, the
    // host is told the song it now holds, and the song effect adopts
    // the already-playing song instead of fetching it again. Guarded
    // by the holder, so the monitor loop and a player's ended-callback
    // racing here move the queue exactly once.
    fun completeCrossfade() {
        val target = fadeRun.target ?: return
        if (!fadeRun.fading) return
        val outgoing = playerRef.value
        val incoming = standbyRef.value
        fadeRun.fading = false
        fadeRun.target = null
        fadeRun.adoptedId = target.videoId
        fadeRun.adoptedPlayback = fadeRun.playback
        fadeRun.playback = null
        outgoing.stop()
        outgoing.volume = baseVolume(outgoing)
        incoming.volume = baseVolume(incoming)
        if (TubeSettingsStore.allowsWatchHistory()) {
            TubeHistoryStore.record(target.videoId, target.title, target.artist, target.thumbnailUrl)
        }
        loadedSong = target
        songLoading = false
        songError = false
        activePlayer = incoming
        onSongChangeRef.value(target)
    }

    // Play/pause for every control on screen: mid-fade both songs
    // pause and resume together, so the overlap never runs on alone.
    fun togglePlayPause() {
        val active = playerRef.value
        if (active.isPlaying) {
            active.pause()
            if (fadeRun.fading) standbyRef.value.pause()
        } else {
            active.play()
            if (fadeRun.fading) standbyRef.value.play()
        }
    }

    fun stopRadio() {
        radioOn = false
        radioSongs = emptyList()
        radioContinuation = null
        radioFailed = false
    }

    // The next radio page, appended behind what stands. With
    // [advanceFromId] the walk continues into the first appended song
    // (the queue had run out); without it this is the prefetch that
    // keeps autoplay similar ahead of the network. One fetch at a
    // time; a page that cannot load is said plainly and not retried
    // by the prefetch — a manual Next may try again.
    fun fetchRadioMore(advanceFromId: String?) {
        val token = radioContinuationRef.value ?: return
        if (radioLoadingRef.value || !radioOnRef.value) return
        val existing = radioSongsRef.value
        radioLoading = true
        scope.launch {
            val page = TubeClient.musicRadio(advanceFromId ?: existing.lastOrNull()?.videoId.orEmpty(), token)
            radioLoading = false
            if (!radioOnRef.value) return@launch
            if (page == null) {
                radioFailed = true
                return@launch
            }
            val merged = TubeMusicRadio.append(existing, page.songs)
            radioSongs = merged
            // A page of repeats only is the radio running dry for this
            // queue: following its token would fetch page after page of
            // songs already standing.
            radioContinuation = if (merged.size > existing.size) page.continuation else null
            radioFailed = false
            if (advanceFromId != null && songRef.value?.videoId == advanceFromId) {
                val at = merged.indexOfFirst { it.videoId == advanceFromId }
                merged.getOrNull(at + 1)?.let { onSongChangeRef.value(it) }
            }
        }
    }

    // Start radio from [seed], or stop the running one. The fetch runs
    // behind the playing song; only a page with a song beyond the seed
    // turns the radio on. A song change during the fetch discards it —
    // the radio was asked for a song no longer playing.
    fun toggleRadio(seed: TubeSong) {
        if (radioOn) {
            stopRadio()
            return
        }
        if (radioLoading) return
        radioLoading = true
        radioFailed = false
        scope.launch {
            val page = TubeClient.musicRadio(seed.videoId)
            radioLoading = false
            if (songRef.value?.videoId != seed.videoId) return@launch
            val songs = page?.let { TubeMusicRadio.start(seed, it.songs) }
            if (page == null || songs == null || songs.size < 2) {
                radioFailed = true
                return@launch
            }
            radioSongs = songs
            radioContinuation = page.continuation
            radioOn = true
            shuffle = false
            shuffledSongs = null
        }
    }

    fun advance(auto: Boolean) {
        // Mid-fade, Next (or the ending song ending) finishes the move
        // into the song already fading in, never past it.
        if (fadeRun.fading) {
            completeCrossfade()
            return
        }
        val q = queueRef.value ?: return
        val next = q.next(repeatRef.value, auto)
        if (next == null) {
            // The loaded queue is out: a running radio fetches its next
            // page and walks into it, instead of stopping.
            if (radioOnRef.value && radioContinuationRef.value != null) {
                q.current?.videoId?.let { fetchRadioMore(it) }
            }
            return
        }
        val target = next.current ?: return
        if (next.index == q.index) {
            player.seekTo(0)
            player.play()
        } else {
            onSongChangeRef.value(target)
        }
    }

    // Prefetch the next radio page as the queue runs low, and end the
    // radio when a song outside it is tapped in the host's rows — that
    // tap is the viewer's later word, like the Shorts hides.
    LaunchedEffect(radioOn, radioContinuation, radioFailed, queue?.index, queue?.songs?.size) {
        if (radioOn && radioContinuation != null && !radioFailed &&
            TubeMusicRadio.needsMore(queue)
        ) {
            fetchRadioMore(null)
        }
    }
    // A failed page gets one fresh try per song, not a retry loop.
    LaunchedEffect(song?.videoId) {
        radioFailed = false
    }
    LaunchedEffect(song?.videoId, radioOn, radioSongs) {
        val current = song
        if (radioOn && current != null && radioSongs.none { it.videoId == current.videoId }) {
            stopRadio()
        }
    }
    fun goPrevious() {
        if (fadeRun.fading) discardCrossfade()
        val q = queueRef.value ?: return
        val prev = q.previous()
        // Past the first seconds, Previous restarts this song first —
        // the usual music-player behaviour.
        if (prev == null || player.currentPosition > 3000) {
            player.seekTo(0)
            player.play()
        } else {
            prev.current?.let { onSongChangeRef.value(it) }
        }
    }

    // The Song/Video switch's video half: look up [s]'s official
    // video and swap this player to its picture at the same place,
    // keeping the play/pause choice. The song form keeps playing
    // while the look runs, so a miss never interrupts the music.
    // [userAsked] is the flip the viewer just made: only that one
    // falls back to Song on a miss or a failure — a later song
    // without a video keeps the mode on under its poster. A song
    // change or a flip back during the look discards the answer.
    suspend fun loadVideoForm(s: TubeSong, userAsked: Boolean) {
        videoLoading = true
        try {
            when (val lookup = TubeClient.musicVideoFor(s)) {
                is TubeMusicVideoLookup.Found -> {
                    if (songRef.value?.videoId != s.videoId || !videoModeRef.value) return
                    val pb = TubeClient.player(lookup.video.videoId)
                    if (songRef.value?.videoId != s.videoId || !videoModeRef.value) return
                    val source = pb?.let {
                        tubeMediaSource(it, it.bestVideoOnly ?: it.bestMuxed)
                    }
                    if (pb == null || source == null) {
                        videoSongId = null
                        videoNote = "The video could not play \u2014 tap Video to try again"
                        if (userAsked) videoMode = false
                        return
                    }
                    val active = playerRef.value
                    val atMs = active.currentPosition.coerceAtLeast(0)
                    val playWhenReady = active.playWhenReady
                    setLoudnessVolume(
                        active,
                        pb.loudnessVolume(pb.bestVideoOnly ?: pb.bestMuxed),
                    )
                    active.volume = baseVolume(active)
                    active.setMediaSource(source)
                    active.prepare()
                    if (atMs > 0) active.seekTo(atMs)
                    active.playWhenReady = playWhenReady
                    videoSongId = lookup.video.videoId
                    videoNote = null
                    songError = false
                }
                TubeMusicVideoLookup.None -> {
                    if (songRef.value?.videoId != s.videoId) return
                    videoSongId = null
                    videoNote = "No official video for this song"
                    if (userAsked) videoMode = false
                }
                TubeMusicVideoLookup.Failed -> {
                    if (songRef.value?.videoId != s.videoId) return
                    videoSongId = null
                    videoNote = "Could not look for the video \u2014 tap Video to try again"
                    if (userAsked) videoMode = false
                }
            }
        } finally {
            videoLoading = false
        }
    }

    // Flip the Song/Video switch. Video looks the picture up behind
    // the playing song; Song swaps straight back to the audio stream
    // at the same place. Either way the queue and the song the host
    // shows do not move.
    fun selectVideoMode(wantVideo: Boolean) {
        val s = songRef.value ?: return
        if (wantVideo == videoMode) return
        discardCrossfade()
        if (wantVideo) {
            videoMode = true
            videoNote = null
            scope.launch { loadVideoForm(s, userAsked = true) }
        } else {
            videoMode = false
            videoSongId = null
            videoNote = null
            videoLoading = false
            scope.launch {
                val pb = TubeClient.player(s.videoId)
                if (songRef.value?.videoId != s.videoId || videoModeRef.value) return@launch
                val audio = pb?.let { TubeSettingsStore.preferredAudio(it) }
                val audioUrl = audio?.url ?: return@launch
                val active = playerRef.value
                val atMs = active.currentPosition.coerceAtLeast(0)
                val playWhenReady = active.playWhenReady
                if (pb != null) setLoudnessVolume(active, pb.loudnessVolume(audio))
                active.volume = baseVolume(active)
                active.setMediaSource(
                    ProgressiveMediaSource.Factory(
                        dev.sourovstore.moviehouse.data.TubeProxy
                            .httpDataSourceFactory(pb?.sourceIdentity),
                    ).createMediaSource(MediaItem.fromUri(audioUrl)),
                )
                active.prepare()
                if (atMs > 0) active.seekTo(atMs)
                active.playWhenReady = playWhenReady
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(v: Boolean) {
                isPlaying = v
                onPlayingChanged(v)
            }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                // The song ended by itself: mid-fade that finishes the
                // handover; otherwise the queue decides what is next
                // (or that playback stops at the end of the list).
                if (state == Player.STATE_ENDED) {
                    // Sleep timer, end of this song (Flow): stop here
                    // instead of moving on, crossfade or not.
                    if (TubeSleepTimer.endOfMedia) {
                        TubeSleepTimer.fireEndOfMedia()
                    } else if (fadeRun.fading) {
                        completeCrossfade()
                    } else {
                        advance(auto = true)
                    }
                }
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
                buffering = false
                // The ending song failed under a fade: the song fading
                // in takes over at once instead of an error standing
                // over sound the viewer can already hear.
                if (fadeRun.fading) completeCrossfade() else songError = true
            }
        }
        player.addListener(listener)
        control?.togglePlay = { togglePlayPause() }
        // The shared sleep timer acts on the music players while
        // this bar stands (Flow attaches its front player likewise).
        val sleepToken = TubeSleepTimer.attach(
            pause = {
                playerA.pause()
                playerB.pause()
            },
            exit = { (context as? Activity)?.finish() },
        )
        onDispose {
            // Only the listener goes: this player may merely be handing
            // over to the standby at a crossfade, and both players are
            // released by the bar's own dispose below.
            player.removeListener(listener)
            control?.togglePlay = null
            TubeSleepTimer.detach(sleepToken)
        }
    }

    // The standby's listener: the equalizer rides its session the
    // moment it is real (so a fade-in is shaped like every song), a
    // prepared song that fails is dropped for the plain change, and
    // a fading-in song that ends under the fade (a very short song
    // whose length lied) finishes the handover instead of leaving
    // the bar on a finished player.
    DisposableEffect(standbyPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) TubeEq.attach(standbyPlayer)
                if (state == Player.STATE_ENDED && fadeRun.fading) completeCrossfade()
            }
            override fun onPlayerError(error: PlaybackException) {
                val target = fadeRun.target ?: return
                fadeRun.failedPair = "${songRef.value?.videoId}->${target.videoId}"
                discardCrossfade()
            }
        }
        standbyPlayer.addListener(listener)
        onDispose { standbyPlayer.removeListener(listener) }
    }

    // The bar itself is gone: both players, their sessions and their
    // equalizer effects go with it (unregister is identity-checked
    // inside: another page's registration is never taken down).
    DisposableEffect(Unit) {
        onDispose {
            TubeBackgroundPlay.unregister(context, playerA)
            TubeBackgroundPlay.unregister(context, playerB)
            flushSession()
            TubeEq.detach(playerA)
            TubeEq.detach(playerB)
            playerA.release()
            playerB.release()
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

    // Scrobbling (Flow): now playing at the song's start when
    // that pick is on, the listen itself once the song has
    // played half its length or four minutes. One send per
    // song per service; no account, no send.
    var scrobbleStartedAt by remember(song?.videoId) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    var scrobbleSent by remember(song?.videoId) {
        mutableStateOf(false)
    }
    LaunchedEffect(song?.videoId) {
        val s = song ?: return@LaunchedEffect
        scrobbleStartedAt = System.currentTimeMillis()
        scrobbleSent = false
        TubeScrobble.flushAsync()
        if (!TubeSettingsStore.allowsScrobble()) {
            return@LaunchedEffect
        }
        if (!TubeSettingsStore.scrobbleNowPlaying) {
            return@LaunchedEffect
        }
        val artist = s.artist.removeSuffix(" - Topic").trim()
        if (artist.isBlank() || s.title.isBlank()) {
            return@LaunchedEffect
        }
        val token = TubeSettingsStore.listenBrainzToken
        if (token.isNotBlank()) {
            TubeScrobble.listenBrainzSubmit(
                token, artist, s.title, s.album.orEmpty(),
                0, scrobbleStartedAt / 1000, nowPlaying = true,
            )
        }
        val apiKey = TubeSettingsStore.lastFmApiKey
        val secret = TubeSettingsStore.lastFmSecret
        val session = TubeSettingsStore.lastFmSession
        if (apiKey.isNotBlank() && secret.isNotBlank() &&
            session.isNotBlank()
        ) {
            TubeScrobble.audioscrobblerScrobble(
                "https://ws.audioscrobbler.com/2.0/",
                apiKey, secret, session, artist, s.title,
                s.album.orEmpty(), 0, scrobbleStartedAt / 1000,
                nowPlaying = true,
            )
        }
        val libreSession = TubeSettingsStore.libreFmSession
        if (libreSession.isNotBlank()) {
            val key = "f10wf10wf10wf10wf10wf10wf10wf10w"
            TubeScrobble.audioscrobblerScrobble(
                "https://libre.fm/2.0/",
                key, key, libreSession, artist, s.title,
                s.album.orEmpty(), 0, scrobbleStartedAt / 1000,
                nowPlaying = true,
            )
        }
        val webhookUrl = TubeSettingsStore.scrobbleWebhook
        if (webhookUrl.isNotBlank()) {
            TubeScrobble.webhook(
                webhookUrl, artist, s.title, s.album.orEmpty(),
                0, scrobbleStartedAt / 1000, s.videoId,
                s.thumbnailUrl, nowPlaying = true,
            )
        }
    }
    LaunchedEffect(positionMs, durationMs, song?.videoId) {
        val s = song ?: return@LaunchedEffect
        if (scrobbleSent) return@LaunchedEffect
        if (!TubeScrobble.counts(durationMs, positionMs)) {
            return@LaunchedEffect
        }
        scrobbleSent = true
        if (!TubeSettingsStore.allowsScrobble()) {
            return@LaunchedEffect
        }
        val artist = s.artist.removeSuffix(" - Topic").trim()
        if (artist.isBlank() || s.title.isBlank()) {
            return@LaunchedEffect
        }
        // Queued first, then sent (Flow): offline loses nothing.
        TubeScrobble.enqueueListen(
            artist, s.title, s.album.orEmpty(),
            (durationMs / 1000).toInt(),
            scrobbleStartedAt / 1000, s.videoId, s.thumbnailUrl,
        )
    }

    // A new song: the song before it is written into the recap's ledger
    // first (see flushSession above), then the player call, then only its
    // audio stream — the best, or the lightest when the viewer picked Data
    // saver in the Tube's settings. A song with no audio stream says so in
    // the bar instead of spinning.
    LaunchedEffect(song) {
        flushSession()
        val s = song ?: return@LaunchedEffect
        // A crossfade handover: this song is already playing on the
        // player that just became active, a fade-length in, and its
        // history was recorded at the handover. Adopt it — only its
        // lyrics are still owed, from the answer it was prepared with.
        if (fadeRun.adoptedId == s.videoId) {
            val adoptedPb = fadeRun.adoptedPlayback
            fadeRun.adoptedId = null
            fadeRun.adoptedPlayback = null
            songLoading = false
            songError = false
            loadedSong = s
            lyricLines = emptyList()
            lyricsLoading = true
            if (player.playbackState == Player.STATE_ENDED) {
                // The fading-in song ended under the fade itself:
                // move on from it instead of standing on a finished
                // player. The queue already stands at this song.
                lyricsLoading = false
                advance(auto = true)
                return@LaunchedEffect
            }
            lyricLines = if (adoptedPb != null) TubeClient.lyrics(adoptedPb) else emptyList()
            lyricsLoading = false
            return@LaunchedEffect
        }
        // Any other song change — a row tap, Next, Previous, a queue
        // jump — drops a prepared or fading next song first: it was
        // prepared for the song before this one, not for this one.
        discardCrossfade()
        songLoading = true
        songError = false
        videoSongId = null
        if (videoModeRef.value) videoNote = null
        lyricLines = emptyList()
        lyricsLoading = true
        val pb = TubeClient.player(s.videoId)
        val audio = pb?.let { TubeSettingsStore.preferredAudio(it) }
        val audioUrl = audio?.url
        if (pb != null && audioUrl != null) {
            if (TubeSettingsStore.allowsWatchHistory()) {
                TubeHistoryStore.record(s.videoId, s.title, s.artist, s.thumbnailUrl)
            }
            val source = ProgressiveMediaSource.Factory(
                dev.sourovstore.moviehouse.data.TubeProxy
                    .httpDataSourceFactory(pb.sourceIdentity),
            ).createMediaSource(MediaItem.fromUri(audioUrl))
            setLoudnessVolume(player, pb.loudnessVolume(audio))
            player.volume = baseVolume(player)
            player.setMediaSource(source)
            player.prepare()
            player.playWhenReady = true
            loadedSong = s
        } else {
            songError = true
        }
        songLoading = false
        // Video mode rides across the queue: the new song's official
        // video is looked up and swapped in at the place the song
        // form reached. No video (or a failed look) leaves the song
        // playing under its poster, the mode still on.
        if (videoModeRef.value && pb != null && audioUrl != null) {
            loadVideoForm(s, userAsked = false)
        }
        // Lyrics ride the same player answer's caption track; fetched
        // after playback starts so they never delay the song. A song
        // change cancels this effect, so a slow answer for the old song
        // can never land under the new one.
        lyricLines = if (pb != null) TubeClient.lyrics(pb) else emptyList()
        lyricsLoading = false
    }

    // Crossfade's monitor: one loop per song, polling the clock the
    // bar already keeps. It prepares the queue's next song on the
    // standby player ahead of the fade window, starts the overlap
    // inside it, and rides the two volumes down and up until the
    // handover. Everything mutable is read through refs or the
    // holder, so shuffle, repeat, radio pages and the settings pick
    // changing mid-song are honoured on the next tick, and a fade
    // whose next song stops being next is dropped, never forced.
    LaunchedEffect(song?.videoId) {
        val from = song ?: return@LaunchedEffect
        while (true) {
            // Video mode: no fade — the prepared next song is an audio
            // stream, and the plain change plus the next lookup is the
            // honest move between videos.
            if (videoModeRef.value) {
                if (fadeRun.target != null) discardCrossfade()
                delay(500)
                continue
            }
            val fadePickMs = TubeSettingsStore.crossfadeActiveMs()
            if (fadePickMs <= 0) {
                if (fadeRun.target != null) discardCrossfade()
                delay(500)
                continue
            }
            val active = playerRef.value
            val standby = standbyRef.value
            // Only fade out of the song actually loaded and heard —
            // while the next tapped song still loads, the previous
            // song's clock must not prepare anything.
            if (loadedSongRef.value?.videoId != from.videoId) {
                delay(250)
                continue
            }
            val songDurationMs = active.duration
            val effectiveMs = TubeCrossfade.effectiveFadeMs(songDurationMs, fadePickMs)
            if (effectiveMs <= 0) {
                delay(500)
                continue
            }
            val q = queueRef.value
            val nextQ = q?.next(repeatRef.value, auto = true)
            // Repeat-one's next is this song itself: it replays, never
            // fades. No next at all (the list's end, or a radio page
            // still unfetched) is the plain change, as before.
            val target = nextQ?.current?.takeIf { nextQ.index != q?.index }
            if (target == null) {
                if (fadeRun.target != null) discardCrossfade()
                delay(500)
                continue
            }
            if (fadeRun.target != null && fadeRun.target!!.videoId != target.videoId) {
                discardCrossfade()
            }
            if (fadeRun.target != null && !fadeRun.fading &&
                fadeRun.audioOption != TubeSettingsStore.musicAudio
            ) {
                // The audio pick changed after preparing: the prepared
                // stream is no longer the one the viewer asked for.
                discardCrossfade()
            }
            val remainingMs = songDurationMs - active.currentPosition
            if (fadeRun.target == null &&
                TubeCrossfade.shouldPreload(remainingMs, effectiveMs) &&
                fadeRun.failedPair != "${from.videoId}->${target.videoId}"
            ) {
                val pb = TubeClient.player(target.videoId)
                if (songRef.value?.videoId != from.videoId) return@LaunchedEffect
                val audio = pb?.let { TubeSettingsStore.preferredAudio(it) }
                val audioUrl = audio?.url
                // The queue may have moved while the fetch ran; a song
                // that is no longer next is not prepared.
                val qNow = queueRef.value
                val nextNow = qNow?.next(repeatRef.value, auto = true)
                val targetNow = nextNow?.current?.takeIf { nextNow.index != qNow?.index }
                if (pb == null || audioUrl == null) {
                    fadeRun.failedPair = "${from.videoId}->${target.videoId}"
                    delay(500)
                    continue
                }
                if (targetNow?.videoId != target.videoId) continue
                if (pb != null) setLoudnessVolume(standby, pb.loudnessVolume(audio))
                standby.volume = 0f
                standby.setMediaSource(
                    ProgressiveMediaSource.Factory(
                        dev.sourovstore.moviehouse.data.TubeProxy
                            .httpDataSourceFactory(pb.sourceIdentity),
                    ).createMediaSource(MediaItem.fromUri(audioUrl)),
                )
                standby.prepare()
                standby.playWhenReady = false
                fadeRun.target = target
                fadeRun.playback = pb
                fadeRun.audioOption = TubeSettingsStore.musicAudio
                continue
            }
            if (!fadeRun.fading && fadeRun.target?.videoId == target.videoId &&
                standby.playbackState == Player.STATE_READY &&
                standby.duration in 1..effectiveMs
            ) {
                // Too short to fade into: it would end inside its own
                // fade-in. The plain change at the end stands.
                fadeRun.failedPair = "${from.videoId}->${target.videoId}"
                discardCrossfade()
                delay(500)
                continue
            }
            if (!fadeRun.fading && fadeRun.target?.videoId == target.videoId &&
                TubeCrossfade.shouldStart(remainingMs, effectiveMs) &&
                active.isPlaying &&
                standby.playbackState == Player.STATE_READY &&
                standby.duration > effectiveMs
            ) {
                fadeRun.fading = true
                standby.volume = 0f
                standby.play()
            }
            if (fadeRun.fading) {
                // A pause from the notification or lock screen reaches
                // only the registered (ending) player; the fading-in
                // song follows it within a tick, and resumes with it.
                if (!active.isPlaying && standby.isPlaying) standby.pause()
                if (active.isPlaying && !standby.isPlaying &&
                    standby.playbackState != Player.STATE_ENDED
                ) {
                    standby.play()
                }
                val progress = TubeCrossfade.progress(remainingMs, effectiveMs)
                val (outGain, inGain) = TubeCrossfade.gains(progress)
                active.volume = outGain * baseVolume(active)
                standby.volume = inGain * baseVolume(standby)
                if (remainingMs <= 0 || progress >= 1f) {
                    completeCrossfade()
                    return@LaunchedEffect
                }
                delay(50)
            } else {
                // Past the end with no fade running (the plain change
                // is already owed) there is nothing to poll quickly.
                delay(if (remainingMs <= 0) 500 else 100)
            }
        }
    }

    // Background play (2026-12-11): the loaded song registers for the
    // media session, with the queue's next/previous while they have
    // somewhere to go — next only with a next song (or repeat-all to wrap
    // to), previous always, since at the head it restarts the song, like
    // the full player's own button. The walk is only handed over while
    // the loaded song is the host's current one, so a tap during the next
    // song's load cannot skip past it. With the switch off nothing here
    // starts a service; PauseWhenAway then pauses on leaving the app.
    LaunchedEffect(
        player, loadedSong, isPlaying, song?.videoId, queue?.index, queue?.songs?.size, repeat, radioHasMore,
        lyricLines, lyricsLoading,
    ) {
        val ls = loadedSong ?: return@LaunchedEffect
        val walk = tubeMusicSessionWalk(
            loadedIsCurrent = ls.videoId == song?.videoId,
            hasNext = queue?.hasNext == true || radioHasMore,
            repeatAll = repeat == TubeRepeatMode.ALL,
        )
        TubeBackgroundPlay.register(
            context, player,
            TubeBackgroundPlay.NowPlaying(
                videoId = ls.videoId,
                title = ls.title,
                channelName = ls.artist,
                posterUrl = ls.thumbnailUrl,
                isMusic = true,
                onNext = if (walk.next) ({ advance(auto = false) }) else null,
                onPrevious = if (walk.previous) ({ goPrevious() }) else null,
                // The lock screen's lyrics: the same caption-track lines
                // the full player shows, handed over only while the
                // loaded song is the host's current one — while the next
                // song loads, its (cleared) lines must not stand under
                // the song still being heard.
                lyricLines = if (ls.videoId == song?.videoId) lyricLines else emptyList(),
                lyricsLoading = ls.videoId == song?.videoId && lyricsLoading,
            ),
        )
        if (isPlaying) TubeBackgroundPlay.onPlaying(context)
    }
    PauseWhenAway(
        player,
        keepPlaying = { TubeSettingsStore.backgroundPlay },
    )
    // The standby too: mid-fade it is audible, so leaving the app with
    // background play off must pause the fading-in song with the
    // ending one, and coming back resumes both. Idle, it never plays,
    // so its observer never resumes anything.
    PauseWhenAway(
        standbyPlayer,
        keepPlaying = { TubeSettingsStore.backgroundPlay },
    )

    // Nothing to show until a song is picked.
    val s = song ?: return
    val fraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val progressStyle = TubeSettingsStore.miniBarProgress
    // Flow's exact measures, own code: Fill is a 0.22-alpha tonal
    // fill behind the whole bar growing from the start edge; Edge
    // is a 3dp line running round the bar's outline from its top
    // centre over a 0.12-alpha track; Line and Wavy stand under
    // the title (below).
    Column(
        Modifier
            .fillMaxWidth()
            .background(MhCard)
            .then(
                when (progressStyle) {
                    TubeSettingsStore.MINI_PROGRESS_FILL ->
                        Modifier.drawWithCache {
                            val fill = MhTubeAccent.copy(alpha = 0.22f)
                            onDrawBehind {
                                val width = size.width *
                                    fraction.coerceIn(0f, 1f)
                                val left =
                                    if (layoutDirection ==
                                        LayoutDirection.Rtl
                                    ) {
                                        size.width - width
                                    } else {
                                        0f
                                    }
                                drawRect(
                                    fill,
                                    topLeft = Offset(left, 0f),
                                    size = size.copy(width = width),
                                )
                            }
                        }
                    TubeSettingsStore.MINI_PROGRESS_EDGE ->
                        Modifier.drawWithCache {
                            val strokePx = 3.dp.toPx()
                            val inset = strokePx / 2f
                            val radius = size.height / 2f - inset
                            val outline = Path().apply {
                                moveTo(size.width / 2f, inset)
                                lineTo(size.width - size.height / 2f, inset)
                                arcTo(
                                    Rect(
                                        Offset(
                                            size.width - size.height / 2f,
                                            size.height / 2f,
                                        ),
                                        radius,
                                    ),
                                    -90f, 180f, false,
                                )
                                lineTo(size.height / 2f, size.height - inset)
                                arcTo(
                                    Rect(
                                        Offset(
                                            size.height / 2f,
                                            size.height / 2f,
                                        ),
                                        radius,
                                    ),
                                    90f, 180f, false,
                                )
                                close()
                            }
                            val measure = PathMeasure().apply {
                                setPath(outline, false)
                            }
                            val played = Path()
                            val stroke = Stroke(
                                width = strokePx,
                                cap = StrokeCap.Round,
                            )
                            val track = MhTextPrimary.copy(alpha = 0.12f)
                            onDrawBehind {
                                scale(
                                    if (layoutDirection ==
                                        LayoutDirection.Rtl
                                    ) {
                                        -1f
                                    } else {
                                        1f
                                    },
                                    1f,
                                ) {
                                    drawPath(outline, track, style = stroke)
                                    played.rewind()
                                    measure.getSegment(
                                        0f,
                                        measure.length *
                                            fraction.coerceIn(0f, 1f),
                                        played,
                                        true,
                                    )
                                    drawPath(
                                        played,
                                        MhTubeAccent,
                                        style = stroke,
                                    )
                                }
                            }
                        }
                    else -> Modifier
                },
            ),
    ) {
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
                    .background(MhBg)
                    // Flow: the cover tap is the viewer's pick —
                    // open the player, or play and pause.
                    .clickable {
                        if (TubeSettingsStore.miniCoverTap ==
                            TubeSettingsStore.MINI_COVER_TAP_PLAY
                        ) {
                            togglePlayPause()
                        } else {
                            fullOpen = true
                        }
                    },
            ) {
                if (!s.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = s.thumbnailUrl,
                        contentDescription = s.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Flow's cover stands in a progress ring.
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxSize(),
                    color = MhTubeAccent,
                    trackColor = MhTextSecondary.copy(alpha = 0.25f),
                    strokeWidth = 2.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    // Flow: holding the mini player is the viewer's
                    // pick — nothing, options, like, or the queue.
                    .combinedClickable(
                        onClick = { fullOpen = true },
                        onLongClick = {
                            when (TubeSettingsStore.miniLongPress) {
                                TubeSettingsStore
                                    .MINI_LONG_PRESS_LIKE ->
                                    TubeMusicSaveStore.toggleLiked(s)
                                TubeSettingsStore
                                    .MINI_LONG_PRESS_QUEUE -> {
                                    fullOpenQueue = true
                                    fullOpen = true
                                }
                                TubeSettingsStore
                                    .MINI_LONG_PRESS_OPTIONS_PICK ->
                                    // Flow: Options opens the song's
                                    // quick-actions sheet, not Save.
                                    optionsOpen = true
                                else -> Unit
                            }
                        },
                    ),
            ) {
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
                // Flow's line styles stand under the title and
                // artist: 3dp line, or the 8dp wavy one moving
                // only while music plays. Exact measures, own code.
                when (progressStyle) {
                    TubeSettingsStore.MINI_PROGRESS_LINE ->
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp),
                            color = MhTubeAccent,
                            trackColor = MhTextPrimary
                                .copy(alpha = 0.12f),
                            strokeCap = StrokeCap.Round,
                            drawStopIndicator = {},
                        )
                    TubeSettingsStore.MINI_PROGRESS_WAVY -> {
                        // Material's wavy indicator at its exact
                        // published measures, drawn in own code
                        // (our library version has no wavy yet):
                        // 8dp tall, 3dp stroke, 3dp amplitude,
                        // 40dp wavelength, wave moving one
                        // wavelength a second while playing, flat
                        // when paused — as Flow stands it.
                        var phasePx by remember {
                            mutableStateOf(0f)
                        }
                        val density = LocalDensity.current
                        LaunchedEffect(isPlaying) {
                            if (!isPlaying) return@LaunchedEffect
                            val speedPx = with(density) {
                                40.dp.toPx()
                            }
                            var last = -1L
                            while (true) {
                                withFrameMillis { frame ->
                                    if (last >= 0) {
                                        phasePx += speedPx *
                                            (frame - last) / 1000f
                                    }
                                    last = frame
                                }
                            }
                        }
                        Canvas(
                            Modifier
                                .fillMaxWidth()
                                .height(8.dp),
                        ) {
                            val strokePx = 3.dp.toPx()
                            val ampPx = if (isPlaying) {
                                3.dp.toPx()
                            } else {
                                0f
                            }
                            val wavePx = 40.dp.toPx()
                            val midY = size.height / 2f
                            drawLine(
                                color = MhTextPrimary
                                    .copy(alpha = 0.12f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                            val playedWidth = size.width *
                                fraction.coerceIn(0f, 1f)
                            if (playedWidth > 0f) {
                                val path = Path()
                                var x = 0f
                                while (x <= playedWidth) {
                                    val y = midY + ampPx * sin(
                                        2f * PI.toFloat() *
                                            (x - phasePx) / wavePx,
                                    )
                                    if (x == 0f) {
                                        path.moveTo(x, y)
                                    } else {
                                        path.lineTo(x, y)
                                    }
                                    x += 2f
                                }
                                drawPath(
                                    path,
                                    MhTubeAccent,
                                    style = Stroke(
                                        width = strokePx,
                                        cap = StrokeCap.Round,
                                    ),
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
            // The bar's buttons are the viewer's pick, in their
            // order (Flow: up to three of thirteen, Play/Pause and
            // Next until picked; the sleep timer opens the same
            // shared sheet the full player and video use).
            // Flow: a wide window adds Previous first when the
            // viewer's pick left it out.
            val wideBar = LocalConfiguration.current.screenWidthDp >= 600
            val barButtons = if (wideBar &&
                "PREVIOUS" !in TubeSettingsStore.miniBarButtons
            ) {
                listOf("PREVIOUS") + TubeSettingsStore.miniBarButtons
            } else {
                TubeSettingsStore.miniBarButtons
            }
            barButtons.forEach { button ->
                val liked = TubeMusicSaveStore.isLiked(s.videoId)
                val icon = when (button) {
                    "PREVIOUS" -> Icons.Rounded.SkipPrevious
                    "NEXT" -> Icons.Rounded.SkipNext
                    "LIKE" -> if (liked) {
                        Icons.Rounded.Favorite
                    } else {
                        Icons.Rounded.FavoriteBorder
                    }
                    "ADD_TO_PLAYLIST" ->
                        Icons.AutoMirrored.Rounded.PlaylistAdd
                    "SHUFFLE" -> Icons.Rounded.Shuffle
                    "REPEAT" -> if (repeat == TubeRepeatMode.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    }
                    "QUEUE" -> Icons.AutoMirrored.Rounded.QueueMusic
                    "LYRICS" -> Icons.Rounded.Lyrics
                    "SLEEP_TIMER" -> Icons.Rounded.Bedtime
                    "BACK_10" -> Icons.Rounded.Replay10
                    "FORWARD_10" -> Icons.Rounded.Forward10
                    "CLOSE" -> Icons.Rounded.Close
                    else -> if (isPlaying) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    }
                }
                val label = when (button) {
                    "PREVIOUS" -> "Previous song"
                    "NEXT" -> "Next song"
                    "LIKE" -> "Like"
                    "ADD_TO_PLAYLIST" -> "Add to playlist"
                    "SHUFFLE" -> "Shuffle"
                    "REPEAT" -> "Repeat"
                    "QUEUE" -> "Queue"
                    "LYRICS" -> "Lyrics"
                    "SLEEP_TIMER" -> "Sleep timer"
                    "BACK_10" -> "Back 10 seconds"
                    "FORWARD_10" -> "Forward 10 seconds"
                    "CLOSE" -> "Stop"
                    else -> if (isPlaying) "Pause" else "Play"
                }
                val tint = when {
                    button == "LIKE" && liked -> MhTubeAccent
                    button == "SHUFFLE" && shuffle -> MhTubeAccent
                    button == "REPEAT" &&
                        repeat != TubeRepeatMode.OFF -> MhTubeAccent
                    button == "SLEEP_TIMER" &&
                        TubeSleepTimer.isActive -> MhTubeAccent
                    button == "CLOSE" -> MhTextSecondary
                    else -> MhTextPrimary
                }
                IconButton(
                    onClick = {
                        when (button) {
                            "PREVIOUS" -> goPrevious()
                            "NEXT" -> advance(auto = false)
                            "LIKE" -> TubeMusicSaveStore.toggleLiked(s)
                            "ADD_TO_PLAYLIST" -> saveOpen = true
                            "SHUFFLE" -> {
                                if (shuffle) {
                                    shuffle = false
                                    shuffledSongs = null
                                } else {
                                    shuffledSongs =
                                        TubeMusicQueue.shuffledOrder(
                                            baseQueue, s,
                                        )
                                    shuffle = true
                                }
                            }
                            "REPEAT" -> repeat = when (repeat) {
                                TubeRepeatMode.OFF -> TubeRepeatMode.ALL
                                TubeRepeatMode.ALL -> TubeRepeatMode.ONE
                                TubeRepeatMode.ONE -> TubeRepeatMode.OFF
                            }
                            "QUEUE" -> {
                                fullOpenQueue = true
                                fullOpen = true
                            }
                            "LYRICS" -> {
                                fullOpenQueue = false
                                fullOpen = true
                            }
                            "SLEEP_TIMER" -> sleepOpen = true
                            "BACK_10" -> player.seekTo(
                                (player.currentPosition - 10_000L)
                                    .coerceAtLeast(0L),
                            )
                            "FORWARD_10" -> player.seekTo(
                                player.currentPosition + 10_000L,
                            )
                            "CLOSE" -> {
                                discardCrossfade()
                                player.stop()
                                TubeBackgroundPlay.unregister(
                                    context, player,
                                )
                                TubeBackgroundPlay.unregister(
                                    context, standbyPlayer,
                                )
                                fullOpen = false
                                videoMode = false
                                videoSongId = null
                                videoNote = null
                                videoLoading = false
                                stopRadio()
                                onClose()
                            }
                            else -> togglePlayPause()
                        }
                    },
                    enabled = button != "PLAY_PAUSE" ||
                        (!songLoading && !songError),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = tint,
                        modifier = Modifier.size(
                            if (button == "PLAY_PAUSE") 28.dp else 24.dp,
                        ),
                    )
                }
            }
        }
    }

    if (fullOpen) {
        TubeFullPlayerDialog(
            song = s,
            queue = queue,
            isPlaying = isPlaying,
            songLoading = songLoading || buffering,
            songError = songError,
            positionMs = positionMs,
            durationMs = durationMs,
            repeat = repeat,
            shuffle = shuffle,
            lyricLines = lyricLines,
            lyricsLoading = lyricsLoading,
            radioOn = radioOn,
            radioLoading = radioLoading,
            radioFailed = radioFailed,
            radioCount = radioSongs.size,
            radioHasMore = radioHasMore,
            player = player,
            videoMode = videoMode,
            videoLoading = videoLoading,
            videoNote = videoNote,
            showVideo = videoMode && videoSongId != null,
            onSelectVideoMode = { selectVideoMode(it) },
            onToggleRadio = { toggleRadio(s) },
            onSaveSong = { saveOpen = true },
            onAudioEffects = { audioSettingsOpen = true },
            onSleepTimer = { sleepOpen = true },
            onMoreOptions = { fullOptionsOpen = true },
            initialShowQueue = fullOpenQueue,
            onDismiss = {
                fullOpen = false
                fullOpenQueue = false
            },
            onTogglePlay = { togglePlayPause() },
            onSeek = {
                if (fadeRun.fading) discardCrossfade()
                player.seekTo(it)
            },
            onPrevious = { goPrevious() },
            onNext = { advance(auto = false) },
            onCycleRepeat = {
                repeat = when (repeat) {
                    TubeRepeatMode.OFF -> TubeRepeatMode.ALL
                    TubeRepeatMode.ALL -> TubeRepeatMode.ONE
                    TubeRepeatMode.ONE -> TubeRepeatMode.OFF
                }
            },
            onToggleShuffle = {
                if (shuffle) {
                    shuffle = false
                    shuffledSongs = null
                } else {
                    // The playing song stays first; the rest of its list
                    // shuffles behind it (TubeMusicQueue.shuffledOrder).
                    shuffledSongs = TubeMusicQueue.shuffledOrder(baseQueue, s)
                    shuffle = true
                }
            },
            onJumpTo = { i ->
                if (fadeRun.fading) discardCrossfade()
                val target = queue?.jumpTo(i)?.current
                if (target != null && target.videoId != s.videoId) onSongChange(target)
            },
        )
    }

    // Save to a local playlist: the watch page's sheet, the song as
    // the video it is. It stands over the full player; closing it
    // lands back on the player, still playing.
    if (audioSettingsOpen) {
        TubeAudioSettingsSheet(onDismiss = { audioSettingsOpen = false })
    }

    // The sleep timer sheet, the video player's own (Flow shares
    // one sheet and one timer between music and video).
    if (sleepOpen) {
        TubeSleepTimerSheet(
            active = TubeSleepTimer.isActive,
            endOfMedia = TubeSleepTimer.endOfMedia,
            triggerMs = TubeSleepTimer.triggerMs,
            closeAppActive = TubeSleepTimer.closeAppActive,
            inPane = false,
            endOfMediaLabel = "End of current song",
            onStart = { minutes, closeApp ->
                TubeSleepTimer.start(minutes, closeApp)
            },
            onEndOfMedia = { closeApp ->
                TubeSleepTimer.startEndOfMedia(closeApp)
            },
            onCancelTimer = { TubeSleepTimer.cancel() },
            onDismiss = { sleepOpen = false },
        )
    }

    // Flow: the mini player's Options long press opens the song's
    // quick-actions sheet with the player's own Audio Effects and
    // Sleep Timer rows. Play next / Add to queue / Go to stand
    // absent here: the host's queue is not this bar's to edit and
    // the bar carries no artist/album navigation (named gaps).
    if (optionsOpen) {
        TubeMusicSongMenuSheet(
            song = s,
            onOpen = { fullOpen = true },
            onDismiss = { optionsOpen = false },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onPlayNext = { picked ->
                val at = baseQueue.indexOfFirst {
                    it.videoId == s.videoId
                }
                queueOverride = if (at >= 0) {
                    baseQueue.toMutableList().apply {
                        add(at + 1, picked)
                    }
                } else {
                    listOf(s, picked)
                }
            },
            onAddToQueue = { picked ->
                queueOverride = if (baseQueue.isEmpty()) {
                    listOf(s, picked)
                } else {
                    baseQueue + picked
                }
            },
            onStartRadio = if (radioOn) null
            else ({ seed: TubeSong -> toggleRadio(seed) }),
            onWatchVideo = {
                selectVideoMode(true)
                fullOpen = true
            },
            onAudioEffects = { audioSettingsOpen = true },
            onSleepTimer = { sleepOpen = true },
        )
    }

    // Flow's full-player More opens the same quick-actions sheet
    // plus the crossfade pause row (only while crossfade is on).
    if (fullOptionsOpen) {
        TubeMusicSongMenuSheet(
            song = s,
            onOpen = { fullOpen = true },
            onDismiss = { fullOptionsOpen = false },
            onOpenArtist = onOpenArtist,
            onOpenAlbum = onOpenAlbum,
            onPlayNext = { picked ->
                val at = baseQueue.indexOfFirst {
                    it.videoId == s.videoId
                }
                queueOverride = if (at >= 0) {
                    baseQueue.toMutableList().apply {
                        add(at + 1, picked)
                    }
                } else {
                    listOf(s, picked)
                }
            },
            onAddToQueue = { picked ->
                queueOverride = if (baseQueue.isEmpty()) {
                    listOf(s, picked)
                } else {
                    baseQueue + picked
                }
            },
            onStartRadio = if (radioOn) null
            else ({ seed: TubeSong -> toggleRadio(seed) }),
            onWatchVideo = {
                selectVideoMode(true)
                fullOpen = true
            },
            onAudioEffects = { audioSettingsOpen = true },
            onSleepTimer = { sleepOpen = true },
            crossfadePaused = if (TubeSettingsStore.crossfadeMs() > 0L) {
                TubeSettingsStore.crossfadePaused
            } else {
                null
            },
            onToggleCrossfadePause = {
                TubeSettingsStore.toggleCrossfadePause()
            },
        )
    }

    if (saveOpen) {
        TubeSaveSheet(
            video = TubeVideo(
                videoId = s.videoId,
                title = s.title,
                channelName = s.artist,
                channelId = s.artistBrowseId,
                thumbnailUrl = s.thumbnailUrl,
                durationText = s.durationText,
                viewCountText = null,
                publishedText = null,
            ),
            onDismiss = { saveOpen = false },
        )
    }
}

/**
 * The full music player, opened by tapping the mini bar: big poster,
 * title/artist, a seek line with the times, previous / play-pause /
 * next between the repeat pick (off -> all -> one) and shuffle, then the
 * synced lyrics and the queue (in shuffled order while shuffle is on,
 * so what the viewer sees is what plays next). Lyrics highlight the line being sung and follow it; tapping
 * a line seeks to it. A song with no caption track says so plainly —
 * lyrics are never invented or fetched from a third party.
 */
@Composable
private fun TubeFullPlayerDialog(
    song: TubeSong,
    queue: TubeMusicQueue?,
    isPlaying: Boolean,
    songLoading: Boolean,
    songError: Boolean,
    positionMs: Long,
    durationMs: Long,
    repeat: TubeRepeatMode,
    shuffle: Boolean,
    lyricLines: List<TubeLyricLine>,
    lyricsLoading: Boolean,
    radioOn: Boolean,
    radioLoading: Boolean,
    radioFailed: Boolean,
    radioCount: Int,
    radioHasMore: Boolean,
    player: ExoPlayer,
    videoMode: Boolean,
    videoLoading: Boolean,
    videoNote: String?,
    showVideo: Boolean,
    onSelectVideoMode: (Boolean) -> Unit,
    onToggleRadio: () -> Unit,
    onSaveSong: () -> Unit,
    onAudioEffects: () -> Unit,
    onSleepTimer: () -> Unit,
    onMoreOptions: () -> Unit,
    onDismiss: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleShuffle: () -> Unit,
    onJumpTo: (Int) -> Unit,
    initialShowQueue: Boolean = false,
) {
    var showQueue by remember { mutableStateOf(initialShowQueue) }
    // While the finger drags the seek line, the line follows the finger,
    // not the clock; the seek lands when the finger lifts.
    var seekDrag by remember { mutableStateOf<Float?>(null) }
    val shownMs = seekDrag?.toLong() ?: positionMs
    val activeLine = TubeLyrics.activeIndex(lyricLines, positionMs)
    val lyricsState = rememberLazyListState()
    LaunchedEffect(activeLine, showQueue) {
        if (!showQueue && activeLine > 0) {
            lyricsState.animateScrollToItem((activeLine - 1).coerceAtLeast(0))
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MhBg,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Now playing",
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    // Flow's More: 42dp filled tonal circle,
                    // 22dp outlined MoreVert, opens the song's
                    // quick-actions sheet.
                    androidx.compose.material3.FilledTonalIconButton(
                        onClick = onMoreOptions,
                        modifier = Modifier.size(42.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            imageVector =
                                Icons.Outlined.MoreVert,
                            contentDescription = "More options",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close player",
                            tint = MhTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (showVideo) {
                    // The official video's picture, 16:9 over where
                    // the poster stands. The surface is this player's
                    // own; closing the dialog releases it and the
                    // sound carries on in the bar.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MhCard),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceView(ctx).also { player.setVideoSurfaceView(it) }
                            },
                            update = { player.setVideoSurfaceView(it) },
                            onRelease = { player.clearVideoSurfaceView(it) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                } else {
                    Box(
                        Modifier
                            .size(180.dp)
                            .clip(RoundedCornerShape(12.dp))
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
                        // Motion artwork over the poster, while the
                        // settings switch is on; the poster stays under
                        // it and stands alone whenever there is no loop.
                        TubeAnimatedArtwork(song, Modifier.fillMaxSize())
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = if (songError) "Could not play this song" else song.title,
                    color = MhTextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (song.artist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = song.artist,
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Song | Video: the switch. Video looks up the
                // song's official music video and swaps the picture
                // in at the same place; Song swaps back. The line
                // under it says plainly when no picture stands.
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = "Song",
                        color = if (videoMode) MhTextSecondary else MhTubeAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectVideoMode(false) }
                            .padding(vertical = 8.dp),
                    )
                    Text(
                        text = if (videoLoading) "Video\u2026" else "Video",
                        color = if (videoMode) MhTubeAccent else MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSelectVideoMode(true) }
                            .padding(vertical = 8.dp),
                    )
                }
                if (videoNote != null) {
                    Text(
                        text = videoNote,
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Slider(
                    value = shownMs.toFloat(),
                    onValueChange = { seekDrag = it },
                    onValueChangeFinished = {
                        seekDrag?.let { onSeek(it.toLong()) }
                        seekDrag = null
                    },
                    valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
                    enabled = durationMs > 0 && !songError,
                    colors = SliderDefaults.colors(
                        thumbColor = MhTubeAccent,
                        activeTrackColor = MhTubeAccent,
                        inactiveTrackColor = MhCard,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = fmtMusicTime(shownMs),
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = fmtMusicTime(durationMs),
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (repeat == TubeRepeatMode.ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = when (repeat) {
                                TubeRepeatMode.OFF -> "Repeat off"
                                TubeRepeatMode.ALL -> "Repeat all"
                                TubeRepeatMode.ONE -> "Repeat one"
                            },
                            tint = if (repeat == TubeRepeatMode.OFF) MhTextSecondary else MhTubeAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous song",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        onClick = onTogglePlay,
                        enabled = !songLoading && !songError,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                    IconButton(
                        onClick = onNext,
                        enabled = queue != null && (queue.hasNext || repeat == TubeRepeatMode.ALL || radioHasMore),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next song",
                            tint = MhTextPrimary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    IconButton(
                        onClick = onToggleShuffle,
                        // One song has nothing to shuffle, but shuffle
                        // already on can always be turned back off.
                        enabled = shuffle || (queue?.songs?.size ?: 0) > 1,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = if (shuffle) "Shuffle on" else "Shuffle off",
                            tint = if (shuffle) MhTubeAccent else MhTextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                // Like + Save: this phone's keeps. Like toggles the
                // local liked songs; Save opens the local-playlist
                // sheet and reads Saved while the song sits in any list.
                Row(Modifier.fillMaxWidth()) {
                    val liked = TubeMusicSaveStore.isLiked(song.videoId)
                    Text(
                        text = if (liked) "Liked" else "Like",
                        color = if (liked) MhTubeAccent else MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { TubeMusicSaveStore.toggleLiked(song) }
                            .padding(vertical = 8.dp),
                    )
                    val saved = TubePlaylistStore.musicPlaylists.any {
                        TubePlaylistStore.contains(it.playlistId, song.videoId)
                    }
                    Text(
                        text = if (saved) "Saved" else "Save",
                        color = if (saved) MhTubeAccent else MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onSaveSong() }
                            .padding(vertical = 8.dp),
                    )
                    // Audio Effects (Flow's player menu row): opens
                    // the Audio Settings sheet over this player.
                    Text(
                        text = "Audio Effects",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onAudioEffects() }
                            .padding(vertical = 8.dp),
                    )
                    // Sleep timer (Flow's music player button, off
                    // until its settings switch is turned on): the
                    // same shared timer the video player sets.
                    if (TubeSettingsStore.musicSleepTimerButton) {
                        Text(
                            text = "Sleep Timer",
                            color = if (TubeSleepTimer.isActive) {
                                MhTubeAccent
                            } else {
                                MhTextSecondary
                            },
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSleepTimer() }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
                // Start radio / autoplay similar: one plain row saying
                // exactly which state the radio is in.
                Text(
                    text = when {
                        radioLoading && !radioOn -> "Starting radio\u2026"
                        radioLoading -> "Radio on \u2022 $radioCount songs \u2014 loading more\u2026"
                        radioOn && radioFailed ->
                            "Radio on \u2022 $radioCount songs \u2014 more could not load"
                        radioOn -> "Radio on \u2022 $radioCount songs \u2014 tap to stop"
                        radioFailed -> "Radio could not start \u2014 tap to try again"
                        else -> "Start radio"
                    },
                    color = if (radioOn) MhTubeAccent else MhTextSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !radioLoading) { onToggleRadio() }
                        .padding(vertical = 8.dp),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = "Lyrics",
                        color = if (showQueue) MhTextSecondary else MhTubeAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showQueue = false }
                            .padding(vertical = 8.dp),
                    )
                    Text(
                        text = "Queue",
                        color = if (showQueue) MhTubeAccent else MhTextSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showQueue = true }
                            .padding(vertical = 8.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().height(220.dp)) {
                    when {
                        showQueue -> {
                            val songs = queue?.songs.orEmpty()
                            if (songs.isEmpty()) {
                                Text(
                                    text = "Nothing else in the queue",
                                    color = MhTextSecondary,
                                    fontSize = 14.sp,
                                    modifier = Modifier.padding(top = 16.dp),
                                )
                            } else {
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(songs, key = { i, s -> "$i:${s.videoId}" }) { i, queued ->
                                        TubeMusicSongRow(
                                            song = queued,
                                            playing = queued.videoId == song.videoId && isPlaying,
                                            onOpen = { onJumpTo(i) },
                                            number = i + 1,
                                        )
                                    }
                                }
                            }
                        }
                        lyricsLoading -> Text(
                            text = "Loading lyrics…",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        lyricLines.isEmpty() -> Text(
                            text = "No lyrics for this song",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 16.dp),
                        )
                        else -> LazyColumn(
                            state = lyricsState,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(lyricLines) { i, line ->
                                Text(
                                    text = line.text,
                                    color = if (i == activeLine) MhTubeAccent else MhTextSecondary,
                                    fontSize = if (i == activeLine) 16.sp else 14.sp,
                                    fontWeight = if (i == activeLine) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSeek(line.startMs) }
                                        .padding(vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

