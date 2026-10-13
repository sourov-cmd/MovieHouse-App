package dev.sourovstore.moviehouse.account

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sourovstore.moviehouse.core.BuildConfig
import dev.sourovstore.moviehouse.data.AppIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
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
    private const val K_DEVICE_KEY = "device_key"
    private const val K_EXPIRES = "expires"
    // প্রতি-সেশন সাইনিং চাবি (round 1) — সার্ভার সাইন-ইনে দেয়, ঐ ফোনেই থাকে।
    private const val K_SIGN_KEY = "sign_key"
    private const val K_SIGN_VER = "sign_ver"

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
        if (sp.getString(K_DEVICE_KEY, null) == null) {
            sp.edit().putString(K_DEVICE_KEY, stableKey(ctx)).apply()
        }
        if (sp.getString(K_DEVICE, null) == null) {
            /* আইডিটাও ঐ স্থায়ী পরিচয় থেকেই বানানো — তাই অ্যাপ মুছে আবার বসালেও
               একই ফোন সার্ভারের চোখে একই ফোন থাকে (নিচের ব্যাখ্যা দেখুন)। */
            val k = sp.getString(K_DEVICE_KEY, null)
            sp.edit().putString(K_DEVICE, if (k.isNullOrEmpty()) UUID.randomUUID().toString() else "and-" + k.take(32)).apply()
        }
        val t = sp.getString(K_TOKEN, null)
        val exp = sp.getLong(K_EXPIRES, 0L)
        email = sp.getString(K_EMAIL, null)
        signedIn = t != null && (exp == 0L || exp > System.currentTimeMillis())
    }

    val deviceId: String get() = sp.getString(K_DEVICE, null) ?: "unknown"

    /**
     * এই ফোনের স্থায়ী পরিচয় — v8-এর আসল ফিক্স।
     * -------------------------------------------------------------------------
     * v7 পর্যন্ত device id ছিল `UUID.randomUUID()`, শুধু SharedPreferences-এ জমা।
     * অ্যাপ আনইনস্টল বা "Clear data" করলেই সেটা হারিয়ে যেত আর নতুন আইডি বসত —
     * সার্ভার তখন সেটাকে **আলাদা একটা ফোন** ভাবত। মালিকের একটামাত্র ফোনই এভাবে
     * ফ্রি প্ল্যানের তিনটে স্লট খেয়ে ফেলেছিল, ফলে সঠিক পাসওয়ার্ড দিয়েও
     * "This account is already on 3 devices" এসে তিনি নিজের অ্যাকাউন্টে ঢুকতে
     * পারছিলেন না।
     *
     * এখন পরিচয়টা আসে `Settings.Secure.ANDROID_ID` থেকে, SHA-256 করে (কাঁচা
     * আইডিটা কখনো সার্ভারে যায় না, তাই ট্র্যাকিং-যোগ্য কিছু পাঠানো হচ্ছে না)।
     * ANDROID_ID রি-ইনস্টলে বদলায় না, তাই একই ফোন সব সময় একই স্লট নেয়। কোনো
     * কারণে সেটা না পাওয়া গেলে random UUID-ই ফলব্যাক — তখন সার্ভার নাম মিলিয়ে
     * পুরনো স্লটটা ছেড়ে দেয়, কেউ আটকে থাকে না।
     */
    val deviceKey: String get() = sp.getString(K_DEVICE_KEY, null) ?: ""

    private fun stableKey(ctx: Context): String {
        val raw = runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull()
        if (raw.isNullOrBlank() || raw == "9774d56d682e549c") return UUID.randomUUID().toString().replace("-", "")
        val d = MessageDigest.getInstance("SHA-256").digest(("mh:" + raw).toByteArray())
        return d.joinToString("") { "%02x".format(it) }.take(40)
    }
    val token: String? get() = sp.getString(K_TOKEN, null)

    /** প্রতি-রিকোয়েস্ট সাইনিং-এর চাবি ও তার version (ReqSigner পড়ে)। সাইন-ইন না থাকলে null। */
    val signKey: String? get() = sp.getString(K_SIGN_KEY, null)
    val signKeyVersion: Int get() = sp.getInt(K_SIGN_VER, 1)

    private fun save(token: String, mail: String, expiresAt: Long, signKey: String? = null, signVer: Int = 1) {
        val e = sp.edit().putString(K_TOKEN, token).putString(K_EMAIL, mail).putLong(K_EXPIRES, expiresAt)
        // চাবি শুধু তখনই লেখা হয় যখন সার্ভার দেয় (পুরনো সেশন রিফ্রেশে null এলে আগেরটা থাকে)।
        if (!signKey.isNullOrEmpty()) e.putString(K_SIGN_KEY, signKey).putInt(K_SIGN_VER, signVer)
        e.apply()
        email = mail
        signedIn = true
    }

    /** সেশন আর নেই — টোকেন সরে যায়, পরের পর্দা সাইন-ইন। */
    fun clear() {
        sp.edit().remove(K_TOKEN).remove(K_EXPIRES).remove(K_SIGN_KEY).remove(K_SIGN_VER).apply()
        signedIn = false; user = null; entitlement = null
    }

    // ---------------------------------------------------------------- network

    private fun deviceName(): String = (Build.MANUFACTURER + " " + Build.MODEL).trim().take(40)

    /** সব কলে একই হেডার — টোকেন, অ্যাপ ভার্সন (সার্ভার-সাইড ফোর্স আপডেটের ভিত্তি) */
    private fun req(path: String, bodyJson: String?, auth: String? = token): Request {
        val b = Request.Builder()
            .url(BuildConfig.ACCOUNT_BASE + path)
            .header("User-Agent", AppIdentity.userAgent)
            .header("X-App-Version", AppIdentity.apiVersionCode.toString())
            .header("X-Device-Id", deviceId)
        AppIdentity.extraHeaders().forEach { (k, v) -> b.header(k, v) }
        if (auth != null) b.header("Authorization", "Bearer $auth")
        // প্রতি-রিকোয়েস্ট সাইন (round 1) — চাবি থাকলে (সাইন-ইন করা থাকলে) যোগ হয়;
        // সাইন-ইন/স্টার্ট কলে চাবি নেই, তাই ওগুলো আগের মতোই অস্বাক্ষরিত থাকে।
        dev.sourovstore.moviehouse.data.ReqSigner.headers(if (bodyJson != null) "POST" else "GET", path, bodyJson)
            .forEach { (k, v) -> b.header(k, v) }
        if (bodyJson != null) b.post(bodyJson.toRequestBody("application/json".toMediaType()))
        return b.build()
    }

    suspend fun call(path: String, bodyJson: String? = null, auth: String? = token): String =
        withContext(Dispatchers.IO) {
            client.newCall(req(path, bodyJson, auth)).execute().use { r ->
                r.body?.string() ?: "{}"
            }
        }

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    /** এই ফোনের পরিচয় — সার্ভার এটা দিয়েই বোঝে চেনা ফোন কি না (ডিভাইস কোটা ও
     *  পুরনো ইউজারের \"মেইল ছাড়াই পাসওয়ার্ড বসানো\" — দুটোই এর উপর দাঁড়ানো)। */
    private fun deviceJson() =
        "{\"id\":${q(deviceId)},\"key\":${q(deviceKey)},\"name\":${q(deviceName())}," +
            "\"platform\":\"${AppIdentity.variant}\",\"appVersion\":${AppIdentity.apiVersionCode}}"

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
     * পুরনো ইউজার পাসওয়ার্ড বসায় — নিজের চেনা ফোনে **মেইল ছাড়াই**, আর সাথেই সেশন।
     * ফোনটা অচেনা হলে সার্ভার `otp_required` বলে; তখন অ্যাপ [setPasswordCode] দিয়ে
     * একটা কোড পাঠায় আর পরের পাতায় [code] সহ আবার এটাই ডাকে (দুই ধাপ, এক পাতায় নয়)।
     */
    suspend fun setPasswordFor(mail: String, password: String, code: String? = null): VerifyResult = adopt(
        runCatching {
            val body = StringBuilder("{\"email\":${q(mail.trim())},\"password\":${q(password)}")
            if (!code.isNullOrBlank()) body.append(",\"code\":${q(code.trim())}")
            body.append(",\"device\":${deviceJson()}}")
            json.decodeFromString<VerifyResult>(
                call("/v1/auth/password/set", body.toString(), auth = null)
            )
        }.getOrElse { VerifyResult(ok = false, error = "network") },
        mail,
    )

    /** অচেনা ফোন থেকে পাসওয়ার্ড বসানোর কোড — পাসওয়ার্ড লেখার *পরে* পাঠানো হয় */
    suspend fun setPasswordCode(mail: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(
            call("/v1/auth/password/set/code", "{\"email\":${q(mail.trim())}}", auth = null)
        )
    }.getOrElse { SimpleResult(ok = false, error = "network") }
        .also { if (it.ok) CodeGuard.recordSent(mail) }

    /**
     * কোডটা ঠিক কি না — কোড খরচ না করেই।
     * "আগে কোড, তারপর পাসওয়ার্ড" — দুই পাতার ফ্লোতে প্রথম পাতা এটাই ডাকে, তাই ভুল
     * কোড হলে ইউজার পাসওয়ার্ড লেখার পরিশ্রমটাই করে না।
     */
    suspend fun checkCode(mail: String, code: String, purpose: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(
            call(
                "/v1/auth/code/check",
                "{\"email\":${q(mail.trim())},\"code\":${q(code.trim())},\"purpose\":${q(purpose)}}",
                auth = null,
            )
        )
    }.getOrElse { SimpleResult(ok = false, error = "network") }

    /**
     * ডিভাইস কোটা ভরে গেলে সাইন-ইনের পর্দা থেকেই একটা ফোন সরানো।
     * মালিকানার প্রমাণ অ্যাকাউন্টের পাসওয়ার্ড, তাই কোনো মেইল লাগে না।
     */
    suspend fun releaseDevice(mail: String, password: String, deviceId: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(
            call(
                "/v1/auth/devices/release",
                "{\"email\":${q(mail.trim())},\"password\":${q(password)},\"deviceId\":${q(deviceId)}}",
                auth = null,
            )
        )
    }.getOrElse { SimpleResult(ok = false, error = "network") }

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

    /**
     * SIGN IN WITH THE PHONE (TV, 2026-10-01). The TV asks mh-account for a short code and a
     * QR (`/v1/tvlink/start`, with this device's identity, so the session the phone approves
     * is THIS device's slot), then asks every few seconds (`/v1/tvlink/poll`) until the phone
     * has signed in on the link page. The session that comes back is adopted exactly like a
     * password sign-in. Additive only: the phone app never calls these.
     */
    suspend fun linkStart(): LinkStart = runCatching {
        json.decodeFromString<LinkStart>(call("/v1/tvlink/start", "{\"device\":${deviceJson()}}", auth = null))
    }.getOrElse { LinkStart(ok = false, error = "network") }

    suspend fun linkPoll(code: String, poll: String): LinkPoll {
        val raw = runCatching {
            call("/v1/tvlink/poll", "{\"code\":${q(code)},\"poll\":${q(poll)}}", auth = null)
        }.getOrElse { return LinkPoll(ok = false, error = "network") }
        val p = runCatching { json.decodeFromString<LinkPoll>(raw) }.getOrElse { LinkPoll(ok = false, error = "bad_answer") }
        if (p.ok && p.status == "done" && p.session != null && !p.email.isNullOrBlank()) adopt(p.session, p.email)
        return p
    }

    /**
     * SIGN THE TV IN FROM THE PHONE (2026-10-05, owner's round).
     * The phone, signed in already, scanned the TV's QR (or typed its 8-character code):
     *   linkCheck   → is the code alive, and which TV is it ("Living room TV")?
     *   linkApprove → the server issues the TV a session of its own, through the same door as a
     *                 password typed on it (device limit, bans, plan — all the usual rules), with
     *                 THIS phone's session as the proof. No e-mail, no password on the phone.
     *   linkCancel  → the TV left its sign-in page: its code dies at once (TV app only).
     *   revokeDevice → free a slot from the device-limit answer, then approve again.
     */
    suspend fun linkCheck(code: String): LinkCheck = runCatching {
        json.decodeFromString<LinkCheck>(call("/v1/tvlink/check", "{\"code\":${q(code.trim())}}", auth = null))
    }.getOrElse { LinkCheck(ok = false, error = "network") }

    suspend fun linkApprove(code: String): LinkApprove {
        val t = token ?: return LinkApprove(ok = false, error = "unauthorized", errorCode = "unauthorized")
        return runCatching {
            json.decodeFromString<LinkApprove>(call("/v1/tvlink/approve", "{\"code\":${q(code.trim())}}", auth = t))
        }.getOrElse { LinkApprove(ok = false, error = "network", errorCode = "network") }
    }

    suspend fun linkCancel(code: String, poll: String) {
        runCatching { call("/v1/tvlink/cancel", "{\"code\":${q(code)},\"poll\":${q(poll)}}", auth = null) }
    }

    suspend fun revokeDevice(deviceId: String): SimpleResult = runCatching {
        json.decodeFromString<SimpleResult>(call("/v1/auth/devices/revoke", "{\"deviceId\":${q(deviceId)}}"))
    }.getOrElse { SimpleResult(ok = false, error = "network") }

    /** সেশন পাওয়া গেলে সেটা ফোনে বসিয়ে দেওয়া — সব পথের শেষ ধাপ একই। */
    private fun adopt(res: VerifyResult, mail: String): VerifyResult {
        if (res.ok && res.token != null) {
            save(res.token, mail.trim().lowercase(), res.expiresAt, res.signKey, res.signKeyVersion)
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
    /** 1.2.49: "gamil.com" → the server's corrected address (reason = "email_typo"). */
    val suggestion: String? = null,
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
    /** সার্ভারের নিজের কথা (maintenance / busy) — থাকলে পর্দায় সেটাই দেখানো হয়। */
    val message: String? = null,
    /** 1.2.49: the corrected address when the server saw a typo (gamil.com → gmail.com). */
    val suggestion: String? = null,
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
    // প্রতি-রিকোয়েস্ট সাইনিং চাবি (round 1) — সাইন-ইনে একবারই আসে।
    val signKey: String? = null,
    val signKeyVersion: Int = 1,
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
    /** device_limit হলে — কোন কোন ফোন স্লট নিয়ে আছে */
    val deviceList: List<DeviceInfo> = emptyList(),
    /** সার্ভারের নিজের কথা (maintenance / busy) — থাকলে পর্দায় সেটাই দেখানো হয়। */
    val message: String? = null,
)

/** `/v1/tvlink/start` (TV sign-in with the phone). */
@Serializable
data class LinkStart(
    val ok: Boolean = false,
    val code: String = "",
    val poll: String = "",
    val url: String = "",
    val expiresAt: Long = 0,
    /** Seconds the code lives — counted on the TV's own clock, which may be wrong by hours. */
    val expiresIn: Int = 600,
    val interval: Int = 3,
    val error: String? = null,
)

/** `/v1/tvlink/poll`: "waiting" until the phone signs in, then "done" with the session. */
@Serializable
data class LinkPoll(
    val ok: Boolean = false,
    val status: String = "",
    val email: String? = null,
    val session: VerifyResult? = null,
    val error: String? = null,
)

/** `/v1/tvlink/check` — the code is alive and belongs to this TV. */
@Serializable
data class LinkCheck(
    val ok: Boolean = false,
    val device: String = "TV",
    val expiresIn: Int = 0,
    /** "expired" | "used" | "network" */
    val error: String? = null,
)

/** `/v1/tvlink/approve` — done, or the app's own refusal (device_limit with the list, …). */
@Serializable
data class LinkApprove(
    val ok: Boolean = false,
    val done: Boolean = false,
    val device: String = "TV",
    val email: String? = null,
    val error: String? = null,
    val errorCode: String? = null,
    val message: String? = null,
    val maxDevices: Int? = null,
    val retryInMs: Long = 0,
    val deviceList: List<DeviceInfo> = emptyList(),
)

/** device_limit-এর উত্তরে সার্ভার যে ফোনগুলোর তালিকা পাঠায় (ইউজার একটা বেছে সরাবে) */
@Serializable
data class DeviceInfo(
    val id: String,
    val name: String = "Unknown device",
    val platform: String = "android",
    val appVersion: Int? = null,
    val lastSeen: Long = 0,
    val thisPhone: Boolean = false,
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
