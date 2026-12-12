package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The animated artwork matching, checked directly — no Android, no
 * network: which artist stands for a row, which titles are asked
 * about, whether an answer is really this song, which other releases
 * are worth asking about, how an answer is kept, and how sharp a loop
 * may get are pure decisions (TubeArtworkMatch).
 */
class TubeAnimatedArtworkTest {

    private fun song(
        title: String = "Midnight Run (feat. Guest)",
        artist: String = "The Band, Guest",
        album: String? = "Night Roads",
        durationText: String? = "3:45",
    ) = TubeSong(
        videoId = "v1",
        title = title,
        artist = artist,
        album = album,
        thumbnailUrl = null,
        durationText = durationText,
    )

    @Test
    fun `the first credited artist stands for the row, Topic tail off`() {
        assertEquals("The Band", TubeArtworkMatch.firstArtist("The Band, Guest"))
        assertEquals("The Band", TubeArtworkMatch.firstArtist("The Band & Guest"))
        assertEquals("The Band", TubeArtworkMatch.firstArtist("The Band - Topic"))
        assertEquals("Solo", TubeArtworkMatch.firstArtist("Solo"))
    }

    @Test
    fun `titles are asked as titled, then without brackets or featured tails`() {
        assertEquals(
            listOf("Midnight Run (feat. Guest)", "Midnight Run"),
            TubeArtworkMatch.queryTitles(song()),
        )
        assertEquals(listOf("Plain"), TubeArtworkMatch.queryTitles(song(title = "Plain")))
        assertEquals("Song", TubeArtworkMatch.baseTitle("Song [Official Video]"))
        assertEquals("Song", TubeArtworkMatch.baseTitle("Song feat. Guest"))
    }

    @Test
    fun `an answer stands only for the same song by the same artist`() {
        assertTrue(TubeArtworkMatch.accepts(song(), "Midnight Run", "The Band"))
        assertTrue(TubeArtworkMatch.accepts(song(), "Midnight Run (feat. Guest)", "The Band & Guest"))
        assertFalse(TubeArtworkMatch.accepts(song(), "Midnight Run", "Another Band"))
        assertFalse(TubeArtworkMatch.accepts(song(), "Daylight Run", "The Band"))
        assertFalse(TubeArtworkMatch.accepts(song(), null, "The Band"))
        assertFalse(TubeArtworkMatch.accepts(song(), "Midnight Run", null))
        assertFalse(TubeArtworkMatch.accepts(song(), "", ""))
    }

    @Test
    fun `album answers are shared by the album, Canvas answers belong to the song`() {
        assertEquals(
            TubeArtworkMatch.albumKey(song()),
            TubeArtworkMatch.albumKey(song(title = "Other Song")),
        )
        assertEquals(
            "canvas:the band|midnight run",
            TubeArtworkMatch.canvasKey(song()),
        )
        // No album: the title stands in for the release.
        assertEquals(
            "the band|midnight run",
            TubeArtworkMatch.albumKey(song(album = null)),
        )
    }

    @Test
    fun `lengths read as seconds, anything else is left out`() {
        assertEquals(225, TubeArtworkMatch.durationSeconds("3:45"))
        assertEquals(3723, TubeArtworkMatch.durationSeconds("1:02:03"))
        assertEquals(0, TubeArtworkMatch.durationSeconds(null))
        assertEquals(0, TubeArtworkMatch.durationSeconds("3"))
        assertEquals(0, TubeArtworkMatch.durationSeconds("live"))
    }

    @Test
    fun `other releases are the same song on a related release, never a compilation`() {
        fun catalog(
            id: Long,
            collection: String,
            collectionArtist: String = "The Band",
            trackCount: Int = 10,
            track: String = "Midnight Run",
            artist: String = "The Band",
        ) = TubeCatalogSong(track, artist, id, collection, collectionArtist, trackCount)

        val ids = TubeArtworkMatch.otherReleaseIds(
            song(),
            listOf(
                catalog(1, "Night Roads"),
                catalog(2, "Midnight Run - Single", trackCount = 1),
                catalog(3, "Greatest Hits", collectionArtist = "Various Artists"),
                catalog(4, "Unrelated Album"),
                catalog(5, "Night Roads (Remix)"),
                catalog(6, "Night Roads", track = "Daylight Run"),
                catalog(7, "Night Roads", artist = "Another Band"),
                catalog(8, "Night Roads Deluxe", trackCount = 14),
            ),
            asked = setOf("1"),
        )
        // Asked already (1), compilation (3), unrelated (4), a version
        // release for a plain song (5), another song (6) and another
        // artist (7) all stay out; the fuller album stands before the
        // single.
        assertEquals(listOf("8", "2"), ids)
    }

    @Test
    fun `kept answers round-trip, unreadable ones read as nothing kept`() {
        val loop = TubeArtworkMatch.Kept(TubeArtworkLoop("https://a/sq", "https://a/tall"), 100)
        assertEquals(loop, TubeArtworkMatch.decode(TubeArtworkMatch.encode(loop)))
        val canvas = TubeArtworkMatch.Kept(TubeArtworkLoop.canvas("https://a/c"), 100)
        assertEquals(canvas, TubeArtworkMatch.decode(TubeArtworkMatch.encode(canvas)))
        val miss = TubeArtworkMatch.Kept(null, 100)
        assertEquals(miss, TubeArtworkMatch.decode(TubeArtworkMatch.encode(miss)))
        assertNull(TubeArtworkMatch.decode("garbage"))
        assertNull(TubeArtworkMatch.decode("100||"))
        assertNull(TubeArtworkMatch.decode("100|canvas|"))
    }

    @Test
    fun `a found loop is kept longer than a miss`() {
        val day = 24L * 60 * 60 * 1000
        val found = TubeArtworkMatch.Kept(TubeArtworkLoop("https://a/sq", null), 0)
        val miss = TubeArtworkMatch.Kept(null, 0)
        assertTrue(TubeArtworkMatch.isFresh(found, 13 * day))
        assertFalse(TubeArtworkMatch.isFresh(found, 15 * day))
        assertTrue(TubeArtworkMatch.isFresh(miss, 2 * day))
        assertFalse(TubeArtworkMatch.isFresh(miss, 4 * day))
    }

    @Test
    fun `quality caps the loop width, Auto follows the space it plays in`() {
        assertEquals(500, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_LOW, 2000))
        assertEquals(800, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_MEDIUM, 2000))
        assertEquals(1080, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_HIGH, 2000))
        assertEquals(540, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_AUTO, 540))
        assertEquals(1080, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_AUTO, 4000))
        assertEquals(400, TubeArtworkMatch.qualityMaxWidth(TubeSettingsStore.ARTWORK_QUALITY_AUTO, 100))
    }

    @Test
    fun `a tall space takes the tall cut, falling back to the square one`() {
        val both = TubeArtworkLoop("sq", "tall")
        assertEquals("sq", both.urlFor(tallSpace = false))
        assertEquals("tall", both.urlFor(tallSpace = true))
        assertEquals("sq", TubeArtworkLoop("sq", null).urlFor(tallSpace = true))
        assertNull(TubeArtworkLoop(null, "tall").urlFor(tallSpace = false))
    }
}
