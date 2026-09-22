package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A SERIES' DOWNLOAD SHEET IS NEVER EMPTY AGAIN (owner, 2026-09-22)
 * =============================================================================
 * His video: the sheet answered *"No downloadable files are listed for this title right now."* for
 * Neagley in Hindi, Kannada and Malayalam, with the Download button dead — because the only list it
 * read (`subject-api/get`) carries a movie's files and not an episode's.
 *
 * The JSON below is **not invented**: it is MovieBox's own `subject-api/season-info` answer, copied
 * from a live call made through the owner's Bangladeshi residential line on 2026-09-22 (Neagley
 * `82258967610676552` and Squid Game `3089349649006742360`). These tests assert that the sheet's
 * season layout comes out of it — the rungs, the per-rung episode count, the rows, and the rule
 * that a rung the episode does not have is never quietly swapped for another one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeriesSeasonSheetTest {

    /** Measured live, 2026-09-22 (BD line): Neagley season 1. */
    private val neagley = JSONObject(
        """
        {"subjectId":"82258967610676552","subjectType":2,"seasons":[
          {"se":1,"maxEp":8,"allEp":"","resolutions":[
            {"resolution":360,"epNum":8},{"resolution":480,"epNum":8},{"resolution":1080,"epNum":8}],
           "vipInfo":{"requireMemberType":1,"previewSeconds":300,"freeEpisodeCount":2}}]}
        """.trimIndent()
    )

    /** Measured live, 2026-09-22 (BD line): Squid Game, three seasons of different lengths. */
    private val squid = JSONObject(
        """
        {"subjectId":"3089349649006742360","subjectType":2,"seasons":[
          {"se":1,"maxEp":9,"resolutions":[{"resolution":360,"epNum":9},{"resolution":480,"epNum":9},{"resolution":1080,"epNum":9}]},
          {"se":2,"maxEp":7,"resolutions":[{"resolution":360,"epNum":7},{"resolution":480,"epNum":7},{"resolution":1080,"epNum":7}]},
          {"se":3,"maxEp":6,"resolutions":[{"resolution":360,"epNum":6},{"resolution":480,"epNum":6},{"resolution":1080,"epNum":6}]}]}
        """.trimIndent()
    )

    @Test
    fun `their season answer gives the rungs and the episode count per rung`() {
        val plans = MovieBoxMobile.seasonPlansFrom(neagley)
        assertEquals(1, plans.size)
        assertEquals(1, plans[0].se)
        assertEquals(8, plans[0].maxEp)
        assertEquals(mapOf(360 to 8, 480 to 8, 1080 to 8), plans[0].rungs)
        assertEquals(listOf(360, 480, 1080), seasonRungs(plans, 1))
    }

    @Test
    fun `every season is read, each with its own length`() {
        val plans = MovieBoxMobile.seasonPlansFrom(squid)
        assertEquals(listOf(1, 2, 3), seasonNumbers(plans))
        assertEquals(9, plans[0].maxEp)
        assertEquals(7, plans[1].maxEp)
        assertEquals(6, plans[2].maxEp)
        assertEquals(listOf(360, 480, 1080), seasonRungs(plans, 3))
        // A season MovieBox does not publish has no rungs — the sheet must not invent one.
        assertTrue(seasonRungs(plans, 4).isEmpty())
    }

    @Test
    fun `the sheet opens on a full episode list even before any file is resolved`() {
        val plans = MovieBoxMobile.seasonPlansFrom(neagley)
        val rows = seasonRows(plans, files = emptyList(), se = 1, height = 1080)
        // Eight rows, E01..E08, instantly — this is what replaced the empty sheet and the spinner.
        assertEquals(8, rows.size)
        assertEquals((1..8).toList(), rows.map { it.ep })
        assertTrue(rows.all { it.se == 1 && it.height == 1080 })
        // And not one of them pretends to have a file or a size yet.
        assertTrue(rows.none { isReady(it) })
        assertTrue(rows.all { it.bytes == 0L })
        assertNull(downloadSizeText(rows[0].bytes))
    }

    @Test
    fun `a title whose subject answer does carry per-episode files fills the rows at once`() {
        val plans = MovieBoxMobile.seasonPlansFrom(neagley)
        val files = listOf(
            MovieBoxMobile.DownloadFile(
                se = 1, ep = 1, height = 1080, bytes = 758_330_163, url = "https://x/e1-1080.mp4",
                codec = "h264", vip = false, resourceId = "r1", durationSec = 3_431,
            ),
            MovieBoxMobile.DownloadFile(
                se = 1, ep = 2, height = 1080, bytes = 628_029_030, url = "https://x/e2-1080.mp4",
                codec = "h264", vip = false, resourceId = "r2",
            ),
        )
        val rows = seasonRows(plans, files, se = 1, height = 1080)
        assertEquals(8, rows.size)
        assertTrue(isReady(rows[0]))
        assertEquals(758_330_163, rows[0].bytes)
        assertEquals("723.2MB", downloadSizeText(rows[0].bytes))
        assertEquals("57:11", runtimeText(rows[0].durationSec))
        assertTrue(isReady(rows[1]))
        // The episodes their list does not mention are still listed, and still honest about it.
        assertFalse(isReady(rows[2]))
    }

    @Test
    fun `one resolved episode is merged onto its own row and nothing else`() {
        val plans = MovieBoxMobile.seasonPlansFrom(neagley)
        val rows = seasonRows(plans, emptyList(), se = 1, height = 480)
        val resolved = rows[2].copy(url = "https://x/e3-480.mp4", bytes = 143_130_624)
        val merged = withResolved(rows, resolved)
        assertEquals(8, merged.size)
        assertTrue(isReady(merged[2]))
        assertEquals("136.5MB", downloadSizeText(merged[2].bytes))
        assertTrue(merged.filterIndexed { i, _ -> i != 2 }.none { isReady(it) })
    }

    @Test
    fun `the rung the viewer tapped is the rung that is taken, or none at all`() {
        val got = listOf(
            MovieBoxMobile.DownloadFile(
                se = 1, ep = 4, height = 480, bytes = 126_974_362, url = "https://x/e4-480.mp4",
                codec = "h264", vip = false, resourceId = "a",
            ),
            MovieBoxMobile.DownloadFile(
                se = 1, ep = 4, height = 360, bytes = 70_000_000, url = "https://x/e4-360.mp4",
                codec = "h264", vip = false, resourceId = "b",
            ),
        )
        assertEquals("https://x/e4-480.mp4", fileAtRung(got, 480)?.url)
        assertEquals("https://x/e4-360.mp4", fileAtRung(got, 360)?.url)
        // 1080 is not among them: the answer is null, so the row says "Not available at 1080P"
        // instead of handing the viewer a 480p file they did not ask for.
        assertNull(fileAtRung(got, 1080))
    }

    @Test
    fun `a rung entry with no episode count falls back to the season's own maxEp, never higher`() {
        val partial = JSONObject(
            """{"seasons":[{"se":2,"maxEp":5,"resolutions":[{"resolution":720},{"resolution":1080,"epNum":9}]}]}"""
        )
        val plans = MovieBoxMobile.seasonPlansFrom(partial)
        assertEquals(mapOf(720 to 5, 1080 to 5), plans[0].rungs)
        assertEquals(5, seasonRows(plans, emptyList(), se = 2, height = 1080).size)
    }
}
