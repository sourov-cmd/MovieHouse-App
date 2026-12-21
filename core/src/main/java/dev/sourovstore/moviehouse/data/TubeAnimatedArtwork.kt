package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * MH TUBE — ANIMATED ARTWORK (Music re-audit)
 * =============================================================================
 * Motion artwork for the full music player: Apple Music's album loop, a
 * song's Spotify Canvas, or the album loop with the Canvas behind it —
 * Flow's arrangement (its settings and player behaviour were studied; its
 * GPL code was not copied — this is our own implementation).
 *
 * The loops come from the public artwork service Flow also asks
 * (artwork.boidu.dev, beside the BetterLyrics lyrics API): it returns
 * Apple Music's loops for an album, or matches and looks up a song's
 * Canvas itself, so nothing is sent to Spotify from here and no account
 * is needed anywhere. A lookup sends only the song's title, artist,
 * album and length. Each album (and each song, for Canvas) is asked
 * about once and the answer — loop or none — is kept on this phone for
 * days, as the service asks of its clients; a lookup that could not
 * reach the service is never kept as a miss.
 *
 * A row with no album (usually a music video) is asked about again
 * under its song version's album, found through our own music search.
 * Apple often holds several releases of a song and the service can land
 * on one with no loop, so a remaining miss looks the song up in Apple's
 * public catalog search and asks about its other releases — only
 * releases named like the song or its album, never a compilation that
 * merely carries the song (its artwork would be worse than none).
 *
 * Off by default (the settings switch), so a phone that never turns it
 * on never asks the service anything and the poster stands as before.
 */

/** One motion-artwork loop: Apple's square and tall cuts, or a Canvas (one size, both). */
data class TubeArtworkLoop(
    val squareUrl: String?,
    val tallUrl: String?,
    val isCanvas: Boolean = false,
) {
    /** The cut for the space it plays in; a tall space falls back to the square cut. */
    fun urlFor(tallSpace: Boolean): String? = if (tallSpace) tallUrl ?: squareUrl else squareUrl

    companion object {
        fun canvas(url: String): TubeArtworkLoop = TubeArtworkLoop(url, url, isCanvas = true)
    }
}

/** One song row from Apple's public catalog search, as much of it as the match needs. */
data class TubeCatalogSong(
    val trackName: String?,
    val artistName: String?,
    val collectionId: Long?,
    val collectionName: String?,
    val collectionArtistName: String?,
    val trackCount: Int = 0,
)

/**
 * The matching decisions, pure and checked directly: which artist stands
 * for a row, which titles are asked about, whether an answer is really
 * this song, which other releases are worth asking about, how an answer
 * is kept, and how sharp a loop may get.
 */
object TubeArtworkMatch {

    /** Recommendations name every artist in one string; the first name stands for the row. */
    fun firstArtist(artist: String): String =
        artist.split(ARTIST_SEPARATOR).map(String::trim).firstOrNull(String::isNotEmpty)
            ?.removeSuffix(TOPIC_SUFFIX)?.trim()
            ?: artist.removeSuffix(TOPIC_SUFFIX).trim()

    /** The title without brackets or a featured-artist tail: "Song (feat. X)" -> "Song". */
    fun baseTitle(title: String): String {
        var cut = title
        for (mark in listOf(" (", " [", " feat.", " feat ", " ft.", " ft ", " featuring ")) {
            val at = cut.lowercase().indexOf(mark)
            if (at > 0) cut = cut.substring(0, at)
        }
        return cut.trim().ifBlank { title.trim() }
    }

    /** A title as a match key: brackets and featured tails off, plain words only. */
    fun titleKey(title: String): String = words(baseTitle(title))

    /** An artist as a match key: the first credited name, plain words only. */
    fun artistKey(artist: String): String = words(firstArtist(artist))

    private fun words(text: String): String =
        text.lowercase()
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")

    /**
     * Whether an answer is this song: the same title (brackets and
     * featured tails do not make a different song) by an artist whose
     * name carries the row's first artist. Anything else is another
     * song's artwork, which is worse than the plain poster.
     */
    fun accepts(song: TubeSong, answerName: String?, answerArtist: String?): Boolean {
        if (answerName.isNullOrBlank() || answerArtist.isNullOrBlank()) return false
        if (titleKey(answerName) != titleKey(song.title)) return false
        val mine = artistKey(song.artist)
        return mine.isNotEmpty() && words(answerArtist).contains(mine)
    }

    /** The titles asked about, in order: as titled, then the base title, each once. */
    fun queryTitles(song: TubeSong): List<String> =
        listOf(song.title.trim(), baseTitle(song.title))
            .filter(String::isNotBlank)
            .distinct()

