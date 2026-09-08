package dev.sourovstore.moviehouse.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * আপডেটের পাতাটা সত্যিই কেমন দেখায় — ছবি তুলে নিজের চোখে দেখার জন্য।
 * =============================================================================
 * এখানে আসল `release/whatsnew.json` পড়া হয়, বানানো ডেটা নয়। তাই ফাইলে ভুল লিখলে
 * ছবিতেও ভুল দেখাবে — যা ইউজার দেখবে, ঠিক সেটাই।
 *
 * স্ক্রিনশটের জায়গায় নেটওয়ার্কের ছবি না এনে একটা লেবেল-বসানো বাক্স আঁকা হয়
 * ([ShotContent] slot), কারণ টেস্টে নেট থাকে না। ছবির মাপ-জায়গা তাতেই বোঝা যায়।
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatsNewPageScreenshotTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    private fun realDoc(): WhatsNewDoc {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "release/whatsnew.json").isFile) dir = dir.parentFile
        val f = File(requireNotNull(dir) { "release/whatsnew.json not found" }, "release/whatsnew.json")
        return json.decodeFromString(f.readText())
    }

    /** নেটওয়ার্কের বদলে: ছবির জায়গা + কোন ফাইলটা সেখানে বসবে তার নাম। */
    private val stub: ShotContent = { url, modifier ->
        Box(modifier.background(Color(0xFF1A1A1A)), contentAlignment = Alignment.Center) {
            Text(url.substringAfterLast('/'), color = Color(0xFF8A8A8A), fontSize = 11.sp)
        }
    }

    @Test
    fun `update page, as a v4 phone sees it`() {
        val doc = realDoc()
        val release = pickRelease(doc, 5)
        assertTrue("v5 must be described before it ships", release?.versionCode == 5)
        captureRoboImage("build/screenshots/whatsnew_page.png") {
            Box(Modifier.size(360.dp, 1500.dp).background(Color(0xFF0B0B0B))) {
                WhatsNewPage(
                    topInset = 24.dp,
                    bottomInset = 16.dp,
                    heading = "What's new",
                    versionLine = "MovieHouse 1.0.3",
                    doc = doc,
                    release = release,
                    notesFallback = "",
                    onBack = {},
                    imageContent = stub,
                )
            }
        }
    }

    /** ফাইল না নামলে পাতাটা ফাঁকা থাকে না — সার্ভারের `notes` আর সাপোর্ট থাকেই। */
    @Test
    fun `update page with no network`() {
        captureRoboImage("build/screenshots/whatsnew_offline.png") {
            Box(Modifier.size(360.dp, 640.dp).background(Color(0xFF0B0B0B))) {
                WhatsNewPage(
                    topInset = 24.dp,
                    bottomInset = 16.dp,
                    heading = "What's new",
                    versionLine = "MovieHouse 1.0.3",
                    doc = null,
                    release = null,
                    notesFallback = "Playback speed, audio track switching, and a player that " +
                        "teaches itself. Signing out now really signs you out.",
                    onBack = {},
                    imageContent = stub,
                )
            }
        }
    }

    /** সাপোর্টের দুই বোতাম — ছোট চওড়াতেও লেখা কাটে না। */
    @Test
    fun `support row`() {
        captureRoboImage("build/screenshots/whatsnew_support.png") {
            Box(Modifier.size(360.dp, 140.dp).background(Color(0xFF0B0B0B))) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0B))) {
                    SupportRow("https://t.me/moviehousebdpro", "https://facebook.com/moviehousebdpro")
                }
            }
        }
    }
}
