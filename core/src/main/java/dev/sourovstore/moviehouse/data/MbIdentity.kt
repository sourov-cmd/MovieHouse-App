package dev.sourovstore.moviehouse.data

/**
 * Proof that a stream really belongs to the title that was asked for.
 *
 * The owner's rule, 2026-09-14: *"একটা টাইটেলে আরেকটা বা অনেক সোর্স থাকায় একটা টাইটেলের
 * ভিডিও বা ভুলভাল ভিডিও যেনো আরেকটাতে কখনোই ঢুকে না যায়"* — one title's video must never
 * be served under another title's name. Everything in this file exists to make that a
 * checkable fact rather than a hope.
 *
 * Three independent gates, each of which can only ever *reject*:
 *
 *  1. **Identity of the subject** ([accepts]). A MovieBox subject is only allowed to stand
 *     in for one of our titles when its name matches exactly, once both sides have had
 *     MovieBox's edition markers taken off. Up to 1.1.9 the test was
 *     `cn.contains(wn) && cn.length - wn.length <= 2`, which let "Up" claim "Ups",
 *     "Her" claim "Hero" and "IT" claim "IT 2" — a different film played under the
 *     opened one's poster, which is exactly the failure being closed here.
 *
 *  2. **Identity of the file** ([streamBelongs]). MovieBox names every signed folder
 *     `<subjectId><sep><se><sep><ep><sep>…`, measured live on 2026-09-14 across both
 *     separators they use:
 *
 *         9189042924825233480_1_4_1080_h265_267   (The Last of Us, season 1 episode 4)
 *         6130398871043850488-0-0-360-968         (The Conjuring, a film)
 *
 *     So the answer carries, in its own URL, which subject and which episode it is. If
 *     those three numbers are not the three that were asked for, the source is dropped
 *     rather than played. This is the gate that makes "episode 2 played episode 1" and
 *     "another film's video" impossible instead of unlikely.
 *
 *  3. **Length** ([durationOk]). Two different films do share a name, and when they do,
 *     the running time separates them: the 1942 Casablanca is 102 minutes, a 2016
 *     namesake is not. MovieBox publishes `durationSeconds` on the subject and
 *     `duration` on every stream, and TMDB publishes the runtime, so the two are
 *     compared before anything plays.
 *
 * The tolerances are deliberately wide. A gate that is too tight would drop real content,
 * and the owner's other standing rule is that nothing MovieBox has may be lost. These
 * reject the grossly wrong, not the merely imperfect.
 */
object MbIdentity {

    /** Title comparison that ignores case, spacing and punctuation. */
    fun norm(s: String?): String = (s ?: "").lowercase().filter { it.isLetterOrDigit() }

    /**
     * What a row from the origin library actually is.
     *
     * Their catalogue is not only films and series, and the owner's rule is that none of
     * it may be thrown away — *"Moviebox এর কোনোকিছুই বাদ দেওয়া যাবে না ... হার্ডকোড করে
     * কিছু বাদ দিয়ে দেওয়া যাবে না কখনোই"*. Up to 1.1.9 the app did both halves of the
     * wrong thing at once: it dropped section 6 outright, and it let sections 5, 7 and 9
     * through **labelled as films**, so a cricket highlight and a wrestling clip sat in
     * the search results between two feature films.
     *
     * Routing replaces both. Nothing is filtered; everything is told apart and sent where
     * it belongs. The numbers are theirs, surveyed live on 2026-09-14 across seventeen
     * searches and 361 rows:
     *
     *   1  film            101 rows   "The Conjuring", 6720 s
     *   2  series           61 rows   "Game of Thrones [Hindi] S8"
     *   5  kids and long clips 46 rows "Bengali Kids Cartoon Videos", genre Cartoon
     *   6  music            48 rows   "Game Of Thrones Soundtrack", genre POP
     *   7  short drama      11 rows   vertical serials, genre Modern Drama
     *   9  short clip       94 rows   sports and wrestling highlights, 50 s
     */
    enum class Kind { FILM, SERIES, KIDS, MUSIC, SHORT_DRAMA, CLIP, AUDIO, OTHER;
        /** True for the two kinds our film and series pages are made of. */
        val isFeature: Boolean get() = this == FILM || this == SERIES
    }

