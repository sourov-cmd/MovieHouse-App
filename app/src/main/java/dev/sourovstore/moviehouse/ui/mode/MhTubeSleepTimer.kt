package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MH TUBE — ONE SLEEP TIMER FOR VIDEO AND MUSIC (Flow parity)
 * ============================================================
 * Flow keeps a single sleep timer shared by its video and music
 * players: whichever player is in front attaches its pause (and the
 * app-exit) action, and the countdown stands across pages instead of
 * dying with the screen that set it. Ours does the same: the watch
 * page, the floating mini window and the music player attach while
 * they stand; the newest attachment is the one the timer acts on.
 * End-of-media is fired by the attached player's own end handling
 * (so autoplay-next / queue advance can stand down first), through
 * [fireEndOfMedia]. Detaching clears the actions — a released
 * player is never paused — but the timer itself keeps standing.
 */
object TubeSleepTimer {
    var minutes by mutableStateOf(0)
        private set
    var triggerMs by mutableLongStateOf(0L)
        private set
    var endOfMedia by mutableStateOf(false)
        private set
    var closeAppActive by mutableStateOf(false)
        private set

    val isActive: Boolean get() = endOfMedia || triggerMs > 0L

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null
    private var pauseAction: (() -> Unit)? = null
    private var exitAction: (() -> Unit)? = null
    private var attachToken: Any? = null

    /** The front player lends its pause and app-exit actions. */
    fun attach(pause: () -> Unit, exit: () -> Unit): Any {
        val token = Any()
        attachToken = token
        pauseAction = pause
        exitAction = exit
        return token
    }

    /** Only the current attachment can detach itself. */
    fun detach(token: Any) {
        if (attachToken === token) {
            attachToken = null
            pauseAction = null
            exitAction = null
        }
    }

    fun start(minutes: Int, closeApp: Boolean) {
        clear()
        this.minutes = minutes
        closeAppActive = closeApp
        val trigger = System.currentTimeMillis() + minutes * 60_000L
        triggerMs = trigger
        job = scope.launch {
            val wait = trigger - System.currentTimeMillis()
            if (wait > 0L) delay(wait)
            if (triggerMs == trigger) fire()
        }
    }

    fun startEndOfMedia(closeApp: Boolean) {
        clear()
        closeAppActive = closeApp
        endOfMedia = true
    }

    fun cancel() = clear()

    /**
     * The attached media ended: fire if end-of-media stands.
     * Returns true when the timer took the ending, so the player
     * does not move on to the next video or song.
     */
    fun fireEndOfMedia(): Boolean {
        if (!endOfMedia) return false
        fire()
        return true
    }

    private fun fire() {
        val closeApp = closeAppActive
        clear()
        if (closeApp) exitAction?.invoke() else pauseAction?.invoke()
    }

    private fun clear() {
        job?.cancel()
        job = null
        minutes = 0
        triggerMs = 0L
        endOfMedia = false
        closeAppActive = false
    }
}
