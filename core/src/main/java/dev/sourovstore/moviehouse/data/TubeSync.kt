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
 * a live LAN session with a 6-digit check on both screens and a
 * per-collection merge (their sync/ folder, ~7,000 lines). MH Tube's live
 * pairing landed 2026-12-11 ([TubeLanSync] + the Sync screen's live
 * section) and carries this same backup, sealed, both ways; this codec is
 * the copy both routes share.
 *
 * What this piece IS, in our own code: a versioned copy of everything MH
 * Tube keeps on this device — follows, liked Shorts, history, local
 * playlists, notes, watch-time sessions, since version 2 (2026-12-12)
 * liked/disliked videos, liked songs and saved albums/playlists, and
 * since version 3 (2026-12-12) hidden videos and channels, recent
 * searches and the recognition history — as
 * one JSON file ("MH-TUBE-SYNC/3"), sent to another device through the
 * system share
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
 * - Liked/disliked videos: a union by video; a mark this device already
 *   holds stands (no marked-at time is kept to judge a conflict by).
 * - Liked songs / saved collections: a union by id (an album and a
 *   playlist with the same id are two collections); blank fields are
 *   filled from the other device, this device's own values are never
 *   overwritten, and the newer liked-at / saved-at time is kept, so
 *   the newest-first order survives the move. Both lists keep their
 *   store caps, oldest falling off.
 * - Hidden videos / channels: a union by id, this device's order and
 *   channel names standing, a blank name filled from the copy; both
 *   lists keep their store caps, oldest falling off.
 * - Recent searches: this device's list and order stand first — no
 *   searched-at time is kept to interleave the two lists by — and
 *   searches only the other device made join after it, capped.
 * - Recognition history: a union by song, the newer recognition
 *   standing with its blanks filled from the older row, newest
 *   first, capped.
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
    // Version 2 additions; a version 1 copy simply lacks them.
    val reactions: List<TubeReactionEntry> = emptyList(),
    val likedSongs: List<TubeLikedSong> = emptyList(),
    val savedCollections: List<TubeSavedCollection> = emptyList(),
    // Version 3 additions; a version 1 or 2 copy simply lacks them.
    val hiddenVideos: List<String> = emptyList(),
    val hiddenChannels: List<TubeChannel> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val recognitionHistory: List<TubeRecognizedSong> = emptyList(),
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
    val reactions: Int = 0,
    val likedSongs: Int = 0,
    val savedCollections: Int = 0,
    val hiddenVideos: Int = 0,
    val hiddenChannels: Int = 0,
    val recentSearches: Int = 0,
    val recognitionHistory: Int = 0,
) {
    val total: Int
        get() = follows + likes + history + playlists + playlistItems + notes + sessions +
            reactions + likedSongs + savedCollections + hiddenVideos + hiddenChannels +
            recentSearches + recognitionHistory
    val isEmpty: Boolean get() = total == 0
}

object TubeSyncCodec {
    const val APP = "mh-tube-sync"
    const val VERSION = 3

