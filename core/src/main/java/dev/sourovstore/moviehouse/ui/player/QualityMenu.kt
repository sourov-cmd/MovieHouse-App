package dev.sourovstore.moviehouse.ui.player

import dev.sourovstore.moviehouse.data.MovieBoxMobile
import dev.sourovstore.moviehouse.data.PlaySource

/**
 * THE QUALITY MENU, BUILT THE WAY THE REFERENCE APP BUILDS ITS OWN
 * =============================================================================
 * THE OWNER, 2026-09-25: *“Moviebox এর কোয়ালিটি পরিবর্তন করা যায় কিন্তু আমাদের কোয়ালিটি পরিবর্তন
 * করা যায় না … Quality পরিবর্তনে Audio ইত্যাদি থেকে শুরু করে কোনোকিছুর উপরেই প্রভাব পরা চলবে না
 * শুধু ভিডিওর কোয়ালিটি বাদে … Moviebox যেভাবে করে সেভাবেই করতে হবে আনুমানিক নয়.”*
 *
 * What their menu really is, measured live on 2026-09-25 (`play-info/v2`, then the signed
 * folder itself):
 *
 *   - `displayResolutions: "480,720,1080"` — what they advertise for the title;
 *   - the signed DASH folder's `index.mpd` carries exactly those three as Representations
 *     of ONE adaptive stream (2542×1080 @2.2 Mbps, 1694×720 @877 kbps, 1130×480 @487 kbps)
 *     with the audio in a **separate** AdaptationSet (`lang="hin"`, mp4a 128 kbps);
 *   - some titles have no adaptive stream at all and instead publish one whole file per
 *     rung (`resourceDetectors[].resolutionList`: 480p 998 MB, 1080p 2.63 GB).
 *
 * That is why switching quality in their app touches nothing but the picture: for the first
 * kind, only the video track changes inside one stream — the audio track, the position, the
 * subtitles and the speed are not part of the switch at all. This menu is built the same
 * way, from both kinds at once:
 *
 *   - [QualityMenuRow.inStream] rows are Representations of the running stream. Choosing one
 *     is a track-selection cap and nothing reloads.
 *   - the rest are sibling files of the SAME subject, season and episode and the SAME
 *     language edition, one per rung. Choosing one moves the film to that file at the very
 *     second the viewer is on, and the audio language, subtitles and speed are re-applied by
 *     the player's own effects, exactly as an audio switch already does.
 *
 * Rows are labelled the way theirs are — `1080P`, `720P`, `480P`.
 */
data class QualityMenuRow(
    val label: String,
    val height: Int,
    /** True when this rung lives inside the running stream: switching costs nothing. */
    val inStream: Boolean,
    /** Set for a sibling file; the player moves to it keeping the position. */
    val sourceUrl: String = "",
    val selected: Boolean = false,
    /**
     * EVERY COPY THAT HAS THIS RUNG, BEST FIRST (owner, 2026-09-27)
     * -------------------------------------------------------------------------
     * The same fault the Audio sheet had: the row froze one url at the second the sheet
     * was built, so a rung meant one server for the whole playback even after a better
     * copy of the same rung answered. The row is a PICTURE SIZE; which copy delivers it
     * is decided when it is tapped, by [copyFromCandidates]. Empty for an in-stream rung,
     * which is a track-selection cap and moves nothing.
     */
    val candidates: List<String> = emptyList(),
)

/** The standard rungs a picture is published at. */
private val LADDER = intArrayOf(240, 360, 480, 576, 720, 1080, 1440, 2160)

/** Their wording: a capital P, no other decoration. */
fun rungLabel(height: Int): String = height.toString() + "P"

/**
 * WHY THE PILL SAID “816p” OVER A 1080P FILM (owner, 2026-09-25)
 * -----------------------------------------------------------------------------
 * His recording shows `816p` on a film MovieBox lists — and delivers — as 1080P. Both are
 * true: a 2.35:1 film at the 1080 rung is encoded 1920×816, because the black bars are not
 * in the file. The decoded height is therefore not the rung, and reporting it is reporting
 * the shape of the film rather than its quality.
 *
 * The rung is what a 16:9 frame of the same width would be, never smaller than the height
 * actually decoded, snapped onto the published ladder. 1920×816 → 1080, 1280×544 → 720,
 * 854×360 → 480, and an ordinary 16:9 1920×1080 stays 1080.
 */
