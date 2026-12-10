package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The profile rules the owner set on 2026-12-10, checked directly:
 * defaults always exist and cannot be deleted, customs are capped at five
 * and are the only deletable kind, PINs verify and reject, the Private
 * profile activates once and then always needs its PIN, and MAIN's data
 * scope key stays empty so existing data keeps today's keys.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileStoreTest {

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("moviehouse_profiles", Context.MODE_PRIVATE)
            .edit().clear().commit()
        ProfileStore.init(ctx)
    }

    @Test
    fun `defaults exist and main is active`() {
        val kinds = ProfileStore.profiles.map { it.kind }
        assertTrue(ProfileKind.MAIN in kinds)
        assertTrue(ProfileKind.KIDS in kinds)
        assertTrue(ProfileKind.PRIVATE in kinds)
        assertTrue(ProfileKind.GUEST in kinds)
        assertEquals(ProfileKind.MAIN, ProfileStore.active?.kind)
    }

    @Test
    fun `main keeps the empty scope key, others are prefixed`() {
        val main = ProfileStore.byId(ProfileStore.MAIN_ID)!!
        val kids = ProfileStore.byId(ProfileStore.KIDS_ID)!!
        assertEquals("", ProfileStore.scopeKey(main))
        assertEquals("prof:kids:", ProfileStore.scopeKey(kids))
    }

    @Test
    fun `custom limit is five and only customs delete`() {
        repeat(ProfileStore.MAX_CUSTOM) { i ->
            assertNotNull(ProfileStore.createCustom("P$i", ProfileStore.PALETTE[0], "star"))
        }
        assertNull(ProfileStore.createCustom("OneTooMany", ProfileStore.PALETTE[0], "star"))
        assertNull(ProfileStore.delete(ProfileStore.MAIN_ID))
        assertNull(ProfileStore.delete(ProfileStore.KIDS_ID))
        assertNull(ProfileStore.delete(ProfileStore.PRIVATE_ID))
        assertNull(ProfileStore.delete(ProfileStore.GUEST_ID))
        val custom = ProfileStore.profiles.first { it.kind == ProfileKind.CUSTOM }
        assertNotNull(ProfileStore.delete(custom.id))
        assertEquals(ProfileStore.MAX_CUSTOM - 1, ProfileStore.customCount())
    }

    @Test
    fun `pin locks verify and reject`() {
        val p = ProfileStore.createCustom("Locked", ProfileStore.PALETTE[1], "movie")!!
        assertFalse(ProfileStore.needsPin(p))
        assertTrue(ProfileStore.setPin(p.id, "1234"))
        val locked = ProfileStore.byId(p.id)!!
        assertTrue(locked.locked)
        assertTrue(ProfileStore.needsPin(locked))
        assertTrue(ProfileStore.verifyPin(p.id, "1234"))
        assertFalse(ProfileStore.verifyPin(p.id, "9999"))
        assertFalse(ProfileStore.setPin(p.id, "12"))
        ProfileStore.clearPin(p.id)
        assertFalse(ProfileStore.byId(p.id)!!.locked)
    }

    @Test
    fun `private activates once and then needs its pin`() {
        assertFalse(ProfileStore.privateActivated)
        assertTrue(ProfileStore.activatePrivate("4321"))
        assertTrue(ProfileStore.privateActivated)
        assertFalse(ProfileStore.activatePrivate("1111"))
        val priv = ProfileStore.byId(ProfileStore.PRIVATE_ID)!!
        assertTrue(ProfileStore.needsPin(priv))
        assertTrue(ProfileStore.verifyPin(ProfileStore.PRIVATE_ID, "4321"))
    }

    @Test
    fun `entering switches the active profile`() {
        val p = ProfileStore.createCustom("Bhai", ProfileStore.PALETTE[3], "sports")!!
        ProfileStore.enter(p.id)
        assertEquals(p.id, ProfileStore.active?.id)
        ProfileStore.enter(ProfileStore.MAIN_ID)
        assertEquals(ProfileStore.MAIN_ID, ProfileStore.active?.id)
    }
}
