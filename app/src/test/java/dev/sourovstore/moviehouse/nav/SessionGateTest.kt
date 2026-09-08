package dev.sourovstore.moviehouse.nav

import dev.sourovstore.moviehouse.ui.nav.Screen
import dev.sourovstore.moviehouse.ui.nav.gatedStack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * সাইন-আউট করার পর অ্যাপ ব্যবহার করা যায় না — মালিকের নিয়ম, এখানে প্রমাণ।
 *
 * বাগটা ছিল: টোকেন মুছে যেত কিন্তু পর্দা Shell-এই থাকত, তাই লগআউট করেও ব্রাউজ
 * ও প্লে করা যেত। নিচের প্রতিটা টেস্ট ঠিক সেই ফাঁকটাই আটকে রাখে।
 */
class SessionGateTest {

    @Test
    fun `only intro welcome auth and whats-new are open without a session`() {
        val open = Screen.ALL.filterNot { it.requiresSession }.toSet()
        assertEquals(Screen.PUBLIC, open)
    }

    @Test
    fun `every other screen demands a session`() {
        listOf(
            Screen.Shell, Screen.Admin, Screen.Notifications, Screen.SettingsPage,
            Screen.History, Screen.Detail("movie", 1), Screen.Play("movie", 1, null, null, ""),
        ).forEach { assertTrue("$it must need a session", it.requiresSession) }
    }

    @Test
    fun `signing out from anywhere inside lands on the sign-in screen`() {
        val inside = listOf(
            listOf(Screen.Shell),
            listOf(Screen.Shell, Screen.Detail("tv", 7)),
            listOf(Screen.Shell, Screen.Detail("tv", 7), Screen.Play("tv", 7, 1, 2, "x")),
            listOf(Screen.Shell, Screen.SettingsPage),
            listOf(Screen.Shell, Screen.Admin),
            listOf(Screen.Shell, Screen.History),
        )
        inside.forEach { stack ->
            assertEquals("from $stack", listOf(Screen.Auth), gatedStack(signedIn = false, stack = stack))
        }
    }

    @Test
    fun `back cannot walk into the app after signing out`() {
        // পুরো স্ট্যাক একটাই পর্দায় নামে, তাই back চাপলে ভেতরের পর্দা আর নিচে নেই।
        val after = gatedStack(false, listOf(Screen.Shell, Screen.Detail("movie", 3), Screen.SettingsPage))
        assertEquals(1, after.size)
        assertEquals(Screen.Auth, after.first())
        assertFalse(after.any { it.requiresSession })
    }

    @Test
    fun `a signed-in stack is never touched`() {
        val stack = listOf(Screen.Shell, Screen.Play("movie", 9, null, null, "Film"))
        assertEquals(stack, gatedStack(signedIn = true, stack = stack))
    }

    @Test
    fun `the sign-up flow itself is not thrown out`() {
        listOf(
            listOf<Screen>(Screen.Intro),
            listOf(Screen.Welcome),
            listOf(Screen.Auth),
            listOf(Screen.WhatsNewPage),
        ).forEach { stack ->
            assertEquals("$stack", stack, gatedStack(signedIn = false, stack = stack))
        }
    }

    @Test
    fun `whats-new is reachable before signing in, so support is always one tap away`() {
        assertFalse(Screen.WhatsNewPage.requiresSession)
        assertEquals(
            listOf(Screen.WhatsNewPage),
            gatedStack(false, listOf(Screen.WhatsNewPage)),
        )
    }
}
