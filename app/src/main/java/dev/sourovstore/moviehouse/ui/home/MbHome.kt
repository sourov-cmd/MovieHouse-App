package dev.sourovstore.moviehouse.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur

import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.ui.common.BlurHash
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.OfflineShelves
import dev.sourovstore.moviehouse.ui.common.OfflineCard
import dev.sourovstore.moviehouse.ui.common.OfflinePage
import dev.sourovstore.moviehouse.data.MbIdentity
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.Sources
import dev.sourovstore.moviehouse.ui.library.LibMerge
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Perf
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.ui.common.blurPainter
import dev.sourovstore.moviehouse.ui.common.IconBell
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.common.MhLogo
import dev.sourovstore.moviehouse.ui.common.PosterCardTitled
import dev.sourovstore.moviehouse.ui.common.rememberResumed
import dev.sourovstore.moviehouse.ui.common.WideArtwork
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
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

    /*
     * THE PAGE COMES BACK THE SIZE IT WAS (owner, 2026-09-25)
     * =========================================================================
     * *“Homepage থেকে K-Drama এর কোনো ভিডিও চালু করেছি বা ... Poster গুলো Swipe করে করে কিছুদূর
     * গিয়ে কোনো ভিডিও চালু করার পরে Back করলে দেখি Homepage এর যে যায়গায় ছিলাম সে যায়গায় না
     * থেকে অন্য কথাও চলে গেছে”*.
     *
     * Two things were lost when the page left the composition, and together they produce
     * exactly that: landing somewhere else rather than at the beginning.
     *
     *  ১. The shelves this tab had FETCHED (their own live shelf list, and their billboard)
     *     were held in `remember { mutableStateMapOf() }`. Leaving the page dropped them,
     *     so on the way back the page was briefly a much shorter page — and the vertical
     *     position the shell restores (“item 14, offset 260”) is an index into a list that
     *     no longer has fourteen items, which lands the viewer on a different shelf.
     *  ২. Each shelf's sideways position was a `LazyListState` created with
     *     `remember(rail.id)`, which is not saveable either, so every rail also snapped
     *     back to its first poster (see MbRail).
     *
     * Both now live outside composition, next to everything else the page has already
     * loaded, and are thrown away only when Family Mode changes what a shelf may hold.
     */
    val liveShelves = androidx.compose.runtime.mutableStateMapOf<String, List<MovieBoxClient.Rail>>()
    /** The Library's newest titles per tab (see LibraryNewRow), kept like the live shelves. */
    val libraryRows = androidx.compose.runtime.mutableStateMapOf<String, List<Card>>()
    val heroes =
        androidx.compose.runtime.mutableStateMapOf<String, Pair<List<MovieBoxClient.MbBanner>, Int>>()

    fun clear() {
        liveShelves.clear()
        heroes.clear()
    }
    /**
     * The shelf page that was open, kept whole rather than by id.
     *
     * A shelf with sub-tabs hands its page a copy of itself carrying the sub-tab's own
     * category id (see MbRail), and that copy is not in the tab's shelf list — looking it
     * up by id after coming back from a title found nothing and dropped the viewer onto the
     * tab instead of back onto the page he was reading.
     */
    var openRail: MovieBoxClient.Rail? = null
}

/**
 * A SHELF MUST NOT GIVE UP AFTER ONE BAD SECOND (owner, 2026-09-27)
 * =============================================================================
 * *“এখন অ্যাপে ঢুকে দেখতেছি Homepage এ পোস্টারগুলো আসছেই না”* — with his own network
 * working and MovieBox's app loading beside ours.
 *
 * Reproduced and measured the same morning. From a Bangladeshi residential line every
 * one of these calls answers, but each takes 0.7-1.5 s instead of the 0.15-0.4 s they
 * take from a datacentre, and minting the visitor token took 3.9 s. Meanwhile every
 * shelf on this page was written as `runCatching { ... }.getOrNull() ?: return`: ONE
 * timed-out call and that shelf was empty for the life of the app, with nothing asking
 * again. When the token call is the one that times out, every shelf fails at once and
 * the page is the blank one he photographed — and the phone then sits at 0 KB/s, which
 * is exactly what his screenshot shows in the status bar.
 *
 * So every shelf now asks again, patiently, instead of once. Four attempts, backing off
 * 0.8 s, 2 s, 5 s, and the last one is late enough that a phone which has just come back
 * onto a network still fills its home page without the viewer restarting the app.
 */
private val RETRY_BACKOFF_MS = longArrayOf(0, 800, 2_000, 5_000)

private suspend fun <T : Any> keepAsking(what: String, block: suspend () -> T?): T? {
    for (i in RETRY_BACKOFF_MS.indices) {
        if (RETRY_BACKOFF_MS[i] > 0) delay(RETRY_BACKOFF_MS[i])
        val got = runCatching { block() }.getOrNull()
        if (got != null) return got
        Perf.mark("home.retry " + what + " attempt=" + (i + 1))
    }
    return null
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
    /**
     * A short shelf is not a shelf of films, so tapping it opens Clips on that shelf rather
     * than a grid of titles (owner, 2026-09-20). The shell owns the tab switch; this page
     * only says which shelf, and where in it the finger landed.
     */
    onOpenClips: (MovieBoxClient.Rail, List<Card>, Int) -> Unit = { _, _, _ -> },
    /** A round platform logo on the Library row was tapped: the shell opens that platform's grid. */
    onOpenPlatform: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit = {},
    /** The Live hub, from the top bar's pill or the Live rail's See All (owner, 2026-11-18). */
    onOpenLiveHub: () -> Unit = {},
    /** One live event tapped on the Live rail: the shell opens its player page. */
    onOpenLiveEvent: (dev.sourovstore.moviehouse.data.LiveEvent) -> Unit = {},
) {
    /*
     * The line came back after the page was drawn offline (or from disk): everything kept
     * from before is thrown away and the page is rebuilt from the network, once.
     */
    val gen = OfflineShelves.generation
    LaunchedEffect(gen) { if (gen > 0) MbMemory.clear() }
    key(gen) {
        MbHomePage(layout, topInset, bottomInset, onOpen, onSearch, onNotifications, onProfile, onScrolling, onOpenClips, onOpenPlatform, onOpenLiveHub, onOpenLiveEvent)
    }
}

