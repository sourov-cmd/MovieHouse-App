package dev.sourovstore.moviehouse.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

private const val HOLD_TICK = 120L
private const val HOLD_AFTER = 360L

/** Which half of the picture the finger went down on. */
enum class DragSide { LEFT, RIGHT }

/**
 * The one and only gesture engine in the player.
 *
 * Everything arrives through a single pointer stream, because three competing detectors
 * is what killed the drags in the first place: the tap detector claimed the finger before
 * a drag was ever recognised. Two further faults are fixed here and are covered by tests:
 *
 *  - the vertical distance is read *before* the event is consumed. Compose reports a
 *    consumed change as zero movement, so reading it afterwards returned nothing at all:
 *    volume never moved, and brightness only ever jumped once, to the value it started
 *    from. That is precisely the reported behaviour.
 *  - a second finger is now handled, so pinch to zoom exists.
 *
 * The engine only reports what the finger did. What that means, volume, brightness, zoom
 * or a skip, is decided by the player, which keeps this testable without a device.
 */
fun Modifier.playerGestures(
    enabled: Boolean,
    onVerticalDrag: (side: DragSide, upwardPx: Float, heightPx: Float) -> Unit,
    onZoom: (factor: Float) -> Unit,
    onDoubleTap: (forward: Boolean) -> Unit,
    onSingleTap: () -> Unit,
    onHold: (Boolean) -> Unit,
    onGestureEnd: () -> Unit,
    /**
     * A sideways drag, reported as the total distance from where the finger went down.
     * The player turns it into a seek preview and commits it when the finger lifts, which
     * is why the total is sent rather than each step: a preview must be able to come back
     * to where it started if the viewer changes their mind mid-drag.
     *
     * Defaulted so the existing tests and any caller that does not want scrubbing keep
     * compiling untouched.
     */
    onHorizontalDrag: (totalDx: Float, widthPx: Float) -> Unit = { _, _ -> },
): Modifier = this.pointerInput(enabled) {
    val slop = viewConfiguration.touchSlop
    val edgePx = 32f * density
    var lastTapAt = 0L
    var lastTapX = 0f
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val startX = down.position.x
        val startY = down.position.y
        val side = if (startX > size.width / 2f) DragSide.RIGHT else DragSide.LEFT
        // The outer strip belongs to Android: notification shade, navigation
        // bar and back gesture start there. A drag beginning in that strip
        // must never become volume, brightness or seek in the player.
        val fromSystemEdge = startX < edgePx || startY < edgePx || startX > size.width - edgePx || startY > size.height - edgePx
        var mode = 0 // 0 undecided, 1 vertical drag, 2 hold, 3 pinch
        var holding = false
        var moved = false
        var stillFor = 0L
        val downAt = System.currentTimeMillis()

        while (true) {
            // A finger held perfectly still produces no further events, so waiting for one
            // meant press-and-hold could never fire. Wait with a deadline instead.
            val ev = withTimeoutOrNull(if (mode == 0) HOLD_TICK else 5_000L) { awaitPointerEvent() }
            if (ev == null) {
                // Nothing arrived, so the finger is still down and has not moved. Count
                // the wait itself rather than reading a wall clock, which is what makes
                // this both correct and testable.
                stillFor += HOLD_TICK
                if (!fromSystemEdge && mode == 0 && stillFor >= HOLD_AFTER) {
                    mode = 2
                    if (enabled) { holding = true; onHold(true) }
                }
                continue
            }
            val fingers = ev.changes.count { it.pressed }
            if (fingers == 0) break

            if (fromSystemEdge) { continue }
            if (fingers >= 2) {
                if (enabled) {
                    mode = 3
                    moved = true
                    val factor = ev.calculateZoom()
                    if (factor != 0f && factor != 1f) onZoom(factor)
                }
                ev.changes.forEach { it.consume() }
                continue
            }
            if (mode == 3) { ev.changes.forEach { it.consume() }; continue }

            val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.first()
            if (!ch.pressed) break

            val dy = ch.position.y - startY
            val dx = ch.position.x - startX
            val step = ch.positionChange().y   // read before consuming, never after

            if (mode == 0) {
                if (enabled && abs(dy) > slop && abs(dy) > abs(dx)) {
                    mode = 1; moved = true
                } else if (abs(dx) > slop) {
                    // A sideways drag is a scrub. Before today it was recorded as "moved"
                    // and then thrown away, so the one gesture every other player has —
                    // swipe across the picture to move through the film — did nothing at
                    // all here.
                    moved = true
                    if (enabled) mode = 4
                } else if (System.currentTimeMillis() - downAt > HOLD_AFTER) {
                    mode = 2
                    if (enabled) { holding = true; onHold(true) }
                }
            }

            if (mode == 1) {
                ch.consume()
                onVerticalDrag(side, -step, size.height.toFloat())
            }

            if (mode == 4) {
                ch.consume()
                onHorizontalDrag(dx, size.width.toFloat())
            }
        }

        if (holding) onHold(false)
        onGestureEnd()

        if (!fromSystemEdge && mode == 0 && !moved) {
            val now = System.currentTimeMillis()
            val isDouble = now - lastTapAt < 300 && abs(startX - lastTapX) < 120f
            if (isDouble && enabled) {
                onDoubleTap(startX >= size.width / 2f)
                lastTapAt = 0L
            } else {
                lastTapAt = now
                lastTapX = startX
                onSingleTap()
            }
        }
    }
}

