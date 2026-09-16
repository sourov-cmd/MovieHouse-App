package dev.sourovstore.moviehouse.ui.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The two lines a Coming Soon page writes, and the ways they could lie.
 * =============================================================================
 * The owner's rule, restated on 2026-09-16: *"কখনোই আনুমানিক কথা বলবেন না"*. On this page
 * that has a precise meaning — the date must be the one the library published or no date at
 * all, and the number of people who asked must never be decorated when nobody has.
 */
class ComingSoonTest {

    @Test
    fun `their own date is written the way a person reads it`() {
        assertEquals("18 September 2026", comingSoonDate("2026-09-18"))
        assertEquals("1 January 2027", comingSoonDate("2027-01-01"))
        assertEquals("30 December 2026", comingSoonDate("2026-12-30"))
    }

    @Test
    fun `a date they did not publish draws nothing at all`() {
        assertNull(comingSoonDate(null))
        assertNull(comingSoonDate(""))
        assertNull(comingSoonDate("   "))
    }

    /**
     * Anything that is not their `YYYY-MM-DD` is passed through untouched rather than
     * reshaped into a date it might not be. A month of 13 is not silently turned into
     * January of the next year.
     */
    @Test
    fun `something that is not a date is never turned into one`() {
        assertEquals("2026", comingSoonDate("2026"))
        assertEquals("coming", comingSoonDate("coming"))
        assertEquals("2026-13-01", comingSoonDate("2026-13-01"))
    }

    @Test
    fun `nobody having asked yet says nothing, rather than saying zero`() {
        assertNull(askedLine(0))
        assertNull(askedLine(-3))
    }

    @Test
    fun `one person is one person, and two are people`() {
        assertEquals("1 person has asked for this", askedLine(1))
        assertEquals("2 people have asked for this", askedLine(2))
        assertEquals("139 people have asked for this", askedLine(139))
    }
}
