package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.ui.player.COACH_CARD_LEFT_X
import dev.sourovstore.moviehouse.ui.player.COACH_CARD_RIGHT_X
import dev.sourovstore.moviehouse.ui.player.COACH_HAND_FRACTION
import dev.sourovstore.moviehouse.ui.player.COACH_TIP_CARD_Y
import dev.sourovstore.moviehouse.ui.player.COACH_TIP_MAX_Y
import dev.sourovstore.moviehouse.ui.player.CoachGesture
import dev.sourovstore.moviehouse.ui.player.coachFrame
import dev.sourovstore.moviehouse.ui.player.coachLoopMs
import dev.sourovstore.moviehouse.ui.player.coachTips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The coach hand has to actually perform each gesture, so every claim about the motion is
 * checked here millisecond by millisecond instead of being looked at once and hoped for:
 * the double tap taps twice, the hold stays down, the slide really travels, the pinch
 * really opens, and no finger ever leaves the picture.
 */
class CoachHandTest {

    private fun samples(step: Float = 0.01f): List<Float> =
        (0..(1f / step).toInt()).map { it * step }

    @Test
    fun `every gesture keeps both fingers inside the picture`() {
        CoachGesture.entries.forEach { g ->
            samples().forEach { p ->
                val f = coachFrame(g, p)
                listOfNotNull(f.primary, f.secondary).forEach { t ->
                    assertTrue("$g at $p x=${t.x}", t.x in 0.05f..0.95f)
                    assertTrue("$g at $p y=${t.y}", t.y in 0.05f..0.95f)
                    assertTrue("$g at $p press=${t.press}", t.press in 0f..1f)
                }
                assertTrue("$g at $p fade=${f.fade}", f.fade in 0f..1f)
                assertTrue("$g at $p badge=${f.badgeAlpha}", f.badgeAlpha in 0f..1f)
                f.ripples.forEach { r ->
                    assertTrue("$g at $p ripple alpha", r.alpha in 0f..1f)
                    assertTrue("$g at $p ripple radius", r.radius in 0f..0.2f)
                }
            }
        }
    }

    @Test
    fun `the whole hand fits on the screen, palm included`() {
        // The hand hangs below its own fingertip: the palm reaches about 0.95 of the hand
        // height past the tip, and the hand is COACH_HAND_FRACTION of the shorter side.
        // A tip lower than this cuts the palm off at the bottom of a landscape phone.
        val room = 1f - 0.95f * COACH_HAND_FRACTION
        assertTrue("the limit itself is wrong", COACH_TIP_MAX_Y <= room)
        CoachGesture.entries.forEach { g ->
            samples(0.005f).forEach { p ->
                val f = coachFrame(g, p)
                listOfNotNull(f.primary, f.secondary).forEach { t ->
                    assertTrue("$g at $p tip y=${t.y} would clip the palm", t.y <= COACH_TIP_MAX_Y)
                    assertTrue("$g at $p tip y=${t.y} above the top", t.y >= 0.10f)
                }
            }
        }
    }

    @Test
    fun `no hand hides behind the tip card`() {
        CoachGesture.entries.forEach { g ->
            samples(0.005f).forEach { p ->
                val f = coachFrame(g, p)
                listOfNotNull(f.primary, f.secondary).forEach { t ->
                    val overCard = t.x > COACH_CARD_LEFT_X && t.x < COACH_CARD_RIGHT_X
                    if (overCard) assertTrue(
                        "$g at $p sits at y=${t.y} in front of the card, palm hidden",
                        t.y <= COACH_TIP_CARD_Y,
                    )
                }
            }
        }
    }

    @Test
    fun `the two pinch hands face each other`() {
        val f = coachFrame(CoachGesture.PINCH, 0.55f)
        assertTrue("first hand should not be mirrored", !f.primary.mirrored)
        assertTrue("second hand must come in from the other side", f.secondary!!.mirrored)
    }

    @Test
    fun `the loop has no seam`() {
        CoachGesture.entries.forEach { g ->
            val a = coachFrame(g, 0f)
            val b = coachFrame(g, 1f)
            assertEquals("$g fade in at 0", 0f, a.fade, 0.001f)
            assertEquals("$g fade out at 1", 0f, b.fade, 0.001f)
            assertEquals("$g x back at start", a.primary.x, b.primary.x, 0.001f)
        }
    }

    @Test
    fun `double tap presses exactly twice`() {
        val bursts = mutableListOf<Float>()
        var wasDown = false
        samples(0.005f).forEach { p ->
            val down = coachFrame(CoachGesture.DOUBLE_TAP, p).primary.press > 0.5f
            if (down && !wasDown) bursts += p
            wasDown = down
        }
        assertEquals("two taps, got $bursts", 2, bursts.size)
        val gap = bursts[1] - bursts[0]
        val gapMs = gap * coachLoopMs(CoachGesture.DOUBLE_TAP)
        // Has to read as one double tap, not two separate taps: Android's own limit is 300 ms.
        assertTrue("gap $gapMs ms too long to read as a double tap", gapMs in 150f..420f)
    }

