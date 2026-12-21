package dev.sourovstore.moviehouse.data

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * MH TUBE — GOOGLE TAKEOUT ALL-IN-ONE ARCHIVE (Flow's kind, own code)
 * =============================================================================
 * Flow's all-in-one Takeout import takes every ZIP of one export at
 * once, because Google splits a large export and can put My Activity
 * in a different part. This reader does the same with the decoders
 * MH Tube already trusts for the single-file rows: subscriptions
 * CSV, playlist CSVs (Watch later recognised by name), the
 * watch-history HTML page (watches + searches), a watch-history
 * JSON list, and the My Activity JSON likes. Entries are recognised
 * by extension and contents, never by a translated folder name.
 * Anything else in the archive is skipped, not a failed import; an
 * archive set with nothing recognisable in it is refused (null).
 * Named gaps against Flow: the YouTube Music library CSV, playlist
 * metadata titles, searches/likes inside My Activity beyond likes,
 * and ad removal are not read here yet.
 */
object TubeTakeoutArchive {

    data class Playlist(
        val name: String,
        val videoIds: List<String>,
        val watchLater: Boolean,
    )

    data class Found(
        val subscriptions: List<TubeChannel>,
        val playlists: List<Playlist>,
        val history: List<TubeHistoryEntry>,
        val searches: List<String>,
        val likes: List<TubeTakeoutLikes.Like>,
    ) {
        val isEmpty: Boolean
            get() = subscriptions.isEmpty() && playlists.isEmpty() &&
                history.isEmpty() && searches.isEmpty() &&
                likes.isEmpty()
    }

    private const val MAX_ENTRY_BYTES = 128 * 1024 * 1024

    fun decode(archives: List<ByteArray>, now: Long): Found? {
        if (archives.isEmpty()) return null
        val subscriptions = LinkedHashMap<String, TubeChannel>()
        val playlists = LinkedHashMap<String, Playlist>()
        val history = mutableListOf<TubeHistoryEntry>()
        val searches = LinkedHashSet<String>()
        val likes = LinkedHashMap<String, TubeTakeoutLikes.Like>()
        var sawZip = false
        for (archive in archives) {
            if (archive.size < 2 ||
                archive[0] != 'P'.code.toByte() ||
                archive[1] != 'K'.code.toByte()
            ) {
                continue
            }
            runCatching {
                ZipInputStream(ByteArrayInputStream(archive)).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        sawZip = true
                        if (!entry.isDirectory) {
                            val bytes = zip.readBytes()
                            if (bytes.size <= MAX_ENTRY_BYTES) {
                                readEntry(
                                    entry.name,
                                    bytes.toString(Charsets.UTF_8),
                                    now,
                                    subscriptions,
                                    playlists,
                                    history,
                                    searches,
                                    likes,
                                )
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }
        }
        if (!sawZip) return null
        val found = Found(
            subscriptions = subscriptions.values.toList(),
            playlists = playlists.values.toList(),
            history = history,
            searches = searches.toList(),
            likes = likes.values.toList(),
        )
        return if (found.isEmpty) null else found
    }

    private fun readEntry(
        name: String,
        text: String,
        now: Long,
        subscriptions: MutableMap<String, TubeChannel>,
        playlists: MutableMap<String, Playlist>,
        history: MutableList<TubeHistoryEntry>,
        searches: MutableSet<String>,
        likes: MutableMap<String, TubeTakeoutLikes.Like>,
    ) {
        val leaf = name.replace('\\', '/').substringAfterLast('/')
        when {
            leaf.endsWith(".html", ignoreCase = true) -> {
                val read = TubeTakeoutHtml.decode(text, now) ?: return
                history += read.watches
                searches += read.searches
            }
            leaf.endsWith(".json", ignoreCase = true) -> {
                val foundLikes = TubeTakeoutLikes.decode(text)
                if (!foundLikes.isNullOrEmpty()) {
                    for (like in foundLikes) {
                        val old = likes[like.videoId]
                        if (old == null || like.likedAt > old.likedAt) {
                            likes[like.videoId] = like
                        }
                    }
                } else {
                    TubeWatchHistoryFile.decode(text, now)
                        ?.let { history += it }
                }
            }
            leaf.endsWith(".csv", ignoreCase = true) -> {
                val firstLine = text.lineSequence()
                    .firstOrNull { it.isNotBlank() }.orEmpty()
                if (firstLine.startsWith("Video ID", ignoreCase = true)) {
                    val ids = TubePlaylistCsv.decode(text)
                    if (ids.isEmpty()) return
                    val playlistName =
                        TubePlaylistCsv.playlistName(leaf)
                    val watchLater =
                        TubePlaylistCsv.isWatchLater(leaf, playlistName)
                    val key = (if (watchLater) "watch-later" else
                        playlistName.lowercase())
                    val old = playlists[key]
                    playlists[key] = Playlist(
                        name = if (watchLater) "Watch Later"
                        else playlistName,
                        videoIds = ((old?.videoIds ?: emptyList()) + ids)
                            .distinct(),
                        watchLater = watchLater,
                    )
                } else {
                    for (channel in TubeSubsFile.decodeYouTubeCsv(text)) {
                        if (channel.channelId.startsWith("UC")) {
                            subscriptions.putIfAbsent(
                                channel.channelId,
                                channel,
                            )
                        }
                    }
                }
            }
        }
    }
}
