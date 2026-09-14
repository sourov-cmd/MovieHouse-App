package dev.sourovstore.moviehouse.ui.home

import androidx.test.core.app.ApplicationProvider
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Two of the owner's requirements from 2026-09-14, held to by tests.
 *
 *  1. A category that exists on the Categories screen must exist on the home page too.
 *  2. *"18+ এরগুলো অবশ্যই Homepage এ দেখানোর জন্য সেই একাউন্ট থেকে পার্মিশন আমাদের নিয়েই করতে
 *     হবে"* — and that they only ever appear with the account's own permission.
 */
@RunWith(RobolectricTestRunner::class)
class HomeCategoryParityTest {

    private fun rail(id: String, home: Boolean, adult: Boolean = false) =
        MovieBoxClient.Rail(id = id, title = id, subjectType = 1, onHome = home, adult = adult)

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        Settings.updateFamilyMode(false)
        Settings.updateAdultConsent(false)
    }

    @Test
    fun `only the slices the recipe marks for home are drawn there`() {
        val all = listOf(rail("Bengali Cinema", true), rail("Somewhere else", false))
        assertEquals(listOf("Bengali Cinema"), homeRails(all).map { it.id })
    }

    @Test
    fun `the recipe decides the order, not the app`() {
        val all = listOf(rail("Z", true), rail("A", true), rail("M", true))
        assertEquals(listOf("Z", "A", "M"), homeRails(all).map { it.id })
    }

    // ------------------------------------------------------------------ the three locks

    @Test
    fun `18+ is not on home by default`() {
        val all = listOf(rail("18+", true, adult = true))
        assertTrue("nobody sees these without asking", homeRails(all).isEmpty())
    }

    @Test
    fun `the switch cannot be turned on without the age confirmation`() {
        Settings.updateAdultConsent(true)                 // no confirmation given
        assertFalse(Settings.adultConsent)
        assertTrue(homeRails(listOf(rail("18+", true, adult = true))).isEmpty())
    }

    @Test
    fun `with consent and the age confirmed they appear`() {
        Settings.updateAdultConsent(true, ageConfirmed = true)
        assertTrue(Settings.adultConsent)
        assertEquals(1, homeRails(listOf(rail("18+", true, adult = true))).size)
    }

    @Test
    fun `Family Mode overrides consent completely`() {
        Settings.updateAdultConsent(true, ageConfirmed = true)
        Settings.updateFamilyMode(true)
        assertTrue(
            "Family Mode is the outer lock",
            homeRails(listOf(rail("18+", true, adult = true))).isEmpty(),
        )
        assertFalse(Settings.adultOnHome())
    }

    @Test
    fun `Family Mode does not remove the ordinary categories`() {
        Settings.updateFamilyMode(true)
        assertEquals(1, homeRails(listOf(rail("Bengali Cinema", true))).size)
    }

    @Test
    fun `turning the switch off again takes effect at once and needs nothing`() {
        Settings.updateAdultConsent(true, ageConfirmed = true)
        Settings.updateAdultConsent(false)
        assertFalse(Settings.adultConsent)
        assertTrue(homeRails(listOf(rail("18+", true, adult = true))).isEmpty())
        // The age confirmation is remembered, so turning it back on does not ask twice.
        assertTrue(Settings.adultAgeConfirmed)
        Settings.updateAdultConsent(true)
        assertTrue(Settings.adultConsent)
    }
}
