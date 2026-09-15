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
    fun possible(): Boolean = Account.signedIn && Account.token != null && Settings.keepHistory

    /**
     * এই ফোনের ইতিহাস সার্ভারে তোলা। নতুন ২০০-র মধ্যে যেগুলো আছে সবই যায়, কারণ
     * সার্ভার নিজেই পুরনো `updated`-কে জিততে দেয় না — তাই একই সারি দুবার গেলেও ক্ষতি নেই।
     */
    suspend fun push(minGapMs: Long = 0L): Int = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext 0
        val now = System.currentTimeMillis()
        if (minGapMs > 0 && now - lastPushAt < minGapMs) return@withContext 0
        val rows = Settings.history().take(BATCH)
        if (rows.isEmpty()) return@withContext 0
        val arr = JSONArray()
        for (h in rows) {
            arr.put(
                JSONObject()
                    .put("type", h.type)
                    .put("id", h.id)
                    .put("season", h.season ?: 0)
                    .put("episode", h.episode ?: 0)
                    .put("positionMs", h.positionMs)
                    .put("durationMs", Settings.loadDuration(h.type, h.id, h.season, h.episode, h.mbId))
                    .put("updated", h.at)
                    .put("title", h.title)
                    .put("poster", h.poster.orEmpty())
                    .put("mbId", h.mbId.orEmpty())
            )
        }
        val body = JSONObject().put("items", arr).toString()
        val out = runCatching { Account.call(PATH, body) }.getOrNull() ?: return@withContext 0
        lastPushAt = now
        runCatching { JSONObject(out).optInt("saved", 0) }.getOrDefault(0)
    }

    /**
     * অ্যাকাউন্টের ইতিহাস নামিয়ে এই ফোনে মেশানো। ফেরত দেয় কতগুলো সারি বদলাল, যাতে
     * পর্দা শুধু দরকার হলেই নতুন করে আঁকে।
     */
    suspend fun pull(): Int = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext 0
        val text = runCatching { Account.call(PATH, null) }.getOrNull() ?: return@withContext 0
        val rows = runCatching { rowsOf(text) }.getOrNull().orEmpty()
        if (rows.isEmpty()) return@withContext 0
        Settings.mergeRemoteHistory(rows)
    }

    /** সাইন-ইনের পরে বা অ্যাপ চালুর সময়: আগে আনা, তারপর তোলা — দুই দিকই মিলে যায়। */
    suspend fun sync(): Int {
        val got = pull()
        push()
        return got
    }

    /** ইতিহাস মুছলে সার্ভারেও মুছবে — নইলে পরের সিঙ্কে আবার ফিরে আসত। */
    suspend fun clearRemote(): Boolean = withContext(Dispatchers.IO) {
        if (!possible()) return@withContext false
        runCatching { Account.call("$PATH/clear", "{}") }.isSuccess
    }

    /** সার্ভারের উত্তরকে ইতিহাসের সারিতে রূপ দেওয়া। খারাপ সারি চুপচাপ বাদ। */
    internal fun rowsOf(text: String): List<HistoryEntry> {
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
