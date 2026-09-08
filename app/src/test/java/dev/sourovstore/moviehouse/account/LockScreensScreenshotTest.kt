package dev.sourovstore.moviehouse.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * নতুন দুই পর্দা সত্যিই কেমন দেখায় — ছবি তুলে চোখে দেখে নেওয়ার জন্য।
 * ফোনে বসানোর আগেই ধরা পড়ে যায় লেখা কেটে যাচ্ছে কি না, বোতাম নাগালে আছে কি না।
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockScreensScreenshotTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        AppLock.init(ctx, signedIn = false)
        AppLock.forget()
        AppLock.init(ctx, signedIn = false)
    }

    /** পাসওয়ার্ড বসানোর পর্দা — সাইন-ইনের ঠিক পরে যা দেখা যায়। */
    @Test
    fun `set password screen`() {
        captureRoboImage("build/screenshots/lock_set_password.png") {
            Box(Modifier.size(360.dp, 720.dp).background(Color(0xFF0B0B0B))) {
                SetPasswordScreen(topInset = 24.dp, onDone = {}, onSkip = {})
            }
        }
    }

    /** তালা খোলার পর্দা — ইমেইলটা আসল সংরক্ষিত তালা থেকেই আসে, বানানো নয়। */
    @Test
    fun `unlock screen shows the locked account`() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        AppLock.init(ctx, signedIn = false)
        val ok = AppLock.setPassword("family-night", "tok-live-session", "viewer@example.com", 1L)
        assertTrue("a password must be storable", ok)
        assertTrue(AppLock.hasPassword)
        captureRoboImage("build/screenshots/lock_unlock.png") {
            Box(Modifier.size(360.dp, 640.dp).background(Color(0xFF0B0B0B))) {
                UnlockScreen(topInset = 24.dp, onUnlocked = {}, onUseEmailCode = {})
            }
        }
        // ছবি তোলার পাশাপাশি আসল প্রমাণ: ঠিক পাসওয়ার্ডেই সেশন ফেরে, ভুলটায় নয়।
        assertTrue(AppLock.unlock("wrong-one") == null)
        val back = AppLock.unlock("family-night")
        assertTrue(back?.token == "tok-live-session" && back.email == "viewer@example.com")
        AppLock.forget()
    }
}