    /** An album's loop belongs to the album, so every song on it shares one answer. */
    fun albumKey(song: TubeSong): String {
        val release = song.album?.takeIf(String::isNotBlank) ?: song.title
        return "${artistKey(song.artist)}|${titleKey(release)}"
    }

    /** A Canvas belongs to one song, so each song is asked about and kept on its own. */
    fun canvasKey(song: TubeSong): String =
        "canvas:${artistKey(song.artist)}|${titleKey(song.title)}"

    /** "3:45" -> 225, "1:02:03" -> 3723; anything else -> 0 (the length is left out). */
    fun durationSeconds(durationText: String?): Int {
        val parts = durationText?.trim()?.split(":") ?: return 0
        if (parts.size !in 2..3) return 0
        val numbers = parts.map { it.toIntOrNull() ?: return 0 }
        if (numbers.any { it < 0 }) return 0
        return numbers.fold(0) { acc, part -> acc * 60 + part }
    }

    /**
     * The other Apple releases worth asking about after the song's own
     * album had no loop, best first: the same song by the same artist,
     * on a release named like the song or its album, not a Various
     * Artists compilation, and — unless the song itself is a version
     * (remix, live, acoustic…) — not a version release either. At most
     * two, and never one already asked about.
     */
    fun otherReleaseIds(song: TubeSong, catalog: List<TubeCatalogSong>, asked: Set<String>): List<String> {
        val related = nameWords(song.album.orEmpty()) + nameWords(song.title)
        val songIsVersion = VERSION_WORDS.containsMatchIn(song.title)
        return catalog.asSequence()
            .filter { accepts(song, it.trackName, it.artistName) }
            .filter { it.collectionId != null && it.collectionId.toString() !in asked }
            .filter { !it.collectionArtistName.equals(VARIOUS_ARTISTS, ignoreCase = true) }
            .filter { nameWords(it.collectionName.orEmpty()).any(related::contains) }
            .filter { songIsVersion || !VERSION_WORDS.containsMatchIn(it.collectionName.orEmpty()) }
            .distinctBy { it.collectionId }
            .sortedWith(
                compareBy(
                    { it.collectionName.orEmpty().endsWith(SINGLE_SUFFIX, ignoreCase = true) },
                    { -it.trackCount },
                ),
            )
            .map { it.collectionId.toString() }
            .take(MAX_OTHER_RELEASES)
            .toList()
    }

    private fun nameWords(name: String): Set<String> =
        titleKey(name).split(" ")
            .filter { it.length >= 2 && it !in COMMON_WORDS }
            .toSet()

    /**
     * How sharp an Apple loop may get, capped on its width. Auto sizes
     * the loop to the space it plays in (never past the High cap — the
     * largest loops cost over 20 Mbps for a picture behind the
     * controls); the fixed picks take the best loop under their cap.
     * A Canvas comes in one size and is never capped.
     */
    fun qualityMaxWidth(pick: String, viewportPx: Int): Int = when (pick) {
        TubeSettingsStore.ARTWORK_QUALITY_LOW -> 500
        TubeSettingsStore.ARTWORK_QUALITY_MEDIUM -> 800
        TubeSettingsStore.ARTWORK_QUALITY_HIGH -> 1080
        else -> viewportPx.coerceIn(400, 1080)
    }

    /** A kept answer: the loop (null = none), and when it was asked. */
    data class Kept(val loop: TubeArtworkLoop?, val atMs: Long)

    fun encode(kept: Kept): String = when {
        kept.loop == null -> "${kept.atMs}|miss"
        kept.loop.isCanvas -> "${kept.atMs}|canvas|${kept.loop.squareUrl.orEmpty()}"
        else -> "${kept.atMs}|${kept.loop.squareUrl.orEmpty()}|${kept.loop.tallUrl.orEmpty()}"
    }

    /** Anything unreadable reads as nothing kept, so the album is asked once more. */
    fun decode(stored: String): Kept? {
        val parts = stored.split("|")
        val atMs = parts.firstOrNull()?.toLongOrNull() ?: return null
        return when {
            parts.size == 2 && parts[1] == "miss" -> Kept(null, atMs)
            parts.size == 3 && parts[1] == "canvas" ->
                parts[2].takeIf(String::isNotEmpty)?.let { Kept(TubeArtworkLoop.canvas(it), atMs) }
            parts.size == 3 -> {
                val square = parts[1].ifEmpty { null }
                val tall = parts[2].ifEmpty { null }
                if (square == null && tall == null) null else Kept(TubeArtworkLoop(square, tall), atMs)
            }
            else -> null
        }
    }

    /** A found loop is kept a fortnight; a miss only days, so a new loop can still land. */
    fun isFresh(kept: Kept, nowMs: Long): Boolean {
        val ttl = if (kept.loop != null) FOUND_TTL_MS else MISS_TTL_MS
        return nowMs - kept.atMs < ttl
    }

