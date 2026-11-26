package dev.sourovstore.moviehouse.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import kotlinx.coroutines.delay

/**
 * The Music section, the phone's Music brought to TV (owner,
 * 2026-11-26: TV's "Music" was only a browse shelf — the phone's
 * updated section never reached TV). Same arrangement as the phone,
 * TV-shaped: their music channel's own shelves and genre words read
 * live as the page opens, Quick picks as numbered rows (a song is a
 * line of text with a running time, not a poster), square art on the
 * shelves, and the section's OWN search — a music query answers with
 * music and nothing else.
 *
 * No second player, here as on the phone (the owner's standing
 * rule): a tap opens the ordinary title page, so the film player —
 * its audio menu, subtitles, quality and speed — is the one that
 * plays a song, exactly as everywhere else.
 *
 * If their music channel answers nothing, the gateway's music
 * shelf stays as the fallback underneath, as on the phone.
 */
@Composable
fun MusicSection(
    onOpen: (Card) -> Unit,
    onPlay: (Card) -> Unit,
    onResume: (HomeStore.ResumeItem) -> Unit,
    onClips: (List<Card>, Int) -> Unit,
) {
    var shelves by remember { mutableStateOf<List<MovieBoxClient.Rail>?>(null) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var quick by remember { mutableStateOf<List<Card>>(emptyList()) }
    var genre by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val got = runCatching { MovieBoxClient.musicShelves() }.getOrNull().orEmpty()
        shelves = got
        genres = runCatching { MovieBoxClient.musicGenres() }.getOrNull().orEmpty()
        val first = got.firstOrNull()
        if (first != null) {
            val page = runCatching { MovieBoxClient.cataloguePage(first, 1) }.getOrNull()
            if (page != null) {
                quick = MovieBoxCards.cards(
                    page.hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
                ).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }.take(8)
            }
        }
    }

    when {
        searching -> MusicSearchTv(onOpen) { searching = false }
        genre != null -> MusicGenreTv(genre!!, onOpen) { genre = null }
        shelves == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Loading music…", color = Mh.TextSecondary, style = MaterialTheme.typography.bodyLarge)
        }
        shelves!!.isEmpty() -> BrowseScreen(
            HomeStore.MUSIC_ID, home = false, label = "Music",
            onOpen = onOpen, onPlay = onPlay, onResume = onResume, onClips = onClips,
        )
        else -> {
            val firstFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
            LazyColumn(
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Music", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Surface(
                            onClick = { searching = true },
                            modifier = Modifier.focusRequester(firstFocus),
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Mh.Surface, contentColor = Color.White,
                                focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                            ),
                        ) {
                            Text(
                                "Search music",
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
                if (genres.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 8.dp)) {
                            items(genres, key = { it }) { g -> MusicChip(g) { genre = g } }
                        }
                    }
                }
                if (quick.isNotEmpty()) {
                    item {
                        Text("Quick picks", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    itemsIndexed(quick, key = { i, c -> "q$i${c.title}" }) { i, c ->
                        SongRow(i + 1, c) { onOpen(c) }
                    }
                }
                items(shelves!!, key = { it.id }) { rail ->
                    MusicShelfTv(rail, onOpen)
                }
            }
        }
    }
}

