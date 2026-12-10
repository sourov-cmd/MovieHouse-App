package dev.sourovstore.moviehouse.data

import dev.sourovstore.moviehouse.account.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Watch History যা অ্যাকাউন্টের, শুধু এই ফোনের নয়।
 * =============================================================================
 * মালিকের চাওয়া, ২০২৬-০৯-১৫: *"এখানে কি একাউন্ট অনুযায়ী Watch History ইত্যাদিগুলো কাজ
 * করে মানে কি কি আছে যেগুলো কাজ করে না আমি চাই সেগুলোও বড় বড় প্লাটফর্মের মতো কাজ করুক"*।
 *
 * ২০২৬-০৯-১৫-এ মেপে দেখা গিয়েছিল: সার্ভারে টেবিল ছিল, কিন্তু কোনো রুট তাতে লিখত না, আর
 * অ্যাপও কিছু পাঠাত না — তাই ইতিহাস ছিল কেবল ফোনের ভেতরে। এখন `/v1/progress` আছে, আর
 * এই ফাইলটা তার ফোনের দিক।
 *
 * নিয়মগুলো ছোট, ইচ্ছে করেই:
 *
 *  • সাইন-ইন না থাকলে কিছুই পাঠানো হয় না, কিছুই আনা হয় না — ইতিহাস তখন আগের মতোই
 *    কেবল ফোনে থাকে। কারো ইতিহাস অনুমতি ছাড়া সার্ভারে যায় না।
 *  • "Keep watch history" বন্ধ থাকলেও কিছু যায় না (Settings.keepHistory)।
 *  • কোনো কল ব্যর্থ হলে চুপচাপ থেমে যায়: ইতিহাস সিঙ্ক করতে না পারা কখনো ছবি চালানোর
 *    পথে দাঁড়াবে না।
 *  • মেশানোর নিয়ম একটাই — যে সারিটা নতুন, সেটাই থাকে ([Settings.mergeRemoteHistory])।
 */
object HistorySync {

    /** এক কলে সর্বোচ্চ কতগুলো সারি পাঠানো হয় (সার্ভারের সীমাও ঠিক এটাই)। */
    private const val BATCH = 100

    private const val PATH = "/v1/progress"

    private var lastPushAt = 0L

