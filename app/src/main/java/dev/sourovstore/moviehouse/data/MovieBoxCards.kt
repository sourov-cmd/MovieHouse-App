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

    /**
     * True when this title is adult.
     *
     * Order matters. Our own published index (see [MovieBoxAdult]) is asked first, in both
     * directions: it can mark a title MovieBox files as ordinary, and it can clear one their
     * Hot listing carried by mistake. Everything after it is MovieBox's own record — the row
     * the title was fetched from, `restrictKid`, their certificate, the genres they file it
     * under. The title text is never read.
     */
    fun isAdult(hit: MovieBoxClient.MbHit, fromAdultRail: Boolean = false): Boolean {
        if (MovieBoxAdult.marked(hit.subjectId)) return true
        if (MovieBoxAdult.cleared(hit.subjectId)) return false
        if (fromAdultRail) return true
        // `restrictKid` is deliberately NOT read here any more. Measured 2026-09-16: it
        // sits on plainly mainstream titles — Vinaya Vidheya Rama [Hindi] (Action/Drama)
        // carries restrictKid=1 while its own plain edition carries 0 — which is the same
        // shape of mistake as the TV-MA one below, and it was stamping 18+ badges on
        // ordinary dubbed films (the owner's report #10). It still decides [Card.mature],
        // which is what Family Mode hides. What replaces it: the gateway's published
        // index is built from MovieBox's own Midnight shelves and adult genre listings,
        // where the pornography actually lives, and a miss there is fixed in minutes by
        // editing the published list — no app release.
        //
        // A certificate is also NOT read here. "TV-MA", "R" and "A" mean an adult
        // audience, not pornography, and up to 1.1.8 they were treated as the same thing:
        // ordinary series carrying TV-MA were pushed into the 18+ category and stamped
        // with an 18+ badge, which the owner reported on 2026-09-12 (Operation Safed Sagar).
        return hit.genres.any { it.trim().lowercase() in ADULT_GENRES }
    }

    /**
     * True when no age rating for this title has been verified by anyone we trust: MovieBox
     * publishes no certificate for it and it is not in our own index either way. Family Mode
     * keeps these back — see [Card.unrated].
     */
    fun isUnrated(hit: MovieBoxClient.MbHit, fromAdultRail: Boolean = false): Boolean {
        if (fromAdultRail || isAdult(hit, false)) return false
        if (MovieBoxAdult.cleared(hit.subjectId)) return false
        // Their kids section is a rating in itself, published by them for that purpose.
        if (hit.subjectType == 5) return false
        return hit.contentRating.isNullOrBlank()
    }

    /**
     * The local id for a MovieBox subject: always negative, always the same for the same
     * subject, on every shelf and in every session.
     *
     * MovieBox ids are 19-digit strings and TMDB ids are small positive integers, so a
     * negative id can never be sent to a TMDB route by mistake. Until 1.1.8 this number
     * was derived from the shelf and page a card arrived on, which meant the same film had
     * a different id tomorrow and, worse, two films could share one — that is what made an
     * unwatched title open at another title's resume position. FNV-1a over the subject id
     * fixes both: one subject, one number, for good.
     */
    fun idFor(subjectId: String): Int {
        var h = -0x7ee3623b            // FNV-1a 32-bit offset basis
        for (c in subjectId) {
            h = h xor c.code
            h *= 16777619
        }
        val span = 2_145_000_000L
        return (-1_000_000L - (h.toLong() and 0xffffffffL) % span).toInt()
    }

    /**
     * One MovieBox subject as a card. Its id comes from [idFor], so it is stable.
     */
    fun card(hit: MovieBoxClient.MbHit, id: Int = idFor(hit.subjectId), fromAdultRail: Boolean = false): Card {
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
            mature = adult || hit.restrictKid || Settings.isAdultCert(hit.contentRating),
            adult = adult,
            unrated = isUnrated(hit, fromAdultRail),
            source = "moviebox",
            mbId = hit.subjectId,
            mbPath = hit.detailPath,
            mbGenres = hit.genres,
            mbCountry = hit.country,
            mbLang = hit.language,
            comingSoon = !hit.hasResource,
            corner = hit.corner,
            durationSeconds = hit.durationSeconds,
            blur = hit.blur,
        )
    }

    /**
     * A whole row of hits as cards.
     *
     * [have] holds normalised titles the screen is already showing, so MovieBox rows
     * appended under our own results never repeat what is already there — and because our
     * own row is the one that stays, a title we have keeps its TMDB record and its TMDB
     * genre. Duplicates inside the MovieBox page itself are dropped on title+year, which
     * is how MovieBox lists the same film twice for two audio tracks.
     */
    /** Films and series: what our own film and series pages are made of. */
    val FEATURES = setOf(MbIdentity.Kind.FILM, MbIdentity.Kind.SERIES)

    /**
     * Everything else the library carries: kept, never mixed in with the features.
     *
     * AUDIO (their audiobook and podcast section) and OTHER (a section number they have
     * not invented yet) are in here for one reason: the owner's rule is that nothing of
     * theirs is thrown away, and a row that belongs to neither group would be exactly
     * that. Films and series stay clean because these are a different group, not because
     * anything was filtered out.
     */
    val EXTRAS = setOf(
        MbIdentity.Kind.KIDS, MbIdentity.Kind.MUSIC,
        MbIdentity.Kind.SHORT_DRAMA, MbIdentity.Kind.CLIP,
        MbIdentity.Kind.AUDIO, MbIdentity.Kind.OTHER,
    )

    fun cards(
        hits: List<MovieBoxClient.MbHit>,
        have: Set<String> = emptySet(),
        fromAdultRail: Boolean = false,
        /**
         * Which kinds this screen is asking for. Nothing is ever thrown away — the rows
         * this page does not want belong to another page, and asking for [EXTRAS] returns
         * exactly those. Defaults to films and series so a film page stays a film page:
         * before this existed, sections 5, 7 and 9 arrived labelled "movie" and a cricket
         * highlight sat between two features.
         */
        kinds: Set<MbIdentity.Kind> = FEATURES,
        /**
         * One work, one card — the way MovieBox's own shelves do it.
         *
         * Measured 2026-09-16 on their live Latest feed: one page run carried Prince of
         * Mollywood six times — plain, [Hindi], [Tamil], [Malayalam], [Kannada], [Telugu] —
         * identical posters, and the card's truncated title makes them indistinguishable
         * on screen. MovieBox's own app shows that work once and puts the languages in the
         * player's Audio menu (its `dubs` field), so a browsing shelf folds editions here
         * and the Audio menu offers the switch. Search keeps this off: the owner's
         * rule of 2026-09-14 is that a typed language tag must find its edition. Off by
         * default so every existing caller keeps its measured behaviour; the browsing
         * shelves opt in where they call this.
         */
        collapseEditions: Boolean = false,
        /**
         * Search with the viewer's 18+ switch on may show adult titles; a browsing shelf
         * never mixes them in — they live in the adult tab (see below).
         */
        adultAllowed: Boolean = false,
        /**
         * THE EDITION A VIEWER CAN UNDERSTAND WINS THE SLOT (owner, 2026-09-18)
         * -------------------------------------------------------------------------
         * *"এখন আমাদের শর্টস মানে clip গুলো … যেনো সেই ভাষায় শোনায় কিন্তু আমাদেরতো অন্য ভাষায়
         * শোনাচ্ছে সবসময়"*.
         *
         * When editions are folded, the plain (original-language) card takes the slot — right
         * for a browsing shelf, where the work's own name is what a viewer looks for, and
         * wrong for Clips, where the point is to HEAR it. Their own feed on his phone plays
         * `Where is Home [Bengali]`, the Bengali dub of a Chinese short. So a caller may name
         * the language it wants, and an edition tagged with that language takes the slot
         * ahead of the plain one. "" (the default) keeps every existing caller exactly as it
         * was measured.
         */
        preferLanguage: String = "",
    ): List<Card> {
        val seen = mutableSetOf<String>()
        val seenIds = mutableSetOf<String>()
        val slot = mutableMapOf<String, Int>()
        val out = mutableListOf<Card>()
        for (h in hits) {
            if (h.kind !in kinds) continue
            val key = norm(plainTitle(h.title))
            if (key.isEmpty()) continue
            // Adult titles are routed, not shown here. MovieBox's raw feeds do carry them
            // between ordinary rows (measured 2026-09-16: a hentai series with
            // restrictKid=1 sat in the general Latest feed, Nurse Abi in ForYou), but
            // their app does not surface them on ordinary shelves and neither does this
            // one: an adult title's place is the adult tab, which asks for its rows with
            // [fromAdultRail]. Nothing is dropped from the catalogue — it is reachable
            // there, and in search once the viewer's own 18+ switch says so.
            if (isAdult(h, fromAdultRail) && !fromAdultRail && !adultAllowed) continue
            // The same subject twice in one answer is the feed repeating itself, never
            // two things to watch (measured 2026-09-16, one id twice in Latest movies).
            if (!seenIds.add(h.subjectId)) continue
            // A language edition is its own title, not a duplicate of ours.
            // ---------------------------------------------------------------------
            // This one line used to read `if (key in have) continue`, and because
            // plainTitle takes "[Hindi]" off but leaves "S8" on, it behaved in two
            // opposite ways that the owner caught on 2026-09-14 with two screenshots.
            // "Game of Thrones [Hindi] S8" reduced to "gameofthroness8", matched
            // nothing we already had, and appeared — every season of it. "The
            // Conjuring [Hindi]" reduced to "theconjuring", matched the TMDB film we
            // already show, and vanished: the viewer had to type the whole tag,
            // brackets and all, before their own language existed in our search.
            //
            // Our own record still wins for the *same* edition, which is what that
            // rule was for — a plain "The Conjuring" from the extra library stays
            // hidden behind our TMDB one. An edition carrying a language or a season
            // of its own is a different thing to watch and is kept.
            // Only a *language* edition is a different thing to watch. A season pack of a
            // show we already list is the same show, so "Game of Thrones S8" in English
            // still hides behind our own Game of Thrones rather than sitting beside it as
            // a second card with the same poster.
            if (collapseEditions) {
                // One slot per work-and-season. The first edition the feed ranked takes
                // the slot; the plain original replaces a tagged one when it turns up
                // later, because the plain card is the one whose title reads like the
                // work (the owner's rule #6, and what MovieBox's own shelf shows).
                if (key in have) continue
                val work = key + "|" + seasonOf(h.title)
                val at = slot[work]
                val want = preferLanguage.trim().lowercase()
                val mine = want.isNotEmpty() && languageTag(h.title) == want
                if (at != null) {
                    val heldIsMine = want.isNotEmpty() && languageTag(out[at].title) == want
                    val replace = when {
                        // The language the caller asked for beats everything, including plain.
                        mine && !heldIsMine -> true
                        // Otherwise the old rule: the plain card reads like the work.
                        !heldIsMine && languageTag(h.title) == null &&
                            languageTag(out[at].title) != null -> true
                        else -> false
                    }
                    if (replace) out[at] = card(h, idFor(h.subjectId), fromAdultRail)
                    continue
                }
                slot[work] = out.size
                out.add(card(h, idFor(h.subjectId), fromAdultRail))
            } else {
                if (languageTag(h.title) == null && key in have) continue
                if (!seen.add(editionKey(h.title) + "|" + (h.year ?: ""))) continue
                out.add(card(h, idFor(h.subjectId), fromAdultRail))
            }
        }
        return out
    }

    /** The season a pack names, for the slot key: "Wednesday S2" → "2", plain → "". */
    private fun seasonOf(title: String): String =
        Regex("\\bS(\\d+)\\b", RegexOption.IGNORE_CASE).find(title)?.groupValues?.get(1).orEmpty()

    /**
     * The language or format the extra library tags an edition with — "[Hindi]",
     * "[Bengali]", "[CAM]" — or null when the row is the plain original, which is the
     * edition our own catalogue already carries.
     */
    fun languageTag(title: String): String? {
        val tag = Regex("\\[([^\\]]+)\\]").find(title)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() }?.lowercase() ?: return null
        // A print-quality marker is not an edition. "Mandaadi[CAM]" is the same film as
        // "Mandaadi", filmed off a screen, so it stays behind our own record exactly as it
        // did before — and it is still reachable, because it remains one of that title's
        // servers. A language is a different thing to watch and is not folded away.
        return if (tag in FORMAT_TAGS) null else tag
    }

    /** Markers that describe the copy rather than the audience: never an edition. */
    private val FORMAT_TAGS = setOf("cam", "hdcam", "ts", "hdts", "tc", "hdtc", "hq", "sd", "hd")

    /** A key that separates editions of one work but still folds true duplicates together. */
    fun editionKey(title: String): String {
        val season = Regex("\\bS(\\d+)\\b", RegexOption.IGNORE_CASE)
            .find(title)?.groupValues?.get(1)?.let { "s$it" }.orEmpty()
        return norm(plainTitle(title)) + "|" + (languageTag(title) ?: "") + "|" + season
    }

    /**
     * A MovieBox title with their own tags taken off: "Mandaadi[CAM]",
     * "Obsession [Hindi]", "Wednesday S2" all carry markers that belong to the edition
     * rather than to the film, and nothing outside MovieBox knows them.
     */
    fun plainTitle(t: String): String =
        t.replace(Regex("\\[[^\\]]*\\]"), " ")
            .replace(Regex("\\((?i:cam|hdcam|hindi|tamil|telugu|bengali|bangla|dub|dubbed)\\)"), " ")
            // A trailing season marker belongs to the pack, not to the work: "Wednesday S2"
            // and "Game of Thrones S1 - S8" are the shows our catalogue already names
            // "Wednesday" and "Game of Thrones". Leaving it on was half of the search bug —
            // it made a season pack look like a title we did not have.
            .replace(Regex("\\s+(?i:s)\\d+(\\s*-\\s*(?i:s)?\\d+)?\\s*$"), " ")
            .replace(Regex("\\s+(?i:season)\\s+\\d+(\\s*-\\s*\\d+)?\\s*$"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** Title comparison that ignores case, spacing and punctuation. */
    fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }
}
