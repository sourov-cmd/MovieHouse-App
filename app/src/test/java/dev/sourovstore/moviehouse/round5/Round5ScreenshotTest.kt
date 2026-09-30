package dev.sourovstore.moviehouse.round5

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.data.OpenSubs
import dev.sourovstore.moviehouse.ui.clips.ClipsSwipeCoachFrame
import dev.sourovstore.moviehouse.ui.player.GaugeReadout
import dev.sourovstore.moviehouse.ui.player.HoldSpeedPillFrame
import dev.sourovstore.moviehouse.ui.player.ScrubPreview
import dev.sourovstore.moviehouse.ui.player.SkipBurstFrame
import dev.sourovstore.moviehouse.ui.player.SubtitleFinderPanel
import dev.sourovstore.moviehouse.ui.player.SubtitleRow
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Round 5 read-outs rendered and written to build/screenshots/r5_*.png, so they are LOOKED
 * AT before the owner gets a build: the white gesture read-outs on a film-like frame (dark
 * and bright band, landscape, his phone's size), the Clips swipe hint at three moments, and
 * the Download subtitle panel filled with the real rows captured for "Awarapan 2 [Hindi]".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w780dp-h360dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Round5ScreenshotTest {

    private val film = Brush.verticalGradient(
        0f to Color(0xFF15181E), 0.45f to Color(0xFF7D8591), 0.6f to Color(0xFFD9D4C8), 1f to Color(0xFF1A1512)
    )

    private fun onFilm(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        captureRoboImage("build/screenshots/r5_$name.png") {
            Box(Modifier.size(780.dp, 360.dp).background(film), Alignment.Center) { content() }
        }
    }

    @Test fun volume60() = onFilm("volume_60") { GaugeReadout("Volume", 0.60f) }
    @Test fun volume0() = onFilm("volume_0") { GaugeReadout("Volume", 0f) }
    @Test fun volume20() = onFilm("volume_20") { GaugeReadout("Volume", 0.20f) }
    @Test fun brightness35() = onFilm("brightness_35") { GaugeReadout("Brightness", 0.35f) }
    @Test fun zoom() = onFilm("zoom") { GaugeReadout("Zoom", 0.25f) }
    @Test fun doubleTapForward() = onFilm("double_tap_fwd") { SkipBurstFrame(1, 20, 0.30f) }
    @Test fun doubleTapBack() = onFilm("double_tap_back") { SkipBurstFrame(-1, 10, 0.12f) }
    @Test fun holdSpeed() = onFilm("hold_2x") {
        Box(Modifier.fillMaxSize().padding(top = 28.dp), Alignment.TopCenter) { HoldSpeedPillFrame("2x", 0.4f) }
    }
    @Test fun scrub() = onFilm("scrub") { ScrubPreview(3_725_000L, 95_000L, 8_460_000L) }

    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    @Test fun clipsCoach() {
        listOf(0.18f to "a", 0.42f to "b", 0.62f to "c").forEach { (p, tag) ->
            captureRoboImage("build/screenshots/r5_clips_coach_$tag.png") {
                Box(
                    Modifier.size(360.dp, 780.dp).background(
                        Brush.verticalGradient(listOf(Color(0xFF3B2A4A), Color(0xFF8A5A44), Color(0xFF1B1B22)))
                    )
                ) { ClipsSwipeCoachFrame(p) }
            }
        }
    }

    @Config(sdk = [34], qualifiers = "w780dp-h420dp-xhdpi")
    @Test fun subtitlePanel() {
        val body = javaClass.classLoader!!.getResourceAsStream("opensubs/search_awarapan2_en.json")!!
            .bufferedReader().use { it.readText() }
        val tracks = OpenSubs.parseSearch(body, "en").map { OpenSubs.track(it) }
        val rows = tracks.mapIndexed { i, t -> SubtitleRow(t, playing = i == 0, done = i == 0 || i == 3, loading = false) }
        captureRoboImage("build/screenshots/r5_subtitle_panel.png") {
            Box(Modifier.size(780.dp, 420.dp).background(Color(0xFF0B0B0B)), Alignment.CenterEnd) {
                Column(
                    Modifier.size(420.dp, 420.dp).background(Color(0xFF1B1D22)).padding(16.dp)
                ) {
                    SubtitleFinderPanel(
                        query = "Awarapan 2 [Hindi]", onQuery = {}, onSearch = {}, searching = false,
                        langs = OpenSubs.LANGS, lang = "en", onLang = {},
                        rows = rows, note = null, onRow = {}, onBack = {},
                    )
                }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Round5MySpaceShotTest {
    @Test fun mySpace() {
        captureRoboImage("build/screenshots/r5_my_space.png") {
            Box(Modifier.size(360.dp, 1400.dp)) {
                dev.sourovstore.moviehouse.ui.profile.ProfileScreen(
                    topInset = 24.dp, bottomInset = 0.dp, onSettings = {}, onNotifications = {},
                )
            }
        }
    }

    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    @Test fun signOutDialog() {
        captureRoboImage("build/screenshots/r5_sign_out.png") {
            Box(Modifier.size(360.dp, 640.dp).background(Color(0xFF0E0E10)), Alignment.Center) {
                androidx.compose.material3.Surface(color = Color.Transparent) {
                    dev.sourovstore.moviehouse.ui.profile.SignOutDialog("you@example.com", {}, {})
                }
            }
        }
    }
}
