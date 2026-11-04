package dev.sourovstore.moviehouse.ui.library

import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.Settings
import java.util.concurrent.ConcurrentHashMap

/**
 * LIBRARY TITLES INSIDE THE SHELVES THE APP ALREADY HAS (owner, 2026-11-03)
 * =============================================================================
 * *"আমি চেয়েছিলাম আগের মতো করেই যেমন Hollywood, Bollywood, Bengali Movies, Bengali Natok এরকম করেই মানে
 * পোস্টার সহই দেখাবে Cinefreak এবংকি Movielinkbd থেকে নেওয়াগুলোও … সে Catagory নামে আলাদা সেকশন রেখেছে এরকম নয়"*.
 *
 * So a Library category whose kind the page already has a shelf for is poured INTO that shelf: Bengali Movies carries
 * the Library's Bangla films, Bengali Natok its natok, Hindi Dubbed its Hindi dubs, and so on. The gateway's category
 * list is already "only what the app's own catalogue does not play, one copy per title, never 18+" (mh-lib LIB_CATS / SHELF), so
 * nothing here can repeat a MovieBox title or leak an adult one; the shelf still drops a card whose name it already
 * shows. The Library cards go in a few at a time after each MovieBox page (MovieBox stays first), and once MovieBox
 * has no more pages the shelf keeps paging the Library until it, too, runs out.
 *
 * A category with no such shelf (Bangla Dubbed, Bangla Web Series, Dual Audio, Chinese ...) gets a shelf of its own
 * that looks and pages exactly like theirs (MbHome.LibCategoryShelf).
 */
internal object LibMerge {
    /** A MovieBox shelf (or sub-tab) name, lower-cased, to the Library category poured into it. */
    private val INTO = mapOf(
        "bengali movies" to "bangla-movies",
        "bangla movies" to "bangla-movies",
        "bengali natok" to "natok",
        "natok" to "natok",
        "hindi dubbed" to "hindi-dubbed",
        "bollywood" to "hindi",
        "south indian" to "south-indian",
        "hollywood" to "english",
        "anime" to "anime",
        "top anime" to "anime",
        "k-drama" to "korean",
        "korean drama" to "korean",
        "turkish drama" to "turkish",
    )

    /** The categories some MovieBox shelf already carries: these get no shelf of their own. */
    val MERGED: Set<String> = INTO.values.toSet()

    fun slugFor(shelfTitle: String?): String? = shelfTitle?.trim()?.lowercase()?.let { INTO[it] }

    private class State {
        val buf = ArrayDeque<Card>()
        var page = 0
        var more = true
        var mbDone = false
    }

    private val states = ConcurrentHashMap<String, State>()

    /** True once MovieBox said this shelf has no further pages (then only the Library is asked). */
    fun mbDone(key: String): Boolean = states[key]?.mbDone == true

    fun markMbDone(key: String) { states.getOrPut(key) { State() }.mbDone = true }

    /** Whether the Library still has cards for this shelf. Unknown (never asked) counts as yes. */
    fun hasMore(key: String): Boolean = states[key]?.let { it.more || it.buf.isNotEmpty() } ?: true

    /**
     * The next Library cards for shelf [key]: [n] of them while MovieBox still pages, a whole page once it ran out.
     * A failed request returns what is buffered and leaves paging open, so the next scroll asks again.
     */
    suspend fun next(key: String, slug: String, n: Int): List<Card> {
        val st = states.getOrPut(key) { State() }
        val want = if (st.mbDone) 30 else n
        while (st.buf.size < want && st.more) {
            val got = runCatching { Api.libBrowse(lc = slug, page = st.page + 1) }.getOrNull() ?: break
            st.page += 1
            st.buf.addAll(got.items.filter { !it.adult && !Settings.hidden(it.adult, it.mature, it.unrated) })
            st.more = got.hasMore && got.items.isNotEmpty()
        }
        val out = ArrayList<Card>(want)
        while (out.size < want && st.buf.isNotEmpty()) out += st.buf.removeFirst()
        return out
    }

    /** Family Mode flipped or the shelf was refreshed: start this shelf's Library part over. */
    fun reset(key: String) { states.remove(key) }
}
