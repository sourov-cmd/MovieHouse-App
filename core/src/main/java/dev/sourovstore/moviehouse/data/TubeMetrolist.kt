package dev.sourovstore.moviehouse.data

import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * MH TUBE — METROLIST BACKUP FILE (Flow's kind, own code)
 * =============================================================================
 * A Metrolist backup is a ZIP holding `song.db` (settings beside
 * it are ignored). Flow reads its music playlists from that
 * SQLite database: `playlist` and `song` rows that are not local
 * files (isLocal = 0), joined through `playlist_song_map` in
 * position order, with each song's artists from `song_artist_map`
 * joined to `artist` in credit order — names joined the way the
 * app shows them, and the first artist's channel when it is a
 * real UC channel. Older backups predate the artist tables;
 * their songs import without artists. A song with no thumbnail
 * falls back to the standard one. A file with no song.db, no
 * readable database, or no playlist song is refused (null), and
 * a playlist left with no song is dropped.
 */
object TubeMetrolist {

    data class ImportedSong(
        val videoId: String,
        val title: String,
        val artistNames: String,
        val channelId: String,
        val thumbnailUrl: String?,
    )

    data class ImportedPlaylist(
        val name: String,
        val songs: List<ImportedSong>,
    )

    data class ArtistRow(
        val songId: String,
        val name: String?,
        val channelId: String?,
        val position: Int,
    )

    data class Credit(
        val names: String,
        val channelId: String,
    )

    /** The song.db bytes inside a Metrolist backup ZIP, or null. */
    fun databaseBytes(bytes: ByteArray): ByteArray? {
        val isZip = bytes.size > 4 &&
            bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "song.db") {
                    return zip.readBytes().takeIf { it.isNotEmpty() }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return null
    }

    /** Every song's artists in credit order, with the first channel. */
    fun credits(rows: List<ArtistRow>): Map<String, Credit> =
        rows.groupBy { it.songId }.mapNotNull { (songId, artists) ->
            val named = artists.sortedBy { it.position }
                .filter { !it.name.isNullOrBlank() }
            val first = named.firstOrNull() ?: return@mapNotNull null
            songId to Credit(
                names = named.joinToString(", ") {
                    it.name.orEmpty().trim()
                },
                channelId = first.channelId
                    ?.takeIf { it.startsWith("UC") }.orEmpty(),
            )
        }.toMap()

    /**
     * The music playlists in a Metrolist backup [bytes], in
     * database order with each playlist's songs in position
     * order, or null when the file holds no readable database
     * or no playlist song. [cacheDir] holds the temporary
     * database while it is read.
     */
    fun decode(
        bytes: ByteArray,
        cacheDir: File,
        nowMillis: Long,
    ): List<ImportedPlaylist>? {
        val dbBytes = databaseBytes(bytes) ?: return null
        val temp = File(cacheDir, "metrolist_import_$nowMillis.db")
        return try {
            temp.writeBytes(dbBytes)
            val db = SQLiteDatabase.openDatabase(
                temp.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            try {
                val playlists = mutableListOf<Pair<String, String>>()
                db.rawQuery(
                    "SELECT id, name FROM playlist " +
                        "WHERE isLocal = 0",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        playlists += cursor.getString(0).orEmpty() to
                            cursor.getString(1).orEmpty()
                                .ifBlank { "Imported Playlist" }
                    }
                }
                val songs = mutableMapOf<String, ImportedSong>()
                val songTitles = mutableMapOf<String, Pair<String, String?>>()
                db.rawQuery(
                    "SELECT id, title, COALESCE(thumbnailUrl,'') " +
                        "FROM song WHERE isLocal = 0",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0).orEmpty()
                        if (id.isBlank()) continue
                        songTitles[id] =
                            cursor.getString(1).orEmpty() to
                                cursor.getString(2)
                                    ?.takeIf { it.isNotBlank() }
                    }
                }
                val songCredits = credits(readArtistRows(db))
                for ((id, titleThumb) in songTitles) {
                    val credit = songCredits[id]
                    songs[id] = ImportedSong(
                        videoId = id,
                        title = titleThumb.first,
                        artistNames = credit?.names.orEmpty(),
                        channelId = credit?.channelId.orEmpty(),
                        thumbnailUrl = titleThumb.second,
                    )
                }
                val joined =
                    mutableMapOf<String, MutableList<ImportedSong>>()
                db.rawQuery(
                    "SELECT playlistId, songId FROM " +
                        "playlist_song_map " +
                        "ORDER BY playlistId, position",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val song = songs[cursor.getString(1).orEmpty()]
                            ?: continue
                        joined.getOrPut(
                            cursor.getString(0).orEmpty(),
                        ) { mutableListOf() } += song
                    }
                }
                val out = playlists.mapNotNull { (id, name) ->
                    val rows = joined[id].orEmpty()
                        .distinctBy { it.videoId }
                    if (rows.isEmpty()) {
                        null
                    } else {
                        ImportedPlaylist(name, rows)
                    }
                }
                out.takeIf { it.isNotEmpty() }
            } finally {
                db.close()
            }
        } catch (_: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    // Older backups predate the artist tables; no artists then.
    private fun readArtistRows(db: SQLiteDatabase): List<ArtistRow> =
        try {
            db.rawQuery(
                "SELECT m.songId, a.name, a.channelId, a.id, " +
                    "m.position FROM song_artist_map m " +
                    "JOIN artist a ON a.id = m.artistId",
                null,
            ).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(
                            ArtistRow(
                                songId = cursor.getString(0).orEmpty(),
                                name = cursor.getString(1),
                                channelId = cursor.getString(2)
                                    ?.takeIf { it.isNotBlank() }
                                    ?: cursor.getString(3),
                                position = cursor.getInt(4),
                            ),
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
}
