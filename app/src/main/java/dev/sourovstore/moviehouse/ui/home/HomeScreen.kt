package dev.sourovstore.moviehouse.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import kotlinx.coroutines.delay
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.*
import dev.sourovstore.moviehouse.ui.common.*
import dev.sourovstore.moviehouse.ui.theme.*

/** What the main page is currently showing. The shell never changes, only the content. */
internal sealed interface Mode {
    data object Rails : Mode
    data class Browse(val type: String, val genreId: Int?, val label: String) : Mode
    /** One of MovieBox's own shelves, listed in full. */
    data class MbBrowse(val rail: MovieBoxClient.Rail) : Mode
}

@Composable
fun HomeScreen(
    feed: HomeFeed?,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onScrolling: (Boolean) -> Unit,
    /**
     * A short shelf opens Clips instead of a grid (owner, 2026-09-20). Clips lives in the
     * shell's tab bar, so the switch is the shell's; this screen only carries the shelf's
     * subjects out, and it keeps the shelf's own scroll position in [HomeMemory] so Back
     * lands on the very shelf the finger left.
     */
    onOpenClips: (MovieBoxClient.Rail, List<Card>, Int) -> Unit = { _, _, _ -> },
    onOpenPlatform: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit = {},
    /** The Live hub, from the top bar's pill or the rail's See All (owner, 2026-11-18). */
    onOpenLiveHub: () -> Unit = {},
    /** One live event tapped, on the rail: the shell opens its player page. */
    onOpenLiveEvent: (dev.sourovstore.moviehouse.data.LiveEvent) -> Unit = {},
) {
    // Which page this tab is on, and whether the category list is open, both held outside
    // composition (see HomeMemory) so coming back from a title returns to the category
    // page the viewer left rather than to the front page.
    var mode by remember { mutableStateOf(HomeMemory.browseMode ?: Mode.Rails) }
    var categoriesOpen by remember { mutableStateOf(HomeMemory.categoriesOpen) }
    LaunchedEffect(mode) { HomeMemory.browseMode = mode }
    LaunchedEffect(categoriesOpen) { HomeMemory.categoriesOpen = categoriesOpen }

    /**
     * Back, on this tab, walks back the way the viewer came.
     * ----------------------------------------------------------------------------
     * category page -> the list of categories -> the front page -> (the shell's own
     * handler takes over). Enabled only while there is somewhere of our own to go
     * back to, so on the front page Back still means exactly what it always meant.
     */
    BackHandler(enabled = categoriesOpen || mode !is Mode.Rails) {
        when {
            categoriesOpen -> categoriesOpen = false
            mode !is Mode.Rails -> { mode = Mode.Rails; categoriesOpen = true }
        }
    }
    var genres by remember { mutableStateOf<GenreList?>(null) }
    // The extra catalogue's slices, defined by the gateway recipe: which of our categories
    // each one fills, and which of them are categories in their own right. Empty when the
    // extra catalogue is off or unreachable, and then every page is what it was before it.
    var mbRails by remember { mutableStateOf<List<MovieBoxClient.Rail>>(emptyList()) }
    /*
     * The shape of home, from the recipe: the shelves, the tab strip, whether our older
     * rows are shown at all, and whether a poster carries its name.
     *
     * Null until it arrives. While it is null the page below is drawn exactly as it always
     * was, so a phone that cannot reach the gateway keeps the home page it has rather than
     * an empty one — the recipe decides what home looks like, but it is never a dependency
     * for home existing.
     */
    var layout by remember { mutableStateOf<MovieBoxClient.Layout?>(null) }
    val listState = rememberLazyListState()
    val gridState = rememberLazyListState()

    LaunchedEffect(Unit) { runCatching { Api.genres() }.onSuccess { genres = it } }
    LaunchedEffect(Unit) {
        runCatching { MovieBoxClient.layout() }
            .onSuccess { l -> layout = l; mbRails = l.rails }
            // layout() answers a legacy shape on every failure it knows about; this arm
            // exists so that nothing unforeseen can hold the black frame below forever.
            .onFailure { layout = MovieBoxClient.Layout(emptyList(), emptyList(), true, false) }
    }

    /*
     * 1.2.1: one library, arranged its way (see MbHome).
     *
     * `legacyVisible` is the owner's switch, not a deletion — everything below this branch
     * is the previous home page, untouched, and flipping `home.legacyVisible` back to true
     * in the recipe restores it on every phone within six hours with nothing to install.
     */
    val l = layout
    if (l != null && !l.legacyVisible && l.tabs.isNotEmpty()) {
        MbHome(
            layout = l, topInset = topInset, bottomInset = bottomInset, onOpen = onOpen,
            onSearch = onSearch, onNotifications = onNotifications, onProfile = onProfile,
            onScrolling = onScrolling, onOpenClips = onOpenClips, onOpenPlatform = onOpenPlatform,
            onOpenLiveHub = onOpenLiveHub, onOpenLiveEvent = onOpenLiveEvent,
        )
        return
    }
    /*
     * Not known yet — hold a plain dark frame for the beat it takes.
     *
     * The recipe now lives on disk (see MovieBoxClient.init), so this beat is a file read,
     * not a network round trip. Drawing the legacy tree here instead is what the owner saw
     * as the app "opening on the old home and then flipping": the first frame must never
     * be a home the next frame replaces. A phone with no saved recipe at all — first run,
     * or freshly offline — falls through to the legacy page below within one layout() call.
     */
    if (l == null) {
        Box(Modifier.fillMaxSize().background(MhBg))
        return
    }

    val active = if (mode is Mode.Rails) listState else gridState

    // The bar retreats while the finger is moving and comes back the moment it stops.
    LaunchedEffect(active.isScrollInProgress) { onScrolling(active.isScrollInProgress) }

    // Solid once the hero is behind us, translucent while it is still on screen.
    val past = remember {
        derivedStateOf { active.firstVisibleItemIndex > 0 || active.firstVisibleItemScrollOffset > 220 }
    }
    // Chips get out of the way going down and come back going up.
    var lastIndex by remember { mutableIntStateOf(0) }
    var lastOffset by remember { mutableIntStateOf(0) }
    var chipsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(active.firstVisibleItemIndex, active.firstVisibleItemScrollOffset) {
        val i = active.firstVisibleItemIndex
        val o = active.firstVisibleItemScrollOffset
        val down = i > lastIndex || (i == lastIndex && o > lastOffset + 6)
        val up = i < lastIndex || (i == lastIndex && o < lastOffset - 6)
        if (down && (i > 0 || o > 200)) chipsVisible = false
        if (up) chipsVisible = true
        lastIndex = i; lastOffset = o
    }

    Box(Modifier.fillMaxSize().background(MhBg)) {
        when (val m = mode) {
            is Mode.Rails -> {
                if (feed == null) {
                    // Skeleton rails in the shape of the home that is coming
                    // (owner, fix round 3): a hero-shaped box and three rails of
                    // poster boxes, breathing while the feed loads — a lone
                    // spinner in the middle of a blank page said nothing.
                    LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                                Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                            )
                        }
                        items(3) { RailPlaceholder("") }
                    }
                } else {
                    // Rows already fetched survive leaving the page (see HomeMemory), so
                    // coming back from a title lands on the same shelves at the same
                    // height instead of a page of placeholders refilling itself.
                    val loaded = HomeMemory.extraRows
                    LaunchedEffect(Settings.familyModeEffective) { HomeMemory.syncFamilyMode(Settings.familyModeEffective) }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                        item {
                            // The gateway sends twelve of these, half of them made in the
                            // viewer's own region, and the app was drawing the first one and
                            // nothing else. Every viewer opened MovieHouse on the same face
                            // for as long as that title stayed on top of TMDB's daily list.
                            if (feed.hero.isNotEmpty()) {
                                var heroAt by remember(feed.hero.size) { mutableIntStateOf(0) }
                                val heroAwake = rememberResumed()
                                LaunchedEffect(feed.hero.size, heroAwake) {
                                    if (feed.hero.size > 1 && heroAwake) {
                                        while (true) {
                                            delay(7000)
                                            heroAt = (heroAt + 1) % feed.hero.size
                                        }
                                    }
                                }
                                val show = feed.hero[heroAt.coerceIn(0, feed.hero.lastIndex)]
                                HeroCard(show, topInset) { onOpen(show) }
                            }
                        }
                        items(feed.rows) { r -> PagedRail(r, onOpen) }
                        items(feed.more) { ref ->
                            LaunchedEffect(ref.id, Settings.familyModeEffective) {
                                if (loaded[ref.id] == null) {
                                    runCatching { Api.row(ref.id) }.onSuccess { loaded[ref.id] = it }
                                }
                            }
                            val row = loaded[ref.id]
                            if (row == null) RailPlaceholder(ref.title) else PagedRail(row, onOpen)
                        }
                        // Every category that exists on the Categories screen also exists
                        // here, which is the owner's rule (2026-09-14). Which ones, and in
                        // what order, comes from the gateway recipe's own `home` flag —
                        // until now that flag was parsed and then never read, so setting it
                        // could not have done anything. Adult slices pass three locks
                        // before they are drawn (see homeRails and Settings.adultOnHome).
                        //
                        // They are appended AFTER the gateway's own rows, and each one
                        // draws nothing at all until it has something to show, so the home
                        // page never waits on a second catalogue before it appears.
                        items(homeRails(mbRails)) { rail -> MovieBoxHomeRail(rail, onOpen) }
                        item { Spacer(Modifier.height(bottomInset + 96.dp)) }
                    }
                }
            }
            is Mode.Browse -> BrowseGrid(
                m.type, m.genreId, m.label, mbRails, gridState, topInset, bottomInset, onOpen
            )
            is Mode.MbBrowse -> MovieBoxGrid(m.rail, gridState, topInset, bottomInset, onOpen)
        }

        TopBar(
            topInset = topInset,
            solid = past.value,
            chipsVisible = chipsVisible,
            mode = mode,
            onSearch = onSearch,
            onNotifications = onNotifications,
            onProfile = onProfile,
            onPick = { mode = it },
            onCategories = { categoriesOpen = true }
        )

        if (categoriesOpen) {
            CategorySheet(
                genres = genres,
                mbRails = mbRails,
                topInset = topInset,
                onClose = { categoriesOpen = false },
                onPick = { type, id, label ->
                    mode = Mode.Browse(type, id, label)
                    categoriesOpen = false
                    chipsVisible = true
                },
                onPickMb = { rail ->
                    mode = Mode.MbBrowse(rail)
                    categoriesOpen = false
                    chipsVisible = true
                }
            )
        }
    }
}

