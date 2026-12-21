package dev.sourovstore.moviehouse.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * MH Tube's own app-data backup file (Flow's Backup & restore, own
 * format in own code): every Tube store's SharedPreferences in one
 * JSON document, each value carrying its type so a restore writes it
 * back exactly as it stood.
 *
 * Secrets never enter the file: any key naming a token, secret,
 * password, API key, session or webhook is left out (the sealed
 * proxy password, the scrobble credentials, the translation key),
 * and a restore keeps whatever secrets this phone already holds.
 * The download folder is this phone's own grant, so it stays out
 * too. A file naming another app, another version, an unknown
 * store or a secret key is refused or trimmed, never trusted.
 */
object TubeBackup {

    const val VERSION = 1

    /** Every Tube store file the backup holds, by prefs name. */
    val PREFS = listOf(
        "mh_tube_settings",
        "mh_tube_follows",
        "mh_tube_history",
        "mh_tube_playlists",
        "mh_tube_likes",
        "mh_tube_reactions",
        "mh_tube_music_saves",
        "mh_tube_notes",
        "mh_tube_notifications",
        "mh_tube_hidden",
        "mh_tube_interest",
        "mh_tube_recent_search",
        "mh_tube_watch_stats",
        "mh_tube_eq",
        "mh_tube_ailist",
        "mh_tube_local_media",
        "tube_download_collections",
    )

    private val SECRET_WORDS = listOf(
        "token", "secret", "password", "api_key", "session", "webhook",
    )

    private val DEVICE_KEYS = setOf(
        "download_location_tree",
        "download_location_name",
    )

    /** True for a key that must never leave this phone in a file. */
    fun isExcludedKey(key: String): Boolean {
        val name = key.lowercase()
        return name in DEVICE_KEYS || SECRET_WORDS.any { it in name }
    }

    /** Reads every store on this phone, secrets left out. */
    fun snapshot(context: Context): Map<String, Map<String, Any>> =
        PREFS.associateWith { pref ->
            context.getSharedPreferences(pref, Context.MODE_PRIVATE)
                .all
                .filterKeys { !isExcludedKey(it) }
                .mapNotNull { (key, value) ->
                    when (value) {
                        is String, is Boolean, is Int, is Long, is Float ->
                            key to value
                        is Set<*> ->
                            key to value.filterIsInstance<String>().toSet()
                        else -> null
                    }
                }
                .toMap()
        }

