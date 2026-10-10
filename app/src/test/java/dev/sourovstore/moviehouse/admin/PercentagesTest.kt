package dev.sourovstore.moviehouse.admin

import org.junit.Assert.assertEquals
import org.junit.Test

class PercentagesTest {
    @Test fun `shares add up to 100`() {
        assertEquals(listOf(52, 48), percentages(listOf(96f, 88f)))
        assertEquals(100, percentages(listOf(1f, 1f, 1f)).sum())
        assertEquals(listOf(34, 33, 33), percentages(listOf(1f, 1f, 1f)))
    }
    @Test fun `nothing watched is all zero`() { assertEquals(listOf(0, 0), percentages(listOf(0f, 0f))) }
    @Test fun `one part is the whole`() { assertEquals(listOf(100, 0), percentages(listOf(5f, 0f))) }
}
