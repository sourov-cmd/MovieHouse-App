package dev.sourovstore.moviehouse.data

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeMetrolistTest {

    @Test
    fun emptyAndPlainFilesAreRefused() {
        val dir = File(System.getProperty("java.io.tmpdir"))
        assertNull(TubeMetrolist.decode(ByteArray(0), dir, 1L))
        assertNull(
            TubeMetrolist.decode("not a zip".toByteArray(), dir, 2L),
        )
    }

    @Test
    fun zipWithoutSongDbIsRefused() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("settings.preferences_pb"))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }.toByteArray()
        assertNull(TubeMetrolist.databaseBytes(bytes))
    }

    @Test
    fun songDbEntryIsRead() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("song.db"))
                zip.write("db-bytes".toByteArray())
                zip.closeEntry()
            }
        }.toByteArray()
        assertTrue(
            TubeMetrolist.databaseBytes(bytes)
                ?.contentEquals("db-bytes".toByteArray()) == true,
        )
    }

    @Test
    fun creditsJoinInOrderWithFirstUcChannel() {
        val credits = TubeMetrolist.credits(
            listOf(
                TubeMetrolist.ArtistRow("s1", "Second", "UCsecond", 1),
                TubeMetrolist.ArtistRow("s1", " First ", "UCfirst", 0),
                TubeMetrolist.ArtistRow("s2", "Solo", "not-a-channel", 0),
                TubeMetrolist.ArtistRow("s3", "  ", "UCblank", 0),
            ),
        )
        assertEquals("First, Second", credits["s1"]?.names)
        assertEquals("UCfirst", credits["s1"]?.channelId)
        assertEquals("Solo", credits["s2"]?.names)
        assertEquals("", credits["s2"]?.channelId)
        assertNull(credits["s3"])
    }
}
