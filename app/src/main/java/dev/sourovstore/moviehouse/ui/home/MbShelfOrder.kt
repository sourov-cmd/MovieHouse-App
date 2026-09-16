package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxCards

/**
 * The order a curated shelf's own page is read in.
 * =============================================================================
 * The owner, 2026-09-16: their category pages carry a chip row — For You, Hottest, Latest,
 * Rating — and he wants every category page to have it, not only the ones built out of
 * their filter API.
 *
 * A curated shelf cannot ask them for an order. Measured 2026-09-16: their ranking endpoint
 * accepts `sort`, `genre`, `year` and `classify`, answers 200, and returns the identical
 * rows in the identical order for every one of them — the parameters are ignored. Building
 * the page out of their list endpoint instead would change what is IN the shelf, which is
 * not a sort, it is a different shelf.
 *
 * So the order is applied to the shelf's own titles, using only what those titles publish
 * about themselves:
 *
 *  - **For You** — their order, untouched. This is the default, exactly as it is theirs.
 *  - **Latest** — by the year on the row, newest first. Titles without a year keep their
 *    relative position at the end rather than being invented a date.
 *  - **Rating** — by the IMDb figure on the row, highest first; unrated titles last.
 *  - **A–Z** — by the plain title, so an edition suffix ("[Hindi]") does not decide it.
 *
 * "Hottest" is deliberately NOT offered: nothing on a row says how hot it is, and a chip
 * that claims an order it cannot honour would be a lie on screen. Their own default order
 * is their popularity order, which is what For You already is.
 *
 * Pure by design — covered by MbShelfOrderTest.
 */
internal object MbShelfOrder {

    const val DEFAULT = "foryou"
    val ALL = listOf(DEFAULT, "latest", "rating", "az")

    fun label(order: String): String = when (order) {
        "latest" -> "Latest"
        "rating" -> "Rating"
        "az" -> "A-Z"
        else -> "For You"
    }

    fun sortOf(cards: List<Card>, order: String): List<Card> = when (order) {
        "latest" -> cards.sortedByDescending { it.year?.toIntOrNull() ?: Int.MIN_VALUE }
        "rating" -> cards.sortedByDescending { it.score ?: -1.0 }
        "az" -> cards.sortedBy { MovieBoxCards.plainTitle(it.title).lowercase() }
        else -> cards
    }
}
