package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeWatchHistoryFileTest {
    private val entry = TubeHistoryEntry(
        videoId = "dQw4w9WgXcQ",
        title = "Never Gonna Give You Up",
        channelName = "Rick Astley",
        thumbnailUrl = null,
        watchedAt = 1_700_000_000_000L,
    )

    @Test
    fun `export writes the youtube history shape and reads back`() {
        val json = TubeWatchHistoryFile.encode(listOf(entry))
        assertTrue(json.contains("\"header\":\"YouTube\""))
        assertTrue(
            json.contains(
                "\"titleUrl\":\"https://www.youtube.com/" +
                    "watch?v=dQw4w9WgXcQ\"",
            ),
        )
        assertTrue(json.contains("\"title\":\"Watched Never"))
        val back = TubeWatchHistoryFile.decode(json, now = 5L)
        assertEquals(1, back?.size)
        assertEquals("dQw4w9WgXcQ", back?.first()?.videoId)
        assertEquals("Never Gonna Give You Up", back?.first()?.title)
        assertEquals("Rick Astley", back?.first()?.channelName)
        assertEquals(1_700_000_000_000L, back?.first()?.watchedAt)
    }

    @Test
    fun `takeout details entries are skipped`() {
        val json = """
            [
              {"title":"Watched Ad","titleUrl":"https://www.youtube.com/watch?v=aaaaaaaaaaa","details":[{"name":"From Google Ads"}]},
              {"title":"Watched Real","titleUrl":"https://www.youtube.com/watch?v=bbbbbbbbbbb","subtitles":[{"name":"Chan","url":"https://www.youtube.com/channel/UCx"}],"time":"2023-11-14T22:13:20Z"}
            ]
        """.trimIndent()
        val back = TubeWatchHistoryFile.decode(json, now = 5L)
        assertEquals(listOf("bbbbbbbbbbb"), back?.map { it.videoId })
        assertEquals("Chan", back?.first()?.channelName)
    }

    @Test
    fun `freetube lines read with progress as position`() {
        val text = """
            {"videoId":"ccccccccccc","author":"Chan","authorId":"UCx","title":"Song","timeWatched":1700000000000,"lengthSeconds":200,"watchProgress":0.5}
            {"videoId":"","title":"No id"}
            not json
        """.trimIndent()
        val back = TubeWatchHistoryFile.decode(text, now = 5L)
        assertEquals(1, back?.size)
        assertEquals(100_000L, back?.first()?.positionMs)
        assertEquals(200_000L, back?.first()?.durationMs)
        assertEquals(1_700_000_000_000L, back?.first()?.watchedAt)
    }

    @Test
    fun `other text is refused`() {
        assertNull(TubeWatchHistoryFile.decode("hello", now = 5L))
        assertNull(TubeWatchHistoryFile.decode("", now = 5L))
        assertNull(TubeWatchHistoryFile.decode("not json", now = 5L))
    }
}
