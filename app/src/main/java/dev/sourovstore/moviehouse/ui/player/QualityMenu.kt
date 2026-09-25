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
): List<QualityMenuRow> {
    val rows = ArrayList<QualityMenuRow>()
    val seen = HashSet<Int>()
    for (h in inStreamHeights.filter { it > 0 }.distinct().sortedDescending()) {
        seen.add(h)
        rows.add(QualityMenuRow(rungLabel(h), h, inStream = true, selected = cap == h))
    }
    val family = current?.id?.let { MovieBoxMobile.rungFamily(it) }
    val edition = current?.label?.trim()?.lowercase()
    if (family != null) {
        val siblings = sources.filter { s ->
            s.url.isNotBlank() && s.ok != false && MovieBoxMobile.rungFamily(s.id) == family &&
                s.label.trim().lowercase() == edition && (s.height ?: 0) > 0
        }
        for (s in siblings.sortedByDescending { s -> s.height ?: 0 }) {
            val h = s.height ?: continue
            if (!seen.add(h)) continue
            rows.add(
                QualityMenuRow(
                    label = rungLabel(h),
                    height = h,
                    inStream = false,
                    sourceUrl = s.url,
                    selected = s.url == current.url && cap <= 0,
                )
            )
        }
    }
    return rows.sortedByDescending { it.height }
}

/**
 * What the pill on the control bar says. The rung, their way, and never the decoded height.
 */
fun qualityPillLabel(
    rows: List<QualityMenuRow>,
    cap: Int,
    sourceHeight: Int?,
    width: Int,
    height: Int,
): String {
    if (cap > 0) return rungLabel(cap)
    val now = advertisedRung(sourceHeight, width, height, adaptive = rows.any { it.inStream })
    if (now > 0) return rungLabel(now)
    return if (rows.isEmpty()) "Quality" else "Auto"
}
