package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ACROSS DOORS THE PHONE DOOR IS IN CHARGE (owner's parity rule, 2026-11-06)
 * =============================================================================
 * MovieBox's own app reads one door — the phone door — so its download rows are that
 * door's encodes: Dead-End Job S1E1 [Hindi] 480P is 126.0MB there. The TV door
 * publishes a heavier h264 encode of the same episode (202.1MB). Folding the two
 * doors by largest size put the TV door's file and number on every shared rung;
 * [MovieBoxMobile.mergeDoors] must instead keep the phone door's entry for a shared
 * rung and let the other door only fill rungs the phone door does not have.
 */
class DoorMergeTest {

    private fun file(h: Int, bytes: Long, url: String, kind: String = "mp4") =
        MovieBoxMobile.DownloadFile(
            se = 1, ep = 1, height = h, bytes = bytes, url = url, codec = "h264",
            vip = false, resourceId = "", durationSec = 2700, kind = kind,
        )

    @Test
    fun `a shared rung keeps the phone door's lighter copy, not the bigger one`() {
        val phone = listOf(file(480, 132_120_576L, "https://cdn/phone-480.mp4"))
        val tv = listOf(file(480, 211_812_352L, "https://cdn/tv-480.mp4"))
        val merged = MovieBoxMobile.mergeDoors(phone, tv)
        assertEquals(1, merged.size)
        assertEquals("https://cdn/phone-480.mp4", merged[0].url)
        assertEquals(132_120_576L, merged[0].bytes)
    }

    @Test
    fun `a rung only the other door has is still offered`() {
        val phone = listOf(file(480, 132_120_576L, "https://cdn/phone-480.mp4"))
        val tv = listOf(
            file(480, 211_812_352L, "https://cdn/tv-480.mp4"),
            file(1080, 0L, "https://cdn/tv-dash/index.mpd", kind = "dash"),
        )
        val merged = MovieBoxMobile.mergeDoors(phone, tv)
        assertEquals(listOf(480, 1080), merged.map { it.height })
        assertEquals("dash", merged[1].kind)
    }

    @Test
    fun `an empty phone answer leaves the other door's rungs untouched`() {
        val tv = listOf(file(720, 200_000_000L, "https://cdn/tv-720.mp4"))
        val merged = MovieBoxMobile.mergeDoors(emptyList(), tv)
        assertEquals(1, merged.size)
        assertTrue(merged[0].url.contains("tv-720"))
    }
}
