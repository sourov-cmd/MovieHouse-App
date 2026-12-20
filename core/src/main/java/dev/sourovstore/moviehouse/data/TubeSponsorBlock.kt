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
import okhttp3.OkHttpClient
import okhttp3.Request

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
     * Flow's standing actions: filler, previews, hooks and
     * highlights only show on the seek bar; the rest skip by
     * themselves. A segment sent as a mute is muted where its
     * category would skip, so speech around it is not cut.
     */
    fun skipsByItself(segment: TubeSponsorSegment): Boolean =
        segment.isRange && segment.actionType != "mute" &&
            segment.category !in setOf(
                "filler", "preview", "hook", "poi_highlight",
            )

    fun mutesByItself(segment: TubeSponsorSegment): Boolean =
        segment.isRange && segment.actionType == "mute" &&
            segment.category !in setOf(
                "filler", "preview", "hook", "poi_highlight",
            )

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

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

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
