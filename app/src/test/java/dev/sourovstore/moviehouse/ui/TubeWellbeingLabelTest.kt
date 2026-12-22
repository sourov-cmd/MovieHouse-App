package dev.sourovstore.moviehouse.ui

import dev.sourovstore.moviehouse.ui.mode.tubeSpentLabel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Flow's spent-time words on the Wellbeing card and Time's up page. */
class TubeWellbeingLabelTest {

    @Test
    fun `minutes under an hour`() {
        assertEquals("0 min", tubeSpentLabel(0L))
        assertEquals("1 min", tubeSpentLabel(60_000L))
        assertEquals("5 min", tubeSpentLabel(5 * 60_000L))
        assertEquals("45 min", tubeSpentLabel(45 * 60_000L))
    }

    @Test
    fun `hours with and without minutes`() {
        assertEquals("1 hr 0 min", tubeSpentLabel(60 * 60_000L))
        assertEquals("2 hr 5 min", tubeSpentLabel(125 * 60_000L))
        assertEquals("8 hr 0 min", tubeSpentLabel(480 * 60_000L))
    }
}
