package dev.sourovstore.moviehouse.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.common.PosterCard
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed

/**
 * The extra library on our own pages.
 * =============================================================================
 * A second catalogue (MovieBox's app API) holds a great deal that TMDB does not, and it
 * plays where our older sources do not. It is not presented as a place of its own: there
 * are no shelves named after it and its name appears nowhere on screen. What it does is
 * fill in our own categories — a category page lists our titles first and then, from the
 * matching slice of that catalogue, the titles we do not have — and, where we own no
 * category for a slice at all, that slice is listed as a category in its own right, named
 * the way that catalogue names it.
 *
 * Rules that hold here, all of them the owner's:
 *
 *  • **Nothing is dropped to make a page look tidy.** Every row a page returns becomes a
 *    card, minus only what Family Mode hides and what is already on the screen. No quality
 *    filter, no "cam" filter, no cap on depth.
 *
 *  • **Our own title wins a duplicate.** Deduplication is on the plain title, so a film we
 *    already carry keeps its TMDB record and its TMDB genre, and the extra copy is dropped
 *    rather than added beside it.
 *
 *  • **18+ lives behind its own entry** and is not offered at all under Family Mode.
 *
 *  • **A page remembers itself**, so coming back from a film lands where the finger left it.
 */

/** What Family Mode allows on a page. Adult and unrated extra rows are held back. */
private fun visible(cards: List<Card>): List<Card> =
    cards.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }

/**
 * One page of one slice, as cards, with everything already on the screen excluded.
 *
 * This is the whole of the merge: a category page calls it once per page it loads and
 * appends what comes back. Empty on any failure — a category that already has our own
 * titles must never lose them because the other catalogue was unreachable.
 */
suspend fun mbFill(rail: MovieBoxClient.Rail, page: Int, have: Set<String>): Pair<List<Card>, Boolean> {
    val got = runCatching { MovieBoxClient.cataloguePage(rail, page) }.getOrNull()
        ?: return emptyList<Card>() to false
    return visible(MovieBoxCards.cards(got.hits, have, rail.adult)) to got.hasMore
}

/** The whole of one MovieBox shelf as a grid, for the Categories entry. */
@Composable
fun MovieBoxGrid(
    rail: MovieBoxClient.Rail,
    state: androidx.compose.foundation.lazy.LazyListState,
    topInset: Dp,
    bottomInset: Dp,
    onOpen: (Card) -> Unit,
) {
    var cards by remember(rail.id) { mutableStateOf<List<Card>>(emptyList()) }
    var page by remember(rail.id) { mutableIntStateOf(0) }
    var more by remember(rail.id) { mutableStateOf(true) }
    var loading by remember(rail.id) { mutableStateOf(false) }

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.cataloguePage(rail, next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            cards = cards + visible(MovieBoxCards.cards(got.hits, have, rail.adult))
            page = next
            more = got.hasMore
        } else more = false
        loading = false
    }

    LaunchedEffect(rail.id, Settings.familyMode) { if (cards.isEmpty()) loadNext() }

    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        item { Spacer(Modifier.height(topInset + 92.dp)) }
        items(cards.chunked(3)) { row ->
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)) {
                row.forEach { c ->
                    Box(Modifier.weight(1f).padding(horizontal = 3.dp)) {
                        PosterCard(c, null, onOpen, modifier = Modifier.fillMaxWidth())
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

/**
 * What the extra-catalogue pages have already loaded, kept outside composition for the same
 * reason [HomeMemory] exists: leaving the page must not cost the reader his place.
 */
internal object MbMemory {
    private val cards = mutableMapOf<String, List<Card>>()
    private val pages = mutableMapOf<String, Int>()
    private val hasMore = mutableMapOf<String, Boolean>()
    private var familyMode: Boolean? = null

    fun cardsOf(id: String): List<Card> = cards[id] ?: emptyList()
    fun pageOf(id: String): Int = pages[id] ?: 0
    fun moreOf(id: String): Boolean = hasMore[id] ?: true

    fun remember(id: String, list: List<Card>, page: Int, more: Boolean) {
        cards[id] = list
        pages[id] = page
        hasMore[id] = more
    }

    /** Family Mode changes what a shelf may hold, so its memory is thrown away when it flips. */
    fun syncFamilyMode(on: Boolean) {
        if (familyMode != null && familyMode != on) clear()
        familyMode = on
    }

    fun clear() {
        cards.clear()
        pages.clear()
        hasMore.clear()
    }
}
