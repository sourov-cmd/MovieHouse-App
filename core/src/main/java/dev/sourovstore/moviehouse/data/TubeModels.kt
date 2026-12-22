package dev.sourovstore.moviehouse.data

/**
 * MH TUBE — the shapes the innertube client hands to the screens.
 * =============================================================================
 * Plain data only, no parsing and no network here: [TubeClient] fills these
 * from YouTube's inner API (youtubei/v1) answers. Every field is nullable or
 * defaulted where YouTube sometimes leaves it out, so a renderer missing one
 * field never takes the whole feed down with it.
 */
data class TubeVideo(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String?,
    val thumbnailUrl: String?,
    val durationText: String?,
    val viewCountText: String?,
    val publishedText: String?,
    val isLive: Boolean = false,
    val isShort: Boolean = false,
    /** The channel's avatar, when the row's renderer carries one (home/search rows do). */
    val channelAvatarUrl: String? = null,
)

data class TubeChannel(
    val channelId: String,
    val name: String,
    val thumbnailUrl: String?,
    val subscriberText: String?,
    val videoCountText: String?,
    /** The @handle, when the row carries one (search channel rows do). */
    val handle: String? = null,
    val isVerified: Boolean = false,
)

data class TubePlaylist(
    val playlistId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val videoCountText: String?,
    /**
     * YouTube's own thumbnail badge for this playlist or Mix ("Mix",
     * "25 videos"), where a video shows its length. Null when the row
     * sent none; the card then falls back to the known count.
     */
    val badgeText: String? = null,
    /**
     * The metadata lines under the byline ([channelName]), joined as
     * YouTube sent them — never the "View full playlist" link, which
     * the whole card already opens. Null when there are none.
     */
    val detailsText: String? = null,
)

/**
 * The badge a playlist card prints on its thumbnail: YouTube's own
 * badge when the row sent one, else the known video count worded as
 * a count ("1 video", "25 videos"; a count already worded stands as
 * sent). Null when neither is known — no badge is invented.
 */
fun tubePlaylistBadgeText(playlist: TubePlaylist): String? {
    playlist.badgeText?.takeIf { it.isNotBlank() }?.let { return it }
    val count = playlist.videoCountText?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    val number = count.replace(",", "").toLongOrNull() ?: return count
    return if (number == 1L) "1 video" else "$number videos"
}

/**
 * The worded count a playlist card prints as its metadata line
 * ("25 videos"), read from YouTube's badge when that badge is itself
 * a count, else from the known count. Null for a Mix and for a row
 * that sent no count — no number is invented.
 */
fun tubePlaylistCountText(playlist: TubePlaylist): String? {
    val badge = playlist.badgeText?.trim()?.takeIf { it.isNotEmpty() }
    if (badge != null && badge.first().isDigit()) return badge
    val count = playlist.videoCountText?.trim()?.takeIf { it.isNotEmpty() }
        ?: return null
    val number = count.replace(",", "").toLongOrNull() ?: return count
    return if (number == 1L) "1 video" else "$number videos"
}

/**
 * What the thumbnail badge of a feed playlist card prints: the bare
 * count beside the playlist mark ("25"), or YouTube's own word when
 * the badge is not a count ("Mix"). Null when neither is known.
 */
fun tubePlaylistThumbnailBadgeText(playlist: TubePlaylist): String? {
    val badge = playlist.badgeText?.trim()?.takeIf { it.isNotEmpty() }
    if (badge != null && !badge.first().isDigit()) return badge
    val countText = tubePlaylistCountText(playlist) ?: return null
    return countText.substringBefore(' ').takeIf { it.isNotEmpty() }
}

/** One row of a feed: a video, a channel, a playlist, or a search strip. */
sealed interface TubeFeedItem {
    data class Video(val video: TubeVideo) : TubeFeedItem

    /**
     * A channel row. In search it stands as Flow's hero card, and
     * [latestTitle]/[latestVideos] carry the creator's "Latest from"
     * strip YouTube returns as its own shelf directly after the card
     * and renders attached to it.
     */
    data class Channel(
        val channel: TubeChannel,
        val latestTitle: String? = null,
        val latestVideos: List<TubeVideo> = emptyList(),
    ) : TubeFeedItem

    data class Playlist(val playlist: TubePlaylist) : TubeFeedItem

    /**
     * One of the strips YouTube interleaves between search results: a
     * creator's uploads, an inline Shorts row, or community posts.
     * [id] is position-qualified by the parser — one answer carries
     * several strips all titled "Shorts", and a repeated key would
     * collapse them. A videos strip opens at [collapsedItemCount],
     * the count YouTube itself collapses it to.
     */
    data class Shelf(
        val id: String,
        val title: String?,
        val kind: TubeShelfKind,
        val videos: List<TubeVideo> = emptyList(),
        val posts: List<TubeCommunityPost> = emptyList(),
        val collapsedItemCount: Int? = null,
    ) : TubeFeedItem
}

enum class TubeShelfKind { SHORTS, VIDEOS, POSTS }

/** A page of a feed, with the token for the next page (null = no more pages). */
data class TubeFeed(
    val items: List<TubeFeedItem>,
    val continuation: String?,
    /**
     * True when this page came from the Explore-destination fallback
     * ([TubeClient.homeFeed]), not from FEwhat_to_watch — its token is a
     * browse continuation, so the next page is [TubeClient.channelMore],
     * not [TubeClient.homeFeed]. False on every other page.
     */
    val fallback: Boolean = false,
    /**
     * Community posts carried on the same browse page (the News
     * destination mixes them into its sections). Empty on ordinary
     * feeds; only a screen that shows posts reads them.
     */
    val posts: List<TubeCommunityPost> = emptyList(),
)

data class TubeSearchResult(
    val items: List<TubeFeedItem>,
    val continuation: String?,
    /** YouTube changed or questioned the spelling; first page only. */
    val correction: TubeSearchCorrection? = null,
)

/**
 * YouTube changed or questioned the spelling of the query, the way
 * Flow reads it: [Kind.SHOWING] means the results already stand for
 * [correctedQuery] and [originalQuery] can be searched exactly
 * instead; [Kind.DID_YOU_MEAN] means the results stand for what was
 * typed and [correctedQuery] is offered. [runs] keeps the corrected
 * words marked, as YouTube marks them, for the row's italics.
 */
