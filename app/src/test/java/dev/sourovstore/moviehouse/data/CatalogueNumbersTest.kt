package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.download.downloadSizeText
import dev.sourovstore.moviehouse.download.rowLine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THEIR NUMBERS COME FROM THEIR LISTING, AND NOW SO DO OURS (owner, 2026-09-24)
 * =============================================================================================
 * *"Neagley এর Hindi Dub এর 480p এর ক্ষেত্রে [reference app] এর Hindi Dub এর 480p এর ডাউনলোড সাইজের
 * সাথে কেনো যেনো মিল পেলাম না ... আর এখানে 720p এবং 1080p এর ক্ষেত্রে সাইজ কেনো দেখাচ্ছে না?"*
 *
 * The three fixtures beside this test are **live answers**, captured 2026-09-24 with nothing
 * edited, from `api6.aoneroom.com/wefeed-mobile-bff/subject-api/resource`:
 *
 *   `mb_resource_neagley_hindi_480.json`   Neagley Hindi `6710468887840180800`, the rung it opens on
 *   `mb_resource_neagley_hindi_1080.json`  the same, `&resolution=1080`
 *   `mb_resource_irumudi_hindi.json`       the film Irumudi Hindi `5268394138868805864`
 *
 * The eight sizes in the first fixture are, to the tenth of a megabyte, the eight numbers his
 * recording of the reference app shows on its own 480P rows — 149.3 / 121.1 / 136.5 / 132.5 /
 * 106.2 / 115.6 / 114.5 / 134.1 MB — and the eight lengths match to the second. What our sheet
 * used to print instead (249.8MB and friends) was the byte count of the origin's OTHER 480p copy
 * of the same episode, the one any door will actually hand over; it is their Kannada edition's
 * list, not their Hindi one.
 *
 * So these are not our numbers to choose: they are read out of the catalogue, and this test is
 * what stops them from drifting again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CatalogueNumbersTest {

    private fun fixture(name: String): JSONObject =
        JSONObject(
            javaClass.classLoader!!.getResourceAsStream(name)!!.bufferedReader().use { it.readText() }
        ).getJSONObject("data")

    private val hindi480 by lazy { fixture("mb_resource_neagley_hindi_480.json") }
    private val hindi1080 by lazy { fixture("mb_resource_neagley_hindi_1080.json") }
    private val film by lazy { fixture("mb_resource_irumudi_hindi.json") }

    @Test
    fun `every 480P row reads exactly what the reference app prints`() {
        val theirs = listOf(
            "149.3MB | 57:22", "121.1MB | 47:23", "136.5MB | 53:20", "132.5MB | 52:11",
            "106.2MB | 41:23", "115.6MB | 45:55", "114.5MB | 45:46", "134.1MB | 52:49",
        )
        val rungs = MovieBoxMobile.catalogueRungsFrom(hindi480, 480)
        assertEquals(8, rungs.size)
        rungs.forEachIndexed { i, r ->
            assertEquals(1, r.se)
            assertEquals(i + 1, r.ep)
            assertEquals(480, r.height)
            assertEquals(
                "E%02d".format(i + 1),
                theirs[i],
                rowLine(r.bytes, r.durationSec, 0, 480, unavailable = false),
            )
        }
        // The very first number, spelled out: 156,550,284 B is 149.3MB, not the 261,957,899 B
        // (249.8MB) of the copy we hand over.
        assertEquals(156_550_284L, rungs.first().bytes)
        assertEquals("149.3MB", downloadSizeText(rungs.first().bytes))
    }

    @Test
    fun `the 1080P rows have sizes too, which is the other half of his question`() {
        val rungs = MovieBoxMobile.catalogueRungsFrom(hindi1080, 1080)
        assertEquals(8, rungs.size)
        assertEquals("376.9MB | 57:22", rowLine(rungs[0].bytes, rungs[0].durationSec, 0, 1080, false))
        assertEquals("314.0MB | 47:23", rowLine(rungs[1].bytes, rungs[1].durationSec, 0, 1080, false))
        assertEquals("382.1MB | 52:49", rowLine(rungs[7].bytes, rungs[7].durationSec, 0, 1080, false))
        assertTrue(rungs.all { it.bytes > 0 && it.durationSec > 0 })
    }

    @Test
    fun `a rung the origin does not carry is never filled with another rung's list`() {
        // Measured: asking this endpoint for a rung a title has no list for answers with the
        // rung it does have. An entry that does not state the rung asked for is not that rung's.
        assertTrue(MovieBoxMobile.catalogueRungsFrom(hindi480, 720).isEmpty())
        assertTrue(MovieBoxMobile.catalogueRungsFrom(hindi480, 1080).isEmpty())
        assertEquals(8, MovieBoxMobile.catalogueRungsFrom(hindi480, null).size)
    }

    @Test
    fun `the tabs are the rungs the catalogue names`() {
        assertEquals(listOf(480, 1080), MovieBoxMobile.catalogueHeightsFrom(hindi480))
        assertEquals(listOf(360, 480, 720, 1080), MovieBoxMobile.catalogueHeightsFrom(film))
    }

    @Test
    fun `a film's four rungs arrive in one answer, with the row he filmed`() {
        val rungs = MovieBoxMobile.catalogueRungsFrom(film)
        assertEquals(4, rungs.size)
        assertTrue(rungs.all { it.se == 0 && it.ep == 0 })
        val at360 = rungs.first { it.height == 360 }
        assertEquals(418_626_222L, at360.bytes)
        assertEquals("399.2MB | 02:21:35", rowLine(at360.bytes, at360.durationSec, 0, 360, false))
        assertEquals(469_933_290L, rungs.first { it.height == 480 }.bytes)
    }

    @Test
    fun `the listing path asks for one rung at a time and never over their page limit`() {
        val base = "/wefeed-mobile-bff/subject-api/resource"
        assertEquals(
            "$base?subjectId=S&page=1&perPage=20",
            MovieBoxMobile.cataloguePath(base, "S", null, 1),
        )
        assertEquals(
            "$base?subjectId=S&page=2&perPage=20&resolution=1080",
            MovieBoxMobile.cataloguePath(base, "S", 1080, 2),
        )
        // `perPage` above 20 is HTTP 400 `PARAMS_ERROR "exceed limit"` on this endpoint.
        assertTrue(MovieBoxMobile.cataloguePath(base, "S", 480, 1).contains("perPage=20"))
    }

    @Test
    fun `the advert's 824,720 bytes are never a row's size (owner 2026-10-31, the 0_8MB rows)`() {
        // live shape since 2026-10-10: every entry links the 23-second advert and states its size
        val decoy = "https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4"
        val data = JSONObject(
            """{"list":[
              {"se":1,"ep":1,"resolution":480,"size":"824720","duration":23,"resourceLink":"$decoy"},
              {"se":1,"ep":2,"resolution":1080,"size":"824720","duration":23,"resourceLink":"$decoy"},
              {"se":1,"ep":3,"resolution":720,"size":"512000000","duration":2700,"resourceLink":"$decoy"},
              {"se":1,"ep":4,"resolution":720,"size":"512000000","duration":2700,"resourceLink":"https://macdn.aoneroom.com/real/ep4.mp4"}
            ]}"""
        )
        val rungs = MovieBoxMobile.catalogueRungsFrom(data, null, listOf("80da52722ee7de7a4303290af6783424"))
        assertEquals(listOf(4), rungs.map { it.ep })
        // even with no decoy list, a size no film or episode can have is not believed
        assertTrue(MovieBoxMobile.catalogueRungsFrom(data, 480).isEmpty())
    }
}
