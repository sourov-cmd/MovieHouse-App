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