    /** The oldest copy this build still reads — version 1 has no
     *  reactions, liked songs or saved collections in it, and version
     *  2 has no hides, recent searches or recognition history. */
    const val OLDEST_VERSION = 1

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
        reactions = TubeReactionStore.reactionEntries(),
        likedSongs = TubeMusicSaveStore.likedSongsWithTime(),
        savedCollections = TubeMusicSaveStore.collections,
        hiddenVideos = TubeHiddenStore.hiddenVideoIds,
        hiddenChannels = TubeHiddenStore.hiddenChannels.map { (id, name) ->
            TubeChannel(
                channelId = id,
                name = name,
                thumbnailUrl = null,
                subscriberText = null,
                videoCountText = null,
            )
        },
        recentSearches = TubeRecentSearchStore.recent,
        recognitionHistory = TubeRecognitionStore.history,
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
                    put("music", list.isMusic)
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
        put("reactions", buildJsonArray {
            backup.reactions.forEach { entry ->
                add(buildJsonObject {
                    put("id", entry.videoId)
                    put("mark", entry.reaction.name)
                })
            }
        })
        put("likedSongs", buildJsonArray {
            backup.likedSongs.forEach { entry ->
                val song = entry.song
                add(buildJsonObject {
                    put("id", song.videoId)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album", song.album ?: "")
                    put("poster", song.thumbnailUrl ?: "")
                    put("duration", song.durationText ?: "")
                    put("artistId", song.artistBrowseId ?: "")
                    put("albumId", song.albumBrowseId ?: "")
                    put("video", song.isVideo)
                    put("at", entry.likedAt)
                })
            }
        })
        put("savedCollections", buildJsonArray {
            backup.savedCollections.forEach { entry ->
                add(buildJsonObject {
                    put("kind", entry.kind.name)
                    put("id", entry.id)
                    put("title", entry.title)
                    put("subtitle", entry.subtitle)
                    put("poster", entry.thumbnailUrl ?: "")
                    put("at", entry.savedAt)
                })
            }
        })
        put("hiddenVideos", buildJsonArray {
            backup.hiddenVideos.forEach { add(JsonPrimitive(it)) }
        })
        put("hiddenChannels", buildJsonArray {
            backup.hiddenChannels.forEach { ch ->
                add(buildJsonObject {
                    put("id", ch.channelId)
                    put("name", ch.name)
                })
            }
        })
        put("recentSearches", buildJsonArray {
            backup.recentSearches.forEach { add(JsonPrimitive(it)) }
        })
        put("recognitionHistory", buildJsonArray {
            backup.recognitionHistory.forEach { song ->
                add(buildJsonObject {
                    put("track", song.trackId)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album", song.album ?: "")
                    put("cover", song.coverArtUrl ?: "")
                    put("youtube", song.youtubeVideoId ?: "")
                    put("at", song.recognizedAt)
                })
            }
        })
    }.toString()

    /**
     * Reads a backup back. Null when the text is not JSON, not a Tube
     * backup, or a version this build does not know — a broken row inside
     * a good file is dropped, never fatal to the rest of it. A version 1
     * or 2 copy still reads: it simply carries none of the lists its
     * version did not have yet.
     */
    fun decode(text: String): TubeSyncBackup? {
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: return null
        if (root.str("app") != APP) return null
        val version = root.long("version") ?: return null
        if (version < OLDEST_VERSION || version > VERSION) return null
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
                    isMusic = o.bool("music") ?: false,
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
            reactions = root.arr("reactions").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val reaction = TubeReaction.entries.firstOrNull { it.name == o.str("mark") }
                    ?: return@mapNotNull null
                TubeReactionEntry(videoId = id, reaction = reaction)
            },
            likedSongs = root.arr("likedSongs").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeLikedSong(
                    song = TubeSong(
                        videoId = id,
                        title = o.str("title") ?: "",
                        artist = o.str("artist") ?: "",
                        album = o.str("album")?.takeIf { it.isNotBlank() },
                        thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                        durationText = o.str("duration")?.takeIf { it.isNotBlank() },
                        artistBrowseId = o.str("artistId")?.takeIf { it.isNotBlank() },
                        albumBrowseId = o.str("albumId")?.takeIf { it.isNotBlank() },
                        isVideo = o.bool("video") ?: false,
                    ),
                    likedAt = at,
                )
            },
            savedCollections = root.arr("savedCollections").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val kind = TubeSavedCollectionKind.entries
                    .firstOrNull { it.name == o.str("kind") } ?: return@mapNotNull null
                val id = o.str("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeSavedCollection(
                    kind = kind,
                    id = id,
                    title = o.str("title") ?: "",
                    subtitle = o.str("subtitle") ?: "",
                    thumbnailUrl = o.str("poster")?.takeIf { it.isNotBlank() },
                    savedAt = at,
                )
            },
            hiddenVideos = root.arr("hiddenVideos").orEmpty().mapNotNull { el ->
                (el as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?.takeIf { it.isNotBlank() }
            },
            hiddenChannels = root.arr("hiddenChannels").orEmpty().mapNotNull { el ->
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
            recentSearches = root.arr("recentSearches").orEmpty().mapNotNull { el ->
                (el as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?.takeIf { it.isNotBlank() }
            },
            recognitionHistory = root.arr("recognitionHistory").orEmpty().mapNotNull { el ->
                val o = el.jsonObject
                val title = o.str("title")?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val at = o.long("at") ?: return@mapNotNull null
                TubeRecognizedSong(
                    trackId = o.str("track") ?: "",
                    title = title,
                    artist = o.str("artist") ?: "",
                    album = o.str("album")?.takeIf { it.isNotBlank() },
                    coverArtUrl = o.str("cover")?.takeIf { it.isNotBlank() },
                    youtubeVideoId = o.str("youtube")?.takeIf { it.isNotBlank() },
                    recognizedAt = at,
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
     * new. The version 2 collections count through the same pure merge
     * functions the stores apply, so the plan and the Done summary
     * cannot drift apart: a reaction counts when this device holds no
     * mark for that video; a liked song or saved collection when the
     * merge would add it, fill a blank field, or move its stamp — and
     * only while it stands inside the store's cap. The version 3 lists
     * count the same way through their pure merges: a hide, a recent
     * search or a recognised song counts when the merge would add it
     * or fill a blank it holds, inside its cap.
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
            reactions = mergeReactions(
                current.reactions.associate { it.videoId to it.reaction },
                incoming.reactions,
            ).count { (id, reaction) ->
                current.reactions.none { it.videoId == id && it.reaction == reaction }
            },
            likedSongs = mergeLikedSongs(current.likedSongs, incoming.likedSongs)
                .count { merged ->
                    current.likedSongs.firstOrNull {
                        it.song.videoId == merged.song.videoId
                    } != merged
                },
            savedCollections = mergeSavedCollections(
                current.savedCollections,
                incoming.savedCollections,
            ).count { merged ->
                current.savedCollections.firstOrNull {
                    it.kind == merged.kind && it.id == merged.id
                } != merged
            },
            hiddenVideos = mergeHiddenVideos(
                current.hiddenVideos,
                incoming.hiddenVideos,
            ).count { it !in current.hiddenVideos },
            hiddenChannels = mergeHiddenChannels(
                current.hiddenChannels.associate { it.channelId to it.name },
                incoming.hiddenChannels,
            ).count { (id, name) ->
                current.hiddenChannels.none { it.channelId == id && it.name == name }
            },
            recentSearches = TubeRecentSearches.merge(
                current.recentSearches,
                incoming.recentSearches,
            ).count { q ->
                current.recentSearches.none { it.equals(q, ignoreCase = true) }
            },
            recognitionHistory = mergeRecognitionHistory(
                current.recognitionHistory,
                incoming.recognitionHistory,
            ).count { merged ->
                current.recognitionHistory.firstOrNull { it.key == merged.key } != merged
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
        reactions = TubeReactionStore.merge(incoming.reactions),
        likedSongs = TubeMusicSaveStore.mergeLiked(incoming.likedSongs),
        savedCollections = TubeMusicSaveStore.mergeCollections(incoming.savedCollections),
        hiddenVideos = TubeHiddenStore.mergeVideos(incoming.hiddenVideos),
        hiddenChannels = TubeHiddenStore.mergeChannels(incoming.hiddenChannels),
        recentSearches = TubeRecentSearchStore.merge(incoming.recentSearches),
        recognitionHistory = TubeRecognitionStore.merge(incoming.recognitionHistory),
    )

    private fun JsonObject.str(key: String): String? =
        (get(key) as? JsonPrimitive)?.content

    private fun JsonObject.long(key: String): Long? = str(key)?.toLongOrNull()

    private fun JsonObject.bool(key: String): Boolean? = str(key)?.toBooleanStrictOrNull()

    private fun JsonObject.arr(key: String): JsonArray? = get(key) as? JsonArray
}
