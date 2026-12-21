package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — LOCAL PLAYLISTS (owner, 2026-12-10 — queue step 5, playlist screen)
 * =============================================================================
 * The viewer's own playlists, kept on this phone — in the same
 * SharedPreferences + Compose-state style as [TubeHistoryStore]: MH Tube
 * signs into no YouTube account, so there is no YouTube-side list to create
 * or save into. A playlist is made on the watch page's Save action or from
 * the Library tab, a video is added to it from the same Save sheet, and the
 * Library tab lists it; the detail screen (ui.mode.MhTubeLocalPlaylist)
 * shows its videos numbered, in the order they were added.
 *
 * Two string sets, one entry per line, fields joined by [SEP] (a separator
 * no title, channel name or URL carries): a playlist is id, name,
 * created-at epoch millis; an item is playlist id, video id, title,
 * channel, poster URL, added-at epoch millis. The lists are the state, so
 * the Library tab and the Save sheet recompose the moment a list or a
 * video in it changes. A playlist is capped at [MAX_VIDEOS] videos and
 * the viewer at [MAX_PLAYLISTS] lists — a list is a kept list, not an
 * archive; the caps are stated, not silently enforced, by the callers.
 */
data class TubeLocalPlaylist(
    val playlistId: String,
    val name: String,
    val createdAt: Long,
    /** Flow's isMusic: a music list lives with the music,
     * never among the video playlists. */
    val isMusic: Boolean = false,
)

data class TubeLocalPlaylistItem(
    val playlistId: String,
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val addedAt: Long,
) {
    /** As a feed video, so the detail screen can reuse the playlist row shape. */
    fun toVideo(): TubeVideo = TubeVideo(
        videoId = videoId,
        title = title,
        channelName = channelName,
        channelId = null,
        thumbnailUrl = thumbnailUrl,
        durationText = null,
        viewCountText = null,
        publishedText = null,
    )
}

object TubePlaylistStore {
    private lateinit var sp: SharedPreferences

    /** The viewer's playlists, newest first, as Compose state. */
    var playlists: List<TubeLocalPlaylist> by mutableStateOf(emptyList())
        private set

    /** The viewer's video playlists, newest first (Flow's
     * user-created video playlists). */
    val videoPlaylists: List<TubeLocalPlaylist>
        get() = playlists.filterNot { it.isMusic }

    /** The viewer's music playlists, newest first (Flow's
     * user-created music playlists). */
    val musicPlaylists: List<TubeLocalPlaylist>
        get() = playlists.filter { it.isMusic }

