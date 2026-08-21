package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.player.DragSide
import dev.sourovstore.moviehouse.ui.player.VolumeAccumulator
import dev.sourovstore.moviehouse.ui.player.brightnessAfter
import dev.sourovstore.moviehouse.ui.player.playerGestures
import dev.sourovstore.moviehouse.ui.player.zoomAfter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The gestures the owner reported dead, driven for real through Compose's own pointer
 * pipeline. These fail against the previous engine and pass against this one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GestureEngineTest {

    @get:Rule val rule = createComposeRule()

    private class Recorder {
        var volumeUp = 0f
        var brightnessUp = 0f
        var zoom = 1f
        var forwardSkips = 0
        var backSkips = 0
        var taps = 0
        var holds = 0
        var ends = 0
    }

    private fun tap(xFraction: Float) {
        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(width * xFraction, height * 0.5f))
            up()
        }
    }

    private fun harness(r: Recorder) {
        rule.setContent {
            Box(
                Modifier.size(400.dp, 200.dp).background(Color.Black).testTag("surface")
                    .playerGestures(
                        enabled = true,
                        onVerticalDrag = { side, up, _ ->
                            if (side == DragSide.RIGHT) r.volumeUp += up else r.brightnessUp += up
                        },
                        onZoom = { r.zoom *= it },
                        onDoubleTap = { fwd -> if (fwd) r.forwardSkips++ else r.backSkips++ },
                        onSingleTap = { r.taps++ },
                        onHold = { on -> if (on) r.holds++ },
                        onGestureEnd = { r.ends++ },
                    )
            ) { Box(Modifier.fillMaxSize()) }
        }
    }

    @Test
    fun dragOnTheRightHalfReportsVolumeMovement() {
        val r = Recorder()
        harness(r)
        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(width * 0.8f, height * 0.8f))
            moveBy(Offset(0f, -40f))
            moveBy(Offset(0f, -40f))
            moveBy(Offset(0f, -40f))
            up()
        }
        rule.waitForIdle()
        assertTrue("volume drag reported nothing: was ${r.volumeUp}", r.volumeUp > 90f)
        assertEquals(0f, r.brightnessUp, 0.01f)
    }

    @Test
    fun dragOnTheLeftHalfReportsBrightnessMovementBothWays() {
        val r = Recorder()
        harness(r)
        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(width * 0.2f, height * 0.5f))
            moveBy(Offset(0f, -60f))
            up()
        }
        rule.waitForIdle()
        val up = r.brightnessUp
        assertTrue("brightness did not rise: $up", up > 40f)

        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(width * 0.2f, height * 0.2f))
            moveBy(Offset(0f, 60f))
            up()
        }
        rule.waitForIdle()
        // It must come back down again: the complaint was that it rose once and stuck.
        assertTrue("brightness did not fall again: ${r.brightnessUp}", r.brightnessUp < up)
    }

    @Test
    fun twoFingersPinchToZoom() {
        val r = Recorder()
        harness(r)
        rule.onNodeWithTag("surface").performTouchInput {
            down(0, Offset(width * 0.45f, height * 0.5f))
            down(1, Offset(width * 0.55f, height * 0.5f))
            moveTo(0, Offset(width * 0.20f, height * 0.5f))
            moveTo(1, Offset(width * 0.80f, height * 0.5f))
            up(0)
            up(1)
        }
        rule.waitForIdle()
        assertTrue("pinch produced no zoom: ${r.zoom}", r.zoom > 1.5f)
    }

    @Test
    fun doubleTapSkipsForwardOnTheRightAndBackOnTheLeft() {
        val r = Recorder()
        harness(r)
        tap(0.85f)
        tap(0.85f)
        rule.waitForIdle()
        assertEquals(1, r.forwardSkips)

        tap(0.15f)
        tap(0.15f)
        rule.waitForIdle()
        assertEquals(1, r.backSkips)
    }

    @Test
    fun arithmeticMatchesWhatTheViewerExpects() {
        // A full screen drag covers the whole volume range.
        val acc = VolumeAccumulator(15)
        val steps = acc.consume(1000f, 1000f)
        assertTrue("a full screen drag should cross the range, got $steps", steps >= 15)
        // Small movements accumulate instead of being lost.
        val acc2 = VolumeAccumulator(15)
        var total = 0
        repeat(10) { total += acc2.consume(20f, 1000f) }
        assertTrue("small drags never registered: $total", total >= 2)
        // Brightness is clamped, never off and never past full.
        assertEquals(1f, brightnessAfter(0.9f, 5000f, 1000f), 0.001f)
        assertEquals(0.01f, brightnessAfter(0.1f, -5000f, 1000f), 0.001f)
        // Zoom is clamped between one and three.
        assertEquals(3f, zoomAfter(2.5f, 4f), 0.001f)
        assertEquals(1f, zoomAfter(1.2f, 0.1f), 0.001f)
    }
}
