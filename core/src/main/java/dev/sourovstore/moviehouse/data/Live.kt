package dev.sourovstore.moviehouse.data

import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * LIVE SPORTS — the gateway's /v1/live answers (owner, 2026-11-18).
 * =====================================================================
 * The gateway follows the CricZ feed the way their own app does (their server
 * address rotates; the gateway polls it, decrypts the four feed files and
 * serves this clean shape). Nothing is stored on the phone: every answer is
 * the feed as it stood a couple of minutes ago at most, and a tap asks for
 * that event's own links file, so one match can never be handed another
 * match's channels.
 *
 * Times arrive as UTC epoch milliseconds (startUtc/endUtc), computed by the
 * gateway from the feed's date/time fields on the same basis their app uses,
 * so the countdowns here agree with theirs to the second. The phone only
 * renders them in the viewer's own timezone.
 */

/** Live TV joins this same hub when a source exists; until then the hub's TV tab shows its placeholder.
 *  (The Home badge alternates Sports/TV from the start — owner's call, 2026-11-18; release waits for TV.) */
const val LIVE_TV_AVAILABLE = false

@Serializable
data class LiveFeed(
    val generatedAt: Long = 0,
    /** A one-line service notice from the gateway ("" when there is none) — the in-app twin of the website's ticker. */
    val notice: String = "",
    /** Sport name -> icon image URL, the feed's own category icons. */
    val cats: Map<String, String> = emptyMap(),
    val events: List<LiveEvent> = emptyList(),
    val highlights: List<LiveEvent> = emptyList(),
)

@Serializable
data class LiveEvent(
    val category: String = "",
    val eventName: String = "",
    val eventLogo: String = "",
    val teamAName: String = "",
    val teamBName: String = "",
    val teamAFlag: String = "",
    val teamBFlag: String = "",
    val startUtc: Long = 0,
    val endUtc: Long = 0,
    /** "live" | "upcoming" | "finished", as the gateway computed it; the phone re-derives it as time passes. */
    val status: String = "upcoming",
    val priority: Int = 0,
    /** This event's own links file on the feed host; the only path its channels ever come from. */
    val links: String = "",
    val servers: List<LiveServerRef> = emptyList(),
    val isHot: Boolean = false,
) {
    val title: String
        get() = if (teamAName.isNotBlank() && teamBName.isNotBlank()) "$teamAName vs $teamBName"
        else eventName.ifBlank { category }

    /** Status at [now], not at the moment the gateway answered. */
    fun statusAt(now: Long): String = when {
        startUtc <= 0L -> status
        now < startUtc -> "upcoming"
        endUtc > 0L && now > endUtc -> "finished"
        else -> "live"
    }
}

/** One channel of an event as the feed names it — name and quality tag only; the URL comes from /v1/live/play. */
@Serializable
data class LiveServerRef(
    val name: String = "",
    val tag: String = "",
    val color: String = "",
)

@Serializable
data class LivePlay(
    val servers: List<LiveServer> = emptyList(),
)

/** One playable server of one event: a DASH (.mpd, usually ClearKey) or HLS (.m3u8) stream. */
@Serializable
data class LiveServer(
    val name: String = "",
    val tag: String = "",
    val color: String = "",
    val url: String = "",
    /** The User-Agent the stream's CDN demands, or blank for the player's own. */
    val ua: String = "",
    /** The Referer the stream's CDN demands (some channels refuse without it), or blank. */
    val referer: String = "",
    /**
     * A resolver recipe some channels carry instead of a direct link: a small JSON that
     * says where to ask for the real playback URL. Blank for an ordinary direct link.
     */
    val tokenApi: String = "",
    val scheme: Int = 0,
    /** ClearKey pair (hex), when the stream is encrypted with it. */
    val kid: String = "",
    val key: String = "",
) {
    val isDash: Boolean get() = url.contains(".mpd", ignoreCase = true) || hasClearKey
    val hasClearKey: Boolean get() = kid.isNotBlank() && key.isNotBlank()
}

/** "01:50:34" for an hour or more, "09:41" under it. */
fun liveClock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** The status line under a live card: elapsed while it runs, the countdown before, the start after. */
fun liveStatusLine(e: LiveEvent, now: Long): String = when (e.statusAt(now)) {
    "live" -> "Live · " + liveClock(now - e.startUtc)
    "upcoming" -> {
        val d = e.startUtc - now
        when {
            d >= 86_400_000L -> "Starts in ${d / 86_400_000L}d · " + liveStartText(e.startUtc)
            d > 0L -> "Starts in " + liveClock(d)
            else -> liveStartText(e.startUtc)
        }
    }
    else -> "Finished · " + liveStartText(e.startUtc)
}

/** "10:40 AM · Wed 19 Nov" in the viewer's own timezone — the feed's basis is UTC, the showing is local. */
fun liveStartText(startUtc: Long): String {
    if (startUtc <= 0L) return ""
    val f = SimpleDateFormat("h:mm a · EEE d MMM", Locale.US)
    f.timeZone = TimeZone.getDefault()
    return f.format(Date(startUtc))
}

/** "11:45 PM" in the viewer's own timezone — the centre line of an upcoming card. */
fun liveTimeText(startUtc: Long): String {
    if (startUtc <= 0L) return ""
    val f = SimpleDateFormat("h:mm a", Locale.US)
    f.timeZone = TimeZone.getDefault()
    return f.format(Date(startUtc))
}

/** "18/11/2026" in the viewer's own timezone, the way the source app shows it under the time. */
fun liveDateText(startUtc: Long): String {
    if (startUtc <= 0L) return ""
    val f = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    f.timeZone = TimeZone.getDefault()
    return f.format(Date(startUtc))
}

/** "Starts in 5 hours" — coarse on purpose, matching the source app; minutes under the hour, days past two. */
fun liveStartsInText(e: LiveEvent, now: Long): String {
    val d = e.startUtc - now
    return when {
        d <= 0L -> "Starting now"
        d >= 172_800_000L -> "Starts in ${d / 86_400_000L} days"
        d >= 3_600_000L -> {
            val h = d / 3_600_000L
            if (h == 1L) "Starts in 1 hour" else "Starts in $h hours"
        }
        d >= 60_000L -> {
            val m = d / 60_000L
            if (m == 1L) "Starts in 1 min" else "Starts in $m mins"
        }
        else -> "Starts in under a minute"
    }
}
