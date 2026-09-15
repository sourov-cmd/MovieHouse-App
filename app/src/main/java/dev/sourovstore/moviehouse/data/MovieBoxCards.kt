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
        if (hit.restrictKid) return true
        // A certificate is deliberately NOT read here. "TV-MA", "R" and "A" mean an adult
        // audience, not pornography, and up to 1.1.8 they were treated as the same thing:
        // ordinary series carrying TV-MA were pushed into the 18+ category and stamped with
        // an 18+ badge, which the owner reported on 2026-09-12 (Operation Safed Sagar).
        // The certificate still decides [Card.mature], which is what Family Mode hides.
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
            mature = adult || Settings.isAdultCert(hit.contentRating),
            adult = adult,
            unrated = isUnrated(hit, fromAdultRail),
            source = "moviebox",
            mbId = hit.subjectId,
            mbPath = hit.detailPath,
            // Their badge when they publish one; the title's own "[Hindi]" tag when they
            // do not, so an edition is never drawn as if it were the plain original.
            corner = hit.corner ?: languageTag(hit.title)?.replaceFirstChar { it.uppercase() },
            mbGenres = hit.genres,
            mbCountry = hit.country,
            comingSoon = !hit.hasResource,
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
    ): List<Card> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<Card>()
        for (h in hits) {
            if (h.kind !in kinds) continue
            // An adult title never sits in an ordinary shelf — measured 2026-09-15: the
            // origin's own Indian Movies and Trending shelves carry pornography with
            // `restrictKid` set, and until now it was drawn there for everyone, only
            // blurred when Family Mode was on (the owner's report). This is routing, not
            // deletion: the adult rails ask with `fromAdultRail = true` and still get
            // every one of these rows, in the tab whose name says what it holds.
            if (!fromAdultRail && isAdult(h)) continue
            val key = norm(plainTitle(h.title))
            if (key.isEmpty()) continue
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
            if (languageTag(h.title) == null && key in have) continue
            if (!seen.add(editionKey(h.title) + "|" + (h.year ?: ""))) continue
            out.add(card(h, idFor(h.subjectId), fromAdultRail))
        }
        return out
    }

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

    /**
     * A heading fit for our UI out of one of the origin's own block titles: their curated
     * lists arrive with emoji in the names ("New Arrival[emoji]", "Most Popular[emoji]"),
     * and the owner's standing rule is that our UI carries none. Symbols go, the words
     * stay. Written on codepoints rather than a regex of escapes, so NoEmojiInUiTest can
     * keep scanning sources for emoji escapes without tripping over its own guard.
     */
    fun cleanLabel(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            val emoji = cp >= 0x1F000 || cp == 0xFE0F || cp == 0x20E3 ||
                Character.getType(cp) == Character.OTHER_SYMBOL.toInt()
            if (!emoji) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString().trim()
    }
}
