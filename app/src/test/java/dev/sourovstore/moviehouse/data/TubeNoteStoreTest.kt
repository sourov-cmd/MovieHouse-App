package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The notes store's one-note-per-target rule, checked directly — no
 * network, no client: the store only ever sees the text and subject the
 * callers hand it. Each test uses its own target ids, so no test can
 * overwrite another test's note.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeNoteStoreTest {

    private fun subject(title: String) = TubeNoteSubject(
        title = title,
        channelName = "Channel A",
        channelId = "UC_note_A",
        thumbnailUrl = "https://thumb/note",
        durationSeconds = 600,
    )

    @Before
    fun setUp() {
        TubeNoteStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeNoteStore.clear()
    }

    @Test
    fun `save then read returns the note with its subject`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_1", "  remember this  ", subject("Video One"))
        val note = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "v_note_1")
        assertEquals("remember this", note?.text)
        assertEquals("Video One", note?.subject?.title)
        assertEquals(600L, note?.subject?.durationSeconds)
        assertEquals("video:v_note_1", note?.key)
    }

    @Test
    fun `a video and a channel with the same id hold separate notes`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "same_id", "video note", subject("Video"))
        TubeNoteStore.save(TubeNoteKind.CHANNEL, "same_id", "channel note")
        assertEquals("video note", TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "same_id")?.text)
        assertEquals("channel note", TubeNoteStore.noteFor(TubeNoteKind.CHANNEL, "same_id")?.text)
        assertEquals(2, TubeNoteStore.notes.size)
    }

    @Test
    fun `blank text deletes the note`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_2", "to remove", subject("Video Two"))
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_2", "   ")
        assertNull(TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "v_note_2"))
        assertTrue(TubeNoteStore.notes.isEmpty())
    }

    @Test
    fun `re-saving keeps the stored subject when none is given`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_3", "first", subject("Video Three"))
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_3", "second")
        val note = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "v_note_3")
        assertEquals("second", note?.text)
        assertEquals("Video Three", note?.subject?.title)
        assertEquals("https://thumb/note", note?.subject?.thumbnailUrl)
    }

    @Test
    fun `newest edit leads the list`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_4", "first")
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_5", "second")
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_4", "edited")
        assertEquals(listOf("v_note_4", "v_note_5"), TubeNoteStore.notes.map { it.targetId })
    }

    @Test
    fun `delete removes one note and clear empties the list`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "v_note_6", "one")
        TubeNoteStore.save(TubeNoteKind.CHANNEL, "UC_note_B", "two")
        TubeNoteStore.delete(TubeNoteKind.VIDEO, "v_note_6")
        assertEquals(listOf("UC_note_B"), TubeNoteStore.notes.map { it.targetId })
        TubeNoteStore.clear()
        assertTrue(TubeNoteStore.notes.isEmpty())
    }
}
