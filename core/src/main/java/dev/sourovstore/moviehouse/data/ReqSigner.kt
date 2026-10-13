package dev.sourovstore.moviehouse.data

import android.util.Base64
import dev.sourovstore.moviehouse.account.Account
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * প্রতি-রিকোয়েস্ট সাইন (protection round 1, 2026-10-13)।
 * =============================================================================
 * সার্ভার সাইন-ইনে একটা base64 HMAC চাবি দেয় (`Account`-এ জমা থাকে, ঐ ফোনেই)।
 * এরপর প্রতিটা API/account কলে এই তিনটা হেডার যোগ হয় — শুধু সাইন-ইন করা থাকলে
 * (চাবি না থাকলে কিছুই যোগ হয় না, তাই সাইন-ইনের আগের কল অপরিবর্তিত):
 *
 *   X-MH-Sig : <ts_ms>|<keyVersion>|<base64 HMAC-SHA256(canonical)>
 *   X-MH-Dev : <deviceKey>
 *   X-MH-BH  : <sha256hex(body)>
 *
 * canonical = METHOD "\n" pathname "\n" ts_ms "\n" sha256hex(body||"") "\n" deviceKey
 *
 * সার্ভার শুধু pathname সাইন করে (query ও শেষের "/" বাদ), তাই এখানেও হুবহু তাই।
 * সৎ কথা: চাবি ফোনে আছে, তাই রুট করা ফোনে কেউ চাবি+টোকেন দুটোই বের করলে ঐ এক
 * সেশন নকল করতে পারে — কিন্তু শুধু টোকেন চুরি করে স্ক্রিপ্ট/পিসি দিয়ে চালানো আটকায়,
 * আর পুরনো রিকোয়েস্ট রিপ্লে করাও (ts ৫ মিনিটে বাসি হয়)।
 */
object ReqSigner {

    /** [path] হতে পারে query সহ (যেমন `/v1/row/x?page=2`); এখানে pathname-ই সাইন হয়। */
    fun headers(method: String, path: String, body: String?): Map<String, String> {
        val key = runCatching { Account.signKey }.getOrNull() ?: return emptyMap()
        if (key.isEmpty()) return emptyMap()
        val dev = runCatching { Account.deviceKey }.getOrNull() ?: ""
        val ver = runCatching { Account.signKeyVersion }.getOrNull() ?: 1
        val ts = System.currentTimeMillis()
        val bodyHash = sha256hex(body ?: "")
        val pathname = path.substringBefore('?').trimEnd('/').ifEmpty { "/" }
        val canonical = method.uppercase() + "\n" + pathname + "\n" + ts + "\n" + bodyHash + "\n" + dev
        val mac = hmac(key, canonical) ?: return emptyMap()
        return mapOf(
            "X-MH-Sig" to "$ts|$ver|$mac",
            "X-MH-Dev" to dev,
            "X-MH-BH" to bodyHash,
        )
    }

    private fun hmac(keyB64: String, msg: String): String? = runCatching {
        val raw = Base64.decode(keyB64, Base64.DEFAULT)
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(raw, "HmacSHA256"))
        // NO_WRAP = প্রমিত base64, padding সহ, লাইন ব্রেক ছাড়া — সার্ভারের btoa-র সাথে হুবহু মেলে
        Base64.encodeToString(m.doFinal(msg.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }.getOrNull()

    private fun sha256hex(s: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }
}
