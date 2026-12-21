package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubePlaylistFileTest {

    private fun entry(name: String, kind: String? = null) =
        TubePlaylistFile.Entry(
            name = name,
            kind = kind,
            isMusic = false,
            videos = listOf(
                TubePlaylistFile.Video(
                    videoId = "wxmYUyLS47w",
                    title = "Song \"quoted\"",
                    channelName = "Channel",
                    thumbnailUrl = "https://example.com/a.jpg",
                    addedAt = 123L,
                ),
                TubePlaylistFile.Video(
                    videoId = "not-an-id",
                    title = "Device file",
                    channelName = "",
                    thumbnailUrl = null,
                    addedAt = null,
                ),
            ),
        )

    @Test
    fun archiveRoundTripsListsAndKinds() {
        val bytes = TubePlaylistFile.encodeArchive(
            listOf(
                entry("Watch later", "watch_later"),
                entry("Mix"),
                entry("mix"),
            ),
            exportedAt = 999L,
        )
        val out = TubePlaylistFile.decode(bytes)
        assertEquals(3, out?.size)
        assertEquals("watch_later", out?.first()?.kind)
        assertEquals("Mix", out?.get(1)?.name)
        assertEquals("mix", out?.get(2)?.name)
        // The device-file id never travels.
        assertEquals(1, out?.first()?.videos?.size)
        assertEquals("Song \"quoted\"", out?.first()?.videos?.first()?.title)
        assertEquals(123L, out?.first()?.videos?.first()?.addedAt)
    }

    @Test
    fun singleJsonReadsAndOtherKindsRefused() {
        val json = TubePlaylistFile.encode(entry("Road"), 1L)
        assertTrue(json.contains("\"format\": \"flow-playlist\""))
        val out = TubePlaylistFile.decode(json.toByteArray(Charsets.UTF_8))
        assertEquals("Road", out?.first()?.name)
        assertNull(
            TubePlaylistFile.decode(
                """{"format":"other","version":1}"""
                    .toByteArray(Charsets.UTF_8),
            ),
        )
        assertNull(
            TubePlaylistFile.decode(
                json.replace("\"version\": 1", "\"version\": 2")
                    .toByteArray(Charsets.UTF_8),
            ),
        )
        assertNull(
            TubePlaylistFile.decode("not json".toByteArray(Charsets.UTF_8)),
        )
    }

    @Test
    fun fileNameIsSafe() {
        assertEquals("a_b_c.json", TubePlaylistFile.fileName("a/b:c"))
        assertEquals("flow-playlist.json", TubePlaylistFile.fileName("  "))
    }
}
