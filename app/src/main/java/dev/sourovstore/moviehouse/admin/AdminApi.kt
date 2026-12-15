package dev.sourovstore.moviehouse.admin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.BuildConfig
import dev.sourovstore.moviehouse.account.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * অ্যাডমিন কন্ট্রোল — সম্পূর্ণ অ্যাপের ভেতরে (কোনো ওয়েবসাইট নয়, মালিকের নিয়ম)।
 * =============================================================================
 * নিরাপত্তা স্তরগুলো:
 *   ১. অ্যাপের সেশন টোকেন এখানে কাজই করে না — অ্যাডমিনের জন্য আলাদা লগইন।
 *   ২. অ্যাডমিন লগইনের কোড শুধু সার্ভারে রাখা তালিকার ইমেইলেই যায়। অন্য ঠিকানা
 *      দিলে সার্ভার হুবহু একই উত্তর দেয় কিন্তু কোনো মেইল পাঠায় না — তাই কেউ
 *      অনুমান করেও বুঝবে না কারা অ্যাডমিন।
 *   ৩. প্যানেলে ঢোকার দুটো পথ, কোনোটিতেই মেইল খরচ হয় না (মালিকের নিয়ম):
 *        ক) [loginWithPassword] — প্যানেলের নিজের পাসওয়ার্ড (সার্ভারে হ্যাশ করা
 *           secret `ADMIN_PASSWORD_HASH`; APK-তে পাসওয়ার্ডের চিহ্নও নেই)।
 *        খ) [requestCode] + [verify] — ইমেইলের কোড, শুধু পাসওয়ার্ড হারালে।
 *      "শুধু সাইন-ইন থাকলেই প্যানেল" — এই পথটা ২০২৬-০৯-০৯ এ বন্ধ করা হয়েছে:
 *      একটা সেশন টোকেন চুরি হলেই ব্যান/পাসওয়ার্ড/প্ল্যান/কনফিগ সব কারো হাতে
 *      চলে যেত। সার্ভার এখন ঐ অনুরোধে `password_required` বলে।
 *   ৪. সেশন ৩০ দিন, আর টোকেনটা এই ফোনের প্রাইভেট prefs-এ থাকে — তাই অ্যাপ বন্ধ
 *      করলেই প্যানেল আবার লগইন চায় না (আগে টোকেন শুধু মেমোরিতে থাকত, ফলে প্রতিবার
 *      অ্যাপ চালু করলে আরেকটা OTP মেইল খরচ হতো — মালিকের আসল অভিযোগ ছিল এটাই)।
 *   ৫. প্রতিটি কাজ সার্ভারে অডিট লগে লেখা থাকে।
 */
object AdminApi {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val PREF = "mh_admin"
    private const val K_TOKEN = "token"
    private const val K_EMAIL = "email"
    private const val K_EXPIRES = "expires"
    private var sp: android.content.SharedPreferences? = null

    var token by mutableStateOf<String?>(null); private set
    var email by mutableStateOf<String?>(null); private set
    val signedIn: Boolean get() = token != null

    /** [Account.init]-এর পরেই একবার — আগের প্যানেল সেশন এখনো বৈধ হলে সেটাই ফিরে আসে। */
    fun init(ctx: android.content.Context) {
        val p = ctx.getSharedPreferences(PREF, android.content.Context.MODE_PRIVATE)
        sp = p
        val exp = p.getLong(K_EXPIRES, 0L)
        if (exp > System.currentTimeMillis()) {
            token = p.getString(K_TOKEN, null)
            email = p.getString(K_EMAIL, null)
        } else if (exp != 0L) {
            p.edit().clear().apply()
        }
    }

    private fun keep(t: String, mail: String?, expiresAt: Long) {
        token = t; email = mail
        sp?.edit()?.putString(K_TOKEN, t)?.putString(K_EMAIL, mail)?.putLong(K_EXPIRES, expiresAt)?.apply()
    }

    private fun drop() {
        token = null; email = null
        sp?.edit()?.clear()?.apply()
    }

