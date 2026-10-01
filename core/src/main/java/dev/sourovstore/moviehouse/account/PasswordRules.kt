package dev.sourovstore.moviehouse.account

/**
 * পাসওয়ার্ডের নিয়ম — একটাই সত্য, ফোনে আর সার্ভারে হুবহু একই।
 * =============================================================================
 * মালিকের চাওয়া নিয়মগুলো: অন্তত একটা বড় হাতের অক্ষর, অন্তত একটা বিশেষ চিহ্ন,
 * আর কমপক্ষে ৬ ক্যারেকটার। সাথে সুপারিশ হিসেবে যোগ করা হয়েছে — অন্তত একটা
 * ছোট হাতের অক্ষর, অন্তত একটা সংখ্যা, আর স্পেস চলবে না (কীবোর্ড নিজে থেকে
 * স্পেস বসিয়ে দিলে ইউজার পরে নিজের পাসওয়ার্ডই মেলাতে পারে না)।
 *
 * এখানে Android-এর কোনো নির্ভরতা নেই, তাই টেস্টে সরাসরি যাচাই হয়, আর
 * `gateway/account/auth.js`-এর `ahPwFails()` ঠিক এই ছয়টা নিয়মই দেখে —
 * ফোনে টিক পড়ল কিন্তু সার্ভার \"weak_password\" বলল, এমন হওয়ার পথ নেই।
 */
object PasswordRules {
    const val MIN = 6
    /** এর বেশি লম্বা হলে সার্ভার নেয় না (`AH_PW_MAX`) */
    const val MAX = 200
    /** এতটা হলে আমরা \"strong\" বলি — বাধ্যতামূলক নয়, শুধু পরামর্শ */
    const val RECOMMENDED = 8

    /** একটা নিয়ম: [id] সার্ভারের শব্দের সাথে মেলে, [label] ইউজার যা পড়ে। */
    data class Rule(val id: String, val label: String, val ok: Boolean)

    fun rules(pw: String): List<Rule> = listOf(
        Rule("length", "At least $MIN characters", pw.length >= MIN),
        Rule("upper", "One capital letter (A–Z)", pw.any { it in 'A'..'Z' }),
        Rule("lower", "One small letter (a–z)", pw.any { it in 'a'..'z' }),
        Rule("digit", "One number (0–9)", pw.any { it in '0'..'9' }),
        Rule("symbol", "One special symbol (!@#\$…)", pw.any { !it.isLetterOrDigit() && !it.isWhitespace() }),
        Rule("space", "No spaces", pw.isNotEmpty() && pw.none { it.isWhitespace() }),
    )

    /** সব নিয়ম পূরণ হয়েছে কি না — বোতাম এটার উপরেই দাঁড়ায়। */
    fun ok(pw: String): Boolean = pw.length <= MAX && rules(pw).all { it.ok }

    enum class Strength(val label: String, val fraction: Float) {
        EMPTY("", 0f),
        WEAK("Weak", 0.25f),
        FAIR("Fair", 0.5f),
        GOOD("Good", 0.75f),
        STRONG("Strong", 1f),
    }

    /**
     * শক্তির মাপ — কতগুলো নিয়ম পূরণ হলো, তার সাথে দৈর্ঘ্যের বোনাস।
     * শুধু \"লম্বা মানেই ভালো\" নয়, আর শুধু \"চিহ্ন আছে মানেই ভালো\"-ও নয়।
     */
    fun strength(pw: String): Strength {
        if (pw.isEmpty()) return Strength.EMPTY
        var score = rules(pw).count { it.ok }              // সর্বোচ্চ ৬
        if (pw.length >= RECOMMENDED) score += 1
        if (pw.length >= 12) score += 1                     // সর্বোচ্চ ৮
        val kinds = listOf(
            pw.any { it in 'A'..'Z' }, pw.any { it in 'a'..'z' },
            pw.any { it in '0'..'9' }, pw.any { !it.isLetterOrDigit() },
        ).count { it }
        if (kinds <= 2 && pw.length < 10) score -= 1        // একই ধরনের অক্ষরে ভরা
        return when {
            score <= 3 -> Strength.WEAK
            score <= 5 -> Strength.FAIR
            score <= 6 -> Strength.GOOD
            else -> Strength.STRONG
        }
    }

    /** দুটো ফিল্ড মিলেছে কি না (দুটোই খালি হলে \"মিলেছে\" বলা হয় না)। */
    fun matches(pw: String, confirm: String): Boolean =
        pw.isNotEmpty() && confirm.isNotEmpty() && pw == confirm
}
