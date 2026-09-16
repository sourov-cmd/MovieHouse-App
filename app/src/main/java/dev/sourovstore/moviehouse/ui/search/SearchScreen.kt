package dev.sourovstore.moviehouse.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Card>>(emptyList()) }
    var corrected by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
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

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { runCatching { Api.searches() }.onSuccess { top = it } }
    LaunchedEffect(Unit) {
        if (Sources.legacy) return@LaunchedEffect
        runCatching { MovieBoxClient.topSearched() }.onSuccess { hits ->
            originTop = MovieBoxCards.cards(
                hits, have = emptySet(), collapseEditions = true,
                adultAllowed = Settings.adultOnHome(),
            )
        }
    }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = emptyList(); loading = false; return@LaunchedEffect }
        loading = true
        delay(140)
        /*
         * Both libraries at once, the current one first among equals.
         *
         * The origin catalogue is what 1.2.1 actually plays, so its hits lead: when both
         * libraries carry a work, the origin card wins (it is the one with the editions,
         * the subtitles and the audio menu behind it). TMDB stays for what the origin has
         * never heard of — the legacy titles the owner asked never to lose — appended by
         * the same relevance the list is sorted by. The two are asked in parallel (they
         * used to queue, so origin hits waited a whole TMDB round trip) and each side's
         * failure is silent by design: whatever the other found is on screen and must
         * stay there. The origin is asked from the handset because MovieBox answers
         * Cloudflare's IPs with 429 on the JWT mint — the route playback already takes.
         */
        var tmdb: List<Card> = emptyList()
        var origin: List<Card> = emptyList()
        fun show() {
            if (query.trim() != q) return
            val have = origin.map { c -> MovieBoxCards.norm(c.title) }.toSet()
            val merged = origin + tmdb.filter { c -> MovieBoxCards.norm(c.title) !in have }
            results = merged.sortedWith(
                compareBy({ c -> relevance(c.title, q) }, { c -> if (c.isMovieBox) 0 else 1 })
            )
        }
        /*
         * One library (owner, 2026-09-16 12:16). `Sources.legacy` is the switch, so the
         * whole TMDB half of this screen is still here, still compiled, and comes back the
         * moment the recipe says so — but while it is off, a search asks the origin only.
         * That is what stops a TMDB row from standing in for a title the origin does not
         * carry, which is how one title's video ended up under another title's name.
         */
        val fromTmdb = launch {
            if (!Sources.legacy) return@launch
            runCatching { Api.search(q) }.onSuccess {
                if (query.trim() == q) { tmdb = it.results; corrected = it.corrected; show() }
            }
        }
        val fromOrigin = launch {
            runCatching { MovieBoxClient.catalogueSearch(q) }.onSuccess { hits ->
                if (query.trim() != q) return@onSuccess
                // Card mapping and the adult flags live in MovieBoxCards, so a title
                // cannot be adult in one screen and clean in another. Editions stay
                // separate in search — a typed "[Hindi]" must find its edition (owner's
                // rule, 2026-09-14). Adult titles appear only when the viewer's own 18+
                // switch is on, the same gate the adult tab uses.
                origin = MovieBoxCards.cards(
                    hits, have = emptySet(),
                    collapseEditions = false,
                    adultAllowed = !Settings.familyMode &&
                        Settings.adultConsent && Settings.adultAgeConfirmed,
                )
                show()
            }
        }
        fromTmdb.join(); fromOrigin.join()
        if (query.trim() == q) loading = false
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) { onScrolling(listState.isScrollInProgress) }

    Column(Modifier.fillMaxSize().background(MhBlack)) {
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
                        Text("Search games, shows, movies...", color = Color(0xFF8C8C8C), fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhRed),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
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

        // The original splits its results by kind across tabs; here that is a chip row in
        // our own dress. "All" is the default and the chips only appear once there is a
        // result list to split.
        var kind by remember { mutableStateOf("all") }
        LaunchedEffect(query.isBlank()) { if (query.isBlank()) kind = "all" }
        val idle = if (!Sources.legacy && originTop.isNotEmpty()) originTop else trending
        val found = if (query.isBlank()) idle else results
        val showing = when (kind) {
            "movie" -> found.filter { it.type == "movie" }
            "tv" -> found.filter { it.type == "tv" }
            else -> found
        }
        if (query.isNotBlank() && results.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KindChip("All", kind == "all") { kind = "all" }
                KindChip("Movies", kind == "movie") { kind = "movie" }
                KindChip("Series", kind == "tv") { kind = "tv" }
            }
        }
        val liveTop = top
        // "Everyone is searching" is a claim about our own viewers, so it is only made when
        // there are really enough of their searches behind it. Until then this says
        // "Trending now" and shows TMDB's list, which is true and checkable.
        val enough = liveTop != null && liveTop.enough && liveTop.items.isNotEmpty()
        val chipTerms = if (enough) liveTop!!.items.map { it.q } else showing.take(8).map { it.title }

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
                        modifier = Modifier.clickable { Settings.clearRecentSearches(); recents = emptyList() }
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(recents) { term -> TermChip(term) { query = term } }
                }
            }
            if (chipTerms.isNotEmpty()) {
                Text(
                    if (enough) "Everyone is searching" else "Trending now",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 6.dp)
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(chipTerms) { term -> TermChip(term) { query = term } }
                }
            }
            Text(
                "Top Searches",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp)
            )
        }

        if (loading && results.isEmpty() && query.isNotBlank()) {
            Box(Modifier.fillMaxWidth().padding(30.dp), Alignment.Center) {
                CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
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

        if (!loading && query.isNotBlank() && results.isEmpty()) {
            Text(
                "No results for \"$query\"",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 16.dp, top = 22.dp)
            )
        }

        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(showing) { c ->
                ResultRow(c, query.trim()) {
                    // Remembered when a search actually leads somewhere, never on the way
                    // there: half-typed words would otherwise fill the list.
                    if (query.isNotBlank()) {
                        Settings.rememberSearch(query.trim())
                        recents = Settings.recentSearches()
                    }
                    onOpen(c)
                }
            }
            item { Spacer(Modifier.height(bottomInset + 96.dp)) }
        }
    }
}

@Composable
private fun ResultRow(c: Card, query: String, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen() }.padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WideArtwork(
            backdrop = c.backdrop,
            poster = c.poster,
            contentDescription = c.title,
            modifier = Modifier.width(122.dp).aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(2.dp)),
        )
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
                val sub = listOfNotNull(c.year, if (c.type == "tv") "Series" else "Film").joinToString(" • ")
                Text(sub, color = Color(0xFF777777), fontSize = 11.sp)
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(Color.Transparent),
            contentAlignment = Alignment.Center
        ) { IconPlay(15.dp, Color.White) }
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
