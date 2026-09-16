package dev.sourovstore.moviehouse.data

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The shorts feed's own quality ladder, read instead of dropped.
 *
 * The owner proved this with screenshots on 2026-09-16 — the original player offers 1080P
 * on Delivery King and an Audio button on Where is Home — and the live feed confirms it:
 * `video.addressList` carries 360/480/720/1080 for Delivery King EP1, and the parser used
 * to read only the single default `videoAddress`. These are that measured answer's shapes.
 */
@RunWith(RobolectricTestRunner::class)
class MbClipVariantsTest {

    private fun row(url: String, res: String, w: Int, h: Int, size: Long) =
        """{"url":"$url","resolution":"$res","width":$w,"height":$h,"size":$size,"duration":138}"""

    @Test
    fun `every published rung is kept, best first, whatever order they arrive in`() {
        // Delivery King EP1, measured 2026-09-16: four rungs, feed lists them upward.
        val arr = JSONArray(
            "[" + row("https://c/360.mp4", "360", 360, 640, 5_918_428) + "," +
                row("https://c/480.mp4", "480", 480, 854, 13_421_237) + "," +
                row("https://c/720.mp4", "720", 720, 1280, 18_627_360) + "," +
                row("https://c/1080.mp4", "1080", 1080, 1920, 31_494_029) + "]"
        )
        val v = MovieBoxMobile.clipVariants(arr)
        assertEquals(listOf("1080", "720", "480", "360"), v.map { it.resolution })
        assertEquals("https://c/1080.mp4", v.first().url)
        assertEquals(31_494_029L, v.first().bytes)
        assertEquals(1080, v.first().width)
        assertEquals(1920, v.first().height)
    }

    @Test
    fun `a rung without an address is not a rung`() {
        val arr = JSONArray("[" + row("", "720", 720, 1280, 1) + "," + row("https://c/480.mp4", "480", 480, 854, 1) + "]")
        val v = MovieBoxMobile.clipVariants(arr)
        assertEquals(1, v.size)
        assertEquals("480", v.single().resolution)
    }

    @Test
    fun `no list means no rungs, quietly`() {
        assertTrue(MovieBoxMobile.clipVariants(null).isEmpty())
        assertTrue(MovieBoxMobile.clipVariants(JSONArray("[]")).isEmpty())
    }
}
