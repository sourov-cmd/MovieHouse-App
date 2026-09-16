package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * A tab of theirs is drawn from their own answer, shelf for shelf.
 *
 * Every string in this test is a real fragment of their `tab-operating` answer, measured on
 * 2026-09-16 across all seventeen of their tabs: a `SUBJECTS_MOVIE` section that carries its
 * rows directly, a `CUSTOM` section that nests one subject per item, the two shapes of
 * deeplink that page a shelf, and the third shape that is one subject's episode list and
 * must NOT be treated as a category.
 */
@RunWith(RobolectricTestRunner::class)
class MbLiveTabShelvesTest {

    private val tabAnswer = """
    {"code":0,"data":{"items":[
      {"title":"🔥Trending Now","type":"SUBJECTS_MOVIE",
       "deepLink":"oneroom://com.community.oneroom?type=/home/category&categoryType=4516404531735022304&showType=1&styleTemplate=",
       "subjects":[
         {"subjectId":"111","subjectType":1,"title":"A"},
         {"subjectId":"222","subjectType":2,"title":"B"}]},
      {"title":"UllU Drama List","type":"CUSTOM","customData":{"items":[
         {"deepLink":"oneroom://com.community.oneroom?type=/rank/all&category=7462810956096595192&tabId=9",
          "subject":{"subjectId":"333","subjectType":2,"title":"C"}}]}},
      {"title":"Videos ","type":"SUBJECTS_MOVIE",
       "deepLink":"oneroom://com.community.oneroom?type=/movie/detail&id=3192871087365412656&subject_type=9",
       "subjects":[{"subjectId":"444","subjectType":9,"title":"D"}]},
      {"title":"A banner with no rows","type":"BANNER"}
    ]}}
    """.trimIndent()

    @Test
    fun `every shelf with rows is read, banners are not`() {
        val shelves = MovieBoxMobile.tabShelvesOf(JSONObject(tabAnswer))
        assertEquals(listOf("🔥Trending Now", "UllU Drama List", "Videos"), shelves.map { it.title })
    }

    @Test
    fun `a category deeplink becomes the shelf's paging id, either spelling`() {
        val shelves = MovieBoxMobile.tabShelvesOf(JSONObject(tabAnswer))
        assertEquals("4516404531735022304", shelves[0].cat)   // categoryType=
        assertEquals("7462810956096595192", shelves[1].cat)   // category=
    }

    @Test
    fun `one subject's own episode list is not a category`() {
        // Their Cricket and Football tabs are built of these. Treating the subject id as a
        // category id would page somebody else's list under this shelf's name.
        val shelves = MovieBoxMobile.tabShelvesOf(JSONObject(tabAnswer))
        assertEquals("", shelves[2].cat)
    }

    @Test
    fun `the kinds a shelf holds come from its rows`() {
        val shelves = MovieBoxMobile.tabShelvesOf(JSONObject(tabAnswer))
        assertEquals(listOf(1, 2), shelves[0].types)
        assertEquals(listOf(9), shelves[2].types)
    }

    @Test
    fun `a short id is not accepted as a category`() {
        // `showType=1` and `tabId=9` also sit in those links; only a real id is long.
        assertEquals("", MovieBoxMobile.shelfCatOf("oneroom://x?type=/rank/all&category=9&tabId=9"))
        assertEquals("", MovieBoxMobile.shelfCatOf(null))
        assertEquals("", MovieBoxMobile.shelfCatOf("oneroom://x?type=/movie/detail&id=1360021226827172824"))
    }

    @Test
    fun `their names lose the pictographs and keep the words`() {
        // Measured shelf names, 2026-09-16.
        assertEquals("Trending Now", UiText.clean("🔥Trending Now"))
        assertEquals("One-Person Army Action", UiText.clean("One-Person Army Action👊"))
        assertEquals("Laugh Out Loud", UiText.clean("😀Laugh Out Loud"))
        assertEquals("Burning with Ardour", UiText.clean("Burning with Ardour❤️‍🔥"))
        assertEquals("Action Hardcore Tough Guy!", UiText.clean("Action 👊 Hardcore Tough Guy!"))
        assertEquals("Popular Movie and TV Series", UiText.clean("✨Popular Movie and TV Series"))
        assertEquals("Women’s Ring Showdowns", UiText.clean("Women’s Ring Showdowns"))
        assertEquals("Free Now!", UiText.clean("🆓Free Now!"))
        assertEquals("Must Watch Indian Dramas", UiText.clean("🔝Must Watch Indian Dramas"))
    }

    @Test
    fun `every script we serve survives the clean`() {
        // The rule is by Unicode category, not by a list, so it must not touch letters.
        assertEquals("বাংলা সিনেমা", UiText.clean("বাংলা সিনেমা"))
        assertEquals("हिंदी फ़िल्में", UiText.clean("हिंदी फ़िल्में"))
        assertEquals("தமிழ்", UiText.clean("தமிழ்"))
        assertEquals("Game On：Driven To Win！", UiText.clean("Game On：Driven To Win！"))
        assertTrue(UiText.clean("🔥🔥🔥").isEmpty())
    }

    @Test
    fun `a tab carries their tab id and the adult flag`() {
        val recipe = JSONObject(
            """{"tabs":[
                 {"id":"home","title":"Home","srcTab":1},
                 {"id":"hindi","title":"Hindi"},
                 {"id":"adult","title":"Midnight","srcTab":9,"adult":true}]}"""
        )
        val tabs = MovieBoxClient.tabsOf(recipe)
        assertEquals(1, tabs[0].srcTab)
        // A SubjTab of theirs must stay at 0: their tab-operating answers it with Trending.
        assertEquals(0, tabs[1].srcTab)
        assertTrue(tabs[2].adult)
        assertEquals(9, tabs[2].srcTab)
    }
}
