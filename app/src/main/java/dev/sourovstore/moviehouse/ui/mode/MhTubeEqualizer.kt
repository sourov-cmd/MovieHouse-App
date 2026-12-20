package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeEq
import dev.sourovstore.moviehouse.data.TubeEqStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — EQUALIZER (owner, 2026-12-10 — queue step 5, equalizer screen)
 * =============================================================================
 * Flow's EqualizerScreen is a preset list plus a band editor, with bass
 * boost, spatial sound and preset import/export on top — that arrangement
 * is what this page follows (its sections, our own code). What lands
 * here is the honest piece of it: the phone's own equalizer, through
 * [TubeEq] — the device's preset names, and the viewer's own mix as a
 * row of vertical faders, the way the MovieHouse player's Equaliser
 * sheet shows them. Bass boost and spatial sound are NOT here: the
 * platform Equalizer on a session has no bass-boost or widening of its
 * own, and pretending at them would be a dead toggle. Import/export of
 * presets is NOT here either — a preset is the phone's, and the Custom
 * mix is one stored string already.
 *
 * The pick applies to MH Tube's players only — the watch page, the
 * Shorts reel, the Music tab and the shared audio player, each through
 * [TubeEq.attach] on its own audio session. MovieHouse films keep the
 * player's own equalizer (PlaybackHost), unchanged. The screen is
 * reached from the Tube's settings and from the watch page's EQ button.
 */
@Composable
fun TubeEqualizerScreen(onBack: () -> Unit) {
    // What this phone offers, probed once for this visit — the band
    // centres, the level range and the preset names (TubeEq.probe).
    val probe = remember { TubeEq.probe() }
    // The Custom mix on screen: the stored mix when there is one, else
    // what the first live player is playing now (TubeEq.seedCustomLevels
    // reads the preset's own levels, so switching over continues from
    // what the viewer already hears instead of jumping to flat).
    var levels by remember(probe) {
        mutableStateOf(
            if (probe == null) emptyList()
            else TubeEq.seedCustomLevels(probe.freqsHz.size),
        )
    }
    val preset = TubeEqStore.preset

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .verticalScroll(rememberScrollState()),
    ) {
        // Top bar: back, then the page's name — the shell's own shape.
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(24.dp))
            }
            Text(
                text = "Equalizer",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        Text(
            text = "Shapes MH Tube's sound only — videos, Shorts and music here. " +
                "MovieHouse films keep their own equalizer, unchanged.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        val pb = probe
        if (pb == null) {
            Text(
                text = "This phone is not offering its equaliser right now. " +
                    "Tube audio plays as it is.",
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 14.sp,
                lineHeight = 20.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            )
        } else {
            TubeEqRow("Off", preset == TubeEqStore.PRESET_OFF) {
                TubeEqStore.setPreset(TubeEqStore.PRESET_OFF)
                TubeEq.refreshAll()
            }
            pb.presetNames.forEachIndexed { i, name ->
                TubeEqRow(name, preset == i) {
                    TubeEqStore.setPreset(i)
                    TubeEq.refreshAll()
                }
            }
            TubeEqRow("Custom", preset == TubeEqStore.PRESET_CUSTOM) {
                // Seeded from what is playing now (or the stored mix) —
                // the faders open on the sound the viewer already hears.
                val seeded = TubeEq.seedCustomLevels(pb.freqsHz.size)
                levels = seeded
                TubeEqStore.setCustomLevels(seeded)
                TubeEqStore.setPreset(TubeEqStore.PRESET_CUSTOM)
                TubeEq.refreshAll()
            }
            if (preset == TubeEqStore.PRESET_CUSTOM) {
                Spacer(Modifier.height(12.dp))
                // The mix as vertical faders: a row of tall sliders you
                // pull with a thumb, the way a mixer's channel strip
                // works — the MovieHouse player's Equaliser sheet shows
                // its mix the same way, in this blue instead of its red.
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    pb.freqsHz.forEachIndexed { b, hz ->
                        TubeEqFader(
                            label = tubeEqFreqLabel(hz),
                            levelMb = levels.getOrElse(b) { 0 },
                            minMb = pb.minMb,
                            maxMb = pb.maxMb,
                        ) { v ->
                            val next = levels.toMutableList()
                            while (next.size <= b) next.add(0)
                            next[b] = v
                            levels = next
                            TubeEqStore.setCustomLevels(next)
                            TubeEq.setBandLive(b, v)
                        }
                    }
                }
                Text(
                    text = "Your own mix, kept for every video and song in MH Tube. " +
                        "Pick a preset above to go back to one.",
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
        // Bass boost (Flow): whole dB from 0 (Off) to 15.
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Bass boost",
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (TubeEqStore.bassBoostDb > 0) {
                        "+${TubeEqStore.bassBoostDb} dB"
                    } else {
                        "Off"
                    },
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            }
            Slider(
                value = TubeEqStore.bassBoostDb.toFloat(),
                onValueChange = {
                    TubeEqStore.setBassBoostDb(it.toInt())
                    TubeEq.refreshAll()
                },
                valueRange = 0f..15f,
                steps = 14,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** One pick in the list: the name, a check on the one that is playing. */
@Composable
private fun TubeEqRow(title: String, selected: Boolean, onPick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onPick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
        Spacer(Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MhTubeAccent, modifier = Modifier.size(20.dp))
    }
}

/**
 * One equalizer band as a vertical fader: a tall slider pulled with a
 * thumb, the frequency under it and the gain above it. The MovieHouse
 * player's EqFader in its own red is the shape; this one is the Tube's
 * blue, and it lives here so the Tube's colour stays its own.
 */
@Composable
private fun TubeEqFader(
    label: String,
    levelMb: Int,
    minMb: Int,
    maxMb: Int,
    onChange: (Int) -> Unit,
) {
    val db = levelMb / 100
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (db > 0) "+$db dB" else "$db dB",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(48.dp, 120.dp), contentAlignment = Alignment.Center) {
            Slider(
                value = levelMb.toFloat(),
                onValueChange = { onChange(it.toInt().coerceIn(minMb, maxMb)) },
                valueRange = minMb.toFloat()..maxMb.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = MhTubeAccent,
                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                ),
                modifier = Modifier.rotate(-90f).width(120.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = MhTextSecondary, fontSize = 11.sp)
    }
}

/** A band's centre frequency as the label under its fader. */
private fun tubeEqFreqLabel(hz: Int): String =
    if (hz >= 1000) "${hz / 1000}k" else "$hz"

