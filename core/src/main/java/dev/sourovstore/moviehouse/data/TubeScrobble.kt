package dev.sourovstore.moviehouse.data

import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType

/**
 * Scrobbling, as Flow wires it, in our own code: a song longer
 * than 30 seconds counts once it has played for half its length
 * or four minutes, whichever comes first. ListenBrainz takes
 * the user token; Last.fm and Libre.fm take the viewer's own
 * API key and secret with a signed mobile session.
 */
object TubeScrobble {

    private const val MIN_DURATION_MS = 30_000L
    private const val MAX_THRESHOLD_MS = 4 * 60_000L

    fun counts(durationMs: Long, playedMs: Long): Boolean {
        if (durationMs <= MIN_DURATION_MS) return false
        val threshold = minOf(durationMs / 2, MAX_THRESHOLD_MS)
        return playedMs >= threshold
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun md5(text: String): String =
        MessageDigest.getInstance("MD5")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    /** The documented api_sig over sorted parameters. */
    private fun signature(
        params: Map<String, String>,
        secret: String,
    ): String = md5(
        params.toSortedMap().entries
            .joinToString("") { it.key + it.value } + secret,
    )

    private fun postForm(
        url: String,
        params: Map<String, String>,
    ): String? = runCatching {
        val form = FormBody.Builder().apply {
            params.forEach { (k, v) -> add(k, v) }
        }.build()
        client.newCall(
            Request.Builder().url(url).post(form).build(),
        ).execute().use { response ->
            if (!response.isSuccessful) {
                null
            } else {
                response.body?.string()
            }
        }
    }.getOrNull()

    private fun jsonObject(body: String?): JsonObject? =
        body?.let {
            runCatching {
                Json.parseToJsonElement(it) as? JsonObject
            }.getOrNull()
        }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.content

    /**
     * Sign in to Last.fm (or Libre.fm with its endpoint) and
     * return the session key, or null. The password is sent
     * once and never stored.
     */
    suspend fun audioscrobblerSession(
        endpoint: String,
        apiKey: String,
        secret: String,
        userName: String,
        password: String,
    ): String? = withContext(Dispatchers.IO) {
        val params = mapOf(
            "method" to "auth.getMobileSession",
            "username" to userName,
            "password" to password,
            "api_key" to apiKey,
        )
        val body = postForm(
            endpoint,
            params + mapOf(
                "api_sig" to signature(params, secret),
                "format" to "json",
            ),
        )
        val session = jsonObject(body)
            ?.get("session") as? JsonObject
        session?.text("key")
    }

    suspend fun audioscrobblerScrobble(
        endpoint: String,
        apiKey: String,
        secret: String,
        sessionKey: String,
        artist: String,
        title: String,
        album: String,
        durationSec: Int,
        timestampSec: Long,
        nowPlaying: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val params = mutableMapOf(
            "method" to if (nowPlaying) {
                "track.updateNowPlaying"
            } else {
                "track.scrobble"
            },
            "artist" to artist,
            "track" to title,
            "api_key" to apiKey,
            "sk" to sessionKey,
        )
        if (album.isNotBlank()) params["album"] = album
        if (durationSec > 0) {
            params["duration"] = durationSec.toString()
        }
        if (!nowPlaying) {
            params["timestamp"] = timestampSec.toString()
        }
        postForm(
            endpoint,
            params + mapOf(
                "api_sig" to signature(params, secret),
                "format" to "json",
            ),
        ) != null
    }

    /** Libre.fm session: GNU FM auth token from name+password. */
    suspend fun libreFmSession(
        userName: String,
        password: String,
    ): String? = withContext(Dispatchers.IO) {
        val key = "f10wf10wf10wf10wf10wf10wf10wf10w"
        val token = md5(userName.lowercase() + md5(password))
        val params = mapOf(
            "method" to "auth.getMobileSession",
            "username" to userName,
            "authToken" to token,
            "api_key" to key,
        )
        val body = postForm(
            "https://libre.fm/2.0/",
            params + mapOf(
                "api_sig" to signature(params, key),
                "format" to "json",
            ),
        )
        val session = jsonObject(body)
            ?.get("session") as? JsonObject
        session?.text("key")
    }

    /** Web Scrobbler webhook event, one post per event. */
    suspend fun webhook(
        url: String,
        artist: String,
        title: String,
        album: String,
        durationSec: Int,
        timestampSec: Long,
        videoId: String,
        thumbnailUrl: String?,
        nowPlaying: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        fun esc(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
        fun quoted(value: String?): String =
            if (value.isNullOrBlank()) {
                "null"
            } else {
                "\"" + esc(value) + "\""
            }
        val event = if (nowPlaying) "nowplaying" else "scrobble"
        val body = buildString {
            append("{\"eventName\":\"").append(event)
            append("\",\"time\":")
                .append(System.currentTimeMillis())
            append(",\"data\":{\"song\":{\"parsed\":{")
            append("\"track\":").append(quoted(title))
            append(",\"artist\":").append(quoted(artist))
            append(",\"album\":").append(quoted(album))
            append(",\"albumArtist\":null")
            append(",\"duration\":")
                .append(if (durationSec > 0) durationSec else "null")
            append(",\"trackArt\":").append(quoted(thumbnailUrl))
            append(",\"uniqueID\":").append(quoted(videoId))
            append(",\"originUrl\":").append(
                quoted(
                    "https://music.youtube.com/watch?v=" + videoId,
                ),
            )
            append(",\"isPodcast\":false},\"processed\":{")
            append("\"track\":").append(quoted(title))
            append(",\"artist\":").append(quoted(artist))
            append(",\"album\":").append(quoted(album))
            append(",\"albumArtist\":null")
            append(",\"duration\":")
                .append(if (durationSec > 0) durationSec else "null")
            append("},\"metadata\":{\"startTimestamp\":")
                .append(timestampSec)
            append("},\"flags\":null")
            append(",\"connectorLabel\":\"MovieHouse\"}}}}")
        }
        runCatching {
            client.newCall(
                Request.Builder().url(url.trim())
                    .post(
                        body.toRequestBody(
                            "application/json; charset=utf-8"
                                .toMediaType(),
                        ),
                    )
                    .build(),
            ).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    /** Validate a ListenBrainz token; returns the user name. */
    suspend fun listenBrainzUser(token: String): String? =
        withContext(Dispatchers.IO) {
            val body = runCatching {
                client.newCall(
                    Request.Builder()
                        .url(
                            "https://api.listenbrainz.org/1/" +
                                "validate-token",
                        )
                        .header("Authorization", "Token $token")
                        .build(),
                ).execute().use { response ->
                    if (!response.isSuccessful) {
                        null
                    } else {
                        response.body?.string()
                    }
                }
            }.getOrNull()
            val obj = jsonObject(body) ?: return@withContext null
            if (obj.text("valid") != "true") {
                null
            } else {
                obj.text("user_name")
            }
        }

    suspend fun listenBrainzSubmit(
        token: String,
        artist: String,
        title: String,
        album: String,
        durationSec: Int,
        timestampSec: Long,
        nowPlaying: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        fun esc(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = buildString {
            append("{\"listen_type\":\"")
            append(if (nowPlaying) "playing_now" else "single")
            append("\",\"payload\":[{")
            if (!nowPlaying) {
                append("\"listened_at\":").append(timestampSec)
                append(',')
            }
            append("\"track_metadata\":{")
            append("\"artist_name\":\"").append(esc(artist))
            append("\",\"track_name\":\"").append(esc(title))
            append('"')
            if (album.isNotBlank()) {
                append(",\"release_name\":\"")
                    .append(esc(album)).append('"')
            }
            if (durationSec > 0) {
                append(",\"additional_info\":{\"duration\":")
                    .append(durationSec).append('}')
            }
            append("}}]}")
        }
        runCatching {
            client.newCall(
                Request.Builder()
                    .url(
                        "https://api.listenbrainz.org/1/" +
                            "submit-listens",
                    )
                    .header("Authorization", "Token $token")
                    .post(
                        payload.toRequestBody(
                            "application/json".toMediaType(),
                        ),
                    )
                    .build(),
            ).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }
}