@Composable
private fun MbHomePage(
    layout: MovieBoxClient.Layout,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onScrolling: (Boolean) -> Unit,
    /**
     * A short shelf is not a shelf of films, so tapping it opens Clips on that shelf rather
     * than a grid of titles (owner, 2026-09-20). The shell owns the tab switch; this page
     * only says which shelf, and where in it the finger landed.
     */
    onOpenClips: (MovieBoxClient.Rail, List<Card>, Int) -> Unit = { _, _, _ -> },
    onOpenPlatform: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit = {},
    onOpenLiveHub: () -> Unit = {},
    onOpenLiveEvent: (dev.sourovstore.moviehouse.data.LiveEvent) -> Unit = {},
) {
    // The 18+ tab passes the same three locks as an 18+ shelf: Family Mode off, the
    // account's own switch on, and the age confirmed.
    val tabs = layout.tabs.filter { it.id != "adult" || Settings.adultOnHome() }
    if (tabs.isEmpty()) return
    var tabId by remember {
        mutableStateOf(MbHomeMemory.tab?.takeIf { id -> tabs.any { it.id == id } } ?: tabs.first().id)
    }
    LaunchedEffect(tabId) { MbHomeMemory.tab = tabId }

    /*
     * THEIR OWN SHELVES FOR THIS TAB, LIVE (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * "প্রতিটা Tab এর Category এবংকি Category এর Sub Category থাকলে সেগুলোও সব থাকবে" — so a
     * tab is not the handful of shelves a recipe was written for. When the recipe gives the
     * tab one of their tab ids, every shelf that tab really carries is read from them as
     * the tab is opened (see MovieBoxClient.shelfRails) and drawn in their order, ahead of
     * our own rows for the same tab. Their names, without their pictographs.
     *
     * Kept per tab for as long as the screen lives, so coming back to a tab does not
     * re-fetch it; a shelf they have withdrawn simply stops being drawn.
     */
    val liveShelves = MbHomeMemory.liveShelves
    val openTab = tabs.firstOrNull { it.id == tabId }
    LaunchedEffect(tabId, openTab?.srcTab) {
        val t = openTab ?: return@LaunchedEffect
        if (t.srcTab <= 0 || liveShelves.containsKey(t.id)) return@LaunchedEffect
        runCatching { MovieBoxClient.shelfRails(t) }
            .onSuccess { if (it.isNotEmpty()) liveShelves[t.id] = it }
    }
    /*
     * THEIR BILLBOARD FOR THIS TAB (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * Their tab pages carry wide artwork made for the top of the page, one picture per
     * title, with their own rotation interval. Until now this app cropped a portrait poster
     * into that slot instead — which is his *"পোস্টার ভালোমতো বুঝা যায় না ... কেটে যায়"*.
     * Read once per tab, kept for as long as the screen lives.
     */
    val heroes = MbHomeMemory.heroes
    LaunchedEffect(tabId, openTab?.srcTab) {
        val t = openTab ?: return@LaunchedEffect
        if (t.srcTab <= 0 || heroes.containsKey(t.id)) return@LaunchedEffect
        runCatching { MovieBoxClient.bannersOf(t) }
            .onSuccess { got -> if (got.first.isNotEmpty()) heroes[t.id] = got }
    }
    val ours = layout.rails.filter { it.tab == tabId && (!it.adult || Settings.adultOnHome()) }
    val theirs = (liveShelves[tabId] ?: emptyList())
        .filter { !it.adult || Settings.adultOnHome() }
    // One shelf, one place on the page: a recipe rail written for a shelf they also serve
    // would otherwise be drawn twice under the same name. Theirs wins, because it is the
    // one that is still true today.
    val alsoTheirs = theirs.map { MovieBoxCards.norm(it.title) }.toSet()
    // Shorts do not belong on the front page — see HomeShelves for the owner's ask and why
    // this is a rule about the kind of shelf rather than a list of their shelf names.
    val shelves = HomeShelves.forTab(
        tabId, theirs + ours.filter { MovieBoxCards.norm(it.title) !in alsoTheirs },
    )
    var openRail by remember { mutableStateOf(MbHomeMemory.openRail) }
    LaunchedEffect(openRail) { MbHomeMemory.openRail = openRail }

    // Back from a shelf's own page returns to the shelves, not out of the app.
    BackHandler(enabled = openRail != null) { openRail = null }

    val listState = rememberLazyListState()
    val gridState = rememberLazyListState()
    val active = if (openRail == null) listState else gridState
    LaunchedEffect(active.isScrollInProgress) { onScrolling(active.isScrollInProgress) }
    LaunchedEffect(Settings.familyModeEffective) { MbMemory.syncFamilyMode(Settings.familyModeEffective) }

    Box(Modifier.fillMaxSize().background(MhBg)) {
        val rail = openRail
        /*
         * Offline with nothing kept for this tab: the full "Connect to the internet" page.
         * Checked a beat after the tab is shown, so shelves read from disk get their chance
         * to arrive first.
         */
        val emptyOffline by produceState(false, tabId, Connectivity.online, shelves.size) {
            value = false
            if (Connectivity.online) return@produceState
            delay(900)
            value = !Connectivity.online && heroes[tabId]?.first.isNullOrEmpty() &&
                shelves.none { MbMemory.cardsOf(it.id).isNotEmpty() || MbMemory.homeCards(it.id).isNotEmpty() }
        }
        if (rail == null && emptyOffline) {
            OfflinePage(topPadding = topInset + MbTopStripH)
        } else if (rail != null) {
            MovieBoxGrid(rail, gridState, topInset, bottomInset, onOpen)
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                // The face of the page is the top of this tab's first shelf, so it is this
                // library's own choice of what is big today and it changes when theirs does.
                item(key = "hero:$tabId") {
                    val banners = heroes[tabId]
                    // The bar and the strip are drawn above this page, so the billboard
                    // starts UNDER them (owner, 2026-09-20): their own height is its
                    // clearance, and neither of them ever sits on the picture.
                    val clear = topInset + MbTopStripH
                    when {
                        banners != null && banners.first.isNotEmpty() ->
                            MbBannerHero(banners.first, banners.second, topInset, clear, onOpen)
                        shelves.isNotEmpty() ->
                            MbHero(shelves.first(), topInset, clear, onOpen)
                        else -> Spacer(Modifier.height(clear + 92.dp))
                    }
                }
                // Live Sports (owner, 2026-11-18): the day's live banners under the
                // billboard, on the Home tab only. The rail draws nothing until the feed
                // answers, so the page never waits on it.
                if (tabId == "home") {
                    // The service notice (owner, 2026-11-18): one slim line, only while
                    // the gateway carries one; it cannot be dismissed — it is the
                    // problems notice, and it lives exactly as long as the problem does.
                    item(key = "livenotice:$tabId") {
                        dev.sourovstore.moviehouse.ui.live.LiveNoticeBanner()
                    }
                    item(key = "live:$tabId") {
                        dev.sourovstore.moviehouse.ui.live.LiveRail(onOpenLiveHub, onOpenLiveEvent)
                    }
                }
                // Offline: what was kept from last time stays on the page, with this card in
                // the feed — the reference app's own layout (see OfflineShelves).
                if (!Connectivity.online) item(key = "offline:$tabId") { OfflineCard() }
                // The MovieHouse Library's newest titles (see Lib): one row, on the Home and
                // Bengali tabs, only while the recipe's `sources.library` switch is on. Their
                // shelves above and below are untouched.
                val libHere = Sources.library && (tabId == "home" || tabId == "bengali")
                if (libHere) {
                    // The platforms the Library carries, as a swipeable line of round logos
                    // (owner, 2026-10-08); each opens that platform's own grid. Up top, alone:
                    // "উপরে শুধু Platform টা থাকুক" (owner, 2026-10-09).
                    item(key = "lib-ott:$tabId") {
                        dev.sourovstore.moviehouse.ui.library.LibraryPlatformRow(onOpenPlatform)
                    }
                    // 2026-11-03 (owner): the Library's categories are no longer a separate "Categories" chip line.
                    // A category the page already has a shelf for is poured into that shelf (LibMerge, in MbRail);
                    // the rest get poster shelves of their own, drawn after "New in MovieHouse Library" below.
                }
                // "New in MovieHouse Library" sits under the "Netflix WWE Live & Replay" shelf
                // (owner, 2026-10-09: "New In MovieHouse Library এরগুলো আমাদের Netflix WWE Live
                // & Replay এর নিচে থাকুক"); a tab without that shelf shows it after its last one.
                // MIDNIGHT'S "LIBRARY 18+" (owner, 2026-10-14: cinefreak and movielinkbd 18+ "midnight এ রাখবেন"): the
                // Library's adult titles, one row under Midnight's first shelf, "See all" opens their grid. Only where the
                // Midnight tab itself is allowed (adultOnHome: family mode off, consent and age given).
                val libAdultHere = Sources.library && tabId == "adult" && Settings.adultOnHome()
                val libAfter = if (!libHere) -1 else shelves.indexOfFirst { it.title.contains("WWE", ignoreCase = true) }
                    .let { if (it >= 0) it else shelves.lastIndex }
                itemsIndexed(shelves) { i, r ->
                    if (HomeShelves.drawsAsClipsRow(tabId, r.title, r.subjectType)) {
                        // A SHELF OF SHORTS IS NOT A GRID OF TITLES (owner, 2026-09-20)
                        // *“আমাদের হোমপেজেও এই ক্যাটাগরিগুলো আনতে চাই — ট্যাপ করলে Clips খুলবে,
                        // আর Back করলে ঠিক আগের হোমপেজের জায়গায় ফিরবে”*. The row is drawn
                        // from the shelf's own subjects and a tap hands them to Clips, at the
                        // subject whose poster was tapped. Back returns here, and the page
                        // position is the shell's saved state (see MbHomeMemory), so it lands
                        // on the shelf the viewer left.
                        ClipsShelfRow(r, onOpenClips)
                    } else {
                        // A shelf with sub-tabs hands back the sub-tab that is open, so its
                        // own page shows what the row is showing rather than the shelf's
                        // first one.
                        MbRail(r, onOpen) { opened -> openRail = opened }
                    }
                    if (i == libAfter) {
                        LibraryNewRow(tabId, onOpen)
                        LibCategoryShelves(tabId, onOpen, onOpenPlatform)
                    }
                    if (i == 0 && libAdultHere) LibraryAdultRow(onOpen, onOpenPlatform)
                }
                if (libAdultHere && shelves.isEmpty()) item(key = "lib-adult") { LibraryAdultRow(onOpen, onOpenPlatform) }
                if (libHere && shelves.isEmpty()) item(key = "lib-new:$tabId") {
                    LibraryNewRow(tabId, onOpen)
                    LibCategoryShelves(tabId, onOpen, onOpenPlatform)
                }
                item { Spacer(Modifier.height(bottomInset + 96.dp)) }
            }
        }
        // The bar and the strip sit above the page, so switching tabs never scrolls away
        // from them and the search, notifications and account entries stay where they are
        // on every tab.
        //
        // Over the billboard they are translucent — the picture shows through, the way the
        // original draws it — and they settle into solid black as the billboard scrolls
        // away, in step with the finger rather than in one jump. A shelf's own grid page
        // has no billboard, so there the bar is simply solid.
        val fade by remember {
            derivedStateOf {
                if (openRail != null) 1f
                else if (listState.firstVisibleItemIndex > 0) 1f
                else (listState.firstVisibleItemScrollOffset / 480f).coerceIn(0f, 1f)
            }
        }
        /*
         * THE DARKENING BELONGS TO THE BAR, NOT TO THE PICTURE (owner, 2026-09-16)
         * ---------------------------------------------------------------------
         * *"এখন উল্টা পোস্টারের উপর ডার্কি ভাইব বসিয়েছেন এতে করে উল্টো প্রভাব পরতেছে ফলে পোস্টার
         * ভালোমতো বুঝা যায় না এবংকি ওই সার্চ+ক্যাটাগরি+নোটিফিকেশনে ডার্কি ভাইবটা না দেওয়ায় কিছু
         * কিছু পোস্টারের কারনে এইগুলো বুঝাই যায় না"* — exactly right, and the fix is to move it:
         * the artwork is now drawn clean, and this whole strip (search box, bell, tabs) sits
         * on its own dark band so it stays readable over a bright picture. The band fades
         * into solid black as the billboard scrolls away, which is what it already did.
         */
        Column(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(
                    // Solid enough to read against a white poster, and it ends before the
                    // artwork does, so the picture keeps its own light.
                    // Measured off the original: over the billboard its band is a LIGHT
                    // scrim, the status-bar strip reading only 17-20/255 darker than the
                    // picture below it, same hue. A near-opaque band here is exactly why the
                    // poster's colour never reached the clock (owner, 2026-09-20). Scrolling
                    // away still settles it to solid, as it did.
                    0f to Color.Black.copy(alpha = (0.34f + 0.66f * fade)),
                    0.72f to Color.Black.copy(alpha = (0.52f + 0.48f * fade)),
                    1f to Color.Black.copy(alpha = (0.10f + 0.90f * fade)),
                )
            )
        ) {
            MbTopBar(topInset, openRail?.title, onSearch, onNotifications, onOpenLiveHub)
            if (openRail == null) MbTabStrip(tabs, tabId) { tabId = it }
        }
    }
}

