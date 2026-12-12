package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Liked songs and saved collections, checked directly — no YouTube
 * account is involved: the store only ever holds this device's own
 * keeps, and the Music/Library lists are what show them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeMusicSaveStoreTest {

    @Before
    fun setUp() {
        TubeMusicSaveStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeMusicSaveStore.clearLiked()
        TubeMusicSaveStore.clearCollections()
    }

    private fun song(id: String) = TubeSong(
        videoId = id,
        title = "Song $id",
        artist = "Artist $id",
        album = "Album $id",
        thumbnailUrl = "https://thumb/$id",
        durationText = "3:21",
        artistBrowseId = "UC$id",
        albumBrowseId = "MPREb_$id",
    )

    @Test
    fun `nothing liked or saved by default, a liked song is liked`() {
        assertFalse(TubeMusicSaveStore.isLiked("s1"))
        assertTrue(TubeMusicSaveStore.toggleLiked(song("s1")))
        assertTrue(TubeMusicSaveStore.isLiked("s1"))
        assertFalse(TubeMusicSaveStore.isLiked("s2"))
        assertEquals(listOf("s1"), TubeMusicSaveStore.likedSongs.map { it.videoId })
    }

    @Test
    fun `liking again unlikes, newest stands first, a blank id likes nothing`() {
        TubeMusicSaveStore.toggleLiked(song("s1"))
        TubeMusicSaveStore.toggleLiked(song("s2"))
        assertEquals(listOf("s2", "s1"), TubeMusicSaveStore.likedSongs.map { it.videoId })
        assertFalse(TubeMusicSaveStore.toggleLiked(song("s2")))
        assertEquals(listOf("s1"), TubeMusicSaveStore.likedSongs.map { it.videoId })
        assertFalse(TubeMusicSaveStore.toggleLiked(song("")))
        assertEquals(listOf("s1"), TubeMusicSaveStore.likedSongs.map { it.videoId })
    }

    @Test
    fun `liked songs survive a re-init whole, in order`() {
        TubeMusicSaveStore.toggleLiked(song("s1"))
        TubeMusicSaveStore.toggleLiked(song("s2"))
        TubeMusicSaveStore.init(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(listOf(song("s2"), song("s1")), TubeMusicSaveStore.likedSongs)
    }

    @Test
    fun `a saved album and playlist stand apart, saving again unsaves`() {
        assertTrue(
            TubeMusicSaveStore.toggleCollection(
                TubeSavedCollectionKind.ALBUM, "MPREb_x", "Album X", "Artist", "https://thumb/x",
            ),
        )
        assertTrue(
            TubeMusicSaveStore.toggleCollection(
                TubeSavedCollectionKind.PLAYLIST, "PLx", "List X", "Owner", null,
            ),
        )
        // The same id under the other kind is a different keep.
        assertFalse(TubeMusicSaveStore.isSaved(TubeSavedCollectionKind.PLAYLIST, "MPREb_x"))
        assertEquals(
            listOf("PLx", "MPREb_x"),
            TubeMusicSaveStore.collections.map { it.id },
        )
        assertFalse(
            TubeMusicSaveStore.toggleCollection(
                TubeSavedCollectionKind.ALBUM, "MPREb_x", "Album X", "Artist", null,
            ),
        )
        assertEquals(listOf("PLx"), TubeMusicSaveStore.collections.map { it.id })
        assertFalse(
            TubeMusicSaveStore.toggleCollection(
                TubeSavedCollectionKind.ALBUM, "", "Album", "", null,
            ),
        )
    }

    @Test
    fun `collections survive a re-init, clear forgets both lists`() {
        TubeMusicSaveStore.toggleLiked(song("s1"))
        TubeMusicSaveStore.toggleCollection(
            TubeSavedCollectionKind.ALBUM, "MPREb_x", "Album X", "Artist", "https://thumb/x",
        )
        TubeMusicSaveStore.init(ApplicationProvider.getApplicationContext<Context>())
        val saved = TubeMusicSaveStore.collections.single()
        assertEquals(TubeSavedCollectionKind.ALBUM, saved.kind)
        assertEquals("Album X", saved.title)
        assertEquals("Artist", saved.subtitle)
        assertEquals("https://thumb/x", saved.thumbnailUrl)
        TubeMusicSaveStore.clearLiked()
        TubeMusicSaveStore.clearCollections()
        assertTrue(TubeMusicSaveStore.likedSongs.isEmpty())
        assertTrue(TubeMusicSaveStore.collections.isEmpty())
    }
}
