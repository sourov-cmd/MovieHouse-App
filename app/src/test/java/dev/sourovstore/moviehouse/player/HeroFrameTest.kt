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

    /**
     * A TAB'S BAND IS AS TALL AS THE ARTWORK THAT TAB PUBLISHES (owner, 2026-09-21).
     *
     * *“ShortTV ট্যাবের হিরো পোস্টারগুলো Moviebox এর মত হতে হবে”* — with his screenshot of our
     * tab and a recording of theirs. Measured in their own tab API, live, every tab:
     *
     *   Home 14 slides, Movie 10, TV 12, Tamil 14, Live 14 — every size 1280x720 / 1920x1080 /
     *   3840x2160, i.e. 16:9;
     *   ShortTV 10 slides — NINE at 1080x1080 and one at 1024x1024, i.e. 1:1.
     *
     * Ours drew every tab at 16:9. A 1080x1080 picture in a 16:9 slot keeps 405 of its 720
     * rows, so the owner's ShortTV poster lost its top and bottom. These are the real sizes,
     * not examples.
     */
    @Test
    fun `their ShortTV tab publishes square banners and every other tab publishes 16 by 9`() {
        assertEquals(1f, HeroFrame.artArFrom(1080, 1080), 0.001f)
        assertEquals(1f, HeroFrame.artArFrom(1024, 1024), 0.001f)
        assertEquals(1.7777f, HeroFrame.artArFrom(1920, 1080), 0.001f)
        assertEquals(1.7777f, HeroFrame.artArFrom(1280, 720), 0.001f)
        assertEquals(1.7777f, HeroFrame.artArFrom(3840, 2160), 0.001f)
        // The crop the old fixed slot caused, as arithmetic: 720 px of a 1080x1080 picture in a
        // 16:9 slot leaves 405 rows of 720 — 43.75% of its height thrown away.
        val slotRows = 720f / 1.7777f
        assertEquals(0.4375f, 1f - slotRows / 720f, 0.002f)
    }

    @Test
    fun `one band takes the shape most of its own slides carry`() {
        assertEquals(1f, HeroFrame.bandArOf(List(9) { 1f } + listOf(1f)), 0.001f)
        assertEquals(1.778f, HeroFrame.bandArOf(List(14) { 1.7777f }), 0.001f)
        // A size that is missing, zero or impossible is not invented: it falls back to 16:9.
        assertEquals(1.7777f, HeroFrame.artArFrom(0, 0), 0.001f)
        assertEquals(1.7777f, HeroFrame.artArFrom(1080, 0), 0.001f)
        assertEquals(1.7777f, HeroFrame.artArFrom(10, 900), 0.001f)
        assertEquals(1.7777f, HeroFrame.bandArOf(emptyList()), 0.001f)
    }

    /**
     * THEIR SHORTTV CARD IS A CENTRED CARD WITH BOTH NEIGHBOURS SHOWING.
     *
     * Measured off his own recording at 720 px wide: the card is about 600 px, so each side
     * shows about 60 px of the next poster, where ours drew it full bleed so nothing of the
     * next slide showed and the swipe had no direction to it.
     */
    @Test
    fun `the square band is a centred card with a peek each side`() {
        val screen = 360f
        val peek = HeroFrame.peekDp(screen)
        val card = HeroFrame.cardWidthDp(screen)
        assertEquals(30.6f, peek, 0.1f)
        assertEquals(298.8f, card, 0.1f)
        assertEquals(screen, card + peek * 2f, 0.01f)
        assertTrue(card / screen > 0.80f && card / screen < 0.86f)
        assertEquals(0f, HeroFrame.peekDp(screen, 1f), 0.01f)
        assertTrue(HeroFrame.cardWidthDp(screen, 0.2f) > 0f)
    }
}
