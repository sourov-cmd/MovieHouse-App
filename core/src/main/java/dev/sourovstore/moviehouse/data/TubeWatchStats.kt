package dev.sourovstore.moviehouse.data

import java.util.Calendar

/**
 * MH TUBE — RECAP AGGREGATION (owner, 2026-12-10 — queue step 5, seventeenth screen)
 * =============================================================================
 * What the viewer actually watched and listened to, folded into one
 * period's numbers — Flow's Recap does the same from its own watch
 * ledger (their RecapModels / RecapAggregates: periods, views, sessions,
 * activity per day, top channels / videos / artists / tracks). Design and
 * behaviour only — their code was not copied (GPL); this is written fresh
 * on our own ledger ([TubeWatchStatsStore]).
 *
 * Pure logic, no Android: the Recap screen calls [summarize] once per
 * period it shows and renders only the result. The ledger holds one row
 * per play session — a video played on the watch page, a song played on
 * a mini player — with the seconds actually played, so a video opened
 * and closed at once counts for nothing ([TubeWatchStatsStore] only
 * records a session of five seconds or more).
 *
 * Honest limits, stated here so the screen never pretends otherwise:
 * the ledger starts empty with this build — older history has no play
 * time in it, so it is not counted. A session's seconds are the time the
 * player spent playing; a seek forward still counts the seconds played,
 * not the position reached. Shorts are not in here yet: the reel never
 * opens a watch page, and recording every swipe would flood the ledger
 * (the same reason History leaves Shorts out).
 */
data class TubeWatchSession(
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val secondsWatched: Long,
    val startedAt: Long,
    val isSong: Boolean,
)

/** The span a recap covers: the last 7 days, this calendar month, or everything. */
enum class TubeRecapPeriod {
    WEEK, MONTH, ALL_TIME;

    fun contains(startedAt: Long, now: Long): Boolean = when (this) {
        ALL_TIME -> true
        WEEK -> startedAt >= now - 7L * 24 * 60 * 60 * 1000
        MONTH -> {
            val then = Calendar.getInstance().apply { timeInMillis = startedAt }
            val current = Calendar.getInstance().apply { timeInMillis = now }
            then.get(Calendar.YEAR) == current.get(Calendar.YEAR) &&
                then.get(Calendar.MONTH) == current.get(Calendar.MONTH)
        }
    }
}

/** One row of a ranked list: a video, a song, or a channel, by time watched. */
data class TubeRankedRow(
    val id: String,
    val title: String,
    val detail: String,
    val thumbnailUrl: String?,
    val secondsWatched: Long,
    val sessions: Int,
)

/** One period's recap: totals, ranked lists, and the busiest day. */
data class TubeRecapSummary(
    val sessions: Int,
    val distinctVideos: Int,
    val distinctSongs: Int,
    val totalSeconds: Long,
    val videoSeconds: Long,
    val songSeconds: Long,
    val topVideos: List<TubeRankedRow>,
    val topSongs: List<TubeRankedRow>,
    val topChannels: List<TubeRankedRow>,
    /** The busiest day's start (local midnight, epoch millis), null when nothing was watched. */
    val busiestDayStart: Long?,
    val busiestDaySeconds: Long,
)

object TubeWatchStats {
    const val TOP_COUNT = 5

    /** "42m", "1h 5m", "12h 30m" — under a minute reads as "less than a minute". */
    fun formatWatchTime(seconds: Long): String {
        val minutes = seconds / 60
        if (minutes < 1) return "less than a minute"
        val hours = minutes / 60
        val rest = minutes % 60
        return if (hours > 0) "${hours}h ${rest}m" else "${minutes}m"
    }

    /**
     * Folds [sessions] into one period's summary. A session counts once
     * per period it falls in; a video or song watched twice counts as two
     * sessions but one distinct item. Rows are ranked by seconds watched,
     * most first; ties keep the order the sessions arrived in.
     */
    fun summarize(
        sessions: List<TubeWatchSession>,
        period: TubeRecapPeriod,
        now: Long = System.currentTimeMillis(),
    ): TubeRecapSummary {
        val inPeriod = sessions.filter { period.contains(it.startedAt, now) }
        val videos = inPeriod.filterNot { it.isSong }
        val songs = inPeriod.filter { it.isSong }

        // One row per video, one per song: the title and poster of the
        // latest session, so a renamed video shows its newest name.
        fun ranked(items: List<TubeWatchSession>): List<TubeRankedRow> =
            items.groupBy { it.videoId }
                .map { (id, rows) ->
                    val latest = rows.maxBy { it.startedAt }
                    TubeRankedRow(
                        id = id,
                        title = latest.title.ifBlank { "Untitled video" },
                        detail = latest.channelName,
                        thumbnailUrl = latest.thumbnailUrl,
                        secondsWatched = rows.sumOf { it.secondsWatched },
                        sessions = rows.size,
                    )
                }
                .sortedByDescending { it.secondsWatched }
                .take(TOP_COUNT)

        // One row per channel (a song's channel is its artist): how many
        // distinct videos or songs it supplied, and the time they took.
        val topChannels = inPeriod.groupBy { it.channelName.ifBlank { "Unknown channel" } }
            .map { (name, rows) ->
                TubeRankedRow(
                    id = name,
                    title = name,
                    detail = "${rows.distinctBy { it.videoId }.size} videos",
                    thumbnailUrl = null,
                    secondsWatched = rows.sumOf { it.secondsWatched },
                    sessions = rows.size,
                )
            }
            .sortedByDescending { it.secondsWatched }
            .take(TOP_COUNT)

        // The busiest day: sessions folded onto their local day, most
        // seconds first. The day start is local midnight, so the screen
        // can print the date the viewer recognises.
        val byDay = inPeriod.groupBy { dayStart(it.startedAt) }
            .mapValues { (_, rows) -> rows.sumOf { it.secondsWatched } }
        val busiest = byDay.maxByOrNull { it.value }

        return TubeRecapSummary(
            sessions = inPeriod.size,
            distinctVideos = videos.distinctBy { it.videoId }.size,
            distinctSongs = songs.distinctBy { it.videoId }.size,
            totalSeconds = inPeriod.sumOf { it.secondsWatched },
            videoSeconds = videos.sumOf { it.secondsWatched },
            songSeconds = songs.sumOf { it.secondsWatched },
            topVideos = ranked(videos),
            topSongs = ranked(songs),
            topChannels = topChannels,
            busiestDayStart = busiest?.key,
            busiestDaySeconds = busiest?.value ?: 0L,
        )
    }

    /** Local midnight at the start of the day [epochMs] falls on. */
    internal fun dayStart(epochMs: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
