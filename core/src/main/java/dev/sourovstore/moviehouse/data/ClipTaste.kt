package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences

/**
 * What this viewer actually watches in Clips.
 * =============================================================================
 * The owner's rule for the Clips section, 2026-09-15: the feed is random, *but* it leans
 * towards what this viewer likes to watch, the way the short-video apps do.
 *
 * A recommender needs a signal, and the only honest one here is behaviour: a clip that was
 * watched most of the way through was liked, a clip that was flicked past in two seconds
 * was not. So each clip's own genres (their words, from their own row) get a point when it
 * is watched to the end, and the feed then orders the subjects it has fetched by the score
 * of their genres — with their own order kept as the tie-break, and a shuffle underneath so
 * two openings of the section are never the same list.
 *
 * Nothing is sent anywhere. This is one small string in the app's own preferences, it holds
 * genre names and counts and nothing about the viewer, and clearing the app's data clears
 * it. Twelve genres are kept at most, so it cannot grow without limit, and every score
 * halves once the total passes 200 — a taste from six months ago must not outvote this
 * week's.
 */
object ClipTaste {
    private const val KEY = "clip_taste_v1"
    private const val MAX_GENRES = 12
    private const val DECAY_AT = 200

    private lateinit var sp: SharedPreferences
    private val scores = linkedMapOf<String, Int>()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("moviehouse", Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        scores.clear()
        val raw = if (::sp.isInitialized) sp.getString(KEY, "").orEmpty() else ""
        for (part in raw.split('\n')) {
            val i = part.lastIndexOf('=')
            if (i <= 0) continue
            val name = part.substring(0, i).trim()
            val n = part.substring(i + 1).toIntOrNull() ?: continue
            if (name.isNotEmpty() && n > 0) scores[name] = n
        }
    }

    private fun save() {
        if (!::sp.isInitialized) return
        val out = scores.entries.joinToString("\n") { it.key + "=" + it.value }
        sp.edit().putString(KEY, out).apply()
    }

    /** A clip watched through: every genre it carries gains a point. */
    fun watched(genres: List<String>) {
        if (genres.isEmpty()) return
        for (g in genres) {
            val name = g.trim()
            if (name.isEmpty()) continue
            scores[name] = (scores[name] ?: 0) + 1
        }
        if (scores.values.sum() > DECAY_AT) {
            for (k in scores.keys.toList()) {
                val v = scores[k]!! / 2
                if (v <= 0) scores.remove(k) else scores[k] = v
            }
        }
        while (scores.size > MAX_GENRES) {
            val weakest = scores.minByOrNull { it.value }?.key ?: break
            scores.remove(weakest)
        }
        save()
    }

    /** How much this viewer has liked these genres. Zero for a viewer with no history. */
    fun score(genres: List<String>): Int = genres.sumOf { scores[it.trim()] ?: 0 }

    /** True while nothing is known about this viewer, so the feed stays their own order. */
    fun empty(): Boolean = scores.isEmpty()

    /**
     * Their page, ordered for this viewer.
     *
     * With no history this is a shuffle of their own page, which is what "random" means
     * before anything is known. With history, the cards whose genres this viewer watches
     * come first — never by dropping anything, only by ordering, so no clip is withheld.
     */
    fun order(cards: List<Card>): List<Card> {
        val shuffled = cards.shuffled()
        if (empty()) return shuffled
        return shuffled.sortedByDescending { score(it.mbGenres) }
    }

    /** For tests: forget everything. */
    fun reset() {
        scores.clear()
        save()
    }
}
