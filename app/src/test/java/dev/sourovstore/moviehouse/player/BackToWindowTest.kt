package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.backShrinksToWindow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BACK SHRINKS THE FILM, IT DOES NOT WALK BACK THROUGH PAGES
 * =============================================================================
 * THE OWNER, 2026-09-20: *“একটার পর একটা লম্বা ভিডিও খুলে Back দিলে PiP আসে না — আগের ছোটো পর্দার
 * ভিডিওগুলো একটার পর একটা ফিরে আসে”*.
 *
 * The decision used to be read from the full screen player's hand-over flag. Open a second
 * film, come home another way, and that flag was still raised, so every later Back believed
 * the full screen player still owned the picture and walked the stack of earlier watch pages
 * instead of shrinking the film. The decision is now about the page: does the page leaving the
 * top of the stack hold the stream that is live?
 */
class BackToWindowTest {

    @Test
    fun `the live film's own page shrinks to the window`() {
        assertTrue(backShrinksToWindow(true, 9001, "movie", 9001, "movie"))
    }

    @Test
    fun `a page left behind never shrinks anything`() {
        // This is the reported walk: the film is live on a title the page has already left.
        assertFalse(backShrinksToWindow(true, 9001, "movie", 4242, "movie"))
        assertFalse(backShrinksToWindow(true, 9001, "movie", 9001, "tv"))
        assertFalse(backShrinksToWindow(true, null, null, 9001, "movie"))
        assertFalse(backShrinksToWindow(true, 9001, "movie", null, null))
    }

    @Test
    fun `nothing to shrink when nothing is playing`() {
        assertFalse(backShrinksToWindow(false, 9001, "movie", 9001, "movie"))
    }
}
