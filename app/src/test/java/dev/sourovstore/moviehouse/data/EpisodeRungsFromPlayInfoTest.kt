package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE 480P THAT WENT MISSING, AND THE RUNGS THAT LIVE IN THE MANIFEST (owner, 2026-09-23)
 * =============================================================================================
 * The fixture in `app/src/test/resources/tv_play_neagley_hindi_s1e1.json` is a **live answer**,
 * captured on 2026-09-23 from `tv.aoneroom.com/wefeed-tv-bff/subject/play-info/v2` for the Hindi
 * edition of Neagley (`6710468887840180800`), season 1 episode 1, with nothing edited:
 *
 *  - `streams[0]`: DASH, `resolutions: "1080,720,480"`, `size 1,485,667,611`, `duration 3442`,
 *    a real signed CloudFront policy cookie;
 *  - `resources[]`: TWO entries, labelled `480p` and `1080p`, with **the same URL**
 *    (`bt/de1a61bd58456d48dfa22c08df91ce48.mp4`). A one-byte Range request on that URL answered
 *    HTTP 206 and `Content-Range: .../261,957,899` — 249.8MB, and 3442 s is 57:22.
 *
 * CORRECTED 2026-09-24: that 249.8MB was written here as "what the reference app prints on its
 * own 480P row", and it is not. Their Hindi 480P row reads **149.3MB** (their listing's
 * 156,550,284 B); 249.8MB is their KANNADA edition's number and the size of the copy this
 * answer hands over. A row's numbers therefore come from the catalogue now — see
 * `CatalogueNumbersTest` — while this answer stays what it always was: where the FILE comes from.
 *
 * What his 1.2.22/1.2.23 recordings showed — 480P "Not available", 1080P with a length and no size
 * — comes from reading that answer the way the PLAYER reads it ([MovieBoxMobile.playFiles], which
 * dedupes by file and keeps the highest label). These are the download rules instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EpisodeRungsFromPlayInfoTest {

    private val cfg = MovieBoxMobile.Cfg(
        JSONObject(
            """{"hosts":["https://tv.aoneroom.com"],"signKey":"k","userAgent":"TV-UA",
               "minBytes":300000,"rejectUrlParts":["b164fbfb4347792950bdfbfb563d39d9"]}"""
        )
    )

    private val subjectId = "6710468887840180800"

    private fun answer(): JSONObject = JSONObject(
        javaClass.classLoader!!.getResourceAsStream("tv_play_neagley_hindi_s1e1.json")!!
            .bufferedReader().use { it.readText() }
    )

    @Test
    fun `every rung the origin publishes is offered, and 480P is one of them`() {
        val rungs = MovieBoxMobile.playRungFiles(answer(), cfg, subjectId, se = 1, ep = 1)
        assertEquals(listOf(480, 720, 1080), rungs.map { it.height })
        // The progressive copy is the 480p rung: their own 480P row, and the one we can measure.
        val low = rungs.first { it.height == 480 }
        assertEquals("mp4", low.kind)
        assertTrue(low.url.contains("de1a61bd58456d48dfa22c08df91ce48.mp4"))
        assertEquals(3442, low.durationSec)
        // 720 and 1080 are representations of the manifest, with the cookie both it and its
        // segments are checked against — and never with a Referer (see Downloads.refererFree).
        for (h in listOf(720, 1080)) {
            val rung = rungs.first { it.height == h }
            assertEquals("dash", rung.kind)
            assertTrue(rung.url.endsWith("index.mpd"))
            assertNotNull(rung.headers["Cookie"])
            assertEquals(null, rung.headers["Referer"])
            assertEquals(3442, rung.durationSec)
        }
    }

    @Test
    fun `one file labelled twice belongs to its lower rung, never to the higher one`() {
        val rungs = MovieBoxMobile.playRungFiles(answer(), cfg, subjectId, se = 1, ep = 1)
        val file = rungs.first { it.height == 480 }.url
        // Their own 1080P row is a different, bigger file (723.2MB on his recording). Handing this
        // 249.8MB copy over as 1080p would be giving the viewer another rung than the one tapped.
        assertTrue(rungs.none { it.height == 1080 && it.url == file })
    }

    @Test
    fun `no size is ever invented — a manifest rung carries none and a file's is measured`() {
        val rungs = MovieBoxMobile.playRungFiles(answer(), cfg, subjectId, se = 1, ep = 1)
        assertTrue(rungs.all { it.bytes == 0L })       // play-info publishes no byte count at all
    }

    @Test
    fun `a stream belonging to another episode is not this episode's rung`() {
        val rungs = MovieBoxMobile.playRungFiles(answer(), cfg, subjectId, se = 2, ep = 4)
        // The signed folder names subject, season and episode, so the manifest is refused…
        assertTrue(rungs.none { it.kind == "dash" })
        // …and the progressive entries, which name se 1 ep 1 themselves, are refused as well.
        assertTrue(rungs.isEmpty())
    }

    @Test
    fun `the resource listing is asked for with the page size the origin accepts`() {
        val path = MovieBoxMobile.resourcePath(
            "/wefeed-mobile-bff/subject-api/resource", subjectId, 1, 1,
        )
        // Measured 2026-09-23: perPage=20 answers code 0; 21, 25, 30 and 50 answer HTTP 400
        // `PARAMS_ERROR exceed limit`, and 400 is not in the recipe's rotateOn list, so 1.2.23's
        // perPage=50 meant this family answered with nothing on every single request.
        assertTrue(path.contains("perPage=20"))
        assertTrue(path.contains("se=1&ep=1"))
        assertTrue(path.contains("page=1"))
    }

    @Test
    fun `a rung with a stated size wins, and a whole file beats a manifest representation`() {
        val dash = MovieBoxMobile.DownloadFile(
            se = 1, ep = 1, height = 1080, bytes = 0L, url = "https://cdn/dash/x/index.mpd",
            codec = "hevc", vip = false, resourceId = "", durationSec = 3442,
            headers = mapOf("Cookie" to "c"), kind = "dash",
        )
        val file = MovieBoxMobile.DownloadFile(
            se = 1, ep = 1, height = 1080, bytes = 0L, url = "https://cdn/bt/y.mp4",
            codec = "h264", vip = false, resourceId = "", durationSec = 3442, kind = "mp4",
        )
        val sized = MovieBoxMobile.DownloadFile(
            se = 1, ep = 1, height = 1080, bytes = 758_000_000L, url = "https://cdn/bt/z.mp4",
            codec = "h264", vip = false, resourceId = "", durationSec = 0, kind = "mp4",
        )
        assertEquals("mp4", MovieBoxMobile.mergeRungs(listOf(dash), listOf(file)).single().kind)
        val best = MovieBoxMobile.mergeRungs(listOf(dash), listOf(file), listOf(sized)).single()
        assertEquals(758_000_000L, best.bytes)
        assertEquals(3442, best.durationSec)          // a length stated anywhere is carried over
    }
}
