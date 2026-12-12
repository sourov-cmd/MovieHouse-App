package dev.sourovstore.moviehouse.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.isMovieBox
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Sources
import dev.sourovstore.moviehouse.data.TopSearches
import dev.sourovstore.moviehouse.search.playableRank
import dev.sourovstore.moviehouse.search.relevance
import dev.sourovstore.moviehouse.ui.common.WideArtwork
import dev.sourovstore.moviehouse.ui.common.ScoreBadge
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val FieldGrey = Color(0xFF2A2A2A)

/**
 * Instant search. Results arrive while typing (R-D3), the typed part of every suggestion
 * is highlighted in the brand red so the user can see what to type next (R-D4), and a
 * tap opens the title (R-D5). Typo tolerance is served by the gateway, which falls back
 * to a trigram index when TMDB returns nothing (R-D6).
 */
@Composable
fun SearchScreen(
    trending: List<Card>,
    topInset: Dp,
    bottomInset: Dp,
    onBack: () -> Unit,
    onOpen: (Card) -> Unit,
    onScrolling: (Boolean) -> Unit = {},
) {
    /*
     * WHAT THIS SCREEN REMEMBERS, AND WHY IT IS NOT IN `remember` (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * *"কোনোকিছু সার্চ করার পর যেকোনো টাইটেলে ঢুকার পর বের হয়ে গেলে মানে Back করলে ঠিক আগের যায়গায়
     * ফিরত আসেই না"* — search something, open it, come back, and the page is empty again with
     * the keyboard up. Everything the screen had — the words typed, the results, the page it
     * had reached — lived in `remember`, and opening a title unmounts this screen. So it all
     * lives in [SearchMemory] now: process-wide, dropped when the viewer clears the box.
     */
    var query by remember {
        mutableStateOf(SearchMemory.startWith?.also { SearchMemory.startWith = null }?.let { w ->
            Settings.rememberSearch(w); w
        } ?: SearchMemory.query)
    }
    /** Their own search tab, by their own spelling ("All", "Movie", "TV", "Music"…). */
    var tab by remember { mutableStateOf(SearchMemory.tab) }
    var results by remember { mutableStateOf(SearchMemory.results) }
    /**
     * MOVIEHOUSE LIBRARY (2026-10-08, see [dev.sourovstore.moviehouse.data.Lib])
     * -------------------------------------------------------------------------
     * The catalog's second-source titles, kept in their own list and drawn under their own
     * heading below the MovieBox rows. Never merged into [results]: a Library row and a
     * MovieBox row of the same name are two different copies and must stay two rows
     * (owner, 2026-09-16 — one title's video must never open under another's name).
     * Asked only while the recipe's `sources.library` switch is on.
     */
    var libResults by remember { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember { mutableIntStateOf(SearchMemory.page) }
    var more by remember { mutableStateOf(SearchMemory.more) }
    var corrected by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var settled by remember { mutableStateOf("") }
    var paging by remember { mutableStateOf(false) }
    /** Their suggestion words for what is typed so far, and whether they are on screen. */
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var suggestOpen by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    /*
     * THE KEYBOARD GOES AWAY WHEN THE WORDS ARE DONE (2026-09-29)
     * -------------------------------------------------------------------------
     * The box kept its focus after a search, so the keyboard stayed up under the results
     * and — worse — came straight back the moment the viewer returned from a title (the
     * window regains focus, the focused box asks for the keyboard again). With a floating
     * film on screen that keyboard also shoves the window half-way up the page (measured
     * on the test phone: window top at y 1176 instead of 1996), right where the viewer's
     * finger is heading for the results. The Search key and opening a title both put the
     * keyboard away and let go of the box.
     */
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    fun putKeyboardAway() {
        runCatching { keyboard?.hide() }
        runCatching { focusManager.clearFocus(force = true) }
    }
    var recents by remember { mutableStateOf(Settings.recentSearches()) }
    var top by remember { mutableStateOf<TopSearches?>(null) }
    /*
     * What an idle search page shows, from the origin itself.
     *
     * With one library (owner, 2026-09-16) the page may not open on a TMDB trending list:
     * the titles a viewer sees before typing must be titles this app can actually play.
     * `search-rank` is their own search page's opening list (ten films, ten series, plus
     * their "everyone is searching" rows when they have any), so this is theirs, not ours.
     */
    var originTop by remember { mutableStateOf<List<Card>>(emptyList()) }
    /** Their search page, list by list (see MovieBoxMobile.searchRankParts). */
    var originEveryone by remember { mutableStateOf<List<Card>>(emptyList()) }
    var originFilms by remember { mutableStateOf<List<Card>>(emptyList()) }
    var originSeries by remember { mutableStateOf<List<Card>>(emptyList()) }
    /** Which ranking is open under "Top Searches": their films, or their series. */
    var rankTab by remember { mutableStateOf(SearchMemory.rankTab) }
    /** Asking before wiping every recent search, in their words (owner, 2026-09-29). */
    var askClear by remember { mutableStateOf(false) }
    /** The recent words fold to two rows until the viewer opens them, like theirs. */
    var recentsOpen by remember { mutableStateOf(false) }
    RotateSearchHints(active = query.isEmpty())

    // The keyboard is only asked for on a page that is not already showing results, so
    // coming back from a title does not throw the keyboard over what you were reading.
    LaunchedEffect(Unit) { if (results.isEmpty()) runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { runCatching { Api.searches() }.onSuccess { top = it } }
    LaunchedEffect(Unit) {
        if (Sources.legacy) return@LaunchedEffect
        runCatching { MovieBoxClient.topSearchedByList() }.onSuccess { parts ->
            fun cardsOf(k: String) = MovieBoxCards.cards(
                parts[k].orEmpty(), have = emptySet(), collapseEditions = true,
                adultAllowed = Settings.adultOnHome(),
            )
            originEveryone = cardsOf("everyoneSearch")
            originFilms = cardsOf("movie")
            originSeries = cardsOf("tv")
            originTop = originEveryone + originFilms + originSeries
            SearchHints.offer(originEveryone, originFilms, originSeries)
        }
    }

    /** What the origin may show a viewer here, under this account's own switches. */
    fun adultAllowed(): Boolean =
        !Settings.familyModeEffective && Settings.adultConsent && Settings.adultAgeConfirmed

    /** One page of their search, as cards — editions kept apart (owner's rule, 2026-09-14). */
    suspend fun originPage(q: String, which: String, at: Int, have: Set<String>): List<Card> {
        val hits = runCatching { MovieBoxClient.catalogueSearch(q, 20, which, at) }.getOrNull()
            ?: return emptyList()
        return MovieBoxCards.cards(
            hits, have = have, collapseEditions = false, adultAllowed = adultAllowed(),
        )
    }

    /*
     * THEIR SUGGESTIONS, WHILE THE FINGER IS STILL TYPING (owner, 2026-09-16)
     * -------------------------------------------------------------------------
     * They answer twenty suggestion words from four letters. Asked 180 ms after the last
     * keystroke so a fast typist makes one request, not eight.
     */
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) { suggestions = emptyList(); return@LaunchedEffect }
        delay(180)
        val got = runCatching { MovieBoxClient.searchSuggest(q, 8) }.getOrNull().orEmpty()
        if (query.trim() == q) suggestions = got
    }

    // The first page, on every change of the words or of the tab.
    LaunchedEffect(query, tab) {
        val q = query.trim()
        if (q.isEmpty()) {
            results = emptyList(); libResults = emptyList(); loading = false; page = 1; more = true
            SearchMemory.put("", tab, emptyList(), 1, true)
            return@LaunchedEffect
        }
        loading = true
        delay(140)
        /*
         * Both libraries at once, the current one first among equals.
         *
         * The origin catalogue is what the app actually plays, so its hits lead: when both
         * libraries carry a work, the origin card wins (it is the one with the editions,
         * the subtitles and the audio menu behind it). TMDB stays for what the origin has
         * never heard of — the legacy titles the owner asked never to lose — appended by
         * the same relevance the list is sorted by. The two are asked in parallel and each
         * side's failure is silent by design: whatever the other found is on screen and
         * must stay there. The origin is asked from the handset because MovieBox answers
         * Cloudflare's IPs with 429 on the JWT mint — the route playback already takes.
         *
         * One library (owner, 2026-09-16 12:16): while `Sources.legacy` is off the TMDB
         * half is skipped entirely, which is what stops a TMDB row from standing in for a
         * title the origin does not carry.
         */
        var tmdb: List<Card> = emptyList()
        var origin: List<Card> = emptyList()
        var lib: List<Card> = emptyList()
        fun show() {
            if (query.trim() != q) return
            val have = origin.map { c -> MovieBoxCards.norm(c.title) }.toSet()
            // The Library's titles in the same list and the same ranking, each work once (see LibMerge):
            // an exact title is first whichever source holds it, never 17 swipes down.
            val merged = origin + tmdb.filter { c -> MovieBoxCards.norm(c.title) !in have } +
                dev.sourovstore.moviehouse.search.LibMerge.keep(lib, origin)
            // FAMILY MODE HIDES IN SEARCH TOO (2026-10-15, found on the test phone: with Family Mode on, "Young Girl"
            // listed Young Mother, Young Aunt 3 and A Real Young Girl). Every shelf drops a card Settings.hidden()
            // names (an 18+, an adult certificate, or a MovieBox title nobody has rated); this list never asked, so
            // the MovieBox half showed its unrated titles. The Library half was already filtered (fromLibrary).
            results = merged.filterNot { c -> Settings.hidden(c.adult, c.mature, c.unrated) }.sortedWith(
                // Playable first (owner, 2026-10-08): "Pressure Cooker" without a file sat
                // above "Pressure Cooker [Bengali]" with one, and viewers who tapped the first
                // row read "Not released yet" and asked for a film the library already held.
                compareBy({ c -> playableRank(c.title, q, c.comingSoon) }, { c -> if (c.comingSoon) 1 else 0 }, { c -> if (c.isMovieBox) 0 else 1 })
            )
            page = 1
            SearchMemory.put(q, tab, results, 1, more)
        }
        val fromLibrary = launch {
            if (!Sources.library) { libResults = emptyList(); return@launch }
            val want = when (tab) { "Movie" -> "movie"; "TV" -> "tv"; "All" -> null; else -> { libResults = emptyList(); return@launch } }
            val got = runCatching { Api.libSearch(q) }.getOrNull()?.results.orEmpty()
                .filter { want == null || it.type == want }
                .filterNot { Settings.hidden(it.adult, it.mature, it.unrated) }
            if (query.trim() == q) { lib = got; libResults = emptyList(); show() }
        }
        val fromTmdb = launch {
            // TMDB knows nothing of their tabs, so it is only asked for an unnarrowed search.
            if (!Sources.legacy || tab != "All") return@launch
            runCatching { Api.search(q) }.onSuccess {
                if (query.trim() == q) { tmdb = it.results; corrected = it.corrected; show() }
            }
        }
        val fromOrigin = launch {
            val made = originPage(q, tab, 1, emptySet())
            if (query.trim() != q) return@launch
            origin = made
            more = made.isNotEmpty()
            show()
        }
        fromTmdb.join(); fromOrigin.join(); fromLibrary.join()
        if (query.trim() == q) {
            loading = false; settled = q
            SearchMemory.put(q, tab, results, page, more)
        }
    }

    /**
     * The next page of their search.
     *
     * Their `pager.hasMore` cannot be followed here: measured 2026-09-16, a search for
     * "love" reports `hasMore: false` on page one and then answers pages two, three and
     * four with ten, eight and ten titles that were not in page one. So the list grows
     * until a page brings nothing new, and duplicates are dropped on the way in.
     */
    suspend fun loadMore() {
        val q = query.trim()
        if (paging || !more || q.isEmpty() || results.isEmpty()) return
        paging = true
        val next = page + 1
        val have = results.map { c -> MovieBoxCards.norm(c.title) + "|" + (c.mbId ?: c.id) }.toSet()
        val fresh = originPage(q, tab, next, emptySet())
            .filter { c -> (MovieBoxCards.norm(c.title) + "|" + (c.mbId ?: c.id)) !in have }
        // a page Family Mode empties is still a page: paging stops only when the source brings nothing new
        val got = fresh.filterNot { c -> Settings.hidden(c.adult, c.mature, c.unrated) }
        if (query.trim() == q) {
            results = results + got
            page = next
            more = fresh.isNotEmpty()
            SearchMemory.put(q, tab, results, page, more)
        }
        paging = false
    }

    // Where the list stood when a title was opened, so Back lands on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = SearchMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = SearchMemory.scrollOffset,
    )
    LaunchedEffect(listState.isScrollInProgress) { onScrolling(listState.isScrollInProgress) }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        SearchMemory.scrollIndex = listState.firstVisibleItemIndex
        SearchMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }
    // One page ahead of the finger: their search pages twenty at a time, so the next page
    // is fetched while four rows are still unread rather than when the list ends.
    LaunchedEffect(listState, results.size, tab) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }.collect { last ->
            if (results.isNotEmpty() && last >= results.size - 4) loadMore()
        }
    }

    Column(Modifier.fillMaxSize().background(MhBg)) {
        Spacer(Modifier.height(topInset + 6.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(4.dp))
                    .background(FieldGrey).padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconSearch(18.dp)
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            SearchHints.current ?: "Search movies, series, shorts",
                            color = Color(0xFF8C8C8C), fontSize = 14.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it; suggestOpen = true },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhRed),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            // The Search key on an empty box searches the title the box is
                            // suggesting, and a search that was asked for is a recent one
                            // (the reference app keeps it the moment Search is pressed).
                            if (query.isBlank()) SearchHints.current?.let { query = it }
                            if (query.isNotBlank()) {
                                Settings.rememberSearch(query.trim())
                                recents = Settings.recentSearches()
                            }
                            suggestOpen = false
                            putKeyboardAway()
                        }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    )
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.clickable { query = "" }) { IconClose(16.dp) }
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "Cancel",
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.clickable { onBack() }
            )
        }

        /*
         * THE CHIPS NOW NARROW THE SEARCH, NOT THE PAGE (owner, 2026-09-16)
         * ---------------------------------------------------------------------
         * They used to filter the twenty rows already on screen, which is why "Series" could
         * show four titles and "Music" could show none: the search itself had never been
         * asked for series or for songs. Each chip is one of the origin's own search tabs
         * (measured names, [MovieBoxMobile.SEARCH_TABS]) and picking one runs the search
         * again inside that tab — twenty songs for a music search, and pages of them.
         *
         * The labels are ours; the words on the wire are theirs, and the origin is never
         * named on screen (owner's rule, guarded by NoSourceNameInUiTest).
         */
        val ranked = when {
            rankTab == "tv" && originSeries.isNotEmpty() -> originSeries
            originFilms.isNotEmpty() -> originFilms
            else -> originTop
        }
        val idle = if (!Sources.legacy && ranked.isNotEmpty()) ranked else trending
        val showing = if (query.isBlank()) idle else results
        if (query.isNotBlank()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
                items(SEARCH_CHIPS) { (label, which) ->
                    KindChip(label, tab == which) {
                        if (tab != which) {
                            tab = which
                            suggestOpen = false
                            SearchMemory.scrollIndex = 0
                            SearchMemory.scrollOffset = 0
                        }
                    }
                }
            }
        }
        val liveTop = top
        /*
         * "EVERYONE IS SEARCHING" IS THEIR LIST, OR OURS — NEVER A GUESS (owner, 2026-09-29)
         * ---------------------------------------------------------------------------
         * Their page (fragment_hot_search.xml) shows it only when it has rows: our own
         * viewers' searches when there are enough of them, otherwise the origin's own
         * `everyoneSearch` rows. Measured 2026-09-29 (US and BD): `everyoneSearch` was
         * empty, and on such a day the heading is simply not drawn — a "Trending now" row
         * standing in for it was ours, not theirs, and the ranking below already shows
         * what is trending.
         */
        val enough = liveTop != null && liveTop.enough && liveTop.items.isNotEmpty()
        val chipTerms = when {
            enough -> liveTop!!.items.map { it.q }
            originEveryone.isNotEmpty() -> originEveryone.take(10).map { SearchHints.clean(it.title) }
            else -> emptyList()
        }

        if (query.isBlank()) {
            if (recents.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Clear",
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.clickable { askClear = true }.padding(4.dp)
                    )
                }
                val shown = if (recentsOpen) recents else recents.take(RECENT_FOLDED)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    shown.forEach { term -> TermChip(term) { query = term } }
                    if (recents.size > RECENT_FOLDED) {
                        TermChip(if (recentsOpen) "Show less" else "More") { recentsOpen = !recentsOpen }
                    }
                }
            }
            if (chipTerms.isNotEmpty()) {
                Text(
                    "Everyone is searching",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    chipTerms.take(10).forEach { term -> TermChip(term) { query = term } }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Top Searches",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (originFilms.isNotEmpty() && originSeries.isNotEmpty()) {
                    KindChip("Movies", rankTab != "tv") { rankTab = "movie"; SearchMemory.rankTab = "movie" }
                    Spacer(Modifier.width(8.dp))
                    KindChip("Series", rankTab == "tv") { rankTab = "tv"; SearchMemory.rankTab = "tv" }
                }
            }
        }
        if (askClear) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { askClear = false },
                containerColor = Color(0xFF1E1E22),
                title = { Text("Clear all recent searches?", color = Color.White, fontSize = 17.sp) },
                text = {
                    Text(
                        "This can\u2019t be undone and you\u2019ll remove all your recent searches.",
                        color = MhTextSecondary, fontSize = 14.sp,
                    )
                },
                dismissButton = {
                    Text(
                        "Cancel", color = MhTextSecondary, fontSize = 14.sp,
                        modifier = Modifier.clickable { askClear = false }.padding(10.dp),
                    )
                },
                confirmButton = {
                    Text(
                        "Clear", color = MhRed, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            Settings.clearRecentSearches(); recents = emptyList(); askClear = false
                        }.padding(10.dp),
                    )
                },
            )
        }

        /*
         * Their suggestion words, while typing.
         *
         * Shown above the results instead of replacing them, so a viewer who has what they
         * wanted on screen is not made to look at a list of words. Tapping one searches it.
         */
        val hints = if (suggestOpen && query.isNotBlank()) {
            suggestions.filter { it.trim().lowercase() != query.trim().lowercase() }.take(6)
        } else emptyList()
        if (hints.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                for (word in hints) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                query = word
                                suggestOpen = false
                                Settings.rememberSearch(word)
                                recents = Settings.recentSearches()
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSearch(15.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            highlight(word, query.trim()),
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (loading && results.isEmpty() && query.isNotBlank()) {
            // Skeleton result rows in the shape of what is coming (owner, fix
            // round 3): a poster box and two text lines per row, breathing
            // while the search answers — the lone spinner said nothing about
            // what was on its way.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                repeat(5) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                        dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                            Modifier.size(56.dp, 84.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                                Modifier.fillMaxWidth(0.7f).height(14.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            dev.sourovstore.moviehouse.ui.common.SkeletonBox(
                                Modifier.fillMaxWidth(0.45f).height(11.dp)
                            )
                        }
                    }
                }
            }
        }

        corrected?.takeIf { results.isNotEmpty() && query.isNotBlank() }?.let { c ->
            Text(
                "Showing results for \"$c\"",
                color = MhTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp)
            )
        }

        if (!loading && settled == query.trim() && query.isNotBlank() && results.isEmpty() && libResults.isEmpty()) {
            Text(
                "No results for \"$query\"",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, top = 22.dp)
            )
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(showing) { i, c ->
                ResultRow(c, query.trim(), rank = if (query.isBlank() && !Sources.legacy && ranked.isNotEmpty()) i + 1 else null, badge = if (c.source == "lib") "MH" else null) {
                    suggestOpen = false
                    // Remembered when a search actually leads somewhere, never on the way
                    // there: half-typed words would otherwise fill the list.
                    if (query.isNotBlank()) {
                        Settings.rememberSearch(query.trim())
                        recents = Settings.recentSearches()
                    }
                    putKeyboardAway()
                    onOpen(c)
                }
            }
            if (query.isNotBlank() && libResults.isNotEmpty()) {
                item(key = "lib-head") {
                    Text(
                        "MovieHouse Library",
                        color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
                    )
                }
                itemsIndexed(libResults, key = { _, c -> "lib-" + c.id }) { _, c ->
                    ResultRow(c, query.trim(), badge = "MH") {
                        suggestOpen = false
                        Settings.rememberSearch(query.trim())
                        recents = Settings.recentSearches()
                        putKeyboardAway()
                        onOpen(c)
                    }
                }
            }
            if (paging) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) {
                        CircularProgressIndicator(
                            color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(bottomInset + 96.dp)) }
        }
    }
}