@Composable
private fun TopBar(
    topInset: Dp,
    solid: Boolean,
    chipsVisible: Boolean,
    mode: Mode,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onPick: (Mode) -> Unit,
    onCategories: () -> Unit,
) {
    val bg by animateColorAsState(
        if (solid) MhBg else Color.Transparent,
        tween(240), label = "topbar"
    )
    Column(
        Modifier.fillMaxWidth()
            .background(
                if (solid) Brush.verticalGradient(listOf(bg, bg))
                else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
            )
            .padding(top = topInset)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MhLogo(22.dp)
            val heading = when (val m = mode) {
                is Mode.Browse -> m.label
                is Mode.MbBrowse -> m.rail.title
                else -> null
            }
            if (heading != null) {
                Spacer(Modifier.width(10.dp))
                Text(heading, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.clickable { onSearch() }.padding(8.dp)) { IconSearch(21.dp, Color.White) }
            Box(Modifier.clickable { onNotifications() }.padding(8.dp)) { IconBell(21.dp, Color.White) }
            // The avatar wears the active profile's colour (owner, 2026-12-10):
            // one tap opens the My Space door at the profiles, Netflix-style.
            Box(
                Modifier.padding(start = 4.dp).size(25.dp).clip(RoundedCornerShape(4.dp))
                    .background(
                        ProfileStore.active?.let { Color(it.colourArgb) } ?: MhRed,
                    )
                    .clickable { onProfile() },
                contentAlignment = Alignment.Center
            ) { IconProfile(16.dp, Color.White, filled = true) }
        }
        AnimatedVisibility(
            visible = chipsVisible,
            enter = expandVertically(tween(180)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Row(Modifier.padding(start = 12.dp, bottom = 7.dp, top = 2.dp)) {
                Chip("Home", mode is Mode.Rails) { onPick(Mode.Rails) }
                Chip("Series", mode is Mode.Browse && mode.type == "tv" && mode.genreId == null) {
                    onPick(Mode.Browse("tv", null, "Series"))
                }
                Chip("Films", mode is Mode.Browse && mode.type == "movie" && mode.genreId == null) {
                    onPick(Mode.Browse("movie", null, "Films"))
                }
                Chip(
                    "Categories",
                    (mode is Mode.Browse && mode.genreId != null) || mode is Mode.MbBrowse,
                    arrow = true
                ) { onCategories() }
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, arrow: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(20.dp))
            .background(if (on) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.35f))
            .border(1.dp, if (on) Color.Transparent else Color(0x59FFFFFF), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = if (on) Color.Black else Color.White, fontSize = 12.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
        if (arrow) {
            Spacer(Modifier.width(4.dp))
            TriangleGlyph(TriangleDir.Down, 9.dp, if (on) Color.Black else Color.White)
        }
    }
}

/**
 * Netflix presents its hero as an inset card with a hairline light edge and the artwork
 * masked out under the buttons. Same here (R-B5), so the title never fights the top bar.
 */
@Composable
private fun HeroCard(card: Card, topInset: Dp, onOpen: () -> Unit) {
    Column(Modifier.padding(top = topInset + 84.dp, start = 14.dp, end = 14.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(0.76f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(10.dp))
                .background(MhCard)
                .clickable { onOpen() }
        ) {
            AsyncImage(
                model = MbImg.wide(card.posterHi ?: card.backdrop),
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0.42f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.92f)
                    )
                )
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    card.title.uppercase(),
                    color = Color.White,
                    fontSize = 24.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreBadge(card.score, card.votes)
                    card.year?.let {
                        Spacer(Modifier.width(9.dp))
                        Text(it, color = MhTextSecondary, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(Color.White)
                            .clickable { onOpen() }.padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconPlay(14.dp, Color.Black)
                        Spacer(Modifier.width(7.dp))
                        Text("Play", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(Color(0x8A5A5A5C))
                            .clickable { onOpen() }.padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconPlus(14.dp, Color.White)
                        Spacer(Modifier.width(7.dp))
                        Text("My List", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun Rail(title: String, items: List<Card>, numbered: Boolean, onOpen: (Card) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(if (numbered) 0.dp else 8.dp)
        ) {
            itemsIndexed(items) { index, c ->
                if (numbered) {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(end = 6.dp)) {
                        Text("${index + 1}", color = Color(0xFF2A2A2A), fontSize = 70.sp, fontWeight = FontWeight.Black)
                        PosterCard(c, 90.dp, onOpen)
                    }
                } else {
                    PosterCard(c, 106.dp, onOpen)
                }
            }
        }
    }
}

/**
 * A shelf that keeps going, the way Netflix does. The gateway ships twenty items and a
 * page-two signal; a shelf capped there forever was a UI choice, not a data limit -- every
 * genre TMDB tracks runs into the hundreds of pages. This asks for the next twenty once the
 * finger is a few posters from the end, appends them, and asks again, until the gateway
 * says a page came back short (`hasMore=false`) or there is nothing left to try.
 */
@Composable
private fun PagedRail(row: Row, onOpen: (Card) -> Unit) {
    if (row.items.isEmpty()) return
    // Pages appended earlier are remembered outside composition, so a shelf the reader
    // had scrolled deep into is still that long when he comes back — and the position
    // LazyRow restores still points at a real poster.
    var pages by remember(row.id) { mutableStateOf(HomeMemory.extraPagesOf(row.id)) }
    var next by remember(row.id) { mutableStateOf(HomeMemory.nextPageOf(row)) }
    var loading by remember(row.id) { mutableStateOf(false) }
    val all = remember(row.items, pages) { row.items + pages.flatten() }
    val state = rememberLazyListState()

    LaunchedEffect(row.id, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { lastVisible ->
                val n = next
                if (!loading && n != null && lastVisible >= all.size - 6) {
                    loading = true
                    runCatching { Api.row(row.id, n) }
                        .onSuccess { more ->
                            if (more.items.isNotEmpty()) pages = pages + listOf(more.items)
                            next = more.nextPage.takeIf { more.hasMore }
                            HomeMemory.remember(row.id, pages, next)
                        }
                    loading = false
                }
            }
    }

    Column(Modifier.padding(top = 18.dp)) {
        Text(
            row.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(if (row.numbered) 0.dp else 8.dp)
        ) {
            itemsIndexed(all) { index, c ->
                if (row.numbered) {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(end = 6.dp)) {
                        Text("${index + 1}", color = Color(0xFF2A2A2A), fontSize = 70.sp, fontWeight = FontWeight.Black)
                        PosterCard(c, 90.dp, onOpen)
                    }
                } else {
                    PosterCard(c, 106.dp, onOpen)
                }
            }
            if (loading) {
                item {
                    Box(Modifier.width(106.dp).aspectRatio(2f / 3f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.padding(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun RailPlaceholder(title: String) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 14.dp, bottom = 8.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(6) {
                dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                    Modifier.width(106.dp).aspectRatio(2f / 3f)
                )
            }
        }
    }
}

/**
 * Picking a category swaps what the page lists. The shell stays exactly as it is.
 *
 * A category is our own catalogue plus what the extra one adds to it. Our page loads
 * first, always, and each page of it is followed by one page of the matching slice with
 * everything already on screen excluded — so a title we carry keeps its own record and its
 * own genre, and a title only the other catalogue has still turns up in the category it
 * belongs to instead of nowhere. When our own pages run out the category keeps going on
 * the slice alone. An unreachable slice costs the category nothing: it is simply our page.
 */
@Composable
private fun BrowseGrid(
    type: String,
    genreId: Int?,
    label: String,
    mbRails: List<MovieBoxClient.Rail>,
    state: androidx.compose.foundation.lazy.LazyListState,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
) {
    // Two lists, never mixed up: ours as the gateway sends it, and what the extra
    // catalogue adds on top. The page shows ours first, in the gateway's own order.
    var ours by remember(type, genreId) { mutableStateOf<List<Card>>(emptyList()) }
    var extra by remember(type, genreId) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(type, genreId) { mutableIntStateOf(1) }
    var totalPages by remember(type, genreId) { mutableIntStateOf(1) }
    var loading by remember(type, genreId) { mutableStateOf(false) }
    // The slices that belong to this category. A genre we do not own has none, and its
    // page comes from the extra catalogue alone (see Mode.MbBrowse).
    val fills = remember(type, genreId, mbRails) {
        // mapGenre 0 belongs to the "All Films" and "All Series" pages, which have no
        // genre of their own and are still ours to fill.
        mbRails.filter { !it.adult && it.mapType == type && it.mapGenre == (genreId ?: 0) }
    }
    var mbMore by remember(type, genreId) { mutableStateOf(true) }
    val items = ours + extra

    LaunchedEffect(type, genreId, page, Settings.familyModeEffective, fills) {
        loading = true
        runCatching { Api.browse(type, genreId, null, "popularity.desc", page) }.onSuccess { r ->
            ours = if (page == 1) r.items else ours + r.items
            totalPages = r.totalPages
        }
        // One page of every matching slice, appended, never replacing. What we already
        // show — ours and what earlier pages added — is excluded by plain title, so our
        // own copy of a title is the one that stays.
        if (fills.isNotEmpty() && mbMore) {
            var any = false
            for (rail in fills) {
                val have = (ours + extra).map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
                val (cards, more) = mbFill(rail, page, have)
                if (cards.isNotEmpty()) extra = extra + cards
                if (more) any = true
            }
            mbMore = any
        }
        loading = false
    }

    val canGrow = page < totalPages || mbMore

    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item { Spacer(Modifier.height(topInset + 92.dp)) }
        items(items.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                row.forEach { c ->
                    Box(Modifier.weight(1f).padding(horizontal = 3.dp)) {
                        PosterCard(c, null, onOpen, modifier = Modifier.fillMaxWidth())
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f).padding(horizontal = 3.dp)) }
            }
        }
        if (canGrow) {
            item {
                LaunchedEffect(items.size) { if (!loading) page += 1 }
                Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }
        }
        item { Spacer(Modifier.height(bottomInset + 96.dp)) }
    }
}

@Composable
private fun CategorySheet(
    genres: GenreList?,
    mbRails: List<MovieBoxClient.Rail>,
    topInset: Dp,
    onClose: () -> Unit,
    onPick: (String, Int?, String) -> Unit,
    onPickMb: (MovieBoxClient.Rail) -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.93f)).clickable { onClose() }
    ) {
        LazyColumn(Modifier.fillMaxSize().padding(top = topInset + 60.dp)) {
            item {
                Text(
                    "Categories",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 20.dp, bottom = 12.dp)
                )
            }
            item { CatRow("All Films") { onPick("movie", null, "Films") } }
            item { CatRow("All Series") { onPick("tv", null, "Series") } }
            // Categories we do not own ourselves — Anime is the one that matters, since
            // TMDB has no such genre — are listed here as plain categories, with no
            // mention of where their titles come from. Under Family Mode the 18+ block is
            // not listed at all: an entry a child can see is an entry a child can press.
            val mbExtra = mbRails.filter { !it.adult && it.extra }
            val mbAdult = if (Settings.familyModeEffective) emptyList() else mbRails.filter { it.adult }
            if (mbExtra.isNotEmpty()) {
                items(mbExtra) { r -> CatRow(r.title) { onPickMb(r) } }
            }
            genres?.movie?.let { list ->
                item {
                    Text(
                        "FILM GENRES",
                        color = MhTextDim,
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)
                    )
                }
                items(list) { g -> CatRow(g.name) { onPick("movie", g.id, g.name) } }
            }
            genres?.tv?.let { list ->
                item {
                    Text(
                        "SERIES GENRES",
                        color = MhTextDim,
                        fontSize = 11.sp,
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)
                    )
                }
                items(list) { g -> CatRow(g.name) { onPick("tv", g.id, g.name) } }
            }
            if (mbAdult.isNotEmpty()) {
                item { SheetHeading("18+") }
                items(mbAdult) { r -> CatRow(r.title) { onPickMb(r) } }
            }
            item { Spacer(Modifier.height(60.dp)) }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(top = topInset + 8.dp, end = 16.dp)
                .clickable { onClose() }.padding(8.dp)
        ) { IconClose(20.dp, Color.White) }
    }
}

@Composable
private fun SheetHeading(text: String) {
    Text(
        text,
        color = MhTextDim,
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 6.dp)
    )
}

@Composable
private fun CatRow(label: String, onClick: () -> Unit) {
    Text(
        label,
        color = Color.White,
        fontSize = 17.sp,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 20.dp, vertical = 11.dp)
    )
}