    /** The backup document for [snapshot], made at [createdAt]. */
    fun encode(snapshot: Map<String, Map<String, Any>>, createdAt: Long): String =
        buildJsonObject {
            put("app", "mh_tube")
            put("version", VERSION)
            put("createdAt", createdAt)
            putJsonObject("prefs") {
                for ((pref, values) in snapshot) {
                    if (pref !in PREFS) continue
                    putJsonObject(pref) {
                        for ((key, value) in values) {
                            if (isExcludedKey(key)) continue
                            putJsonObject(key) {
                                when (value) {
                                    is String -> {
                                        put("t", "s"); put("v", value)
                                    }
                                    is Boolean -> {
                                        put("t", "b"); put("v", value)
                                    }
                                    is Int -> {
                                        put("t", "i"); put("v", value)
                                    }
                                    is Long -> {
                                        put("t", "l"); put("v", value)
                                    }
                                    is Float -> {
                                        put("t", "f"); put("v", value.toDouble())
                                    }
                                    is Set<*> -> {
                                        put("t", "ss")
                                        putJsonArray("v") {
                                            value.filterIsInstance<String>()
                                                .sorted()
                                                .forEach { add(JsonPrimitive(it)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }.toString()

    /**
     * The snapshot inside [text], or null when it is not an MH Tube
     * backup this build can read. Unknown stores and secret keys
     * inside the file are dropped, never restored.
     */
    fun decode(text: String): Map<String, Map<String, Any>>? {
        val root = runCatching {
            Json.parseToJsonElement(text).jsonObject
        }.getOrNull() ?: return null
        if (root["app"]?.jsonPrimitive?.contentOrNull != "mh_tube") return null
        if (root["version"]?.jsonPrimitive?.intOrNull != VERSION) return null
        val prefs = root["prefs"] as? JsonObject ?: return null
        val out = mutableMapOf<String, Map<String, Any>>()
        for ((pref, element) in prefs) {
            if (pref !in PREFS) continue
            val values = element as? JsonObject ?: continue
            val kept = mutableMapOf<String, Any>()
            for ((key, entry) in values) {
                if (isExcludedKey(key)) continue
                val obj = entry as? JsonObject ?: continue
                val raw = obj["v"] ?: continue
                val value: Any? = when (obj["t"]?.jsonPrimitive?.contentOrNull) {
                    "s" -> (raw as? JsonPrimitive)?.contentOrNull
                    "b" -> (raw as? JsonPrimitive)?.booleanOrNull
                    "i" -> (raw as? JsonPrimitive)?.intOrNull
                    "l" -> (raw as? JsonPrimitive)?.longOrNull
                    "f" -> (raw as? JsonPrimitive)?.doubleOrNull?.toFloat()
                    "ss" -> (raw as? JsonArray)
                        ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        ?.toSet()
                    else -> null
                }
                if (value != null) kept[key] = value
            }
            out[pref] = kept
        }
        return out
    }

    /**
     * Writes [snapshot] over this phone's stores. Each store in the
     * file replaces what stands, except this phone's own secrets and
     * download folder, which are kept. Stores reload at once, so the
     * restored data stands without a restart. Returns how many
     * values were written.
     */
    fun restore(context: Context, snapshot: Map<String, Map<String, Any>>): Int {
        var written = 0
        for ((pref, values) in snapshot) {
            if (pref !in PREFS) continue
            val sp = context.getSharedPreferences(pref, Context.MODE_PRIVATE)
            val kept = sp.all.filterKeys { isExcludedKey(it) }
            val editor = sp.edit().clear()
            for ((key, value) in kept + values.filterKeys { !isExcludedKey(it) }) {
                when (value) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Set<*> -> editor.putStringSet(
                        key,
                        value.filterIsInstance<String>().toSet(),
                    )
                    else -> continue
                }
                written++
            }
            editor.apply()
        }
        reloadStores(context)
        return written
    }

    /** The video engine's own stores: stated taste, watch stats, hidden. */
    val ENGINE_PREFS = listOf(
        "mh_tube_interest",
        "mh_tube_watch_stats",
        "mh_tube_hidden",
    )

    /** The music engine's own stores: liked/saved music, AI lists. */
    val MUSIC_PREFS = listOf(
        "mh_tube_music_saves",
        "mh_tube_ailist",
    )

    const val KIND_APP_DATA = "app_data"
    const val KIND_ENGINE = "engine"
    const val KIND_MUSIC = "music_engine"

    /** Which stores a [kind] file holds, or null for an unknown kind. */
    fun prefsForKind(kind: String): List<String>? = when (kind) {
        KIND_APP_DATA -> PREFS
        KIND_ENGINE -> ENGINE_PREFS
        KIND_MUSIC -> MUSIC_PREFS
        else -> null
    }

    /**
     * One kind's document: only that kind's stores, tagged with the
     * kind so it can never restore into the wrong place.
     */
    fun encodeKind(
        snapshot: Map<String, Map<String, Any>>,
        kind: String,
        createdAt: Long,
    ): String {
        val allowed = prefsForKind(kind) ?: return encode(snapshot, createdAt)
        val trimmed = snapshot.filterKeys { it in allowed }
        val body = encode(trimmed, createdAt)
        return body.replaceFirst(
            "\"version\":$VERSION,",
            "\"version\":$VERSION,\"kind\":\"$kind\",",
        )
    }

    /**
     * The snapshot inside a [kind] file, or null when the file is not
     * that kind. App-data files written before kinds existed (no tag)
     * still read as app data.
     */
    fun decodeKind(text: String, kind: String): Map<String, Map<String, Any>>? {
        val root = runCatching {
            Json.parseToJsonElement(text).jsonObject
        }.getOrNull() ?: return null
        val tag = root["kind"]?.jsonPrimitive?.contentOrNull
        if (tag != null && tag != kind) return null
        if (tag == null && kind != KIND_APP_DATA) return null
        val decoded = decode(text) ?: return null
        val allowed = prefsForKind(kind) ?: return null
        return decoded.filterKeys { it in allowed }
    }

    /**
     * The master backup ZIP, Flow's entries: app_data.json holding
     * every store, engine_brain.json and music_brain.json holding
     * their own legs beside it.
     */
    fun encodeMaster(
        snapshot: Map<String, Map<String, Any>>,
        createdAt: Long,
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(out).use { zip ->
            fun entry(name: String, kind: String) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(
                    encodeKind(snapshot, kind, createdAt)
                        .toByteArray(Charsets.UTF_8),
                )
                zip.closeEntry()
            }
            entry("app_data.json", KIND_APP_DATA)
            entry("engine_brain.json", KIND_ENGINE)
            entry("music_brain.json", KIND_MUSIC)
        }
        return out.toByteArray()
    }

    /**
     * The merged snapshot inside a master ZIP, or null when it holds
     * no readable app data. Engine and music entries stand over the
     * app data's own copies of their stores.
     */
    fun decodeMaster(bytes: ByteArray): Map<String, Map<String, Any>>? {
        val entries = mutableMapOf<String, String>()
        runCatching {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        entries[entry.name.substringAfterLast('/')] =
                            zip.readBytes().toString(Charsets.UTF_8)
                    }
                    entry = zip.nextEntry
                }
            }
        }.getOrNull() ?: return null
        val appData = entries["app_data.json"]
            ?.let { decodeKind(it, KIND_APP_DATA) } ?: return null
        val merged = appData.toMutableMap()
        entries["engine_brain.json"]
            ?.let { decodeKind(it, KIND_ENGINE) }
            ?.forEach { (pref, values) -> merged[pref] = values }
        entries["music_brain.json"]
            ?.let { decodeKind(it, KIND_MUSIC) }
            ?.forEach { (pref, values) -> merged[pref] = values }
        return merged
    }

    /** Every store reads its file again, as at app start. */
    fun reloadStores(context: Context) {
        val ctx = context.applicationContext
        TubeSettingsStore.init(ctx)
        TubeFollowStore.init(ctx)
        TubeHistoryStore.init(ctx)
        TubePlaylistStore.init(ctx)
        TubeLikeStore.init(ctx)
        TubeReactionStore.init(ctx)
        TubeMusicSaveStore.init(ctx)
        TubeNoteStore.init(ctx)
        TubeNotificationStore.init(ctx)
        TubeHiddenStore.init(ctx)
        TubeInterestStore.init(ctx)
        TubeRecentSearchStore.init(ctx)
        TubeWatchStatsStore.init(ctx)
        TubeEqStore.init(ctx)
    }
}
