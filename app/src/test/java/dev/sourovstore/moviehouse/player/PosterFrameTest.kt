package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.common.PosterFrame
import dev.sourovstore.moviehouse.ui.common.fittedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NO SHELF POSTER IS EVER CUT
 * =============================================================================
 * THE OWNER, 2026-09-20: *“আমাদের পোস্টারও কেটে যাচ্ছে”* — and it was: our card was drawn at
 * 2:3 (0.667) while their covers measure 0.667, 0.75, 0.80 and 0.864, so an 0.80 cover lost
 * 8.3% of its width on each side. Their own card slot, measured off his screenshots at
 * 720x1560, is 205 x 281 px = 102.5 x 140.5 dp (AR 0.730).
 *
 * The card now takes their shape and fits the artwork whole inside it, so this test walks
 * every cover shape their catalogue publishes and asserts the fitted rectangle stays inside
 * the card — no edge, and therefore no artwork, off the card on either side.
 */
class PosterFrameTest {

    @Test
    fun `the card is the shape their own card is`() {
        assertEquals(102.5f, PosterFrame.W_DP, 0.01f)
        assertEquals(140.5f, PosterFrame.H_DP, 0.01f)
        assertEquals(0.7295f, PosterFrame.AR, 0.001f)
    }

    @Test
    fun `every cover shape in their catalogue fits inside the card whole`() {
        // The four shapes measured across twelve declared covers (2026-09-20).
        for (cover in PosterFrame.COVER_AR) {
            val r = fittedRect(cover, PosterFrame.AR)
            val (l, t, rt, b) = listOf(r[0], r[1], r[2], r[3])
            assertTrue("cover $cover: left edge off the card ($l)", l >= -0.0001f)
            assertTrue("cover $cover: top edge off the card ($t)", t >= -0.0001f)
            assertTrue("cover $cover: right edge off the card ($rt)", rt <= 1.0001f)
            assertTrue("cover $cover: bottom edge off the card ($b)", b <= 1.0001f)
            // Whole artwork: the rectangle is as wide as the card when the cover is wider
            // than the slot, and shorter than it otherwise — never a crop either way.
            // The rectangle is in the CARD's coordinates, so the cover's own shape is the
            // rectangle's width in card pixels over its height in card pixels:
            // (w * W) / (h * H) = w * AR / h.
            val w = rt - l
            val h = b - t
            assertEquals("cover $cover keeps its own shape", cover, w * PosterFrame.AR / h, 0.002f)
        }
    }

    @Test
    fun `a taller cover than the card is fitted, not trimmed`() {
        // 0.667 is taller than the 0.7295 card: it must be scaled down to fit the height,
        // leaving the card's own blurred fill at the sides rather than cutting the poster.
        val r = fittedRect(0.667f, PosterFrame.AR)
        assertEquals(0f, r[1], 0.001f)          // touches the top of the card
        assertEquals(1f, r[3], 0.001f)          // and the bottom of it
        assertTrue(r[0] > 0f && r[2] < 1f)      // and is narrower than the card, uncut
        // The whole cover is present: the rectangle's own shape is the cover's.
        val w = r[2] - r[0]
        val h = r[3] - r[1]
        assertEquals(0.667f, w * PosterFrame.AR / h, 0.002f)
    }
}
