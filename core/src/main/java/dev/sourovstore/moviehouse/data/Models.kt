package dev.sourovstore.moviehouse.data

import kotlinx.serialization.Serializable

@Serializable
data class Card(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val year: String? = null,
    val poster: String? = null,
    val posterHi: String? = null,
    val backdrop: String? = null,
    /** Real TMDB score out of 10. Null when nobody has voted. Never a made-up figure. */
    val score: Double? = null,
    val votes: Int? = null,
    val adult: Boolean = false,
    /**
     * TMDB's own age certificate for this title, resolved by the gateway for the viewer's
     * country. Null means TMDB publishes none, and null must never be drawn as a badge:
     * an invented rating is worse than no rating.
     */
    val cert: String? = null,
    /** True when that certificate is an adult one. `adult` alone only ever meant pornography. */
    val mature: Boolean = false,
    val overview: String? = null,
    /**
     * Set only on cards that came from MovieBox's own catalogue rather than TMDB.
     * TMDB has no entry for these, so `id` is a local placeholder and must never be
     * sent to /v1/title — [mbId] and [mbPath] are what identify the title upstream.
     */
    val source: String? = null,
    val mbId: String? = null,
    /**
     * Their own poster ribbon text ("Hindi", "Bengali") — the language mark MovieBox
     * paints on a dubbed edition's poster. Carried verbatim, never composed: a blank
     * arrives as null and draws nothing.
     */
    val corner: String? = null,
    val mbPath: String? = null,
    /**
     * True when nobody we trust has published an age rating for this title. Only MovieBox
     * catalogue rows can be unrated: TMDB titles come with the gateway's resolved
     * certificate. Family Mode treats an unrated MovieBox title as one to keep back, because
     * MovieBox itself files some pornographic titles under ordinary genres with `restrictKid`
     * clear (measured 2026-09-12), so "not marked adult" is not evidence of being safe.
     */
    val unrated: Boolean = false,
    /** Genre and country MovieBox publishes for its own catalogue rows. */
    val mbGenres: List<String> = emptyList(),
    /**
     * True when the origin library lists this title but holds no file for it yet — what
     * their own app marks "Coming Soon". Such a card says so and does not pretend it will
     * play (the owner's point, 2026-09-15: a viewer who taps something that cannot play may
     * simply leave). Always false for our own titles, which are only listed when playable.
     */
    val comingSoon: Boolean = false,
    val mbCountry: String? = null,
    /**
     * The language code the origin publishes for this row (see MbRegion.language), when it
     * publishes one. Used to put shorts a viewer can actually follow first; never drawn as
     * a badge, because their poster ribbon ([corner]) is the mark they publish for that.
     */
    val mbLang: String? = null,
    /**
     * How long the origin says this row runs, in seconds. 0 when they publish nothing.
     *
     * Carried for the music section, where a running time is part of what a row IS — a
     * three-minute song and a ninety-minute audio jukebox look identical otherwise, and
     * their own music rows publish it (measured 2026-09-16: 164 s for a single, 6,096 s
     * for a jukebox). Never invented, never rounded up from a guess.
     */
    val durationSeconds: Int = 0,
    /**
     * The origin's own 5x5 BlurHash of this poster (`cover.thumbnail`), when it published
     * one. Drawn instantly while the poster downloads — see ui.common.BlurHash. Null for
     * our own TMDB cards, which simply have no such field, and null draws nothing.
     */
    val blur: String? = null,
    /**
     * A MovieHouse Library title's other name, from the source's own headline (2026-10-12): the post
     * "Nilar Baba - Deiva Thirumagal" is shown as Nilar Baba with aka Deiva Thirumagal, the name MovieBox
     * lists it under. Search finds it by either name and [dev.sourovstore.moviehouse.search.LibMerge]
     * matches either against MovieBox. Null for every other card.
     */
    val aka: String? = null,
)

/** True when this card exists only in MovieBox's library, so TMDB routes do not apply. */
val Card.isMovieBox: Boolean get() = source == "moviebox" && !mbId.isNullOrBlank()

