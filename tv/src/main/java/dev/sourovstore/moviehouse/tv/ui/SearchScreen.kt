package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import dev.sourovstore.moviehouse.data.MovieBoxMobile
import kotlinx.coroutines.delay

private const val SCREEN = "search"

/** Kept across opening a result and coming back. */
private object SearchMemory {
    var query = ""
    var results: List<Card> = emptyList()
    var top: List<Card> = emptyList()
}

/**
 * SEARCH — the system keyboard (which on Android TV / Google TV also gives voice), live
 * suggestions, and results from the same catalogue search the phone uses.
 */
@Composable
fun SearchScreen(onOpen: (Card) -> Unit) {
    var query by remember { mutableStateOf(SearchMemory.query) }
    var results by remember { mutableStateOf(SearchMemory.results) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(0) }
    var instant by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var top by remember { mutableStateOf(SearchMemory.top) }
    var fieldFocused by remember { mutableStateOf(false) }
    val fieldFr = remember { androidx.compose.ui.focus.FocusRequester() }

    LaunchedEffect(Unit) {
        if (top.isEmpty()) {
            val hits = runCatching { MovieBoxClient.topSearched() }.getOrNull().orEmpty()
            top = MovieBoxCards.cards(hits, collapseEditions = true).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            SearchMemory.top = top
        }
    }
    // Typing pauses for 600 ms before a search goes out: one request per word, not per letter.
    // The keyboard's Search key skips the pause ([now] changes).
    // Their search answers at most 20 a page (MovieBoxMobile.PER_PAGE_MAX — more is refused
    // with HTTP 400 LIMIT_EXCEED, which is why asking for 30 once showed "Nothing found"),
    // so the first page shows at once and the second is added behind it.
    LaunchedEffect(query, now) {
        SearchMemory.query = query
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); suggestions = emptyList(); failed = false; return@LaunchedEffect }
        if (!instant) delay(600)
        instant = false
        loading = true; failed = false
        suggestions = runCatching { MovieBoxClient.searchSuggest(q, 8) }.getOrNull().orEmpty()
            .filter { !it.equals(q, true) }
        val first = runCatching { MovieBoxClient.catalogueSearch(q, MovieBoxMobile.PER_PAGE_MAX, "All", 1) }
        failed = first.isFailure
        var got = MovieBoxCards.cards(first.getOrNull().orEmpty(), collapseEditions = false)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        results = got; SearchMemory.results = got
        loading = false
        if (got.size >= MovieBoxMobile.PER_PAGE_MAX / 2) {
            val second = runCatching { MovieBoxClient.catalogueSearch(q, MovieBoxMobile.PER_PAGE_MAX, "All", 2) }.getOrNull().orEmpty()
            val have = got.map { cardKey(it) }.toSet()
            val more = MovieBoxCards.cards(second, collapseEditions = false)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) && cardKey(it) !in have }
            if (more.isNotEmpty() && query.trim() == q) { got = got + more; results = got; SearchMemory.results = got }
        }
    }

    val shown = if (query.trim().length >= 2) results else top
    LazyVerticalGrid(
        columns = GridCells.Adaptive(CardSize.PosterW + 16.dp),
        modifier = Modifier.fillMaxSize().background(Mh.Bg).focusRestorer().focusGroup(),
        contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 36.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }, key = "field") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it.take(80) },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 22.sp),
                    cursorBrush = SolidColor(Mh.Red),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    // Search key: run it now, put the keyboard away and step down to the results.
                    keyboardActions = KeyboardActions(onSearch = {
                        instant = true; now++; keyboard?.hide(); focus.moveFocus(FocusDirection.Down)
                    }),
                    modifier = Modifier.fillMaxWidth().focusRequester(fieldFr).onFocusChanged { fieldFocused = it.isFocused }
                        // With the keyboard closed, Down leaves the field for the suggestions / results
                        // (a text field otherwise keeps the D-pad for its cursor).
                        .onPreviewKeyEvent {
                            if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) {
                                focus.moveFocus(FocusDirection.Down); true
                            } else false
                        },
                    decorationBox = { inner ->
                        Box(
                            Modifier.fillMaxWidth()
                                .background(if (fieldFocused) Color(0x40FFFFFF) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            if (query.isEmpty()) Text("Search movies and series", style = MaterialTheme.typography.titleLarge, color = Mh.TextDim)
                            inner()
                        }
                    },
                )
                if (suggestions.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.focusRestorer().focusGroup()) {
                        items(suggestions, key = { it }) { s -> Chip(s, false) { query = s } }
                    }
                }
                Text(
                    when {
                        query.trim().length < 2 -> "Popular searches"
                        loading -> "Searching…"
                        results.isEmpty() && failed -> "Search is not answering right now. Check the connection and try again."
                        results.isEmpty() -> "Nothing found for \u201c${query.trim()}\u201d"
                        else -> "Results"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        itemsIndexed(shown, key = { i, c -> cardKey(c) + "#" + i }, contentType = { _, _ -> "poster" }) { _, c ->
            Box(Modifier.width(CardSize.PosterW), contentAlignment = Alignment.TopStart) {
                PosterCard(c, SCREEN, onClick = onOpen)
            }
        }
    }
    LaunchedEffect(Unit) {
        FocusMemory.arm(SCREEN)
        if (FocusMemory.lastOf(SCREEN) == null) fieldFr.focusSoon()
    }
}
