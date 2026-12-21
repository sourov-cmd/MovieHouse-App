package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters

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

    private lateinit var sp: SharedPreferences
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        sp = context.getSharedPreferences(
            "mh_tube_scrobble_queue", Context.MODE_PRIVATE,
        )
    }

    /**
     * Flow sends the waiting queue through WorkManager: one job,
     * network required, exponential backoff from five minutes, so
     * listens queued offline go out when a connection returns
     * even if the app has closed meanwhile.
     */
    fun scheduleFlush() {
        val context = appContext ?: return
        val work = OneTimeWorkRequestBuilder<TubeScrobbleWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES,
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mh_tube_scrobble_flush",
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            work,
        )
    }

    fun counts(durationMs: Long, playedMs: Long): Boolean {
        if (durationMs <= MIN_DURATION_MS) return false
        val threshold = minOf(durationMs / 2, MAX_THRESHOLD_MS)
        return playedMs >= threshold
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .tubeProxy()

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
        loved: Boolean? = null,
    ): Boolean = withContext(Dispatchers.IO) {
        fun esc(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
        fun quoted(value: String?): String =
            if (value.isNullOrBlank()) {
                "null"
            } else {
                "\"" + esc(value) + "\""
            }
        val event = when {
            loved != null -> "loved"
            nowPlaying -> "nowplaying"
            else -> "scrobble"
        }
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
            append(",\"connectorLabel\":\"MovieHouse\"}")
            if (loved != null) {
                append(",\"isLoved\":").append(loved)
            }
            append("}}")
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

    /** track.love / track.unlove, signed like a scrobble. */
    suspend fun audioscrobblerLove(
        endpoint: String,
        apiKey: String,
        secret: String,
        sessionKey: String,
        artist: String,
        title: String,
        loved: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val params = mapOf(
            "method" to if (loved) "track.love" else "track.unlove",
            "artist" to artist,
            "track" to title,
            "api_key" to apiKey,
            "sk" to sessionKey,
        )
        postForm(
            endpoint,
            params + mapOf(
                "api_sig" to signature(params, secret),
                "format" to "json",
            ),
        ) != null
    }

    // ---- The waiting queue (Flow): finished listens and loves
    // are queued on the device first, oldest first per target,
    // so listening offline loses nothing. A failed send keeps
    // its place and stops that target, so the order holds.

    private data class QueuedListen(
        val artist: String,
        val title: String,
        val album: String,
        val durationSec: Int,
        val timestampSec: Long,
        val videoId: String,
        val thumbnailUrl: String,
    )

    private data class QueuedLove(
        val artist: String,
        val title: String,
        val loved: Boolean,
        val videoId: String,
    )

    private val flushScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun clean(value: String): String =
        value.replace('\t', ' ').replace('\n', ' ')

    /** Signed-in targets, in Flow's flush order. */
    private fun targets(): List<String> {
        val out = mutableListOf<String>()
        if (TubeSettingsStore.lastFmApiKey.isNotBlank() &&
            TubeSettingsStore.lastFmSecret.isNotBlank() &&
            TubeSettingsStore.lastFmSession.isNotBlank()
        ) {
            out += "lastfm"
        }
        if (TubeSettingsStore.libreFmSession.isNotBlank()) {
            out += "libre"
        }
        if (TubeSettingsStore.listenBrainzToken.isNotBlank()) {
            out += "listenbrainz"
        }
        if (TubeSettingsStore.scrobbleWebhook.isNotBlank()) {
            out += "webhook"
        }
        return out
    }

    private fun pendingListens(target: String): MutableList<QueuedListen> {
        if (!::sp.isInitialized) return mutableListOf()
        return sp.getString("listens_" + target, null)
            ?.split('\n')?.filter { it.isNotBlank() }
            ?.mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 7) {
                    null
                } else {
                    QueuedListen(
                        p[0], p[1], p[2],
                        p[3].toIntOrNull() ?: 0,
                        p[4].toLongOrNull() ?: 0L,
                        p[5], p[6],
                    )
                }
            }?.toMutableList() ?: mutableListOf()
    }

    private fun pendingLoves(target: String): MutableList<QueuedLove> {
        if (!::sp.isInitialized) return mutableListOf()
        return sp.getString("loves_" + target, null)
            ?.split('\n')?.filter { it.isNotBlank() }
            ?.mapNotNull { line ->
                val p = line.split('\t')
                if (p.size < 4) {
                    null
                } else {
                    QueuedLove(p[0], p[1], p[2] == "1", p[3])
                }
            }?.toMutableList() ?: mutableListOf()
    }

    private fun saveListens(target: String, list: List<QueuedListen>) {
        if (!::sp.isInitialized) return
        sp.edit().putString(
            "listens_" + target,
            list.joinToString("\n") {
                listOf(
                    clean(it.artist), clean(it.title),
                    clean(it.album), it.durationSec.toString(),
                    it.timestampSec.toString(), clean(it.videoId),
                    clean(it.thumbnailUrl),
                ).joinToString("\t")
            },
        ).apply()
    }

    private fun saveLoves(target: String, list: List<QueuedLove>) {
        if (!::sp.isInitialized) return
        sp.edit().putString(
            "loves_" + target,
            list.joinToString("\n") {
                listOf(
                    clean(it.artist), clean(it.title),
                    if (it.loved) "1" else "0", clean(it.videoId),
                ).joinToString("\t")
            },
        ).apply()
    }

    /** Queue a finished listen for every signed-in target. */
    fun enqueueListen(
        artist: String,
        title: String,
        album: String,
        durationSec: Int,
        timestampSec: Long,
        videoId: String,
        thumbnailUrl: String?,
    ) {
        val entry = QueuedListen(
            artist, title, album, durationSec, timestampSec,
            videoId, thumbnailUrl.orEmpty(),
        )
        targets().forEach { target ->
            val list = pendingListens(target)
            list += entry
            saveListens(target, list)
        }
        flushAsync()
    }

    /**
     * Mirror a like as a love (Flow): Last.fm, Libre.fm and the
     * webhook; ListenBrainz needs MusicBrainz ids instead.
     */
    fun enqueueLove(
        artist: String,
        title: String,
        loved: Boolean,
        videoId: String,
    ) {
        if (!TubeSettingsStore.scrobbleSendLikes) return
        val entry = QueuedLove(artist, title, loved, videoId)
        targets().filter { it != "listenbrainz" }
            .forEach { target ->
                val list = pendingLoves(target)
                list += entry
                saveLoves(target, list)
            }
        flushAsync()
    }

    /** Signing out drops what is waiting for that service. */
    fun dropTarget(target: String) {
        if (!::sp.isInitialized) return
        sp.edit().remove("listens_" + target)
            .remove("loves_" + target).apply()
    }

    fun flushAsync() {
        scheduleFlush()
        flushScope.launch { flush() }
    }

    /**
     * Send every queued love then listen, oldest first, listens
     * in Flow's batches: 50 to an audioscrobbler service, 100 to
     * ListenBrainz, one post each to a webhook. True when the
     * queue is empty afterwards.
     */
    suspend fun flush(): Boolean {
        var allSent = true
        for (target in targets()) {
            val loves = pendingLoves(target)
            while (loves.isNotEmpty()) {
                if (!sendLove(target, loves.first())) {
                    allSent = false
                    break
                }
                loves.removeAt(0)
                saveLoves(target, loves)
            }
            val listens = pendingListens(target)
            while (listens.isNotEmpty()) {
                val batchSize = when (target) {
                    "listenbrainz" -> 100
                    "webhook" -> 1
                    else -> 50
                }
                val batch = listens.take(batchSize)
                if (!sendListenBatch(target, batch)) {
                    allSent = false
                    break
                }
                repeat(batch.size) { listens.removeAt(0) }
                saveListens(target, listens)
            }
        }
        return allSent
    }

    private suspend fun sendListenBatch(
        target: String,
        batch: List<QueuedListen>,
    ): Boolean = when (target) {
        "lastfm" -> audioscrobblerBatch(
            "https://ws.audioscrobbler.com/2.0/",
            TubeSettingsStore.lastFmApiKey,
            TubeSettingsStore.lastFmSecret,
            TubeSettingsStore.lastFmSession,
            batch,
        )
        "libre" -> {
            val key = "f10wf10wf10wf10wf10wf10wf10wf10w"
            audioscrobblerBatch(
                "https://libre.fm/2.0/", key, key,
                TubeSettingsStore.libreFmSession,
                batch,
            )
        }
        "listenbrainz" -> listenBrainzBatch(
            TubeSettingsStore.listenBrainzToken, batch,
        )
        else -> sendListen(target, batch.first())
    }

    /** One signed track.scrobble carrying the whole batch. */
    private suspend fun audioscrobblerBatch(
        endpoint: String,
        apiKey: String,
        secret: String,
        sessionKey: String,
        batch: List<QueuedListen>,
    ): Boolean = withContext(Dispatchers.IO) {
        if (batch.size == 1) {
            val entry = batch.first()
            return@withContext audioscrobblerScrobble(
                endpoint, apiKey, secret, sessionKey,
                entry.artist, entry.title, entry.album,
                entry.durationSec, entry.timestampSec,
                nowPlaying = false,
            )
        }
        val params = mutableMapOf(
            "method" to "track.scrobble",
            "api_key" to apiKey,
            "sk" to sessionKey,
        )
        batch.forEachIndexed { index, entry ->
            params["artist[$index]"] = entry.artist
            params["track[$index]"] = entry.title
            params["timestamp[$index]"] =
                entry.timestampSec.toString()
            if (entry.album.isNotBlank()) {
                params["album[$index]"] = entry.album
            }
            if (entry.durationSec > 0) {
                params["duration[$index]"] =
                    entry.durationSec.toString()
            }
        }
        postForm(
            endpoint,
            params + mapOf(
                "api_sig" to signature(params, secret),
                "format" to "json",
            ),
        ) != null
    }

    /** One import submit carrying the whole batch. */
    private suspend fun listenBrainzBatch(
        token: String,
        batch: List<QueuedListen>,
    ): Boolean = withContext(Dispatchers.IO) {
        if (batch.size == 1) {
            val entry = batch.first()
            return@withContext listenBrainzSubmit(
                token, entry.artist, entry.title, entry.album,
                entry.durationSec, entry.timestampSec,
                nowPlaying = false,
            )
        }
        fun esc(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
        val payload = buildString {
            append("{\"listen_type\":\"import\",\"payload\":[")
            batch.forEachIndexed { index, entry ->
                if (index > 0) append(',')
                append("{\"listened_at\":")
                    .append(entry.timestampSec)
                append(",\"track_metadata\":{")
                append("\"artist_name\":\"")
                    .append(esc(entry.artist))
                append("\",\"track_name\":\"")
                    .append(esc(entry.title)).append('\"')
                if (entry.album.isNotBlank()) {
                    append(",\"release_name\":\"")
                        .append(esc(entry.album)).append('\"')
                }
                if (entry.durationSec > 0) {
                    append(",\"additional_info\":{\"duration\":")
                        .append(entry.durationSec).append('}')
                }
                append("}}")
            }
            append("]}")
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

    private suspend fun sendLove(
        target: String,
        love: QueuedLove,
    ): Boolean = when (target) {
        "lastfm" -> audioscrobblerLove(
            "https://ws.audioscrobbler.com/2.0/",
            TubeSettingsStore.lastFmApiKey,
            TubeSettingsStore.lastFmSecret,
            TubeSettingsStore.lastFmSession,
            love.artist, love.title, love.loved,
        )
        "libre" -> {
            val key = "f10wf10wf10wf10wf10wf10wf10wf10w"
            audioscrobblerLove(
                "https://libre.fm/2.0/", key, key,
                TubeSettingsStore.libreFmSession,
                love.artist, love.title, love.loved,
            )
        }
        "webhook" -> webhook(
            TubeSettingsStore.scrobbleWebhook,
            love.artist, love.title, "", 0, 0L,
            love.videoId, null, nowPlaying = false,
            loved = love.loved,
        )
        else -> true
    }

    private suspend fun sendListen(
        target: String,
        entry: QueuedListen,
    ): Boolean = when (target) {
        "lastfm" -> audioscrobblerScrobble(
            "https://ws.audioscrobbler.com/2.0/",
            TubeSettingsStore.lastFmApiKey,
            TubeSettingsStore.lastFmSecret,
            TubeSettingsStore.lastFmSession,
            entry.artist, entry.title, entry.album,
            entry.durationSec, entry.timestampSec,
            nowPlaying = false,
        )
        "libre" -> {
            val key = "f10wf10wf10wf10wf10wf10wf10wf10w"
            audioscrobblerScrobble(
                "https://libre.fm/2.0/", key, key,
                TubeSettingsStore.libreFmSession,
                entry.artist, entry.title, entry.album,
                entry.durationSec, entry.timestampSec,
                nowPlaying = false,
            )
        }
        "listenbrainz" -> listenBrainzSubmit(
            TubeSettingsStore.listenBrainzToken,
            entry.artist, entry.title, entry.album,
            entry.durationSec, entry.timestampSec,
            nowPlaying = false,
        )
        "webhook" -> webhook(
            TubeSettingsStore.scrobbleWebhook,
            entry.artist, entry.title, entry.album,
            entry.durationSec, entry.timestampSec,
            entry.videoId, entry.thumbnailUrl.ifBlank { null },
            nowPlaying = false,
        )
        else -> true
    }
}



/** Sends the queued listens once there is a connection. */
class TubeScrobbleWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TubeScrobble.init(applicationContext)
        TubeSettingsStore.init(applicationContext)
        return if (TubeScrobble.flush()) {
            Result.success()
        } else {
            Result.retry()
        }
    }
}