    /**
     * Which of their sections a subject came from.
     *
     * Section 4 was previously mapped to FILM, on the note that it was "their anime
     * section, which is feature length". It is not: it is **audiobooks and podcasts**.
     * Measured 2026-09-14 over 120 rows — the genres are Audible's ("Literature &
     * Fiction", "Business & Careers", "Children's Audiobooks", "Religion &
     * Spirituality"), the running times are five to twenty-seven hours, and every
     * stream comes back with `resolutions: "0"`, meaning no picture at all.
     *
     * That mattered more than a wrong label, because [isFilm] accepted 4 as a film, and
     * section 4 is full of titles that are also film names — "Unbroken", "Enemy at the
     * Gates", "Three Sisters", "Black Wolf". A ten-hour audiobook was therefore eligible
     * to answer for a two-hour film of the same name. Nothing was ever seen going wrong,
     * for one reason only: their search does not return section 4 at all, so the rows
     * never reached the matcher (checked against those five titles the same day). It
     * would have gone wrong the moment audiobooks were listed anywhere in the app, which
     * is exactly what "nothing of theirs is dropped" invites.
     */
    fun kindOf(subjectType: Int): Kind = when (subjectType) {
        1 -> Kind.FILM
        2 -> Kind.SERIES
        4 -> Kind.AUDIO            // audiobooks and podcasts: no picture, hours long
        5 -> Kind.KIDS
        6 -> Kind.MUSIC
        7 -> Kind.SHORT_DRAMA
        8, 9, 10 -> Kind.CLIP      // gaming, sport and cooking clips
        else -> Kind.OTHER
    }