    private const val FOUND_TTL_MS = 14L * 24 * 60 * 60 * 1000
    private const val MISS_TTL_MS = 3L * 24 * 60 * 60 * 1000
    private const val TOPIC_SUFFIX = " - Topic"
    private const val VARIOUS_ARTISTS = "Various Artists"
    private const val SINGLE_SUFFIX = "- Single"
    private const val MAX_OTHER_RELEASES = 2
    private val ARTIST_SEPARATOR = Regex("\\s*[,/&]\\s*")
    private val VERSION_WORDS = Regex(
        "(?i)\\b(remix|live|acoustic|instrumental|karaoke|sped up|slowed|reverb|cover|version)\\b",
    )
    private val COMMON_WORDS = setOf(
        "the", "and", "for", "with", "from", "album", "single", "ep", "deluxe", "edition",
    )
}

/**
 * The lookup itself: asks the artwork service (and Apple's public
 * catalog search for other releases), keeps every answer on this phone,
 * and hands the full player the loop for the song now playing.
 */
object TubeAnimatedArtwork {
    private lateinit var sp: SharedPreferences

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .tubeProxy()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    /**
     * The loop [source] has for [song]: its album's Apple loop, its
     * Spotify Canvas, or with Both the album's loop first and the
     * Canvas behind it. Null when there is none. Throws when the
     * service could not answer — that is not a miss and is not kept.
     */
    suspend fun loopFor(song: TubeSong, source: String): TubeArtworkLoop? {
        val track = if (song.album.equals(UNKNOWN_ALBUM, ignoreCase = true)) {
            song.copy(album = null)
        } else {
            song
        }
        val album = if (source != TubeSettingsStore.ARTWORK_SOURCE_CANVAS) {
            remembered(TubeArtworkMatch.albumKey(track)) { lookUpAlbum(track) }
        } else {
            null
        }
        return when {
            album != null || source == TubeSettingsStore.ARTWORK_SOURCE_APPLE -> album
            else -> remembered(TubeArtworkMatch.canvasKey(track)) { lookUpCanvas(track) }
        }
    }

    /** Drops [song]'s kept answers, for a loop that no longer plays. */
    fun forget(song: TubeSong) {
        if (!::sp.isInitialized) return
        sp.edit()
            .remove(TubeArtworkMatch.albumKey(song))
            .remove(TubeArtworkMatch.canvasKey(song))
            .apply()
    }

    private suspend fun remembered(
        key: String,
        answer: suspend () -> TubeArtworkLoop?,
    ): TubeArtworkLoop? {
        if (::sp.isInitialized) {
            sp.getString(key, null)?.let(TubeArtworkMatch::decode)
                ?.takeIf { TubeArtworkMatch.isFresh(it, System.currentTimeMillis()) }
                ?.let { return it.loop }
        }
        val loop = answer()
        if (::sp.isInitialized) {
            val edit = sp.edit()
                .putString(key, TubeArtworkMatch.encode(TubeArtworkMatch.Kept(loop, System.currentTimeMillis())))
            // Keep the store bounded: the oldest answers fall off.
            val all = sp.all
            val overflow = all.size + 1 - MAX_ENTRIES
            if (overflow > 0) {
                all.entries
                    .filter { it.key != key }
                    .sortedBy {
                        (it.value as? String)?.substringBefore("|")?.toLongOrNull() ?: 0L
                    }
                    .take(overflow)
                    .forEach { edit.remove(it.key) }
            }
            edit.apply()
        }
        return loop
    }

    private suspend fun lookUpAlbum(song: TubeSong): TubeArtworkLoop? {
        val asked = mutableSetOf<String>()
        askAlbum(song, asked)?.let { return it }
        val version = albumVersion(song)
        version?.let { askAlbum(it, asked) }?.let { return it }
        return askOtherReleases(version ?: song, asked)
    }

    /** Asks the service about this song's album, title as titled then base title. */
    private suspend fun askAlbum(song: TubeSong, asked: MutableSet<String>): TubeArtworkLoop? {
        for (title in TubeArtworkMatch.queryTitles(song)) {
            val params = buildMap {
                put("s", title)
                put("a", TubeArtworkMatch.firstArtist(song.artist))
                song.album?.takeIf(String::isNotBlank)?.let { put("al", it) }
                TubeArtworkMatch.durationSeconds(song.durationText)
                    .takeIf { it > 0 }?.let { put("d", it.toString()) }
                put("storefront", storefront())
            }
            val answer = get(ENDPOINT, params)
            if (TubeArtworkMatch.accepts(song, answer.str("name"), answer.str("artist"))) {
                answer.str("albumId")?.let(asked::add)
                loopFrom(answer)?.let { return it }
            }
        }
        return null
    }

