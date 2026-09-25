package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.MovieBoxClient
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * A ROW COMES BACK WHERE HIS FINGER LEFT IT, AND THE PAGE COMES BACK THE SAME SHAPE
 * =============================================================================
 * THE OWNER, 2026-09-24: *“ধরেন K-Drama ক্যাটাগরির Poster গুলো Swipe করে করে কিছুদূর গিয়ে কোনো
 * ভিডিও চালু করার পরে Back করলে দেখি Homepage এর যে যায়গায় ছিলাম সে যায়গায় না থেকে অন্য কথাও চলে
 * গেছে এটা কোনো কথা হলো বলেন”*.
 *
 * Two causes, both “state kept where composition owns it”, and opening a title disposes the
 * home page entirely:
 *  - every poster row's scroll was a `LazyListState` created in `remember`, so each row came
 *    back at poster one;
 *  - the tab's live shelves and its billboard were `remember` too, so the page came back
 *    SHORTER than it left, the restored vertical position landed somewhere else, and a second
 *    later the re-fetch pushed everything down again.
 *
 * Both now live outside composition, which is what these tests pin.
 */
class RailPositionTest {

    @Before
    fun clean() {
        MbMemory.clear()
        MbHomeMemory.shelves.clear()
        MbHomeMemory.banners.clear()
    }

    @Test
    fun `a row nobody touched starts at its first poster`() {
        assertEquals(0 to 0, MbMemory.scrollOf("mb-kdrama"))
    }

    @Test
    fun `the poster a row was left on survives the page being disposed`() {
        // Seven posters along, 34 pixels into the eighth: what a swipe leaves behind.
        MbMemory.rememberScroll("mb-kdrama", 7, 34)
        assertEquals(7 to 34, MbMemory.scrollOf("mb-kdrama"))
        // A second row is its own row, which is the other half of his report — one shelf's
        // swipe must not move another shelf.
        assertEquals(0 to 0, MbMemory.scrollOf("mb-anime"))
        MbMemory.rememberScroll("mb-anime", 2, 0)
        assertEquals(7 to 34, MbMemory.scrollOf("mb-kdrama"))
        assertEquals(2 to 0, MbMemory.scrollOf("mb-anime"))
    }

    @Test
    fun `nonsense is never written down`() {
        MbMemory.rememberScroll("mb-kdrama", 7, 34)
        MbMemory.rememberScroll("mb-kdrama", -1, 0)
        MbMemory.rememberScroll("mb-kdrama", 0, -9)
        assertEquals(7 to 34, MbMemory.scrollOf("mb-kdrama"))
    }

    @Test
    fun `Family Mode clears the places too, because it changes what a row holds`() {
        MbMemory.rememberScroll("mb-kdrama", 7, 34)
        MbMemory.clear()
        assertEquals(0 to 0, MbMemory.scrollOf("mb-kdrama"))
    }

    @Test
    fun `a tab's shelves and billboard are still there on the way back`() {
        val rails = listOf(
            MovieBoxClient.Rail(id = "mb-kdrama", title = "K-Drama", subjectType = 2),
            MovieBoxClient.Rail(id = "mb-anime", title = "Anime", subjectType = 2),
        )
        MbHomeMemory.shelves["tab-tv"] = rails
        MbHomeMemory.banners["tab-tv"] = emptyList<MovieBoxClient.MbBanner>() to 5

        // What the page does when it is composed again: it starts from this memory instead of
        // from nothing, so it is drawn with the same shelves and the same billboard slot.
        val onReturn = LinkedHashMap<String, List<MovieBoxClient.Rail>>().apply {
            putAll(MbHomeMemory.shelves)
        }
        assertEquals(2, onReturn["tab-tv"]?.size)
        assertEquals("K-Drama", onReturn["tab-tv"]?.first()?.title)
        assertEquals(5, MbHomeMemory.banners["tab-tv"]?.second)
    }
}
