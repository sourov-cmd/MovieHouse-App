package dev.sourovstore.moviehouse.admin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * THE PANEL'S CHARTS (owner, 2026-10-08: "প্রফেশনাল ডিজাইনে Chart বা Graph Chart বা Pie Chart")
 * =============================================================================================
 * Drawn with Compose's own Canvas — no chart library, so nothing is added to the APK and
 * nothing runs that the app does not already ship. Every chart takes plain numbers.
 *
 * MOTION (owner, 2026-10-09: "Chart গুলো লাইভ এনিমেটেড করে দেখে যাবে তো")
 * A chart grows into place when it first appears (700 ms, ease-out) and, when the panel's
 * minute refresh brings new numbers, glides from the old values to the new ones instead of
 * jumping. The tween runs on the phone's GPU for under a second per change — nothing is
 * asked of the server for it, and an idle chart costs nothing.
 */

private const val MOTION_MS = 700

/**
 * The values a chart should draw right now: zero on first appearance, then eased towards
 * [target]; when [target] changes, eased from wherever the chart currently is. Lists of
 * different lengths are padded with zero so a bar can grow in or shrink out.
 */
@Composable
fun animatedValues(target: List<Float>): List<Float> {
    if (motionOff()) return target
    var from by remember { mutableStateOf(List(target.size) { 0f }) }
    var to by remember { mutableStateOf(List(target.size) { 0f }) }
    val t = remember { Animatable(0f) }
    val n = maxOf(from.size, to.size, target.size)
    LaunchedEffect(target) {
        val now = List(n) { i -> lerp(from.getOrElse(i) { 0f }, to.getOrElse(i) { 0f }, t.value) }
        from = now
        to = target
        t.snapTo(0f)
        t.animateTo(1f, tween(MOTION_MS, easing = FastOutSlowInEasing))
    }
    val k = t.value
    return List(maxOf(to.size, from.size)) { i -> lerp(from.getOrElse(i) { 0f }, to.getOrElse(i) { 0f }, k) }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** A single number eased the same way (bars in ranked lists, the hour strip). */
@Composable
fun animatedFraction(target: Float): Float =
    if (motionOff()) target else animateFloatAsState(target, tween(MOTION_MS, easing = FastOutSlowInEasing), label = "mh-chart").value

/**
 * True when the phone's animations are switched off (Developer options → Animator duration scale "off", or the
 * accessibility "Remove animations"). Audit 2026-10-12: with animations off every chart drew empty, because each one
 * starts at zero and waits for an animation that never runs. Then the charts draw their final values at once.
 */
@Composable
fun motionOff(): Boolean {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(ctx) {
        runCatching {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}


val MhBlue = Color(0xFF4C8DFF)
val MhAmber = Color(0xFFFFB84C)
val MhTeal = Color(0xFF2BD4BD)
val MhPurple = Color(0xFFA06CFF)
val MhGrid = Color(0x22FFFFFF)

/** A rounded card with a title and an optional right-hand note; the panel's building block. */
@Composable
fun ChartCard(title: String, note: String? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(MhCard).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (note != null) Text(note, color = MhTextDim, fontSize = 10.5.sp)
        }
        Spacer(Modifier.height(10.dp))
        content()
    }
}

/** One KPI tile: a big number, a label, an optional small delta line. */
@Composable
fun StatTile(value: String, label: String, accent: Color = Color.White, sub: String? = null, modifier: Modifier = Modifier) {
    // A whole number counts up to its value (and on to the next one at refresh); text stays text.
    val n = value.toIntOrNull()
    val off = motionOff()
    val shown = if (n == null || off) value else animateIntAsState(n, tween(MOTION_MS, easing = FastOutSlowInEasing), label = "mh-tile").value.toString()
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(MhCard).padding(14.dp)) {
        Text(shown, color = accent, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = MhTextSecondary, fontSize = 11.sp)
        if (sub != null) Text(sub, color = MhTextDim, fontSize = 10.sp)
    }
}

