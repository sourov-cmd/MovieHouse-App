package dev.sourovstore.moviehouse.nav

import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.nav.navKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * পর্দার চাবি — এটার উপরেই স্ক্রল-পজিশন ফেরানোর কাজ দাঁড়ানো।
 *
 * মালিকের রিপোর্ট (2026-09-09): হোম থেকে কোনো ভিডিও খুলে ফিরে এলে তালিকা একেবারে
 * শুরুতে চলে যেত। ঠিক করার শর্ত দুটো — (১) প্রতিটি আলাদা পর্দার চাবি আলাদা হতে হবে,
 * নইলে দুটো পাতা একজনের অবস্থান আরেকজনের উপর বসিয়ে দেবে; (২) একই টাইটেলের একই পাতার
 * চাবি সবসময় এক থাকতে হবে, নইলে ফিরে আসাটা নতুন পাতা বলে গণ্য হবে।
 */
class NavKeyTest {

    @Test
    fun `every screen has its own key`() {
        val keys = Screen.ALL.map { navKey(it) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `the same title is the same page even when opened from a MovieBox card`() {
        val plain = Screen.Detail("movie", 843527)
        val fromCard = Screen.Detail("movie", 843527, Card(id = 843527, title = "Animal", type = "movie"))
        assertEquals(navKey(plain), navKey(fromCard))
    }

    @Test
    fun `different titles and different episodes are different pages`() {
        assertNotEquals(navKey(Screen.Detail("movie", 1)), navKey(Screen.Detail("movie", 2)))
        assertNotEquals(navKey(Screen.Detail("movie", 1)), navKey(Screen.Detail("tv", 1)))
        assertNotEquals(
            navKey(Screen.Play("tv", 1, 1, 1, "")),
            navKey(Screen.Play("tv", 1, 1, 2, "")),
        )
    }

    @Test
    fun `the shell keeps one key so the home list survives a detour`() {
        assertEquals("Shell", navKey(Screen.Shell))
    }
}
