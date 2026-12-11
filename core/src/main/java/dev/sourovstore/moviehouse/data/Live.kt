package dev.sourovstore.moviehouse.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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

/** Live TV lives in this same hub (owner, 2026-11-19): the gateway's /v1/live/tv carries both sources. */
const val LIVE_TV_AVAILABLE = true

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

/* ============================ LIVE TV (2026-11-19) ============================
 * The gateway's /v1/live/tv answer: two channel sources behind one list. The
 * UI names them only Pro Server and VIP Server (owner's no-branding rule —
 * the sources' own names, logos and plan systems never appear in the app;
 * every channel plays open for everyone).
 *
 * PRO is refreshed live by the gateway from its source's own list; its stream
 * URLs are the channels' open origins, so a tap plays directly, CDN to phone.
 * VIP is a stored catalogue at the gateway (its host refuses server fetches).
 * Its direct channels carry their origin URL; its token channels carry a
 * {base, key} pair instead, and the phone mints the short-lived playback URL
 * at tap time, exactly the way that source's own page does (see the mint
 * branch of the live player's resolver).
 */

@Serializable
data class LiveTvFeed(
    val generatedAt: String = "",
    val pro: TvSource = TvSource(),
    val vip: TvSource = TvSource(),
)

@Serializable
data class TvSource(
    val cats: List<TvCat> = emptyList(),
    val channels: List<TvChannel> = emptyList(),
)

@Serializable
data class TvCat(
    val id: String = "",
    val name: String = "",
)

@Serializable
data class TvChannel(
    /** A number on one source, a string on the other — kept as an element, read through [sid]. */
    val id: JsonElement = JsonPrimitive(""),
    val num: Int? = null,
    val name: String = "",
    /** The owning category's id within its own source ("" when uncategorised). */
    val cat: String? = null,
    /** The channel's own logo (the broadcaster's, never the source's brand), when the list carries one. */
    val logo: String? = null,
    /** The source flags the channel down; it stays listed (owner: replacements come by his word). */
    val down: Boolean = false,
    /**
     * The source's premium-tier flag. Its own word for the tier NEVER appears
     * in this app (owner, 2026-11-23): where a label is shown it is the app's
     * own "VIP", and the flag changes nothing about playback — a channel that
     * plays in the source's app plays here, flagged or not.
     */
    val plus: Boolean = false,
    val servers: List<TvServer> = emptyList(),
    /**
     * Programme guide rows for this channel (see Epg.kt). Empty in today's
     * gateway answer — the guide says "no programme information" rather
     * than inventing names — and filled with no app change when a source
     * starts sending them.
     */
    val epg: List<TvProgramme> = emptyList(),
) {
    val sid: String get() = (id as? JsonPrimitive)?.contentOrNull ?: ""
}

@Serializable
data class TvServer(
    val label: String = "Server",
    val url: String = "",
    val down: Boolean = false,
    /** Set instead of [url] on token channels: where the phone asks for the real link at tap time. */
    val token: TvToken? = null,
)

@Serializable
data class TvToken(
    val base: String = "",
    val key: String = "",
)

/** The resolver recipe the live player understands for a token channel's tap-time mint. */
@Serializable
private data class TvMintRecipe(val mint: TvToken)

/**
 * This channel as the live player's own server list: direct servers keep their
 * URL; a token server hands the player a mint recipe, resolved at tap time.
 */
fun TvChannel.liveServers(): List<LiveServer> = servers.map { s ->
    val tok = s.token
    if (tok != null && tok.base.isNotBlank() && tok.key.isNotBlank()) {
        LiveServer(
            name = s.label,
            tag = if (s.down) "Down" else "",
            url = "",
            tokenApi = Json.encodeToString(TvMintRecipe.serializer(), TvMintRecipe(tok)),
        )
    } else {
        LiveServer(
            name = s.label,
            tag = if (s.down) "Down" else "",
            url = s.url,
        )
    }
}
