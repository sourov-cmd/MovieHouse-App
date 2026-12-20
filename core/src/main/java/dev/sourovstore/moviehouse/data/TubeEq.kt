package dev.sourovstore.moviehouse.data

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import androidx.media3.exoplayer.ExoPlayer

/**
 * MH TUBE — EQUALIZER APPLIER (owner, 2026-12-10 — queue step 5, equalizer screen)
 * =============================================================================
 * The phone's own equalizer, riding on the Tube players' sound — the same
 * android.media.audiofx.Equalizer PlaybackHost uses for the Movie/Series
 * player, not a DSP of ours: Flow's biquad AudioProcessor was studied
 * (their repo, EqualizerAudioProcessor.kt) and deliberately NOT followed —
 * this app already shapes sound through the platform effect, so the Tube
 * does the same and stays consistent with the player the owner already
 * has. Best effort by design: a handset whose audio path refuses an
 * effect simply plays without one, never fails for it.
 *
 * One Equalizer per live player, in [live]: [attach] builds it from
 * [TubeEqStore] the moment a player's audio session is real (its
 * STATE_READY — before that the session id is not a session yet, and
 * session 0 would mean the phone's whole output mix, which must never
 * be shaped here), [detach] releases it when the player goes, and
 * [refreshAll] rebuilds every live one when the viewer changes the pick
 * in the Equalizer screen. A band drag pushes straight to the live
 * effects through [setBandLive], so it is heard at once, not on the
 * next video. All calls are main-thread — the players and the screen
 * both live there.
 */
object TubeEq {

    /** What the phone offers: band centres, the level range, the preset names. */
    data class Probe(
        val freqsHz: List<Int>,
        val minMb: Int,
        val maxMb: Int,
        val presetNames: List<String>,
    )

    // The players currently carrying an effect, and the effect on each.
    private val live = mutableMapOf<ExoPlayer, Equalizer>()
    private val liveBass = mutableMapOf<ExoPlayer, BassBoost>()

    /**
     * What this phone offers, read from a probe on the global mix —
     * created, read, released, and never enabled, so it shapes nothing.
     * Null when the phone offers no equalizer at all.
     */
    fun probe(): Probe? {
        return runCatching {
            val probe = Equalizer(0, 0)
            try {
                val bands = probe.numberOfBands.toInt()
                if (bands <= 0) return@runCatching null
                val range = probe.bandLevelRange
                Probe(
                    freqsHz = (0 until bands).map { probe.getCenterFreq(it.toShort()) / 1000 },
                    minMb = range[0].toInt(),
                    maxMb = range[1].toInt(),
                    presetNames = (0 until probe.numberOfPresets).map {
                        probe.getPresetName(it.toShort())
                    },
                )
            } finally {
                probe.release()
            }
        }.getOrNull()
    }

    /**
     * Builds the picked shape onto this player, from [TubeEqStore] —
     * the device preset, or the viewer's own mix. Null (and nothing
     * registered) when shaping is off, when the session is not real
     * yet, or when the phone refuses the effect. Safe to call again
     * on every STATE_READY: an already-shaped player is left alone.
     */
    fun attach(player: ExoPlayer): Equalizer? {
        if (live.containsKey(player)) return live[player]
        if (!TubeEqStore.isOn && TubeEqStore.bassBoostDb <= 0) {
            return null
        }
        val sessionId = player.audioSessionId
        if (sessionId <= 0) return null
        val eq = runCatching {
            Equalizer(0, sessionId).apply {
                enabled = true
                applyStore(this)
            }
        }.getOrNull() ?: return null
        live[player] = eq
        // Bass boost rides the same session (Flow's slider, the
        // platform effect): 15 dB is full strength.
        if (TubeEqStore.bassBoostDb > 0) {
            runCatching {
                BassBoost(0, sessionId).apply {
                    enabled = true
                    setStrength(
                        (TubeEqStore.bassBoostDb * 1000 / 15)
                            .toShort(),
                    )
                }
            }.getOrNull()?.let { liveBass[player] = it }
        }
        return eq
    }

    /** Releases this player's effect when the player goes. */
    fun detach(player: ExoPlayer) {
        live.remove(player)?.let { runCatching { it.release() } }
        liveBass.remove(player)?.let { runCatching { it.release() } }
    }

    /**
     * The viewer's pick changed: rebuild every live effect from the
     * store — a player whose shaping is now off simply loses its
     * effect. Called from the Equalizer screen after setPreset /
     * setCustomLevels.
     */
    fun refreshAll() {
        val players = live.keys.toList()
        players.forEach { player ->
            live.remove(player)?.let { runCatching { it.release() } }
            liveBass.remove(player)?.let {
                runCatching { it.release() }
            }
            attach(player)
        }
    }

    /**
     * One band of the Custom mix moved: the levels are already kept in
     * the store by the caller — this pushes the move to every live
     * effect at once, so the drag is heard while it happens.
     */
    fun setBandLive(band: Int, levelMb: Int) {
        if (TubeEqStore.preset != TubeEqStore.PRESET_CUSTOM) return
        live.values.forEach { eq ->
            runCatching { eq.setBandLevel(band.toShort(), levelMb.toShort()) }
        }
    }

    /**
     * The levels the Custom mix should open with: the stored mix when
     * there is one, else what the first live effect is playing now
     * (the preset's own levels — switching over continues from what
     * the viewer already hears instead of jumping to flat), else the
     * preset's levels from a probe, else flat. The screen calls this
     * once, when the viewer picks Custom.
     */
    fun seedCustomLevels(bandCount: Int): List<Int> {
        val stored = TubeEqStore.customLevelsList()
        if (stored.isNotEmpty()) return stored
        val fromLive = live.values.firstOrNull()?.let { eq ->
            runCatching {
                (0 until eq.numberOfBands.toInt()).map { eq.getBandLevel(it.toShort()).toInt() }
            }.getOrNull()
        }
        if (fromLive != null) return fromLive
        val preset = TubeEqStore.preset
        val fromProbe = if (preset >= 0) {
            runCatching {
                val probe = Equalizer(0, 0)
                try {
                    probe.usePreset(preset.toShort())
                    (0 until probe.numberOfBands.toInt()).map {
                        probe.getBandLevel(it.toShort()).toInt()
                    }
                } finally {
                    probe.release()
                }
            }.getOrNull()
        } else {
            null
        }
        return fromProbe ?: List(bandCount) { 0 }
    }

    /** The store's pick, applied to a fresh effect: preset or Custom mix. */
    private fun applyStore(eq: Equalizer) {
        val preset = TubeEqStore.preset
        if (preset == TubeEqStore.PRESET_CUSTOM) {
            val levels = TubeEqStore.customLevelsList()
            val bands = minOf(eq.numberOfBands.toInt(), levels.size)
            for (b in 0 until bands) {
                runCatching { eq.setBandLevel(b.toShort(), levels[b].toShort()) }
            }
        } else if (preset >= 0) {
            runCatching { eq.usePreset(preset.toShort()) }
        }
    }
}

