package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The chip rows come from MovieBox's own `filter-items` answer — this is the measured
 * shape from 2026-09-16 (`filter-items?tabId=2`, trimmed). What matters:
 *
 *  - only fields [MovieBoxMobile.listBody] really sends may become chips ("grade", which
 *    their Education tab offers, would be silently ignored by `list` and must be dropped);
 *  - the channel is picked by subjectType, because one answer can carry several;
 *  - a row with one value or none is not a choice and is dropped.
 */
@RunWith(RobolectricTestRunner::class)
class MbFilterRowsTest {

    private fun sample(): JSONObject = JSONObject(
        """
        {"data": {"typeList": [
          {"subjectType": 1, "channelName": "Movie", "items": [
            {"filterType": "genre", "title": "Genre", "filterVals": ["All", "Action", "Romance"]},
            {"filterType": "country", "title": "Country", "filterVals": ["All", "India"]},
            {"filterType": "year", "title": "Year", "filterVals": ["All", "2026", "2025"]},
            {"filterType": "classify", "title": "Language", "filterVals": ["All", "Hindi dub", "Bengali dub"]},
            {"filterType": "sort", "title": "Sort by", "filterVals": ["ForYou", "Hottest", "Latest", "Rating"]},
            {"filterType": "grade", "title": "Grade", "filterVals": ["All", "Class 1"]},
            {"filterType": "genre", "title": "Broken", "filterVals": ["OnlyOne"]}
          ]},
          {"subjectType": 2, "channelName": "Series", "items": [
            {"filterType": "genre", "title": "Genre", "filterVals": ["All", "Drama"]}
          ]}
        ]}}
        """.trimIndent()
    )

    @Test
    fun `movie channel rows, in their order, unknown fields dropped`() {
        val rows = MovieBoxMobile.filterRowsOf(sample(), 1)
        assertEquals(listOf("genre", "country", "year", "classify", "sort"), rows.map { it.type })
        assertEquals("Language", rows.first { it.type == "classify" }.title)
        assertEquals(listOf("All", "Action", "Romance"), rows.first { it.type == "genre" }.vals)
        assertEquals(listOf("ForYou", "Hottest", "Latest", "Rating"), rows.first { it.type == "sort" }.vals)
    }

    @Test
    fun `series channel is its own set`() {
        val rows = MovieBoxMobile.filterRowsOf(sample(), 2)
        assertEquals(listOf("genre"), rows.map { it.type })
        assertEquals(listOf("All", "Drama"), rows.first().vals)
    }

    @Test
    fun `missing channel or broken answer means no chips, never guessed ones`() {
        assertTrue(MovieBoxMobile.filterRowsOf(sample(), 6).isEmpty())
        assertTrue(MovieBoxMobile.filterRowsOf(null, 1).isEmpty())
        assertTrue(MovieBoxMobile.filterRowsOf(JSONObject("{}"), 1).isEmpty())
    }
}
