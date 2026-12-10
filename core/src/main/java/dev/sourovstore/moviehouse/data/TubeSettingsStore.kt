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
 * Flow's SettingsHost is a divided list of sections — that
 * arrangement is what this screen follows (its sections, our own code).
 * Background play & PiP landed with the player work (night queue 1), so
 * their switches live here now — background play off by default, like
 * MovieHouse's own, PiP on by default, like MovieHouse's own.
 * The settings sub-pages (night queue 1) added the bottom-bar shape
 * (labels, Shorts/Music tabs shown or hidden — Home, Subscriptions and
 * Library always stay, Flow's rule) and the Home feed's standing content
 * filters (hide Shorts / live / watched rows); every default is exactly
 * the shape the shell and feed already had.
 * Notifications landed with its screen
 * (queue step 5), so its switch lives here now — and the Equalizer row
 * landed with its screen the same way.
 */
object TubeSettingsStore {
    private lateinit var sp: SharedPreferences

    // Backing Compose states with read-only public faces: a delegated `var`
    // with a private setter still emits a JVM setter that clashes with the
    // setXxx functions below (CI run 48466699582), so the state lives behind
    // getters and every write goes through the persisting functions.
    private val _preferredQuality = mutableStateOf(QUALITY_AUTO)
    private val _loopShorts = mutableStateOf(true)
    private val _saveHistory = mutableStateOf(true)
    private val _musicAudio = mutableStateOf(AUDIO_BEST)
    private val _notifyUploads = mutableStateOf(true)
    private val _autoplayNext = mutableStateOf(true)
    private val _playbackSpeed = mutableStateOf(1f)
    private val _backgroundPlay = mutableStateOf(false)
    private val _pictureInPicture = mutableStateOf(true)
    private val _lockScreenPlayer = mutableStateOf(false)
    private val _navLabels = mutableStateOf(NAV_LABELS_ALWAYS)
    private val _showShortsTab = mutableStateOf(true)
    private val _showMusicTab = mutableStateOf(true)
    private val _hideShortsInFeed = mutableStateOf(false)
    private val _hideLiveInFeed = mutableStateOf(false)
    private val _hideWatchedInFeed = mutableStateOf(false)

    /** The video quality a watch page opens with ("Auto" = best available). */
    val preferredQuality: String get() = _preferredQuality.value

    /** A Short plays again until the finger swipes on. */
    val loopShorts: Boolean get() = _loopShorts.value

    /** Videos and songs the viewer opens go into the Library tab's history. */
    val saveHistory: Boolean get() = _saveHistory.value

    /** The audio stream the Music tab's mini player opens ("Best" / "Data saver"). */
    val musicAudio: String get() = _musicAudio.value

    /** New uploads from followed channels are noted into Notifications. */
    val notifyUploads: Boolean get() = _notifyUploads.value

    /** A finished video moves on to the first related video by itself. */
    val autoplayNext: Boolean get() = _autoplayNext.value

    /** The speed a watch page opens at; a pick on the page is kept here. */
    val playbackSpeed: Float get() = _playbackSpeed.value

    /** Leaving the app keeps the sound going, with media controls. */
    val backgroundPlay: Boolean get() = _backgroundPlay.value

    /** Home while a video plays shrinks it into the floating window. */
    val pictureInPicture: Boolean get() = _pictureInPicture.value

    /** Locking the phone mid-video shows the whole-screen lock player. */
    val lockScreenPlayer: Boolean get() = _lockScreenPlayer.value

    /** Bottom-bar labels: always, only on the picked tab, or never. */
    val navLabels: String get() = _navLabels.value

    /** The Shorts tab sits in the bottom bar (Home/Subscriptions/Library always do). */
    val showShortsTab: Boolean get() = _showShortsTab.value

    /** The Music tab sits in the bottom bar. */
    val showMusicTab: Boolean get() = _showMusicTab.value

    /** Shorts rows are left out of the Home feed (the Shorts tab is untouched). */
    val hideShortsInFeed: Boolean get() = _hideShortsInFeed.value

    /** Live rows are left out of the Home feed, unless the Live chip is tapped. */
    val hideLiveInFeed: Boolean get() = _hideLiveInFeed.value

    /** Watched rows are left out of the Home feed, unless the Watched chip is tapped. */
    val hideWatchedInFeed: Boolean get() = _hideWatchedInFeed.value

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _preferredQuality.value = sp.getString(K_QUALITY, QUALITY_AUTO) ?: QUALITY_AUTO
        _loopShorts.value = sp.getBoolean(K_LOOP_SHORTS, true)
        _saveHistory.value = sp.getBoolean(K_SAVE_HISTORY, true)
        _musicAudio.value = sp.getString(K_MUSIC_AUDIO, AUDIO_BEST) ?: AUDIO_BEST
        _notifyUploads.value = sp.getBoolean(K_NOTIFY_UPLOADS, true)
        _autoplayNext.value = sp.getBoolean(K_AUTOPLAY_NEXT, true)
        _playbackSpeed.value = sp.getFloat(K_PLAYBACK_SPEED, 1f)
            .takeIf { it in SPEEDS } ?: 1f
        _backgroundPlay.value = sp.getBoolean(K_BACKGROUND_PLAY, false)
        _pictureInPicture.value = sp.getBoolean(K_PICTURE_IN_PICTURE, true)
        _lockScreenPlayer.value = sp.getBoolean(K_LOCK_SCREEN_PLAYER, false)
        _navLabels.value = sp.getString(K_NAV_LABELS, NAV_LABELS_ALWAYS)
            ?.takeIf { it in NAV_LABEL_OPTIONS } ?: NAV_LABELS_ALWAYS
        _showShortsTab.value = sp.getBoolean(K_SHOW_SHORTS_TAB, true)
        _showMusicTab.value = sp.getBoolean(K_SHOW_MUSIC_TAB, true)
        _hideShortsInFeed.value = sp.getBoolean(K_HIDE_SHORTS_FEED, false)
        _hideLiveInFeed.value = sp.getBoolean(K_HIDE_LIVE_FEED, false)
        _hideWatchedInFeed.value = sp.getBoolean(K_HIDE_WATCHED_FEED, false)
    }

    fun setPreferredQuality(quality: String) {
        if (quality !in QUALITIES) return
        _preferredQuality.value = quality
        if (::sp.isInitialized) sp.edit().putString(K_QUALITY, quality).apply()
    }

    fun setLoopShorts(on: Boolean) {
        _loopShorts.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_LOOP_SHORTS, on).apply()
    }

    fun setSaveHistory(on: Boolean) {
        _saveHistory.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SAVE_HISTORY, on).apply()
    }

    fun setMusicAudio(option: String) {
        if (option !in AUDIO_OPTIONS) return
        _musicAudio.value = option
        if (::sp.isInitialized) sp.edit().putString(K_MUSIC_AUDIO, option).apply()
    }

    fun setNotifyUploads(on: Boolean) {
        _notifyUploads.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_NOTIFY_UPLOADS, on).apply()
    }

    fun setAutoplayNext(on: Boolean) {
        _autoplayNext.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_AUTOPLAY_NEXT, on).apply()
    }

    fun setBackgroundPlay(on: Boolean) {
        _backgroundPlay.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_BACKGROUND_PLAY, on).apply()
    }

    fun setPictureInPicture(on: Boolean) {
        _pictureInPicture.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_PICTURE_IN_PICTURE, on).apply()
    }

    fun setLockScreenPlayer(on: Boolean) {
        _lockScreenPlayer.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_LOCK_SCREEN_PLAYER, on).apply()
    }

    fun setNavLabels(option: String) {
        if (option !in NAV_LABEL_OPTIONS) return
        _navLabels.value = option
        if (::sp.isInitialized) sp.edit().putString(K_NAV_LABELS, option).apply()
    }

    fun setShowShortsTab(on: Boolean) {
        _showShortsTab.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHOW_SHORTS_TAB, on).apply()
    }

    fun setShowMusicTab(on: Boolean) {
        _showMusicTab.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHOW_MUSIC_TAB, on).apply()
    }

    fun setHideShortsInFeed(on: Boolean) {
        _hideShortsInFeed.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_HIDE_SHORTS_FEED, on).apply()
    }

    fun setHideLiveInFeed(on: Boolean) {
        _hideLiveInFeed.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_HIDE_LIVE_FEED, on).apply()
    }

    fun setHideWatchedInFeed(on: Boolean) {
        _hideWatchedInFeed.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_HIDE_WATCHED_FEED, on).apply()
    }

    fun setPlaybackSpeed(speed: Float) {
        if (speed !in SPEEDS) return
        _playbackSpeed.value = speed
        if (::sp.isInitialized) sp.edit().putFloat(K_PLAYBACK_SPEED, speed).apply()
    }

    /** "1x", "0.5x", "1.25x" — the label the speed chips and settings show. */
    fun speedLabel(speed: Float): String =
        (if (speed == speed.toInt().toFloat()) speed.toInt().toString()
        else speed.toString().trimEnd('0').trimEnd('.')) + "x"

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

    const val QUALITY_AUTO = "Auto"
    val QUALITIES: List<String> = listOf(QUALITY_AUTO, "1080p", "720p", "480p", "360p")

    const val AUDIO_BEST = "Best"
    const val AUDIO_DATA_SAVER = "Data saver"
    val AUDIO_OPTIONS: List<String> = listOf(AUDIO_BEST, AUDIO_DATA_SAVER)

    private const val PREF = "mh_tube_settings"
    private const val K_QUALITY = "preferred_quality"
    private const val K_LOOP_SHORTS = "loop_shorts"
    private const val K_SAVE_HISTORY = "save_history"
    private const val K_MUSIC_AUDIO = "music_audio"
    private const val K_NOTIFY_UPLOADS = "notify_uploads"
    private const val K_AUTOPLAY_NEXT = "autoplay_next"
    private const val K_PLAYBACK_SPEED = "playback_speed"
    private const val K_BACKGROUND_PLAY = "background_play"
    private const val K_PICTURE_IN_PICTURE = "picture_in_picture"
    private const val K_LOCK_SCREEN_PLAYER = "lock_screen_player"
    private const val K_NAV_LABELS = "nav_labels"
    private const val K_SHOW_SHORTS_TAB = "show_shorts_tab"
    private const val K_SHOW_MUSIC_TAB = "show_music_tab"
    private const val K_HIDE_SHORTS_FEED = "hide_shorts_feed"
    private const val K_HIDE_LIVE_FEED = "hide_live_feed"
    private const val K_HIDE_WATCHED_FEED = "hide_watched_feed"

    const val NAV_LABELS_ALWAYS = "Always"
    const val NAV_LABELS_SELECTED = "Selected only"
    const val NAV_LABELS_NEVER = "Never"
    val NAV_LABEL_OPTIONS: List<String> =
        listOf(NAV_LABELS_ALWAYS, NAV_LABELS_SELECTED, NAV_LABELS_NEVER)

    /** The speeds the watch page offers, slowest first. */
    val SPEEDS: List<Float> = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
}
