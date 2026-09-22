package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE SHEET'S ROWS, MEASURED AGAINST THE REFERENCE APP'S OWN (owner, 2026-09-23)
 * =============================================================================
 * Every string and every number below was read off the two recordings he sent, frame by frame:
 *
 *   Neagley, Hindi dub, 480P (one season)   `E01` · `149.3MB | 57:22`, eight rows
 *   Game of Thrones, Hindi dub, 480P        `S01 E01` · `167.2MB | 01:01:37`, a `Season 01`
 *                                           pill, and a list titled `8 seasons`
 *
 * So these are not chosen formats, they are the reference app's, to the character. The byte counts
 * are MiB-exact for the strings above (149.3 MB = 156,549,397 B), because his rule is that a number
 * on our screen is the catalogue's own or nothing at all.
 *
 * The second half of this file is the bug he filmed after the 1.2.22 test build: with 1080P
 * selected, changing the audio left the rows with no duration, and it came back only after
 * switching to another rung and back. That is what [withAnswers] fixes — an episode's answer holds
 * every rung, so the rows for any tab are built from what is already known.
 */
class SheetRowsTest {

    private fun file(
        se: Int, ep: Int, height: Int, bytes: Long, seconds: Int = 0, url: String = "https://cdn/x$ep-$height.mp4",
    ) = MovieBoxMobile.DownloadFile(
        se = se, ep = ep, height = height, bytes = bytes, url = url,
        codec = "h264", vip = false, resourceId = "r$ep$height", durationSec = seconds,
        headers = mapOf("User-Agent" to "MovieBox/4.0"),
    )

    private fun row(se: Int, ep: Int, height: Int) = DownloadEntry(
        se = se, ep = ep, height = height, bytes = 0L, url = "", codec = "", vip = false, resourceId = "",
    )

    // ---------------------------------------------------------------- their row, to the character

    @Test
    fun `a one-season title numbers its rows E01 like theirs`() {
        assertEquals("E01", rowTitle(se = 1, ep = 1, multiSeason = false))
        assertEquals("E08", rowTitle(se = 1, ep = 8, multiSeason = false))
    }

    @Test
    fun `a title with several seasons carries the season on the row like theirs`() {
        assertEquals("S01 E01", rowTitle(se = 1, ep = 1, multiSeason = true))
        assertEquals("S03 E10", rowTitle(se = 3, ep = 10, multiSeason = true))
    }

    @Test
    fun `the line under the title is size then length, with their spacing`() {
        assertEquals(
            "149.3MB | 57:22",
            rowLine(bytes = 156_549_397L, durationSec = 3442, fallbackDurationSec = 0, height = 480, unavailable = false),
        )
        assertEquals(
            "167.2MB | 01:01:37",
            rowLine(bytes = 175_318_907L, durationSec = 3697, fallbackDurationSec = 0, height = 480, unavailable = false),
        )
    }

    @Test
    fun `a row still waiting for its answer says nothing rather than something made up`() {
        assertEquals("", rowLine(bytes = 0L, durationSec = 0, fallbackDurationSec = 0, height = 480, unavailable = false))
    }

    @Test
    fun `a length we know stands alone until the size arrives`() {
        assertEquals(
            "57:22",
            rowLine(bytes = 0L, durationSec = 0, fallbackDurationSec = 3442, height = 480, unavailable = false),
        )
    }

    @Test
    fun `a rung the origin has no copy of says exactly that`() {
        assertEquals(
            "Not available at 480P",
            rowLine(bytes = 156_549_397L, durationSec = 3442, fallbackDurationSec = 0, height = 480, unavailable = true),
        )
    }

    @Test
    fun `the season pill and its list are titled the way theirs are`() {
        assertEquals("Season 01", seasonLabel(1))
        assertEquals("Season 08", seasonLabel(8))
        assertEquals("1 season", seasonSheetTitle(1))
        assertEquals("8 seasons", seasonSheetTitle(8))
    }

