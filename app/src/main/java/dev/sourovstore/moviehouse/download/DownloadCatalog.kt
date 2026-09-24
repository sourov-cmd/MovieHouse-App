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
    /** `"mp4"` for a whole file, `"dash"` for one representation of a manifest. */
    val kind: String = "mp4",
)

/**
 * `57:22`, `01:01:37` — the row's duration exactly as the reference app shows it, from the file's
 * own seconds. Null when the catalogue states no length, so the row shows only its size rather than
 * a made-up time (the owner's rule: nothing approximate).
 *
 * The hour is zero-padded because that is what his Game of Thrones recording shows
 * (`167.2MB | 01:01:37`, measured off the frame on 2026-09-23); under an hour there is no hour
 * field at all (`149.3MB | 57:22` on Neagley). This file used to print `1:04:11`, which was nobody's
 * measurement.
 */
fun runtimeText(durationSec: Int): String? {
    if (durationSec <= 0) return null
    val h = durationSec / 3600
    val m = (durationSec % 3600) / 60
    val s = durationSec % 60
    return if (h > 0) String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", h, m, s)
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
                kind = best.kind,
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

/**
 * Every episode of one season, as the catalogue counts them — the list the sheet asks about.
 *
 * Deliberately not per rung: a season can publish eight episodes at 480 and six at 1080, and an
 * answer covers every rung at once, so asking per rung would ask twice for the same episode and
 * still miss the episodes only the other rung has (which is how the old sheet ended up with rows
 * it never filled).
 */
fun seasonEpisodeKeys(
    plans: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.SeasonPlan>, se: Int,
): List<Pair<Int, Int>> {
    val plan = plans.firstOrNull { it.se == se } ?: return emptyList()
    val count = maxOf(plan.maxEp, plan.rungs.values.maxOrNull() ?: 0)
    return (1..count).map { se to it }
}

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

/**
 * EVERY RUNG OF AN EPISODE IS KEPT, SO A TAB IS NEVER ASKED FOR TWICE (owner, 2026-09-23)
 * ---------------------------------------------------------------------------------------------
 * *"ধরেন আমি Neagley ডাউনলোডের ওইখানে 1080p তে সিলেক্ট করা আছে ওই সময় যদি আমি Audio পরিবর্তন করি
 * তাহলে ওইখানে আর কত ডিউরেশনের ভিডিও তা দেখায় না আবার অনেক সময় যদি আমি তারপরে আরেকটা অন্য
 * Resulation এ সিলেক্ট করে আবার সেটাতে যাই তখন আবার দেখায়"*.
 *
 * That flicker was a rung-shaped hole in the old sheet: every answer it kept was the ONE file it
 * had asked for at the rung that was selected, so changing the tab (or the language, which throws
 * the whole cache away) left the row with nothing to draw until a new ask came back. An episode's
 * answer now holds every rung the catalogue publishes ([MovieBoxMobile.episodeDownloadRungs]) and
 * the rows are built from it, purely — so a tab change is instant, an audio change costs one round
 * of asks and no row ever loses the numbers it had.
 *
 * [sizes] carries byte counts measured off the files themselves (`Content-Range`) for the entries
 * whose own answer publishes none, keyed by the file's identity, so a measured size survives a tab
 * change too.
 */
fun withAnswers(
    rows: List<DownloadEntry>,
    answers: Map<Pair<Int, Int>, List<dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile>>,
    height: Int,
    sizes: Map<String, Long> = emptyMap(),
): List<DownloadEntry> = rows.map { row ->
    val answer = answers[row.se to row.ep]
    val pick = answer?.let { fileAtRung(it, height) } ?: return@map row
    val measured = sizes[dev.sourovstore.moviehouse.data.MovieBoxMobile.fileIdentity(pick.url)] ?: 0L
    row.copy(
        height = height,
        bytes = if (pick.bytes > 0) pick.bytes else measured,
        url = pick.url,
        codec = pick.codec,
        vip = pick.vip,
        resourceId = pick.resourceId,
        durationSec = if (pick.durationSec > 0) pick.durationSec else row.durationSec,
        headers = pick.headers,
        kind = pick.kind,
    )
}

// ---------------------------------------------------------------------------------------------
// THE CATALOGUE'S OWN NUMBERS WIN OVER A MEASURED FILE (owner, 2026-09-24)
// ---------------------------------------------------------------------------------------------
// *"Neagley এর Hindi Dub এর 480p এর ... সাইজের সাথে কেনো যেনো মিল পেলাম না"* — and the reference
// app's number is not a mystery: it is the one the origin's own per-rung listing publishes
// (`subject-api/resource`, see [MovieBoxMobile.resourceCatalogue] for the measurement). A row therefore
// takes its size and its length from the catalogue whenever the catalogue states them, and falls
// back to the file's own/measured size only where it does not — so a rung whose file is a DASH
// representation (which can never state a size of its own) stops showing a length with no size.

/** The rungs the catalogue itself publishes for this edition, low to high — their tabs exactly. */
fun catalogueRungs(catalogue: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.CatalogueRung>): List<Int> =
    catalogue.map { it.height }.filter { it > 0 }.distinct().sorted()

/** The catalogue keyed the way the rows are: (season, episode) → rung → what it publishes. */
fun catalogueIndex(
    catalogue: List<dev.sourovstore.moviehouse.data.MovieBoxMobile.CatalogueRung>,
): Map<Pair<Int, Int>, Map<Int, dev.sourovstore.moviehouse.data.MovieBoxMobile.CatalogueRung>> =
    catalogue.groupBy { it.se to it.ep }
        .mapValues { (_, rungs) -> rungs.associateBy { it.height } }

/**
 * The same rows with the catalogue's published numbers on them. The file, its headers and its kind
 * are untouched: this only decides what the row SAYS, which is the thing that has to match.
 */
fun withCatalogue(
    rows: List<DownloadEntry>,
    catalogue: Map<Pair<Int, Int>, Map<Int, dev.sourovstore.moviehouse.data.MovieBoxMobile.CatalogueRung>>,
    height: Int,
): List<DownloadEntry> {
    if (catalogue.isEmpty()) return rows
    return rows.map { row ->
        val stated = catalogue[row.se to row.ep]?.get(height) ?: return@map row
        row.copy(
            bytes = if (stated.bytes > 0) stated.bytes else row.bytes,
            durationSec = if (stated.durationSec > 0) stated.durationSec else row.durationSec,
        )
    }
}

/**
 * True when the catalogue already states this row's size, so the file itself need not be measured.
 * One Range request per episode saved, and — more importantly — the measured number of a copy that
 * is not the listed one never reaches the row.
 */
fun catalogueStatesSize(
    catalogue: Map<Pair<Int, Int>, Map<Int, dev.sourovstore.moviehouse.data.MovieBoxMobile.CatalogueRung>>,
    se: Int,
    ep: Int,
    height: Int,
): Boolean = (catalogue[se to ep]?.get(height)?.bytes ?: 0L) > 0L

/**
 * Rows built from the per-episode answers alone, for the title whose subject-level list is empty.
 *
 * Measured 2026-09-23: a film's `subject-api/get` read can answer with nothing while the other door
 * holds 360p/480p/1080p for the very same film — and then the sheet had no rows at all and told the
 * viewer there was nothing to download. What a door really answered with is a row.
 */
fun rowsFromAnswers(
    answers: Map<Pair<Int, Int>, List<dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile>>,
    height: Int,
): List<DownloadEntry> = answers.entries.mapNotNull { (key, files) ->
    val f = fileAtRung(files, height) ?: return@mapNotNull null
    DownloadEntry(
        se = key.first, ep = key.second, height = height, bytes = f.bytes, url = f.url,
        codec = f.codec, vip = f.vip, resourceId = f.resourceId, durationSec = f.durationSec,
        headers = f.headers, kind = f.kind,
    )
}.sortedWith(compareBy({ it.se }, { it.ep }))

/**
 * The episodes whose answer has arrived and holds no copy at this rung — the only ones allowed to
 * say "Not available at 480P". An episode still being asked about says nothing at all, because
 * "not answered yet" and "they do not have it" are different facts (owner's rule: nothing
 * approximate).
 */
fun missingAt(
    rows: List<DownloadEntry>,
    answers: Map<Pair<Int, Int>, List<dev.sourovstore.moviehouse.data.MovieBoxMobile.DownloadFile>>,
    height: Int,
): Set<Pair<Int, Int>> = rows.mapNotNull { row ->
    val key = row.se to row.ep
    val answer = answers[key] ?: return@mapNotNull null
    if (fileAtRung(answer, height) == null && !isReady(row)) key else null
}.toSet()

// ---------------------------------------------------------------------------------------------
// THE ROW, THE SEASON PICKER AND THE LINE UNDER THE TITLE (owner, 2026-09-23)
// ---------------------------------------------------------------------------------------------
// Measured off his two reference recordings, frame by frame:
//
//   Neagley (one season)      rows read `E01`,      under them `149.3MB | 57:22`
//   Game of Thrones (eight)   rows read `S01 E01`,  under them `167.2MB | 01:01:37`,
//                             and the card carries a second pill, `Season 01 v`, whose sheet
//                             is titled `8 seasons` and lists `Season 01` … `Season 08`.
//
// So the season prefix is not decoration: it appears exactly when a title has more than one
// season, which is also exactly when the picker appears. Kept here, pure, so the strings in the
// sheet are the strings a test asserts.

/** `E01`, or `S01 E01` on a title that has more than one season — their row, to the character. */
fun rowTitle(se: Int, ep: Int, multiSeason: Boolean): String =
    if (multiSeason && se > 0) String.format(java.util.Locale.ROOT, "S%02d E%02d", se, ep)
    else String.format(java.util.Locale.ROOT, "E%02d", ep)

/** `Season 01` — the pill's label and the picker's rows. */
fun seasonLabel(se: Int): String = "Season " + se.toString().padStart(2, '0')

/** `1 season` / `8 seasons` — the picker's own title, the way they title it. */
fun seasonSheetTitle(count: Int): String = if (count == 1) "1 season" else "$count seasons"

/**
 * The line under a row's title: `149.3MB | 57:22`, their spacing exactly.
 *
 * Nothing is invented and nothing is filled in with a guess:
 *  - a size is the catalogue's own byte count (or the file's measured one), or it is absent;
 *  - a length is the file's own seconds, falling back to the episode's known runtime;
 *  - a rung the origin turns out to have no copy of at all says so, rather than showing a row
 *    that cannot be taken;
 *  - while the answer for a row is still on its way the line is EMPTY, because that is what the
 *    reference app shows for a row it has not filled in yet (his Malayalam clip: the list is
 *    blank for a moment and then every row has its size).
 */
fun rowLine(
    bytes: Long,
    durationSec: Int,
    fallbackDurationSec: Int,
    height: Int,
    unavailable: Boolean,
): String {
    if (unavailable) return "Not available at ${height}P"
    val size = downloadSizeText(bytes)
    val dur = runtimeText(durationSec) ?: runtimeText(fallbackDurationSec)
    return listOfNotNull(size, dur).joinToString(" | ")
}
