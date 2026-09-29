package dev.sourovstore.moviehouse.ui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.data.Card
import kotlinx.coroutines.delay

/**
 * THE SEARCH BOX SUGGESTS WHAT TO LOOK FOR (owner, 2026-09-29)
 * =============================================================================
 * *"এখানে যে আমাদের Search Bar টা আছে এটা কি [ref app] এর মতো পার্ফেক্ট হয়েছে"* — his
 * screen recording of the reference app (InShot_20260929_215435359.mp4) shows its home
 * search box never saying the same thing for long: "Thand Ka Maza" at 0.0 s, another title
 * at 0.6 s, "Mushoku Tensei: Jobless Reinc…" at 3.4 s, "Agents of S.H.I.E.L.D." at 5.8 s,
 * "Bleach: Thousand-Year Blood…" at 11.2 s, "My Dads Tutor" at 13.6 s — one of their
 * most-searched titles every ~2.5-3 s, and the box's Search button searches the title it
 * is showing. Ours said "Search movies, series, shorts" for ever.
 *
 * The words come from the same list their search page opens on (`search-rank`: their
 * "everyone is searching" rows, the top films and the top series), with the edition tag
 * (" [Hindi]", "[CAM]") taken off, because the box names a work, not a copy of it.
 */
object SearchHints {
    /** The words, in their order, interleaved film / series so the box alternates. */
    var words by mutableStateOf<List<String>>(emptyList())
        private set
    private var at by mutableIntStateOf(0)

    /** What the box is showing right now, or null when there is nothing to suggest yet. */
    val current: String? get() = if (dev.sourovstore.moviehouse.data.Sources.legacy) null else words.takeIf { it.isNotEmpty() }?.let { it[at % it.size] }

    const val EVERY_MS = 3_000L

    private var sp: android.content.SharedPreferences? = null
    private const val K_WORDS = "hint_words_v1"
    private var fresh = false

    /** Last run's words, so a cold start shows a suggestion at once instead of the placeholder. */
    fun init(ctx: android.content.Context) {
        val p = ctx.getSharedPreferences("mh_search_hints", android.content.Context.MODE_PRIVATE)
        sp = p
        if (words.isEmpty()) {
            val saved = p.getString(K_WORDS, null)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
            if (saved.isNotEmpty()) words = saved
        }
    }

    fun offer(everyone: List<Card>, films: List<Card>, series: List<Card>) {
        val mixed = ArrayList<String>()
        everyone.forEach { mixed.add(clean(it.title)) }
        val n = maxOf(films.size, series.size)
        for (i in 0 until n) {
            films.getOrNull(i)?.let { mixed.add(clean(it.title)) }
            series.getOrNull(i)?.let { mixed.add(clean(it.title)) }
        }
        val got = mixed.filter { it.length >= 2 }.distinctBy { it.lowercase() }
        if (got.isEmpty()) return
        fresh = true
        if (got != words) { words = got; at = 0 }
        sp?.edit()?.putString(K_WORDS, got.joinToString("\n"))?.apply()
    }

    /** "Toxic [Hindi]" -> "Toxic"; "Spider-Man: Brand New Day[Hindi][CAM]" -> "Spider-Man: Brand New Day". */
    internal fun clean(title: String): String =
        title.replace(Regex("\\s*\\[[^\\]]*]"), "").replace(Regex("\\s+"), " ").trim()

    fun next() { if (words.isNotEmpty()) at = (at + 1) % words.size }

    /**
     * Fills the words once per run, from app start-up (MainActivity) — never from a screen,
     * so drawing Home stays free of network work. Legacy mode or no answer: the box keeps
     * its old placeholder.
     */
    suspend fun warm() {
        if (fresh || dev.sourovstore.moviehouse.data.Sources.legacy) return
        runCatching { dev.sourovstore.moviehouse.data.MovieBoxClient.topSearchedByList() }.onSuccess { parts ->
            fun cardsOf(k: String) = dev.sourovstore.moviehouse.data.MovieBoxCards.cards(
                parts[k].orEmpty(), have = emptySet(), collapseEditions = true,
                adultAllowed = dev.sourovstore.moviehouse.data.Settings.adultOnHome(),
            )
            offer(cardsOf("everyoneSearch"), cardsOf("movie"), cardsOf("tv"))
        }
    }
}

/** Turns the hint over every [SearchHints.EVERY_MS] while the caller is on screen. */
@Composable
fun RotateSearchHints(active: Boolean = true) {
    LaunchedEffect(active, SearchHints.words) {
        if (!active || SearchHints.words.size < 2) return@LaunchedEffect
        while (true) {
            delay(SearchHints.EVERY_MS)
            SearchHints.next()
        }
    }
}
