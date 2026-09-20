package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.MovieBoxClient

/**
 * WHICH SHELVES ARE SHORT-DRAMA SHELVES
 * =============================================================================
 * THE OWNER'S RULE, AS HE LAST STATED IT (2026-09-20): *“আমাদের হোমপেজেও এই ক্যাটাগরিগুলো আনতে
 * চাই — ট্যাপ করলে Clips খুলবে, Back করলে ঠিক আগের হোমপেজের জায়গায় ফিরবে”*.
 *
 * On 2026-09-18 he had asked for the opposite — *“hot short tv, late-night shorts না রাখলেই মনে হয়
 * ভালো হয়”* — and this object filtered them off the front page. That is reversed now, and the
 * reversal is his: the shelves stay, and what changes is where a tap goes. A short shelf no
 * longer opens a grid of titles; it opens Clips on that very shelf, so the page of films
 * never turns into a swipe feed by accident.
 *
 * The list is by KIND, not by name, because their names change overnight (the one below
 * carries a flame glyph today). Everything measured on the live front page on 2026-09-20:
 *
 *   - `Hot Short TV` (its name carries a flame glyph today) — SUBJECTS_MOVIE with subjectType 7: ten short-drama subjects, all
 *     measured 0.9–4.0 minutes. THIS is the one the rule is for.
 *   - `Movies in Minutes`, `K-Drama Shorts`, `Hot Movie Roundup` — POST_LIST and CUSTOM rows.
 *     They carry posts rather than subjects, so they are not shelves of type 7 and are not
 *     touched here; they already draw as ordinary shelves.
 *   - `Late-night Shorts` is ours and is not on the live front page at all.
 */
object HomeShelves {

    /** Their short-drama type and their short-clip type: the two that route to Clips. */
    private val SHORT_TYPES = setOf(7, 9)

    /** True when this shelf is a shelf of shorts — and therefore opens Clips. */
    fun isShortShelf(subjectType: Int): Boolean = subjectType in SHORT_TYPES

    /**
     * The shelves a tab should draw. Kept as one place that decides, so the front page's
     * contents are never assembled anywhere else: shorts stay, on every tab, because the
     * owner asked for them back on the front page on 2026-09-20.
     */
    fun forTab(tabId: String, shelves: List<MovieBoxClient.Rail>): List<MovieBoxClient.Rail> =
        shelves
}
