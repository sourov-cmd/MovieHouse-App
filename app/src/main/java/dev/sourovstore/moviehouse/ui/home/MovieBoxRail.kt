package dev.sourovstore.moviehouse.ui.home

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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.PosterCard
import dev.sourovstore.moviehouse.ui.common.PosterCardTitled
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay

/**
 * The extra library on our own pages.
 * =============================================================================
 * A second catalogue (MovieBox's app API) holds a great deal that TMDB does not, and it
 * plays where our older sources do not. It is not presented as a place of its own: there
 * are no shelves named after it and its name appears nowhere on screen. What it does is
 * fill in our own categories — a category page lists our titles first and then, from the
 * matching slice of that catalogue, the titles we do not have — and, where we own no
 * category for a slice at all, that slice is listed as a category in its own right, named
 * the way that catalogue names it.
 *
 * Rules that hold here, all of them the owner's:
 *
 *  • **Nothing is dropped to make a page look tidy.** Every row a page returns becomes a
 *    card, minus only what Family Mode hides and what is already on the screen. No quality
 *    filter, no "cam" filter, no cap on depth.
 *
 *  • **Our own title wins a duplicate.** Deduplication is on the plain title, so a film we
 *    already carry keeps its TMDB record and its TMDB genre, and the extra copy is dropped
 *    rather than added beside it.
 *
 *  • **18+ lives behind its own entry** and is not offered at all under Family Mode.
 *
 *  • **A page remembers itself**, so coming back from a film lands where the finger left it.
 */

/** What Family Mode allows on a page. Adult and unrated extra rows are held back. */
private fun visible(cards: List<Card>): List<Card> =
    cards.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }

/**
 * One page of one slice, as cards, with everything already on the screen excluded.
 *
 * This is the whole of the merge: a category page calls it once per page it loads and
 * appends what comes back. Empty on any failure — a category that already has our own
 * titles must never lose them because the other catalogue was unreachable.
 */
suspend fun mbFill(rail: MovieBoxClient.Rail, page: Int, have: Set<String>): Pair<List<Card>, Boolean> {
    val got = runCatching { MovieBoxClient.cataloguePage(rail, page) }.getOrNull()
        ?: return emptyList<Card>() to false
    return visible(MovieBoxCards.cards(got.hits, have, rail.adult, kindsFor(rail), collapseEditions = true)) to got.hasMore
}

/**
 * One slice of the extra library as a shelf on the home page.
 * =============================================================================
 * The owner's requirement, 2026-09-14: a category that exists on our Categories screen
 * must exist on the home page too — his words were that a slice being in the extra
 * library and in our Categories but missing from Home is not allowed to happen.
 *
 * Two things stopped that, and both are fixed together. The recipe's `home` flag was
 * parsed into `Rail.onHome` and then read **nowhere in the app**, so setting it on the
 * gateway could never have put a shelf on the home page; and the home page drew the
 * gateway's rows and nothing else. This composable is the missing half: which shelves
 * appear, and in what order, still comes from the recipe, so a category can be added or
 * taken away with a Worker deploy rather than an app release.
 *
 * The shelf is never named after that library — the name shown is the one we give it,
 * which is the owner's standing rule and is guarded by NoSourceNameInUiTest.
 */
