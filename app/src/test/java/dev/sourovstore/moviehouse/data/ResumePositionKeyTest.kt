package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Why a title nobody had watched used to start in the middle.
 *
 * Reported by the owner on 2026-09-12. A title that exists only in the extra catalogue has
 * no TMDB id, so the app gives it a local one, and up to 1.1.8 that number came from the
 * shelf and the page the card had arrived on. Two different films therefore shared a number
 * on two different days, and the resume position saved against the first was handed to the
 * second: press Play on something new and it opens forty minutes in.
 *
 * The fix is in two places and this test guards both: the local id is now derived from the
 * subject id itself, so it is the same tomorrow, and the position is keyed on the subject id
 * rather than on the number, so even a hash collision cannot move a position between titles.
 */
class ResumePositionKeyTest {

    @Test
    fun twoTitlesSharingALocalIdDoNotShareAPosition() {
        val a = Settings.progressKey("movie", -2_000_040, null, null, "2237794012843369344")
        val b = Settings.progressKey("movie", -2_000_040, null, null, "2261339428897654528")
        assertNotEquals(a, b)
    }

    @Test
    fun ourOwnTitlesKeepExactlyTheKeyTheyAlwaysHad() {
        // A TMDB title must keep reading the position it saved in earlier versions.
        assertEquals("pos_movie_27205", Settings.progressKey("movie", 27205, null, null))
        assertEquals("pos_tv_1399_s2e5", Settings.progressKey("tv", 1399, 2, 5))
    }

    @Test
    fun anEpisodeOfTheirSeriesIsItsOwnKey() {
        assertEquals(
            "pos_tv_mb2261339428897654528_s1e2",
            Settings.progressKey("tv", -5, 1, 2, "2261339428897654528")
        )
    }

    @Test
    fun oneSubjectAlwaysProducesOneKey() {
        assertEquals(
            Settings.progressKey("movie", -1, null, null, "555"),
            Settings.progressKey("movie", -999_999, null, null, "555"),
        )
    }
}