fun snapToRung(width: Int, height: Int): Int {
    if (height <= 0) return 0
    // A portrait short is named by its width, the same side a landscape film is named by.
    val shortSide = if (width in 1 until height) width else height
    // A height that IS a published rung is that rung, whatever shape the frame is: their own
    // Representations are anamorphic — measured 2026-09-25, the 1080 rung of `Don't Be Shy` is
    // 2542×1080, not 1920×1080 — and widening the frame does not make it a better picture.
    LADDER.firstOrNull { kotlin.math.abs(it - shortSide) <= 8 }?.let { return it }
    val atLeast = LADDER.firstOrNull { it >= shortSide } ?: return height
    if (width <= 0 || width <= height) return atLeast
    // Wider than 16:9: the file keeps the rung's width and loses height to the bars, so the
    // rung is what a 16:9 frame of this width would be.
    val fromWidth = LADDER.firstOrNull { it >= Math.round(width * 9f / 16f) - 8 } ?: atLeast
    return maxOf(atLeast, fromWidth)
}

/**
 * The rung this playback really is.
 *
 * Inside an adaptive stream the picture on the screen is the rung, because the stream
 * carries one Representation per rung and the player is decoding one of them. A single
 * progressive file is the rung the library published it as, whatever shape it is — that is
 * the 1920×816 file MovieBox sells as 1080P.
 */
fun advertisedRung(sourceHeight: Int?, width: Int, height: Int, adaptive: Boolean): Int {
    val measured = snapToRung(width, height)
    val declared = sourceHeight ?: 0
    if (adaptive) return if (measured > 0) measured else declared
    return if (declared > 0) declared else measured
}

/**
 * The rows of the Quality sheet.
 *
 * @param inStreamHeights the Representations the running stream carries (from its own tracks)
 * @param sources         every server measured for this title
 * @param current         the file that is playing
 * @param cap             the viewer's explicit choice, 0 for Auto
 */