    /**
     * নিজের ছোট scope — প্লেয়ার বন্ধ হওয়ার সময় ([pushLater]) কোনো composition আর বাঁচে না,
     * তাই ওই মুহূর্তের কাজটা এখানেই চলে। একটাই কাজ, একটাই thread, ব্যর্থ হলে চুপচাপ শেষ।
     */
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + Dispatchers.IO
    )

    /** ফলাফলের অপেক্ষা না করে তুলে দেওয়া — প্লেয়ার বন্ধ করার পথে দেরি করানো চলবে না। */
    fun pushLater(minGapMs: Long = 60_000) {
        if (!possible()) return
        scope.launch { runCatching { push(minGapMs) } }
    }

    /** সিঙ্ক এখন করা যায় কি না — সাইন-ইন আছে, আর দর্শক ইতিহাস রাখতে চান। */
    fun possible(): Boolean = Account.signedIn && Account.token != null && Settings.keepHistory &&
        // Profiles (owner, 2026-12-10): the server does not know profiles
        // yet, so only the MAIN profile's history mirrors to it, exactly as
        // today. Other profiles keep their history on this phone until the
        // server learns profiles.
        ProfileStore.active?.kind == ProfileKind.MAIN

    /*
     * শুধু যা বদলেছে, সেটাই যায় (২০২৬-১০-০৬)।
     * -------------------------------------------------------------------------
     * আগে প্রতিবার অ্যাপ চালু হলে, History খুললে আর প্লেয়ার বন্ধ হলে পুরো ইতিহাস (১০০ সারি
     * পর্যন্ত) সার্ভারে যেত, আর সার্ভার প্রতিটা সারি আবার লিখত — অপরিবর্তিত হলেও। সব ফোন
     * মিলিয়ে দিনে এক লাখের বেশি সারি লেখা হতো, যেটা ডেটাবেসের দৈনিক সীমা পেরিয়ে যেত, আর
     * সীমা পেরোলে সাইন-ইনও আটকে যেত (২০২৬-১০-০৫/০৬-এর সমস্যা)।
     *
     * এখন প্রতিটা সারির "শেষ যা পাঠানো হয়েছে" ছাপ (updated + অবস্থান + দৈর্ঘ্য) ফোনেই রাখা
     * থাকে, অ্যাকাউন্ট অনুযায়ী ([Settings.historyPushedRaw])। যে সারির ছাপ বদলায়নি সেটা
     * আর যায় না; কিছুই না বদলালে একটা রিকোয়েস্টও হয় না। সার্ভার থেকে যা এল আর এই ফোনে
     * হুবহু বসল, তা-ও "পাঠানো হয়েছে" ধরা হয় — ফেরত পাঠানোর দরকার নেই।
     * ছাপটা সার্ভারের উত্তর `ok` এলে তবেই লেখা হয়: ব্যর্থ হলে পরের বার আবার যাবে।
     */

    /** ইতিহাসের সারির পরিচয় — সার্ভারের primary key-র সাথে এক। */
    fun keyOf(h: HistoryEntry) = "${h.type}:${h.id}:${h.season ?: 0}:${h.episode ?: 0}"

    /** যা পাঠানো হয় তার ছাপ: updated, অবস্থান, দৈর্ঘ্য — এগুলো না বদলালে সার্ভারে নতুন কিছু নেই। */
    fun sigOf(h: HistoryEntry, durationMs: Long) = "${h.at}:${h.positionMs}:$durationMs"

    /**
     * কোন সারিগুলো যেতে হবে: যার ছাপ শেষ পাঠানোর থেকে আলাদা। [all] নতুন-আগে সাজানো, তাই
     * সীমা ছাড়ালে সবচেয়ে নতুনগুলোই আগে যায়; বাকিটা পরের ডাকে।
     */
    fun changedRows(
        all: List<HistoryEntry>,
        pushed: Map<String, String>,
        durationOf: (HistoryEntry) -> Long,
        limit: Int = BATCH,
    ): List<HistoryEntry> =
        all.asSequence().filter { pushed[keyOf(it)] != sigOf(it, durationOf(it)) }.take(limit).toList()

    /** ছাপের তালিকা: প্রথম লাইন অ্যাকাউন্ট, তারপর `key|sig` — অন্য অ্যাকাউন্টের তালিকা মানা হয় না। */
    fun parsePushed(raw: String, account: String): MutableMap<String, String> {
        val lines = raw.split("\n")
        if (lines.isEmpty() || lines[0] != account) return linkedMapOf()
        val out = linkedMapOf<String, String>()
        for (l in lines.drop(1)) {
            val i = l.indexOf('|')
            if (i <= 0) continue
            out[l.substring(0, i)] = l.substring(i + 1)
        }
        return out
    }

    fun encodePushed(account: String, m: Map<String, String>): String =
        (listOf(account) + m.map { (k, v) -> "$k|$v" }).joinToString("\n")

    private fun accountKey(): String = (Account.user?.id ?: Account.email ?: "").lowercase()

    private fun durationOf(h: HistoryEntry): Long =
        Settings.loadDuration(h.type, h.id, h.season, h.episode, h.mbId)

    /**
     * এই ফোনের ইতিহাসের **বদলে যাওয়া** সারিগুলো সার্ভারে তোলা। ফেরত দেয় সার্ভার কতগুলো
     * সারি নিল; কিছু পাঠানোর না থাকলে ০, কোনো রিকোয়েস্ট ছাড়াই।
     */
    suspend fun push(minGapMs: Long = 0L): Int = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext 0
        val now = System.currentTimeMillis()
        if (minGapMs > 0 && now - lastPushAt < minGapMs) return@withContext 0
        val account = accountKey()
        val all = Settings.history()
        val pushed = parsePushed(Settings.historyPushedRaw(), account)
        val rows = changedRows(all, pushed, ::durationOf)
        if (rows.isEmpty()) return@withContext 0
        val arr = JSONArray()
        val sigs = HashMap<String, String>()
        for (h in rows) {
            val dur = durationOf(h)
            sigs[keyOf(h)] = sigOf(h, dur)
            arr.put(
                JSONObject()
                    .put("type", h.type)
                    .put("id", h.id)
                    .put("season", h.season ?: 0)
                    .put("episode", h.episode ?: 0)
                    .put("positionMs", h.positionMs)
                    .put("durationMs", dur)
                    .put("updated", h.at)
                    .put("title", h.title)
                    .put("poster", h.poster.orEmpty())
                    .put("mbId", h.mbId.orEmpty())
            )
        }
        val body = JSONObject().put("items", arr).toString()
        val out = runCatching { Account.call(PATH, body) }.getOrNull() ?: return@withContext 0
        val res = runCatching { JSONObject(out) }.getOrNull() ?: return@withContext 0
        if (!res.optBoolean("ok", false)) return@withContext 0
        lastPushAt = now
        // সার্ভার নিয়েছে — এই সারিগুলো আর যাবে না যতক্ষণ না বদলায়। যে সারি ইতিহাসে আর নেই,
        // তার ছাপও রাখা হয় না, তাই তালিকাটা ইতিহাসের মতোই ছোট থাকে।
        val keep = all.mapTo(HashSet()) { keyOf(it) }
        pushed.putAll(sigs)
        pushed.keys.retainAll(keep)
        Settings.setHistoryPushedRaw(encodePushed(account, pushed))
        res.optInt("saved", 0)
    }

    /**
     * অ্যাকাউন্টের ইতিহাস নামিয়ে এই ফোনে মেশানো। ফেরত দেয় কতগুলো সারি বদলাল, যাতে
     * পর্দা শুধু দরকার হলেই নতুন করে আঁকে।
     */
    suspend fun pull(): Int = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext 0
        val text = runCatching { Account.call(PATH, null) }.getOrNull() ?: return@withContext 0
        /*
         * অন্য ডিভাইসে মোছা সারি এখানেও মুছবে (owner, 2026-10-08)। সার্ভার যে ছাপগুলো দেয়
         * (কোন সারি কখন মোছা হয়েছে, আর "সব মোছা" কখন) সেগুলো আগে বসে: ছাপের চেয়ে পুরনো
         * স্থানীয় সারি যায়, তার resume-অবস্থানও; পরে আবার দেখা (নতুন) সারি থাকে, আর পরের
         * push-এ সার্ভারের ছাপটাও সরিয়ে দেয়। যে সারি এখানে ছিলই না তার ছাপ কিছু করে না।
         */
        val gone = runCatching { removalsOf(text) }.getOrNull()
        var dropped = 0
        if (gone != null && (gone.first.isNotEmpty() || gone.second > 0)) {
            val keys = Settings.applyRemoteRemovals(gone.first, gone.second)
            dropped = keys.size
            if (keys.isNotEmpty()) dropPushed(keys)
        }
        val rows = runCatching { rowsOf(text) }.getOrNull().orEmpty()
        if (rows.isEmpty()) return@withContext dropped
        val changed = Settings.mergeRemoteHistory(rows)
        markMirrored(rows)
        changed + dropped
    }

    /** সার্ভারের ছাপ: (key → কখন মোছা) আর "সব মোছা"-র সময় (না থাকলে 0)। */
    fun removalsOf(text: String): Pair<Map<String, Long>, Long> {
        val o = JSONObject(text)
        val clearedAt = o.optLong("clearedAt", 0L)
        val arr = o.optJSONArray("removed") ?: return emptyMap<String, Long>() to clearedAt
        val out = HashMap<String, Long>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val type = r.optString("type")
            if (type != "movie" && type != "tv") continue
            val at = r.optLong("removed", 0L)
            if (at <= 0) continue
            out["$type:${r.optInt("id", 0)}:${r.optInt("season", 0)}:${r.optInt("episode", 0)}"] = at
        }
        return out to clearedAt
    }

    /**
     * সার্ভার থেকে আসা যে সারি এই ফোনে হুবহু (একই updated, একই অবস্থান) বসে আছে, সেটা
     * সার্ভারে আছেই — "পাঠানো হয়েছে" ধরে নেওয়া হয়, নইলে পরের push-এ ফেরত যেত।
     */
    private fun markMirrored(remote: List<HistoryEntry>) {
        val account = accountKey()
        val pushed = parsePushed(Settings.historyPushedRaw(), account)
        val local = Settings.history().associateBy { keyOf(it) }
        var n = 0
        for (r in remote) {
            val mine = local[keyOf(r)] ?: continue
            if (mine.at != r.at || mine.positionMs != r.positionMs) continue
            pushed[keyOf(mine)] = sigOf(mine, durationOf(mine))
            n++
        }
        if (n > 0) Settings.setHistoryPushedRaw(encodePushed(account, pushed))
    }

    /** সাইন-ইনের পরে বা অ্যাপ চালুর সময়: আগে আনা, তারপর তোলা — দুই দিকই মিলে যায়। */
    suspend fun sync(): Int {
        if (possible()) runCatching { retryRemovals() }
        val got = pull()
        push()
        return got
    }

    /** ইতিহাস মুছলে সার্ভারেও মুছবে — নইলে পরের সিঙ্কে আবার ফিরে আসত। */
    suspend fun clearRemote(): Boolean = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext false
        val ok = runCatching { Account.call("$PATH/clear", "{}") }.isSuccess
        if (ok) {
            Settings.setHistoryPushedRaw("")
            // Everything is gone on the server too; no tombstone has anything left to guard.
            Settings.forgetHistoryGone(Settings.historyGone().keys)
        }
        ok
    }

    /**
     * একটা সারি অ্যাকাউন্ট থেকেও মুছে ফেলা (owner, 2026-10-08) — এই ফোনে মুছলে অন্য ফোনেও
     * মুছবে, আর সার্ভার থেকে ফিরে আসবে না। ব্যর্থ হলে (নেট নেই) tombstone থেকে যায়;
     * পরের [sync]-এ [retryRemovals] আবার চেষ্টা করে, আর ততক্ষণ pull ওই সারি ঢুকতে দেয় না।
     */
    suspend fun forgetRemote(h: HistoryEntry): Boolean = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext false
        val item = JSONObject()
            .put("type", h.type).put("id", h.id)
            .put("season", h.season ?: 0).put("episode", h.episode ?: 0)
            .put("mbId", h.mbId.orEmpty())
        val out = runCatching { Account.call("$PATH/clear", JSONObject().put("items", JSONArray().put(item)).toString()) }
            .getOrNull() ?: return@withContext false
        val ok = runCatching { JSONObject(out).optBoolean("ok", false) }.getOrDefault(false)
        if (ok) {
            Settings.forgetHistoryGone(listOf(Settings.historyKey(h)))
            dropPushed(Settings.historyKey(h))
        }
        ok
    }

    private fun dropPushed(key: String) = dropPushed(listOf(key))

    private fun dropPushed(keys: kotlin.collections.Collection<String>) {
        val account = accountKey()
        val pushed = parsePushed(Settings.historyPushedRaw(), account)
        var n = 0
        for (k in keys) if (pushed.remove(k) != null) n++
        if (n > 0) Settings.setHistoryPushedRaw(encodePushed(account, pushed))
    }

    /** মুছতে না পারা সারিগুলো আবার সার্ভারে মুছতে বলা — শুধু tombstone থাকলে, নইলে একটা কলও না। */
    private suspend fun retryRemovals() {
        val gone = Settings.historyGone()
        if (gone.isEmpty()) return
        val arr = JSONArray()
        for (k in gone.keys) {
            val p = k.split(":")
            if (p.size < 4) continue
            arr.put(
                JSONObject().put("type", p[0]).put("id", p[1].toIntOrNull() ?: 0)
                    .put("season", p[2].toIntOrNull() ?: 0).put("episode", p[3].toIntOrNull() ?: 0)
            )
        }
        if (arr.length() == 0) return
        val out = runCatching { Account.call("$PATH/clear", JSONObject().put("items", arr).toString()) }.getOrNull() ?: return
        if (runCatching { JSONObject(out).optBoolean("ok", false) }.getOrDefault(false)) {
            Settings.forgetHistoryGone(gone.keys)
        }
    }

    /** সার্ভারের উত্তরকে ইতিহাসের সারিতে রূপ দেওয়া। খারাপ সারি চুপচাপ বাদ। */
    fun rowsOf(text: String): List<HistoryEntry> {
        val items = JSONObject(text).optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<HistoryEntry>()
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            val type = o.optString("type")
            if (type != "movie" && type != "tv") continue
            val id = o.optInt("id", 0)
            val mbId = o.optString("mbId").ifBlank { null }
            if (id == 0 && mbId == null) continue
            out.add(
                HistoryEntry(
                    type = type,
                    id = id,
                    season = o.optInt("season", 0).takeIf { it > 0 },
                    episode = o.optInt("episode", 0).takeIf { it > 0 },
                    title = o.optString("title"),
                    poster = o.optString("poster").ifBlank { null },
                    at = o.optLong("updated", 0L),
                    positionMs = o.optLong("positionMs", 0L),
                    mbId = mbId,
                )
            )
        }
        return out
    }
}
