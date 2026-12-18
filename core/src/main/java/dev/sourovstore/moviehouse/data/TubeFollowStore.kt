package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — FOLLOWED CHANNELS (owner, 2026-12-10 — queue step 5, channel screen)
 * =============================================================================
 * The Subscribe button on a channel page is a LOCAL follow, in the same
 * SharedPreferences + Compose-state style as [ModeStore]: MH Tube signs into
 * no YouTube account, so there is no YouTube-side subscription to make, and
 * the engagement calls (like/dislike/subscribe) were deliberately left out
 * of the step-4 client. What this store holds is what the Subscriptions tab
 * reads later — the followed channel ids, with the names stored beside them
 * so that tab can list them without asking YouTube again. The ids are the
 * [followedIds] state, so the Subscribe button recomposes the moment a
 * follow changes.
 */
object TubeFollowStore {
    private lateinit var sp: SharedPreferences

    /** The followed channel ids, as Compose state. */
    var followedIds: Set<String> by mutableStateOf(emptySet())
        private set

    /** The names stored with the ids (id to name), so the list shows names offline. */
    private var names: Map<String, String> = emptyMap()

    /** Channels whose bell is on, as Compose state. A new follow starts off. */
    var notifyIds: Set<String> by mutableStateOf(emptySet())
        private set

    /** Channel groups (name to channel ids), as Compose state, name order. */
    var groups: Map<String, Set<String>> by mutableStateOf(emptyMap())
        private set

    /** Pinned channels, pin order first (Flow's quick-access pins). */
    var pinnedIds: List<String> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        followedIds = sp.getStringSet(K_IDS, emptySet())?.toSet().orEmpty()
        names = sp.getStringSet(K_NAMES, emptySet())
            ?.mapNotNull { entry ->
                val parts = entry.split(SEP, limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else null
            }
            ?.toMap().orEmpty()
        notifyIds = sp.getStringSet(K_NOTIFY, emptySet())?.toSet().orEmpty()
        groups = sp.getStringSet(K_GROUPS, emptySet())
            ?.mapNotNull { entry ->
                val parts = entry.split(SEP)
                if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                    parts[0] to parts.drop(1).filter { it.isNotBlank() }.toSet()
                } else {
                    null
                }
            }
            ?.toMap()?.toSortedMap().orEmpty()
        pinnedIds = sp.getString(K_PINNED, null)
            ?.split(SEP)?.filter { it.isNotBlank() }.orEmpty()
    }

    /** Pins a channel to the front of quick access, or unpins it. */
    fun togglePin(channelId: String) {
        pinnedIds = if (channelId in pinnedIds) {
            pinnedIds - channelId
        } else {
            pinnedIds + channelId
        }
        if (::sp.isInitialized) {
            sp.edit().putString(K_PINNED, pinnedIds.joinToString(SEP)).apply()
        }
    }

    /** Deletes a group; its channels stay followed, just ungrouped. */
    fun deleteGroup(name: String) {
        if (name !in groups) return
        groups = (groups - name).toSortedMap()
        persistGroups()
    }

    /** Turns one channel's bell on or off and persists it. */
    fun setNotify(channelId: String, on: Boolean) {
        val ids = notifyIds.toMutableSet()
        if (on) ids.add(channelId) else ids.remove(channelId)
        notifyIds = ids
        if (::sp.isInitialized) {
            sp.edit().putStringSet(K_NOTIFY, ids).apply()
        }
    }

    /** Creates an empty group; a name already there is left as it is. */
    fun createGroup(name: String) {
        val clean = name.trim()
        if (clean.isBlank() || clean in groups) return
        groups = (groups + (clean to emptySet())).toSortedMap()
        persistGroups()
    }

    /** Puts a channel in a group, or takes it out, and persists it. */
    fun setInGroup(group: String, channelId: String, inside: Boolean) {
        val current = groups[group] ?: return
        val next = if (inside) current + channelId else current - channelId
        groups = (groups + (group to next)).toSortedMap()
        persistGroups()
    }

    private fun persistGroups() {
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(
                    K_GROUPS,
                    groups.entries.map { (name, ids) ->
                        (listOf(name) + ids.sorted()).joinToString(SEP)
                    }.toSet(),
                )
                .apply()
        }
    }

    fun isFollowed(channelId: String): Boolean = channelId in followedIds

    /** Follows an unfollowed channel, or unfollows a followed one, and persists it. */
    fun toggle(channelId: String, name: String) {
        val ids = followedIds.toMutableSet()
        val map = names.toMutableMap()
        if (channelId in ids) {
            ids.remove(channelId)
            map.remove(channelId)
        } else {
            ids.add(channelId)
            map[channelId] = name
        }
        followedIds = ids
        names = map
        if (channelId !in ids && channelId in notifyIds) {
            notifyIds = notifyIds - channelId
        }
        if (channelId !in ids && channelId in pinnedIds) {
            pinnedIds = pinnedIds - channelId
        }
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_IDS, ids)
                .putStringSet(K_NAMES, map.entries.map { "${it.key}$SEP${it.value}" }.toSet())
                .putStringSet(K_NOTIFY, notifyIds)
                .putString(K_PINNED, pinnedIds.joinToString(SEP))
                .apply()
        }
    }

    /** Unfollows every channel (the settings screen's clear action). */
    fun clear() {
        if (followedIds.isEmpty()) return
        followedIds = emptySet()
        names = emptyMap()
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_IDS, emptySet())
                .putStringSet(K_NAMES, emptySet())
                .apply()
        }
    }

    /**
     * Merges another device's follows in (the Sync screen, queue step 5):
     * a channel this device does not follow is followed; a follow whose
     * name this device never stored takes the incoming name. This
     * device's own names are never overwritten. Returns how many follows
     * changed this device — the Sync screen's Done summary.
     */
    fun merge(incoming: List<TubeChannel>): Int {
        var changed = 0
        val ids = followedIds.toMutableSet()
        val map = names.toMutableMap()
        incoming.forEach { ch ->
            if (ch.channelId.isBlank()) return@forEach
            if (ch.channelId !in ids) {
                ids.add(ch.channelId)
                if (ch.name.isNotBlank()) map[ch.channelId] = ch.name
                changed++
            } else if ((map[ch.channelId] ?: "").isBlank() && ch.name.isNotBlank()) {
                map[ch.channelId] = ch.name
                changed++
            }
        }
        if (changed == 0) return 0
        followedIds = ids
        names = map
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_IDS, ids)
                .putStringSet(K_NAMES, map.entries.map { "${it.key}$SEP${it.value}" }.toSet())
                .apply()
        }
        return changed
    }

    /** The followed channels, for the Subscriptions tab (queue step 5, later screen). */
    fun followedChannels(): List<TubeChannel> =
        followedIds.sorted().map { id ->
            TubeChannel(
                channelId = id,
                name = names[id] ?: "",
                thumbnailUrl = null,
                subscriberText = null,
                videoCountText = null,
            )
        }

    private const val PREF = "mh_tube_follows"
    private const val K_IDS = "followed_ids"
    private const val K_NAMES = "followed_names"
    private const val K_NOTIFY = "notify_ids"
    private const val K_GROUPS = "channel_groups"
    private const val K_PINNED = "pinned_ids"
    /** A separator no channel name carries, between the id and the name in one stored entry. */
    private const val SEP = "\u0001"
}