fun buildQualityMenu(
    inStreamHeights: List<Int>,
    sources: List<PlaySource>,
    current: PlaySource?,
    cap: Int,
    /** The rung the picture on screen really is, when it is known. Used only to mark a
     *  row when the viewer has made no explicit choice, so the mark is never a guess. */
    playingRung: Int = 0,
): List<QualityMenuRow> {
    val rows = ArrayList<QualityMenuRow>()
    val seen = HashSet<Int>()

    /*
     * THE RUNGS THE RUNNING COPY REALLY CARRIES — MEASURED, NOT DECLARED.
     * -----------------------------------------------------------------------------
     * Two facts were being added together as if they were one: the Representations the
     * stream's own manifest carries, and the ladder the catalogue DECLARED beside it
     * (`resolutions: "1080,720,480"`). They are not the same fact, and MovieBox does not
     * keep them in step.
     *
     * Measured 2026-09-27 over 100 titles, every signed manifest fetched and parsed
     * (`/work/temp/mb_format_survey.py`): the declared string disagreed with the real
     * Representations on 5 of the 94 manifests that answered — and in BOTH directions.
     *
     *   Deadpool        declared 720,480       real 480
     *   Pathaan         declared 1080,720,480  real 720,480
     *   Train to Busan  declared 480           real 720,480
     *   Jawan [Hindi]   declared 720,480       real 1080,720,480
     *   Naruto          declared 720,480       real 1080,720,480
     *
     * A declared rung the stream does not carry becomes a row that lights up when tapped
     * and changes nothing — the cap is applied, no such track exists, the picture stays
     * where it was. That is the owner's "Quality-তে 1080p দেখায় কিন্তু পর্দায় 480p" with a
     * second cause behind the one already fixed.
     *
     * So: once the stream's own tracks are known they ARE the in-stream ladder, full stop.
     * The declared list is used only while the manifest has not been parsed yet, so the
     * sheet is not empty for the first second — and a rung the manifest does not have but
     * a sibling file does still reaches the viewer, as a file row, further down.
     */
    val measured = inStreamHeights.filter { it > 0 }
    /** An adaptive copy carries its rungs inside it; a whole file IS one rung. */
    val currentIsAdaptive = current?.type?.lowercase() in setOf("dash", "hls", "m3u8", "mpd")
    val ownLadder = (if (measured.isNotEmpty()) measured
        else if (currentIsAdaptive) current?.rungs.orEmpty() else emptyList())
        .filter { it > 0 }.distinct().sortedDescending()
    for (h in ownLadder) {
        seen.add(h)
        rows.add(QualityMenuRow(rungLabel(h), h, inStream = true))
    }

    // Sibling files of the SAME subject, season, episode and language edition — one per
    // rung for the titles the library publishes as whole files instead of one ladder.
    val family = current?.id?.let { MovieBoxMobile.rungFamily(it) }
    /*
     * WHICH COPIES COUNT AS "THE SAME FILM IN ANOTHER SIZE" (owner, 2026-09-28)
     * -----------------------------------------------------------------------------
     * *“যখন MP4 এর সার্ভার দিয়ে ভিডিও চলে তখন দেখি Quality Section এ ওই ১ টাই কোয়ালিটি দেখায়
     * … কিন্তু DASH এর বেলায় আবার ঠিকই আছে”*.
     *
     * Two gates were closing on him at once, and both are here:
     *
     *  1. the family key is built from an ORIGIN id (`moviebox:<subject>:<se>:<ep>`), so for
     *     a copy the gateway resolved — id `cinemaos-mb2-7` — it is null, and the whole
     *     sibling block was skipped. The sheet could therefore never hold anything but the
     *     rungs inside the running stream, which for a single MP4 file is exactly one row.
     *  2. the edition was matched on the WHOLE label, and the gateway labels the copies of
     *     one language differently per resolver — `Alpha - Original`, `Beta - Original`,
     *     `Track11 - English`. Same language, different string, so every sibling was
     *     rejected even when the family key existed.
     *
     * Both are now asked the question that was meant: is this the same language? —
     * [editionLanguage], the same reading the Audio sheet uses. And the list being filtered
     * is already one resolve of one title, season and episode, so anything in it with the
     * same language IS this film in another size. The family key is still honoured when
     * both copies have one, so two origin editions can never be mixed.
     */
    val edition = editionLanguage(current?.label)
    val editionLabel = current?.label?.trim()?.lowercase()
    /*
     * THE SHEET'S FLOOR IS THE STREAM'S FLOOR — MEASURED, 2026-09-27
     * -----------------------------------------------------------------------------
     * Our sheet was offering `360P` on a film whose adaptive stream starts at 480, because
     * a 360 whole file exists beside it. The reference app never does, and this is not a
     * guess about them: over the 100 titles surveyed, 92 publish an adaptive ladder, all 92
     * floor at 480 — and **35 of those 92 have a 360 file too, yet not one of them offers
     * 360 in `displayResolutions`**. The one title in the sample with no adaptive stream at
     * all (`Hawa [Hindi]`) offers `360,480`, exactly its files.
     *
     * Their rule, reproduced on 88 of the 92 (the other 4 are the declared-vs-real
     * disagreement above): the rungs are the stream's Representations, plus whole files at
     * or above the stream's lowest rung. Below that floor the stream already adapts, so a
     * separate 360 file buys nothing and costs a reload.
     */
    /*
     * AND THE FLOOR IS AN ADAPTIVE STREAM'S FLOOR ONLY (owner, 2026-09-28)
     * -----------------------------------------------------------------------------
     * The rule above is true of a ladder: below its lowest Representation the stream
     * already adapts by itself, so a separate file buys nothing. It is nonsense for a
     * single file. A 1080p MP4 has exactly one rung, so `floor` became 1080 and every
     * smaller copy of the film was struck off the sheet — measured on the lab handset,
     * 2026-09-28: `menu.quality n=1 [1080P]` while 480p and 720p copies of the same
     * language sat in the same list. A file that cannot adapt is precisely when the
     * viewer needs the other files offered to them.
     *
     * AND NOT BEFORE THE LADDER IS KNOWN. A stream that has just been prepared has no
     * tracks yet, so `ownLadder` is whatever the catalogue DECLARED — for this title's DASH
     * folder a single "1080". Measured 2026-09-28 on the fixed build: one 91-millisecond
     * `menu.quality n=1` in the gap between `prepare` and the first `host.track`, with
     * `n=3` on either side of it. Nobody can see 91 ms, but a sheet that is briefly wrong
     * is a sheet that can be caught being wrong, so the floor waits for the measurement.
     */
    val floor = if (currentIsAdaptive && measured.isNotEmpty()) ownLadder.minOrNull() ?: 0 else 0
    val perRung = LinkedHashMap<Int, MutableList<PlaySource>>()
    run {
        val siblings = sources.filter { s ->
            val theirFamily = MovieBoxMobile.rungFamily(s.id)
            val sameFamily = family == null || theirFamily == null || theirFamily == family
            val theirEdition = editionLanguage(s.label)
            val sameEdition = when {
                edition != null && theirEdition != null -> theirEdition.equals(edition, true)
                // Neither label names a language: fall back to the label itself, which is
                // what this test used to be and is still right for a one-edition title.
                edition == null && theirEdition == null ->
                    editionLabel == null || s.label.trim().lowercase() == editionLabel
                else -> false
            }
            s.url.isNotBlank() && s.ok != false && sameFamily && sameEdition &&
                (s.height ?: 0) > 0 &&
                // An adaptive copy is not a sibling of itself: letting it in put its own
                // DECLARED ladder back on the sheet as file rows, which is the very thing
                // the measured ladder above replaces. A whole file, on the other hand, IS
                // one rung and belongs here — including the one that is playing.
                !(currentIsAdaptive && s.url == current?.url)
        }
        for (s in siblings.sortedByDescending { it.height ?: 0 }) {
            // A file stands for its own rung. `rungs` is a ladder, and only an adaptive
            // copy has one; a file that declares one is declaring the catalogue's list,
            // not its own contents.
            //
            // THE PLAYING COPY STANDS FOR THE RUNG IT REALLY IS (2026-11-06)
            // ---------------------------------------------------------------------------------
            // Measured live on the debug build: a copy the catalogue declares `1080p`
            // decoding at 850x480 (`host.track video 850x480`), offered by the origin
            // under two labels for one file. The menu believed the label, so beside
            // the true 480P row sat a phantom `1080P` row whose only candidate was
            // the copy already playing - and tapping it died inside
            // copyFromCandidates, which excludes the running url and found nothing
            // else: the owner's "quality change does nothing", with the pill left
            // telling the truth (480P) under a row that promised 1080P. A copy that
            // is playing has a measured rung, and that is the rung it stands for
            // here; its declared label is not allowed to invent a second row.
            val hs = if (s.url == current?.url && playingRung > 0) listOf(playingRung)
            else rungsOf(s)
            for (h in hs) {
                if (h <= 0 || h < floor) continue
                perRung.getOrPut(h) { ArrayList() }.add(s)
            }
        }
        /*
         * ONE ROW PER RUNG, AND EVERY COPY OF IT BEHIND THE ROW (owner, 2026-09-27)
         * -------------------------------------------------------------------------
         * *“শুধু Audio এর বিষয়েই ছিলো না বাকিগুলোর ক্ষেত্রেও প্রযোজ্য”* — so the rung is the
         * row, exactly as the language is the row in the Audio sheet, and the copies that
         * can deliver it are gathered behind it instead of one being frozen in.
         */
        for (h in perRung.keys.sortedDescending()) {
            if (!seen.add(h)) continue
            val ranked = rankCopies(perRung[h].orEmpty(), h)
            if (ranked.isEmpty()) continue
            rows.add(
                QualityMenuRow(
                    rungLabel(h), h, inStream = false,
                    sourceUrl = ranked.first().url,
                    candidates = ranked.map { it.url },
                )
            )
        }
    }

    /*
     * EXACTLY ONE ROW IS THE ONE ON — AND THERE IS NO “AUTO” (owner, 2026-09-26)
     * ---------------------------------------------------------------------------------
     * *“কোয়ালিটি সিলেক্ট করলে দেখতেছি একসাথে ২ টা কোয়ালিটি সিলেক্টও দেখাচ্ছে … আর Moviebox
     * এ তো Auto নামে কোনো কোয়ালিটি নাই দেখেন নিজেই”*.
     *
     * Both were true. The sheet drew an `Auto` row highlighted whenever no explicit choice
     * had been made, and a rung row highlighted because it was the file that was playing,
     * so two rows lit up at once. And their own sheet — measured off his recording of it —
     * is three rows, `480P / 720P / 1080P`, with one of them marked and no `Auto` anywhere.
     *
     * So the rung that IS playing is the rung that is marked, whether the viewer chose it
     * or the player did, and it is marked on exactly one row.
     */
    // Their own sheet reads 480P, 720P, 1080P from the top down — smallest first — and
    // ours read the other way round (measured off his recording of theirs, 2026-09-26).
    val ordered = rows.sortedBy { it.height }
    // With no explicit choice the marked row is the rung that is actually playing: the
    // measured rung of the picture when the player knows it, otherwise the rung the
    // catalogue published the running copy as. The smallest row is a last resort only —
    // marking it while a 1080P copy plays would be a guess, and a wrong one.
    val want = when {
        cap > 0 -> cap
        playingRung > 0 -> ordered.minByOrNull { kotlin.math.abs(it.height - playingRung) }?.height ?: 0
        (current?.height ?: 0) > 0 ->
            ordered.minByOrNull { kotlin.math.abs(it.height - (current?.height ?: 0)) }?.height ?: 0
        else -> ordered.lastOrNull()?.height ?: 0
    }
    val onIndex = ordered.indexOfFirst { it.height == want }.takeIf { it >= 0 } ?: 0
    return ordered.mapIndexed { i, r -> r.copy(selected = i == onIndex) }
}

