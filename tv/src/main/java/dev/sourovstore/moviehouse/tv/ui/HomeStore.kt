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

    /**
     * v1.1 kept only films and series (subjectType 1, 2) and so left Cricket, Football, Fight
     * Zone, Sports, Game and ShortTV completely empty (lab 2026-10-01). v1.2 shows every kind,
     * exactly like the phone (HomeShelves.forTab already applies the phone's front-page trim):
     * a shelf of shorts opens the vertical player at the card picked (HomeShelves.drawsAsClipsRow),
     * every other card opens its title page. Only their audiobook section (type 4, no picture)
     * stays off a TV.
     */
    private fun tvShows(subjectType: Int): Boolean = subjectType != 4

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

    val bannerEvery = mutableStateMapOf<String, Int>()

    /** Every tab of the recipe except the 18+ one (see [midnightTab]). */
    fun tabs(): List<MovieBoxClient.Tab> =
        layout?.tabs.orEmpty().filter { !it.adult && it.id != "adult" }

    /** The tabs that have their own place in the side menu (v1.1): Home, Movies, Series. */
    val MENU_TABS = listOf("home", "movie", "tv")

    fun tab(id: String): MovieBoxClient.Tab? =
        layout?.tabs.orEmpty().firstOrNull { it.id == id }
            ?: if (id == MUSIC_ID) MovieBoxClient.Tab(MUSIC_ID, "Music") else null

    /** Everything else, for the Categories page, in the recipe's own order. */
    fun categoryTabs(): List<MovieBoxClient.Tab> = tabs().filter { it.id !in MENU_TABS }

    /**
     * The 18+ tab, only when all three of the phone's locks are open (Family Mode off, the
     * switch on, age confirmed — Settings.adultOnHome). The TV adds a fourth: a PIN asked
     * once per app session before the tab opens (MidnightLock), because a TV is a shared
     * screen in a living room.
     */
    fun midnightTab(): MovieBoxClient.Tab? =
        if (!Settings.adultOnHome()) null
        else layout?.tabs.orEmpty().firstOrNull { it.adult || it.id == "adult" }

    const val MUSIC_ID = "music"

    /** True once the page knows whether this tab has a billboard (asked, answered or empty). */
    fun heroKnown(tab: MovieBoxClient.Tab): Boolean = tab.srcTab <= 0 || banners.containsKey(tab.id)

    /**
     * Title details asked for while browsing (the band's wide still), kept small and shared with
     * the title page so opening a title that was just in the band costs no second request.
     */
    val details: MutableMap<String, dev.sourovstore.moviehouse.data.MovieBoxMobile.Detail> =
        java.util.Collections.synchronizedMap(object : LinkedHashMap<String, dev.sourovstore.moviehouse.data.MovieBoxMobile.Detail>(64, 0.75f, true) {
            override fun removeEldestEntry(e: MutableMap.MutableEntry<String, dev.sourovstore.moviehouse.data.MovieBoxMobile.Detail>?) = size > 80
        })

    /** The wide still of a title, or null when it has none (asked once, then remembered). */
    suspend fun stillOf(card: Card): String? {
        val sid = card.mbId ?: return null
        details[sid]?.let { return it.still?.takeIf { s -> s.isNotBlank() } }
        val d = runCatching { MovieBoxClient.detailOf(sid) }.getOrNull() ?: return null
        details[sid] = d
        return d.still?.takeIf { it.isNotBlank() }
    }

    suspend fun loadLayout() {
        if (layout != null) return
        layoutFailed = false
        val got = retrying { MovieBoxClient.layout() }
        if (got != null) layout = got else layoutFailed = true
    }

    fun retryLayout() { layout = null; layoutFailed = false }

    suspend fun loadTab(tab: MovieBoxClient.Tab) {
        if (tab.id == MUSIC_ID) { loadMusic(); return }
        val adultTab = tab.adult || tab.id == "adult"
        if (adultTab && !Settings.adultOnHome()) return
        if (!shelves.containsKey(tab.id)) {
            val theirs = if (tab.srcTab > 0) retrying { MovieBoxClient.shelfRails(tab) }.orEmpty() else emptyList()
            val ours = layout?.rails.orEmpty().filter { it.tab == tab.id }
            val alsoTheirs = theirs.map { MovieBoxCards.norm(it.title) }.toSet()
            val all = HomeShelves.forTab(tab.id, theirs + ours.filter { MovieBoxCards.norm(it.title) !in alsoTheirs })
            // The 18+ tab is made of adult rows by definition; every other tab never shows one.
            shelves[tab.id] = all.filter { (adultTab || !it.adult) && tvShows(it.subjectType) }
        }
        if (!banners.containsKey(tab.id) && tab.srcTab > 0) {
            val got = runCatching { MovieBoxClient.bannersOf(tab) }.getOrNull()
            val b = got?.first.orEmpty()
            banners[tab.id] = b.filter { it.hit != null && tvShows(it.hit!!.subjectType) }
                .filter { val c = MovieBoxCards.card(it.hit!!); !Settings.hidden(c.adult, c.mature, c.unrated) && (adultTab || !c.adult) }
            bannerEvery[tab.id] = got?.second ?: 0
        }
    }

    /** Music: their music channel's own shelves (recipe `music`), the phone's MusicHome source. */
    private suspend fun loadMusic() {
        if (shelves.containsKey(MUSIC_ID)) return
        val got = retrying { MovieBoxClient.musicShelves() }.orEmpty()
        shelves[MUSIC_ID] = got.filter { !it.adult }.ifEmpty {
            // Their music channel answered nothing: the phone falls back to the flat section;
            // so does the TV, as one shelf of the music section paged to the end.
            listOf(MovieBoxClient.Rail(id = "music:all", title = "Music", subjectType = 6))
        }
    }

    /** "New on MovieHouse": their catalogue, newest first, films and series. */
    val NEW_RAILS = listOf(
        MovieBoxClient.Rail(id = "new:movie", title = "Recently added movies", subjectType = 1, sort = "Latest"),
        MovieBoxClient.Rail(id = "new:tv", title = "Recently added series", subjectType = 2, sort = "Latest"),
    )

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
    data class ResumeItem(val card: Card, val season: Int?, val episode: Int?, val progress: Float, val leftMs: Long = 0L) {
        /** "S1 E3 · Title" for an episode, the title for a film. */
        val caption: String get() =
            (if (season != null && episode != null) "S$season E$episode · " else "") + MovieBoxCards.plainTitle(card.title)
    }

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
                ResumeItem(card, h.season, h.episode, (pos.toFloat() / dur).coerceIn(0.02f, 1f), (dur - pos).coerceAtLeast(0L))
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
