package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — YOUTUBE TAKEOUT PLAYLIST CSV (Flow's kind, own code)
 * =============================================================================
 * A Takeout playlist file is two columns and no metadata:
 * `Video ID,Playlist Video Creation Timestamp`, then one video id per
 * row. The playlist's name lives in the file name: Takeout calls the
 * file "<title>-videos.csv" or "<title> videos.csv", adding "(1)",
 * "(2)" when two names clash. A plain "Watch later" file is the
 * account's Watch Later list; a numbered one is the viewer's own
 * playlist that happened to share the name, never Watch Later.
 * Only the first column is read, and only when it looks like a video
 * id (letters, digits, underscore, hyphen) — titles are not in the
 * file, so imported rows stand untitled until the video is opened.
 */
object TubePlaylistCsv {

    private val videosSuffix =
        Regex("""[\s-]+videos(\s*\(\d+\))?$""", RegexOption.IGNORE_CASE)

    /** The video ids in file order, each once. */
    fun decode(text: String): List<String> {
        val out = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var firstLine = true
        for (raw in text.lineSequence()) {
            val line = raw.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue
            val wasHeader = firstLine &&
                line.startsWith("Video ID", ignoreCase = true)
            firstLine = false
            if (wasHeader) continue
            val id = line.split(",").firstOrNull()?.trim().orEmpty()
            if (id.isEmpty()) continue
            if (!id.all { it.isLetterOrDigit() || it == '_' || it == '-' }) {
                continue
            }
            if (seen.add(id)) out += id
        }
        return out
    }

    /** The playlist name a Takeout file name carries. */
    fun playlistName(displayName: String): String =
        displayName
            .removeSuffix(".csv")
            .replace(videosSuffix, "")
            .trim()
            .ifEmpty { "Imported Playlist" }

    /** True when this file is the account's Watch Later list. */
    fun isWatchLater(displayName: String, name: String): Boolean {
        if (!name.equals("watch later", ignoreCase = true)) return false
        val leaf = displayName.replace('\\', '/').substringAfterLast('/')
        val stem = leaf.substringBeforeLast('.', leaf)
        return videosSuffix.find(stem)?.groups?.get(1) == null
    }
}
