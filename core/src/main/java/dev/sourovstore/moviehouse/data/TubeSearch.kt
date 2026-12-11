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
) {
    val isDefault: Boolean get() = this == DEFAULT

    /** How many narrowing choices stand, for the badge on the filter button. */
    val activeCount: Int
        get() = listOf(
            type != TubeSearchType.ALL,
            sort != TubeSearchSort.RELEVANCE,
            upload != TubeSearchUpload.ANY,
            duration != TubeSearchDuration.ANY,
        ).count { it } + features.size

    /**
     * The choices as YouTube can honour them: upload date, duration and
     * features narrow videos, so a channel or playlist search drops them
     * instead of sending a token that pretends otherwise. Live is a
     * feature flag on a video search in YouTube's model, not a type.
     */
    fun normalized(): TubeSearchFilters {
        val videoish = type != TubeSearchType.CHANNELS && type != TubeSearchType.PLAYLISTS
        return copy(
            upload = if (videoish) upload else TubeSearchUpload.ANY,
            duration = if (videoish) duration else TubeSearchDuration.ANY,
            features = if (videoish) features else emptySet(),
        )
    }

    /**
     * The `params` token for the search door, or null when nothing narrows
     * the search — an absent token is YouTube's unfiltered relevance.
     */
    fun params(): String? {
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
        val request = outer.bytes()
        if (request.isEmpty()) return null
        return URLEncoder.encode(MovieBoxMobile.B64.encode(request), "UTF-8")
    }

    companion object {
        val DEFAULT = TubeSearchFilters()

        private const val FIELD_SORT = 1
        private const val FIELD_FILTERS = 2
        private const val FIELD_UPLOAD = 1
        private const val FIELD_TYPE = 2
        private const val FIELD_DURATION = 3
    }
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

    fun remove(list: List<String>, query: String): List<String> =
        list.filterNot { it.equals(query, ignoreCase = true) }

    /** What the panel shows while typing: recents containing the words, newest first. */
    fun matching(list: List<String>, query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return list
        return list.filter { it.contains(q, ignoreCase = true) }
    }
}
