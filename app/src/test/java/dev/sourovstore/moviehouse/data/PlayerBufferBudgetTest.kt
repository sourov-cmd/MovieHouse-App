package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The film buffer's byte ceiling, sized from the phone's granted heap. */
class PlayerBufferBudgetTest {

    @Test
    fun `the ceiling is a quarter of the heap the crash rows died on`() {
        // The OOM rows' heaps: 128 MB and 256 MB.
        assertEquals(32 shl 20, PlayerBufferBudget.targetBytes(128))
        assertEquals(64 shl 20, PlayerBufferBudget.targetBytes(256))
        assertEquals(48 shl 20, PlayerBufferBudget.targetBytes(192))
    }

    @Test
    fun `the ceiling is held between 24 and 96 MB whatever the heap says`() {
        assertEquals(24 shl 20, PlayerBufferBudget.targetBytes(64))
        assertEquals(24 shl 20, PlayerBufferBudget.targetBytes(0))
        assertEquals(24 shl 20, PlayerBufferBudget.targetBytes(-5))
        assertEquals(96 shl 20, PlayerBufferBudget.targetBytes(512))
        assertEquals(96 shl 20, PlayerBufferBudget.targetBytes(4096))
    }

    @Test
    fun `the back buffer shrinks only on a small heap`() {
        assertEquals(10_000, PlayerBufferBudget.backBufferMs(128))
        assertEquals(30_000, PlayerBufferBudget.backBufferMs(192))
        assertEquals(30_000, PlayerBufferBudget.backBufferMs(512))
    }

    @Test
    fun `no film player prioritises time over size any more`() {
        val host = File(
            "src/main/java/dev/sourovstore/moviehouse/ui/player/PlaybackHost.kt",
        ).readText()
        val full = File(
            "src/main/java/dev/sourovstore/moviehouse/ui/player/PlayerScreen.kt",
        ).readText()
        for (src in listOf(host, full)) {
            assertTrue(src.contains("setTargetBufferBytes(PlayerBufferBudget.targetBytes"))
            assertTrue(src.contains("setPrioritizeTimeOverSizeThresholds(false)"))
            assertTrue(!src.contains("setPrioritizeTimeOverSizeThresholds(true)"))
        }
        // The measured durations themselves are untouched.
        assertTrue(host.contains("setBufferDurationsMs(20_000, 60_000, 2_500, 4_000)"))
        assertTrue(full.contains("setBufferDurationsMs(50_000, 240_000, 700, 3_000)"))
    }

    @Test
    fun `live and clips carry the same ceiling beside a paused film`() {
        // The MediaCodec rows are native allocation failures; Live and Clips
        // each start beside a paused film player holding its codec and
        // buffer, so their buffers are bounded by the same heap ceiling.
        val live = File(
            "src/main/java/dev/sourovstore/moviehouse/ui/live/LiveSession.kt",
        ).readText()
        val clips = File(
            "src/main/java/dev/sourovstore/moviehouse/ui/clips/ClipsScreen.kt",
        ).readText()
        for (src in listOf(live, clips)) {
            assertTrue(src.contains("setTargetBufferBytes(PlayerBufferBudget.targetBytes"))
            assertTrue(src.contains("setPrioritizeTimeOverSizeThresholds(false)"))
            assertTrue(!src.contains("setPrioritizeTimeOverSizeThresholds(true)"))
            // No durations of ours: Media3's defaults stand for these two.
            assertTrue(!src.contains("setBufferDurationsMs"))
        }
    }
}
