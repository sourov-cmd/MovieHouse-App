package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * THE DOWNLOAD'S OWN CAPTION CHOICE OPENS THE DOWNLOAD (2026-11-06)
 * =============================================================================
 * The owner's report: subtitles chosen in the Download sheet never showed -
 * the caption file was fetched and saved correctly, but the downloaded copy
 * started with subtitles OFF, because the opening choice consulted only the
 * app-wide subtitle default and never the tick made for that download.
 * These are the rules OfflineSubs.openingIndex now applies.
 */
class OfflineSubsOpeningTest {

    @Test
    fun `a ticked language wins even when app subtitles are Off`() {
        assertEquals(
            1,
            OfflineSubs.openingIndex(
                chosenSubLangs = listOf("bn"),
                savedLanguages = listOf("en", "bn"),
                settingsLanguage = "Off",
            ),
        )
    }

    @Test
    fun `the first ticked language that was saved wins`() {
        assertEquals(
            0,
            OfflineSubs.openingIndex(
                chosenSubLangs = listOf("hi", "en"),
                savedLanguages = listOf("hi", "en"),
                settingsLanguage = "en",
            ),
        )
        // A ticked language whose file never arrived falls through to the next tick.
        assertEquals(
            1,
            OfflineSubs.openingIndex(
                chosenSubLangs = listOf("bn", "en"),
                savedLanguages = listOf("hi", "en"),
                settingsLanguage = "Off",
            ),
        )
    }

    @Test
    fun `region variants match on the base language`() {
        assertEquals(
            0,
            OfflineSubs.openingIndex(
                chosenSubLangs = listOf("en"),
                savedLanguages = listOf("en-US"),
                settingsLanguage = "Off",
            ),
        )
    }

    @Test
    fun `no tick falls back to the app default, as before`() {
        assertEquals(
            1,
            OfflineSubs.openingIndex(
                chosenSubLangs = emptyList(),
                savedLanguages = listOf("hi", "en"),
                settingsLanguage = "en",
            ),
        )
        assertEquals(
            -1,
            OfflineSubs.openingIndex(
                chosenSubLangs = emptyList(),
                savedLanguages = listOf("hi", "en"),
                settingsLanguage = "Off",
            ),
        )
    }

    @Test
    fun `nothing saved means nothing opens`() {
        assertEquals(
            -1,
            OfflineSubs.openingIndex(
                chosenSubLangs = listOf("en"),
                savedLanguages = emptyList(),
                settingsLanguage = "en",
            ),
        )
    }
}
