package dev.sourovstore.moviehouse.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconBack
import dev.sourovstore.moviehouse.ui.common.IconClose
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed
import kotlinx.coroutines.delay

/**
 * Music, laid out the way the music apps lay it out — rebuilt 2026-09-16.
 * =============================================================================
 * The owner's rule: Music is completely separate from the films, looks like a music app
 * (his screenshot was YouTube Music), has a search of its own, and playing works exactly
 * as it already does (a card opens the ordinary title page and the ordinary player).
 *
 * What it shows is the origin's own Music tab, measured 2026-09-16: their charts
 * ("Most-Watched Music Videos", "Most-Watched Mix Videos") and their six curated rows
 * ("Evergreen Bollywood Hits", "Trending Desi Hits"…), each as a horizontally-scrolling
 * shelf of wide cards under its own heading — followed by the full music catalogue as a
 * list, paged to the end, nothing capped. Sections and their names come from their data,
 * so a new row of theirs appears here without an app update.
 *
 * The search box searches the origin's library and keeps only music rows (their own
 * section number, from the recipe), so a film never answers inside Music and a song
 * never has to be fished out of the film search.
 *
 * Family Mode applies as everywhere: two of their music rows are softcore filed under
 * "Hip Hop & Rap" with `restrictKid: 0` (measured 2026-09-15), so unrated rows hide under
 * Family Mode instead of trusting their flags.
 */
@Composable
fun MusicScreen(topInset: Dp, bottomInset: Dp, onOpen: (Card) -> Unit) {
    var sections by remember { mutableStateOf<List<Pair<String, List<Card>>>>(emptyList()) }
    var cards by remember { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }

    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Card>>(emptyList()) }
    var searchBusy by remember { mutableStateOf(false) }

    val state = rememberLazyListState()

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.musicShelf(next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            val add = MovieBoxCards.cards(got.hits, have, false, MovieBoxCards.EXTRAS)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            cards = cards + add
            page = next
            more = got.hasMore
        } else {
            more = cards.isNotEmpty()
        }
        loading = false
    }

    LaunchedEffect(Settings.familyMode) {
        if (sections.isEmpty()) {
            val got = runCatching { MovieBoxClient.musicCurated() }.getOrElse { emptyList() }
            sections = got.mapNotNull { (title, hits) ->
                val made = MovieBoxCards.cards(hits, emptySet(), false, MovieBoxCards.EXTRAS)
                    .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
                if (made.isEmpty()) null else title to made
            }
        }
        if (cards.isEmpty()) loadNext()
    }

    // The search asks after the typing pauses, not on every letter.
    LaunchedEffect(query) {
        if (query.isBlank()) { results = emptyList(); searchBusy = false; return@LaunchedEffect }
        searchBusy = true
        delay(350)
        val got = runCatching { MovieBoxClient.musicSearch(query) }.getOrElse { emptyList() }
        results = MovieBoxCards.cards(got, emptySet(), false, MovieBoxCards.EXTRAS)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        searchBusy = false
    }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        Column(Modifier.fillMaxSize()) {
            // The header: the section's name, or its own search box.
            if (!searching) {
                Row(
                    Modifier.fillMaxWidth().padding(top = topInset + 14.dp, start = 16.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Music", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.size(36.dp).clip(CircleShape).background(Color(0xFF1F1F1F))
                            .clickable { searching = true },
                        Alignment.Center,
                    ) { IconSearch(17.dp, Color.White) }
                }
            } else {
                val focus = remember { FocusRequester() }
                Row(
                    Modifier.fillMaxWidth().padding(top = topInset + 10.dp, start = 8.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape)
                            .clickable { searching = false; query = "" },
                        Alignment.Center,
                    ) { IconBack(20.dp, Color.White) }
                    Row(
                        Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF1F1F1F)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconSearch(15.dp)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text("Search music", color = Color(0xFF8C8C8C), fontSize = 14.sp)
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                cursorBrush = SolidColor(MhRed),
                                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(Modifier.size(24.dp).clickable { query = "" }, Alignment.Center) {
                                IconClose(14.dp)
                            }
                        }
                    }
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            }

            if (searching && query.isNotBlank()) {
                // Search results, as a music list.
                LazyColumn(Modifier.fillMaxSize()) {
                    item { Spacer(Modifier.height(10.dp)) }
                    if (searchBusy && results.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(26.dp), Alignment.Center) {
                                CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            }
                        }
                    } else if (results.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(top = 48.dp), Alignment.Center) {
                                Text("Nothing found for \"$query\"", color = Color(0xFFBDBDBD), fontSize = 13.sp)
                            }
                        }
                    }
                    items(results) { c -> MusicRow(c, onOpen) }
                    item { Spacer(Modifier.height(bottomInset + 96.dp)) }
                }
            } else {
                // The shelves, then the whole catalogue.
                LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                    item { Spacer(Modifier.height(6.dp)) }
                    sections.forEachIndexed { ix, (title, list) ->
                        item(key = "h:$ix") {
                            Text(
                                title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 10.dp),
                            )
                        }
                        item(key = "s:$ix") {
                            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                                items(list) { c -> WideCard(c, onOpen) }
                            }
                        }
                    }
                    if (cards.isNotEmpty()) {
                        item(key = "h:all") {
                            Text(
                                "All Music", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp),
                            )
                        }
                    }
                    items(cards, key = { "m:" + it.id }) { c -> MusicRow(c, onOpen) }
                    if (more) {
                        item {
                            LaunchedEffect(cards.size) { loadNext() }
                            Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) {
                                CircularProgressIndicator(color = MhRed, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (cards.isEmpty() && sections.isEmpty() && !loading && !more) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(top = 60.dp), Alignment.Center) {
                                Text("Nothing here right now.", color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(bottomInset + 96.dp)) }
                }
            }
        }
    }
}

/** A wide card in a shelf: the video's frame with its name under it. */
@Composable
private fun WideCard(c: Card, onOpen: (Card) -> Unit) {
    Column(
        Modifier.padding(horizontal = 4.dp).width(164.dp).clickable { onOpen(c) },
    ) {
        AsyncImage(
            model = c.backdrop ?: c.posterHi ?: c.poster,
            contentDescription = c.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1A1A1A)),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            MovieBoxCards.plainTitle(c.title), color = Color.White, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One line of the music list: frame left, name and year right. */
@Composable
private fun MusicRow(c: Card, onOpen: (Card) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(c) }
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = c.backdrop ?: c.posterHi ?: c.poster,
            contentDescription = c.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(104.dp, 58.dp).clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF1A1A1A)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                MovieBoxCards.plainTitle(c.title), color = Color.White, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(c.year, c.corner).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(meta, color = Color(0xFF9A9A9A), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}
