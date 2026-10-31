package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.account.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The same download shelf on every phone the account signs in on.
 * =============================================================================
 * 1.0.9 made a download belong to an account on the phone it was taken on. What it could
 * not do was tell a *second* phone that the download exists at all, because nothing about
 * a download ever left the device. That is what this file adds.
 *
 * The rule that does not change: **the video file itself never travels.** Bytes go from
 * the source's CDN to one phone and stay there — no copy passes through our servers, and
 * a file on one phone cannot appear on another. What travels is the short list of *what*
 * was downloaded: film, episode, quality, size, which phone holds it, and when it expires.
 * Signing in on a new phone therefore shows the shelf, and each row can be taken here with
 * one tap, exactly as the big platforms do it.
 *
 * Three server routes carry it (`gateway/account/downloads.js`):
 *   `POST /v1/downloads/register`  this phone's finished downloads (any container)
 *   `GET  /v1/downloads`           the account's whole shelf, all phones
 *   `POST /v1/downloads/forget`    a download was deleted from this phone
 *
 * Everything here is best-effort by design: offline, signed out, or a server that says no
 * changes nothing on the phone. The local shelf in [DownloadShelf] stays the source of
 * truth for what plays, so a sync failure can never cost a viewer a film.
 */
@Serializable
data class ShelfRow(
    val id: String = "",
    val type: String = "movie",
    val tmdb_id: Int = 0,
    val season: Int? = null,
    val episode: Int? = null,
    val quality: String? = null,
    val container: String? = null,
    val title: String? = null,
    val poster: String? = null,
    val size_bytes: Long? = null,
    val completed: Long? = null,
    val expires: Long? = null,
    val device_id: String? = null,
    val device_name: String? = null,
    val mine: Boolean = false,
    val daysLeft: Int? = null,
    /** 1.2.49: "<subjectId>|<detailPath>" of a MovieBox title (negative id), so this phone can open it. */
    val mb_ref: String? = null,
)

@Serializable
data class ShelfResponse(
    val ok: Boolean = false,
    val deviceId: String? = null,
    val keepDays: Int = ShelfRules.KEEP_DAYS,
    val downloads: List<ShelfRow> = emptyList(),
    val here: Int = 0,
    val elsewhere: Int = 0,
    val used: Int = 0,
    val max: Int = 0,
    val totalBytes: Long = 0,
)

/**
 * The decisions, with no Android and no network in them, so they can be tested for real
 * (`DownloadSyncTest`) instead of being trusted.
 */
object SyncRules {

    /** What counts as \"the same thing\" on two different phones. */
    fun key(type: String, tmdbId: Int, season: Int?, episode: Int?): String =
        listOf(type.lowercase(), tmdbId.toString(), (season ?: 0).toString(), (episode ?: 0).toString())
            .joinToString(":")

    fun key(row: ShelfRow): String = key(row.type, row.tmdb_id, row.season, row.episode)

    /**
     * What to offer on this phone: rows the account has somewhere else and this phone does
     * not have. One row per title/episode — if it sits on two other phones, it is still one
     * offer, and the newest one wins so the quality shown is the quality most recently taken.
     */
    fun elsewhere(rows: List<ShelfRow>, localKeys: Set<String>): List<ShelfRow> =
        rows.asSequence()
            // A MovieBox title (negative id) is offered only when it carries its reference: without it
            // this phone could not open the title (1.2.49; before, MovieBox downloads were never synced).
            .filter { !it.mine && (it.tmdb_id > 0 || (it.tmdb_id < 0 && mbRefParts(it.mb_ref) != null)) && key(it) !in localKeys }
            .sortedByDescending { it.completed ?: 0L }
            .distinctBy { key(it) }
            .toList()

    /** One line of \"where is it\" for a row that is not on this phone. */
    fun whereText(row: ShelfRow): String {
        val phone = row.device_name?.takeIf { it.isNotBlank() } ?: "your other phone"
        return "On $phone"
    }

    /** \"Breaking Bad · S2E4\" — the name a viewer recognises. */
    fun titleText(row: ShelfRow): String {
        val name = row.title?.takeIf { it.isNotBlank() } ?: "Title ${row.tmdb_id}"
        val se = if (row.type == "tv" && (row.season != null || row.episode != null))
            " · S${row.season ?: 1}E${row.episode ?: 1}" else ""
        return name + se
    }

