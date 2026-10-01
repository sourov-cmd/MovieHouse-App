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

    /**
     * THE KIND THE FRONT PAGE TRIMS ON: SHORT DRAMAS, AND ONLY THOSE (measured 2026-09-20)
     * ===============================================================================
     * [SHORT_TYPES] carries two types because both route a tap to Clips. The front page must
     * NOT be trimmed on both of them, and that was measured rather than reasoned: on the live
     * front page the only type-9 shelf is `Netflix WWE Live & Replay` — a live/replay row
     * whose cards open a match, not a feed of short dramas. Trimming on type 9 threw it off
     * the page, which is the opposite of what the owner asked for: he named eight shelves to
     * KEEP, not a ninth to lose.
     *
     * So the trim is narrow on purpose. It only ever removes a shelf of short DRAMAS whose
     * name is not one of his eight. Every other shelf — live replays, films, series, their
     * hand-curated collections — keeps its exact position whether it is named or not.
     */
    private const val SHORT_DRAMA = 7

    /** True when this shelf is a shelf of shorts — and therefore opens Clips. */
    fun isShortShelf(subjectType: Int): Boolean = subjectType in SHORT_TYPES

    /**
     * WHETHER THIS ROW IS DRAWN AS A ROW OF SHORTS — ON HOME, ONLY IF HE NAMED IT
     * =============================================================================
     * THE OWNER, 2026-09-21: *“শর্ট ভিডিও এতো ব্র আপনাকে রাখতে বলেছি … আমি যেগুলো বলেছি সেগুলোর
     * বাইটেও রাখছেন কেনো?”* — he counted more rows of shorts on the front page than the eight
     * he listed, and the trim in 1.2.14 was indeed not the whole rule: it only DROPPED unnamed
     * short-drama shelves, while every other shelf of shorts was still DRAWN as a row of
     * shorts, because the two questions were asked separately — whether a tap opens Clips
     * ([SHORT_TYPES], which carries type 9 as well as 7 for the library's clip rows) and
     * whether the shelf was one of his eight (the trim, which only ever looked at type 7).
     *
     * Measured on the live front page the same day, that is one row: a live/replay collection
     * whose cards open a match. One row he did not name is still one row too many by his
     * instruction, and his rule is about the front page rather than about that row.
     *
     * So on the front page a row is drawn as a row of shorts ONLY when it is one by kind AND
     * he named it; every other row draws as the ordinary shelf of posters it always was. On
     * every other tab nothing changes: their own ShortTV tab is made of rows of shorts and
     * every one of them opens Clips, which is what that tab is for.
     */
    fun drawsAsClipsRow(tabId: String, title: String, subjectType: Int): Boolean =
        if (tabId == "home") isShortShelf(subjectType) && key(title) in HOME_KEEP
        else isShortShelf(subjectType)

    /**
     * The shelves a tab should draw. Kept as one place that decides, so the front page's
     * contents are never assembled anywhere else: shorts stay, on every tab, because the
     * owner asked for them back on the front page on 2026-09-20.
     */
    /**
     * THE SHORT SHELVES THE FRONT PAGE KEEPS (owner, 2026-09-20)
     * -----------------------------------------------------------------------------
     * *"remove long shorts; keep ONLY these 8 shelves: hot short tv, movies in minutes,
     * k-drama shorts, cricket viral shorts, hot movie roundup, shorts, Anime shorts,
     * late-night shorts"*.
     *
     * Matched on the NORMALISED title rather than on a hard-coded list of ids, because
     * their ids are rebuilt whenever they reshuffle a tab while a name survives the
     * reshuffle. The comparison is deliberately generous about punctuation and case
     * ("K-Drama Shorts" / "k drama shorts"), and it never *invents* a shelf: a shelf
     * this list does not name is dropped only when it is really a shelf of shorts.
     */
    private val HOME_KEEP: Set<String> = listOf(
        "hot short tv",
        "movies in minutes",
        "k drama shorts",
        "cricket viral shorts",
        "hot movie roundup",
        "shorts",
        "anime shorts",
        "late night shorts",
    ).map { key(it) }.toSet()

    /** Lower case, letters and digits only: "K-Drama Shorts" and "k drama shorts" agree. */
    private fun key(title: String): String =
        title.lowercase().filter { it.isLetterOrDigit() }

    /**
     * The shelves a tab should draw.
     *
     * On the front page the SHORT shelves are trimmed to [HOME_KEEP]; every other shelf is
     * left exactly where their tab page put it, so the page still mirrors their order
     * position for position. On every other tab nothing is filtered at all.
     *
     * A shelf that is not a shelf of shorts is never touched here, which is what keeps
     * "Movies in Minutes", "K-Drama Shorts" and "Hot Movie Roundup" on the page even
     * though this list names them: they carry posts, not type-7 subjects, so
     * [isShortShelf] is false for them and the trim does not reach them.
     */
    fun forTab(tabId: String, shelves: List<MovieBoxClient.Rail>): List<MovieBoxClient.Rail> {
        val kept = if (tabId != "home") shelves
        else shelves.filter { it.subjectType != SHORT_DRAMA || key(it.title) in HOME_KEEP }
        return if (tabId == "shorttv") groupMiniTv(kept) else kept
    }

    /** The one genre their Mini-TV rows carry on the ShortTV tab. */
    private const val MINI_TV = "MiniTV"

    /**
     * THE MINI TV ROWS SIT TOGETHER (owner, 2026-09-20)
     * -----------------------------------------------------------------------------
     * Their ShortTV tab carries a family of rows named "Mini TV in <language>" — Hindi,
     * Bengali, Tamil and more, one per audio edition. Their own server hands our client only
     * the ones it decides to (his phone shows "Mini TV in Bengali" where ours shows "Mini TV
     * in Hindi", same slot), so the missing editions are built by us from their own catalogue
     * (recipe rails with `genre: MiniTV`).
     *
     * Those extras would otherwise land at the bottom of the tab, away from their siblings.
     * This moves every Mini-TV rail so the family stays ONE block in their order, anchored
     * where their own first Mini-TV row already sits. Everything else keeps its exact
     * position, so the tab still mirrors theirs row for row.
     */
    private fun groupMiniTv(shelves: List<MovieBoxClient.Rail>): List<MovieBoxClient.Rail> {
        val anchor = shelves.indexOfLast { it.title.startsWith("Mini TV in") }
        if (anchor < 0) return shelves
        /*
         * THE FAMILY IS FOUND BY ITS NAME, NOT BY THE `MiniTV` GENRE (owner, 2026-09-21)
         * =================================================================================
         * Measured inside MovieBox's own API from this sandbox this morning: `genre: MiniTV`
         * is an ENGLISH shelf — 191 of 200 rows answered by it carry corner "English", and
         * "MiniTV" together with "Bengali dub" answers nothing at all. So the language rows
         * cannot be built on that genre any more (see the recipe's st-mini-* rails and
         * MiniTvLanguageRuleTest), and a grouping that keyed off it would silently stop
         * grouping them the moment that was fixed. The name is what these rows have always
         * shared in common, in their tab and in ours.
         */
        val family = shelves.filter {
            it.genre == MINI_TV || it.title.startsWith("Mini TV in") || it.id.startsWith("st-mini-")
        }
        if (family.isEmpty()) return shelves
        val rest = shelves.filter { it.genre != MINI_TV }
        // Their own rows for the family stay first, then ours; `rest`'s own order is intact.
        val at = rest.indexOfLast { it.title.startsWith("Mini TV in") }
        val head = rest.take(at + 1)
        val tail = rest.drop(at + 1)
        return head + family.filter { r -> rest.none { it.title == r.title } } + tail
    }
}
