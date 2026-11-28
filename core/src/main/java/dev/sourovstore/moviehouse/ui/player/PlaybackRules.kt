package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.Settings

// Moved verbatim from PlayerScreen.kt (2026-10-01): which copy to start on, the quality cap and
// the quality read-out are the same rules on the phone and on the TV, so they live in :core.

/** One picture quality the running stream genuinely carries. */
data class QualityOption(val height: Int, val label: String, val bitrate: Int)

/** True when what failed was a caption, not the video. */
fun isTextTrackProblem(error: PlaybackException): Boolean {
    if (error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED) return false
    var c: Throwable? = error.cause
    var depth = 0
    while (c != null && depth < 6) {
        val n = c.javaClass.simpleName
        val m = c.message.orEmpty()
        if (n.contains("SubtitleDecoder", true) || n.contains("Subrip", true) ||
            m.contains("vtt", true) || m.contains("subtitle", true) || m.contains("/subs/", true)
        ) return true
        c = c.cause
        depth += 1
    }
    return false
}

fun bestOf(list: List<PlaySource>): PlaySource? {
    val usable = list.filterNot { it.brokenUpstream }
    return usable.firstOrNull { it.proven }
        ?: usable.firstOrNull { it.ok == true }
        ?: usable.firstOrNull { it.ok == null }
}

/**
 * The same choice, but a title that names its language gets that language's copy.
 *
 * THE OWNER'S REPORT, 2026-09-17: *“কিছু কিছু ভিডিওতে ভিডিওর টাইটেলে যে Audio এর কথা বলা
 * হচ্ছে, ভিডিও চালু করলে সেই audio দিয়ে চালু হচ্ছে না, অন্য Audio দিয়ে চালু হচ্ছে”*.
 *
 * A resolve collects every language edition of a title at once (that is what fills the
 * Audio menu), and all of them are the same film, so any of them “works” — which meant
 * the `[Hindi]` card could open on the Telugu edition's file simply because that one
 * answered first. When the row names an edition, that edition's copies are tried first
 * and the others only if nothing of it plays at all; the pill then says what is really
 * playing, so the viewer is never told something untrue either way.
 */
/**
 * The language a row's own title names, if it names one: `Lenin [Hindi]` → Hindi.
 *
 * A title can carry more than one bracket (`Alpha [Hindi] [HD]`), so every bracket is read
 * and the first one that is a language wins — a print marker like `[HD]` is not an edition.
 */
fun editionOfTitle(title: String?): String? =
    Regex("\\[([^\\]]+)\\]").findAll(title.orEmpty())
        .mapNotNull { editionLanguage(it.groupValues[1].trim()) }
        .firstOrNull()

/**
 * THE NAME OVER THE PICTURE IS THE NAME OF WHAT IS PLAYING (2026-11-06)
 * -----------------------------------------------------------------------------
 * The full screen's header printed the title exactly as it was opened - for ever.
 * Switch the audio from Hindi to Tamil and the pill told the truth while the name
 * at the top still said whatever the row had said, or nothing about the edition at
 * all; the owner's report was that the big screen could not be trusted to say which
 * edition was on it. So the header is now built from the playing copy: the opened
 * title with its own language bracket taken off (a [HD] or [CAM] marker is part of
 * the name and stays), and the playing edition's bracket put on - unless what is
 * playing is the original, which wears no bracket, as the catalogue itself writes it.
 */
fun headerTitle(openedTitle: String, playingEdition: String?): String {
    var base = openedTitle.trim()
    val openedEdition = editionOfTitle(base)
    if (openedEdition != null) {
        val bracket = Regex("\\[([^\\]]+)\\]").findAll(base).firstOrNull {
            editionLanguage(it.groupValues[1].trim())?.equals(openedEdition, true) == true
        }
        if (bracket != null) {
            base = base.removeRange(bracket.range).replace(Regex("\\s+"), " ").trim()
        }
    }
    val ed = playingEdition?.trim().orEmpty()
    return if (ed.isEmpty() || ed.equals("Original", true)) base else "$base [$ed]"
}