    /** \"1080p · 1.4 GB\" — blank parts are simply left out, never guessed.
     *  The size wording is the shelf's own [sizeText], so one film reads the same
     *  everywhere in the app. */
    fun detailText(row: ShelfRow): String =
        listOfNotNull(
            row.quality?.takeIf { it.isNotBlank() },
            sizeText(row.size_bytes),
        ).joinToString("  ·  ")

    /** What one phone tells the server about one finished download. */
    data class Sent(
        val type: String,
        val tmdbId: Int,
        val season: Int?,
        val episode: Int?,
        val title: String,
        val poster: String?,
        val quality: String?,
        val container: String?,
        val sizeBytes: Long,
        val completedAt: Long,
        /** "<subjectId>|<detailPath>" for a MovieBox title, else null. */
        val mbRef: String? = null,
    ) {
        fun localKey(): String = key(type, tmdbId, season, episode)
    }

    private fun q(s: String?): String =
        if (s == null) "null"
        else "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

    /** `{"items":[…]}` — hand-built so the request has no surprises in it. */
    fun registerBody(items: List<Sent>): String {
        val body = items.take(200).joinToString(",") { s ->
            "{\"type\":${q(s.type)},\"id\":${s.tmdbId}," +
                (if (s.season != null) "\"season\":${s.season}," else "") +
                (if (s.episode != null) "\"episode\":${s.episode}," else "") +
                "\"title\":${q(s.title.take(200))},\"poster\":${q(s.poster)}," +
                "\"quality\":${q(s.quality)},\"container\":${q(s.container)}," +
                "\"sizeBytes\":${s.sizeBytes},\"completedAt\":${s.completedAt}" +
                (if (s.mbRef != null) ",\"mbRef\":${q(s.mbRef)}" else "") + "}"
        }
        return "{\"items\":[$body]}"
    }

    /** "<subjectId>|<detailPath>" → (subjectId, detailPath), or null when it is not one. */
    fun mbRefParts(ref: String?): Pair<String, String>? {
        if (ref.isNullOrBlank()) return null
        val sid = ref.substringBefore('|')
        if (sid.isBlank() || !sid.all { it.isLetterOrDigit() || it == '-' || it == '_' }) return null
        return sid to ref.substringAfter('|', "")
    }

    /**
     * The card a MovieBox row from another phone opens with. A MovieBox title has no TMDB page,
     * so its own page needs the subject and path on a card (the same way a shared link opens);
     * the bare number alone made the title page answer "HTTP 404" (lab, 2026-10-13).
     */
    fun mbCardOf(row: ShelfRow): dev.sourovstore.moviehouse.data.Card? {
        if (row.tmdb_id >= 0) return null
        val (sid, path) = mbRefParts(row.mb_ref) ?: return null
        return dev.sourovstore.moviehouse.data.Card(
            id = row.tmdb_id, type = if (row.type == "tv") "tv" else "movie", title = row.title.orEmpty(),
            poster = row.poster, posterHi = row.poster, backdrop = row.poster,
            source = "moviebox", mbId = sid, mbPath = path,
        )
    }

    fun mbRefOf(subjectId: String, detailPath: String?): String? =
        subjectId.takeIf { s -> s.isNotBlank() && s.length <= 40 && s.all { it.isLetterOrDigit() || it == '-' || it == '_' } }
            ?.let { it + "|" + detailPath.orEmpty().filter { c -> c.isLetterOrDigit() || c in "-_.~%/" }.take(200) }

    fun forgetBody(type: String, tmdbId: Int, season: Int?, episode: Int?, allDevices: Boolean): String =
        "{\"type\":${q(type)},\"id\":$tmdbId," +
            (if (season != null) "\"season\":$season," else "") +
            (if (episode != null) "\"episode\":$episode," else "") +
            "\"allDevices\":$allDevices}"
}

@UnstableApi
object DownloadSync {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** Rows this account holds on its other phones, ready to be taken here. */
    var elsewhere by mutableStateOf<List<ShelfRow>>(emptyList()); private set

    /** How many of the account's downloads live on this phone, as the server counts them. */
    var here by mutableStateOf(0); private set

