package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.ui.player.CoachGesture
import dev.sourovstore.moviehouse.ui.player.CoachGestureFrame
import dev.sourovstore.moviehouse.ui.player.CoachOverlayContent
import dev.sourovstore.moviehouse.ui.player.coachTips
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the hand at chosen moments of each gesture, at the exact size of his phone in
 * landscape, on top of a light background as well as a dark one - a white hand is only
 * useful if it is still readable over a bright picture. Looked at before shipping instead
 * of assumed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w780dp-h360dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoachHandScreenshotTest {

    /** Stand-in for a running film: a bright band so contrast can be judged. */
    private val film = Brush.verticalGradient(
        0f to Color(0xFF101010), 0.45f to Color(0xFFE8E4DA), 1f to Color(0xFF141414)
    )

    @Test
    fun `hand through one gesture`() {
        CoachGesture.entries.forEach { g ->
            listOf(0.15f, 0.35f, 0.55f, 0.80f).forEach { p ->
                captureRoboImage("build/screenshots/coach_${g.name.lowercase()}_${(p * 100).toInt()}.png") {
                    Box(Modifier.size(780.dp, 360.dp).background(film)) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight().background(Color.Black.copy(alpha = 0.42f)))
                        CoachGestureFrame(g, p, Modifier.fillMaxWidth().fillMaxHeight())
                    }
                }
            }
        }
    }

    @Test
    fun `full coach page for every tip`() {
        val tips = coachTips(skipSeconds = 10, holdSpeed = "2x")
        tips.forEachIndexed { i, tip ->
            captureRoboImage("build/screenshots/coach_page_$i.png") {
                Box(Modifier.size(780.dp, 360.dp).background(film)) {
                    CoachOverlayContent(tip = tip, step = i, total = tips.size, progress = 0.45f) {}
                }
            }
        }
    }

    @Test
    fun `hand on a white picture`() {
        captureRoboImage("build/screenshots/coach_on_white.png") {
            Box(Modifier.size(780.dp, 360.dp).background(Color.White)) {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.size(390.dp, 360.dp)) {
                        CoachGestureFrame(CoachGesture.HOLD, 0.45f, Modifier.size(390.dp, 360.dp))
                    }
                    Column(Modifier.size(390.dp, 360.dp).background(Color.Black)) {
                        CoachGestureFrame(CoachGesture.PINCH, 0.55f, Modifier.size(390.dp, 360.dp))
                    }
                }
            }
        }
    }
}
