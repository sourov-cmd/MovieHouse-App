package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroSkipTest {
    private val ep = 45 * 60_000L

    @Test fun onlyInTheOpeningMinutes() {
        assertFalse(IntroSkip.offer("tv", 1_000, ep, false))
        assertTrue(IntroSkip.offer("tv", 30_000, ep, false))
        assertTrue(IntroSkip.offer("tv", 4 * 60_000L, ep, false))
        assertFalse(IntroSkip.offer("tv", 6 * 60_000L, ep, false))
        assertFalse(IntroSkip.offer("movie", 4 * 60_000L, 2 * 3600_000L, false))
        assertFalse(IntroSkip.offer("tv", 30_000, ep, true))
        assertFalse(IntroSkip.offer("movie", 30_000, 3 * 60_000L, false))
    }

    @Test fun jumpsTypicalThenLearned() {
        assertEquals(30_000L + 85_000L, IntroSkip.target("tv", 30_000, 0, ep))
        assertEquals(30_000L + 60_000L, IntroSkip.target("movie", 30_000, 0, ep))
        // a taught show: the press lands ON the intro's end, from wherever it is pressed
        assertEquals(52_000L, IntroSkip.target("tv", 30_000, 52_000, ep))
        assertEquals(52_000L, IntroSkip.target("tv", 10_000, 52_000, ep))
        // a learned end already behind the viewer is no target at all: the typical jump
        assertEquals(60_000L + 85_000L, IntroSkip.target("tv", 60_000, 52_000, ep))
        // never past the end
        assertEquals(ep - 5_000L, IntroSkip.target("tv", ep - 20_000L, 0, ep))
    }

    @Test fun taughtShowOffersOnlyUntilItsIntroEnds() {
        assertTrue(IntroSkip.offer("tv", 60_000, ep, false, 90_000))
        assertFalse(IntroSkip.offer("tv", 120_000, ep, false, 90_000))
    }

    @Test fun learnsOnlyFromARealCorrection() {
        // normal playback: no correction
        assertNull(IntroSkip.correction(30_000, 116_000, 117_000))
        // went back 30 s after the jump: settled at 87 s, the intro's end itself
        assertEquals(87_000L, IntroSkip.correction(30_000, 117_000, 87_000))
        // a silly correction is ignored
        assertNull(IntroSkip.correction(30_000, 117_000, 35_000))
        assertNull(IntroSkip.correction(30_000, 117_000, 40 * 60_000L))
    }

    @Test fun learnerWaitsForTheSettle() {
        // pressed at 30 s, the jump landed at 115 s (30 + 85)
        val l = IntroSkip.IntroLearner(30_000, 115_000)
        // one calm second of ordinary playback: nothing to learn
        assertNull(l.sample(116_000))
        // the viewer drags back; the first deviating sample is mid-drag (95 s)...
        assertNull(l.sample(95_000))
        // ...and lets go at 87 s: another deviation, the real landing
        assertNull(l.sample(87_000))
        // one calm second is not a settle yet
        assertNull(l.sample(88_000))
        // two calm seconds: the settle is believed — 87 s, where they let go
        assertEquals(87_000L, l.sample(89_000))
    }

    @Test fun learnerSeesAnImmediateCorrection() {
        val l = IntroSkip.IntroLearner(30_000, 115_000)
        // corrected within the very first second — the old watcher, starting
        // 600 ms late with the landing already past, never saw this at all
        assertNull(l.sample(100_000))
        assertNull(l.sample(101_000))
        assertEquals(100_000L, l.sample(102_000))
    }

    @Test fun learnerIgnoresOrdinaryPlaybackAndSillyLandings() {
        val l = IntroSkip.IntroLearner(30_000, 115_000)
        repeat(5) { i -> assertNull(l.sample(116_000L + i * 1000)) }
        val m = IntroSkip.IntroLearner(30_000, 115_000)
        // a landing 5 s after the press is inside the minimum: not an intro end
        assertNull(m.sample(35_000))
        assertNull(m.sample(36_000))
        assertNull(m.sample(37_000))
    }

    @Test fun keys() {
        assertEquals("mb:9", IntroSkip.showKey("tv", -3, "9"))
        assertEquals("tv:7", IntroSkip.showKey("tv", 7, null))
    }
}
