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
 *   ৩. অ্যাডমিন সেশন ১২ ঘণ্টা, শুধু মেমোরিতে — অ্যাপ বন্ধ হলেই মুছে যায়,
 *      ফোন হারালেও কেউ প্যানেল খুলতে পারবে না।
 *   ৪. প্রতিটি কাজ সার্ভারে অডিট লগে লেখা থাকে।
 */
object AdminApi {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** ইচ্ছে করেই disk-এ নয় — অ্যাপ বন্ধ হলে অ্যাডমিন সেশন শেষ */
    var token by mutableStateOf<String?>(null); private set
    var email by mutableStateOf<String?>(null); private set
    val signedIn: Boolean get() = token != null

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private suspend fun call(path: String, body: String? = null): String = withContext(Dispatchers.IO) {
        val b = Request.Builder()
            .url(BuildConfig.ACCOUNT_BASE + path)
            .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
            .header("X-App-Version", BuildConfig.VERSION_CODE.toString())
        token?.let { b.header("Authorization", "Bearer $it") }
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
        if (r.ok && r.token != null) { token = r.token; email = mail.trim().lowercase(); null }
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
        "unauthorized", "not_found" -> "This email is not an admin."
        "store_unavailable" -> "The server is busy. Try again in a minute."
        else -> "Could not reach the server."
    }

    suspend fun signOut() {
        runCatching { call("/v1/admin/logout", "{}") }
        token = null; email = null
    }

    suspend fun overview(): Overview? = runCatching { json.decodeFromString<Overview>(call("/v1/admin/overview")) }.getOrNull()
    suspend fun users(query: String): UserList? =
        runCatching { json.decodeFromString<UserList>(call("/v1/admin/users?limit=50&q=" + java.net.URLEncoder.encode(query, "UTF-8"))) }.getOrNull()
    suspend fun downloads(): DownloadList? = runCatching { json.decodeFromString<DownloadList>(call("/v1/admin/downloads?limit=50")) }.getOrNull()
    suspend fun audit(): AuditList? = runCatching { json.decodeFromString<AuditList>(call("/v1/admin/audit?limit=60")) }.getOrNull()
    suspend fun security(): SecurityView? = runCatching { json.decodeFromString<SecurityView>(call("/v1/admin/security")) }.getOrNull()
    suspend fun userDetail(id: String): UserDetail? = runCatching { json.decodeFromString<UserDetail>(call("/v1/admin/users/$id")) }.getOrNull()
    suspend fun config(): Map<String, String> =
        runCatching { json.decodeFromString<ConfigRes>(call("/v1/admin/config")).config }.getOrDefault(emptyMap())

    suspend fun setConfig(patch: Map<String, String>): Boolean = runCatching {
        val body = patch.entries.joinToString(",", "{", "}") { "${q(it.key)}:${q(it.value)}" }
        json.decodeFromString<ConfigRes>(call("/v1/admin/config", body)).ok
    }.getOrDefault(false)

    suspend fun userAction(id: String, action: String, plan: String? = null, days: Int? = null): Boolean = runCatching {
        val body = buildString {
            append("{\"action\":").append(q(action))
            if (plan != null) append(",\"plan\":").append(q(plan))
            if (days != null) append(",\"days\":").append(days)
            append("}")
        }
        json.decodeFromString<Simple>(call("/v1/admin/users/$id/action", body)).ok
    }.getOrDefault(false)

    suspend fun revokeDownload(id: String): Boolean = runCatching {
        json.decodeFromString<Simple>(call("/v1/admin/downloads/$id/revoke", "{}")).ok
    }.getOrDefault(false)

    /** অ্যাডমিন হিসেবে সাইন-ইন করার সময় ডিফল্ট ইমেইল — নিজের অ্যাকাউন্টেরটাই */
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
)
@Serializable data class UserList(val ok: Boolean = false, val users: List<AdminUser> = emptyList())

@Serializable data class AdminDevice(
    val id: String = "",
    val name: String? = null,
    val platform: String? = null,
    @SerialName("app_version") val appVersion: Int = 0,
    @SerialName("last_seen") val lastSeen: Long = 0,
    val revoked: Int = 0,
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
)
@Serializable data class DownloadList(val ok: Boolean = false, val downloads: List<AdminDownload> = emptyList())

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
)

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
