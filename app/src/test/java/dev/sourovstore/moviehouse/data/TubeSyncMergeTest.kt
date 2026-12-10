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
 * The stores' sync merges, checked directly — no network: each merge only
 * ever sees entries the caller hands it. Each test uses its own ids, so no
 * test can merge another test's rows (the notification-test shape).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeSyncMergeTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        TubeFollowStore.init(ctx)
        TubeLikeStore.init(ctx)
        TubeHistoryStore.init(ctx)
        TubePlaylistStore.init(ctx)
        TubeNoteStore.init(ctx)
        TubeWatchStatsStore.init(ctx)
        TubeFollowStore.clear()
        TubeLikeStore.clear()
        TubeHistoryStore.clear()
        TubeNoteStore.clear()
        TubeWatchStatsStore.clear()
    }

    private fun channel(id: String, name: String = "Channel $id") = TubeChannel(
        channelId = id,
        name = name,
        thumbnailUrl = null,
        subscriberText = null,
        videoCountText = null,
    )

    @Test
    fun `follows merge adds new ones and fills a blank name, never overwrites`() {
        TubeFollowStore.toggle("UC_m1", "One")
        TubeFollowStore.toggle("UC_m2", "")
        val changed = TubeFollowStore.merge(
            listOf(
                channel("UC_m1", "Other name"),
                channel("UC_m2", "Two"),
                channel("UC_m3", "Three"),
                channel("UC_m4", ""),
            ),
        )
        assertEquals(3, changed)
        assertEquals(setOf("UC_m1", "UC_m2", "UC_m3", "UC_m4"), TubeFollowStore.followedIds)
        val names = TubeFollowStore.followedChannels().associateBy { it.channelId }
        assertEquals("One", names["UC_m1"]?.name)
        assertEquals("Two", names["UC_m2"]?.name)
        assertEquals("Three", names["UC_m3"]?.name)
        // A second merge of the same copy changes nothing.
        assertEquals(0, TubeFollowStore.merge(listOf(channel("UC_m1", "One"))))
    }

    @Test
    fun `likes merge adds new ones and fills a blank title or poster`() {
        TubeLikeStore.toggle("sh_m1", "First", "https://thumb/sh_m1")
        TubeLikeStore.toggle("sh_m2", "", null)
        val changed = TubeLikeStore.merge(
            listOf(
                TubeVideo("sh_m1", "First", "", null, "https://thumb/sh_m1", null, null, null, isShort = true),
                TubeVideo("sh_m2", "Second", "", null, "https://thumb/sh_m2", null, null, null, isShort = true),
                TubeVideo("sh_m3", "Third", "", null, null, null, null, null, isShort = true),
            ),
        )
        assertEquals(2, changed)
        assertEquals(setOf("sh_m1", "sh_m2", "sh_m3"), TubeLikeStore.likedIds)
        val liked = TubeLikeStore.likedVideos().associateBy { it.videoId }
        assertEquals("Second", liked["sh_m2"]?.title)
        assertEquals("https://thumb/sh_m2", liked["sh_m2"]?.thumbnailUrl)
        assertEquals("Third", liked["sh_m3"]?.title)
    }

    @Test
    fun `history merge adds new videos and keeps the newer watched time`() {
        TubeHistoryStore.record("vh_m1", "Video 1", "Channel", null)
        val ours = TubeHistoryStore.history.first { it.videoId == "vh_m1" }
        val changed = TubeHistoryStore.merge(
            listOf(
                TubeHistoryEntry("vh_m1", "Video 1", "Channel", null, ours.watchedAt - 10_000L),
                TubeHistoryEntry("vh_m2", "Video 2", "Channel", null, ours.watchedAt + 10_000L),
            ),
        )
        assertEquals(1, changed)
        assertEquals(listOf("vh_m2", "vh_m1"), TubeHistoryStore.history.map { it.videoId })
        // The newer time from the other device wins over ours.
        val newer = TubeHistoryStore.merge(
            listOf(
                TubeHistoryEntry("vh_m1", "Video 1", "Channel", null, ours.watchedAt + 20_000L),
            ),
        )
        assertEquals(1, newer)
        assertEquals(
            ours.watchedAt + 20_000L,
            TubeHistoryStore.history.first { it.videoId == "vh_m1" }.watchedAt,
        )
    }

    @Test
    fun `playlist lists merge by id and a colliding name becomes a copy`() {
        val mine = TubePlaylistStore.create("Mix")!!
        TubePlaylistStore.add(mine.playlistId, TubeVideo("vp_m1", "V1", "C", null, null, null, null, null))
        val changed = TubePlaylistStore.mergeLists(
            listOf(
                TubeLocalPlaylist(mine.playlistId, "Mix", 1_000L),
                TubeLocalPlaylist("lp_m2", "Mix", 2_000L),
                TubeLocalPlaylist("lp_m3", "Other", 3_000L),
            ),
        )
        assertEquals(2, changed)
        assertEquals("Mix (copy)", TubePlaylistStore.playlistOf("lp_m2")?.name)
        assertEquals("Other", TubePlaylistStore.playlistOf("lp_m3")?.name)
        // A second merge of the same lists changes nothing.
        assertEquals(
            0,
            TubePlaylistStore.mergeLists(listOf(TubeLocalPlaylist("lp_m2", "Mix", 2_000L))),
        )
    }

    @Test
    fun `playlist items merge into their lists and orphans are dropped`() {
        val mine = TubePlaylistStore.create("Items")!!
        TubePlaylistStore.add(mine.playlistId, TubeVideo("vi_m1", "V1", "C", null, null, null, null, null))
        TubePlaylistStore.mergeLists(listOf(TubeLocalPlaylist("lp_m5", "Five", 2_000L)))
        val changed = TubePlaylistStore.mergeItems(
            listOf(
                TubeLocalPlaylistItem(mine.playlistId, "vi_m1", "V1", "C", null, 1_000L),
                TubeLocalPlaylistItem(mine.playlistId, "vi_m2", "V2", "C", null, 2_000L),
                TubeLocalPlaylistItem("lp_m5", "vi_m9", "V9", "C", null, 3_000L),
                TubeLocalPlaylistItem("lp_nope", "vi_mx", "VX", "C", null, 4_000L),
            ),
        )
        assertEquals(2, changed)
        // The order inside a list is by added time, and the incoming copy
        // carries its own times — so this asserts the set, not the order.
        assertEquals(
            setOf("vi_m1", "vi_m2"),
            TubePlaylistStore.videosOf(mine.playlistId).map { it.videoId }.toSet(),
        )
        assertEquals(listOf("vi_m9"), TubePlaylistStore.videosOf("lp_m5").map { it.videoId })
    }

    @Test
    fun `notes merge keeps the newer edit per target`() {
        TubeNoteStore.save(TubeNoteKind.VIDEO, "vn_m1", "old text")
        val ours = TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "vn_m1")!!
        val changed = TubeNoteStore.merge(
            listOf(
                TubeNote(TubeNoteKind.VIDEO, "vn_m1", "older text", ours.updatedAt - 10_000L),
                TubeNote(TubeNoteKind.VIDEO, "vn_m2", "fresh note", ours.updatedAt),
                TubeNote(TubeNoteKind.CHANNEL, "vn_m1", "channel note", ours.updatedAt),
            ),
        )
        assertEquals(2, changed)
        // The older edit did not overwrite ours.
        assertEquals("old text", TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "vn_m1")?.text)
        assertEquals("fresh note", TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "vn_m2")?.text)
        // The same id as a channel is a separate note.
        assertEquals("channel note", TubeNoteStore.noteFor(TubeNoteKind.CHANNEL, "vn_m1")?.text)
        val newer = TubeNoteStore.merge(
            listOf(
                TubeNote(TubeNoteKind.VIDEO, "vn_m1", "newer text", ours.updatedAt + 10_000L),
            ),
        )
        assertEquals(1, newer)
        assertEquals("newer text", TubeNoteStore.noteFor(TubeNoteKind.VIDEO, "vn_m1")?.text)
    }

    @Test
    fun `sessions merge adds unseen sessions and never duplicates`() {
        TubeWatchStatsStore.record("vs_m1", "Video 1", "Channel", null, 60L, false, 10_000L)
        val changed = TubeWatchStatsStore.merge(
            listOf(
                TubeWatchSession("vs_m1", "Video 1", "Channel", null, 60L, 10_000L, false),
                TubeWatchSession("vs_m1", "Video 1", "Channel", null, 30L, 20_000L, false),
                TubeWatchSession("vs_m2", "Video 2", "Channel", null, 10L, 10_000L, true),
            ),
        )
        assertEquals(2, changed)
        assertEquals(3, TubeWatchStatsStore.sessions.size)
        assertTrue(
            TubeWatchStatsStore.sessions.any { it.videoId == "vs_m2" && it.isSong },
        )
        assertEquals(0, TubeWatchStatsStore.merge(emptyList()))
    }
}
