package dev.sourovstore.moviehouse.data

import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * MH TUBE — NEWPIPE PLAYLISTS FILE (Flow's kind, own code)
 * =============================================================================
 * The same NewPipe backup ZIP (or plain newpipe.db) that carries
 * watch history also carries local playlists. Flow reads them from
 * that SQLite database: `playlists` (uid, name), joined through
 * `playlist_stream_join` in join_index order to `streams` for each
 * video's url. A stream whose url names no YouTube video is
 * skipped, a playlist left with no video is dropped, and a file
 * with no readable database or no playlist video is refused
 * (null). Flow keeps only the video id; the stream's own title,
 * uploader and thumbnail stand in the same row, so ours keeps
 * those too rather than leaving the row blank.
 */
object TubeNewPipePlaylists {

    data class ImportedVideo(
        val videoId: String,
        val title: String,
        val channelName: String,
        val thumbnailUrl: String?,
    )

    data class ImportedPlaylist(
        val name: String,
        val videos: List<ImportedVideo>,
    )

    /**
     * The playlists in a NewPipe backup [bytes], in database order
     * with each playlist's videos in join order, or null when the
     * file holds no readable database or no playlist video.
     * [cacheDir] holds the temporary database while it is read.
     */
    fun decode(
        bytes: ByteArray,
        cacheDir: File,
        nowMillis: Long,
    ): List<ImportedPlaylist>? {
        val dbBytes = TubeNewPipeHistory.databaseBytes(bytes)
            ?: return null
        val temp = File(cacheDir, "newpipe_playlists_$nowMillis.db")
        return try {
            temp.writeBytes(dbBytes)
            val db = SQLiteDatabase.openDatabase(
                temp.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            try {
                val streams = mutableMapOf<Long, ImportedVideo>()
                db.rawQuery(
                    "SELECT uid, url, title, uploader, " +
                        "thumbnail_url FROM streams",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val videoId =
                            TubeNewPipeHistory.videoIdFromUrl(
                                cursor.getString(1).orEmpty(),
                            ) ?: continue
                        streams[cursor.getLong(0)] = ImportedVideo(
                            videoId = videoId,
                            title = cursor.getString(2).orEmpty(),
                            channelName =
                                cursor.getString(3).orEmpty(),
                            thumbnailUrl = cursor.getString(4)
                                ?.takeIf { it.isNotBlank() },
                        )
                    }
                }
                val names = mutableListOf<Pair<Long, String>>()
                db.rawQuery(
                    "SELECT uid, name FROM playlists",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        names += cursor.getLong(0) to
                            cursor.getString(1).orEmpty()
                                .ifBlank { "Imported Playlist" }
                    }
                }
                val joined =
                    mutableMapOf<Long, MutableList<ImportedVideo>>()
                db.rawQuery(
                    "SELECT playlist_id, stream_id FROM " +
                        "playlist_stream_join " +
                        "ORDER BY join_index ASC",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val video = streams[cursor.getLong(1)]
                            ?: continue
                        joined.getOrPut(cursor.getLong(0)) {
                            mutableListOf()
                        } += video
                    }
                }
                val out = names.mapNotNull { (uid, name) ->
                    val videos = joined[uid].orEmpty()
                        .distinctBy { it.videoId }
                    if (videos.isEmpty()) {
                        null
                    } else {
                        ImportedPlaylist(name, videos)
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
}
