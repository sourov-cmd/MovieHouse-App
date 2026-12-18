package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The search refinements, checked directly — no Android, no network: the
 * filter token, the suggestion answer and the recent list are pure logic.
 * The expected tokens are the ones YouTube's own filter dialog ships
 * (videos `EgIQAQ==`, view-count sort `CAM=`), URL-encoded as sent.
 */
class TubeSearchTest {

    @Test
    fun `no narrowing sends no token`() {
        assertNull(TubeSearchFilters.DEFAULT.params())
        assertEquals(0, TubeSearchFilters.DEFAULT.activeCount)
    }

    @Test
    fun `type and sort tokens match YouTube's dialog`() {
        assertEquals(
            "EgIQAQ%3D%3D",
            TubeSearchFilters(type = TubeSearchType.VIDEOS).params(),
        )
        assertEquals(
            "EgIQAg%3D%3D",
            TubeSearchFilters(type = TubeSearchType.CHANNELS).params(),
        )
        assertEquals(
            "EgIQCQ%3D%3D",
            TubeSearchFilters(type = TubeSearchType.SHORTS).params(),
        )
        assertEquals(
            "CAM%3D",
            TubeSearchFilters(sort = TubeSearchSort.VIEW_COUNT).params(),
        )
    }

    @Test
    fun `exact words ride in the token beside any filter`() {
        // Field 8 { 1: 1 } alone, and after the videos filter field.
        assertEquals("QgIIAQ%3D%3D", TubeSearchFilters.DEFAULT.params(exactQuery = true))
        assertEquals(
            "EgIQAUICCAE%3D",
            TubeSearchFilters(type = TubeSearchType.VIDEOS).params(exactQuery = true),
        )
    }

    @Test
    fun `live is a video search with the live flag`() {
        assertEquals(
            "EgQQAUAB",
            TubeSearchFilters(type = TubeSearchType.LIVE).params(),
        )
    }

    @Test
    fun `upload duration and features combine in one token`() {
        val filters = TubeSearchFilters(
            upload = TubeSearchUpload.THIS_WEEK,
            duration = TubeSearchDuration.OVER_20,
            features = setOf(TubeSearchFeature.HD),
        )
        assertEquals("EgYIAxgCIAE%3D", filters.params())
        assertEquals(3, filters.activeCount)

        val combo = TubeSearchFilters(
            type = TubeSearchType.VIDEOS,
            sort = TubeSearchSort.VIEW_COUNT,
            upload = TubeSearchUpload.TODAY,
            duration = TubeSearchDuration.UNDER_3,
            features = setOf(TubeSearchFeature.SUBTITLES),
        )
        assertEquals("CAMSCAgCEAEYBCgB", combo.params())
        assertEquals(5, combo.activeCount)
    }

    @Test
    fun `channel and playlist searches drop video-only narrowing`() {
        val filters = TubeSearchFilters(
            type = TubeSearchType.CHANNELS,
            upload = TubeSearchUpload.TODAY,
            duration = TubeSearchDuration.OVER_20,
            features = setOf(TubeSearchFeature.HD),
        ).normalized()
        assertEquals(TubeSearchUpload.ANY, filters.upload)
        assertEquals(TubeSearchDuration.ANY, filters.duration)
        assertEquals(emptySet<TubeSearchFeature>(), filters.features)
        assertEquals(1, filters.activeCount)
    }

    private fun video(id: String) = TubeFeedItem.Video(
        TubeVideo(
            videoId = id,
            title = "Video $id",
            channelName = "Channel",
            channelId = null,
            thumbnailUrl = null,
            durationText = null,
            viewCountText = null,
            publishedText = null,
        ),
    )

