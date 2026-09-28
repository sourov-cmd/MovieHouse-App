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

    /**
     * Hand the running playback to the floating window.
     *
     * @return true when the platform's window was asked for; false when this phone can only
     *         have the drawn one, in which case [fallback] is set and the caller's page draws
     *         it exactly as before.
     */
    internal fun open(context: Context, page: Screen.Detail?): Boolean {
        from = page
        PlaybackHost.mini = true
        /*
         * ONCE IS ENOUGH (owner's recording, 2026-09-28)
         * -------------------------------------------------------------------------
         * A phone whose platform window came out as the whole page will do it again on the
         * next Back, and asking it every time would show him a broken window for a second
         * or two on every single Back. The first refusal is remembered for as long as the
         * app is running, and from then on the drawn window is used at once.
         */
        if (platformUnusable || !platformWindow(context)) {
            fallback = true
            return false
        }
        fallback = false
        handingOff = true
        return runCatching {
            context.startActivity(
                Intent(context, WatchWindowActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrElse {
            // Could not even be started: the drawn window is better than no window.
            handingOff = false
            fallback = true
            true
        }
    }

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

/**
 * The floating window itself: the picture, and nothing else.
 *
 * It is never a page. It exists to be the platform's window, so the only things it does are
 * ask for that window, hold the picture while it is up, and tell the app which of the two
 * ways it ended: the expand button (the watch page comes back) or the close cross (the film stops, and the page
 * underneath is free to start its own — [PlaybackHost.closedSeq]).
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class WatchWindowActivity : ComponentActivity() {

    private var asked = 0
    private var expanding = false
    /** True when the app — not the viewer's close cross — took the film back out of the window. */
    private var endedByApp = false
    /** The screen this activity was born on, in dp (see [onCreate]). */
    private var screenWidthDp = 0
    private var screenHeightDp = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!PlaybackHost.live) { finish(); return }
        // The screen's own size, read while this activity still fills it — the only moment
        // it can be read, because once the platform's window is up the activity's own
        // configuration IS the window. It is what [Pip.plausibleWindow] compares against.
        screenWidthDp = resources.configuration.screenWidthDp
        screenHeightDp = resources.configuration.screenHeightDp
        setContent {
            MovieHouseTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    // Fitted, so a scope film keeps its bars instead of being stretched into
                    // the window (owner, 2026-09-18).
                    FittedPicture(PlaybackHost.aspect, Modifier.fillMaxSize())
                }
                // The film ended or was closed from anywhere else in the app.
                LaunchedEffect(PlaybackHost.live) { if (!PlaybackHost.live) handBack() }
                /*
                 * THE MIDDLE BUTTON FOLLOWS THE FILM (measured 2026-09-28, p4)
                 * ---------------------------------------------------------------
                 * The window's ⏯ is one of OUR actions, and an action only changes by
                 * handing the platform new [PictureInPictureParams] — from the activity
                 * that IS the window. MainActivity was doing it, so while this activity
                 * held the window the button stayed frozen on the pause glyph with the film paused
                 * (proof `p4/H1-menu-while-paused.png`). It is this activity's job, here.
                 */
                LaunchedEffect(Pip.Frontmost.playing, Pip.active) {
                    if (Pip.active) Pip.update(Pip.Frontmost.aspect, Pip.Frontmost.playing)
                }
                // The app asking for the window to go (another film was started).
                val req = WatchWindow.closeRequest
                val seen = androidx.compose.runtime.remember { req }
                LaunchedEffect(req) { if (req != seen) handBack() }
            }
        }
    }

    /**
     * Ask the platform for its window as soon as this activity is really on screen.
     *
     * MEASURED, 2026-09-28: one attempt in `onResume` is not enough. The platform refuses
     * `enterPictureInPictureMode` while the activity's window is still being handed the
     * focus, and it refuses silently — the call simply answers false. The first run of t50
     * on the lab handset ended with no window at all and the film playing on unseen, while
     * the identical run before it (t51) got its window: a race, not a rule. So it is asked
     * for on a short ladder of frames until it is taken, and only a phone that refuses all
     * of them falls back to the drawn window.
     */
    override fun onResume() {
        super.onResume()
        /*
         * NOT BEFORE THE PICTURE IS DRAWN (measured 2026-09-28, t55)
         * -------------------------------------------------------------------------
         * Asking for the window in the very first frame of this activity's life put the
         * platform's window up around a window that had not drawn anything yet, and what
         * stayed inside it was Android's own starting window — a white page with the app
         * icon on it — with the film nowhere. The picture is given its frame first, and
         * the window is asked for on the next one.
         */
        window.decorView.post { tryEnter() }
    }

    private fun tryEnter() {
        if (isFinishing || isInPictureInPictureMode) return
        /*
         * THE GROW-OUT-OF-THE-PICTURE RECTANGLE BELONGS TO THE PAGE, NOT TO THIS WINDOW
         * -------------------------------------------------------------------------
         * [Pip.sourceRect] is written by the picture on the watch page, in that activity's
         * own window coordinates. Handing it to the platform from HERE — a different
         * activity — made the platform animate from a rectangle that is not in this
         * window, and the emulator then drew the window's content at 333×93 px inside a
         * 598×299 px window (measured 2026-09-28, t55). The window's own picture fills the
         * window, so no rectangle is the right answer here.
         */
        Pip.sourceRect = null
        asked += 1
        val ok = runCatching { Pip.enter(this, Pip.Frontmost.aspect) }.getOrDefault(false)
        Perf.mark("window.enter try=$asked ok=$ok aspect=${Pip.Frontmost.aspect}")
        if (ok) {
            WatchWindow.handingOff = false
            /*
             * "YES" IS NOT THE SAME AS "DONE" (owner's recording, 2026-09-28)
             * -----------------------------------------------------------------
             * `enterPictureInPictureMode` answering true only means the request was
             * accepted. On his handset the app then ended up covering the page instead of
             * floating over it, with the platform's gear and arrows in the corners of the
             * SCREEN. So the answer is checked: a real window has arrived within a couple
             * of seconds, and if it has not, this activity gets out of the way and the
             * page draws the one window the app can guarantee.
             */
            window.decorView.postDelayed({ giveUpIfNotAWindow() }, 2_500L)
            return
        }
        if (asked < 10) {
            window.decorView.postDelayed({ tryEnter() }, 120L)
            return
        }
        // This phone will not give the window: the page's own drawn one is the only one
        // left, and a viewer must never be left with a film playing nowhere.
        Perf.mark("window.enter GAVE UP after $asked tries — drawn window")
        WatchWindow.handingOff = false
        WatchWindow.platformGaveThePage()
        endedByApp = true
        finish()
    }

    /**
     * The platform said yes and no window came: hand the film to the drawn window.
     *
     * Silent when the window did arrive, which is every phone measured on the lab.
     */
    private fun giveUpIfNotAWindow() {
        if (isFinishing || isDestroyed || endedByApp) return
        if (isInPictureInPictureMode) return
        Perf.mark("window.enter ACCEPTED BUT NO WINDOW — drawn window instead")
        Pip.active = false
        Pip.windowGone(this)
        WatchWindow.platformGaveThePage()
        endedByApp = true
        finish()
    }

    override fun onPictureInPictureModeChanged(inPip: Boolean, config: Configuration) {
        super.onPictureInPictureModeChanged(inPip, config)
        Pip.active = inPip
        Perf.mark("window.pip inPip=$inPip ${config.screenWidthDp}x${config.screenHeightDp}dp " +
            "screen=${screenWidthDp}x${screenHeightDp}dp")
        if (inPip) {
            /*
             * THE PLATFORM SAID "WINDOW" AND HANDED BACK THE WHOLE PAGE (owner, 2026-09-28)
             * -----------------------------------------------------------------
             * *“কোনো ভিডিও থেকে Back করলে একটা পূর্ণ পেজের মতো PIP আসে App এর ভিতর … PIP এর
             * অপশনগুলো ভিডিওটাতে না থেকে অন্য জায়গায় থাকে”*. A picture-in-picture activity is
             * configured to its window, so `config` here IS the window's size. When that size
             * is the page, the app is not in a floating window in any sense the viewer would
             * recognise: it covers his pages, it takes his taps, and the platform draws its
             * gear and its arrows in the corners of the screen, nowhere near the picture.
             *
             * There is nothing to be fixed about it from inside — the window is the
             * platform's. So the app stops using it and puts up the one window it can
             * guarantee: its own drawn one, which is built to the same size, the same shape
             * and the same three controls ([MiniWindow]). One window either way, and the
             * page underneath stays a page.
             */
            if (!Pip.plausibleWindow(
                    config.screenWidthDp, config.screenHeightDp, screenWidthDp, screenHeightDp,
                )
            ) {
                Perf.mark("window.pip NOT A WINDOW — drawn window instead")
                Pip.active = false
                Pip.windowGone(this)
                WatchWindow.platformGaveThePage()
                endedByApp = true
                finish()
                return
            }
            // This activity is the window now: its own params are the window's params.
            Pip.claimWindow(this)
            WatchWindow.handingOff = false
            // The platform's own window size on this phone, remembered once (see Pip).
            if (Pip.plausibleWindow(
                    config.screenWidthDp, config.screenHeightDp, screenWidthDp, screenHeightDp,
                )
            ) {
                Settings.rememberPipWindow(config.screenWidthDp, config.screenHeightDp)
            }
            return
        }
        /*
         * Out of the window, and there are exactly two ways out.
         *
         * The close cross finishes this activity, so the platform reports the change with the activity
         * already on its way down (`isFinishing`, and its lifecycle no longer STARTED). The expand button
         * brings it up as a full screen activity instead — and that is not a screen we have,
         * so the watch page comes forward in the app and this goes away.
         */
        Pip.windowGone(this)
        val closed = isFinishing || !lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (closed) finish() else expand()
    }

    /** The expand button: the page the window came from, at the same second, with nothing reloaded. */
    private fun expand() {
        if (expanding) return
        expanding = true
        Perf.mark("window.expand -> page pos=${PlaybackHost.position}")
        PlaybackHost.mini = false
        WatchWindow.reopen = true
        // The film is between two homes for a moment; nobody may pause it (see handingOff).
        WatchWindow.handingOff = true
        /*
         * BRING THE APP'S OWN TASK BACK, NOT A NEW COPY OF IT (measured 2026-09-28)
         * -------------------------------------------------------------------------
         * `startActivity` with CLEAR_TOP|SINGLE_TOP from a window that is itself being
         * torn down left the launcher in front and the app in the background — its own
         * pages gone from the screen and the film paused (t53, first run: focus =
         * NexusLauncherActivity, `1263 paused`). The app's task is a task, and Android has
         * one way of saying "that task, in front": [ActivityManager.AppTask.moveToFront].
         */
        val moved = runCatching {
            val am = getSystemService(ActivityManager::class.java)
            val task = am?.appTasks?.firstOrNull {
                it.taskInfo?.baseActivity?.className == MainActivity::class.java.name
            }
            task?.moveToFront()
            task != null
        }.getOrDefault(false)
        Perf.mark("window.expand moveToFront=$moved")
        if (!moved) {
            runCatching {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        .putExtra(WatchWindow.EXTRA_REOPEN, true)
                )
            }
        }
        finish()
    }

    /**
     * The app took the film back, or the film ended: the window goes, the playback is not
     * the window's to end. Only the viewer's close cross ends a playback — see [onDestroy].
     */
    private fun handBack() {
        if (endedByApp) return
        endedByApp = true
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        // No activity, no window: whatever happened, nothing may go on believing one is
        // up, or the next Home would refuse to float (see Pip.windowGone).
        Pip.windowGone(this)
        // Not while expanding: the film is on its way back to the page and must not be
        // paused by the app's own onStop on the way (see MainActivity.onStop).
        if (!expanding) WatchWindow.handingOff = false
        /*
         * THE close cross STOPS THE FILM, AND ONLY THE close cross (owner, 2026-09-28)
         * -------------------------------------------------------------------------
         * *“শুধু PIP টা কেটে দিলেই Video চলতে হবে নাহলে নয়”* — closing the window ends this
         * playback, and the page the viewer is looking at is then free to start its own,
         * which is what [PlaybackHost.closedSeq] tells it. Expanding is not an ending, and
         * neither is the app starting another film: the window simply goes.
         */
        Perf.mark("window.gone expanding=$expanding byApp=$endedByApp pos=${PlaybackHost.position}")
        if (!expanding && !endedByApp) {
            Pip.active = false
            if (PlaybackHost.live) PlaybackHost.close() else PlaybackHost.mini = false
        }
    }
}
