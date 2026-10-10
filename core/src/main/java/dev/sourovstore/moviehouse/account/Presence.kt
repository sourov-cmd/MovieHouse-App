package dev.sourovstore.moviehouse.account

import android.app.Activity
import android.app.Application
import android.os.Bundle
import dev.sourovstore.moviehouse.data.AppIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * WHO IS IN THE APP, AND FOR HOW LONG (owner, 2026-10-08)
 * =============================================================================================
 * The Admin Panel's "daily active / live now / time in app / phone or TV" all come from one
 * small signal: while the app is in the foreground and the viewer is signed in, the phone
 * sends a beat to `POST /v1/activity` — one when the app comes forward (`opens:1`), one every
 * [intervalSec] seconds with the seconds since the last beat, and one when it goes to the
 * background. Nothing is sent when signed out; nothing identifies the viewer beyond the
 * account they are already signed in to.
 *
 * The interval is the server's to set (`next` in the answer, from `app_config
 * activity_beat_sec`), so the owner can make beats rarer from the panel if the database's
 * daily write budget ever gets tight — and `next: 0` switches them off without an update.
 *
 * Foreground is counted across every activity of the process (the watch page is its own
 * activity), with a started-activity count: 0 → 1 is "came forward", 1 → 0 is "went away".
 * A configuration change stops and starts the same activity back to back; the short gap
 * is bridged by [LEAVE_GRACE_MS] so it is not reported as a new open.
 */
object Presence {
    private const val PATH = "/v1/activity"
    private const val DEFAULT_INTERVAL_SEC = 600
    private const val LEAVE_GRACE_MS = 1_500L
    /** The server refuses more than twice its interval in one beat; never send more. */
    private const val MAX_BEAT_SEC = 7_200

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = 0
    private var foreground = false
    private var since = 0L
    private var intervalSec = DEFAULT_INTERVAL_SEC
    private var enabled = true
    private var ticker: Job? = null
    private var leaving: Job? = null
    private var installed = false

    /** Register once from the Application; safe to call again (no-op). */
    fun install(app: Application) {
        if (installed) return
        installed = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { onStart() }
            override fun onActivityStopped(activity: Activity) { onStop() }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    @Synchronized
    private fun onStart() {
        started++
        leaving?.cancel(); leaving = null
        if (foreground) return
        foreground = true
        since = System.currentTimeMillis()
        beatLater(opens = true, seconds = 0)
        ticker?.cancel()
        ticker = scope.launch {
            while (true) {
                delay(intervalSec * 1000L)
                if (!foreground) break
                beatNow(opens = false, seconds = drain())
            }
        }
    }

    @Synchronized
    private fun onStop() {
        if (started > 0) started--
        if (started > 0 || !foreground) return
        leaving?.cancel()
        leaving = scope.launch {
            delay(LEAVE_GRACE_MS)
            leave()
        }
    }

    @Synchronized
    private fun leave() {
        if (started > 0 || !foreground) return
        foreground = false
        ticker?.cancel(); ticker = null
        val secs = drain()
        beatLater(opens = false, seconds = secs)
    }

    /** Seconds since the last beat, and the clock restarts. */
    @Synchronized
    private fun drain(): Int {
        val now = System.currentTimeMillis()
        val s = ((now - since) / 1000L).toInt().coerceIn(0, MAX_BEAT_SEC)
        since = now
        return s
    }

    /** Signed in and the server has not switched beats off. */
    private fun possible(): Boolean =
        enabled && runCatching { Account.signedIn && Account.token != null }.getOrDefault(false)

    private fun beatLater(opens: Boolean, seconds: Int) {
        if (!possible()) return
        scope.launch { beatNow(opens, seconds) }
    }

    /** One beat; a failure is silent (the next one carries the time anyway). */
    private suspend fun beatNow(opens: Boolean, seconds: Int) {
        if (!possible()) return
        if (!opens && seconds <= 0) return
        val body = JSONObject()
            .put("seconds", seconds)
            .put("opens", if (opens) 1 else 0)
            .put("platform", AppIdentity.variant)
            .put("appVersion", AppIdentity.clientVersionCode)
            .toString()
        val out = runCatching { Account.call(PATH, body) }.getOrNull() ?: return
        val res = runCatching { JSONObject(out) }.getOrNull() ?: return
        if (!res.optBoolean("ok", false)) return
        val next = res.optInt("next", intervalSec)
        if (next <= 0) enabled = false else intervalSec = next.coerceIn(60, 3600)
    }

    /** For tests and the account screen: is the app being counted right now? */
    val counting: Boolean get() = foreground && possible()
}
