package dev.sourovstore.moviehouse.round6

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.update.ShotContent
import dev.sourovstore.moviehouse.update.WhatsNewDoc
import dev.sourovstore.moviehouse.update.WhatsNewPage
import dev.sourovstore.moviehouse.update.pickRelease
import kotlinx.serialization.json.Json
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The What's new page as the owner saw it (server note only) and as users will see 1.2.39. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Round6ScreenshotTest {

    private val stub: ShotContent = { url, modifier ->
        Box(modifier.background(Color(0xFF1A1A1A)), contentAlignment = Alignment.Center) {
            Text(url.substringAfterLast('/'), color = Color(0xFF8A8A8A), fontSize = 11.sp)
        }
    }

    private fun repoFile(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, path).exists()) dir = dir.parentFile
        return File(requireNotNull(dir), path)
    }

    @Test fun serverNoteOnly() {
        val notes = javaClass.classLoader!!.getResourceAsStream("live_release_notes_2026-09-30.txt")!!
            .bufferedReader().use { it.readText() }
        captureRoboImage("build/screenshots/r6_whatsnew_server_note.png") {
            Box(Modifier.size(360.dp, 1400.dp).background(Color(0xFF0B0B0B))) {
                WhatsNewPage(
                    topInset = 24.dp, bottomInset = 16.dp, heading = "What's new",
                    versionLine = "MovieHouse 1.2.38", doc = null, release = null,
                    notesFallback = notes, onBack = {}, imageContent = stub,
                )
            }
        }
    }

    @Test fun release61() {
        val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
        val doc = json.decodeFromString<WhatsNewDoc>(repoFile("release/whatsnew.json").readText())
        captureRoboImage("build/screenshots/r6_whatsnew_1239.png") {
            Box(Modifier.size(360.dp, 1500.dp).background(Color(0xFF0B0B0B))) {
                WhatsNewPage(
                    topInset = 24.dp, bottomInset = 16.dp, heading = "What's new",
                    versionLine = "MovieHouse 1.2.39", doc = doc, release = pickRelease(doc, 61),
                    notesFallback = "", onBack = {}, imageContent = stub,
                )
            }
        }
    }
}