    /** Every saved video in every list, as Compose state. */
    private var items: List<TubeLocalPlaylistItem> by mutableStateOf(emptyList())

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        playlists = sp.getStringSet(K_LISTS, emptySet()).orEmpty()
            .mapNotNull { decodeList(it) }
            .filterNot { isFixedList(it.playlistId) }
            .sortedByDescending { it.createdAt }
            .take(MAX_PLAYLISTS)
        items = sp.getStringSet(K_ITEMS, emptySet()).orEmpty()
            .mapNotNull { decodeItem(it) }
            .filter { item ->
                isFixedList(item.playlistId) ||
                    playlists.any { it.playlistId == item.playlistId }
            }
            .sortedBy { it.addedAt }
    }

    /** The fixed lists (Flow's Watch Later and Liked videos): they always
     * stand, are never created or deleted, and never count among the
     * viewer's own playlists. Their videos live with the rest. */
    const val WATCH_LATER_ID = "watch_later"
    const val LIKED_VIDEOS_ID = "liked_videos"
    const val SAVED_SHORTS_ID = "saved_shorts"

    fun isFixedList(playlistId: String): Boolean =
        playlistId == WATCH_LATER_ID || playlistId == LIKED_VIDEOS_ID ||
            playlistId == SAVED_SHORTS_ID

    fun playlistOf(playlistId: String): TubeLocalPlaylist? =
        tubeFixedListName(playlistId)?.let { name ->
            TubeLocalPlaylist(playlistId = playlistId, name = name, createdAt = 0L)
        } ?: playlists.firstOrNull { it.playlistId == playlistId }

    /** How many videos a list holds. */
    fun videoCount(playlistId: String): Int = items.count { it.playlistId == playlistId }

    /** The videos of one list, in the order they were added. */
    fun videosOf(playlistId: String): List<TubeVideo> =
        items.filter { it.playlistId == playlistId }.map { it.toVideo() }

    fun contains(playlistId: String, videoId: String): Boolean =
        items.any { it.playlistId == playlistId && it.videoId == videoId }

    /** True when the viewer already has [MAX_PLAYLISTS] lists — the callers say so. */
    fun isFull(): Boolean = playlists.size >= MAX_PLAYLISTS

    /**
     * Creates a list with this name. Null when the name is blank or the
     * viewer already has [MAX_PLAYLISTS] lists — the caller says so plainly.
     */
    fun create(name: String, isMusic: Boolean = false): TubeLocalPlaylist? {
        val clean = name.trim()
        if (clean.isBlank() || playlists.size >= MAX_PLAYLISTS) return null
        val list = TubeLocalPlaylist(
            playlistId = "lp_" + System.currentTimeMillis().toString(36) +
                "_" + System.nanoTime().toString(36),
            name = clean,
            createdAt = System.currentTimeMillis(),
            isMusic = isMusic,
        )
        playlists = (listOf(list) + playlists).take(MAX_PLAYLISTS)
        persist()
        return list
    }

    /** Deletes a list and every video saved in it. The videos themselves stay watchable.
     * A fixed list (Watch Later, Liked videos) is never deleted. */
    fun delete(playlistId: String) {
        if (isFixedList(playlistId)) return
        if (playlists.none { it.playlistId == playlistId }) return
        playlists = playlists.filterNot { it.playlistId == playlistId }
        items = items.filterNot { it.playlistId == playlistId }
        persist()
    }

    /**
     * Adds a video to a list. Nothing happens when the list does not exist,
     * the video is already in it, or the list already holds [MAX_VIDEOS].
     */
    fun add(playlistId: String, video: TubeVideo) {
        if (playlistOf(playlistId) == null) return
        if (contains(playlistId, video.videoId)) return
        if (videoCount(playlistId) >= MAX_VIDEOS) return
        items = items + TubeLocalPlaylistItem(
            playlistId = playlistId,
            videoId = video.videoId,
            title = video.title.ifBlank { "Untitled video" },
            channelName = video.channelName,
            thumbnailUrl = video.thumbnailUrl?.takeIf { it.isNotBlank() },
            addedAt = System.currentTimeMillis(),
        )
        persist()
    }

    /** Removes one video from a list. Nothing happens when it is not in it. */
    fun remove(playlistId: String, videoId: String) {
        if (!contains(playlistId, videoId)) return
        items = items.filterNot { it.playlistId == playlistId && it.videoId == videoId }
        persist()
    }

    /** Puts removed rows back with their added-at order (the sweep's Undo). */
    fun restoreItems(restored: List<TubeLocalPlaylistItem>) {
        val fresh = restored.filter { item ->
            playlistOf(item.playlistId) != null &&
                !contains(item.playlistId, item.videoId)
        }
        if (fresh.isEmpty()) return
        items = (items + fresh).sortedBy { it.addedAt }
        persist()
    }

    /** Every saved video in every list, for the Sync codec's snapshot. */
    fun allItems(): List<TubeLocalPlaylistItem> = items.toList()

    /**
     * Merges another device's lists in (the Sync screen, queue step 5):
     * a list this device does not have is created with its name — "(copy)"
     * (then "(copy 2)", ...) when another list already has that name.
     * Returns how many lists were created — the Sync screen's Done summary.
     * Lists are matched by id, never by name.
     */
    fun mergeLists(incoming: List<TubeLocalPlaylist>): Int {
        val before = playlists.associateBy { it.playlistId }
        val usedNames = playlists.map { it.name }.toMutableSet()
        val merged = playlists.toMutableList()
        incoming.forEach { list ->
            if (list.playlistId.isBlank() || list.playlistId in before ||
                isFixedList(list.playlistId)
            ) return@forEach
            val base = list.name.ifBlank { "Playlist" }
            var name = base
            var suffix = 0
            while (name in usedNames) {
                suffix++
                name = if (suffix == 1) "$base (copy)" else "$base (copy $suffix)"
            }
            merged.add(list.copy(name = name))
            usedNames.add(name)
        }
        val final = merged.sortedByDescending { it.createdAt }.take(MAX_PLAYLISTS)
        // Counted after the cap, so a list the cap dropped is not counted.
        val changed = final.count { it.playlistId !in before }
        if (changed == 0) return 0
        playlists = final
        persist()
        return changed
    }

    /**
     * Merges another device's saved videos in (the Sync screen, queue step
     * 5): a video not yet in its list is added, in the order it was added
     * there. Call after [mergeLists] — an item whose list this device does
     * not hold is dropped, never orphaned. Returns how many videos were
     * added — the Sync screen's Done summary.
     */
    fun mergeItems(incoming: List<TubeLocalPlaylistItem>): Int {
        val knownLists = playlists.map { it.playlistId }.toSet() +
            setOf(WATCH_LATER_ID, LIKED_VIDEOS_ID, SAVED_SHORTS_ID)
        val before = items.map { it.playlistId to it.videoId }.toSet()
        val merged = (items + incoming.filter {
            it.videoId.isNotBlank() && it.playlistId in knownLists
        })
            .groupBy { it.playlistId to it.videoId }
            .mapValues { (_, rows) -> rows.minBy { it.addedAt } }
            .values
            .groupBy { it.playlistId }
            .values.flatMap { rows -> rows.sortedBy { it.addedAt }.take(MAX_VIDEOS) }
            .sortedBy { it.addedAt }
        val changed = merged.count { it.playlistId to it.videoId !in before }
        if (changed == 0) return 0
        items = merged
        persist()
        return changed
    }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_LISTS, playlists.map { encodeList(it) }.toSet())
                .putStringSet(K_ITEMS, items.map { encodeItem(it) }.toSet())
                .apply()
        }
    }

    private fun encodeList(list: TubeLocalPlaylist): String =
        listOf(
            list.playlistId, list.name, list.createdAt.toString(),
            if (list.isMusic) "1" else "0",
        ).joinToString(SEP)

    private fun decodeList(raw: String): TubeLocalPlaylist? {
        val parts = raw.split(SEP)
        // Three fields is a list saved before music lists stood
        // apart: it is a video list, as it always was.
        if (parts.size != 3 && parts.size != 4) return null
        val at = parts[2].toLongOrNull() ?: return null
        return TubeLocalPlaylist(
            playlistId = parts[0],
            name = parts[1],
            createdAt = at,
            isMusic = parts.getOrNull(3) == "1",
        )
    }

    private fun encodeItem(item: TubeLocalPlaylistItem): String =
        listOf(
            item.playlistId, item.videoId, item.title, item.channelName,
            item.thumbnailUrl ?: "", item.addedAt.toString(),
        ).joinToString(SEP)

    private fun decodeItem(raw: String): TubeLocalPlaylistItem? {
        val parts = raw.split(SEP)
        if (parts.size != 6) return null
        val at = parts[5].toLongOrNull() ?: return null
        return TubeLocalPlaylistItem(
            playlistId = parts[0],
            videoId = parts[1],
            title = parts[2],
            channelName = parts[3],
            thumbnailUrl = parts[4].takeIf { it.isNotBlank() },
            addedAt = at,
        )
    }

    private const val PREF = "mh_tube_playlists"
    private const val K_LISTS = "playlists"
    private const val K_ITEMS = "playlist_items"
    private const val MAX_PLAYLISTS = 50
    private const val MAX_VIDEOS = 500
    /** A separator no title, channel name or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}

/** The name a fixed list stands under, or null for the viewer's own lists. */
fun tubeFixedListName(playlistId: String): String? = when (playlistId) {
    TubePlaylistStore.WATCH_LATER_ID -> "Watch Later"
    TubePlaylistStore.LIKED_VIDEOS_ID -> "Liked videos"
    TubePlaylistStore.SAVED_SHORTS_ID -> "Saved Shorts"
    else -> null
}