/**
 * What this screen keeps across an open-and-come-back, and the chip labels.
 *
 * A screen-level object rather than a ViewModel on purpose: this app has no DI graph and one
 * search page, and the memory must survive the screen being unmounted while a title plays.
 */
internal object SearchMemory {
    var query: String = ""
        private set
    var tab: String = "All"
        private set
    var results: List<Card> = emptyList()
        private set
    var page: Int = 1
        private set
    var more: Boolean = true
        private set
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
    /** Which ranking was open, kept like everything else on this page. */
    var rankTab: String = "movie"
    /** A search asked for from outside the page (the home box's Search button). */
    var startWith: String? = null

    fun put(query: String, tab: String, results: List<Card>, page: Int, more: Boolean) {
        // A fresh search starts at the top; the same search coming back keeps its place.
        if (query != this.query || tab != this.tab) { scrollIndex = 0; scrollOffset = 0 }
        this.query = query
        this.tab = tab
        this.results = results
        this.page = page
        this.more = more
    }
}

/** How many recent words show before "More" (two rows on a phone, like theirs). */
private const val RECENT_FOLDED = 6

/** Our labels for their search tabs, in the order a viewer is likeliest to want them. */
private val SEARCH_CHIPS = listOf(
    "All" to "All",
    "Movies" to "Movie",
    "Series" to "TV",
    "Shorts" to "ShortTV",
    "Music" to "Music",
    "Sports" to "Sports",
    "Learning" to "Education",
)

