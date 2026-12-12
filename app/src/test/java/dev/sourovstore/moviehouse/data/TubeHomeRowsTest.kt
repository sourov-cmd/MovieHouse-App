package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Home rows grouping, checked directly — no Android, no network:
 * consecutive Shorts stand as one shelf, everything else stands as
 * its own row, in feed order.
 */
class TubeHomeRowsTest {

    private fun video(id: String, short: Boolean = false) = TubeFeedItem.Video(
        TubeVideo(
            videoId = id,
            title = "Video $id",
            channelName = "Channel",
            channelId = null,
            thumbnailUrl = null,
            durationText = null,
            viewCountText = null,
            publishedText = null,
            isShort = short,
        ),
    )

    @Test
    fun `a run of shorts becomes one shelf between ordinary rows`() {
        val rows = TubeHomeRows.group(
            listOf(
                video("a"),
                video("s1", short = true),
                video("s2", short = true),
                video("s3", short = true),
                video("b"),
            ),
        )
        assertEquals(3, rows.size)
        assertTrue(rows[0] is TubeHomeRow.Item)
        val shelf = rows[1] as TubeHomeRow.Shorts
        assertEquals(listOf("s1", "s2", "s3"), shelf.videos.map { it.videoId })
        assertTrue(rows[2] is TubeHomeRow.Item)
    }

    @Test
    fun `a lone short stays an ordinary row`() {
        val rows = TubeHomeRows.group(
            listOf(video("a"), video("s1", short = true), video("b")),
        )
        assertEquals(3, rows.size)
        assertTrue(rows.all { it is TubeHomeRow.Item })
    }

    @Test
    fun `channel and playlist rows break a run and stand as themselves`() {
        val rows = TubeHomeRows.group(
            listOf(
                video("s1", short = true),
                video("s2", short = true),
                TubeFeedItem.Channel(TubeChannel("UCx", "Channel", null, null, null)),
                video("s3", short = true),
                video("s4", short = true),
            ),
        )
        assertEquals(3, rows.size)
        assertEquals(
            listOf("s1", "s2"),
            (rows[0] as TubeHomeRow.Shorts).videos.map { it.videoId },
        )
        assertTrue((rows[1] as TubeHomeRow.Item).item is TubeFeedItem.Channel)
        assertEquals(
            listOf("s3", "s4"),
            (rows[2] as TubeHomeRow.Shorts).videos.map { it.videoId },
        )
    }

    @Test
    fun `no shorts and empty feeds group to plain rows`() {
        assertEquals(0, TubeHomeRows.group(emptyList()).size)
        val rows = TubeHomeRows.group(listOf(video("a"), video("b")))
        assertEquals(2, rows.size)
        assertTrue(rows.all { it is TubeHomeRow.Item })
    }
}
