package dev.sourovstore.moviehouse.download

import dev.sourovstore.moviehouse.data.MovieBoxMobile

/**
 * A SEASON'S DOWNLOAD SHEET, LAID OUT FROM ONE READ (owner, 2026-09-22)
 * =============================================================================
 * *"আমাদের Download এর ওইখানে Moviebox এর মতো সঠিকগুলো নাই ... Download অপশনে চাপলে প্রচুর লোডিং নেয়
 * আর Moviebox এ কই লোডিং নেয়"*.
 *
 * The reference app's Download sheet is a resolution tab (480P / 1080P), a language dropdown, and
 * a list of the season's episodes each with its real size — all from ONE catalogue read, with no
 * per-server probing and so no loading. These pure functions turn the raw file list
 * ([MovieBoxMobile.downloadFilesOf], every episode × every rung with a real byte size) into that
 * layout. Kept out of the Composable so the exact shape can be measured against the reference in a
 * plain test, the way every other player rule here is.
 */

/** One episode's downloadable copy at one rung — a row in the sheet, and enough to start it. */
data class DownloadEntry(
    val se: Int,
    val ep: Int,
    val height: Int,
    val bytes: Long,
    val url: String,
    val codec: String,
    val vip: Boolean,
    val resourceId: String,
    val durationSec: Int = 0,
    val headers: Map<String, String> = emptyMap(),
)

/**
 * `57:22`, `1:04:11` — the row's duration exactly as MovieBox shows it, from the file's own
 * seconds. Null when the catalogue states no length, so the row shows only its size rather than a
 * made-up time (the owner's rule: nothing approximate).
 */
fun runtimeText(durationSec: Int): String? {
    if (durationSec <= 0) return null
    val h = durationSec / 3600
    val m = (durationSec % 3600) / 60
    val s = durationSec % 60
    return if (h > 0) String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
    else String.format(java.util.Locale.ROOT, "%d:%02d", m, s)
}

/**
 * A download row's size printed exactly as the reference app prints it: one decimal and no space,
 * MB up to a 1024-MiB step and GB above it — "149.3MB", "723.2MB", "2.3GB". Deliberately not the
 * rounded "149 MB" of [sizeText] used elsewhere, because the owner measured these figures to the
 * tenth ("149.3MB") and the row has to read the same, to the character.
 */
fun downloadSizeText(bytes: Long): String? {
    if (bytes <= 0) return null
    val mb = bytes / 1_048_576.0
    return if (mb >= 1024) String.format(java.util.Locale.ROOT, "%.1fGB", mb / 1024.0)
    else String.format(java.util.Locale.ROOT, "%.1fMB", mb)
}

/**
 * The resolution tabs this title offers, low to high — exactly the rungs the catalogue really
 * has (480P then 1080P on the owner's Neagley; a title that also carries 720 would show 720 too).
 * Never invented: a rung is a tab only when a real file declares it.
 */
fun downloadRungs(files: List<MovieBoxMobile.DownloadFile>): List<Int> =
    files.mapNotNull { it.height?.takeIf { h -> h > 0 } }
        .distinct()
        .sorted()

/**
 * The episodes available at one rung, one row per episode, in order. When a rung has more than one
 * file for the same episode (a repeat entry), the largest is taken — the full copy, not a partial.
 */
fun episodesAtRung(files: List<MovieBoxMobile.DownloadFile>, height: Int): List<DownloadEntry> =
    files.asSequence()
        .filter { it.height == height && it.url.isNotBlank() }
        .groupBy { it.se to it.ep }
        .map { (key, group) ->
            val best = group.maxByOrNull { it.bytes } ?: group.first()
            DownloadEntry(
                se = key.first,
                ep = key.second,
                height = height,
                bytes = best.bytes,
                url = best.url,
                codec = best.codec,
                vip = best.vip,
                resourceId = best.resourceId,
                durationSec = group.firstOrNull { it.durationSec > 0 }?.durationSec ?: 0,
                headers = best.headers,
            )
        }
        .sortedWith(compareBy({ it.se }, { it.ep }))
        .toList()

