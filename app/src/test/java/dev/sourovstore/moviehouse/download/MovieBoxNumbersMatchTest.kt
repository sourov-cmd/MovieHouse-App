package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * OUR ROWS PRINT THE REFERENCE APP'S OWN NUMBERS, TO THE CHARACTER
 * =============================================================================================
 * CORRECTED 2026-09-24. This test used to claim that the byte counts below — the ones a Range
 * request measures on the copy our sheet can actually fetch — were what the reference app prints
 * on its Hindi 480P rows. They are not. Measured against the origin on 2026-09-24, and against
 * the owner's own side-by-side recording:
 *
 *     Neagley S1, 480P     their Hindi list      their Kannada list / our measured copy
 *     E01                  149.3MB (156,550,284)  249.8MB (261,957,795 listed · 261,957,899 ours)
 *     E02                  121.1MB (126,981,948)  204.3MB (214,254,746 · 214,254,754)
 *     E03                  136.5MB (143,142,695)  229.8MB (240,988,830)
 *     E04                  132.5MB (138,946,916)  224.5MB (235,433,864)
 *     E05                  106.2MB (111,327,093)  178.2MB
 *     E06                  115.6MB (121,180,637)  196.6MB
 *     E07                  114.5MB (120,010,011)  194.7MB
 *     E08                  134.1MB (140,574,450)  225.6MB
 *
 * The right-hand column is the h264 copy every door hands over for the Hindi edition (ffprobe:
 * 960×480, h264 + aac, 3442 s) and it happens to be the same encode their Kannada edition lists.
 * The left-hand column — the one that has to be on screen — comes from the origin's own per-rung
 * listing and is asserted in `CatalogueNumbersTest` against a live fixture.
 *
 * What is still asserted here is the FORMATTING: given a byte count and a length, the row must
 * read the way theirs reads, to the character.
 */
class MovieBoxNumbersMatchTest {

    private data class Ep(val bytes: Long, val seconds: Int, val theirSize: String?, val theirTime: String)

    /** Their Hindi 480P list, as the catalogue publishes it — the row a viewer must see. */
    private val neagleySeason1 = listOf(
        Ep(156_550_284L, 3442, "149.3MB", "57:22"),
        Ep(126_981_948L, 2843, "121.1MB", "47:23"),
        Ep(143_142_695L, 3200, "136.5MB", "53:20"),
        Ep(138_946_916L, 3131, "132.5MB", "52:11"),
        Ep(111_327_093L, 2483, "106.2MB", "41:23"),
        Ep(121_180_637L, 2755, "115.6MB", "45:55"),
        Ep(120_010_011L, 2746, "114.5MB", "45:46"),
        Ep(140_574_450L, 3169, "134.1MB", "52:49"),
    )

    /** The copy our sheet can fetch, and their Kannada list: the same encode, measured. */
    private val theOtherCopy = listOf(
        Ep(261_957_899L, 3442, "249.8MB", "57:22"),
        Ep(214_254_754L, 2843, "204.3MB", "47:23"),
        Ep(240_988_830L, 3200, "229.8MB", "53:20"),
        Ep(235_433_864L, 3131, "224.5MB", "52:11"),
    )

    @Test
    fun `the other copy of the same rung is a different number, and we no longer print it`() {
        theOtherCopy.forEachIndexed { i, ep ->
            assertEquals(ep.theirSize, downloadSizeText(ep.bytes))
            org.junit.Assert.assertNotEquals(
                downloadSizeText(neagleySeason1[i].bytes), downloadSizeText(ep.bytes),
            )
        }
    }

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
    fun `a rung whose size nothing publishes shows its length, never a guess`() {
        // A DASH rung whose own listing the origin does not carry either: real, downloadable,
        // and no byte count anywhere. Where the listing DOES carry it (Neagley 1080P = 376.9MB)
        // the row shows it — see CatalogueRowsTest.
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
