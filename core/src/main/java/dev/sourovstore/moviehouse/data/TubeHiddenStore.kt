package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — HIDDEN VIDEOS AND CHANNELS (owner, 2026-12-12 — Shorts
 * rail More sheet; Home and Search rows, then the watch page's
 * related rows and Categories, the same day)
 * =============================================================================
 * "Not interested" and "Don't show this channel" are LOCAL choices,
 * in the same SharedPreferences + Compose-state style as
 * [TubeLikeStore]: MH Tube signs into no YouTube account, so there
 * is no YouTube-side signal to send and none is pretended at. What
 * the choices really do is on this phone only — the reel drops the
 * hidden short (and every short whose channel is hidden, once the
 * player answer names that channel), fetched pages are filtered
 * before they join the reel, and the Home feed, Search results, the
 * watch page's related rows and Categories (its shelves, loose rows,
 * shelf grid and Music charts) drop the hidden video, every video
 * from a hidden channel, and the hidden channel's own row
 * ([TubeHiddenRows]). One store for all of it: hiding a video on
 * Home also keeps it out of the reel, and a channel hidden in the
 * reel stays out of Home, Search, related rows and Categories.
 *
 * Places the viewer went on purpose are exempt: a channel's own
 * page, Subscriptions, Library and History still show what stands
 * there — an explicit visit is the viewer's own word and outranks
 * an old hide. The row's Undo and the settings screen's clear row
 * forget hides again, so nothing here is a one-way door.
 *
 * Each list keeps its order (oldest first) in one joined string and
 * is capped: past the cap the oldest hide falls off, rather than the
 * store growing without bound on a phone that hides often.
 */
object TubeHiddenStore {
    private lateinit var sp: SharedPreferences

    /** Hidden video ids, oldest first, as Compose state. */
    var hiddenVideoIds: List<String> by mutableStateOf(emptyList())
        private set

    /** Hidden channels, id to the name shown when it was hidden. */
    var hiddenChannels: Map<String, String> by mutableStateOf(emptyMap())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        hiddenVideoIds = decodeList(sp.getString(K_VIDEOS, null))
        hiddenChannels = decodeList(sp.getString(K_CHANNELS, null))
            .mapNotNull { entry ->
                val parts = entry.split(FIELD, limit = 2)
                if (parts[0].isBlank()) null else parts[0] to (parts.getOrNull(1) ?: "")
            }
            .toMap()
    }

    fun isVideoHidden(videoId: String): Boolean = videoId in hiddenVideoIds

    fun isChannelHidden(channelId: String?): Boolean =
        !channelId.isNullOrBlank() && channelId in hiddenChannels

    /** True when this row must not join the reel: hidden itself, or its channel is. */
    fun isHidden(video: TubeVideo): Boolean =
        isVideoHidden(video.videoId) || isChannelHidden(video.channelId)

    /** Hides one video. Hiding it again changes nothing. */
    fun hideVideo(videoId: String) {
        if (videoId.isBlank() || isVideoHidden(videoId)) return
        hiddenVideoIds = (hiddenVideoIds + videoId).takeLast(MAX)
        persist()
    }

    /** Hides a whole channel, keeping its name for the count line. */
    fun hideChannel(channelId: String, channelName: String) {
        if (channelId.isBlank() || isChannelHidden(channelId)) return
        val next = hiddenChannels + (channelId to channelName)
        hiddenChannels = if (next.size <= MAX) next else next.entries
            .drop(next.size - MAX)
            .associate { it.key to it.value }
        persist()
    }

    /** Forgets one video hide (the row's Undo). Unhiding what is not hidden changes nothing. */
    fun unhideVideo(videoId: String) {
        if (!isVideoHidden(videoId)) return
        hiddenVideoIds = hiddenVideoIds - videoId
        persist()
    }

    /** Forgets one channel hide (the row's Undo). */
    fun unhideChannel(channelId: String) {
        if (!isChannelHidden(channelId)) return
        hiddenChannels = hiddenChannels - channelId
        persist()
    }

    /**
     * Merges another device's hidden videos in (the Sync copy, version
     * 3): a video hidden there is hidden here too, this device's order
     * standing and the newcomers joining after it. Returns how many
     * hides changed this device — the Sync screen's Done summary.
     */
    fun mergeVideos(incoming: List<String>): Int {
        val merged = mergeHiddenVideos(hiddenVideoIds, incoming)
        val changed = merged.count { it !in hiddenVideoIds }
        if (merged == hiddenVideoIds) return changed
        hiddenVideoIds = merged
        persist()
        return changed
    }

    /**
     * Merges another device's hidden channels in (the Sync copy,
     * version 3): a channel hidden there is hidden here too; a name
     * this device lacks is filled from the copy, a name it holds
     * stands. Returns how many changed this device.
     */
    fun mergeChannels(incoming: List<TubeChannel>): Int {
        val merged = mergeHiddenChannels(hiddenChannels, incoming)
        val changed = merged.count { (id, name) -> hiddenChannels[id] != name }
        if (merged == hiddenChannels) return changed
        hiddenChannels = merged
        persist()
        return changed
    }

    /** Forgets every hide (the settings screen's clear action). */
    fun clear() {
        if (hiddenVideoIds.isEmpty() && hiddenChannels.isEmpty()) return
        hiddenVideoIds = emptyList()
        hiddenChannels = emptyMap()
        persist()
    }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_VIDEOS, hiddenVideoIds.joinToString(SEP))
                .putString(
                    K_CHANNELS,
                    hiddenChannels.entries.joinToString(SEP) { (id, name) ->
                        id + FIELD + name.replace(SEP, " ").replace(FIELD, " ")
                    },
                )
                .apply()
        }
    }

    private fun decodeList(raw: String?): List<String> =
        raw?.split(SEP)?.filter { it.isNotBlank() } ?: emptyList()

    private const val PREF = "mh_tube_hidden"
    private const val K_VIDEOS = "videos"
    private const val K_CHANNELS = "channels"
    /** A separator no video or channel id carries, between entries. */
    private const val SEP = "\u0001"
    /** Between a hidden channel's id and its kept name. */
    private const val FIELD = "\u0002"
    const val MAX = 500
}

