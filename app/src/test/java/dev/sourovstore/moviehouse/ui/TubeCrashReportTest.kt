package dev.sourovstore.moviehouse.ui

import dev.sourovstore.moviehouse.CrashTrap
import dev.sourovstore.moviehouse.parseCrashSummary
import dev.sourovstore.moviehouse.ui.mode.tubeCrashReportText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The crash report page's two pure pieces: folding a saved stack into
 * its summary, and the plain-text report Copy/Share hand over. The
 * stack below is in the shape printStackTrace writes — header line,
 * platform frames, our frames, a Caused by chain.
 */
class TubeCrashReportTest {

    private val stack = """
        java.lang.IllegalStateException: Player released twice
        	at android.os.Handler.dispatchMessage(Handler.java:106)
        	at dev.sourovstore.moviehouse.ui.mode.MhTubeWatchKt.release(MhTubeWatch.kt:412)
        	at dev.sourovstore.moviehouse.MainActivity.onDestroy(MainActivity.kt:88)
        Caused by: java.io.IOException: Broken pipe
        	at dev.sourovstore.moviehouse.data.TubeClient.post(TubeClient.kt:201)
        Caused by: java.net.SocketException: Connection reset
    """.trimIndent()

    @Test
    fun `summary folds exception message first own frame and causes`() {
        val summary = parseCrashSummary(stack)
        assertEquals("IllegalStateException", summary.exception)
        assertEquals("Player released twice", summary.message)
        assertEquals(
            "ui.mode.MhTubeWatchKt.release(MhTubeWatch.kt:412)",
            summary.firstOwnFrame,
        )
        assertEquals(2, summary.causedByCount)
    }

    @Test
    fun `no message and no own frame stay empty not invented`() {
        val summary = parseCrashSummary(
            "java.lang.OutOfMemoryError\n\tat java.util.Arrays.copyOf(Arrays.java:1)",
        )
        assertEquals("OutOfMemoryError", summary.exception)
        assertEquals("", summary.message)
        assertEquals("", summary.firstOwnFrame)
        assertEquals(0, summary.causedByCount)
    }

    @Test
    fun `an unreadable stack gives empty fields`() {
        val summary = parseCrashSummary("")
        assertEquals("", summary.exception)
        assertEquals("", summary.message)
        assertEquals("", summary.firstOwnFrame)
        assertEquals(0, summary.causedByCount)
    }

    @Test
    fun `report text carries summary sent state and the full stack`() {
        val crash = CrashTrap.LastCrash(
            stack = stack,
            thread = "main",
            whenMs = 1_700_000_000_000L,
            sent = false,
        )
        val text = tubeCrashReportText(
            crash = crash,
            summary = parseCrashSummary(stack),
            appVersion = "1.2.71",
            model = "Test Phone",
            whenText = "14 Nov 2023, 10:13 PM",
        )
        assertTrue(text.startsWith("MovieHouse crash report"))
        assertTrue(text.contains("Exception: IllegalStateException"))
        assertTrue(text.contains("Sent to MovieHouse: not yet"))
        assertTrue(text.contains("Full stack trace:"))
        assertTrue(text.endsWith("Caused by: java.net.SocketException: Connection reset"))
        assertFalse(text.contains("Sent to MovieHouse: yes"))
    }
}
