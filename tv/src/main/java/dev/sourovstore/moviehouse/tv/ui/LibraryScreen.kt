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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.LibPlatform
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.launch

/**
 * THE LIBRARY ON TV (owner, 2026-11-06: TV must stand equal to the phone).
 * ============================================================================================
 * The phone has had the Library since 2026-10-08 — its titles grouped by the platform each
 * one came out on (the gateway's /v1/lib/ott list, round logos) and by the Library's own
 * categories (/v1/lib/cats) — while the TV never got either surface, only the titles
 * themselves mixed into search and rails. This file is those two surfaces, drawn the TV
 * way: one Library page in the menu (platforms as round logos, categories as tiles), a
 * paged poster grid behind each, and the platform row on Home like the phone's.
 *
 * Nothing here resolves or plays anything itself: a Library card opens the same title
 * page as everywhere else, and the title page + player already know Library titles
 * (Lib.isLib) — so a title reached from here plays exactly as one reached from Search.
 * The lists are the gateway's own (Api, in the shared core), cached for the process
 * like the phone caches them.
 */
internal object TvLibData {
    @Volatile var platforms: List<LibPlatform>? = null
    @Volatile var categories: List<LibPlatform>? = null

    suspend fun loadPlatforms(): List<LibPlatform> {
        platforms?.let { return it }
        val got = runCatching { Api.libPlatforms() }.getOrNull().orEmpty().filter { it.count > 0 }
        if (got.isNotEmpty()) platforms = got
        return got
    }

    suspend fun loadCategories(): List<LibPlatform> {
        categories?.let { return it }
        val got = runCatching { Api.libCats() }.getOrNull().orEmpty().filter { it.count > 0 }
        if (got.isNotEmpty()) categories = got
        return got
    }
}

private const val LIBRARY_SCREEN = "library"

/** The Library page: every platform as a round logo, every category as a tile. */
@Composable
fun LibraryScreen(onOpenBrowse: (slug: String, title: String) -> Unit) {
    var platforms by remember { mutableStateOf(TvLibData.platforms) }
    var categories by remember { mutableStateOf(TvLibData.categories) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) {
        if (platforms == null) platforms = TvLibData.loadPlatforms()
        if (categories == null) categories = TvLibData.loadCategories()
    }
    val plats = platforms
    val cats = categories
    if (plats == null || cats == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        return
    }
    if (plats.isEmpty() && cats.isEmpty()) {
        CenterMessage("The Library is not available right now. Check the connection.") {
            MhButton("Try again", primary = true) { tick++ }
        }
        return
    }
    val firstFr = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize().background(Mh.Bg)) {
        val start = 40.dp
        val cols = 6
        val gap = 16.dp
        val tileW = (maxWidth - start - 28.dp - gap * (cols - 1)) / cols
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(start = start, top = 36.dp, bottom = 18.dp)) {
                Text("Library", style = MaterialTheme.typography.headlineMedium)
                Text("Films and series from the Library, by platform and category", style = MaterialTheme.typography.bodyMedium)
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier.padding(start = start - FocusRoom).width(tileW * cols + gap * (cols - 1) + FocusRoom * 2)
                    .focusRestorer().focusGroup(),
                contentPadding = PaddingValues(FocusRoom),
                verticalArrangement = Arrangement.spacedBy(gap),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) {
                if (plats.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-platforms") {
                        Text("Platforms", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                    }
                    itemsIndexed(plats, key = { _, p -> "ott:" + p.slug }) { i, p ->
                        PlatformTile(
                            p, tileW,
                            modifier = if (i == 0) Modifier.focusRequester(firstFr) else Modifier,
                        ) { onOpenBrowse(p.slug, p.name) }
                    }
                }
                if (cats.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h-categories") {
                        Text("Categories", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                    }
                    itemsIndexed(cats, key = { _, c -> "lc:" + c.slug }) { i, c ->
                        CategoryTile(
                            c, tileW * 2 + gap,
                            modifier = if (plats.isEmpty() && i == 0) Modifier.focusRequester(firstFr) else Modifier,
                        ) { onOpenBrowse("lc:" + c.slug, c.name) }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        FocusMemory.arm(LIBRARY_SCREEN)
        if (FocusMemory.lastOf(LIBRARY_SCREEN) == null) firstFr.focusSoon()
    }
}

/** One platform: its mark in a circle (the phone's rule — the mark fills the circle), name and count under it. */
@Composable
private fun PlatformTile(p: LibPlatform, tileW: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fr = remember { FocusRequester() }
    val key = "ott:" + p.slug
    Column(modifier.width(tileW), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = Modifier.focusRequester(fr)
                .onFocusChanged { if (it.isFocused) FocusMemory.remember(LIBRARY_SCREEN, key) },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Mh.Line), shape = CircleShape),
                focusedBorder = Border(BorderStroke(2.5.dp, Color.White), shape = CircleShape),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
        ) {
            PlatformMark(p, tileW * 0.66f)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            p.name, style = MaterialTheme.typography.bodySmall, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text("${p.count} titles", style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary, maxLines = 1)
    }
    LaunchedEffect(key) { if (FocusMemory.takeIfArmed(LIBRARY_SCREEN, key)) fr.focusSoon() }
}