/** The tab strip: the library's own tabs, in the recipe's order, with ours selected. */
/**
 * Our own bar: the logo, the search box, the bell.
 *
 * Rearranged 2026-09-16 on the owner's instruction, to the original's own plan: search is
 * a wide box up here (its doorway — the bar's Search entry is gone), notifications sit
 * beside it, and the account square left this bar because My Space below is the account's
 * one home — two doors to the same room confused more than they helped. On a shelf's own
 * grid page the box gives way to that shelf's name.
 */
@Composable
private fun MbTopBar(
    topInset: Dp,
    heading: String?,
    onSearch: () -> Unit,
    onNotifications: () -> Unit,
    onOpenLive: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth()
            // No gradient of its own any more: the strip above draws one band behind the
            // bar AND the tabs together, so the two no longer fade out separately and
            // leave the tab names sitting unprotected on a bright picture.
            .padding(top = topInset + 6.dp, start = 14.dp, end = 10.dp, bottom = 6.dp),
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
                Modifier.weight(1f).height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(Color(0x33FFFFFF))
                    .clickable { onSearch() }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconSearch(16.dp, Color(0xFFCFCFCF))
                Spacer(Modifier.width(8.dp))
                // Their box shows one of their most-searched titles at a time and turns it
                // over every few seconds; its Search button searches that title (see
                // SearchHints). Nothing to suggest yet: the old words.
                val hint = dev.sourovstore.moviehouse.ui.search.SearchHints.current
                dev.sourovstore.moviehouse.ui.search.RotateSearchHints()
                Text(
                    hint ?: "Search movies, series, shorts",
                    color = Color(0xFFCFCFCF), fontSize = 13.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hint != null) {
                    Text(
                        "Search",
                        color = dev.sourovstore.moviehouse.ui.theme.MhRed,
                        fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            dev.sourovstore.moviehouse.ui.search.SearchMemory.startWith = hint
                            onSearch()
                        }.padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }
        // Order swapped (owner, 2026-11-19): the bell takes the spot beside the search
        // box where the turning-over images sat, and the dual Sports/TV badge — the
        // image that flips between Live Sports and Live TV — sits to the bell's right.
        Box(Modifier.clickable { onNotifications() }.padding(8.dp)) { IconBell(21.dp, Color.White) }
        Spacer(Modifier.width(2.dp))
        // The Live door (owner, 2026-11-18): one round badge — an image in a circle
        // that turns over between Live Sports and Live TV once TV exists.
        dev.sourovstore.moviehouse.ui.live.LiveEntryBadge(onOpenLive)
    }
}