/**
 * IS THIS COPY ONE ADAPTIVE STREAM, OR A SINGLE FILE?
 *
 * THE OWNER, 2026-09-27: *“এখানে আমাদের বড় পর্দায় যদি দেখায় 480p কিন্তু বড় পর্দা থেকে আমি
 * তখন যদি Quality Section এ যাই তাহলে আবার 1080p দেখায় এমন কেনো?”*
 *
 * Because the bar and the sheet were each deciding this for themselves, and on a borrowed
 * player they decided differently. The sheet was told `adaptive = qualities.isNotEmpty()`,
 * and on a player handed over from the watch page that list is empty, so the sheet fell back
 * to the rung the catalogue DECLARED — 1080P. The bar asked `rows.any { it.inStream }`,
 * which is true as soon as the catalogue's own ladder (`resolutions: "1080,720,480"`) is
 * known, so the bar reported the rung it MEASURED on screen — 480P, the rung an adaptive
 * stream opens on. Two names for one film, at the same second, both from the same data.
 *
 * There is one fact here and it is read in one place now: this predicate. Whatever it says,
 * the pill and the sheet are handed the SAME rung, computed once by the caller.
 */
fun adaptiveOf(inStreamHeights: List<Int>, current: PlaySource?): Boolean =
    (inStreamHeights + current?.rungs.orEmpty()).any { it > 0 }

/**
 * What the pill on the control bar says, from the rung the caller already computed.
 *
 * This is the form the player uses: the rung is worked out once, next to the sheet's rows,
 * and both are given that one number — so the bar and the sheet can never disagree again.
 */
fun qualityPillLabel(rows: List<QualityMenuRow>, cap: Int, playingRung: Int): String {
    if (cap > 0) return rungLabel(cap)
    if (playingRung > 0) return rungLabel(playingRung)
    // Never the word "Auto": their bar carries a rung or nothing at all.
    return (rows.firstOrNull { it.selected } ?: rows.lastOrNull())?.label ?: "Quality"
}

/**
 * The same label from the raw measurements, for callers that have no rung in hand.
 * It derives the rung with the SAME predicate the rows are built from.
 */
fun qualityPillLabel(
    rows: List<QualityMenuRow>,
    cap: Int,
    sourceHeight: Int?,
    width: Int,
    height: Int,
): String = qualityPillLabel(
    rows, cap,
    advertisedRung(sourceHeight, width, height, adaptive = rows.any { it.inStream }),
)
