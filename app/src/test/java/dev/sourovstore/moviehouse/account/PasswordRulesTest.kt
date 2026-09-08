package dev.sourovstore.moviehouse.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * পাসওয়ার্ডের নিয়ম — ফোনে যা টিক পড়ে, সার্ভারেও ঠিক সেটাই খাটে।
 *
 * এই টেস্টগুলোর কাজ একটাই: `gateway/account/auth.js`-এর `ahPwFails()` আর
 * [PasswordRules] যেন কখনো আলাদা কথা না বলে। নইলে ইউজার সব সবুজ টিক দেখে
 * বোতামে চাপবে আর সার্ভার \"weak_password\" বলে ফিরিয়ে দেবে — সবচেয়ে বিরক্তিকর
 * ধরনের বাগ, কারণ পর্দায় কোনো ভুলই দেখা যায় না।
 */
class PasswordRulesTest {

    @Test
    fun `the six rules are exactly the ones the server checks`() {
        assertEquals(
            listOf("length", "upper", "lower", "digit", "symbol", "space"),
            PasswordRules.rules("").map { it.id },
        )
    }

    @Test
    fun `owner's own rules are enforced - capital, symbol and six characters`() {
        assertFalse("no capital", PasswordRules.ok("sourov#12"))
        assertFalse("no symbol", PasswordRules.ok("Sourov123"))
        assertFalse("too short", PasswordRules.ok("Ab#1"))
        assertTrue("all six rules met", PasswordRules.ok("Sourov#12"))
    }

    @Test
    fun `the extra rules we recommended also hold`() {
        assertFalse("no small letter", PasswordRules.ok("SOUROV#12"))
        assertFalse("no number", PasswordRules.ok("Sourov#ab"))
        assertFalse("a space slips in from the keyboard", PasswordRules.ok("Sourov #12"))
    }

    @Test
    fun `a six-character password with everything is accepted, because the owner said six`() {
        assertTrue(PasswordRules.ok("Ab#1cd"))
        assertEquals(6, PasswordRules.MIN)
    }

    @Test
    fun `each rule ticks on its own as the viewer types`() {
        val typed = PasswordRules.rules("Sourov#1")
        assertTrue(typed.all { it.ok })
        val half = PasswordRules.rules("sourov").associate { it.id to it.ok }
        assertEquals(true, half["length"])
        assertEquals(true, half["lower"])
        assertEquals(false, half["upper"])
        assertEquals(false, half["digit"])
        assertEquals(false, half["symbol"])
    }

    @Test
    fun `strength grows with variety and length, and an empty box says nothing`() {
        assertEquals(PasswordRules.Strength.EMPTY, PasswordRules.strength(""))
        assertEquals(PasswordRules.Strength.WEAK, PasswordRules.strength("aaaa"))
        assertTrue(PasswordRules.strength("Ab#1cd").ordinal >= PasswordRules.Strength.FAIR.ordinal)
        assertEquals(PasswordRules.Strength.STRONG, PasswordRules.strength("Sourov#12345"))
        assertTrue(
            "a longer, mixed password is never weaker than a short one",
            PasswordRules.strength("Sourov#12345").ordinal > PasswordRules.strength("Ab#1cd").ordinal,
        )
    }

    @Test
    fun `the owner's own admin password passes every rule`() {
        // মালিকের দেওয়া প্যানেল পাসওয়ার্ডের গড়নটাই যাচাই — আসলটা কোডে নেই,
        // সার্ভারের secret-এ হ্যাশ হিসেবে আছে।
        assertTrue(PasswordRules.ok("@@Example@@1234"))
    }

    @Test
    fun `matching only counts when both boxes have the same thing`() {
        assertFalse(PasswordRules.matches("", ""))
        assertFalse(PasswordRules.matches("Sourov#12", ""))
        assertFalse(PasswordRules.matches("Sourov#12", "Sourov#1"))
        assertTrue(PasswordRules.matches("Sourov#12", "Sourov#12"))
    }

    @Test
    fun `an absurdly long password is refused instead of being sent to the server`() {
        assertFalse(PasswordRules.ok("Aa#1" + "x".repeat(PasswordRules.MAX)))
    }
}
