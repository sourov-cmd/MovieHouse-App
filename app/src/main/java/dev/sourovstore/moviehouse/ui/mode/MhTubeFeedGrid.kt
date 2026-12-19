package dev.sourovstore.moviehouse.ui.mode

import dev.sourovstore.moviehouse.data.TubeSettingsStore

/**
 * How a vertical video feed lays its cards out at a given width, the
 * way Flow decides it for every feed surface: a compact window is one
 * column of full-width cards, wider windows fill with as many cells
 * of at least 272dp as fit (automatic count capped at three until a
 * cell would grow past 460dp), and a pinned column choice from
 * Settings overrides the automatic count at any width. Three or more
 * across a compact window is dense, with tighter insets and spacing.
 *
 * List mode is always one column of thumbnail-left rows. A wide
 * window pinned to one column takes thumbnail-left rows too — a
 * full-width card there is a picture the size of the screen. A grid
 * row that cannot be filled (the run between two full-width rows is
 * not a multiple of the column count) gives its trailing cards a
 * full row each, thumbnail exactly one column wide, so they line up
 * with the grid above instead of sitting beside empty gaps. The last
 * run only counts once no more pages can arrive, or the tail would
 * reflow every time a page lands.
 */
internal data class TubeFeedGridPlan(
    val columns: Int,
    val isCompact: Boolean,
    val dense: Boolean,
    /** Vertical space between rows, in dp. */
    val rowSpacingDp: Int,
    /** The thumbnail-left row's thumbnail width, in dp. */
    val listThumbnailWidthDp: Int,
    val partialRows: Set<Int>,
    val listMode: Boolean,
) {
    /** Whether the card at [index] stands thumbnail-left instead of stacked. */
    fun isListCard(index: Int): Boolean =
        listMode || index in partialRows || (columns == 1 && !isCompact)
}

internal fun tubeFeedGridPlan(
    widthDp: Float,
    columnsPreference: String,
    listMode: Boolean,
    spansOwnRow: List<Boolean>,
    includeLastRun: Boolean,
): TubeFeedGridPlan {
    val isCompact = widthDp < 600f
    val isLarge = widthDp >= 840f
    val marginDp = when {
        isLarge -> 24
        isCompact -> 0
        else -> 16
    }
    val fixed = columnsPreference.toIntOrNull()?.takeIf { it in 1..3 }
    val dense = isCompact && (fixed ?: 1) >= 3
    val cardInsetDp = if (dense) 4 else 12
    val contentPaddingDp = if (dense) 8 - cardInsetDp else maxOf(marginDp - 12, 0)
    val availableDp = maxOf(widthDp - contentPaddingDp * 2, 0f)
    val autoColumns = if (isCompact) 1 else maxOf((availableDp / 272f).toInt(), 1)
    var capped = minOf(autoColumns, 3)
    while (capped < autoColumns && availableDp / capped > 460f) capped++
    val columns = if (listMode) 1 else fixed ?: capped
    val alignedColumns = if (columns == 1 && !isCompact) capped else columns
    val thumbnailWidthDp = if (isCompact) {
        168
    } else {
        (availableDp / alignedColumns - cardInsetDp * 2).toInt().coerceAtLeast(120)
    }
    val rowSpacingDp = when {
        columns > 1 -> if (dense) 8 else if (isLarge) 16 else 12
        isCompact && !listMode -> 12
        else -> 0
    }
    return TubeFeedGridPlan(
        columns = columns,
        isCompact = isCompact,
        dense = dense && !listMode,
        rowSpacingDp = rowSpacingDp,
        listThumbnailWidthDp = thumbnailWidthDp,
        partialRows = tubePartialRows(spansOwnRow, columns, includeLastRun),
        listMode = listMode,
    )
}

/**
 * The trailing items of each run between full-width rows whose row
 * the grid cannot fill; empty when there is only one column.
 */
internal fun tubePartialRows(
    spansOwnRow: List<Boolean>,
    columns: Int,
    includeLastRun: Boolean,
): Set<Int> {
    if (columns <= 1) return emptySet()
    val partial = mutableSetOf<Int>()
    var runStart = -1
    fun closeRun(endExclusive: Int) {
        if (runStart < 0) return
        val remainder = (endExclusive - runStart) % columns
        for (i in endExclusive - remainder until endExclusive) partial.add(i)
        runStart = -1
    }
    spansOwnRow.forEachIndexed { index, spans ->
        when {
            spans -> closeRun(index)
            runStart < 0 -> runStart = index
        }
    }
    if (includeLastRun) closeRun(spansOwnRow.size)
    return partial
}

/**
 * Rows for the watch page's related grid: full rows of [columns]
 * indices, then each trailing index a full row cannot hold on a row
 * of its own (those stand thumbnail-left, one grid column wide).
 */
internal fun tubeRelatedGridRows(count: Int, columns: Int): List<List<Int>> {
    if (count <= 0) return emptyList()
    val cols = columns.coerceAtLeast(1)
    val fullCount = count - count % cols
    return (0 until fullCount).chunked(cols) +
        (fullCount until count).map { listOf(it) }
}

/**
 * Whether the related list lays out as a grid: always on a medium
 * (non-compact) window, and on a phone once the Full Width card style
 * asks for more than one column. The Compact style never grids on a
 * phone; on a medium window it grids as one thumbnail-left column.
 */
internal fun tubeRelatedUsesGrid(
    isMediumWindow: Boolean,
    compactStyle: Boolean,
    columns: Int,
): Boolean = isMediumWindow || (!compactStyle && columns > 1)

/** The standing feed-columns choice, for callers that just need the plan. */
internal fun tubeFeedGridPlan(
    widthDp: Float,
    listMode: Boolean,
    spansOwnRow: List<Boolean>,
    includeLastRun: Boolean,
): TubeFeedGridPlan = tubeFeedGridPlan(
    widthDp = widthDp,
    columnsPreference = TubeSettingsStore.feedColumns,
    listMode = listMode,
    spansOwnRow = spansOwnRow,
    includeLastRun = includeLastRun,
)
