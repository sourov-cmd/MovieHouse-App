package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — LIKED SHORTS (owner, 2026-12-10 — queue step 5, Shorts tab)
 * =============================================================================
 * The Like button on a Short is a LOCAL like, in the same
 * SharedPreferences + Compose-state style as [TubeFollowStore]: MH Tube
 * signs into no YouTube account, so there is no YouTube-side like to make,
 * and the engagement calls were deliberately left out of the step-4
 * client. What this store holds is the liked short ids — no count, because
 * neither the reel item nor the player answer carries a like count. The ids
 * are the [likedIds] state, so the Like button recomposes the moment a
 * like changes.
 *
 * Since the Library screen (queue step 5, Library screen) the store also
 * keeps the title and poster the reel item carried when the short was
 * liked, so the Library can show the liked Shorts as real rows instead of
 * bare ids. One stored entry is three fields joined by [SEP] (a separator
 * no title or URL carries): id, title, poster URL. Entries saved before
 * this — plain ids, from the Shorts tab's first version — still read back
 * as a liked short with an empty title.
 */
object TubeLikeStore {
    private lateinit var sp: SharedPreferences

    /** The liked short ids, as Compose state. */
    var likedIds: Set<String> by mutableStateOf(emptySet())
        private set

    /** The titles and posters stored with the ids (id to title / poster). */
    private var titles: Map<String, String> = emptyMap()
    private var posters: Map<String, String> = emptyMap()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val entries = sp.getStringSet(K_IDS, emptySet()).orEmpty()
        likedIds = entries.map { it.split(SEP, limit = 3).first() }.toSet()
        titles = entries.mapNotNull { entry ->
            val parts = entry.split(SEP, limit = 3)
            if (parts.size >= 2 && parts[1].isNotBlank()) parts[0] to parts[1] else null
        }.toMap()
        posters = entries.mapNotNull { entry ->
            val parts = entry.split(SEP, limit = 3)
            if (parts.size >= 3 && parts[2].isNotBlank()) parts[0] to parts[2] else null
        }.toMap()
    }

    fun isLiked(videoId: String): Boolean = videoId in likedIds

    /** Likes an unliked short, or unlikes a liked one, and persists it. */
    fun toggle(videoId: String, title: String = "", thumbnailUrl: String? = null) {
        val ids = likedIds.toMutableSet()
        val newTitles = titles.toMutableMap()
        val newPosters = posters.toMutableMap()
        if (videoId in ids) {
            ids.remove(videoId)
            newTitles.remove(videoId)
            newPosters.remove(videoId)
        } else {
            ids.add(videoId)
            if (title.isNotBlank()) newTitles[videoId] = title
            if (!thumbnailUrl.isNullOrBlank()) newPosters[videoId] = thumbnailUrl
        }
        likedIds = ids
        titles = newTitles
        posters = newPosters
        persist()
    }

    /** Clears every liked Short (the settings screen's clear action). */
    fun clear() {
        if (likedIds.isEmpty()) return
        likedIds = emptySet()
        titles = emptyMap()
        posters = emptyMap()
        persist()
    }

    /**
     * Merges another device's liked Shorts in (the Sync screen, queue step
     * 5): a Short this device has not liked is liked; a liked Short whose
     * title or poster this device never stored takes the incoming ones.
     * This device's own titles and posters are never overwritten. Returns
     * how many likes changed this device — the Sync screen's Done summary.
     */
    fun merge(incoming: List<TubeVideo>): Int {
        var changed = 0
        val ids = likedIds.toMutableSet()
        val newTitles = titles.toMutableMap()
        val newPosters = posters.toMutableMap()
        incoming.forEach { v ->
            if (v.videoId.isBlank()) return@forEach
            if (v.videoId !in ids) {
                ids.add(v.videoId)
                if (v.title.isNotBlank()) newTitles[v.videoId] = v.title
                v.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { newPosters[v.videoId] = it }
                changed++
            } else {
                // One like counts once, however many of its blank fields
                // this copy fills — the codec's plan counts it the same way.
                var touched = false
                if ((newTitles[v.videoId] ?: "").isBlank() && v.title.isNotBlank()) {
                    newTitles[v.videoId] = v.title
                    touched = true
                }
                if ((newPosters[v.videoId] ?: "").isBlank()) {
                    v.thumbnailUrl?.takeIf { it.isNotBlank() }?.let {
                        newPosters[v.videoId] = it
                        touched = true
                    }
                }
                if (touched) changed++
            }
        }
        if (changed == 0) return 0
        likedIds = ids
        titles = newTitles
        posters = newPosters
        persist()
        return changed
    }

    /** The liked Shorts as feed videos, for the Library tab. In id order — the
     * store keeps no liked-at time, so no recency order is pretended here. */
    fun likedVideos(): List<TubeVideo> =
        likedIds.sorted().map { id ->
            TubeVideo(
                videoId = id,
                title = titles[id]?.takeIf { it.isNotBlank() } ?: "Short",
                channelName = "",
                channelId = null,
                thumbnailUrl = posters[id],
                durationText = null,
                viewCountText = null,
                publishedText = null,
                isShort = true,
            )
        }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(
                K_IDS,
                likedIds.map { id ->
                    listOf(id, titles[id] ?: "", posters[id] ?: "").joinToString(SEP)
                }.toSet(),
            ).apply()
        }
    }

    private const val PREF = "mh_tube_likes"
    private const val K_IDS = "liked_ids"
    /** A separator no title or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}
