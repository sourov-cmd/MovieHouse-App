package dev.sourovstore.moviehouse.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * MH TUBE — LIBRETUBE PLAYLISTS FILE (Flow's kind, own code)
 * =============================================================================
 * A LibreTube backup JSON carries playlists in two shapes, read the
 * way Flow reads them:
 * - `localPlaylists`: [{playlist: {name}, videos: [{videoId, title,
 *   thumbnailUrl, duration}]}] — title and thumbnail kept when the
 *   file carries them.
 * - `playlists` (Piped shape): [{name, videos: ["<watch url>", ...]}]
 *   — only the video id is taken from each watch / youtu.be link.
 * A playlist with no readable video is dropped; a missing name
 * stands as "Imported Playlist". A file that is neither shape is
 * refused (null), so the caller can say so plainly.
 */
object TubeLibreTubePlaylists {

    data class ImportedVideo(
        val videoId: String,
        val title: String,
        val thumbnailUrl: String?,
    )

    data class ImportedPlaylist(
        val name: String,
        val videos: List<ImportedVideo>,
    )

    fun decode(text: String): List<ImportedPlaylist>? {
        val root = runCatching {
            Json.parseToJsonElement(text) as? JsonObject
        }.getOrNull() ?: return null
        val local = root["localPlaylists"] as? JsonArray
        val piped = root["playlists"] as? JsonArray
        if (local == null && piped == null) return null
        val out = mutableListOf<ImportedPlaylist>()
        if (local != null) {
            for (item in local) {
                val entry = item as? JsonObject ?: continue
                val playlist = entry["playlist"] as? JsonObject
                    ?: continue
                val name = field(playlist, "name")
                    .ifBlank { "Imported Playlist" }
                val videos = entry["videos"] as? JsonArray ?: continue
                val rows = mutableListOf<ImportedVideo>()
                val seen = mutableSetOf<String>()
                for (row in videos) {
                    val video = row as? JsonObject ?: continue
                    val id = field(video, "videoId").trim()
                    if (id.isEmpty() || !seen.add(id)) continue
                    rows += ImportedVideo(
                        videoId = id,
                        title = field(video, "title"),
                        thumbnailUrl = field(video, "thumbnailUrl")
                            .takeIf { it.isNotBlank() },
                    )
                }
                if (rows.isNotEmpty()) {
                    out += ImportedPlaylist(name, rows)
                }
            }
        }
        if (piped != null) {
            for (item in piped) {
                val entry = item as? JsonObject ?: continue
                val name = field(entry, "name")
                    .ifBlank { "Imported Playlist" }
                val videos = entry["videos"] as? JsonArray ?: continue
                val rows = mutableListOf<ImportedVideo>()
                val seen = mutableSetOf<String>()
                for (row in videos) {
                    val url = (row as? JsonPrimitive)
                        ?.contentOrNull.orEmpty()
                    val id = videoIdOf(url) ?: continue
                    if (!seen.add(id)) continue
                    rows += ImportedVideo(id, "", null)
                }
                if (rows.isNotEmpty()) {
                    out += ImportedPlaylist(name, rows)
                }
            }
        }
        return out
    }

    private fun field(obj: JsonObject, key: String): String =
        (obj[key] as? JsonPrimitive)?.contentOrNull.orEmpty()

    /** The video id a watch or youtu.be link names, else null. */
    private fun videoIdOf(url: String): String? = when {
        url.contains("youtube.com/watch") -> {
            val query = url.substringAfter('?', "")
            query.split('&')
                .firstOrNull { it.startsWith("v=") }
                ?.substring(2)
                ?.takeIf { it.isNotBlank() }
        }
        url.contains("youtu.be/") -> url
            .substringAfter("youtu.be/")
            .substringBefore('?')
            .substringBefore('/')
            .takeIf { it.isNotBlank() }
        else -> null
    }
}
