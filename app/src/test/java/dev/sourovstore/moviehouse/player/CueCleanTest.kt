package dev.sourovstore.moviehouse.player

import androidx.media3.common.text.Cue
import dev.sourovstore.moviehouse.ui.player.CueClean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The uploader's caption adverts never reach the screen; dialogue always does. */
class CueCleanTest {
    @Test fun theAdvertsSeenInTheLabAreDropped() {
        // exactly what "Qurbani" showed over its first minutes (lab, 2026-10-10)
        assertTrue(CueClean.isAdvert("🚀 Bookmark Our Main Site — CINEFREAK.TOP"))
        assertTrue(CueClean.isAdvert("Downloaded from CINEFREAK.NET"))
        assertEquals("", CueClean.text("🚀 Bookmark Our Main Site — CINEFREAK.TOP\nDownloaded from CINEFREAK.NET"))
    }

    @Test fun otherUploaderAdvertsAreDroppedToo() {
        assertTrue(CueClean.isAdvert("Visit www.somesite.xyz for more movies"))
        assertTrue(CueClean.isAdvert("Join our Telegram: t.me/x — moviesite.lol"))
        assertTrue(CueClean.isAdvert("movielinkbd.li"))
    }

    @Test fun dialogueStays() {
        listOf("Where were you last night?", "I sent it to his email at gmail.com", "Visit your mother, Vikram.",
            "Bookmark the page, then call me.", "আমি আসছি", "मैं आ रहा हूँ").forEach {
            assertFalse(it, CueClean.isAdvert(it))
            assertEquals(it, CueClean.text(it))
        }
    }

    @Test fun aMixedCueKeepsItsDialogue() {
        val c = Cue.Builder().setText("Downloaded from CINEFREAK.NET\nRun!").build()
        val out = CueClean.cues(listOf(c, Cue.Builder().setText("Downloaded from CINEFREAK.NET").build()))
        assertEquals(1, out.size)
        assertEquals("Run!", out[0].text.toString())
    }

    @Test fun nothingIsEmptyNull() {
        assertEquals("", CueClean.text(null))
        assertEquals("", CueClean.text(""))
    }

    @Test fun siteStampedTrackNamesAreRecognised() {
        // the track names inside the "Pukar" file (ffprobe, lab 2026-10-10)
        assertTrue(CueClean.isSiteName("CINEFREAK.TOP"))
        assertTrue(CueClean.isSiteName("CINEFREAK SUB"))
        listOf("Hindi", "Director's Commentary", "English SDH", "Stereo").forEach { assertFalse(it, CueClean.isSiteName(it)) }
    }
}
