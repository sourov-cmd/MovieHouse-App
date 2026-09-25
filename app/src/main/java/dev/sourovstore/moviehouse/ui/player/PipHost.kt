package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme

/**
 * ONE FLOATING WINDOW, AND IT IS THE PLATFORM'S — INSIDE THE APP TOO
 * =============================================================================
 * THE OWNER, 2026-09-24: *“App এর ভিতরে যে আমাদের PIP হয় এবংকি App এর বাইরের যে PIP হয় ২ টাই কি
 * আলাদা নাকি একটাই আমারতো মনে হয় আলাদা … অ্যাপের বাইরেরটাই পার্ফেক্ট ও ভালোভাবে কাজ করে তাই আমি বলি
 * কি PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা”*, and on 2026-09-25:
 * *“দুইটা PIP একই ১০০% থাকতে হবে মানে একটাই হতেই হবে … কোনো ai এটাকে একই করেই পারে নাই”* with
 * *“যে গভীর পথের কথা বললেন ওইটাই করবেন”*.
 *
 * Why every previous attempt could only ever get close: the window over the launcher is drawn by
 * Android itself, and the window over our own pages was a Compose box ([MiniWindow]) trying to
 * look like it. Two implementations cannot be “100% the same”; one of them can only imitate the
 * other, and it will always be a little less smooth, because the platform's window is composited
 * by the system while ours is laid out inside our own frame.
 *
 * The deep path, which is what he chose: the platform will float its window over another task.
 * So the picture moves into an activity of its own, in its own task, and that activity asks for
 * picture-in-picture at once. Its task then drops behind the app's task — and what is left on
 * screen is the app, with the platform's own floating window over it. Inside and outside are now
 * literally the same window, the same three controls, the same dismiss gesture, the same
 * smoothness, because there is only one implementation left.
 *
 * Nothing about playback moves: [PlaybackHost] owns one player for the whole app, so this
 * activity attaches a surface to the film that is already running — no reload, no lost second.
 *
 * [MiniWindow] stays for the phones that cannot do this at all (below Android 8, or a device
 * that reports no picture-in-picture feature). It is a fallback, not a second design.
 */
object PipHost {

    /** The watch page the window belongs to, so expanding it reopens that page. */
    var fromType: String? = null
        private set
    var fromId: Int = 0
        private set

    /** True while our own floating-window activity exists. */
    var running by mutableStateOf(false)
        internal set

    /** Raised when the viewer expanded the window; the shell opens the page and lowers it. */
    var expand by mutableStateOf(false)

    /** Raised when the shell wants the picture back inline; the activity finishes itself. */
    var closing by mutableStateOf(false)
        private set

    /** Whether this phone can float the platform's window over our own pages. */
    fun canFloat(context: Context): Boolean = Pip.supported(context)

    /**
     * Shrink the running film into the platform's window, over whatever page the viewer is on.
     *
     * Returns false when this phone cannot do it, and the caller then falls back to
     * [MiniWindow]. A true answer does not promise the window opened — the activity reports a
     * refusal by raising [PlaybackHost.mini] itself, so the viewer always ends up with a window.
     */
    fun start(context: Context, type: String, id: Int): Boolean {
        if (!canFloat(context)) return false
        if (!PlaybackHost.live) return false
        fromType = type
        fromId = id
        closing = false
        return runCatching {
            context.startActivity(
                Intent(context, PipHostActivity::class.java)
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
            )
            true
        }.getOrDefault(false)
    }

    /** The shell has the picture back on a page: the window is no longer wanted. */
    fun stop() {
        if (running) closing = true
    }

    internal fun activityGone() {
        running = false
        closing = false
    }
}

/**
 * The activity that holds the floating window. It draws nothing but the running film, and it
 * exists only while the window does.
 *
 * `taskAffinity=""` in the manifest is what puts it in its own task, which is the whole trick:
 * Android floats a picture-in-picture window over OTHER tasks, so a player in its own task
 * floats over the app itself. `excludeFromRecents` keeps that task out of Recents, so the viewer
 * never sees two MovieHouse cards.
 */
class PipHostActivity : ComponentActivity() {

    private var asked = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !PlaybackHost.live) {
            // Nothing to float, or a phone that cannot: hand the job back to the in-app window.
            PlaybackHost.mini = true
            finish()
            return
        }
        PipHost.running = true
        PlaybackHost.mini = false
        setContent {
            MovieHouseTheme {
                PipStage()
                // The shell asking for the picture back, and the film ending on its own.
                LaunchedEffect(PipHost.closing, PlaybackHost.live) {
                    if (PipHost.closing || !PlaybackHost.live) finish()
                }
                // The window's middle button and its shape stay honest while it is open —
                // the same [Pip.update] the shell uses for its own window.
                LaunchedEffect(PlaybackHost.playing, PlaybackHost.aspect, Pip.active) {
                    Pip.update(this@PipHostActivity, PlaybackHost.aspect, PlaybackHost.playing)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (asked) return
        asked = true
        // Launch straight into the window. A refusal is not left silent: the in-app window is
        // raised instead, so the viewer is never left with a film and nowhere to see it.
        if (!Pip.enter(this, PlaybackHost.aspect)) {
            PlaybackHost.mini = true
            finish()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        Pip.active = isInPictureInPictureMode
        if (isInPictureInPictureMode) return
        /*
         * Out of the window, and there are exactly two ways out.
         *
         * Expanded: the platform brings this activity forward, so it is STARTED or better. The
         * app's own task is brought back in front and the watch page reopens — the picture has
         * never stopped, so the page adopts the running film (see BackGate.adoptsRunningStream).
         *
         * Dismissed with the cross: this activity is stopped on its way to being destroyed, and
         * the film is over.
         */
        val expanded = lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        if (expanded) {
            PipHost.expand = true
            runCatching {
                startActivity(
                    Intent(this, dev.sourovstore.moviehouse.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                )
            }
        } else {
            PlaybackHost.close()
        }
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        Pip.active = false
        PipHost.activityGone()
    }
}

/** Whether a Back out of a watch page should ask the platform for its window, or draw our own. */
internal fun backUsesPlatformWindow(canFloat: Boolean): Boolean = canFloat
