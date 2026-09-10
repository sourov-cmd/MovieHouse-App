package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Row
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The main page must come back the way it was left. These are the rules that make
 * that true; the bug the owner reported was each of them being false.
 */
class HomeMemoryTest {

    private fun cards(from: Int, to: Int) = (from..to).map { Card(id = it, title = "t$it") }
    private fun row(id: String, next: Int? = 2) =
        Row(id = id, title = id, items = cards(1, 20), hasMore = next != null, nextPage = next)

    @Before
    fun clean() {
        HomeMemory.clear()
        HomeMemory.syncFamilyMode(false)
    }

    @Test
    fun `a shelf nobody scrolled starts where the feed says`() {
        val r = row("trending")
        assertTrue(HomeMemory.extraPagesOf(r.id).isEmpty())
        assertEquals(2, HomeMemory.nextPageOf(r))
    }

    @Test
    fun `pages appended while scrolling are still there on the way back`() {
        val r = row("trending")
        HomeMemory.remember(r.id, listOf(cards(21, 40), cards(41, 60)), 4)
        assertEquals(2, HomeMemory.extraPagesOf(r.id).size)
        assertEquals(40, HomeMemory.extraPagesOf(r.id).flatten().size)
        assertEquals(4, HomeMemory.nextPageOf(r))
    }

    @Test
    fun `a shelf that ended is not asked again`() {
        val r = row("top10")
        HomeMemory.remember(r.id, listOf(cards(21, 26)), null)
        assertNull(HomeMemory.nextPageOf(r))
    }

    @Test
    fun `each shelf remembers only its own pages`() {
        HomeMemory.remember("trending", listOf(cards(21, 40)), 3)
        assertTrue(HomeMemory.extraPagesOf("bangla").isEmpty())
        assertEquals(20, HomeMemory.extraPagesOf("trending").flatten().size)
    }

    @Test
    fun `turning Family mode on throws the memory away`() {
        HomeMemory.extraRows["bangla"] = row("bangla")
        HomeMemory.remember("trending", listOf(cards(21, 40)), 3)

        HomeMemory.syncFamilyMode(true)

        assertTrue(HomeMemory.extraRows.isEmpty())
        assertTrue(HomeMemory.extraPagesOf("trending").isEmpty())
        assertEquals(2, HomeMemory.nextPageOf(row("trending")))
    }

    @Test
    fun `Family mode staying as it is keeps the memory`() {
        HomeMemory.extraRows["bangla"] = row("bangla")
        HomeMemory.syncFamilyMode(false)
        HomeMemory.syncFamilyMode(false)
        assertEquals(1, HomeMemory.extraRows.size)
    }
}
