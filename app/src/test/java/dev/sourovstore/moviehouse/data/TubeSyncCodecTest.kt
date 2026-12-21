package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sync copy's codec, checked directly — no Android, no network: the
 * codec is pure JSON over the stores' shapes, so the tests run on the plain
 * JUnit runner. The stores' merges have their own Robolectric tests
 * ([TubeSyncMergeTest]).
 */
class TubeSyncCodecTest {

    private fun channel(id: String, name: String = "Channel $id") = TubeChannel(
        channelId = id,
        name = name,
        thumbnailUrl = null,
        subscriberText = null,
        videoCountText = null,
    )

    private fun like(id: String, title: String = "Short $id", poster: String? = "https://thumb/$id") =
        TubeVideo(
            videoId = id,
            title = title,
            channelName = "",
            channelId = null,
            thumbnailUrl = poster,
            durationText = null,
            viewCountText = null,
            publishedText = null,
            isShort = true,
        )

    private fun history(id: String, at: Long) = TubeHistoryEntry(
        videoId = id,
        title = "Video $id",
        channelName = "Channel",
        thumbnailUrl = "https://thumb/$id",
        watchedAt = at,
    )

    private fun backup(
        follows: List<TubeChannel> = emptyList(),
        likes: List<TubeVideo> = emptyList(),
        history: List<TubeHistoryEntry> = emptyList(),
        playlists: List<TubeLocalPlaylist> = emptyList(),
        items: List<TubeLocalPlaylistItem> = emptyList(),
        notes: List<TubeNote> = emptyList(),
        sessions: List<TubeWatchSession> = emptyList(),
        reactions: List<TubeReactionEntry> = emptyList(),
        likedSongs: List<TubeLikedSong> = emptyList(),
        savedCollections: List<TubeSavedCollection> = emptyList(),
        hiddenVideos: List<String> = emptyList(),
        hiddenChannels: List<TubeChannel> = emptyList(),
        recentSearches: List<String> = emptyList(),
        recognitionHistory: List<TubeRecognizedSong> = emptyList(),
    ) = TubeSyncBackup(
        exportedAt = 1_700_000_000_000L,
        follows = follows,
        likes = likes,
        history = history,
        playlists = playlists,
        playlistItems = items,
        notes = notes,
        sessions = sessions,
        reactions = reactions,
        likedSongs = likedSongs,
        savedCollections = savedCollections,
        hiddenVideos = hiddenVideos,
        hiddenChannels = hiddenChannels,
        recentSearches = recentSearches,
        recognitionHistory = recognitionHistory,
    )

    private fun song(id: String, title: String = "Song $id", artist: String = "Artist") =
        TubeSong(
            videoId = id,
            title = title,
            artist = artist,
            album = "Album $id",
            thumbnailUrl = "https://thumb/$id",
            durationText = "3:01",
            artistBrowseId = "UCartist",
            albumBrowseId = "MPREb_album",
            isVideo = false,
        )