data class TubeSearchCorrection(
    val kind: Kind,
    val correctedQuery: String,
    val runs: List<TubeSearchCorrectionRun>,
    val originalQuery: String? = null,
) {
    enum class Kind { SHOWING, DID_YOU_MEAN }
}

/** A stretch of the corrected query; [changed] marks the corrected words. */
data class TubeSearchCorrectionRun(
    val text: String,
    val changed: Boolean,
)

/**
 * One page of the Shorts reel chain (`reel/reel_watch_sequence`). Its
 * entries name a short and carry its poster, nothing more — no title,
 * channel or count — so each [TubeVideo] here has those fields empty and
 * the reel's player call fills them in when the short opens, exactly as
 * it already does for a home-shelf short. [continuation] is the token
 * for the next page; the chain is YouTube's endless anonymous reel feed,
 * so a null token is the chain really ending, not a page boundary.
 */
data class TubeShortsPage(
    val shorts: List<TubeVideo>,
    val continuation: String?,
)

/**
 * The counts a Short's rail shows under Like and Comments, as YouTube
 * prints them ("12K", "345"), from the reel overlay answer
 * (`reel/reel_item_watch`). Either is null when the answer carries no
 * count; the rail then keeps its plain word, never an invented number.
 */
data class TubeShortsOverlay(
    val likeCountText: String?,
    val commentCountText: String?,
    /** The sound the reel uses, as the pivot prints it. */
    val soundTitle: String? = null,
    /** The full video the reel links to, when it links one. */
    val linkedVideoId: String? = null,
    val linkedVideoTitle: String? = null,
    /** The reel's channel, as the overlay header/channel bar names it. */
    val channelId: String? = null,
    val channelName: String? = null,
    val channelAvatarUrl: String? = null,
    val title: String? = null,
)

/** One stream from the player answer: a plain URL the player can open as-is. */
data class TubeStream(
    val itag: Int,
    val mimeType: String,
    val qualityLabel: String?,
    val bitrate: Int,
    val width: Int,
    val height: Int,
    val url: String?,
    /**
     * Present when the URL arrives ciphered instead of plain
     * (signatureCipher). The player cannot open such a stream yet — the
     * decipher step lands only if the player client ever stops giving plain
     * URLs, which the ANDROID_VR identity is chosen to avoid.
     */
    val cipher: String?,
    val isAudioOnly: Boolean,
    /**
     * True when this stream came from the player answer's `formats` list: a
     * muxed file with picture AND sound together, so the player can open it
     * alone. An adaptive stream is picture-only (or sound-only) and needs its
     * partner merged in — the watch page does that only when no muxed stream
     * is playable, because a muxed file is the one that just plays.
     */
    val isMuxed: Boolean = false,
    /** HDR picture (PQ or HLG transfer), as Flow reads colorInfo. */
    val isHdr: Boolean = false,
    /** This format's own loudness (`loudnessDb`), when the answer names it. */
    val loudnessDb: Double? = null,
    /** This format's absolute loudness (`trackAbsoluteLoudnessLkfs`). */
    val trackAbsoluteLoudnessLkfs: Double? = null,
    /** The audio track this copy belongs to (`audioTrack.id`), when named. */
    val audioTrackId: String? = null,
    /** The track's printed name (`audioTrack.displayName`), e.g. "English (US) original". */
    val audioTrackName: String? = null,
    /** `audioTrack.audioIsDefault` — YouTube's own default track flag. */
    val audioIsDefault: Boolean? = null,
    /** `audioTrack.isAutoDubbed` — a machine-made dub, never the original. */
    val isAutoDubbed: Boolean? = null,
    /** The `acont` tag (`original` / `dubbed`), YouTube's authoritative role. */
    val audioContent: String? = null,
    /** The `lang` tag, else the language part of the track id. */
    val audioLanguageTag: String? = null,
    /**
     * True for YouTube's dynamic-range-compressed copy of this audio
     * (Flow's Stable volume): `isDrc`, or `drc=1` in the format's
     * `xtags`. The plain and DRC copies share itag and track and
     * differ by a few bytes/s of bitrate, so nothing else tells
     * them apart.
     */
    val isDrc: Boolean = false,
    /** The `xtags` keys this format carries (`acont`, `lang`, `drc`). */
    val audioTagKeys: Set<String> = emptySet(),
    /** `audioSampleRate` on an audio format, when the answer names it. */
    val audioSampleRate: Int? = null,
    /** `contentLength` (bytes) of this format's file, when named. */
    val contentLength: Long? = null,
    /** `lastModified` of this format, when named: with the itag
     *  it identifies the format to a SABR session (Flow's lmt). */
    val lastModified: Long? = null,
    /** The raw `xtags` blob, when named: a SABR session sends it
     *  back verbatim so GVS can tell same-itag dubs apart. */
    val xtags: String? = null,
    /** `approxDurationMs` of this format, when named. */
    val approxDurationMs: Long? = null,
) {
    /** A stream the player can open as-is, with no deciphering step. */
    val playable: Boolean get() = !url.isNullOrBlank()

    /**
     * The logical track this copy belongs to, as Flow keys it: the
     * track id first, else its name, else its language; a copy with
     * no identity at all stands in the untagged bucket.
     */
    val audioTrackKey: String
        get() = audioTrackId?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { "id:" + it.lowercase() }
            ?: audioTrackName?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { "name:" + it.lowercase() }
            ?: audioLanguageTag?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { "language:" + it.lowercase() }
            ?: UNTAGGED_AUDIO_TRACK

    /**
     * True for the video's own sound, Flow's order: the `acont`
     * tag decides first, then not-auto-dubbed, the default flag, a
     * name saying original, and last the id's `.4` suffix.
     */
    val isOriginalAudio: Boolean
        get() {
            audioContent?.let {
                return it.equals("original", ignoreCase = true)
            }
            if (isAutoDubbed == true) return false
            audioIsDefault?.let { return it }
            if (audioTrackName?.contains("original", ignoreCase = true) == true) {
                return true
            }
            val id = audioTrackId ?: return true
            return id.substringAfterLast('.', missingDelimiterValue = "4") == "4"
        }

    /**
     * The track as the picker prints it: YouTube's own name first,
     * else the language's display name, else the id read as a
     * language; null when nothing names it (the picker numbers it).
     */
    val audioTrackLabel: String?
        get() {
            audioTrackName?.takeIf { it.isNotBlank() }?.let { return it }
            val tag = audioLanguageTag?.takeIf { it.isNotBlank() }
                ?: audioTrackId?.substringBeforeLast(
                    '.', missingDelimiterValue = "",
                )?.takeIf { it.isNotBlank() }
                ?: return audioTrackId?.replaceFirstChar { it.uppercase() }
            val locale = java.util.Locale.forLanguageTag(tag.replace('_', '-'))
            val code = locale.language.takeIf { it.isNotBlank() }
                ?: return tag
            val display = locale.getDisplayLanguage(java.util.Locale.getDefault())
            if (display.isBlank() || display.equals(code, ignoreCase = true)) {
                return tag
            }
            return display.replaceFirstChar { it.titlecase() }
        }

    /** The language line under the track's name, when it can be named. */
    val audioTrackLanguage: String?
        get() {
            val tag = audioLanguageTag?.takeIf { it.isNotBlank() } ?: return null
            val locale = java.util.Locale.forLanguageTag(tag.replace('_', '-'))
            val display = locale.getDisplayLanguage(java.util.Locale.getDefault())
            return display.takeIf {
                it.isNotBlank() && !it.equals(locale.language, ignoreCase = true)
            }?.replaceFirstChar { it.titlecase() }
        }

    /**
     * The quality as the viewer reads it: YouTube's label (else the
     * height), with HDR named once when this form is HDR and the label
     * does not already say so — Flow appends its HDR word the same way,
     * so an SDR and an HDR form at one height never read as one choice.
     */
    val qualityDisplayLabel: String
        get() {
            val label = qualityLabel?.takeIf { it.isNotBlank() } ?: "${height}p"
            return if (isHdr && !label.contains("HDR", ignoreCase = true)) {
                "$label HDR"
            } else {
                label
            }
        }

    /**
     * The codec this stream is, named as Flow names it in its quality
     * list (AV1, VP9, VP8, HEVC, H264), read from the mime type.
     */
    val codecLabel: String
        get() {
            val mime = mimeType.lowercase()
            return when {
                "av01" in mime || "av1" in mime -> "AV1"
                "vp09" in mime || "vp9" in mime -> "VP9"
                "vp08" in mime || "vp8" in mime -> "VP8"
                "hev1" in mime || "hvc1" in mime || "hevc" in mime -> "HEVC"
                else -> "H264"
            }
        }

    /** Flow's playback order inside one height: H264, VP9, VP8, HEVC, AV1. */
    val codecRank: Int
        get() = when (codecLabel) {
            "H264" -> 0
            "VP9" -> 1
            "VP8" -> 2
            "HEVC" -> 3
            "AV1" -> 4
            else -> 5
        }

    /**
     * One quality-list choice as Flow prints it: height (with frame
     * rate), then codec, then HDR when the form is HDR — "1080p60 VP9",
     * "2160p VP9 HDR" — so codec forms at one height stand apart.
     */
    val qualityOptionLabel: String
        get() {
            val label = (qualityLabel?.takeIf { it.isNotBlank() }
                ?: "${height}p")
                .replace(Regex("(?i)\\s*HDR\\s*$"), "")
            return "$label $codecLabel" + if (isHdr) " HDR" else ""
        }
}

