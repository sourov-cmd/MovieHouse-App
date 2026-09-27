package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The split [LaneDataSource] makes of one segment.
 *
 * It exists because a wrong plan is invisible: a lane that overlaps another would play
 * corrupted video rather than fail, and a plan that leaves a gap would hang the player.
 * So the rule is asserted here rather than trusted: the lanes are contiguous, they cover
 * every byte exactly once, and none of them is empty.
 */
class LanePlanTest {

    private fun check(length: Long, lanes: Int) {
        val plan = lanePlanFor(length, lanes)
        assertTrue("no lanes for length=$length lanes=$lanes", plan.isNotEmpty())
        assertEquals("first byte", 0L, plan.first().first)
        assertEquals("last byte", length - 1, plan.last().second)
        var expected = 0L
        for ((from, to) in plan) {
            assertEquals("contiguous at $from", expected, from)
            assertTrue("empty lane $from-$to", to >= from)
            expected = to + 1
        }
        assertEquals("covers everything", length, expected)
    }

    @Test fun `a typical 1 MB segment splits into whole pieces`() = check(966_320L, 8)

    @Test fun `a 1080p segment starts with a small piece so the picture does not wait`() {
        val plan = lanePlanFor(2_260_069L, 8)
        assertEquals("one piece per lane", 8, plan.size)
        assertEquals("first piece", LaneDataSource.FIRST_PIECE, plan[0].second - plan[0].first + 1)
        // The rest are equal to within one byte of rounding, and all of them are fetched
        // at the same moment, which is what lifts the capped host.
        val rest = plan.drop(1).map { it.second - it.first + 1 }
        assertTrue("rest are even: " + rest, rest.max() - rest.min() <= 8)
    }

    @Test fun `a content range names the whole length`() {
        assertEquals(2_260_069L, contentRangeTotal(mapOf("Content-Range" to listOf("bytes 0-98303/2260069"))))
        assertEquals(null, contentRangeTotal(mapOf("content-length" to listOf("12"))))
    }

    @Test fun `an odd length still covers every byte`() = check(1_000_001L, 8)

    @Test fun `a piece shorter than the first piece is still one whole piece`() = check(5L, 8)

    @Test fun `one lane is the whole thing`() {
        val plan = lanePlanFor(12_345L, 1)
        assertEquals(1, plan.size)
        assertEquals(0L to 12_344L, plan[0])
    }

    @Test fun `only the capped origin hosts are split`() {
        assertTrue(
            LaneDataSource.splittable(
                "https://sbcdn5.hakunaymatata.com/dash/4214562271424568296_0_0_1080_h265_135/chunk-stream0-00001.m4s"
            )
        )
        // The progressive host measured 33.8 Mbit/s on one connection: nothing to gain.
        assertTrue(
            !LaneDataSource.splittable(
                "https://bcdn.hakunaymatata.com/resource/8e872bf2c0c0f2f0e0.mp4"
            )
        )
        // Never a third party, and never our own gateway.
        assertTrue(!LaneDataSource.splittable("https://api.sourovstore.dev/v1/subtitle.vtt?src=x"))
        assertTrue(!LaneDataSource.splittable("https://usa7-as13.shegu.net/vip/p1/org_tv/9/tv.mkv"))
    }
}
