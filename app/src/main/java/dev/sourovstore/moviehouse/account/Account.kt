package dev.sourovstore.moviehouse.account

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * অ্যাকাউন্ট — MovieHouse-এর সাইন-আপ / সাইন-ইন / সেশন।
 * =============================================================================
 * মালিকের নিয়ম: অ্যাকাউন্ট বাধ্যতামূলক। লগইন ছাড়া অ্যাপের ভেতরে ঢোকা যাবে না,
 * আর Skip করার কোনো পথ নেই।
 *
 * v7-এর ডিজাইন — **ইমেইল + পাসওয়ার্ড**, একটাই পর্দা:
 *   ১. ইউজার ইমেইল দেয় → [start] সার্ভারকে জিজ্ঞেস করে এরপর কী চাইতে হবে
 *      • `create`   — নতুন ইমেইল: পাসওয়ার্ড + কনফার্ম, তারপর ইমেইলের কোড
 *      • `password` — পাসওয়ার্ড আছে: শুধু পাসওয়ার্ড, **কোনো মেইল নয়**
 *      • `set`      — পুরনো ইউজার (পাসওয়ার্ড নেই): পাসওয়ার্ড + কনফার্ম, **কোনো মেইল নয়**
 *   ২. তাই Sign Up আর Sign In আলাদা বোতামের দরকান নেই — সার্ভারই পথ ঠিক করে।
 *   ৩. মেইলের ৬ ডিজিটের কোড এখন শুধু দুই জায়গায়: একেবারে নতুন অ্যাকাউন্ট বানানো,
 *      আর পাসওয়ার্ড ভুলে গেলে। ফলে মেইল খরচ আগের তুলনায় নগণ্য।
 *
 *   • টোকেন ফোনেই থাকে, ৯০ দিন। সার্ভার যেকোনো সময় বাতিল করতে পারে (ব্যান/লগআউট)।
 *   • প্রতিটি রিকোয়েস্টের সাথে অ্যাপ ভার্সন যায় — সার্ভার পুরনো ভার্সন ব্লক করতে পারে।
 *   • APK-তে কোনো সিক্রেট নেই। অ্যাডমিন কে, সেটাও সার্ভার বলে দেয় (`admin` ফ্ল্যাগ)।
 *   • পাসওয়ার্ড কখনো ফোনে রাখা হয় না — সার্ভারে PBKDF2 হ্যাশ হিসেবে থাকে।
 */
object Account {
    private const val PREF = "mh_account"
    private const val K_TOKEN = "token"
    private const val K_EMAIL = "email"
    private const val K_DEVICE = "device_id"
    private const val K_EXPIRES = "expires"

    private lateinit var sp: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** সাইন-ইন করা আছে কি না — UI সরাসরি এটার উপর দাঁড়িয়ে থাকে */
    var signedIn by mutableStateOf(false); private set
    var email by mutableStateOf<String?>(null); private set
    var user by mutableStateOf<MhUser?>(null); private set
    var entitlement by mutableStateOf<Entitlement?>(null); private set

    /** সার্ভার থেকে আসা সর্বশেষ কথা — নোটিশ ও বাধ্যতামূলক আপডেট */
    var notice by mutableStateOf<String?>(null); private set
    var minAppVersion by mutableStateOf(0); private set

    /**
     * এই অ্যাকাউন্টে পাসওয়ার্ড বসানো আছে কি না, আর সার্ভার সেটা বাধ্যতামূলক করেছে
     * কি না। পুরনো ১৬৯ জন ইউজার লগইন করা অবস্থাতেই আছেন — তাঁদের জন্য
     * [needsPassword] true হয়, আর তখন পাসওয়ার্ড বসানোর পর্দা এড়ানো যায় না।
     * দুটোই সার্ভার বলে (`/v1/auth/me`), তাই নিয়ম বদলাতে নতুন APK লাগে না।
     */
    var hasPassword by mutableStateOf(true); private set
    var passwordRequired by mutableStateOf(false); private set

    val needsPassword: Boolean get() = signedIn && passwordRequired && !hasPassword

