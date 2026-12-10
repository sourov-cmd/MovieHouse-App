package dev.sourovstore.moviehouse.download

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.account.Account
import org.json.JSONObject

/**
 * Whose download is this, and how long may it stay?
 * =============================================================================
 * Two things were missing until 1.0.9, and both were about honesty rather than features.
 *
 * ১. **Whose file is it.** Media3's download index knows nothing about accounts, so the
 *    shelf listed every download on the phone to whoever was signed in. Two people sharing
 *    one phone saw each other's films. Now every download carries the account that started
 *    it, and the shelf only shows the signed-in viewer's own files. Nothing is deleted when
 *    someone signs out — the file stays exactly where it was, and it comes back the moment
 *    that account signs in again, on this phone.
 *
 * ২. **How long it may stay.** Until now a download stayed for ever, which quietly ate a
 *    viewer's storage. The rule is YouTube's rule: a finished download keeps for
 *    [ShelfRules.KEEP_DAYS] days, and every time the app is opened by the person it belongs
 *    to, the clock starts again. So a phone that is used keeps its films; a phone that is
 *    never opened lets go of them and gives the space back.
 *
 * The decisions live in [ShelfRules] with no Android in them, so they can be tested for
 * real (`DownloadShelfTest`) instead of being described in a comment. This object is only
 * the part that remembers: a small JSON map in SharedPreferences, keyed by download id.
 * It never touches Media3's own index, so an update cannot damage a single existing file.
 */
object ShelfRules {

    /** How long a finished download keeps without the app being opened. */
    const val KEEP_DAYS = 30
    const val KEEP_MS = KEEP_DAYS * 24L * 60L * 60L * 1000L

    /** One day, used for the "Expires in N days" line. */
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /**
     * What a download remembers beyond Media3: the account it belongs to and its clock.
     * `owner` is blank for a download taken while nobody was signed in — that one belongs
     * to the phone, and everybody on the phone can see it.
     */
    data class Tag(
        val owner: String = "",
        val completedAt: Long = 0,
        val expiresAt: Long = 0,
    )

    /** The key an account is filed under. Blank means "nobody is signed in". */
    fun ownerKey(email: String?, signedIn: Boolean): String =
        if (signedIn && !email.isNullOrBlank()) email.trim().lowercase() else ""

    /** The shelf shows the viewer's own downloads, plus the ones that belong to the phone. */
    fun visible(tag: Tag?, viewer: String): Boolean {
        val owner = tag?.owner.orEmpty()
        return owner.isEmpty() || owner == viewer
    }

    /** True when a download exists on the phone but belongs to a different account. */
    fun belongsToSomeoneElse(tag: Tag?, viewer: String): Boolean {
        val owner = tag?.owner.orEmpty()
        return owner.isNotEmpty() && owner != viewer
    }

    /**
     * The clock starts when the file is finished, never while it is still arriving —
     * a download that takes two days to arrive does not lose two days of its life.
     */
    fun onCompleted(tag: Tag, nowMs: Long): Tag =
        if (tag.completedAt > 0) tag else tag.copy(completedAt = nowMs, expiresAt = nowMs + KEEP_MS)

    /**
     * Opening the app renews the download, exactly like YouTube: the viewer keeps their
     * films as long as they keep using the app. A film owned by another account is not
     * renewed by this viewer — its own owner does that when they sign in.
     */
    fun renew(tag: Tag, viewer: String, nowMs: Long): Tag {
        if (tag.completedAt <= 0) return tag
        if (!visible(tag, viewer)) return tag
        return tag.copy(expiresAt = nowMs + KEEP_MS)
    }

    fun isExpired(tag: Tag?, nowMs: Long): Boolean =
        tag != null && tag.expiresAt > 0 && tag.expiresAt <= nowMs

    /**
     * Whole days left, rounded down. Rounding down on purpose: a shelf that says
     * "3 days" when two and a half are left has promised the viewer something it
     * cannot keep, and half a day left reads as "today", which is the truth.
     */
    fun daysLeft(tag: Tag?, nowMs: Long): Int? {
        val end = tag?.expiresAt?.takeIf { it > 0 } ?: return null
        val left = end - nowMs
        if (left <= 0) return 0
        return (left / DAY_MS).toInt()
    }

    /** The line the shelf shows. Null while a download is still on its way. */
    fun expiryText(tag: Tag?, nowMs: Long): String? = when (val d = daysLeft(tag, nowMs)) {
        null -> null
        0 -> "Expires today"
        1 -> "Expires tomorrow"
        else -> "Expires in $d days"
    }
}

@UnstableApi
object DownloadShelf {

