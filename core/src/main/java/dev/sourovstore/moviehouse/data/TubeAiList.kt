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
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

    /** One channel or artist the filter hid, first time it hid. */
    data class HiddenEntry(
        val id: String,
        val name: String,
        val firstHiddenAtMs: Long,
    )

    @Volatile
    var hiddenChannels: List<HiddenEntry> = emptyList()
        private set

    @Volatile
    var hiddenArtists: List<HiddenEntry> = emptyList()
        private set

    /** When counting started; 0 before the first hide. */
    @Volatile
    var hiddenSinceMs: Long = 0L
        private set

    /** The stored custom source, exactly as entered (blank = Flow's). */
    @Volatile
    var sourceUrlInput: String = ""
        private set

    @Volatile
    var sourceKeyInput: String = ""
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
        sourceUrlInput = sp.getString("source_url", "") ?: ""
        sourceKeyInput = sp.getString("source_key", "") ?: ""
        fun entries(key: String): List<HiddenEntry> =
            sp.getString(key, null)
                ?.split('\n')?.filter { it.isNotBlank() }
                ?.mapNotNull { line ->
                    val parts = line.split('\t')
                    if (parts.size < 3) {
                        null
                    } else {
                        HiddenEntry(
                            parts[0],
                            parts[1],
                            parts[2].toLongOrNull() ?: 0L,
                        )
                    }
                }
                ?.sortedByDescending { it.firstHiddenAtMs }
                .orEmpty()
        hiddenChannels = entries("hidden_channels")
        hiddenArtists = entries("hidden_artists")
        hiddenSinceMs = sp.getLong("hidden_since", 0L)
    }

    /** Where the list comes from: the custom server, else Flow's. */
    private fun baseUrl(): String =
        normalizeUrl(sourceUrlInput) ?: BASE

    /** Shown in Settings: the custom host, or Flow's own name. */
    fun sourceLabel(): String {
        val url = normalizeUrl(sourceUrlInput) ?: return "Flow"
        return url.toHttpUrlOrNull()?.host ?: url
    }

    /** An https URL with a trailing slash, or null (Flow's rule). */
    private fun normalizeUrl(input: String): String? {
        val url = input.trim().toHttpUrlOrNull() ?: return null
        if (!url.isHttps || url.query != null ||
            url.fragment != null
        ) {
            return null
        }
        val text = url.toString()
        return if (text.endsWith("/")) text else "$text/"
    }

    /**
     * An Ed25519 public key as PEM or raw 32 bytes in base64; a PEM
     * body is SubjectPublicKeyInfo, a fixed 12-byte prefix then key.
     */
    private fun decodeKey(input: String): ByteArray? {
        val body = input.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("-----") }
            .joinToString("")
        val bytes = runCatching {
            Base64.getDecoder().decode(body)
        }.getOrNull() ?: return null
        val prefix = byteArrayOf(
            0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65,
            0x70, 0x03, 0x21, 0x00,
        )
        return when {
            bytes.size == 32 -> bytes
            bytes.size == prefix.size + 32 &&
                bytes.copyOf(prefix.size).contentEquals(prefix) ->
                bytes.copyOfRange(prefix.size, bytes.size)
            else -> null
        }
    }

    /**
     * Saves a custom source, or goes back to Flow's mirror when the
     * URL is blank. False, saving nothing, when the URL is not https
     * or the key is not an Ed25519 public key. A changed source
     * starts empty: the old list never filters for it.
     */
    fun setSource(url: String, key: String): Boolean {
        if (!::sp.isInitialized) return false
        if (url.isBlank()) {
            if (sourceUrlInput.isBlank() &&
                sourceKeyInput.isBlank()
            ) {
                return true
            }
            sp.edit().remove("source_url").remove("source_key")
                .apply()
            clearLists()
            load()
            return true
        }
        val normalized = normalizeUrl(url) ?: return false
        if (key.isNotBlank() && decodeKey(key) == null) {
            return false
        }
        val isDefault = normalized == BASE && key.isBlank()
        val newUrl = if (isDefault) "" else normalized
        val newKey = if (isDefault) "" else key.trim()
        if (newUrl == sourceUrlInput && newKey == sourceKeyInput) {
            return true
        }
        sp.edit().putString("source_url", newUrl)
            .putString("source_key", newKey).apply()
        clearLists()
        load()
        return true
    }

    private fun clearLists() {
        sp.edit()
            .remove("block_ids").remove("warn_ids")
            .remove("block_handles").remove("warn_handles")
            .remove("music_block_ids")
            .remove("music_block_handles")
            .remove("updated_at")
            .apply()
    }

    /** The filter hid this channel; distinct ids count once. */
    fun recordChannel(id: String?, name: String) =
        record(id, name, channel = true)

    fun recordArtist(id: String?, name: String) =
        record(id, name, channel = false)

    private fun record(id: String?, name: String, channel: Boolean) {
        if (id.isNullOrBlank() || !::sp.isInitialized) return
        val current = if (channel) hiddenChannels else hiddenArtists
        val known = current.firstOrNull { it.id == id }
        if (known != null &&
            (known.name.isNotBlank() || name.isBlank())
        ) {
            return
        }
        val now = System.currentTimeMillis()
        val clean = name.replace('\t', ' ').replace('\n', ' ')
        val updated = if (known == null) {
            current + HiddenEntry(id, clean, now)
        } else {
            current.map {
                if (it.id == id) it.copy(name = clean) else it
            }
        }
        if (hiddenSinceMs == 0L) hiddenSinceMs = now
        if (channel) {
            hiddenChannels = updated
                .sortedByDescending { it.firstHiddenAtMs }
        } else {
            hiddenArtists = updated
                .sortedByDescending { it.firstHiddenAtMs }
        }
        fun encode(list: List<HiddenEntry>): String =
            list.joinToString("\n") {
                it.id + "\t" + it.name + "\t" +
                    it.firstHiddenAtMs
            }
        sp.edit()
            .putString("hidden_channels", encode(hiddenChannels))
            .putString("hidden_artists", encode(hiddenArtists))
            .putLong("hidden_since", hiddenSinceMs)
            .apply()
    }

    /** Starts counting again from the next hide. */
    fun resetHidden() {
        hiddenChannels = emptyList()
        hiddenArtists = emptyList()
        hiddenSinceMs = 0L
        if (::sp.isInitialized) {
            sp.edit().remove("hidden_channels")
                .remove("hidden_artists")
                .remove("hidden_since").apply()
        }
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
        if (channelId != null &&
            (channelId in allowedIds ||
                channelId in TubeFollowStore.followedIds)
        ) {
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
        artistId != null && artistId !in allowedIds &&
            artistId !in TubeFollowStore.followedIds &&
            artistId in musicBlockIds

    /**
     * Flow's blocksChannel: with Hide AI channels on, a block-list
     * channel is left out of the surface asking, and the hide is
     * counted against that channel (distinct ids once). A
     * subscribed or allowed channel is never hidden. Labels and
     * banners use [verdict] instead and never count.
     */
    fun hidesChannel(channelId: String?, channelName: String): Boolean {
        if (!TubeSettingsStore.aiListBlock) return false
        if (verdict(channelId, null) != 2) return false
        recordChannel(channelId, channelName)
        return true
    }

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
        .tubeProxy()

    private fun get(path: String): ByteArray? = runCatching {
        client.newCall(
            Request.Builder().url(baseUrl() + path).build(),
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
        // A custom source with its own key trusts only that key;
        // without one it must serve files Flow's key signed.
        val key = decodeKey(sourceKeyInput)
            ?: trustedKeys[keyId]?.let {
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