/**
 * Vertical bars, one per value; [stack] (same length) draws a second series on top of the
 * first in [stackColor] — phone and TV on one bar. [labels] are drawn under every
 * [labelEvery]-th bar. Tallest bar fills the height.
 */
@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String> = emptyList(),
    color: Color = MhRed,
    stack: List<Float>? = null,
    stackColor: Color = MhBlue,
    height: Int = 120,
    labelEvery: Int = 7,
    valueOnTop: Boolean = false,
    format: (Float) -> String = { if (it >= 1f) it.toInt().toString() else "" },
) {
    // The scale is the target's, so bars grow to their final height rather than the grid moving.
    val max = maxOf(1f, values.indices.maxOfOrNull { values[it] + (stack?.getOrNull(it) ?: 0f) } ?: 1f)
    val shown = animatedValues(values)
    val shownStack = animatedValues(stack ?: emptyList())
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height.dp)) {
            val n = shown.size
            if (n == 0) return@Canvas
            val gap = 2.dp.toPx()
            val w = (size.width - gap * (n - 1)) / n
            // Light grid at quarter heights.
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(MhGrid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            shown.forEachIndexed { i, v ->
                val x = i * (w + gap)
                val top = if (stack == null) 0f else shownStack.getOrElse(i) { 0f }
                val h1 = size.height * (v / max)
                val h2 = size.height * (top / max)
                if (h1 > 0f) drawRoundRect(color, Offset(x, size.height - h1), Size(w, h1), CornerRadius(2.dp.toPx()))
                if (h2 > 0f) drawRoundRect(stackColor, Offset(x, size.height - h1 - h2), Size(w, h2), CornerRadius(2.dp.toPx()))
            }
        }
        if (labels.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, l ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // counted back from the newest bar, so the last label never lands beside another; the text
                        // may be wider than its bar and is centred on it (it used to be clipped to "11" "12" = "1112")
                        if (showLabel(i, labels.size, labelEvery)) Text(
                            l, color = MhTextDim, fontSize = 9.sp, maxLines = 1, softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true),
                        )
                    }
                }
            }
        }
    }
}