@Composable
private fun MbTabStrip(
    tabs: List<MovieBoxClient.Tab>,
    selected: String,
    onPick: (String) -> Unit,
) {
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
 * THE BILLBOARD, MADE OF THEIR OWN WIDE ARTWORK.
 * =============================================================================
 * The owner, 2026-09-16, on two things at once: the picture up here was cropped and hard to
 * make out, and the darkening sat on the picture instead of on the search box and the tabs.
 *
 * Both had the same cause — the slot was being filled with a *portrait poster* cropped to a
 * wide shape and then dimmed so white text would show on it. Their own tab page publishes
 * wide artwork for this exact slot (16:9, one picture per title, with the title's own
 * subject attached and their own rotation interval), so that is what fills it now:
 *
 *  - the picture is drawn whole, at the shape they published it in — nothing is cut off;
 *  - no scrim on the picture at all. The darkening moved onto the bar (see MbHome), and the
 *    only shading left here is the short fade into the page at the very bottom, which is
 *    what carries the name and the Play button;
 *  - it rotates at THEIR interval (4 seconds on every tab measured), not at ours;
 *  - it is asked for at 1080 px wide as webp, so the billboard costs about 700 KB for a
 *    whole tab instead of about 2.5 MB (measured 2026-09-16), and their blurred preview
 *    stands in until it arrives.
 */
@Composable
private fun MbBannerHero(
    banners: List<MovieBoxClient.MbBanner>,
    intervalSec: Int,
    topInset: Dp,
    stripHeight: Dp,
    onOpen: (Card) -> Unit,
) {
    val pool = remember(banners) {
        banners.filter { b -> b.hit != null }
            .filter { b ->
                val c = MovieBoxCards.card(b.hit!!)
                !Settings.hidden(c.adult, c.mature, c.unrated)
            }
            .take(10)
    }
    if (pool.isEmpty()) {
        Spacer(Modifier.height(topInset + 92.dp))
        return
    }
    val every = (if (intervalSec in 2..30) intervalSec else 7) * 1000L
    val resumed = rememberResumed()
    val pager = rememberPagerState(pageCount = { pool.size })

    /*
     * THE BILLBOARD IS SWIPED BY HAND, AND IT NO LONGER SITS UNDER THE CLOCK
     * =====================================================================================
     * THE OWNER, 2026-09-20, on the same screen: *“Poster টা একদম Moviebox এর মত হতে হবে…
     * Postore এর নিচে নাম থাকবে… এবং ম্যানুয়ালি পোস্টার swipe করা যাবে”*.
     *
     * Three faults, one cause each, all fixed here:
     *  - the name sat ON the artwork, so the picture and the word competed. MovieBox puts the
     *    name UNDER the poster, and that is what this does now;
     *  - the whole slot was laid out from y=0, so the artwork ran up behind the status bar.
     *    [topInset] clears it, the way it already did for every other hero on this page;
     *  - the only way to change the picture was to wait for the timer. It is a pager now, so
     *    a finger changes it — and a finger also STOPS the timer, so it does not yank the
     *    page back out from under the swipe.
     */
    /*
     * THE TIMER IS NOT ITS OWN KEY ANY MORE (owner, 2026-09-20)
     * =============================================================================
     * *“ম্যানুয়ালি পোস্টার swipe করা যাচ্ছে কিন্তু এটা অটো swipe কাজ করে না”* — and this is
     * why: the animating pager sets [PagerState.isScrollInProgress], and that flag WAS one of
     * the keys of the effect that drives it, so the moment the animation began the effect was
     * cancelled and restarted and the wait began again from zero, on every tick. The flag is
     * read inside the loop instead, which is what stopping a finger-swipe needs, and the keys
     * are the ones 1.2.4 used: what the pool is, how long the tick is, whether the app is in
     * front of the viewer. A finger still pauses it, because the loop checks the flag after
     * each wait.
     */
    LaunchedEffect(pool.size, every, resumed) {
        if (pool.size > 1 && resumed) {
            while (true) {
                delay(every)
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage((pager.currentPage + 1) % pool.size)
                }
            }
        }
    }
    val at = pager.currentPage.coerceIn(0, pool.lastIndex)
    val card = remember(at, pool) { MovieBoxCards.card(pool[at].hit!!) }
    /*
     * THE BAND ABOVE THE PICTURE IS THE PICTURE THAT IS SHOWING (owner, 2026-09-21)
     * =============================================================================
     * THE OWNER, on 1.2.14: *“হিরো পোস্টার এখনো ঠিক নাই”*, with his own screenshot. Measured
     * cause: the band was drawn once, from the FIRST banner that had a poster, and then the
     * billboard underneath it rotated — so the blurred band and the sharp picture disagreed
     * from the second picture onwards, and the top of his screen was artwork from a title
     * that was not on it any more. The band is this page's own artwork, so it is drawn from
     * the page the pager is ON.
     */
    val strip = pool[at]
    /*
     * THE BAND IS AS TALL AS THE ARTWORK THIS TAB PUBLISHES (owner, 2026-09-21)
     * ============================================================================
     * *“ShortTV ট্যাবের হিরো পোস্টারগুলো Moviebox এর মত হতে হবে”*, with his screenshot and a
     * recording of theirs. Measured inside their own tab API, every tab, live:
     *
     *   Home / Movie / TV / Tamil / Live — every slide 1920x1080, 1280x720 or 3840x2160: 16:9
     *   ShortTV                        — NINE of ten slides 1080x1080, one 1024x1024: square
     *
     * Their ShortTV tab therefore publishes SQUARE banners, and this band used to draw every
     * tab at a hard 16:9. A square picture in a 16:9 slot keeps only 56% of its height, which
     * is exactly the crop he kept reporting on that tab. So the shape is now read from the
     * size their own answer carries, per band.
     *
     * Their ShortTV card is also a CENTRED CARD with both neighbours showing — their own
     * recording shows the next poster at each edge as it swipes — where ours was full bleed.
     * A square band is drawn that way; a 16:9 band is left exactly as it was.
     */
    val bandAr = remember(pool) {
        HeroFrame.bandArOf(pool.mapNotNull { b ->
            if (b.width > 0 && b.height > 0) HeroFrame.artArFrom(b.width, b.height) else null
        })
    }
    val carousel = bandAr < HeroFrame.ART_AR - 0.05f
    Column(Modifier.fillMaxWidth()) {
        MbHeroStrip(strip.image, strip.blur, stripHeight)
        if (carousel) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val peek = HeroFrame.peekDp(maxWidth.value).dp
                HorizontalPager(
                    state = pager,
                    pageSize = PageSize.Fixed(maxWidth - peek * 2f),
                    contentPadding = PaddingValues(horizontal = peek),
                    pageSpacing = 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) { page ->
                    val s = pool[page]
                    val c = remember(s) { MovieBoxCards.card(s.hit!!) }
                    MbHeroArt(
                        wide = s.image, poster = s.image, blur = s.blur, title = s.name,
                        artAr = bandAr,
                    ) { onOpen(c) }
                }
            }
        } else {
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().aspectRatio(bandAr),
            ) { page ->
                val s = pool[page]
                val c = remember(s) { MovieBoxCards.card(s.hit!!) }
                MbHeroArt(
                    wide = s.image, poster = s.image, blur = s.blur, title = s.name,
                    artAr = bandAr,
                ) { onOpen(c) }
            }
        }
        Spacer(Modifier.height(10.dp))
        // The name under the picture, in a row with a small poster beside it: MovieBox's own
        // arrangement, minus the Play control the owner struck out.
        MbHeroCardRow(card, onOpen)
        // Where in the rotation we are. The dots are taps too, like every banner row.
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            pool.forEachIndexed { i, _ ->
                Box(
                    Modifier.padding(horizontal = 2.dp)
                        .height(2.dp).width(if (i == at) 14.dp else 6.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (i == at) MhRed else Color(0x55FFFFFF))
                )
            }
        }
    }
}

