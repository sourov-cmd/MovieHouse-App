package dev.sourovstore.moviehouse.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/**
 * MH TUBE — SEARCH FILTERS, SUGGESTIONS AND RECENT SEARCHES
 * =============================================================================
 * (Queue step 5, search refinements — the last named gap on the search row
 * of the Flow parity checklist.)
 *
 * Filters ride in the `params` token YouTube's own search door reads. The
 * token is a small protobuf message; the field numbers below are YouTube's
 * (the same ones its filter dialog ships in the `sp` address parameter),
 * and the encoder here is our own — a varint writer and the app's existing
 * base64, nothing copied from Flow, whose code is GPL. Only relevance and
 * view-count sort are offered, because those are the two YouTube's dialog
 * itself offers; recency is an upload-date filter, not a sort.
 *
 * Suggestions come from YouTube's suggest host, which answers a bare JSON
 * array (historically JSONP-wrapped). Recent searches are local only —
 * MH Tube signs into no YouTube account — and the pure list rules live
 * here so they can be tested without Android.
 *
 * Watched/unwatched is local too: YouTube honours it only for a signed-in
 * account, so it never enters the `params` token. It filters the rows a
 * search already brought back against the viewer's local watch history
 * ([TubeSearchWatchFilter]), and the screen pages further when a page
 * filters down to almost nothing instead of calling that "no results".
 */

enum class TubeSearchType(val label: String, internal val code: Int?) {
    ALL("All", null),
    VIDEOS("Videos", 1),
    SHORTS("Shorts", 9),
    CHANNELS("Channels", 2),
    PLAYLISTS("Playlists", 3),
    MOVIES("Movies", 4),
    LIVE("Live", 1),
}

enum class TubeSearchSort(val label: String, internal val code: Int) {
    RELEVANCE("Relevance", 0),
    VIEW_COUNT("View count", 3),
}

enum class TubeSearchUpload(val label: String, internal val code: Int?) {
    ANY("Any time", null),
    LAST_HOUR("Last hour", 1),
    TODAY("Today", 2),
    THIS_WEEK("This week", 3),
    THIS_MONTH("This month", 4),
    THIS_YEAR("This year", 5),
}

enum class TubeSearchDuration(val label: String, internal val code: Int?) {
    ANY("Any length", null),
    UNDER_3("Under 3 minutes", 4),
    THREE_TO_20("3 to 20 minutes", 5),
    OVER_20("Over 20 minutes", 2),
}

/**
 * Whether a video is in the viewer's local watch history. Local only —
 * no code, because nothing here is sent to YouTube.
 */
enum class TubeSearchWatchState(val label: String) {
    ALL("All"),
    WATCHED("Watched"),
    UNWATCHED("Unwatched"),
}

/** Each feature is its own boolean field inside YouTube's filter message. */
enum class TubeSearchFeature(val label: String, internal val field: Int) {
    HD("HD", 4),
    SUBTITLES("Subtitles", 5),
    CREATIVE_COMMONS("Creative Commons", 6),
    THREE_D("3D", 7),
    LIVE("Live", 8),
    PURCHASED("Purchased", 9),
    FOUR_K("4K", 14),
    THREE_SIXTY("360", 15),
    LOCATION("Location", 23),
    HDR("HDR", 25),
    VR180("VR180", 26),
}

