package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Song/Video switch's match, checked directly — no Android, no
 * network: which search rows count as a song's official video and
 * which are another recording's picture (TubeMusicVideoMatch).
 */
class TubeMusicVideoTest {

    private fun song(
        id: String = "song1",
        title: String = "Song One",
        artist: String = "Artist A",
        duration: String? = "3:45",
        artistBrowseId: String? = "UCartistA",
        isVideo: Boolean = false,
    ) = TubeSong(id, title, artist, null, null, duration, artistBrowseId, null, isVideo)

    @Test
    fun `the official video matches under its own title forms`() {
        val s = song()
        assertTrue(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid1", "Song One (Official Music Video)", duration = "3:58", isVideo = true),
            ),
        )
        assertTrue(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid2", "Artist A - Song One (Official Video)", duration = "4:01", isVideo = true),
            ),
        )
        assertTrue(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid3", "Song One", duration = null, isVideo = true),
            ),
        )
    }

    @Test
    fun `a song row, another artist and another title never match`() {
        val s = song()
        // The album track itself, and any row YouTube does not call a video.
        assertFalse(TubeMusicVideoMatch.isOfficialVideoOf(s, song("song1")))
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid1", "Song One (Official Music Video)", isVideo = false),
            ),
        )
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s,
                song(
                    "vid2", "Song One (Official Music Video)",
                    artist = "Artist B", artistBrowseId = "UCartistB", isVideo = true,
                ),
            ),
        )
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid3", "Song Two (Official Music Video)", isVideo = true),
            ),
        )
    }

    @Test
    fun `other versions and implausible lengths are refused`() {
        val s = song()
        for (title in listOf(
            "Song One (Official Audio)",
            "Song One (Live)",
            "Song One (Remix) (Official Video)",
            "Song One (Official Lyric Video)",
            "Song One (Visualizer)",
        )) {
            assertFalse(
                title,
                TubeMusicVideoMatch.isOfficialVideoOf(s, song("vidX", title, isVideo = true)),
            )
        }
        // Half the song and twice-plus are not this song's video.
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid1", "Song One (Official Video)", duration = "1:00", isVideo = true),
            ),
        )
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid2", "Song One (Official Video)", duration = "12:00", isVideo = true),
            ),
        )
    }

    @Test
    fun `a version word in the song's own title does not refuse its video`() {
        val s = song(title = "Song One (Live)")
        assertTrue(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s, song("vid1", "Song One (Live) (Official Video)", isVideo = true),
            ),
        )
    }

    @Test
    fun `pick takes the first official video and skips the rest`() {
        val s = song()
        val candidates = listOf(
            song("song1"),
            song("vidLive", "Song One (Live)", isVideo = true),
            song("vid1", "Artist A - Song One (Official Music Video)", duration = "3:52", isVideo = true),
            song("vid2", "Song One (Official Video)", isVideo = true),
        )
        assertEquals("vid1", TubeMusicVideoMatch.pick(s, candidates)?.videoId)
        assertNull(TubeMusicVideoMatch.pick(s, candidates.dropLast(2)))
    }

    @Test
    fun `artist identity by name when no browse ids stand`() {
        val s = song(artistBrowseId = null)
        assertTrue(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s,
                song(
                    "vid1", "Song One (Official Video)",
                    artistBrowseId = null, isVideo = true,
                ),
            ),
        )
        assertFalse(
            TubeMusicVideoMatch.isOfficialVideoOf(
                s,
                song(
                    "vid2", "Song One (Official Video)",
                    artist = "Someone Else", artistBrowseId = null, isVideo = true,
                ),
            ),
        )
    }
}
