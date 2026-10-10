package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.app.Application
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import dev.sourovstore.moviehouse.data.Perf

/**
 * THE FLOATING WINDOW GOES QUIET WITH THE SCREEN (owner, 2026-10-10)
 * =============================================================================
 * *"Settings থেকে Background Play → Off করাই আছে কিন্তু তারপরেও Background এ সাউন্ড শোনা যায়"*.
 *
 * MEASURED 2026-10-10 on the lab handset (Android 14), Background play OFF:
 *   film → Home (it floats in the system window) → power button, 12 s
 *     → the film's AudioTrack stayed `started`: the sound went on with the screen off.
 *   the same with picture-in-picture forbidden → Home → `paused` (correct).
 *
 * Why: every "pause when the viewer leaves" rule (WatchActivity.onStop, MainActivity.onStop)
 * deliberately skips a page that is the floating window — a window on screen is meant to keep
 * playing. Switching the screen off stops that window's activity too, and the skip let the film
 * carry on talking in a pocket. The fix lives here, for the whole process, because three
 * different activities can be the window (watch page, the window's own activity, home's clip).
 *
 * Rule: screen off while a floating window is up and Background play is OFF → whoever is
 * playing in the window pauses (the full screen player, the Clips feed or the app's own player,
 * the same choice as [Pip.Frontmost]). The phone unlocked again with the window still there →
 * it continues from the same second, exactly as a page that was not floating does
 * (WatchActivity.onStart → PlaybackHost.resumeFromBackground). Background play ON → untouched.
 *
 * Two signals each way, because one alone was measured to miss: SCREEN_OFF (broadcast) and the
 * window's activity being stopped while the screen is not interactive; the way back is the
 * window's activity starting again with the keyguard gone (USER_PRESENT alone never reached a
 * paused PiP app on the lab handset, 2026-10-10: the process sat cached until it was visible).
 */
object ScreenOffPause {

    /** What this guard paused, so that only that is resumed. */
    private var pausedHost = false
    private var pausedFront: Pip.Frontmost.Controls? = null

    val filter: IntentFilter
        get() = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }

    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_USER_PRESENT -> onUnlocked()
            }
        }
    }

    private val activities = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityStopped(activity: Activity) {
            val pm = activity.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) onScreenOff()
        }
        override fun onActivityStarted(activity: Activity) {
            if (pausedFront == null && !pausedHost) return
            val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isKeyguardLocked == true) return
            onUnlocked()
        }
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
        override fun onActivityResumed(activity: Activity) {}
        override fun onActivityPaused(activity: Activity) {}
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
        override fun onActivityDestroyed(activity: Activity) {}
    }

    fun install(context: Context) {
        runCatching {
            val app = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                app.registerReceiver(receiver, filter)
            }
            (app as? Application)?.registerActivityLifecycleCallbacks(activities)
        }.onFailure { Perf.mark("screenoff.install failed ${it.javaClass.simpleName}") }
    }

    internal fun onScreenOff() {
        if (BackgroundPlay.keepsPlaying()) return
        if (!Pip.active) return
        val front = Pip.Frontmost.current
        if (front != null) {
            if (front.wantsToPlay) {
                front.playPause()
                pausedFront = front
                Perf.mark("screenoff -> paused window player")
            }
            return
        }
        if (PlaybackHost.live && PlaybackHost.wantsToPlay) {
            PlaybackHost.pauseForBackground()
            pausedHost = true
            Perf.mark("screenoff -> paused host")
        }
    }

    internal fun onUnlocked() {
        val front = pausedFront
        val host = pausedHost
        pausedFront = null
        pausedHost = false
        if (front == null && !host) return
        Perf.mark("unlocked window=${Pip.active} host=$host front=${front != null} live=${PlaybackHost.live}")
        // Only while the window is still there: a window closed in the meantime ended the film.
        if (!Pip.active) return
        if (front != null) {
            if (Pip.Frontmost.current === front && !front.wantsToPlay) front.playPause()
            return
        }
        if (host && PlaybackHost.live) PlaybackHost.resumeFromBackground()
    }
}