    /**
     * A row with no album is usually a music video, which runs longer
     * than its song; the song version's album is the one the song was
     * released on, so it is asked about under that instead.
     */
    private suspend fun albumVersion(song: TubeSong): TubeSong? {
        if (!song.album.isNullOrBlank()) return null
        val query = "${TubeArtworkMatch.baseTitle(song.title)} ${TubeArtworkMatch.firstArtist(song.artist)}"
        val found = TubeClient.musicSearch(query)?.songs.orEmpty()
        return found.firstOrNull {
            !it.album.isNullOrBlank() && TubeArtworkMatch.accepts(song, it.title, it.artist)
        }?.let { song.copy(title = it.title, album = it.album, durationText = it.durationText) }
    }

    private suspend fun askOtherReleases(song: TubeSong, asked: Set<String>): TubeArtworkLoop? {
        val term = "${TubeArtworkMatch.baseTitle(song.title)} ${TubeArtworkMatch.firstArtist(song.artist)}"
        val catalog = searchCatalog(term)
        for (albumId in TubeArtworkMatch.otherReleaseIds(song, catalog, asked)) {
            val answer = get(ENDPOINT, mapOf("id" to albumId, "storefront" to storefront()))
            loopFrom(answer)?.let { return it }
        }
        return null
    }

    /**
     * The song's Canvas. The full title is sent as it shows — the
     * service does its own matching, and a full title keeps a remix
     * from matching the original. A music video runs longer than its
     * song, so a miss is asked once more under the song version.
     */
    private suspend fun lookUpCanvas(song: TubeSong): TubeArtworkLoop? {
        canvasOf(song)?.let { return it }
        val version = albumVersion(song) ?: return null
        return canvasOf(version)
    }

    private suspend fun canvasOf(song: TubeSong): TubeArtworkLoop? {
        val params = buildMap {
            put("s", song.title)
            put("a", TubeArtworkMatch.firstArtist(song.artist))
            song.album?.takeIf(String::isNotBlank)?.let { put("al", it) }
            TubeArtworkMatch.durationSeconds(song.durationText)
                .takeIf { it > 0 }?.let { put("d", it.toString()) }
        }
        val answer = get(CANVAS_ENDPOINT, params)
        val url = answer.str("videoUrl")?.takeIf { it.startsWith("https://") }
        return if (answer.str("trackId") != null && url != null) {
            TubeArtworkLoop.canvas(url)
        } else {
            null
        }
    }

    private fun loopFrom(answer: JsonObject): TubeArtworkLoop? {
        val square = answer.str("animated")?.takeIf(String::isNotBlank)
        val tall = answer.str("animatedVertical")?.takeIf(String::isNotBlank)
        return if (square == null && tall == null) null else TubeArtworkLoop(square, tall)
    }

    private suspend fun searchCatalog(term: String): List<TubeCatalogSong> {
        val answer = get(
            CATALOG_SEARCH,
            mapOf(
                "term" to term,
                "entity" to "song",
                "country" to storefront(),
                "limit" to "25",
            ),
        )
        val results = answer["results"] as? JsonArray ?: return emptyList()
        return results.mapNotNull { element ->
            val row = element as? JsonObject ?: return@mapNotNull null
            TubeCatalogSong(
                trackName = row.str("trackName"),
                artistName = row.str("artistName"),
                collectionId = (row["collectionId"] as? JsonPrimitive)?.content?.toLongOrNull(),
                collectionName = row.str("collectionName"),
                collectionArtistName = row.str("collectionArtistName"),
                trackCount = (row["trackCount"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
            )
        }
    }

    private fun storefront(): String =
        Locale.getDefault().country.lowercase().ifBlank { "us" }

    private fun JsonObject.str(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private suspend fun get(endpoint: String, params: Map<String, String>): JsonObject =
        withContext(Dispatchers.IO) {
            val url = endpoint.toHttpUrl().newBuilder()
                .apply { params.forEach { (name, value) -> addQueryParameter(name, value) } }
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("artwork service answered ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                json.parseToJsonElement(body) as? JsonObject
                    ?: throw IOException("artwork service answered something unreadable")
            }
        }

    private const val PREF = "mh_tube_artwork"
    private const val ENDPOINT = "https://artwork.boidu.dev/"
    private const val CANVAS_ENDPOINT = "https://artwork.boidu.dev/canvas"
    private const val CATALOG_SEARCH = "https://itunes.apple.com/search"
    private const val UNKNOWN_ALBUM = "Unknown Album"
    private const val MAX_ENTRIES = 600
}
