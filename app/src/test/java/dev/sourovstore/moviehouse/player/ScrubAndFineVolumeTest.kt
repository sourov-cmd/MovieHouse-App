package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.player.FineVolume
import dev.sourovstore.moviehouse.ui.player.playerGestures
import dev.sourovstore.moviehouse.ui.player.seekSpanMs
import dev.sourovstore.moviehouse.ui.player.seekTargetMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The two player complaints from 2026-09-11, as tests.
 *
 * "Swiping across the screen does nothing" and "the volume moves five to seven notches at
 * a time". Both are arithmetic plus one pointer path, so both can be proven here rather
 * than on a handset.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScrubAndFineVolumeTest {

    @get:Rule val rule = createComposeRule()

    // ---------------------------------------------------------------- scrubbing

    @Test
    fun `a sideways drag is reported to the player`() {
        var lastDx = 0f
        var width = 0f
        rule.setContent {
            Box(
                Modifier.size(400.dp, 200.dp).background(Color.Black).testTag("surface")
                    .playerGestures(
                        enabled = true,
                        onVerticalDrag = { _, _, _ -> },
                        onZoom = {},
                        onDoubleTap = {},
                        onSingleTap = {},
                        onHold = {},
                        onGestureEnd = {},
                        onHorizontalDrag = { dx, w -> lastDx = dx; width = w },
                    )
            ) { Box(Modifier.fillMaxSize()) }
        }
        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(this.width * 0.5f, this.height * 0.5f))
            moveBy(Offset(60f, 0f))
            moveBy(Offset(60f, 0f))
            up()
        }
        rule.waitForIdle()
        assertTrue("no sideways drag was reported: $lastDx", lastDx > 100f)
        assertTrue("the engine reported no width", width > 0f)
    }

    @Test
    fun `a vertical drag is still a vertical drag`() {
        var horizontal = 0f
        var vertical = 0f
        rule.setContent {
            Box(
                Modifier.size(400.dp, 200.dp).background(Color.Black).testTag("surface")
                    .playerGestures(
                        enabled = true,
                        onVerticalDrag = { _, up, _ -> vertical += up },
                        onZoom = {},
                        onDoubleTap = {},
                        onSingleTap = {},
                        onHold = {},
                        onGestureEnd = {},
                        onHorizontalDrag = { dx, _ -> horizontal = dx },
                    )
            ) { Box(Modifier.fillMaxSize()) }
        }
        rule.onNodeWithTag("surface").performTouchInput {
            down(Offset(this.width * 0.8f, this.height * 0.8f))
            moveBy(Offset(0f, -80f))
            up()
        }
        rule.waitForIdle()
        assertTrue("the vertical drag was lost: $vertical", vertical > 50f)
        assertEquals("a vertical drag must not scrub", 0f, horizontal, 0.01f)
    }

    @Test
    fun `dragging the full width covers a share of the running time, clamped at both ends`() {
        // A 30-minute episode: a sixth of it, so the whole width is 5 minutes.
        assertEquals(5 * 60_000L, seekSpanMs(30 * 60_000L))
        // A 6-minute clip would give 1 minute exactly; the floor never lets it go below that.
        assertEquals(60_000L, seekSpanMs(6 * 60_000L))
        // Anything long is capped at 10 minutes per screen width, so a feature film stays
        // controllable: a full drag moves ten minutes, not an hour.
        assertEquals(600_000L, seekSpanMs(2 * 60 * 60_000L))
        assertEquals(600_000L, seekSpanMs(12 * 60 * 60_000L))
    }

    @Test
    fun `a scrub lands where the drag points and never outside the film`() {
        val duration = 2 * 60 * 60_000L                  // 2 hours, so the span is 10 minutes
        val from = 60 * 60_000L                          // an hour in
        // Half the width forward = half the span = 5 minutes.
        assertEquals(from + 5 * 60_000L, seekTargetMs(from, 500f, 1000f, duration))
        assertEquals(from - 5 * 60_000L, seekTargetMs(from, -500f, 1000f, duration))
        // Dragging far past the end stops at the end, and past the start stops at zero.
        assertEquals(duration, seekTargetMs(duration - 1000L, 9000f, 1000f, duration))
        assertEquals(0L, seekTargetMs(1000L, -9000f, 1000f, duration))
        // Unknown duration must not seek anywhere at all.
        assertEquals(from, seekTargetMs(from, 500f, 1000f, 0L))
    }

    // ------------------------------------------------------------- fine volume

    @Test
    fun `the level splits into a system step and the gain under it`() {
        // 15 steps, level 0.5: step 8 of 15 is 0.533, so the player trims it back to 0.5.
        val (step, gain) = FineVolume.split(0.5f, 15)
        assertEquals(8, step)
        assertEquals(0.5f, step * gain / 15f, 0.001f)
    }

    @Test
    fun `a small drag changes the level even on a device with few steps`() {
        // The reported fault: 7 steps, so one step is a seventh of the range at a time.
        val v = FineVolume(7, 0.5f)
        v.drag(8f, 1000f)                        // a tenth of a step's worth of movement
        val moved = v.level
        assertTrue("a small drag did nothing: $moved", moved > 0.5f && moved < 0.52f)
        val (step, gain) = FineVolume.split(moved, 7)
        assertEquals(moved, step * gain / 7f, 0.001f)
    }

    @Test
    fun `the level cannot leave the range, and silence really is silence`() {
        val v = FineVolume(15, 0.9f)
        v.drag(10_000f, 1000f)
        assertEquals(1f, v.level, 0.0001f)
        v.drag(-10_000f, 1000f)
        assertEquals(0f, v.level, 0.0001f)
        assertEquals(0 to 0f, FineVolume.split(0f, 15))
    }

    @Test
    fun `a full screen drag covers the whole range once, not several times over`() {
        val v = FineVolume(15, 0f)
        v.drag(800f, 1000f)                      // 80% of the height
        assertEquals(1f, v.level, 0.0001f)
    }
}
