package dev.sourovstore.moviehouse.data

import java.time.Instant
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * MH TUBE — WATCH HISTORY FILE (Flow's kinds, own code)
 * =============================================================================
 * Watch history as the files other apps trade: out as a YouTube-history
 * JSON list (the Takeout shape LibreTube and Flow import), in from that
 * same list or from a FreeTube export (one JSON object per line).
 * Reading follows Flow's rules: a Takeout entry with `details` (an ad or
 * a removed video) is skipped, the "Watched " prefix comes off the
 * title, a FreeTube entry needs both a video id and a title, and its
 * watch progress (0..1 of the length) becomes the kept position. Our
 * history keeps no channel id, so the exported channel link is the
 * YouTube front page and the channel name carries the meaning — named
 * difference, never a guessed id.
 */
object TubeWatchHistoryFile {
    private val videoIdPattern = Regex("""[?&]v=([\w-]{10,12})""")

    /** The history as a YouTube-history JSON list, newest first as kept. */
    fun encode(history: List<TubeHistoryEntry>): String {
        val array = buildJsonArray {
            history.forEach { entry ->
                val videoId = entry.videoId.trim()
                if (videoId.isEmpty()) return@forEach
                add(
                    buildJsonObject {
                        put("header", "YouTube")
                        put("title", "Watched ${entry.title}")
                        put(
                            "titleUrl",
                            "https://www.youtube.com/watch?v=$videoId",
                        )
                        putJsonArray("subtitles") {
                            add(
                                buildJsonObject {
                                    put(
                                        "name",
                                        entry.channelName.ifBlank {
                                            "YouTube"
                                        },
                                    )
                                    put("url", "https://www.youtube.com/")
                                },
                            )
                        }
                        put(
                            "time",
                            Instant.ofEpochMilli(entry.watchedAt).toString(),
                        )
                        putJsonArray("products") {
                            add(JsonPrimitive("YouTube"))
                        }
                        putJsonArray("activityControls") {
                            add(JsonPrimitive("YouTube watch history"))
                        }
                    },
                )
            }
        }
        return Json.encodeToString(JsonArray.serializer(), array)
    }

    /**
     * The entries a history file names, or null when the text is neither
     * a YouTube-history list nor a FreeTube export. An empty list means
     * the shape stood but no entry could be read.
     */
    fun decode(text: String, now: Long): List<TubeHistoryEntry>? {
        val trimmed = text.trim()
        return when (trimmed.firstOrNull()) {
            '[' -> decodeTakeout(trimmed, now)
            '{' -> decodeFreeTube(trimmed, now)
            else -> null
        }
    }

    private fun decodeTakeout(
        text: String,
        now: Long,
    ): List<TubeHistoryEntry>? {
        val array = runCatching {
            Json.parseToJsonElement(text) as? JsonArray
        }.getOrNull() ?: return null
        return array.mapIndexedNotNull { index, element ->
            val item = element as? JsonObject ?: return@mapIndexedNotNull null
            if (item.containsKey("details")) return@mapIndexedNotNull null
            val titleUrl = item.string("titleUrl")
            val videoId = videoIdPattern.find(titleUrl)
                ?.groupValues?.getOrNull(1).orEmpty()
            if (videoId.isEmpty()) return@mapIndexedNotNull null
            val title = item.string("title").trim()
                .removePrefix("Watched ").trim()
            if (title.isEmpty()) return@mapIndexedNotNull null
            val subtitle = (item["subtitles"] as? JsonArray)
                ?.firstOrNull() as? JsonObject
            TubeHistoryEntry(
                videoId = videoId,
                title = title,
                channelName = subtitle?.string("name")?.trim().orEmpty(),
                thumbnailUrl =
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                watchedAt = parseTime(item.string("time")) ?: (now - index),
            )
        }
    }

    private fun decodeFreeTube(
        text: String,
        now: Long,
    ): List<TubeHistoryEntry>? {
        val lines = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        var sawObject = false
        val entries = lines.mapIndexedNotNull { index, line ->
            val item = runCatching {
                Json.parseToJsonElement(line).jsonObject
            }.getOrNull() ?: return@mapIndexedNotNull null
            sawObject = true
            val videoId = item.string("videoId").trim()
            val title = item.string("title").trim()
            if (videoId.isEmpty() || title.isEmpty()) {
                return@mapIndexedNotNull null
            }
            val durationMs =
                ((item["lengthSeconds"] as? JsonPrimitive)
                    ?.longOrNull ?: 0L).coerceAtLeast(0L) * 1000L
            val progress =
                ((item["watchProgress"] as? JsonPrimitive)
                    ?.doubleOrNull ?: 0.0).coerceIn(0.0, 1.0)
            val positionMs = if (durationMs > 0L && progress > 0.0) {
                (durationMs.toDouble() * progress).roundToLong()
                    .coerceIn(0L, durationMs)
            } else {
                0L
            }
            TubeHistoryEntry(
                videoId = videoId,
                title = title,
                channelName = item.string("author").trim(),
                thumbnailUrl =
                    "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                watchedAt = (item["timeWatched"] as? JsonPrimitive)
                    ?.longOrNull ?: (now - index),
                positionMs = positionMs,
                durationMs = durationMs,
            )
        }
        return if (sawObject) entries else null
    }

    private fun parseTime(value: String): Long? =
        runCatching { Instant.parse(value.trim()).toEpochMilli() }
            .getOrNull()

    private fun JsonObject.string(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
}
