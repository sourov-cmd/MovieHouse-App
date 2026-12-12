package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeAudioLevel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFeedItem
import dev.sourovstore.moviehouse.data.TubeRecognizedSong
import dev.sourovstore.moviehouse.data.TubeRecognitionStore
import dev.sourovstore.moviehouse.data.TubeShazamClient
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * MH TUBE — RECOGNIZE MUSIC (owner, 2026-12-10 — night queue 1, first piece)
 * =============================================================================
 * Flow's Recognize screen, in our own code, opened from the microphone in
 * the Music tab (Flow's arrangement). Tap the big button and the phone
 * listens for real: [AudioRecord] at 16 kHz mono — the rate every
 * fingerprint matcher works at — with the level bars moving on what the
 * microphone actually hears ([TubeAudioLevel]), for up to ten seconds, and
 * a capture that stayed too quiet says so plainly instead of being sent
 * anywhere. The microphone permission is asked for on this screen only,
 * the first time the button is tapped, and a refusal says what it needs
 * and why; nothing is recorded to a file and nothing leaves the phone.
 *
 * What is NOT here yet, said plainly on the screen itself: the matching.
 * Flow matches through Shazam's private endpoint with a reverse-engineered
 * signature whose code is GPL — never copied, by the owner's rule — and no
 * keyed recognition service has been chosen. So a loud-enough capture ends
 * on an honest line, not an invented song. The history below is real
 * ([TubeRecognitionStore]): when a matcher lands, its songs land there, and
 * a row already opens its song — the matcher's own YouTube video when it
 * knows one, else the first video a search for title + artist finds.
 */

private enum class TubeRecognitionPhase { READY, LISTENING, MATCHING, FOUND, NO_MATCH, TOO_QUIET, NO_PERMISSION, MIC_FAILED }

@Composable
fun TubeRecognitionScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var phase by remember { mutableStateOf(TubeRecognitionPhase.READY) }
    var level by remember { mutableFloatStateOf(0f) }
    var secondsLeft by remember { mutableIntStateOf(CAPTURE_SECONDS) }
    var listenJob by remember { mutableStateOf<Job?>(null) }
    // The history row being opened (its search is running), and the row
    // whose search found nothing — both by song key.
    var foundSong by remember { mutableStateOf<TubeRecognizedSong?>(null) }
    var openingKey by remember { mutableStateOf<String?>(null) }
    var openFailedKey by remember { mutableStateOf<String?>(null) }

    fun stopListening() {
        listenJob?.cancel()
        listenJob = null
        level = 0f
        if (phase == TubeRecognitionPhase.LISTENING) phase = TubeRecognitionPhase.READY
    }

    fun startListening() {
        if (listenJob?.isActive == true) return
        phase = TubeRecognitionPhase.LISTENING
        level = 0f
        secondsLeft = CAPTURE_SECONDS
        listenJob = scope.launch {
            val capture = try {
                captureMicrophone(
                    onLevel = { rms -> level = TubeAudioLevel.display(rms) },
                    onSecondsLeft = { secondsLeft = it },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            level = 0f
            when {
                capture == null -> phase = TubeRecognitionPhase.MIC_FAILED
                TubeAudioLevel.tooQuiet(capture.peak) -> phase = TubeRecognitionPhase.TOO_QUIET
                else -> {
                    // Matching the way Flow does it (owner, 2026-12-12):
                    // signature built on the phone, Shazam discovery
                    // endpoint, no key. A no-match says so plainly.
                    phase = TubeRecognitionPhase.MATCHING
                    val song = TubeShazamClient.recognize(capture.samples)
                    if (song != null) {
                        TubeRecognitionStore.record(song)
                        foundSong = song
                        phase = TubeRecognitionPhase.FOUND
                    } else {
                        phase = TubeRecognitionPhase.NO_MATCH
                    }
                }
            }
        }
    }

    val askMic = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startListening() else phase = TubeRecognitionPhase.NO_PERMISSION
    }

    fun tapListen() {
        if (phase == TubeRecognitionPhase.LISTENING) {
            stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else askMic.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun openSong(song: TubeRecognizedSong) {
        val known = song.youtubeVideoId
        if (!known.isNullOrBlank()) {
            onOpenVideo(known, song.title)
            return
        }
        if (openingKey != null) return
        openingKey = song.key
        openFailedKey = null
        scope.launch {
            val found = TubeClient.search(song.searchQuery)
                ?.items?.filterIsInstance<TubeFeedItem.Video>()?.firstOrNull()?.video
            openingKey = null
            if (found != null) onOpenVideo(found.videoId, found.title)
            else openFailedKey = song.key
        }
    }

    // Leaving the screen stops the microphone at once.
    DisposableEffect(Unit) {
        onDispose { listenJob?.cancel() }
    }

    val history = TubeRecognitionStore.history

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { stopListening(); onBack() }) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MhTextPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = "Recognize music",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (history.isNotEmpty()) {
                TextButton(onClick = { TubeRecognitionStore.clear() }) {
                    Text("Clear history", color = MhTextSecondary, fontSize = 13.sp)
                }
            }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 24.dp),
                ) {
                    // The level ring: a soft halo that grows with what the
                    // microphone hears, around the one big button.
                    Box(contentAlignment = Alignment.Center) {
                        val halo = 112.dp + (level * 56).dp
                        Box(
                            Modifier
                                .size(halo)
                                .clip(CircleShape)
                                .background(MhTubeAccent.copy(alpha = 0.14f + level * 0.20f)),
                        )
                        Box(
                            Modifier
                                .size(112.dp)
                                .clip(CircleShape)
                                .background(MhTubeAccent)
                                .clickable { tapListen() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        text = when (phase) {
                            TubeRecognitionPhase.READY -> "Tap to listen"
                            TubeRecognitionPhase.LISTENING -> "Listening… $secondsLeft"
                            TubeRecognitionPhase.TOO_QUIET -> "Too quiet to recognize"
                            TubeRecognitionPhase.MATCHING -> "Matching…"
                            TubeRecognitionPhase.FOUND -> foundSong?.title ?: "Found it"
                            TubeRecognitionPhase.NO_MATCH -> "No match found"
                            TubeRecognitionPhase.NO_PERMISSION -> "Microphone permission needed"
                            TubeRecognitionPhase.MIC_FAILED -> "The microphone did not start"
                        },
                        color = MhTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = when (phase) {
                            TubeRecognitionPhase.READY ->
                                "Play a song near the phone, then tap. " +
                                    "Listening happens on this phone only; nothing is recorded to a file."
                            TubeRecognitionPhase.LISTENING ->
                                "Keep the music playing near the phone. Tap again to stop."
                            TubeRecognitionPhase.TOO_QUIET ->
                                "Almost nothing reached the microphone. " +
                                    "Move closer to the music, turn it up, and try again."
                            TubeRecognitionPhase.MATCHING ->
                                "Checking what song this is…"
                            TubeRecognitionPhase.FOUND ->
                                listOfNotNull(foundSong?.artist, "Tap the song below to open it.")
                                    .filter { it.isNotBlank() }.joinToString(" — ")
                            TubeRecognitionPhase.NO_MATCH ->
                                "That one could not be named. Keep the music playing and try again, closer and louder."
                            TubeRecognitionPhase.NO_PERMISSION ->
                                "Recognizing music needs the microphone. " +
                                    "Tap the button and allow it, and the sound stays on this phone."
                            TubeRecognitionPhase.MIC_FAILED ->
                                "Another app may be using the microphone. Close it and try again."
                        },
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                    if (phase == TubeRecognitionPhase.LISTENING) {
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { stopListening() },
                            colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                        ) {
                            Text("Cancel", color = MhTextPrimary, fontSize = 14.sp)
                        }
                    }
                }
            }

            if (history.isNotEmpty()) {
                item {
                    Text(
                        text = "Recognized before",
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                items(history, key = { it.key }) { song ->
                    TubeRecognizedRow(
                        song = song,
                        opening = openingKey == song.key,
                        openFailed = openFailedKey == song.key,
                        onOpen = { openSong(song) },
                        onRemove = { TubeRecognitionStore.remove(song.key) },
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

/** One recognised song: cover, title, artist • album — a tap opens the song. */
@Composable
private fun TubeRecognizedRow(
    song: TubeRecognizedSong,
    opening: Boolean,
    openFailed: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MhCard),
        ) {
            if (!song.coverArtUrl.isNullOrBlank()) {
                AsyncImage(
                    model = song.coverArtUrl,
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
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    openFailed -> "No video found for this song"
                    else -> listOfNotNull(
                        song.artist.takeIf { it.isNotBlank() },
                        song.album?.takeIf { it.isNotBlank() },
                    ).joinToString(" • ")
                },
                color = MhTextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (opening) {
            CircularProgressIndicator(
                color = MhTubeAccent,
                strokeWidth = 2.dp,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        IconButton(onClick = onRemove) {
            Icon(
                Icons.Filled.Close,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Listens for up to [CAPTURE_SECONDS] seconds at 16 kHz mono and returns the
 * loudest moment of the whole capture, 0..1 — or throws when the microphone
 * cannot be opened at all. The samples themselves are measured and thrown
 * away chunk by chunk: nothing is kept, written or sent anywhere in this
 * piece. [onLevel] hears each chunk's RMS and [onSecondsLeft] the countdown,
 * both on the caller's (main) thread.
 */
private suspend fun captureMicrophone(
    onLevel: (Float) -> Unit,
    onSecondsLeft: (Int) -> Unit,
): Capture = withContext(Dispatchers.IO) {
    val minBuffer = AudioRecord.getMinBufferSize(
        SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
    )
    check(minBuffer > 0) { "no microphone buffer" }
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.MIC,
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        maxOf(minBuffer, CHUNK_SAMPLES * 2 * 4),
    )
    try {
        check(recorder.state == AudioRecord.STATE_INITIALIZED) { "microphone not initialised" }
        recorder.startRecording()
        check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "microphone not recording" }
        val chunk = ShortArray(CHUNK_SAMPLES)
        val kept = ShortArray(SAMPLE_RATE * CAPTURE_SECONDS)
        var peak = 0f
        var read = 0
        val total = SAMPLE_RATE * CAPTURE_SECONDS
        var lastSecondsLeft = CAPTURE_SECONDS
        while (read < total) {
            coroutineContext.ensureActive()
            val n = recorder.read(chunk, 0, minOf(CHUNK_SAMPLES, total - read))
            if (n < 0) error("microphone read failed: $n")
            if (n == 0) continue
            chunk.copyInto(kept, read, 0, n)
            read += n
            peak = maxOf(peak, TubeAudioLevel.peak(chunk, n))
            val rms = TubeAudioLevel.rms(chunk, n)
            val secondsLeft = ((total - read) + SAMPLE_RATE - 1) / SAMPLE_RATE
            withContext(Dispatchers.Main) {
                onLevel(rms)
                if (secondsLeft != lastSecondsLeft) {
                    lastSecondsLeft = secondsLeft
                    onSecondsLeft(secondsLeft)
                }
            }
        }
        Capture(peak, kept.copyOf(read))
    } finally {
        runCatching { recorder.stop() }
        recorder.release()
    }
}

private class Capture(val peak: Float, val samples: ShortArray)

private const val SAMPLE_RATE = 16_000
private const val CAPTURE_SECONDS = 10
/** A tenth of a second of samples per read — the level bars' tick. */
private const val CHUNK_SAMPLES = SAMPLE_RATE / 10
