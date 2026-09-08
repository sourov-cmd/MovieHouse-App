package dev.sourovstore.moviehouse.account

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * পাসওয়ার্ড দিয়ে অ্যাপ খোলা — ইমেইলের কোডের জন্য অপেক্ষা ছাড়াই।
 * =============================================================================
 * কেন এভাবে: সেশনের টোকেন সার্ভার বানায় (সেই গোপন চাবি একমাত্র সার্ভারেরই আছে),
 * তাই ক্লায়েন্ট নিজে নতুন সেশন বানাতে পারে না। কিন্তু যে টোকেনটা ইউজার একবার
 * পেয়েছে সেটা ৯০ দিন বৈধ — সেটাই তার পাসওয়ার্ড দিয়ে তালাবন্ধ করে রাখা হয়।
 * ফলে:
 *   • সাইন-আউট/লক করার পর একই ফোনে ফিরতে শুধু পাসওয়ার্ড লাগে, কোনো মেইল নয়।
 *   • পাসওয়ার্ড ভুলে গেলে ইমেইলের কোডই "Forgot password" — ওটা সবসময় আছে।
 *   • পাসওয়ার্ড ফোনেই থাকে, সার্ভারে যায় না; আমরা পাসওয়ার্ড কোথাও রাখি না,
 *     শুধু সেটা দিয়ে তৈরি চাবিতে টোকেন এনক্রিপ্ট করা থাকে (PBKDF2 + AES-GCM)।
 *
 * সৎ থাকার শর্ত: এটা "এই ফোনে দ্রুত ঢোকার" পাসওয়ার্ড, নতুন ফোনে নয় — UI-তে
 * ঠিক সেটাই লেখা থাকে, বেশি কিছু দাবি করা হয় না।
 */
object AppLock {
    private const val PREF = "mh_lock"
    private const val K_VER = "v"
    private const val K_SALT = "salt"
    private const val K_IV = "iv"
    private const val K_BLOB = "blob"
    private const val K_ITERS = "iters"
    private const val K_EMAIL = "email"
    private const val K_ALWAYS = "always_ask"
    private const val K_FAILS = "fails"

    /** ৫ বার ভুল পাসওয়ার্ড = তালা মুছে যায়, তখন ইমেইলের কোড দিয়েই ঢুকতে হবে। */
    const val MAX_FAILS = 5

    private var sp: SharedPreferences? = null

    /** পাসওয়ার্ড চাইতে হবে কি না — UI সরাসরি এটার উপর দাঁড়ায়। */
    var locked by mutableStateOf(false); private set
    var hasPassword by mutableStateOf(false); private set
    var failsLeft by mutableStateOf(MAX_FAILS); private set

    /** যে ইমেইলের সেশন তালাবন্দি আছে (পর্দায় দেখানোর জন্য)। */
    val lockedEmail: String? get() = sp?.getString(K_EMAIL, null)

    /** প্রতিবার অ্যাপ খুললেই পাসওয়ার্ড চাইবে কি না (ইউজারের পছন্দ)। */
    var alwaysAsk by mutableStateOf(false); private set

    /**
     * [Account.init] হওয়ার পরেই ডাকতে হয়: তখনই জানা যায় ফোনে সেশন আছে কি না।
     * তালা খোলা লাগবে যদি — পাসওয়ার্ড সেট করা আছে এবং (সেশন নেই, অথবা ইউজার
     * নিজেই বলেছে প্রতিবার জিজ্ঞেস করো)।
     */
    fun init(ctx: Context, signedIn: Boolean) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        sp = p
        hasPassword = p.getString(K_BLOB, null) != null && p.getInt(K_VER, 0) == 1
        alwaysAsk = p.getBoolean(K_ALWAYS, false)
        failsLeft = (MAX_FAILS - p.getInt(K_FAILS, 0)).coerceAtLeast(0)
        locked = hasPassword && (!signedIn || alwaysAsk)
    }

    fun updateAlwaysAsk(on: Boolean) {
        alwaysAsk = on
        sp?.edit()?.putBoolean(K_ALWAYS, on)?.apply()
    }

    /**
     * পাসওয়ার্ড বসানো/বদলানো। এখনকার সেশনের টোকেনটাই তালার ভেতরে ঢোকে,
     * তাই টোকেন না থাকলে (সাইন-ইন করা নেই) কিছু করার নেই।
     */
    fun setPassword(password: String, token: String, email: String, expiresAt: Long): Boolean {
        val p = sp ?: return false
        if (password.length < LockRules.MIN_PASSWORD) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val sealed = LockCrypto.seal(password, salt, LockRules.ITERATIONS, LockPayload.encode(token, email, expiresAt))
        p.edit()
            .putInt(K_VER, 1)
            .putString(K_SALT, LockCrypto.toHex(salt))
            .putString(K_IV, LockCrypto.toHex(sealed.iv))
            .putString(K_BLOB, LockCrypto.toHex(sealed.cipherText))
            .putInt(K_ITERS, LockRules.ITERATIONS)
            .putString(K_EMAIL, email)
            .putInt(K_FAILS, 0)
            .apply()
        hasPassword = true
        failsLeft = MAX_FAILS
        return true
    }

    /** পাসওয়ার্ড দিয়ে খোলা। ঠিক হলে সেশন ফিরিয়ে দেওয়া হয়, নইলে null। */
    fun unlock(password: String): LockPayload? {
        val p = sp ?: return null
        val salt = p.getString(K_SALT, null) ?: return null
        val iv = p.getString(K_IV, null) ?: return null
        val blob = p.getString(K_BLOB, null) ?: return null
        val iters = p.getInt(K_ITERS, LockRules.ITERATIONS)
        val plain = runCatching {
            LockCrypto.open(
                password,
                LockCrypto.fromHex(salt),
                iters,
                LockCrypto.Sealed(LockCrypto.fromHex(iv), LockCrypto.fromHex(blob)),
            )
        }.getOrNull()
        if (plain == null) {
            val fails = p.getInt(K_FAILS, 0) + 1
            p.edit().putInt(K_FAILS, fails).apply()
            failsLeft = (MAX_FAILS - fails).coerceAtLeast(0)
            if (fails >= MAX_FAILS) forget()      // অফলাইনে অসীমবার চেষ্টা করতে দেওয়া হয় না
            return null
        }
        p.edit().putInt(K_FAILS, 0).apply()
        failsLeft = MAX_FAILS
        val payload = LockPayload.decode(plain) ?: return null
        locked = false
        return payload
    }

    /** অ্যাপ তালা দেওয়া: টোকেন ফোন থেকে সরে যায়, শুধু এনক্রিপ্ট করা কপিটাই থাকে। */
    fun lock() {
        if (!hasPassword) return
        locked = true
    }

    /** তালা খোলার দরকার নেই — সাইন-ইন হয়ে গেছে। */
    fun markOpen() {
        locked = false
    }

    /** পাসওয়ার্ড তুলে দেওয়া (সেটিংস থেকে, বা ৫ বার ভুল হলে)। */
    fun forget() {
        sp?.edit()?.remove(K_VER)?.remove(K_SALT)?.remove(K_IV)?.remove(K_BLOB)
            ?.remove(K_ITERS)?.remove(K_EMAIL)?.remove(K_FAILS)?.apply()
        hasPassword = false
        failsLeft = MAX_FAILS
        locked = false
    }

    /**
     * সার্ভার বলেছে সেশনটা আর নেই (ব্যান, রিভোক, ৯০ দিন শেষ) — তখন তালার ভেতরের
     * টোকেনটাও অর্থহীন, তাই পাসওয়ার্ডটা রেখে দেওয়া মানে ইউজারকে ধোঁকা দেওয়া।
     */
    fun onSessionGone() {
        if (hasPassword) forget()
    }
}

