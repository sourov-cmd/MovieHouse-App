package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.bouncycastle.math.ec.rfc8032.Ed25519

/**
 * The community AiSList of AI channels, as Flow wires it, in our
 * own code: a signed manifest names the snapshot, the snapshot's
 * hash must match, and only then do its block/warn channel ids
 * and handles stand. Refreshed at most once a day; a failed or
 * refused answer leaves the stored list exactly as it was.
 */
object TubeAiList {

    private const val BASE = "https://ailist.flow-tube.org/"
    private const val LIST_ID = "aislist"
    private const val MUSIC_LIST_ID = "aimusic"
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    // The key the list may be signed with, by key_id (Flow's).
    private val trustedKeys = mapOf(
        "2026-11" to "xak9y4JaDG+UjKfl7cDwiaJs+7FjrOM+urMW1YfSuc0=",
    )

    private lateinit var sp: SharedPreferences

    @Volatile
    var blockIds: Set<String> = emptySet()
        private set

    @Volatile
    var warnIds: Set<String> = emptySet()
        private set

    @Volatile
    var blockHandles: Set<String> = emptySet()
        private set

    @Volatile
    var warnHandles: Set<String> = emptySet()
        private set

    /** Channels shown despite the list (Flow's allowed). */
    @Volatile
    var allowedIds: Set<String> = emptySet()
        private set

    @Volatile
    var musicBlockIds: Set<String> = emptySet()
        private set

    @Volatile
    var musicBlockHandles: Set<String> = emptySet()
        private set

    @Volatile
    var channelCount: Int = 0
        private set

    @Volatile
    var updatedAtMs: Long = 0L
        private set

    fun init(context: Context) {
        sp = context.getSharedPreferences(
            "mh_tube_ailist", Context.MODE_PRIVATE,
        )
        load()
    }

    private fun load() {
        fun set(key: String): Set<String> =
            sp.getString(key, null)
                ?.split('\n')?.filter { it.isNotBlank() }
                ?.toSet().orEmpty()
        blockIds = set("block_ids")
        musicBlockIds = set("music_block_ids")
        allowedIds = set("allowed_ids")
        musicBlockHandles = set("music_block_handles")
        warnIds = set("warn_ids")
        blockHandles = set("block_handles")
        warnHandles = set("warn_handles")
        channelCount = blockIds.size + warnIds.size
        updatedAtMs = sp.getLong("updated_at", 0L)
    }

    /** Blocked, warned, or neither, for one channel. */
    fun allow(channelId: String) {
        allowedIds = allowedIds + channelId
        if (::sp.isInitialized) {
            sp.edit().putString(
                "allowed_ids", allowedIds.joinToString("\n"),
            ).apply()
        }
    }

    fun verdict(channelId: String?, handle: String?): Int {
        if (channelId != null && channelId in allowedIds) {
            return 0
        }
        val h = handle?.trim()?.lowercase()?.removePrefix("@")
        if ((channelId != null && channelId in blockIds) ||
            (h != null && h in blockHandles)
        ) {
            return 2
        }
        if ((channelId != null && channelId in warnIds) ||
            (h != null && h in warnHandles)
        ) {
            return 1
        }
        return 0
    }

    /** Whether this artist is on the AI music list. */
    fun musicBlocked(artistId: String?): Boolean =
        artistId != null && artistId in musicBlockIds