/** A category tile, drawn like the Categories page's tiles: a tint wash, the name, the count. */
@Composable
private fun CategoryTile(c: LibPlatform, width: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fr = remember { FocusRequester() }
    val key = "lc:" + c.slug
    Surface(
        onClick = onClick,
        modifier = modifier.then(Modifier.focusRequester(fr)).size(width, width * 0.42f)
            .onFocusChanged { if (it.isFocused) FocusMemory.remember(LIBRARY_SCREEN, key) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Mh.Line), shape = RoundedCornerShape(12.dp)),
            focusedBorder = Border(BorderStroke(2.5.dp, Color.White), shape = RoundedCornerShape(12.dp)),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Mh.Red.copy(alpha = 0.26f), Mh.Red.copy(alpha = 0.04f), Color.Transparent))
            ),
        ) {
            Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 12.dp, end = 10.dp)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${c.count} titles", style = MaterialTheme.typography.labelSmall, color = Mh.TextSecondary, maxLines = 1)
            }
        }
    }
    LaunchedEffect(key) { if (FocusMemory.takeIfArmed(LIBRARY_SCREEN, key)) fr.focusSoon() }
}

/**
 * The round mark itself, shared by the Library page and the Home row: the platform's own
 * logo cropped to the circle, edge to edge, exactly as the phone draws it. A platform
 * whose mark fails (or has none) shows its initial on a dark disc — never an empty disc.
 */
@Composable
fun PlatformMark(p: LibPlatform, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0xFF2A2A2A)),
        contentAlignment = Alignment.Center,
    ) {
        var failed by remember(p.logo) { mutableStateOf(false) }
        if (p.logo.isNullOrBlank() || failed) {
            Text(
                p.name.take(1), color = Color.White,
                fontSize = (size.value / 2.6f).sp, style = MaterialTheme.typography.titleLarge,
            )
        } else {
            AsyncImage(
                model = p.logo,
                contentDescription = p.name,
                // The marks are square brand icons: FillBounds fills the circle edge to edge
                // with no distortion, without cropping a picture (the TV poster rule).
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize(),
                onError = { failed = true },
            )
        }
    }
}

/**
 * The platform row on Home — the phone's row, the TV way: a shelf named Platforms whose
 * cards are the round marks. Tapping one opens that platform's Library grid.
 */
