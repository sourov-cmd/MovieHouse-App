package dev.sourovstore.moviehouse.ui.mode

import org.junit.Assert.assertEquals
import org.junit.Test

/** The skeleton bone pulse: dark before its delay, bright mid-cycle, dark again. */
class TubeSkeletonPulseTest {

    @Test
    fun `pulse waits for its delay then rises and falls`() {
        assertEquals(0f, tubeSkeletonPulse(0f, delayMillis = 120), 0.001f)
        assertEquals(0f, tubeSkeletonPulse(120f, delayMillis = 120), 0.001f)
        assertEquals(1f, tubeSkeletonPulse(1320f, delayMillis = 120), 0.001f)
        assertEquals(0f, tubeSkeletonPulse(2520f, delayMillis = 120), 0.001f)
    }

    @Test
    fun `shimmer band sweeps once per 1500ms`() {
        assertEquals(0f, tubeShimmerPhase(0f), 0.001f)
        assertEquals(0.5f, tubeShimmerPhase(750f), 0.001f)
        assertEquals(0f, tubeShimmerPhase(1500f), 0.001f)
    }

    @Test
    fun `pulse repeats every two durations`() {
        assertEquals(
            tubeSkeletonPulse(600f),
            tubeSkeletonPulse(600f + 2400f),
            0.001f,
        )
    }
}