    // ---------------------------------------------------------------- the flicker he filmed

    @Test
    fun `changing the rung keeps the size and the length, because the answer held both rungs`() {
        val answers = mapOf(
            (1 to 1) to listOf(
                file(1, 1, 480, 156_549_397L, 3442),
                file(1, 1, 1080, 758_327_163L, 3442),
            )
        )
        val at480 = withAnswers(listOf(row(1, 1, 480)), answers, 480).single()
        val at1080 = withAnswers(listOf(row(1, 1, 1080)), answers, 1080).single()

        assertEquals(156_549_397L, at480.bytes)
        assertEquals(758_327_163L, at1080.bytes)
        assertEquals(3442, at1080.durationSec)
        // Both tabs are drawable from the one answer: no ask, so no blank row.
        assertEquals("149.3MB | 57:22", rowLine(at480.bytes, at480.durationSec, 0, 480, false))
        assertEquals("723.2MB | 57:22", rowLine(at1080.bytes, at1080.durationSec, 0, 1080, false))
    }

    @Test
    fun `a size the catalogue does not publish is taken from the measured one, never guessed`() {
        val answers = mapOf((1 to 2) to listOf(file(1, 2, 480, 0L, 2843, url = "https://cdn/e2.mp4?sign=a")))
        val measured = mapOf("https://cdn/e2.mp4" to 126_979_554L)
        val filled = withAnswers(listOf(row(1, 2, 480)), answers, 480, measured).single()
        assertEquals(126_979_554L, filled.bytes)
        assertEquals("121.1MB | 47:23", rowLine(filled.bytes, filled.durationSec, 0, 480, false))

        val unmeasured = withAnswers(listOf(row(1, 2, 480)), answers, 480).single()
        assertEquals(0L, unmeasured.bytes)
        assertEquals("47:23", rowLine(unmeasured.bytes, unmeasured.durationSec, 0, 480, false))
    }

    @Test
    fun `only an episode that answered and has no copy at this rung is called unavailable`() {
        val rows = listOf(row(1, 1, 480), row(1, 2, 480), row(1, 3, 480))
        val answers = mapOf(
            (1 to 1) to listOf(file(1, 1, 480, 156_549_397L, 3442)),   // has it
            (1 to 2) to listOf(file(1, 2, 1080, 758_327_163L, 2843)),  // answered, 1080 only
            // episode 3 has not answered yet
        )
        val filled = withAnswers(rows, answers, 480)
        val missing = missingAt(filled, answers, 480)
        assertEquals(setOf(1 to 2), missing)
        assertFalse((1 to 3) in missing)
        assertTrue((1 to 1) !in missing)
    }

    @Test
    fun `an answer for another season never fills this season's rows`() {
        val answers = mapOf((2 to 1) to listOf(file(2, 1, 480, 156_549_397L, 3442)))
        val filled = withAnswers(listOf(row(1, 1, 480)), answers, 480).single()
        assertEquals(0L, filled.bytes)
        assertEquals("", filled.url)
    }

    @Test
    fun `the episodes asked about are the season's own, whichever rung is selected`() {
        // Measured shape (their `season-info`): a season can hold more episodes at one rung than
        // another, so the ask covers the season and not the tab.
        val plans = listOf(
            MovieBoxMobile.SeasonPlan(se = 1, maxEp = 8, rungs = mapOf(480 to 8, 1080 to 6)),
            MovieBoxMobile.SeasonPlan(se = 2, maxEp = 7, rungs = mapOf(480 to 7)),
        )
        assertEquals((1..8).map { 1 to it }, seasonEpisodeKeys(plans, 1))
        assertEquals((1..7).map { 2 to it }, seasonEpisodeKeys(plans, 2))
        assertTrue(seasonEpisodeKeys(plans, 3).isEmpty())
    }
}
