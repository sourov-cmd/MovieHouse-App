package dev.sourovstore.moviehouse.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * MH TUBE — SYNC, FIRST PIECE (owner, 2026-12-10 — queue step 5, sync screen)
 * =============================================================================
 * Flow's SyncScreen pairs two devices over the same Wi-Fi with a QR code —
 * a live LAN WebSocket session, HPKE-encrypted, with a 6-digit check on both
 * screens and a per-collection merge (their sync/ folder, ~7,000 lines:
 * QrCodec, WsServer/WsClient, SyncCrypto, SyncManager, SyncApplier, the
 * CRDT mergers). That live pairing is the next piece: this app has no LAN
 * server, no camera scan and no key exchange yet, and none of it is built
 * here — the Sync screen says so plainly instead of pretending at a QR.
 *
 * What this piece IS, in our own code: a versioned copy of everything MH
 * Tube keeps on this device — follows, liked Shorts, history, local
 * playlists, notes, watch-time sessions — as one JSON file
 * ("MH-TUBE-SYNC/1"), sent to another device through the system share
 * sheet and merged in there from the file picker. No account, no server,
 * no password ever leaves the phone: the file holds only the viewer's own
 * Tube lists. The merge rules are the honest ones, stated here and shown
 * on the screen before anything is applied:
 *
 * - Follows / liked Shorts: a union by id; a name, title or poster the
 *   other device has and this one lacks is filled in, this device's own
 *   values are never overwritten.
 * - History: a union by video; the newer watched time wins.
 * - Playlists: matched by id; a list this device does not have is created
 *   with its name — "(copy)" added when another list already has that
 *   name; its videos union by video id.
 * - Notes: one note per target, the newer edit wins.
 * - Watch-time sessions: sessions this device has never seen are added.
 * - Settings, the equalizer pick and notifications are NOT in the file:
 *   settings and the equalizer belong to this phone, notifications are
 *   rebuilt by checking the followed channels. The receiving screen says
 *   so, so nothing is silently left behind.
 *
 * The codec is pure Kotlin over kotlinx.serialization (the TubeClient
 * dependency) — no Android, no store calls inside encode/decode/plan — so
 * the round-trip and the plan are checked by plain unit tests. Applying
 * goes through the stores' own merge functions, which own persistence.
 */
data class TubeSyncBackup(
    val exportedAt: Long,
    val follows: List<TubeChannel>,
    val likes: List<TubeVideo>,
    val history: List<TubeHistoryEntry>,
    val playlists: List<TubeLocalPlaylist>,
    val playlistItems: List<TubeLocalPlaylistItem>,
    val notes: List<TubeNote>,
    val sessions: List<TubeWatchSession>,
)

/** What one backup would change on this device — the consent summary. */
data class TubeSyncPlan(
    val follows: Int,
    val likes: Int,
    val history: Int,
    val playlists: Int,
    val playlistItems: Int,
    val notes: Int,
    val sessions: Int,
) {
    val total: Int get() = follows + likes + history + playlists + playlistItems + notes + sessions
    val isEmpty: Boolean get() = total == 0
}

object TubeSyncCodec {
    const val APP = "mh-tube-sync"
    const val VERSION = 1

    /** This device's Tube data, as a backup — what the Send action shares. */
    fun snapshot(): TubeSyncBackup = TubeSyncBackup(
        exportedAt = System.currentTimeMillis(),
        follows = TubeFollowStore.followedChannels(),
        likes = TubeLikeStore.likedVideos(),
        history = TubeHistoryStore.history,
        playlists = TubePlaylistStore.playlists,
        playlistItems = TubePlaylistStore.allItems(),
        notes = TubeNoteStore.notes,
        sessions = TubeWatchStatsStore.sessions,
    )