    private const val PREFS = "mh_download_shelf"
    private const val K_TAGS = "tags"

    private val tags = HashMap<String, ShelfRules.Tag>()
    private var loaded = false

    /** Changes with every sweep, so Compose re-reads the shelf after a renewal or a delete. */
    var revision by mutableStateOf(0)
        private set

    fun init(context: Context) {
        if (loaded) return
        runCatching {
            val raw = prefs(context).getString(K_TAGS, null) ?: return@runCatching
            val o = JSONObject(raw)
            for (id in o.keys()) {
                val t = o.optJSONObject(id) ?: continue
                tags[id] = ShelfRules.Tag(
                    owner = t.optString("o", ""),
                    completedAt = t.optLong("c", 0L),
                    expiresAt = t.optLong("e", 0L),
                )
            }
        }
        loaded = true
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(context: Context) {
        val o = JSONObject()
        synchronized(tags) {
            for ((id, t) in tags) {
                o.put(
                    id,
                    JSONObject()
                        .put("o", t.owner)
                        .put("c", t.completedAt)
                        .put("e", t.expiresAt)
                )
            }
        }
        runCatching { prefs(context).edit().putString(K_TAGS, o.toString()).apply() }
    }

    /** The account the shelf is being read by right now. */
    fun viewer(): String = ShelfRules.ownerKey(Account.email, Account.signedIn)

    fun tag(id: String): ShelfRules.Tag? = synchronized(tags) { tags[id] }

    /**
     * Called the moment a download is started, so the file is stamped with its owner
     * before a single byte has arrived. Started while signed out, it belongs to the phone.
     */
    fun claim(context: Context, id: String) {
        init(context)
        synchronized(tags) {
            val existing = tags[id]
            if (existing != null && existing.owner.isNotEmpty()) return@synchronized
            tags[id] = (existing ?: ShelfRules.Tag()).copy(owner = viewer())
        }
        save(context)
        revision += 1
    }

    /**
     * Housekeeping, run whenever the app opens and whenever the shelf is shown:
     *   • a download that finished gets its clock started;
     *   • a download that belongs to this viewer (or to the phone) has its clock renewed;
     *   • a download whose time is up is deleted and its space handed back;
     *   • tags for downloads that no longer exist are dropped.
     * Nothing here can delete a file that is still arriving, and nothing touches a file
     * that belongs to another account.
     */
    fun sync(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
        init(context)
        val downloads = runCatching { Downloads.forActiveProfile() }.getOrDefault(emptyList())
        if (downloads.isEmpty() && tags.isEmpty()) return 0

        val viewer = viewer()
        val live = downloads.map { it.request.id }.toSet()
        val expired = ArrayList<String>()
        var changed = false

        synchronized(tags) {
            for (d in downloads) {
                val id = d.request.id
                var t = tags[id] ?: ShelfRules.Tag(owner = "").also { changed = true }
                if (d.state == Download.STATE_COMPLETED) {
                    val started = ShelfRules.onCompleted(t, nowMs)
                    val renewed = ShelfRules.renew(started, viewer, nowMs)
                    if (renewed != t) { t = renewed; changed = true }
                    if (ShelfRules.isExpired(t, nowMs)) expired.add(id)
                }
                tags[id] = t
            }
            // A download the viewer removed leaves nothing behind.
            val gone = tags.keys.filter { it !in live }
            if (gone.isNotEmpty()) { gone.forEach { tags.remove(it) }; changed = true }
        }

        for (id in expired) runCatching { Downloads.remove(context, id) }
        if (changed || expired.isNotEmpty()) { save(context); revision += 1 }
        return expired.size
    }

    /**
     * The shelf: this viewer's downloads only. MH Tube downloads (night
     * queue 1) are never on it — their shelf is the Tube Library, and the
     * account sync reads this same list, so a Tube video is never told to
     * the MovieHouse account either.
     */
    fun mine(all: List<Download>, viewer: String = viewer()): List<Download> =
        all.filter {
            dev.sourovstore.moviehouse.data.TubeDownloadRules.videoIdOf(it.request.id) == null &&
                ShelfRules.visible(tag(it.request.id), viewer)
        }

    /** True when the phone holds downloads that another account took. */
    fun hasOthers(all: List<Download>, viewer: String = viewer()): Boolean =
        all.any {
            dev.sourovstore.moviehouse.data.TubeDownloadRules.videoIdOf(it.request.id) == null &&
                ShelfRules.belongsToSomeoneElse(tag(it.request.id), viewer)
        }

    fun expiryText(id: String, nowMs: Long = System.currentTimeMillis()): String? =
        ShelfRules.expiryText(tag(id), nowMs)
}