    var syncing by mutableStateOf(false); private set
    var lastSyncAt by mutableStateOf(0L); private set
    var revision by mutableStateOf(0); private set

    /** Everything this phone can prove it has: finished, owned by the viewer, still valid. */
    internal fun localItems(all: List<Download>, viewer: String): List<SyncRules.Sent> =
        DownloadShelf.mine(all, viewer)
            .filter { it.state == Download.STATE_COMPLETED }
            .mapNotNull { d ->
                val meta = DownloadMeta.fromBytes(d.request.data) ?: return@mapNotNull null
                // MovieBox titles (1.2.49): the id every phone gives this subject, and its reference.
                val mb = meta.tmdbId < 0 && meta.mbId.isNotBlank()
                val id = if (mb) dev.sourovstore.moviehouse.data.MovieBoxCards.idFor(meta.mbId) else meta.tmdbId
                if (id == 0 || (meta.tmdbId < 0 && !mb)) return@mapNotNull null
                SyncRules.Sent(
                    type = meta.type,
                    tmdbId = id,
                    mbRef = if (mb) SyncRules.mbRefOf(meta.mbId, dev.sourovstore.moviehouse.data.MbRegistry.get(meta.tmdbId)?.detailPath
                        ?: dev.sourovstore.moviehouse.data.MbRegistry.get(id)?.detailPath) else null,
                    season = meta.season,
                    episode = meta.episode,
                    title = meta.title,
                    poster = meta.poster,
                    quality = meta.chosenHeight.takeIf { it > 0 }?.let { "${it}p" },
                    container = meta.sourceType.takeIf { it.isNotBlank() },
                    sizeBytes = d.bytesDownloaded,
                    completedAt = DownloadShelf.tag(d.request.id)?.completedAt ?: d.updateTimeMs,
                )
            }

    /**
     * Tell the server what is here, then read back the account's whole shelf.
     * Signed out, offline, or any error → the phone's own shelf is left exactly as it is and
     * the \"on your other phones\" list is simply empty.
     */
    suspend fun sync(context: Context) {
        if (!Account.signedIn || Account.token == null) {
            elsewhere = emptyList(); here = 0; revision += 1
            return
        }
        syncing = true
        try {
            val viewer = DownloadShelf.viewer()
            val mine = runCatching { localItems(Downloads.all(), viewer) }.getOrDefault(emptyList())
            withContext(Dispatchers.IO) {
                // register also restarts the 30 days, so a phone that is used keeps its films.
                if (mine.isNotEmpty()) {
                    runCatching { Account.call("/v1/downloads/register", SyncRules.registerBody(mine)) }
                } else {
                    runCatching { Account.call("/v1/downloads/renew", "{}") }
                }
                val body = runCatching { Account.call("/v1/downloads") }.getOrNull()
                val res = body?.let { runCatching { json.decodeFromString<ShelfResponse>(it) }.getOrNull() }
                if (res != null && res.ok) {
                    val localKeys = mine.map { it.localKey() }.toSet()
                    elsewhere = SyncRules.elsewhere(res.downloads, localKeys)
                    here = res.here
                    lastSyncAt = System.currentTimeMillis()
                    revision += 1
                }
            }
        } finally {
            syncing = false
        }
    }

    /** A download was deleted here — take it off this phone's row on the shelf. */
    suspend fun forget(type: String, tmdbId: Int, season: Int?, episode: Int?, allDevices: Boolean = false, mbId: String = "") {
        // A MovieBox title is known to the server under the id every phone gives its subject (see localItems).
        val id = if (tmdbId < 0 && mbId.isNotBlank()) dev.sourovstore.moviehouse.data.MovieBoxCards.idFor(mbId) else tmdbId
        if (!Account.signedIn || Account.token == null || id == 0) return
        withContext(Dispatchers.IO) {
            runCatching {
                Account.call("/v1/downloads/forget", SyncRules.forgetBody(type, id, season, episode, allDevices))
            }
        }
    }

    /** Called when a row from another phone has been taken here, so the offer disappears. */
    fun taken(row: ShelfRow) {
        elsewhere = elsewhere.filter { SyncRules.key(it) != SyncRules.key(row) }
        revision += 1
    }
}
