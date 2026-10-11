package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.LibCopy
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.ui.player.DriveCopy
import dev.sourovstore.moviehouse.ui.player.isUnranged
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A Drive stream moves to its seekable copy by itself (owner, 2026-10-11). The sources here are the live
 * gateway's own answers for "Kohram" (2000006608) and "Krantiveer" (2000025441), measured 2026-10-11.
 */
@RunWith(RobolectricTestRunner::class)
class DriveCopyTest {
    private val ua = mapOf("User-Agent" to "Mozilla/5.0 (Linux; Android 13; Pixel 7)")
    private val drive = PlaySource(
        id = "lib:cf:c47e8270:d", provider = "Server 1 · Drive", label = "Hindi", quality = "480p", height = 480,
        type = "mkv", mime = "video/x-matroska", url = "https://video-downloads.googleusercontent.com/abc", headers = ua,
        verified = true, ok = true, depth = "media", reason = "no-range", bytes = 400_000_000,
    )
    private val direct = drive.copy(id = "lib:cf:5c35f8b9:c", provider = "Server 2", url = "https://pub-x.r2.dev/k.mkv", reason = "media")
    private val ready = LibCopy(
        ready = true, url = "https://pub-eb0d.r2.dev/Krantiveer%20480p.mkv", type = "mkv", mime = "video/x-matroska",
        bytes = 401_000_000, headers = ua,
    )

    @Test
    fun onlyADriveStreamIsWaitedFor() {
        assertEquals("c47e8270", DriveCopy.fidOf(drive))
        assertNull(DriveCopy.fidOf(direct))
        assertNull(DriveCopy.fidOf(null))
        // a MovieBox / other source with no-range but not a Library id is not ours to swap
        assertNull(DriveCopy.fidOf(drive.copy(id = "mb:123")))
        assertNull(DriveCopy.fidOf(drive.copy(id = "lib:cf:../x:d")))
    }

    @Test
    fun theCopyIsTheSameServerNowSeekable() {
        val c = DriveCopy.swapped(drive, ready)
        assertEquals("lib:cf:c47e8270:c", c.id)
        assertEquals("Server 1", c.provider)
        assertEquals(ready.url, c.url)
        assertEquals("480p", c.quality)
        assertEquals(480, c.height)
        assertEquals("Hindi", c.label)
        assertEquals("media", c.reason)
        assertFalse(isUnranged(c.reason))
        assertNull(DriveCopy.fidOf(c))
        val list = DriveCopy.replaced(listOf(drive, direct), drive, c)
        assertEquals(listOf(c, direct), list)
    }

    @Test
    fun scheduleAsksAboutTwentyFiveTimesInFortyFiveMinutes() {
        val w = DriveCopy.schedule()
        assertEquals(30_000L, w.first())
        assertTrue(w.sum() <= 45 * 60_000L)
        assertTrue(w.sum() > 40 * 60_000L)
        assertTrue(w.size in 20..30)
    }

    @Test
    fun waitsUntilReadyThenAnswersTheCopy() = runBlocking {
        var asked = 0
        val got = DriveCopy.await(drive, waits = List(5) { 1L }, ask = { fid ->
            assertEquals("c47e8270", fid)
            asked += 1
            if (asked < 3) LibCopy(ready = false) else ready
        })
        assertEquals(3, asked)
        assertEquals(ready.url, got?.url)
    }

    @Test
    fun stopsWhenTheViewerMovedOnAndSkipsWhileHeld() = runBlocking {
        var asked = 0
        val none = DriveCopy.await(drive, active = { false }, waits = List(5) { 1L }, ask = { asked += 1; ready })
        assertNull(none)
        assertEquals(0, asked)
        var held = 2
        val got = DriveCopy.await(drive, hold = { held-- > 0 }, waits = List(5) { 1L }, ask = { asked += 1; ready })
        assertEquals(1, asked)
        assertEquals(ready.url, got?.url)
        // network failures and never-ready end as null after the last wait, never an exception
        assertNull(DriveCopy.await(drive, waits = List(3) { 1L }, ask = { null }))
        assertNull(DriveCopy.await(direct, waits = List(3) { 1L }, ask = { ready }))
    }
}