@Composable
fun MovieBoxHomeRail(rail: MovieBoxClient.Rail, onOpen: (Card) -> Unit) {
    var cards by remember(rail.id) { mutableStateOf(MbMemory.homeCards(rail.id)) }
    LaunchedEffect(rail.id, Settings.familyModeEffective) {
        if (cards.isNotEmpty()) return@LaunchedEffect
        val got = runCatching { MovieBoxClient.cataloguePage(rail, 1) }.getOrNull() ?: return@LaunchedEffect
        // Which kinds this shelf may draw. This line is the fix for a bug the recipe
        // deploy of 2026-09-15 exposed: shelves for their own sections (Sports, Cricket,
        // FightZone, Gaming, Food and Cooking, Music — subjectTypes 6, 8, 9 and 10) were
        // published to every phone and drew NOTHING, because cards() defaults to films and
        // series and silently dropped every row. A shelf with no cards is not drawn, so
        // the shelves simply never appeared and nothing anywhere said why.
        val made = visible(MovieBoxCards.cards(got.hits, emptySet(), rail.adult, kindsFor(rail), collapseEditions = true))
        if (made.isNotEmpty()) { cards = made; MbMemory.rememberHome(rail.id, made) }
    }
    // A shelf that has nothing in it is not drawn at all, rather than left as an empty
    // heading: the home page must not grow a row of blank space because one slice was
    // unreachable for a moment.
    if (cards.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        Text(
            rail.title,
            color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(cards) { c ->
                Box(Modifier.padding(horizontal = 4.dp)) {
                    PosterCard(c, null, onOpen, modifier = Modifier.width(108.dp))
                }
            }
        }
    }
}

/**
 * Which slices belong on the home page, in the recipe's own order.
 *
 * Family Mode removes the adult ones outright. With Family Mode off they are still not
 * shown unless the viewer has turned the 18+ switch on for this account and confirmed
 * their age — all three locks, in [Settings.adultOnHome].
 */
fun homeRails(all: List<MovieBoxClient.Rail>): List<MovieBoxClient.Rail> =
    all.filter { it.onHome && (!it.adult || Settings.adultOnHome()) }

