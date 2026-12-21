package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TubeLibreTubePlaylistsTest {

    @Test
    fun decodeReadsLocalPlaylists() {
        val json = """{"localPlaylists":[{"playlist":{"name":"Road"},
            "videos":[{"videoId":"wxmYUyLS47w","title":"Song",
            "thumbnailUrl":"https://example.com/a.jpg","duration":10},
            {"videoId":"","title":"junk"},
            {"videoId":"wxmYUyLS47w","title":"again"}]}]}"""
        val out = TubeLibreTubePlaylists.decode(json)
        assertEquals(1, out?.size)
        assertEquals("Road", out?.first()?.name)
        assertEquals(1, out?.first()?.videos?.size)
        assertEquals("Song", out?.first()?.videos?.first()?.title)
        assertEquals(
            "https://example.com/a.jpg",
            out?.first()?.videos?.first()?.thumbnailUrl,
        )
    }

    @Test
    fun decodeReadsPipedPlaylists() {
        val json = """{"playlists":[{"name":"",
            "videos":["https://www.youtube.com/watch?v=abc-DEF_123&t=5",
            "https://youtu.be/wxmYUyLS47w?si=x",
            "https://example.com/watch?v=nope"]}]}"""
        val out = TubeLibreTubePlaylists.decode(json)
        assertEquals("Imported Playlist", out?.first()?.name)
        assertEquals(
            listOf("abc-DEF_123", "wxmYUyLS47w"),
            out?.first()?.videos?.map { it.videoId },
        )
    }

    @Test
    fun decodeRefusesOtherShapes() {
        assertNull(TubeLibreTubePlaylists.decode("""{"subscriptions":[]}"""))
        assertNull(TubeLibreTubePlaylists.decode("not json"))
        assertEquals(
            emptyList<TubeLibreTubePlaylists.ImportedPlaylist>(),
            TubeLibreTubePlaylists.decode("""{"localPlaylists":[]}"""),
        )
    }
}
