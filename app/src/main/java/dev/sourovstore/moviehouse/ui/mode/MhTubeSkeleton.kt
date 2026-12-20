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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.data.TubeSettingsStore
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
private val BoneDimEnd = Color(0xFF2B2D35)
private val BoneBrightSubtle = Color(0xFF34363E)
private val BoneBrightPulse = Color(0xFF454853)
private val BoneBrightShimmer = Color(0xFF4C4F59)
private val BoneBrightEnd = Color(0xFF3E414B)

/** How far past the subtle tone each animation swings (Flow's gains). */
internal fun tubeSkeletonBright(animation: String): Color = when (animation) {
    TubeSettingsStore.LOADING_ANIMATION_SUBTLE -> BoneBrightSubtle
    TubeSettingsStore.LOADING_ANIMATION_SHIMMER -> BoneBrightShimmer
    else -> BoneBrightPulse
}

/** Where the shimmer band stands, 0 to 1 across its 1500ms sweep. */
internal fun tubeShimmerPhase(elapsedMillis: Float): Float =
    (elapsedMillis % 1500f) / 1500f

@Composable
private fun TubeBone(
    elapsed: State<Float>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(4.dp),
    delayMillis: Int = 0,
) {
    val animation = TubeSettingsStore.loadingAnimation
    val gradient = TubeSettingsStore.skeletonGradient
    val bright = tubeSkeletonBright(animation)
    Box(
        modifier
            .clip(shape)
            .drawBehind {
                if (gradient) {
                    drawRect(
                        Brush.horizontalGradient(listOf(BoneDim, BoneDimEnd)),
                    )
                } else {
                    drawRect(BoneDim)
                }
                when (animation) {
                    TubeSettingsStore.LOADING_ANIMATION_SHIMMER -> {
                        // A band of light sweeping across the bone.
                        val phase = tubeShimmerPhase(elapsed.value)
                        val band = size.width * 0.6f + 96.dp.toPx()
                        val centre = -band + phase * (size.width + 2f * band)
                        drawRect(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent, bright, Color.Transparent,
                                ),
                                startX = centre - band,
                                endX = centre + band,
                            ),
                        )
                    }
                    else -> {
                        val pulse = tubeSkeletonPulse(
                            elapsed.value, delayMillis = delayMillis,
                        )
                        if (gradient) {
                            drawRect(
                                Brush.horizontalGradient(
                                    listOf(bright, BoneBrightEnd),
                                ),
                                alpha = pulse,
                            )
                        } else {
                            drawRect(lerp(BoneDim, bright, pulse))
                        }
                    }
                }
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

/** First-page loading for song-like rows: artwork square plus text lines. */
@Composable
internal fun TubeRowSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyColumn(modifier.fillMaxSize(), userScrollEnabled = false) {
        items(8) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                TubeBone(
                    elapsed,
                    Modifier.size(56.dp),
                    shape = RoundedCornerShape(8.dp),
                )
                Spacer(Modifier.width(16.dp))
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TubeBone(
                        elapsed,
                        Modifier.fillMaxWidth(0.8f).height(16.dp),
                        delayMillis = 80,
                    )
                    TubeBone(
                        elapsed,
                        Modifier.fillMaxWidth(0.5f).height(12.dp),
                        shape = RoundedCornerShape(2.dp),
                        delayMillis = 120,
                    )
                }
            }
        }
    }
}

/** First-page loading for a multi-column feed grid, in its own column count. */
@Composable
internal fun TubeGridSkeleton(columns: Int = 2, modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns.coerceAtLeast(1)),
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

/** First-page loading for thumbnail-left rows: 168dp poster plus text lines. */
@Composable
internal fun TubeListRowSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    LazyColumn(modifier.fillMaxSize(), userScrollEnabled = false) {
        items(8) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                TubeBone(
                    elapsed,
                    Modifier.width(168.dp).aspectRatio(16f / 9f),
                    shape = RoundedCornerShape(12.dp),
                )
                Spacer(Modifier.width(12.dp))
                TubeSkeletonTextLines(elapsed, Modifier.weight(1f))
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

/**
 * The related list's placeholder while a video loads (Flow holds
 * three card skeletons, stacked or thumbnail-left by the related
 * card style, 12dp apart).
 */
@Composable
internal fun TubeRelatedSkeleton(compact: Boolean, modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            if (compact) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    TubeBone(
                        elapsed,
                        Modifier.width(168.dp).aspectRatio(16f / 9f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    TubeSkeletonTextLines(elapsed, Modifier.weight(1f))
                }
            } else {
                TubeStackedCardSkeleton(elapsed)
            }
        }
    }
}

