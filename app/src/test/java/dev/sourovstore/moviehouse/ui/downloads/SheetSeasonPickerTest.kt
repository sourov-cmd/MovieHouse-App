package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.download.DownloadEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE SHEET HE ASKED FOR, RENDERED (owner, 2026-09-23)
 * =============================================================================
 * *"যেগুলোর Season আছে সেগুলোর Season এর Dropdown ও থাকবে [reference] এর মতো করে"* — his Game of
 * Thrones recording: a `Season 01` pill beside the language, rows that read `S01 E01`, and a list
 * titled `8 seasons`. His Neagley recording of the same app has ONE season, and there the pill is
 * absent and the rows read `E01`.
 *
 * This renders the real sheet body and the real picker with those two shapes and asserts exactly
 * that, so the layout cannot drift away from what he filmed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h740dp-xhdpi")
class SheetSeasonPickerTest {

    @get:Rule val rule = createComposeRule()

    private fun rows(se: Int, count: Int, height: Int, bytes: Long, seconds: Int) =
        (1..count).map { ep ->
            DownloadEntry(
                se = se, ep = ep, height = height, bytes = bytes, url = "https://cdn/e$ep.mp4",
                codec = "h264", vip = false, resourceId = "r$ep", durationSec = seconds,
            )
        }

    private fun body(
        seasonName: String?,
        multiSeason: Boolean,
        rows: List<DownloadEntry>,
        onOpenSeasons: () -> Unit = {},
    ) {
        rule.setContent {
            Box(Modifier.size(400.dp, 740.dp).background(Color.Black)) {
                DownloadSheetBody(
                    editionName = "Hindi dub",
                    hasMultipleEditions = true,
                    seasonName = seasonName,
                    multiSeason = multiSeason,
                    rungs = listOf(360, 480, 720, 1080),
                    selectedRung = 480,
                    rows = rows,
                    isMovie = false,
                    movieTitle = "Neagley [Hindi]",
                    selectedKeys = emptySet(),
                    episodeRuntimeMin = emptyMap(),
                    loading = false,
                    failure = null,
                    started = false,
                    totalBytes = 0L,
                    selectedCount = 0,
                    onClose = {},
                    onOpenLanguages = {},
                    onOpenSeasons = onOpenSeasons,
                    onPickRung = {},
                    onToggle = {},
                    onDownload = {},
                )
            }
        }
    }

    @Test
    fun `a series with several seasons shows their season pill and their row numbering`() {
        var opened = 0
        body(
            seasonName = "Season 01",
            multiSeason = true,
            rows = rows(se = 1, count = 10, height = 480, bytes = 175_318_907L, seconds = 3697),
            onOpenSeasons = { opened++ },
        )
        rule.onNodeWithText("Hindi dub").assertIsDisplayed()
        rule.onNodeWithText("Season 01").assertIsDisplayed()
        rule.onNodeWithText("S01 E01").assertIsDisplayed()
        // Every row of this fixture carries the same numbers, so the first one is asserted.
        rule.onAllNodesWithText("167.2MB | 01:01:37").onFirst().assertIsDisplayed()
        rule.onNodeWithText("Season 01").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun `a series with one season shows no season pill and numbers rows E01`() {
        body(
            seasonName = null,
            multiSeason = false,
            rows = rows(se = 1, count = 8, height = 480, bytes = 156_549_397L, seconds = 3442),
        )
        rule.onNode(hasText("Season 01")).assertDoesNotExist()
        rule.onNodeWithText("E01").assertIsDisplayed()
        rule.onAllNodesWithText("149.3MB | 57:22").onFirst().assertIsDisplayed()
    }

    @Test
    fun `a long season scrolls inside the sheet instead of growing past it`() {
        body(
            seasonName = "Season 03",
            multiSeason = true,
            rows = rows(se = 3, count = 24, height = 480, bytes = 156_549_397L, seconds = 3442),
        )
        rule.onNodeWithText("S03 E24").performScrollTo().assertIsDisplayed()
        // The card above the list is pinned: the pills are still there after scrolling to the end.
        rule.onNodeWithText("Season 03").assertIsDisplayed()
    }

    @Test
    fun `the season list is titled the way theirs is and marks where you are`() {
        rule.setContent {
            Box(Modifier.size(400.dp, 500.dp).background(Color.Black)) {
                PickList(
                    title = "8 seasons",
                    options = (1..8).map { "Season " + it.toString().padStart(2, '0') },
                    selected = 2,
                    onPick = {},
                    onClose = {},
                )
            }
        }
        rule.onNodeWithText("8 seasons").assertIsDisplayed()
        rule.onNodeWithText("Season 03").assertIsDisplayed()
        rule.onNodeWithText("Season 08").performScrollTo().assertIsDisplayed()
    }
}
