package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Printed relative times read as approximate ages for the merged feed. */
class TubeRelativeAgeTest {

    @Test
    fun `units read as minutes`() {
        assertEquals(0L, TubeRelativeAge.minutesAgo("30 seconds ago"))
        assertEquals(5L, TubeRelativeAge.minutesAgo("5 minutes ago"))
        assertEquals(180L, TubeRelativeAge.minutesAgo("3 hours ago"))
        assertEquals(2880L, TubeRelativeAge.minutesAgo("Streamed 2 days ago"))
        assertEquals(10080L, TubeRelativeAge.minutesAgo("1 week ago"))
        assertEquals(86400L, TubeRelativeAge.minutesAgo("2 months ago"))
        assertEquals(525600L, TubeRelativeAge.minutesAgo("1 year ago"))
    }

    @Test
    fun `text without an age is null`() {
        assertNull(TubeRelativeAge.minutesAgo(null))
        assertNull(TubeRelativeAge.minutesAgo(""))
        assertNull(TubeRelativeAge.minutesAgo("1.2K watching"))
        assertNull(TubeRelativeAge.minutesAgo("Premieres in 5 hours"))
    }
}
