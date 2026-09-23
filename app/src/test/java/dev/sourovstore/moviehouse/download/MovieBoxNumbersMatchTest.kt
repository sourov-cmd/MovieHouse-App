package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * OUR ROWS PRINT THE REFERENCE APP'S OWN NUMBERS, TO THE CHARACTER (owner, 2026-09-23)
 * =============================================================================================
 * The left column is what his recording of the reference app shows for Neagley season 1; the right
 * column is what this codebase measured from the origin on 2026-09-23 — every duration straight out
 * of `play-info` (`duration` in seconds) and every byte count out of a one-byte Range request on the
 * progressive file itself (`Content-Range`, no Referer):
 *
 *     E01  249.8MB | 57:22      261,957,899 B   3442 s
 *     E02  204.3MB | 47:23      214,254,754 B   2843 s
 *     E03  229.8MB | 53:20      240,988,830 B   3200 s
 *     E04  224.5MB | 52:11      235,433,864 B   3131 s
 *     E05          | 41:23      186,883,647 B   2483 s
 *     E06          | 45:55      206,106,925 B   2755 s
 *     E07          | 45:46      204,130,662 B   2746 s
 *     E08          | 52:49      236,552,719 B   3169 s
 *
 * Their 480P list (E01–E04) is on screen in his video and matches byte for byte; all eight lengths
 * are on screen in the same video and match to the second. This test is that comparison, so a change
 * to the formatting or to the unit can never again make a row read differently from theirs.
 */
class MovieBoxNumbersMatchTest {

    private data class Ep(val bytes: Long, val seconds: Int, val theirSize: String?, val theirTime: String)

    private val neagleySeason1 = listOf(
        Ep(261_957_899L, 3442, "249.8MB", "57:22"),
        Ep(214_254_754L, 2843, "204.3MB", "47:23"),
        Ep(240_988_830L, 3200, "229.8MB", "53:20"),
        Ep(235_433_864L, 3131, "224.5MB", "52:11"),
        Ep(186_883_647L, 2483, null, "41:23"),
        Ep(206_106_925L, 2755, null, "45:55"),
        Ep(204_130_662L, 2746, null, "45:46"),
        Ep(236_552_719L, 3169, null, "52:49"),
    )

    @Test
    fun `every measured episode prints exactly what the reference app prints`() {
        neagleySeason1.forEachIndexed { i, ep ->
            val line = rowLine(
                bytes = ep.bytes, durationSec = ep.seconds, fallbackDurationSec = 0,
                height = 480, unavailable = false,
            )
            assertEquals(ep.theirTime, runtimeText(ep.seconds))
            if (ep.theirSize != null) {
                assertEquals("E%02d".format(i + 1), ep.theirSize, downloadSizeText(ep.bytes))
                assertEquals("${ep.theirSize} | ${ep.theirTime}", line)
            } else {
                assertEquals("${downloadSizeText(ep.bytes)} | ${ep.theirTime}", line)
            }
        }
    }

    @Test
    fun `a rung whose size the catalogue does not publish shows its length, never a guess`() {
        // This is the DASH rung case: real, downloadable, no byte count anywhere in the manifest.
        assertEquals("57:22", rowLine(0L, 3442, 0, 1080, unavailable = false))
        assertEquals("Not available at 1080P", rowLine(0L, 3442, 0, 1080, unavailable = true))
    }

    @Test
    fun `an hour long copy is zero padded the way their Game of Thrones row is`() {
        assertEquals("01:01:37", runtimeText(3697))
        assertEquals("2.3GB", downloadSizeText(2_469_606_195L))
    }
}

/**
 * A FILM WHOSE SUBJECT LIST IS EMPTY STILL HAS ROWS (2026-09-23)
 * =============================================================================================
 * Measured across the catalogue on 2026-09-23: 74 films and 125 series episodes were asked of the
 * door that answers from outside a handset, and **every one of them** returned at least one whole
 * file, which answered HTTP 206 with a real `Content-Range`. So "the subject read was empty" must
 * never again mean "there is nothing to download".
 */
class RowsFromTheOtherDoorTest {

    private fun file(h: Int, bytes: Long, url: String, kind: String = "mp4") =
        dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile(
            se = 0, ep = 0, height = h, bytes = bytes, url = url, codec = "h264", vip = false,
            resourceId = "", durationSec = 8495, kind = kind,
        )

    @org.junit.Test
    fun `a film's row is built from the answer when the subject list holds nothing`() {
        val answers = mapOf(
            (0 to 0) to listOf(
                file(360, 418_539_144L, "https://cdn/bt/a.mp4"),
                file(1080, 0L, "https://cdn/dash/x/index.mpd", kind = "dash"),
            )
        )
        val rows = rowsFromAnswers(answers, 360)
        org.junit.Assert.assertEquals(1, rows.size)
        org.junit.Assert.assertEquals(0, rows[0].ep)
        org.junit.Assert.assertEquals("399.2MB", downloadSizeText(rows[0].bytes))
        org.junit.Assert.assertEquals("02:21:35", runtimeText(rows[0].durationSec))
        // The manifest rung is a row too, and it is marked as one so the download takes the
        // DownloadHelper path where its representation is pinned.
        org.junit.Assert.assertEquals("dash", rowsFromAnswers(answers, 1080).single().kind)
    }

    @org.junit.Test
    fun `an episode row keeps its own numbers`() {
        val answers = mapOf((1 to 3) to listOf(file(480, 240_988_830L, "https://cdn/bt/e3.mp4")))
        val row = rowsFromAnswers(answers, 480).single()
        org.junit.Assert.assertEquals(1, row.se)
        org.junit.Assert.assertEquals(3, row.ep)
        org.junit.Assert.assertEquals("229.8MB", downloadSizeText(row.bytes))
    }
}