/**
 * WHAT ELSE A LANGUAGE CHANGE IS ALLOWED TO CHANGE: NOTHING (owner, 2026-09-28)
 * -----------------------------------------------------------------------------
 * *“কখনো অটোমেটিক হোক বা ইউজার মেনুয়ালিই পরিবর্তন করুক যেকোনোকিছু(Quality,Audio ইত্যাদি) সেই
 * অনুযায়ীই চলবেতো বাকি সবকিছুই ঠিক রেখে নাকি আবার ওলট-পালট হবে আবার?”*
 *
 * A language edition is a different FILE, so a language change has to choose a copy — and
 * choosing it on playability alone is how a viewer watching 1080p asked for Hindi and was
 * given the 480p Hindi copy, with the picture quietly changed underneath the thing they
 * actually asked for. [wantRung] is the picture they are on: a copy that carries it is
 * taken first, and only when no copy of that language has it does the size move. The
 * position, the subtitles and the speed are re-applied by the screen's own effects, so the
 * language is the only thing that changes.
 */
fun bestOfEdition(
    list: List<PlaySource>,
    wantLanguage: String?,
    wantRung: Int = 0,
    openingEstimateBps: Long = 0,
    capRung: Int = 0,
): PlaySource? {
    val want = editionLanguage(wantLanguage)
    val pool = if (want == null || want.equals("Original", true)) list
    else list.filter { editionLanguage(it.label)?.equals(want, true) == true }
        .ifEmpty { list }
    if (wantRung > 0) {
        val sameRung = pool.filterNot { it.brokenUpstream }.filter { carriesRung(it, wantRung) }
        bestCopy(sameRung, wantRung)?.let { return it }
    }
    /*
     * THE SETTINGS CEILING REACHES THE COPY PICK (settings audit, 2026-11-29)
     * ----------------------------------------------------------------------------
     * "Streaming quality" and "Data saver" were enforced only as a track-selector
     * ceiling (PlayerScreen's effect, PlaybackHost.applyQualityCap). That governs a
     * ladder inside one stream — but a whole-file copy IS its rung: the pick below
     * chose by language and line speed alone, so a viewer on Low, or on Data saver
     * over mobile data, could be handed the 1080p file outright and the setting was
     * honoured everywhere except the one place it cost the most bytes. So when a
     * ceiling is in force and no explicit rung is being kept, the pick is made
     * inside the copies that can honour it: adaptive copies (the selector caps
     * them) and files at or under the ceiling. When nothing can honour it, the
     * smallest picture there is plays — the ceiling is bent as little as possible
     * and the film is never refused.
     */
    if (capRung > 0 && wantRung <= 0) {
        val within = pool.filter { s -> isAdaptive(s) || (rungsOf(s).maxOrNull() ?: 0) <= capRung }
        if (within.isNotEmpty()) {
            if (openingEstimateBps > 0) openingFile(within, openingEstimateBps)?.let { return it }
            return bestOf(within) ?: bestOf(pool) ?: bestOf(list)
        }
        pool.filterNot { it.brokenUpstream }
            .minByOrNull { rungsOf(it).maxOrNull() ?: Int.MAX_VALUE }
            ?.let { return it }
    }
    // An opening pick (no rung being kept) on a title that only exists as whole files:
    // the line decides which file, inside the same playability tier as ever. See below.
    if (openingEstimateBps > 0) {
        openingFile(pool, openingEstimateBps)?.let { return it }
    }
    return bestOf(pool) ?: bestOf(list)
}

/**
 * THE OPENING COPY OF A FILM THAT ONLY EXISTS AS FILES (2026-11-06)
 * -----------------------------------------------------------------------------
 * An adaptive copy reads the bandwidth meter's first guess and opens on a rung the
 * line can carry - a file cannot: the copy chosen IS the opening quality, and the
 * choice used to be rung-blind, so a 1 Mbit/s line could be handed the 1080 file and
 * the film "loaded" while its head crawled in. The owner's slow-start report named
 * exactly this shape.
 *
 * The steering is deliberately narrow. Playability still outranks size: only the
 * first non-empty tier of [bestOf]'s own order (proven, answered, untried) is
 * considered, and inside that tier the highest rung whose own bitrate - the file's
 * bytes over its seconds, never a guess from its label - fits three quarters of the
 * estimate (the same share the adaptive selector uses) opens the film. When nothing
 * fits, the tier's lightest file does; when no file in the tier states its size,
 * nothing is steered at all. An adaptive copy in the pool ends the question: it
 * adjusts itself from the same estimate.
 */