@Serializable
data class Row(
    val id: String,
    val title: String,
    val numbered: Boolean = false,
    val items: List<Card> = emptyList(),
    val page: Int = 1,
    /** True while the gateway believes swiping further would turn up more of this row. */
    val hasMore: Boolean = false,
    val nextPage: Int? = null,
)

@Serializable
data class RowRef(val id: String, val title: String, val numbered: Boolean = false)

@Serializable
data class HomeFeed(
    val hero: List<Card> = emptyList(),
    val rows: List<Row> = emptyList(),
    val more: List<RowRef> = emptyList(),
)

@Serializable
data class SearchResponse(
    val query: String = "",
    val corrected: String? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val results: List<Card> = emptyList(),
)

@Serializable
data class BrowseResponse(
    val type: String = "movie",
    val page: Int = 1,
    val totalPages: Int = 1,
    val items: List<Card> = emptyList(),
)

@Serializable
data class Genre(val id: Int, val name: String)

@Serializable
data class GenreList(val movie: List<Genre> = emptyList(), val tv: List<Genre> = emptyList())

@Serializable
data class PlanFeatures(
    val streamQuality: String = "max",
    val downloadQuality: String = "480p",
    val ads: Boolean = true,
    val background: Boolean = false,
    val pip: Boolean = false,
    val devices: Int = 1,
)

@Serializable
data class AppConfig(
    val minAppVersion: Int = 1,
    val forceUpdate: Boolean = false,
    val resolverHosts: List<String> = emptyList(),
    val announcement: String? = null,
)

@Serializable
data class Named(val name: String = "", val logo: String? = null)

@Serializable
data class CastMember(
    val name: String = "",
    val character: String = "",
    val episodes: Int? = null,
    val photo: String? = null,
)

@Serializable
data class CrewGroup(val job: String = "", val names: List<String> = emptyList())

@Serializable
data class SeasonRef(
    val number: Int = 1,
    val name: String = "",
    val episodes: Int = 0,
    val air: String? = null,
    val poster: String? = null,
)

@Serializable
data class Collection(val id: Int = 0, val name: String = "")

@Serializable
data class VideoRef(val name: String = "", val type: String = "", val key: String = "")

@Serializable
data class TitleDetail(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val originalTitle: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    val year: String? = null,
    val releaseDate: String? = null,
    val lastAirDate: String? = null,
    val runtime: Int? = null,
    val score: Double? = null,
    val votes: Int? = null,
    val popularity: Int? = null,
    val certification: String? = null,
    val mature: Boolean = false,
    val adult: Boolean = false,
    val status: String? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val companies: List<Named> = emptyList(),
    val networks: List<String> = emptyList(),
    val budget: Long? = null,
    val revenue: Long? = null,
    val keywords: List<String> = emptyList(),
    val collection: Collection? = null,
    val imdbId: String? = null,
    val homepage: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val trailer: String? = null,
    val videos: List<VideoRef> = emptyList(),
    val watchOn: List<String> = emptyList(),
    val seasons: List<SeasonRef> = emptyList(),
    val numberOfSeasons: Int? = null,
    val numberOfEpisodes: Int? = null,
    val cast: List<CastMember> = emptyList(),
    val crew: List<CrewGroup> = emptyList(),
    val recommendations: List<Card> = emptyList(),
    val similar: List<Card> = emptyList(),
)

@Serializable
data class Episode(
    val number: Int = 1,
    val name: String = "",
    val overview: String? = null,
    val air: String? = null,
    val runtime: Int? = null,
    val still: String? = null,
    val score: Double? = null,
)

@Serializable
data class SeasonDetail(
    val season: Int = 1,
    val name: String = "",
    val overview: String? = null,
    val episodes: List<Episode> = emptyList(),
)

