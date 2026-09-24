package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.MovieBoxClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * THE MAIN PAGE COMES BACK THE WAY IT WAS LEFT — ALL OF IT
 * =============================================================================
 * THE OWNER, 2026-09-24: *“Homepage থেকে K-Drama এর কোনো ভিডিও চালু করেছি বা … K-Drama
 * ক্যাটাগরির Poster গুলো Swipe করে করে কিছুদূর গিয়ে কোনো ভিডিও চালু করার পরে Back করলে দেখি
 * Homepage এর যে যায়গায় ছিলাম সে যায়গায় না থেকে অন্য কথাও চলে গেছে”*.
 *
 * The height was being restored against a page that had changed underneath it: this tab's
 * shelves and its billboard were composition-scoped, so opening a title threw them away and
 * the page came back shorter, while every shelf had forgotten how far it had been swiped.
 * [HomeMemoryTest] covers the older home page; this covers the one the app actually draws.
 */
class MbHomePositionTest {

    private fun rail(id: String) = MovieBoxClient.Rail(id = id, title = id, subjectType = 1, tab = "home")

    @Before
    fun clean() {
        MbHomeMemory.clear()
        MbHomeMemory.syncFamilyMode(false)
        MbMemory.clear()
        MbMemory.syncFamilyMode(false)
    }

    @Test
    fun `a tab's shelves survive opening a title`() {
        assertTrue(MbHomeMemory.needsShelves("kdrama"))
        MbHomeMemory.rememberShelves("kdrama", listOf(rail("a"), rail("b"), rail("c")))
        // The page is composed again on the way back: it does not ask for them again and it
        // is the same three shelves, so the saved height means what it meant.
        assertFalse(MbHomeMemory.needsShelves("kdrama"))
        assertEquals(3, MbHomeMemory.shelves["kdrama"]?.size)
        // An empty answer never replaces a page that has shelves.
        MbHomeMemory.rememberShelves("kdrama", emptyList())
        assertEquals(3, MbHomeMemory.shelves["kdrama"]?.size)
    }

    @Test
    fun `shelves are read again once they are stale`() {
        val now = 1_000_000_000L
        MbHomeMemory.rememberShelves("kdrama", listOf(rail("a")), now = now)
        assertFalse(MbHomeMemory.needsShelves("kdrama", now = now + 60_000L))
        // Six hours is the recipe's own window; past it the tab is read again.
        assertTrue(MbHomeMemory.needsShelves("kdrama", now = now + 7L * 60L * 60L * 1000L))
    }

    @Test
    fun `a shelf remembers how far it was swiped`() {
        assertEquals(0 to 0, MbMemory.rowAt("kdrama#0"))
        MbMemory.rememberRow("kdrama#0", 14, 36)
        assertEquals(14 to 36, MbMemory.rowAt("kdrama#0"))
        // Each sub-tab chip keeps its own place: the id carries the chip.
        assertEquals(0 to 0, MbMemory.rowAt("kdrama#1"))
        // Back at the beginning is not worth keeping, and must not mask a later restore.
        MbMemory.rememberRow("kdrama#0", 0, 0)
        assertEquals(0 to 0, MbMemory.rowAt("kdrama#0"))
    }

    @Test
    fun `the chip a shelf was left on comes back too`() {
        assertEquals(0, MbHomeMemory.groupOf("trending"))
        MbHomeMemory.rememberGroup("trending", 2)
        assertEquals(2, MbHomeMemory.groupOf("trending"))
    }

    @Test
    fun `family mode throws the page away, because it changes what may be on it`() {
        MbHomeMemory.rememberShelves("kdrama", listOf(rail("a")))
        MbHomeMemory.rememberGroup("trending", 3)
        MbMemory.rememberRow("kdrama#0", 9, 12)
        MbHomeMemory.syncFamilyMode(true)
        MbMemory.syncFamilyMode(true)
        assertTrue(MbHomeMemory.needsShelves("kdrama"))
        assertEquals(0, MbHomeMemory.groupOf("trending"))
        assertEquals(0 to 0, MbMemory.rowAt("kdrama#0"))
    }
}