    @Test
    fun `watch state filters locally and never enters the token`() {
        val rows = listOf(
            video("seen"),
            TubeFeedItem.Channel(TubeChannel("UCx", "Channel", null, null, null)),
            video("fresh"),
            TubeFeedItem.Playlist(TubePlaylist("PLx", "List", "Channel", null, null)),
        )
        fun ids(state: TubeSearchWatchState) = TubeSearchWatchFilter
            .apply(rows, state, setOf("seen"))
            .filterIsInstance<TubeFeedItem.Video>()
            .map { it.video.videoId }

        // All keeps every row kind; watched/unwatched are video-only.
        assertEquals(rows, TubeSearchWatchFilter.apply(rows, TubeSearchWatchState.ALL, setOf("seen")))
        assertEquals(listOf("seen"), ids(TubeSearchWatchState.WATCHED))
        assertEquals(listOf("fresh"), ids(TubeSearchWatchState.UNWATCHED))
        assertEquals(emptyList<String>(), TubeSearchWatchFilter
            .apply(rows, TubeSearchWatchState.WATCHED, emptySet())
            .filterIsInstance<TubeFeedItem.Video>().map { it.video.videoId })

        // The token is YouTube's narrowing only: watch state changes
        // the badge count, never the params, and a channel search
        // drops it like the other video-only narrowing.
        val watched = TubeSearchFilters(
            type = TubeSearchType.VIDEOS,
            watchState = TubeSearchWatchState.WATCHED,
        )
        assertEquals(
            TubeSearchFilters(type = TubeSearchType.VIDEOS).params(),
            watched.params(),
        )
        assertEquals(2, watched.activeCount)
        assertEquals(
            TubeSearchFilters(type = TubeSearchType.VIDEOS),
            watched.serverPart(),
        )
        assertEquals(
            TubeSearchWatchState.ALL,
            TubeSearchFilters(
                type = TubeSearchType.CHANNELS,
                watchState = TubeSearchWatchState.UNWATCHED,
            ).normalized().watchState,
        )
    }

    @Test
    fun `a filtered page pages further only within its bound`() {
        val unwatched = TubeSearchWatchState.UNWATCHED
        // Almost nothing showing, more pages behind: keep fetching.
        assertEquals(true, TubeSearchWatchFilter.needsMore(unwatched, 0, true, 0))
        assertEquals(
            true,
            TubeSearchWatchFilter.needsMore(
                unwatched,
                TubeSearchWatchFilter.MIN_VISIBLE - 1,
                true,
                TubeSearchWatchFilter.MAX_AUTO_PAGES - 1,
            ),
        )
        // A screenful showing, no next page, bound used up, or the
        // filter off: stop — the screen offers Load more instead.
        assertEquals(
            false,
            TubeSearchWatchFilter.needsMore(
                unwatched, TubeSearchWatchFilter.MIN_VISIBLE, true, 0,
            ),
        )
        assertEquals(false, TubeSearchWatchFilter.needsMore(unwatched, 0, false, 0))
        assertEquals(
            false,
            TubeSearchWatchFilter.needsMore(
                unwatched, 0, true, TubeSearchWatchFilter.MAX_AUTO_PAGES,
            ),
        )
        assertEquals(
            false,
            TubeSearchWatchFilter.needsMore(TubeSearchWatchState.ALL, 0, true, 0),
        )
    }

    @Test
    fun `suggestions read the bare and the wrapped answer`() {
        val bare = """["cat",["cat videos","cat song","Cat Videos"]]"""
        assertEquals(
            listOf("cat videos", "cat song"),
            TubeSearchSuggestions.parse(bare).map { it.text },
        )

        val wrapped = """window.google.ac.h(["lofi",[["lofi beats",0,[512]],["lofi girl",0,[],{"zaf":"Music channel","zai":"https://example.com/a.jpg"}]]])"""
        val got = TubeSearchSuggestions.parse(wrapped)
        assertEquals(listOf("lofi beats", "lofi girl"), got.map { it.text })
        assertNull(got[0].description)
        assertEquals("Music channel", got[1].description)
        assertEquals("https://example.com/a.jpg", got[1].thumbnailUrl)

        assertEquals(emptyList<TubeSuggestion>(), TubeSearchSuggestions.parse("not json"))
        assertEquals(emptyList<TubeSuggestion>(), TubeSearchSuggestions.parse(""))
    }

