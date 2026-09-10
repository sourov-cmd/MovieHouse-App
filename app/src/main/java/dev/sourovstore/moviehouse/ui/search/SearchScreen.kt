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
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.data.TopSearches
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.search.relevance
import dev.sourovstore.moviehouse.ui.common.WideArtwork
import dev.sourovstore.moviehouse.ui.common.ScoreBadge
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconPlay
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.*
import kotlinx.coroutines.delay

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

    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    LaunchedEffect(Unit) { runCatching { Api.searches() }.onSuccess { top = it } }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.isEmpty()) { results = emptyList(); loading = false; return@LaunchedEffect }
        loading = true
        delay(140)
        runCatching { Api.search(q) }
            .onSuccess {
                if (query.trim() == q) {
                    results = it.results.sortedBy { c -> relevance(c.title, q) }
                    corrected = it.corrected; loading = false
                }
            }
            .onFailure { loading = false }

        // MovieBox carries titles TMDB has never heard of, and the gateway cannot ask for
        // them: MovieBox answers Cloudflare's IPs with 429 on the JWT mint. So the handset
        // asks directly — the same route playback already takes — and anything TMDB missed
        // is appended below the TMDB matches. Failure is silent by design: the TMDB
        // results are already on screen and must stay there.
        if (query.trim() == q) {
            runCatching { MovieBoxClient.catalogueSearch(q) }
                .onSuccess { hits ->
                    if (query.trim() != q || hits.isEmpty()) return@onSuccess
                    val norm = { s: String -> s.lowercase().filter { it.isLetterOrDigit() } }
                    val have = results.map { norm(it.title) }.toSet()
                    // Local placeholder ids: negative so they can never collide with a
                    // TMDB id, and never sent to /v1/title.
                    var seed = -1_000_000
                    val extra = hits
                        .filter { norm(it.title) !in have }
                        .distinctBy { norm(it.title) + "|" + (it.year ?: "") }
                        .map { h ->
                            Card(
                                id = seed--,
                                type = h.type,
                                title = h.title,
                                year = h.year,
                                poster = h.poster,
                                posterHi = h.poster,
                                backdrop = h.poster,
                                score = h.rating?.takeIf { it > 0 },
                                overview = h.overview,
                                source = "moviebox",
                                mbId = h.subjectId,
                                mbPath = h.detailPath,
                                mbGenres = h.genres,
                                mbCountry = h.country,
                            )
                        }
                    if (extra.isNotEmpty()) {
                        results = (results + extra).sortedBy { c -> relevance(c.title, q) }
                    }
                }
        }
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

        val showing = if (query.isBlank()) trending else results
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
