package dev.sourovstore.moviehouse.download

import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE NOTIFICATION, AND THE PERMISSION THAT WAS NEVER ASKED FOR (owner, 2026-09-22)
 * =============================================================================
 * *"এখানে ডাউনলোড দিলে আগেরমতো করে নোটিফিকেশনও দেখাচ্ছে না"*. `POST_NOTIFICATIONS` sits in the
 * manifest (line 6) and a search of the whole of `app/src/main` on 2026-09-22 found no request for
 * it anywhere — so on Android 13+ it was never granted and not even the progress line could show.
 * These assert the rule that decides when to ask, and the words a finished or stopped download says.
 */
class DownloadNoticesTest {

    @Test
    fun `it is asked on Android 13 and up, once, and only while it is missing`() {
        assertTrue(DownloadNotices.permissionNeeded(Build.VERSION_CODES.TIRAMISU, alreadyGranted = false))
        assertTrue(DownloadNotices.permissionNeeded(36, alreadyGranted = false))
        assertFalse(DownloadNotices.permissionNeeded(36, alreadyGranted = true))
    }

    @Test
    fun `below Android 13 there is nothing to ask for`() {
        // minSdk is 24, and on those phones the dialog does not exist: asking would be a no-op that
        // looks like a bug in a log.
        assertFalse(DownloadNotices.permissionNeeded(24, alreadyGranted = false))
        assertFalse(DownloadNotices.permissionNeeded(Build.VERSION_CODES.S_V2, alreadyGranted = false))
    }

    @Test
    fun `a finished download names the film, an episode names the episode`() {
        assertEquals(
            "Irumudi [Tamil] is saved on this phone",
            DownloadNotices.finishedText("Irumudi [Tamil]"),
        )
        assertEquals(
            "Neagley [Hindi] · S1 E3 is saved on this phone",
            DownloadNotices.finishedText("Neagley [Hindi] · S1 E3"),
        )
        // The shelf row is built by DownloadMeta.display, so the two always agree.
        val meta = DownloadMeta(title = "Neagley [Hindi]", type = "tv", season = 1, episode = 3)
        assertEquals("Neagley [Hindi] · S1 E3", meta.display)
        assertEquals(
            DownloadNotices.finishedText(meta.display),
            "Neagley [Hindi] · S1 E3 is saved on this phone",
        )
    }

    @Test
    fun `a stopped download says what to do about it, and never blames the viewer`() {
        assertEquals(
            "Irumudi [Tamil] stopped — open Downloads to resume it",
            DownloadNotices.failedText("Irumudi [Tamil]"),
        )
        // No metadata at all must still produce a sentence, not "null is saved on this phone".
        assertEquals("Your download is saved on this phone", DownloadNotices.finishedText(""))
        assertEquals("A download stopped — open Downloads to resume it", DownloadNotices.failedText(""))
    }
}
