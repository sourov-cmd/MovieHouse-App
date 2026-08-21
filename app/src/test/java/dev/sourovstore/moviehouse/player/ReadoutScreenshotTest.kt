package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.ui.player.GaugeReadout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the gesture read-outs and writes them out, so they can be looked at. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h240dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadoutScreenshotTest {

    private fun shoot(name: String, label: String, value: Float) {
        captureRoboImage("build/screenshots/$name.png") {
            Box(Modifier.size(420.dp, 240.dp).background(Color(0xFF0B0B0B)), Alignment.Center) {
                GaugeReadout(label, value)
            }
        }
    }

    @Test fun volumeReadout() = shoot("readout_volume", "Volume", 0.60f)
    @Test fun brightnessReadout() = shoot("readout_brightness", "Brightness", 0.35f)
    @Test fun zoomReadout() = shoot("readout_zoom", "Zoom", 0.45f)
}
