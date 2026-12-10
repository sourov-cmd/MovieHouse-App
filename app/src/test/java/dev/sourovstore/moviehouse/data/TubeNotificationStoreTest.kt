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
 * The notifications store's seed-then-notify rule, checked directly — no
 * network, no client: the store only ever sees channel pages the callers
 * hand it. Each test uses its own channel ids, so no test can seed or
 * notice another test's channel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeNotificationStoreTest {

    private fun channel(id: String) = TubeChannel(
        channelId = id,
        name = "Channel $id",
        thumbnailUrl = "https://avatar/$id",
        subscriberText = null,
        videoCountText = null,
    )

    private fun video(id: String, channelId: String) = TubeVideo(
        videoId = id,
        title = "Video $id",
        channelName = "Channel $channelId",
        channelId = channelId,
        thumbnailUrl = "https://thumb/$id",
        durationText = null,
        viewCountText = null,
        publishedText = "1 day ago",
    )

    @Before
    fun setUp() {
        TubeNotificationStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeNotificationStore.clear()
    }

    @Test
    fun `first check of a channel seeds silently, second check notifies only the new video`() {
        val ch = channel("UC_seed_A")
        val page1 = listOf(video("v1", "UC_seed_A"), video("v2", "UC_seed_A"))
        TubeNotificationStore.noteVideos(ch, page1)
        assertTrue(TubeNotificationStore.notifications.isEmpty())

        val page2 = listOf(video("v3", "UC_seed_A")) + page1
        TubeNotificationStore.noteVideos(ch, page2)
        val notes = TubeNotificationStore.notifications
        assertEquals(1, notes.size)
        assertEquals("v3", notes[0].videoId)
        assertEquals("Video v3", notes[0].title)
        assertEquals("UC_seed_A", notes[0].channelId)
        assertEquals("Channel UC_seed_A", notes[0].channelName)
        assertEquals("https://avatar/UC_seed_A", notes[0].channelAvatarUrl)
        assertEquals("https://thumb/v3", notes[0].thumbnailUrl)
        assertEquals("1 day ago", notes[0].publishedText)
    }

    @Test
    fun `noting the same page twice never notifies twice`() {
        val ch = channel("UC_seed_B")
        val page1 = listOf(video("v1", "UC_seed_B"))
        TubeNotificationStore.noteVideos(ch, page1)
        val page2 = listOf(video("v2", "UC_seed_B")) + page1
        TubeNotificationStore.noteVideos(ch, page2)
        assertEquals(1, TubeNotificationStore.notifications.size)
        TubeNotificationStore.noteVideos(ch, page2)
        assertEquals(1, TubeNotificationStore.notifications.size)
        assertEquals("v2", TubeNotificationStore.notifications[0].videoId)
    }

    @Test
    fun `clearing the list never re-notifies the same videos`() {
        val ch = channel("UC_seed_C")
        TubeNotificationStore.noteVideos(ch, listOf(video("v1", "UC_seed_C")))
        TubeNotificationStore.noteVideos(
            ch,
            listOf(video("v2", "UC_seed_C"), video("v1", "UC_seed_C")),
        )
        assertEquals(1, TubeNotificationStore.notifications.size)
        TubeNotificationStore.clear()
        assertTrue(TubeNotificationStore.notifications.isEmpty())
        TubeNotificationStore.noteVideos(
            ch,
            listOf(video("v2", "UC_seed_C"), video("v1", "UC_seed_C")),
        )
        assertTrue(TubeNotificationStore.notifications.isEmpty())
    }

    @Test
    fun `newest notification leads and the unread count clears on open`() {
        val ch = channel("UC_seed_D")
        TubeNotificationStore.noteVideos(ch, listOf(video("v1", "UC_seed_D")))
        TubeNotificationStore.noteVideos(
            ch,
            listOf(video("v2", "UC_seed_D"), video("v1", "UC_seed_D")),
        )
        TubeNotificationStore.noteVideos(
            ch,
            listOf(video("v3", "UC_seed_D"), video("v2", "UC_seed_D"), video("v1", "UC_seed_D")),
        )
        val notes = TubeNotificationStore.notifications
        assertEquals(2, notes.size)
        assertEquals("v3", notes[0].videoId)
        assertEquals("v2", notes[1].videoId)
        assertEquals(2, TubeNotificationStore.unreadCount)
        TubeNotificationStore.markOpened()
        assertEquals(0, TubeNotificationStore.unreadCount)
    }

    @Test
    fun `a notification opens as the feed video it came from`() {
        val ch = channel("UC_seed_E")
        TubeNotificationStore.noteVideos(ch, listOf(video("v1", "UC_seed_E")))
        TubeNotificationStore.noteVideos(
            ch,
            listOf(video("v2", "UC_seed_E"), video("v1", "UC_seed_E")),
        )
        val video = TubeNotificationStore.notifications[0].toVideo()
        assertEquals("v2", video.videoId)
        assertEquals("Video v2", video.title)
        assertEquals("Channel UC_seed_E", video.channelName)
        assertEquals("UC_seed_E", video.channelId)
        assertEquals("https://thumb/v2", video.thumbnailUrl)
        assertEquals("1 day ago", video.publishedText)
    }
}