@Serializable
data class PlaySource(
    val id: String = "",
    val provider: String = "",
    val label: String = "",
    val quality: String = "Auto",
    val type: String = "hls",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val mirrors: List<String> = emptyList(),
    val verified: Boolean = false,
    val latencyMs: Int? = null,
    /** Null when it was never contacted, true when the CDN really answered. */
    val ok: Boolean? = null,
    val ttfbMs: Int? = null,
    /** What the gateway measured the bytes to be, so the player never has to guess. */
    val mime: String? = null,
    val codec: String? = null,
    /** How deep the check went: segment and media mean real video bytes arrived. */
    val depth: String? = null,
    /** The picture the gateway measured, from the representation a player would choose. */
    val height: Int? = null,
    /** Throughput over a real media segment, in KB/s. A server can answer in 60 ms and
     *  then deliver at 100 KB/s, which is a stall a minute into the film. */
    val kbps: Int? = null,
    /** Which route worked: the CDN directly, a mirror, the proxy, or a hop inside it. */
    val via: String? = null,
    /** Why the check ended the way it did: media, forbidden, rate-limited, timeout,
     *  truncated-upstream, and so on. Shown to nobody, used for failover and reporting. */
    val reason: String? = null,
    /** One line the viewer can read in the server sheet, in place of a bare number. */
    val why: String? = null,
    /**
     * The gateway could not judge this one from Cloudflare's datacentre, which is not the
     * same thing as it not working. Measured 2026-08-22 across 240 live sources: 79 of the
     * ones the edge recorded as dead served real video from an ordinary network, including
     * 31 of 35 aoneroom DASH links the edge saw as HTTP 429. These are live candidates and
     * the player must try them, not bury them.
     */
    val edgeBlind: Boolean = false,
    /** Upstream handed out something that is not a URL at all: nothing to fail over to. */
    val skipped: String? = null,
    /** Set by the gateway on FebBox 4K sources. A 4K stream is heavier than 1080p and needs
     *  a longer buffer window before the player gives up on it and drops to a lower rung. */
    val uhd: Boolean = false,
    /** A 4K REMUX/disc master (80-100+ Mbps). Still offered on every network, but it needs
     *  the most patience of all, so the player waits longest before moving on. */
    val remux: Boolean = false,
    /** Set by the gateway when the audio track is one many handsets cannot decode in
     *  hardware (E-AC3/DTS/TrueHD/Atmos/FLAC/PCM), proven live with ffprobe on the FebBox
     *  4K family. The player enables decoder fallback for it and, if no decoder exists at
     *  all, fails over quickly to a playable copy instead of buffering forever. */
    val hardAudio: Boolean = false,
    /** File size in bytes when the gateway knew it (FebBox). 0 when unknown. */
    val bytes: Long = 0,
    /**
     * Where the film itself begins, in ms, when the uploader put something of its own in front of it:
     * some Library files open with a spoken "This video downloaded from <site>" over their first
     * 3-4 seconds (measured 2026-10-10: 3 of 15 files, always 0.1-4.2 s). 0 = start at the start.
     * Only ever used for a fresh start; a resume position always wins.
     */
    val startMs: Long = 0,
    /**
     * How long origin says THIS file runs, in seconds. 0 when unpublished.
     *
     * Kept because origin sometimes holds a one-minute preview where an episode belongs
     * (Aadhi Gharwali se1 ep4: 60 s against ~29-minute siblings, measured 2026-09-17) and
     * the honest thing is to be able to say so rather than to present it as the episode.
     */
    val seconds: Int = 0,
    /**
     * This source came from the origin library rather than from one of the sites that
     * re-publish it.
     *
     * Our older providers are themselves re-publishers of the same library — cinemaos
     * unwraps to the very CDN the origin serves from — so going to the origin is one hop
     * instead of three. Measured 2026-09-13/14: the origin answers play-info in about
     * 100 ms where a cold gateway resolve takes 12 to 24 seconds, and of twenty episodes
     * resolved through the gateway six had no working server at all while the origin had
     * a 1080p copy of every one of them.
     *
     * The viewer never sees where it came from — the name of that library appears nowhere
     * in the app, which is the owner's standing rule. What they see is the label the
     * server sheet gives it (see [vipLabel]).
     */
    val origin: Boolean = false,
    /**
     * Every picture size this one copy can deliver, when the copy itself says so.
     *
     * An origin DASH folder publishes its whole ladder in one field (`resolutions`
     * "1080,720,480"), and until now only the first number survived — which is why the
     * Quality sheet of a title MovieBox lists as 480P/720P/1080P could offer no 720P at
     * all (owner, 2026-09-26). Empty for anything that publishes a single size.
     */
    val rungs: List<Int> = emptyList(),
) {

    /**
     * WHICH LANGUAGE EDITION THIS COPY IS (owner, 2026-09-26)
     * -------------------------------------------------------------------------------
     * *“যেই অডিও দেখায় সেই অনুযায়ী অডিও না চলে অন্য ভাষায় চলা”*.
     *
     * Measured on his own title the same day: `Don't Be Shy [Hindi]` was asked for, the
     * Hindi copy would not start on this device, and failover walked straight out of the
     * Hindi edition into `Server 8 · English dub` — which then played, in English, under a
     * page still reading “Hindi dub”. The server list holds every language edition of the
     * film side by side, so "the next server" is very often another language.
     *
     * An origin copy belongs to the subject it was resolved from; that subject IS the
     * edition. Anything else falls back to the label it was published under.
     */
    val editionKey: String get() =
        if (id.startsWith("moviebox:") || id.startsWith("moviebox-mb:"))
            id.split(":").getOrNull(1).orEmpty()
        else label.trim().lowercase()
    /**
     * The word the server sheet puts on an origin server, and the only marker of it the
     * viewer ever sees.
     *
     * Text, never a symbol: the app draws no emoji anywhere — the player's own skip and
     * speed arrows are drawn shapes for the same reason — and a badge made of one would
     * be the only emoji in the product. "VIP" is what the owner chose on 2026-09-14. It
     * describes the server, not a purchase: should a paid tier ever exist it must be
     * given a different name, or a viewer will read this free badge as something they
     * are being charged for.
     */
    val vipLabel: String? get() = if (origin) "VIP" else null

    /**
     * WHAT MAKES TWO ROWS THE SAME COPY (owner, 2026-09-27)
     * -------------------------------------------------------------------------------
     * *“ভুল করে ডুপ্লিকেটও থাকতে পারে”* — and his Servers sheet really did hold
     * `Server 2 · VIP · 1080p · MP4` twice and `Server 3 · VIP · 480p · MP4` twice, while
     * the DASH row above them appeared once. Measured on the lab handset, 2026-09-27:
     *
     *   the watch page resolves the title (Server 1…15) and hands its list to the full
     *   screen; the full screen resolves it AGAIN with the same `startIndex`, and the two
     *   lists were merged with `distinctBy { url }`. A DASH folder's url is fixed, so it
     *   collapsed into one row — but every progressive file is handed out **freshly
     *   signed**, so the same file came back with a different query string and survived
     *   the merge as a second row with the same name.
     *
     * The url is therefore not the copy. The id is: it is built from the subject, the
     * season, the episode and the file's own resourceId, none of which are re-signed. For
     * anything not from the library the path without its query is the nearest equivalent.
     */
    val copyKey: String get() = when {
        id.startsWith("moviebox:") || id.startsWith("moviebox-mb:") -> id
        id.isNotBlank() -> id
        else -> url.substringBefore('?')
    }

    /** Proven all the way down to real video bytes, not merely answered. */
    val proven: Boolean get() = ok == true && (depth == "segment" || depth == "media")

    /** Worth trying: anything except a link the gateway could not even parse. */
    val usable: Boolean get() = skipped == null

    /** Upstream handed out a link that cannot work, so there is nothing to fail over to. */
    val brokenUpstream: Boolean get() = skipped != null

    /** True when this is a 4K source, judged from the gateway flag or a 2160p label. A 4K
     *  source earns a longer stall window so it is never dropped to 1080p prematurely. */
    val is4k: Boolean get() = uhd || remux || quality.contains("2160") || quality.contains("4K", true)

    /** Seconds of continuous buffering to tolerate before failing over. Ordinary sources
     *  keep the original 9 s exactly; only 4K widens, most of all for a REMUX. A 4K whose
     *  audio the device may not decode is capped shorter: if it is going to stall on a
     *  missing decoder it will do so immediately, so waiting the full 25 s only makes the
     *  viewer stare at a spinner before failover reaches a copy that plays. */
    val stallGraceSec: Int get() = when {
        remux -> 30
        is4k && hardAudio -> 14
        is4k -> 25
        /*
         * A DASH copy is given longer than a single file, because it legitimately needs
         * longer: the manifest, then an initialisation segment per track, then the first
         * media segments — and when the viewer is resuming an hour and a half in, all of
         * that happens after a seek. Measured on 2026-09-26, the origin's 1080p HEVC DASH
         * of `Don't Be Shy [Hindi]` was still filling its buffer at nine seconds and the
         * watchdog dropped it; what the viewer saw was “the DASH ones do not play”
         * (owner, same day). Fourteen seconds is enough for that start and still short
         * enough that a genuinely dead server is left behind quickly.
         */
        type == "dash" -> 14
        else -> 9
    }

    /**
     * THE PICTURE SIZE THIS COPY REALLY IS, WHOEVER FAILED TO WRITE IT DOWN
     * -------------------------------------------------------------------------------
     * THE OWNER, 2026-09-28: *“ধরেন DASH 1080p→MP4 1080p বা MP4 1080p→ DASH 1080p তারপর
     * DASH 720p→ MP4 720p … এরকম করে ক্রমেই কাজ করে নাকি শুধু 1080p এর ক্ষেত্রেই কাজ করে”*.
     *
     * The rule itself is rung-for-rung at every rung ([failoverTarget]), but it could not
     * fire at ANY rung for a progressive copy, because the copy had no rung to match.
     * Measured on the live gateway, 2026-09-28, 30 titles / 413 sources
     * (`/work/temp/survey_gateway.py`):
     *
     *   mp4  311 sources — `height` set on **0** of them, `quality` set on **311**
     *   dash 102 sources — `height` set on 102
     *   hls  486 sources — `height` set on 51, derivable on a further 208
     *
     * So the number was there all along, in `quality` ("1080p") and in the signed path
     * (`…_0_0_1080_h265_533/…`), and only the field the player reads was empty. Every
     * consequence he reported follows from that one hole: the Quality sheet could not
     * offer an MP4 rung at all (`(s.height ?: 0) > 0` drops them), `rungDistance` ranked
     * every MP4 last at 10_000, and his DASH-MP4 rule quietly matched nothing.
     *
     * This reads the rung the copy itself published, and it is used only when the gateway
     * left the field empty — a measured height always wins over a printed one.
     */
    val knownHeight: Int? get() = height ?: rungFromText(quality) ?: rungFromText(label)
        ?: rungFromPath(url) ?: rungFromWord(quality)
}

