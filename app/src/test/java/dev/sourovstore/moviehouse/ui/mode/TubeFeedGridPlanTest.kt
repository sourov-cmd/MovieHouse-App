package dev.sourovstore.moviehouse.ui.mode

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TubeFeedGridPlanTest {

    private fun plan(
        width: Float,
        preference: String = "Auto",
        listMode: Boolean = false,
        spans: List<Boolean> = emptyList(),
        includeLastRun: Boolean = true,
    ) = tubeFeedGridPlan(width, preference, listMode, spans, includeLastRun)

    @Test
    fun phoneAutoIsOneStackedColumn() {
        val p = plan(390f)
        assertEquals(1, p.columns)
        assertTrue(p.isCompact)
        assertFalse(p.isListCard(0))
        assertEquals(168, p.listThumbnailWidthDp)
    }

    @Test
    fun listModeIsOneThumbnailLeftColumnAtEveryWidth() {
        assertEquals(1, plan(390f, listMode = true).columns)
        assertTrue(plan(390f, listMode = true).isListCard(0))
        assertEquals(1, plan(1200f, preference = "3", listMode = true).columns)
        assertTrue(plan(1200f, listMode = true).isListCard(5))
    }

    @Test
    fun wideAutoFillsWith272CellsCappedAtThree() {
        // 800dp wide, 4dp grid padding: 792 / 272 = 2 columns.
        assertEquals(2, plan(800f).columns)
        // 1280dp: 1264 / 272 = 4, capped to 3 while cells stay under 460.
        assertEquals(3, plan(1280f).columns)
        // Very wide: the cap lifts so a cell never passes 460dp.
        assertEquals(5, plan(1920f).columns)
    }

    @Test
    fun pinnedPreferenceOverridesWidth() {
        assertEquals(2, plan(390f, preference = "2").columns)
        assertEquals(3, plan(390f, preference = "3").columns)
        assertTrue(plan(390f, preference = "3").dense)
        assertFalse(plan(390f, preference = "2").dense)
        // Wide pinned to one column: thumbnail-left rows, thumbnail
        // sized to the automatic column, not the whole width.
        val one = plan(800f, preference = "1")
        assertEquals(1, one.columns)
        assertTrue(one.isListCard(0))
        assertTrue(one.listThumbnailWidthDp < 400)
    }

    @Test
    fun relatedGridRowsFillThenTrailSingles() {
        assertEquals(
            listOf(listOf(0, 1), listOf(2, 3), listOf(4)),
            tubeRelatedGridRows(5, 2),
        )
        assertEquals(
            listOf(listOf(0, 1, 2), listOf(3), listOf(4)),
            tubeRelatedGridRows(5, 3),
        )
        assertEquals(listOf(listOf(0), listOf(1)), tubeRelatedGridRows(2, 1))
        assertEquals(emptyList<List<Int>>(), tubeRelatedGridRows(0, 3))
    }

    @Test
    fun relatedGridDecisionFollowsWindowAndStyle() {
        // Medium window grids in either style.
        assertTrue(tubeRelatedUsesGrid(true, compactStyle = true, columns = 1))
        assertTrue(tubeRelatedUsesGrid(true, compactStyle = false, columns = 2))
        // Phone: only Full Width with more than one column.
        assertTrue(tubeRelatedUsesGrid(false, compactStyle = false, columns = 2))
        assertFalse(tubeRelatedUsesGrid(false, compactStyle = false, columns = 1))
        assertFalse(tubeRelatedUsesGrid(false, compactStyle = true, columns = 3))
    }

    @Test
    fun partialRowsTrailEachRunBetweenFullWidthRows() {
        // 3 columns: run of 4 then a hero, then a run of 2 at the end.
        val spans = listOf(false, false, false, false, true, false, false)
        assertEquals(setOf(3, 5, 6), tubePartialRows(spans, 3, includeLastRun = true))
        // While more pages may arrive the last run is left alone.
        assertEquals(setOf(3), tubePartialRows(spans, 3, includeLastRun = false))
        // One column never has partial rows.
        assertEquals(emptySet<Int>(), tubePartialRows(spans, 1, includeLastRun = true))
        // A run that fills its rows exactly leaves nothing partial.
        assertEquals(
            emptySet<Int>(),
            tubePartialRows(List(6) { false }, 3, includeLastRun = true),
        )
    }
}
