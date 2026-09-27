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
     * THE RUNGS THE RUNNING COPY REALLY CARRIES.
     *
     * Two sources for the same fact, because either can be the one that is ready: the
     * stream's own Representations once its manifest is parsed, and the ladder the
     * catalogue published with the copy (`resolutions: "1080,720,480"`). The second is
     * why 720P was missing from a title the reference app lists as 480P/720P/1080P — only
     * the first number of that field used to survive the resolve (owner, 2026-09-26).
     */
    val ownLadder = (inStreamHeights + current?.rungs.orEmpty())
        .filter { it > 0 }.distinct().sortedDescending()
    for (h in ownLadder) {
        seen.add(h)
        rows.add(QualityMenuRow(rungLabel(h), h, inStream = true))
    }

    // Sibling files of the SAME subject, season, episode and language edition — one per
    // rung for the titles the library publishes as whole files instead of one ladder.
    val family = current?.id?.let { MovieBoxMobile.rungFamily(it) }
    val edition = current?.label?.trim()?.lowercase()
    if (family != null) {
        val siblings = sources.filter { s ->
            s.url.isNotBlank() && s.ok != false && MovieBoxMobile.rungFamily(s.id) == family &&
                s.label.trim().lowercase() == edition && (s.height ?: 0) > 0
        }
        for (s in siblings.sortedByDescending { it.height ?: 0 }) {
            for (h in (s.rungs.ifEmpty { listOfNotNull(s.height) })) {
                if (h <= 0 || !seen.add(h)) continue
                rows.add(QualityMenuRow(rungLabel(h), h, inStream = false, sourceUrl = s.url))
            }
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
