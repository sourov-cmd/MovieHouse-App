package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.core.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * The list of MovieBox subjects that are adult, kept on our side.
 * =============================================================================
 * Why this exists at all. MovieBox's own record cannot classify its own library: on
 * 2026-09-12 their adult listings (movie and series, genres Erotic / Hot / Adult) were read
 * to the end of what their API will serve — 3,993 distinct subjects — and two titles that are
 * unmistakably pornographic ("Sister-in-Law I Want to Bang" 5026991383660348240, "Two
 * Sisters-in-law 2" 1443148487037812448) appear in **none** of them, while their own fields
 * say `restrictKid: 0`, `contentRating: ""`, genre "Romance". Judging by title text is not
 * allowed, and judging by their flags alone would therefore put pornography on the home page.
 *
 * So the app carries no list and guesses nothing. The gateway publishes one — built from
 * MovieBox's own adult listings plus anything we have had to correct by hand — and the app
 * asks for it. Two consequences, both deliberate:
 *
 *  • a mistake is fixed in minutes by editing the published list, with no app release and
 *    nothing for the viewer to install;
 *  • when the list cannot be reached, nothing is silently promoted to "safe": Family Mode
 *    still holds back every MovieBox title that carries no verified rating (see
 *    [MovieBoxCards]), so an outage costs coverage, never safety.
 */
object MovieBoxAdult {

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /** Twelve hours: the list changes when we correct it, not on a schedule. */
    private const val TTL = 12 * 60 * 60 * 1000L
    /** How long the saved copy is trusted across process restarts before the gateway is asked. */
    private const val DISK_TTL = 6 * 60 * 60 * 1000L

    @Volatile private var ids: Set<String> = emptySet()
    @Volatile private var safeIds: Set<String> = emptySet()
    @Volatile private var loadedAt = 0L
    @Volatile private var version = 0

    /** True when the published list marks this subject adult. */
    fun marked(subjectId: String?): Boolean =
        !subjectId.isNullOrBlank() && ids.contains(subjectId)

    /**
     * True when the published list clears this subject by hand. This is the other half of an
     * override: their Hot listing occasionally carries an ordinary film, and a viewer should
     * not have to find it behind the 18+ door for ever.
     */
    fun cleared(subjectId: String?): Boolean =
        !subjectId.isNullOrBlank() && safeIds.contains(subjectId)

    /** How many subjects the loaded list holds, for the diagnostics screen. */
    fun size(): Int = ids.size

    fun versionLoaded(): Int = version

    /** Pure so it can be tested without a network. */
    fun parse(body: String): Triple<Set<String>, Set<String>, Int> {
        val o = runCatching { JSONObject(body) }.getOrNull() ?: return Triple(emptySet(), emptySet(), 0)
        fun list(name: String): Set<String> {
            val arr = o.optJSONArray(name) ?: return emptySet()
            val out = HashSet<String>(arr.length())
            for (i in 0 until arr.length()) {
                val v = arr.optString(i)
                if (v.isNotBlank()) out.add(v)
            }
            return out
        }
        return Triple(list("adult"), list("safe"), o.optInt("version", 0))
    }

    /**
     * Make sure the list is loaded before cards are built. Cheap after the first call, and a
     * failure leaves the previous list in place rather than emptying it.
     */
    suspend fun ensure() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (ids.isNotEmpty() && now - loadedAt < TTL) return@withContext
        // The copy on disk is the gateway's own answer; younger than DISK_TTL it is used as is
        // (281 of these requests on 2026-10-06, nearly all at cold start, for a list that
        // changes when the owner corrects it). The gateway's `max-age` for it is six hours too.
        if (ids.isEmpty()) {
            val age = OfflineShelves.ageMs(DISK_KEY)
            if (age != null && age < DISK_TTL) {
                val (a, s, v) = parse(OfflineShelves.get(DISK_KEY, quiet = true) ?: "")
                if (a.isNotEmpty() || s.isNotEmpty()) {
                    ids = a; safeIds = s; version = v
                    loadedAt = now - age - (TTL - DISK_TTL)   // asks again when the copy turns DISK_TTL old
                    return@withContext
                }
            }
        }
        runCatching {
            client.newCall(
                Request.Builder().url(BuildConfig.API_BASE + "/v1/mb-adult")
                    // The gateway's first gate is this header, so it is not optional.
                    .header("User-Agent", AppIdentity.userAgent)
                    .header("X-App-Version", AppIdentity.apiVersionCode.toString())
                    // 1.2.49: signed-in phones send their account (gateway "strict" mode wants it)
                    .apply {
                        runCatching { dev.sourovstore.moviehouse.account.Account.token }.getOrNull()
                            ?.takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") }
                    }
                    .build()
            ).execute().use { res ->
                if (!res.isSuccessful) return@use
                val body = res.body?.string().orEmpty()
                val (a, s, v) = parse(body)
                if (a.isEmpty() && s.isEmpty()) return@use
                ids = a
                safeIds = s
                version = v
                loadedAt = now
                OfflineShelves.put(DISK_KEY, body)
            }
        }
        /*
         * Offline, the shelves are drawn from disk (OfflineShelves) — and so is this list, or
         * an adult title kept in a cached shelf would reach the home page unrecognised.
         */
        if (ids.isEmpty()) {
            val (a, s, v) = parse(OfflineShelves.get(DISK_KEY, quiet = true) ?: return@withContext)
            if (a.isNotEmpty() || s.isNotEmpty()) { ids = a; safeIds = s; version = v }
        }
    }

    private const val DISK_KEY = "mb-adult-index"
}