/**
 * A SHELF OF SHORTS, ON THE FRONT PAGE, THAT OPENS CLIPS
 * =============================================================================
 * THE OWNER, 2026-09-20: *“hot short tv, late night shorts, K-Drama shorts, hot movie roundup —
 * আমাদের হোমপেজেও এই ক্যাটাগরিগুলো আনতে চাই; ট্যাপ করলে Clips খুলবে”*, and the day before he had
 * pointed at the same shelf and asked what it was doing on a page of films. Both hold at once
 * if a tap goes to Clips instead of to a grid: the shelf is visible where he wants it, and it
 * never turns the front page into a swipe feed.
 *
 * The cards are the shelf's own subjects, resolved the way every other shelf resolves its
 * page (see MbRail), and the whole row — heading included — is one target, because the
 * heading is where a thumb lands when the row is what the eye went to.
 */
@Composable
private fun ClipsShelfRow(
    shelf: MovieBoxClient.Rail,
    onOpenClips: (MovieBoxClient.Rail, List<Card>, Int) -> Unit,
) {
    var cards by remember(shelf.id) {
        mutableStateOf(MbMemory.cardsOf(shelf.id).ifEmpty { MbMemory.homeCards(shelf.id) })
    }
    var more by remember(shelf.id) { mutableStateOf(MbMemory.moreOf(shelf.id)) }
    LaunchedEffect(shelf.id, Settings.familyModeEffective) {
        if (cards.isNotEmpty()) return@LaunchedEffect
        val got = keepAsking("clips:" + shelf.id) { MovieBoxClient.cataloguePage(shelf, 1) }
            ?: return@LaunchedEffect
        val made = allowed(
            MovieBoxCards.cards(got.hits, emptySet(), shelf.adult, kindsFor(shelf), collapseEditions = true)
        )
        if (made.isNotEmpty()) {
            cards = made
            more = got.hasMore
            MbMemory.rememberHome(shelf.id, made)
            MbMemory.remember(shelf.id, made, 1, got.hasMore)
        }
    }
    // Nothing to show yet: a heading with no posters under it would be a lie on a page that
    // is otherwise complete, so the row waits until it has something.
    if (cards.isEmpty()) return
    Column(Modifier.padding(top = 14.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .clickable { onOpenClips(shelf, cards, 0) }
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                shelf.title,
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.width(6.dp))
            Text("›", color = Color(0xFFB4B4B4), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
            itemsIndexed(cards) { i, c ->
                Box(
                    Modifier.padding(horizontal = 4.dp).width(108.dp)
                        .clickable { onOpenClips(shelf, cards, i) }
                ) {
                    PosterCardTitled(c, { onOpenClips(shelf, cards, i) })
                }
            }
        }
    }
}

/**
 * THE BILLBOARD, MEASURED OFF THE ORIGINAL RATHER THAN GUESSED AT (owner, 2026-09-20)
 * ===============================================================================
 * *“hero poster গুলো হবহু Moviebox এর মতো পার্ফেক্টভবে থাকতে হবে … আমাদের ব্র্যান্ডিংয়ে কিন্তু
 * ডিজাইন Moviebox এর মতোই”*.
 *
 * So the geometry stopped being a style choice: it is read off his own screenshots of the
 * original, five of them at 720x1560 on a 360x780dp screen. Measured there —
 *  - the artwork is EXACTLY 16:9 — the shape they publish it in — so the whole picture is on
 *    screen and nothing is cut off at either side. It used to be drawn into a 302dp slot, AR
 *    1.19 against the artwork's 1.78, which threw away 16.5% of its width on each side, and
 *    that is the *“পোস্টার কেটে যাচ্ছে”* he kept reporting;
 *  - it begins BELOW the bar and the tab strip rather than behind them, so the clock, the
 *    search box and the tabs are always readable and never sit on the picture (owner,
 *    2026-09-20). Their own band above the artwork is a smooth ground, not artwork;
 *  - the picture keeps their LIGHT scrim, not a black bar;
 *  - the bottom of the picture does not cut, it softens and fades into the page;
 *  - the name is NOT on the picture. Under it sits a row: a small poster, the name beside it,
 *    and a year and genre line under the name.
 *
 * The Play control is deliberately absent: *“শুধু play নয় এখানে play না রেখেই ছোটো করে নিচেও
 * টাইটেলের সাথে পোস্টার রাখবেন”*. The row itself opens the title.
 */
private val MbHeroArtAr = HeroFrame.ART_AR

