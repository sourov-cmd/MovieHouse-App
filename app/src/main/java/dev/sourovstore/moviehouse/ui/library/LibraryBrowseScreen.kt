package dev.sourovstore.moviehouse.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.LibPlatform
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * THE PLATFORM ROW AND ITS PAGE (owner, 2026-10-08)
 * =============================================================================
 * *"Homepage এ প্লার্টফর্মগুলোর অরিজিনাল লোগসহ গোল আকারে দেখাবো যা একলাইনে থাকে আর ওইগুলো Swipe ও করা
 * যাবে"*. The MovieHouse Library (see Lib) names, for every title, the platform it came out on —
 * Chorki, Hoichoi, Netflix, Prime Video... — and the gateway lists those platforms with their
 * logos (`/v1/lib/ott`, served from our own index, an hour's cache). The Home draws them as one
 * swipeable line of round logos; a tap opens [LibraryBrowseScreen], that platform's titles as a
 * grid, newest first, a page at a time (`/v1/lib/browse`).
 *
 * Everything here is Library-only: nothing MovieBox-related is read, and a Library card opens
 * the title page exactly as a search result does (ids of 2,000,000,000 and up).
 */
internal object LibraryPlatforms {
    /** The platforms, kept for as long as the process lives (the gateway caches them an hour too). */
    @Volatile var cached: List<LibPlatform>? = null

    suspend fun load(): List<LibPlatform> {
        cached?.let { return it }
        val got = runCatching { Api.libPlatforms() }.getOrNull().orEmpty().filter { it.count > 0 }
        if (got.isNotEmpty()) cached = got
        return got
    }
}

/**
 * The grid behind Midnight's "Library 18+" row opens this same screen under this slug (no platform is named so),
 * and the screen then pages the Library's adult list instead of a platform's titles.
 */
internal const val LIB_ADULT_SLUG = "lib-18plus"

/**
 * LIBRARY CATEGORIES (owner, 2026-10-31: *"নতুন কোনো ক্যাটাগরি নেওয়া যাবে কি যেমন Bengali Dubbed এরকম একই ক্যাটাগরি
 * বারবার না নিয়ে"*, *"আরো কিছু নেওয়া যায় কি না"*). The gateway names each category once (Bangla Dubbed, Bangla Movies,
 * Bangla Web Series, Hindi Dubbed, Dual Audio, Korean, Anime ...) however many ways the sources spell it, and lists only
 * titles MovieBox does not already play. A category opens this same grid under "lc:<slug>".
 */
internal const val LIB_CAT_PREFIX = "lc:"

internal object LibraryCategories {
    @Volatile var cached: List<LibPlatform>? = null

    suspend fun load(): List<LibPlatform> {
        cached?.let { return it }
        val got = runCatching { Api.libCats() }.getOrNull().orEmpty().filter { it.count > 0 }
        if (got.isNotEmpty()) cached = got
        return got
    }
}

/** The swipeable line of category chips under Platforms. Drawn only when there is something to draw. */
@Composable
internal fun LibraryCategoryRow(onOpen: (LibPlatform) -> Unit) {
    var list by remember { mutableStateOf(LibraryCategories.cached.orEmpty()) }
    LaunchedEffect(Unit) { if (list.isEmpty()) list = LibraryCategories.load() }
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
            Column {
                Text("Categories", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(30.dp).height(2.dp).background(MhRed))
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(list, key = { "lc-" + it.slug }) { c ->
                Row(
                    Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2A2A))
                        .clickable { onOpen(LibPlatform(LIB_CAT_PREFIX + c.slug, c.name, c.count, null)) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    Text(c.count.toString(), color = MhTextSecondary, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
    }
}

/** The swipeable line of round logos on the Home. Drawn only when there is something to draw. */
@Composable
internal fun LibraryPlatformRow(onOpen: (LibPlatform) -> Unit) {
    var list by remember { mutableStateOf(LibraryPlatforms.cached.orEmpty()) }
    LaunchedEffect(Unit) { if (list.isEmpty()) list = LibraryPlatforms.load() }
    if (list.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(18.dp))
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
            Column {
                Text("Platforms", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.width(30.dp).height(2.dp).background(MhRed))
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(list, key = { it.slug }) { p ->
                Column(
                    Modifier.padding(horizontal = 6.dp).width(72.dp).clickable { onOpen(p) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PlatformLogo(p, 64.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        p.name, color = Color(0xFFD4D4D4), fontSize = 11.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * A round logo that fills its circle (owner, 2026-10-09: "লোগোগুলো সম্পূর্ণ সার্কেলটাকে ঢাকতে
 * পারছে না … cinefreak এর মতো করে"). The marks the Library serves are square app icons on
 * their own brand colour (Netflix on black, Prime on blue, Hotstar on its gradient), so the
 * icon is cropped to the circle edge to edge — the way the reference draws them — instead of
 * sitting small on a white disc. A platform without a mark shows its initial on a dark disc.
 */
@Composable
internal fun PlatformLogo(p: LibPlatform, size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(Color(0xFF2A2A2A)),
        contentAlignment = Alignment.Center,
    ) {
        // A mark that fails to load (none uploaded yet, no network) shows the initial, never an empty disc
        // (owner, 2026-10-10: "কিছু কিছু প্লার্টফর্মের লোগো দেখায় না").
        var failed by remember(p.logo) { mutableStateOf(false) }
        if (p.slug == LIB_ADULT_SLUG) {
            Box(Modifier.matchParentSize().background(MhRed), contentAlignment = Alignment.Center) {
                Text("18+", color = Color.White, fontSize = (size.value / 3.2f).sp, fontWeight = FontWeight.Bold)
            }
        } else if (p.logo.isNullOrBlank() || failed) {
            Text(p.name.take(1), color = Color.White, fontSize = (size.value / 2.6f).sp, fontWeight = FontWeight.Bold)
        } else {
            AsyncImage(
                model = p.logo,
                contentDescription = p.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                onError = { failed = true },
            )
        }
    }
}

/** One platform's titles as a grid, newest first; the next page loads as the grid nears its end. */
@Composable
internal fun LibraryBrowseScreen(
    ott: String,
    name: String,
    logo: String?,
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpen: (Card) -> Unit,
) {
    var cards by remember(ott) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(ott) { mutableIntStateOf(0) }
    var hasMore by remember(ott) { mutableStateOf(true) }
    var loading by remember(ott) { mutableStateOf(false) }
    var failed by remember(ott) { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    val nearEnd by remember { derivedStateOf { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 >= cards.size - 9 } }

    LaunchedEffect(ott, nearEnd, page) {
        if (loading || !hasMore) return@LaunchedEffect
        if (page > 0 && !nearEnd) return@LaunchedEffect
        loading = true
        val next = page + 1
        val row = runCatching {
            when {
                ott == LIB_ADULT_SLUG -> Api.libAdult(page = next)
                ott.startsWith(LIB_CAT_PREFIX) -> Api.libBrowse(lc = ott.removePrefix(LIB_CAT_PREFIX), page = next)
                else -> Api.libBrowse(ott = ott, page = next)
            }
        }.getOrNull()
        if (row == null) {
            failed = cards.isEmpty()
        } else {
            val seen = cards.mapTo(HashSet()) { it.id }
            cards = cards + row.items.filter { it.id !in seen && !Settings.hidden(it.adult, it.mature, it.unrated) }
            hasMore = row.hasMore
            page = next
        }
        loading = false
    }

    Column(Modifier.fillMaxSize().background(MhBg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = topInset + 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { onBack() }.padding(8.dp)) { IconBack(22.dp) }
            // a category has no logo: its name alone, where a platform shows its round mark
            if (!ott.startsWith(LIB_CAT_PREFIX)) {
                PlatformLogo(LibPlatform(ott, name, 0, logo), 30.dp)
                Spacer(Modifier.width(10.dp))
            } else Spacer(Modifier.width(4.dp))
            Text(name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        }
        when {
            failed -> Column(
                Modifier.fillMaxSize().padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Could not reach the Library", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Check the connection and try again.", color = MhTextSecondary, fontSize = 13.sp)
            }
            cards.isEmpty() && loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MhRed)
            }
            cards.isEmpty() -> Column(
                Modifier.fillMaxSize().padding(horizontal = 40.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Nothing here yet", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = grid,
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(cards, key = { it.id }) { c ->
                    Column(Modifier.clickable { onOpen(c) }) {
                        Box {
                            AsyncImage(
                                model = MbImg.thumb(c.poster),
                                contentDescription = c.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(4.dp)).background(MhCard),
                            )
                            c.year?.takeIf { it.isNotBlank() }?.let { y ->
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(5.dp)
                                        .clip(RoundedCornerShape(3.dp)).background(Color(0xCC000000))
                                        .padding(horizontal = 5.dp, vertical = 2.dp),
                                ) { Text(y, color = Color.White, fontSize = 10.sp, maxLines = 1) }
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            MovieBoxCards.plainTitle(c.title), color = Color.White, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (loading) item(span = { GridItemSpan(3) }) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.size(22.dp))
                    }
                }
                item(span = { GridItemSpan(3) }) { Spacer(Modifier.height(bottomInset + 60.dp)) }
            }
        }
    }
}
