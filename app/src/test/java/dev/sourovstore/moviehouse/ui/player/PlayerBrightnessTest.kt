package dev.sourovstore.moviehouse.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerBrightnessTest {
    @Test fun onlyARealChoiceIsApplied() {
        assertNull(PlayerBrightness.windowValue(-1f))
        assertNull(PlayerBrightness.windowValue(0f))
        assertNull(PlayerBrightness.windowValue(1.5f))
        assertEquals(0.4f, PlayerBrightness.windowValue(0.4f)!!, 0.0001f)
        assertEquals(1f, PlayerBrightness.windowValue(1f)!!, 0.0001f)
    }
}