    @Test
    fun `a backup round-trips through JSON unchanged`() {
        val original = backup(
            follows = listOf(channel("UC1"), channel("UC2", "")),
            likes = listOf(like("sh1")),
            history = listOf(history("v1", 1_000L)),
            playlists = listOf(
                TubeLocalPlaylist("lp1", "Mix", 2_000L),
                TubeLocalPlaylist("lp2", "Songs", 2_500L, isMusic = true),
            ),
            items = listOf(
                TubeLocalPlaylistItem("lp1", "v1", "Video v1", "Channel", null, 3_000L),
            ),
            notes = listOf(
                TubeNote(
                    kind = TubeNoteKind.VIDEO,
                    targetId = "v1",
                    text = "the chorus\nstarts here",
                    updatedAt = 4_000L,
                    subject = TubeNoteSubject(
                        title = "Video v1",
                        channelName = "Channel",
                        channelId = "UC1",
                        thumbnailUrl = "https://thumb/v1",
                        durationSeconds = 83L,
                    ),
                ),
            ),
            sessions = listOf(
                TubeWatchSession("v1", "Video v1", "Channel", null, 60L, 5_000L, false),
            ),
            reactions = listOf(
                TubeReactionEntry("v1", TubeReaction.LIKE),
                TubeReactionEntry("v2", TubeReaction.DISLIKE),
            ),
            likedSongs = listOf(
                TubeLikedSong(song("s1"), 6_000L),
                TubeLikedSong(song("s2").copy(isVideo = true), 7_000L),
            ),
            savedCollections = listOf(
                TubeSavedCollection(
                    TubeSavedCollectionKind.ALBUM, "MPREb_1", "Album One",
                    "Artist", "https://thumb/a1", 8_000L,
                ),
                TubeSavedCollection(
                    TubeSavedCollectionKind.PLAYLIST, "PL1", "List One",
                    "Owner", null, 9_000L,
                ),
            ),
            hiddenVideos = listOf("hv1", "hv2"),
            hiddenChannels = listOf(channel("UC9", "Hidden One"), channel("UC10", "")),
            recentSearches = listOf("lofi beats", "jazz piano"),
            recognitionHistory = listOf(
                TubeRecognizedSong(
                    "t1", "Recognized One", "Artist", "Album",
                    "https://thumb/t1", "v9", 10_000L,
                ),
                TubeRecognizedSong("", "Recognized Two", "Singer", null, null, null, 9_000L),
            ),
        )
        val decoded = TubeSyncCodec.decode(TubeSyncCodec.encode(original))
        assertEquals(original, decoded)
    }

    @Test
    fun `text that is not a Tube sync copy decodes to null`() {
        assertNull(TubeSyncCodec.decode("not json at all"))
        assertNull(TubeSyncCodec.decode("{\"app\":\"something-else\",\"version\":2}"))
        assertNull(TubeSyncCodec.decode("{\"app\":\"mh-tube-sync\",\"version\":4}"))
        assertNull(TubeSyncCodec.decode("{\"app\":\"mh-tube-sync\",\"version\":0}"))
        assertNull(TubeSyncCodec.decode("{\"app\":\"mh-tube-sync\"}"))
        assertNull(TubeSyncCodec.decode(""))
    }