@Composable
fun PlatformsRail(modifier: Modifier = Modifier, onOpen: (LibPlatform) -> Unit) {
    var list by remember { mutableStateOf(TvLibData.platforms.orEmpty()) }
    LaunchedEffect(Unit) { if (list.isEmpty()) list = TvLibData.loadPlatforms() }
    if (list.isEmpty()) return
    Column(modifier) {
        Box(Modifier.padding(start = 40.dp).height(ShelfHeader), contentAlignment = Alignment.CenterStart) {
            Text("Platforms", style = MaterialTheme.typography.titleMedium)
        }
        LazyRow(
            modifier = Modifier.focusRestorer().focusGroup(),
            contentPadding = PaddingValues(start = 40.dp - FocusRoom, end = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items(list, key = { "home-ott:" + it.slug }) { p ->
                HomePlatformItem(p) { onOpen(p) }
            }
        }
    }
}

@Composable
private fun HomePlatformItem(p: LibPlatform, onClick: () -> Unit) {
    val fr = remember { FocusRequester() }
    val key = "platform:" + p.slug
    val screen = "browse:home"
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            modifier = Modifier.focusRequester(fr)
                .onFocusChanged { if (it.isFocused) FocusMemory.remember(screen, key) },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Mh.Line), shape = CircleShape),
                focusedBorder = Border(BorderStroke(2.5.dp, Color.White), shape = CircleShape),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        ) {
            PlatformMark(p, 84.dp)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            p.name, style = MaterialTheme.typography.bodySmall, maxLines = 1,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.width(104.dp),
        )
    }
    LaunchedEffect(key) { if (FocusMemory.takeIfArmed(screen, key)) fr.focusSoon() }
}

/**
 * One platform's (or one category's) Library titles as a poster grid, newest first, a page
 * at a time — the phone's LibraryBrowseScreen rules on the TV's shared grid: pages of 30
 * from /v1/lib/browse, de-duplicated by id, family-hidden titles filtered, the next page
 * asked for as the grid nears its end.
 */
@Composable
fun LibBrowseScreen(slug: String, title: String, onOpen: (Card) -> Unit) {
    val screen = "libbrowse:$slug"
    val scope = rememberCoroutineScope()
    var cards by remember(slug) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(slug) { mutableIntStateOf(0) }
    var hasMore by remember(slug) { mutableStateOf(true) }
    var loading by remember(slug) { mutableStateOf(false) }
    var failed by remember(slug) { mutableStateOf(false) }

    fun loadNext() {
        if (loading || !hasMore) return
        loading = true
        val next = page + 1
        scope.launch {
            val row = runCatching {
                if (slug.startsWith("lc:")) Api.libBrowse(lc = slug.removePrefix("lc:"), page = next)
                else Api.libBrowse(ott = slug, page = next)
            }.getOrNull()
            if (row == null) {
                failed = cards.isEmpty()
            } else {
                val seen = cards.mapTo(HashSet()) { it.id }
                cards = cards + row.items.filter { it.id !in seen && !Settings.hidden(it.adult, it.mature, it.unrated) }
                hasMore = row.hasMore
                page = next
                failed = false
            }
            loading = false
        }
    }

    LaunchedEffect(slug) { loadNext() }

    when {
        failed && cards.isEmpty() -> CenterMessage("Could not reach the Library. Check the connection.") {
            MhButton("Try again", primary = true) {
                page = 0; hasMore = true; failed = false; loadNext()
            }
        }
        cards.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Spinner() }
        cards.isEmpty() -> CenterMessage("Nothing here yet")
        else -> PosterGrid(
            cards, screen,
            header = {
                Column(Modifier.padding(top = 36.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!slug.startsWith("lc:")) {
                            val p = remember(slug) { (TvLibData.platforms.orEmpty() + TvLibData.categories.orEmpty()).firstOrNull { it.slug == slug } }
                            if (p != null) {
                                PlatformMark(p, 34.dp)
                                Spacer(Modifier.width(12.dp))
                            }
                        }
                        Text(title, style = MaterialTheme.typography.headlineMedium)
                    }
                    Text("From the Library, newest first", style = MaterialTheme.typography.bodyMedium)
                }
            },
            onNeedMore = { loadNext() },
            onClick = onOpen,
        )
    }
    LaunchedEffect(Unit) { FocusMemory.arm(screen) }
}
