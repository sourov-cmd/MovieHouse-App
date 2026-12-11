package dev.sourovstore.moviehouse.download

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * A refused service start must never crash a download command (crash backlog,
 * 2026-12-11: ForegroundServiceStartNotAllowedException and
 * BackgroundServiceStartNotAllowedException rows against the download service
 * in the post-1.2.71 records). Both refusals are IllegalStateExceptions thrown
 * synchronously where the start is asked for; the command then goes straight
 * to the in-process manager instead. Anything else is a real failure and is
 * not swallowed.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class DownloadServiceStartTest {

    /** Stands in for Android's two start-refusal exceptions, both IllegalState. */
    private class StartRefused : IllegalStateException("refused")

    @Test
    fun `an allowed service start runs the service route only`() {
        var direct = 0
        val viaService = Downloads.dispatchDownloadCommand(
            viaService = { },
            direct = { direct += 1 },
        )
        assertTrue(viaService)
        assertEquals(0, direct)
    }

    @Test
    fun `a refused service start applies the command directly instead`() {
        var direct = 0
        val viaService = Downloads.dispatchDownloadCommand(
            viaService = { throw StartRefused() },
            direct = { direct += 1 },
        )
        assertFalse(viaService)
        assertEquals(1, direct)
    }

    @Test
    fun `any other failure is not swallowed and nothing is applied`() {
        var direct = 0
        try {
            Downloads.dispatchDownloadCommand(
                viaService = { throw IllegalArgumentException("broken") },
                direct = { direct += 1 },
            )
            fail("the failure should have been thrown on")
        } catch (e: IllegalArgumentException) {
            assertEquals("broken", e.message)
        }
        assertEquals(0, direct)
    }
}
