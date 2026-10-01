package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme
import dev.sourovstore.moviehouse.tv.R

/** The phone app's palette (ui/theme/Theme.kt), so both apps are visibly the same brand. */
object Mh {
    val Red = Color(0xFFE50914)
    val RedDark = Color(0xFFB20710)
    val Bg = Color(0xFF0E0F13)
    val Page = Color(0xFF0B0C0F)
    val Surface = Color(0xFF1A1B20)
    val Card = Color(0xFF1E1F25)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B9BF)
    val TextDim = Color(0xFF7A7B83)
    val Line = Color(0x1FFFFFFF)
    val Green = Color(0xFF46D369)
    val Gold = Color(0xFFF5C518)
    val Focus = Color(0xFFFFFFFF)
}

/**
 * TYPE (v1.1, 2026-10-01)
 * --------------------------------------------------------------------------------------
 * Inter (SIL OFL 1.1, licence in assets/licenses), subset to Latin so the four weights cost
 * ~290 KB in the APK. Titles in Bangla, Hindi, Tamil … still draw: Android falls back to the
 * system's Noto fonts glyph by glyph for anything Inter does not carry.
 */
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MhTvTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Mh.Red,
        onPrimary = Color.White,
        secondary = Mh.RedDark,
        background = Mh.Bg,
        onBackground = Mh.Text,
        surface = Mh.Surface,
        onSurface = Mh.Text,
        surfaceVariant = Mh.Card,
        onSurfaceVariant = Mh.TextSecondary,
        border = Mh.Focus,
    )
    // 10-foot sizes: body text is never below 13sp, titles are readable from a sofa.
    fun s(size: Int, w: FontWeight, ls: Double = 0.0, lh: Int? = null) = TextStyle(
        fontFamily = Inter, fontSize = size.sp, fontWeight = w, letterSpacing = ls.sp,
        lineHeight = (lh ?: (size * 1.3).toInt()).sp,
    )
    val type = Typography(
        displayMedium = s(40, FontWeight.Bold, -0.6, 46),
        displaySmall = s(34, FontWeight.Bold, -0.4, 40),
        headlineMedium = s(26, FontWeight.Bold, -0.2),
        headlineSmall = s(21, FontWeight.SemiBold),
        titleLarge = s(19, FontWeight.SemiBold),
        titleMedium = s(16, FontWeight.SemiBold),
        titleSmall = s(14, FontWeight.Medium),
        bodyLarge = s(15, FontWeight.Normal, lh = 22),
        bodyMedium = s(14, FontWeight.Normal, lh = 20).copy(color = Mh.TextSecondary),
        bodySmall = s(13, FontWeight.Normal).copy(color = Mh.TextSecondary),
        labelLarge = s(15, FontWeight.SemiBold),
        labelMedium = s(12, FontWeight.SemiBold, 0.4),
        labelSmall = s(11, FontWeight.SemiBold, 0.8),
    )
    // Text takes its colour from where it sits (LocalContentColor): white on the page, black on a
    // focused white button. A colour baked into the type styles would win over that and make the
    // label of a focused button white-on-white (found on the lab TV, 2026-10-01).
    MaterialTheme(colorScheme = colors, typography = type) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides Mh.Text, content = content)
    }
}
