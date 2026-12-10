package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.account.Account
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

/**
 * "ADD TO LIST" THAT IS REALLY A LIST (owner, 2026-09-29)
 * =============================================================================
 * *"আমাদের এখানে Add to list এটা কি কাজ করে, না করে থাকলে ফিক্সড করে দিয়েন"*.
 *
 * Measured in 1.2.35 before this file existed: the watch page's "Add to list" was
 * `remember { mutableStateOf(false) }` — the tick flipped on screen and was forgotten the
 * moment the page closed, nothing was written anywhere, and the profile's "My List" row
 * was `Line("My List", {})`, a button with no action. So nothing was kept.
 *
 * Now, the way the reference app's own list behaves:
 *  • one list per ACCOUNT, not per phone — it is kept on this phone under the signed-in
 *    e-mail (so signing out hides it and signing back in brings it back, and another
 *    account on the same phone sees its own), and mirrored to the account server
 *    (`/v1/list`) so the same account on another phone gets the same list;
 *  • newest first, a title is in it once (its key is the origin subject id when it has
 *    one, otherwise type + id — the same identity the rest of the app uses);
 *  • a removal is kept as a dated tombstone until the server has it, so a title removed
 *    on one phone does not come back from another phone's older copy. The newer change
 *    wins, per title, exactly like watch history (HistorySync).
 *
 * Nothing here can stand in the way of playback: every server call fails silently and
 * the list on the phone stays what the viewer made it.
 */
object MyList {

    @Serializable
    data class Entry(
        val key: String,
        val card: Card,
        /** When this title was added or removed, whichever happened last. */
        val at: Long,
        /** A removal not yet known everywhere. Never drawn. */
        val gone: Boolean = false,
    )

