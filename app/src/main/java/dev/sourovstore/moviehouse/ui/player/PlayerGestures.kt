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
): Modifier = this.pointerInput(enabled) {
    val slop = viewConfiguration.touchSlop
    var lastTapAt = 0L
    var lastTapX = 0f
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val startX = down.position.x
        val startY = down.position.y
        val side = if (startX > size.width / 2f) DragSide.RIGHT else DragSide.LEFT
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
                if (mode == 0 && stillFor >= HOLD_AFTER) {
                    mode = 2
                    if (enabled) { holding = true; onHold(true) }
                }
                continue
            }
            val fingers = ev.changes.count { it.pressed }
            if (fingers == 0) break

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
                    moved = true
                } else if (System.currentTimeMillis() - downAt > HOLD_AFTER) {
                    mode = 2
                    if (enabled) { holding = true; onHold(true) }
                }
            }

            if (mode == 1) {
                ch.consume()
                onVerticalDrag(side, -step, size.height.toFloat())
            }
        }

        if (holding) onHold(false)
        onGestureEnd()

        if (mode == 0 && !moved) {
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
