package dev.sourovstore.moviehouse.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbIdentity
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.common.PosterCardTitled
import dev.sourovstore.moviehouse.ui.common.WideArtwork
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay

/**
 * Home, arranged the way the library itself arranges it.
 * =============================================================================
 * The owner's instruction on 2026-09-15: from the home page down, our older sources and
 * TMDB are out of sight and one library runs the app — laid out the way that library lays
 * itself out (its tabs, its categories, its sub-categories), looking like the big
 * platforms and working like it.
 *
 * Everything about the arrangement is data, none of it is written here: the tab strip, the
 * order of the tabs, which shelves hang under which tab and which of them reach the front
 * page all come from the gateway recipe ([MovieBoxClient.Layout]). A category can be
 * added, renamed, reordered or withdrawn with a Worker deploy, and no phone has to install
 * anything. The names shown are ours; the library is never named on screen, which is the
 * owner's standing rule and is guarded by NoSourceNameInUiTest.
 *
 * Three of his rules are load-bearing here and each is implemented in one place:
 *
 *  • **A shelf never stops early.** Swiping a shelf sideways keeps loading its next page
 *    until the library says there are no more (see [MbRail]); nothing is capped at twenty.
 *  • **A poster carries its name**, on one line, cut with an ellipsis — never two or three
 *    lines (see PosterCardTitled).
 *  • **Clips and Music are their own sections**, so they are not on this page at all; the
 *    recipe marks them `home: false` and the tab strip never contains them.
 *
 * The older home page is not deleted anywhere — it is [HomeScreen], still whole, and one
 * boolean in the recipe (`home.legacyVisible`) brings it back on every phone within six
 * hours with nothing to install. That was his condition for hiding it.
 */

/** Which kinds a shelf may draw: features for films and series, the rest for the sections. */
internal fun kindsFor(rail: MovieBoxClient.Rail): Set<MbIdentity.Kind> =
    if (rail.subjectType == 1 || rail.subjectType == 2) MovieBoxCards.FEATURES
    else MovieBoxCards.EXTRAS

/** What Family Mode allows on a page. */
private fun allowed(cards: List<Card>): List<Card> =
    cards.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }

/**
 * Which tab is open and which shelf was opened from it, kept outside composition for the
 * same reason [HomeMemory] is: opening a title and coming back must not throw the viewer
 * back to the first tab.
 */
internal object MbHomeMemory {
    var tab: String? = null
    var openRailId: String? = null
}

/** The origin rows already fetched this session, per tab. Family Mode filters at render. */
internal object MbOriginMemory {
    val rows = mutableMapOf<String, List<MovieBoxClient.OriginRow>>()
}