    /**
     * প্যানেলের পাসওয়ার্ড দিয়ে ঢোকা — শূন্য মেইল। অ্যাপের সেশন টোকেনটাও সাথে যায়
     * (তাই সার্ভার নিজেই বুঝে নেয় কে চেষ্টা করছে), আর সেটা না থাকলে ইমেইল লেখা যায়।
     */
    suspend fun loginWithPassword(password: String, mail: String? = null): String? = runCatching {
        val body = buildString {
            append("{\"password\":").append(q(password))
            if (!mail.isNullOrBlank()) append(",\"email\":").append(q(mail.trim()))
            append("}")
        }
        val r = json.decodeFromString<LoginRes>(call("/v1/admin/login/password", body, appAuth = true))
        if (r.ok && r.token != null) { keep(r.token, mail?.trim()?.lowercase() ?: Account.email, r.expiresAt); null }
        else adminError(r.error, r.left)
    }.getOrElse { "Could not reach the server." }

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private suspend fun call(path: String, body: String? = null, appAuth: Boolean = false): String = withContext(Dispatchers.IO) {
        val b = Request.Builder()
            .url(BuildConfig.ACCOUNT_BASE + path)
            .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
            .header("X-App-Version", BuildConfig.VERSION_CODE.toString())
        // লগইনের সময় প্রমাণ অ্যাপের সেশন টোকেন; বাকি সব কলে অ্যাডমিন টোকেন।
        val auth = if (appAuth) Account.token else token
        auth?.let { b.header("Authorization", "Bearer $it") }
        if (body != null) b.post(body.toRequestBody("application/json".toMediaType()))
        client.newCall(b.build()).execute().use { it.body?.string() ?: "{}" }
    }

    /**
     * কোড চাওয়া। null মানে হয়ে গেছে, নাহলে দর্শককে দেখানোর মতো বাংলা-ইংরেজি একটা বাক্য।
     *
     * সার্ভারের কোডগুলো হুবহু এখানে ধরা হয়েছে (`too_soon`, `mail_failed`, `unauthorized`) —
     * আগে এখানে শুধু "Could not reach the server." দেখানো হত, তাই মেইল পাঠাতে না পারলে বা
     * ৬০ সেকেন্ডের ভেতরে আবার চাইলে অ্যাডমিন বুঝতেই পারতেন না আসল কারণ কী।
     */
    suspend fun requestCode(mail: String): String? = runCatching {
        val r = json.decodeFromString<Simple>(call("/v1/admin/login/request", "{\"email\":${q(mail.trim())}}"))
        if (r.ok) null else adminError(r.error, null)
    }.getOrElse { "Could not reach the server." }

    suspend fun verify(mail: String, code: String): String? = runCatching {
        val r = json.decodeFromString<LoginRes>(
            call("/v1/admin/login/verify", "{\"email\":${q(mail.trim())},\"code\":${q(code.trim())}}")
        )
        if (r.ok && r.token != null) { keep(r.token, mail.trim().lowercase(), r.expiresAt); null }
        else adminError(r.error, r.left)
    }.getOrElse { "Could not reach the server." }

    /**
     * সার্ভারের error কোড → পড়ার মতো বাক্য। কোডগুলো `gateway/account/admin.js`-এর
     * সঙ্গে হুবহু মিলিয়ে রাখা: আগে অ্যাপ `bad_code`/`expired` খুঁজত, সার্ভার পাঠাত
     * `wrong_code`/`code_expired` — তাই ভুল কোড দিলেও কারণটা দেখানো হত না।
     */
    fun adminError(code: String?, left: Int?): String = when (code) {
        "wrong_code" ->
            "That code doesn't match. Type it again." +
                (left?.let { " (" + it + " " + (if (it == 1) "try" else "tries") + " left)" } ?: "")
        "code_expired" -> "That code has expired. Send a new one."
        "too_many_attempts" -> "Too many wrong tries. Send a new code."
        "too_soon" -> "Please wait a moment before asking for a new code."
        "mail_failed" -> "Could not send the email. Try again in a minute."
        "unauthorized", "not_found" -> "This account is not an admin."
        "bad_password" ->
            "That password is not right." +
                (left?.let { " (" + it + " " + (if (it == 1) "try" else "tries") + " left)" } ?: "")
        "not_configured" -> "No panel password is set on the server yet."
        // সার্ভার ২০২৬-০৯-০৯ থেকে অ্যাপ-সেশন একা মানে না — প্যানেলের পাসওয়ার্ড লাগে
        "password_required" -> "Type the panel password — being signed in is not enough."
        "bad_input" -> "Type the panel password."
        "store_unavailable" -> "The server is busy. Try again in a minute."
        else -> "Could not reach the server."
    }