/**
 * The rung behind a word instead of a number — "FHD", "HD", "SD".
 *
 * MEASURED 2026-09-28, 700 HLS copies over 68 play sheets: 467 of them say `quality: "FHD"`
 * and 149 say `"Auto"`, so a rule that only reads digits leaves two thirds of the adaptive
 * copies with no size at all — and a copy with no size is ranked last by [rungDistance] and
 * can never answer *“DASH এর 1080P না চললে MP4 এর 1080p”*.
 *
 * "Auto" is deliberately left unknown: that one really is a ladder, and pinning a single
 * rung on it would be a guess. These three are not guesses — they are the catalogue's own
 * names for 1080, 720 and 480.
 */
fun rungFromWord(s: String?): Int? {
    if (s.isNullOrBlank()) return null
    val t = s.lowercase()
    if ("auto" in t) return null
    return when {
        "fhd" in t || "full hd" in t -> 1080
        "uhd" in t -> 2160
        "hd" in t -> 720
        "sd" in t -> 480
        else -> null
    }
}

/** The published rungs, largest first, so "1080" is never read out of "10802". */
private val RUNG_WORDS = intArrayOf(4320, 2160, 1440, 1080, 720, 576, 540, 480, 360, 240, 144)

/**
 * The rung named in a piece of text ("1080p", "1080P", "Full HD 1080"), or null.
 *
 * Bounded by non-digits on both sides so a bitrate, a file size or an id cannot be read as
 * a picture size, and 4K/2K are accepted as the words the catalogues actually use.
 */
