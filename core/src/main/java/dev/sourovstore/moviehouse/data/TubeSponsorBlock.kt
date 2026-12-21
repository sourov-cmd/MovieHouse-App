package dev.sourovstore.moviehouse.data

import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** One SponsorBlock segment of a video, times in seconds. */
data class TubeSponsorSegment(
    val category: String,
    val startSeconds: Float,
    val endSeconds: Float,
    val uuid: String,
    val actionType: String,
) {
    val isRange: Boolean get() = endSeconds > startSeconds
}

/**
 * SponsorBlock, as Flow wires it, in our own code: only a short
 * prefix of the video id's SHA-256 hash is sent, so the server
 * cannot tell which video is playing; the match is picked here.
 * Every category Flow handles is asked for, with every action
 * type (skip, mute, whole-video labels, highlights).
 */
object TubeSponsorBlock {

    val categories = listOf(
        "sponsor", "intro", "outro", "selfpromo", "interaction",
        "poi_highlight", "music_offtopic", "filler", "preview",
        "hook", "exclusive_access",
    )

    private val actionTypes = listOf("skip", "mute", "full", "poi")

    /**
     * The categories the submit dialog offers (Flow's): a highlight
     * is a single point and exclusive access a whole-video label,
     * so neither can be sent as a time range.
     */
    val submittable: List<String> =
        categories - "poi_highlight" - "exclusive_access"

    /**
     * A typed timestamp in seconds: H:MM:SS, M:SS or bare seconds,
     * fractions kept (Flow's submit fields). A field that is not a
     * number rejects the whole timestamp.
     */
    fun parseTimestampSeconds(text: String): Float? {
        val fields = text.trim().split(':').map {
            it.trim().toDoubleOrNull() ?: return null
        }
        val seconds = when (fields.size) {
            1 -> fields[0]
            2 -> fields[0] * 60 + fields[1]
            3 -> fields[0] * 3600 + fields[1] * 60 + fields[2]
            else -> return null
        }
        if (seconds < 0) return null
        return seconds.toFloat()
    }