data class TubeSearchFilters(
    val type: TubeSearchType = TubeSearchType.ALL,
    val sort: TubeSearchSort = TubeSearchSort.RELEVANCE,
    val upload: TubeSearchUpload = TubeSearchUpload.ANY,
    val duration: TubeSearchDuration = TubeSearchDuration.ANY,
    val features: Set<TubeSearchFeature> = emptySet(),
    val watchState: TubeSearchWatchState = TubeSearchWatchState.ALL,
) {
    val isDefault: Boolean get() = this == DEFAULT

    /** How many narrowing choices stand, for the badge on the filter button. */
    val activeCount: Int
        get() = listOf(
            type != TubeSearchType.ALL,
            sort != TubeSearchSort.RELEVANCE,
            upload != TubeSearchUpload.ANY,
            duration != TubeSearchDuration.ANY,
            watchState != TubeSearchWatchState.ALL,
        ).count { it } + features.size

    /**
     * The choices as they can be honoured: upload date, duration and
     * features narrow videos, so a channel or playlist search drops them
     * instead of sending a token that pretends otherwise; watched state
     * is about videos too, so it drops the same way. Live is a feature
     * flag on a video search in YouTube's model, not a type.
     */
    fun normalized(): TubeSearchFilters {
        val videoish = type != TubeSearchType.CHANNELS && type != TubeSearchType.PLAYLISTS
        return copy(
            upload = if (videoish) upload else TubeSearchUpload.ANY,
            duration = if (videoish) duration else TubeSearchDuration.ANY,
            features = if (videoish) features else emptySet(),
            watchState = if (videoish) watchState else TubeSearchWatchState.ALL,
        )
    }

    /** The part YouTube itself narrows — everything except the local watch state. */
    fun serverPart(): TubeSearchFilters = copy(watchState = TubeSearchWatchState.ALL)

    /**
     * What this narrowing says under a recent-search row, in the filter
     * dialog's own order (Flow's history line): type first, then the
     * video-only choices a channel or playlist search never carries,
     * sort, and the features. Null when nothing narrows the search, so
     * an ordinary recent row stays one line.
     */
    fun summary(): String? {
        val f = normalized()
        val videoish = f.type != TubeSearchType.CHANNELS && f.type != TubeSearchType.PLAYLISTS
        val labels = buildList {
            if (f.type != TubeSearchType.ALL) add(f.type.label)
            if (videoish) {
                if (f.duration != TubeSearchDuration.ANY) add(f.duration.label)
                if (f.upload != TubeSearchUpload.ANY) add(f.upload.label)
                if (f.watchState != TubeSearchWatchState.ALL) add(f.watchState.label)
            }
            if (f.sort != TubeSearchSort.RELEVANCE) add(f.sort.label)
            f.features.sortedBy { it.field }.forEach { add(it.label) }
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(" \u00b7 ")
    }

    /** The choices as one stored line, so a recent search can run again under them. */
    fun encode(): String = listOf(
        type.name, sort.name, upload.name, duration.name, watchState.name,
        features.sortedBy { it.field }.joinToString(",") { it.name },
    ).joinToString("|")

    /**
     * The `params` token for the search door, or null when nothing narrows
     * the search — an absent token is YouTube's unfiltered relevance.
     * [exactQuery] searches the words as typed, with no spelling
     * correction (the "Search instead for" door); it rides beside any
     * filter in the same token, as YouTube's own answer carries it.
     */
    fun params(exactQuery: Boolean = false): String? {
        val f = normalized()
        val inner = TubeProtoWriter()
        f.upload.code?.let { inner.varintField(FIELD_UPLOAD, it) }
        f.type.code?.let { inner.varintField(FIELD_TYPE, it) }
        f.duration.code?.let { inner.varintField(FIELD_DURATION, it) }
        val flags = if (f.type == TubeSearchType.LIVE) f.features + TubeSearchFeature.LIVE else f.features
        flags.sortedBy { it.field }.forEach { inner.varintField(it.field, 1) }

        val outer = TubeProtoWriter()
        if (f.sort.code != 0) outer.varintField(FIELD_SORT, f.sort.code)
        val innerBytes = inner.bytes()
        if (innerBytes.isNotEmpty()) outer.bytesField(FIELD_FILTERS, innerBytes)
        if (exactQuery) {
            val options = TubeProtoWriter()
            options.varintField(FIELD_EXACT_QUERY, 1)
            outer.bytesField(FIELD_QUERY_OPTIONS, options.bytes())
        }
        val request = outer.bytes()
        if (request.isEmpty()) return null
        return URLEncoder.encode(MovieBoxMobile.B64.encode(request), "UTF-8")
    }

    companion object {
        val DEFAULT = TubeSearchFilters()

        /** A stored [encode] line back to choices; anything unreadable is no narrowing. */
        fun decode(stored: String?): TubeSearchFilters {
            val parts = stored?.split("|") ?: return DEFAULT
            if (parts.size != 6) return DEFAULT
            fun <T : Enum<T>> pick(values: Array<T>, name: String, fallback: T): T =
                values.firstOrNull { it.name == name } ?: fallback
            return TubeSearchFilters(
                type = pick(TubeSearchType.entries.toTypedArray(), parts[0], TubeSearchType.ALL),
                sort = pick(TubeSearchSort.entries.toTypedArray(), parts[1], TubeSearchSort.RELEVANCE),
                upload = pick(TubeSearchUpload.entries.toTypedArray(), parts[2], TubeSearchUpload.ANY),
                duration = pick(TubeSearchDuration.entries.toTypedArray(), parts[3], TubeSearchDuration.ANY),
                watchState = pick(
                    TubeSearchWatchState.entries.toTypedArray(), parts[4], TubeSearchWatchState.ALL,
                ),
                features = parts[5].split(",")
                    .mapNotNull { name -> TubeSearchFeature.entries.firstOrNull { it.name == name } }
                    .toSet(),
            ).normalized()
        }

        private const val FIELD_SORT = 1
        private const val FIELD_FILTERS = 2
        private const val FIELD_UPLOAD = 1
        private const val FIELD_TYPE = 2
        private const val FIELD_DURATION = 3

        // "Search instead for" in a corrected answer carries exactly
        // this: field 8 { 1: 1 } — the words as typed, uncorrected.
        private const val FIELD_QUERY_OPTIONS = 8
        private const val FIELD_EXACT_QUERY = 1
    }
}

/**
 * The watched/unwatched narrowing, applied locally to rows a search
 * already brought back. All keeps every row kind; Watched/Unwatched are
 * video-only views (a channel row is neither watched nor unwatched), the
 * same rule the Home chips use.
 */
object TubeSearchWatchFilter {

    /**
     * How many visible rows a filtered search aims for before it stops
     * paging on its own — roughly a screenful, so the viewer is not left
     * staring at one row with more pages behind it.
     */
    const val MIN_VISIBLE = 10

    /**
     * Pages one search may fetch on its own while filling. Bounded so a
     * history with almost no overlap cannot walk the whole result set
     * unasked; past the bound the screen offers Load more instead.
     */
    const val MAX_AUTO_PAGES = 5

    fun apply(
        items: List<TubeFeedItem>,
        state: TubeSearchWatchState,
        watchedIds: Set<String>,
    ): List<TubeFeedItem> = when (state) {
        TubeSearchWatchState.ALL -> items
        TubeSearchWatchState.WATCHED -> items.filterIsInstance<TubeFeedItem.Video>()
            .filter { it.video.videoId in watchedIds }
        TubeSearchWatchState.UNWATCHED -> items.filterIsInstance<TubeFeedItem.Video>()
            .filter { it.video.videoId !in watchedIds }
    }

    /**
     * Whether the screen should fetch another page on its own: the
     * filter is on, fewer than [MIN_VISIBLE] rows show, a next page
     * exists, and this search has not used up its automatic pages.
     */
    fun needsMore(
        state: TubeSearchWatchState,
        visibleCount: Int,
        hasContinuation: Boolean,
        autoPagesUsed: Int,
    ): Boolean = state != TubeSearchWatchState.ALL &&
        visibleCount < MIN_VISIBLE &&
        hasContinuation &&
        autoPagesUsed < MAX_AUTO_PAGES
}

/** The smallest protobuf writer the search token needs: varint and bytes fields. */
internal class TubeProtoWriter {
    private val out = mutableListOf<Byte>()

    fun varintField(field: Int, value: Int) {
        varint((field shl 3).toLong())
        varint(value.toLong())
    }

    fun bytesField(field: Int, bytes: ByteArray) {
        varint(((field shl 3) or 2).toLong())
        varint(bytes.size.toLong())
        bytes.forEach { out.add(it) }
    }

    fun bytes(): ByteArray = ByteArray(out.size) { out[it] }

    private fun varint(value: Long) {
        var v = value
        while (true) {
            val low = (v and 0x7f).toByte()
            v = v ushr 7
            if (v == 0L) {
                out.add(low)
                return
            }
            out.add((low.toInt() or 0x80).toByte())
        }
    }
}

/** One typeahead row; [description] is set when YouTube attaches an entity to it. */
data class TubeSuggestion(
    val text: String,
    val description: String? = null,
    val thumbnailUrl: String? = null,
)

object TubeSearchSuggestions {

    /**
     * The entity picture a suggestion row may draw, or null for the plain
     * search mark. Under Android's Data Saver the picture is dropped and
     * the words stand alone, as Flow (and YouTube) leave them; the
     * description line is text and stays either way.
     */
    fun pictureUrl(suggestion: TubeSuggestion, dataSaverOn: Boolean): String? =
        suggestion.thumbnailUrl?.takeIf { it.isNotBlank() && !dataSaverOn }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Reads the suggest host's answer: `[query, [[text, _, _, entity?], …]]`,
     * sometimes wrapped in a JSONP callback, so the payload is taken from
     * the first bracket to the last. Anything unreadable is no suggestions,
     * never an error — the next keystroke asks again.
     */
    fun parse(body: String): List<TubeSuggestion> {
        val start = body.indexOf('[')
        val end = body.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        val root = runCatching {
            json.parseToJsonElement(body.substring(start, end + 1))
        }.getOrNull() as? JsonArray ?: return emptyList()
        val rows = root.getOrNull(1) as? JsonArray ?: return emptyList()
        return rows.mapNotNull { row ->
            when (row) {
                is JsonPrimitive -> row.contentOrNull?.takeIf { it.isNotBlank() }
                    ?.let { TubeSuggestion(it) }
                is JsonArray -> {
                    val text = (row.getOrNull(0) as? JsonPrimitive)?.contentOrNull
                        ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val entity = row.firstNotNullOfOrNull { (it as? JsonObject)?.entity() }
                    TubeSuggestion(text, entity?.first, entity?.second)
                }
                else -> null
            }
        }.distinctBy { it.text.lowercase() }
    }

    /** The entity keys are two-letter codes: zaf description, zai thumbnail. */
    private fun JsonObject.entity(): Pair<String?, String?>? {
        val description = (this["zaf"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val thumb = (this["zai"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        if (description == null && thumb == null) return null
        return description to thumb
    }
}

/** The recent-search list rules, pure so the store and the tests share them. */
object TubeRecentSearches {
    const val CAP = 20

    /** Newest first; searching the same words again moves them to the front. */
    fun add(list: List<String>, query: String, cap: Int = CAP): List<String> {
        val q = query.trim()
        if (q.length < 2) return list
        return (listOf(q) + list.filterNot { it.equals(q, ignoreCase = true) }).take(cap)
    }

    /**
     * The sync merge, pure so the Sync codec's plan counts exactly what
     * the store would change: this device's searches and order stand,
     * the other device's new ones join after them in its order (no
     * searched-at time exists to interleave by), repeats judged
     * case-insensitively, a query too short to have been recorded
     * never arriving, capped like the store itself.
     */
    fun merge(current: List<String>, incoming: List<String>, cap: Int = CAP): List<String> {
        val merged = mutableListOf<String>()
        (current + incoming).forEach { raw ->
            val q = raw.trim()
            if (q.length >= 2 && merged.none { it.equals(q, ignoreCase = true) }) {
                merged += q
            }
        }
        return merged.take(cap)
    }

    fun remove(list: List<String>, query: String): List<String> =
        list.filterNot { it.equals(query, ignoreCase = true) }

    /** What the panel shows while typing: recents containing the words, newest first. */
    fun matching(list: List<String>, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return list
        return list.filter { it.contains(q, ignoreCase = true) }
    }

    /** Rows drawn under the header before Show all (Flow's count). */
    const val SHOWN = 8

    /** A submitted search at the front of the entries, latest words and filters winning. */
    fun addEntry(
        list: List<TubeRecentSearch>,
        entry: TubeRecentSearch,
        cap: Int = CAP,
    ): List<TubeRecentSearch> {
        val q = entry.query.trim()
        if (q.length < 2) return list
        return (listOf(entry.copy(query = q)) +
            list.filterNot { it.query.equals(q, ignoreCase = true) }).take(cap)
    }

    /**
     * The entries the panel starts from (Flow): every kept search while
     * nothing is typed; while typing, the matches with the ones the
     * typed words begin first, capped at [SHOWN] so suggestions keep
     * their room below.
     */
    fun recentOrMatching(
        list: List<TubeRecentSearch>,
        query: String,
    ): List<TubeRecentSearch> {
        val q = query.trim()
        if (q.isEmpty()) return list
        val matches = list.filter { it.query.contains(q, ignoreCase = true) }
        val (prefix, rest) = matches.partition { it.query.startsWith(q, ignoreCase = true) }
        return (prefix + rest).take(SHOWN)
    }

    /**
     * The typed prefix and the completion after it, for the row's
     * emphasis (Flow/YouTube: the part not yet typed stands semibold).
     * Null when the words do not begin the row — the whole row then
     * stands plain.
     */
    fun completion(text: String, query: String): Pair<String, String>? {
        val q = query.trim()
        if (q.isEmpty() || !text.startsWith(q, ignoreCase = true)) return null
        return text.substring(0, q.length) to text.substring(q.length)
    }
}

/**
 * One kept search: the words, whether they were spoken (the row then
 * carries a mic instead of the history mark, as Flow's does), and the
 * filters the search ran with — null on entries kept before filters
 * were stored, which run again under whatever filters stand.
 */
data class TubeRecentSearch(
    val query: String,
    val voice: Boolean = false,
    val filters: TubeSearchFilters? = null,
)
