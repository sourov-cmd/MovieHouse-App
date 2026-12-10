package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The watch page's local Like / Dislike marks, checked directly — no
 * YouTube account is involved: the store only ever holds this device's
 * own mark, one per video.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeReactionStoreTest {

    @Before
    fun setUp() {
        TubeReactionStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeReactionStore.clear()
    }

    @Test
    fun `no mark by default, like marks, the same tap clears`() {
        assertNull(TubeReactionStore.reactionFor("v1"))
        TubeReactionStore.toggle("v1", TubeReaction.LIKE)
        assertEquals(TubeReaction.LIKE, TubeReactionStore.reactionFor("v1"))
        TubeReactionStore.toggle("v1", TubeReaction.LIKE)
        assertNull(TubeReactionStore.reactionFor("v1"))
    }

    @Test
    fun `the opposite mark moves the mark, never both`() {
        TubeReactionStore.toggle("v1", TubeReaction.DISLIKE)
        TubeReactionStore.toggle("v1", TubeReaction.LIKE)
        assertEquals(TubeReaction.LIKE, TubeReactionStore.reactionFor("v1"))
        assertEquals(1, TubeReactionStore.reactions.size)
    }

    @Test
    fun `marks survive a re-init and clear empties them`() {
        TubeReactionStore.toggle("v1", TubeReaction.LIKE)
        TubeReactionStore.toggle("v2", TubeReaction.DISLIKE)
        TubeReactionStore.init(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(TubeReaction.LIKE, TubeReactionStore.reactionFor("v1"))
        assertEquals(TubeReaction.DISLIKE, TubeReactionStore.reactionFor("v2"))
        TubeReactionStore.clear()
        assertEquals(0, TubeReactionStore.reactions.size)
    }

    @Test
    fun `the printed like count gains the viewer's one only when exact`() {
        // No local like: the printed count stands as printed.
        assertEquals("1.2K", tubeLikeCountText("1.2K", likedByViewer = false))
        assertNull(tubeLikeCountText(null, likedByViewer = false))
        // A rounded count cannot honestly gain one; it stays as printed.
        assertEquals("1.2K", tubeLikeCountText("1.2K", likedByViewer = true))
        // An exact count gains the viewer's one.
        assertEquals("346", tubeLikeCountText("345", likedByViewer = true))
        assertEquals("1,235", tubeLikeCountText("1,234", likedByViewer = true))
        // No printed count: the one mark this device knows about.
        assertEquals("1", tubeLikeCountText(null, likedByViewer = true))
        assertEquals("1", tubeLikeCountText("", likedByViewer = true))
    }
}
