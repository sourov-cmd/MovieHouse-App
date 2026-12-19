package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeContentLanguagesTest {
    @Test
    fun catalogueHoldsEachLanguageOnce() {
        assertEquals(
            TUBE_CONTENT_LANGUAGE_TAGS.size,
            TUBE_CONTENT_LANGUAGE_TAGS.distinct().size,
        )
        assertTrue("bn" in TUBE_CONTENT_LANGUAGE_TAGS)
        assertTrue("en" in TUBE_CONTENT_LANGUAGE_TAGS)
    }

    @Test
    fun normalizeAndHl() {
        assertEquals("app", tubeNormalizeContentLanguage(" app "))
        assertEquals("bn", tubeNormalizeContentLanguage("BN"))
        assertEquals("en-GB", tubeNormalizeContentLanguage("en-gb"))
        assertNull(tubeNormalizeContentLanguage("xx"))
        assertNull(tubeNormalizeContentLanguage(null))
        assertEquals("en", tubeContentHl("app"))
        assertEquals("bn", tubeContentHl("bn"))
        assertEquals("en", tubeContentHl("nonsense"))
    }

    @Test
    fun optionsCarryOwnAndEnglishNamesAndSearch() {
        val options = tubeContentLanguageOptions()
        assertEquals(TUBE_CONTENT_LANGUAGE_TAGS.size, options.size)
        val bengali = options.first { it.tag == "bn" }
        assertEquals("Bengali", bengali.englishName)
        assertTrue(bengali.nativeName.isNotBlank())
        assertEquals(
            listOf("bn"),
            tubeFilterContentLanguages("bengali").map { it.tag },
        )
        assertEquals(options, tubeFilterContentLanguages("  "))
        assertEquals("Follow app language", tubeContentLanguageLabel("app"))
    }

    @Test
    fun oEmbedTitleParsing() {
        assertEquals(
            "A title",
            tubeParseOEmbedTitle("""{"title":" A title ","author_name":"x"}"""),
        )
        assertNull(tubeParseOEmbedTitle("""{"author_name":"x"}"""))
        assertNull(tubeParseOEmbedTitle("not json"))
        assertNull(tubeParseOEmbedTitle(""))
    }
}
