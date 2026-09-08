package dev.sourovstore.moviehouse.account

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

/**
 * পাসওয়ার্ডের তালা ও কোডের লাগাম — যতটুকু Android ছাড়া যাচাই করা যায়, সবটুকু।
 * এখানে আসল crypto-ই চলে (কোনো নকল নয়), তাই "ভুল পাসওয়ার্ডে খোলে না" কথাটা
 * অনুমান নয়, প্রমাণিত।
 */
class AppLockLogicTest {

    private fun salt() = ByteArray(16).also { SecureRandom().nextBytes(it) }
    private val iters = 10_000        // টেস্ট দ্রুত রাখতে কম, আসল অ্যাপে 120,000

    @Test
    fun `right password returns the exact session back`() {
        val payload = LockPayload.encode("tok-abc.123", "user@example.com", 1788999999000L)
        val s = salt()
        val sealed = LockCrypto.seal("open sesame", s, iters, payload)
        val out = LockCrypto.open("open sesame", s, iters, sealed)
        assertArrayEquals(payload, out)
        val decoded = LockPayload.decode(out)!!
        assertEquals("tok-abc.123", decoded.token)
        assertEquals("user@example.com", decoded.email)
        assertEquals(1788999999000L, decoded.expiresAt)
    }

    @Test(expected = javax.crypto.AEADBadTagException::class)
    fun `wrong password cannot open the lock`() {
        val s = salt()
        val sealed = LockCrypto.seal("correct horse", s, iters, "1\nt\ne\n0".toByteArray())
        LockCrypto.open("wrong horse", s, iters, sealed)
    }

    @Test
    fun `the sealed bytes never contain the token in the clear`() {
        val s = salt()
        val sealed = LockCrypto.seal("pw123456", s, iters, LockPayload.encode("SECRET-TOKEN", "a@b.com", 1))
        val hex = LockCrypto.toHex(sealed.cipherText)
        assertTrue("token must not be readable", !hex.contains(LockCrypto.toHex("SECRET-TOKEN".toByteArray())))
    }

    @Test
    fun `same password with a different salt gives a different key`() {
        val a = LockCrypto.deriveKey("same-password", salt(), iters)
        val b = LockCrypto.deriveKey("same-password", salt(), iters)
        assertNotEquals(LockCrypto.toHex(a), LockCrypto.toHex(b))
    }

    @Test
    fun `hex survives a round trip for every byte value`() {
        val all = ByteArray(256) { (it - 128).toByte() }
        assertArrayEquals(all, LockCrypto.fromHex(LockCrypto.toHex(all)))
    }

    @Test
    fun `a damaged payload is refused instead of half-read`() {
        assertNull(LockPayload.decode("2\ntok\nmail\n5".toByteArray()))       // অজানা ভার্সন
        assertNull(LockPayload.decode("1\ntok\nmail".toByteArray()))          // অংশ কম
        assertNull(LockPayload.decode("1\n\nmail\n5".toByteArray()))          // টোকেন খালি
        assertNull(LockPayload.decode("1\ntok\nmail\nxx".toByteArray()))      // সময় সংখ্যা নয়
    }

    @Test
    fun `the ladder never opens before the server would answer`() {
        // সার্ভার ৬০ সেকেন্ডের আগে দ্বিতীয় কোড পাঠায় না, তাই প্রথম ধাপ ৬০-এর কম হলে
        // ইউজার বোতাম চেপে শুধু ভুল বার্তা পেত।
        assertTrue(LadderRules.waitSecondsAfter(1) >= 60)
    }

    @Test
    fun `each extra code costs more waiting`() {
        val steps = (1..6).map { LadderRules.waitSecondsAfter(it) }
        assertEquals(listOf(60, 120, 240, 480, 900, LadderRules.LOCK_SECONDS), steps)
        for (i in 1 until steps.size) assertTrue(steps[i] > steps[i - 1])
        assertEquals(0, LadderRules.waitSecondsAfter(0))
        assertEquals(LadderRules.LOCK_SECONDS, LadderRules.waitSecondsAfter(99))
    }

    @Test
    fun `waiting time is written the way a person reads it`() {
        assertEquals("45s", LadderRules.humanWait(45))
        assertEquals("2m 00s", LadderRules.humanWait(120))
        assertEquals("15m 00s", LadderRules.humanWait(900))
        assertEquals("24h 00m", LadderRules.humanWait(LadderRules.LOCK_SECONDS))
    }

    @Test
    fun `a short password is not accepted as a lock`() {
        assertTrue(LockRules.MIN_PASSWORD >= 6)
        assertTrue(LockRules.ITERATIONS >= 100_000)
    }
}
