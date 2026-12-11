package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import dev.sourovstore.moviehouse.data.Settings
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

    /** True while the app is showing in the floating window. */
    var active by mutableStateOf(false)
        internal set

    /**
     * WHOSE WINDOW IT IS RIGHT NOW (measured 2026-09-28, run p4 on the lab handset)
     * -------------------------------------------------------------------------
     * Since 1.2.31 the platform's window can belong to either of two activities: to
     * [dev.sourovstore.moviehouse.MainActivity] when Home is pressed on a watch page, and
     * to [WatchWindowActivity] when Back hands the film over while the app stays on screen
     * underneath.
     *
     * `setPictureInPictureParams` only ever reaches the window of the activity it is
     * called on. Keeping the middle button honest was still MainActivity's job, so with
     * the window held by the other activity the new params went nowhere: measured on the
     * lab handset, the film was paused from the window and the button went on showing the
     * pause glyph
     * (proof `p4/H1-menu-while-paused.png`). The activity that really is the window says
     * so here, and [update] talks to that one.
     */
    private var ownerRef: java.lang.ref.WeakReference<Activity>? = null

    /**
     * True when [activity] itself is the floating window — not merely "some window is up".
     * Since 1.2.34 the watch page floats in its own activity while home stays full size
     * underneath, so a screen deciding whether to draw its window-only layout must ask about
     * its own activity (Clips on home was drawing its window layout full screen).
     */
    fun activeFor(activity: Activity?): Boolean = active && activity != null && ownerRef?.get() === activity

    /** The activity that is the platform's window at this moment, if any. */
    val owner: Activity? get() = ownerRef?.get()

    /** This activity has just become the floating window. */
    fun claimWindow(activity: Activity) {
        ownerRef = java.lang.ref.WeakReference(activity)
        // The platform really did give a window, so the drawn stand-in has no business
        // being on screen as well. Without this a single refused hand-off earlier in the
        // session left [WatchWindow.fallback] raised and the page drew a second window
        // over the platform's one.
        WatchWindow.clearFallback()
    }

    /**
     * A WINDOW IS UP **AND** SOMEBODY IS HOLDING IT.
     * -------------------------------------------------------------------------
     * [active] is written from `onPictureInPictureModeChanged`, and a phone that never
     * delivers the "left the window" half of that callback — the activity is torn down
     * instead — leaves it raised for the rest of the session. Everything that asks "is a
     * window up?" then answers yes forever, and the owner's
     * *“ফোনের Home বাটনে ক্লিক করে বের হলেও দেখি PIP টা আসে না”* is exactly that: Home
     * refusing to float because the app believes a window it can no longer see is up.
     *
     * So the question is asked of the holder, not of the flag.
     */
    val windowUp: Boolean
        get() {
            if (!active) return false
            val a = ownerRef?.get()
            if (a == null || a.isFinishing || a.isDestroyed) {
                active = false
                ownerRef = null
                return false
            }
            return true
        }

    /**
     * This activity is no longer the window — it left the window, or it is gone.
     *
     * Also lowers [active]: a stale "a window is up somewhere" is what stops the next Home
     * from floating at all, because [dev.sourovstore.moviehouse.MainActivity.onUserLeaveHint]
     * refuses to ask for a second window.
     */
    fun windowGone(activity: Activity) {
        if (ownerRef?.get() === activity) {
            ownerRef = null
            active = false
        }
    }

    /** Whether this device offers PiP at all (a TV box or an old handset may not). */
    fun supported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /**
     * THE RECTANGLE THE WINDOW GROWS OUT OF (owner, 2026-09-27)
     * -------------------------------------------------------------------------
     * *“স্ক্রিনশটে দেখালাম … অ্যাপের বাইরেরটাই পার্ফেক্ট”* — but his recording of Home
     * pressed on our watch page shows the whole page, poster and rails and all, shrinking
     * into the window before it settles on the picture. Theirs grows out of the video
     * rectangle alone.
     *
     * The platform draws that animation, from `setSourceRectHint`. We gave it none, so it
     * used the whole window — the page. The picture on screen writes its own bounds here
     * ([Stages.FittedPicture] with `reportsPipSource`), and they are handed over below.
     * Null when no picture is on screen, in which case the platform keeps its old
     * behaviour rather than being given a wrong rectangle.
     */
    @Volatile
    var sourceRect: android.graphics.Rect? = null

    /**
     * The rectangle as the platform will accept it, or null.
     *
     * `setSourceRectHint` is ignored — or, on some builds, throws — for a rectangle with no
     * area, and a picture that has not been laid out yet reports exactly that. A stale
     * rectangle from a previous screen is worse than none: the window would fly out of a
     * place nothing is. So a rectangle is used only when it has real area and really sits
     * on the screen.
     */
    fun usableSourceRect(r: android.graphics.Rect?): android.graphics.Rect? {
        if (r == null) return null
        if (r.width() <= 1 || r.height() <= 1) return null
        if (r.left < 0 || r.top < 0) return null
        return r
    }

    /**
     * THE HINT MUST HAVE THE WINDOW'S SHAPE (measured 2026-09-29, emulator recording)
     * -------------------------------------------------------------------------
     * The picture reports the box it sits in (16:9 on the page) while the window is asked for
     * at the film's shape (2.35:1 films get a 2:1 window). The platform throws away a hint
     * whose shape is not the window's, and then shrinks the WHOLE PAGE into the window — the
     * very thing he filmed on 2026-09-27. The hint is the largest rectangle of the window's
     * shape centred in that box, which is exactly where the picture is.
     */
    fun hintAtAspect(box: android.graphics.Rect, aspect: Float): android.graphics.Rect {
        val w = box.width().toFloat()
        val h = box.height().toFloat()
        if (w <= 1f || h <= 1f || !aspect.isFinite() || aspect <= 0f) return box
        val (rw, rh) = if (w / h > aspect) (h * aspect) to h else w to (w / aspect)
        // whole pixels first, then centre the whole-pixel rect so it is never off by one
        val iw = kotlin.math.round(rw).toInt().coerceIn(1, box.width())
        val ih = kotlin.math.round(rh).toInt().coerceIn(1, box.height())
        val l = box.left + (box.width() - iw) / 2
        val t = box.top + (box.height() - ih) / 2
        return android.graphics.Rect(l, t, l + iw, t + ih)
    }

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

        /**
         * Set by the MH Tube watch page while it is on screen (night queue 1),
         * and by the Short on screen in the Shorts reel (2026-12-11) — the
         * two never show together, so they share the one Tube slot. Both run
         * their own small player in MainActivity, so Home from either floats
         * through here exactly like Clips — same window, same three buttons,
         * at the video's own shape (a tall window for a Short).
         */
        var tube: Controls? = null

        interface Controls {
            val playing: Boolean
            val aspect: Float
            /** True once this player has a picture: nothing floats before the first frame. */
            val started: Boolean get() = true
            /**
             * Playing, or waiting for data with the viewer's "play" still on (a rebuffer).
             * Home in the middle of a rebuffer is still leaving a running film (measured
             * 2026-09-29, t87: the stream reconnected just as Home was pressed and the page
             * did not float, because `playing` is false for those two seconds).
             */
            val wantsToPlay: Boolean get() = playing
            fun playPause()
            fun nudge(ms: Long)
        }

        /**
         * Which player the window belongs to. The full screen player wins when it is up —
         * it is literally in front of everything else — then the Clips feed, and otherwise
         * the app's own player behind the watch page.
         */
        val current: Controls? get() = fullscreen ?: clips ?: tube

        val playing: Boolean get() = current?.playing ?: PlaybackHost.playing
        val aspect: Float get() = current?.aspect ?: PlaybackHost.aspect
        /** Whether whoever is frontmost has really started (owner, 2026-09-25). */
        val started: Boolean get() = current?.started ?: PlaybackHost.started
        val wantsToPlay: Boolean get() = current?.wantsToPlay ?: PlaybackHost.wantsToPlay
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

    /**
     * THE SHAPE OF THE FLOATING WINDOW — MEASURED OFF THEIRS (owner, 2026-09-25)
     * =========================================================================
     * *“একই টাইটেলের কিন্তু Moviebox এর বাইরের PIP টার চেয়ে আমাদের বাইরের PIP টা একটু বেশি
     * চ্যাপ্টা মনে হচ্ছে কি না আপনার এটা কি ঠিকই আছে নাকি ভুল?”*
     *
     * It is not his eyes. Measured off his two recordings of the SAME title on the SAME
     * launcher, both windows resting on the same bottom edge and the same right edge:
     *
     *     MovieBox   362 × 183 px   aspect ≈ 1.98
     *     MovieHouse 362 × 155 px   aspect ≈ 2.34
     *
     * The platform caps how wide the window may be, so the shape decides the height, and
     * ours came out 28 px shorter. The film is `Don't Be Shy [Hindi]`, whose picture is
     * 2542×1080 (2.353:1), and this file asked for exactly that — [PictureInPictureParams]
     * was handed the film's own ratio, clamped only at Android's own 2.35 limit. Theirs
     * stops at about 2:1 and lets the bars fall inside the window: 362 / 2.0 = 181 px,
     * their window to within the two pixels the measurement can resolve.
     *
     * So the window is asked for at the film's shape, never flatter than 2:1 and never
     * taller than 1:2, and the picture is fitted inside it ([FittedPicture]) so a scope
     * film keeps its black bars instead of the window losing its height. Both windows use
     * this one rule — the in-app one sizes itself from it too — which is the whole of
     * *“PIP দুই রকম বা ২ টা না রেখে … একটাই”*.
     */
    /**
     * The size the floating window has on THIS phone, in dp — the platform's own window
     * size once it has been seen ([Settings.rememberPipWindow]), and until then the size
     * Android itself computes: a fixed share of the screen's area, laid out at the shape
     * the window will have. Measured on the lab handset, that share is 7.75% of the
     * screen (598×336 px of a 1080×2400 panel), which is what this reproduces so the very
     * first floating window a viewer ever sees is already the right size.
     */
    /**
     * IS THIS REALLY A FLOATING WINDOW, OR IS IT THE WHOLE SCREEN? (owner's recording, 2026-09-28)
     * -------------------------------------------------------------------------
     * *“কোনো ভিডিও থেকে Back করলে একটা পূর্ণ পেজের মতো PIP আসে App এর ভিতর … বাকি ভিডিও
     * অংশটা বাদে অংশ সচ্ছ দেখায় … PIP এর অপশনগুলো ভিডিওটাতে না থেকে অন্য জায়গায় থাকে”* — a
     * window the size of the page, transparent, with the platform's own gear and arrows
     * sitting in the corners of the SCREEN instead of on the picture.
     *
     * Measured off his recording (frames at 3.5 s to 11 s of `InShot_20260928_224234441`,
     * 584x1280 letterboxed): the rectangle the platform drew its menu on runs from x=22 to
     * past the right edge and from y=119 to y=1215 — about 1100x2050 device px of a
     * 1080x2400 panel, while the picture itself sits some 1400 px lower. A real floating
     * window on that phone is 598x299 px (his own working window over the launcher, and
     * the emulator's 228x114 dp).
     *
     * So the app can tell the two apart, and this is the test: a floating window is a small
     * share of the screen. Anything wider than 60% of the screen or taller than 45% of it
     * is the page, not a window — the platform has not really shrunk the app — and the app
     * stops relying on it and draws its own window instead (see [WatchWindowActivity]).
     *
     * Deliberately generous: a tablet's window, a resized window and a portrait short's
     * window all pass. Only "the platform gave us the whole page" fails.
     */
    fun plausibleWindow(
        widthDp: Int,
        heightDp: Int,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Boolean {
        if (widthDp <= 0 || heightDp <= 0) return false
        if (screenWidthDp <= 0 || screenHeightDp <= 0) return true   // nothing to compare with
        if (widthDp < 80 || heightDp < 40) return false              // too small to be a window
        if (widthDp > screenWidthDp * 0.60f) return false
        if (heightDp > screenHeightDp * 0.45f) return false
        return true
    }

    fun windowSizeDp(videoAspect: Float, screenWidthDp: Int, screenHeightDp: Int): Pair<Float, Float> {
        val shape = windowAspect(videoAspect)
        val known = Settings.pipWindowWidthDp to Settings.pipWindowHeightDp
        val trusted = plausibleWindow(known.first, known.second, screenWidthDp, screenHeightDp)
        val area = if (trusted) {
            // Re-shaped for this film, keeping the platform's own area for this phone.
            known.first.toFloat() * known.second.toFloat()
        } else {
            // Either nothing has been seen yet, or what was written down is the whole page
            // and must not be believed (see [plausibleWindow]).
            screenWidthDp.toFloat() * screenHeightDp.toFloat() * 0.0775f
        }
        val w = kotlin.math.sqrt(area * shape)
        return clampToScreen(w, w / shape, screenWidthDp, screenHeightDp)
    }

    /**
     * A drawn window may never be so large that the page behind it cannot be used.
     *
     * The owner's *“App এর ভিতরের PIP অবস্থায় App এর অন্য কোথাও কাজই করে না”*: a window that
     * covers the page takes every tap with it. Whatever the arithmetic above produces, the
     * window stays inside 60% of the screen's width and 45% of its height, at its shape.
     */
    fun clampToScreen(
        wDp: Float,
        hDp: Float,
        screenWidthDp: Int,
        screenHeightDp: Int,
    ): Pair<Float, Float> {
        if (screenWidthDp <= 0 || screenHeightDp <= 0 || wDp <= 0f || hDp <= 0f) return wDp to hDp
        val maxW = screenWidthDp * 0.60f
        val maxH = screenHeightDp * 0.45f
        val k = minOf(1f, maxW / wDp, maxH / hDp)
        return (wDp * k) to (hDp * k)
    }

    fun windowAspect(videoAspect: Float): Float =
        (videoAspect.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)).coerceIn(0.5f, 2.0f)

    /**
     * The picture's own rectangle inside a box of any shape — the one rule
     * [dev.sourovstore.moviehouse.ui.player.FittedPicture] draws by, as a number the
     * layout can use: match the side that runs out first, leave black on the other two.
     */
    fun fitInside(boxW: Float, boxH: Float, videoAspect: Float): Pair<Float, Float> {
        if (boxW <= 0f || boxH <= 0f) return boxW to boxH
        val a = videoAspect.takeIf { it.isFinite() && it > 0.05f } ?: (16f / 9f)
        val boxAspect = boxW / boxH
        return if (a >= boxAspect) boxW to (boxW / a) else (boxH * a) to boxH
    }

    private fun action(context: Context, what: String, iconRes: Int, title: String): RemoteAction {
        val intent = Intent(ACTION).setPackage(context.packageName).putExtra(EXTRA, what)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getBroadcast(context, what.hashCode(), intent, flags)
        return RemoteAction(Icon.createWithResource(context, iconRes), title, title, pending)
    }

    private fun params(context: Context, aspect: Float, playing: Boolean): PictureInPictureParams {
        val num = (windowAspect(aspect) * 1000f).toInt().coerceAtLeast(1)
        val builder = PictureInPictureParams.Builder().setAspectRatio(Rational(num, 1000))
        // The window grows out of the picture, not out of the page. See [sourceRect].
        usableSourceRect(sourceRect)?.let { rect ->
            runCatching { builder.setSourceRectHint(hintAtAspect(rect, windowAspect(aspect))) }
        }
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

    /**
     * Keep the middle button honest while the window is open.
     *
     * Handed to the activity that IS the window ([owner]) — see the note there. Anyone
     * else asking is ignored rather than quietly writing params onto a window that is not
     * on screen.
     */
    fun update(aspect: Float, playing: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !active) return
        val a = owner ?: return
        if (a.isFinishing || a.isDestroyed) return
        runCatching { a.setPictureInPictureParams(params(a, aspect, playing)) }
    }

    /** The window's buttons arriving back from the platform. */
    fun receiver(): BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val what = intent?.getStringExtra(EXTRA)
            // Debug builds only (Perf): whether a button on the window reached the app at
            // all is the difference between the two halves of the 2026-09-28 fix, and it
            // should never again be a guess.
            dev.sourovstore.moviehouse.data.Perf.mark(
                "pip.action $what playing=${Frontmost.playing} active=$active"
            )
            when (what) {
                BACK -> Frontmost.nudge(-10_000L)
                TOGGLE -> Frontmost.playPause()
                FORWARD -> Frontmost.nudge(10_000L)
            }
        }
    }

    fun filter(): IntentFilter = IntentFilter(ACTION)
}
