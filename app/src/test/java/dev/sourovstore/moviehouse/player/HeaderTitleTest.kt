package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.headerTitle
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * THE NAME OVER THE PICTURE IS THE NAME OF WHAT IS PLAYING (2026-11-06)
 * =============================================================================
 * The full screen's header used to print the title exactly as it was opened,
 * for ever: switch Hindi to Tamil and the name at the top never followed,
 * while every other surface told the truth. headerTitle rebuilds the name
 * from the playing copy.
 */
class HeaderTitleTest {

    @Test
    fun `the playing edition is named`() {
        assertEquals("Dead-End Job [Tamil]", headerTitle("Dead-End Job", "Tamil"))
        assertEquals("Dead-End Job [Hindi]", headerTitle("Dead-End Job", "Hindi"))
    }

    @Test
    fun `a switch swaps the bracket instead of stacking it`() {
        assertEquals("Dead-End Job [Tamil]", headerTitle("Dead-End Job [Hindi]", "Tamil"))
        assertEquals("Dead-End Job [Hindi]", headerTitle("Dead-End Job [Hindi]", "Hindi"))
    }

    @Test
    fun `the original wears no bracket`() {
        assertEquals("Dead-End Job", headerTitle("Dead-End Job [Hindi]", "Original"))
        assertEquals("Dead-End Job", headerTitle("Dead-End Job", null))
        assertEquals("Dead-End Job", headerTitle("Dead-End Job", ""))
    }

    @Test
    fun `a print marker is part of the name and stays`() {
        assertEquals("Some Film [HD] [Hindi]", headerTitle("Some Film [HD]", "Hindi"))
        assertEquals("Some Film [HD]", headerTitle("Some Film [HD] [Hindi]", "Original"))
    }
}
