package dev.sourovstore.moviehouse.account

import android.content.Context
import android.content.SharedPreferences

/**
 * কোড চাওয়ার লাগাম — প্রতিটা মেইলের দাম আছে।
 * =============================================================================
 * সমস্যা: একজন ইউজার বারবার "Resend code" চাপলে প্রতিবার একটা করে মেইল যায়।
 * ফ্রি কোটা দিনে ৩০০, তাই কয়েকজন মিলেই পুরো দিনের কোটা শেষ করে দিতে পারে —
 * তখন বাকি সবাই লগইন করতে পারবে না।
 *
 * নিয়ম (একই ইমেইলের জন্য, ধাপে ধাপে বাড়ে):
 *   ১ম কোড → সাথে সাথে
 *   এরপর অপেক্ষা: ৬০ সেকেন্ড → ২ মিনিট → ৪ মিনিট → ৮ মিনিট → ১৫ মিনিট
 *   ষষ্ঠবারের পর → ২৪ ঘণ্টা বন্ধ (তখন শুধু আগের পাঠানো কোডটাই কাজে লাগবে)
 * সফলভাবে সাইন-ইন হয়ে গেলে হিসাব শূন্য।
 *
 * প্রথম ধাপ ৬০ সেকেন্ড কেন, ৪৩ নয়: সার্ভার নিজেই ৬০ সেকেন্ডের আগে দ্বিতীয় কোড
 * পাঠায় না (`cooldown`)। ৪৩ সেকেন্ডে বোতাম খুলে দিলে ইউজার চাপত আর সার্ভার
 * "অপেক্ষা করুন" বলত — মানে মিথ্যা আশা। তাই ঘড়ি আর সার্ভার একই কথা বলে।
 *
 * এটা ফোনের নিজের লাগাম, সার্ভারের লাগামের বদলি নয় — সার্ভারেও ঘণ্টায় ৫টার
 * সীমা আছে। দুটো একসাথে কাজ করে।
 */
object CodeGuard {
    private const val PREF = "mh_codeguard"
    private const val K_EMAIL = "email"
    private const val K_COUNT = "count"
    private const val K_LAST = "last"

    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    /** এই ইমেইলে এখন কোড চাওয়া যাবে কি না; না গেলে কত সেকেন্ড বাকি। */
    fun waitSeconds(email: String, now: Long = System.currentTimeMillis()): Int {
        val p = sp ?: return 0
        val mail = email.trim().lowercase()
        if (p.getString(K_EMAIL, null) != mail) return 0
        val count = p.getInt(K_COUNT, 0)
        val last = p.getLong(K_LAST, 0L)
        if (count <= 0 || last <= 0L) return 0
        val need = LadderRules.waitSecondsAfter(count)
        val gone = ((now - last) / 1000L).toInt()
        return (need - gone).coerceAtLeast(0)
    }

    /** একটা কোড সত্যিই পাঠানো হয়েছে — হিসাব এক ধাপ এগোল। */
    fun recordSent(email: String, now: Long = System.currentTimeMillis()) {
        val p = sp ?: return
        val mail = email.trim().lowercase()
        val same = p.getString(K_EMAIL, null) == mail
        val last = p.getLong(K_LAST, 0L)
        // ২৪ ঘণ্টা কিছু না চাইলে সব ভুলে যাওয়া হয় — শাস্তি চিরকালের নয়।
        val stale = now - last > LadderRules.WINDOW_MS
        val count = if (same && !stale) p.getInt(K_COUNT, 0) + 1 else 1
        p.edit().putString(K_EMAIL, mail).putInt(K_COUNT, count).putLong(K_LAST, now).apply()
    }

    /** সাইন-ইন হয়ে গেছে — লাগামের দরকার শেষ। */
    fun clear() {
        sp?.edit()?.remove(K_EMAIL)?.remove(K_COUNT)?.remove(K_LAST)?.apply()
    }

    /** এই ইমেইলে এখন পর্যন্ত কতবার কোড গেছে (UI-র লেখার জন্য)। */
    fun sentCount(email: String): Int {
        val p = sp ?: return 0
        return if (p.getString(K_EMAIL, null) == email.trim().lowercase()) p.getInt(K_COUNT, 0) else 0
    }
}

/** শুধু সংখ্যা ও নিয়ম — কোনো Android নির্ভরতা নেই, তাই টেস্টে সরাসরি যাচাই হয়। */
object LadderRules {
    const val WINDOW_MS = 24L * 60 * 60 * 1000
    const val LOCK_SECONDS = 24 * 60 * 60

    /** [sent] সংখ্যক কোড যাওয়ার পর পরের কোডের জন্য কত সেকেন্ড অপেক্ষা। */
    fun waitSecondsAfter(sent: Int): Int = when {
        sent <= 0 -> 0
        // 2026-10-31: matched to the server's progressive wait (60 s → 3 min → 10 min), so the
        // phone never offers "Resend" before the server will take it.
        sent == 1 -> 60
        sent == 2 -> 180
        sent == 3 -> 600
        sent == 4 -> 600
        sent == 5 -> 900
        else -> LOCK_SECONDS
    }

    /** ঘড়ির লেখা: "59s", "2m 00s", "23h 41m" */
    fun humanWait(seconds: Int): String = when {
        seconds < 60 -> "${seconds}s"
        seconds < 3600 -> "${seconds / 60}m ${"%02d".format(seconds % 60)}s"
        else -> "${seconds / 3600}h ${"%02d".format((seconds % 3600) / 60)}m"
    }

    /**
     * "কত আগে" — ডিভাইসের তালিকায় এটাই দেখানো হয়।
     * সার্ভার ms-এ সময় পাঠায়; 0 বা ভবিষ্যতের সময় এলে অন্তত "just now" বলা হয়,
     * যাতে কখনো "-3 days ago" জাতীয় আজেবাজে লেখা না দেখায়।
     */
    fun humanAgo(atMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (atMs <= 0) return "recently"
        val d = ((nowMs - atMs) / 1000).coerceAtLeast(0)
        return when {
            d < 90 -> "just now"
            d < 3600 -> "${d / 60} min ago"
            d < 2 * 3600 -> "1 hour ago"
            d < 86400 -> "${d / 3600} hours ago"
            d < 2 * 86400 -> "yesterday"
            d < 30 * 86400 -> "${d / 86400} days ago"
            d < 60 * 86400 -> "last month"
            else -> "${d / (30 * 86400)} months ago"
        }
    }
}
