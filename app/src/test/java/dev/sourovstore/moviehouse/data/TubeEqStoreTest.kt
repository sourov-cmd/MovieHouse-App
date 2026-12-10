package dev.sourovstore.moviehouse.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The equalizer store's pick, checked directly — no audio session, no
 * phone effect: the store only ever holds the choice, and [TubeEq] reads
 * it when a player is ready.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TubeEqStoreTest {

    @Before
    fun setUp() {
        TubeEqStore.init(ApplicationProvider.getApplicationContext<Context>())
        TubeEqStore.setPreset(TubeEqStore.PRESET_OFF)
        TubeEqStore.setCustomLevels(emptyList())
    }

    @Test
    fun `off by default, with no custom mix`() {
        assertEquals(TubeEqStore.PRESET_OFF, TubeEqStore.preset)
        assertFalse(TubeEqStore.isOn)
        assertEquals("", TubeEqStore.customLevels)
        assertTrue(TubeEqStore.customLevelsList().isEmpty())
    }

    @Test
    fun `a device preset is on, and off again is off`() {
        TubeEqStore.setPreset(3)
        assertEquals(3, TubeEqStore.preset)
        assertTrue(TubeEqStore.isOn)
        TubeEqStore.setPreset(TubeEqStore.PRESET_OFF)
        assertEquals(TubeEqStore.PRESET_OFF, TubeEqStore.preset)
        assertFalse(TubeEqStore.isOn)
    }

    @Test
    fun `a custom mix round-trips as numbers`() {
        TubeEqStore.setCustomLevels(listOf(300, -200, 0, 150, -500))
        TubeEqStore.setPreset(TubeEqStore.PRESET_CUSTOM)
        assertEquals(TubeEqStore.PRESET_CUSTOM, TubeEqStore.preset)
        assertTrue(TubeEqStore.isOn)
        assertEquals("300,-200,0,150,-500", TubeEqStore.customLevels)
        assertEquals(listOf(300, -200, 0, 150, -500), TubeEqStore.customLevelsList())
    }

    @Test
    fun `blank and broken custom entries are dropped, never fatal`() {
        // A stored string with a blank and a word in it — as a hand-edited
        // or older write could leave it — reads back as the good numbers only.
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("mh_tube_eq", Context.MODE_PRIVATE)
            .edit().putString("eq_custom", "100,,abc,-100").apply()
        TubeEqStore.init(ctx)
        assertEquals(listOf(100, -100), TubeEqStore.customLevelsList())
    }
}
