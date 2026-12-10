package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Home filter chips, checked directly — no Android, no network: the
 * filter is pure logic over feed rows, so the tests run on the plain
 * JUnit runner.
 */
class TubeHomeChipsTest {

    private fun video(
        id: String,
        published: String? = null,
        live: Boolean = false,
    ) = TubeFeedItem.Video(
        TubeVideo(
            videoId = id,
            title = "Video $id",
            channelName = "Channel",
            channelId = null,
            thumbnailUrl = null,
            durationText = null,
            viewCountText = null,
            publishedText = published,
            isLive = live,
        ),
    )

    private val feed = listOf(
        video("old", "2 years ago"),
        video("seen", "1 day ago"),
        TubeFeedItem.Channel(TubeChannel("UCx", "Channel", null, null, null)),
        video("fresh", "3 hours ago"),
        video("live1", null, live = true),
        video("week", "1 week ago"),
        video("month", "1 month ago"),
    )

    private fun ids(rows: List<TubeFeedItem>): List<String> =
        rows.filterIsInstance<TubeFeedItem.Video>().map { it.video.videoId }

    @Test
    fun `all keeps every row kind in feed order`() {
        assertEquals(feed, TubeHomeChips.filter(feed, TubeHomeChip.ALL, setOf("seen")))
    }

    @Test
    fun `new to you drops watched videos and non-video rows`() {
        assertEquals(
            listOf("old", "fresh", "live1", "week", "month"),
            ids(TubeHomeChips.filter(feed, TubeHomeChip.NEW_TO_YOU, setOf("seen"))),
        )
    }

    @Test
    fun `watched keeps only the history videos`() {
        assertEquals(
            listOf("seen"),
            ids(TubeHomeChips.filter(feed, TubeHomeChip.WATCHED, setOf("seen", "gone"))),
        )
    }

    @Test
    fun `live keeps only the live rows`() {
        assertEquals(
            listOf("live1"),
            ids(TubeHomeChips.filter(feed, TubeHomeChip.LIVE, emptySet())),
        )
    }

    @Test
    fun `recently uploaded keeps the last seven days, newest first`() {
        // 3 hours, then 1 day, then exactly 1 week; the month and the
        // years fall outside, and a row with no age is never guessed in.
        assertEquals(
            listOf("fresh", "seen", "week"),
            ids(TubeHomeChips.filter(feed, TubeHomeChip.RECENTLY_UPLOADED, emptySet())),
        )
    }

    @Test
    fun `a streamed prefix still reads its age`() {
        val rows = listOf(video("s", "Streamed 2 days ago"))
        assertEquals(
            listOf("s"),
            ids(TubeHomeChips.filter(rows, TubeHomeChip.RECENTLY_UPLOADED, emptySet())),
        )
    }
}
