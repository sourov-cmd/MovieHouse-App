package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.Pip
import dev.sourovstore.moviehouse.ui.player.WatchWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A WINDOW IS A WINDOW, NOT THE WHOLE PAGE — THE OWNER'S RECORDING OF 2026-09-28
 * =============================================================================
 * *“App এর ভিতরের PIP অবস্থায় App এর অন্য কোথাও কাজই করে না … আর যখন তখন আবার কোনো ভিডিও থেকে
 * Back করলে একটা পূর্ণ পেজের মতো PIP আসে App এর ভিতর (এক্ষেত্রে বাকি ভিডিও অংশটা বাদে অংশ সচ্ছ
 * দেখায়) আর এক্ষেত্রে আবার PIP এর অপশনগুলো ভিডিওটাতে না থেকে অন্য জায়গায় থাকে”*
 *
 * Measured off that recording (`InShot_20260928_224234441.mp4`, 584x1280 for a 1080x2400
 * panel, so x1.849): between 3.5 s and 11 s the rectangle the platform drew its menu on
 * ran from x=22 to past the right edge and from y=119 to y=1215 — about 1100x2050 device
 * px — while the picture itself was some 1400 px below it. His working window, over the
 * launcher in the same recording, is 598x299 px.
 *
 * Everything in here is the arithmetic that keeps that from being shown to a viewer again:
 * what may be believed to be a window, how large the drawn window may become, where its
 * controls sit, and the two flags that used to be able to stick and then silenced the
 * floating window for the rest of the session.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WindowNotThePageTest {

    private val screenW = 411      // his panel, 1080x2400 at 2.625x
    private val screenH = 914

    @Test
    fun `the platform's own window is believed`() {
        // The lab's Android 14 window, from the app's own trace: window.pip 228x114dp.
        assertTrue(Pip.plausibleWindow(228, 114, screenW, screenH))
        // A portrait short's window, and a large tablet-ish one, are windows too.
        assertTrue(Pip.plausibleWindow(140, 250, screenW, screenH))
        assertTrue(Pip.plausibleWindow(240, 400, screenW, screenH))
    }

    @Test
    fun `the whole page is never believed to be a window`() {
        // What his phone produced: the window IS the page.
        assertFalse(Pip.plausibleWindow(screenW, screenH, screenW, screenH))
        // Nearly the page, either way round.
        assertFalse(Pip.plausibleWindow(411, 231, screenW, screenH))   // full width
        assertFalse(Pip.plausibleWindow(300, 700, screenW, screenH))   // full height
        // Nonsense from a callback that arrived too early.
        assertFalse(Pip.plausibleWindow(0, 0, screenW, screenH))
        assertFalse(Pip.plausibleWindow(-1, 114, screenW, screenH))
        assertFalse(Pip.plausibleWindow(20, 10, screenW, screenH))
    }

    /**
     * The size written down from a bad callback must not come back as a window the app
     * draws itself — which is how a full-page window ends up covering the viewer's page
     * and taking every tap with it.
     */
    @Test
    fun `a remembered size as big as the page is ignored`() {
        val film = 2542f / 1080f
        val honest = Pip.windowSizeDp(film, screenW, screenH)
        assertTrue("a window is a small share of the screen", honest.first < screenW * 0.6f)
        assertTrue(honest.second < screenH * 0.45f)

        // Whatever arithmetic is fed in, the result stays inside the guard rails.
        val clamped = Pip.clampToScreen(867f, 433f, screenW, screenH)
        assertTrue(clamped.first <= screenW * 0.60f + 0.01f)
        assertTrue(clamped.second <= screenH * 0.45f + 0.01f)
        // And it is the same window, re-scaled, not a different shape.
        assertEquals(867f / 433f, clamped.first / clamped.second, 0.001f)
    }

    /**
     * THE CONTROLS SIT ON THE PICTURE.
     * A 2.35:1 film inside a 2.0:1 window has black above and below it; controls laid out
     * on the window's corners then sit on the black, not on the film — his
     * *“অপশনগুলো ভিডিওটাতে না থেকে অন্য জায়গায় থাকে”*.
     */
    @Test
    fun `the picture rectangle inside the window is the film's own shape`() {
        val (w, h) = Pip.fitInside(240f, 120f, 2542f / 1080f)
        assertEquals(240f, w, 0.01f)                 // the width runs out first
        assertEquals(240f / (2542f / 1080f), h, 0.01f)
        assertTrue("the picture is shorter than the window", h < 120f)

        // A portrait short in a landscape box: the height runs out first.
        val (w2, h2) = Pip.fitInside(240f, 120f, 9f / 16f)
        assertEquals(120f, h2, 0.01f)
        assertEquals(120f * 9f / 16f, w2, 0.01f)
    }

    /**
     * A HAND-OVER THAT NEVER FINISHED MAY NOT SILENCE THE WINDOW FOREVER.
     *
     * `handingOff` stops Home from asking for a second window while one is on its way. Left
     * standing — the window's activity killed, the platform refusing after the flag went up
     * — it used to mean Home never floated anything again:
     * *“ফোনের Home বাটনে ক্লিক করে বের হলেও দেখি PIP টা আসে না”*.
     */
    @Test
    fun `a hand-over expires`() {
        val t0 = 1_000_000L
        assertFalse("nothing is being handed over", WatchWindow.handoverRunning(false, 0L, t0))
        assertTrue("just raised", WatchWindow.handoverRunning(true, t0, t0 + 50))
        assertTrue("still plausible", WatchWindow.handoverRunning(true, t0, t0 + 3_000))
        assertFalse(
            "four seconds is not a hand-over any more",
            WatchWindow.handoverRunning(true, t0, t0 + WatchWindow.HANDOFF_GRACE_MS + 1),
        )
        assertFalse("raised but never timed", WatchWindow.handoverRunning(true, 0L, t0))
    }

    /** No holder, no window: `Pip.active` on its own may not answer the question. */
    @Test
    fun `a window nobody holds is not up`() {
        Pip.active = true
        assertFalse("nobody claimed it", Pip.windowUp)
        assertFalse("and the flag is lowered again", Pip.active)
    }
}