@Composable
private fun ResultRow(c: Card, query: String, rank: Int? = null, badge: String? = null, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen() }.padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank != null) {
            // Their ranking marks every row with its place, the first three in colour.
            Box(
                Modifier.padding(end = 8.dp).size(18.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (rank <= 3) MhRed else Color(0xFF3A3A3F)),
                contentAlignment = Alignment.Center,
            ) { Text("$rank", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
        }
        // Their search rows show the whole portrait poster (reference layouts: 50x70 in the
        // ranking, 72x96 in results). The old 16:9 still cut titles and faces in half, so the
        // poster is drawn at its own 2:3 shape and nothing is cropped away.
        val tall = c.poster?.takeIf { it.isNotBlank() }
        Box(
            Modifier.width(if (rank != null) 54.dp else 64.dp).aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(4.dp)).background(MhCard)
        ) {
            if (tall != null) {
                AsyncImage(
                    model = dev.sourovstore.moviehouse.data.MbImg.poster(tall),
                    contentDescription = c.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                WideArtwork(
                    backdrop = c.backdrop, poster = null, contentDescription = c.title,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                highlight(c.title, query),
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreBadge(c.score, c.votes, small = true)
                if (c.score != null) Spacer(Modifier.width(8.dp))
                val sub = listOfNotNull(c.year, if (c.type == "tv") "Series" else "Film", c.corner?.takeIf { badge != null }).joinToString(" • ")
                Text(sub, color = Color(0xFF777777), fontSize = 11.sp)
                if (badge != null) {
                    // The Library's own mark, so a viewer can tell this copy from a MovieBox row of the same name.
                    Spacer(Modifier.width(8.dp))
                    Text(
                        badge, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(3.dp)).background(MhRed).padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (c.comingSoon) {
            // No file in the library yet: the row says what the page behind it offers
            // (Request, and any edition that does play) instead of a Play arrow that cannot
            // play. Not "Not available" — the owner's point (2026-10-08): that reads as
            // "there is nothing here" and the viewer leaves instead of asking for it.
            Settings.askedTick  // read so the row redraws once the page behind it is asked
            val asked = Settings.askedFor(c.mbId ?: "")
            Text(
                if (asked) "Requested" else "Request",
                color = if (asked) Color(0xFF9A9A9A) else Color.White,
                fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (asked) Color(0x33FFFFFF) else MhRed)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        } else {
            Box(
                Modifier.size(30.dp).clip(CircleShape).background(Color.Transparent),
                contentAlignment = Alignment.Center
            ) { IconPlay(15.dp, Color.White) }
        }
    }
}

/** Colours the part of the title the user has already typed. */
private fun highlight(title: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(title)
    val i = title.indexOf(query, ignoreCase = true)
    if (i < 0) return AnnotatedString(title)
    return buildAnnotatedString {
        append(title.substring(0, i))
        withStyle(SpanStyle(color = MhRed, fontWeight = FontWeight.Bold)) {
            append(title.substring(i, i + query.length))
        }
        append(title.substring(i + query.length))
    }
}

/** One tappable word. Chips read as something you press; a list of titles does not. */
@Composable
private fun KindChip(label: String, on: Boolean, onPick: () -> Unit) {
    Text(
        label,
        color = if (on) Color.Black else Color.White,
        fontSize = 12.sp,
        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(15.dp))
            .background(if (on) Color.White else FieldGrey)
            .clickable { onPick() }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

@Composable
private fun TermChip(term: String, onPick: () -> Unit) {
    Text(
        term,
        color = Color.White,
        fontSize = 13.sp,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(FieldGrey)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 8.dp)
    )
}
