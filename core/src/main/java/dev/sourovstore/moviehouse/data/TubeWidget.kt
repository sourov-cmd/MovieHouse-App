package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — HOME-SCREEN WIDGETS, THE PURE RULES (night queue 1)
 * =============================================================================
 * Flow ships nine home-screen widgets (now playing, turntable, quick
 * actions, recognize, continue watching, on repeat, playlist, your week,
 * downloads — measured from their tree). MH Tube's set so far: quick
 * actions, continue watching (the local history), recognize, your week
 * (the local watch-time ledger), downloads (the local Tube shelf), on
 * repeat (the same ledger, folded by plays), now playing (the item
 * the background registration holds, with its controls), playlist
 * (one of the viewer's own local lists, chosen per widget when it is
 * placed), and turntable (that same registered item as a record, with
 * the one play/pause control).
 *
 * This file is only the decisions, kept pure so they are tested without a
 * launcher: which destination a widget tap asked for, whether a video id
 * carried by a tap is one we follow, which history rows the continue
 * widget shows, how the your-week widget folds the watch-time ledger,
 * which downloads the downloads widget shows and counts, which
 * videos and songs the on-repeat widget can honestly call repeated,
 * what the now-playing widget may show and do for the registered item,
 * which local list a playlist widget stands for, and how the turntable
 * record is labelled and sized for that item.
 * The drawing lives
 * in the app module's widget package, in
 * the same RemoteViews shape as the MovieHouse widget — no new widget
 * library, and the widget never touches the network.
 *
 * A widget tap arrives as an intent extra, and a stranger's launcher can
 * send that intent, so the parsing is deliberately strict (the MovieHouse
 * widget's own rule): an unknown destination is ignored, and a video id is
 * followed only when it is exactly the shape YouTube ids carry.
 */
enum class TubeWidgetDestination(val id: String) {
    HOME("tube_home"),
    SEARCH("tube_search"),
    SHORTS("tube_shorts"),
    MUSIC("tube_music"),
    SUBSCRIPTIONS("tube_subscriptions"),
    LIBRARY("tube_library"),
    RECOGNIZE("tube_recognize"),
    RECAP("tube_recap"),
}

/** A control the now-playing widget's buttons can ask for, by tap extra. */
enum class TubeNowPlayingAction(val id: String) {
    TOGGLE("toggle"),
    BACK_10("back_10"),
    FORWARD_10("forward_10"),
    NEXT("next"),
    PREVIOUS("previous"),
}

object TubeWidgetRules {

    /** Which MH Tube place a widget tap asked for, or null when it asked for none we serve. */
    fun destinationFor(extra: String?): TubeWidgetDestination? =
        TubeWidgetDestination.entries.firstOrNull { it.id == extra }

    /**
     * The video a continue-watching row asked for, or null. YouTube ids are
     * letters, digits, '-' and '_' (eleven characters today; a small band
     * either side so a future length does not break the widget, and nothing
     * outside that alphabet is ever followed).
     */
    fun videoIdFor(extra: String?): String? {
        val id = extra?.trim() ?: return null
        if (id.length !in 6..20) return null
        if (!id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        return id
    }

    /** A title hint from a tap, capped: it is only ever shown while the video loads. */
    fun titleFor(extra: String?): String = extra?.trim()?.take(200).orEmpty()

    /**
     * The rows the continue-watching widget shows: the newest history
     * entries, at most [max], a video never twice and never without an id
     * the tap could follow.
     */
    fun recentRows(history: List<TubeHistoryEntry>, max: Int = 3): List<TubeHistoryEntry> =
        history
            .filter { videoIdFor(it.videoId) != null }
            .distinctBy { it.videoId }
            .take(max.coerceAtLeast(0))

    /**
     * The your-week widget's fold of the watch-time ledger: the last seven
     * calendar days, today included, oldest first. The totals are folded
     * from exactly those days, so the seven day bars always add up to the
     * total the widget prints — the Recap screen's rolling seven-day
     * period can differ by the part of the eighth day it still holds, and
     * a widget whose bars did not sum to its headline would be lying.
     * A session dated after [now] (a clock moved backwards) is not counted:
     * it has not happened yet on this phone's clock.
     */
    fun weekSummary(
        sessions: List<TubeWatchSession>,
        now: Long = System.currentTimeMillis(),
    ): TubeWeekWidgetSummary {
        val today = TubeWatchStats.dayStart(now)
        val dayStarts = (6 downTo 0).map { back ->
            java.util.Calendar.getInstance().apply {
                timeInMillis = today
                add(java.util.Calendar.DAY_OF_YEAR, -back)
            }.timeInMillis
        }
        val inWeek = sessions.filter {
            it.startedAt <= now && TubeWatchStats.dayStart(it.startedAt) in dayStarts
        }
        val byDay = inWeek.groupBy { TubeWatchStats.dayStart(it.startedAt) }
            .mapValues { (_, rows) -> rows.sumOf { it.secondsWatched } }
        val busiest = byDay.values.maxOrNull() ?: 0L
        val topChannel = inWeek
            .groupBy { it.channelName.ifBlank { "Unknown channel" } }
            .mapValues { (_, rows) -> rows.sumOf { it.secondsWatched } }
            .maxByOrNull { it.value }
        return TubeWeekWidgetSummary(
            totalSeconds = inWeek.sumOf { it.secondsWatched },
            videoSeconds = inWeek.filterNot { it.isSong }.sumOf { it.secondsWatched },
            songSeconds = inWeek.filter { it.isSong }.sumOf { it.secondsWatched },
            sessions = inWeek.size,
            topChannelName = topChannel?.key,
            topChannelSeconds = topChannel?.value ?: 0L,
            days = dayStarts.map { start ->
                val seconds = byDay[start] ?: 0L
                TubeWeekWidgetDay(
                    dayStart = start,
                    seconds = seconds,
                    fraction = if (busiest > 0) seconds.toFloat() / busiest else 0f,
                )
            },
        )
    }
    /**
     * The rows the downloads widget shows: the newest downloads, at most
     * [max], one row per video (a second quality of the same video is the
     * same tap) and never a video id the tap could not follow. The input
     * stands newest first, as the Library shelf reads it.
     */
    fun downloadRows(
        downloads: List<TubeDownloadWidgetEntry>,
        max: Int = 3,
    ): List<TubeDownloadWidgetEntry> =
        downloads
            .filter { videoIdFor(it.videoId) != null }
            .distinctBy { it.videoId }
            .take(max.coerceAtLeast(0))

    /**
     * The downloads widget's headline numbers, folded from every download
     * on the shelf — not only the rows shown, so the headline never
     * understates what is saved. Videos and ready/active counts are per
     * video (two qualities are one video); the bytes are every file's,
     * because that is what the phone is holding.
     */
    fun downloadSummary(
        downloads: List<TubeDownloadWidgetEntry>,
    ): TubeDownloadsWidgetSummary {
        val valid = downloads.filter { videoIdFor(it.videoId) != null }
        return TubeDownloadsWidgetSummary(
            videos = valid.map { it.videoId }.distinct().size,
            ready = valid.filter { it.completed }.map { it.videoId }.distinct().size,
            active = valid.filter { it.active }.map { it.videoId }.distinct().size,
            bytesDownloaded = valid.sumOf { it.bytesDownloaded.coerceAtLeast(0L) },
        )
    }

    /**
     * The rows the on-repeat widget shows: videos and songs the ledger
     * holds at least twice — one play is not a repeat, and the widget
     * never pads itself with things played once. Ranked by plays, then
     * by time, then by the latest play, so the thing reached for most
     * stands first; the title, channel and song flag come from the
     * latest session, so a renamed video shows its newest name. A
     * session dated after [now] (a clock moved backwards) is not
     * counted, as in [weekSummary], and neither is an id the tap could
     * not follow.
     */
    fun onRepeatRows(
        sessions: List<TubeWatchSession>,
        max: Int = 3,
        now: Long = System.currentTimeMillis(),
    ): List<TubeOnRepeatEntry> =
        sessions
            .filter { it.startedAt <= now && videoIdFor(it.videoId) != null }
            .groupBy { it.videoId }
            .mapNotNull { (id, rows) ->
                if (rows.size < 2) return@mapNotNull null
                val latest = rows.maxBy { it.startedAt }
                TubeOnRepeatEntry(
                    videoId = id,
                    title = latest.title.ifBlank { "Untitled video" },
                    channelName = latest.channelName,
                    plays = rows.size,
                    secondsWatched = rows.sumOf { it.secondsWatched.coerceAtLeast(0L) },
                    lastPlayedAt = latest.startedAt,
                    isSong = latest.isSong,
                )
            }
            .sortedWith(
                compareByDescending<TubeOnRepeatEntry> { it.plays }
                    .thenByDescending { it.secondsWatched }
                    .thenByDescending { it.lastPlayedAt },
            )
            .take(max.coerceAtLeast(0))

    /** Which now-playing control a widget tap asked for, or null. */
    fun nowPlayingActionFor(extra: String?): TubeNowPlayingAction? =
        TubeNowPlayingAction.entries.firstOrNull { it.id == extra }

    /**
     * What the now-playing widget shows for the registered item, or null
     * when there is nothing it may honestly name (no item, or an id no
     * tap could follow). [wantsToPlay] is the player's own intent, so a
     * buffering start already reads as playing and offers Pause; an ended
     * item reads Finished and offers Play again, whatever intent it kept.
     * [canResume] is the viewer's Background play switch: with it off the
     * widget must not start sound from the home screen behind that
     * switch, so its play/next/previous taps open the app instead (the
     * drawing decides the tap; this rule carries the fact). Pausing and
     * seeking never need it.
     */
    fun nowPlayingState(
        videoId: String,
        title: String,
        channelName: String,
        isMusic: Boolean,
        isShort: Boolean,
        wantsToPlay: Boolean,
        ended: Boolean,
        hasNext: Boolean,
        hasPrevious: Boolean,
        backgroundPlay: Boolean,
    ): TubeNowPlayingWidgetState? {
        if (videoIdFor(videoId) == null) return null
        val playing = wantsToPlay && !ended
        return TubeNowPlayingWidgetState(
            videoId = videoId,
            title = title.ifBlank { "MH Tube" },
            channelName = channelName,
            kindLabel = when {
                isMusic -> "Song"
                isShort -> "Short"
                else -> "Video"
            },
            stateLabel = when {
                ended -> "Finished"
                playing -> "Playing"
                else -> "Paused"
            },
            showPause = playing,
            hasNext = hasNext,
            hasPrevious = hasPrevious,
            canResume = backgroundPlay,
        )
    }

    /**
     * What the turntable widget shows for the registered item, or null
     * when there is nothing it may honestly name. The record is drawn
     * on the phone from this state alone — the poster is a URL and the
     * widget never touches the network, so no artwork is fetched or
     * faked: the label carries the title's first letter or digit (the
     * channel's, then "M", when the title has none) and a colour picked
     * steadily from the video id, so the same item always wears the
     * same record. A playing record stands full size; paused or
     * finished it stands smaller, the one motion a still RemoteViews
     * drawing can honestly show — it does not spin.
     */
    fun turntableState(
        videoId: String,
        title: String,
        channelName: String,
        isMusic: Boolean,
        isShort: Boolean,
        wantsToPlay: Boolean,
        ended: Boolean,
        backgroundPlay: Boolean,
    ): TubeTurntableWidgetState? {
        val now = nowPlayingState(
            videoId = videoId, title = title, channelName = channelName,
            isMusic = isMusic, isShort = isShort, wantsToPlay = wantsToPlay,
            ended = ended, hasNext = false, hasPrevious = false,
            backgroundPlay = backgroundPlay,
        ) ?: return null
        val initial = (title + channelName)
            .firstOrNull { it.isLetterOrDigit() }
            ?.uppercaseChar()?.toString() ?: "M"
        return TubeTurntableWidgetState(
            nowPlaying = now,
            labelInitial = initial,
            labelColourIndex = videoId.sumOf { it.code } % 4,
            discScalePermille = if (now.showPause) 1000 else 840,
        )
    }

    /**
     * The local playlist a tap (or a widget's saved choice) named, or
     * null. Our own lists carry ids of the shape [TubePlaylistStore]
     * mints ("lp_" plus base-36 parts); nothing outside that shape is
     * ever followed, so a stranger's intent cannot name a list.
     */
    fun playlistIdFor(extra: String?): String? {
        val id = extra?.trim() ?: return null
        if (id.length !in 4..80 || !id.startsWith("lp_")) return null
        if (!id.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        return id
    }

    /**
     * Which local list a playlist widget stands for. No saved choice
     * (the viewer picked "always the newest", or never chose) stands
     * for the newest list, first in [playlists] as the store reads it.
     * A saved choice whose list has since been deleted stands for
     * nothing — the widget says so plainly instead of silently showing
     * a different list under the place the viewer chose.
     */
    fun playlistForWidget(
        playlists: List<TubeLocalPlaylist>,
        chosenId: String?,
    ): TubeLocalPlaylist? {
        val chosen = chosenId?.trim().orEmpty()
        if (chosen.isEmpty()) return playlists.firstOrNull()
        return playlists.firstOrNull { it.playlistId == chosen }
    }

    /**
     * The rows the playlist widget shows: the list's first videos, in
     * the order they were added (the detail screen's order), at most
     * [max], a video never twice and never without an id the tap
     * could follow.
     */
    fun playlistRows(
        items: List<TubeLocalPlaylistItem>,
        max: Int = 3,
    ): List<TubeLocalPlaylistItem> =
        items
            .filter { videoIdFor(it.videoId) != null }
            .distinctBy { it.videoId }
            .take(max.coerceAtLeast(0))

    /**
     * Whether a now-playing control may act on the player where it
     * stands. A control that would start sound (play from paused or
     * finished, next/previous from paused) needs the Background play
     * switch; pausing, seeking, and walking a queue that is already
     * playing do not.
     */
    fun nowPlayingControlAllowed(
        action: TubeNowPlayingAction,
        wantsToPlay: Boolean,
        ended: Boolean,
        backgroundPlay: Boolean,
    ): Boolean {
        if (backgroundPlay) return true
        val playing = wantsToPlay && !ended
        return when (action) {
            TubeNowPlayingAction.BACK_10,
            TubeNowPlayingAction.FORWARD_10 -> true
            TubeNowPlayingAction.TOGGLE -> playing
            TubeNowPlayingAction.NEXT,
            TubeNowPlayingAction.PREVIOUS -> playing
        }
    }
}

/** One day of the your-week widget: its local midnight, its seconds, its bar height. */
data class TubeWeekWidgetDay(
    val dayStart: Long,
    val seconds: Long,
    /** This day against the week's busiest day, 0f..1f — the bar the widget draws. */
    val fraction: Float,
)

/** The your-week widget's numbers: seven calendar days folded from the ledger. */
data class TubeWeekWidgetSummary(
    val totalSeconds: Long,
    val videoSeconds: Long,
    val songSeconds: Long,
    val sessions: Int,
    val topChannelName: String?,
    val topChannelSeconds: Long,
    val days: List<TubeWeekWidgetDay>,
)

/**
 * One Tube download as the downloads widget needs it: the app module folds
 * the engine's own download into this shape (its state line already worded
 * by the shelf), so these rules stay free of the download engine.
 */
data class TubeDownloadWidgetEntry(
    val videoId: String,
    val title: String,
    val channelName: String,
    /** The shelf's own line: quality, state, size, days left. */
    val stateText: String,
    val bytesDownloaded: Long,
    val completed: Boolean,
    /** Downloading or waiting to download right now. */
    val active: Boolean,
)

/** The downloads widget's headline: videos saved, ready, moving, and bytes held. */
data class TubeDownloadsWidgetSummary(
    val videos: Int,
    val ready: Int,
    val active: Int,
    val bytesDownloaded: Long,
)

/** One repeated video or song as the on-repeat widget shows it. */
data class TubeOnRepeatEntry(
    val videoId: String,
    val title: String,
    val channelName: String,
    /** Play sessions the ledger holds for it — always at least two. */
    val plays: Int,
    val secondsWatched: Long,
    val lastPlayedAt: Long,
    val isSong: Boolean,
)

/**
 * The registered item as the turntable widget draws it: the now-playing
 * facts, the record label's letter and steady colour, and the disc's
 * size (full while playing, smaller paused or finished).
 */
data class TubeTurntableWidgetState(
    val nowPlaying: TubeNowPlayingWidgetState,
    val labelInitial: String,
    /** 0..3, steady for one video id — the drawing picks the colour. */
    val labelColourIndex: Int,
    /** 1000 playing, 840 paused or finished. */
    val discScalePermille: Int,
)

/** The registered item as the now-playing widget shows and controls it. */
data class TubeNowPlayingWidgetState(
    val videoId: String,
    val title: String,
    val channelName: String,
    /** "Song", "Short" or "Video". */
    val kindLabel: String,
    /** "Playing", "Paused" or "Finished". */
    val stateLabel: String,
    /** The middle button offers Pause (true) or Play (false). */
    val showPause: Boolean,
    /** A song queue handed over somewhere to walk to. */
    val hasNext: Boolean,
    val hasPrevious: Boolean,
    /** The Background play switch lets the widget start sound itself. */
    val canResume: Boolean,
)
