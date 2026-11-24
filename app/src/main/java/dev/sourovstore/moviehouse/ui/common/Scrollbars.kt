package dev.sourovstore.moviehouse.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.theme.MhRed

/**
 * THE SCROLL LINE (owner, 2026-11-25, his 1.2.69 test): a slim line at the
 * right edge of a scrolling list or page — the viewer's proof that there is
 * more below, and a thumb that travels with the scroll so they can see
 * where they are in it. Pure drawing over the scroll state the list
 * already keeps: nothing about the scrolling itself changes, and when the
 * content fits without scrolling, no line is drawn at all.
 *
 * Two shapes, one look: [ScrollStateScrollbar] for a plain verticalScroll
 * column or page, [LazyListScrollbar] for a LazyColumn.
 */

@Composable
fun ScrollStateScrollbar(
    state: ScrollState,
    modifier: Modifier = Modifier,
) {
    var viewportPx by remember { mutableStateOf(0) }
    Canvas(
        modifier
            .width(4.dp)
            .fillMaxHeight()
            .onSizeChanged { viewportPx = it.height },
    ) {
        val max = state.maxValue
        if (max <= 0 || viewportPx <= 0) return@Canvas
        val total = max + viewportPx.toFloat()
        val thumbH = (viewportPx * (viewportPx / total)).coerceAtLeast(28.dp.toPx())
        val travel = (viewportPx - thumbH).coerceAtLeast(0f)
        val y = if (max > 0) travel * (state.value.toFloat() / max.toFloat()) else 0f
        // The track: a faint line the whole height, so the edge reads as a
        // scroll path even before the thumb is noticed.
        drawRoundRect(
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, viewportPx.toFloat()),
            cornerRadius = CornerRadius(size.width / 2, size.width / 2),
        )
        drawRoundRect(
            color = MhRed,
            topLeft = Offset(0f, y),
            size = Size(size.width, thumbH),
            cornerRadius = CornerRadius(size.width / 2, size.width / 2),
        )
    }
}

@Composable
fun LazyListScrollbar(
    state: LazyListState,
    modifier: Modifier = Modifier,
) {
    var viewportPx by remember { mutableStateOf(0) }
    Canvas(
        modifier
            .width(4.dp)
            .fillMaxHeight()
            .onSizeChanged { viewportPx = it.height },
    ) {
        val info = state.layoutInfo
        val total = info.totalItemsCount
        if (total == 0 || viewportPx <= 0) return@Canvas
        val visible = info.visibleItemsInfo
        if (visible.isEmpty() || visible.size >= total) return@Canvas
        val first = visible.first().index
        val frac = visible.size.toFloat() / total.toFloat()
        val thumbH = (viewportPx * frac).coerceAtLeast(28.dp.toPx())
        val travel = (viewportPx - thumbH).coerceAtLeast(0f)
        val denom = (total - visible.size).coerceAtLeast(1)
        val y = travel * (first.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
        drawRoundRect(
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f),
            topLeft = Offset(0f, 0f),
            size = Size(size.width, viewportPx.toFloat()),
            cornerRadius = CornerRadius(size.width / 2, size.width / 2),
        )
        drawRoundRect(
            color = MhRed,
            topLeft = Offset(0f, y),
            size = Size(size.width, thumbH),
            cornerRadius = CornerRadius(size.width / 2, size.width / 2),
        )
    }
}
