package dev.sourovstore.moviehouse.data

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The owner's rule of 2026-10-24: *"Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে শুরু
 * করে যেকোনো যায়গায় দেখাবে না"*. The phone and TV carry the consent on every gateway
 * ask ([Api.fam]), and the library index refuses adult rows to every caller without the
 * flag — tested on the index side in gateway/lib-worker/lib-worker.test.mjs.
 */
@RunWith(RobolectricTestRunner::class)
class AdultConsentQueryTest {

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        Settings.updateFamilyMode(false)
        Settings.updateAdultConsent(false)
    }

    @Test
    fun `with everything off the app asks for nothing adult`() {
        assertEquals("", Api.fam())
        assertEquals("", Api.fam(first = true))
    }

    @Test
    fun `consent without the age confirmation is not consent`() {
        Settings.updateAdultConsent(true) // no age gate passed
        assertEquals("", Api.fam())
    }

    @Test
    fun `all three locks open and the app says adult=1`() {
        Settings.updateAdultConsent(true, ageConfirmed = true)
        assertEquals("&adult=1", Api.fam())
        assertEquals("?adult=1", Api.fam(first = true))
    }

    @Test
    fun `family mode rides alone - never together with adult=1`() {
        Settings.updateFamilyMode(true)
        Settings.updateAdultConsent(true, ageConfirmed = true)
        assertEquals("?family=1", Api.fam(first = true))
        assertEquals("&family=1", Api.fam())
    }
}
