package dev.sourovstore.moviehouse.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.Pill
import dev.sourovstore.moviehouse.ui.player.SPEED_STEPS
import dev.sourovstore.moviehouse.ui.player.SheetPanel
import dev.sourovstore.moviehouse.ui.player.SheetRow
import dev.sourovstore.moviehouse.ui.player.SheetTitle
import dev.sourovstore.moviehouse.ui.player.audioPillLabel
import dev.sourovstore.moviehouse.ui.player.speedPillLabel
import dev.sourovstore.moviehouse.ui.player.speedRowLabel
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the two new player sheets and the control row, so they can be looked at before
 * anybody ships them. The audio list is the real one a FebBox 4K REMUX carries.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w780dp-h360dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AudioSpeedSheetScreenshotTest {

    private val remux = listOf(
        AudioOption(0, 0, "hin", "Hindi · 5.1 · Dolby", 6, true),
        AudioOption(0, 1, "eng", "English", 2, false),
        AudioOption(0, 2, "tam", "Tamil", 2, false),
        AudioOption(0, 3, "tel", "Telugu", 2, false),
        AudioOption(0, 4, "ben", "Bengali · 5.1", 6, false),
        AudioOption(0, 5, "und", "Original", 2, false),
    )

    @Test
    fun `audio sheet`() {
        captureRoboImage("build/screenshots/sheet_audio.png") {
            Box(Modifier.size(780.dp, 360.dp).background(Color(0xFF0B0B0B))) {
                SheetPanel(onClose = {}) {
                    SheetTitle("Audio")
                    remux.forEach { a -> SheetRow(a.label, a.selected) {} }
                    Text(
                        "Read from the running file. The language you pick is kept when you change server.",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    @Test
    fun `speed sheet`() {
        captureRoboImage("build/screenshots/sheet_speed.png") {
            Box(Modifier.size(780.dp, 360.dp).background(Color(0xFF0B0B0B))) {
                SheetPanel(onClose = {}) {
                    SheetTitle("Playback speed")
                    SPEED_STEPS.forEach { v -> SheetRow(speedRowLabel(v), v == 1.5f) {} }
                    Text(
                        "Applies to this film and the next one. Press and hold anywhere on the picture for 2x while you hold.",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    @Test
    fun `control row with both new pills`() {
        captureRoboImage("build/screenshots/pill_row.png") {
            Box(Modifier.size(780.dp, 96.dp).background(Color(0xFF0B0B0B)), Alignment.CenterEnd) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("1:12:04", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Normal)
                    Pill("Episodes") {}
                    Pill("Subtitles · BN") {}
                    Pill(speedPillLabel(1.5f)) {}
                    Pill(audioPillLabel(remux)) {}
                    Pill("Auto") {}
                    Pill("FebBox") {}
                }
            }
        }
    }
}