/** One shelf of their music channel: its name, its order, square art. */
@Composable
private fun MusicShelfTv(rail: MovieBoxClient.Rail, onOpen: (Card) -> Unit) {
    var cards by remember(rail.id) { mutableStateOf<List<Card>>(emptyList()) }
    LaunchedEffect(rail.id) {
        if (cards.isNotEmpty()) return@LaunchedEffect
        val page = runCatching { MovieBoxClient.cataloguePage(rail, 1) }.getOrNull()
            ?: return@LaunchedEffect
        cards = MovieBoxCards.cards(
            page.hits, emptySet(), rail.adult, MovieBoxCards.EXTRAS, collapseEditions = true,
        ).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
    }
    if (cards.isEmpty()) return
    Column {
        Text(rail.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
            itemsIndexed(cards, key = { i, c -> "$i${c.title}" }) { _, c ->
                Surface(
                    onClick = { onOpen(c) },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                ) {
                    Column(Modifier.width(158.dp).padding(10.dp)) {
                        AsyncImage(
                            model = MbImg.sized(c.poster, 300) ?: c.poster,
                            contentDescription = null,
                            contentScale = ContentScale.Crop, // not-a-poster: square album art fills its tile — the phone's MusicHome crops the same way
                            modifier = Modifier.size(138.dp).clip(RoundedCornerShape(8.dp)).background(Mh.Surface),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            c.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        val line = songLine(c)
                        if (line.isNotBlank()) {
                            Text(line, color = Mh.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** A genre's songs, paged to the end like the phone's. */
@Composable
private fun MusicGenreTv(genre: String, onOpen: (Card) -> Unit, onClose: () -> Unit) {
    var cards by remember(genre) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(genre) { mutableStateOf(0) }
    var more by remember(genre) { mutableStateOf(true) }
    var loading by remember(genre) { mutableStateOf(false) }
    val state = rememberLazyListState()

    suspend fun next() {
        if (loading || !more) return
        loading = true
        val want = page + 1
        val got = runCatching { MovieBoxClient.musicGenre(genre, want) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            cards = cards + MovieBoxCards.cards(
                got.hits, have, false, MovieBoxCards.EXTRAS, collapseEditions = true,
            ).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            page = want
            more = got.hasMore
        } else {
            more = false
        }
        loading = false
    }
    LaunchedEffect(genre) { next() }
    LaunchedEffect(state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= cards.size / 5 - 1) next() }
    }
    BackHandler { onClose() }
    Column(Modifier.fillMaxSize()) {
        Text(genre, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        if (cards.isEmpty()) {
            Text(if (loading) "Loading…" else "Nothing here right now.", color = Mh.TextSecondary, style = MaterialTheme.typography.bodyLarge)
        } else {
            LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
                items(cards.chunked(5), key = { row -> row.firstOrNull()?.title ?: "" }) { rowCards ->
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = 8.dp)) {
                        items(rowCards, key = { it.title }) { c ->
                            Surface(
                                onClick = { onOpen(c) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                                colors = ClickableSurfaceDefaults.colors(containerColor = Mh.Card, focusedContainerColor = Mh.Card),
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
                            ) {
                                Column(Modifier.width(158.dp).padding(10.dp)) {
                                    AsyncImage(
                                        model = MbImg.sized(c.poster, 300) ?: c.poster,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop, // not-a-poster: square album art fills its tile — the phone's MusicHome crops the same way
                                        modifier = Modifier.size(138.dp).clip(RoundedCornerShape(8.dp)).background(Mh.Surface),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(c.title, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    val line = songLine(c)
                                    if (line.isNotBlank()) {
                                        Text(line, color = Mh.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The section's own search: music answers only, like the phone's.
 * A compact key grid types the query (a real keyboard types from
 * anywhere on the page, the SearchKeys rules); suggestions ride
 * under the box; results are song rows.
 */
@Composable
private fun MusicSearchTv(onOpen: (Card) -> Unit, onClose: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Card>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var asked by remember { mutableStateOf("") }

    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList(); suggestions = emptyList(); asked = ""; return@LaunchedEffect
        }
        delay(350)
        if (q == asked) return@LaunchedEffect
        searching = true
        suggestions = runCatching { MovieBoxClient.searchSuggest(q, 6) }.getOrNull().orEmpty()
        val hits = runCatching { MovieBoxClient.musicSearch(q) }.getOrNull().orEmpty()
        results = MovieBoxCards.cards(hits, emptySet(), false, MovieBoxCards.EXTRAS)
            .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
        asked = q
        searching = false
    }
    BackHandler { onClose() }
    Row(
        Modifier.fillMaxSize()
            .onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                if (it.key == androidx.compose.ui.input.key.Key.Backspace) {
                    query = SearchKeys.delete(query); return@onPreviewKeyEvent true
                }
                val ch = SearchKeys.charOf(it.nativeKeyEvent.unicodeChar) ?: return@onPreviewKeyEvent false
                query = if (ch == ' ') SearchKeys.space(query) else SearchKeys.type(query, ch)
                true
            },
    ) {
        Column(Modifier.width(430.dp)) {
            Box(
                Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(10.dp))
                    .background(Mh.Surface).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    query.ifEmpty { "Search music" },
                    color = if (query.isEmpty()) Mh.TextDim else Color.White,
                    style = MaterialTheme.typography.titleMedium, maxLines = 1,
                )
            }
            Spacer(Modifier.height(14.dp))
            val rows = listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm")
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                    row.forEach { ch ->
                        KeyCap(ch.toString()) { query = SearchKeys.type(query, ch) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                KeyCap("Space", wide = true) { query = SearchKeys.space(query) }
                KeyCap("Delete", wide = true) { query = SearchKeys.delete(query) }
                KeyCap("Clear", wide = true) { query = "" }
            }
            if (suggestions.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Suggestions", color = Mh.TextSecondary, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { s ->
                        Surface(
                            onClick = { query = s },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = Mh.Surface, contentColor = Color.White,
                                focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                            ),
                        ) {
                            Text(s, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(36.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    searching -> "Searching…"
                    query.trim().length < 2 -> "Type at least two letters."
                    results.isEmpty() -> "No songs found."
                    else -> "Songs"
                },
                color = Mh.TextSecondary, style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
                itemsIndexed(results, key = { i, c -> "$i${c.title}" }) { i, c ->
                    SongRow(i + 1, c) { onOpen(c) }
                }
            }
        }
    }
}

@Composable
private fun KeyCap(label: String, wide: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Surface, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) {
        Box(
            Modifier.then(if (wide) Modifier.padding(horizontal = 18.dp) else Modifier.width(38.dp)).height(42.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** One song as a line: its number, its name, its genre and running time. */
@Composable
private fun SongRow(number: Int, card: Card, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Surface, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(number.toString(), color = Mh.TextDim, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
            AsyncImage(
                model = MbImg.sized(card.poster, 120) ?: card.poster,
                contentDescription = null,
                contentScale = ContentScale.Crop, // not-a-poster: square album art fills its tile — the phone's MusicHome crops the same way
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(Mh.Card),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(card.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val line = songLine(card)
                if (line.isNotBlank()) {
                    Text(line, color = Mh.TextSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MusicChip(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(999.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Mh.Surface, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

/** A running time the way a music app prints it: `3:02`, `1:41:36`. */
private fun songTime(seconds: Int): String {
    if (seconds <= 0) return ""
    val s = seconds % 60
    val m = (seconds / 60) % 60
    val h = seconds / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** The line under a song's name: its genre, and how long it runs. */
private fun songLine(card: Card): String =
    listOf(card.mbGenres.firstOrNull().orEmpty(), songTime(card.durationSeconds))
        .filter { it.isNotBlank() }
        .joinToString("  ·  ")
