package dev.sourovstore.moviehouse.ui.player

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme

/**
 * SINCE 1.2.34 THE WINDOW IS THE WATCH PAGE ITSELF — see [WatchActivity]. What is left here is
 * the drawn stand-in for phones without a platform window, and the shared flags.
 *
 * ONE FLOATING WINDOW — THE PLATFORM'S — WHETHER THE VIEWER IS IN THE APP OR OUT OF IT
 * =============================================================================
 * THE OWNER, 2026-09-28: *“App এর ভিতরে যে আমাদের PIP হয় এবংকি App এর বাইরের যে PIP হয় ২ টাই
 * কি আলাদা নাকি একটাই আমারতো মনে হয় আলাদা … অ্যাপের বাইরেরটাই পার্ফেক্ট ও ভালোভাবে কাজ করে তাই
 * আমি বলি কি PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা যায় না … আমি
 * Moviebox এও দেখলাম এবংকি YouTube সহ অনেক প্লার্টফর্মে দেখলাম PIP একটাই ব্যাবহার হয়।”*
 *
 * He is right, and until this file the two really were two different things:
 *
 *  - outside the app: the platform's own window (`mode=pinned`, the system draws it);
 *  - inside the app: a Compose box we drew ourselves over the page ([MiniWindow]), because a
 *    single-activity app cannot put itself in the platform's window and still show its own
 *    pages underneath — the platform's window IS the app, so the app would be gone.
 *
 * HOW THE REFERENCE APP DOES IT — READ OUT OF THEIR OWN APK, NOT GUESSED (2026-09-28)
 * -----------------------------------------------------------------------------
 * `aapt2 dump xmltree --file AndroidManifest.xml moviebox.apk` (no decompilation, only the
 * app's own identity card) says:
 *
 *     com.transsion.subroom.activity.MainActivity            ← launcher, their home
 *     com.transsion.moviedetail.activity.MovieDetailActivity
 *         android:supportsPictureInPicture = true
 *         android:taskAffinity             = (its own)
 *     …the same two lines on UGCVideoDetailActivity, StreamDetailActivity, ShortTvListActivity
 *
 * So their "in-app" floating window is not drawn by them at all: the **watch screen is its own
 * activity in its own task**, and when it shrinks it is the platform's window, with their home
 * left standing in the task underneath. One window, two situations — exactly what he asks for.
 *
 * WHAT THIS DOES
 * -----------------------------------------------------------------------------
 * The same shape, without moving the whole watch page out of [MainActivity] (which would put
 * every page, every back rule and every sheet in the app at risk for one window): Back on the
 * watch page hands the running playback to [WatchWindowActivity] — a second activity, in its
 * own task, that holds the picture and nothing else and asks the platform for its window at
 * once. The app's own task comes back to the front underneath it, so the viewer keeps
 * browsing MovieHouse with the film floating over it — and it is the platform's window, the
 * one he calls perfect, with the platform's own expand button and close cross and our three transport actions.
 *
 * Nothing is loaded on the way: [PlaybackHost] owns the one player, and a surface is only
 * un-attached from one view and attached to another ([PlayerSurface]).
 *
 * The drawn box survives in exactly one place — a phone the platform's window cannot run on
 * (Android 7, or a device without the picture-in-picture feature; `minSdk` here is 24 and the
 * platform's window starts at 26). There, a drawn window is the only window there can be.
 */
internal object WatchWindow {

    /** Asked for by the expand button on the window: [MainActivity] opens the watch page again. */
    const val EXTRA_REOPEN = "dev.sourovstore.moviehouse.REOPEN_WATCH"

    /** The page the window came from, so the expand button returns to it instead of building a copy. */
    internal var from: Screen.Detail? = null

    /**
     * Raised while the film is being handed over to the window's activity.
     *
     * [MainActivity.onStop] pauses playback when the app goes away without a window — but for
     * the moment between the window's activity covering the app and the platform shrinking it,
     * the app is "away" with a window on the way. Without this the film paused and resumed on
     * every Back, which is a stall the viewer can hear.
     */
    @Volatile
    var handingOff = false
        set(value) {
            field = value
            handingOffAt = if (value) android.os.SystemClock.elapsedRealtime() else 0L
        }

    /** When [handingOff] was raised, so a hand-over that never finished cannot last forever. */
    @Volatile
    private var handingOffAt = 0L

    /**
     * A HAND-OVER THAT NEVER FINISHED MUST NOT SILENCE THE APP FOREVER (owner, 2026-09-28)
     * -------------------------------------------------------------------------
     * *“ফোনের Home বাটনে ক্লিক করে বের হলেও দেখি PIP টা আসে না”*. [handingOff] tells
     * [dev.sourovstore.moviehouse.MainActivity] not to pause the film and not to ask for a
     * second window while one is on its way. If the hand-over dies half-way — the window's
     * activity is killed, the platform refuses the window after the flag was raised — the
     * flag stays up and from then on Home never floats anything again.
     *
     * A hand-over takes well under a second (measured: `window.enter try=1 ok=true` inside
     * 80 ms on the lab). Four seconds is therefore not a hand-over any more, it is a
     * leftover, and it is read as false.
     */
    const val HANDOFF_GRACE_MS = 4_000L

    fun handoverRunning(raised: Boolean, raisedAt: Long, now: Long): Boolean =
        raised && raisedAt > 0L && (now - raisedAt) < HANDOFF_GRACE_MS

    /** [handingOff], but only while it can still be true. */
    val handingOffNow: Boolean
        get() = handoverRunning(handingOff, handingOffAt, android.os.SystemClock.elapsedRealtime())

    /** True when this phone has no platform window and the drawn one is the only one left. */
    var fallback by mutableStateOf(false)
        private set

    /** Bumped when the app wants the window gone (a new film started, or the page is back). */
    var closeRequest by mutableIntStateOf(0)
        private set

    /** Set by the window's expand button through [MainActivity]'s intent; the shell consumes it once. */
    var reopen by mutableStateOf(false)

    /** Whether a floating window is possible here at all. */
    fun platformWindow(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Pip.supported(context)

    /** No platform window on this phone: the page draws the window instead. */
    fun useDrawnWindow() {
        fallback = true
        PlaybackHost.mini = true
        handingOff = false
    }

    /**
     * This phone's platform window is not a window: it came back as the whole page, or it
     * never arrived after being accepted. Remembered for the life of the process so every
     * later Back goes straight to the drawn window.
     */
    @Volatile
    var platformUnusable = false
        private set

    fun platformGaveThePage() {
        platformUnusable = true
        useDrawnWindow()
    }

    /** The platform's window is really up, so the drawn stand-in steps aside (see Pip.claimWindow). */
    fun clearFallback() {
        fallback = false
    }

    /** The app asking the window to go — a new film has been started, his rule of 2026-09-28. */
    fun requestClose() {
        if (!PlaybackHost.mini) return
        PlaybackHost.mini = false
        fallback = false
        closeRequest += 1
    }

    /** The window's activity has taken the request. */
    fun consumeClose() { /* the counter is read, not cleared: each bump is one request */ }
}
