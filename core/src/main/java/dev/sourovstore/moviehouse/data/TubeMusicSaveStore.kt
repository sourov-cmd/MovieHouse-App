package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What a saved collection is: an album page or a playlist page. */
enum class TubeSavedCollectionKind { ALBUM, PLAYLIST }

/**
 * One album or playlist the viewer saved to this phone: the page behind
 * the tap (an album's browse id, a playlist's id), its title, the line
 * under it (artist / owner), its poster, and when it was saved. Saving
 * keeps the door, not a copy of the tracks — opening it asks YouTube
 * again, so a collection whose tracks changed shows what stands now.
 */
data class TubeSavedCollection(
    val kind: TubeSavedCollectionKind,
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val savedAt: Long,
)

/** One liked song with when it was liked — the Sync copy's shape. */
data class TubeLikedSong(
    val song: TubeSong,
    val likedAt: Long,
)

/**
 * MH TUBE — LIKED SONGS + SAVED COLLECTIONS (owner, 2026-12-12 — Music
 * save/liked songs + collection saving)
 * =============================================================================
 * The Music half of "keep this", in the same SharedPreferences +
 * Compose-state style as [TubeLikeStore]: MH Tube signs into no YouTube
 * account, so there is no YouTube-side liked-songs list or library to
 * save into — both live on this phone only, and the screens say so.
 *
 * - Liked songs: the whole [TubeSong] as the row carried it (title,
 *   artist, album, poster, length, and the artist/album browse ids, so
 *   a liked row's names still open their pages) plus when it was liked.
 *   Newest first — that order is real, the time is stored. The full
 *   player's Like toggles it; the Music tab and the Library tab list
 *   them and play them audio-only with the liked list as the queue.
 *   A liked song is NOT a liked Short ([TubeLikeStore]) and NOT a
 *   watch-page reaction ([TubeReactionStore]): three keeps, three
 *   lists, none mixed into another.
 * - Saved collections: an album or a playlist saved from its own page
 *   ([TubeSavedCollection]), newest first, listed on the Music tab and
 *   the Library tab; a tap reopens the page.
 *
 * Both lists are capped ([MAX_LIKED] / [MAX_COLLECTIONS]) with the
 * oldest falling off — a kept list, not an archive, the same rule as
 * the hidden Shorts. One stored entry is its fields joined by [SEP];
 * a field carrying the separator itself is flattened on the way in, so
 * a title can never break its own entry apart.
 *
 * Both lists joined the Sync copy at its version 2 (2026-12-12), liked
 * songs with their liked-at times so the newest-first order survives
 * the move: a union by id, blank fields filled from the other device,
 * this device's own values never overwritten, the newer stamp kept.
 */
object TubeMusicSaveStore {
    private lateinit var sp: SharedPreferences

    /** The liked songs, newest first, as Compose state. */
    var likedSongs: List<TubeSong> by mutableStateOf(emptyList())
        private set

    /** The saved albums and playlists, newest first, as Compose state. */
    var collections: List<TubeSavedCollection> by mutableStateOf(emptyList())
        private set

