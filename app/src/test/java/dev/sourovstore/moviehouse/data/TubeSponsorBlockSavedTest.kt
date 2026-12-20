package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeSponsorBlockSavedTest {

    @Test
    fun savedSegmentsRoundTrip() {
        val segments = listOf(
            TubeSponsorSegment("sponsor", 12.5f, 42f, "abc123", "skip"),
            TubeSponsorSegment("poi_highlight", 300f, 300f, "def456", "poi"),
        )
        val back = TubeSponsorBlock.parseSavedSegments(
            TubeSponsorBlock.serializeSegments(segments),
        )
        assertEquals(segments, back)
    }

    @Test
    fun emptyStoredListStandsApartFromNothingStored() {
        val back = TubeSponsorBlock.parseSavedSegments(
            TubeSponsorBlock.serializeSegments(emptyList()),
        )
        assertTrue(back != null && back.isEmpty())
        assertNull(TubeSponsorBlock.parseSavedSegments(null))
        assertNull(TubeSponsorBlock.parseSavedSegments(""))
        assertNull(TubeSponsorBlock.parseSavedSegments("not json"))
    }
}
