package dev.sourovstore.moviehouse.ui.home

import dev.sourovstore.moviehouse.data.MovieBoxClient

/**
 * WHAT BELONGS ON THE FRONT PAGE
 * =============================================================================
 * THE OWNER, 2026-09-18: *“আর আমার মনে হয় কি hot short tv, late-night shorts না রাখলেই মনে হয়
 * ভালো হয় বা এগুলোর ক্ষেত্রে বেকার Clips এ না দেখিয়ে আমাদের Long ভিডিওর ওই প্লেয়ারে দেখাচ্ছেন কেনো?”*
 * — and on 2026-09-17 he had already asked me to recommend, as a developer, whether they
 * should be on home at all.
 *
 * The answer both times is no, and for a reason that is about the page rather than about the
 * shelves: a short-drama shelf on home sends a viewer from a page of films into a swipe feed
 * of three-minute episodes, and the app already has a whole tab for that (Clips). Home keeps
 * films and series; shorts live where shorts live.
 *
 * `Late-night Shorts` is ours and was already `home:false` in the recipe. `Hot Short TV` is
 * not ours at all — it is one of THEIR live home shelves, mirrored by [MbHome], so it cannot
 * be switched off in our recipe's rail list. This rule is what keeps it off, and it is a rule
 * about the KIND of shelf, not a list of names: a name of theirs can change overnight (it
 * carries a flame glyph today), and the next short-drama shelf they promote is caught too.
 *
 * Nothing is hidden from the catalogue. The same titles stay in Clips, in search, and on the
 * shelf's own page when it is opened from anywhere else.
 */
object HomeShelves {

    /** Their short-drama type and their short-clip type: the two Clips owns. */
    private val SHORT_TYPES = setOf(7, 9)

    /** True when this shelf is a shelf of shorts and therefore not a front-page shelf. */
    fun isShortShelf(subjectType: Int): Boolean = subjectType in SHORT_TYPES

    /**
     * The shelves a tab should draw. Only the front page is filtered: on any other tab a
     * short-drama shelf is exactly what a viewer went looking for.
     */
    fun forTab(tabId: String, shelves: List<MovieBoxClient.Rail>): List<MovieBoxClient.Rail> =
        if (tabId != "home") shelves else shelves.filterNot { isShortShelf(it.subjectType) }
}
