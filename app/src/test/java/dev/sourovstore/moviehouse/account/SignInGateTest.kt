package dev.sourovstore.moviehouse.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v8-এর দুটো ছোট নিয়ম, যেগুলোর উপর পর্দার বোতাম আর ডিভাইসের তালিকা দাঁড়িয়ে আছে।
 * =============================================================================
 * মালিকের নির্দেশ: শর্ত পূরণ না হওয়া পর্যন্ত বোতাম নিষ্ক্রিয় থাকবে। ইমেইলের ঘরে
 * সেই শর্তটা [MhEmail.looksReal], আর ডিভাইসের সারিতে "কত আগে চলেছে" লেখাটা
 * [LadderRules.humanAgo] — দুটোই Android ছাড়াই যাচাই করা যায়, তাই এখানেই পাহারা।
 */
class SignInGateTest {

    @Test
    fun `Continue stays off until the email really looks like an email`() {
        assertFalse(MhEmail.looksReal(""))
        assertFalse(MhEmail.looksReal("sourov"))
        assertFalse(MhEmail.looksReal("sourov@"))
        assertFalse(MhEmail.looksReal("sourov@gmail"))
        assertFalse(MhEmail.looksReal("sourov@gmail."))
        assertFalse(MhEmail.looksReal("sourov @gmail.com"))
        assertFalse(MhEmail.looksReal("two@@gmail.com"))
        assertTrue(MhEmail.looksReal("thesourovbd@gmail.com"))
        assertTrue(MhEmail.looksReal("  sales@sourovstore.tech  "))
        assertTrue(MhEmail.looksReal("a.b+promo@mail.co.uk"))
    }

    @Test
    fun `the device list never shows a negative or nonsense age`() {
        val now = 1_800_000_000_000L
        assertEquals("recently", LadderRules.humanAgo(0, now))
        // ঘড়ি এগিয়ে থাকা ফোনে সার্ভারের সময় "ভবিষ্যতে" পড়তে পারে — তখনও লেখা স্বাভাবিক থাকে
        assertEquals("just now", LadderRules.humanAgo(now + 60_000, now))
        assertEquals("just now", LadderRules.humanAgo(now - 30_000, now))
        assertEquals("5 min ago", LadderRules.humanAgo(now - 5 * 60_000, now))
        assertEquals("1 hour ago", LadderRules.humanAgo(now - 90 * 60_000, now))
        assertEquals("5 hours ago", LadderRules.humanAgo(now - 5 * 3600_000L, now))
        assertEquals("yesterday", LadderRules.humanAgo(now - 30 * 3600_000L, now))
        assertEquals("3 days ago", LadderRules.humanAgo(now - 3 * 86400_000L, now))
    }
}
