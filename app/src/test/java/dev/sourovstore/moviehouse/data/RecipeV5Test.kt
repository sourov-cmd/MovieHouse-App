package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Recipe v5: the origin's tabs beside ours. These are the pure parts — the JSON shapes the
 * gateway sends and the label hygiene — testable without a network.
 */
@RunWith(RobolectricTestRunner::class)
class RecipeV5Test {

    @Test
    fun `tabsOf reads origin numbers and the adult flag`() {
        val j = JSONObject(
            """{"tabs":[
                {"id":"home","title":"Home"},
                {"id":"trending","title":"Trending","origin":1},
                {"id":"adult","title":"Midnight 18+","origin":9,"adult":true}
            ]}"""
        )
        val tabs = MovieBoxClient.tabsOf(j)
        assertEquals(3, tabs.size)
        assertEquals(0, tabs[0].originTab)
        assertFalse(tabs[0].adult)
        assertEquals(1, tabs[1].originTab)
        assertEquals(9, tabs[2].originTab)
        assertTrue(tabs[2].adult)
    }

    @Test
    fun `a v4 recipe still parses - old fields, no origin`() {
        val j = JSONObject("""{"tabs":[{"id":"movie","title":"Movies"}]}""")
        val tabs = MovieBoxClient.tabsOf(j)
        assertEquals(1, tabs.size)
        assertEquals(0, tabs[0].originTab)
    }

    @Test
    fun `cleanLabel strips emoji and keeps the words`() {
        // Their own block titles, as measured 2026-09-16.
        assertEquals("New Arrival", MovieBoxCards.cleanLabel("New Arrival\uD83C\uDD95"))
        assertEquals("Most Popular", MovieBoxCards.cleanLabel("Most Popular\uD83D\uDC4D"))
        assertEquals("Midnight", MovieBoxCards.cleanLabel("Midnight\uD83D\uDD1E"))
        assertEquals("Hot Fight Moments", MovieBoxCards.cleanLabel("Hot Fight Moments "))
        // A plain title is untouched.
        assertEquals("Evergreen Bollywood Hits", MovieBoxCards.cleanLabel("Evergreen Bollywood Hits"))
    }
}
