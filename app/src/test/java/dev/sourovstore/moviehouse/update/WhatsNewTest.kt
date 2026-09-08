package dev.sourovstore.moviehouse.update

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "কী কী নতুন" পাতার ডেটা — যা দেখানো হবে তা যেন সত্যি হয়।
 * ভুল ভার্সনের বদল দেখানো, বা এক পয়েন্টের কার্ডে আরেক পয়েন্টের ছবি বসে যাওয়া —
 * দুটোই এখানে আটকানো।
 */
class WhatsNewTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private val sample = """
    {
      "baseUrl": "https://example.test/shots",
      "releases": [
        {"versionCode": 5, "versionName": "1.0.3", "date": "2026-09-08",
         "highlights": [
           {"title": "Playback speed", "body": "0.25x to 2x.", "shot": "v5-speed.png"},
           {"title": "Audio you can switch", "body": "Only the tracks the file has."},
           {"title": "Absolute", "body": "b", "shot": "https://cdn.test/a.png"}
         ]},
        {"versionCode": 4, "versionName": "1.0.2", "highlights": [{"title": "Fill the screen"}]}
      ],
      "support": {"telegram": "https://t.me/moviehousebdpro", "facebook": "https://facebook.com/moviehousebdpro"}
    }
    """.trimIndent()

    private val doc: WhatsNewDoc get() = json.decodeFromString(sample)

    @Test
    fun `the file parses and keeps the order it was written in`() {
        val d = doc
        assertEquals(2, d.releases.size)
        assertEquals(5, d.releases.first().versionCode)
        assertEquals("Playback speed", d.releases.first().highlights.first().title)
        assertEquals("https://t.me/moviehousebdpro", d.support.telegram)
    }

    @Test
    fun `the release shown is the one being installed, never an older one`() {
        assertEquals(5, pickRelease(doc, 5)?.versionCode)
        assertEquals(4, pickRelease(doc, 4)?.versionCode)
    }

    @Test
    fun `an unknown version falls forward, not backward`() {
        // ফাইলে ৬ নম্বর নেই — তখন পুরনো ৫-এর বদল দেখানো হলে সেটা মিথ্যে হতো।
        assertNull(pickRelease(doc, 6))
        // ৩ নম্বরের ফোন ৪-এর কথা দেখে (তার চেয়ে নতুন সবচেয়ে কাছেরটা), ৫-এর নয়।
        assertEquals(4, pickRelease(doc, 3)?.versionCode)
    }

    @Test
    fun `nothing to show is not a crash`() {
        assertNull(pickRelease(null, 5))
        assertNull(pickRelease(WhatsNewDoc(), 5))
        assertTrue(visibleHighlights(null).isEmpty())
    }

    @Test
    fun `a point without a title is not shown at all`() {
        val r = WhatsNewRelease(
            versionCode = 5,
            highlights = listOf(WhatsNewItem(title = ""), WhatsNewItem(title = "Real")),
        )
        assertEquals(listOf("Real"), visibleHighlights(r).map { it.title })
    }

    @Test
    fun `each card gets its own picture and no card borrows another one`() {
        val d = doc
        val r = pickRelease(d, 5)!!
        val urls = r.highlights.map { shotUrlFor(d, it) }
        assertEquals("https://example.test/shots/v5-speed.png", urls[0])
        assertNull("the audio point has no picture, so it must stay empty", urls[1])
        assertEquals("an absolute url is used as it is", "https://cdn.test/a.png", urls[2])
    }

    @Test
    fun `a relative name without a base url shows no picture rather than a broken one`() {
        val d = WhatsNewDoc(baseUrl = "")
        assertNull(shotUrlFor(d, WhatsNewItem(title = "x", shot = "a.png")))
    }

    @Test
    fun `slashes on both sides do not become a double slash`() {
        val d = WhatsNewDoc(baseUrl = "https://example.test/shots/")
        assertEquals(
            "https://example.test/shots/a.png",
            shotUrlFor(d, WhatsNewItem(title = "x", shot = "/a.png")),
        )
    }
}