    suspend fun signOut() {
        runCatching { call("/v1/admin/logout", "{}") }
        drop()
    }

    suspend fun overview(fresh: Boolean = false): Overview? = runCatching { json.decodeFromString<Overview>(call("/v1/admin/overview" + if (fresh) "?fresh=1" else "")) }.getOrNull()
    /** কে কখন কতক্ষণ (activity.js) — ড্যাশবোর্ডের সব chart একটাই কলে। */
    suspend fun stats(days: Int = 30, fresh: Boolean = false): AdminStats? = runCatching { json.decodeFromString<AdminStats>(call("/v1/admin/stats?days=$days" + if (fresh) "&fresh=1" else "")) }.getOrNull()
    /** আজ / ৭ দিন / ৩০ দিনে কে কে অ্যাক্টিভ ছিল। */
    suspend fun activeUsers(days: Int): List<ActiveUser> =
        runCatching { json.decodeFromString<ActiveList>(call("/v1/admin/active?days=$days")).users }.getOrDefault(emptyList())
    /** তালিকা পাতায় পাতায় — [offset] থেকে [limit]টা; `total` = সব অ্যাকাউন্ট (deleted বাদে)। */
    suspend fun users(query: String, limit: Int = 100, offset: Int = 0): UserList? =
        runCatching { json.decodeFromString<UserList>(call("/v1/admin/users?limit=$limit&offset=$offset&q=" + java.net.URLEncoder.encode(query, "UTF-8"))) }.getOrNull()
    suspend fun downloads(): DownloadList? = runCatching { json.decodeFromString<DownloadList>(call("/v1/admin/downloads?limit=50")) }.getOrNull()

    /** The viewers' feedback (2026-12-02): the notes, newest first, screenshots apart. */
    suspend fun feedback(): FeedbackList? = runCatching { json.decodeFromString<FeedbackList>(call("/v1/admin/feedback?limit=100")) }.getOrNull()

    /** One note's screenshot, decoded from the panel API's base64. */
    suspend fun feedbackImage(id: String): ByteArray? = runCatching {
        val s = call("/v1/admin/feedback/image?id=" + java.net.URLEncoder.encode(id, "UTF-8"))
        val b64 = json.parseToJsonElement(s).let {
            (it as? kotlinx.serialization.json.JsonObject)
                ?.get("image") as? kotlinx.serialization.json.JsonPrimitive
        }?.content ?: return null
        android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
    }.getOrNull()
    suspend fun audit(): AuditList? = runCatching { json.decodeFromString<AuditList>(call("/v1/admin/audit?limit=60")) }.getOrNull()
    suspend fun security(): SecurityView? = runCatching { json.decodeFromString<SecurityView>(call("/v1/admin/security")) }.getOrNull()
    suspend fun userDetail(id: String): UserDetail? = runCatching { json.decodeFromString<UserDetail>(call("/v1/admin/users/$id")) }.getOrNull()
    suspend fun config(): Map<String, String> =
        runCatching { json.decodeFromString<ConfigRes>(call("/v1/admin/config")).config }.getOrDefault(emptyMap())

    suspend fun setConfig(patch: Map<String, String>): Boolean = runCatching {
        val body = patch.entries.joinToString(",", "{", "}") { "${q(it.key)}:${q(it.value)}" }
        json.decodeFromString<ConfigRes>(call("/v1/admin/config", body)).ok
    }.getOrDefault(false)

