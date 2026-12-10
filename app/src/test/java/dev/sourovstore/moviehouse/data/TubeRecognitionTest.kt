package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Music recognition's first piece, checked directly — the history codec and
 * store rules and the audio measurements are pure logic, so the tests run
 * on the plain JUnit runner with no microphone and no matcher.
 */
class TubeRecognitionTest {

    private fun song(
        trackId: String = "t1",
        title: String = "Blue Sky",
        artist: String = "The Band",
        at: Long = 1_000L,
    ) = TubeRecognizedSong(
        trackId = trackId,
        title = title,
        artist = artist,
        album = "First Album",
        coverArtUrl = "https://example.com/cover.jpg",
        youtubeVideoId = "abc123",
        recognizedAt = at,
    )

    @Test
    fun `a song survives the store round trip`() {
        assertEquals(song(), TubeRecognitionCodec.decode(TubeRecognitionCodec.encode(song())))
    }

    @Test
    fun `empty optional fields come back null, not blank`() {
        val bare = TubeRecognizedSong(trackId = "", title = "Solo", artist = "", recognizedAt = 5L)
        val back = TubeRecognitionCodec.decode(TubeRecognitionCodec.encode(bare))
        assertEquals(bare, back)
        assertNull(back?.album)
        assertNull(back?.coverArtUrl)
        assertNull(back?.youtubeVideoId)
    }

    @Test
    fun `broken stored rows are dropped, not crashed on`() {
        assertNull(TubeRecognitionCodec.decode("only-one-field"))
        assertNull(TubeRecognitionCodec.decode("t1\u0001\u0001Artist\u0001\u0001\u0001\u0001100"))
        assertNull(TubeRecognitionCodec.decode("t1\u0001Title\u0001Artist\u0001\u0001\u0001\u0001not-a-time"))
    }

    @Test
    fun `the same song is the same row by track id, else by title and artist`() {
        assertEquals(song(at = 1L).key, song(at = 2L).key)
        val noId = song(trackId = "", title = "Blue Sky", artist = "the band")
        val noIdAgain = song(trackId = "", title = "blue sky", artist = "The Band")
        assertEquals(noId.key, noIdAgain.key)
        assertEquals("Blue Sky The Band", song().searchQuery)
    }

    @Test
    fun `history keeps newest first, moves a repeat to the front, and caps`() {
        TubeRecognitionStore.clear()
        TubeRecognitionStore.record(song(trackId = "a", title = "A", at = 1L))
        TubeRecognitionStore.record(song(trackId = "b", title = "B", at = 2L))
        TubeRecognitionStore.record(song(trackId = "a", title = "A", at = 3L))
        assertEquals(listOf("a", "b"), TubeRecognitionStore.history.map { it.trackId })
        TubeRecognitionStore.remove("a")
        assertEquals(listOf("b"), TubeRecognitionStore.history.map { it.trackId })
        repeat(TubeRecognitionStore.MAX + 5) { i ->
            TubeRecognitionStore.record(song(trackId = "x$i", title = "X$i", at = 10L + i))
        }
        assertEquals(TubeRecognitionStore.MAX, TubeRecognitionStore.history.size)
        TubeRecognitionStore.clear()
        assertTrue(TubeRecognitionStore.history.isEmpty())
    }

    @Test
    fun `a blank title is never recorded`() {
        TubeRecognitionStore.clear()
        TubeRecognitionStore.record(song(title = "  "))
        assertTrue(TubeRecognitionStore.history.isEmpty())
    }

    @Test
    fun `silence measures zero and is too quiet`() {
        val silence = ShortArray(1600)
        assertEquals(0f, TubeAudioLevel.rms(silence), 0.0001f)
        assertEquals(0f, TubeAudioLevel.peak(silence), 0.0001f)
        assertTrue(TubeAudioLevel.tooQuiet(TubeAudioLevel.peak(silence)))
    }

    @Test
    fun `a loud signal measures loud and is not too quiet`() {
        val loud = ShortArray(1600) { if (it % 2 == 0) 16_384 else -16_384 }
        assertEquals(0.5f, TubeAudioLevel.rms(loud), 0.001f)
        assertEquals(0.5f, TubeAudioLevel.peak(loud), 0.001f)
        assertFalse(TubeAudioLevel.tooQuiet(TubeAudioLevel.peak(loud)))
        // Only the first count samples are measured.
        val mixed = shortArrayOf(0, 0, 32_767)
        assertEquals(0f, TubeAudioLevel.peak(mixed, 2), 0.0001f)
    }

    @Test
    fun `the display level lifts quiet sound and stays in range`() {
        assertEquals(0f, TubeAudioLevel.display(0f), 0.0001f)
        assertEquals(1f, TubeAudioLevel.display(1f), 0.0001f)
        assertTrue(TubeAudioLevel.display(0.01f) > 0.01f)
        assertEquals(1f, TubeAudioLevel.display(2f), 0.0001f)
    }
}
