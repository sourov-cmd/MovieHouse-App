package dev.sourovstore.moviehouse.ui

import dev.sourovstore.moviehouse.ui.mode.tubeMusicSessionWalk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The song session's queue-walk rule (2026-12-11, background play for
 * Music): the notification offers next only while the queue has
 * somewhere to go, previous always (it restarts at the head), and
 * neither while the next song is still loading.
 */
class TubeBackgroundWalkTest {

    @Test
    fun `next and previous inside the queue`() {
        val walk = tubeMusicSessionWalk(
            loadedIsCurrent = true,
            hasNext = true,
            repeatAll = false,
        )
        assertTrue(walk.next)
        assertTrue(walk.previous)
    }

    @Test
    fun `last song has no next unless repeat-all wraps`() {
        assertFalse(
            tubeMusicSessionWalk(
                loadedIsCurrent = true,
                hasNext = false,
                repeatAll = false,
            ).next
        )
        assertTrue(
            tubeMusicSessionWalk(
                loadedIsCurrent = true,
                hasNext = false,
                repeatAll = true,
            ).next
        )
    }

    @Test
    fun `previous is offered even at the head, as a restart`() {
        assertTrue(
            tubeMusicSessionWalk(
                loadedIsCurrent = true,
                hasNext = false,
                repeatAll = false,
            ).previous
        )
    }

    @Test
    fun `nothing is offered while the next song loads`() {
        val walk = tubeMusicSessionWalk(
            loadedIsCurrent = false,
            hasNext = true,
            repeatAll = true,
        )
        assertFalse(walk.next)
        assertFalse(walk.previous)
    }
}