/** A section title's placeholder: title bone and a smaller one opposite. */
@Composable
private fun TubeSkeletonSectionTitle(elapsed: State<Float>) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        TubeBone(elapsed, Modifier.width(130.dp).height(18.dp))
        TubeBone(elapsed, Modifier.width(50.dp).height(14.dp), delayMillis = 100)
    }
}

/**
 * The Music page's loading shape (Flow mirrors its layout: filter
 * chips, quick-pick rows with art both sides, then two card rows).
 */
@Composable
internal fun TubeMusicSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(5) { index ->
                TubeBone(
                    elapsed,
                    Modifier.width((60 + (index * 12) % 40).dp).height(32.dp),
                    shape = RoundedCornerShape(16.dp),
                    delayMillis = index * 60,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        TubeSkeletonSectionTitle(elapsed)
        repeat(4) { index ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                TubeBone(
                    elapsed,
                    Modifier.size(56.dp),
                    shape = RoundedCornerShape(8.dp),
                    delayMillis = index * 40,
                )
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TubeBone(
                        elapsed,
                        Modifier.fillMaxWidth(0.8f).height(13.dp),
                        delayMillis = 60 + index * 40,
                    )
                    TubeBone(
                        elapsed,
                        Modifier.fillMaxWidth(0.5f).height(11.dp),
                        delayMillis = 100 + index * 40,
                    )
                }
                TubeBone(
                    elapsed,
                    Modifier.size(56.dp),
                    shape = RoundedCornerShape(8.dp),
                    delayMillis = 120 + index * 40,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        repeat(2) { section ->
            TubeSkeletonSectionTitle(elapsed)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) { index ->
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            shape = RoundedCornerShape(12.dp),
                            delayMillis = index * 60,
                        )
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth(0.9f).height(12.dp),
                            delayMillis = 40 + index * 60,
                        )
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth(0.65f).height(10.dp),
                            delayMillis = 80 + index * 60,
                        )
                    }
                }
            }
            if (section == 0) Spacer(Modifier.height(16.dp))
        }
    }
}

/** Moods & genres loading: section titles over two-column button bones. */
@Composable
internal fun TubeMoodsSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    Column(modifier.fillMaxSize()) {
        repeat(2) {
            TubeSkeletonSectionTitle(elapsed)
            repeat(4) { row ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    repeat(2) { col ->
                        TubeBone(
                            elapsed,
                            Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            delayMillis = (row * 2 + col) * 40,
                        )
                    }
                }
            }
        }
    }
}

/** A music browse page loading: section titles over square-card rows. */
@Composable
internal fun TubeMusicBrowseSkeleton(modifier: Modifier = Modifier) {
    val elapsed = rememberSkeletonElapsed()
    Column(modifier.fillMaxSize()) {
        repeat(2) {
            TubeSkeletonSectionTitle(elapsed)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) { index ->
                    Column(
                        Modifier.weight(1f).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            shape = RoundedCornerShape(12.dp),
                            delayMillis = index * 60,
                        )
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth(0.85f).height(13.dp),
                            delayMillis = 80 + index * 60,
                        )
                        TubeBone(
                            elapsed,
                            Modifier.fillMaxWidth(0.55f).height(11.dp),
                            delayMillis = 140 + index * 60,
                        )
                    }
                }
            }
        }
    }
}

/**
 * One Library shelf while its rows land (Flow's shelf placeholder):
 * the shelf header stands real, then two placeholder cards — art in
 * the shelf card's own shape and a 14dp title line under it, 12dp
 * apart inside the 16dp inset, the second card's bones staggered
 * 120ms behind the first. Saved Shorts stands portrait, in the
 * saved-short card's own 128dp width so nothing jumps when it lands.
 */
@Composable
internal fun TubeLibraryShelfSkeleton(portrait: Boolean = false) {
    val elapsed = rememberSkeletonElapsed()
    Row(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(2) { index ->
            Column(
                Modifier.width(if (portrait) 128.dp else 220.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TubeBone(
                    elapsed,
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(if (portrait) 9f / 16f else 16f / 9f),
                    shape = RoundedCornerShape(12.dp),
                    delayMillis = index * 120,
                )
                TubeBone(
                    elapsed,
                    Modifier.fillMaxWidth().height(14.dp),
                    shape = RoundedCornerShape(4.dp),
                    delayMillis = index * 120,
                )
            }
        }
    }
}
