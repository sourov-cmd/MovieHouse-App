package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The third source family, checked against the real answers that proved it exists.
 * =============================================================================
 * Every fixture below is a live `play-info/v2` answer captured on 2026-09-17 while working
 * through the titles the owner reported as *"[reference app] এর চলে কিন্তু আমাদের চলে না"*,
 * trimmed to the fields this code reads:
 *
 *  - **Fatherhood se1 ep1** (4642163906834841944): `streams` EMPTY, `resources` one 1080p
 *    h264 MP4 of 1117 s. A Range request against that url answered HTTP 206, `video/mp4`,
 *    337,455,929 bytes — a real, whole episode. Nothing in the app read this array, which
 *    is why the episode was dark while the reference app played it.
 *  - **Aadhi Gharwali se1 ep4** (7726060926281342872): the same one-minute file listed
 *    TWICE, once as "1080p" and once as "360p". The labels are not to be trusted and the
 *    same copy must not be offered twice.
 *
 * If this test ever fails, thirty of the eighty-four titles that failed on real devices in
 * one day are dark again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayInfoResourcesTest {

    private val cfg = MovieBoxMobile.Cfg(
        JSONObject(
            """{"hosts":["https://api6.aoneroom.com"],"signKey":"k","userAgent":"UA",
               "minBytes":3000000,"rejectUrlParts":["b164fbfb4347792950bdfbfb563d39d9"]}"""
        )
    )

    private val fatherhood = JSONObject(
        """{"streams":[],"resources":[
             {"url":"https://bcdnt.hakunaymatata.com/resource/234df7e1ed6a2b75614d72d5a1d91a7e.mp4?sign=a&t=1",
              "duration":1117,"resolution":"1080p","codec":"h264","linkType":"OutsideUrl","se":1,"ep":1}]}"""
    )

    private val gharwali = JSONObject(
        """{"streams":[],"resources":[
             {"url":"https://bcdnt.hakunaymatata.com/bt/6fd939080156535c158d692291a89f21.mp4?sign=b&t=2",
              "duration":60,"resolution":"360p","codec":"h264","linkType":"OutsideUrl","se":1,"ep":4},
             {"url":"https://bcdnt.hakunaymatata.com/bt/6fd939080156535c158d692291a89f21.mp4?sign=b&t=2",
              "duration":60,"resolution":"1080p","codec":"h264","linkType":"OutsideUrl","se":1,"ep":4}]}"""
    )

    @Test
    fun `the episode nothing used to read is a playable source`() {
        val out = MovieBoxMobile.playFiles(
            fatherhood, cfg, "4642163906834841944", 1, 1, "Original",
        )
        assertEquals(1, out.size)
        val s = out[0]
        assertEquals("mp4", s.type)
        assertEquals(1080, s.height)
        assertEquals("1080p", s.quality)
        assertEquals(1117, s.seconds)
        assertTrue(s.origin)
        assertTrue(s.url.endsWith("sign=a&t=1"))
    }

    @Test
    fun `one file listed under two resolutions is offered once`() {
        val out = MovieBoxMobile.playFiles(gharwali, cfg, "7726060926281342872", 1, 4, "Original")
        assertEquals(1, out.size)
        // Best label first, so the viewer's default is their best copy.
        assertEquals(1080, out[0].height)
    }

    @Test
    fun `another episode's file is never this episode's video`() {
        val out = MovieBoxMobile.playFiles(fatherhood, cfg, "4642163906834841944", 1, 2, "Original")
        assertTrue(out.isEmpty())
    }

    @Test
    fun `a file already found by another family is not offered twice`() {
        val skip = setOf(
            MovieBoxMobile.fileIdentity(
                "https://bcdnt.hakunaymatata.com/resource/234df7e1ed6a2b75614d72d5a1d91a7e.mp4?sign=a&t=1"
            )
        )
        val out = MovieBoxMobile.playFiles(
            fatherhood, cfg, "4642163906834841944", 1, 1, "Original", skipUrls = skip,
        )
        assertTrue(out.isEmpty())
    }

    @Test
    fun `a length that contradicts our catalogue is refused, not played`() {
        // Our catalogue says this episode runs about three hours; the file says 18 minutes.
        val out = MovieBoxMobile.playFiles(
            fatherhood, cfg, "4642163906834841944", 1, 1, "Original", expectMin = 180,
        )
        assertTrue(out.isEmpty())
    }

    @Test
    fun `the measured decoy is refused`() {
        val decoy = JSONObject(
            """{"resources":[{"url":"https://x/b164fbfb4347792950bdfbfb563d39d9.mp4","duration":900,
                 "resolution":"720p","codec":"h264","linkType":"OutsideUrl","se":0,"ep":0}]}"""
        )
        assertTrue(MovieBoxMobile.playFiles(decoy, cfg, "1", 0, 0, "Original").isEmpty())
    }
}
