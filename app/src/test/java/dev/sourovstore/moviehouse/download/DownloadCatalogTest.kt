package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE DOWNLOAD SHEET IS THE CATALOGUE'S OWN LIST, GROUPED THE REFERENCE APP'S WAY
 * =============================================================================
 * THE OWNER, 2026-09-22: the reference app's Download sheet is a resolution tab (480P / 1080P) and
 * a list of the season's episodes each with its real size, from one read and with no loading. These
 * assert the grouping that lays that out from the raw file list — measured against his Neagley video
 * (480P E01 = 149.3MB, 1080P E01 = 723.2MB; sizes per rung, per episode).
 */
class DownloadCatalogTest {

    private fun file(se: Int, ep: Int, h: Int, bytes: Long, url: String, vip: Boolean = false) =
        MovieBoxMobile.DownloadFile(
            se = se, ep = ep, height = h, bytes = bytes, url = url,
            codec = "h264", vip = vip, resourceId = "r$se-$ep-$h",
        )

    private val season = listOf(
        file(1, 1, 480, 149_300_000, "https://x/s1e1-480.mp4"),
        file(1, 1, 1080, 723_200_000, "https://x/s1e1-1080.mp4", vip = true),
        file(1, 2, 480, 121_100_000, "https://x/s1e2-480.mp4"),
        file(1, 2, 1080, 599_000_000, "https://x/s1e2-1080.mp4", vip = true),
        file(1, 3, 480, 136_500_000, "https://x/s1e3-480.mp4"),
    )

    @Test
    fun `tabs are exactly the rungs the catalogue has, low to high`() {
        assertEquals(listOf(480, 1080), downloadRungs(season))
        // A title that also carried 720 would show it, between the two.
        val withHd = season + file(1, 1, 720, 300_000_000, "https://x/s1e1-720.mp4")
        assertEquals(listOf(480, 720, 1080), downloadRungs(withHd))
    }

    @Test
    fun `each rung lists its own episodes with that rung's real sizes, in order`() {
        val at480 = episodesAtRung(season, 480)
        assertEquals(listOf(1, 2, 3), at480.map { it.ep })
        assertEquals(149_300_000, at480[0].bytes)
        assertEquals("https://x/s1e1-480.mp4", at480[0].url)
        assertFalse(at480[0].vip)

        val at1080 = episodesAtRung(season, 1080)
        // 1080 has E01 and E02 (E03 has only a 480 file here), each with its own bigger size.
        assertEquals(listOf(1, 2), at1080.map { it.ep })
        assertEquals(723_200_000, at1080[0].bytes)
        assertTrue(at1080[0].vip)
    }

    @Test
    fun `a repeated entry for one episode keeps the largest, not a partial`() {
        val dup = listOf(
            file(1, 1, 480, 5_000_000, "https://x/a.mp4"),
            file(1, 1, 480, 149_300_000, "https://x/b.mp4"),
        )
        val rows = episodesAtRung(dup, 480)
        assertEquals(1, rows.size)
        assertEquals(149_300_000, rows[0].bytes)
    }

    @Test
    fun `a movie is one entry with no episode numbering, a season is not`() {
        val movie = listOf(
            file(0, 0, 480, 900_000_000, "https://x/m-480.mp4"),
            file(0, 0, 1080, 3_100_000_000, "https://x/m-1080.mp4"),
        )
        assertTrue(isMovieDownload(movie))
        assertFalse(isMovieDownload(season))
    }

    @Test
    fun `it opens on the lowest rung, the free one`() {
        assertEquals(480, defaultRung(downloadRungs(season)))
        assertEquals(null, defaultRung(emptyList()))
    }

    @Test
    fun `size prints one decimal with no space, MB then GB, like the reference app`() {
        assertEquals("149.3MB", downloadSizeText((149.3 * 1_048_576).toLong()))
        assertEquals("723.2MB", downloadSizeText((723.2 * 1_048_576).toLong()))
        assertEquals("2.3GB", downloadSizeText((2.3 * 1_073_741_824).toLong()))
        assertEquals(null, downloadSizeText(0))
    }

    @Test
    fun `duration reads mm ss from the file's own seconds, and nothing when unstated`() {
        assertEquals("57:22", runtimeText(57 * 60 + 22))
        assertEquals("41:23", runtimeText(41 * 60 + 23))
        // Their own hour format, measured off the reference app's Game of Thrones sheet on
        // 2026-09-23: `01:01:37`, the hour zero-padded.
        assertEquals("01:04:11", runtimeText(64 * 60 + 11))
        assertEquals("01:01:37", runtimeText(3697))
        assertEquals(null, runtimeText(0))
        assertEquals(null, runtimeText(-5))
    }
}