/**
 * THE BAR AND THE STRIP, WHOSE OWN HEIGHT THE BILLBOARD STARTS BELOW
 * =====================================================================================
 * THE OWNER, 2026-09-20: *“কনফার্ম করবেন আমাদের সার্চ বক্স + ক্যাটাগরি ট্যাবগুলো হিরো আর্টের
 * উপর পড়ে না, আর হিরো কনটেন্ট স্টেটাস বারের ভেতরে উঠে যায় না — তাদেরটা সবসময় পরিষ্কারভাবে
 * পড়া যায়”*. Measured on his own pictures, that is exactly what the original does: their
 * artwork band begins below the bar, and the strip above it is their own smooth ground.
 * So the strip's height is the billboard's top clearance, read off the drawn bar itself.
 */
private val MbTopStripH = HeroFrame.TOP_STRIP_DP.dp

/** The ground under the bar when a page carries no colour to tint it with: flat, never art. */
private val MbStripGround = Color(0xFF101116)
private val MbHeroThumbW = 42.dp
private val MbHeroThumbH = 60.dp

/**
 * THE BLURRED POSTER BEHIND THE BAR AND THE TABS (owner, 2026-09-20)
 * =============================================================================
 * *“top bar (status/time/battery + tabs + search) must be BLURRED-poster style like
 * the original”* — and this is what his own screenshots of theirs show: the band the clock,
 * the search box and the tabs sit on is the page's own artwork, blurred, and the SHARP
 * picture begins underneath it. Measured on his two shots at 720x1560: their strip's hue
 * matches the billboard's exactly (delta 0 degrees), while ours was a flat dark ground
 * (delta 301 degrees).
 *
 * So it is a band of its own, [height] tall, sitting exactly where the old empty spacer
 * was — which keeps the sharp artwork out from under the bar (the earlier complaint) while
 * giving the bar the artwork's own colour to sit on (this one). Below API 31 blur() is a
 * no-op and the band shows the picture itself, still far closer to theirs than a flat ground.
 */
@Composable
private fun MbHeroStrip(art: String?, blur: String?, height: Dp) {
    /*
     * THE BAND IS A FLAT GROUND, NOT THE PICTURE DRAWN TWICE (owner, 2026-09-21)
     * =========================================================================
     * *“পোস্টার এখনো REPEAT হয় … স্টেটাস বার/সার্চ/ট্যাব এর নিচে একই পোস্টার আবার”*.
     *
     * This used to draw the artwork again, blurred, behind the bar. Measured on his own
     * frames at 720x1560, that is precisely what the eye reads as a repeat:
     *
     *   their band — 3 to 19 unique colours in the row, std 0.07-0.43, high-frequency
     *   energy 0.00 (a flat ground), and its mean tracks their own artwork's mean;
     *   our band — 106 to 571 unique colours, std up to 42.8, ncc(band, art) = +0.47,
     *   so the band WAS the same picture.
     *
     * So the band is now one flat colour: the artwork's own average, which is what a
     * BlurHash's DC term already holds. No network call, no second decode, and while a
     * page has no hash it is a plain ground — never the picture twice.
     *
     * [art] is still taken because the caller owns the page it belongs to; nothing here
     * fetches it any more.
     */
    val ground = remember(blur) { BlurHash.averageArgb(blur) }
    Box(Modifier.fillMaxWidth().height(height)) {
        Box(
            Modifier.matchParentSize()
                .background(ground?.let { Color(it) } ?: MbStripGround)
        )
    }
}

/** The artwork, full bleed to y=0, with their light top scrim and softened tail. */
@Composable
private fun MbHeroArt(
    wide: String?,
    poster: String?,
    blur: String?,
    title: String?,
    /**
     * The shape to draw this picture at — the shape its own tab publishes, not always 16:9.
     * Measured 2026-09-21: ShortTV's slides are 1080x1080 while every other tab's are 16:9,
     * and forcing a square picture into the 16:9 slot is what cut the owner's ShortTV
     * poster's top and bottom off.
     */
    artAr: Float = MbHeroArtAr,
    onOpen: () -> Unit,
) {
    val art = MbImg.wide(wide?.takeIf { it.isNotBlank() } ?: poster.orEmpty())
    Box(Modifier.fillMaxWidth().aspectRatio(artAr).clickable { onOpen() }) {
        AsyncImage(
            model = art,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            placeholder = blurPainter(blur),
            modifier = Modifier.matchParentSize(),
        )
        // The tail: the same picture, blurred, kept only in the lower band by a DstIn mask so
        // the crop lines up with the sharp one above. Below API 31 blur() is a no-op and the
        // fade alone carries the edge, the way WideArtwork already documents.
        Box(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().blur(20.dp),
            )
            Box(
                Modifier.matchParentSize().drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.45f to Color.Transparent, 0.72f to Color.Transparent, 1f to Color.Black,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0.80f to Color.Transparent, 1f to MhBg),
            )
        )
        // Their own status-bar scrim: light enough that the poster keeps its colour.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.30f), 0.26f to Color.Transparent),
            )
        )
    }
}

