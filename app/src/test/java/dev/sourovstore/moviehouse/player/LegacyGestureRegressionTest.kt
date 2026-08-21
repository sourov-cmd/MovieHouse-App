package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * Why the volume and brightness drags were dead, kept as a test so it can never come back.
 *
 * This is the previous engine, unchanged: it consumes the pointer change and then asks it
 * how far the finger moved. Compose answers zero for a change that has been consumed, so
 * the drag distance was always zero and neither control ever moved. Brightness appeared to
 * "work once" only because the very first drag wrote the default half brightness into the
 * window before the zero arithmetic took over, which is exactly what was reported.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LegacyGestureRegressionTest {

    @get:Rule val rule = createComposeRule()

    private fun Modifier.legacyGestures(onDrag: (Float) -> Unit): Modifier = pointerInput(Unit) {
        val slop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startY = down.position.y
            var mode = 0
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull() ?: break
                if (!ch.pressed) break
                val dy = ch.position.y - startY
                if (mode == 0 && abs(dy) > slop) mode = 1
                if (mode == 1) {
                    ch.consume()                       // the old order
                    onDrag(-ch.positionChange().y)     // always zero after consume
                }
            }
        }
    }

    @Test
    fun theOldEngineReportedNoMovementAtAll() {
        var travelled = 0f
        rule.setContent {
            Box(
                Modifier.size(400.dp, 200.dp).background(Color.Black).testTag("legacy")
                    .legacyGestures { travelled += it }
            )
        }
        rule.onNodeWithTag("legacy").performTouchInput {
            down(Offset(width * 0.8f, height * 0.8f))
            moveBy(Offset(0f, -40f))
            moveBy(Offset(0f, -40f))
            moveBy(Offset(0f, -40f))
            up()
        }
        rule.waitForIdle()
        assertEquals("the old engine is expected to report nothing", 0f, travelled, 0.001f)
    }
}