@Composable
fun MbHome(
    layout: MovieBoxClient.Layout,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onScrolling: (Boolean) -> Unit,
) {
    // An 18+ tab passes the same three locks as an 18+ shelf: Family Mode off, the
    // account's own switch on, and the age confirmed.
    val tabs = layout.tabs.filter { (!it.adult && it.id != "adult") || Settings.adultOnHome() }
    if (tabs.isEmpty()) return
    var tabId by remember {
        mutableStateOf(MbHomeMemory.tab?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.first().id)
    }
    LaunchedEffect(tabId) { MbHomeMemory.tab = tabId }

    val shelves = layout.rails.filter {
        it.tab == tabId && (!it.adult || Settings.adultOnHome())
    }
    /*
     * The origin's own curated layout for this tab (recipe v5, `tabs[].origin`): their
     * banner is the face of the tab and their lists come first under their own names, our
     * recipe rails following. Fetched by the handset so their day's arrangement is ours
     * the same day, and kept for the session so switching tabs does not refetch.
     */
    val tab = tabs.firstOrNull { it.id == tabId }
    var originRows by remember(tabId) {
        mutableStateOf(MbOriginMemory.rows[tabId] ?: emptyList())
    }
    LaunchedEffect(tabId, Settings.familyMode) {
        val t = tab ?: return@LaunchedEffect
        if (t.originTab <= 0 || originRows.isNotEmpty()) return@LaunchedEffect
        val got = runCatching { MovieBoxClient.originTab(t.originTab, t.adult) }
            .getOrElse { emptyList() }
        if (got.isNotEmpty()) {
            originRows = got
            MbOriginMemory.rows[tabId] = got
        }
    }
    val originHero = originRows.firstOrNull { it.hero }?.cards?.let(::allowed).orEmpty()
    val originShelves = originRows.filter { !it.hero }
    var openRail by remember {
        mutableStateOf(layout.rails.firstOrNull { it.id == MbHomeMemory.openRailId })
    }
    LaunchedEffect(openRail) { MbHomeMemory.openRailId = openRail?.id }

    // Back from a shelf's own page returns to the shelves, not out of the app.
    BackHandler(enabled = openRail != null) { openRail = null }

    val listState = rememberLazyListState()
    val gridState = rememberLazyListState()
    val active = if (openRail == null) listState else gridState
    LaunchedEffect(active.isScrollInProgress) { onScrolling(active.isScrollInProgress) }
    LaunchedEffect(Settings.familyMode) { MbMemory.syncFamilyMode(Settings.familyMode) }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        val rail = openRail
        if (rail != null) {
            MovieBoxGrid(rail, gridState, topInset, bottomInset, onOpen)
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                // The face of the page is the top of this tab's first shelf, so it is this
                // library's own choice of what is big today and it changes when theirs does.
                item(key = "hero:$tabId") {
                    if (originHero.isNotEmpty()) {
                        MbHeroCards(originHero, topInset, onOpen)
                    } else {
                        shelves.firstOrNull()?.let { first -> MbHero(first, topInset, onOpen) }
                            ?: Spacer(Modifier.height(topInset + 92.dp))
                    }
                }
                itemsIndexed(originShelves, key = { ix, _ -> "o:$tabId:$ix" }) { _, row ->
                    MbOriginRail(row, onOpen)
                }
                items(shelves) { r ->
                    MbRail(r, onOpen) { openRail = r }
                }
                item { Spacer(Modifier.height(bottomInset + 96.dp)) }
            }
        }
        // The bar and the strip sit above the page, so switching tabs never scrolls away
        // from them and the search and notification entries stay where they are on every
        // tab. Over the hero they are a translucent wash; as the page scrolls they turn
        // solid black, exactly the behaviour the owner asked to match (2026-09-15). One
        // gradient covers bar and strip together — the two stacked gradients this used
        // to be drew a visible band between them.
        val solid by remember {
            derivedStateOf {
                if (active.firstVisibleItemIndex > 0) 1f
                else (active.firstVisibleItemScrollOffset / 220f).coerceIn(0f, 1f)
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Color.Black.copy(alpha = solid))
                .background(Brush.verticalGradient(listOf(Color(0xB8000000), Color(0x00000000))))
        ) {
            MbTopBar(topInset, openRail?.title, onSearch, onNotifications)
            if (openRail == null) MbTabStrip(tabs, tabId) { tabId = it }
        }
    }
}

/**
 * Our own bar: the logo, the search box, and notifications.
 *
 * The account entry that used to sit here is gone on purpose: the bottom bar's My Space
 * is the one way to the account (owner, 2026-09-15 — two Profile buttons was one too
 * many). Search is a visible box rather than a bare icon, the arrangement the owner
 * pointed at, and the bottom bar's Search tab is gone in exchange.
 */
@Composable
private fun MbTopBar(
    topInset: Dp,
    heading: String?,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .padding(top = topInset + 6.dp, start = 14.dp, end = 10.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MhLogo(22.dp)
        if (heading != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                heading, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.weight(1f))
            Box(Modifier.clickable { onSearch() }.padding(8.dp)) { IconSearch(21.dp, Color.White) }
        } else {
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp))
                    .background(Color(0x2EFFFFFF)).clickable { onSearch() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSearch(16.dp, Color(0xFFCFCFCF))
                Spacer(Modifier.width(8.dp))
                Text("Search", color = Color(0xFFB4B4B4), fontSize = 13.sp, maxLines = 1)
            }
        }
        Box(Modifier.clickable { onNotifications() }.padding(8.dp)) { IconBell(21.dp, Color.White) }
    }
}

