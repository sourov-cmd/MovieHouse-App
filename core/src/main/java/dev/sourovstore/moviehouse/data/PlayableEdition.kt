package dev.sourovstore.moviehouse.data

import java.util.Calendar

/*
 * =============================================================================
 * A TITLE WITH NO FILE MAY HAVE AN EDITION THAT PLAYS (owner, 2026-10-08)
 * =============================================================================
 * Measured on the live app 1.2.43: the search for "Pressure Cooker" put six rows with no
 * file above "Pressure Cooker [Bengali]", which plays; the first row's page said "Not
 * released yet — Expected 21 March 2026" seven months after that date, and eleven viewers
 * asked for a film the library already held. MovieBox's own detail answer for the fileless
 * row names the playable one in `dubs` (`627106050491275672`, "Bengali dub").
 *
 * This file is the pure part: which wording a fileless page gets, and which search hit
 * counts as "the same title, playable". Both are testable without a network.
 */
object PlayableEdition {

    /** What the panel says above the Request button. */
    enum class Wording { COMING_SOON, NOT_IN_LIBRARY }

    /**
     * "Coming soon" only while the published date is still ahead of today. A date that has
     * passed — or no date — means the title is out and the library simply has no file for
     * it; saying "not released yet" then is false and sends the viewer away.
     */
    fun wording(releaseDate: String?, today: Calendar = Calendar.getInstance()): Wording {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(releaseDate?.trim().orEmpty()) ?: return Wording.NOT_IN_LIBRARY
        val (y, mo, d) = m.groupValues.drop(1).map { it.toIntOrNull() ?: return Wording.NOT_IN_LIBRARY }
        if (mo !in 1..12 || d !in 1..31) return Wording.NOT_IN_LIBRARY
        val t = today.get(Calendar.YEAR) * 10_000 + (today.get(Calendar.MONTH) + 1) * 100 + today.get(Calendar.DAY_OF_MONTH)
        return if (y * 10_000 + mo * 100 + d > t) Wording.COMING_SOON else Wording.NOT_IN_LIBRARY
    }

    /**
     * Among search hits for the title, the ones that are this title in another edition and
     * hold a file. An edition MovieBox itself names in `dubs` ([dubIds]) comes first; after
     * that, a hit whose plain title (tags and season markers off) and year match. The
     * fileless subject itself ([subjectId]) is never a candidate.
     */
    fun candidates(
        subjectId: String,
        title: String,
        year: String?,
        dubIds: kotlin.collections.Collection<String>,
        hits: List<Card>,
    ): List<Card> {
        val base = MovieBoxCards.norm(MovieBoxCards.plainTitle(title))
        val named = hits.filter { it.mbId != null && it.mbId != subjectId && it.mbId in dubIds && !it.comingSoon }
        val alike = hits.filter { c ->
            c.mbId != null && c.mbId != subjectId && !c.comingSoon && c !in named &&
                MovieBoxCards.norm(MovieBoxCards.plainTitle(c.title)) == base &&
                (year.isNullOrBlank() || c.year.isNullOrBlank() || c.year == year)
        }
        return (named + alike).distinctBy { it.mbId }
    }
}