/** One caption track the player answer offers (a language, auto-made or not). */
data class TubeCaptionTrack(
    val languageCode: String,
    /** The name YouTube prints ("English", "English (auto-generated)"). */
    val label: String,
    /** The timed-text address as served; [vttUrl] asks it for WebVTT. */
    val url: String,
    val isAutoGenerated: Boolean = false,
    /** Machine-translated from another track (Flow's tlang track). */
    val isTranslated: Boolean = false,
) {
    /**
     * The picker wording: a translated track reads "Label
     * (translated)" (Flow's template); an auto-generated track's
     * server name already says so, so it stands as sent.
     */
    val pickerLabel: String
        get() = if (isTranslated) "$label (translated)" else label

    /**
     * The same address asking for WebVTT (`fmt=vtt`) — the shape the
     * player's subtitle reader opens. An existing `fmt` is replaced,
     * never doubled.
     */
    fun vttUrl(): String = when {
        url.contains("fmt=") -> url.replace(Regex("fmt=[^&]*"), "fmt=vtt")
        url.contains("?") -> "$url&fmt=vtt"
        else -> "$url?fmt=vtt"
    }
}

/** The untagged bucket: sound copies carrying no track identity. */
const val UNTAGGED_AUDIO_TRACK = "default"

/**
 * One logical audio track of a video (Flow's audio selector row):
 * the best sound copy of that track, its printed name (numbered
 * by the picker when YouTube named none), its language line, and
 * whether it is the video's own original sound.
 */
data class TubeAudioTrack(
    val key: String,
    val label: String?,
    val language: String?,
    val stream: TubeStream,
    val isOriginal: Boolean,
    /** The track's language tag (`lang`), when YouTube names one. */
    val languageTag: String? = null,
)

/**
 * True when a track's language tag is the preferred language or a
 * regional form of it either way ("pt" takes "pt-BR", a picked
 * "en-IN" still takes a plain "en" track), as Flow matches by tag
 * and never by printed name. The old "iw" code reads as "he".
 */
fun tubeAudioLanguageMatches(tag: String?, preferred: String): Boolean {
    val wanted = preferred.trim().lowercase().replace('_', '-')
        .let { if (it == "iw") "he" else it }
    if (wanted.isBlank() || wanted == "original") return false
    val have = tag?.trim()?.lowercase()?.replace('_', '-')
        ?.let { if (it == "iw") "he" else it }
        ?.takeIf { it.isNotBlank() } ?: return false
    return have == wanted || have.startsWith("$wanted-") ||
        wanted.startsWith("$have-")
}

