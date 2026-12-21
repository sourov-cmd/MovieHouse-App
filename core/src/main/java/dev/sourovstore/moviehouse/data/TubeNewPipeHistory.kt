package dev.sourovstore.moviehouse.data

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayInputStream
import java.io.File
import java.time.OffsetDateTime
import java.util.zip.ZipInputStream

/**
 * MH TUBE — NEWPIPE HISTORY FILE (Flow's kind, own code)
 * =============================================================================
 * A NewPipe backup is a ZIP holding `newpipe.db` (or the .db file
 * itself). Flow reads its watch history from that SQLite database:
 * `stream_history` joined to `streams` for the video's url, title,
 * duration (seconds), uploader and thumbnail, and to `stream_state`
 * for how far it was played, newest access first. Rows whose url
 * names no YouTube video, or with a blank title, are skipped; a
 * missing thumbnail falls back to the standard one; the played
 * position never passes the length. Access dates stand as epoch
 * millis, a numeric string, or an ISO offset date-time; a row with
 * no readable date stands just before the one above it. A file with
 * no readable database, or no history rows, is refused (null).
 */
object TubeNewPipeHistory {

    /** The database bytes inside [bytes]: the ZIP's newpipe.db, or the file itself. */
    fun databaseBytes(bytes: ByteArray): ByteArray? {
        val isZip = bytes.size > 4 &&
            bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return bytes.takeIf { it.isNotEmpty() }
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "newpipe.db" ||
                    entry.name.endsWith("/newpipe.db")
                ) {
                    return zip.readBytes().takeIf { it.isNotEmpty() }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return null
    }

    /** The YouTube video id a stream url names, or null. */
    fun videoIdFromUrl(url: String): String? = when {
        url.contains("youtube.com/watch") -> {
            val queryStart = url.indexOf('?')
            if (queryStart == -1) {
                null
            } else {
                url.substring(queryStart + 1)
                    .split('&')
                    .firstOrNull { it.startsWith("v=") }
                    ?.substring(2)
                    ?.takeIf { it.isNotBlank() }
            }
        }
        url.contains("youtu.be/") -> url
            .substringAfter("youtu.be/")
            .substringBefore("?")
            .substringBefore("/")
            .takeIf { it.isNotBlank() }
        else -> null
    }

    /** An access date as epoch millis, from a number or a date string. */
    fun timestampMillis(raw: Any?): Long? = when (raw) {
        is Long -> raw
        is Number -> raw.toLong()
        is String -> raw.trim().let { text ->
            text.toLongOrNull()
                ?: runCatching {
                    OffsetDateTime.parse(text).toInstant().toEpochMilli()
                }.getOrNull()
        }
        else -> null
    }

    /**
     * The history rows in a NewPipe backup [bytes], newest first, or
     * null when the file holds no readable database or no rows.
     * [cacheDir] holds the temporary database while it is read.
     */
    fun decode(
        bytes: ByteArray,
        cacheDir: File,
        nowMillis: Long,
    ): List<TubeHistoryEntry>? {
        val dbBytes = databaseBytes(bytes) ?: return null
        val temp = File(cacheDir, "newpipe_history_$nowMillis.db")
        return try {
            temp.writeBytes(dbBytes)
            val db = SQLiteDatabase.openDatabase(
                temp.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            )
            val entries = mutableListOf<TubeHistoryEntry>()
            try {
                db.rawQuery(
                    "SELECT s.url, s.title, s.duration, s.uploader, " +
                        "s.thumbnail_url, h.access_date, " +
                        "COALESCE(ss.progress_time, 0) " +
                        "FROM stream_history h " +
                        "INNER JOIN streams s ON s.uid = h.stream_id " +
                        "LEFT JOIN stream_state ss " +
                        "ON ss.stream_id = s.uid " +
                        "ORDER BY h.access_date DESC",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val videoId = videoIdFromUrl(
                            cursor.getString(0).orEmpty(),
                        ) ?: continue
                        val title = cursor.getString(1).orEmpty()
                        if (title.isBlank()) continue
                        val durationMs = if (cursor.isNull(2)) {
                            0L
                        } else {
                            cursor.getLong(2).coerceAtLeast(0L) * 1000L
                        }
                        val rawPosition = if (cursor.isNull(6)) {
                            0L
                        } else {
                            cursor.getLong(6).coerceAtLeast(0L)
                        }
                        entries += TubeHistoryEntry(
                            videoId = videoId,
                            title = title,
                            channelName = cursor.getString(3).orEmpty(),
                            thumbnailUrl = cursor.getString(4)
                                ?.takeIf { it.isNotBlank() }
                                ?: "https://i.ytimg.com/vi/" + videoId +
                                "/hqdefault.jpg",
                            watchedAt = readTimestamp(cursor, 5)
                                ?: (nowMillis - entries.size),
                            positionMs = if (durationMs > 0L) {
                                rawPosition.coerceAtMost(durationMs)
                            } else {
                                rawPosition
                            },
                            durationMs = durationMs,
                        )
                    }
                }
            } finally {
                db.close()
            }
            entries.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            temp.delete()
        }
    }

    private fun readTimestamp(cursor: Cursor, column: Int): Long? {
        if (cursor.isNull(column)) return null
        return when (cursor.getType(column)) {
            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(column)
            Cursor.FIELD_TYPE_STRING ->
                timestampMillis(cursor.getString(column))
            else -> null
        }
    }
}
