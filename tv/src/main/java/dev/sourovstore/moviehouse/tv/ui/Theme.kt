package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/** The phone app's palette (ui/theme/Theme.kt), so both apps are visibly the same brand. */
object Mh {
    val Red = Color(0xFFE50914)
    val RedDark = Color(0xFFB20710)
    val Bg = Color(0xFF121317)
    val Page = Color(0xFF101115)
    val Surface = Color(0xFF1A1B20)
    val Card = Color(0xFF232429)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    val TextDim = Color(0xFF6D6D6D)
    val Green = Color(0xFF46D369)
    val Focus = Color(0xFFFFFFFF)
}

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
    // 10-foot sizes: body text is never below 14sp, titles are readable from a sofa.
    val type = Typography(
        displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.Bold),
        headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
        headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
        titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
        bodyLarge = TextStyle(fontSize = 16.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, color = Mh.TextSecondary),
        bodySmall = TextStyle(fontSize = 13.sp, color = Mh.TextSecondary),
        labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    )
    // Text takes its colour from where it sits (LocalContentColor): white on the page, black on a
    // focused white button. A colour baked into the type styles would win over that and make the
    // label of a focused button white-on-white (found on the lab TV, 2026-10-01).
    MaterialTheme(colorScheme = colors, typography = type) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.tv.material3.LocalContentColor provides Mh.Text, content = content)
    }
}