    // When each liked song was liked, by video id — the order above.
    private var likedAt: Map<String, Long> = emptyMap()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        val liked = sp.getStringSet(K_LIKED, emptySet()).orEmpty()
            .mapNotNull { decodeLiked(it) }
            .sortedByDescending { it.second }
            .distinctBy { it.first.videoId }
            .take(MAX_LIKED)
        likedSongs = liked.map { it.first }
        likedAt = liked.associate { it.first.videoId to it.second }
        collections = sp.getStringSet(K_COLLECTIONS, emptySet()).orEmpty()
            .mapNotNull { decodeCollection(it) }
            .sortedByDescending { it.savedAt }
            .distinctBy { it.kind to it.id }
            .take(MAX_COLLECTIONS)
    }

    fun isLiked(videoId: String): Boolean = likedSongs.any { it.videoId == videoId }

    /** The liked songs with their liked-at times, newest first. */
    fun likedSongsWithTime(): List<TubeLikedSong> =
        likedSongs.map { TubeLikedSong(it, likedAt[it.videoId] ?: 0L) }

    /**
     * Merges another device's liked songs in (the Sync copy, version 2):
     * a song this device has not liked arrives with its liked-at time;
     * a song both devices liked keeps this device's fields, blanks
     * filled from the copy, and the newer liked-at time. Returns how
     * many songs changed this device — the Sync screen's Done summary.
     */
    fun mergeLiked(incoming: List<TubeLikedSong>): Int {
        val before = likedSongsWithTime().associateBy { it.song.videoId }
        val merged = mergeLikedSongs(likedSongsWithTime(), incoming)
        val changed = merged.count { before[it.song.videoId] != it }
        if (changed == 0 && merged.size == before.size) return 0
        likedSongs = merged.map { it.song }
        likedAt = merged.associate { it.song.videoId to it.likedAt }
        persist()
        return changed
    }

    /**
     * Merges another device's saved collections in (the Sync copy,
     * version 2): a collection this device has not saved arrives; one
     * both devices saved keeps this device's fields, blanks filled from
     * the copy, and the newer saved-at time. An album and a playlist
     * with the same id are two collections. Returns how many changed
     * this device — the Sync screen's Done summary.
     */
    fun mergeCollections(incoming: List<TubeSavedCollection>): Int {
        val before = collections.associateBy { it.kind to it.id }
        val merged = mergeSavedCollections(collections, incoming)
        val changed = merged.count { before[it.kind to it.id] != it }
        if (changed == 0 && merged.size == before.size) return 0
        collections = merged
        persist()
        return changed
    }

    /**
     * Likes an unliked song (it stands first), or unlikes a liked one.
     * A blank id likes nothing. Returns whether the song is liked now.
     */
    fun toggleLiked(song: TubeSong): Boolean {
        if (song.videoId.isBlank()) return false
        val liked = toggleLikedInner(song)
        // Love liked songs (Flow): the like mirrors as a love.
        TubeScrobble.enqueueLove(
            song.artist.removeSuffix(" - Topic").trim(),
            song.title, liked, song.videoId,
        )
        return liked
    }

    private fun toggleLikedInner(song: TubeSong): Boolean {
        return if (isLiked(song.videoId)) {
            likedSongs = likedSongs.filterNot { it.videoId == song.videoId }
            likedAt = likedAt - song.videoId
            persist()
            false
        } else {
            val kept = song.copy(title = song.title.ifBlank { "Untitled song" })
            likedSongs = (listOf(kept) + likedSongs).take(MAX_LIKED)
            likedAt = (likedAt + (song.videoId to nextStamp(likedAt.values)))
                .filterKeys { id -> likedSongs.any { it.videoId == id } }
            persist()
            true
        }
    }

    /** Clears every liked song (the settings screen's clear action). */
    fun clearLiked() {
        if (likedSongs.isEmpty()) return
        likedSongs = emptyList()
        likedAt = emptyMap()
        persist()
    }

    fun isSaved(kind: TubeSavedCollectionKind, id: String): Boolean =
        collections.any { it.kind == kind && it.id == id }

    /**
     * Saves an unsaved collection (it stands first), or unsaves a saved
     * one. A blank id saves nothing. Returns whether it is saved now.
     */
    fun toggleCollection(
        kind: TubeSavedCollectionKind,
        id: String,
        title: String,
        subtitle: String,
        thumbnailUrl: String?,
    ): Boolean {
        if (id.isBlank()) return false
        return if (isSaved(kind, id)) {
            collections = collections.filterNot { it.kind == kind && it.id == id }
            persist()
            false
        } else {
            collections = (listOf(
                TubeSavedCollection(
                    kind = kind,
                    id = id,
                    title = title.ifBlank {
                        if (kind == TubeSavedCollectionKind.ALBUM) "Album" else "Playlist"
                    },
                    subtitle = subtitle,
                    thumbnailUrl = thumbnailUrl?.takeIf { it.isNotBlank() },
                    savedAt = nextStamp(collections.map { it.savedAt }),
                ),
            ) + collections).take(MAX_COLLECTIONS)
            persist()
            true
        }
    }

    /** Clears every saved collection (the settings screen's clear action). */
    fun clearCollections() {
        if (collections.isEmpty()) return
        collections = emptyList()
        persist()
    }

    // A stamp strictly past every standing one, so two likes inside the
    // same millisecond still keep their order through a re-init.
    private fun nextStamp(standing: kotlin.collections.Collection<Long>): Long =
        maxOf(System.currentTimeMillis(), (standing.maxOrNull() ?: 0L) + 1)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit()
                .putStringSet(
                    K_LIKED,
                    likedSongs.map { encodeLiked(it, likedAt[it.videoId] ?: 0L) }.toSet(),
                )
                .putStringSet(K_COLLECTIONS, collections.map { encodeCollection(it) }.toSet())
                .apply()
        }
    }

    private fun clean(field: String): String = field.replace(SEP, " ")

    private fun encodeLiked(song: TubeSong, at: Long): String = listOf(
        song.videoId, clean(song.title), clean(song.artist), clean(song.album ?: ""),
        clean(song.thumbnailUrl ?: ""), clean(song.durationText ?: ""),
        clean(song.artistBrowseId ?: ""), clean(song.albumBrowseId ?: ""),
        at.toString(),
    ).joinToString(SEP)

    private fun decodeLiked(raw: String): Pair<TubeSong, Long>? {
        val parts = raw.split(SEP)
        if (parts.size != 9 || parts[0].isBlank()) return null
        val at = parts[8].toLongOrNull() ?: return null
        return TubeSong(
            videoId = parts[0],
            title = parts[1],
            artist = parts[2],
            album = parts[3].takeIf { it.isNotBlank() },
            thumbnailUrl = parts[4].takeIf { it.isNotBlank() },
            durationText = parts[5].takeIf { it.isNotBlank() },
            artistBrowseId = parts[6].takeIf { it.isNotBlank() },
            albumBrowseId = parts[7].takeIf { it.isNotBlank() },
        ) to at
    }

    private fun encodeCollection(c: TubeSavedCollection): String = listOf(
        c.kind.name, c.id, clean(c.title), clean(c.subtitle),
        clean(c.thumbnailUrl ?: ""), c.savedAt.toString(),
    ).joinToString(SEP)

    private fun decodeCollection(raw: String): TubeSavedCollection? {
        val parts = raw.split(SEP)
        if (parts.size != 6 || parts[1].isBlank()) return null
        val kind = TubeSavedCollectionKind.entries.firstOrNull { it.name == parts[0] }
            ?: return null
        val at = parts[5].toLongOrNull() ?: return null
        return TubeSavedCollection(
            kind = kind,
            id = parts[1],
            title = parts[2],
            subtitle = parts[3],
            thumbnailUrl = parts[4].takeIf { it.isNotBlank() },
            savedAt = at,
        )
    }

    private const val PREF = "mh_tube_music_saves"
    private const val K_LIKED = "liked_songs"
    private const val K_COLLECTIONS = "saved_collections"
    internal const val MAX_LIKED = 500
    internal const val MAX_COLLECTIONS = 200
    /** A separator no title, name or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}

/**
 * The liked-songs merge itself, pure so the Sync codec's plan counts
 * exactly what [TubeMusicSaveStore.mergeLiked] would change: a union by
 * video id, this device's fields standing with blanks (and the generic
 * "Untitled song") filled from the copy, the newer liked-at kept,
 * newest first, capped like the store itself.
 */