    val isAdmin: Boolean get() = user?.admin == true

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (sp.getString(K_DEVICE, null) == null) {
            sp.edit().putString(K_DEVICE, UUID.randomUUID().toString()).apply()
        }
        val t = sp.getString(K_TOKEN, null)
        val exp = sp.getLong(K_EXPIRES, 0L)
        email = sp.getString(K_EMAIL, null)
        signedIn = t != null && (exp == 0L || exp > System.currentTimeMillis())
    }

    val deviceId: String get() = sp.getString(K_DEVICE, null) ?: "unknown"
    val token: String? get() = sp.getString(K_TOKEN, null)

    private fun save(token: String, mail: String, expiresAt: Long) {
        sp.edit().putString(K_TOKEN, token).putString(K_EMAIL, mail).putLong(K_EXPIRES, expiresAt).apply()
        email = mail
        signedIn = true
    }

    /** সেশন আর নেই — টোকেন সরে যায়, পরের পর্দা সাইন-ইন। */
    fun clear() {
        sp.edit().remove(K_TOKEN).remove(K_EXPIRES).apply()
        signedIn = false; user = null; entitlement = null
    }

    // ---------------------------------------------------------------- network

    private fun deviceName(): String = (Build.MANUFACTURER + " " + Build.MODEL).trim().take(40)

    /** সব কলে একই হেডার — টোকেন, অ্যাপ ভার্সন (সার্ভার-সাইড ফোর্স আপডেটের ভিত্তি) */
    private fun req(path: String, bodyJson: String?, auth: String? = token): Request {
        val b = Request.Builder()
            .url(BuildConfig.ACCOUNT_BASE + path)
            .header("User-Agent", "MovieHouse-Android/" + BuildConfig.VERSION_NAME)
            .header("X-App-Version", BuildConfig.VERSION_CODE.toString())
            .header("X-Device-Id", deviceId)
        if (auth != null) b.header("Authorization", "Bearer $auth")
        if (bodyJson != null) b.post(bodyJson.toRequestBody("application/json".toMediaType()))
        return b.build()
    }

    internal suspend fun call(path: String, bodyJson: String? = null, auth: String? = token): String =
        withContext(Dispatchers.IO) {
            client.newCall(req(path, bodyJson, auth)).execute().use { r ->
                r.body?.string() ?: "{}"
            }
        }

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** এই ফোনের পরিচয় — সার্ভার এটা দিয়েই বোঝে চেনা ফোন কি না (ডিভাইস কোটা ও
     *  পুরনো ইউজারের \"মেইল ছাড়াই পাসওয়ার্ড বসানো\" — দুটোই এর উপর দাঁড়ানো)। */
    private fun deviceJson() =
        "{\"id\":${q(deviceId)},\"name\":${q(deviceName())},\"platform\":\"android\"," +
            "\"appVersion\":${BuildConfig.VERSION_CODE}}"

    /** ধাপ ১ — ইমেইল দিলেই সার্ভার বলে দেয় এরপর কী চাইতে হবে */
    suspend fun start(mail: String): StartResult = runCatching {
        json.decodeFromString<StartResult>(
            call("/v1/auth/start", "{\"email\":${q(mail.trim())}}", auth = null)
        )
    }.getOrElse { StartResult(ok = false, error = "network") }

    /** নতুন অ্যাকাউন্ট — পাসওয়ার্ড জমা হয়, ইমেইল যাচাইয়ের কোড যায় (একটাই মেইল) */
    suspend fun signUp(mail: String, password: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(
            call(
                "/v1/auth/password/signup",
                "{\"email\":${q(mail.trim())},\"password\":${q(password)}}",
                auth = null,
            )
        )
    }.getOrElse { SimpleResult(ok = false, error = "network") }
        .also { if (it.ok) CodeGuard.recordSent(mail) }

    /** পাসওয়ার্ড দিয়ে ঢোকা — কোনো মেইল নয় */
    suspend fun passwordLogin(mail: String, password: String): VerifyResult = adopt(
        runCatching {
            json.decodeFromString<VerifyResult>(
                call(
                    "/v1/auth/password/login",
                    "{\"email\":${q(mail.trim())},\"password\":${q(password)},\"device\":${deviceJson()}}",
                    auth = null,
                )
            )
        }.getOrElse { VerifyResult(ok = false, error = "network") },
        mail,
    )

    /**
     * পুরনো ইউজার নিজের চেনা ফোনে পাসওয়ার্ড বসায় — মেইল ছাড়াই, আর সাথেই সেশন।
     * সার্ভার `otp_required` বললে ফোনটা অচেনা: তখন কোড পাঠিয়ে [resetPassword]।
     */
    suspend fun setPasswordFor(mail: String, password: String): VerifyResult = adopt(
        runCatching {
            json.decodeFromString<VerifyResult>(
                call(
                    "/v1/auth/password/set",
                    "{\"email\":${q(mail.trim())},\"password\":${q(password)},\"device\":${deviceJson()}}",
                    auth = null,
                )
            )
        }.getOrElse { VerifyResult(ok = false, error = "network") },
        mail,
    )

    /** ঢোকা অবস্থায় পাসওয়ার্ড বসানো/বদলানো (আগের পাসওয়ার্ড থাকলে [current] লাগবে) */
    suspend fun setMyPassword(password: String, current: String? = null): SimpleResult {
        val body = StringBuilder("{\"password\":${q(password)}")
        if (!current.isNullOrEmpty()) body.append(",\"current\":${q(current)}")
        body.append("}")
        val r = runCatching {
            json.decodeFromString<SimpleResult>(call("/v1/auth/password/set", body.toString()))
        }.getOrElse { SimpleResult(ok = false, error = "network") }
        if (r.ok) hasPassword = true
        return r
    }

    /** পাসওয়ার্ড ভুলে গেছি — একটা কোড যায় */
    suspend fun forgotPassword(mail: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(
            call("/v1/auth/password/forgot", "{\"email\":${q(mail.trim())}}", auth = null)
        )
    }.getOrElse { SimpleResult(ok = false, error = "network") }
        .also { if (it.ok) CodeGuard.recordSent(mail) }

    /** কোড + নতুন পাসওয়ার্ড → নতুন সেশন (আগের সব সেশন বাতিল হয়ে যায়) */
    suspend fun resetPassword(mail: String, code: String, password: String): VerifyResult = adopt(
        runCatching {
            json.decodeFromString<VerifyResult>(
                call(
                    "/v1/auth/password/reset",
                    "{\"email\":${q(mail.trim())},\"code\":${q(code.trim())}," +
                        "\"password\":${q(password)},\"device\":${deviceJson()}}",
                    auth = null,
                )
            )
        }.getOrElse { VerifyResult(ok = false, error = "network") },
        mail,
    )

    /** নতুন অ্যাকাউন্টের ইমেইল যাচাই (এবং পুরনো অ্যাপের পথও এটাই) */
    suspend fun verify(mail: String, code: String): VerifyResult = adopt(
        runCatching {
            json.decodeFromString<VerifyResult>(
                call(
                    "/v1/auth/verify",
                    "{\"email\":${q(mail.trim())},\"code\":${q(code.trim())},\"device\":${deviceJson()}}",
                    auth = null,
                )
            )
        }.getOrElse { VerifyResult(ok = false, error = "network") },
        mail,
    )

    /** ধাপ ১ (শুধু পুরনো পথ / কোড আবার পাঠানো) — ইমেইলে কোড */
    suspend fun requestCode(mail: String): RequestCodeResult {
        val res = runCatching {
            json.decodeFromString<RequestCodeResult>(
                call("/v1/auth/request-code", "{\"email\":${q(mail.trim())}}", auth = null)
            )
        }.getOrElse { RequestCodeResult(ok = false, error = "network") }
        // মেইল সত্যিই গেছে — তবেই লাগামের হিসাব এগোয়, নইলে ভুলের শাস্তি ইউজার পেত।
        if (res.ok) CodeGuard.recordSent(mail)
        return res
    }

    /** সেশন পাওয়া গেলে সেটা ফোনে বসিয়ে দেওয়া — সব পথের শেষ ধাপ একই। */
    private fun adopt(res: VerifyResult, mail: String): VerifyResult {
        if (res.ok && res.token != null) {
            save(res.token, mail.trim().lowercase(), res.expiresAt)
            CodeGuard.clear()
            user = res.user
            entitlement = res.entitlement
            hasPassword = res.user?.hasPassword ?: true
        }
        return res
    }

    /**
     * সেশন বাতিল বলে ধরে নেওয়ার মতো ভুলগুলো — ঠিক এই কয়েকটাই।
     *
     * আগে সার্ভারের *যেকোনো* ভুলেই টোকেন মুছে ফেলা হতো। ফলে বাধ্যতামূলক আপডেট
     * চালু করলেই (`update_required`, HTTP 426) সবাই সাইন-আউট হয়ে যেত, আর প্রত্যেককে
     * আবার ইমেইলের কোড দিয়ে ঢুকতে হতো — শুধু ২০২৬-০৯-০৭-এই এভাবে ২৬ জন একই
     * ফোনে দুবার লগইন করেছে, মানে বাজে খরচ হওয়া ২৬টা মেইল। এখন সার্ভার যতক্ষণ
     * স্পষ্ট করে "এই সেশন আর নেই" না বলে, ততক্ষণ টোকেন থাকে।
     */
    private val SESSION_GONE = setOf("unauthorized", "session_expired", "revoked", "banned")

    /** অ্যাপ চালু হলে — সেশন এখনো বৈধ কি না, অ্যাডমিন কি না, নোটিশ ও সর্বনিম্ন ভার্সন */
    suspend fun refresh(): Boolean {
        val t = token ?: return false
        val res = runCatching { json.decodeFromString<MeResult>(call("/v1/auth/me", auth = t)) }
            .getOrElse { return signedIn }        // নেটওয়ার্ক নেই — আগের অবস্থাই থাক
        if (!res.ok) { if (res.error in SESSION_GONE) clear(); return false }
        user = res.user; entitlement = res.entitlement
        notice = res.notice?.ifBlank { null }
        minAppVersion = res.minAppVersion
        hasPassword = res.hasPassword ?: (res.user?.hasPassword ?: true)
        passwordRequired = res.passwordRequired
        signedIn = true
        return true
    }

    suspend fun signOut() {
        runCatching { call("/v1/auth/logout", "{}") }
        clear()
    }
}

