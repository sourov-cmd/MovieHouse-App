package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ডাউনলোড কার, আর কতদিন থাকবে — নিয়মগুলো মেপে দেখা।
 * =============================================================================
 * ১.০.৮ পর্যন্ত শেল্ফ Media3-র ইনডেক্স থেকে **ফোনের সব** ডাউনলোড দেখাত, তাই এক ফোনে
 * দুজন থাকলে একজন অন্যজনের ফাইল দেখতে পেত। আর ডাউনলোড কখনো মুছত না
 * (`NoOpCacheEvictor`), ফলে ইউজারের জায়গা চুপচাপ ভরে যেত।
 *
 * এই টেস্টগুলো ঐ দুটো নিয়মকেই ধরে রাখে:
 *   • নিজের অ্যাকাউন্টের (এবং ফোনের নিজের) ডাউনলোডই দেখা যাবে — অন্যের নয়;
 *   • ফাইল শেষ হওয়ার পরই ঘড়ি চালু, ৩০ দিন, আর অ্যাপ খুললেই আবার ৩০ দিন
 *     (YouTube-এর নিয়ম), না খুললে মেয়াদ শেষে মুছে জায়গা ফেরত।
 */
class DownloadShelfTest {

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_760_000_000_000L

    @Test
    fun `signed out means the download belongs to the phone, not to a name`() {
        assertEquals("", ShelfRules.ownerKey("someone@example.com", signedIn = false))
        assertEquals("", ShelfRules.ownerKey(null, signedIn = true))
        assertEquals("", ShelfRules.ownerKey("   ", signedIn = true))
        // একই ইমেইল যেভাবেই লেখা হোক, মালিক একজনই
        assertEquals("sourov@example.com", ShelfRules.ownerKey("  Sourov@Example.COM ", signedIn = true))
    }

    @Test
    fun `a viewer sees his own downloads and the phone's, never another account's`() {
        val mine = ShelfRules.Tag(owner = "a@x.com")
        val his = ShelfRules.Tag(owner = "b@x.com")
        val phone = ShelfRules.Tag(owner = "")

        assertTrue(ShelfRules.visible(mine, "a@x.com"))
        assertTrue(ShelfRules.visible(phone, "a@x.com"))
        assertFalse(ShelfRules.visible(his, "a@x.com"))
        // সাইন-আউট অবস্থায়ও অন্যের ফাইল দেখা যাবে না
        assertFalse(ShelfRules.visible(mine, ""))
        assertTrue(ShelfRules.visible(phone, ""))

        assertTrue(ShelfRules.belongsToSomeoneElse(his, "a@x.com"))
        assertFalse(ShelfRules.belongsToSomeoneElse(phone, "a@x.com"))
        assertFalse(ShelfRules.belongsToSomeoneElse(mine, "a@x.com"))
    }

    @Test
    fun `logging out and back in gets the same files back`() {
        val tag = ShelfRules.Tag(owner = "a@x.com", completedAt = now, expiresAt = now + ShelfRules.KEEP_MS)
        // সাইন-আউট: ফাইল ফোনেই আছে, শুধু এই ভিউয়ার দেখতে পাচ্ছে না
        assertFalse(ShelfRules.visible(tag, ""))
        assertFalse(ShelfRules.isExpired(tag, now + day))
        // আবার সাইন-ইন: হুবহু একই ফাইল, একই মেয়াদ
        assertTrue(ShelfRules.visible(tag, "a@x.com"))
        assertEquals(29, ShelfRules.daysLeft(tag, now + day))
    }

    @Test
    fun `the clock starts when the file is finished, not when it was asked for`() {
        val arriving = ShelfRules.Tag(owner = "a@x.com")
        assertNull(ShelfRules.expiryText(arriving, now))
        assertFalse(ShelfRules.isExpired(arriving, now + 400 * day))

        val done = ShelfRules.onCompleted(arriving, now)
        assertEquals(now, done.completedAt)
        assertEquals(now + ShelfRules.KEEP_MS, done.expiresAt)
        // দুবার শেষ হয় না — ঘড়ি একবারই চালু হয়
        assertEquals(done, ShelfRules.onCompleted(done, now + 5 * day))
    }

    @Test
    fun `opening the app renews the thirty days, and only for who it belongs to`() {
        val done = ShelfRules.onCompleted(ShelfRules.Tag(owner = "a@x.com"), now)
        val later = now + 20 * day

        val renewed = ShelfRules.renew(done, "a@x.com", later)
        assertEquals(later + ShelfRules.KEEP_MS, renewed.expiresAt)
        assertEquals(ShelfRules.KEEP_DAYS, ShelfRules.daysLeft(renewed, later))

        // অন্য অ্যাকাউন্ট ঢুকলে এই ফাইলের মেয়াদ বাড়বে না
        assertEquals(done, ShelfRules.renew(done, "b@x.com", later))
        // ফোনের নিজের ডাউনলোড যে-ই অ্যাপ খুলুক, নতুন হয়
        val phone = ShelfRules.onCompleted(ShelfRules.Tag(owner = ""), now)
        assertEquals(later + ShelfRules.KEEP_MS, ShelfRules.renew(phone, "b@x.com", later).expiresAt)
        // যেটা এখনো নামছে, তার মেয়াদই নেই — তাই বাড়ানোরও কিছু নেই
        val arriving = ShelfRules.Tag(owner = "a@x.com")
        assertEquals(arriving, ShelfRules.renew(arriving, "a@x.com", later))
    }

    @Test
    fun `thirty days without opening the app and the space comes back`() {
        val done = ShelfRules.onCompleted(ShelfRules.Tag(owner = "a@x.com"), now)
        assertFalse(ShelfRules.isExpired(done, now + 29 * day))
        assertTrue(ShelfRules.isExpired(done, now + 30 * day))
        assertTrue(ShelfRules.isExpired(done, now + 31 * day))
    }

    @Test
    fun `the shelf says how long is left in words a viewer can act on`() {
        val done = ShelfRules.onCompleted(ShelfRules.Tag(owner = "a@x.com"), now)
        assertEquals("Expires in 30 days", ShelfRules.expiryText(done, now))
        assertEquals("Expires in 12 days", ShelfRules.expiryText(done, now + 18 * day))
        assertEquals("Expires tomorrow", ShelfRules.expiryText(done, now + 29 * day))
        assertEquals("Expires today", ShelfRules.expiryText(done, now + 30 * day - 1))
        assertEquals("Expires today", ShelfRules.expiryText(done, now + 30 * day))
        // আধা দিন বাকি থাকলে "today" — কমিয়ে বলা হয়, কখনো বাড়িয়ে নয়
        assertEquals(2, ShelfRules.daysLeft(done, now + 27 * day + 12 * 60 * 60 * 1000L))
        assertEquals("Expires in 2 days", ShelfRules.expiryText(done, now + 27 * day + 12 * 60 * 60 * 1000L))
    }
}