/** The whole of one MovieBox shelf as a grid, for the Categories entry. */
@Composable
fun MovieBoxGrid(
    rail: MovieBoxClient.Rail,
    state: androidx.compose.foundation.lazy.LazyListState,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
) {
    /*
     * The chips are MovieBox's own filter page carried over: rows and values come from
     * their `filter-items` answer for this channel, never from a hardcoded list, and a
     * pick re-asks their list endpoint with the picked value (the owner's rule: every
     * tab's categories AND sub-categories, exactly as the original has them). Shelves
     * that are their hand-curated tab sections or ranking categories have no filter
     * page of their own, so those grids stay chipless.
     */
    val plain = rail.cat.isBlank() && rail.srcTab == 0 && !rail.adult
    var rows by remember(rail.id) { mutableStateOf<List<MovieBoxMobile.FilterRow>>(emptyList()) }
    var picks by remember(rail.id) { mutableStateOf(MbMemory.picksOf(rail.id)) }
    LaunchedEffect(rail.id) {
        if (plain) rows = runCatching { MovieBoxClient.filterRows(rail.subjectType) }.getOrNull().orEmpty()
    }
    /*
     * ORDER, ON A SHELF THAT HAS NO FILTER PAGE OF ITS OWN (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * He asked for the row of chips he sees on their own category pages — For You, Hottest,
     * Latest, Rating — on every category page, including the curated ones like South Indian.
     *
     * Measured the same day: their ranking endpoint, which is what a curated shelf is made
     * of, **ignores** `sort`, `genre`, `year` and `classify` outright — all four sorts came
     * back as the identical rows in the identical order. So there is nothing to ask them
     * for, and asking their list endpoint instead would fill a curated shelf with titles
     * that are not in it.
     *
     * What is honest, and what this does: order the shelf's OWN titles by what they
     * themselves publish. For You is their order untouched, Latest is by release date,
     * Rating is by the IMDb figure on the row, and A–Z is by name. No title enters or
     * leaves the shelf; only the order changes, and the shelf keeps loading its next pages
     * underneath. `sortOf` is pure and is covered by MbShelfOrderTest.
     */
    val curated = rail.cat.isNotBlank()
    var order by remember(rail.id) { mutableStateOf(MbMemory.orderOf(rail.id, MbShelfOrder.DEFAULT)) }
    fun base(type: String) = when (type) {
        "genre" -> rail.genre; "country" -> rail.country; "classify" -> rail.classify
        "sort" -> rail.sort; "year" -> rail.year; else -> ""
    }
    /** What this grid asks their list for: the rail's own slice, refined by the picks. */
    fun query(): MovieBoxClient.Rail {
        if (picks.isEmpty()) return rail
        fun v(type: String): String {
            val p = picks[type] ?: return base(type)
            // "All" and the default sort mean "unfiltered", which this API spells by
            // omission — sending a value it does not know is silently ignored instead.
            return if (p == "All" || (type == "sort" && p == "ForYou")) "" else p
        }
        return rail.copy(
            genre = v("genre"), country = v("country"), classify = v("classify"),
            sort = v("sort"), year = v("year"),
        )
    }

    /*
     * WHAT THIS PAGE HAS ALREADY LOADED, KEPT OUTSIDE COMPOSITION (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"যদি কথাও থেকে কোনো ভিডিও চালু করা হয় আর কোনো কারনে ভিডিও থেকে বের হয়ে যাওয়া হয় তখন অনেক
     * ক্ষেত্রে মনে হয় সেই আগের সেই যায়গায় ফিরিয়ে দেওয়া হয় না"* — open a title from a category
     * page, come back, and you are at the top again.
     *
     * The scroll position itself was never lost (it is saved by the shell). What was lost is
     * every page this grid had fetched: they lived in `remember`, so leaving the screen threw
     * them away, and restoring "row 40" against a list that is twenty items long again puts
     * the reader at the top. MbMemory is the same store the home shelves already use, keyed
     * per shelf AND per chip selection, so a filtered page and an unfiltered one do not
     * overwrite each other.
     */
    val key = remember(rail.id, picks) {
        rail.id + (if (picks.isEmpty()) "" else picks.entries.sortedBy { it.key }
            .joinToString(",", prefix = "|") { it.key + "=" + it.value })
    }
    var cards by remember(key) { mutableStateOf(MbMemory.cardsOf(key)) }
    var page by remember(key) { mutableIntStateOf(MbMemory.pageOf(key)) }
    var more by remember(key) { mutableStateOf(MbMemory.moreOf(key)) }
    var loading by remember(key) { mutableStateOf(false) }
    /*
     * Counts the tries, so a failed page is tried again by itself.
     * -------------------------------------------------------------------------
     * Leaving paging open (below) was only half of the fix for the owner's report that a
     * category stops after a few titles. The loader below runs on `cards.size`, and a
     * failed page does not change it — so nothing asked again until the finger moved,
     * and a category the viewer was already at the end of just sat there. This counter
     * changes on every attempt, which is what makes the next try happen on its own.
     */
    var tries by remember(key) { mutableIntStateOf(0) }

    // The Library category poured into this shelf (see LibMerge); only on the unfiltered page, because the
    // Library cannot honour MovieBox's genre/year/country picks.
    val libSlug = if (dev.sourovstore.moviehouse.data.Sources.library && !rail.adult && picks.isEmpty())
        dev.sourovstore.moviehouse.ui.library.LibMerge.slugFor(rail.title) else null
    val libKey = "grid:" + key

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val merge = dev.sourovstore.moviehouse.ui.library.LibMerge
        if (libSlug != null && cards.isNotEmpty() && merge.mbDone(libKey)) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            cards = cards + visible(merge.next(libKey, libSlug, 9))
                .filter { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) !in have }
            more = merge.hasMore(libKey)
            MbMemory.remember(key, cards, page, more)
            tries += 1
            loading = false
            return
        }
        val next = page + 1
        val got = runCatching { MovieBoxClient.cataloguePage(query(), next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            var add = visible(MovieBoxCards.cards(got.hits, have, rail.adult, kindsFor(rail), collapseEditions = true))
            if (libSlug != null) {
                if (next == 1) merge.reset(libKey)
                if (!got.hasMore) merge.markMbDone(libKey)
                val seen = have + add.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }
                add = add + visible(merge.next(libKey, libSlug, 9))
                    .filter { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) !in seen }
            }
            cards = cards + add
            page = next
            more = got.hasMore || (libSlug != null && merge.hasMore(libKey))
            MbMemory.remember(key, cards, page, more)
        } else {
            /*
             * A moment's failure is not the end of the category.
             * -----------------------------------------------------------------
             * The owner's report, 2026-09-15: a category sometimes shows a few titles and
             * then will not load any more, and closing the app and coming back fixes it.
             * This line was it — `more = false` on a failed page closed the category for
             * good, and only a fresh process reopened it. Their hosts rotate and about 2%
             * of calls need a second try (measured 2026-09-15), so a failure leaves paging
             * open and the next scroll asks again. `more` is only ever closed by their own
             * `hasMore`, or by a first page that genuinely came back empty.
             */
            more = cards.isNotEmpty()
        }
        tries += 1
        loading = false
    }

    LaunchedEffect(key, Settings.familyModeEffective) { if (cards.isEmpty()) loadNext() }
    // What the grid draws: the loaded titles, in the order the chip row asks for.
    val shown = remember(cards, order) { MbShelfOrder.sortOf(cards, order) }

    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item { Spacer(Modifier.height(topInset + 92.dp)) }
        if (rows.isNotEmpty()) {
            item(key = "mb-chips") {
                Column(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
                    rows.forEach { row ->
                        LazyRow(
                            Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            items(row.vals) { v ->
                                val chosen = picks[row.type] ?: base(row.type).ifBlank { row.vals.first() }
                                val on = chosen == v
                                Box(
                                    Modifier.padding(end = 8.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (on) Color(0x2EE50914) else MhCard)
                                        .clickable {
                                            if (!on) {
                                                picks = picks + (row.type to v)
                                                MbMemory.rememberPicks(rail.id, picks)
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        v,
                                        color = if (on) MhRed else Color(0xFFCFCFCF),
                                        fontSize = 12.sp,
                                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (curated) {
            item(key = "mb-order") {
                LazyRow(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    items(MbShelfOrder.ALL) { o ->
                        val on = o == order
                        Box(
                            Modifier.padding(end = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (on) Color(0x2EE50914) else MhCard)
                                .clickable {
                                    if (!on) {
                                        order = o
                                        MbMemory.rememberOrder(rail.id, o)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                MbShelfOrder.label(o),
                                color = if (on) MhRed else Color(0xFFCFCFCF),
                                fontSize = 12.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        items(shown.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                row.forEach { c ->
                    Box(Modifier.weight(1f).padding(horizontal = 3.dp)) {
                        PosterCardTitled(c, onOpen, modifier = Modifier.fillMaxWidth())
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f).padding(horizontal = 3.dp)) }
            }
        }
        if (more) {
            item {
                // A short wait before a retry: their hosts rotate, and asking again at once
                // would only meet the same one. A page that succeeded goes on immediately,
                // because `tries` and `cards.size` both changed and the wait is per attempt.
                LaunchedEffect(cards.size, tries) {
                    if (tries > 0) delay(600)
                    loadNext()
                }
                Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                }
            }
        }
        if (cards.isEmpty() && !loading && !more) {
            item {
                Box(Modifier.fillMaxWidth().padding(top = 60.dp), Alignment.Center) {
                    Text("Nothing here right now.", color = Color.White, fontSize = 13.sp)
                }
            }
        }
        item { Spacer(Modifier.height(bottomInset + 96.dp)) }
    }
}

/**
 * What the extra-catalogue pages have already loaded, kept outside composition for the same
 * reason [HomeMemory] exists: leaving the page must not cost the reader his place.
 */
internal object MbMemory {
    /**
     * Access-ordered and capped: only the twelve most recently opened grids keep their
     * accumulated pages. Before this, every grid ever scrolled kept every card for the
     * life of the process — part of the owner's memory-footprint report (2026-09-16). A
     * grid whose memory was let go reloads from page one, which is what it did on first
     * open anyway.
     */
    private const val KEEP_GRIDS = 12
    private val cards = object : LinkedHashMap<String, List<Card>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Card>>): Boolean {
            val out = size > KEEP_GRIDS
            if (out) { pages.remove(eldest.key); hasMore.remove(eldest.key) }
            return out
        }
    }
    private val pages = mutableMapOf<String, Int>()
    private val hasMore = mutableMapOf<String, Boolean>()
    /** The first page of each home shelf, so the home page refills instantly on return. */
    private val home = mutableMapOf<String, List<Card>>()
    private var familyMode: Boolean? = null

    fun homeCards(id: String): List<Card> = home[id] ?: emptyList()
    fun rememberHome(id: String, list: List<Card>) { home[id] = list }

    /*
     * THE CHIPS A PAGE WAS LEFT ON (owner, 2026-09-17)
     * -------------------------------------------------------------------------
     * *"ধরেন আমি Trending TV Series ক্লিক করে এর ডিটেইলসে আসলাম তখন সেখান থেকে আমি For You
     * থেকে Letest অপশনটা ক্লিক করলাম তারপর ... কোনো পোস্টারে ক্লিক করার পর আবার Back করছি
     * তখন দেখি আবার প্রথমে মানে For You তে চলে এসেছে"*.
     *
     * The picked filters and the chosen order lived in `remember`, which a screen loses
     * the moment it leaves the composition — so coming back from a title rebuilt the page
     * on its defaults, while its cards (kept here) were the filtered ones. They belong
     * with the pages they produced, so they are kept here too, per page id.
     */
    private val chipPicks = mutableMapOf<String, Map<String, String>>()
    private val chipOrder = mutableMapOf<String, String>()

    fun picksOf(id: String): Map<String, String> = chipPicks[id] ?: emptyMap()
    fun rememberPicks(id: String, picks: Map<String, String>) { chipPicks[id] = picks }
    fun orderOf(id: String, fallback: String): String = chipOrder[id] ?: fallback
    fun rememberOrder(id: String, order: String) { chipOrder[id] = order }

    /*
     * WHERE EACH SHELF WAS LEFT SIDEWAYS (owner, 2026-09-25)
     * -------------------------------------------------------------------------
     * A rail's `LazyListState` was created with `remember(rail.id)`, which a page loses the
     * moment it leaves the composition — so every shelf came back at its first poster even
     * though its cards were still here. The position belongs with the cards, so it is kept
     * here: the first visible poster and how far it is scrolled past, per shelf.
     */
    private val railAt = mutableMapOf<String, Pair<Int, Int>>()

    fun railPosition(id: String): Pair<Int, Int> = railAt[id] ?: (0 to 0)
    fun rememberRailPosition(id: String, index: Int, offset: Int) {
        railAt[id] = index to offset
    }

    fun cardsOf(id: String): List<Card> = cards[id] ?: emptyList()
    fun pageOf(id: String): Int = pages[id] ?: 0
    fun moreOf(id: String): Boolean = hasMore[id] ?: true

    fun remember(id: String, list: List<Card>, page: Int, more: Boolean) {
        cards[id] = list
        pages[id] = page
        hasMore[id] = more
    }

    /** Family Mode changes what a shelf may hold, so its memory is thrown away when it flips. */
    fun syncFamilyMode(on: Boolean) {
        if (familyMode != null && familyMode != on) clear()
        familyMode = on
    }

    fun clear() {
        cards.clear()
        pages.clear()
        hasMore.clear()
        home.clear()
        railAt.clear()
        // The fetched shelves and billboards belong to the same page and the same rule.
        MbHomeMemory.clear()
    }
}
