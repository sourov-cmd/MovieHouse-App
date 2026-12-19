package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** The viewer's own mark on a video: a like, a dislike, or neither. */
enum class TubeReaction { LIKE, DISLIKE }

/** One reaction as the Sync copy carries it: the video and its mark. */
data class TubeReactionEntry(
    val videoId: String,
    val reaction: TubeReaction,
)

/**
 * MH TUBE — LIKED / DISLIKED VIDEOS (owner, 2026-12-10 — night queue 1,
 * watch page comments + like/dislike)
 * =============================================================================
 * The Like / Dislike buttons on the watch page are LOCAL marks, in the
 * same SharedPreferences + Compose-state style as [TubeLikeStore]: MH
 * Tube signs into no YouTube account, so there is no YouTube-side
 * engagement to make. What YouTube does publish to a visitor — the like
 * count — is shown as printed ([TubeWatchNext.likeCountText]); the
 * dislike count is not published, so none is shown and none is invented
 * (Flow reads it from a third-party counter; that is not a YouTube
 * answer and this app does not call it).
 *
 * One video holds at most one mark: liking a disliked video moves the
 * mark, tapping the same mark again clears it. The marks are the
 * [reactions] state, so the buttons recompose the moment a mark changes.
 * Liked Shorts keep their own store ([TubeLikeStore]) — a Short's like
 * feeds the Library rows, a video's mark is only the button's state, so
 * the two are not mixed. Reactions joined the Sync copy at its version 2
 * (2026-12-12): a mark this device does not hold arrives, a mark it does
 * hold is never overwritten — the store keeps no marked-at time, so
 * there is no honest "newer wins" to apply to a conflict.
 */
object TubeReactionStore {
    private lateinit var sp: SharedPreferences

    /** The viewer's marks, video id to reaction, as Compose state. */
    var reactions: Map<String, TubeReaction> by mutableStateOf(emptyMap())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        reactions = sp.getStringSet(K_MARKS, emptySet()).orEmpty().mapNotNull { entry ->
            val parts = entry.split(SEP, limit = 2)
            val reaction = when (parts.getOrNull(1)) {
                "L" -> TubeReaction.LIKE
                "D" -> TubeReaction.DISLIKE
                else -> null
            }
            if (parts[0].isBlank() || reaction == null) null else parts[0] to reaction
        }.toMap()
    }

    fun reactionFor(videoId: String): TubeReaction? = reactions[videoId]

    /**
     * Marks [videoId] with [reaction], moves an opposite mark, or clears
     * the mark when it is already [reaction] — and persists it. A like
     * also files the video under Liked videos (Flow's LL list) with the
     * words the caller carried; losing the like takes it back out.
     */
    fun toggle(videoId: String, reaction: TubeReaction, video: TubeVideo? = null) {
        if (videoId.isBlank()) return
        val marks = reactions.toMutableMap()
        if (marks[videoId] == reaction) marks.remove(videoId) else marks[videoId] = reaction
        reactions = marks
        persist()
        if (marks[videoId] == TubeReaction.LIKE) {
            if (video != null) {
                TubePlaylistStore.add(TubePlaylistStore.LIKED_VIDEOS_ID, video)
            }
        } else {
            TubePlaylistStore.remove(TubePlaylistStore.LIKED_VIDEOS_ID, videoId)
        }
    }

    /** Takes a like back (the Liked videos list's remove), whatever stands. */
    fun unlike(videoId: String) {
        if (reactions[videoId] == TubeReaction.LIKE) {
            reactions = reactions - videoId
            persist()
        }
        TubePlaylistStore.remove(TubePlaylistStore.LIKED_VIDEOS_ID, videoId)
    }

    /** The marks as Sync entries, in video-id order — a steady file. */
    fun reactionEntries(): List<TubeReactionEntry> =
        reactions.entries.sortedBy { it.key }
            .map { TubeReactionEntry(it.key, it.value) }

    /**
     * Merges another device's marks in (the Sync copy, version 2): a mark
     * for a video this device has not marked arrives; a mark this device
     * already holds — like or dislike — stands, because no marked-at
     * time is kept to judge a conflict by. Returns how many marks
     * changed this device — the Sync screen's Done summary.
     */
    fun merge(incoming: List<TubeReactionEntry>): Int {
        val merged = mergeReactions(reactions, incoming)
        val changed = merged.count { (id, reaction) -> reactions[id] != reaction }
        if (changed == 0) return 0
        reactions = merged
        persist()
        // A like that arrived by Sync stands in Liked videos too, by id
        // until the video itself is opened and liked with its words.
        merged.forEach { (id, reaction) ->
            if (reaction == TubeReaction.LIKE &&
                !TubePlaylistStore.contains(TubePlaylistStore.LIKED_VIDEOS_ID, id)
            ) {
                TubePlaylistStore.add(
                    TubePlaylistStore.LIKED_VIDEOS_ID,
                    TubeVideo(
                        videoId = id, title = "Liked video", channelName = "",
                        channelId = null, thumbnailUrl = null,
                        durationText = null, viewCountText = null,
                        publishedText = null,
                    ),
                )
            }
        }
        return changed
    }

    /** Clears every mark (the settings screen's clear action), and the
     * Liked videos list those marks filed. */
    fun clear() {
        TubePlaylistStore.videosOf(TubePlaylistStore.LIKED_VIDEOS_ID)
            .forEach {
                TubePlaylistStore.remove(TubePlaylistStore.LIKED_VIDEOS_ID, it.videoId)
            }
        if (reactions.isEmpty()) return
        reactions = emptyMap()
        persist()
    }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(
                K_MARKS,
                reactions.map { (id, reaction) ->
                    id + SEP + if (reaction == TubeReaction.LIKE) "L" else "D"
                }.toSet(),
            ).apply()
        }
    }

    private const val PREF = "mh_tube_reactions"
    private const val K_MARKS = "marks"
    /** A separator no video id carries, between the id and its mark. */
    private const val SEP = "\u0001"
}

/**
 * The reaction merge itself, pure so the Sync codec's plan counts
 * exactly what [TubeReactionStore.merge] would change: this device's
 * mark wins a conflict, the first incoming mark for an unmarked video
 * wins among duplicates, a blank id marks nothing.
 */
fun mergeReactions(
    current: Map<String, TubeReaction>,
    incoming: List<TubeReactionEntry>,
): Map<String, TubeReaction> {
    val merged = current.toMutableMap()
    incoming.forEach { entry ->
        if (entry.videoId.isNotBlank() && entry.videoId !in merged) {
            merged[entry.videoId] = entry.reaction
        }
    }
    return merged
}

/**
 * The like count to print beside the Like button. YouTube prints the
 * count rounded ("1.2K"), and the viewer's own local like is not in it.
 * Only an exact printed count ("345", "1,234") can honestly gain the
 * viewer's one; a rounded count stays as printed rather than pretending
 * at a precision it does not have, and no count at all with a local like
 * prints "1" — the one mark this device knows about.
 */
fun tubeLikeCountText(printed: String?, likedByViewer: Boolean): String? {
    val base = printed?.trim()?.takeIf { it.isNotBlank() }
    if (!likedByViewer) return base
    if (base == null) return "1"
    val exact = base.replace(",", "").toLongOrNull() ?: return base
    return "%,d".format(Locale.US, exact + 1)
}
