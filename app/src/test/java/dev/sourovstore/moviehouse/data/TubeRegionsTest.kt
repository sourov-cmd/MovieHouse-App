package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class TubeRegionsTest {
    @Test
    fun catalogueHoldsTheServedCountriesOnce() {
        assertEquals(TUBE_REGION_CODES.size, TUBE_REGION_CODES.distinct().size)
        assertTrue("BD" in TUBE_REGION_CODES)
        assertTrue("US" in TUBE_REGION_CODES)
    }

    @Test
    fun normalizeAcceptsOnlyServedCodes() {
        assertEquals("BD", tubeNormalizeRegion(" bd "))
        assertEquals("US", tubeNormalizeRegion("US"))
        assertNull(tubeNormalizeRegion("XX"))
        assertNull(tubeNormalizeRegion(""))
        assertNull(tubeNormalizeRegion(null))
    }

    @Test
    fun sortedByCountryNameAndSearchable() {
        val sorted = tubeSortedRegions(Locale.US)
        assertEquals(TUBE_REGION_CODES.size, sorted.size)
        assertEquals("Bangladesh", sorted.first { it.first == "BD" }.second)
        assertTrue(sorted.first().second <= sorted.last().second)
        assertEquals(listOf("BD"), tubeFilterRegions("bangla", Locale.US).map { it.first })
        assertEquals(sorted, tubeFilterRegions("  ", Locale.US))
    }
}