/** Everything the watch page needs to start playback of one video. */
data class TubePlayback(
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelId: String?,
    val lengthSeconds: Long,
    val viewCount: Long,
    val isLive: Boolean,
    val streams: List<TubeStream>,
    /** The video's own poster, from videoDetails — what the History row shows. */
    val thumbnailUrl: String? = null,
    /** Caption tracks the answer offers; empty when the video has none. */
    val captions: List<TubeCaptionTrack> = emptyList(),
    /**
     * The live HLS manifest (`streamingData.hlsManifestUrl`), when the
     * answer carries one. A stream that is live now plays from this
     * manifest — its renditions are the qualities, picked by the player
     * as the network allows — instead of the progressive files above,
     * which a live answer may not offer at all. Null for an ordinary
     * upload and for a finished stream, which play their files.
     */
    val hlsManifestUrl: String? = null,
    /**
     * Live right now, as opposed to [isLive] (live content, which stays
     * true after the stream ends and its recording plays as a video).
     * Read from the answer's own live-broadcast details, or from the
     * manifest's presence when those are absent.
     */
    val isLiveNow: Boolean = false,
    /** The video's own description (`videoDetails.shortDescription`). */
    val description: String = "",
    /** The video's category (`playerMicroformatRenderer.category`). */
    val category: String? = null,
    /** The video's own tags (`videoDetails.keywords`, Flow's Tags). */
    val tags: List<String> = emptyList(),
    // The answer's `playerConfig.audioConfig` loudness fields, as
    // Flow reads them for Normalize volume; all null when absent.
    val audioLoudnessDb: Double? = null,
    val audioPerceptualLoudnessDb: Double? = null,
    val audioLoudnessTargetLkfs: Double? = null,
    val audioPerFormatLoudness: Boolean? = null,
    val audioTrackAbsoluteLoudnessLkfs: Double? = null,
    /** Which client identity served this answer (the ladder's
     *  winner), so a stream that refuses to open can be
     *  re-asked skipping it. Null when not recorded. */
    val sourceIdentity: String? = null,
    /**
     * The SABR session endpoint (`streamingData.
     * serverAbrStreamingUrl`) a web answer carries, when it
     * carries one: Flow's durable playback path behind the
     * attested MWEB/WEB step, where direct format URLs may
     * be absent or refused. Null on app-client answers.
     */
    val sabrStreamingUrl: String? = null,
    /** `playerConfig.mediaCommonConfig.
     *  mediaUstreamerRequestConfig.
     *  videoPlaybackUstreamerConfig`, base64 as sent: a
     *  SABR session without it is degraded, so Flow treats
     *  a missing config as no session. */
    val ustreamerConfig: String? = null,
    /** The BotGuard player token bound to this answer by
     *  the ladder, for the SABR StreamerContext — the
     *  videoId-bound token Flow measured working there;
     *  the streaming token rides direct URLs as pot=.
     *  In memory only, never stored or logged. */
    val sabrPoToken: String? = null,
    /** The visitor identity the token was minted against,
     *  bound to the session the same way. */
    val sabrVisitorData: String? = null,
) {
    /** True when this answer can open a SABR session:
     *  endpoint, ustreamer config, token and visitor all
     *  present, with a video and an audio format to ask
     *  GVS for (Flow's resolve gate). */
    val hasSabrSession: Boolean
        get() = !sabrStreamingUrl.isNullOrBlank() &&
            !ustreamerConfig.isNullOrBlank() &&
            !sabrPoToken.isNullOrBlank() &&
            !sabrVisitorData.isNullOrBlank() &&
            streams.any { it.mimeType.startsWith("video/") && !it.isMuxed } &&
            streams.any { it.isAudioOnly }
    /**
     * The Normalize-volume gain in dB for [stream], Flow's order in
     * our own code: the format's absolute level against the
     * answer's target (-14 LKFS when unnamed) first, then the
     * format's own level (unless per-format loudness is off), then
     * the original track's levels. Loud tracks turn down, quiet
     * ones stay: the gain never rises above 0 and never falls
     * below -20. Null when the answer names no level at all.
     */
    fun loudnessGainDb(stream: TubeStream?): Float? {
        val target = audioLoudnessTargetLkfs ?: -14.0
        val gain = stream?.trackAbsoluteLoudnessLkfs?.let { target - it }
            ?: stream?.loudnessDb?.takeIf { audioPerFormatLoudness != false }
                ?.let { -it }
            ?: audioTrackAbsoluteLoudnessLkfs?.let { target - it }
            ?: audioPerceptualLoudnessDb?.let { target - it }
            ?: audioLoudnessDb?.let { -it }
            ?: return null
        return gain.toFloat().coerceIn(-20f, 0f) + 0f
    }

    /** The player volume for [stream]'s gain; 1 when none applies. */
    fun loudnessVolume(stream: TubeStream?): Float =
        loudnessGainDb(stream)?.let {
            Math.pow(10.0, it / 20.0).toFloat()
        } ?: 1f

    val videoStreams: List<TubeStream> get() = streams.filter { !it.isAudioOnly && it.playable }

    /**
     * The sound-only streams with one copy kept per itag and track,
     * as Flow keeps them: the plain copy normally, the DRC copy
     * when Stable volume is on. A copy whose tags name more than
     * the plain keys (`acont`, `lang`) — or, for DRC, those plus
     * `drc` — stands last in both orders, never first.
     */
    fun audioStreamsFor(stable: Boolean): List<TubeStream> {
        val plainKeys = setOf("acont", "lang")
        fun rank(s: TubeStream): Int = when {
            s.isDrc && (plainKeys + "drc").containsAll(s.audioTagKeys) ->
                if (stable) 0 else 1
            !s.isDrc && plainKeys.containsAll(s.audioTagKeys) ->
                if (stable) 1 else 0
            else -> 2
        }
        return streams.filter { it.isAudioOnly && it.playable }
            .groupBy { it.itag to it.audioTrackId }
            .values.map { group -> group.minByOrNull(::rank)!! }
    }

    /** The plain copies — what music and downloads take. */
    val audioStreams: List<TubeStream> get() = audioStreamsFor(stable = false)

    /** True when this answer offers a DRC copy to switch to. */
    val hasStableVariant: Boolean
        get() = streams.any { it.isAudioOnly && it.playable && it.isDrc }
    /** Muxed (picture + sound) streams, best picture first — what the player opens alone. */
    val muxedStreams: List<TubeStream> get() = videoStreams.filter { it.isMuxed }
    val bestMuxed: TubeStream? get() = muxedStreams.maxByOrNull { it.height }
    /** Picture-only adaptive streams, best picture first — played merged with [bestAudio]. */
    val bestVideoOnly: TubeStream? get() = videoStreams.filter { !it.isMuxed }.maxByOrNull { it.height }
    val bestAudio: TubeStream? get() = audioStreams.maxByOrNull { it.bitrate }

    /**
     * The video's logical audio tracks, as Flow lists them: one
     * best-bitrate copy per track, the untagged bucket dropped
     * once named tracks exist (it is the same sound arriving
     * unnamed), rows sorted by their printed name.
     */
    fun audioTracks(stable: Boolean): List<TubeAudioTrack> {
        val grouped = audioStreamsFor(stable)
            .sortedByDescending { it.bitrate }
            .groupBy { it.audioTrackKey }
        val kept = if (grouped.size > 1) {
            grouped - UNTAGGED_AUDIO_TRACK
        } else {
            grouped
        }
        return kept.values.map { group ->
            val best = group.first()
            TubeAudioTrack(
                key = best.audioTrackKey,
                label = best.audioTrackLabel,
                language = best.audioTrackLanguage,
                stream = best,
                isOriginal = group.any { it.isOriginalAudio },
                languageTag = best.audioLanguageTag,
            )
        }.sortedBy { it.label.orEmpty().lowercase() }
    }

    /**
     * The track the Preferred Audio Language setting opens, as
     * Flow picks it: a track in the picked language when the
     * video carries one, else the original. Null when the
     * setting stands at Original or no track matches.
     */
    fun preferredAudioTrack(
        stable: Boolean,
        preferredLanguage: String,
    ): TubeAudioTrack? = audioTracks(stable).firstOrNull {
        tubeAudioLanguageMatches(it.languageTag, preferredLanguage)
    }

    /**
     * The sound copies an opening pick may take: the preferred
     * language's copies when it stands on this video, else the
     * original track's — a dub must never win by bitrate alone.
     */
    fun preferredAudioPool(
        stable: Boolean,
        preferredLanguage: String,
    ): List<TubeStream> {
        val pool = audioStreamsFor(stable)
        val wanted = pool.filter {
            tubeAudioLanguageMatches(it.audioLanguageTag, preferredLanguage)
        }
        if (wanted.isNotEmpty()) return wanted
        val originals = pool.filter { it.isOriginalAudio }
        return originals.ifEmpty { pool }
    }

    /**
     * The best sound copy for the Stable-volume pick. With a
     * track key, that track's best copy; without one, the
     * preferred language's, else the original track's.
     */
    fun bestAudioFor(
        stable: Boolean,
        trackKey: String? = null,
        preferredLanguage: String = "original",
    ): TubeStream? {
        val pool = audioStreamsFor(stable)
        if (trackKey != null) {
            return pool.filter { it.audioTrackKey == trackKey }
                .maxByOrNull { it.bitrate }
                ?: pool.maxByOrNull { it.bitrate }
        }
        return preferredAudioPool(stable, preferredLanguage)
            .maxByOrNull { it.bitrate }
    }
}