/** True when the files describe a single movie (one entry, no episode numbering) rather than a season. */
fun isMovieDownload(files: List<MovieBoxMobile.DownloadFile>): Boolean =
    files.isNotEmpty() && files.all { it.se <= 0 && it.ep <= 0 }

/**
 * The rung to open on. The reference app opens on the lowest (the free 480P), so a viewer sees a
 * ready list and a size they can save without unlocking; higher rungs are one tap away.
 */
fun defaultRung(rungs: List<Int>): Int? = rungs.firstOrNull()

// ---------------------------------------------------------------------------------------------
// A SERIES' SEASON, LAID OUT FROM MOVIEBOX'S OWN `season-info` (owner, 2026-09-22)
// ---------------------------------------------------------------------------------------------
// His video: the sheet said "No downloadable files are listed for this title right now." for every
// language of a series, because the only list it read (`subject-api/get`) carries a movie's files
// and not an episode's. `season-info` does answer for a series — measured through his own
// Bangladeshi line, 2026-09-22: Neagley se 1 = 8 episodes at 360/480/1080; Squid Game = 9, 7 and 6
// episodes across three seasons at the same three rungs. So the tabs and the rows come from that,
// instantly and with no probing, and each row's FILE is resolved when it is needed.
//
// A row with no file yet is not a lie and not a spinner: it shows the episode and its length, its
// size appears the moment the file answers, and a row MovieBox turns out to have no file for says
// so rather than starting a download that cannot finish.

/** The rungs one season really has, low to high — MovieBox's own `resolutions` for that season. */
fun seasonRungs(plans: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.SeasonPlan>, se: Int): List<Int> =
    plans.firstOrNull { it.se == se }?.rungs?.keys?.sorted().orEmpty()

/** Every season number MovieBox publishes for this subject, in order. */
fun seasonNumbers(plans: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.SeasonPlan>): List<Int> =
    plans.map { it.se }.sorted()

/**
 * The rows of one season at one rung: one per episode MovieBox says exists at that rung, in order,
 * carrying whatever is already known about the file (a size from the catalogue's own list, or
 * nothing yet).
 *
 * `files` is the subject-level list ([MovieBoxMobile.downloadFilesAll]) — for the titles that do
 * carry per-episode files it fills every row at once, exactly as before.
 */
fun seasonRows(
    plans: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.SeasonPlan>,
    files: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile>,
    se: Int,
    height: Int,
): List<DownloadEntry> {
    val plan = plans.firstOrNull { it.se == se } ?: return episodesAtRung(files, height)
    val count = plan.rungs[height] ?: plan.maxEp
    if (count <= 0) return episodesAtRung(files, height)
    val known = episodesAtRung(files, height).associateBy { it.ep }
    return (1..count).map { ep ->
        known[ep] ?: DownloadEntry(
            se = se, ep = ep, height = height, bytes = 0L, url = "",
            codec = "", vip = false, resourceId = "", durationSec = 0,
        )
    }
}

/**
 * The same rows with one episode's resolved file merged in — the url and the real byte size the
 * file itself answered with. Pure, so the merge is a checked rule rather than state juggling
 * inside a Composable.
 */
fun withResolved(rows: List<DownloadEntry>, resolved: DownloadEntry): List<DownloadEntry> =
    rows.map { r ->
        if (r.se == resolved.se && r.ep == resolved.ep && r.height == resolved.height) resolved else r
    }

/**
 * Which file of the ones an episode really has is the one for this rung: the exact rung, never a
 * near one. A rung the episode does not have returns null, and the row then says so — quietly
 * giving a viewer 480p after they tapped 1080P is the one thing the owner's rule forbids
 * ("যা ডাউনলোড দিচ্ছে ওই হিসেবে Download হচ্ছে কি না উল্টা-পাল্টা হবে নাকি").
 */
fun fileAtRung(
    files: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile>, height: Int,
): dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile? =
    files.filter { it.height == height && it.url.isNotBlank() }.maxByOrNull { it.bytes }

/** True when a row is ready to be taken: it names a real file. */
fun isReady(entry: DownloadEntry): Boolean = entry.url.isNotBlank()
