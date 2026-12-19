package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlin.math.roundToInt

/**
 * MH Tube's music Audio Settings sheet, in Flow's arrangement and
 * words, our own code: the equalizer quick panel first (on/off with
 * the standing preset named, the presets one tap away, and Edit
 * equalizer into the full page), then Tempo & Pitch — the speed
 * picker always in its slider form here, whatever the Speed Slider
 * Mode switch says, a pitch slider from -12 to 12 semitones, and
 * Reset — then Normalize volume and Audio offload. Dragging either
 * slider applies at once and saves only on release, as Flow does.
 *
 * Named gaps against Flow: no curve preview or bass-boost slider in
 * the quick panel (the phone's own equalizer offers neither here,
 * and a dead slider would lie), and Edit opens the equalizer page
 * over this sheet instead of navigating away from the player.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TubeAudioSettingsSheet(onDismiss: () -> Unit) {
    var equalizerOpen by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MhCard,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Audio Settings",
                    color = MhTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            TubeAudioSectionHeader("Equalizer")
            TubeEqQuickPanel(onEdit = { equalizerOpen = true })

            TubeAudioSectionHeader("Tempo & Pitch")
            // Flow's music picker is always the slider form here; the
            // drag applies unpersisted and the finish word saves.
            TubeSpeedSlider(
                speed = TubeSettingsStore.musicSpeed,
                onSpeed = { TubeSettingsStore.setMusicSpeed(it, persist = false) },
                onFinished = { TubeSettingsStore.setMusicSpeed(it) },
            )
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Pitch: ${TubeSettingsStore.musicPitchSemitones.roundToInt()} Semitones",
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                )
                Slider(
                    value = TubeSettingsStore.musicPitchSemitones,
                    onValueChange = {
                        TubeSettingsStore.setMusicPitch(it, persist = false)
                    },
                    onValueChangeFinished = {
                        TubeSettingsStore.setMusicPitch(
                            TubeSettingsStore.musicPitchSemitones,
                        )
                    },
                    valueRange = -12f..12f,
                    steps = 23,
                    colors = SliderDefaults.colors(
                        thumbColor = MhTubeAccent,
                        activeTrackColor = MhTubeAccent,
                    ),
                )
            }
            TubeAudioNavRow(
                icon = Icons.Filled.Refresh,
                title = "Reset",
            ) {
                TubeSettingsStore.setMusicSpeed(1f)
                TubeSettingsStore.setMusicPitch(0f)
            }

            Spacer(Modifier.height(16.dp))
            TubeAudioSwitchRow(
                icon = Icons.Filled.GraphicEq,
                title = "Normalize volume",
                supporting = "Level every track to the YouTube Music loudness target",
                checked = TubeSettingsStore.musicNormalizeVolume,
                onCheckedChange = { TubeSettingsStore.setMusicNormalizeVolume(it) },
            )
            TubeAudioSwitchRow(
                icon = Icons.Filled.BatterySaver,
                title = "Audio offload",
                supporting = "Saves battery. Some phones play silence with it on",
                checked = TubeSettingsStore.musicAudioOffload,
                onCheckedChange = { TubeSettingsStore.setMusicAudioOffload(it) },
            )
        }
    }
    if (equalizerOpen) {
        // The full equalizer page over the sheet; closing it lands
        // back here, the song still playing underneath.
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { equalizerOpen = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
            ),
        ) {
            TubeEqualizerScreen(onBack = { equalizerOpen = false })
        }
    }
}

@Composable
private fun TubeAudioSectionHeader(title: String) {
    Text(
        text = title,
        color = MhTextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

/**
 * The equalizer as the player shows it: on/off with the standing
 * preset named under it, the phone's presets (and Custom) one tap
 * away, and Edit equalizer into the full page. Turning it back on
 * restores the preset it was turned off from, else the phone's
 * first preset.
 */
@Composable
private fun TubeEqQuickPanel(onEdit: () -> Unit) {
    val probe = remember { TubeEq.probe() }
    val preset = TubeEqStore.preset
    var lastOnPreset by remember { mutableStateOf(preset) }
    if (preset != TubeEqStore.PRESET_OFF) lastOnPreset = preset
    val presetName = when {
        preset == TubeEqStore.PRESET_OFF -> "Off"
        preset == TubeEqStore.PRESET_CUSTOM -> "Custom"
        else -> probe?.presetNames?.getOrNull(preset) ?: "On"
    }
    TubeAudioSwitchRow(
        icon = Icons.Filled.GraphicEq,
        title = "Equalizer",
        supporting = presetName,
        checked = preset != TubeEqStore.PRESET_OFF,
        onCheckedChange = { on ->
            TubeEqStore.setPreset(
                if (on) {
                    lastOnPreset.takeIf { it != TubeEqStore.PRESET_OFF } ?: 0
                } else {
                    TubeEqStore.PRESET_OFF
                },
            )
            TubeEq.refreshAll()
        },
    )
    val names = probe?.presetNames.orEmpty()
    if (names.isNotEmpty()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement =
                androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(names) { i, name ->
                FilterChip(
                    selected = preset == i,
                    onClick = {
                        TubeEqStore.setPreset(i)
                        TubeEq.refreshAll()
                    },
                    label = { Text(name) },
                )
            }
            item {
                FilterChip(
                    selected = preset == TubeEqStore.PRESET_CUSTOM,
                    onClick = {
                        val seeded = TubeEq.seedCustomLevels(probe?.freqsHz?.size ?: 0)
                        TubeEqStore.setCustomLevels(seeded)
                        TubeEqStore.setPreset(TubeEqStore.PRESET_CUSTOM)
                        TubeEq.refreshAll()
                    },
                    label = { Text("Custom") },
                )
            }
        }
    }
    TubeAudioNavRow(
        icon = Icons.Filled.Tune,
        title = "Edit equalizer",
        onClick = onEdit,
    )
}

@Composable
private fun TubeAudioSwitchRow(
    icon: ImageVector,
    title: String,
    supporting: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
            Text(text = supporting, color = MhTextSecondary, fontSize = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TubeAudioNavRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextSecondary, modifier = Modifier.size(24.dp))
        Text(
            text = title,
            color = MhTextPrimary,
            fontSize = 16.sp,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}
