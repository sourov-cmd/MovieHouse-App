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
 * history uses. Each entry keeps whether it was spoken and the filters it
 * ran with (Flow's history row: mic mark, filter line under the words,
 * tapping runs it again under those filters). The list is Compose state,
 * so the panel redraws the moment a row is removed or the list is cleared.
 */
object TubeRecentSearchStore {
    private lateinit var sp: SharedPreferences

    /** The kept searches, newest first, as Compose state. */
    var entries: List<TubeRecentSearch> by mutableStateOf(emptyList())
        private set

    /** The words alone, for Sync and counts that never carried more. */
    val recent: List<String> get() = entries.map { it.query }

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        entries = decode(sp.getString(K_RECENT, null)).take(TubeRecentSearches.CAP)
    }

    /** Records a submitted search at the front, moving a repeat up. */
    fun record(query: String, voice: Boolean = false, filters: TubeSearchFilters? = null) {
        val next = TubeRecentSearches.addEntry(entries, TubeRecentSearch(query, voice, filters))
        if (next == entries) return
        entries = next
        persist()
    }

    fun remove(query: String) {
        val next = entries.filterNot { it.query.equals(query, ignoreCase = true) }
        if (next == entries) return
        entries = next
        persist()
    }

    /**
     * Merges another device's recent searches in (the Sync copy,
     * version 3): this device's list and order stand first — no
     * searched-at time is kept to interleave the two lists by — and
     * searches only the other device made join after it in its own
     * order, as plain entries (Sync carries the words alone). Returns
     * how many changed this device.
     */
    fun merge(incoming: List<String>): Int {
        val mergedWords = TubeRecentSearches.merge(recent, incoming)
        val changed = mergedWords.count { q -> recent.none { it.equals(q, ignoreCase = true) } }
        val next = mergedWords.map { q ->
            entries.firstOrNull { it.query.equals(q, ignoreCase = true) } ?: TubeRecentSearch(q)
        }
        if (next == entries) return changed
        entries = next
        persist()
        return changed
    }

    fun clear() {
        if (entries.isEmpty()) return
        entries = emptyList()
        persist()
    }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putString(K_RECENT, encode(entries)).apply()
        }
    }

    // One entry per SEP piece: words, spoken flag, stored filters,
    // FIELD-joined. Entries kept by older builds are bare words with no
    // FIELD inside; they read back as plain typed searches.
    private fun encode(list: List<TubeRecentSearch>): String =
        list.joinToString(SEP) { entry ->
            listOf(
                entry.query.replace(SEP, " ").replace(FIELD, " "),
                if (entry.voice) "1" else "0",
                entry.filters?.encode().orEmpty(),
            ).joinToString(FIELD)
        }

    private fun decode(stored: String?): List<TubeRecentSearch> =
        stored?.split(SEP)
            ?.mapNotNull { piece ->
                val parts = piece.split(FIELD)
                val query = parts.firstOrNull()?.trim().orEmpty()
                if (query.isBlank()) {
                    null
                } else {
                    TubeRecentSearch(
                        query = query,
                        voice = parts.getOrNull(1) == "1",
                        filters = parts.getOrNull(2)
                            ?.takeIf { it.isNotBlank() }
                            ?.let { TubeSearchFilters.decode(it) },
                    )
                }
            }
            .orEmpty()

    private const val PREF = "mh_tube_recent_search"
    private const val K_RECENT = "recent"
    private const val SEP = "\u0001"
    private const val FIELD = "\u0002"
}