    private const val MAX = 500
    private const val PATH = "/v1/list"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; explicitNulls = false }
    private lateinit var sp: SharedPreferences
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()

    /** Every entry of the current account, removals included, newest first. */
    private var all by mutableStateOf<List<Entry>>(emptyList())

    /** What the list shows: the titles that are in it, newest first. */
    val items: List<Card> get() = all.filter { !it.gone }.map { it.card }

    /** Whose list is loaded, so a change of account reloads instead of mixing. */
    private var owner: String? = null

    /**
     * Which profile's list is loaded (owner, 2026-12-10 — profiles): the
     * list is per profile now, so a profile switch reloads instead of
     * mixing, exactly like an account switch. MAIN's scope key is empty,
     * so the main profile's stored list keeps today's exact key.
     */
    private var loadedScope: String? = null

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("moviehouse_list", Context.MODE_PRIVATE)
        reload()
    }

    private fun ownerNow(): String? = Account.email?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    private fun prefKey(o: String) =
        ProfileStore.activeScopeKey() + "list_v1_" + Integer.toHexString(o.hashCode()) + "_" + o.length

    /** Loads the signed-in account's own list (or nothing, signed out). Cheap; safe to call often. */
    fun reload() {
        if (!::sp.isInitialized) return
        val o = if (Account.signedIn) ownerNow() else null
        owner = o
        loadedScope = ProfileStore.activeScopeKey()
        all = if (o == null) emptyList() else read(sp.getString(prefKey(o), null))
    }

    /** Makes sure the list on screen belongs to whoever is signed in right now. */
    private fun ensureOwner() {
        val o = if (Account.signedIn) ownerNow() else null
        if (o != owner || ProfileStore.activeScopeKey() != loadedScope) reload()
    }

    /**
     * Wipes one profile's stored list (profile deletion, or the Guest
     * profile cleaning up after itself on exit). Only ever that profile's
     * own key — MAIN's key is never touched by another profile's wipe.
     */
    fun wipeProfile(scopeKey: String) {
        if (!::sp.isInitialized || scopeKey.isEmpty()) return
        val o = ownerNow() ?: return
        sp.edit().remove(scopeKey + "list_v1_" + Integer.toHexString(o.hashCode()) + "_" + o.length).apply()
        if (ProfileStore.activeScopeKey() == scopeKey) reload()
    }

    fun read(text: String?): List<Entry> =
        if (text.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString<List<Entry>>(text) }.getOrDefault(emptyList())

    private fun write(list: List<Entry>) {
        val o = owner ?: return
        val kept = trim(list)
        all = kept
        sp.edit().putString(prefKey(o), json.encodeToString(kept)).apply()
    }

    /** Newest first, one row per title, no more than [MAX] live titles. */
    fun trim(list: List<Entry>): List<Entry> {
        val seen = HashSet<String>()
        val out = ArrayList<Entry>()
        var live = 0
        for (e in list.sortedByDescending { it.at }) {
            if (!seen.add(e.key)) continue
            if (!e.gone) { if (live >= MAX) continue; live++ }
            out.add(e)
        }
        return out
    }

    /** The one identity of a title in the list. */
    fun keyOf(card: Card): String = keyOf(card.type, card.id, card.mbId)

    fun keyOf(type: String, id: Int, mbId: String?): String =
        if (!mbId.isNullOrBlank()) "mb:$mbId" else "${if (type == "tv") "tv" else "movie"}:$id"

    fun contains(card: Card): Boolean = contains(card.type, card.id, card.mbId)

    fun contains(type: String, id: Int, mbId: String?): Boolean {
        ensureOwner()
        val k = keyOf(type, id, mbId)
        // A title can be reached both with and without its origin id (a TMDB page for a
        // title the origin also carries): either identity counts as "in the list".
        val k2 = keyOf(type, id, null)
        return all.any { !it.gone && (it.key == k || it.key == k2 || it.card.sameTitle(type, id, mbId)) }
    }

    private fun Card.sameTitle(type: String, id: Int, mbId: String?): Boolean =
        (!mbId.isNullOrBlank() && this.mbId == mbId) || (id != 0 && this.id == id && this.type == type)

    /** Adds or removes; answers whether the title is in the list afterwards. */
    fun toggle(card: Card): Boolean {
        val now = !contains(card)
        set(card, now)
        return now
    }

    fun set(card: Card, inList: Boolean) {
        ensureOwner()
        if (owner == null) return
        val k = keyOf(card)
        val t = System.currentTimeMillis()
        // Every row that is this title (under either identity) is replaced by one new row.
        val rest = all.filter { e -> e.key != k && !e.card.sameTitle(card.type, card.id, card.mbId) }
        write(listOf(Entry(k, slim(card), t, gone = !inList)) + rest)
        scope.launch { runCatching { sync() } }
    }

    fun remove(card: Card) = set(card, false)

    /** Only what a list row and the title page need: small, and nothing the page recomputes. */
    private fun slim(c: Card): Card = c.copy(overview = c.overview?.take(400))

    // ---------------------------------------------------------------- server

    private fun possible(): Boolean = Account.signedIn && Account.token != null && owner != null

    /** Server rows in, merged by "the newer change wins", per title. */
    fun merge(local: List<Entry>, remote: List<Entry>): List<Entry> {
        val byKey = LinkedHashMap<String, Entry>()
        for (e in local + remote) {
            val had = byKey[e.key]
            if (had == null || e.at > had.at) byKey[e.key] = e
        }
        return trim(byKey.values.toList())
    }

    fun rowsOf(text: String): List<Entry> {
        val arr = JSONObject(text).optJSONArray("items") ?: return emptyList()
        val out = ArrayList<Entry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val key = o.optString("key").takeIf { it.isNotBlank() } ?: continue
            val at = o.optLong("updated", 0L).takeIf { it > 0 } ?: continue
            val card = runCatching { json.decodeFromString<Card>(o.optString("card")) }.getOrNull() ?: continue
            out.add(Entry(key, card, at, gone = o.optInt("removed", 0) == 1))
        }
        return out
    }

    /**
     * Pull, merge, push — the whole list both ways, which is what makes the order of
     * events on two phones not matter. Answers true when something reached the screen.
     */
    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        syncLock.withLock {
            ensureOwner()
            if (!possible()) return@withLock false
            // Profiles (owner, 2026-12-10): the server does not know profiles
            // yet, so only the MAIN profile mirrors to it, exactly as today.
            // Other profiles keep their list on this phone until the server
            // learns profiles — syncing them into the account list would mix
            // one profile's titles into another's.
            if (ProfileStore.active?.kind != ProfileKind.MAIN) return@withLock false
            val who = owner
            val text = runCatching { Account.call(PATH, null) }.getOrNull()
            val ok = text != null && runCatching { JSONObject(text).optBoolean("ok", false) }.getOrDefault(false)
            if (!ok) return@withLock false
            val remote = runCatching { rowsOf(text!!) }.getOrDefault(emptyList())
            if (owner != who) return@withLock false
            val before = items
            val merged = merge(all, remote)
            write(merged)
            // Push only what the server does not already hold at the same date.
            val theirs = remote.associateBy { it.key }
            val send = merged.filter { e -> theirs[e.key]?.at != e.at }.take(100)
            if (send.isNotEmpty()) {
                val arr = JSONArray()
                for (e in send) arr.put(
                    JSONObject()
                        .put("key", e.key)
                        .put("type", e.card.type)
                        .put("id", e.card.id)
                        .put("mbId", e.card.mbId.orEmpty())
                        .put("card", json.encodeToString(e.card))
                        .put("updated", e.at)
                        .put("removed", if (e.gone) 1 else 0)
                )
                runCatching { Account.call(PATH, JSONObject().put("items", arr).toString()) }
            }
            before != items
        }
    }

    /** After a sign-in, or on start: the account's list, whatever phone it was made on. */
    fun syncLater() {
        reload()
        scope.launch { runCatching { sync() } }
    }
}
