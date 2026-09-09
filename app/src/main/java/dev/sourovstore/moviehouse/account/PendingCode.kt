package dev.sourovstore.moviehouse.account

import android.content.Context
import android.content.SharedPreferences

/**
 * "কোড এসেছে, কিন্তু অ্যাপটা বন্ধ হয়ে গেছে" — সেই জায়গাটা মনে রাখা।
 * =============================================================================
 * সমস্যা (মালিকের কথা, ০৯-০৯-২০২৬): সাইন-আপ/সাইন-ইন/পাসওয়ার্ড ভুলে যাওয়ার সময়
 * কোড চাওয়ার পর ইউজার ইমেইল দেখতে অ্যাপ ছেড়ে যায়। ফিরে এসে দেখত পর্দা আবার
 * একদম প্রথমে — ইমেইলের ঘরে। তখন সে আবার শুরু করত, আবার একটা কোড যেত।
 * অর্থাৎ প্রতিটা "অ্যাপ ছেড়ে ইমেইল দেখা" = আরেকটা মেইল, আর দিনে মাত্র ৩০০টা।
 *
 * এখন যেই ধাপে কোড চাওয়া হয়েছে সেটা ফোনে লেখা থাকে, তাই ফিরে এসে ইউজার ঠিক
 * ঐ ঘরেই নামে — **নতুন কোনো মেইল ছাড়াই** আগের কোডটাই কাজে লাগে।
 *
 * কী রাখা হয়, আর কী কখনোই রাখা হয় না:
 *   রাখা হয়  — ইমেইল, কোন ধাপ, কখন কোড গিয়েছিল
 *   রাখা হয় না — পাসওয়ার্ড, কোড, টোকেন। একটাও না, কোনো অবস্থাতেই না।
 * পাসওয়ার্ড ছাড়া ধাপটা ফেরানো যায় কারণ সার্ভারে পাসওয়ার্ড আগেই জমা হয়ে গেছে
 * (সাইন-আপ) অথবা সেটা শেষ ধাপে একসাথে যায় (পুরনো ইউজারের সেট)।
 *
 * সময়:
 *   • সার্ভারের কোড ১০ মিনিট বাঁচে → [fresh] সেই সময়টুকু।
 *   • ৩০ মিনিট পর হিসাবটাই মুছে ফেলা হয়, নইলে দুদিন পরে অ্যাপ খুললেও ইউজার
 *     পুরনো কোডের ঘরে নামত আর বুঝত না কেন।
 */
object PendingCode {
    private const val PREF = "mh_pending_code"
    private const val K_EMAIL = "email"
    private const val K_STAGE = "stage"
    private const val K_AT = "at"

    /** এর মধ্যে ফিরলে আগের কোডটাই এখনো বৈধ */
    const val FRESH_MS = 10L * 60 * 1000
    /** এর পরে আর কিছু মনে রাখা হয় না */
    const val KEEP_MS = 30L * 60 * 1000

    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    data class Pending(val email: String, val stage: String, val sentAt: Long) {
        /** কোডটা এখনো বাঁচার কথা কি না — শুধু ইউজারকে সত্যি কথা বলার জন্য */
        val fresh: Boolean get() = System.currentTimeMillis() - sentAt < FRESH_MS
    }

    /** একটা কোড সত্যিই পাঠানো হয়েছে এবং ইউজার এখন ঐ ঘরে আছে। */
    fun save(email: String, stage: String, now: Long = System.currentTimeMillis()) {
        val p = sp ?: return
        val mail = email.trim().lowercase()
        if (mail.isEmpty()) return
        p.edit().putString(K_EMAIL, mail).putString(K_STAGE, stage).putLong(K_AT, now).apply()
    }

    /** ফিরে আসা ইউজারকে কোথায় নামাতে হবে; কিছু না থাকলে বা বাসি হলে null। */
    fun load(now: Long = System.currentTimeMillis()): Pending? {
        val p = sp ?: return null
        val mail = p.getString(K_EMAIL, null) ?: return null
        val stage = p.getString(K_STAGE, null) ?: return null
        val at = p.getLong(K_AT, 0L)
        if (at <= 0L || now - at > KEEP_MS) { clear(); return null }
        return Pending(mail, stage, at)
    }

    /** কাজ শেষ, অথবা ইউজার নিজেই অন্য ইমেইলে যাচ্ছে। */
    fun clear() {
        sp?.edit()?.remove(K_EMAIL)?.remove(K_STAGE)?.remove(K_AT)?.apply()
    }
}
