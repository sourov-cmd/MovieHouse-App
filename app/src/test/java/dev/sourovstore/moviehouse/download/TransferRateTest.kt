package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Speed, time left and free space: the arithmetic the shelf shows a viewer.
 * =============================================================================
 * The owner's rule is that a number on screen has to be real. These tests hold that line
 * for the three numbers this file produces: they must be absent when they cannot be known,
 * and correct when they can.
 */
class TransferRateTest {

    @Test
    fun `first sample cannot know a speed`() {
        TransferRate.forget("a")
        assertNull(TransferRate.sample("a", 0, 1_000))
    }

    @Test
    fun `speed is the measured byte delta over the measured time`() {
        TransferRate.forget("b")
        TransferRate.sample("b", 0, 0)
        // 2 MB in one second, and the first real sample is taken as it stands.
        val bps = TransferRate.sample("b", 2 * 1024 * 1024, 1_000)!!
        assertEquals(2 * 1024 * 1024.0, bps, 1024.0)
        assertEquals("2.0 MB/s", TransferRate.rateText(bps))
    }

    @Test
    fun `a restarted download does not report a negative speed`() {
        TransferRate.forget("c")
        TransferRate.sample("c", 5_000_000, 0)
        assertNull(TransferRate.sample("c", 0, 1_000))
    }

    @Test
    fun `samples taken too close together do not invent a spike`() {
        TransferRate.forget("d")
        TransferRate.sample("d", 0, 0)
        TransferRate.sample("d", 1024 * 1024, 1_000)
        // 100 ms later: below the gap, so the last measured speed stands unchanged.
        assertEquals("1.0 MB/s", TransferRate.rateText(TransferRate.sample("d", 1024 * 1024, 1_100)))
    }

    @Test
    fun `rate is silent rather than printing nearly nothing`() {
        assertNull(TransferRate.rateText(null))
        assertNull(TransferRate.rateText(400.0))
        assertEquals("500 KB/s", TransferRate.rateText(512_000.0))
    }

    @Test
    fun `time left is the bytes still missing at the speed measured`() {
        val oneMb = 1024 * 1024.0
        assertEquals("about 10 min left", TransferRate.etaText((600 * oneMb).toLong(), oneMb))
        assertEquals("less than a minute left", TransferRate.etaText((30 * oneMb).toLong(), oneMb))
        assertEquals("about 1 h 40 min left", TransferRate.etaText((6000 * oneMb).toLong(), oneMb))
        assertEquals("about 2 h left", TransferRate.etaText((7200 * oneMb).toLong(), oneMb))
    }

    @Test
    fun `no speed and no remainder means no estimate at all`() {
        assertNull(TransferRate.etaText(1_000_000, null))
        assertNull(TransferRate.etaText(0, 1_000_000.0))
    }

    @Test
    fun `space is refused only when it really will not fit`() {
        val gb = 1024L * 1024 * 1024
        assertTrue(TransferRate.fitsOnDisk(1 * gb, 4 * gb))
        assertFalse(TransferRate.fitsOnDisk(4 * gb, 4 * gb))
        // Headroom counts: a 3.9 GB file into 4 GB leaves the phone with nothing.
        assertFalse(TransferRate.fitsOnDisk((3.9 * gb).toLong(), 4 * gb))
        // Unknown size, plenty of room: allowed, because refusing would be a guess.
        assertTrue(TransferRate.fitsOnDisk(null, 4 * gb))
        assertFalse(TransferRate.fitsOnDisk(null, 100L * 1024 * 1024))
        // Unreadable filesystem is never used as a reason to stop a viewer.
        assertTrue(TransferRate.fitsOnDisk(9 * gb, 0))
    }

    @Test
    fun `free space is said the way the rest of the app says sizes`() {
        assertEquals("12.0 GB free", TransferRate.freeText(12L * 1024 * 1024 * 1024))
        assertNull(TransferRate.freeText(0))
    }
}
