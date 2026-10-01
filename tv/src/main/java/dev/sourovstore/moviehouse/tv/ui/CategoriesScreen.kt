package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.MovieBoxClient

private const val SCREEN = "categories"

/** How a category tile is drawn: a line icon, or the language's own script. */
private data class TileLook(val icon: ImageVector? = null, val glyph: String? = null, val tint: Color)

private fun lookOf(id: String): TileLook = when (id) {
    "anime" -> TileLook(TvIcons.Sparkle, tint = Color(0xFF8E7CFF))
    "indian" -> TileLook(glyph = "\u092D\u093E", tint = Color(0xFFFF9F43))       // भा
    "hindi" -> TileLook(glyph = "\u0939\u093F", tint = Color(0xFFFFB86B))        // हि
    "bengali" -> TileLook(glyph = "\u09AC\u09BE\u0982", tint = Color(0xFF2ED47A)) // বাং
    "tamil" -> TileLook(glyph = "\u0BA4", tint = Color(0xFFFF6B8B))              // த
    "telugu" -> TileLook(glyph = "\u0C24\u0C46", tint = Color(0xFF4FC3F7))        // తె
    "lang" -> TileLook(TvIcons.Globe, tint = Color(0xFF64B5F6))
    "kids" -> TileLook(TvIcons.Balloon, tint = Color(0xFFFFD54F))
    "education" -> TileLook(TvIcons.Cap, tint = Color(0xFF81C784))
    "cricket" -> TileLook(TvIcons.Cricket, tint = Color(0xFF4DD0E1))
    "football" -> TileLook(TvIcons.Football, tint = Color(0xFFAED581))
    "fight" -> TileLook(TvIcons.Glove, tint = Color(0xFFE57373))
    "sports" -> TileLook(TvIcons.Trophy, tint = Color(0xFFFFC107))
    "game" -> TileLook(TvIcons.Gamepad, tint = Color(0xFFBA68C8))
    "shorttv" -> TileLook(TvIcons.Phone, tint = Color(0xFFF06292))
    "adult" -> TileLook(TvIcons.Moon, tint = Mh.Red)
    else -> TileLook(TvIcons.NavCategories, tint = Color(0xFF90A4AE))
}

/**
 * CATEGORIES (v1.1) — every recipe tab that is not Home / Movies / Series, as tiles.
 * v1.0 put all eighteen in a strip across the top of Home, where they ran over the artwork
 * and off the screen. Here they are a grid that always fits: five across, drawn tiles (line
 * icons, or the language's own letters), the recipe's own order — so a new tab added to the
 * recipe appears here with no app update. Midnight (18+) appears only when its locks are open,
 * and asks for the PIN before it opens.
 */
@Composable
fun CategoriesScreen(onOpenTab: (MovieBoxClient.Tab) -> Unit, onMidnight: (MovieBoxClient.Tab) -> Unit) {
    LaunchedEffect(Unit) { HomeStore.loadLayout() }
    if (HomeStore.layout == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        return
    }
    val tabs = HomeStore.categoryTabs()
    val midnight = HomeStore.midnightTab()
    val all = tabs + listOfNotNull(midnight)
    val firstFr = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        val start = 40.dp
        val cols = 5
        val gap = 16.dp
        val tileW = (maxWidth - start - 28.dp - gap * (cols - 1)) / cols
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(start = start, top = 36.dp, bottom = 18.dp)) {
                Text("Categories", style = MaterialTheme.typography.headlineMedium)
                Text("Languages, sports, kids and more", style = MaterialTheme.typography.bodyMedium)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier.padding(start = start - FocusRoom).width(tileW * cols + gap * (cols - 1) + FocusRoom * 2)
                    .focusRestorer().focusGroup(),
                contentPadding = PaddingValues(FocusRoom),
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                itemsIndexed(all, key = { _, t -> t.id }) { i, t ->
                    val isAdult = t.adult || t.id == "adult"
                    Tile(
                        t.title + if (isAdult) " 18+" else "", lookOf(t.id), tileW, locked = isAdult,
                        modifier = if (i == 0) Modifier.focusRequester(firstFr) else Modifier,
                        key = t.id,
                    ) { if (isAdult) onMidnight(t) else onOpenTab(t) }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        FocusMemory.arm(SCREEN)
        if (FocusMemory.lastOf(SCREEN) == null) firstFr.focusSoon()
    }
}

@Composable
private fun Tile(
    title: String,
    look: TileLook,
    width: androidx.compose.ui.unit.Dp,
    locked: Boolean,
    modifier: Modifier,
    key: String,
    onClick: () -> Unit,
) {
    val fr = remember { FocusRequester() }
    Surface(
        onClick = onClick,
        modifier = modifier.then(Modifier.focusRequester(fr)).size(width, width * 0.58f)
            .onFocusChanged { if (it.isFocused) FocusMemory.remember(SCREEN, key) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Mh.Line), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.5.dp, Color.White), shape = RoundedCornerShape(12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(look.tint.copy(alpha = 0.30f), look.tint.copy(alpha = 0.04f), Color.Transparent))
            ),
        ) {
            Box(Modifier.align(Alignment.TopStart).padding(14.dp)) {
                if (look.glyph != null) {
                    Text(look.glyph, color = look.tint, fontSize = 24.sp, style = MaterialTheme.typography.headlineSmall)
                } else if (look.icon != null) {
                    Icon(look.icon, null, tint = look.tint, modifier = Modifier.size(28.dp))
                }
            }
            if (locked) Icon(TvIcons.Lock, null, tint = Mh.TextSecondary, modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(18.dp))
            Text(
                title, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 12.dp, end = 10.dp),
            )
        }
    }
    LaunchedEffect(key) { if (FocusMemory.takeIfArmed(SCREEN, key)) fr.focusSoon() }
}
