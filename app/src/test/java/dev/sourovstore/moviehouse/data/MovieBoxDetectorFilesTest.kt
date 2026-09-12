package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MovieBox's second source family, checked against a real answer.
 *
 * The fixture is `subject-api/get` for `Mandaadi[CAM]` (subjectId 2237794012843369344)
 * as the live API returned it on 2026-09-12, trimmed to the fields this code reads. That
 * title is the one the viewer reported: its `play-info` signCookie is empty, so the DASH
 * path has nothing to offer and the app said "Could not reach MovieHouse", while these
 * two files answered a Range request with HTTP 206 `video/mp4` at exactly the sizes
 * asserted below. If this test ever fails, that class of title is dark again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxDetectorFilesTest {

    private val cfg = MovieBoxMobile.Cfg(
        JSONObject(
            """{"hosts":["https://api6.aoneroom.com"],"signKey":"76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O",
               "userAgent":"MovieBox/4.0","minBytes":3000000,
               "rejectUrlParts":["b164fbfb4347792950bdfbfb563d39d9"]}"""
        )
    )

    private val mandaadi = JSONObject(
        """
        {"subjectId":"2237794012843369344","title":"Mandaadi[CAM]","resourceDetectors":[
          {"type":0,"totalEpisode":1,"codecName":"h264","source":"fzmovies.cms",
           "resourceId":"1243066985655721240","firstSize":"578304546",
           "downloadUrl":"https://bcdn.hakunaymatata.com/resource/fd0b4ae25224df40cef84fce9e01ebcc.mp4?sign=38ffe876c621ae65ccc14a044256d847&t=1789217622",
           "resolutionList":[
             {"title":"Mandaadi[CAM]-480P","resolution":480,"codecName":"h264","size":"578304546",
              "resourceId":"1243066985655721240","se":0,"ep":0,"requireMemberType":0,
              "resourceLink":"https://bcdn.hakunaymatata.com/resource/fd0b4ae25224df40cef84fce9e01ebcc.mp4?sign=38ffe876c621ae65ccc14a044256d847&t=1789217622"},
             {"title":"Mandaadi[CAM]_1080P","resolution":1080,"codecName":"h264","size":"2948446606",
              "resourceId":"8049301247310069496","se":0,"ep":0,"requireMemberType":0,
              "resourceLink":"https://bcdn.hakunaymatata.com/resource/f364bf4cc67215e2a76fa6c753abf840.mp4?sign=31761a5652fa6ff8dd0f6b7dcbe0ee9d&t=1789217622"}
           ]}]}
        """.trimIndent()
    )

    @Test
    fun `a subject whose cookie is empty still yields its signed files, best first`() {
        val got = MovieBoxMobile.filesFrom(mandaadi, cfg, "2237794012843369344", 0, 0, "Original")
        assertEquals(2, got.size)
        assertEquals(listOf(1080, 480), got.map { it.height })
        assertEquals(listOf("1080p", "480p"), got.map { it.quality })
        assertEquals(listOf(2_948_446_606L, 578_304_546L), got.map { it.bytes })
        assertTrue(got.all { it.type == "mp4" && it.url.startsWith("https://bcdn.hakunaymatata.com/") })
        assertTrue(got.all { it.edgeBlind })                 // a datacentre cannot judge these
        assertEquals("Original", got.first().label)
    }

    @Test
    fun `the detector's own download link is the same copy and is not offered twice`() {
        // downloadUrl repeats the 480p file with a different signature: same copy.
        val got = MovieBoxMobile.filesFrom(mandaadi, cfg, "2237794012843369344", 0, 0, "Original")
        assertEquals(got.map { MovieBoxMobile.fileIdentity(it.url) }.distinct().size, got.size)
    }

    @Test
    fun `two signatures over one copy count as one file`() {
        assertEquals(
            MovieBoxMobile.fileIdentity("https://bcdn.hakunaymatata.com/resource/a.mp4?sign=1&t=2"),
            MovieBoxMobile.fileIdentity("https://bcdn.hakunaymatata.com/resource/a.mp4?sign=9&t=8"),
        )
    }

    @Test
    fun `the decoy MovieBox hands to callers it distrusts is never offered`() {
        val decoy = JSONObject(
            """{"resourceDetectors":[{"codecName":"h264","resolutionList":[
                 {"resolution":720,"size":"952000","resourceId":"1","se":0,"ep":0,
                  "resourceLink":"https://macdn.aoneroom.com/other/2026/09/04/b164fbfb4347792950bdfbfb563d39d9.mp4"}]}]}"""
        )
        assertEquals(0, MovieBoxMobile.filesFrom(decoy, cfg, "1", 0, 0, "Original").size)
    }

    @Test
    fun `a file too small to be a film or an episode is left out`() {
        val tiny = JSONObject(
            """{"resourceDetectors":[{"codecName":"h264","resolutionList":[
                 {"resolution":360,"size":"120000","resourceId":"1","se":0,"ep":0,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/tiny.mp4?sign=1&t=2"}]}]}"""
        )
        assertEquals(0, MovieBoxMobile.filesFrom(tiny, cfg, "1", 0, 0, "Original").size)
    }

    @Test
    fun `an episode gets its own file and not another episode's`() {
        val series = JSONObject(
            """{"resourceDetectors":[{"type":1,"codecName":"h264","resolutionList":[
                 {"resolution":720,"size":"400000000","resourceId":"e1","se":1,"ep":1,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/e1.mp4?sign=1&t=2"},
                 {"resolution":720,"size":"400000000","resourceId":"e2","se":1,"ep":2,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/e2.mp4?sign=1&t=2"},
                 {"resolution":1080,"size":"900000000","resourceId":"e2b","se":2,"ep":2,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/e2b.mp4?sign=1&t=2"}]}]}"""
        )
        val ep2 = MovieBoxMobile.filesFrom(series, cfg, "1", 1, 2, "Original")
        assertEquals(1, ep2.size)
        assertTrue(ep2.first().url.contains("/e2.mp4"))
        assertTrue(ep2.first().id.endsWith(":file:e2"))
    }

    @Test
    fun `a membership-gated copy is offered after the free ones, never dropped`() {
        val mixed = JSONObject(
            """{"resourceDetectors":[{"codecName":"h264","resolutionList":[
                 {"resolution":2160,"size":"9000000000","resourceId":"vip","se":0,"ep":0,"requireMemberType":1,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/vip.mp4?sign=1&t=2"},
                 {"resolution":480,"size":"500000000","resourceId":"free","se":0,"ep":0,"requireMemberType":0,
                  "resourceLink":"https://bcdn.hakunaymatata.com/resource/free.mp4?sign=1&t=2"}]}]}"""
        )
        val got = MovieBoxMobile.filesFrom(mixed, cfg, "1", 0, 0, "Original")
        assertEquals(listOf(480, 2160), got.map { it.height })
        assertTrue(got.last().uhd)
    }

    @Test
    fun `no detectors means no files, and no crash`() {
        assertEquals(0, MovieBoxMobile.filesFrom(null, cfg, "1", 0, 0, "Original").size)
        assertEquals(0, MovieBoxMobile.filesFrom(JSONObject("{}"), cfg, "1", 0, 0, "Original").size)
    }
}