@Serializable
data class MhUser(
    val id: String,
    val email: String,
    val name: String? = null,
    val familyMode: Boolean = false,
    /** সার্ভার ঠিক করে — true হলেই অ্যাপে অ্যাডমিন এন্ট্রি দেখা যায়।
     *  ক্লায়েন্টে কোনো ইমেইল হার্ডকোড নেই, তাই APK খুলেও কে অ্যাডমিন জানা যায় না। */
    val admin: Boolean = false,
    /** পুরনো (পাসওয়ার্ডহীন) অ্যাকাউন্ট চেনার একমাত্র উপায় */
    val hasPassword: Boolean = true,
)

@Serializable
data class Entitlement(
    val plan: String = "free",
    val maxDevices: Int = 3,
    val maxQuality: String = "1080p",
    val ads: Boolean = false,
    val downloads: Int = 0,
    val expiresAt: Long? = null,
)

/** `/v1/auth/start` — এরপর কোন ঘরটা দেখাতে হবে, সার্ভারই বলে */
@Serializable
data class StartResult(
    val ok: Boolean = false,
    val exists: Boolean = false,
    val hasPassword: Boolean = false,
    /** "create" | "password" | "set" */
    val next: String = "",
    val error: String? = null,
    val errorCode: String? = null,
    val message: String? = null,
)

