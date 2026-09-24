package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Stopped by the server" WAS A REFERER WE SENT OURSELVES (owner, 2026-09-23)
 * =============================================================================================
 * His recording: a 399 MB film reaches 0 %, then the shelf says *"Stopped by the server. Press
 * Resume to carry on from where it got to."* — and by then nothing at all would download on that
 * phone.
 *
 * Measured the same day on the live CDN with a one-byte Range request, from a datacentre AND
 * through his own Bangladeshi residential line (Bright Data ISP, Dhaka, ASN 213541), on
 * `bcdnt.hakunaymatata.com/bt/de1a61bd….mp4`:
 *
 *     no Referer                          HTTP 206, Content-Range .../261,957,899
 *     Referer: https://moviebox.ng/       HTTP 429
 *     Referer: https://api6.aoneroom.com  HTTP 429
 *     Origin only (no Referer)            HTTP 206
 *     User-Agent: Chrome / ExoPlayer / the app's / none   HTTP 206 every time
 *
 * So: on THIS host (`bcdnt`, where an episode's copy lives) a Referer is fatal and the
 * User-Agent is irrelevant. CORRECTED 2026-09-24: a FILM's copy lives on `bcdn`, and that host
 * answers a browser User-Agent with **428** — see [DownloadUserAgentTest]. The Referer was never
 * ours — the gateway attaches one to the play sources it returns, and [DownloadRefresher] registers
 * the headers of whatever source it re-resolved, keyed on the FILE'S OWN PREFIX, in a registry that
 * is saved to disk. One revival therefore poisons that CDN directory on that phone permanently.
 *
 * These are the rules that make that impossible, on the way in and on the way out.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RefererStopsEveryDownloadTest {

    private val file = "https://bcdnt.hakunaymatata.com/bt/de1a61bd58456d48dfa22c08df91ce48.mp4?sign=a&t=1"
    private val manifest = "https://sacdn.hakunaymatata.com/dash/6710468887840180800_1_1_1080_h265_689/index_web.mpd"

    @Test
    fun `a referer is never registered for the CDN that answers 429 to one`() {
        Downloads.registerHeaders(
            file,
            mapOf(
                "Referer" to "https://api6.aoneroom.com",
                "Origin" to "https://moviebox.ng",
                "User-Agent" to "MovieBox/1.0",
            ),
        )
        val h = Downloads.headersFor(file)
        assertNull(h["Referer"])
        assertNull(h["Origin"])
        assertEquals("MovieBox/1.0", h["User-Agent"])
    }

    @Test
    fun `the cookie a DASH manifest and its segments are checked against still travels`() {
        Downloads.registerHeaders(
            manifest,
            mapOf("Cookie" to "CloudFront-Policy=abc", "Referer" to "https://moviebox.ng/"),
        )
        val seg = Downloads.headersFor(
            "https://sacdn.hakunaymatata.com/dash/6710468887840180800_1_1_1080_h265_689/chunk-stream0-00042.m4s"
        )
        assertEquals("CloudFront-Policy=abc", seg["Cookie"])
        assertNull(seg["Referer"])
    }

    @Test
    fun `another CDN keeps the referer it really needs`() {
        val other = "https://holly.cinemaos.in/p/whatever/master.m3u8"
        Downloads.registerHeaders(other, mapOf("Referer" to "https://cinemaos.live/"))
        assertEquals("https://cinemaos.live/", Downloads.headersFor(other)["Referer"])
    }

    @Test
    fun `a registry already poisoned by an older build is read back clean`() {
        // What 1.2.22/1.2.23 wrote down on his phone, reproduced exactly: the headers of a
        // re-resolved gateway source, saved under the file's own prefix.
        val poisoned = mapOf("Referer" to "https://moviebox.ng/", "User-Agent" to "UA")
        Downloads.registerHeaders(file, poisoned)
        assertNull(Downloads.headersFor(file)["Referer"])
        // And the rule itself, as a pure function, for both hosts the origin serves from.
        assertNull(Downloads.refererFree(file, poisoned)["Referer"])
        assertNull(Downloads.refererFree(manifest, poisoned)["Referer"])
        assertTrue(Downloads.refererHostile("https://bcdn.hakunaymatata.com/resource/x.mp4"))
        assertTrue(Downloads.refererHostile("https://api6.aoneroom.com/whatever"))
        assertTrue(!Downloads.refererHostile("https://image.tmdb.org/t/p/w342/a.jpg"))
    }

    @Test
    fun `the size probe asks with the same clean headers, or the row would show no size`() {
        val asked = MovieBoxMobile.sizeSafeHeaders(
            file,
            mapOf("Referer" to "https://moviebox.ng/", "User-Agent" to "UA", "Cookie" to "c"),
        )
        assertNull(asked["Referer"])
        assertEquals("UA", asked["User-Agent"])
        assertEquals("c", asked["Cookie"])
        // Untouched for a host that was never measured to mind.
        assertEquals(
            "https://subdl.com/",
            MovieBoxMobile.sizeSafeHeaders(
                "https://dl.subdl.com/a.zip", mapOf("Referer" to "https://subdl.com/"),
            )["Referer"],
        )
    }
}