    @Test
    fun `recent searches move repeats up and stay capped`() {
        var list = emptyList<String>()
        list = TubeRecentSearches.add(list, "lofi beats")
        list = TubeRecentSearches.add(list, "cat videos")
        list = TubeRecentSearches.add(list, "Lofi Beats")
        assertEquals(listOf("Lofi Beats", "cat videos"), list)

        // One letter is never a submitted search.
        assertEquals(list, TubeRecentSearches.add(list, "x"))

        val many = (1..25).fold(emptyList<String>()) { acc, i ->
            TubeRecentSearches.add(acc, "search $i")
        }
        assertEquals(TubeRecentSearches.CAP, many.size)
        assertEquals("search 25", many.first())
    }

    @Test
    fun `recent entries keep voice and filters, latest winning`() {
        val narrowed = TubeSearchFilters(
            type = TubeSearchType.VIDEOS,
            duration = TubeSearchDuration.UNDER_3,
            sort = TubeSearchSort.VIEW_COUNT,
            features = setOf(TubeSearchFeature.HD),
        )
        var entries = TubeRecentSearches.addEntry(
            emptyList(), TubeRecentSearch("lofi beats", voice = true, filters = narrowed),
        )
        entries = TubeRecentSearches.addEntry(entries, TubeRecentSearch("cat videos"))
        entries = TubeRecentSearches.addEntry(entries, TubeRecentSearch("Lofi Beats"))
        assertEquals(listOf("Lofi Beats", "cat videos"), entries.map { it.query })
        // The repeat was typed and unfiltered: that latest shape wins.
        assertEquals(false, entries.first().voice)
        assertNull(entries.first().filters)
        // Filters survive the stored line, and the row line names them
        // in dialog order; an unfiltered search has no line.
        assertEquals(narrowed, TubeSearchFilters.decode(narrowed.encode()))
        assertEquals(
            "Videos \u00b7 Under 3 minutes \u00b7 View count \u00b7 HD",
            narrowed.summary(),
        )
        assertNull(TubeSearchFilters.DEFAULT.summary())
        assertEquals(
            TubeSearchFilters.DEFAULT,
            TubeSearchFilters.decode("not|a|stored|line"),
        )
    }

    @Test
    fun `recent panel order and completion emphasis follow Flow`() {
        val entries = listOf(
            TubeRecentSearch("my lofi mix"),
            TubeRecentSearch("lofi beats"),
            TubeRecentSearch("lofi girl"),
            TubeRecentSearch("jazz piano"),
        )
        // Nothing typed: every kept search, newest first.
        assertEquals(entries, TubeRecentSearches.recentOrMatching(entries, ""))
        // Typing: prefix matches before ones merely containing the words.
        assertEquals(
            listOf("lofi beats", "lofi girl", "my lofi mix"),
            TubeRecentSearches.recentOrMatching(entries, "lofi").map { it.query },
        )
        // The untyped completion is the emphasised part.
        assertEquals(
            "lofi" to " beats",
            TubeRecentSearches.completion("lofi beats", "lofi"),
        )
        assertNull(TubeRecentSearches.completion("my lofi mix", "lofi"))
        assertNull(TubeRecentSearches.completion("lofi beats", ""))
    }

    @Test
    fun `suggestion picture drops under data saver like Flow`() {
        val withPicture = TubeSuggestion("lofi girl", "Channel", "https://img.example/a.jpg")
        assertEquals(
            "https://img.example/a.jpg",
            TubeSearchSuggestions.pictureUrl(withPicture, dataSaverOn = false),
        )
        assertNull(TubeSearchSuggestions.pictureUrl(withPicture, dataSaverOn = true))
        assertNull(
            TubeSearchSuggestions.pictureUrl(TubeSuggestion("lofi"), dataSaverOn = false),
        )
        assertNull(
            TubeSearchSuggestions.pictureUrl(
                TubeSuggestion("lofi", thumbnailUrl = "  "),
                dataSaverOn = false,
            ),
        )
    }

    @Test
    fun `recent matching and removal ignore case`() {
        val list = listOf("Lofi Beats", "cat videos", "lofi girl")
        assertEquals(listOf("Lofi Beats", "lofi girl"), TubeRecentSearches.matching(list, "lofi"))
        assertEquals(list, TubeRecentSearches.matching(list, ""))
        assertEquals(
            listOf("cat videos", "lofi girl"),
            TubeRecentSearches.remove(list, "lofi beats"),
        )
    }
}
