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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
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
    // Two panes, the way TV search is laid out: what you type on the left, whole posters on
    // the right (four across, whole rows only — see PosterGrid).
    Row(Modifier.fillMaxSize().background(Mh.Bg)) {
        Column(
            Modifier.width(300.dp).fillMaxHeight().padding(start = 40.dp, top = 40.dp, end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Search", style = MaterialTheme.typography.headlineMedium)
            BasicTextField(
                value = query,
                onValueChange = { query = it.take(80) },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 19.sp, fontFamily = Inter),
                cursorBrush = SolidColor(Mh.Red),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                // Search key: run it now, put the keyboard away and step over to the results.
                keyboardActions = KeyboardActions(onSearch = {
                    instant = true; now++; keyboard?.hide(); focus.moveFocus(FocusDirection.Right)
                }),
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFr).onFocusChanged { fieldFocused = it.isFocused }
                    // With the keyboard closed, Down leaves the field for the suggestions
                    // (a text field otherwise keeps the D-pad for its cursor).
                    .onPreviewKeyEvent {
                        if (it.type == KeyEventType.KeyDown && it.key == Key.DirectionDown) {
                            focus.moveFocus(FocusDirection.Down); true
                        } else false
                    },
                decorationBox = { inner ->
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (fieldFocused) Color(0x40FFFFFF) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.tv.material3.Icon(TvIcons.NavSearch, null, tint = Mh.TextSecondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Box {
                            if (query.isEmpty()) Text("Movies, series, music", style = MaterialTheme.typography.titleMedium, color = Mh.TextDim)
                            inner()
                        }
                    }
                },
            )
            if (suggestions.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.focusRestorer().focusGroup(),
                ) {
                    items(suggestions.take(7), key = { it }) { sug -> SuggestionRow(sug) { query = sug; instant = true; now++ } }
                }
            }
        }
        PosterGrid(
            shown, SCREEN, modifier = Modifier.weight(1f), start = 12.dp, end = 28.dp, headerHeight = 64.dp, columns = 5,
            autoFocusFirst = query.isBlank(),
            header = {
                Text(
                    when {
                        query.trim().length < 2 -> "Popular searches"
                        loading -> "Searching\u2026"
                        results.isEmpty() && failed -> "Search is not answering right now. Check the connection and try again."
                        results.isEmpty() -> "Nothing found for \u201c${query.trim()}\u201d"
                        else -> "Results for \u201c${query.trim()}\u201d"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 36.dp),
                )
            },
            onClick = onOpen,
        )
    }
    // Opening Search does NOT put focus in the field: on a TV that pops the keyboard up at once
    // and the keyboard then owns the D-pad (Left/Right type letters instead of leaving the page).
    // Focus starts on the first popular title; Left or Up reaches the field, and OK on it types.
    LaunchedEffect(Unit) {
        FocusMemory.arm(SCREEN)
        if (FocusMemory.lastOf(SCREEN) == null && shown.isEmpty()) fieldFr.focusSoon()
    }
}

@Composable
private fun SuggestionRow(text: String, onClick: () -> Unit) {
    androidx.tv.material3.Surface(
        onClick = onClick,
        shape = androidx.tv.material3.ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = Mh.TextSecondary,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = androidx.tv.material3.ClickableSurfaceDefaults.scale(focusedScale = 1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}
