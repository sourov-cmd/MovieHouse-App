package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TubePlaylistCsvTest {

    @Test
    fun decodeReadsIdsPastTheHeader() {
        val csv = "Video ID,Playlist Video Creation Timestamp\n" +
            "wxmYUyLS47w,2026-02-25T19:35:57+00:00\n" +
            "abc-DEF_123,2026-02-26T10:00:00+00:00\n"
        assertEquals(
            listOf("wxmYUyLS47w", "abc-DEF_123"),
            TubePlaylistCsv.decode(csv),
        )
    }

    @Test
    fun decodeDropsJunkAndDuplicates() {
        val csv = "\nnot a video!,2026-01-01\n" +
            "wxmYUyLS47w,2026-01-01\nwxmYUyLS47w,2026-01-02\n,2026-01-03\n"
        assertEquals(listOf("wxmYUyLS47w"), TubePlaylistCsv.decode(csv))
        assertEquals(emptyList<String>(), TubePlaylistCsv.decode(""))
    }

    @Test
    fun playlistNameStripsTheVideosEnding() {
        assertEquals(
            "Watch later",
            TubePlaylistCsv.playlistName("Watch later-videos.csv"),
        )
        assertEquals(
            "Road songs",
            TubePlaylistCsv.playlistName("Road songs videos (1).csv"),
        )
        assertEquals(
            "Imported Playlist",
            TubePlaylistCsv.playlistName("-videos.csv"),
        )
    }

    @Test
    fun numberedWatchLaterIsNotWatchLater() {
        assertTrue(
            TubePlaylistCsv.isWatchLater(
                "Watch later-videos.csv", "Watch later",
            ),
        )
        assertFalse(
            TubePlaylistCsv.isWatchLater(
                "Watch later-videos (1).csv", "Watch later",
            ),
        )
        assertFalse(
            TubePlaylistCsv.isWatchLater(
                "Road songs-videos.csv", "Road songs",
            ),
        )
    }
}
