package dev.sourovstore.moviehouse.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The subtitles a viewer downloaded from "Download subtitle", kept with the title.
 *
 * Their app keeps a downloaded subtitle in that video's subtitle list, ticked, the next
 * time the video is opened; so does this. Only the row (its id, name and language) is
 * kept here — the file itself sits in [SubtitleCache]'s folder under the same key, so a
 * second visit attaches it from disk with no network, and if that folder was trimmed the
 * row fetches it again through the quota-free path.
 */
object SubtitlePicks {

    @Serializable
    private data class Row(val url: String, val language: String, val label: String, val hi: Boolean = false)

    private const val PREFS = "subtitle_picks"
    private const val MAX_PER_TITLE = 12
    private const val MAX_TITLES = 200
    private val json = Json { ignoreUnknownKeys = true }
    private val list = ListSerializer(Row.serializer())

    fun key(type: String, id: Int, season: Int?, episode: Int?): String =
        "$type:$id:${season ?: 0}:${episode ?: 0}"

    fun get(context: Context, key: String): List<SubtitleTrack> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null) ?: return emptyList()
        return runCatching { json.decodeFromString(list, raw) }.getOrNull().orEmpty()
            .map { SubtitleTrack(language = it.language, label = it.label, hearingImpaired = it.hi, url = it.url) }
    }

    /** Forget one kept track (fix round 5: the viewer removing their own file). */
    fun remove(context: Context, key: String, url: String) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rows = get(context, key).filter { it.url != url }
        val e = sp.edit()
        if (rows.isEmpty()) e.remove(key)
        else e.putString(key, json.encodeToString(list, rows.map { Row(it.url, it.language, it.label, it.hearingImpaired) }))
        e.apply()
    }

    fun add(context: Context, key: String, track: SubtitleTrack) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = get(context, key).filter { it.url != track.url }
        val rows = (listOf(track) + now).take(MAX_PER_TITLE)
            .map { Row(it.url, it.language, it.label, it.hearingImpaired) }
        val e = sp.edit().putString(key, json.encodeToString(list, rows))
        // A bounded shelf: the oldest titles go first once there are too many.
        val all = sp.all.keys
        if (all.size > MAX_TITLES) all.filter { it != key }.take(all.size - MAX_TITLES).forEach { e.remove(it) }
        e.apply()
    }
}
