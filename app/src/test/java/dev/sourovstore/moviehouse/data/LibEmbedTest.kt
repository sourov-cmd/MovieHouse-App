package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * MOVIEHOUSE LIBRARY (2026-10-08) — the pure parts, pinned.
 * =============================================================================================
 * The two pages beside this test are the embed hosts' real answers, saved 2026-10-08 with nothing
 * edited: `lulu-embed.html` (luluvdo.com/e/tlfcg0jrl8ru, Pressure Cooker) and `vidhide-embed.html`
 * (callistanise.com/v/ptpm6ifl7tna). Both carry the `eval(function(p,a,c,k,e,d)…)` packer and
 * name their `master.m3u8` only inside it. [LibEmbed.unpack] must keep undoing exactly that, and
 * [LibEmbed.m3u8In] must keep finding the playlist, or the phone can no longer open the Library's
 * HLS servers on its own network — which is the only network their links are signed for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LibEmbedTest {

    private fun fixture(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("lib/$name")!!.bufferedReader().readText()

    @Test
    fun `luluvdo page unpacks to its HLS master`() {
        val html = fixture("lulu-embed.html")
        assertNull("the packed page names no playlist before unpacking", LibEmbed.m3u8In(html))
        val js = LibEmbed.unpack(html)
        assertNotNull(js)
        assertTrue(js!!.contains("sources"))
        val m3u8 = LibEmbed.m3u8In(js)
        assertNotNull(m3u8)
        assertTrue(m3u8!!, Regex("^https://[^/]+\\.tnmr\\.org/.*master\\.m3u8\\?").containsMatchIn(m3u8))
    }

    @Test
    fun `vidhide page unpacks to its HLS master`() {
        val m3u8 = LibEmbed.m3u8In(LibEmbed.unpack(fixture("vidhide-embed.html")))
        assertNotNull(m3u8)
        assertTrue(m3u8!!, Regex("^https://[^/]+\\.acek-cdn\\.com/.*master\\.m3u8").containsMatchIn(m3u8))
    }

    @Test
    fun `a page without the packer is left alone`() {
        assertNull(LibEmbed.unpack("<html>plain</html>"))
        assertNull(LibEmbed.m3u8In(null))
    }

    @Test
    fun `Library ids begin at two thousand million and never meet TMDB or MovieBox ids`() {
        assertTrue(Lib.isLib(2_000_000_000))
        assertTrue(Lib.isLib(Int.MAX_VALUE))
        assertFalse(Lib.isLib(1_999_999_999))
        assertFalse(Lib.isLib(550))
        assertFalse(Lib.isLib(MovieBoxCards.idFor("3554276467385289456")))
        assertTrue(MovieBoxCards.idFor("3554276467385289456") < 0)
    }

    @Test
    fun `the recipe switch defaults to off and reads sources_library`() {
        assertFalse(Sources.libraryOf(null))
        assertFalse(Sources.libraryOf(JSONObject("""{"sources":{"legacy":false}}""")))
        assertTrue(Sources.libraryOf(JSONObject("""{"sources":{"legacy":false,"library":true}}""")))
        assertFalse(Sources.libraryOf(JSONObject("""{"sources":{"library":false}}""")))
    }

    @Test
    fun `resolveAll keeps the proven files in the gateway's order and drops nothing but unanswered embeds`() = kotlinx.coroutines.runBlocking {
        // the gateway puts 720p first on purpose (the copy a phone plays best); the phone must not re-sort it
        val file720 = PlaySource(id = "lib:cf:a", provider = "library", label = "Server 1", type = "mkv", url = "https://x/720", height = 720, ok = true, verified = true, depth = "media")
        val file1080 = PlaySource(id = "lib:cf:b", provider = "library", label = "Server 2", type = "mkv", url = "https://x/1080", height = 1080, ok = true, verified = true, depth = "media")
        val file480 = PlaySource(id = "lib:cf:c", provider = "library", label = "Server 3", type = "mkv", url = "https://x/480", height = 480, ok = true, verified = true, depth = "media")
        val out = LibEmbed.resolveAll(listOf(file720, file1080, file480))
        assertEquals(listOf("lib:cf:a", "lib:cf:b", "lib:cf:c"), out.map { it.id })
        assertTrue(out.all { it.type == "mkv" })
    }
}
