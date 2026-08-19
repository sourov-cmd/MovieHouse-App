package dev.sourovstore.moviehouse.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Typography

// Netflix-derived palette
val MhRed = Color(0xFFE50914)
val MhRedDark = Color(0xFFB20710)
val MhBlack = Color(0xFF000000)
val MhSurface = Color(0xFF141414)
val MhCard = Color(0xFF1F1F1F)
val MhTextPrimary = Color(0xFFFFFFFF)
val MhTextSecondary = Color(0xFFB3B3B3)
val MhTextDim = Color(0xFF6D6D6D)
val MhGreen = Color(0xFF46D369)

private val Scheme = darkColorScheme(
    primary = MhRed,
    onPrimary = Color.White,
    secondary = MhRedDark,
    background = MhBlack,
    onBackground = MhTextPrimary,
    surface = MhSurface,
    onSurface = MhTextPrimary,
    surfaceVariant = MhCard,
    onSurfaceVariant = MhTextSecondary,
)

val MhType = Typography(
    displayLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 44.sp, letterSpacing = (-1).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black, fontSize = 28.sp, letterSpacing = (-0.5).sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 2.sp),
)

@Composable
fun MovieHouseTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = MhType, content = content)
}