/**
 * A related entry that is not a single video: a playlist or Mix card,
 * or the Shorts shelf. [position] counts the related videos listed
 * before it, so it stands before the video at that index. [key] is
 * apart from every video id, so a lazy list can key on it.
 */
sealed interface TubeRelatedCollection {
    val position: Int
    val key: String
    fun at(position: Int): TubeRelatedCollection

    data class PlaylistCard(
        override val position: Int,
        val playlist: TubePlaylist,
    ) : TubeRelatedCollection {
        override val key: String get() = "related_playlist:" + playlist.playlistId
        override fun at(position: Int) = copy(position = position)
    }

    data class ShortsShelf(
        override val position: Int,
        val title: String?,
        val shorts: List<TubeVideo>,
    ) : TubeRelatedCollection {
        override val key: String
            get() = "related_shorts:" + (shorts.firstOrNull()?.videoId ?: position)
        override fun at(position: Int) = copy(position = position)
    }
}

/**
 * The watch page's remainder: related videos, with the token for more —
 * plus what the same answer carries for the engagement row: the like
 * count as YouTube prints it ("1.2K"; the dislike count is not published
 * to a visitor, so there is no field for it and none is invented), the
 * comment count as printed, and the token that opens the comments
 * ([TubeClient.comments]). All three are null when the answer carries
 * none of them — comments off, or a shape we do not read yet.
 */
data class TubeWatchNext(
    val related: List<TubeVideo>,
    val continuation: String?,
    /**
     * The playlists, Mixes and Shorts shelf standing among the related
     * videos, each at the place YouTube sent it (Flow's related
     * collections). Autoplay never reads these — it walks [related].
     */
    val collections: List<TubeRelatedCollection> = emptyList(),
    val likeCountText: String? = null,
    val commentCountText: String? = null,
    val commentsContinuation: String? = null,
    /**
     * The token that opens this video's live chat (or, when
     * [liveChatIsReplay], the finished stream's chat replay) — read
     * from the watch-next answer's conversation bar. Null when the
     * video has no chat to show: an ordinary upload, chat turned
     * off, or replay not kept.
     */
    val channelName: String? = null,
    val channelId: String? = null,
    val channelAvatarUrl: String? = null,
    val viewsText: String? = null,
    val publishedText: String? = null,
    val subscriberText: String? = null,
    val liveChatContinuation: String? = null,
    val liveChatIsReplay: Boolean = false,
    /** The video's chapters, uploader's first choice over YouTube's
     *  generated ones; empty when the answer carries none. */
    val chapters: List<TubeChapter> = emptyList(),
    /** The structured description's figures and channel card
     *  (Flow's description sheet); empty/null when unsent. */
    val descriptionFactoids: List<TubeDescriptionFactoid> = emptyList(),
    val descriptionChannel: TubeDescriptionChannel? = null,
    /** The description's Music section and disclosure (Flow). */
    val descriptionMusic: TubeDescriptionMusic? = null,
    val descriptionDisclosure: TubeDescriptionDisclosure? = null,
    /**
     * The description body as the server marked it (Flow's
     * attributedDescription): its words plus the typed spans, so a
     * video link's own printed title can name its card. Null when
     * the answer carries no attributed body; the plain description
     * stands then.
     */
    val descriptionAttributed: TubeDescriptionDisclosure? = null,
)