fun openingFile(pool: List<PlaySource>, estimateBps: Long): PlaySource? {
    if (estimateBps <= 0) return null
    val usable = pool.filterNot { it.brokenUpstream }
    if (usable.isEmpty() || usable.any { isAdaptive(it) }) return null
    val tier = listOf(
        usable.filter { it.proven },
        usable.filter { it.ok == true },
        usable.filter { it.ok == null },
    ).firstOrNull { it.isNotEmpty() } ?: return null
    fun bitrate(s: PlaySource): Long =
        if (s.bytes > 0 && s.seconds > 0) s.bytes * 8L / s.seconds else -1L
    val measured = tier.filter { bitrate(it) > 0 }
    if (measured.isEmpty()) return null
    val budget = estimateBps * 3 / 4
    return measured.filter { bitrate(it) <= budget }.maxByOrNull { it.height ?: 0 }
        ?: measured.minByOrNull { it.height ?: Int.MAX_VALUE }
}

/**
 * What the running stream really offers, read from its own tracks.
 *
 * THE OWNER, 2026-09-27: *“প্রথমে কোয়ালিটিতে ধরেন ছিলো না 816p … কিন্তু কয়েকবার কোয়ালিটি
 * পরিবর্তন করলে দেখি আবার এরকম 816p বা এরকম কিছু ভুলভাল কোয়ালিটিও দেখাচ্ছে কিন্তু Moviebox
 * এ তো এমন কোনোকিছু নেই”*.
 *
 * He is right, and the number was ours, not the library's. Measured on MovieBox's own
 * answer, 2026-09-27 (`play-info/v2` with a fresh device, then the signed DASH folder):
 *
 *   Fight Club   displayResolutions "480,720"        manifest heights 480
 *   Avatar TWOW  displayResolutions "480,720,1080"   manifest heights 1080, 720, 480
 *   Iron Man     displayResolutions "480,720,1080"   manifest heights 1080, 720, 480
 *   Goodfellas   displayResolutions "480,720"        manifest heights 720, 480
 *
 * Every rung they publish is a rung on the ladder. An 816 never appears anywhere in their
 * answer, because 816 is not a quality — it is the height of a 2.35:1 frame at the 1080
 * rung, where the black bars are not stored in the file. This read the decoded height
 * straight out of the Format, so a 1920×816 Representation became a row called “816P” and,
 * next to a true 1080 row, a second row for the same rung.
 *
 * The rung is now taken with [snapToRung] — the same function the pill has used since
 * 1.2.26 — so the sheet can only ever contain rungs the library really publishes, and one
 * row per rung. Bitrate is kept from the largest track of the rung, which is the one the
 * selector will choose for it.
 */
@androidx.annotation.OptIn(UnstableApi::class)
fun readQualities(tracks: Tracks): List<QualityOption> {
    val out = ArrayList<QualityOption>()
    for (group in tracks.groups) {
        if (group.type != C.TRACK_TYPE_VIDEO) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val f = group.getTrackFormat(i)
            if (f.height <= 0) continue
            val rung = snapToRung(f.width, f.height)
            if (rung <= 0) continue
            out.add(QualityOption(rung, rungLabel(rung), if (f.bitrate > 0) f.bitrate else 0))
        }
    }
    return out.groupBy { it.height }
        .map { (h, l) -> QualityOption(h, rungLabel(h), l.maxOf { it.bitrate }) }
        .sortedByDescending { it.height }
}

