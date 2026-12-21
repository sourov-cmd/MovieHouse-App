package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Takeout My Activity likes file, checked directly: latest
 * like/dislike per video wins, ads skipped, music marked, wrong
 * shape refused, ZIP entry recognised.
 */
class TubeTakeoutLikesTest {

    @Test
    fun `latest decision wins and ads and watches are skipped`() {
        val json = """
            [
              {"header":"YouTube","title":"Liked Alpha Song",
               "titleUrl":"https://www.youtube.com/watch?v=aaaaaaaaaaa",
               "subtitles":[{"name":"Alpha Channel",
                 "url":"https://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa"}],
               "time":"2026-01-02T00:00:00.000Z"},
              {"header":"YouTube","title":"Disliked Alpha Song",
               "titleUrl":"https://www.youtube.com/watch?v=aaaaaaaaaaa",
               "time":"2026-01-03T00:00:00.000Z"},
              {"header":"YouTube Music","title":"Liked Beta Tune",
               "titleUrl":"https://music.youtube.com/watch?v=bbbbbbbbbbb",
               "subtitles":[{"name":"Beta Artist","url":""}],
               "time":"2026-01-04T00:00:00.000Z"},
              {"header":"YouTube","title":"Liked Ad Video",
               "titleUrl":"https://www.youtube.com/watch?v=ccccccccccc",
               "details":[{"name":"From Google Ads"}],
               "time":"2026-01-05T00:00:00.000Z"},
              {"header":"YouTube","title":"Watched Gamma",
               "titleUrl":"https://www.youtube.com/watch?v=ddddddddddd",
               "time":"2026-01-06T00:00:00.000Z"}
            ]
        """.trimIndent()
        val likes = TubeTakeoutLikes.decode(json)
        assertEquals(1, likes?.size)
        assertEquals("bbbbbbbbbbb", likes?.get(0)?.videoId)
        assertEquals("Beta Tune", likes?.get(0)?.title)
        assertEquals("Beta Artist", likes?.get(0)?.channelName)
        assertTrue(likes?.get(0)?.isMusic == true)
    }

    @Test
    fun `video like keeps channel and is not music`() {
        val json = """
            [{"header":"YouTube","title":"Liked Alpha Song",
              "titleUrl":"https://www.youtube.com/watch?v=aaaaaaaaaaa",
              "subtitles":[{"name":"Alpha Channel",
                "url":"https://www.youtube.com/channel/UCaaaaaaaaaaaaaaaaaaaaaa"}],
              "time":"2026-01-02T00:00:00.000Z"}]
        """.trimIndent()
        val like = TubeTakeoutLikes.decode(json)?.single()
        assertEquals("UCaaaaaaaaaaaaaaaaaaaaaa", like?.channelId)
        assertFalse(like?.isMusic == true)
    }

    @Test
    fun `wrong shape is refused and zip entry is recognised`() {
        assertNull(TubeTakeoutLikes.decode("{\"likes\":[]}"))
        assertNull(TubeTakeoutLikes.decode("not json"))
        assertTrue(
            TubeTakeoutLikes.isMyActivityEntry(
                "Takeout/My Activity/YouTube/MyActivity.json",
            ),
        )
        assertFalse(
            TubeTakeoutLikes.isMyActivityEntry(
                "Takeout/YouTube/history/watch-history.json",
            ),
        )
    }
}
