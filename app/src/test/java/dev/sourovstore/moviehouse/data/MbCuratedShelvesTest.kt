package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Their hand-curated shelves: tab sections in, rails' rows out.
 *
 * The shapes are their live tab pages of 2026-09-16 — tab 37 (FightZone) carries CUSTOM
 * sections with a full `subject` nested in each `customData.items` entry, tab 9 (Midnight)
 * carries SUBJECTS_MOVIE sections with a plain `subjects` list, and both decorate the page
 * with banners and rank widgets that hold no shelf at all.
 */
@RunWith(RobolectricTestRunner::class)
class MbCuratedShelvesTest {

    private val tabPage = JSONObject(
        """
        {"code":0,"data":{"tabId":37,"items":[
          {"type":"BANNER","title":"HOT PICKS","subjects":[]},
          {"type":"SUBJECTS_MOVIE","title":"UllU Drama List","subjects":[
            {"subjectId":"1","title":"A","subjectType":2,"genre":"Adult",
             "releaseDate":"2025-10-03","cover":{"url":"https://c/a.jpg"}}]},
          {"type":"CUSTOM","title":"Fight Stars: Cena Action Night ","subjects":[],
           "customData":{"rowCount":2,"items":[
             {"subjectId":"2","subject":{"subjectId":"2","title":"FULL MATCH","subjectType":9,
              "genre":"Wrestling","releaseDate":"2025","cover":{"url":"https://c/b.jpg"}}}]}},
          {"type":"RANKING_LIST_MULTI_TAB","title":"WWE Must Watch Matches","subjects":[]}
        ]}}
        """
    )

    @Test
    fun `both shelf shapes are read and the decorations are passed over`() {
        val shelves = MovieBoxMobile.tabShelvesOf(tabPage)
        assertEquals(listOf("UllU Drama List", "Fight Stars: Cena Action Night"), shelves.map { it.title })
        assertEquals("A", shelves[0].subjects.optJSONObject(0)?.optString("title"))
        assertEquals("FULL MATCH", shelves[1].subjects.optJSONObject(0)?.optString("title"))
    }

    @Test
    fun `a curated title arrives trimmed, because a rail finds its shelf by exact name`() {
        // Their real section title carries a trailing space ("Fight Stars: Cena Action Night ").
        assertTrue(MovieBoxMobile.tabShelvesOf(tabPage).any { it.title == "Fight Stars: Cena Action Night" })
    }

    /**
     * Their curated shelves do not fill their pages, so only an EMPTY page ends one.
     *
     * Measured 2026-09-16: South Indian answers 15, 13, 7 and then 0 rows for pages asked
     * twenty at a time — 35 titles. The old rule ("fewer than asked for means the end")
     * stopped that shelf at 15, which is the owner's report that a category's own page
     * shows only what the home page already showed.
     */
    @Test
    fun `a short ranking page still has more, and only an empty page ends the shelf`() {
        val j = JSONObject(
            """{"code":0,"data":{"title":"UllU Drama List","subjectList":[
                 {"subjectId":"9","title":"X","subjectType":2,"genre":"Adult",
                  "cover":{"url":"https://c/x.jpg"}}]}}"""
        )
        val full = MovieBoxMobile.rankingPageOf(j, 1)
        assertEquals(1, full.items.length())
        assertTrue(full.hasMore)
        // One row out of a page of twenty: their pages really do come back like this.
        assertTrue(MovieBoxMobile.rankingPageOf(j, 20).hasMore)
        val empty = JSONObject("""{"code":0,"data":{"subjectList":[]}}""")
        assertFalse(MovieBoxMobile.rankingPageOf(empty, 20).hasMore)
        assertEquals(0, MovieBoxMobile.rankingPageOf(null, 20).items.length())
        assertFalse(MovieBoxMobile.rankingPageOf(null, 20).hasMore)
    }

    @Test
    fun `a recipe rail carries srcTab and cat through, and old rails stay untouched`() {
        val rails = MovieBoxClient.railsOf(
            JSONObject(
                """{"rails":[
                     {"id":"mn-ullu-d","title":"UllU Drama List","subjectType":2,
                      "srcTab":9,"cat":"7462810956096595192","tab":"adult","adult":true},
                     {"id":"h-action","title":"Action","subjectType":1,"genre":"Action"}
                   ]}"""
            )
        )
        assertEquals(9, rails[0].srcTab)
        assertEquals("7462810956096595192", rails[0].cat)
        assertEquals(0, rails[1].srcTab)
        assertEquals("", rails[1].cat)
    }

    @Test
    fun `the poster ribbon is carried verbatim and blank means none`() {
        // The measured row shape: Iron Man 2 [Hindi] carries corner "Hindi" (2026-09-16).
        val hit = MovieBoxClient.MbHit(
            subjectId = "5", detailPath = "", title = "Iron Man 2 [Hindi]", year = "2010",
            poster = "https://c/i.jpg", type = "movie", rating = null, overview = null,
            corner = "Hindi",
        )
        assertEquals("Hindi", MovieBoxCards.card(hit).corner)
        assertNull(MovieBoxCards.card(hit.copy(corner = null)).corner)
    }
}
