package dev.sourovstore.moviehouse.tv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MbIdentity
import dev.sourovstore.moviehouse.data.MbRegistry
import dev.sourovstore.moviehouse.data.MovieBoxCards
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.tv.MemoryProfile
import dev.sourovstore.moviehouse.ui.home.HomeShelves
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The TV home's data, kept outside composition so opening a title and pressing Back costs no
 * network at all and lands on the same shelves. Everything comes from the same shared calls
 * the phone home uses (MovieBoxClient.layout / shelfRails / bannersOf / cataloguePage) and the
 * same card rules (MovieBoxCards.cards, Settings.hidden) — one catalogue, two screens.
 */
object HomeStore {

    /** Films and series. Clips, shorts and music are vertical/phone formats (phone app only for now). */
    private val TV_TYPES = setOf(1, 2)

    var layout by mutableStateOf<MovieBoxClient.Layout?>(null); private set
    var layoutFailed by mutableStateOf(false); private set
    val shelves = mutableStateMapOf<String, List<MovieBoxClient.Rail>>()
    val banners = mutableStateMapOf<String, List<MovieBoxClient.MbBanner>>()
    val rails = mutableStateMapOf<String, RailState>()
    private val locks = HashMap<String, Mutex>()

    data class RailState(
        val cards: List<Card> = emptyList(),
        val page: Int = 0,
        val more: Boolean = true,
        val failed: Boolean = false,
    )

    /** Tabs the TV can show: never the adult tab (no consent flow on TV in this version). */
    fun tabs(): List<MovieBoxClient.Tab> =
        layout?.tabs.orEmpty().filter { !it.adult && it.id != "adult" }

    suspend fun loadLayout() {
        if (layout != null) return
        layoutFailed = false
        val got = retrying { MovieBoxClient.layout() }
        if (got != null) layout = got else layoutFailed = true
    }

    fun retryLayout() { layout = null; layoutFailed = false }

    suspend fun loadTab(tab: MovieBoxClient.Tab) {
        if (!shelves.containsKey(tab.id)) {
            val theirs = if (tab.srcTab > 0) retrying { MovieBoxClient.shelfRails(tab) }.orEmpty() else emptyList()
            val ours = layout?.rails.orEmpty().filter { it.tab == tab.id }
            val alsoTheirs = theirs.map { MovieBoxCards.norm(it.title) }.toSet()
            val all = HomeShelves.forTab(tab.id, theirs + ours.filter { MovieBoxCards.norm(it.title) !in alsoTheirs })
            shelves[tab.id] = all.filter { !it.adult && it.subjectType in TV_TYPES }
        }
        if (!banners.containsKey(tab.id) && tab.srcTab > 0) {
            val b = runCatching { MovieBoxClient.bannersOf(tab).first }.getOrNull().orEmpty()
            banners[tab.id] = b.filter { it.hit != null && it.hit!!.subjectType in TV_TYPES }
        }
    }

    private fun lock(id: String) = synchronized(locks) { locks.getOrPut(id) { Mutex() } }

    /** Next page of one shelf. Safe to call as often as focus moves: one request at a time. */
    suspend fun loadMore(rail: MovieBoxClient.Rail) {
        val m = lock(rail.id)
        if (m.isLocked) return
        m.withLock {
            val st = rails[rail.id] ?: RailState()
            if (!st.more || st.cards.size >= MemoryProfile.current.maxItemsPerShelf) return
            val next = st.page + 1
            val got = if (st.cards.isEmpty()) retrying { MovieBoxClient.cataloguePage(rail, next) }
            else runCatching { MovieBoxClient.cataloguePage(rail, next) }.getOrNull()
            if (got == null) {
                rails[rail.id] = st.copy(failed = st.cards.isEmpty(), more = st.cards.isNotEmpty())
                return
            }
            val have = st.cards.map { MovieBoxCards.norm(MovieBoxCards.plainTitle(it.title)) }.toSet()
            val add = MovieBoxCards.cards(got.hits, have, rail.adult, kindsFor(rail), collapseEditions = true)
                .filter { !Settings.hidden(it.adult, it.mature, it.unrated) }
            rails[rail.id] = RailState(st.cards + add, next, got.hasMore)
        }
    }

    /** Same rule as the phone home (MbHome.kindsFor). */
    fun kindsFor(rail: MovieBoxClient.Rail): Set<MbIdentity.Kind> =
        if (rail.subjectType == 1 || rail.subjectType == 2) MovieBoxCards.FEATURES else MovieBoxCards.EXTRAS

    /** Family mode changed: every shelf must be filtered again. */
    fun clearCards() { rails.clear() }

    private var familySeen: Boolean? = null
    /** Clears the shelves only when Family mode really changed since they were filled. */
    fun familyModeIs(on: Boolean) {
        if (familySeen != null && familySeen != on) clearCards()
        familySeen = on
    }

    /** Continue watching: the account's history with a position to go back to. */
    data class ResumeItem(val card: Card, val season: Int?, val episode: Int?, val progress: Float)

    fun continueWatching(): List<ResumeItem> =
        Settings.history().asSequence()
            .filter { !it.mbId.isNullOrBlank() }
            .mapNotNull { h ->
                val pos = Settings.loadProgress(h.type, h.id, h.season, h.episode, h.mbId)
                val dur = Settings.loadDuration(h.type, h.id, h.season, h.episode, h.mbId)
                if (pos <= 0 || dur <= 0) return@mapNotNull null
                val known = MbRegistry.get(h.id)
                val card = Card(
                    id = h.id, type = h.type, title = h.title, poster = h.poster, backdrop = h.poster,
                    year = known?.year, mbId = h.mbId, mbPath = known?.detailPath,
                )
                ResumeItem(card, h.season, h.episode, (pos.toFloat() / dur).coerceIn(0.02f, 1f))
            }
            .distinctBy { cardKey(it.card) }
            .take(20)
            .toList()

    private suspend fun <T> retrying(block: suspend () -> T): T? {
        for (i in 0 until 3) {
            val r = runCatching { block() }.getOrNull()
            if (r != null && !(r is Collection<*> && r.isEmpty())) return r
            delay(600L * (i + 1))
        }
        return null
    }
}
