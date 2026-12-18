package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.theme.MhCard

/**
 * Loading placeholders shaped like the cards that will land, as Flow
 * shows them: eight placeholder cards in the feed's own plan, each bone
 * pulsing between two surface tones on one shared clock, staggered so
 * the bones ripple. The clock is read only while drawing, so a
 * skeleton never recomposes, and it stops when the skeleton leaves.
 */

/** One bone's pulse [elapsedMillis] into the shared clock. */
internal fun tubeSkeletonPulse(
    elapsedMillis: Float,
    durationMillis: Int = 1200,
    delayMillis: Int = 0,
): Float {
    val local = elapsedMillis - delayMillis
    if (local <= 0f || durationMillis <= 0) return 0f
    val cycle = local % (2f * durationMillis)
    val fraction = if (cycle < durationMillis) {
        cycle / durationMillis
    } else {
        (2f * durationMillis - cycle) / durationMillis
    }
    return FastOutSlowInEasing.transform(fraction)
}

@Composable
private fun rememberSkeletonElapsed(): State<Float> {
    val transition = rememberInfiniteTransition(label = "tube-skeleton")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 2_400_000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "tube-skeleton-clock",
    )
}

private val BoneDim = MhCard
private val BoneBright = Color(0xFF34363E)

@Composable
private fun TubeBone(
    elapsed: State<Float>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
    delayMillis: Int = 0,
) {
    Box(
        modifier
            .clip(shape)
            .drawBehind {
                drawRect(lerp(BoneDim, BoneBright, tubeSkeletonPulse(elapsed.value, delayMillis = delayMillis)))
            },
    )
}

@Composable
private fun TubeSkeletonTextLines(elapsed: State<Float>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TubeBone(elapsed, Modifier.fillMaxWidth(0.92f).height(16.dp), delayMillis = 120)
        TubeBone(elapsed, Modifier.fillMaxWidth(0.65f).height(16.dp), delayMillis = 160)
        TubeBone(
            elapsed,
            Modifier.fillMaxWidth(0.5f).height(12.dp),
            shape = RoundedCornerShape(2.dp),
            delayMillis = 200,
        )
    }
}

/** The stacked feed card's placeholder: same thumbnail, avatar and text places. */
@Composable
private fun TubeStackedCardSkeleton(elapsed: State<Float>) {
    Column(Modifier.fillMaxWidth()) {
        TubeBone(
            elapsed,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            shape = RoundedCornerShape(12.dp),
        )
        Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            TubeBone(elapsed, Modifier.size(40.dp), shape = CircleShape, delayMillis = 80)
            Spacer(Modifier.width(12.dp))
            TubeSkeletonTextLines(elapsed, Modifier.weight(1f))
        }
    }
}

/** First-page loading for a one-column feed: eight stacked placeholders. */
@Composable
internal fun TubeFeedSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyColumn(modifier.fillMaxSize(), userScrollEnabled = false) {
        items(8) { TubeStackedCardSkeleton(elapsed) }
    }
}

/** First-page loading for the two-column search grid. */
@Composable
internal fun TubeGridSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        userScrollEnabled = false,
    ) {
        items(8) {
            Column {
                TubeBone(
                    elapsed,
                    Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.height(8.dp))
                TubeSkeletonTextLines(elapsed)
            }
        }
    }
}

/** First-page loading for the portrait Shorts grid. */
@Composable
internal fun TubeShortsGridSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        userScrollEnabled = false,
    ) {
        items(8) {
            Column {
                TubeBone(
                    elapsed,
                    Modifier.fillMaxWidth().aspectRatio(9f / 16f),
                    shape = RoundedCornerShape(16.dp),
                )
                Spacer(Modifier.height(8.dp))
                TubeBone(elapsed, Modifier.fillMaxWidth(0.85f).height(14.dp), delayMillis = 80)
                Spacer(Modifier.height(6.dp))
                TubeBone(elapsed, Modifier.fillMaxWidth(0.5f).height(12.dp), delayMillis = 120)
            }
        }
    }
}
