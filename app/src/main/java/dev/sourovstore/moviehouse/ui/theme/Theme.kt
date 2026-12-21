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

/*
 * THE MOVIEHOUSE PALETTE
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আমাদের Background টা তুলনামূলকভাবে অনেক বেশি গাঢ় এবং প্রায় সম্পূর্ণ
 * কালো রঙের আর Moviebox এর Background টা কিছুটা হালকা, যা দেখতে ডার্ক-গ্রে বা গাঢ় ছাই রঙের মতো”*
 * and, in the same message, *“এগুলো আমাদের Branding অনুযায়ী আমাদের কালার অনুযায়ীই নিতে হবে তবে
 * সিস্টেমটা তাদের মতোই হবে”*.
 *
 * So two rules, and they are not in conflict:
 *  - the PAGE is a dark grey, never pure black. Measured off his own screenshots
 *    (2026-09-18): our page was `#000000`, the reference app's page `#101115` and its sheets
 *    `#28292E`. Pure black is also what made a film's letterbox bars and the page merge into
 *    one flat slab, which is the “premium feel” he keeps missing.
 *  - the COLOUR of everything on that page is ours: MovieHouse red. Never their cyan-green.
 *
 * [MhBlack] stays, and means true black: the bars around a picture, and nothing else.
 */
val MhRed = Color(0xFFE50914)
val MhRedDark = Color(0xFFB20710)
/** A red bright enough to read as text on a dark row. */
val MhRedBright = Color(0xFFFF5A63)
/** The page: our dark grey, one clear step above the black of a picture. */
val MhBg = Color(0xFF121317)

/**
 * THE PAGE BEHIND THE PICTURE (owner, 2026-09-20)
 * =========================================================================
 * *“আমাদের যে ছোটো পর্দার background কালারটার কথা বলেছি সেটা হবহু Moviebox এর Background
 * কালারটাই দিবেন”* — measured off his own MovieBox screenshots the same day: every MovieBox
 * page and its shorts player sit on #101115, not on pure black. [MhBlack] keeps its own job
 * exactly as documented above — the bars around a picture and nothing else — so nothing here
 * is a video's letterbox, and no picture is stretched to fill this.
 */
val MhPage = Color(0xFF101115)
/** True black: the letterbox around a picture. Not a page colour. */
val MhBlack = Color(0xFF000000)
val MhSurface = Color(0xFF1A1B20)
val MhCard = Color(0xFF232429)
val MhTextPrimary = Color(0xFFFFFFFF)
val MhTextSecondary = Color(0xFFB3B3B3)
val MhTextDim = Color(0xFF6D6D6D)
val MhGreen = Color(0xFF46D369)

private val Scheme = darkColorScheme(
    primary = MhRed,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF57161C),
    onPrimaryContainer = Color(0xFFFFDAD6),
    secondary = MhRedDark,
    background = MhBg,
    onBackground = MhTextPrimary,
    surface = MhSurface,
    onSurface = MhTextPrimary,
    surfaceVariant = MhCard,
    onSurfaceVariant = MhTextSecondary,
    secondaryContainer = Color(0xFF424242),
    onSecondaryContainer = MhTextPrimary,
    error = MhRedBright,
    onError = Color.Black,
    errorContainer = Color(0xFF4A2528),
    onErrorContainer = MhTextPrimary,
    outline = Color(0xFF838383),
    outlineVariant = Color(0xFF343434),
    surfaceContainerHigh = Color(0xFF303030),
    surfaceContainerHighest = Color(0xFF3A3A3A),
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
