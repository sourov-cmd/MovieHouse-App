package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A kept download poster is never decoded at master size.
 *
 * Crash rows on 1.2.71 (one Infinix X670, eight times): "Canvas: trying to
 * draw too large(105823200bytes) bitmap" — a 6299x4200 master decoded whole
 * and drawn into a small shelf row. These tests hold the shrink rule that
 * keeps every decoded side at or under the cap, whatever was kept.
 */
class PosterStoreDecodeTest {

    @Test
    fun `the crash master shrinks under the cap`() {
        val sample = PosterStore.sampleSize(6299, 4200)
        assertEquals(8, sample)
        assertTrue(6299 / sample <= PosterStore.MAX_DECODE_SIDE)
        assertTrue(4200 / sample <= PosterStore.MAX_DECODE_SIDE)
        // The decoded picture is a few megabytes, never the 105 MB that died.
        val bytes = (6299 / sample).toLong() * (4200 / sample) * 4
        assertTrue(bytes < 4L * 1024 * 1024)
    }

    @Test
    fun `ordinary posters keep their pixels`() {
        assertEquals(1, PosterStore.sampleSize(324, 480))
        assertEquals(1, PosterStore.sampleSize(1080, 720))
        assertEquals(2, PosterStore.sampleSize(1080, 1609))
    }

    @Test
    fun `broken sizes never loop or shrink`() {
        assertEquals(1, PosterStore.sampleSize(0, 0))
        assertEquals(1, PosterStore.sampleSize(-5, -9))
    }
}