/** One figure above the description, as the server worded it. */
data class TubeDescriptionFactoid(val value: String, val label: String)

/** A link the creator publishes beside their channel. */
data class TubeDescriptionLink(val title: String, val url: String, val iconUrl: String)

/** The channel card inside the structured description. */
data class TubeDescriptionChannel(
    val name: String,
    val subscribersText: String,
    val avatarUrl: String,
    val channelId: String,
    val links: List<TubeDescriptionLink> = emptyList(),
)

/** A song the video uses, as the Music section credits it (Flow). */
data class TubeDescriptionSong(
    val title: String,
    val artist: String,
    val album: String? = null,
    val thumbnailUrl: String? = null,
    /** Where a tap goes, when the card names a destination at all. */
    val videoId: String? = null,
    val channelId: String? = null,
    val playlistId: String? = null,
    val url: String? = null,
)

/** The Music section: its title as the server words it, and its songs. */
data class TubeDescriptionMusic(
    val title: String?,
    val songs: List<TubeDescriptionSong>,
)

/** One actionable stretch of disclosure text, as the server marked it. */
data class TubeDisclosureSpan(
    val start: Int,
    val length: Int,
    /** A position in this video: tapping seeks. */
    val seekSeconds: Long? = null,
    /** Another video, optionally at a position. */
    val videoId: String? = null,
    val videoStartSeconds: Long? = null,
    val channelId: String? = null,
    val hashtag: String? = null,
    val url: String? = null,
)

/** One styled stretch of disclosure text (bold, italic, struck). */
data class TubeDisclosureStyle(
    val start: Int,
    val length: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strikethrough: Boolean = false,
)

/** The "How this was made" disclosure, in the server's own words. */
data class TubeDescriptionDisclosure(
    val title: String?,
    val header: String?,
    val body: String?,
    val spans: List<TubeDisclosureSpan> = emptyList(),
    val styles: List<TubeDisclosureStyle> = emptyList(),
    /** Ranges the server chips with a tint, as start to length. */
    val highlights: List<Pair<Int, Int>> = emptyList(),
)

/** One chapter of a video: where it starts, and its frame if served. */
data class TubeChapter(
    val title: String,
    val startSeconds: Long,
    val thumbnailUrl: String? = null,
)

/**
 * One comment under a video: who wrote it, what they wrote, and the
 * counts YouTube prints. Read-only — MH Tube signs into no YouTube
 * account, so there is no comment, reply or comment-like to make.
 * [repliesContinuation] is the token behind its replies — the watch
 * page opens them with it; null when it has no replies to open.
 */
data class TubeComment(
    val commentId: String,
    val authorName: String,
    val authorChannelId: String?,
    val authorAvatarUrl: String?,
    val text: String,
    val publishedText: String,
    val likeCountText: String,
    val replyCountText: String,
    val isPinned: Boolean = false,
    val repliesContinuation: String? = null,
    /**
     * Where YouTube's Timed list shows this comment, in milliseconds
     * into the video; null outside that list. The Timed sheet orders
     * by this, falling back to the first time the text points at.
     */
    val timedAtMs: Long? = null,
)

/**
 * One entry of the comment section's own sort menu (Top, then Newest,
 * in the order YouTube sends them): the printed name and the token
 * that loads the section in that order. Oldest and Timed are not in
 * the menu — Oldest reads Newest to its end and turns it around, and
 * Timed asks for YouTube's timed list (Flow's arrangement, read from
 * its code 2026-12-18).
 */
data class TubeCommentSortOption(
    val title: String,
    val token: String,
    val selected: Boolean,
)

/** A page of comments, with the token for the next page (null = no more) and the count as printed. */
data class TubeCommentsPage(
    val comments: List<TubeComment>,
    val continuation: String?,
    val countText: String? = null,
    /** The section's sort menu, when this page's header carried it. */
    val sortOptions: List<TubeCommentSortOption> = emptyList(),
)

/** A channel's header, its videos, and the token for the next page. */
data class TubeChannelPage(
    val channel: TubeChannel,
    val videos: List<TubeVideo>,
    val continuation: String?,
    /**
     * The Posts tab's own browse params, when the channel answer published
     * them (the tab's URL ends in /community or /posts — resolved from the
     * URL, never the title, which arrives in the request locale). The
     * community call uses these; without them it falls back to the usual
     * posts params. Null when the channel publishes no Posts tab at all.
     */
    val postsParams: String? = null,
    /**
     * The Shorts tab's own browse params, when the channel answer
     * published that tab (its URL ends in /shorts — resolved from the
     * URL, never the title). Null when the channel publishes no Shorts
     * tab: Flow shows no Shorts tab then, and neither do we — a tab is
     * never invented that the answer did not carry.
     */
    val shortsParams: String? = null,
)

/** A playlist's header, its videos, and the token for the next page. */
data class TubePlaylistPage(
    val playlist: TubePlaylist,
    val videos: List<TubeVideo>,
    val continuation: String?,
)

/**
 * One song on the Music tab: a video id (every YouTube Music song is a
 * video under the skin), its title, the artist, the album when the row
 * carries one, a square poster and the length. The row's second line is
 * free text from YouTube, so artist/album/duration are parsed out of it
 * defensively — a row missing one field still shows with the rest.
 *
 * [artistBrowseId] / [albumBrowseId] are the browse ids behind the artist
 * and album names (a UC… channel id, an MPREb_… album id) when the row
 * carries them — null when the row's runs have no navigation, so the names
 * are just text and open nothing.
 *
 * [isVideo] is the row's own word on what it is: the watch endpoint's
 * music config calls an official music video (or an uploaded video) a
 * video and an album track a song. The full player's Song/Video switch
 * reads it — a video row is its own video, a song row is matched to its
 * official video. Rows that carry no config read as songs, the safe way.
 */
