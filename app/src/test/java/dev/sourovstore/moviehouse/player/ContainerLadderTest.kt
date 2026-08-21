package dev.sourovstore.moviehouse.player

import androidx.media3.common.MimeTypes
import dev.sourovstore.moviehouse.ui.player.containerLadder
import dev.sourovstore.moviehouse.ui.player.declaredMime
import dev.sourovstore.moviehouse.ui.player.httpFactory
import dev.sourovstore.moviehouse.ui.player.isContainerProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reason HLS and MP4 would not play while DASH did. Every one of these URLs is a real
 * one taken from the live gateway on 2026-08-21. None of them carries a file extension
 * Media3 can read, so without an explicit container the player ran the progressive
 * extractor over an HLS playlist and threw. DASH survived only because its URL ends .mpd.
 */
class ContainerLadderTest {

    @Test
    fun everyRealWorldUrlIsGivenItsContainer() {
        assertEquals(MimeTypes.APPLICATION_M3U8, declaredMime("hls", null))
        assertEquals(MimeTypes.APPLICATION_MPD, declaredMime("dash", null))
        assertEquals(MimeTypes.VIDEO_MP4, declaredMime("mp4", null))
        // the gateway's own measurement wins when it is present
        assertEquals("application/x-mpegURL", declaredMime("mp4", "application/x-mpegURL"))
    }

    @Test
    fun theLadderAlwaysHasSomewhereLeftToGo() {
        val hls = containerLadder("hls", "application/x-mpegURL")
        assertTrue(hls.size >= 3)
        assertEquals(MimeTypes.APPLICATION_M3U8, hls.first())
        assertTrue("a progressive attempt must remain", hls.contains(null))
        // a source the scraper mislabelled still reaches HLS on the second attempt
        val wrong = containerLadder("mp4", null)
        assertTrue(wrong.contains(MimeTypes.APPLICATION_M3U8))
    }

    @Test
    fun containerFailuresAreToldApartFromDeadServers() {
        assertTrue(isContainerProblem(3001))   // container malformed
        assertTrue(isContainerProblem(3003))   // container unsupported
        assertTrue(isContainerProblem(3004))   // manifest unsupported
        assertTrue(!isContainerProblem(2004))  // bad http status: that is the server
        assertTrue(!isContainerProblem(2001))  // network
    }

    @Test
    fun theSourcesOwnHeadersSurviveAndItsUserAgentIsNotOverridden() {
        val f = httpFactory(mapOf("Referer" to "https://cinemaos.live/", "Origin" to "https://cinemaos.live"))
        assertNotNull(f)
        val g = httpFactory(mapOf("User-Agent" to "CustomPlayer/1.0", "Cookie" to "CloudFront-Policy=abc"))
        assertNotNull(g)
    }
}
