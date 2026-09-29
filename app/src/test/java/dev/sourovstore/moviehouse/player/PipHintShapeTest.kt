package dev.sourovstore.moviehouse.player

import android.graphics.Rect
import dev.sourovstore.moviehouse.ui.player.Pip
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 1.2.34: the platform drops a source-rect hint whose shape is not the window's and then
 * shrinks the whole page into the window. The hint is re-cut to the window's shape.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PipHintShapeTest {

    @Test
    fun aScopeFilmInASixteenByNineBoxGetsATwoToOneHintCentred() {
        // The page's picture box on a 1080-wide phone: 1080 x 608, starting under the status bar.
        val box = Rect(0, 100, 1080, 708)
        val hint = Pip.hintAtAspect(box, Pip.windowAspect(2542f / 1080f))
        assertEquals(1080, hint.width())
        assertEquals(540, hint.height())
        assertEquals(134, hint.top)   // centred: 100 + (608 - 540) / 2
    }

    @Test
    fun aNarrowFilmIsCutFromTheMiddleOfTheBox() {
        val box = Rect(0, 0, 1080, 608)
        val hint = Pip.hintAtAspect(box, 4f / 3f)
        assertEquals(608, hint.height())
        assertEquals(811, hint.width())   // 608 * 4/3 = 810.67, rounded to the nearest pixel
        assertEquals(134, hint.left)      // (1080 - 811) / 2, whole pixels
    }

    @Test
    fun theHintNeverLeavesTheBox() {
        val box = Rect(20, 300, 1060, 885)
        for (a in listOf(0.5f, 1f, 16f / 9f, 2f, 2.39f)) {
            val h = Pip.hintAtAspect(box, a)
            assert(h.left >= box.left && h.top >= box.top && h.right <= box.right && h.bottom <= box.bottom) { "$a -> $h" }
        }
    }
}