/** The tab strip: the library's own tabs, in the recipe's order, with ours selected. */
@Composable
private fun MbTabStrip(
    tabs: List<MovieBoxClient.Tab>,
    selected: String,
    onPick: (String) -> Unit,
) {
    // No background of its own: the shared wash behind bar-and-strip lives in MbHome,
    // where it can turn solid with the scroll as one surface.
    Box(Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(tabs, key = { it.id }) { t ->
                val on = t.id == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 9.dp).clickable { onPick(t.id) },
                ) {
                    Text(
                        t.title,
                        color = if (on) Color.White else Color(0xFFB4B4B4),
                        fontSize = 13.sp,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier.height(2.dp).width(if (on) 18.dp else 0.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (on) MhRed else Color.Transparent)
                    )
                }
            }
        }
    }
}

/**
 * The billboard at the top of a tab.
 *
 * It is the first page of that tab's first shelf, rotating every seven seconds, which
 * means it is the library's own idea of what matters today rather than a list of our own:
 * when their order changes, this changes with it, and a title that arrives in their
 * catalogue can appear here without anybody deploying anything.
 */
@Composable
private fun MbHero(rail: MovieBoxClient.Rail, topInset: Dp, onOpen: (Card) -> Unit) {
    var cards by remember(rail.id) { mutableStateOf(MbMemory.homeCards(rail.id)) }
    LaunchedEffect(rail.id, Settings.familyMode) {
        if (cards.isNotEmpty()) return@LaunchedEffect
        val got = runCatching { MovieBoxClient.cataloguePage(rail, 1) }.getOrNull()
            ?: return@LaunchedEffect
        val made = allowed(MovieBoxCards.cards(got.hits, emptySet(), rail.adult, kindsFor(rail)))
        if (made.isNotEmpty()) {
            cards = made
            MbMemory.rememberHome(rail.id, made)
            MbMemory.remember(rail.id, made, 1, got.hasMore)
        }
    }
    if (cards.isEmpty()) {
        Spacer(Modifier.height(topInset + 92.dp))
        return
    }
    MbHeroCards(cards, topInset, onOpen)
}

/**
 * The billboard itself, from rows already in hand — the origin's own banner when the tab
 * mirrors one of theirs (recipe v5), a shelf's first page otherwise. Rotates every seven
 * seconds either way.
 */
