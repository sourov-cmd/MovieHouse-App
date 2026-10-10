package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.startPosition
import org.junit.Assert.assertEquals
import org.junit.Test

/** A fresh start begins past the uploader's spoken advert; a resume, an unranged copy or a bad value never do. */
class StartPositionTest {
    @Test fun freshStartSkipsTheSpokenAdvert() = assertEquals(3570L, startPosition(0L, 3570L, "media"))
    @Test fun aResumeAlwaysWins() = assertEquals(600_000L, startPosition(600_000L, 3570L, "media"))
    @Test fun aFewSecondsWatchedIsAFreshStart() = assertEquals(3570L, startPosition(2000L, 3570L, "media"))
    @Test fun noAdvertStartsAtZero() = assertEquals(0L, startPosition(0L, 0L, "media"))
    @Test fun anUnrangedCopyIsNeverSeeked() = assertEquals(0L, startPosition(0L, 3570L, "no-range"))
    @Test fun anImplausibleValueIsIgnored() = assertEquals(0L, startPosition(0L, 90_000L, "media"))
}
