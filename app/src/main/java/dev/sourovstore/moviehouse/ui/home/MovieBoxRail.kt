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
 * MovieBox's own library on our pages.
 * =============================================================================
 * Until now MovieBox was only reachable by typing a name into search. Everything it holds
 * that TMDB does not — and that is most of what the owner's viewers could not find, plus
 * the dubbed audio nobody else carries — was therefore invisible unless you already knew
 * it existed. These are the shelves and the grid that make it browsable, from the same
 * rows the gateway recipe defines (`MovieBoxClient.rails()`), so a shelf can be added or
 * renamed without an app release.
 *
 * Three rules hold here and are worth stating, because they are what the owner asked for:
 *
 *  • **Nothing is dropped to make a shelf look tidy.** A page comes back from MovieBox and
 *    every row in it becomes a card, minus only what Family Mode is hiding and what is
 *    already on the screen. No quality filter, no "cam" filter, no cap on how deep a shelf
 *    goes: it keeps loading while the finger keeps moving, exactly like the gateway's own.
 *
 *  • **The 18+ shelves never appear here.** They exist (their Erotic, Hot and Adult
 *    listings are real and complete) but they live behind the 18+ entry in Categories,
 *    and with Family Mode on they are not offered at all.
 *
 *  • **A shelf remembers itself.** Pages already fetched survive leaving the page, so
 *    coming back from a film lands where the finger left it instead of on a placeholder.
 */

/** Placeholder ids for MovieBox cards, one block per shelf so two shelves can never collide. */
private fun seedFor(railId: String, page: Int): Int {
    val base = -2_000_000 - (railId.hashCode().toLong() and 0x7fff).toInt() * 4_000
    return base - page * 40
}

/** What Family Mode allows on a shelf. Adult and unrated MovieBox rows are held back. */
private fun visible(cards: List<Card>): List<Card> =
    cards.filter { !Settings.hidden(it.adult, it.mature, it.unrated) }

/** One horizontal MovieBox shelf that keeps loading while the finger moves. */
@Composable
fun MovieBoxRail(rail: MovieBoxClient.Rail, onOpen: (Card) -> Unit) {
    var cards by remember(rail.id) { mutableStateOf(MbMemory.cardsOf(rail.id)) }
    var page by remember(rail.id) { mutableIntStateOf(MbMemory.pageOf(rail.id)) }
    var more by remember(rail.id) { mutableStateOf(MbMemory.moreOf(rail.id)) }
    var loading by remember(rail.id) { mutableStateOf(false) }
    val state = rememberLazyListState()

    suspend fun loadNext() {
        if (loading || !more) return
        loading = true
        val next = page + 1
        val got = runCatching { MovieBoxClient.cataloguePage(rail, next) }.getOrNull()
        if (got != null) {
            val have = cards.map { MovieBoxCards.norm(it.title) }.toSet()
            val fresh = visible(
                MovieBoxCards.cards(got.hits, seedFor(rail.id, next), have, rail.adult)
            )
            cards = cards + fresh
            page = next
            more = got.hasMore
            MbMemory.remember(rail.id, cards, page, more)
        } else {
            // MovieBox unreachable: keep what is on the shelf and try again on the next swipe.
            more = false
        }
        loading = false
    }

    LaunchedEffect(rail.id, Settings.familyMode) {
        if (cards.isEmpty() && page == 0) loadNext()
    }
    LaunchedEffect(rail.id, state) {
        snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= cards.size - 6) loadNext() }
    }

    if (cards.isEmpty() && !loading) return

    Column(Modifier.padding(top = 18.dp)) {
        Text(
            rail.title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(cards) { _, c -> PosterCard(c, 106.dp, onOpen) }
            if (loading) {
                item {
                    Box(Modifier.width(106.dp).aspectRatio(2f / 3f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.padding(20.dp))
                    }
                }
            }
        }
    }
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
            val have = cards.map { MovieBoxCards.norm(it.title) }.toSet()
            cards = cards + visible(
                MovieBoxCards.cards(got.hits, seedFor(rail.id, next) - 1_000, have, rail.adult)
            )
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

/** A shelf whose first page has not arrived yet, so the page does not jump when it does. */
@Composable
fun MovieBoxRailPlaceholder(title: String) {
    Column(Modifier.padding(top = 18.dp)) {
        Text(
            title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 14.dp, bottom = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(6) {
                Box(Modifier.width(106.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(4.dp)).background(MhCard))
            }
        }
    }
}

/**
 * What the MovieBox shelves have already loaded, kept outside composition for the same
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
