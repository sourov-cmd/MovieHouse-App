package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Play on link, checked directly — no Android, no network: the link
 * builder is pure logic, so the tests run on the plain JUnit runner.
 */
class TubePlayOnTest {

    @Test
    fun `a video not started yet hands over the plain link`() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123",
            TubePlayOn.watchUrl("abc123", 0),
        )
    }

    @Test
    fun `under a second in is still the plain link`() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123",
            TubePlayOn.watchUrl("abc123", 999),
        )
    }

    @Test
    fun `the place reached rides in the link as whole seconds`() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123&t=754s",
            TubePlayOn.watchUrl("abc123", 754_900),
        )
    }

    @Test
    fun `a negative position never makes a negative start`() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123",
            TubePlayOn.watchUrl("abc123", -5_000),
        )
        assertEquals("0:00", TubePlayOn.formatPosition(-5_000))
    }

    @Test
    fun `the sheet position reads as minutes and hours`() {
        assertEquals("0:07", TubePlayOn.formatPosition(7_000))
        assertEquals("12:34", TubePlayOn.formatPosition(754_000))
        assertEquals("1:02:03", TubePlayOn.formatPosition(3_723_000))
    }
}