    /** A backup as one JSON string — the file the share sheet sends. */
    fun encode(backup: TubeSyncBackup): String = buildJsonObject {
        put("app", APP)
        put("version", VERSION)
        put("exportedAt", backup.exportedAt)
        put("follows", buildJsonArray {
            backup.follows.forEach { ch ->
                add(buildJsonObject {
                    put("id", ch.channelId)
                    put("name", ch.name)
                })
            }
        })
        put("likes", buildJsonArray {
            backup.likes.forEach { v ->
                add(buildJsonObject {
                    put("id", v.videoId)
                    put("title", v.title)
                    put("poster", v.thumbnailUrl ?: "")
                })
            }
        })
        put("history", buildJsonArray {
            backup.history.forEach { e ->
                add(buildJsonObject {
                    put("id", e.videoId)
                    put("title", e.title)
                    put("channel", e.channelName)
                    put("poster", e.thumbnailUrl ?: "")
                    put("at", e.watchedAt)
                })
            }
        })
        put("playlists", buildJsonArray {
            backup.playlists.forEach { list ->
                add(buildJsonObject {
                    put("id", list.playlistId)
                    put("name", list.name)
                    put("createdAt", list.createdAt)
                })
            }
        })
        put("playlistItems", buildJsonArray {
            backup.playlistItems.forEach { item ->
                add(buildJsonObject {
                    put("list", item.playlistId)
                    put("id", item.videoId)
                    put("title", item.title)
                    put("channel", item.channelName)
                    put("poster", item.thumbnailUrl ?: "")
                    put("at", item.addedAt)
                })
            }
        })
        put("notes", buildJsonArray {
            backup.notes.forEach { note ->
                add(buildJsonObject {
                    put("kind", note.kind.name)
                    put("target", note.targetId)
                    put("text", note.text)
                    put("at", note.updatedAt)
                    put("title", note.subject?.title ?: "")
                    put("channel", note.subject?.channelName ?: "")
                    put("channelId", note.subject?.channelId ?: "")
                    put("poster", note.subject?.thumbnailUrl ?: "")
                    put("seconds", note.subject?.durationSeconds ?: 0L)
                })
            }
        })
        put("sessions", buildJsonArray {
            backup.sessions.forEach { s ->
                add(buildJsonObject {
                    put("id", s.videoId)
                    put("title", s.title)
                    put("channel", s.channelName)
                    put("poster", s.thumbnailUrl ?: "")
                    put("seconds", s.secondsWatched)
                    put("at", s.startedAt)
                    put("song", s.isSong)
                })
            }
        })
    }.toString()

