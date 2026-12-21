package dev.sourovstore.moviehouse.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * MH TUBE — YOUTUBE / LIBRETUBE SUBSCRIPTIONS FILES (Flow's kinds, own code)
 * =============================================================================
 * Two files people bring from elsewhere, read the way Flow reads them:
 * - YouTube Takeout `subscriptions.csv`: a header line in any language
 *   (skipped blind), then `channelId,channelUrl,channelTitle` rows.
 *   The split stops at three parts so commas inside a title survive;
 *   a row needs a non-empty id and title. A leading BOM on the first
 *   id is stripped.
 * - LibreTube backup JSON: `{subscriptions: [{channelId, name, avatar}]}`.
 *   A row needs a non-empty channelId; name and avatar may be blank.
 * Both hand back plain channels for TubeFollowStore.merge; avatar
 * fetching and recommendation seeding are the caller's business, as
 * in Flow. A file that is not the LibreTube shape is refused (null);
 * the CSV reader returns what rows it can honestly read.
 */
object TubeSubsFile {

    fun decodeYouTubeCsv(text: String): List<TubeChannel> {
        val lines = text.lineSequence().iterator()
        if (lines.hasNext()) lines.next() // header, any language
        val out = mutableListOf<TubeChannel>()
        val seen = mutableSetOf<String>()
        while (lines.hasNext()) {
            val parts = lines.next().split(",", limit = 3)
            if (parts.size < 3) continue
            val channelId = parts[0].trim().trimStart('\uFEFF')
            val name = parts[2].trim().removeSurrounding("\"")
            if (channelId.isEmpty() || name.isEmpty()) continue
            if (!seen.add(channelId)) continue
            out += TubeChannel(
                channelId = channelId,
                name = name,
                thumbnailUrl = null,
                subscriberText = null,
                videoCountText = null,
            )
        }
        return out
    }

    fun decodeLibreTube(text: String): List<TubeChannel>? {
        val root = runCatching {
            Json.parseToJsonElement(text) as? JsonObject
        }.getOrNull() ?: return null
        val array = root["subscriptions"] as? JsonArray ?: return null
        val out = mutableListOf<TubeChannel>()
        val seen = mutableSetOf<String>()
        for (item in array) {
            val obj = item as? JsonObject ?: continue
            fun field(key: String): String =
                (obj[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val channelId = field("channelId").trim()
            if (channelId.isEmpty() || !seen.add(channelId)) continue
            out += TubeChannel(
                channelId = channelId,
                name = field("name"),
                thumbnailUrl = field("avatar").ifBlank { null },
                subscriberText = null,
                videoCountText = null,
            )
        }
        return out
    }
}
