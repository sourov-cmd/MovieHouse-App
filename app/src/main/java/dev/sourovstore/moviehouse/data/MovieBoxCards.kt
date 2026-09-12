package dev.sourovstore.moviehouse.data

/**
 * MovieBox catalogue rows turned into the same [Card] the rest of the app draws.
 *
 * Two things live here and nowhere else, so search, home and the browse pages can never
 * disagree with one another:
 *
 *  1. the mapping from a MovieBox subject to a Card, including the local placeholder id
 *     (negative, so it can never be mistaken for a TMDB id and sent to /v1/title), and
 *  2. whether a MovieBox title counts as adult.
 *
 * On (2): the app is not allowed to judge by title text. What it may use is MovieBox's own
 * published record — `restrictKid`, `contentRating`, the genres they file the title under —
 * plus the row it was fetched from, because a title returned by their Erotic listing is
 * adult by their classification and not by our reading of its name. Anything still
 * unresolved is settled by the gateway's index, not here.
 */
object MovieBoxCards {

    /**
     * The genre names MovieBox itself uses for adult material, lower-cased. Measured from
     * their own listings on 2026-09-12: Erotic, Hot and Adult are real, filterable genres
     * and the titles they return are pornographic or near it. "Romance" is not on this
     * list and must not be — it covers ordinary films.
     */
    private val ADULT_GENRES = setOf("erotic", "hot", "adult", "porn", "softcore", "xxx")

    /** True when MovieBox's own record marks this title as adult. */
    fun isAdult(hit: MovieBoxClient.MbHit, fromAdultRail: Boolean = false): Boolean {
        if (fromAdultRail) return true
        if (hit.restrictKid) return true
        if (Settings.isAdultCert(hit.contentRating)) return true
        return hit.genres.any { it.trim().lowercase() in ADULT_GENRES }
    }

    /**
     * One MovieBox subject as a card.
     *
     * [id] must be a negative placeholder supplied by the caller: MovieBox ids are 19-digit
     * strings and TMDB ids are small integers, so the two can never share a namespace, and
     * a MovieBox card must never be looked up by id against TMDB routes.
     */
    fun card(hit: MovieBoxClient.MbHit, id: Int, fromAdultRail: Boolean = false): Card {
        val adult = isAdult(hit, fromAdultRail)
        return Card(
            id = id,
            type = hit.type,
            title = hit.title,
            year = hit.year,
            poster = hit.poster,
            posterHi = hit.poster,
            backdrop = hit.poster,
            score = hit.rating?.takeIf { it > 0 },
            overview = hit.overview,
            // Their own certificate when they publish one. Null stays null: an invented
            // rating badge is worse than no badge.
            cert = hit.contentRating?.takeIf { it.isNotBlank() },
            mature = adult || Settings.isAdultCert(hit.contentRating),
            adult = adult,
            source = "moviebox",
            mbId = hit.subjectId,
            mbPath = hit.detailPath,
            mbGenres = hit.genres,
            mbCountry = hit.country,
        )
    }

    /**
     * A whole row of hits as cards.
     *
     * [seed] is the first placeholder id to hand out and walks downwards. [have] holds
     * normalised titles the screen is already showing, so a MovieBox row appended under
     * TMDB results does not repeat what is already there; duplicates inside the row
     * itself are dropped on title+year, which is how MovieBox lists the same film twice
     * for two audio tracks.
     */
    fun cards(
        hits: List<MovieBoxClient.MbHit>,
        seed: Int,
        have: Set<String> = emptySet(),
        fromAdultRail: Boolean = false,
    ): List<Card> {
        var next = seed
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Card>()
        for (h in hits) {
            val key = norm(h.title)
            if (key.isEmpty() || key in have) continue
            if (!seen.add(key + "|" + (h.year ?: ""))) continue
            out.add(card(h, next--, fromAdultRail))
        }
        return out
    }

    /** Title comparison that ignores case, spacing and punctuation. */
    fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
}