fun rungFromText(s: String?): Int? {
    if (s.isNullOrBlank()) return null
    val t = s.lowercase()
    if ("2160" !in t && ("4k" in t || "uhd" in t)) return 2160
    for (r in RUNG_WORDS) {
        val at = t.indexOf(r.toString())
        if (at < 0) continue
        val before = t.getOrNull(at - 1)
        val after = t.getOrNull(at + r.toString().length)
        if (before?.isDigit() == true || after?.isDigit() == true) continue
        return r
    }
    return null
}

/**
 * The rung a signed origin path carries, or null.
 *
 * The library names its folders `{subject}_{se}_{ep}_{height}_{codec}_{n}` — measured
 * 2026-09-28 on 148 of the 435 HLS sources in the survey, which is the only place their
 * rung is written down at all. The query string is dropped first: a signature is full of
 * digits and none of them are picture sizes.
 */
fun rungFromPath(url: String?): Int? {
    if (url.isNullOrBlank()) return null
    val path = url.substringBefore('?').substringAfterLast('/')
        .ifBlank { url.substringBefore('?') }
    val parts = url.substringBefore('?').split('/', '_', '-', '.')
    for (p in parts.asReversed()) {
        val n = p.toIntOrNull() ?: continue
        if (n in RUNG_WORDS) return n
    }
    return rungFromText(path)
}

