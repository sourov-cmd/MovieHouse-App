package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A BROWSER USER-AGENT IS WHY NO FILM EVER DOWNLOADED (owner, 2026-09-24)
 * =============================================================================================
 * *"আর Movie Download হয় না কিন্তু Series ঠিকই হয়"*.
 *
 * Measured on 2026-09-24 with one-byte Range requests on five different films, from a datacentre
 * AND through his own Bangladeshi residential line (Bright Data ISP, Dhaka, ASN 213541):
 *
 *     host                                    browser UA   app UA / ExoPlayer / okhttp / none
 *     bcdn.hakunaymatata.com  (films)            428                     206
 *     bcdnt.hakunaymatata.com (episodes)         206                     206
 *     sacdn.hakunaymatata.com (DASH)             206                     206
 *
 * With a non-browser UA the same film then transferred 25 MiB in 0.8 s and kept going. 1.2.24
 * measured the User-Agent only on `bcdnt` — where it genuinely does not matter — which is why
 * films alone stayed broken while episodes worked.
 *
 * It could not be fixed by registering a header either: Media3 1.11.0's
 * `DefaultHttpDataSource.makeConnection` writes the DataSpec's headers first and then overwrites
 * `User-Agent` with the factory's own (the loop at line 624, then line 633). So the factory's UA
 * is the one that reaches the CDN, and it must never look like a browser.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadUserAgentTest {

    private val film = "https://bcdn.hakunaymatata.com/resource/h265/1ebd54fd.mp4?sign=a&t=1"

    @Test
    fun `the user agent every download goes out with is not a browser`() {
        assertFalse(Downloads.browserLike(Downloads.UA))
        assertTrue(Downloads.UA.startsWith("com.community.oneroom/"))
    }

    @Test
    fun `the three strings measured at 428 are recognised, and the ones at 206 are not`() {
        listOf(
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36",
            "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
        ).forEach { assertTrue(it, Downloads.browserLike(it)) }
        listOf(
            "com.community.oneroom/50020126 (Linux; U; Android 13; en_US; 23078RKD5C; Build/TQ2A.230405.003; Cronet/135.0.7012.3)",
            "com.community.mbox.tv/50040016 (Linux; U; Android 12; en_US; sdk_google_atv_x86; Build/STTL.240412.001; Cronet/135.0.7012.3)",
            "ExoPlayerLib/1.11.0",
            "okhttp/4.12.0",
            "MovieHouse-Android/1.2.25",
        ).forEach { assertFalse(it, Downloads.browserLike(it)) }
    }

    @Test
    fun `a browser user agent in the registry is replaced, and nothing else is touched`() {
        val cleaned = Downloads.browserFree(
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14) Chrome/126.0 Mobile Safari/537.36",
                "Cookie" to "Edge-Cache-Cookie=abc",
            )
        )
        assertEquals(Downloads.UA, cleaned["User-Agent"])
        assertEquals("Edge-Cache-Cookie=abc", cleaned["Cookie"])
        // A source that already sends a non-browser UA keeps its own.
        assertEquals(
            "com.community.mbox.tv/50040016",
            Downloads.browserFree(mapOf("User-Agent" to "com.community.mbox.tv/50040016"))["User-Agent"],
        )
    }

    @Test
    fun `a registry written by an older build is healed on the way out`() {
        Downloads.registerHeaders(
            film,
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14) Chrome/126.0 Mobile Safari/537.36",
                "Referer" to "https://moviebox.ng/",
            ),
        )
        val h = Downloads.headersFor(film)
        assertFalse(Downloads.browserLike(h["User-Agent"].orEmpty()))
        assertEquals(null, h["Referer"])
    }
}
