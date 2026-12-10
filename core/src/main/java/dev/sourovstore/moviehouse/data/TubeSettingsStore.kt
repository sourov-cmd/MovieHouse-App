package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — SETTINGS (owner, 2026-12-10 — queue step 5, settings screen)
 * =============================================================================
 * MH Tube's own settings, in the same SharedPreferences + Compose-state
 * style as [TubeFollowStore]: the settings live on this device only, like
 * everything else in MH Tube — MH Tube signs into no YouTube account, so
 * there is no YouTube-side setting to change. Every setting here takes
 * effect in the screens that already exist: the preferred video quality
 * picks the watch page's opening stream, the Shorts loop drives the reel's
 * repeat mode, the music audio choice picks the mini player's stream, and
 * the history switch gates the record calls in the watch page and the
 * audio player. Nothing here is a dead toggle.
 *
 * Flow's SettingsHost is a divided/hosted list of sections — that
 * arrangement is what this screen follows (its sections, our own code);
 * the sections that belong to screens not built yet (Downloads,
 * Notifications, Equalizer, Background play & PiP) are NOT settings
 * here — they arrive with their screens, and the settings page says so
 * plainly instead of offering toggles that do nothing.
 */
object TubeSettingsStore {
    private lateinit var sp: SharedPreferences

    /** The video quality a watch page opens with ("Auto" = best available). */
    var preferredQuality: String by mutableStateOf(QUALITY_AUTO)
        private set

    /** A Short plays again until the finger swipes on. */
    var loopShorts: Boolean by mutableStateOf(true)
        private set

    /** Videos and songs the viewer opens go into the Library tab's history. */
    var saveHistory: Boolean by mutableStateOf(true)
        private set

    /** The audio stream the Music tab's mini player opens ("Best" / "Data saver"). */
    var musicAudio: String by mutableStateOf(AUDIO_BEST)
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        preferredQuality = sp.getString(K_QUALITY, QUALITY_AUTO) ?: QUALITY_AUTO
        loopShorts = sp.getBoolean(K_LOOP_SHORTS, true)
        saveHistory = sp.getBoolean(K_SAVE_HISTORY, true)
        musicAudio = sp.getString(K_MUSIC_AUDIO, AUDIO_BEST) ?: AUDIO_BEST
    }

    fun setPreferredQuality(quality: String) {
        if (quality !in QUALITIES) return
        preferredQuality = quality
        if (::sp.isInitialized) sp.edit().putString(K_QUALITY, quality).apply()
    }

    fun setLoopShorts(on: Boolean) {
        loopShorts = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_LOOP_SHORTS, on).apply()
    }

    fun setSaveHistory(on: Boolean) {
        saveHistory = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SAVE_HISTORY, on).apply()
    }

    fun setMusicAudio(option: String) {
        if (option !in AUDIO_OPTIONS) return
        musicAudio = option
        if (::sp.isInitialized) sp.edit().putString(K_MUSIC_AUDIO, option).apply()
    }

    /**
     * The stream a watch page opens with for this answer: the first video
     * stream at the preferred height, or null — "Auto" — when the viewer
     * asked for Auto or the answer carries no stream at that height (the
     * watch page then opens the best it has, as it always did).
     */
    fun preferredStream(pb: TubePlayback): TubeStream? {
        if (preferredQuality == QUALITY_AUTO) return null
        return pb.videoStreams.firstOrNull { it.qualityLabel == preferredQuality }
    }

    /** The audio stream the mini player opens: the best, or the lightest when saving data. */
    fun preferredAudio(pb: TubePlayback): TubeStream? =
        if (musicAudio == AUDIO_DATA_SAVER) {
            pb.audioStreams.minByOrNull { it.bitrate }
        } else {
            pb.bestAudio
        }

    companion object {
        const val QUALITY_AUTO = "Auto"
        val QUALITIES: List<String> = listOf(QUALITY_AUTO, "1080p", "720p", "480p", "360p")

        const val AUDIO_BEST = "Best"
        const val AUDIO_DATA_SAVER = "Data saver"
        val AUDIO_OPTIONS: List<String> = listOf(AUDIO_BEST, AUDIO_DATA_SAVER)
    }

    private const val PREF = "mh_tube_settings"
    private const val K_QUALITY = "preferred_quality"
    private const val K_LOOP_SHORTS = "loop_shorts"
    private const val K_SAVE_HISTORY = "save_history"
    private const val K_MUSIC_AUDIO = "music_audio"
}