/** A line with a soft fill under it; the newest value is marked with a dot. */
@Composable
fun LineChart(values: List<Float>, color: Color = MhTeal, height: Int = 110, labels: List<String> = emptyList(), labelEvery: Int = 7) {
    val max = maxOf(1f, values.maxOrNull() ?: 1f)
    val shown = animatedValues(values)
    Column(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height.dp)) {
            val n = shown.size
            if (n < 2) return@Canvas
            for (i in 1..3) {
                val y = size.height * i / 4f
                drawLine(MhGrid, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            val step = size.width / (n - 1)
            val pts = shown.mapIndexed { i, v -> Offset(i * step, size.height - size.height * (v / max) * 0.92f - 2f) }
            val fill = Path().apply {
                moveTo(pts.first().x, size.height)
                pts.forEach { lineTo(it.x, it.y) }
                lineTo(pts.last().x, size.height)
                close()
            }
            drawPath(fill, color.copy(alpha = 0.16f))
            val line = Path().apply { moveTo(pts.first().x, pts.first().y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            drawPath(line, color, style = Stroke(width = 2.5f.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(color, 4.dp.toPx(), pts.last())
            drawCircle(Color.White, 2.dp.toPx(), pts.last())
        }
        if (labels.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, l ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        // counted back from the newest bar, so the last label never lands beside another; the text
                        // may be wider than its bar and is centred on it (it used to be clipped to "11" "12" = "1112")
                        if (showLabel(i, labels.size, labelEvery)) Text(
                            l, color = MhTextDim, fontSize = 9.sp, maxLines = 1, softWrap = false,
                            modifier = Modifier.wrapContentWidth(unbounded = true),
                        )
                    }
                }
            }
        }
    }
}

/** A donut with a legend; [parts] are (label, value, color). Empty when every value is zero. */
@Composable
fun DonutChart(parts: List<Triple<String, Float, Color>>, centre: String = "", size: Int = 110) {
    val total = parts.sumOf { it.second.toDouble() }.toFloat()
    val shown = animatedValues(parts.map { it.second })
    val grow = animatedFraction(if (total > 0f) 1f else 0f) // the ring sweeps round on first appearance
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size.dp)) {
                val stroke = 14.dp.toPx()
                val rect = Size(this.size.width - stroke, this.size.height - stroke)
                val tl = Offset(stroke / 2, stroke / 2)
                val shownTotal = shown.sum()
                if (total <= 0f || shownTotal <= 0f) {
                    drawArc(MhSurface, 0f, 360f, false, tl, rect, style = Stroke(stroke))
                    return@Canvas
                }
                var start = -90f
                parts.forEachIndexed { i, (_, _, c) ->
                    val sweep = 360f * grow * (shown.getOrElse(i) { 0f } / shownTotal)
                    if (sweep > 0f) drawArc(c, start, sweep - 1.5f, false, tl, rect, style = Stroke(stroke, cap = StrokeCap.Butt))
                    start += sweep
                }
            }
            Text(centre, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(16.dp))
        Column {
            // Largest-remainder rounding so the legend adds up to 100 (52% + 47% read as a mistake).
            val pct = percentages(parts.map { it.second })
            parts.forEachIndexed { i, (label, _, c) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(c))
                    Spacer(Modifier.width(8.dp))
                    Text(label, color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.width(96.dp))
                    Text(
                        if (total > 0f) "${pct[i]}%" else "—",
                        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** Twenty-four small columns, one per hour of the day (Bangladesh time), darkest = busiest. */
@Composable
fun HourStrip(hours: List<Int>, color: Color = MhRed) {
    val max = maxOf(1, hours.maxOrNull() ?: 1)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.Bottom) {
            hours.forEach { v ->
                val f = animatedFraction(v.toFloat() / max)
                Box(
                    Modifier.weight(1f).padding(horizontal = 1.dp).height(maxOf(3f, 44f * f).dp)
                        .clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.25f + 0.75f * f)),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("12am", "6am", "12pm", "6pm", "11pm").forEachIndexed { i, l ->
                Box(Modifier.weight(1f), contentAlignment = if (i == 0) Alignment.CenterStart else if (i == 4) Alignment.CenterEnd else Alignment.Center) {
                    Text(l, color = MhTextDim, fontSize = 9.sp)
                }
            }
        }
    }
}

/** A thin horizontal bar: [value] out of [max], labelled; for ranked lists. */
@Composable
fun RankBar(label: String, value: Float, max: Float, right: String, color: Color = MhRed) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Text(right, color = MhTextSecondary, fontSize = 11.sp)
        }
        Spacer(Modifier.height(4.dp))
        val f = animatedFraction(if (max > 0f) (value / max).coerceIn(0.02f, 1f) else 0f)
        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(MhSurface)) {
            Box(Modifier.fillMaxWidth(f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}

/** 0 → "0m", 3_700 → "1h 1m", 59 → "<1m". */
fun minutesOf(seconds: Long): String {
    val m = seconds / 60
    if (seconds in 1..59) return "<1m"
    val h = m / 60
    return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
}

/** Whether bar [i] of [n] carries a date: every [every]-th, counted back from the newest. */
fun showLabel(i: Int, n: Int, every: Int): Boolean = (n - 1 - i) % maxOf(1, every) == 0

/** "2026-10-08" → "8 Oct" (chart labels). */
fun shortDay(day: String): String {
    val p = day.split("-")
    if (p.size < 3) return day
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val m = p[1].toIntOrNull()?.let { months.getOrNull(it - 1) } ?: p[1]
    return "${p[2].trimStart('0')} $m"
}

/** Whole-number shares that add up to exactly 100 (largest remainder); all zero when the total is zero. */
fun percentages(values: List<Float>): List<Int> {
    val total = values.sum()
    if (total <= 0f) return values.map { 0 }
    val exact = values.map { 100.0 * it / total }
    val floors = exact.map { kotlin.math.floor(it).toInt() }.toMutableList()
    var left = 100 - floors.sum()
    for (i in exact.indices.sortedByDescending { exact[it] - floors[it] }) { if (left <= 0) break; floors[i]++; left-- }
    return floors
}
