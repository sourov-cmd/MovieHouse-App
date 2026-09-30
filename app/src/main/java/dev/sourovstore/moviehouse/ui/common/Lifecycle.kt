package dev.sourovstore.moviehouse.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player

/**
 * What this app does when it is not the app in front.
 * =============================================================================
 * The owner asked a fair question on 2026-09-16:
 *
 *   *"আমার সত্যই কেনো যেনো মনে হচ্ছে অ্যাপটা ব্যাবহার করলে খুব দ্রুতই ফোনের চার্জ খেয়ে ফেলতেছে
 *   নাকি এটা আমার ভুল ধারণা?"*
 *
 * It was not a wrong impression. Up to 1.2.3 nothing in this app watched the lifecycle at
 * all: pressing Home on a playing film left the decoder, the network and the progress writer
 * running against a screen nobody was looking at, and every one-second and seven-second loop
 * on every mounted screen kept ticking in the background. His own battery page showed the
 * app owning 92% of a charge over 1 h 13 m of watching, with 0 m of background use — so the
 * idle case was already clean, but the *left-while-playing* case was not.
 *
 * Two small tools, used by every screen that plays or ticks:
 *
 *  - [rememberResumed], a key for `LaunchedEffect` so a loop simply stops while the app is
 *    away and starts again when it comes back;
 *  - [PauseWhenAway], which pauses playback when the app leaves the foreground and resumes
 *    it only if it was really playing when it left — the same manners the original has.
 */
@Composable
fun rememberResumed(): Boolean {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed = true
                Lifecycle.Event.ON_PAUSE -> resumed = false
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return resumed
}

/**
 * Pause on the way out, resume on the way back in — and only if it was playing.
 *
 * ON_STOP rather than ON_PAUSE on purpose: a dialog or the volume panel briefly pauses the
 * activity without covering the picture, and a film that stopped for a volume change would
 * be a bug of its own. `onSaved` is where a screen writes the position it must not lose,
 * because from here on nothing is going to tick.
 */
@Composable
fun PauseWhenAway(player: Player?, keepPlaying: () -> Boolean = { false }, onSaved: () -> Unit = {}) {
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, player) {
        var wasPlaying = false
        val obs = LifecycleEventObserver { _, event ->
            val p = player ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (keepPlaying()) { onSaved(); return@LifecycleEventObserver }
                    wasPlaying = p.isPlaying || p.playWhenReady
                    if (wasPlaying) p.pause()
                    onSaved()
                }
                Lifecycle.Event.ON_START -> {
                    if (wasPlaying) {
                        wasPlaying = false
                        p.play()
                    }
                }
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
}
