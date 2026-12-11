package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The playlist queue, checked directly — no Android, no network: it is
 * pure logic, so the tests run on the plain JUnit runner.
 */
class TubePlaylistQueueTest {

    private fun video(id: String) = TubeVideo(
        videoId = id,
        title = "Video $id",
        channelName = "Channel",
        channelId = null,
        thumbnailUrl = null,
        durationText = null,
        viewCountText = null,
        publishedText = null,
    )

    private val list = listOf(video("a"), video("b"), video("c"))

    @Test
    fun `next and previous walk the list in its own order`() {
        val q = TubePlaylistQueue.start("My list", list)!!
        assertEquals(1, q.indexOf("b"))
        assertEquals("c", q.nextAfter("b")?.videoId)
        assertEquals("a", q.previousBefore("b")?.videoId)
    }

    @Test
    fun `the ends and outside videos have nowhere to go`() {
        val q = TubePlaylistQueue.start("My list", list)!!
        assertNull(q.previousBefore("a"))
        assertNull(q.nextAfter("c"))
        assertEquals(-1, q.indexOf("z"))
        assertNull(q.nextAfter("z"))
        assertNull(q.previousBefore("z"))
    }

    @Test
    fun `an empty list starts no queue and copies keep the first place`() {
        assertNull(TubePlaylistQueue.start("Empty", emptyList()))
        val q = TubePlaylistQueue.start(
            "Dupes", listOf(video("a"), video("b"), video("a")),
        )!!
        assertEquals(listOf("a", "b"), q.videos.map { it.videoId })
        assertNull(q.nextAfter("b"))
    }

    @Test
    fun `a fetched page grows the queue without repeats`() {
        val q = TubePlaylistQueue.start("Long", list)!!
        val grown = q.extended(listOf(video("c"), video("d"), video("d"), video("e")))
        assertEquals(listOf("a", "b", "c", "d", "e"), grown.videos.map { it.videoId })
        assertEquals("d", grown.nextAfter("c")?.videoId)
        // A page of nothing new leaves the queue as it was.
        assertEquals(grown, grown.extended(listOf(video("a"))))
    }
}
