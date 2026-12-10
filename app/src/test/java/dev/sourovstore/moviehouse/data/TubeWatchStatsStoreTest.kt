package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The watch-time ledger's record rule, checked directly — no network, no
 * client: the store only ever sees the seconds the players hand it. Each
 * test uses its own video ids, so no test can record another test's video.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeWatchStatsStoreTest {

    @Before
    fun setUp() {
        TubeWatchStatsStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeWatchStatsStore.clear()
    }

    @Test
    fun `records a session with its seconds and song flag, newest first`() {
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", "https://thumb/v1", 600, isSong = false)
        TubeWatchStatsStore.record("s1", "Song s1", "Artist A", null, 180, isSong = true)
        val sessions = TubeWatchStatsStore.sessions
        assertEquals(2, sessions.size)
        assertEquals("s1", sessions[0].videoId)
        assertTrue(sessions[0].isSong)
        assertEquals(180L, sessions[0].secondsWatched)
        assertEquals("v1", sessions[1].videoId)
        assertEquals(600L, sessions[1].secondsWatched)
        assertEquals("Channel A", sessions[1].channelName)
        assertEquals("https://thumb/v1", sessions[1].thumbnailUrl)
    }

    @Test
    fun `a session under five seconds is an open-and-close, not a watch`() {
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", null, 4, isSong = false)
        assertTrue(TubeWatchStatsStore.sessions.isEmpty())
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", null, 5, isSong = false)
        assertEquals(1, TubeWatchStatsStore.sessions.size)
    }

    @Test
    fun `a re-watch is a second session, not a replacement`() {
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", null, 60, isSong = false)
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", null, 120, isSong = false)
        val sessions = TubeWatchStatsStore.sessions
        assertEquals(2, sessions.size)
        assertEquals(120L, sessions[0].secondsWatched)
        assertEquals(60L, sessions[1].secondsWatched)
    }

    @Test
    fun `clear empties the ledger`() {
        TubeWatchStatsStore.record("v1", "Video v1", "Channel A", null, 60, isSong = false)
        TubeWatchStatsStore.clear()
        assertTrue(TubeWatchStatsStore.sessions.isEmpty())
    }

    @Test
    fun `blank video id or blank title never breaks the ledger`() {
        TubeWatchStatsStore.record("", "Video", "Channel A", null, 60, isSong = false)
        assertTrue(TubeWatchStatsStore.sessions.isEmpty())
        TubeWatchStatsStore.record("v1", "", "Channel A", null, 60, isSong = false)
        assertEquals("Untitled video", TubeWatchStatsStore.sessions[0].title)
    }
}
