package dev.sourovstore.moviehouse.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.PosterCardTitled
import dev.sourovstore.moviehouse.ui.theme.MhBlack
import dev.sourovstore.moviehouse.ui.theme.MhRed

/**
 * Music: their own music section, as a section of its own.
 * =============================================================================
 * The owner's rule, 2026-09-15: Music sits beside Clips as its own section and is not shown
 * among the home shelves. Which section of their library it is comes from the recipe
 * (`music.subjectType`), so if they renumber it the fix is a deploy.
 *
 * It pages to the end like every other page in 1.2.1 — nothing is capped — and a card opens
 * the ordinary title page, so playing, downloading, subtitles and the audio menu all behave
 * exactly as they do everywhere else rather than through a second, half-built player.
 *
 * Family Mode applies here as everywhere: two rows in their music section are softcore
 * titles they file under "Hip Hop & Rap" with `restrictKid: 0` (measured 2026-09-15), and
 * nothing in their own data marks them, which is why this page hides unrated rows under
 * Family Mode instead of trusting their flags.
 */
@Composable
fun MusicScreen(topInset: Dp, bottomInset: Dp, onOpen: (Card) -> Unit) {
    var cards by remember { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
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

    LaunchedEffect(Settings.familyMode) { if (cards.isEmpty()) loadNext() }

    Box(Modifier.fillMaxSize().background(MhBlack)) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(top = topInset + 14.dp, start = 16.dp, bottom = 10.dp)) {
                    Text("Music", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                }
            }
            items(cards.chunked(3)) { row ->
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
                    LaunchedEffect(cards.size) { loadNext() }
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
}
