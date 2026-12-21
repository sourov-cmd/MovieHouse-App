package dev.sourovstore.moviehouse.download

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything a downloaded film needs in order to exist without the network.
 * =============================================================================
 * A download outlives the screen that started it, the app process, and often the source
 * sheet it came from (signed CDN URLs are dead within the hour). So the shelf cannot ask a
 * server what a download is — it has to carry its own description, and Media3 gives every
 * `DownloadRequest` a `data` field for exactly that. This is what goes in it.
 *
 * `chosenHeight` and `chosenLang` are the viewer's actual choice, kept so the Downloads
 * shelf can state what was taken and the offline player can be checked against it. That
 * check is the whole point: the owner's rule is that what a viewer picks is what a viewer
 * gets, so the app has to be able to compare the two rather than promise.
 */
@Serializable
data class DownloadMeta(
    val title: String = "",
    val poster: String? = null,
    val type: String = "movie",
    val tmdbId: Int = 0,
    /**
     * MovieBox's own subject id, for a title that exists in their catalogue and not in
     * TMDB's. Such a title's `tmdbId` is a negative placeholder handed out at run time, so
     * it is different on the next app start — anything that has to survive a restart (the
     * download's own id, and re-resolving a signed URL that has expired) uses this instead.
     */
    val mbId: String = "",
    val season: Int? = null,
    val episode: Int? = null,
    val episodeTitle: String? = null,
    /** The sheet entry this came from, so a broken download can be re-resolved. */
    val sourceId: String = "",
    val provider: String = "",
    val sourceType: String = "",
    /** Picture size the viewer chose, in lines. 0 when the file offers only one. */
    val chosenHeight: Int = 0,
    /** Audio language the viewer chose, as a code. Blank when the file has one track. */
    val chosenLang: String = "",
    val chosenLangLabel: String = "",
    /**
     * Caption languages the viewer ticked in the sheet, in the order they were ticked.
     *
     * Kept in the download itself because the offline player's opening choice has to be
     * the choice made HERE, not the app-wide subtitle default: until this was recorded
     * (2026-11-06) the tick was fetched and saved beside the video but never selected,
     * so a downloaded episode started with subtitles OFF even for a viewer who had
     * explicitly ticked a language - and with app subtitles set to "Off", always.
     * Downloads written by older builds carry none and fall back to the app default.
     */
    val chosenSubLangs: List<String> = emptyList(),
    /** From the manifest's own numbers, so the shelf can say roughly how big it will be. */
    val estimatedBytes: Long = 0,
    val durationSec: Int = 0,
    val headers: Map<String, String> = emptyMap(),
    val createdAt: Long = 0,
    /**
     * MH Tube downloads (type "tube", night queue 1): the YouTube video id
     * and its channel, so a dead signed URL can be revived from a fresh
     * player answer and the Library row can name the channel offline.
     * Blank on every MovieHouse download; older builds ignore the fields.
     */
    val tubeVideoId: String = "",
    val tubeChannel: String = "",
    /**
     * MH Tube playlist download (Download all): the playlist this copy was
     * taken as part of, its title, and how many videos the list held when
     * it was taken — so the Downloads page can stand the playlist as one
     * item ("N of M downloaded") the way Flow's collections shelf does.
     * Blank/0 on a single-video download; older builds ignore the fields.
     */
    val tubeCollectionId: String = "",
    val tubeCollectionTitle: String = "",
    val tubeCollectionTotal: Int = 0,
    /**
     * MH Tube tag fields (Flow embeds the same kinds in the file):
     * the channel id, the description capped at Flow's 2000 chars,
     * and the view count at download time, so the exported file
     * can name where it came from. Blank/0 on older downloads.
     */
    val tubeChannelId: String = "",
    val tubeDescription: String = "",
    val tubeViewCount: Long = 0,
    /** The video's chapters as one compact JSON list
     *  [{title,startSeconds}], Flow's chapters tag; blank
     *  when the download started without a chapter list. */
    val tubeChapters: String = "",
    /** The song's album name for the file's album tag, as
     *  Flow embeds it; blank on video downloads and when
     *  the song carried no album. */
    val tubeAlbum: String = "",
    /** The song's synced lyrics as LRC text, looked up once
     *  at download and kept here so a retry never asks again,
     *  as Flow stores them with the request; blank on video
     *  downloads and when no lyrics were found. */
    val tubeLyrics: String = "",
) {
    /** "Mirzapur · S2 E4" or just the film's name. What the shelf shows as a heading. */
    val display: String
        get() = if (type == "tv" && season != null && episode != null) {
            "$title · S$season E$episode"
        } else title

    fun toBytes(): ByteArray = JSON.encodeToString(serializer(), this).toByteArray()

    companion object {
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        /** A download written by an older build, or corrupted, must never crash the shelf. */
        fun fromBytes(data: ByteArray?): DownloadMeta? {
            if (data == null || data.isEmpty()) return null
            return runCatching { JSON.decodeFromString(serializer(), String(data)) }.getOrNull()
        }
    }
}