    /**
     * Report a channel to AiSList with a video as evidence
     * (Flow): handle, video link and submitter name go to the
     * list's maintainers; nothing changes on the device.
     */
    suspend fun report(
        handle: String,
        videoId: String,
        submitterName: String,
    ): Boolean = withContext(Dispatchers.IO) {
        fun esc(value: String): String = value
            .replace("\\", "\\\\").replace("\"", "\\\"")
        val body = "{\"channel_handle\":\"" + esc(handle) +
            "\",\"video_url\":\"https://youtu.be/" +
            esc(videoId) + "\",\"username\":\"" +
            esc(submitterName) + "\"}"
        runCatching {
            client.newCall(
                Request.Builder()
                    .url("https://api.aisloplist.com")
                    .header("User-Agent", "MovieHouse")
                    .post(
                        body.toRequestBody(
                            "application/json".toMediaType(),
                        ),
                    )
                    .build(),
            ).execute().use { it.code in 200..299 }
        }.getOrDefault(false)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun get(path: String): ByteArray? = runCatching {
        client.newCall(
            Request.Builder().url(BASE + path).build(),
        ).execute().use { response ->
            if (!response.isSuccessful) {
                null
            } else {
                response.body?.bytes()
            }
        }
    }.getOrNull()

    /** Refresh when a day has passed since the stored list. */
    suspend fun refreshIfDue() {
        if (!::sp.isInitialized) return
        if (System.currentTimeMillis() - updatedAtMs < DAY_MS &&
            channelCount > 0
        ) {
            return
        }
        refresh()
        refreshMusic()
    }

    suspend fun refreshMusic() {
        if (!::sp.isInitialized) return
        withContext(Dispatchers.IO) {
            val manifest = openManifest(
                get("v1/$MUSIC_LIST_ID/manifest.json")
                    ?: return@withContext,
                MUSIC_LIST_ID,
            ) ?: return@withContext
            val snapshotRef = manifest["snapshot"] as? JsonObject
                ?: return@withContext
            val path = (snapshotRef["path"] as? JsonPrimitive)
                ?.content ?: return@withContext
            val sha = (snapshotRef["sha256"] as? JsonPrimitive)
                ?.content ?: return@withContext
            val bytes = get("v1/$MUSIC_LIST_ID/$path")
                ?: return@withContext
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (!digest.equals(sha, ignoreCase = true)) {
                return@withContext
            }
            val root = runCatching {
                Json.parseToJsonElement(bytes.decodeToString())
                    as? JsonObject
            }.getOrNull() ?: return@withContext
            if ((root["list"] as? JsonPrimitive)?.content !=
                MUSIC_LIST_ID
            ) {
                return@withContext
            }
            fun entries(name: String): Set<String> {
                val sideObj = root["block"] as? JsonObject
                    ?: return emptySet()
                val handle = name == "handles"
                return (sideObj[name] as? JsonArray)
                    ?.mapNotNull {
                        var value = (it as? JsonPrimitive)
                            ?.content?.trim()
                        if (handle) {
                            value = value?.lowercase()
                                ?.removePrefix("@")
                        }
                        value?.takeIf { v -> v.isNotBlank() }
                    }?.toSet().orEmpty()
            }
            sp.edit()
                .putString(
                    "music_block_ids",
                    entries("ids").joinToString("\n"),
                )
                .putString(
                    "music_block_handles",
                    entries("handles").joinToString("\n"),
                )
                .apply()
            load()
        }
    }

    suspend fun refresh() {
        if (!::sp.isInitialized) return
        withContext(Dispatchers.IO) {
            val manifest = openManifest(
                get("v1/$LIST_ID/manifest.json") ?: return@withContext,
            ) ?: return@withContext
            val snapshotRef = manifest["snapshot"] as? JsonObject
                ?: return@withContext
            val path = (snapshotRef["path"] as? JsonPrimitive)
                ?.content ?: return@withContext
            val sha = (snapshotRef["sha256"] as? JsonPrimitive)
                ?.content ?: return@withContext
            val bytes = get("v1/$LIST_ID/$path")
                ?: return@withContext
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(bytes)
                .joinToString("") { "%02x".format(it) }
            if (!digest.equals(sha, ignoreCase = true)) {
                return@withContext
            }
            val root = runCatching {
                Json.parseToJsonElement(bytes.decodeToString())
                    as? JsonObject
            }.getOrNull() ?: return@withContext
            if ((root["list"] as? JsonPrimitive)?.content !=
                LIST_ID
            ) {
                return@withContext
            }
            fun entries(side: String, name: String): Set<String> {
                val sideObj = root[side] as? JsonObject
                    ?: return emptySet()
                val handle = name == "handles"
                return (sideObj[name] as? JsonArray)
                    ?.mapNotNull {
                        var value = (it as? JsonPrimitive)?.content
                            ?.trim()
                        if (handle) {
                            value = value?.lowercase()
                                ?.removePrefix("@")
                        }
                        value?.takeIf { v -> v.isNotBlank() }
                    }?.toSet().orEmpty()
            }
            val newBlockIds = entries("block", "ids")
            val newWarnIds = entries("warn", "ids")
            sp.edit()
                .putString(
                    "block_ids", newBlockIds.joinToString("\n"),
                )
                .putString(
                    "warn_ids", newWarnIds.joinToString("\n"),
                )
                .putString(
                    "block_handles",
                    entries("block", "handles").joinToString("\n"),
                )
                .putString(
                    "warn_handles",
                    entries("warn", "handles").joinToString("\n"),
                )
                .putLong(
                    "updated_at", System.currentTimeMillis(),
                )
                .apply()
            load()
        }
    }

    /** Verify the signed envelope; only then parse its payload. */
    private fun openManifest(
        bytes: ByteArray,
        listId: String = LIST_ID,
    ): JsonObject? {
        val envelope = runCatching {
            Json.parseToJsonElement(bytes.decodeToString())
                as? JsonObject
        }.getOrNull() ?: return null
        val keyId = (envelope["key_id"] as? JsonPrimitive)
            ?.content ?: return null
        val key = trustedKeys[keyId]?.let {
            runCatching { Base64.getDecoder().decode(it) }
                .getOrNull()
        } ?: return null
        val payload = (envelope["payload"] as? JsonPrimitive)
            ?.content?.let {
                runCatching { Base64.getDecoder().decode(it) }
                    .getOrNull()
            } ?: return null
        val signature = (envelope["sig"] as? JsonPrimitive)
            ?.content?.let {
                runCatching { Base64.getDecoder().decode(it) }
                    .getOrNull()
            } ?: return null
        if (signature.size != 64 || key.size != 32) return null
        val ok = runCatching {
            Ed25519.verify(
                signature, 0, key, 0, payload, 0, payload.size,
            )
        }.getOrDefault(false)
        if (!ok) return null
        val manifest = runCatching {
            Json.parseToJsonElement(payload.decodeToString())
                as? JsonObject
        }.getOrNull() ?: return null
        val schema = (manifest["schema"] as? JsonPrimitive)
            ?.content?.toIntOrNull() ?: return null
        if (schema > 1) return null
        if ((manifest["list"] as? JsonPrimitive)?.content !=
            listId
        ) {
            return null
        }
        return manifest
    }
}