@Composable
internal fun MbHeroCards(cards: List<Card>, topInset: Dp, onOpen: (Card) -> Unit) {
    val pool = cards.take(8)
    var at by remember(pool.firstOrNull()?.id, pool.size) { mutableIntStateOf(0) }
    LaunchedEffect(pool.firstOrNull()?.id, pool.size) {
        if (pool.size > 1) {
            while (true) {
                delay(7000)
                at = (at + 1) % pool.size
            }
        }
    }
    val show = pool[at.coerceIn(0, pool.lastIndex)]
    Box(
        Modifier.fillMaxWidth().height(topInset + 300.dp)
            .clickable { onOpen(show) }
    ) {
        WideArtwork(
            show.backdrop, show.posterHi ?: show.poster, show.title,
            modifier = Modifier.matchParentSize(), scrim = 0.30f,
        )
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0.45f to Color.Transparent, 1f to MhBlack,
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
        ) {
            // The origin's own language mark, worn where their hero wears it — the same
            // `corner` field the poster cards carry (owner's rule 2026-09-15: the marks
            // stay on the artwork, and the name shown is the name that plays).
            val mark = show.corner
            if (!mark.isNullOrBlank()) {
                Box(
                    Modifier.clip(RoundedCornerShape(topStart = 4.dp, bottomEnd = 6.dp))
                        .background(Color(0xE6D3320F))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(mark, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(6.dp))
            }
            Text(
                MovieBoxCards.plainTitle(show.title),
                color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(4.dp)).background(Color.White)
                    .clickable { onOpen(show) }
                    .padding(horizontal = 22.dp, vertical = 7.dp)
            ) {
                Text("Play", color = Color.Black, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * One shelf, and it does not stop early.
 * -----------------------------------------------------------------------------
 * The owner's rule, twice stated: swiping a category on the home page must keep bringing
 * its titles until they run out — *"কখনোই সীমিত নেওয়া যাবে না"*. So the shelf pages as the
 * finger approaches its end, exactly as the category page does, and it remembers how far
 * it had got ([MbMemory]) so coming back from a title does not shrink it back to twenty.
 */
@Composable
private fun MbRail(
    rail: MovieBoxClient.Rail,
    onOpen: (Card) -> Unit,
    onSeeAll: () -> Unit,
) {
    var cards by remember(rail.id) {
        mutableStateOf(MbMemory.cardsOf(rail.id).ifEmpty { MbMemory.homeCards(rail.id) })
    }
    var page by remember(rail.id) { mutableIntStateOf(MbMemory.pageOf(rail.id)) }
    var more by remember(rail.id) { mutableStateOf(MbMemory.moreOf(rail.id)) }
    var loading by remember(rail.id) { mutableStateOf(false) }
    /** Attempts, so a page that failed is asked again without waiting for the finger. */
    var tries by remember(rail.id) { mutableIntStateOf(0) }
    var failedAt by remember(rail.id) { mutableIntStateOf(-1) }
    val state = rememberLazyListState()

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val next = (if (cards.isEmpty()) 0 else page) + 1
        val got = runCatching { MovieBoxClient.cataloguePage(rail, next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            val add = allowed(MovieBoxCards.cards(got.hits, have, rail.adult, kindsFor(rail)))
            cards = cards + add
            page = next
            more = got.hasMore
            MbMemory.remember(rail.id, cards, page, more)
            if (next == 1) MbMemory.rememberHome(rail.id, cards)
        } else {
            // A moment's failure is not the end of the shelf: their hosts rotate, and about
            // 2% of calls need a second try (measured 2026-09-15). Paging stays open, and
            // the retry below happens on its own — the viewer's finger is already at the
            // end of the shelf, so nothing else would ask again.
            more = cards.isNotEmpty()
            failedAt = tries
        }
        tries += 1
        loading = false
    }

    LaunchedEffect(rail.id, Settings.familyMode) { if (cards.isEmpty()) loadNext() }
    // One unhurried retry per failure: long enough for their host rotation to move on,
    // short enough that a viewer holding at the end of the shelf sees it fill.
    LaunchedEffect(rail.id, failedAt) {
        if (failedAt < 0 || !more) return@LaunchedEffect
        delay(800)
        loadNext()
    }
    LaunchedEffect(rail.id) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (more && !loading && last >= cards.size - 5) loadNext() }
    }

    // A shelf with nothing in it is not drawn at all, rather than left as a blank heading.
    if (cards.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { onSeeAll() }
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                rail.title,
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.width(6.dp))
            Text("›", color = Color(0xFFB4B4B4), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp)) {
            // No item key on purpose. A key must be unique or Compose throws, and two
            // editions of one title can arrive on different pages with the same local id
            // (their ids are hashed from a subject id, and a title can be listed twice
            // under two names). Losing scroll position on an append is a small cost; a
            // crash on a home shelf is not a cost anybody would accept.
            items(cards) { c ->
                Box(Modifier.padding(horizontal = 4.dp).width(108.dp)) {
                    PosterCardTitled(c, onOpen)
                }
            }
            if (more) {
                item {
                    Box(Modifier.width(64.dp).height(162.dp), Alignment.Center) {
                        CircularProgressIndicator(
                            color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}


/**
 * One of the origin's own curated lists: finite (their list is the whole list), titled the
 * way they title it, drawn with the same cards as every shelf. A ranking list wears its
 * place numbers, exactly as the origin draws its TOP lists.
 */
@Composable
private fun MbOriginRail(row: MovieBoxClient.OriginRow, onOpen: (Card) -> Unit) {
    val cards = row.cards.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
    if (cards.isEmpty()) return
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            row.title.ifBlank { "For You" },
            color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp, bottom = 10.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            itemsIndexed(cards, key = { ix, c -> "" + c.id + ":" + ix }) { ix, c ->
                Box(Modifier.padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (row.numbered) {
                            Text(
                                "" + (ix + 1),
                                color = Color(0xFF3A3A3A), fontSize = 34.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 2.dp),
                            )
                        }
                        PosterCardTitled(c, onOpen, modifier = Modifier.width(108.dp))
                    }
                }
            }
        }
    }
}
