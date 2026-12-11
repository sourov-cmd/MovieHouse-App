package dev.sourovstore.moviehouse.ui.mode

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.TubeLyrics
import dev.sourovstore.moviehouse.ui.common.IconPause
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconSkip
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import kotlinx.coroutines.delay

/**
 * MH TUBE — LOCK SCREEN PLAYER (night queue 1)
 * =============================================================================
 * A whole-screen player over the phone's lock screen for the video the
 * watch page is already playing in the background: poster card, title,
 * channel, a draggable progress line and back-10 / play-pause /
 * forward-10, in the brand red. It is the same player the media session
 * shows ([TubeBackgroundPlay]) — never a second one — so the lock screen,
 * the notification and the watch page always agree.
 *
 * It only exists while both switches are on (Background play and Lock
 * screen player; the second is off until the viewer asks for it, so the
 * released flow is unchanged). The playback service asks for it when the
 * screen goes off mid-video; waking the phone shows it over the keyguard.
 * Unlocking the phone closes it (USER_PRESENT, plus a keyguard re-check on
 * resume for phones that swallow that broadcast), and "Swipe up to
 * unlock" asks the keyguard to dismiss itself — the phone's own PIN /
 * fingerprint step, never a way around it. With nothing playing there is
 * nothing to show, so the activity finishes at once.
 *
 * Flow's lockscreen arrangement (cover card, track text, controls,
 * unlock hint) is what this follows, in our own code; none of their GPL
 * code is copied. A song also shows its synced lyrics here — the line
 * being sung, with the one before and after it — from the same
 * caption-track lines the full player shows, handed over with the
 * background registration; a song with no caption track says so
 * plainly, and a video or short shows no lyrics at all. No line is
 * invented from nothing.
 */

/** The one rule for showing the lock screen, kept pure so it can be tested. */
internal fun tubeLockScreenShouldShow(
    backgroundPlay: Boolean,
    lockScreenPlayer: Boolean,
    hasPlayer: Boolean,
    isPlaying: Boolean,
): Boolean = backgroundPlay && lockScreenPlayer && hasPlayer && isPlaying

/**
 * Which lyric lines the lock screen shows at [positionMs]: the line
 * being sung with one before and one after it (three lines, fewer at
 * the song's ends or in a short song; before the first line, the
 * opening lines). Kept pure so it can be tested; the active line
 * itself is [TubeLyrics.activeIndex]'s rule, shared with the full
 * player.
 */
internal fun tubeLockScreenLyricWindow(lineCount: Int, activeIndex: Int): List<Int> {
    if (lineCount <= 0) return emptyList()
    val start = (activeIndex - 1).coerceIn(0, (lineCount - 3).coerceAtLeast(0))
    return (start until minOf(start + 3, lineCount)).toList()
}

class MhTubeLockScreenActivity : ComponentActivity() {

    private var sawLocked = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (TubeBackgroundPlay.player == null) {
            finish()
            return
        }
        // Over the keyguard, and waking the phone shows this screen.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        sawLocked = keyguardLocked()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    unlockReceiver,
                    IntentFilter(Intent.ACTION_USER_PRESENT),
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT))
            }
        }.onFailure { Perf.mark("tube.lock.receiver failed ${it.javaClass.simpleName}") }
        enableEdgeToEdge()
        setContent {
            MovieHouseTheme {
                TubeLockScreen(
                    onUnlock = { requestUnlock() },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Unlocked while this screen was up (fingerprint, face, swipe):
        // its job is done. A phone that never sent USER_PRESENT still
        // lands here with the keyguard gone.
        if (sawLocked && !keyguardLocked()) finish()
        if (keyguardLocked()) sawLocked = true
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(unlockReceiver) }
        super.onDestroy()
    }

    private fun keyguardLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isKeyguardLocked == true
    }

    private fun requestUnlock() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km == null || !km.isKeyguardLocked) {
            finish()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = finish()
                    // Cancelled or refused: stay on the lock screen.
                    override fun onDismissError() = Unit
                    override fun onDismissCancelled() = Unit
                },
            )
        } else {
            finish()
        }
    }
}

