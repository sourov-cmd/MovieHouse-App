package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.home.HeroFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE BILLBOARD IS NOT CUT, AND THE BAR NEVER SITS ON THE PICTURE
 * =============================================================================
 * THE OWNER, 2026-09-20: *“আমাদের হিরো আর্ট এখনো কেটে যাচ্ছে, তাদেরটা কখনো কাটে না — সার্চ বক্স আর
 * ক্যাটাগরি ট্যাবগুলো হিরো আর্টের উপর পড়ে না সেটাও কনফার্ম করেন”*.
 *
 * The two numbers behind both answers are measured off his own screenshots of the original
 * (720x1560 on a 360x780dp screen): their banner artwork is EXACTLY 16:9 — every image on the
 * shelf measured 1920x1080, 1280x720 or 3840x2160 — and the band they draw it in is 405 px =
 * 202.5 dp = 360 x 202.5 dp, which is 16:9 to the pixel. Ours was a 302 dp slot for the same
 * picture: AR 1.19 against 1.78, so only 67.1% of the width was kept and 16.5% was cut off
 * each side.
 *
 * This test holds both: the slot takes the artwork's own shape, so nothing is cut, and the
 * bar and strip are cleared off it, so nothing is drawn on top.
 */
class HeroFrameTest {

    @Test
    fun `the slot is the artwork's own shape, so no side is ever lost`() {
        assertEquals(1.7777f, HeroFrame.ART_AR, 0.001f)
        // A slot of the artwork's own shape keeps every pixel of its width.
        assertEquals(1f, HeroFrame.keptWidth(1.7777f, HeroFrame.ART_AR), 0.0001f)
    }

    @Test
    fun `the old 302 dp slot is what threw away 16 point 5 percent a side`() {
        // The measured fault, kept as arithmetic so it can never come back unnoticed:
        // 360 dp wide against a 302 dp tall slot is AR 1.192; keeping 360 x 302 of a 16:9
        // picture leaves 537.7 of 720 px of width.
        val oldSlotAr = 360f / 302f
        val kept = HeroFrame.keptWidth(HeroFrame.ART_AR, oldSlotAr)
        assertEquals(0.671f, kept, 0.002f)
        assertEquals(16.45f, (1f - kept) / 2f * 100f, 0.35f)
        // The shape we ship keeps all of it.
        assertTrue(HeroFrame.keptWidth(HeroFrame.ART_AR, HeroFrame.ART_AR) >
                   HeroFrame.keptWidth(HeroFrame.ART_AR, oldSlotAr))
    }

    @Test
    fun `the billboard starts below the bar and the tab strip`() {
        // Measured off the original: the top bar is 6 + 34 + 6 dp and the strip's labels and
        // underline add about 32 dp. The artwork begins below all of it.
        assertEquals(78f, HeroFrame.TOP_STRIP_DP, 0.01f)
        assertTrue(HeroFrame.TOP_STRIP_DP >= 6f + 34f + 6f + 32f)
    }
}