/**
 * How far a sideways drag moves through the film.
 *
 * Dragging the whole width covers a share of the running time rather than a fixed
 * number of seconds, because a fixed number is wrong at both ends: 90 seconds is a
 * crawl through a three-hour film and a leap across a 22-minute episode. It is clamped
 * so that even a very long film stays controllable and a very short one still moves.
 */
fun seekSpanMs(durationMs: Long): Long =
    (durationMs / 6).coerceIn(60_000L, 600_000L)

/** Where a drag of [dxPx] from [fromMs] lands, never outside the film. */
fun seekTargetMs(fromMs: Long, dxPx: Float, widthPx: Float, durationMs: Long): Long {
    if (durationMs <= 0L) return fromMs.coerceAtLeast(0L)
    val span = seekSpanMs(durationMs)
    val delta = (dxPx / widthPx.coerceAtLeast(1f)) * span
    return (fromMs + delta.toLong()).coerceIn(0L, durationMs)
}

/**
 * Volume with the resolution the viewer expects, not the phone's step ladder.
 *
 * The complaint was exact: the volume moved five to seven notches at a time. It was
 * doing what it was told — a handset publishes as few as 7 or 15 music steps, and one
 * step is a large jump in loudness — but "the phone only has 15 steps" is not an answer
 * a viewer accepts when every big platform is smooth.
 *
 * So the gesture keeps a continuous 0..1 level, and [split] turns that level into the
 * pair the device actually needs: the nearest system step at or above the target (so the
 * hardware keys and the system panel still agree with us) and the fraction of gain the
 * player itself applies underneath it. The product of the two is the level asked for, to
 * within a fraction of a step, which is what makes a slow drag audible as a slow change.
 */
class FineVolume(private val steps: Int, start: Float = 0f) {
    var level: Float = start.coerceIn(0f, 1f)
        private set

    /** Full screen height = the whole range; a slow drag moves it slowly. */
    fun drag(upwardPx: Float, heightPx: Float): Float {
        level = (level + upwardPx / (heightPx.coerceAtLeast(1f) * 0.8f)).coerceIn(0f, 1f)
        return level
    }

    fun set(l: Float) { level = l.coerceIn(0f, 1f) }

    fun split(): Pair<Int, Float> = split(level, steps)

    companion object {
        fun split(level: Float, steps: Int): Pair<Int, Float> {
            val n = steps.coerceAtLeast(1)
            val l = level.coerceIn(0f, 1f)
            if (l <= 0f) return 0 to 0f
            val system = kotlin.math.ceil(l * n).toInt().coerceIn(1, n)
            val gain = (l * n / system).coerceIn(0f, 1f)
            return system to gain
        }
    }
}

/**
 * Turns raw drag distance into a volume step count. Kept separate so the arithmetic can
 * be checked without a screen: a drag of one screen height moves the volume by its whole
 * range, and short drags accumulate rather than being rounded away to nothing.
 */
class VolumeAccumulator(private val steps: Int) {
    private var accum = 0f
    fun consume(upwardPx: Float, heightPx: Float): Int {
        val stepPx = heightPx.coerceAtLeast(1f) / (steps.coerceAtLeast(1) * 1.4f)
        accum += upwardPx
        var moved = 0
        var guard = 0
        while (abs(accum) >= stepPx && guard++ < 100) {
            val dir = if (accum > 0) 1 else -1
            moved += dir
            accum -= dir * stepPx
        }
        return moved
    }
    fun reset() { accum = 0f }
}

/** Brightness is continuous rather than stepped, so it only needs the ratio. */
fun brightnessAfter(current: Float, upwardPx: Float, heightPx: Float): Float =
    (current + upwardPx / (heightPx.coerceAtLeast(1f) * 0.7f)).coerceIn(0.01f, 1f)

/** Pinch is clamped so the picture can never be scaled into nothing or off the screen. */
fun zoomAfter(current: Float, factor: Float): Float = (current * factor).coerceIn(1f, 3f)

