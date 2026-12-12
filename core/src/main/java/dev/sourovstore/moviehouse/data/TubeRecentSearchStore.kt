package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — RECENT SEARCHES (queue step 5, search refinements)
 * =============================================================================
 * Local only, in the same SharedPreferences + Compose-state style as
 * [TubeFollowStore]: MH Tube signs into no YouTube account, so there is no
 * YouTube-side search history to read. Newest first, capped by
 * [TubeRecentSearches]; the search page records a search only when it is
 * actually submitted and the History switch is on, the same gate the watch
 * history uses. The list is Compose state, so the panel redraws the moment
 * a row is removed or the list is cleared.
 */
object TubeRecentSearchStore {
    private lateinit var sp: SharedPreferences

    /** The recent searches, newest first, as Compose state. */
    var recent: List<String> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        recent = sp.getString(K_RECENT, null)
            ?.split(SEP)
            ?.filter { it.isNotBlank() }
            .orEmpty()
            .take(TubeRecentSearches.CAP)
    }

    /** Records a submitted search at the front, moving a repeat up. */
    fun record(query: String) {
        val next = TubeRecentSearches.add(recent, query)
        if (next == recent) return
        recent = next
        persist()
    }

    fun remove(query: String) {
        val next = TubeRecentSearches.remove(recent, query)
        if (next == recent) return
        recent = next
        persist()
    }

    /**
     * Merges another device's recent searches in (the Sync copy,
     * version 3): this device's list and order stand first — no
     * searched-at time is kept to interleave the two lists by — and
     * searches only the other device made join after it in its own
     * order. Returns how many changed this device.
     */
    fun merge(incoming: List<String>): Int {
        val merged = TubeRecentSearches.merge(recent, incoming)
        val changed = merged.count { q -> recent.none { it.equals(q, ignoreCase = true) } }
        if (merged == recent) return changed
        recent = merged
        persist()
        return changed
    }

    fun clear() {
        if (recent.isEmpty()) return
        recent = emptyList()
        persist()
    }

    private fun persist() {
        if (::sp.isInitialized) {
            // The separator can never stand inside a stored query.
            sp.edit().putString(K_RECENT, recent.joinToString(SEP) { it.replace(SEP, " ") }).apply()
        }
    }

    private const val PREF = "mh_tube_recent_search"
    private const val K_RECENT = "recent"
    private const val SEP = "\u0001"
}
