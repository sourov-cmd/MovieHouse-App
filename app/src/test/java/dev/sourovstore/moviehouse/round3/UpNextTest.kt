package dev.sourovstore.moviehouse.round3

import dev.sourovstore.moviehouse.ui.player.MediaNav
import dev.sourovstore.moviehouse.ui.player.PictureFit
import dev.sourovstore.moviehouse.ui.player.UpNext
import dev.sourovstore.moviehouse.ui.player.fitLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Up next: when the card shows, what it offers, and the picture-fit names. */
class UpNextTest {
    @Test fun `card shows only in the last ten seconds of a real episode`() {
        // Ten seconds, not fifteen: the owner's word in the 2026-12-02 design round.
        val d = 45 * 60_000L
        assertFalse(UpNext.due(d - 11_000, d))
        assertTrue(UpNext.due(d - 10_000, d))
        assertTrue(UpNext.due(d - 1, d))
        assertFalse("a trailer never gets one", UpNext.due(50_000, 60_000))
        assertFalse("nothing before the first frame", UpNext.due(0, d))
        assertEquals(10, UpNext.secondsLeft(d - 15_000, d))
        assertEquals(8, UpNext.secondsLeft(d - 7_200, d))
        assertEquals(0, UpNext.secondsLeft(d, d))
    }

    @Test fun `next episode, then next season, then nothing`() {
        val all = mapOf(1 to 7, 2 to 8, 3 to 0)
        assertEquals(1 to 3, MediaNav.nextOf(1, 2, 7, all))
        assertEquals(2 to 1, MediaNav.nextOf(1, 7, 7, all))
        assertNull("season 3 has no episodes yet", MediaNav.nextOf(2, 8, 8, all))
        assertNull(MediaNav.nextOf(1, 7, 7, emptyMap()))
        assertEquals("Next episode" to "S1 E3", UpNext.label(1, 1, 3))
        assertEquals("Next season" to "S2 E1", UpNext.label(1, 2, 1))
    }

    @Test fun `a broken last segment is the end, a broken middle is not`() {
        val d = 3_400_000L
        assertTrue(UpNext.isTailError(2000, 3_393_137, d))
        assertFalse(UpNext.isTailError(2000, 1_000_000, d))
        assertFalse("decoder errors are not IO", UpNext.isTailError(4003, 3_393_137, d))
    }

    @Test fun `three fit modes, three different pictures`() {
        assertEquals("Fit", fitLabel(PictureFit.FIT).first)
        assertEquals("Fill", fitLabel(PictureFit.ZOOM).first)
        assertEquals("Stretch", fitLabel(PictureFit.CROP).first)
    }
}
