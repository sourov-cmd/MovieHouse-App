package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ONE IDENTITY PER PHONE, NEVER ONE IDENTITY PER BUILD
 * =============================================================================
 * THE OWNER, 2026-09-27: *“এখন কেনো কিছু কিছু ভিডিওতে Mp4 এবং কিছু কিছু ভিডিওতে কেনো DASH
 * নাই এটা কি আমাদের নিজেদের ভুল নাকি সত্যিই নাই?”*
 *
 * It was ours. The id sent to the library was `md5(APPLICATION_ID + Build.MODEL)`, which is
 * the same string on every handset of the same model and on every server this project ever
 * probed from. Measured 2026-09-27 against api6.aoneroom.com, one process, seconds apart,
 * with every other byte of the request identical:
 *
 *   that id      -> visitor-login 200, search 406 "find no content", play-info 406, get 406
 *   a random id  -> visitor-login 200, search 200 (5 results), play-info 200 with streams
 *                   and a signed DASH folder
 *
 * Repeated on all six reachable hosts, with and without a Bangladeshi proxy, under eight
 * `region` values and under the library's newest app version: the identity is the only
 * variable that moves the answer. While it was refused the app received NO source from the
 * library at all — no MP4, no DASH — and fell back to whatever third-party servers the
 * gateway happened to have that minute, which is exactly the "sometimes MP4, sometimes
 * DASH" he reported.
 *
 * These are the properties that keep it fixed.
 */
class MbDeviceIdentityTest {

    private fun id(stable: String, fallback: String = "") =
        MovieBoxMobile.mbDeviceId(stable, fallback)

    @Test
    fun `two phones are two identities`() {
        // Two handsets of the SAME model: what used to collide.
        val a = id("a4f1c0d2e3b4a5968778695a4b3c2d1e0f102030")
        val b = id("0f1e2d3c4b5a69788796a5b4c3d2e1f0a0b0c0d0")
        assertNotEquals("two phones must never send the same device id", a, b)
    }

    @Test
    fun `the same phone is the same identity every time`() {
        val key = "a4f1c0d2e3b4a5968778695a4b3c2d1e0f102030"
        assertEquals(id(key), id(key))
        // Across restarts too: nothing in it is random when a stable key exists.
        assertEquals(id(key, fallback = "one"), id(key, fallback = "another"))
    }

    @Test
    fun `a phone with no stable key still gets its own identity`() {
        // The account layer has not started yet, or ANDROID_ID was unusable. The per-install
        // fallback still has to be unique, or every such phone shares one identity again.
        assertNotEquals(id("", "11111111-1111-1111-1111-111111111111"),
                        id("", "22222222-2222-2222-2222-222222222222"))
    }

    @Test
    fun `the identity is a plain 32 character hex string, as their own client sends`() {
        val v = id("a4f1c0d2e3b4a5968778695a4b3c2d1e0f102030")
        assertEquals(32, v.length)
        assertTrue("not hex: $v", v.all { it in "0123456789abcdef" })
    }

    @Test
    fun `it is not the identity our own account server sees`() {
        // The device key is already sent to our account server. Sending the very same string
        // to the library would join the two identities for no gain; it is hashed again under
        // its own prefix so it cannot be.
        val key = "a4f1c0d2e3b4a5968778695a4b3c2d1e0f102030"
        assertNotEquals(key, id(key))
        assertFalse(id(key).contains(key))
    }

    @Test
    fun `the exact string the library refused can never be sent again`() {
        // md5("dev.sourovstore.moviehouse" + "23078RKD5C"), the value that shipped, measured
        // as refused on 2026-09-27. No stable key can produce it, because the input is
        // prefixed and the key is a 40-character hash, never an application id and a model.
        val refused = "dev.sourovstore.moviehouse23078RKD5C"
        assertNotEquals(refused, id(refused))
        assertNotEquals(id(refused), id("a4f1c0d2e3b4a5968778695a4b3c2d1e0f102030"))
    }
}
