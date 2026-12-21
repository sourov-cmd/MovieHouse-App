package dev.sourovstore.moviehouse.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeTakeoutArchiveTest {

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray =
        ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                for ((name, text) in entries) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }.toByteArray()

    @Test
    fun plainFilesAndEmptyArchivesAreRefused() {
        assertNull(TubeTakeoutArchive.decode(emptyList(), 1L))
        assertNull(
            TubeTakeoutArchive.decode(
                listOf("not a zip".toByteArray()),
                1L,
            ),
        )
        assertNull(
            TubeTakeoutArchive.decode(
                listOf(zipOf("readme.txt" to "hello")),
                1L,
            ),
        )
    }

    @Test
    fun everyPartOfTheExportIsReadOnce() {
        val first = zipOf(
            "Takeout/YouTube/subscriptions/subscriptions.csv" to
                "Channel ID,Channel URL,Channel title\n" +
                "UCaaaaaaaaaaaaaaaaaaaaaa,https://youtube.com/channel/x,Alpha\n",
            "Takeout/YouTube/playlists/Favourites-videos.csv" to
                "Video ID,Playlist Video Creation Timestamp\n" +
                "dQw4w9WgXcQ,2024-01-01\n",
            "Takeout/YouTube/playlists/Watch later-videos.csv" to
                "Video ID,Playlist Video Creation Timestamp\n" +
                "aqz-KE-bpKQ,2024-01-02\n",
        )
        val second = zipOf(
            "Takeout/My Activity/YouTube/MyActivity.json" to
                """[{"header":"YouTube","title":"Liked Never Gonna",""" +
                """"titleUrl":"https://www.youtube.com/watch?v=dQw4w9WgXcQ",""" +
                """"time":"2024-05-01T10:00:00Z"}]""",
        )
        val found = TubeTakeoutArchive.decode(
            listOf(first, second),
            1_000L,
        )
        assertEquals(1, found?.subscriptions?.size)
        assertEquals("Alpha", found?.subscriptions?.first()?.name)
        assertEquals(2, found?.playlists?.size)
        assertTrue(
            found?.playlists?.any {
                it.watchLater && it.videoIds == listOf("aqz-KE-bpKQ")
            } == true,
        )
        assertEquals(1, found?.likes?.size)
        assertEquals("dQw4w9WgXcQ", found?.likes?.first()?.videoId)
    }
}
