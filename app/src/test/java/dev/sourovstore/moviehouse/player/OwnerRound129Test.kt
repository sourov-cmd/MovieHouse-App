package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.ui.home.HomeShelves
import dev.sourovstore.moviehouse.ui.player.pageMayAutoPlay
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE OWNER'S 2026-09-21 VERDICT, AS TESTS
 * =============================================================================
 * The four defects he found in 1.2.14 on his own phone, each with the measurement it is
 * checked against. Nothing here is a preference of mine.
 *
 *  - the tab he asked for did not appear, because the gateway's older answer was used whole;
 *  - the front page carried more rows of shorts than the eight he listed;
 *  - Back put the PREVIOUS video back on screen and did it again on every press;
 *  - and the band above the billboard showed artwork from a title that was not on screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OwnerRound129Test {

    // ───────────────── the gateway may add tabs and rows, but never take them away
    /*
     * Measured with his own User-Agent against his own gateway: `GET /v1/mb-recipe` answers
     * `version 4`, 18 tabs, 185 rails, no shorttv; the recipe inside the shipped app carries
     * 19 tabs and 191 rails including it and its six Mini TV rows. The network answer is what
     * the app used, so the tab he asked for was overwritten on the first launch.
     */
    @Test
    fun `a served recipe may add to the shipped one but never remove from it`() {
        val shipped = JSONObject(
            """{"version":4,
                "tabs":[{"id":"home","title":"Home"},{"id":"shorttv","title":"ShortTV","srcTab":13}],
                "rails":[{"id":"h-trend-movie","title":"Trending Movies","subjectType":1,"tab":"home"},
                         {"id":"st-mini-bn","title":"Mini TV in Bengali","subjectType":7,"tab":"shorttv"}]}"""
        )
        val served = JSONObject(
            """{"version":4,
                "tabs":[{"id":"home","title":"Home"}],
                "rails":[{"id":"h-trend-movie","title":"Trending Movies","subjectType":1,"tab":"home"}]}"""
        )
        val out = MovieBoxClient.mergeShipped(served, shipped)

        val tabs = out.getJSONArray("tabs")
        assertEquals(2, tabs.length())
        // The served tab keeps its own place and its own definition, untouched.
        assertEquals("home", tabs.getJSONObject(0).getString("id"))
        assertEquals("shorttv", tabs.getJSONObject(1).getString("id"))
        assertEquals(13, tabs.getJSONObject(1).getInt("srcTab"))

        val rails = out.getJSONArray("rails")
        assertEquals(2, rails.length())
        assertEquals("h-trend-movie", rails.getJSONObject(0).getString("id"))
        assertEquals("st-mini-bn", rails.getJSONObject(1).getString("id"))

        // And it is idempotent: a second pass over the same answer adds nothing again.
        val again = MovieBoxClient.mergeShipped(out, shipped)
        assertEquals(2, again.getJSONArray("tabs").length())
        assertEquals(2, again.getJSONArray("rails").length())
    }

    @Test
    fun `a gateway answer that already carries the tab is the one that stands`() {
        val shipped = JSONObject("""{"version":4,"tabs":[{"id":"shorttv","title":"ShortTV"}],"rails":[]}""")
        val served = JSONObject(
            """{"version":4,"tabs":[{"id":"shorttv","title":"ShortTV as they serve it"}],"rails":[]}"""
        )
        val out = MovieBoxClient.mergeShipped(served, shipped)
        assertEquals(1, out.getJSONArray("tabs").length())
        // The live recipe is the authority for anything it already defines.
        assertEquals(
            "ShortTV as they serve it",
            out.getJSONArray("tabs").getJSONObject(0).getString("title"),
        )
    }

    @Test
    fun `an answer that arrives without the lists is left exactly as it is`() {
        val shipped = JSONObject("""{"version":4,"tabs":[{"id":"shorttv","title":"ShortTV"}],"rails":[]}""")
        val served = JSONObject("""{"version":4}""")
        val out = MovieBoxClient.mergeShipped(served, shipped)
        // Nothing is invented either: an answer with no list of tabs stays without one.
        assertEquals(4, out.getInt("version"))
        assertFalse(out.has("tabs"))
    }

    // ───────────────── on the front page only a shelf he named draws as a row of shorts
    /*
     * His words: *“শর্ট ভিডিও এতো ব্র … আমি যেগুলো বলেছি সেগুলোর বাইটেও রাখছেন কেনো?”* — 1.2.14
     * only DROPPED unnamed short-drama shelves, while a shelf of shorts of the other kind was
     * still DRAWN as a row of shorts, because the two questions were asked separately.
     */
    @Test
    fun `on home only a named shelf draws as a row of shorts`() {
        assertTrue(HomeShelves.drawsAsClipsRow("home", "Hot Short TV", 7))
        assertTrue(HomeShelves.drawsAsClipsRow("home", "🔥Hot Short TV", 7))
        // Not one of the eight, so it draws as the ordinary shelf of posters it is.
        assertFalse(HomeShelves.drawsAsClipsRow("home", "Netflix WWE Live & Replay", 9))
        assertFalse(HomeShelves.drawsAsClipsRow("home", "Gems for you", 1))
    }

    @Test
    fun `every other tab is untouched by that rule`() {
        // Their own ShortTV tab is made of rows of shorts; every one of them opens the clips.
        assertTrue(HomeShelves.drawsAsClipsRow("shorttv", "Mini TV in Bengali", 7))
        assertTrue(HomeShelves.drawsAsClipsRow("shorttv", "Trending Now", 7))
        assertFalse(HomeShelves.drawsAsClipsRow("shorttv", "Bollywood", 1))
    }

    @Test
    fun `the trim still keeps all eight of his shelves and never invents one`() {
        val eight = listOf(
            "🔥Hot Short TV", "Movies in Minutes", "K-Drama Shorts", "Cricket Viral Shorts",
            "Hot Movie Roundup", "Shorts", "Anime Shorts", "Late-night Shorts",
        ).map { MovieBoxClient.Rail(id = it, title = it, subjectType = 7, tab = "home") }
        val unnamed = MovieBoxClient.Rail(
            id = "x", title = "Some Other Shorts", subjectType = 7, tab = "home",
        )
        val otherKind = MovieBoxClient.Rail(
            id = "y", title = "Netflix WWE Live & Replay", subjectType = 9, tab = "home",
        )
        val grid = MovieBoxClient.Rail(id = "z", title = "Bollywood", subjectType = 1, tab = "home")

        val out = HomeShelves.forTab("home", eight + unnamed + otherKind + grid)
        // All eight, plus the two rows that are not shorts of the kind the trim reaches.
        assertEquals(10, out.size)
        assertFalse(out.any { it.title == "Some Other Shorts" })
        assertTrue(out.any { it.title == "Netflix WWE Live & Replay" })
        assertTrue(out.any { it.title == "Bollywood" })
    }

    // ───────────────── Back shrinks the film, and the page beneath it stays still
    /*
     * His words: *“একটা ভিডিও চালু করার পর আবার আরেকটা চালু করে Back দিলে আবার আগের ভিডিওতে ফিরে
     * যায় … এভাবে চলতেই থাকে”*. The page that comes forward opened its own stream by itself, so
     * it took the picture out of the floating window and put the previous video back.
     */
    @Test
    fun `a page under the floating window starts nothing of its own`() {
        assertFalse(pageMayAutoPlay(floatingLive = true, floatingId = 11, pageId = 22))
    }

    @Test
    fun `a page that owns the live film still starts normally`() {
        assertTrue(pageMayAutoPlay(floatingLive = true, floatingId = 11, pageId = 11))
    }

    @Test
    fun `with nothing in the floating window every page starts as it always did`() {
        assertTrue(pageMayAutoPlay(floatingLive = false, floatingId = null, pageId = 22))
        assertTrue(pageMayAutoPlay(floatingLive = true, floatingId = null, pageId = 22))
    }
}
