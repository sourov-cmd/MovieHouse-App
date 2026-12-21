package dev.sourovstore.moviehouse.data

import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

/** What DeArrow would show instead of the uploader's own. */
data class TubeDeArrowResult(
    val title: String? = null,
    val thumbnailUrl: String? = null,
)

/**
 * DeArrow branding (community titles and thumbnails), as Flow
 * wires it, in our own code: one branding answer per video,
 * cached an hour; the server's first usable submission wins, a
 * winning "original" keeps YouTube's version, and a video with
 * no thumbnail submission shows the frame at the server's
 * random time when that pick is on. A 404 still carries the
 * random frame time, so it is an answer, not a failure.
 */
object TubeDeArrow {

    private data class Entry(
        val result: TubeDeArrowResult?,
        val atMs: Long,
    )

    private val cache = LinkedHashMap<String, Entry>(64, 0.75f, true)
    private const val CAPACITY = 1_000
    private const val TTL_MS = 60 * 60 * 1000L

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .tubeProxy()

    /** What an earlier answer already said, for a card's first frame. */
    @Synchronized
    fun cached(videoId: String): TubeDeArrowResult? {
        val entry = cache[videoId] ?: return null
        if (System.currentTimeMillis() - entry.atMs >= TTL_MS) {
            cache.remove(videoId)
            return null
        }
        return entry.result
    }

    suspend fun branding(
        videoId: String,
        durationSeconds: Int,
        useRandomFrame: Boolean,
        isLive: Boolean,
    ): TubeDeArrowResult? {
        cached(videoId)?.let { return it }
        val body = withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://sponsor.ajay.app/api/branding" +
                    "?videoID=" + URLEncoder.encode(videoId, "UTF-8")
                client.newCall(
                    Request.Builder().url(url).build(),
                ).execute().use { response ->
                    if (!response.isSuccessful &&
                        response.code != 404
                    ) {
                        null
                    } else {
                        response.body?.string()
                    }
                }
            }.getOrNull()
        } ?: return null
        val result = resolve(
            body, videoId, durationSeconds, useRandomFrame, isLive,
        )
        synchronized(this) {
            cache[videoId] =
                Entry(result, System.currentTimeMillis())
            while (cache.size > CAPACITY) {
                cache.remove(cache.keys.first())
            }
        }
        return result
    }

    internal fun resolve(
        body: String,
        videoId: String,
        durationSeconds: Int,
        useRandomFrame: Boolean,
        isLive: Boolean,
    ): TubeDeArrowResult? {
        val root = runCatching {
            Json.parseToJsonElement(body) as? JsonObject
        }.getOrNull() ?: return null
        fun rows(name: String): List<JsonObject> =
            (root[name] as? JsonArray)
                ?.mapNotNull { it as? JsonObject }
                .orEmpty()
        fun JsonObject.bool(name: String): Boolean =
            (this[name] as? JsonPrimitive)?.content == "true"
        fun JsonObject.int(name: String): Int =
            (this[name] as? JsonPrimitive)?.content
                ?.toIntOrNull() ?: 0
        fun JsonObject.double(name: String): Double? =
            (this[name] as? JsonPrimitive)?.content
                ?.toDoubleOrNull()
        fun JsonObject.text(name: String): String? =
            (this[name] as? JsonPrimitive)?.content

        val titleRow = rows("titles")
            .firstOrNull { it.bool("locked") || it.int("votes") >= 0 }
        val title = titleRow
            ?.takeUnless { it.bool("original") }
            ?.text("title")
            ?.let(::stripCaseMarkers)
            ?.takeIf { it.isNotBlank() }

        val thumbRow = rows("thumbnails")
            .firstOrNull { it.bool("locked") || it.int("votes") >= 0 }
        val frameTime = when {
            thumbRow != null -> thumbRow
                .takeUnless { it.bool("original") }
                ?.double("timestamp")
            useRandomFrame && !isLive -> {
                val random = root.double("randomTime")
                val duration = root.double("videoDuration")
                    ?.takeIf { it > 0 }
                    ?: durationSeconds.takeIf { it > 0 }
                        ?.toDouble()
                if (random != null && duration != null) {
                    random * duration
                } else {
                    null
                }
            }
            else -> null
        }
        val thumbnailUrl = frameTime?.let {
            "https://dearrow-thumb.ajay.app/api/v1/getThumbnail" +
                "?videoID=" + URLEncoder.encode(videoId, "UTF-8") +
                "&time=" + it.toString()
        }
        return if (title == null && thumbnailUrl == null) {
            null
        } else {
            TubeDeArrowResult(title, thumbnailUrl)
        }
    }

    /** A leading ">" keeps a word's casing; it is never shown. */
    internal fun stripCaseMarkers(title: String): String =
        buildString(title.length) {
            var atWordStart = true
            title.forEachIndexed { i, c ->
                val marker = c == '>' && atWordStart &&
                    title.getOrNull(i + 1)?.isWhitespace() == false
                if (!marker) append(c)
                atWordStart = c.isWhitespace()
            }
        }
}