    @Test
    fun `a broken row is dropped and the rest of the copy still reads`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":1,\"exportedAt\":0," +
            "\"history\":[{\"id\":\"good\",\"title\":\"Good\",\"channel\":\"C\",\"poster\":\"\",\"at\":100}," +
            "{\"id\":\"bad\",\"title\":\"Bad\"}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(listOf("good"), decoded!!.history.map { it.videoId })
    }

    @Test
    fun `an item for a list outside the copy is dropped`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":1,\"exportedAt\":0," +
            "\"playlists\":[{\"id\":\"lp1\",\"name\":\"Mix\",\"createdAt\":10}]," +
            "\"playlistItems\":[{\"list\":\"lp-nope\",\"id\":\"v1\",\"title\":\"T\",\"channel\":\"C\",\"poster\":\"\",\"at\":20}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertTrue(decoded!!.playlistItems.isEmpty())
    }

    @Test
    fun `a version 1 copy still reads, with the version 2 lists empty`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":1,\"exportedAt\":0," +
            "\"follows\":[{\"id\":\"UC1\",\"name\":\"One\"}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(listOf("UC1"), decoded!!.follows.map { it.channelId })
        assertTrue(decoded.reactions.isEmpty())
        assertTrue(decoded.likedSongs.isEmpty())
        assertTrue(decoded.savedCollections.isEmpty())
        assertTrue(decoded.hiddenVideos.isEmpty())
        assertTrue(decoded.hiddenChannels.isEmpty())
        assertTrue(decoded.recentSearches.isEmpty())
        assertTrue(decoded.recognitionHistory.isEmpty())
    }

    @Test
    fun `a version 2 copy still reads, with the version 3 lists empty`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":2,\"exportedAt\":0," +
            "\"reactions\":[{\"id\":\"v1\",\"mark\":\"LIKE\"}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(listOf("v1"), decoded!!.reactions.map { it.videoId })
        assertTrue(decoded.hiddenVideos.isEmpty())
        assertTrue(decoded.hiddenChannels.isEmpty())
        assertTrue(decoded.recentSearches.isEmpty())
        assertTrue(decoded.recognitionHistory.isEmpty())
    }

    @Test
    fun `broken version 3 rows are dropped and the rest still reads`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":3,\"exportedAt\":0," +
            "\"hiddenVideos\":[\"hv1\",\"\",7], " +
            "\"hiddenChannels\":[{\"id\":\"UC9\",\"name\":\"Hidden\"},{\"name\":\"No id\"}], " +
            "\"recentSearches\":[\"lofi beats\",\"\"], " +
            "\"recognitionHistory\":[{\"track\":\"t1\",\"title\":\"One\",\"at\":100}," +
            "{\"track\":\"t2\",\"title\":\"Two\"}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(listOf("hv1"), decoded!!.hiddenVideos)
        assertEquals(listOf("UC9"), decoded.hiddenChannels.map { it.channelId })
        assertEquals(listOf("lofi beats"), decoded.recentSearches)
        assertEquals(listOf("t1"), decoded.recognitionHistory.map { it.trackId })
    }

    @Test
    fun `broken version 2 rows are dropped and the rest still reads`() {
        val text = "{\"app\":\"mh-tube-sync\",\"version\":2,\"exportedAt\":0," +
            "\"reactions\":[{\"id\":\"v1\",\"mark\":\"LIKE\"},{\"id\":\"v2\",\"mark\":\"MEH\"}], " +
            "\"likedSongs\":[{\"id\":\"s1\",\"title\":\"One\",\"at\":100},{\"id\":\"s2\"}], " +
            "\"savedCollections\":[{\"kind\":\"ALBUM\",\"id\":\"a1\",\"at\":100}," +
            "{\"kind\":\"MIX\",\"id\":\"a2\",\"at\":100}]}"
        val decoded = TubeSyncCodec.decode(text)
        assertNotNull(decoded)
        assertEquals(listOf("v1"), decoded!!.reactions.map { it.videoId })
        assertEquals(listOf("s1"), decoded.likedSongs.map { it.song.videoId })
        assertEquals(listOf("a1"), decoded.savedCollections.map { it.id })
    }

    @Test
    fun `the plan counts only what would actually change`() {
        val current = backup(
            follows = listOf(channel("UC1"), channel("UC2", "")),
            likes = listOf(like("sh1"), like("sh2", title = "")),
            history = listOf(history("v1", 1_000L)),
            playlists = listOf(TubeLocalPlaylist("lp1", "Mix", 2_000L)),
            items = listOf(
                TubeLocalPlaylistItem("lp1", "v1", "Video v1", "Channel", null, 3_000L),
            ),
            notes = listOf(
                TubeNote(TubeNoteKind.VIDEO, "v1", "old", 1_000L),
            ),
            sessions = listOf(
                TubeWatchSession("v1", "Video v1", "Channel", null, 60L, 5_000L, false),
            ),
            reactions = listOf(
                TubeReactionEntry("v1", TubeReaction.LIKE),
                TubeReactionEntry("v2", TubeReaction.DISLIKE),
            ),
            likedSongs = listOf(
                TubeLikedSong(song("s1"), 1_000L),
                TubeLikedSong(song("s2", artist = ""), 1_000L),
            ),
            savedCollections = listOf(
                TubeSavedCollection(
                    TubeSavedCollectionKind.ALBUM, "MPREb_1", "Album One",
                    "Artist", null, 1_000L,
                ),
            ),
            hiddenVideos = listOf("hv1"),
            hiddenChannels = listOf(channel("UC9", "")),
            recentSearches = listOf("lofi beats"),
            recognitionHistory = listOf(
                TubeRecognizedSong("t1", "Recognized One", "", null, null, null, 1_000L),
            ),
        )
        val incoming = backup(
            follows = listOf(
                channel("UC1"), // already here, same name — nothing
                channel("UC2", "Named"), // fills the blank name — one
                channel("UC3"), // new — one
            ),
            likes = listOf(
                like("sh1"), // already here — nothing
                like("sh2", title = "Found"), // fills the blank title — one
                like("sh3"), // new — one
            ),
            history = listOf(
                history("v1", 900L), // older than ours — nothing
                history("v1", 1_100L), // newer — one (same video, one row)
                history("v2", 1_000L), // new — one
            ),
            playlists = listOf(
                TubeLocalPlaylist("lp1", "Mix", 2_000L), // already here — nothing
                TubeLocalPlaylist("lp2", "Mix", 2_100L), // new id — one
            ),
            items = listOf(
                TubeLocalPlaylistItem("lp1", "v1", "Video v1", "Channel", null, 3_000L),
                TubeLocalPlaylistItem("lp1", "v2", "Video v2", "Channel", null, 3_100L),
                TubeLocalPlaylistItem("lp2", "v9", "Video v9", "Channel", null, 3_200L),
            ),
            notes = listOf(
                TubeNote(TubeNoteKind.VIDEO, "v1", "older", 900L), // older — nothing
                TubeNote(TubeNoteKind.VIDEO, "v1", "newer", 1_100L), // newer — one
                TubeNote(TubeNoteKind.CHANNEL, "UC1", "fresh", 1_000L), // new key — one
            ),
            sessions = listOf(
                TubeWatchSession("v1", "Video v1", "Channel", null, 60L, 5_000L, false),
                TubeWatchSession("v1", "Video v1", "Channel", null, 30L, 6_000L, false),
                TubeWatchSession("v2", "Video v2", "Channel", null, 10L, 5_000L, true),
            ),
            reactions = listOf(
                TubeReactionEntry("v1", TubeReaction.LIKE), // already here — nothing
                TubeReactionEntry("v2", TubeReaction.LIKE), // conflict, ours stands — nothing
                TubeReactionEntry("v3", TubeReaction.DISLIKE), // new — one
                TubeReactionEntry("v3", TubeReaction.LIKE), // duplicate — still one
            ),
            likedSongs = listOf(
                TubeLikedSong(song("s1"), 900L), // older, same fields — nothing
                TubeLikedSong(song("s2"), 900L), // fills the blank artist — one
                TubeLikedSong(song("s3"), 1_100L), // new — one
            ),
            savedCollections = listOf(
                TubeSavedCollection(
                    TubeSavedCollectionKind.ALBUM, "MPREb_1", "Album One",
                    "Artist", "https://thumb/a1", 900L,
                ), // fills the blank poster — one
                TubeSavedCollection(
                    TubeSavedCollectionKind.PLAYLIST, "MPREb_1", "List One",
                    "Owner", null, 1_100L,
                ), // same id, other kind — new, one
            ),
            hiddenVideos = listOf(
                "hv1", // already hidden — nothing
                "hv2", // new — one
                "hv2", // duplicate — still one
            ),
            hiddenChannels = listOf(
                channel("UC9", "Named"), // fills the blank name — one
                channel("UC10", "Ten"), // new — one
            ),
            recentSearches = listOf(
                "Lofi Beats", // already here, other case — nothing
                "jazz piano", // new — one
                "x", // too short to have been recorded — nothing
            ),
            recognitionHistory = listOf(
                // Older row of a song already here, fills the blank artist — one.
                TubeRecognizedSong("t1", "Recognized One", "Artist", null, null, null, 900L),
                // New song — one.
                TubeRecognizedSong("t2", "Recognized Two", "Singer", null, null, null, 1_100L),
            ),
        )
        val plan = TubeSyncCodec.plan(incoming, current)
        assertEquals(2, plan.follows)
        assertEquals(2, plan.likes)
        assertEquals(2, plan.history)
        assertEquals(1, plan.playlists)
        assertEquals(2, plan.playlistItems)
        assertEquals(2, plan.notes)
        assertEquals(2, plan.sessions)
        assertEquals(1, plan.reactions)
        assertEquals(2, plan.likedSongs)
        assertEquals(2, plan.savedCollections)
        assertEquals(1, plan.hiddenVideos)
        assertEquals(2, plan.hiddenChannels)
        assertEquals(1, plan.recentSearches)
        assertEquals(2, plan.recognitionHistory)
        assertEquals(24, plan.total)
        assertTrue(!plan.isEmpty)
    }

    @Test
    fun `an identical copy plans nothing`() {
        val current = backup(follows = listOf(channel("UC1")))
        assertTrue(TubeSyncCodec.plan(current, current).isEmpty)
        assertEquals(0, TubeSyncCodec.plan(current, current).total)
    }
}