    suspend fun userAction(
        id: String,
        action: String,
        plan: String? = null,
        days: Int? = null,
        password: String? = null,
        deviceId: String? = null,
        on: Boolean? = null,
    ): Boolean = runCatching {
        val body = buildString {
            append("{\"action\":").append(q(action))
            if (plan != null) append(",\"plan\":").append(q(plan))
            if (days != null) append(",\"days\":").append(days)
            if (password != null) append(",\"password\":").append(q(password))
            if (deviceId != null) append(",\"deviceId\":").append(q(deviceId))
            if (on != null) append(",\"on\":").append(on)
            append("}")
        }
        json.decodeFromString<Simple>(call("/v1/admin/users/$id/action", body)).ok
    }.getOrDefault(false)

    /**
     * প্যানেল থেকে হাতে অ্যাকাউন্ট বানানো — **একটাও মেইল যায় না** (মালিকের চাওয়া:
     * Brevo-র কোটা শেষ হলেও যেন কাউকে ঢোকানো যায়)। ইমেইল প্রমাণিত ধরা হয়, আর
     * ইউজার সাথে সাথেই এই পাসওয়ার্ড দিয়ে অ্যাপে ঢুকতে পারে।
     * ফেরত: null = হয়ে গেছে, নইলে দেখানোর মতো বাক্য।
     */
    suspend fun createUser(mail: String, password: String): String? = runCatching {
        val r = json.decodeFromString<Simple>(
            call("/v1/admin/users/create", "{\"email\":${q(mail.trim())},\"password\":${q(password)}}")
        )
        if (r.ok) null else when (r.error) {
            "bad_email" -> "That email does not look real."
            "weak_password" -> "That password does not meet the rules."
            else -> adminError(r.error, null)
        }
    }.getOrElse { "Could not reach the server." }

    /** Signups & Abuse (server abuse.js, 2026-10-13). null = could not load. */
    suspend fun abuse(): AbuseView? = runCatching { json.decodeFromString<AbuseView>(call("/v1/admin/abuse")) }.getOrNull()

    /** Block or unblock an IP on the gateway. null = done, else a sentence to show. */
    suspend fun blockIp(ip: String, block: Boolean): String? = runCatching {
        val r = json.decodeFromString<BlockRes>(call("/v1/admin/abuse/block", "{\"ip\":${q(ip.trim())},\"block\":$block}"))
        if (r.ok) null else when (r.error) {
            "bad_ip" -> "That is not an IP address."
            "cloudflare_ip" -> "That is our own website server. Blocking it would break the website."
            "list_full" -> "The block list is full. Unblock one first."
            else -> adminError(r.error, null)
        }
    }.getOrElse { "Could not reach the server." }

    suspend fun revokeDownload(id: String): Boolean = runCatching {
        json.decodeFromString<Simple>(call("/v1/admin/downloads/$id/revoke", "{}")).ok
    }.getOrDefault(false)

    /** অ্যাডমিন হিসেবে সাইন-ইন করার সময় ডিফল্ট ইমেইল — নিজের অ্যাকাউন্টেরটাই */
    /* 2026-10-31: the Mail page (AdminSystem.kt) — Brevo accounts, refill times, add/remove. */
    suspend fun mail(): MailStatus? = runCatching { json.decodeFromString<MailStatus>(call("/v1/admin/mail")) }.getOrNull()

    suspend fun mailAccount(slot: Int, key: String?, from: String?, remove: Boolean): MailStatus? = runCatching {
        val body = if (remove) "{\"slot\":$slot,\"remove\":true}"
        else "{\"slot\":$slot,\"key\":${q(key.orEmpty().trim())},\"from\":${q(from.orEmpty().trim())}}"
        json.decodeFromString<MailStatus>(call("/v1/admin/mail/account", body))
    }.getOrNull()

    suspend fun mailOff(off: List<Int>): MailStatus? = runCatching {
        json.decodeFromString<MailStatus>(call("/v1/admin/mail", "{\"off\":[" + off.distinct().sorted().joinToString(",") + "]}"))
    }.getOrNull()

    fun suggestedEmail(): String = Account.email ?: ""
}

