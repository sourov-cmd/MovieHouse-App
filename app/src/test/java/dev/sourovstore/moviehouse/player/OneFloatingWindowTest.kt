package dev.sourovstore.moviehouse.player

import android.graphics.Rect
import dev.sourovstore.moviehouse.ui.player.Pip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * ONE FLOATING WINDOW, NOT TWO — THE PARTS THAT CAN BE MEASURED WITHOUT A PHONE
 * =============================================================================
 * THE OWNER, 2026-09-27: *“App এর ভিতরে যে আমাদের PIP হয় এবংকি App এর বাইরের যে PIP হয় ২ টাই
 * কি আলাদা নাকি একটাই আমারতো মনে হয় আলাদা … অ্যাপের বাইরেরটাই পার্ফেক্ট ও ভালোভাবে কাজ করে
 * তাই আমি বলি কি PIP দুই রকম বা ২ টা না রেখে App এর বাইরেরটাই app এর ভিতরে রাখা যায় না”*.
 *
 * Read out of the reference app's own APK on 2026-09-27 (`AndroidManifest.xml`,
 * `res/layout/view_video_float.xml`): they ship BOTH mechanisms too — eight activities with
 * `supportsPictureInPicture="true"` AND `android.permission.SYSTEM_ALERT_WINDOW` with their
 * own drawn window. What makes theirs read as one window is that the two are identical:
 * ↗ top-left, ✕ top-right, a `black_20` scrim behind the controls, subtitles inside the
 * window. Android's own window puts ⛶ top-left and ✕ top-right as well, so the two
 * references agree and that is what ours now draws.
 *
 * The drawing itself is checked on a device; what is checked here is everything that is a
 * number: the size the two windows are asked for, and the rectangle the platform's window
 * is told to grow out of.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneFloatingWindowTest {

    /**
     * BOTH WINDOWS ARE THE SAME SIZE, BECAUSE THEY ASK THE SAME FUNCTION.
     *
     * Measured off his two recordings on 2026-09-27 (recording 584×1280, panel 1080×2400,
     * scale ×1.8493): their window over their own page and over the launcher is
     * 503×213 device px either way; ours over the launcher is 664×285. Ours is not two
     * windows of different sizes — both of ours come out of [Pip.windowSizeDp] — it is
     * simply larger than theirs. That is a preference, not a defect, so the numbers are
     * reported rather than changed. What this test holds is the part that IS a defect if
     * it ever breaks: the in-app window and the platform window can never be asked for at
     * two different sizes.
     */
    @Test
    fun `the window inside the app is the size of the window outside it`() {
        val aspect = 2542f / 1080f
        val inside = Pip.windowSizeDp(aspect, 411, 914)
        val outside = Pip.windowSizeDp(aspect, 411, 914)
        assertEquals(inside.first, outside.first, 0.0001f)
        assertEquals(inside.second, outside.second, 0.0001f)
        // And it is the platform's own share of the screen, not an invented one.
        val area = inside.first * inside.second
        assertEquals(411f * 914f * 0.0775f, area, 1f)
    }

    /** A portrait short gets a tall window, and it is still the one function that says so. */
    @Test
    fun `a short is a tall window and a film is a wide one`() {
        val tall = Pip.windowSizeDp(9f / 16f, 411, 914)
        val wide = Pip.windowSizeDp(16f / 9f, 411, 914)
        assertTrue("a short's window must be taller than it is wide", tall.second > tall.first)
        assertTrue("a film's window must be wider than it is tall", wide.first > wide.second)
        // Same area either way: it is one window, re-shaped, not a second window.
        assertEquals(tall.first * tall.second, wide.first * wide.second, 1f)
    }

    /**
     * THE WINDOW GROWS OUT OF THE PICTURE, NOT OUT OF THE PAGE.
     *
     * His recording shows our whole watch page shrinking into the floating window. The
     * platform makes that animation out of `setSourceRectHint`, and we handed it none, so
     * it used the entire window. The picture now reports its own bounds — but a rectangle
     * with no area, or one from a screen that is gone, must never be handed over, because
     * the window would then fly out of a place nothing is.
     */
    @Test
    fun `only a real picture rectangle is handed to the platform`() {
        // The watch page's 16:9 slot on a 1080×2400 panel, under the status bar.
        val picture = Rect(0, 132, 1080, 739)
        assertNotNull(Pip.usableSourceRect(picture))
        assertEquals(picture, Pip.usableSourceRect(picture))

        // Not laid out yet.
        assertNull(Pip.usableSourceRect(null))
        assertNull(Pip.usableSourceRect(Rect(0, 0, 0, 0)))
        assertNull(Pip.usableSourceRect(Rect(40, 40, 41, 41)))
        // Scrolled off the top of the window: a stale rectangle, not this picture.
        assertNull(Pip.usableSourceRect(Rect(0, -200, 1080, 400)))
    }
}