    /**
     * A MovieBox title with the markers that belong to the *edition* removed, so what is
     * left is the name of the work: "The Conjuring [Hindi]" and "Game of Thrones S1 - S8"
     * both reduce to the title our catalogue knows.
     *
     * Only trailing season markers go. "Money Heist S2" is the same show as "Money Heist",
     * but "Formula 1: Drive to Survive" keeps its number because it is part of the name.
     */
    fun plainTitle(t: String?): String =
        (t ?: "")
            .replace(Regex("\\[[^\\]]*\\]"), " ")
            .replace(Regex("\\((?i:cam|hdcam|hindi|tamil|telugu|bengali|bangla|dub|dubbed)\\)"), " ")
            .replace(Regex("\\s+(?i:s)\\d+(\\s*-\\s*(?i:s)?\\d+)?\\s*$"), " ")
            .replace(Regex("\\s+(?i:season)\\s+\\d+(\\s*-\\s*\\d+)?\\s*$"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    /** The language MovieBox tags an edition with, or null when it tags none. */
    fun langTag(t: String?): String? =
        Regex("\\[([^\\]]+)\\]").find(t ?: "")?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** The season a MovieBox title names in its own text, if it names one. */
    fun seasonTag(t: String?): Int? =
        Regex("\\bS(\\d+)\\b", RegexOption.IGNORE_CASE).find(t ?: "")?.groupValues?.get(1)?.toIntOrNull()

    // ------------------------------------------------------------------ gate 1: the subject

    /** What we are looking for, as our own catalogue knows it. */
    data class Want(
        val title: String,
        val type: String,                   // "movie" or "tv"
        val year: String? = null,
        /** TMDB's original-language title, which is often what MovieBox files a film under. */
        val originalTitle: String? = null,
        /** TMDB runtime in minutes: a film's, or one episode's. Null when unknown. */
        val runtimeMin: Int? = null,
    )

    /** One MovieBox subject, as their search row describes it. */
    data class Candidate(
        val subjectId: String,
        val title: String,
        val subjectType: Int,
        val year: String? = null,
        val durationSec: Int = 0,
        /** Seasons this subject really carries; empty when MovieBox published none. */
        val seasons: Set<Int> = emptySet(),
        /** Alternative names MovieBox lists for the subject (`aka`), if any. */
        val aka: List<String> = emptyList(),
    )

    sealed class Verdict {
        object Accept : Verdict()
        data class Reject(val reason: String) : Verdict()
    }

    /** MovieBox's section numbers that carry a full-length work rather than a clip. */
    private fun isSeries(st: Int) = st == 2
    // Section 1 only. Section 4 is audiobooks — see [kindOf].
    private fun isFilm(st: Int) = st == 1

    /**
     * May this subject stand in for this title?
     *
     * Rejects are cheap: another edition of the same show is usually next in the list, and
     * a title with no MovieBox match still has every other source the app has always had.
     * A wrong accept is not cheap, so nothing here is decided on a resemblance.
     */
    fun accepts(want: Want, cand: Candidate, season: Int? = null): Verdict {
        // -- kind ---------------------------------------------------------------------
        // A film may never answer for a series and the other way round. This alone stops
        // "Game of Thrones" the documentary short answering for the show.
        if (want.type == "tv" && !isSeries(cand.subjectType)) return Verdict.Reject("not a series")
        if (want.type != "tv" && !isFilm(cand.subjectType)) return Verdict.Reject("not a film")

        // -- name ---------------------------------------------------------------------
        val wanted = setOfNotNull(
            norm(plainTitle(want.title)).takeIf { it.isNotEmpty() },
            norm(plainTitle(want.originalTitle)).takeIf { it.isNotEmpty() },
        )
        if (wanted.isEmpty()) return Verdict.Reject("no title to match")
        val names = (listOf(cand.title) + cand.aka)
            .map { norm(plainTitle(it)) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (names.none { it in wanted }) return Verdict.Reject("title differs")

        // -- the season has to be one this subject could hold ---------------------------
        // MovieBox splits one show across several subjects and they do not all carry all
        // seasons: "The Last of Us [Hindi]" (8442013311817990400) has no season 1 at all
        // while "The Last of Us [Hindi] S2" (9189042924825233480) has both. Measured
        // 2026-09-14. Asking the wrong one is how a series answered with nothing.
        //
        // But their season tag is a *pack* marker, not an exclusive one: "Game of Thrones
        // [Hindi] S8" carries seasons 1 through 8, verified the same day. So the highest
        // season a subject names is the only thing that can rule a request out — asking a
        // subject that stops at season 2 for season 5 is pointless, asking it for season 1
        // is correct and used to be refused.
        if (want.type == "tv" && season != null && cand.seasons.isNotEmpty()) {
            val top = cand.seasons.max()
            if (season > top) return Verdict.Reject("season $season above this subject's $top")
        }

        // -- year and length, which is what separates two films of one name -------------
        if (want.type != "tv") {
            val wy = want.year?.take(4)?.toIntOrNull()
            val cy = cand.year?.take(4)?.toIntOrNull()
            val yearFar = wy != null && cy != null && kotlin.math.abs(wy - cy) > 1
            val len = durationVerdict(want.runtimeMin, cand.durationSec)
            // A year that is far off is forgivable only when the running time says it is
            // the same film anyway — MovieBox dates Casablanca 1943-01-23 where TMDB says
            // 1942, and both are right about different releases of one picture.
            if (yearFar && len != Length.SAME) return Verdict.Reject("year $cy vs $wy")
            if (len == Length.DIFFERENT) return Verdict.Reject("runtime ${cand.durationSec}s vs ${want.runtimeMin}m")
        }
        return Verdict.Accept
    }

    // ------------------------------------------------------------------ gate 2: the file

    /** The subject and episode a signed folder names, read out of the folder itself. */
    data class FileId(val subjectId: String, val se: Int, val ep: Int)

    /**
     * What MovieBox's own signed folder says this file is.
     *
     * Both separators they use are accepted. Returns null when the name does not carry an
     * identity at all, which is not by itself a reason to reject — see [streamBelongs].
     */
    fun folderIdentity(folderOrUrl: String?): FileId? {
        if (folderOrUrl.isNullOrBlank()) return null
        val tail = folderOrUrl.trimEnd('/').substringAfterLast('/')
        val m = Regex("^(\\d{6,})[_-](\\d+)[_-](\\d+)(?:[_-]|$)").find(tail) ?: return null
        val se = m.groupValues[2].toIntOrNull() ?: return null
        val ep = m.groupValues[3].toIntOrNull() ?: return null
        return FileId(m.groupValues[1], se, ep)
    }

    /**
     * Does this signed folder hold the episode that was asked for?
     *
     * False only when the folder names a *different* subject or episode. A folder whose
     * name carries no identity is allowed through: MovieBox has more than one naming
     * scheme and refusing everything unrecognised would drop working video, which the
     * owner's other rule forbids. What this stops is the case that actually happened —
     * a different episode's or a different title's file arriving and being played.
     */
    fun streamBelongs(folderOrUrl: String?, subjectId: String, se: Int, ep: Int): Boolean {
        val id = folderIdentity(folderOrUrl) ?: return true
        if (id.subjectId != subjectId) return false
        // A film is 0/0 on their side; a series must match the episode exactly.
        if (se <= 0 && ep <= 0) return true
        return id.se == se && id.ep == ep
    }

    // ------------------------------------------------------------------ gate 3: length

    enum class Length { SAME, UNKNOWN, DIFFERENT }

    /**
     * Whether a running time confirms, denies, or says nothing about a match.
     *
     * Wide on purpose. Cuts, extended versions, dubbed prints and MovieBox's own rounding
     * all move a film by minutes, and an episode's TMDB runtime is frequently the season
     * average rather than that episode's. So DIFFERENT means *grossly* different — the
     * 22-minute clip offered for a two-hour film, or the feature offered for an episode.
     */
    fun durationVerdict(expectMin: Int?, actualSec: Int): Length {
        if (expectMin == null || expectMin <= 0 || actualSec <= 0) return Length.UNKNOWN
        val expect = expectMin * 60.0
        val diff = kotlin.math.abs(actualSec - expect)
        // Same when within a quarter of the expected length, or within ten minutes.
        if (diff <= maxOf(expect * 0.25, 600.0)) return Length.SAME
        // Different when it is off by more than half, and by more than fifteen minutes.
        if (diff > maxOf(expect * 0.5, 900.0)) return Length.DIFFERENT
        return Length.UNKNOWN
    }

    /** Convenience: true when a stream's own duration does not contradict what we expect. */
    fun durationOk(expectMin: Int?, actualSec: Int): Boolean =
        durationVerdict(expectMin, actualSec) != Length.DIFFERENT

    // ------------------------------------------------------------------ gate 4: is it there

    /**
     * Does this signed folder actually hold a film, or is it an empty shelf?
     *
     * They sign two kinds of folder and only one of them has anything in it:
     *
     *  - `/dash/<id>_<se>_<ep>_<height>_<codec>_<n>/` — real. `index.mpd` answers 200.
     *    36 of 36 streams across twelve popular titles on 2026-09-14, films and episodes
     *    alike, every one playable.
     *  - `/hls/<id>-<se>-<ep>-<height>-<n>/` — empty. `index.mpd`, `index.m3u8`,
     *    `master.m3u8`, `playlist.m3u8`, `init.mp4` and nine other names all answer 404,
     *    while the folder itself answers 200. The signature is valid; there is simply no
     *    file behind it. The Conjuring (2013) is one of these.
     *
     * So an `/hls/` row is a title they list and cannot play. We used to build a source
     * from it anyway and hand it to the player, which then had to fail over — and because
     * these sources are marked `edgeBlind`, nothing had measured them, so a dead one could
     * be raced ahead of a working server. That is the owner's "many episodes do not play":
     * not a missing feature, an empty shelf offered as if it were full.
     *
     * Dropping it costs nothing. Every one of those titles keeps the servers the app has
     * always had, and the viewer gets the one that works instead of a spinner first.
     */
    fun folderPlayable(folderOrUrl: String?): Boolean {
        val f = folderOrUrl ?: return false
        return f.contains("/dash/")
    }
}
