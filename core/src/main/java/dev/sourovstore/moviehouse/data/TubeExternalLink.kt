package dev.sourovstore.moviehouse.data

import java.net.URI
import java.net.URLDecoder

/** What a YouTube link tapped outside the app asks MH Tube to open. */
sealed interface TubeExternalTarget {
    data class Video(val videoId: String) : TubeExternalTarget
    data class Playlist(val playlistId: String) : TubeExternalTarget
    data class Channel(val channelId: String) : TubeExternalTarget
    data class Post(val postId: String) : TubeExternalTarget
    /** An @handle, /c/ or /user/ channel address to resolve first. */
    data class ChannelUrl(val url: String) : TubeExternalTarget
}

/**
 * MH TUBE — YOUTUBE LINKS FROM OUTSIDE (Flow parity, main-chat round
 * 2026-12-19)
 * =============================================================================
 * Flow declares VIEW intent filters for the YouTube hosts, so a watch,
 * Shorts, live, embed, playlist or channel link tapped in another app
 * can open in Flow. MH Tube declares the same hosts and paths in the
 * manifest; this parser reads the tapped address and names the target,
 * or null when the address is not one MH Tube serves. Pure logic, no
 * Android — the rules are checked by plain unit tests.
 */
object TubeExternalLink {

    private val HOSTS = setOf(
        "youtube.com", "www.youtube.com", "m.youtube.com",
        "music.youtube.com", "m.music.youtube.com",
        "youtube-nocookie.com", "www.youtube-nocookie.com",
    )

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{6,20}")
    private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{10,}")
    private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]{10,}")

    fun parse(raw: String?): TubeExternalTarget? {
        if (raw.isNullOrBlank()) return null
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
        if (uri.scheme != "http" && uri.scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
        val query = parseQuery(uri.rawQuery)
        if (host == "youtu.be") {
            val id = segments.firstOrNull()
            return if (id != null && VIDEO_ID.matches(id)) {
                TubeExternalTarget.Video(id)
            } else {
                null
            }
        }
        if (host !in HOSTS) return null
        return when (segments.firstOrNull()) {
            "watch" -> query["v"]?.takeIf { VIDEO_ID.matches(it) }
                ?.let { TubeExternalTarget.Video(it) }
            "shorts", "live", "embed", "v" -> segments.getOrNull(1)
                ?.takeIf { VIDEO_ID.matches(it) }
                ?.let { TubeExternalTarget.Video(it) }
            "playlist" -> query["list"]?.takeIf { PLAYLIST_ID.matches(it) }
                ?.let { TubeExternalTarget.Playlist(it) }
            "channel" -> segments.getOrNull(1)
                ?.takeIf { CHANNEL_ID.matches(it) }
                ?.let { TubeExternalTarget.Channel(it) }
            "post" -> segments.getOrNull(1)
                ?.takeIf { PLAYLIST_ID.matches(it) }
                ?.let { TubeExternalTarget.Post(it) }
            "c", "user" -> segments.getOrNull(1)
                ?.let {
                    TubeExternalTarget.ChannelUrl(
                        "https://www.youtube.com/" +
                            segments[0] + "/" + it,
                    )
                }
            else -> segments.firstOrNull()
                ?.takeIf { it.startsWith("@") && it.length > 1 }
                ?.let {
                    TubeExternalTarget.ChannelUrl(
                        "https://www.youtube.com/" + it,
                    )
                }
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrEmpty()) return emptyMap()
        return rawQuery.split('&').mapNotNull { pair ->
            val eq = pair.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val key = decode(pair.substring(0, eq))
            val value = decode(pair.substring(eq + 1))
            if (key.isEmpty() || value.isEmpty()) null else key to value
        }.toMap()
    }

    private fun decode(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