@Composable
private fun TubeLockScreen(onUnlock: () -> Unit, onClose: () -> Unit) {
    val player = TubeBackgroundPlay.player
    // Read live, not once: a song queue moving on behind the lock
    // screen (or its lyrics arriving) re-registers what is playing,
    // and this screen must name — and sing — the song actually heard.
    var now by remember { mutableStateOf(TubeBackgroundPlay.nowPlaying) }
    if (player == null || now == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var positionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0)) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0)) }
    var playing by remember { mutableStateOf(player.isPlaying) }
    var seekDrag by remember { mutableStateOf<Float?>(null) }

    // The screen is only composed while it is the visible window, so a
    // half-second tick here never runs behind anything.
    LaunchedEffect(player) {
        while (true) {
            if (TubeBackgroundPlay.player !== player) {
                onClose()
                break
            }
            now = TubeBackgroundPlay.nowPlaying
            if (now == null) {
                onClose()
                break
            }
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            playing = player.isPlaying
            delay(500)
        }
    }

    val shownMs = seekDrag?.toLong() ?: positionMs
    val shown = now ?: return

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .statusBarsPadding()
            // Scrollable so the lyrics block can never push the
            // controls or the unlock hint off a short screen.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MhTubeLogoMark(modifier = Modifier.size(width = 34.dp, height = 24.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                text = "MH Tube",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.height(28.dp))

        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard),
            contentAlignment = Alignment.Center,
        ) {
            if (!shown.posterUrl.isNullOrBlank()) {
                AsyncImage(
                    model = shown.posterUrl,
                    contentDescription = shown.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                MhTubeLogoMark(modifier = Modifier.size(width = 96.dp, height = 68.dp))
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = shown.title.ifBlank { "MH Tube" },
            color = MhTextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (shown.channelName.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = shown.channelName,
                color = MhTextSecondary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (shown.isMusic) {
            Spacer(Modifier.height(18.dp))
            // The synced lyrics: the line being sung stands out, its
            // neighbours sit quieter around it. Read-only here — a
            // lock-screen tap seeking the song would be an accident
            // waiting to happen; the full player keeps tap-to-seek.
            val activeLine = TubeLyrics.activeIndex(shown.lyricLines, shownMs)
            when {
                shown.lyricsLoading -> Text(
                    text = "Loading lyrics…",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                shown.lyricLines.isEmpty() -> Text(
                    text = "No lyrics for this song",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                )
                else -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    for (i in tubeLockScreenLyricWindow(shown.lyricLines.size, activeLine)) {
                        Text(
                            text = shown.lyricLines[i].text,
                            color = if (i == activeLine) MhTubeAccent else MhTextSecondary,
                            fontSize = if (i == activeLine) 17.sp else 14.sp,
                            fontWeight = if (i == activeLine) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 3.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Slider(
            value = shownMs.toFloat(),
            onValueChange = { seekDrag = it },
            onValueChangeFinished = {
                seekDrag?.let { player.seekTo(it.toLong()) }
                seekDrag = null
            },
            valueRange = 0f..durationMs.coerceAtLeast(1).toFloat(),
            enabled = durationMs > 0,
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

        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)) },
                modifier = Modifier.size(64.dp),
            ) {
                IconSkip(size = 34.dp, tint = MhTextPrimary, back = true)
            }
            Box(
                Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(MhTubeAccent)
                    .clickable {
                        if (player.isPlaying) player.pause() else player.play()
                        playing = player.isPlaying
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (playing) {
                    IconPause(size = 32.dp, tint = Color.White)
                } else {
                    IconPlay(size = 32.dp, tint = Color.White)
                }
            }
            IconButton(
                onClick = {
                    val to = player.currentPosition + 10_000
                    val d = player.duration
                    player.seekTo(if (d > 0) to.coerceAtMost((d - 1_000).coerceAtLeast(0)) else to)
                },
                modifier = Modifier.size(64.dp),
            ) {
                IconSkip(size = 34.dp, tint = MhTextPrimary, back = false)
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "Swipe up to unlock",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .clickable { onUnlock() }
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}
