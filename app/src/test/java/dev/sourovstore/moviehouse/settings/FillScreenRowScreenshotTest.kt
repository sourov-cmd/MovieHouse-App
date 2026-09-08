package dev.sourovstore.moviehouse.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.ui.settings.Toggle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * সেটিংসের নতুন সারিটা সত্যিই কেমন দেখায় — ফোনের চওড়ায় লেখা কেটে যাচ্ছে কি না,
 * সুইচ ঠিক জায়গায় আছে কি না, সেটা ছবি তুলে নিজের চোখে দেখার জন্য।
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FillScreenRowScreenshotTest {

    @Test
    fun `fill the screen row`() {
        captureRoboImage("build/screenshots/settings_fill_screen.png") {
            Column(Modifier.size(360.dp, 120.dp).background(Color(0xFF0B0B0B))) {
                Toggle(
                    "Fill the screen",
                    "Remove black bars that are part of the file. Picture is never cut off.",
                    true,
                ) {}
                Toggle(
                    "Gestures",
                    "Double tap to skip, hold for speed, slide for volume and brightness.",
                    true,
                ) {}
            }
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