@Serializable data class Simple(val ok: Boolean = false, val error: String? = null)
@Serializable data class LoginRes(val ok: Boolean = false, val token: String? = null, val expiresAt: Long = 0, val error: String? = null, val left: Int? = null)
@Serializable data class ConfigRes(val ok: Boolean = false, val config: Map<String, String> = emptyMap())

/* নিচের নামগুলো হুবহু সার্ভারের JSON-এর মতো — কলামের নামও (snake_case) যেমন আছে তেমন */

@Serializable data class Stats(
    val users: Int = 0,
    val newToday: Int = 0,
    val new7d: Int = 0,
    val banned: Int = 0,
    val activeSessions: Int = 0,
    val devices: Int = 0,
    val dlActive: Int = 0,
    val dlToday: Int = 0,
    val codes1h: Int = 0,
    val failed1h: Int = 0,
    /** Accounts that never confirmed their e-mail (inside [users]); -1 from a server older than 2026-10-10. */
    val unverified: Int = -1,
)

@Serializable data class TopTitle(val type: String = "", @SerialName("tmdb_id") val tmdbId: Int = 0, val n: Int = 0)
@Serializable data class TopIp(val ip: String = "", val n: Int = 0, val emails: Int = 0)

@Serializable data class Overview(
    val ok: Boolean = false,
    val stats: Stats = Stats(),
    val topIps: List<TopIp> = emptyList(),
    val topTitles: List<TopTitle> = emptyList(),
    val config: Map<String, String> = emptyMap(),
)

@Serializable data class AdminUser(
    val id: String = "",
    val email: String = "",
    val status: String = "active",
    val created: Long = 0,
    @SerialName("last_seen") val lastSeen: Long = 0,
    val country: String? = null,
    /* v8 — ইউজারের পাতায় দেখানো হয়: পাসওয়ার্ড আছে কি না, ইমেইল প্রমাণিত কি না,
       আর কোড ছাড়াই পাসওয়ার্ড বসানোর ছাড় দেওয়া আছে কি না। */
    @SerialName("password_hash") val passwordHash: String? = null,
    @SerialName("email_verified") val emailVerified: Int = 0,
    @SerialName("otp_exempt") val otpExempt: Int = 0,
    /* ২০২৬-১০-০৮: তালিকাতেই অ্যাক্টিভিটি — শেষ কখন অ্যাপে ছিল, ৩০ দিনে কতক্ষণ, কত দিন। */
    @SerialName("last_active") val lastActive: Long = 0,
    @SerialName("seconds_30d") val seconds30d: Long = 0,
    @SerialName("days_30d") val days30d: Int = 0,
    /* ২০২৬-১০-০৯: তালিকার API এখন এগুলো সত্যিই পাঠায় (আগে পাঠাত না, অ্যাপ "no password ·
       no activity" ধরে নিত — ভুল)। has_password = 0/1; devices = চালু ডিভাইস; platforms = ফোন/TV। */
    @SerialName("has_password") val hasPasswordFlag: Int = 0,
    val devices: Int = 0,
    val platforms: List<String> = emptyList(),
) {
    val hasPassword: Boolean get() = hasPasswordFlag != 0 || !passwordHash.isNullOrBlank()
}
@Serializable data class UserList(val ok: Boolean = false, val users: List<AdminUser> = emptyList(), val total: Int? = null, val offset: Int = 0)

@Serializable data class AdminDevice(
    val id: String = "",
    val name: String? = null,
    val platform: String? = null,
    @SerialName("app_version") val appVersion: Int = 0,
    @SerialName("last_seen") val lastSeen: Long = 0,
    val revoked: Int = 0,
    /** থাকলে এই সারিটা একটা নির্দিষ্ট ফোনের স্থায়ী পরিচয়ের সাথে বাঁধা (v8+) */
    @SerialName("device_key") val deviceKey: String? = null,
)
@Serializable data class AdminDownload(
    val id: String = "",
    val type: String = "",
    @SerialName("tmdb_id") val tmdbId: Int = 0,
    val season: Int? = null,
    val episode: Int? = null,
    val quality: String? = null,
    val status: String = "",
    val created: Long = 0,
    val email: String? = null,
    /* ২০২৬-১০-০৯: নাম ও পোস্টার — "MOVIE #345" নয় */
    val title: String? = null,
    val poster: String? = null,
    @SerialName("size_bytes") val sizeBytes: Long? = null,
)
@Serializable data class DownloadList(val ok: Boolean = false, val downloads: List<AdminDownload> = emptyList())

