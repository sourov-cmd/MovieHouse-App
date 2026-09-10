package dev.sourovstore.moviehouse.download

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * নোটিফিকেশনে চাপ দিলে সোজা Downloads-এ যাবে — নিয়মটা মেপে দেখা।
 * =============================================================================
 * মালিকের অভিযোগ (১০-০৯-২০২৬): ডাউনলোড চলার নোটিফিকেশনে চাপ দিলে অ্যাপ খুলত, কিন্তু
 * শেল্ফে নিয়ে যেত না। কারণ ইনটেন্টে কিছুই লেখা ছিল না। এখন ইনটেন্ট নিজেই বলে দেয়
 * "শেল্ফ দেখাও", আর সেই সিদ্ধান্তটা [DownloadNav.wantsShelf] — Android ছাড়া, তাই মাপা যায়।
 *
 * দুটো সংকেতের যেকোনো একটাই যথেষ্ট: কিছু OEM-এর নোটিফিকেশন শেড extras ছাড়া শুধু action
 * পাঠায়, আর Recents থেকে ফেরা টাস্ক action ছাড়া শুধু extras নিয়ে আসতে পারে।
 */
class DownloadNavTest {

    @Test
    fun `the notification's own action opens the shelf`() {
        assertTrue(DownloadNav.wantsShelf(DownloadNav.ACTION_OPEN_SHELF, null))
    }

    @Test
    fun `the extra alone is enough, action or no action`() {
        assertTrue(DownloadNav.wantsShelf(null, DownloadNav.OPEN_DOWNLOADS))
        assertTrue(DownloadNav.wantsShelf("android.intent.action.MAIN", DownloadNav.OPEN_DOWNLOADS))
    }

    @Test
    fun `an ordinary launch does not drag the viewer to the shelf`() {
        assertFalse(DownloadNav.wantsShelf(null, null))
        assertFalse(DownloadNav.wantsShelf("android.intent.action.MAIN", null))
        assertFalse(DownloadNav.wantsShelf("android.intent.action.VIEW", "settings"))
    }
}