/** সংখ্যাগুলো এক জায়গায় — টেস্টও এখান থেকেই পড়ে। */
object LockRules {
    const val MIN_PASSWORD = 6
    const val ITERATIONS = 120_000
}

/** তালার ভেতরে যা থাকে: টোকেন, ইমেইল, কতদিন বৈধ। */
data class LockPayload(val token: String, val email: String, val expiresAt: Long) {
    companion object {
        fun encode(token: String, email: String, expiresAt: Long): ByteArray =
            "1\n$token\n$email\n$expiresAt".toByteArray(Charsets.UTF_8)

        fun decode(bytes: ByteArray): LockPayload? {
            val parts = String(bytes, Charsets.UTF_8).split("\n")
            if (parts.size < 4 || parts[0] != "1") return null
            val exp = parts[3].toLongOrNull() ?: return null
            if (parts[1].isBlank()) return null
            return LockPayload(parts[1], parts[2], exp)
        }
    }
}

/**
 * পাসওয়ার্ড → চাবি → এনক্রিপ্ট/ডিক্রিপ্ট। পুরোপুরি সাধারণ Java crypto, কোনো
 * Android ক্লাস নেই — তাই এটা ইউনিট টেস্টেই যাচাই করা যায়।
 *
 * PBKDF2WithHmacSHA1 বেছে নেওয়া হয়েছে কারণ minSdk 24-এও এটা আছে (SHA256 ভ্যারিয়েন্ট
 * API 26 থেকে)। AES-256-GCM, তাই ভুল পাসওয়ার্ড দিলে ডিক্রিপশন নিজেই ব্যর্থ হয় —
 * পাসওয়ার্ডের কোনো হ্যাশ আলাদা করে রাখতে হয় না।
 */
object LockCrypto {
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private const val IV_BYTES = 12
    private val HEX = "0123456789abcdef".toCharArray()

    data class Sealed(val iv: ByteArray, val cipherText: ByteArray)

    fun deriveKey(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).encoded
    }

    fun seal(password: String, salt: ByteArray, iterations: Int, plain: ByteArray): Sealed {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(deriveKey(password, salt, iterations), "AES"), GCMParameterSpec(TAG_BITS, iv))
        return Sealed(iv, c.doFinal(plain))
    }

    /** ভুল পাসওয়ার্ড হলে exception — কলার সেটা ধরে "ভুল" বলে। */
    fun open(password: String, salt: ByteArray, iterations: Int, sealed: Sealed): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(deriveKey(password, salt, iterations), "AES"), GCMParameterSpec(TAG_BITS, sealed.iv))
        return c.doFinal(sealed.cipherText)
    }

    fun toHex(b: ByteArray): String {
        val out = CharArray(b.size * 2)
        for (i in b.indices) {
            val v = b[i].toInt() and 0xff
            out[i * 2] = HEX[v ushr 4]
            out[i * 2 + 1] = HEX[v and 0x0f]
        }
        return String(out)
    }

    fun fromHex(s: String): ByteArray {
        require(s.length % 2 == 0) { "bad hex" }
        val out = ByteArray(s.length / 2)
        for (i in out.indices) out[i] = ((hexVal(s[i * 2]) shl 4) or hexVal(s[i * 2 + 1])).toByte()
        return out
    }

    private fun hexVal(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> throw IllegalArgumentException("bad hex char")
    }
}
