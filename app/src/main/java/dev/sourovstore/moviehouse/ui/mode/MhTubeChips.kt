package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Flow's one filter chip, in our own code: the expressive
 * FilterChip corners (12dp, full when selected, 8dp while
 * pressed) morphing on the fast spatial spring (damping 0.6,
 * stiffness 800, the published expressive values). Our stable
 * Material3 has no expressive shapes API, so the corner is
 * animated here from the press state; selection shows through
 * the shape and the fill, the label one line.
 */
@Composable
internal fun TubeFlowFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = when {
            pressed -> 8.dp
            // Full for the chip's 32dp height.
            selected -> 16.dp
            else -> 12.dp
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 800f),
        label = "tubeChipCorner",
    )
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        shape = RoundedCornerShape(corner),
        trailingIcon = trailingIcon,
        interactionSource = interaction,
        modifier = modifier,
    )
}
