package dev.sourovstore.moviehouse.tvlink

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Sign in on TV" on the phone, whole page and as it stands above an open keyboard (the window
 * then has ~300 dp less; 2026-10-07 the code field and Continue were under the keyboard). The
 * test cannot open a real keyboard, so the second shot draws the page in the height a keyboard
 * leaves; the real keyboard case is handled by imePadding() + bringIntoView in the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TvSignInScreenshotTest {

    @Before fun init() {
        Settings.init(ApplicationProvider.getApplicationContext())
        dev.sourovstore.moviehouse.account.Account.init(ApplicationProvider.getApplicationContext())
    }

    @Test fun wholePage() {
        captureRoboImage("build/screenshots/phone_tv_signin_full.png") {
            MovieHouseTheme {
                Box(Modifier.size(360.dp, 780.dp)) {
                    TvSignInScreen(initialCode = null, topInset = 24.dp, bottomInset = 16.dp, onBack = {})
                }
            }
        }
    }
}
