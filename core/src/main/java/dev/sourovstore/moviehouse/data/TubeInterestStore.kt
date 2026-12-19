package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — "I WANT MORE LIKE THIS" (Flow parity, main-chat round
 * 2026-12-19)
 * =============================================================================
 * Flow's quick-actions row "I want more like this" feeds its
 * recommendation engine a liked interaction and answers with the toast
 * "Got it! You'll see more content like this." MH Tube has no such
 * engine and no YouTube account, so the honest local equivalent is
 * this store: each mark counts one stated interest in the video's
 * channel, and the Home mixes ([TubeHomeMixes]) read those counts as
 * taste beside the watch history and the follows. Nothing is sent
 * anywhere; a channel the viewer keeps marking earns its mix sooner.
 *
 * One stored entry is "channel name" + [SEP] + count. The counts are
 * the [interests] state, so the Home chips rebuild the moment a mark
 * lands.
 */
object TubeInterestStore {
    private lateinit var sp: SharedPreferences

    /** Stated interests by channel name, as Compose state. */
    var interests: Map<String, Int> by mutableStateOf(emptyMap())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        interests = sp.getStringSet(K_MARKS, emptySet()).orEmpty().mapNotNull { entry ->
            val parts = entry.split(SEP, limit = 2)
            val count = parts.getOrNull(1)?.toIntOrNull()
            if (parts[0].isBlank() || count == null || count <= 0) {
                null
            } else {
                parts[0] to count
            }
        }.toMap()
    }

    /** One more stated interest in [channelName]. */
    fun markInterested(channelName: String) {
        val name = channelName.trim()
        if (name.isEmpty()) return
        val key = interests.keys.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
        interests = interests + (key to ((interests[key] ?: 0) + 1))
        persist()
    }

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(K_MARKS, interests.map { (name, count) -> "$name$SEP$count" }.toSet())
                .apply()
        }
    }

    private const val PREF = "mh_tube_interest"
    private const val K_MARKS = "interest_marks"
    /** A separator no channel name carries, between the name and its count. */
    private const val SEP = "\u0001"
}
