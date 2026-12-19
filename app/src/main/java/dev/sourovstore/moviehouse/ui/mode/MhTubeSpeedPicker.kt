package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.sqrt

/**
 * MH Tube's playback speed picker, the one every surface shares
 * (watch fullscreen page, Shorts speed sheet): Flow's arrangement
 * in our own code. While the Speed Slider Mode switch is on it is
 * Flow's continuous slider — the picked speed named big in the
 * accent, minus and plus stepping 0.05 either side, the slider
 * itself centred on Normal so the slow half and the fast half get
 * equal room, 0.1 and 4 named at its ends, and quick preset chips
 * centred below. Dragging applies each rounded speed at once; the
 * finish word comes on release, a step tap or a chip, and never
 * closes the surface it sits in. While the switch is off the
 * caller draws its own checked list of speedOptions() instead.
 */
private const val SPEED_STEP = 0.05f

/** Slider place 0..1 to speed: Normal stands at the middle. */
private fun sliderPlaceToSpeed(place: Float): Float =
    if (place <= 0.5f) {
        val t = place / 0.5f
        TubeSettingsStore.MIN_SPEED +
            t * t * (1f - TubeSettingsStore.MIN_SPEED)
    } else {
        val t = (place - 0.5f) / 0.5f
        1f + t * t * (TubeSettingsStore.MAX_SLIDER_SPEED - 1f)
    }

/** Speed back to its slider place, clamped to what the slider reaches. */
private fun speedToSliderPlace(speed: Float): Float {
    val held = speed.coerceIn(
        TubeSettingsStore.MIN_SPEED, TubeSettingsStore.MAX_SLIDER_SPEED,
    )
    return if (held <= 1f) {
        sqrt(
            (held - TubeSettingsStore.MIN_SPEED) /
                (1f - TubeSettingsStore.MIN_SPEED),
        ) * 0.5f
    } else {
        0.5f + sqrt(
            (held - 1f) / (TubeSettingsStore.MAX_SLIDER_SPEED - 1f),
        ) * 0.5f
    }
}

/** The speed a slider place names, rounded to the 0.05 step. */
private fun roundedSliderSpeed(place: Float): Float =
    (round(sliderPlaceToSpeed(place).toDouble() / SPEED_STEP) * SPEED_STEP)
        .toFloat()
        .coerceIn(
            TubeSettingsStore.MIN_SPEED, TubeSettingsStore.MAX_SLIDER_SPEED,
        )

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TubeSpeedSlider(
    speed: Float,
    onSpeed: (Float) -> Unit,
    onFinished: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var place by remember { mutableStateOf(speedToSliderPlace(speed)) }
    var applied by remember { mutableFloatStateOf(speed) }
    val shown = roundedSliderSpeed(place)

    LaunchedEffect(speed) {
        if (abs(applied - speed) >= 0.001f) {
            applied = speed
            place = speedToSliderPlace(speed)
        }
    }

    fun pick(picked: Float) {
        val held = picked.coerceIn(
            TubeSettingsStore.MIN_SPEED, TubeSettingsStore.MAX_SLIDER_SPEED,
        )
        place = speedToSliderPlace(held)
        if (abs(applied - held) >= 0.001f) {
            applied = held
            onSpeed(held)
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (shown == 1f) {
                "Normal"
            } else {
                String.format(Locale.US, "%.2f\u00d7", shown)
            },
            color = MhTubeAccent,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = {
                    val stepped = (shown - SPEED_STEP)
                        .coerceAtLeast(TubeSettingsStore.MIN_SPEED)
                    pick(stepped)
                    onFinished(stepped)
                },
            ) {
                Icon(
                    Icons.Filled.Remove,
                    contentDescription = "Decrease speed",
                    tint = MhTextPrimary,
                )
            }
            Slider(
                value = place,
                onValueChange = { moved ->
                    place = moved
                    val named = roundedSliderSpeed(moved)
                    if (abs(applied - named) >= 0.001f) {
                        applied = named
                        onSpeed(named)
                    }
                },
                onValueChangeFinished = { onFinished(applied) },
                colors = SliderDefaults.colors(
                    thumbColor = MhTubeAccent,
                    activeTrackColor = MhTubeAccent,
                ),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    val stepped = (shown + SPEED_STEP)
                        .coerceAtMost(TubeSettingsStore.MAX_SLIDER_SPEED)
                    pick(stepped)
                    onFinished(stepped)
                },
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Increase speed",
                    tint = MhTextPrimary,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = TubeSettingsStore.speedLabel(
                    TubeSettingsStore.MIN_SPEED,
                ),
                color = MhTextSecondary,
                fontSize = 11.sp,
            )
            Text(
                text = TubeSettingsStore.speedLabel(
                    TubeSettingsStore.MAX_SLIDER_SPEED,
                ),
                color = MhTextSecondary,
                fontSize = 11.sp,
            )
        }
        Spacer(Modifier.height(16.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                8.dp, Alignment.CenterHorizontally,
            ),
        ) {
            TubeSettingsStore.sliderSpeedPresets().forEach { preset ->
                FilterChip(
                    selected = abs(shown - preset) < 0.01f,
                    onClick = {
                        pick(preset)
                        onFinished(preset)
                    },
                    label = {
                        Text(TubeSettingsStore.speedLabel(preset))
                    },
                )
            }
        }
    }
}
