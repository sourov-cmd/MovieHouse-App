package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * MH TUBE — EQUALIZER CHOICE (owner, 2026-12-10 — queue step 5, equalizer screen)
 * =============================================================================
 * Which sound-shaping the Tube's players use, kept on this device only,
 * like everything else in MH Tube — MH Tube signs into no YouTube account,
 * so there is no YouTube-side equalizer to set. The shape itself is the
 * phone's own: [TubeEq] builds an android.media.audiofx.Equalizer on each
 * Tube player's audio session, exactly the way PlaybackHost does it for
 * the Movie/Series player — the device's own preset names, and the
 * viewer's own mix as millibel levels per band. This store holds only
 * the choice; the applier reads it.
 *
 * Preset: -1 = Off (Tube audio as it arrives), -2 = Custom (the viewer's
 * own mix in [customLevels]), 0 or more = the device's preset at that
 * index, in the order [TubeEq.probe] lists the names. A preset index the
 * phone no longer offers is treated as Off by the applier, never as a
 * crash. The custom mix is one comma-separated string of millibel
 * levels, the Settings.eqCustom shape.
 */
object TubeEqStore {
    private lateinit var sp: SharedPreferences

    // Backing Compose states with read-only public faces: a delegated `var`
    // with a private setter still emits a JVM setter that clashes with the
    // setXxx functions below (CI run 48466699582), so the state lives behind
    // getters and every write goes through the persisting functions — the
    // TubeSettingsStore pattern.
    private val _preset = mutableStateOf(PRESET_OFF)
    private val _customLevels = mutableStateOf("")
    private val _bassBoostDb = mutableStateOf(0)

    /** The picked preset: -1 Off, -2 Custom, 0+ the device's preset index. */
    val preset: Int get() = _preset.value

    /** The Custom mix as one comma-separated string of millibel levels. */
    val customLevels: String get() = _customLevels.value

    /** Bass boost in whole dB, 0 (off) to 15, as Flow stands it. */
    val bassBoostDb: Int get() = _bassBoostDb.value

    /** True while any shaping is picked (a preset, or the Custom mix). */
    val isOn: Boolean get() = _preset.value != PRESET_OFF

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _preset.value = sp.getInt(K_PRESET, PRESET_OFF)
        _customLevels.value = sp.getString(K_CUSTOM, "") ?: ""
        _bassBoostDb.value = sp.getInt(K_BASS, 0).coerceIn(0, 15)
    }

    /** Picks a preset (or Off); the players re-apply it through [TubeEq]. */
    fun setPreset(preset: Int) {
        _preset.value = preset
        if (::sp.isInitialized) sp.edit().putInt(K_PRESET, preset).apply()
    }

    fun setBassBoostDb(db: Int) {
        _bassBoostDb.value = db.coerceIn(0, 15)
        if (::sp.isInitialized) {
            sp.edit().putInt(K_BASS, _bassBoostDb.value).apply()
        }
    }

    /** Keeps a Custom mix, as millibel levels per band. */
    fun setCustomLevels(levels: List<Int>) {
        _customLevels.value = levels.joinToString(",")
        if (::sp.isInitialized) sp.edit().putString(K_CUSTOM, _customLevels.value).apply()
    }

    /** The Custom mix as numbers — blank or broken entries dropped, never fatal. */
    fun customLevelsList(): List<Int> =
        _customLevels.value.split(",").mapNotNull { it.trim().toIntOrNull() }

    const val PRESET_OFF = -1
    const val PRESET_CUSTOM = -2

    private const val PREF = "mh_tube_eq"
    private const val K_PRESET = "eq_preset"
    private const val K_CUSTOM = "eq_custom"
    private const val K_BASS = "eq_bass_boost_db"
}