@Serializable
data class SimpleResult(
    val ok: Boolean = false,
    val expiresInMs: Long = 0,
    val error: String? = null,
    val errorCode: String? = null,
    val retryInMs: Long = 0,
    val rules: List<String> = emptyList(),
    val next: String? = null,
)

@Serializable
data class RequestCodeResult(
    val ok: Boolean = false,
    val expiresInMs: Long = 0,
    val error: String? = null,
    val errorCode: String? = null,
    val retryInMs: Long = 0,
)

@Serializable
data class VerifyResult(
    val ok: Boolean = false,
    val token: String? = null,
    val expiresAt: Long = 0,
    val user: MhUser? = null,
    val entitlement: Entitlement? = null,
    val deviceId: String? = null,
    val isNew: Boolean = false,
    val error: String? = null,
    val errorCode: String? = null,
    val left: Int? = null,
    val maxDevices: Int? = null,
    val retryInMs: Long = 0,
    val rules: List<String> = emptyList(),
    val next: String? = null,
)

@Serializable
data class MeResult(
    val ok: Boolean = false,
    val user: MhUser? = null,
    val entitlement: Entitlement? = null,
    val notice: String? = null,
    @SerialName("minAppVersion") val minAppVersion: Int = 0,
    val hasPassword: Boolean? = null,
    val passwordRequired: Boolean = false,
    val error: String? = null,
)
