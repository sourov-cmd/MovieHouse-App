package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.player.DragSide
import dev.sourovstore.moviehouse.ui.player.playerGestures
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Press and hold to run at speed. A finger held perfectly still sends no further pointer
 * events, so the old engine, which only looked at the clock when an event arrived, could
 * never fire it. That is why holding did nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HoldToSpeedTest {

    @get:Rule val rule = createComposeRule()

    @Test
    fun holdingStillStartsAndEndsTheSpeedUp() {
        var on = 0
        var off = 0
        rule.mainClock.autoAdvance = false
        rule.setContent {
            Box(
                Modifier.size(400.dp, 200.dp).background(Color.Black).testTag("surface")
                    .playerGestures(
                        enabled = true,
                        onVerticalDrag = { _: DragSide, _: Float, _: Float -> },
                        onZoom = {},
                        onDoubleTap = {},
                        onSingleTap = {},
                        onHold = { h -> if (h) on++ else off++ },
                        onGestureEnd = {},
                    )
            )
        }
        rule.mainClock.advanceTimeBy(50)
        rule.onNodeWithTag("surface").performTouchInput { down(Offset(width * 0.5f, height * 0.5f)) }
        // Hold, without moving a pixel.
        repeat(12) { rule.mainClock.advanceTimeBy(100) }
        assertTrue("press and hold never fired", on >= 1)
        rule.onNodeWithTag("surface").performTouchInput { up() }
        rule.mainClock.advanceTimeBy(200)
        assertTrue("speed was never returned to normal", off >= 1)
    }
}