    /**
     * Reads a backup back. Null when the text is not JSON, not a Tube
     * backup, or a version this build does not know — a broken row inside
     * a good file is dropped, never fatal to the rest of it.
     */
    fun decode(text: String): TubeSyncBackup? {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return null
        if (root.str("app") != APP) return null
        if (root.long("version") != VERSION.toLong()) return null
        val listIds = root.arr("playlists").orEmpty()
            .mapNotNull { it.jsonObject.str("id") }.toSet()
        return TubeSyncBackup(
            exportedAt = root.long("exportedAt") ?: 0L,
            follows = root.arr("follows").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TubeChannel(
                    channelId = id,
                    name = o.str("name") ?: "",
                    thumbnailUrl = null,
                    subscriberText = null,
                    videoCountText = null,
                )
            },
            likes = root.arr("likes").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                TubeVideo(
                    videoId = id,
                    title = o.str("title") ?: "",
                    channelName = "",
                    channelId = null,
                    thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                    durationText = null,
                    viewCountText = null,
                    publishedText = null,
                    isShort = true,
                )
            },
            history = root.arr("history").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeHistoryEntry(
                    videoId = id,
                    title = o.str("title") ?: "",
                    channelName = o.str("channel") ?: "",
                    thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                    watchedAt = at,
                )
            },
            playlists = root.arr("playlists").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val at = o.long("createdAt") ?: return@mapNotNull null
                TubeLocalPlaylist(
                    playlistId = id,
                    name = o.str("name") ?: "",
                    createdAt = at,
                )
            },
            playlistItems = root.arr("playlistItems").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val list = o.str("list")?.takeIf { it in listIds } ?: return@mapNotNull null
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeLocalPlaylistItem(
                    playlistId = list,
                    videoId = id,
                    title = o.str("title") ?: "",
                    channelName = o.str("channel") ?: "",
                    thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                    addedAt = at,
                )
            },
            notes = root.arr("notes").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val kind = TubeNoteKind.entries.firstOrNull { it.name == o.str("kind") }
                    ?: return@mapNotNull null
                val target = o.str("target")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val text = o.str("text") ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                val subject = if ((o.str("title") ?: "").isBlank() &&
                    (o.str("channel") ?: "").isBlank()
                ) {
                    null
                } else {
                    TubeNoteSubject(
                        title = o.str("title") ?: "",
                        channelName = o.str("channel") ?: "",
                        channelId = o.str("channelId") ?: "",
                        thumbnailUrl = o.str("poster") ?: "",
                        durationSeconds = o.long("seconds") ?: 0L,
                    )
                }
                TubeNote(
                    kind = kind,
                    targetId = target,
                    text = text,
                    updatedAt = at,
                    subject = subject,
                )
            },
            sessions = root.arr("sessions").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val seconds = o.long("seconds") ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeWatchSession(
                    videoId = id,
                    title = o.str("title") ?: "",
                    channelName = o.str("channel") ?: "",
                    thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                    secondsWatched = seconds,
                    startedAt = at,
                    isSong = o.bool("song") ?: false,
                )
            },
        )
    }

    /**
     * What [incoming] would change on a device holding [current] — the
     * consent summary, computed without touching anything. The counts
     * mirror the stores' merge rules exactly: a follow or like counts
     * when it is new or fills a blank name/title/poster; a history row
     * when it is new or newer; a playlist when its id is new; an item
     * when its (list, video) is new and its list is in the backup; a note
     * when it is new or newer; a session when its (video, started-at) is
     * new.
     */
    fun plan(incoming: TubeSyncBackup, current: TubeSyncBackup): TubeSyncPlan {
        val curFollows = current.follows.associateBy { it.channelId }
        val curLikes = current.likes.associateBy { it.videoId }
        val curHistory = current.history.associateBy { it.videoId }
        val curLists = current.playlists.associateBy { it.playlistId }
        val curItems = current.playlistItems
            .map { it.playlistId to it.videoId }.toSet()
        val curNotes = current.notes.associateBy { it.key }
        val curSessions = current.sessions
            .map { it.videoId to it.startedAt }.toSet()
        val incomingListIds = incoming.playlists.map { it.playlistId }.toSet()
        return TubeSyncPlan(
            follows = incoming.follows.count { ch ->
                val ours = curFollows[ch.channelId]
                ours == null || (ours.name.isBlank() && ch.name.isNotBlank())
            },
            likes = incoming.likes.count { v ->
                val ours = curLikes[v.videoId]
                ours == null ||
                    (ours.title.isBlank() && v.title.isNotBlank()) ||
                    (ours.thumbnailUrl.isNullOrBlank() && !v.thumbnailUrl.isNullOrBlank())
            },
            history = incoming.history.count { e ->
                val ours = curHistory[e.videoId]
                ours == null || e.watchedAt > ours.watchedAt
            },
            // A new list counts as one even when its name collides with a
            // list this device already has — the merge creates it as
            // "(copy)", it is still one new list.
            playlists = incoming.playlists.count { it.playlistId !in curLists },
            playlistItems = incoming.playlistItems.count { item ->
                item.playlistId in incomingListIds &&
                    item.playlistId to item.videoId !in curItems
            },
            notes = incoming.notes.count { note ->
                val ours = curNotes[note.key]
                ours == null || note.updatedAt > ours.updatedAt
            },
            sessions = incoming.sessions.count {
                it.videoId to it.startedAt !in curSessions
            },
        )
    }

    /**
     * Applies [incoming] to this device through the stores' merge
     * functions, and returns what actually changed — the Done summary.
     * Nothing here touches settings, the equalizer or notifications.
     */
    fun apply(incoming: TubeSyncBackup): TubeSyncPlan = TubeSyncPlan(
        follows = TubeFollowStore.merge(incoming.follows),
        likes = TubeLikeStore.merge(incoming.likes),
        history = TubeHistoryStore.merge(incoming.history),
        playlists = TubePlaylistStore.mergeLists(incoming.playlists),
        playlistItems = TubePlaylistStore.mergeItems(incoming.playlistItems),
        notes = TubeNoteStore.merge(incoming.notes),
        sessions = TubeWatchStatsStore.merge(incoming.sessions),
    )

    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.content

    private fun JsonObject.long(key: String): Long? = str(key)?.toLongOrNull()

    private fun JsonObject.bool(key: String): Boolean? = str(key)?.toBooleanStrictOrNull()

    private fun JsonObject.arr(key: String): JsonArray? = get(key) as? JsonArray
}
