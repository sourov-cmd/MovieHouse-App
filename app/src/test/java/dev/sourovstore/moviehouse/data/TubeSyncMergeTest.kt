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
        TubeReactionStore.init(ctx)
        TubeMusicSaveStore.init(ctx)
        TubeHiddenStore.init(ctx)
        TubeRecentSearchStore.init(ctx)
        TubeRecognitionStore.init(ctx)
        TubeFollowStore.clear()
        TubeLikeStore.clear()
        TubeHistoryStore.clear()
        TubeNoteStore.clear()
        TubeWatchStatsStore.clear()
        TubeReactionStore.clear()
        TubeMusicSaveStore.clearLiked()
        TubeMusicSaveStore.clearCollections()
        TubeHiddenStore.clear()
        TubeRecentSearchStore.clear()
        TubeRecognitionStore.clear()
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
    fun `reactions merge adds new marks and never overwrites a held mark`() {
        TubeReactionStore.toggle("vr_m1", TubeReaction.LIKE)
        TubeReactionStore.toggle("vr_m2", TubeReaction.DISLIKE)
        val changed = TubeReactionStore.merge(
            listOf(
                TubeReactionEntry("vr_m1", TubeReaction.LIKE),
                TubeReactionEntry("vr_m2", TubeReaction.LIKE),
                TubeReactionEntry("vr_m3", TubeReaction.DISLIKE),
                TubeReactionEntry("vr_m3", TubeReaction.LIKE),
                TubeReactionEntry("", TubeReaction.LIKE),
            ),
        )
        assertEquals(1, changed)
        assertEquals(TubeReaction.LIKE, TubeReactionStore.reactionFor("vr_m1"))
        // The conflict keeps this device's mark — no marked-at to judge by.
        assertEquals(TubeReaction.DISLIKE, TubeReactionStore.reactionFor("vr_m2"))
        assertEquals(TubeReaction.DISLIKE, TubeReactionStore.reactionFor("vr_m3"))
        // A second merge of the same copy changes nothing.
        assertEquals(
            0,
            TubeReactionStore.merge(
                listOf(TubeReactionEntry("vr_m3", TubeReaction.DISLIKE)),
            ),
        )
    }

    private fun song(id: String, artist: String = "Artist") = TubeSong(
        videoId = id,
        title = "Song $id",
        artist = artist,
        album = "Album $id",
        thumbnailUrl = "https://thumb/$id",
        durationText = "3:01",
        artistBrowseId = "UCartist",
        albumBrowseId = "MPREb_album",
    )

    @Test
    fun `liked songs merge keeps the newer stamp and fills blanks`() {
        TubeMusicSaveStore.toggleLiked(song("sm_m1"))
        TubeMusicSaveStore.toggleLiked(song("sm_m2", artist = ""))
        val ours = TubeMusicSaveStore.likedSongsWithTime()
            .associateBy { it.song.videoId }
        val changed = TubeMusicSaveStore.mergeLiked(
            listOf(
                // Older copy of a song already here — nothing.
                TubeLikedSong(song("sm_m1"), ours.getValue("sm_m1").likedAt - 10_000L),
                // Fills the blank artist, newer stamp — one.
                TubeLikedSong(song("sm_m2"), ours.getValue("sm_m2").likedAt + 10_000L),
                // New song, newest of all — one.
                TubeLikedSong(song("sm_m3"), ours.getValue("sm_m2").likedAt + 20_000L),
            ),
        )
        assertEquals(2, changed)
        assertEquals(
            listOf("sm_m3", "sm_m2", "sm_m1"),
            TubeMusicSaveStore.likedSongs.map { it.videoId },
        )
        assertEquals(
            "Artist",
            TubeMusicSaveStore.likedSongs.first { it.videoId == "sm_m2" }.artist,
        )
        // A second merge of the same copy changes nothing.
        assertEquals(
            0,
            TubeMusicSaveStore.mergeLiked(
                listOf(
                    TubeLikedSong(
                        song("sm_m3"),
                        ours.getValue("sm_m2").likedAt + 20_000L,
                    ),
                ),
            ),
        )
    }

    @Test
    fun `saved collections merge by kind and id and fill blanks`() {
        TubeMusicSaveStore.toggleCollection(
            TubeSavedCollectionKind.ALBUM, "MPREb_m1", "Album One", "", null,
        )
        val ours = TubeMusicSaveStore.collections.first()
        val changed = TubeMusicSaveStore.mergeCollections(
            listOf(
                TubeSavedCollection(
                    TubeSavedCollectionKind.ALBUM, "MPREb_m1", "Album One",
                    "Artist", "https://thumb/a1", ours.savedAt - 10_000L,
                ),
                // Same id as a playlist is a different collection.
                TubeSavedCollection(
                    TubeSavedCollectionKind.PLAYLIST, "MPREb_m1", "List One",
                    "Owner", null, ours.savedAt + 10_000L,
                ),
            ),
        )
        assertEquals(2, changed)
        val album = TubeMusicSaveStore.collections
            .first { it.kind == TubeSavedCollectionKind.ALBUM }
        assertEquals("Artist", album.subtitle)
        assertEquals("https://thumb/a1", album.thumbnailUrl)
        assertEquals(ours.savedAt, album.savedAt)
        assertTrue(
            TubeMusicSaveStore.isSaved(TubeSavedCollectionKind.PLAYLIST, "MPREb_m1"),
        )
    }

    @Test
    fun `hides merge adds new ones and fills a blank channel name`() {
        TubeHiddenStore.hideVideo("hv_m1")
        TubeHiddenStore.hideChannel("UC_m9", "")
        val videos = TubeHiddenStore.mergeVideos(listOf("hv_m1", "hv_m2", "hv_m2", ""))
        assertEquals(1, videos)
        assertEquals(listOf("hv_m1", "hv_m2"), TubeHiddenStore.hiddenVideoIds)
        val channels = TubeHiddenStore.mergeChannels(
            listOf(channel("UC_m9", "Named"), channel("UC_m10", "Ten")),
        )
        assertEquals(2, channels)
        assertEquals("Named", TubeHiddenStore.hiddenChannels["UC_m9"])
        assertEquals("Ten", TubeHiddenStore.hiddenChannels["UC_m10"])
        // A second merge of the same copy changes nothing.
        assertEquals(0, TubeHiddenStore.mergeVideos(listOf("hv_m2")))
        assertEquals(0, TubeHiddenStore.mergeChannels(listOf(channel("UC_m9", "Other"))))
        assertEquals("Named", TubeHiddenStore.hiddenChannels["UC_m9"])
    }

    @Test
    fun `recent searches merge keeps this device first and appends new ones`() {
        TubeRecentSearchStore.record("lofi beats")
        val changed = TubeRecentSearchStore.merge(
            listOf("Lofi Beats", "jazz piano", "jazz piano", "x"),
        )
        assertEquals(1, changed)
        assertEquals(listOf("lofi beats", "jazz piano"), TubeRecentSearchStore.recent)
        assertEquals(0, TubeRecentSearchStore.merge(listOf("jazz piano")))
    }

    @Test
    fun `recognition history merge keeps the newer row and fills blanks`() {
        TubeRecognitionStore.record(
            TubeRecognizedSong("t_m1", "Recognized One", "", null, null, null, 1_000L),
        )
        val changed = TubeRecognitionStore.merge(
            listOf(
                // Older row of the same song, fills the blank artist — one.
                TubeRecognizedSong("t_m1", "Recognized One", "Artist", null, null, null, 900L),
                // New song, newest of all — one.
                TubeRecognizedSong("t_m2", "Recognized Two", "Singer", null, null, null, 2_000L),
                // A blank title never arrives.
                TubeRecognizedSong("t_m3", "", "Nobody", null, null, null, 3_000L),
            ),
        )
        assertEquals(2, changed)
        assertEquals(
            listOf("t_m2", "t_m1"),
            TubeRecognitionStore.history.map { it.trackId },
        )
        val one = TubeRecognitionStore.history.first { it.trackId == "t_m1" }
        assertEquals("Artist", one.artist)
        assertEquals(1_000L, one.recognizedAt)
        // A second merge of the same copy changes nothing.
        assertEquals(
            0,
            TubeRecognitionStore.merge(
                listOf(
                    TubeRecognizedSong(
                        "t_m2", "Recognized Two", "Singer", null, null, null, 2_000L,
                    ),
                ),
            ),
        )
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
