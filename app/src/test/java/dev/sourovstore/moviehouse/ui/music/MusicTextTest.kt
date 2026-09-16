package dev.sourovstore.moviehouse.ui.music

import dev.sourovstore.moviehouse.data.Card
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * What a music row says about itself.
 *
 * The numbers are their own, measured on their music channel 2026-09-16: a single runs
 * 164 s, an audio jukebox 6,096 s, and some rows publish no length at all. A row that
 * cannot say how long it is must print nothing rather than "0:00", which would read as a
 * broken song.
 */
class MusicTextTest {

    @Test
    fun `a song prints as minutes and seconds`() {
        assertEquals("2:44", songTime(164))
        assertEquals("3:02", songTime(182))
        assertEquals("0:07", songTime(7))
    }

    @Test
    fun `an hour-long mix prints hours`() {
        assertEquals("1:41:36", songTime(6096))
        assertEquals("1:00:00", songTime(3600))
    }

    @Test
    fun `an unknown length prints nothing at all`() {
        assertEquals("", songTime(0))
        assertEquals("", songTime(-5))
    }

    @Test
    fun `the second line is their genre and the running time`() {
        val card = Card(
            id = -1, title = "LAAL PARI (Song): Yo Yo Honey Singh",
            mbGenres = listOf("Desi", "Pop"), durationSeconds = 164,
        )
        assertEquals("Desi  ·  2:44", songLine(card))
    }

    @Test
    fun `a row with no genre and no length has no second line`() {
        assertEquals("", songLine(Card(id = -2, title = "Untitled")))
        assertEquals("Pop", songLine(Card(id = -3, title = "x", mbGenres = listOf("Pop"))))
        assertEquals("2:44", songLine(Card(id = -4, title = "x", durationSeconds = 164)))
    }
}
