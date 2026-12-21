package dev.sourovstore.moviehouse.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TubeNewPipeHistoryTest {

    @Test
    fun videoIdFromUrlReadsWatchAndShortLinks() {
        assertEquals(
            "wxmYUyLS47w",
            TubeNewPipeHistory.videoIdFromUrl(
                "https://www.youtube.com/watch?v=wxmYUyLS47w&t=5",
            ),
        )
        assertEquals(
            "wxmYUyLS47w",
            TubeNewPipeHistory.videoIdFromUrl(
                "https://youtu.be/wxmYUyLS47w?si=x",
            ),
        )
        assertNull(
            TubeNewPipeHistory.videoIdFromUrl(
                "https://example.com/watch?v=nope",
            ),
        )
        assertNull(
            TubeNewPipeHistory.videoIdFromUrl(
                "https://www.youtube.com/watch",
            ),
        )
    }

    @Test
    fun timestampMillisReadsNumbersAndIsoDates() {
        assertEquals(123L, TubeNewPipeHistory.timestampMillis(123L))
        assertEquals(456L, TubeNewPipeHistory.timestampMillis(" 456 "))
        assertEquals(
            0L,
            TubeNewPipeHistory.timestampMillis(
                "1970-01-01T00:00:00+00:00",
            ),
        )
        assertNull(TubeNewPipeHistory.timestampMillis("not a date"))
        assertNull(TubeNewPipeHistory.timestampMillis(null))
    }

    @Test
    fun databaseBytesFindsDbInsideZip() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("settings.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("backup/newpipe.db"))
            zip.write(byteArrayOf(1, 2, 3))
            zip.closeEntry()
        }
        assertArrayEquals(
            byteArrayOf(1, 2, 3),
            TubeNewPipeHistory.databaseBytes(out.toByteArray()),
        )
    }

    @Test
    fun databaseBytesPassesPlainDbAndRefusesEmpty() {
        assertArrayEquals(
            byteArrayOf(9, 8),
            TubeNewPipeHistory.databaseBytes(byteArrayOf(9, 8)),
        )
        assertNull(TubeNewPipeHistory.databaseBytes(ByteArray(0)))
    }
}
