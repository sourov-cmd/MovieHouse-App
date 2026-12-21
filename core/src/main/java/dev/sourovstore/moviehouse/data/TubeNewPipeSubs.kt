package dev.sourovstore.moviehouse.data

import java.net.URI
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * MH TUBE — NEWPIPE SUBSCRIPTIONS FILE (Flow's kind, own code)
 * =============================================================================
 * The subscriptions file NewPipe writes and reads:
 * `{app_version, app_version_int, subscriptions: [{service_id, url, name}]}`.
 * NewPipe reads it strictly, so the export writes exactly those keys,
 * and only channels it can open — a `/channel/UC…` id or an `@handle`;
 * anything else is counted as left out, never written half. Reading
 * refuses a file that is not this shape, keeps only the YouTube
 * service (id 0), and hands back each entry as the channel id it
 * names, the handle it names, or the old `/user/` `/c/` link only
 * YouTube can map — the caller resolves those two, as Flow does.
 */

sealed interface TubeNewPipeRef {
    data class Id(val channelId: String) : TubeNewPipeRef

    data class Handle(val handle: String) : TubeNewPipeRef {
        val url: String get() = "https://www.youtube.com/@$handle"
    }

    data class Legacy(val url: String) : TubeNewPipeRef
}

data class TubeNewPipeEntry(
    val ref: TubeNewPipeRef,
    val name: String,
)

data class TubeNewPipeExport(
    val json: String,
    val skipped: Int,
)

object TubeNewPipeSubs {
    private const val YOUTUBE_SERVICE_ID = 0

    private val channelIdPattern = Regex("UC[0-9A-Za-z_-]{22}")
    private val handlePattern = Regex("[0-9A-Za-z_.\\-\\p{L}\\p{M}]{1,100}")
    private val youtubeHosts = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com",
    )

    fun encode(
        channels: List<TubeChannel>,
        appVersion: String,
        appVersionInt: Int,
    ): TubeNewPipeExport {
        val items = channels.mapNotNull { channel ->
            val url = channelUrl(channel.channelId) ?: return@mapNotNull null
            url to channel.name.ifBlank { channel.channelId.trim() }
        }
        val root = buildJsonObject {
            put("app_version", appVersion)
            put("app_version_int", appVersionInt)
            putJsonArray("subscriptions") {
                items.forEach { (url, name) ->
                    add(
                        buildJsonObject {
                            put("service_id", YOUTUBE_SERVICE_ID)
                            put("url", url)
                            put("name", name)
                        },
                    )
                }
            }
        }
        return TubeNewPipeExport(
            json = root.toString(),
            skipped = channels.size - items.size,
        )
    }

    /**
     * The entries in a NewPipe file, or null when the file is not
     * one — a wrong file must never read as an empty one.
     */
    fun decode(json: String): List<TubeNewPipeEntry>? {
        val root = runCatching {
            Json.parseToJsonElement(json).jsonObject
        }.getOrNull() ?: return null
        val subscriptions = root["subscriptions"] as? JsonArray ?: return null
        return subscriptions.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val serviceId = (item["service_id"] as? JsonPrimitive)
                ?.intOrNull ?: YOUTUBE_SERVICE_ID
            if (serviceId != YOUTUBE_SERVICE_ID) return@mapNotNull null
            val url = (item["url"] as? JsonPrimitive)
                ?.contentOrNull.orEmpty()
            val name = (item["name"] as? JsonPrimitive)
                ?.contentOrNull.orEmpty().trim()
            parseChannelUrl(url)?.let { TubeNewPipeEntry(it, name) }
        }.distinctBy { it.ref }
    }

    /** A followed id as a URL NewPipe can open, or null when neither. */
    private fun channelUrl(channelId: String): String? {
        val id = channelId.trim()
        return when {
            channelIdPattern.matches(id) ->
                "https://www.youtube.com/channel/$id"
            id.startsWith("@") && handlePattern.matches(id.drop(1)) ->
                "https://www.youtube.com/$id"
            else -> null
        }
    }

    private fun parseChannelUrl(url: String): TubeNewPipeRef? {
        val trimmed = url.trim()
        val uri = runCatching {
            URI(if ("://" in trimmed) trimmed else "https://$trimmed")
        }.getOrNull() ?: return null
        if (uri.host?.lowercase() !in youtubeHosts) return null
        val segments = uri.path.orEmpty().split('/')
            .filter { it.isNotEmpty() }
        val first = segments.firstOrNull() ?: return null
        val second = segments.getOrNull(1)
        return when {
            first == "channel" && second != null &&
                channelIdPattern.matches(second) ->
                TubeNewPipeRef.Id(second)
            first.startsWith("@") &&
                handlePattern.matches(first.drop(1)) ->
                TubeNewPipeRef.Handle(first.drop(1))
            (first == "user" || first == "c") && !second.isNullOrBlank() ->
                TubeNewPipeRef.Legacy("https://www.youtube.com/$first/$second")
            else -> null
        }
    }
}
