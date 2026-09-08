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
 * মালিকের নিয়ম: অ্যাকাউন্ট বাধ্যতামূলক। লগইন ছাড়া অ্যাপের ভেতরে ঢোকা যাবে না।
 *
 * ডিজাইন:
 *   • ঢোকার মূল পথ ইমেইলে আসা ৬ ডিজিটের কোড (sign-up ও sign-in একই পথ)।
 *   • ইচ্ছে করলে ইউজার একটা পাসওয়ার্ড বসাতে পারে ([AppLock]) — তখন এই ফোনে ফিরতে
 *     আর মেইল লাগে না; পাসওয়ার্ড ভুলে গেলে ইমেইলের কোডই "Forgot password"।
 *   • টোকেন ফোনেই থাকে, ৯০ দিন। সার্ভার যেকোনো সময় বাতিল করতে পারে (ব্যান/লগআউট)।
 *   • প্রতিটি রিকোয়েস্টের সাথে অ্যাপ ভার্সন যায় — সার্ভার পুরনো ভার্সন ব্লক করতে পারে।
 *   • APK-তে কোনো সিক্রেট নেই। অ্যাডমিন কে, সেটাও সার্ভার বলে দেয় (`admin` ফ্ল্যাগ)।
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

    /**
     * সার্ভার বলেছে সেশন আর নেই — টোকেন যায়, আর পাসওয়ার্ডের তালাটাও যায় (কারণ
     * তালার ভেতরে ওই মরা টোকেনটাই ছিল, ওটা দিয়ে আর ঢোকা যাবে না)।
     */
    fun clear() {
        forgetToken()
        AppLock.onSessionGone()
    }

    /** শুধু ফোনের টোকেন সরানো — পাসওয়ার্ডের তালা অক্ষত থাকে (অ্যাপ লক করা)। */
    fun lockLocal() {
        forgetToken()
        AppLock.lock()
    }

    private fun forgetToken() {
        sp.edit().remove(K_TOKEN).remove(K_EXPIRES).apply()
        signedIn = false; user = null; entitlement = null
    }

    /** পাসওয়ার্ড দিয়ে তালা খোলার পর সেশনটা ফিরিয়ে দেওয়া হয়। */
    fun restoreSession(payload: LockPayload) {
        save(payload.token, payload.email, payload.expiresAt)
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

    /** ধাপ ১ — ইমেইলে কোড পাঠাও (নতুন হলে অ্যাকাউন্ট নিজেই তৈরি হয়) */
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

    /** ধাপ ২ — কোড মিলিয়ে সেশন নাও */
    suspend fun verify(mail: String, code: String): VerifyResult {
        val body = "{\"email\":${q(mail.trim())},\"code\":${q(code.trim())}," +
            "\"device\":{\"id\":${q(deviceId)},\"name\":${q(deviceName())}," +
            "\"appVersion\":${BuildConfig.VERSION_CODE}}}"
        val res = runCatching {
            json.decodeFromString<VerifyResult>(call("/v1/auth/verify", body, auth = null))
        }.getOrElse { VerifyResult(ok = false, error = "network") }
        if (res.ok && res.token != null) {
            save(res.token, mail.trim().lowercase(), res.expiresAt)
            CodeGuard.clear()
            AppLock.markOpen()
            user = res.user
            entitlement = res.entitlement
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

@Serializable
data class RequestCodeResult(
    val ok: Boolean = false,
    val expiresInMs: Long = 0,
    val error: String? = null,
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
    val left: Int? = null,
    val maxDevices: Int? = null,
)

@Serializable
data class MeResult(
    val ok: Boolean = false,
    val user: MhUser? = null,
    val entitlement: Entitlement? = null,
    val notice: String? = null,
    @SerialName("minAppVersion") val minAppVersion: Int = 0,
    val error: String? = null,
)
