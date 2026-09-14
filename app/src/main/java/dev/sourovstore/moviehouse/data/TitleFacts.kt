package dev.sourovstore.moviehouse.data

/**
 * The few facts about a title that are needed to prove a source really belongs to it.
 *
 * A name on its own does not identify a film. There are two films called "The Mummy",
 * three called "The Gift", and MovieBox carries more than one of each. The year and the
 * running time are what separate them, and [MbIdentity] refuses a match without one of
 * them rather than guessing — so the facts have to be somewhere the player can read them
 * the instant the viewer taps Play, not one round trip later.
 *
 * Filled by the detail page, by the home rows' warm-up, and by the player itself when it
 * was reached by some other route. Small, in memory, and lost on exit by design: it is a
 * cache of things the gateway can always say again, never a store of anything.
 */
object TitleFacts {

    data class Facts(
        val year: String? = null,
        /** A film's runtime, in minutes, as our own catalogue has it. */
        val runtimeMin: Int? = null,
        /** TMDB's original-language title, which is often what the origin files under. */
        val originalTitle: String? = null,
    ) {
        val known: Boolean get() = year != null || runtimeMin != null || !originalTitle.isNullOrBlank()
    }

    private val map = HashMap<String, Facts>()

    private fun key(type: String, id: Int) = "$type/$id"

    fun put(type: String, id: Int, facts: Facts) {
        if (id == 0 || !facts.known) return
        val old = map[key(type, id)]
        // Never let a barer answer overwrite a fuller one: the home row's warm-up knows
        // the year, the detail page also knows the runtime, and they arrive in either order.
        map[key(type, id)] = if (old == null) facts else Facts(
            year = facts.year ?: old.year,
            runtimeMin = facts.runtimeMin ?: old.runtimeMin,
            originalTitle = facts.originalTitle?.takeIf { it.isNotBlank() } ?: old.originalTitle,
        )
    }

    fun put(type: String, id: Int, year: String?, runtimeMin: Int?, originalTitle: String?) =
        put(type, id, Facts(year, runtimeMin, originalTitle))

    fun get(type: String, id: Int): Facts? = map[key(type, id)]

    /** Test seam only. */
    internal fun clear() = map.clear()
}