/** One viewer's feedback note, as the account service stored it (2026-12-02). */
@Serializable data class FeedbackItem(
    val id: String = "",
    val ts: String = "",
    val email: String? = null,
    val category: String = "",
    val rating: Int = 0,
    val message: String = "",
    val appVersion: String? = null,
    val versionCode: Int = 0,
    val model: String? = null,
    val android: Int = 0,
    val hasImage: Boolean = false,
)
@Serializable data class FeedbackList(val ok: Boolean = false, val items: List<FeedbackItem> = emptyList())

@Serializable data class UserEntitlement(
    val plan: String = "free",
    @SerialName("max_devices") val maxDevices: Int = 3,
    @SerialName("max_downloads") val maxDownloads: Int = 0,
    @SerialName("max_quality") val maxQuality: String? = null,
)
@Serializable data class UserDetail(
    val ok: Boolean = false,
    val user: AdminUser = AdminUser(),
    val devices: List<AdminDevice> = emptyList(),
    val activeSessions: Int = 0,
    val downloads: List<AdminDownload> = emptyList(),
    val entitlement: UserEntitlement? = null,
    val activity: UserActivity? = null,
    val history: HistoryInfo = HistoryInfo(),
)
@Serializable data class HistoryInfo(val rows: Int = 0, val lastAt: Long = 0)

/* ---------------------------------------------------- activity (2026-10-08) */

@Serializable data class DayDevice(
    val deviceId: String = "", val platform: String = "android", val appVersion: Int = 0,
    val seconds: Long = 0, val firstAt: Long = 0, val lastAt: Long = 0,
)
@Serializable data class UserDay(val day: String = "", val seconds: Long = 0, val opens: Int = 0, val devices: List<DayDevice> = emptyList())
@Serializable data class UserActivity(
    val days: List<UserDay> = emptyList(),
    val totalSeconds: Long = 0,
    val activeDays: Int = 0,
    val hours: List<Int> = emptyList(),
)

@Serializable data class DailyRow(val day: String = "", val users: Int = 0, val android: Int = 0, val tv: Int = 0, val seconds: Long = 0, val opens: Int = 0)
@Serializable data class LiveRow(
    val userId: String = "", val email: String = "", val deviceId: String = "", val device: String = "",
    val platform: String = "android", val appVersion: Int = 0, val secondsToday: Long = 0, val lastAt: Long = 0,
)
@Serializable data class PlatformStat(val seconds: Long = 0, val users: Int = 0)
@Serializable data class VersionRow(val version: Int = 0, val n: Int = 0, val platform: String = "android")
@Serializable data class NewUserRow(val day: String = "", val n: Int = 0)
@Serializable data class TopTitleRow(
    val type: String = "", val id: Int = 0, val mbId: String? = null, val title: String = "", val poster: String? = null, val viewers: Int = 0,
)
@Serializable data class TopUserRow(val userId: String = "", val email: String = "", val seconds: Long = 0, val days: Int = 0, val lastAt: Long = 0)
@Serializable data class AdminStats(
    val ok: Boolean = false,
    val days: Int = 30,
    val liveWindowMs: Long = 0,
    val dau: Int = 0,
    val wau: Int = 0,
    val mau: Int = 0,
    /** The first day usage was recorded ("2026-10-10"); a week or month starting earlier is not a full one. */
    val dataSince: String? = null,
    val liveCount: Int = 0,
    // Counted by the worker over the whole live set (2026-11-06): the tiles used to
    // count platform rows inside the 60-row list slice while the headline counted
    // every live user, so the numbers could never agree.
    val livePhones: Int = 0,
    val liveTvs: Int = 0,
    val live: List<LiveRow> = emptyList(),
    val daily: List<DailyRow> = emptyList(),
    val hours: List<Int> = emptyList(),
    val platforms: Map<String, PlatformStat> = emptyMap(),
    val versions: List<VersionRow> = emptyList(),
    val newUsers: List<NewUserRow> = emptyList(),
    val multiDeviceUsers: Int = 0,
    val topTitles: List<TopTitleRow> = emptyList(),
    val topUsers: List<TopUserRow> = emptyList(),
)
@Serializable data class ActiveUser(
    val userId: String = "", val email: String = "", val status: String = "", val seconds: Long = 0, val opens: Int = 0,
    val days: Int = 0, val devices: Int = 0, val platforms: List<String> = emptyList(), val lastAt: Long = 0,
)
@Serializable data class ActiveList(val ok: Boolean = false, val users: List<ActiveUser> = emptyList())