/**
 * The row filter over the viewer's hides — pure logic, no Android, so
 * the rules are checked by plain unit tests. A video row goes when
 * the video itself or its channel is hidden; a channel row goes when
 * that channel is hidden. A playlist row always stands: its model
 * carries the owner's name only, no channel id, and a name is not an
 * identity — dropping playlists by name would hide the wrong
 * channel's lists. A video whose channel is not named yet likewise
 * stands until a row names it. The same rule, in the shapes the
 * other surfaces hold: plain videos (the watch page's related rows)
 * and songs (the Categories Music charts, where the artist's browse
 * id is the channel).
 */
object TubeHiddenRows {

    private fun shown(
        videoId: String,
        channelId: String?,
        hiddenVideoIds: Set<String>,
        hiddenChannelIds: Set<String>,
    ): Boolean = videoId !in hiddenVideoIds &&
        (channelId == null || channelId !in hiddenChannelIds)

    fun filter(
        items: List<TubeFeedItem>,
        hiddenVideoIds: Set<String>,
        hiddenChannelIds: Set<String>,
    ): List<TubeFeedItem> {
        if (hiddenVideoIds.isEmpty() && hiddenChannelIds.isEmpty()) return items
        return items.mapNotNull { item ->
            when (item) {
                is TubeFeedItem.Video -> item.takeIf {
                    shown(
                        it.video.videoId, it.video.channelId,
                        hiddenVideoIds, hiddenChannelIds,
                    )
                }
                is TubeFeedItem.Channel ->
                    item.takeIf { it.channel.channelId !in hiddenChannelIds }
                is TubeFeedItem.Playlist -> item
                is TubeFeedItem.Shelf -> {
                    val videos = item.videos.filter {
                        shown(it.videoId, it.channelId, hiddenVideoIds, hiddenChannelIds)
                    }
                    val posts = item.posts.filter {
                        it.authorChannelId == null ||
                            it.authorChannelId !in hiddenChannelIds
                    }
                    when {
                        videos.isNotEmpty() -> item.copy(videos = videos)
                        posts.isNotEmpty() -> item.copy(posts = posts)
                        else -> null
                    }
                }
            }
        }
    }

    fun filterVideos(
        videos: List<TubeVideo>,
        hiddenVideoIds: Set<String>,
        hiddenChannelIds: Set<String>,
    ): List<TubeVideo> {
        if (hiddenVideoIds.isEmpty() && hiddenChannelIds.isEmpty()) return videos
        return videos.filter {
            shown(it.videoId, it.channelId, hiddenVideoIds, hiddenChannelIds)
        }
    }

    fun filterSongs(
        songs: List<TubeSong>,
        hiddenVideoIds: Set<String>,
        hiddenChannelIds: Set<String>,
    ): List<TubeSong> {
        if (hiddenVideoIds.isEmpty() && hiddenChannelIds.isEmpty()) return songs
        return songs.filter {
            shown(it.videoId, it.artistBrowseId, hiddenVideoIds, hiddenChannelIds)
        }
    }
}

/**
 * The hidden-videos merge itself, pure so the Sync codec's plan counts
 * exactly what [TubeHiddenStore.mergeVideos] would change: a union by
 * video id, this device's oldest-first order standing with the other
 * device's newcomers after it, a blank id hiding nothing, capped like
 * the store itself (the oldest hide falls off).
 */
fun mergeHiddenVideos(
    current: List<String>,
    incoming: List<String>,
    cap: Int = TubeHiddenStore.MAX,
): List<String> {
    val merged = current.filter { it.isNotBlank() }.distinct().toMutableList()
    incoming.forEach { id ->
        if (id.isNotBlank() && id !in merged) merged += id
    }
    return merged.takeLast(cap)
}

/**
 * The hidden-channels merge itself, pure for the same reason as
 * [mergeHiddenVideos]: a union by channel id, this device's order and
 * names standing with a blank name filled from the copy, a blank id
 * hiding nothing, capped like the store itself.
 */
fun mergeHiddenChannels(
    current: Map<String, String>,
    incoming: List<TubeChannel>,
    cap: Int = TubeHiddenStore.MAX,
): Map<String, String> {
    val merged = LinkedHashMap<String, String>()
    current.forEach { (id, name) -> if (id.isNotBlank()) merged.putIfAbsent(id, name) }
    incoming.forEach { ch ->
        if (ch.channelId.isBlank()) return@forEach
        val ours = merged[ch.channelId]
        merged[ch.channelId] = when {
            ours == null -> ch.name
            ours.isBlank() -> ch.name
            else -> ours
        }
    }
    return if (merged.size <= cap) merged else merged.entries
        .drop(merged.size - cap)
        .associate { it.key to it.value }
}