fun mergeLikedSongs(
    current: List<TubeLikedSong>,
    incoming: List<TubeLikedSong>,
): List<TubeLikedSong> {
    val merged = LinkedHashMap<String, TubeLikedSong>()
    current.forEach { entry ->
        if (entry.song.videoId.isNotBlank()) merged.putIfAbsent(entry.song.videoId, entry)
    }
    incoming.forEach { entry ->
        val song = entry.song
        if (song.videoId.isBlank()) return@forEach
        val ours = merged[song.videoId]
        merged[song.videoId] = if (ours == null) {
            TubeLikedSong(
                song.copy(title = song.title.ifBlank { "Untitled song" }),
                entry.likedAt,
            )
        } else {
            TubeLikedSong(
                ours.song.copy(
                    title = if (ours.song.title.isBlank() ||
                        ours.song.title == "Untitled song"
                    ) {
                        song.title.ifBlank { ours.song.title }
                    } else {
                        ours.song.title
                    },
                    artist = ours.song.artist.ifBlank { song.artist },
                    album = ours.song.album?.takeIf { it.isNotBlank() } ?: song.album,
                    thumbnailUrl = ours.song.thumbnailUrl?.takeIf { it.isNotBlank() }
                        ?: song.thumbnailUrl,
                    durationText = ours.song.durationText?.takeIf { it.isNotBlank() }
                        ?: song.durationText,
                    artistBrowseId = ours.song.artistBrowseId?.takeIf { it.isNotBlank() }
                        ?: song.artistBrowseId,
                    albumBrowseId = ours.song.albumBrowseId?.takeIf { it.isNotBlank() }
                        ?: song.albumBrowseId,
                    isVideo = ours.song.isVideo || song.isVideo,
                ),
                maxOf(ours.likedAt, entry.likedAt),
            )
        }
    }
    return merged.values.sortedByDescending { it.likedAt }
        .take(TubeMusicSaveStore.MAX_LIKED)
}

/**
 * The saved-collections merge itself, pure for the same reason as
 * [mergeLikedSongs]: a union by (kind, id), this device's fields
 * standing with blanks (and the generic "Album" / "Playlist") filled
 * from the copy, the newer saved-at kept, newest first, capped.
 */
fun mergeSavedCollections(
    current: List<TubeSavedCollection>,
    incoming: List<TubeSavedCollection>,
): List<TubeSavedCollection> {
    val merged = LinkedHashMap<Pair<TubeSavedCollectionKind, String>, TubeSavedCollection>()
    current.forEach { entry ->
        if (entry.id.isNotBlank()) merged.putIfAbsent(entry.kind to entry.id, entry)
    }
    incoming.forEach { entry ->
        if (entry.id.isBlank()) return@forEach
        val generic = if (entry.kind == TubeSavedCollectionKind.ALBUM) "Album" else "Playlist"
        val ours = merged[entry.kind to entry.id]
        merged[entry.kind to entry.id] = if (ours == null) {
            entry.copy(title = entry.title.ifBlank { generic })
        } else {
            ours.copy(
                title = if (ours.title.isBlank() || ours.title == generic) {
                    entry.title.ifBlank { ours.title }
                } else {
                    ours.title
                },
                subtitle = ours.subtitle.ifBlank { entry.subtitle },
                thumbnailUrl = ours.thumbnailUrl?.takeIf { it.isNotBlank() }
                    ?: entry.thumbnailUrl,
                savedAt = maxOf(ours.savedAt, entry.savedAt),
            )
        }
    }
    return merged.values.sortedByDescending { it.savedAt }
        .take(TubeMusicSaveStore.MAX_COLLECTIONS)
}