@Serializable data class AuditRow(
    val at: Long = 0,
    val email: String = "",
    val action: String = "",
    val target: String? = null,
    val detail: String? = null,
    val ip: String? = null,
)
@Serializable data class AuditList(val ok: Boolean = false, val audit: List<AuditRow> = emptyList())

@Serializable data class SuspectIp(val ip: String = "", val emails: Int = 0, val codes: Int = 0)
@Serializable data class AttemptRow(
    val email: String = "",
    val ip: String? = null,
    val created: Long = 0,
    val used: Int = 0,
    val attempts: Int = 0,
    val purpose: String = "login",
)
@Serializable data class SecurityView(
    val ok: Boolean = false,
    val suspicious: List<SuspectIp> = emptyList(),
    val recent: List<AttemptRow> = emptyList(),
)

/* ---------------------------------------------------------- Signups & Abuse (2026-10-13) */
@Serializable data class BlockRes(val ok: Boolean = false, val error: String? = null, val blockedIps: List<String> = emptyList())
@Serializable data class AbuseDay(
    val day: String = "", val signups: Int = 0, val verified: Int = 0, val device: Int = 0,
    val watched: Int = 0, val returned: Int = 0, val active: Int = 0, val disposable: Int = 0, val typo: Int = 0,
)
@Serializable data class AbuseDomain(val domain: String = "", val n: Int = 0, val disposable: Boolean = false, val typo: Boolean = false)
@Serializable data class AbuseSignupIp(val ip: String = "", val emails: Int = 0, val codes: Int = 0, val used: Int? = null, val via: String? = null)
@Serializable data class AbuseShared(val device: String = "", val accounts: Int = 0, val users: List<String> = emptyList())
@Serializable data class AbuseManyDevices(@SerialName("user_id") val userId: String = "", val email: String = "", val devices: Int = 0)
@Serializable data class AbuseGwTotals(val noAccount: Int = 0, val badToken: Int = 0, val blocked: Int = 0, val limited: Int = 0)
@Serializable data class AbuseGwRow(val ip: String = "", val ua: String = "", val kind: String = "", val n: Int = 0, val via: String? = null, val isBlocked: Boolean = false)
@Serializable data class AbuseGateway(val mode: String = "off", val last24h: AbuseGwTotals = AbuseGwTotals(), val top: List<AbuseGwRow> = emptyList())
@Serializable data class BrevoAccount(val slot: Int = 0, val from: String = "", val ok: Boolean = false, val plan: String? = null, val creditsLeft: Int? = null, val error: String? = null)
@Serializable data class BrevoView(val accounts: List<BrevoAccount> = emptyList(), val creditsLeft: Int = 0, val dailyLimit: Int = 0)
@Serializable data class AbuseView(
    val ok: Boolean = false,
    val verdict: String = "",
    val realShare: Int? = null,
    val last7: AbuseDay = AbuseDay(),
    val series: List<AbuseDay> = emptyList(),
    val domains: List<AbuseDomain> = emptyList(),
    val signupIps: List<AbuseSignupIp> = emptyList(),
    val sharedDevices: List<AbuseShared> = emptyList(),
    val manyDevices: List<AbuseManyDevices> = emptyList(),
    val gateway: AbuseGateway = AbuseGateway(),
    val blockedIps: List<String> = emptyList(),
    val brevo: BrevoView = BrevoView(),
)

