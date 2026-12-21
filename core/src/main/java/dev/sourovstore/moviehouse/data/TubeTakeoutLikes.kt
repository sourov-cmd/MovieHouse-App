package dev.sourovstore.moviehouse.data

import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * MH TUBE — GOOGLE TAKEOUT "MY ACTIVITY" LIKES (Flow's kind, own code)
 * =============================================================================
 * A Takeout "My Activity" export names no action field: a like is a
 * record whose title begins "Liked ", a dislike one beginning
 * "Disliked ", each pointing at the video. Only the latest of the two
 * per video counts, so a video liked then unliked stays unliked.
 * Records carrying `details` are ads and are skipped. A record is
 * music when its header says YouTube Music or its link is on the music
 * host. The channel stands in the first subtitle. Newest likes first,
 * capped like Flow's import; a file that is not a JSON array of
 * records is refused (null).
 */
object TubeTakeoutLikes {

    data class Like(
        val videoId: String,
        val title: String,
        val channelName: String,
        val channelId: String,
        val likedAt: Long,
        val isMusic: Boolean,
    )

    private const val MAX_LIKES = 5_000
    private val videoIdPattern = Regex("""[?&]v=([\w-]{11})(?:[&#]|$)""")
    private val channelIdPattern = Regex("""/channel/(UC[\w-]{22})""")

    fun decode(text: String): List<Like>? {
        val root = runCatching {
            Json.parseToJsonElement(text) as? JsonArray
        }.getOrNull() ?: return null
        // videoId -> (decision time, like or null for a later dislike)
        val decisions = HashMap<String, Pair<Long, Like?>>()
        for (item in root) {
            val record = item as? JsonObject ?: continue
            if (record.containsKey("details")) continue
            fun field(key: String): String =
                (record[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val title = field("title")
            val liked = title.startsWith("Liked ")
            if (!liked && !title.startsWith("Disliked ")) continue
            val at = runCatching {
                Instant.parse(field("time").trim()).toEpochMilli()
            }.getOrNull() ?: continue
            val titleUrl = field("titleUrl")
            val videoId = videoIdPattern.find(titleUrl)
                ?.groupValues?.get(1) ?: continue
            val previous = decisions[videoId]
            if (previous != null && previous.first >= at) continue
            val like = if (!liked) {
                null
            } else {
                val videoTitle = title.removePrefix("Liked ").trim()
                if (videoTitle.isEmpty()) {
                    null
                } else {
                    val subtitle = (record["subtitles"] as? JsonArray)
                        ?.firstOrNull() as? JsonObject
                    fun sub(key: String): String =
                        (subtitle?.get(key) as? JsonPrimitive)
                            ?.contentOrNull.orEmpty()
                    Like(
                        videoId = videoId,
                        title = videoTitle,
                        channelName = sub("name").trim(),
                        channelId = channelIdPattern.find(sub("url"))
                            ?.groupValues?.get(1).orEmpty(),
                        likedAt = at,
                        isMusic = field("header") == "YouTube Music" ||
                            titleUrl.contains("music.youtube.com"),
                    )
                }
            }
            decisions[videoId] = at to like
        }
        return decisions.values.mapNotNull { it.second }
            .sortedByDescending { it.likedAt }
            .take(MAX_LIKES)
    }

    /** True when a ZIP entry is the YouTube My Activity JSON file. */
    fun isMyActivityEntry(entryName: String): Boolean {
        val segments = entryName.replace('\\', '/').split('/')
        return segments.size >= 3 &&
            segments.none { it.isEmpty() || it == "." || it == ".." } &&
            segments[segments.lastIndex - 1]
                .equals("YouTube", ignoreCase = true) &&
            segments.last().endsWith(".json", ignoreCase = true)
    }
}
