package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * National categories — the owner's "Bengali Cinema" report, 2026-09-14.
 *
 * The field their list endpoint honours is `country`. The trap that makes this worth a
 * test is that the obvious spelling, `countryName` (which is what every row they return
 * carries), is accepted, answers 200 and is **silently ignored**, so a shelf built on it
 * shows the general catalogue under a national name. These tests pin the body we send.
 */
@RunWith(RobolectricTestRunner::class)
class MbCountryRailTest {

    private fun body(country: String, genre: String = "", st: Int = 1) =
        JSONObject(MovieBoxMobile.listBody(st, genre, 1, 20, country))

    @Test
    fun `country is sent as country, not countryName`() {
        val j = body("Bangladesh")
        assertEquals("Bangladesh", j.optString("country"))
        assertFalse(
            "countryName is ignored by their server and must never be sent instead",
            j.has("countryName"),
        )
    }

    @Test
    fun `a blank country is left out entirely, never sent empty`() {
        // Their server treats an empty string as a filter that matches nothing, exactly as
        // it does for genre, so a blank field would empty the shelf instead of widening it.
        assertFalse(body("").has("country"))
        assertFalse(body("   ").has("country"))
    }

    @Test
    fun `country and genre can be asked for together`() {
        val j = body("India", genre = "Action")
        assertEquals("India", j.optString("country"))
        assertEquals("Action", j.optString("genre"))
    }

    @Test
    fun `paging and page size are still clamped with a country set`() {
        val j = JSONObject(MovieBoxMobile.listBody(1, "", 0, 999, "Korea"))
        assertEquals(1, j.optInt("page"))
        assertEquals(MovieBoxMobile.PER_PAGE_MAX, j.optInt("perPage"))
        assertEquals("Korea", j.optString("country"))
    }

    // ------------------------------------------------------------------ recipe parsing

    private fun recipe(vararg rails: String) =
        JSONObject("""{"version":3,"rails":[${rails.joinToString(",")}]}""")

    @Test
    fun `the recipe carries country through to the rail`() {
        val rails = MovieBoxClient.railsOf(
            recipe("""{"id":"mb-c-bd","title":"Bengali Cinema","subjectType":1,"country":"Bangladesh","extra":true,"home":true}""")
        )
        assertEquals(1, rails.size)
        assertEquals("Bangladesh", rails[0].country)
        assertEquals("Bengali Cinema", rails[0].title)
        assertTrue(rails[0].onHome)
        assertTrue(rails[0].extra)
    }

    @Test
    fun `a rail with no country set is the whole catalogue, not a broken filter`() {
        val rails = MovieBoxClient.railsOf(
            recipe("""{"id":"mb-m-action","title":"Action","subjectType":1,"genre":"Action"}""")
        )
        assertEquals("", rails[0].country)
        assertFalse(JSONObject(MovieBoxMobile.listBody(1, "Action", 1, 20, rails[0].country)).has("country"))
    }

    @Test
    fun `the name shown is ours and never names the library`() {
        val rails = MovieBoxClient.railsOf(
            recipe("""{"id":"mb-c-bd","title":"Bengali Cinema","subjectType":1,"country":"Bangladesh","extra":true}""")
        )
        assertFalse(rails[0].title.lowercase().contains("moviebox"))
    }
}
