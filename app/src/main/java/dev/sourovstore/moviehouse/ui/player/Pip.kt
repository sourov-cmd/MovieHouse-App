package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.R

/**
 * ONE FLOATING WINDOW, WHEREVER THE VIEWER IS
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের app এর ভিতরের PIP টা একরকম আর app এর বাইরেরটা আবার আরেক রকম
 * সেক্ষেত্রে Moviebox এরগুলো দেখুন একই রকম … আমাদের বড় পর্দা থেকে ইউজার সরাসরি ফোনের Home দিয়ে
 * Back করলে বাইরের দিকে PIP চালু হয় না কেনো?”*
 *
 * Measured off his own screenshots (2026-09-18, their window over his launcher AND over their
 * own home page): their two windows carry the same three controls, ⏪10 · ⏯ · ⏩10, under the
 * picture. The outside one is the platform's window with those three handed to it as
 * [RemoteAction]s; the inside one is their own window drawn to match. Ours had neither: the
 * platform window carried no actions at all and our in-app window carried a different set.
 *
 * So this file now:
 *  - hands the platform the same three actions, and keeps the middle one in step with
 *    play/pause ([update]);
 *  - is asked for at the film's own shape, including a portrait shape for a short;
 *  - works from the full screen player too, through [Frontmost], which is what fixes Home
 *    from the full screen not shrinking into a window.
 */
object Pip {

    /**
     * True while SOMETHING of ours is showing in the platform's floating window — the app
     * itself (Home from a watch page) or the window-only activity ([PipHostActivity]).
     */
    var active by mutableStateOf(false)
        internal set

    /**
     * True only while the SHELL is the thing in the window, i.e. the whole app was shrunk.
     *
     * Kept apart from [active] because since 1.2.26 the in-app window is the platform's too
     * ([PipHost]): then the shell is still full size on screen, with the window floating over
     * it, and it must keep drawing its pages instead of replacing them with a bare picture.
     */
    var shellActive by mutableStateOf(false)
        internal set

    /** Whether this device offers PiP at all (a TV box or an old handset may not). */
    fun supported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    // ------------------------------------------------------------------ the three actions

    internal const val ACTION = "dev.sourovstore.moviehouse.PIP_ACTION"
    internal const val EXTRA = "what"
    internal const val BACK = "back10"
    internal const val TOGGLE = "toggle"
    internal const val FORWARD = "forward10"

    /**
     * Whoever is playing right now: the app's own player, or the full screen player which
     * runs its own. The window's buttons act on that one, so they work on both routes.
     */
    object Frontmost {
        /** Set by the full screen player while it is on screen; null the rest of the time. */
        var fullscreen: Controls? = null

        /**
         * Set by the Clips feed while it is on screen. Shorts run their own player, which is
         * why they had no floating window at all until 1.2.9 — the owner's report of
         * 2026-09-18: *“আমাদের শোর্টসের কোনো PIP নাই এখনো শর্টসের সাইজ অনুযায়ী”*. A short's
         * window is asked for at the short's own shape, so it is a tall window, not a
         * letterboxed 16:9 one.
         */
        var clips: Controls? = null

        interface Controls {
            val playing: Boolean
            val aspect: Float
            fun playPause()
            fun nudge(ms: Long)
        }

        /**
         * Which player the window belongs to. The full screen player wins when it is up —
         * it is literally in front of everything else — then the Clips feed, and otherwise
         * the app's own player behind the watch page.
         */
        val current: Controls? get() = fullscreen ?: clips

        val playing: Boolean get() = current?.playing ?: PlaybackHost.playing
        val aspect: Float get() = current?.aspect ?: PlaybackHost.aspect
        fun playPause() {
            val f = current
            if (f != null) f.playPause() else PlaybackHost.playPause()
        }
        fun nudge(ms: Long) {
            val f = current
            if (f != null) f.nudge(ms) else PlaybackHost.nudge(ms)
        }
        /** True when there is something a floating window could show. */
        val live: Boolean get() = current != null || (PlaybackHost.live && !PlaybackHost.handedOver)
    }

    private fun action(context: Context, what: String, iconRes: Int, title: String): RemoteAction {
        val intent = Intent(ACTION).setPackage(context.packageName).putExtra(EXTRA, what)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getBroadcast(context, what.hashCode(), intent, flags)
        return RemoteAction(Icon.createWithResource(context, iconRes), title, title, pending)
    }

    private fun params(context: Context, aspect: Float, playing: Boolean): PictureInPictureParams {
        // Android refuses anything outside about 0.42..2.39, and a refusal is an exception,
        // so the video's shape is clamped into what the platform will accept. A 9:16 short
        // (0.5625) is inside that range, which is why a short now gets a tall window.
        val safe = aspect.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 2.35f) ?: (16f / 9f)
        val num = (safe * 1000f).toInt().coerceAtLeast(1)
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(num, 1000))
        runCatching {
            builder.setActions(
                listOf(
                    action(context, BACK, R.drawable.ic_pip_back10, "Back 10 seconds"),
                    if (playing) action(context, TOGGLE, R.drawable.ic_pip_pause, "Pause")
                    else action(context, TOGGLE, R.drawable.ic_pip_play, "Play"),
                    action(context, FORWARD, R.drawable.ic_pip_forward10, "Forward 10 seconds"),
                )
            )
        }
        return builder.build()
    }

    /**
     * Ask the platform to shrink the app into the floating window, at the video's own
     * shape and with the same three controls the in-app window has.
     */
    fun enter(context: Context, aspect: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val activity = context as? Activity ?: return false
        return runCatching {
            activity.enterPictureInPictureMode(params(activity, aspect, Frontmost.playing))
        }.getOrDefault(false)
    }

    /** Keep the middle button honest while the window is open. */
    fun update(activity: Activity, aspect: Float, playing: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !active) return
        runCatching { activity.setPictureInPictureParams(params(activity, aspect, playing)) }
    }

    /** The window's buttons arriving back from the platform. */
    fun receiver(): BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.getStringExtra(EXTRA)) {
                BACK -> Frontmost.nudge(-10_000L)
                TOGGLE -> Frontmost.playPause()
                FORWARD -> Frontmost.nudge(10_000L)
            }
        }
    }

    fun filter(): IntentFilter = IntentFilter(ACTION)
}