/**
 * Every copy in this answer with the rung it published, filled in.
 *
 * Applied where the gateway's answer is decoded, so that one hole is closed before any
 * ranking, menu or failover decision is made from it — there is no second place that has
 * to remember to do it.
 */
fun List<PlaySource>.withKnownRungs(): List<PlaySource> = map { s ->
    val h = s.knownHeight
    if (h == null || h == s.height) s else s.copy(height = h)
}

@Serializable
data class PlayResponse(
    val type: String = "movie",
    val id: Int = 0,
    val season: Int? = null,
    val episode: Int? = null,
    val title: String = "",
    val year: String? = null,
    val certification: String? = null,
    /** Decided by the board that issued the certificate, never by matching text here. */
    val mature: Boolean = false,
    val count: Int = 0,
    val working: Int = 0,
    /** Servers Cloudflare's datacentre was refused by or could not open, which is not the
     *  same as servers that do not work: 79 of 240 surveyed played perfectly when replayed
     *  from an ordinary network. The phone treats these as live candidates. */
    val maybe: Int = 0,
    /** Links upstream handed us broken; kept in the count so the sheet matches failover. */
    val skipped: Int = 0,
    val sources: List<PlaySource> = emptyList(),
    /** A few URLs on different hosts for the device to settle between for itself. The
     *  gateway measures from Cloudflare's datacentre, and these CDNs treat a datacentre
     *  and a phone on a mobile network very differently, so the edge verdict orders the
     *  list and the phone decides. */
    val race: List<String> = emptyList(),
    /** When this list was resolved. Signed CDN URLs expire; past `ttlMs` the app asks
     *  again instead of blaming the server for a 403 it caused itself by waiting. */
    val resolvedAt: Long = 0,
    val ttlMs: Long = 240_000,
    val error: String? = null,
) {
    fun stale(now: Long = System.currentTimeMillis()): Boolean =
        resolvedAt > 0 && now - resolvedAt > ttlMs
}

@Serializable
data class SubtitleTrack(
    val language: String = "",
    val label: String = "",
    val hearingImpaired: Boolean = false,
    /** Through our gateway: cached at the edge, zips unpacked, legacy code pages repaired. */
    val url: String = "",
    /**
     * Where the caption really lives. Some caption hosts refuse a datacentre and not a
     * phone, exactly as some video CDNs do: measured 2026-08-22, dl.opensubtitles.org
     * answers a handset 200 with a 44 KB SRT and answers our Worker with nothing at all.
     * When the gateway comes back empty handed the phone fetches this itself.
     */
    val src: String = "",
)

@Serializable
data class SubtitleList(val count: Int = 0, val subtitles: List<SubtitleTrack> = emptyList())

/**
 * What this app's own viewers are searching for, counted by the gateway.
 *
 * `enough` is false until there are real searches behind it. TMDB can say what the world
 * watches; only we can say what our viewers typed, and putting TMDB's list under a heading
 * that claims otherwise would be a lie the user can't check.
 */
@Serializable
data class TopSearches(
    val enough: Boolean = false,
    val items: List<TopSearch> = emptyList(),
)

@Serializable
data class TopSearch(val q: String = "", val n: Int = 0)