    @Test
    fun `double tap leaves a ring for each tap and each ring only grows`() {
        var seen = 0
        var last = -1f
        var lastRadius = 0f
        samples(0.005f).forEach { p ->
            val rs = coachFrame(CoachGesture.DOUBLE_TAP, p).ripples
            if (rs.isNotEmpty()) {
                val r = rs.last()
                if (last < 0f || r.radius < lastRadius) { seen += 1 }
                else assertTrue("ring shrank at $p", r.radius >= lastRadius - 0.0001f)
                lastRadius = r.radius
                last = p
            }
        }
        assertEquals(2, seen)
        assertTrue(coachFrame(CoachGesture.DOUBLE_TAP, 0.995f).ripples.isEmpty())
    }

    @Test
    fun `double tap happens on the right edge, where the skip is`() {
        val f = coachFrame(CoachGesture.DOUBLE_TAP, 0.20f)
        assertTrue("x=${f.primary.x}", f.primary.x > 0.66f)
        assertNull(f.secondary)
    }

    @Test
    fun `hold stays down for most of the loop and keeps pulsing`() {
        val down = samples(0.005f).count { coachFrame(CoachGesture.HOLD, it).primary.press > 0.9f }
        val total = samples(0.005f).size
        assertTrue("held only $down of $total", down.toFloat() / total > 0.55f)
        // A frozen hand would look broken, so the hold must be sending out rings while down.
        val ringed = samples(0.005f).count { coachFrame(CoachGesture.HOLD, it).ripples.isNotEmpty() }
        assertTrue("rings on only $ringed frames", ringed.toFloat() / total > 0.5f)
        assertEquals("released before the loop ends", 0f, coachFrame(CoachGesture.HOLD, 0.95f).primary.press, 0.01f)
    }

    @Test
    fun `hold does not move`() {
        val xs = samples(0.01f).map { coachFrame(CoachGesture.HOLD, it).primary.x }.distinct()
        assertEquals(1, xs.size)
    }

    @Test
    fun `brightness slide drags up the left half and volume slide up the right half`() {
        listOf(
            CoachGesture.SLIDE_BRIGHTNESS to true,
            CoachGesture.SLIDE_VOLUME to false,
        ).forEach { (g, left) ->
            val start = coachFrame(g, 0.18f)
            val end = coachFrame(g, 0.72f)
            assertTrue("$g y start ${start.primary.y}", start.primary.y > 0.60f)
            assertTrue("$g y end ${end.primary.y}", end.primary.y < 0.26f)
            if (left) assertTrue("$g not on the left", end.primary.x < 0.5f)
            else assertTrue("$g not on the right", end.primary.x > 0.5f)
            // Vertical only - a diagonal drag would teach the wrong movement.
            assertEquals("$g wandered sideways", start.primary.x, end.primary.x, 0.0001f)
            // Finger is down the whole way, or it is not a drag.
            assertTrue("$g not pressed while dragging", samples(0.01f).filter { it in 0.20f..0.70f }
                .all { coachFrame(g, it).primary.press > 0.9f })
        }
    }

    @Test
    fun `slide y never goes back up mid drag and the trail follows it`() {
        val g = CoachGesture.SLIDE_VOLUME
        var prev = 1f
        samples(0.005f).filter { it in 0.18f..0.72f }.forEach { p ->
            val f = coachFrame(g, p)
            assertTrue("y went back up at $p", f.primary.y <= prev + 0.0001f)
            prev = f.primary.y
            if (f.trail.isNotEmpty()) {
                assertEquals("trail ends at the finger", f.primary.y, f.trail.last().y, 0.0001f)
                assertTrue("trail starts at the top of the drag", f.trail.first().y >= f.trail.last().y)
            }
        }
        assertTrue(coachFrame(g, 0.5f).trail.size > 4)
        assertTrue("no trail before the drag", coachFrame(g, 0.05f).trail.isEmpty())
    }

    @Test
    fun `pinch opens with two fingers and closes again`() {
        fun sep(p: Float): Float {
            val f = coachFrame(CoachGesture.PINCH, p)
            val s = f.secondary
            assertNotNull("pinch needs a second finger", s)
            s!!
            val dx = s.x - f.primary.x
            val dy = s.y - f.primary.y
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }
        val closed = sep(0.12f)
        val open = sep(0.60f)
        val again = sep(0.90f)
        assertTrue("did not open: $closed -> $open", open > closed * 1.8f)
        assertTrue("did not close again: $open -> $again", again < open * 0.75f)
        // Both fingers pull away from the same middle point.
        val f = coachFrame(CoachGesture.PINCH, 0.60f)
        assertEquals(0.5f, (f.primary.x + f.secondary!!.x) / 2f, 0.001f)
        assertEquals(f.primary.press, f.secondary.press, 0.0001f)
    }

    @Test
    fun `loops are long enough to be understood and short enough to be watched`() {
        CoachGesture.entries.forEach { g ->
            assertTrue("$g loop ${coachLoopMs(g)} ms", coachLoopMs(g) in 1800..3200)
        }
    }

    @Test
    fun `there is one tip per gesture and the badges read out of settings`() {
        val tips = coachTips(skipSeconds = 15, holdSpeed = "1.75x")
        assertEquals(CoachGesture.entries.size, tips.size)
        assertEquals(CoachGesture.entries.toSet(), tips.map { it.gesture }.toSet())
        assertEquals("+15 s", tips[0].badge)
        assertEquals("1.75x", tips[1].badge)
        tips.forEach {
            assertTrue(it.title.isNotBlank())
            assertTrue(it.body.length in 20..160)
        }
    }
}
