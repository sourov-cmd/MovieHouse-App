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

    private companion object {
        /**
         * ফাইল নামার আগে বা নেট না থাকলে এই লেখাটাই পাতায় থাকে, আসে সার্ভারের
         * `app_config.release_notes` থেকে। মালিকের নিয়ম (২০২৬-০৯-০৮): ইউজারের ভাষা
         * = অ্যাপের ভাষা, তাই ইংরেজি; আর ডেভেলপারকে রিপোর্ট করার ঢঙে নয়।
         */
        const val LIVE_NOTES = """What's new in MovieHouse 1.0.3

• Audio language — choose from every track a title actually includes, with 5.1, 7.1 and Dolby marked.
• Playback speed — 0.25x to 2x, and a press-and-hold to skim ahead.
• Fill the screen — clear the black bars around a title and use the whole display.
• A short on-screen guide shows you every player gesture the first time you watch.
• Stronger protection for your account and your session.
• A What's new page with the screens each update changed, plus Telegram and Facebook support in Settings."""
    }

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
                    // হুবহু সার্ভারের app_config.release_notes — লাইভে যা আছে, ছবিতেও তাই।
                    notesFallback = LIVE_NOTES,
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
