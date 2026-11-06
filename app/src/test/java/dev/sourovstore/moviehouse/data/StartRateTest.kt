package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartRateTest {
    private val now = 1_800_000_000_000L

    @Test fun nothingMeasuredKeepsTheOldGuess() {
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(0, 0, now))
    }

    @Test fun aSlowLineOpensBelowThe1080Rung() {
        val e = StartRate.initialEstimate(1_000_000, now - 3_600_000, now)
        assertEquals(1_000_000L, e)
        // the selector uses 75% of the estimate; 1080 needs about 1.6 Mbit/s
        assertTrue(e * 0.75 < 1_600_000)
    }

    @Test fun aFastLineStillOpensOnTop() {
        assertTrue(StartRate.initialEstimate(6_000_000, now - 60_000, now) * 0.75 > 1_600_000)
    }

    @Test fun oldOrSillyNumbersAreNotTrusted() {
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(900_000, now - 4L * 86_400_000, now))
        assertEquals(StartRate.MIN_BPS, StartRate.initialEstimate(10_000, now - 1000, now))
        assertEquals(StartRate.MAX_BPS, StartRate.initialEstimate(90_000_000, now - 1000, now))
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(1_000_000, now + 99_000, now))
    }

    @Test fun aLinkRateSeedsTheFirstGuessAtHalfItsFace() {
        // Nothing measured yet: half the advertised rate, inside the usual clamps -
        // a slow 3G profile seeds below the 1080 rung, a fast Wi-Fi link at the cap.
        assertEquals(1_500_000L, StartRate.initialEstimate(0, 0, now, linkBps = 3_000_000))
        assertTrue(StartRate.initialEstimate(0, 0, now, linkBps = 3_000_000) * 0.75 < 1_600_000)
        assertEquals(StartRate.MAX_BPS, StartRate.initialEstimate(0, 0, now, linkBps = 866_000_000))
        assertEquals(StartRate.MIN_BPS, StartRate.initialEstimate(0, 0, now, linkBps = 700_000))
        assertEquals(StartRate.DEFAULT_BPS, StartRate.initialEstimate(0, 0, now, linkBps = 0))
    }

    @Test fun aRealMeasurementBeatsTheLinkRate() {
        assertEquals(900_000L, StartRate.initialEstimate(900_000, now - 60_000, now, linkBps = 866_000_000))
        // ...but a stale one does not: the link takes over again.
        assertEquals(5_000_000L, StartRate.initialEstimate(900_000, now - 4L * 86_400_000, now, linkBps = 10_000_000))
    }

    @Test fun theUntouchedGuessIsNotSaved() {
        assertFalse(StartRate.worthSaving(2_500_000, 2_500_000))
        assertTrue(StartRate.worthSaving(1_200_000, 2_500_000))
    }
}
