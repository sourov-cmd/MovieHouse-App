package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — HOME ROWS (owner, 2026-12-12 — Home polish round 2)
 * =============================================================================
 * How the Home feed's rows stand on screen. Flow's Home does not show a
 * Short as a full-width video row: the Shorts the feed carries stand
 * together in one horizontal shelf of portrait cards under a "Shorts"
 * heading, between the ordinary rows. Ours showed every Short as a
 * 16:9 row until this round, which is the biggest remaining shape
 * difference on the first Tube screen.
 *
 * Pure logic over the rows already loaded — no network, no Android —
 * so the grouping is checked by plain unit tests. The grouping runs
 * over the rows AFTER the chip, content and hide filters, so a hidden
 * or filtered Short never stands in the shelf, and hiding one card
 * drops it from the shelf at once through the same state.
 *
 * A run of two or more Shorts in a row becomes one shelf. A lone
 * Short stays an ordinary row: a one-card shelf under its own heading
 * would pretend at a shelf the feed did not send, and the topic/mix
 * views (search-door rows, where Shorts arrive one at a time between
 * videos) keep the shape they had.
 */
sealed interface TubeHomeRow {

    /** One ordinary feed row, standing as it always has. */
    data class Item(val item: TubeFeedItem) : TubeHomeRow

    /** A run of Shorts standing together as one horizontal shelf. */
    data class Shorts(val videos: List<TubeVideo>) : TubeHomeRow
}

object TubeHomeRows {

    /** The rows [items] stand as: consecutive Shorts grouped into shelves. */
    fun group(items: List<TubeFeedItem>): List<TubeHomeRow> {
        val rows = mutableListOf<TubeHomeRow>()
        var run = mutableListOf<TubeVideo>()
        fun flushRun() {
            when {
                run.size >= 2 -> rows += TubeHomeRow.Shorts(run.toList())
                run.size == 1 -> rows += TubeHomeRow.Item(TubeFeedItem.Video(run[0]))
            }
            run = mutableListOf()
        }
        for (item in items) {
            val video = (item as? TubeFeedItem.Video)?.video
            if (video != null && video.isShort) {
                run += video
            } else {
                flushRun()
                rows += TubeHomeRow.Item(item)
            }
        }
        flushRun()
        return rows
    }
}
