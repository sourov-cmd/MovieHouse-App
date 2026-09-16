package dev.sourovstore.moviehouse.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.MbImg
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.IconSearch
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * Music, as its own thing.
 * =============================================================================
 * The owner's instruction, 2026-09-16: *"Music Option টা সম্পূর্ণ আলাদা হিসেবে ব্যাবহার হবে
 * এটা হবে Youtube Music এর মতো ... কিন্তু Video চলবে আগেরমতো করেই ... আর Music এর সার্চ
 * সিস্টেম সম্পূর্ণ আলাদা হবে"* — the shape of a music app, the library and the player of this
 * one.
 *
 * So this page borrows the *arrangement* that makes a music app usable and nothing else:
 *
 *  • a quiet header with the section's name and its own search, not the app's;
 *  • their own genre chips under it (Sufi, Qawwali, Bhangra, Ghazal, Punjabi… — their
 *    words, from their own filter page for this channel);
 *  • **Quick picks**: the top of their most-watched chart as a numbered list of rows,
 *    because a song is a line of text with a running time, not a poster;
 *  • then every shelf their music channel really carries, drawn as square art the way a
 *    music app draws a release rather than the tall poster a film page uses.
 *
 * What is deliberately NOT here: a second player. Tapping a row opens the same title page
 * and the same player as everywhere else in the app, which is the owner's rule — the audio
 * menu, the subtitles, the download and the quality picker are all the ones that already
 * work, and a music-only player would be a second half-built one.
 *
 * Everything on this page is their live answer. No shelf, genre or row is written down
 * here: their music channel is read as the page opens (eight shelves on 2026-09-16), and a
 * shelf they withdraw simply stops being drawn.
 */

/** A running time the way a music app prints it: `3:02`, `1:41:36`. Blank when unknown. */
internal fun songTime(seconds: Int): String {
    if (seconds <= 0) return ""
    val s = seconds % 60
    val m = (seconds / 60) % 60
    val h = seconds / 3600
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** The line under a song's name: what it is, and how long it runs. */
internal fun songLine(card: Card): String =
    listOf(card.mbGenres.firstOrNull().orEmpty(), songTime(card.durationSeconds))
        .filter { it.isNotBlank() }
        .joinToString("  ·  ")

@Composable
internal fun MusicHome(
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
) {
    var shelves by remember { mutableStateOf<List<MovieBoxClient.Rail>>(emptyList()) }
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    var genre by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf<List<Card>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    val state = rememberLazyListState()

    LaunchedEffect(Unit) {
        // Their shelves and their genre words, together, so the page fills in one go.
        val got = runCatching { MovieBoxClient.musicShelves() }.getOrNull().orEmpty()
        shelves = got
        genres = runCatching { MovieBoxClient.musicGenres() }.getOrNull().orEmpty()
        // Quick picks: the first rows of their first chart shelf. If their music channel
        // answers nothing at all, the flat section list is the fallback (see MusicScreen).
        val first = got.firstOrNull()
        if (first != null) {
            val page = runCatching { MovieBoxClient.cataloguePage(first, 1) }.getOrNull()
            if (page != null) {
                quick = MovieBoxCards.cards(
                    page.hits, emptySet(), false, MovieBoxCards.EXTRAS, collapseEditions = true,
                ).filter { !Settings.hidden(it.adult, it.mature, it.unrated) }.take(8)
            }
        }
        loaded = true
    }

    if (searching) {
        MusicSearch(topInset, bottomInset, onOpen) { searching = false }
        return
    }
    val pick = genre
    Box(Modifier.fillMaxSize().background(MhBlack)) {
        if (pick != null) {
            MusicGenrePage(pick, topInset, bottomInset, onOpen) { genre = null }
        } else {
            LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
                item(key = "head") { Spacer(Modifier.height(topInset + 64.dp)) }
                if (genres.isNotEmpty()) {
                    item(key = "chips") {
                        LazyRow(
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(genres) { g -> GenreChip(g) { genre = g } }
                        }
                        Spacer(Modifier.height(18.dp))
                    }
                }
                if (quick.isNotEmpty()) {
                    item(key = "quick") {
                        ShelfHeading("Quick picks")
                        Column(Modifier.padding(top = 4.dp)) {
                            quick.forEachIndexed { i, c -> SongRow(i + 1, c, onOpen) }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
                items(shelves, key = { it.id }) { rail -> MusicShelf(rail, onOpen) }
                item(key = "tail") {
                    if (!loaded) {
                        Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) {
                            CircularProgressIndicator(color = MhRed)
                        }
                    }
                    Spacer(Modifier.height(bottomInset + 96.dp))
                }
            }
        }
        MusicBar(topInset) { searching = true }
    }
}

/** The header: the section's name, and its own search. Nothing else competes with it. */
@Composable
private fun MusicBar(topInset: Dp, onSearch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MhBlack.copy(alpha = 0.92f))
            .padding(top = topInset + 10.dp, bottom = 12.dp, start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(MhRed))
        Spacer(Modifier.width(9.dp))
        Text("Music", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(40.dp).clickable { onSearch() }, Alignment.Center) {
            IconSearch(size = 22.dp)
        }
    }
}

@Composable
private fun GenreChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp)).background(MhCard).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun ShelfHeading(text: String) {
    Text(
        text,
        color = Color.White,
        fontSize = 19.sp,
        fontWeight = FontWeight.Black,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
    )
}

/** One song as a line: its art, its name, what it is, how long it runs. */
@Composable
internal fun SongRow(index: Int?, card: Card, onOpen: (Card) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(card) }
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                index.toString(),
                color = MhTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(20.dp),
            )
        }
        AsyncImage(
            model = MbImg.poster(card.poster),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(4.dp)).background(MhCard),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                MovieBoxCards.plainTitle(card.title),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val line = songLine(card)
            if (line.isNotBlank()) {
                Text(
                    line,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** One of their music shelves: square art, their name for it, their order. */
@Composable
private fun MusicShelf(rail: MovieBoxClient.Rail, onOpen: (Card) -> Unit) {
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
    Column(Modifier.padding(bottom = 20.dp)) {
        ShelfHeading(rail.title)
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(cards, key = { it.id }) { c -> ArtCard(c, onOpen) }
        }
    }
}

/** Square art with the name under it — how a music app draws a release. */
@Composable
private fun ArtCard(card: Card, onOpen: (Card) -> Unit) {
    Column(Modifier.width(146.dp).clickable { onOpen(card) }) {
        AsyncImage(
            model = MbImg.poster(card.poster),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(146.dp).clip(RoundedCornerShape(6.dp)).background(MhCard),
        )
        Text(
            MovieBoxCards.plainTitle(card.title),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        val line = songLine(card)
        if (line.isNotBlank()) {
            Text(
                line,
                color = MhTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** One genre of their music channel, paged to the end like every other page in the app. */
@Composable
private fun MusicGenrePage(
    genre: String,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
    onBack: () -> Unit,
) {
    var cards by remember(genre) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(genre) { mutableIntStateOf(0) }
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
            .collect { last -> if (last >= cards.size - 4) next() }
    }
    androidx.activity.compose.BackHandler(enabled = true) { onBack() }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item { Spacer(Modifier.height(topInset + 64.dp)); ShelfHeading(genre) }
        items(cards, key = { it.id }) { c -> SongRow(null, c, onOpen) }
        item {
            if (loading) {
                Box(Modifier.fillMaxWidth().height(80.dp), Alignment.Center) {
                    CircularProgressIndicator(color = MhRed)
                }
            }
            Spacer(Modifier.height(bottomInset + 96.dp))
        }
    }
}
