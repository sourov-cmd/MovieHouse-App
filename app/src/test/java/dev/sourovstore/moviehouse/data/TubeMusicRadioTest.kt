package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The music radio's queue logic, checked directly — no Android, no
 * network: starting a radio, appending its next page, and knowing when
 * that page is owed are pure decisions (TubeMusicRadio).
 */
class TubeMusicRadioTest {

    private fun song(id: String) = TubeSong(
        videoId = id,
        title = "Song $id",
        artist = "Artist",
        album = null,
        thumbnailUrl = null,
        durationText = null,
    )

    private fun ids(songs: List<TubeSong>) = songs.map { it.videoId }

    @Test
    fun `radio starts at the seed and drops the page's repeat of it`() {
        val radio = TubeMusicRadio.start(
            song("seed"),
            listOf(song("seed"), song("b"), song("c")),
        )
        assertEquals(listOf("seed", "b", "c"), ids(radio))
    }

    @Test
    fun `appending a page keeps the standing order and drops repeats`() {
        val standing = listOf(song("seed"), song("b"), song("c"))
        val merged = TubeMusicRadio.append(
            standing,
            listOf(song("c"), song("d"), song("d"), song("e")),
        )
        assertEquals(listOf("seed", "b", "c", "d", "e"), ids(merged))
    }

    @Test
    fun `a page of repeats only appends nothing`() {
        val standing = listOf(song("seed"), song("b"))
        val merged = TubeMusicRadio.append(standing, listOf(song("b"), song("seed")))
        assertEquals(ids(standing), ids(merged))
    }

    @Test
    fun `the next page is owed in the last three songs`() {
        val songs = listOf(song("a"), song("b"), song("c"), song("d"), song("e"))
        assertFalse(TubeMusicRadio.needsMore(TubeMusicQueue(songs, 0)))
        assertFalse(TubeMusicRadio.needsMore(TubeMusicQueue(songs, 1)))
        assertTrue(TubeMusicRadio.needsMore(TubeMusicQueue(songs, 2)))
        assertTrue(TubeMusicRadio.needsMore(TubeMusicQueue(songs, 4)))
        assertTrue(TubeMusicRadio.needsMore(null))
    }
}