/**
 * One item's Details facts, as Flow's MediaInfo gathers them: the
 * watch-next answer's owner/date/subscribers, Return YouTube
 * Dislike's views/likes/dislikes, and the best audio format's own
 * mime/bitrate/sample-rate/size/quality/itag. Any fact the answers
 * do not carry stays null and its row is left out, never invented.
 */
data class TubeMediaDetails(
    val title: String? = null,
    val author: String? = null,
    val authorId: String? = null,
    val subscribers: String? = null,
    val uploadDate: String? = null,
    val viewCount: Long? = null,
    val likeCount: Long? = null,
    val dislikeCount: Long? = null,
    val durationSeconds: Long? = null,
    val mimeType: String? = null,
    val bitrate: Long? = null,
    val sampleRate: Int? = null,
    val contentLength: Long? = null,
    val qualityLabel: String? = null,
    val itag: Int? = null,
)

data class TubeSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String?,
    val thumbnailUrl: String?,
    val durationText: String?,
    val artistBrowseId: String? = null,
    val albumBrowseId: String? = null,
    val isVideo: Boolean = false,
)

/**
 * One shelf of the Music home: a title ("Quick picks", "New releases"…),
 * what stands in it grouped by kind — songs play, albums, artists and
 * playlists open their pages, as Flow's home sections keep every card
 * kind — and the shelf's see-all door when the answer published one
 * (null when it did not — no door is invented). A shelf of albums alone
 * is a shelf, never dropped for holding no songs.
 */
data class TubeMusicShelf(
    val title: String,
    val songs: List<TubeSong>,
    val seeAll: TubeMusicBrowseDoor? = null,
    val albums: List<TubeMusicAlbumCard> = emptyList(),
    val artists: List<TubeChannel> = emptyList(),
    val playlists: List<TubePlaylist> = emptyList(),
) {
    /** True when the shelf holds anything showable at all. */
    val isNotEmpty: Boolean
        get() = songs.isNotEmpty() || albums.isNotEmpty() ||
            artists.isNotEmpty() || playlists.isNotEmpty()
}

/** The Music home: its shelves, with the token for more shelves (null = no more). */
data class TubeMusicHome(
    val shelves: List<TubeMusicShelf>,
    val continuation: String?,
    /** The home's filter chips (Flow): each opens its own chip page. */
    val chips: List<TubeMusicChip> = emptyList(),
)

/** One Music home filter chip: its word and the browse door it opens. */
data class TubeMusicChip(
    val title: String,
    val browseId: String?,
    val params: String?,
)

/**
 * One page of Music search: the songs, albums and artists YouTube Music
 * grouped under those words, with the token for the next page (null = no
 * more). Playlists and plain videos in the same answer are not carried:
 * there is no Music playlist page to open them on yet, and a video row
 * here would pretend to be a song.
 */
data class TubeMusicSearchResult(
    val songs: List<TubeSong>,
    val albums: List<TubeMusicAlbumCard>,
    val artists: List<TubeChannel>,
    val continuation: String?,
)

/**
 * One album as a two-row card (an artist page's Albums shelf): the browse
 * id behind the card (MPREb_…), its title, the subtitle line
 * ("Album • 2024") and a square poster. The card opens the album page —
 * it is not a song, so it carries no video id.
 */
data class TubeMusicAlbumCard(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
)

/**
 * One shelf's "see all" door: the shelf's own title
 * ("Songs", "Albums", "Singles & EPs", "Videos"…) and the browse
 * endpoint behind its More button. Both parts come from the answer, so
 * a token rotation cannot strand a door; the generic Music browse page
 * opens it.
 */
data class TubeMusicBrowseDoor(
    val title: String,
    val browseId: String,
    val params: String?,
)

/**
 * An artist's page: the header, the top songs, the albums, the token for
 * more, the similar-to shelves the answer itself published ("Fans
 * might also like" and kin, under their own titles — empty when it
 * published none; nothing is invented to fill them), and the see-all
 * doors its shelves published (empty when none did).
 */
data class TubeMusicArtistPage(
    val artist: TubeChannel,
    val songs: List<TubeSong>,
    val albums: List<TubeMusicAlbumCard>,
    val continuation: String?,
    val similar: List<TubeMusicBrowseShelf> = emptyList(),
    val seeAll: List<TubeMusicBrowseDoor> = emptyList(),
)

/**
 * An album's page: its title, the artist (name + browse id, so the header
 * opens the artist page), the subtitle line ("2024 • 12 songs"), the
 * poster, the songs in track order, the token for more, and the
 * similar-to shelves the answer itself published ("You might also like"
 * and kin, under their own titles — empty when it published none).
 */
data class TubeMusicAlbumPage(
    val browseId: String,
    val title: String,
    val artistName: String,
    val artistBrowseId: String?,
    val subtitle: String,
    val thumbnailUrl: String?,
    val songs: List<TubeSong>,
    val continuation: String?,
    val similar: List<TubeMusicBrowseShelf> = emptyList(),
)

/**
 * One mood or genre button ("Chill", "Workout", "Bollywood"…): its title,
 * the stripe colour YouTube gives it (an ARGB value, null when the button
 * carries none — the screen falls back to the Tube accent), and the browse
 * endpoint behind the tap. Both endpoint parts come from the response, so
 * a token rotation cannot strand a button.
 */
data class TubeMoodItem(
    val title: String,
    val stripeColor: Long?,
    val browseId: String,
    val params: String?,
)

/** One Moods & genres category ("Moods", "Genres") and its buttons. */
data class TubeMoodCategory(
    val title: String,
    val items: List<TubeMoodItem>,
)

/**
 * One shelf of a Music browse answer (a mood's page, an artist's or
 * album's similar-to section): its title and what stands in it, grouped
 * by kind — songs play, albums and artists open their pages, playlists
 * open the playlist screen. A kind with nothing in this shelf is an
 * empty list, never a faked row. [seeAll] is the shelf's own see-all
 * door when the answer published one, null when it did not.
 */
data class TubeMusicBrowseShelf(
    val title: String,
    val songs: List<TubeSong>,
    val albums: List<TubeMusicAlbumCard>,
    val artists: List<TubeChannel>,
    val playlists: List<TubePlaylist>,
    val seeAll: TubeMusicBrowseDoor? = null,
)

