package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The Takeout watch-history.html file, checked directly: entries keep
 * their own channel, ads are skipped, searches come back, a page that
 * is not Takeout activity is refused.
 */
class TubeTakeoutHtmlTest {

    private fun entry(body: String): String =
        "<div class=\"outer-cell mdl-cell\">" +
            "<div class=\"content-cell\">$body</div></div>"

    @Test
    fun `watches keep their channel and order, ads skipped`() {
        val html = entry(
            "Watched <a href=\"https://www.youtube.com/watch?" +
                "v=aaaaaaaaaaa\">Alpha &amp; Omega</a><br>" +
                "<a href=\"https://www.youtube.com/channel/" +
                "UCaaaaaaaaaaaaaaaaaaaaaa\">Alpha Channel</a>",
        ) + entry(
            "Watched <a href=\"https://www.youtube.com/watch?" +
                "v=bbbbbbbbbbb\">Ad Video</a>" +
                "<div class=\"mdl-typography--caption\">" +
                "<b>Products:</b> YouTube<br>" +
                "<b>Details:</b> From Google Ads</div>",
        ) + entry(
            "Watched <a href=\"https://music.youtube.com/watch?" +
                "v=ccccccccccc\">Beta Tune</a><br>" +
                "<a href=\"https://music.youtube.com/channel/" +
                "UCcccccccccccccccccccccc\">Beta Artist</a>",
        )
        val read = TubeTakeoutHtml.decode(html, now = 1_000L)!!
        assertEquals(
            listOf("aaaaaaaaaaa", "ccccccccccc"),
            read.watches.map { it.videoId },
        )
        assertEquals("Alpha & Omega", read.watches[0].title)
        assertEquals("Alpha Channel", read.watches[0].channelName)
        assertEquals("Beta Artist", read.watches[1].channelName)
        assertEquals(1_000L, read.watches[0].watchedAt)
        assertEquals(999L, read.watches[1].watchedAt)
    }

    @Test
    fun `search links give their query back`() {
        val html = entry(
            "Searched for <a href=\"https://www.youtube.com/" +
                "results?search_query=lofi+beats\">lofi beats</a>",
        ) + entry(
            "<a href=\"https://music.youtube.com/search?q=" +
                "night%20drive\">night drive</a>",
        )
        val read = TubeTakeoutHtml.decode(html, now = 5L)!!
        assertEquals(listOf("lofi beats", "night drive"), read.searches)
    }

    @Test
    fun `a page that is not takeout activity is refused`() {
        assertNull(
            TubeTakeoutHtml.decode("<html><body>hello</body></html>", 5L),
        )
    }
}
