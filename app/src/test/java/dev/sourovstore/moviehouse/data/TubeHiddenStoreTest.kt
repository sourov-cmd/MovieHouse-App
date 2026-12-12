package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The local hides (Shorts More sheet, Home and Search rows), checked
 * directly — no YouTube account is involved: the store only ever
 * holds this device's own choices, and the reel, the Home feed and
 * the Search results are what act on them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeHiddenStoreTest {

    @Before
    fun setUp() {
        TubeHiddenStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeHiddenStore.clear()
    }

    private fun video(id: String, channelId: String?) = TubeVideo(
        videoId = id,
        title = "Short $id",
        channelName = "Channel",
        channelId = channelId,
        thumbnailUrl = null,
        durationText = null,
        viewCountText = null,
        publishedText = null,
        isShort = true,
    )

    @Test
    fun `nothing hidden by default, a hidden short is hidden`() {
        assertFalse(TubeHiddenStore.isHidden(video("s1", "UCa")))
        TubeHiddenStore.hideVideo("s1")
        assertTrue(TubeHiddenStore.isVideoHidden("s1"))
        assertTrue(TubeHiddenStore.isHidden(video("s1", "UCa")))
        assertFalse(TubeHiddenStore.isHidden(video("s2", "UCa")))
    }

    @Test
    fun `hiding the same short twice keeps one entry`() {
        TubeHiddenStore.hideVideo("s1")
        TubeHiddenStore.hideVideo("s1")
        TubeHiddenStore.hideVideo("")
        assertEquals(listOf("s1"), TubeHiddenStore.hiddenVideoIds)
    }

    @Test
    fun `a hidden channel hides its shorts, not others`() {
        TubeHiddenStore.hideChannel("UCa", "Channel A")
        assertTrue(TubeHiddenStore.isChannelHidden("UCa"))
        assertTrue(TubeHiddenStore.isHidden(video("s9", "UCa")))
        assertFalse(TubeHiddenStore.isHidden(video("s9", "UCb")))
        // A row whose channel is not named yet cannot be judged.
        assertFalse(TubeHiddenStore.isHidden(video("s9", null)))
        assertFalse(TubeHiddenStore.isChannelHidden(null))
        assertFalse(TubeHiddenStore.isChannelHidden(""))
    }

    @Test
    fun `hides survive a re-init with the channel name kept`() {
        TubeHiddenStore.hideVideo("s1")
        TubeHiddenStore.hideChannel("UCa", "Channel A")
        TubeHiddenStore.init(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(listOf("s1"), TubeHiddenStore.hiddenVideoIds)
        assertEquals(mapOf("UCa" to "Channel A"), TubeHiddenStore.hiddenChannels)
    }

    @Test
    fun `clear forgets every hide`() {
        TubeHiddenStore.hideVideo("s1")
        TubeHiddenStore.hideChannel("UCa", "Channel A")
        TubeHiddenStore.clear()
        assertTrue(TubeHiddenStore.hiddenVideoIds.isEmpty())
        assertTrue(TubeHiddenStore.hiddenChannels.isEmpty())
        TubeHiddenStore.init(ApplicationProvider.getApplicationContext<Context>())
        assertTrue(TubeHiddenStore.hiddenVideoIds.isEmpty())
        assertTrue(TubeHiddenStore.hiddenChannels.isEmpty())
    }

    @Test
    fun `undo forgets one hide and leaves the rest`() {
        TubeHiddenStore.hideVideo("s1")
        TubeHiddenStore.hideVideo("s2")
        TubeHiddenStore.hideChannel("UCa", "Channel A")
        TubeHiddenStore.hideChannel("UCb", "Channel B")
        TubeHiddenStore.unhideVideo("s1")
        TubeHiddenStore.unhideChannel("UCa")
        // Unhiding what is not hidden changes nothing.
        TubeHiddenStore.unhideVideo("nope")
        TubeHiddenStore.unhideChannel("UCnope")
        assertEquals(listOf("s2"), TubeHiddenStore.hiddenVideoIds)
        assertEquals(mapOf("UCb" to "Channel B"), TubeHiddenStore.hiddenChannels)
        TubeHiddenStore.init(ApplicationProvider.getApplicationContext<Context>())
        assertEquals(listOf("s2"), TubeHiddenStore.hiddenVideoIds)
        assertEquals(mapOf("UCb" to "Channel B"), TubeHiddenStore.hiddenChannels)
    }

    @Test
    fun `home and search rows drop hidden videos and channels, playlists stand`() {
        val rows = listOf(
            TubeFeedItem.Video(video("v1", "UCa")),
            TubeFeedItem.Video(video("v2", "UCb")),
            TubeFeedItem.Video(video("v3", "UCc")),
            TubeFeedItem.Video(video("v4", null)),
            TubeFeedItem.Channel(
                TubeChannel("UCb", "Channel B", null, null, null),
            ),
            TubeFeedItem.Channel(
                TubeChannel("UCc", "Channel C", null, null, null),
            ),
            TubeFeedItem.Playlist(
                TubePlaylist("PL1", "List", "Channel B", null, null),
            ),
        )
        // Nothing hidden: the rows stand exactly as they came.
        assertEquals(rows, TubeHiddenRows.filter(rows, emptySet(), emptySet()))
        val shown = TubeHiddenRows.filter(rows, setOf("v1"), setOf("UCb"))
        assertEquals(
            listOf("v3", "v4", "UCc", "PL1"),
            shown.map {
                when (it) {
                    is TubeFeedItem.Video -> it.video.videoId
                    is TubeFeedItem.Channel -> it.channel.channelId
                    is TubeFeedItem.Playlist -> it.playlist.playlistId
                }
            },
        )
    }
}
