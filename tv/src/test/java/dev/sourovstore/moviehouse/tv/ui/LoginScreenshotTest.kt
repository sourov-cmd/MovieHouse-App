package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.account.LinkStart
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The TV sign-in page at the sizes televisions really report (owner's photo, 2026-10-07: on his
 * set the "Use e-mail and password" button fell below the picture). Each shot is the whole
 * page at that size; the button, the code and the QR must all be inside it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-television-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LoginScreenshotTest {

    private val link = LinkStart(ok = true, code = "K7PQ2M4D", poll = "p", url = "https://account.sourovstore.dev/link?c=K7PQ2M4D")

    private fun shot(w: Int, h: Int, name: String) {
        captureRoboImage("build/screenshots/tv_login_$name.png") {
            MhTvTheme {
                Box(Modifier.size(w.dp, h.dp)) {
                    PhoneSignInPage(link = link, trouble = null, emailFocus = FocusRequester(), onUseEmail = {})
                }
            }
        }
    }

    /** 1080p and 720p sets at their usual density: 960 × 540 dp. */
    @Test fun fullHd() = shot(960, 540, "960x540")

    /** A box that reports a high density (the owner's case): only 640 × 360 dp to draw in. */
    @Test fun denseBox() = shot(640, 360, "640x360")

    /** Smaller still, with a wider aspect: 720 × 405 dp. */
    @Test fun smallWide() = shot(720, 405, "720x405")
}
