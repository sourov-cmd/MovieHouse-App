package dev.sourovstore.moviehouse.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * 2026-10-31 (owner): proof that a temporary block reads as a system limit, not as the user's
 * mistake — English only, no blame, and a clock that actually counts down.
 *
 * The three shots are the three states the owner asked about:
 *   * sign-ups paused  → "New sign-ups are paused for a short while…" + "Available again in 5h 58m"
 *   * mail paused      → "Email delivery is paused for a short while…" + the same clock
 *   * one minute left  → the clock at its last minute, so the wording is checked at the short end
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuthBlockMessageScreenshotTest {

    @Before fun init() {
        Settings.init(ApplicationProvider.getApplicationContext())
        Account.init(ApplicationProvider.getApplicationContext())
    }

    private fun shot(name: String, code: String, secondsLeft: Int) {
        captureRoboImage("build/screenshots/$name.png") {
            MovieHouseTheme {
                Column(
                    Modifier.size(360.dp, 200.dp)
                        .background(Color(0xFF0B0B0F))
                        .padding(20.dp)
                        .fillMaxWidth()
                ) {
                    androidx.compose.material3.Text(
                        authError(code, null, secondsLeft * 1000L),
                        color = Color(0xFFFF5A5A),
                        fontSize = 13.sp,
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
                    RetryCountdown(secondsLeft)
                }
            }
        }
    }

    @Test fun signupsPaused() = shot("auth_block_signups", "signups_closed", 5 * 3600 + 58 * 60)

    @Test fun mailPaused() = shot("auth_block_mail", "mail_unavailable", 5 * 3600 + 58 * 60)

    @Test fun lastMinute() = shot("auth_block_last_minute", "signups_closed", 60)
}
