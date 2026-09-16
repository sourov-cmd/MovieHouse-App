package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The owner's search complaints of 2026-09-16, turned into tests.
 *
 *   *"এখান টাইপের সাথে সাথে যেগুলো মিলে সেই অনুযায়ী সাজেস্ট করে না প্রায় পুরোটা টাইটেলই লেখা লাগে
 *   বিশেষ করে Music এরটাতো সার্চ অনুযায়ী কাজই করে না"*
 *
 * Two separate faults sat behind that sentence, and both are pinned here because both were
 * invisible from the code alone and only measured answers exposed them:
 *
 *  1. the search tab is a WORD. `tabId: 4` — the music channel's numeric id, which is what
 *     1.2.3 sent — answers zero rows; `tabId: "Music"` answers twenty songs. A number here
 *     is not an error, it is silence, which is exactly why it survived a whole release;
 *  2. the suggestion endpoint signs the RAW keyword. Signing the percent-encoded form is
 *     refused with 407 "Signature invalid" the moment the keyword contains a space, so a
 *     one-word test would have passed and every real search would have failed.
 */
class MbSearchTabsTest {

    @Test
    fun `every search tab is one of their words, never a number`() {
        assertTrue("tabs must not be empty", MovieBoxMobile.SEARCH_TABS.isNotEmpty())
        for (tab in MovieBoxMobile.SEARCH_TABS) {
            assertTrue("tab $tab must not be blank", tab.isNotBlank())
            assertEquals(
                "tab $tab must be one of their names, not a numeric id",
                null,
                tab.toIntOrNull(),
            )
        }
    }

    @Test
    fun `the tabs the owner named are offered`() {
        // Music is the one he called broken; Movie and TV are the two the chips promised and
        // never delivered, because they only filtered rows already on screen.
        for (want in listOf("All", "Movie", "TV", "Music")) {
            assertTrue("$want must be offered", MovieBoxMobile.SEARCH_TABS.contains(want))
        }
    }

    @Test
    fun `the suggestion signature is over the raw keyword, not the encoded one`() {
        val ts = 1_757_000_000_000L
        val raw = MovieBoxMobile.canonical(
            "GET", ts, null, "/wefeed-mobile-bff/subject-api/search-suggest?keyword=shape of",
        )
        val encoded = MovieBoxMobile.canonical(
            "GET", ts, null, "/wefeed-mobile-bff/subject-api/search-suggest?keyword=shape%20of",
        )
        // If these two were ever the same string, the trap this documents would be gone —
        // and so would the reason for the comment in searchSuggest.
        assertNotEquals(raw, encoded)
        assertTrue("the signed string must carry the space itself", raw.contains("keyword=shape of"))
    }

    @Test
    fun `a GET signs no body length and no body digest`() {
        // The same rule the login POST proves in MovieBoxMobileTest, held for the GET the
        // suggestion endpoint needs: empty strings, not "0" and not the md5 of nothing.
        val lines = MovieBoxMobile.canonical("GET", 1L, null, "/x?keyword=a").split("\n")
        assertEquals(7, lines.size)
        assertEquals("", lines[3])
        assertEquals("", lines[5])
    }
}