    /** A position as the submit dialog's end field stands it:
     * minutes padded, hours only when they stand (Flow's). */
    fun formatTimestamp(positionMs: Long): String {
        val total = (positionMs / 1000L).coerceAtLeast(0L)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val secs = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, secs)
        } else {
            "%02d:%02d".format(minutes, secs)
        }
    }

    /**
     * Flow's standing actions: filler, previews, hooks and
     * highlights only show on the seek bar; the rest skip by
     * themselves. A segment sent as a mute is muted where its
     * category would skip, so speech around it is not cut.
     */
    /** What a category can be told to do, in Flow's settings order. */
    val actions = listOf(
        "skip", "skip_once", "skip_button", "notify", "mute",
        "seek_bar", "disabled",
    )

    /** A highlight is a point, so it cannot be skipped or muted. */
    fun actionsFor(category: String): List<String> =
        if (category == "poi_highlight") {
            listOf("seek_bar", "skip_button", "disabled")
        } else {
            actions
        }

    fun defaultAction(category: String): String =
        if (category in setOf(
                "filler", "preview", "hook", "poi_highlight",
            )
        ) {
            "seek_bar"
        } else {
            "skip"
        }

    /**
     * The action standing for [segment]: the viewer's pick for its
     * category, else the default. A segment sent as a mute is muted
     * where its category would skip, so speech around it is not cut.
     */
    fun actionFor(
        segment: TubeSponsorSegment,
        picks: Map<String, String>,
    ): String {
        val action = picks[segment.category]
            ?.takeIf { it in actionsFor(segment.category) }
            ?: defaultAction(segment.category)
        return if (segment.actionType == "mute" &&
            (action == "skip" || action == "skip_once")
        ) {
            "mute"
        } else {
            action
        }
    }

    fun skipsAutomatically(
        segment: TubeSponsorSegment,
        picks: Map<String, String>,
        skippedOnce: Set<String>,
    ): Boolean = segment.isRange && when (actionFor(segment, picks)) {
        "skip" -> true
        "skip_once" -> segment.uuid !in skippedOnce
        else -> false
    }

    fun mutes(
        segment: TubeSponsorSegment,
        picks: Map<String, String>,
    ): Boolean =
        segment.isRange && actionFor(segment, picks) == "mute"

    fun notifies(
        segment: TubeSponsorSegment,
        picks: Map<String, String>,
    ): Boolean =
        segment.isRange && actionFor(segment, picks) == "notify"

    /** Disabled categories stand nowhere: not on the line, no button. */
    fun visible(
        segment: TubeSponsorSegment,
        picks: Map<String, String>,
    ): Boolean = actionFor(segment, picks) != "disabled"

    /**
     * The segment the manual Skip button stands for at [atSeconds],
     * or null: a button/notify/mute segment the playhead is inside,
     * a skip-once segment already skipped once and gone back into,
     * or a highlight offered in the first ten seconds of content
     * (past any opening segments skipped by themselves).
     */
    fun manualSegment(
        segments: List<TubeSponsorSegment>,
        atSeconds: Float,
        picks: Map<String, String>,
        skippedOnce: Set<String>,
        manualDone: Set<String>,
    ): TubeSponsorSegment? {
        if (segments.any {
                skipsAutomatically(it, picks, skippedOnce) &&
                    atSeconds >= it.startSeconds &&
                    atSeconds < it.endSeconds
            }
        ) {
            return null
        }
        var contentStart = 0f
        for (seg in segments.filter { it.isRange }
            .sortedBy { it.startSeconds }) {
            if (skipsAutomatically(seg, picks, skippedOnce) &&
                seg.startSeconds <= contentStart + 1f &&
                seg.endSeconds > contentStart
            ) {
                contentStart = seg.endSeconds
            }
        }
        return segments.firstOrNull { seg ->
            if (seg.uuid in manualDone) return@firstOrNull false
            val action = actionFor(seg, picks)
            val button = when (action) {
                "skip_button", "notify", "mute" -> true
                "skip_once" -> seg.uuid in skippedOnce
                else -> false
            }
            if (!button) return@firstOrNull false
            if (seg.isRange) {
                atSeconds >= seg.startSeconds &&
                    atSeconds < seg.endSeconds
            } else {
                atSeconds < minOf(
                    contentStart + 10f, seg.startSeconds,
                )
            }
        }
    }

    /**
     * The standing seek-bar colour of a category, as an ARGB int,
     * until the viewer picks their own (Flow's palette; a category
     * with no colour of its own stands sponsor green).
     */
    fun defaultColorArgb(category: String): Int = when (category) {
        "selfpromo" -> 0xFFFFFF00.toInt()
        "interaction" -> 0xFFFF00FF.toInt()
        "intro", "outro" -> 0xFF00FFFF.toInt()
        "music_offtopic" -> 0xFFFF8000.toInt()
        "filler" -> 0xFF7300FF.toInt()
        "preview" -> 0xFF008FD6.toInt()
        "hook" -> 0xFF395699.toInt()
        "poi_highlight" -> 0xFFFF1684.toInt()
        else -> 0xFF00D100.toInt()
    }

    /** The colours offered when a category colour is picked. */
    val colorPresets: List<Int> = listOf(
        0xFF00D400, 0xFFFFFF00, 0xFF0000FF, 0xFFFF0000,
        0xFFFF7700, 0xFFFF69B4, 0xFF7700FF, 0xFF00FFFF,
        0xFFFFFFFF, 0xFF008080, 0xFF3F51B5, 0xFFFFC107,
        0xFFCDDC39, 0xFF673AB7, 0xFFFF5722, 0xFFE91E63,
        0xFF006400, 0xFF8B4513, 0xFF808080, 0xFFC0C0C0,
        0xFFFFD700, 0xFF40E0D0, 0xFF4B0082,
    ).map { it.toInt() }

    /** How the manual Skip button stands over the picture. */
    val skipButtonStyles = listOf("full", "compact", "icon_only")

    fun skipButtonStyleLabel(style: String): String = when (style) {
        "compact" -> "Compact"
        "icon_only" -> "Icon only"
        else -> "Full"
    }

    fun skipButtonStyleDetail(style: String): String = when (style) {
        "compact" -> "Just Skip and an icon"
        "icon_only" -> "Takes the least space"
        else -> "Names the segment"
    }

    /** Flow's words for an action, for the settings rows. */
    fun actionLabel(action: String, category: String): String =
        when {
            category == "poi_highlight" &&
                action == "skip_button" -> "Show a jump button"
            else -> when (action) {
                "skip" -> "Skip automatically"
                "skip_once" -> "Skip automatically once"
                "skip_button" -> "Show a skip button"
                "notify" -> "Notify"
                "mute" -> "Mute"
                "disabled" -> "Disable"
                else -> "Show in seek bar"
            }
        }

    fun actionDetail(action: String, category: String): String? =
        when {
            category == "poi_highlight" &&
                action == "skip_button" ->
                "Offers the jump for 10 seconds as the video starts"
            action == "skip_once" ->
                "Shows a skip button if you go back into it"
            action == "notify" || action == "mute" ->
                "Also shows a skip button"
            else -> null
        }

    fun skipsByItself(segment: TubeSponsorSegment): Boolean =
        skipsAutomatically(segment, emptyMap(), emptySet())

    fun mutesByItself(segment: TubeSponsorSegment): Boolean =
        mutes(segment, emptyMap())

    /** Flow's category names, for the skipped message. */
    fun label(category: String): String = when (category) {
        "sponsor" -> "Sponsor"
        "intro" -> "Intro / Intermission"
        "outro" -> "Outro / Endcard"
        "selfpromo" -> "Self-promotion"
        "interaction" -> "Interaction reminder"
        "music_offtopic" -> "Non-music segment"
        "filler" -> "Filler / Tangent"
        "preview" -> "Preview / Recap"
        "exclusive_access" -> "Exclusive Access"
        "hook" -> "Hook / Greetings"
        "poi_highlight" -> "Highlight"
        else -> category
    }

    /**
     * Segments kept beside a download, in the shape
     * [parseSavedSegments] reads back (Flow stores them with the
     * download the same way, so a saved copy skips offline).
     */
    fun serializeSegments(
        segments: List<TubeSponsorSegment>,
    ): String = buildJsonArray {
        segments.forEach { seg ->
            add(buildJsonObject {
                put("category", JsonPrimitive(seg.category))
                put("start", JsonPrimitive(seg.startSeconds))
                put("end", JsonPrimitive(seg.endSeconds))
                put("uuid", JsonPrimitive(seg.uuid))
                put("actionType", JsonPrimitive(seg.actionType))
            })
        }
    }.toString()

    /**
     * Segments read back from beside a download. Null means
     * nothing stored or nothing readable, which stands apart
     * from a stored empty list: a video asked about once and
     * found to have no segments is not asked about again.
     */
    fun parseSavedSegments(
        json: String?,
    ): List<TubeSponsorSegment>? {
        if (json.isNullOrBlank()) return null
        return try {
            val root = Json.parseToJsonElement(json) as? JsonArray
                ?: return null
            root.filterIsInstance<JsonObject>().mapNotNull { seg ->
                TubeSponsorSegment(
                    category = (seg["category"] as? JsonPrimitive)
                        ?.content ?: return@mapNotNull null,
                    startSeconds = (seg["start"] as? JsonPrimitive)
                        ?.content?.toFloatOrNull()
                        ?: return@mapNotNull null,
                    endSeconds = (seg["end"] as? JsonPrimitive)
                        ?.content?.toFloatOrNull()
                        ?: return@mapNotNull null,
                    uuid = (seg["uuid"] as? JsonPrimitive)
                        ?.content ?: "",
                    actionType = (seg["actionType"] as? JsonPrimitive)
                        ?.content ?: "skip",
                )
            }
        } catch (e: Exception) {
            null
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .tubeProxy()

    suspend fun segments(videoId: String): List<TubeSponsorSegment> =
        withContext(Dispatchers.IO) {
            try {
                val prefix = MessageDigest.getInstance("SHA-256")
                    .digest(videoId.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                    .take(4)
                fun jsonList(items: List<String>): String =
                    URLEncoder.encode(
                        items.joinToString(",", "[", "]") { "\"$it\"" },
                        "UTF-8",
                    )
                val url = "https://sponsor.ajay.app/api/skipSegments/" +
                    prefix +
                    "?categories=" + jsonList(categories) +
                    "&actionTypes=" + jsonList(actionTypes)
                val req = Request.Builder().url(url)
                    .header("User-Agent", "MovieHouse")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string() ?: return@use emptyList()
                    parse(body, videoId)
                }
            } catch (e: Exception) {
                emptyList()
            }
        }

    /**
     * Sends a new segment to SponsorBlock (Flow's submit, the API's
     * query-parameter form). True only when the server accepts it.
     */
    suspend fun submitSegment(
        videoId: String,
        startSeconds: Float,
        endSeconds: Float,
        category: String,
        userId: String,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            fun enc(value: String): String =
                URLEncoder.encode(value, "UTF-8")
            val uuid = java.util.UUID.randomUUID().toString()
                .replace("-", "")
            val url = "https://sponsor.ajay.app/api/skipSegments" +
                "?videoID=" + enc(videoId) +
                "&startTime=" + startSeconds +
                "&endTime=" + endSeconds +
                "&category=" + enc(category) +
                "&userID=" + enc(userId) +
                "&userAgent=" + enc("MovieHouse") +
                "&UUID=" + uuid +
                "&duration=" + (endSeconds - startSeconds)
            val req = Request.Builder().url(url)
                .post("".toRequestBody())
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    private fun parse(
        body: String,
        videoId: String,
    ): List<TubeSponsorSegment> {
        val root = Json.parseToJsonElement(body) as? JsonArray
            ?: return emptyList()
        val mine = root.filterIsInstance<JsonObject>().firstOrNull {
            (it["videoID"] as? JsonPrimitive)?.content == videoId
        } ?: return emptyList()
        val list = mine["segments"] as? JsonArray ?: return emptyList()
        return list.filterIsInstance<JsonObject>().mapNotNull { seg ->
            val times = (seg["segment"] as? JsonArray)
                ?.mapNotNull {
                    (it as? JsonPrimitive)?.content?.toFloatOrNull()
                }
                .orEmpty()
            if (times.size != 2) return@mapNotNull null
            TubeSponsorSegment(
                category = (seg["category"] as? JsonPrimitive)
                    ?.content ?: return@mapNotNull null,
                startSeconds = times[0],
                endSeconds = times[1],
                uuid = (seg["UUID"] as? JsonPrimitive)?.content ?: "",
                actionType = (seg["actionType"] as? JsonPrimitive)
                    ?.content ?: "skip",
            )
        }
    }
}