/** The row under the picture: small poster, name, year and genre. No Play control. */
@Composable
private fun MbHeroCardRow(card: Card, onOpen: (Card) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(card) }
            .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(MbHeroThumbW).height(MbHeroThumbH).clip(RoundedCornerShape(6.dp)).background(MhCard)) {
            AsyncImage(
                model = MbImg.poster(card.poster?.takeIf { it.isNotBlank() } ?: card.backdrop.orEmpty()),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = blurPainter(card.blur),
                modifier = Modifier.matchParentSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                MovieBoxCards.plainTitle(card.title),
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                listOfNotNull(card.year?.take(4)?.takeIf { it.isNotBlank() }, card.mbGenres.firstOrNull())
                    .joinToString("   ·   "),
                color = MhTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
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
private fun MbHero(
    rail: MovieBoxClient.Rail,
    topInset: Dp,
    stripHeight: Dp,
    onOpen: (Card) -> Unit,
) {
    var cards by remember(rail.id) { mutableStateOf(MbMemory.homeCards(rail.id)) }
    LaunchedEffect(rail.id, Settings.familyModeEffective) {
        if (cards.isNotEmpty()) return@LaunchedEffect
        val got = keepAsking("hero:" + rail.id) { MovieBoxClient.cataloguePage(rail, 1) }
            ?: return@LaunchedEffect
        val made = allowed(MovieBoxCards.cards(got.hits, emptySet(), rail.adult, kindsFor(rail), collapseEditions = true))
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
    val pool = cards.take(8)
    /*
     * THIS HERO IS SWIPED BY HAND TOO, AND IT SAYS WHERE IT IS (owner, 2026-09-20)
     * ===============================================================================
     * *"Hindi/Bengali/Tamil/Telugu/Language tabs — hero cropped, NOT swipeable, no dot
     * indicator"*. Two separate causes, both fixed here:
     *
     *  - these tabs are `SubjTab`s, so their banner shelf answers with nothing at all and
     *    the page falls through to THIS hero. It used to be a single still with a 7-second
     *    timer and no pager, so a finger could not change the picture and there was nothing
     *    to say how many pictures there were;
     *  - the still was drawn with ContentScale.Crop into the 16:9 slot. A card whose own
     *    wide artwork is missing fell back to its PORTRAIT poster, and cropping a portrait
     *    into a wide slot is what cut the sides off.
     *
     * So: a real pager (finger changes the page, the timer pauses under the finger, exactly
     * like the billboard above), the same dot row the billboard uses, and the artwork asked
     * for at its own 16:9 shape rather than being forced through a crop.
     */
    val resumed = rememberResumed()
    val pager = rememberPagerState(pageCount = { pool.size })
    LaunchedEffect(rail.id, pool.size, resumed) {
        if (pool.size > 1 && resumed) {
            while (true) {
                delay(7000)
                if (!pager.isScrollInProgress) {
                    pager.animateScrollToPage((pager.currentPage + 1) % pool.size)
                }
            }
        }
    }
    val at = pager.currentPage.coerceIn(0, pool.lastIndex)
    val show = pool[at]
    // The same band as the billboard's, from the page this pager is ON rather than from the
    // first card of the shelf (owner, 2026-09-21 — see the note on the billboard above).
    Column(Modifier.fillMaxWidth()) {
        MbHeroStrip(
            show.backdrop?.takeIf { it.isNotBlank() } ?: show.posterHi ?: show.poster,
            show.blur, stripHeight,
        )
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().aspectRatio(MbHeroArtAr)) { page ->
            val p = pool[page]
            MbHeroArt(
                wide = p.backdrop, poster = p.posterHi ?: p.poster,
                blur = p.blur, title = p.title,
            ) { onOpen(p) }
        }
        Spacer(Modifier.height(10.dp))
        MbHeroCardRow(show, onOpen)
        // Where in the rotation we are, the same dots the billboard carries.
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            pool.forEachIndexed { i, _ ->
                Box(
                    Modifier.padding(horizontal = 2.dp)
                        .height(2.dp).width(if (i == at) 14.dp else 6.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(if (i == at) MhRed else Color(0x55FFFFFF))
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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
    shelf: MovieBoxClient.Rail,
    onOpen: (Card) -> Unit,
    onSeeAll: (MovieBoxClient.Rail) -> Unit,
) {
    /*
     * THEIR SHELVES WITH SUB-TABS (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * Five of their sections are a row with chips over it — Trending Movies with TOP Movies,
     * Cinema, Bollywood, South Indian, Hollywood, New Bengali, New Punjabi, New Release —
     * and this app used to draw none of them at all (their rows sit one level down in the
     * answer; see MovieBoxMobile.tabShelvesOf). Each chip is its own category with its own
     * pageable id, so picking one changes the row and the page behind it.
     */
    var group by remember(shelf.id) { mutableIntStateOf(0) }
    val groups = shelf.groups
    val rail = remember(shelf.id, group) {
        val g = groups.getOrNull(group) ?: return@remember shelf
        shelf.copy(id = shelf.id + "#" + group, cat = g.cat)
    }
    var cards by remember(rail.id) {
        mutableStateOf(MbMemory.cardsOf(rail.id).ifEmpty { MbMemory.homeCards(rail.id) })
    }
    var page by remember(rail.id) { mutableIntStateOf(MbMemory.pageOf(rail.id)) }
    var more by remember(rail.id) { mutableStateOf(MbMemory.moreOf(rail.id)) }
    var loading by remember(rail.id) { mutableStateOf(false) }
    /** Attempts, so a page that failed is asked again without waiting for the finger. */
    var tries by remember(rail.id) { mutableIntStateOf(0) }
    var failedAt by remember(rail.id) { mutableIntStateOf(-1) }
    /*
     * TWO SCROLL POSITIONS, AND EACH BELONGS TO SOMETHING DIFFERENT (owner, 2026-09-17)
     * -------------------------------------------------------------------------
     * *"ধরেন আমি New Relaese অপশনটাতে ক্লিক করলাম ... সেই Swipe করা ওই যায়গাটার ওইখানে না
     * থেকে আবার সেই প্রথমটার ওইখানেই চলে যায়"*, and *"Top Movies এর ... পোস্টারগুলো কিছুদূর
     * Swipe করেছি ... তারপর New Bengali তে গেলাম তখন দেখি New Bengali পোস্টারগুলোও Swipe
     * করাই থাকতেছে"*. Both were state kept at the wrong level:
     *
     *  - The CHIP strip's state used to be created inside the `LazyRow` call below, which
     *    sits under `if (cards.isEmpty()) return`. Tapping a chip empties `cards` for one
     *    frame (a group this session has not loaded yet), the early return tears the whole
     *    Column down, and the strip comes back new — at the first chip. It is now held
     *    here, above the return, so it survives exactly the way this row's state does.
     *    (That is also why the second tap on the same chip behaved: by then the cards were
     *    cached, so nothing was torn down.)
     *  - The POSTER row's state was one object for the whole shelf, shared by every chip,
     *    so a different chip's row opened at the offset the previous one had been left at.
     *    It is keyed on `rail.id` now — the id already carries the chip — so each chip's
     *    row starts where that chip was left, and a new chip starts at the beginning.
     */
    val chipsState = rememberLazyListState()
    /*
     * And the shelf opens where the viewer left it (owner, 2026-09-25) — the position is
     * kept next to this shelf's cards in [MbMemory], because a state created here is lost
     * with the page while the cards are not, and restoring cards without their position is
     * what put him "অন্য কথাও" on the way back.
     */
    val state = remember(rail.id) {
        // Where this shelf was left — but never past where it can go. A shelf that came
        // back shorter than it was (Family Mode flipped, a refresh dropped a title) would
        // otherwise be asked to open at a poster that no longer exists.
        val at = MbMemory.railPosition(rail.id)
        val last = (MbMemory.cardsOf(rail.id).size - 1).coerceAtLeast(0)
        val index = at.first.coerceIn(0, last)
        LazyListState(index, if (index == at.first) at.second.coerceAtLeast(0) else 0)
    }
    LaunchedEffect(rail.id) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (index, offset) -> MbMemory.rememberRailPosition(rail.id, index, offset) }
    }

    // The Library category poured into this shelf, if its name is one the Library also carries (see LibMerge).
    val libSlug = if (Sources.library && !rail.adult) LibMerge.slugFor(groups.getOrNull(group)?.title ?: rail.title) else null

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        // MovieBox has run out and only the Library still pages: no MovieBox request at all.
        if (libSlug != null && cards.isNotEmpty() && LibMerge.mbDone(rail.id)) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            val lib = allowed(LibMerge.next(rail.id, libSlug, 6))
                .filter { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) !in have }
            cards = cards + lib
            more = LibMerge.hasMore(rail.id)
            MbMemory.remember(rail.id, cards, page, more)
            tries += 1
            loading = false
            return
        }
        val next = (if (cards.isEmpty()) 0 else page) + 1
        // The first page of a shelf is the one the page cannot do without, so it is asked
        // for patiently; later pages are the viewer's own scrolling and one try is enough.
        val got = if (cards.isEmpty()) keepAsking("rail:" + rail.id) { MovieBoxClient.cataloguePage(rail, next) }
        else runCatching { MovieBoxClient.cataloguePage(rail, next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            var add = allowed(MovieBoxCards.cards(got.hits, have, rail.adult, kindsFor(rail), collapseEditions = true))
            if (libSlug != null) {
                if (next == 1) LibMerge.reset(rail.id)
                if (!got.hasMore) LibMerge.markMbDone(rail.id)
                val seen = have + add.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }
                add = add + allowed(LibMerge.next(rail.id, libSlug, 6))
                    .filter { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) !in seen }
            }
            cards = cards + add
            page = next
            more = got.hasMore || (libSlug != null && LibMerge.hasMore(rail.id))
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

    LaunchedEffect(rail.id, Settings.familyModeEffective) { if (cards.isEmpty()) loadNext() }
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
            Modifier.fillMaxWidth().clickable { onSeeAll(groups.getOrNull(group)?.let { g -> rail.copy(title = g.title) } ?: rail) }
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
        if (groups.size > 1) {
            LazyRow(state = chipsState, contentPadding = PaddingValues(start = 14.dp, end = 14.dp)) {
                items(groups.size) { i ->
                    val on = i == group
                    Box(
                        Modifier.padding(end = 8.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (on) Color(0x2EE50914) else Color(0xFF1C1C1C))
                            .clickable { if (!on) group = i }
                            .padding(horizontal = 11.dp, vertical = 5.dp)
                    ) {
                        Text(
                            groups[i].title,
                            color = if (on) MhRed else Color(0xFFC4C4C4),
                            fontSize = 12.sp,
                            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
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

/** Midnight's "Library 18+" row (see Api.libAdult): the first page, kept while the screen lives; "See all" opens the grid. */
@Composable
private fun LibraryAdultRow(onOpen: (Card) -> Unit, onOpenAll: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit) {
    val cards = MbHomeMemory.libraryRows
    LaunchedEffect(Unit) {
        if (cards.containsKey(LIB_ADULT_KEY)) return@LaunchedEffect
        val got = runCatching { Api.libAdult(page = 1) }.getOrNull()?.items.orEmpty()
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        cards[LIB_ADULT_KEY] = got
    }
    val list = cards[LIB_ADULT_KEY].orEmpty()
    if (list.isEmpty() || !Settings.adultOnHome()) return
    Column {
        Spacer(Modifier.height(18.dp))
        Box {
            dev.sourovstore.moviehouse.ui.detail.ForYouRow(list, "Library 18+", onOpen)
            Text(
                "See all",
                color = Color(0xFFB3B3B3), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 16.dp)
                    .clickable { onOpenAll(dev.sourovstore.moviehouse.data.LibPlatform(dev.sourovstore.moviehouse.ui.library.LIB_ADULT_SLUG, "Library 18+")) },
            )
        }
    }
}

private const val LIB_ADULT_KEY = "midnight-lib-18plus"

/**
 * "New in MovieHouse Library": the newest titles of the catalog's second source, from the gateway
 * (`/v1/lib/new`, an hour's cache), Bangla first on the Bengali tab. Kept for as long as the
 * screen lives; drawn only when there is something to draw. Nothing MovieBox-related is read.
 */
@Composable
private fun LibraryNewRow(tabId: String, onOpen: (Card) -> Unit) {
    val lang = if (tabId == "bengali") "Bangla" else null
    val cards = MbHomeMemory.libraryRows
    LaunchedEffect(tabId) {
        if (cards.containsKey(tabId)) return@LaunchedEffect
        val got = runCatching { Api.libNew(lang) }.getOrNull()?.items.orEmpty()
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        cards[tabId] = got
    }
    val list = cards[tabId].orEmpty()
    if (list.isEmpty()) return
    Column {
        Spacer(Modifier.height(18.dp))
        dev.sourovstore.moviehouse.ui.detail.ForYouRow(list, if (lang != null) "New Bangla \u2022 MovieHouse Library" else "New in MovieHouse Library", onOpen)
    }
}


/**
 * The Library categories no MovieBox shelf carries (Bangla Dubbed, Bangla Web Series, Dual Audio, Chinese ...), each as
 * a poster shelf of its own that looks and pages like theirs (owner, 2026-11-03: "পোস্টার সহই দেখাবে"). The Bengali tab
 * shows the Bangla ones first. A category some shelf already carries (LibMerge.MERGED) is not repeated here.
 */
@Composable
private fun LibCategoryShelves(
    tabId: String,
    onOpen: (Card) -> Unit,
    onOpenAll: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit,
) {
    val cats = dev.sourovstore.moviehouse.ui.library.LibraryCategories
    var list by remember { mutableStateOf(cats.cached.orEmpty()) }
    LaunchedEffect(Unit) { if (list.isEmpty()) list = cats.load() }
    val own = list.filter { it.slug !in LibMerge.MERGED && it.count > 0 }
        .let { l -> if (tabId == "bengali") l.filter { it.slug.startsWith("bangla") } else l }
    Column {
        own.forEach { c -> LibCategoryShelf(c, onOpen, onOpenAll) }
    }
}

@Composable
private fun LibCategoryShelf(
    cat: dev.sourovstore.moviehouse.data.LibPlatform,
    onOpen: (Card) -> Unit,
    onOpenAll: (dev.sourovstore.moviehouse.data.LibPlatform) -> Unit,
) {
    val key = "libcat:" + cat.slug
    var cards by remember(key) { mutableStateOf(MbMemory.cardsOf(key)) }
    var page by remember(key) { mutableIntStateOf(MbMemory.pageOf(key)) }
    var more by remember(key) { mutableStateOf(MbMemory.moreOf(key)) }
    var loading by remember(key) { mutableStateOf(false) }
    val state = rememberLazyListState()
    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { Api.libBrowse(lc = cat.slug, page = next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            cards = cards + allowed(got.items.filter { !it.adult })
                .filter { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) !in have }
            page = next
            more = got.hasMore && got.items.isNotEmpty()
            MbMemory.remember(key, cards, page, more)
        } else {
            more = cards.isNotEmpty()
        }
        loading = false
    }
    LaunchedEffect(key, Settings.familyModeEffective) { if (cards.isEmpty()) loadNext() }
    LaunchedEffect(key) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (more && !loading && last >= cards.size - 5) loadNext() }
    }
    if (cards.isEmpty()) return
    val all = dev.sourovstore.moviehouse.data.LibPlatform(
        dev.sourovstore.moviehouse.ui.library.LIB_CAT_PREFIX + cat.slug, cat.name, cat.count, null,
    )
    Column(Modifier.padding(top = 14.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpenAll(all) }
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                cat.name,
                color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false),
            )
            Spacer(Modifier.width(6.dp))
            Text("›", color = Color(0xFFB4B4B4), fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = 12.dp)) {
            items(cards) { c ->
                Box(Modifier.padding(horizontal = 4.dp).width(108.dp)) {
                    PosterCardTitled(c, onOpen)
                }
            }
            if (more) {
                item {
                    Box(Modifier.width(64.dp).height(162.dp), Alignment.Center) {
                        CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
