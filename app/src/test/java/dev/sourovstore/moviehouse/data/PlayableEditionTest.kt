package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.search.playableRank
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Measured on the live app 1.2.43 on 2026-10-08: "Pressure Cooker" (no file, released
 * 2026-03-21) sat first and read "Not released yet — Expected 21 March 2026", while
 * "Pressure Cooker [Bengali]" (plays) sat seventh. MovieBox's detail for the first names the
 * second in `dubs` (`627106050491275672`).
 */
class PlayableEditionTest {

    private fun day(y: Int, m: Int, d: Int): Calendar = Calendar.getInstance().apply { set(y, m - 1, d) }

    @Test fun aDateThatHasPassedIsNotComingSoon() {
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording("2026-03-21", day(2026, 10, 8)))
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording("2006-11-03", day(2026, 10, 8)))
        // Today counts as out.
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording("2026-10-08", day(2026, 10, 8)))
    }

    @Test fun aDateStillAheadIsComingSoon() {
        assertEquals(PlayableEdition.Wording.COMING_SOON, PlayableEdition.wording("2026-10-09", day(2026, 10, 8)))
        assertEquals(PlayableEdition.Wording.COMING_SOON, PlayableEdition.wording("2027-01-01", day(2026, 10, 8)))
    }

    @Test fun noDateOrJunkIsNeverComingSoon() {
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording(null))
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording(""))
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording("2026"))
        assertEquals(PlayableEdition.Wording.NOT_IN_LIBRARY, PlayableEdition.wording("2026-13-40", day(2026, 10, 8)))
    }

    private val fileless = Card(id = -1, title = "Pressure Cooker", year = "2026", source = "moviebox", mbId = "3554276467385289456", comingSoon = true)
    private val bengali = Card(id = -2, title = "Pressure Cooker [Bengali]", year = "2026", source = "moviebox", mbId = "627106050491275672")
    private val old2020 = Card(id = -3, title = "Pressure Cooker", year = "2020", source = "moviebox", mbId = "3284021362054053840", comingSoon = true)
    private val series2023 = Card(id = -4, type = "tv", title = "Pressure Cooker", year = "2023", source = "moviebox", mbId = "1073396777065275032")
    private val cook = Card(id = -5, title = "Pressure Cook", year = "2007", source = "moviebox", mbId = "707078367849398224", comingSoon = true)

    @Test fun theEditionMovieBoxNamesComesFirst() {
        val got = PlayableEdition.candidates(
            "3554276467385289456", "Pressure Cooker", "2026",
            dubIds = setOf("627106050491275672"),
            hits = listOf(fileless, old2020, series2023, bengali, cook),
        )
        assertEquals(listOf("627106050491275672"), got.map { it.mbId })
    }

    @Test fun withoutDubsTheSameTitleAndYearStillCounts() {
        val got = PlayableEdition.candidates("3554276467385289456", "Pressure Cooker", "2026", dubIds = emptySet(), hits = listOf(fileless, old2020, series2023, bengali))
        assertEquals(listOf("627106050491275672"), got.map { it.mbId })
    }

    @Test fun neverItselfNeverAFilelessRowNeverAnotherYear() {
        val got = PlayableEdition.candidates("3554276467385289456", "Pressure Cooker", "2026", dubIds = setOf("3554276467385289456", "3284021362054053840"), hits = listOf(fileless, old2020, cook))
        assertTrue(got.isEmpty())
    }

    /** The search box's order: rows that play come first, the fileless ones below (the live 2026-10-08 case). */
    @Test fun searchPutsPlayableAboveFileless() {
        val q = "pressure cooker"
        val pressure = Card(id = -6, title = "Pressure", year = "2026", source = "moviebox", mbId = "966094703408075872")
        val weak = Card(id = -7, title = "Relentless Pressure Changed The Match", year = "2026", source = "moviebox", mbId = "4689069639811363048")
        val rows = listOf(fileless, old2020, series2023, bengali, cook, pressure, weak)
        val sorted = rows.sortedWith(compareBy({ playableRank(it.title, q, it.comingSoon) }, { if (it.comingSoon) 1 else 0 }, { if (it.isMovieBox) 0 else 1 }))
        // Among the weak matches (tier 4+) a row that plays still leads one that does not.
        assertEquals(listOf(series2023, bengali, fileless, old2020, pressure, cook, weak).map { it.mbId }, sorted.map { it.mbId })
    }
}
