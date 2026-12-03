package dev.sourovstore.moviehouse.ui.common

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.sourovstore.moviehouse.ui.theme.MhCard

/**
 * A content-shaped loading skeleton (owner, fix round 3): a grey box in the shape
 * of what is coming — a poster, a chip, a line of text — breathing gently while
 * the real thing loads, instead of a spinner or a blank page. The pulse is an
 * alpha wave on the card colour, so it reads on every screen the same way.
 */
@Composable
fun SkeletonBox(modifier: Modifier) {
    val alpha by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.75f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmerAlpha",
    )
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(MhCard.copy(alpha = alpha)))
}
