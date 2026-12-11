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