/**
 * What the button says, and it now says what is actually on the screen.
 *
 * THE OWNER'S REPORT, 2026-09-17: *“Quality System টা মনে হয় কাজই করে না আর যদি Video
 * Quality আলাদা হয় তারপরেও সবসময় শুধু 720p এই দেখায়”*. Both halves had the same cause.
 * The label used to be the CAP, and on Auto the cap was this phone's screen height — 720
 * on his CPH1937 — so every title, whatever it carried, was labelled “720p”, and it was
 * also really being limited to 720. The cap no longer comes from the screen (see
 * [settingsHeightCap]) and the label no longer comes from the cap: with no explicit
 * choice it reports [playingHeight], the height Media3 says it is decoding right now.
 */
fun qualityLabel(list: List<QualityOption>, cap: Int, playingHeight: Int = 0): String = when {
    cap > 0 -> cap.toString() + "p"
    // The number is the picture that is really on the screen this second, which is also how
    // the reference player words it (his screenshot of theirs: a plain 720P). What was wrong
    // was never the wording but the number: see the lifted viewport limit above.
    playingHeight > 0 -> playingHeight.toString() + "p"
    list.isEmpty() -> "Quality"
    else -> "Auto"
}

/** The ceiling the viewer set in Settings, honoured until they choose otherwise. */
/**
 * The picture cap in pixels of height, 0 meaning “no cap at all”.
 *
 * AUTO IS NOW THE PHONE'S OWN SCREEN (owner asked about battery, 2026-09-16)
 * -----------------------------------------------------------------------------
 * *“অ্যাপটা ব্যাবহার করলে খুব দ্রুতই ফোনের চার্জ খেয়ে ফেলতেছে নাকি এটা আমার ভুল ধারণা?”*
 *
 * It was not a wrong impression, and this was one honest cause: on “Auto” this returned 0,
 * which asked the track selector for the largest picture the file has. A 1080p handset was
 * being handed 4K where a title had it — four times the bytes over the radio, four times
 * the decode, and not one extra pixel a viewer can see, because the panel cannot draw them.
 *
 * So Auto now means “as good as this screen can actually show”: the smaller side of the
 * display in pixels (a 1080×2400 phone shows a landscape film 1080 tall), with a 720 floor
 * so a small or oddly-reported screen never drops a film below what it could play before.
 * Low/Medium/High stay exactly as they were — a viewer's explicit choice is never widened.
 */
fun settingsHeightCap(screenHeightPx: Int = 0): Int {
    val base = chosenHeightCap(screenHeightPx)
    // "Data saver" (Settings → Data): 480p at most while on mobile data (owner, 2026-09-29 —
    // the switch was there and did nothing). On Wi-Fi the viewer's own choice stands.
    return if (Settings.dataSaver && dev.sourovstore.moviehouse.data.Connectivity.metered && (base == 0 || base > 480)) 480 else base
}

private fun chosenHeightCap(screenHeightPx: Int): Int = when (Settings.streamQuality) {
    "Data saver", "Low" -> 480
    "Medium" -> 720
    "High" -> 1080
    // The battery-saving cap the note above describes. It is now a choice the viewer
    // makes on purpose (“Match my screen”), never the default: the owner's instruction of
    // 2026-09-17 is that a film opens at the best quality it has until someone says
    // otherwise. The old behaviour capped everybody's Auto — and ALSO caught the two
    // settings that mean the opposite (“Data saver” and “Highest available” both fell into
    // this branch), which is why “Highest available” on a 720p panel still gave 720p.
    "Match my screen" -> if (screenHeightPx > 0) screenHeightPx.coerceAtLeast(720) else 0
    // “Auto” and “Highest available”: no ceiling. Auto still adapts to the line, it just
    // is no longer forbidden to reach the top rung.
    else -> 0
}

/** The smaller side of this phone's display in pixels: what a landscape film is drawn into. */
fun screenPictureHeight(context: Context): Int = runCatching {
    val m = context.resources.displayMetrics
    minOf(m.widthPixels, m.heightPixels)
}.getOrDefault(0)

/** The audio language the app player should prefer; null when nothing should be forced. */
fun audioPreferenceCode(edition: String?, lastPicked: String, setting: String): String? =
    AudioLabels.code(edition) ?: lastPicked.ifBlank { null } ?: AudioLabels.code(setting)