/** A generic Music browse page: its title, its shelves, the token for more. */
data class TubeMusicBrowsePage(
    val title: String?,
    val shelves: List<TubeMusicBrowseShelf>,
    val continuation: String?,
)

/**
 * One page of a song's radio: the similar songs YouTube Music queues
 * behind it, with the token for the next page (null = the radio has no
 * more to give). The seed song itself may stand in the page — the
 * player keeps it current and drops the repeat (see TubeMusicRadio).
 */
data class TubeMusicRadioPage(
    val songs: List<TubeSong>,
    val continuation: String?,
)

/**
 * One tab of an Explore destination's answer (the News destination's
 * "Top stories" / "Sports" / "World" row): the title, the browse id and
 * params behind the tap — both come from the response, so a token rotation
 * cannot strand a tab — and whether YouTube marks it selected. A tab with
 * no browse id re-browses the destination itself with the tab's params.
 */
data class TubeExploreTab(
    val title: String,
    val browseId: String?,
    val params: String?,
    val selected: Boolean = false,
)

/**
 * One Explore destination's landing page: the title YouTube gives it
 * (null when it gives none — Sports carries a carousel header instead of
 * a page title, so the screen then uses the destination's own name), the
 * tabs the answer publishes, the flat rows of the selected tab, and the
 * token for the next page.
 */
data class TubeExplorePage(
    val title: String?,
    val tabs: List<TubeExploreTab>,
    val items: List<TubeFeedItem>,
    val continuation: String?,
    /** Community posts in the selected tab (News mixes them in); empty elsewhere. */
    val posts: List<TubeCommunityPost> = emptyList(),
    /**
     * The selected tab's shelves, in the order the answer arranged them.
     * Their rows also stand in [items] (the flat walk), so a screen that
     * knows nothing of shelves keeps working; a screen that renders the
     * shelves must not render those rows twice. Empty when the answer
     * serves a plain grid with no shelves in it.
     */
    val shelves: List<TubeExploreShelf> = emptyList(),
)

/**
 * One shelf of an Explore destination: its title (null when YouTube gives
 * none), the rows it holds, and the "see all" door behind it — the browse
 * id and params from the shelf's own endpoint, both read out of the
 * answer. [moreParams] null means the answer published no see-all for
 * this shelf (News clusters its stories that way), so none is offered.
 * A [moreBrowseId] starting "VL" is a playlist, not a grid.
 */
data class TubeExploreShelf(
    val title: String?,
    val items: List<TubeFeedItem>,
    val moreBrowseId: String? = null,
    val moreParams: String? = null,
    val style: TubeExploreShelfStyle = TubeExploreShelfStyle.NORMAL,
)

/**
 * How a shelf stands, the way Flow's shelf parser marks it: an ordinary
 * shelf under its title, or the channel trailer — one video with no
 * title, standing as a single full-width card where the answer put it.
 */
enum class TubeExploreShelfStyle { NORMAL, TRAILER }

/** One choice of a community poll: its text, its share of the votes when YouTube gives one, and its own count text when it gives that instead. */
data class TubePollChoice(
    val text: String,
    val voteRatio: Float?,
    val voteCountText: String?,
    /** The picture of an image poll's choice; null in a text poll. */
    val imageUrl: String?,
)

/**
 * What a community post carries besides its text: several photos (a
 * single-image post is a one-photo gallery, not a separate layout), a
 * poll (shown, never voted on — MH Tube signs into no YouTube account),
 * or a shared video / playlist, which opens its own screen. Null when the
 * attachment is a shape we do not show.
 */
sealed interface TubePostAttachment {
    data class Images(val urls: List<String>) : TubePostAttachment
    data class Poll(val choices: List<TubePollChoice>, val totalVotesText: String?) : TubePostAttachment
    data class SharedVideo(val video: TubeVideo) : TubePostAttachment
    data class SharedPlaylist(val playlist: TubePlaylist) : TubePostAttachment
}

/**
 * One community post: its id (the Ugkx… id behind a /post/ link), the
 * author, the text, the attachment, and the counts YouTube prints. The
 * like count is a display string only — there is no YouTube-side like to
 * make without an account. [commentEndpointParams] is the token the
 * comments call will need when the watch page's comments work lands; the
 * comments themselves are not parsed yet.
 */
data class TubeCommunityPost(
    val id: String,
    val authorName: String,
    val authorChannelId: String?,
    val authorAvatarUrl: String?,
    val text: String,
    val attachment: TubePostAttachment?,
    val likeCountText: String,
    val commentCountText: String,
    val commentEndpointParams: String?,
    val publishedTimeText: String,
)

/** A page of a channel's community posts, with the token for the next page (null = no more pages). */
data class TubeCommunityPage(
    val posts: List<TubeCommunityPost>,
    val continuation: String?,
)

/** What kind of chat line this is — a plain message, a paid one, or a membership note. */
enum class TubeChatKind { TEXT, PAID, MEMBERSHIP }

/**
 * One live-chat line: who wrote it, what they wrote, and the time
 * YouTube prints beside it. Read-only — MH Tube signs into no
 * YouTube account, so there is no chat message to send. A paid
 * line carries its printed amount; a membership line's text is
 * the note YouTube prints. [offsetMs] is set only in chat replay:
 * where in the video the line was written, so the page can show
 * it when playback reaches that place.
 */
data class TubeChatMessage(
    val messageId: String,
    val authorName: String,
    val authorChannelId: String?,
    val authorAvatarUrl: String?,
    val text: String,
    val timestampText: String,
    val kind: TubeChatKind = TubeChatKind.TEXT,
    val amountText: String? = null,
    val badgeText: String? = null,
    val offsetMs: Long? = null,
)

/**
 * One page of live chat (or chat replay): the lines, the token
 * for the next page (null = the chat has ended or the replay is
 * spent), and how long YouTube asks the page to wait before
 * asking again. [seekContinuation] is the replay's seek token,
 * kept for a jump in playback; the page re-seeds from its own
 * seed token today, so it is carried, not yet spent.
 */
data class TubeChatPage(
    val messages: List<TubeChatMessage>,
    val continuation: String?,
    val timeoutMs: Long? = null,
    val seekContinuation: String? = null,
)

