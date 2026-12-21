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
 * repeat mode, the music audio choice picks the mini player's stream,
 * the crossfade pick overlaps the next song over the ending one there,
 * the animated-artwork picks drive the full music player's motion
 * artwork (off until asked, Wi-Fi only until told otherwise), and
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
 * The font / player-appearance sub-pages added the caption text size
 * and weight, the caption background, how long the watch controls stay
 * before fading, and whether fullscreen turns the phone landscape;
 * every default is exactly what the watch page already did (medium
 * caption text at medium weight on its dark band, controls fading
 * after 3.2 seconds, fullscreen landscape).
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
    private val _crossfade = mutableStateOf(CROSSFADE_OFF)
    // Session-only crossfade pause (Flow's CrossfadeSessionPause):
    // in memory only, never persisted, so a restart brings the
    // saved pick back exactly as it stands.
    private val _crossfadePaused = mutableStateOf(false)
    private val _musicSpeed = mutableStateOf(1f)
    private val _musicPitchSemitones = mutableStateOf(0f)
    private val _videoNormalizeVolume = mutableStateOf(true)
    private val _stableVolume = mutableStateOf(false)
    private val _skipSilence = mutableStateOf(false)
    private val _preferredAudioLanguage = mutableStateOf("original")
    private val _sponsorBlockEnabled = mutableStateOf(false)
    private val _deArrowEnabled = mutableStateOf(false)
    private val _dislikesEnabled = mutableStateOf(true)
    private val _aiListBlock = mutableStateOf(false)
    private val _aiListWarn = mutableStateOf(false)
    private val _aiMusicBlock = mutableStateOf(false)
    private val _scrobbleNowPlaying = mutableStateOf(true)
    private val _scrobbleSendLikes = mutableStateOf(false)
    private val _listenBrainzToken = mutableStateOf("")
    private val _lastFmApiKey = mutableStateOf("")
    private val _lastFmSecret = mutableStateOf("")
    private val _lastFmSession = mutableStateOf("")
    private val _libreFmSession = mutableStateOf("")
    private val _scrobbleWebhook = mutableStateOf("")
    private val _aiReportEnabled = mutableStateOf(false)
    private val _aiReportName = mutableStateOf("")
    private val _deArrowBadge = mutableStateOf(false)
    private val _deArrowRandomFrame = mutableStateOf(true)
    private val _deArrowThumbnailsOnly = mutableStateOf(false)
    private val _sponsorBlockSkipNotice = mutableStateOf(true)
    private val _sponsorCategoryActions =
        mutableStateOf<Map<String, String>>(emptyMap())
    private val _sponsorCategoryColors =
        mutableStateOf<Map<String, Int>>(emptyMap())
    private val _sponsorSkipButtonStyle = mutableStateOf("full")
    private val _sponsorContribute = mutableStateOf(false)
    private val _sponsorUserId = mutableStateOf<String?>(null)
    private val _musicNormalizeVolume = mutableStateOf(true)
    private val _musicAudioOffload = mutableStateOf(false)
    private val _animatedArtwork = mutableStateOf(false)
    private val _artworkSource = mutableStateOf(ARTWORK_SOURCE_APPLE)
    private val _artworkWifiOnly = mutableStateOf(true)
    private val _artworkQuality = mutableStateOf(ARTWORK_QUALITY_AUTO)
    private val _notifyUploads = mutableStateOf(true)
    private val _autoplayNext = mutableStateOf(true)
    private val _sleepCloseApp = mutableStateOf(false)
    private val _showRelatedVideos = mutableStateOf(true)
    private val _showRelatedCollections = mutableStateOf(true)
    private val _relatedCardStyle = mutableStateOf(RELATED_CARD_FULL_WIDTH)
    private val _playbackSpeed = mutableStateOf(1f)
    private val _backgroundPlay = mutableStateOf(false)
    private val _pictureInPicture = mutableStateOf(true)
    private val _lockScreenPlayer = mutableStateOf(false)
    private val _navLabels = mutableStateOf(NAV_LABELS_ALWAYS)
    private val _shortsContent = mutableStateOf(true)
    private val _channelShortsTabWhenHidden = mutableStateOf(false)
    private val _searchShortsWhenHidden = mutableStateOf(false)
    private val _subscriptionShowShorts = mutableStateOf(true)
    private val _disableShortsPlayer = mutableStateOf(false)
    private val _showShortsPlayerPrompt = mutableStateOf(true)
    private val _showShortsTab = mutableStateOf(true)
    private val _showMusicTab = mutableStateOf(true)
    private val _hideShortsInFeed = mutableStateOf(false)
    private val _hideLiveInFeed = mutableStateOf(false)
    private val _hideWatchedInFeed = mutableStateOf(false)
    private val _removeWatchedFromWatchLater = mutableStateOf(false)
    private val _watchedThreshold =
        mutableStateOf(TubeWatchedLine.ALMOST_FINISHED)
    private val _countImportedAsWatched = mutableStateOf(false)
    private val _shortsUiMode = mutableStateOf(SHORTS_UI_DEFAULT)
    private val _captionTextSize = mutableStateOf(CAPTION_SIZE_MEDIUM)
    private val _captionWeight = mutableStateOf(CAPTION_WEIGHT_MEDIUM)
    private val _captionBackground = mutableStateOf(true)
    // Flow's Subtitle Style page, in our own store: size, colours,
    // opacities, edge, bold and the three bottom positions. Defaults
    // keep the caption look the watch page already had.
    private val _subtitleFontSize = mutableStateOf(14f)
    private val _subtitleTextColor = mutableStateOf(0xFFFFFFFFL)
    private val _subtitleBackgroundColor = mutableStateOf(0xFF000000L)
    private val _subtitleBackgroundAlpha = mutableStateOf(0.65f)
    private val _subtitleWindowColor = mutableStateOf(0xFF000000L)
    private val _subtitleWindowAlpha = mutableStateOf(0f)
    private val _subtitleEdge = mutableStateOf(SUBTITLE_EDGE_NONE)
    private val _subtitleEdgeColor = mutableStateOf(0xFF000000L)
    private val _subtitleBold = mutableStateOf(false)
    private val _subtitleBottomPadding = mutableStateOf(12f)
    private val _subtitleFullscreenPadding = mutableStateOf(12f)
    private val _subtitleVerticalPadding = mutableStateOf(12f)
    private val _controlsAutoHide = mutableStateOf(CONTROLS_HIDE_DEFAULT)
    private val _fullscreenLandscape = mutableStateOf(true)
    private val _timedCommentsFollow = mutableStateOf(true)
    private val _ambientMode = mutableStateOf(false)
    private val _appLockEnabled = mutableStateOf(false)
    private val _appLockDelayMinutes = mutableStateOf(0)
    private val _appLockHideInRecents = mutableStateOf(false)
    private val _bedtimeEnabled = mutableStateOf(false)
    private val _bedtimeStartMinutes = mutableStateOf(23 * 60)
    private val _wakeMinutes = mutableStateOf(7 * 60)
    private val _breakReminderEnabled = mutableStateOf(false)
    private val _breakFrequencyMinutes = mutableStateOf(30)
    private val _dailyLimitEnabled = mutableStateOf(false)
    private val _dailyLimitMinutes = mutableStateOf(120)
    private val _dailyLimitCountMusic = mutableStateOf(false)
    private val _proxyConfig = mutableStateOf(TubeProxyConfig())
    private val _streamClient = mutableStateOf(TubeStreamClient.AUTOMATIC)
    private val _ambientGlow = mutableStateOf(false)
    private val _groupedQualitySelector = mutableStateOf(false)
    private val _sidePanelWidth = mutableStateOf(SIDE_PANEL_DEFAULT)
    private val _customSpeedsEnabled = mutableStateOf(false)
    private val _customSpeedPresets = mutableStateOf("")
    private val _speedSliderEnabled = mutableStateOf(false)
    private val _rememberPlaybackSpeed = mutableStateOf(false)
    private val _musicAtNormalSpeed = mutableStateOf(false)
    private val _speedPerChannel = mutableStateOf(false)
    private val _longPressPlaybackSpeed = mutableStateOf(2f)
    private val _channelSpeeds = mutableStateOf("")
    // The speed this sitting last played at; never saved (Flow's Keep).
    private var sessionSpeed = 1f
    private val _lastDownloadSubtitleLanguage = mutableStateOf("")
    private val _searchGridMode = mutableStateOf(false)
    private val _feedColumns = mutableStateOf(FEED_COLUMNS_AUTO)
    private val _homeViewMode = mutableStateOf(HOME_VIEW_GRID)
    private val _channelGridView = mutableStateOf(false)
    private val _subsFullWidthView = mutableStateOf(false)
    private val _categoriesListView = mutableStateOf(false)
    private val _trendingRegion = mutableStateOf("US")
    private val _contentLanguage = mutableStateOf(TUBE_CONTENT_LANGUAGE_FOLLOW_APP)
    private val _contentEpoch = mutableStateOf(0)
    private val _originalTitles = mutableStateOf(false)
    private val _translateWithServer = mutableStateOf(false)
    private val _translationServerType =
        mutableStateOf(TubeTranslationServerType.LIBRETRANSLATE)
    private val _translationServerUrl = mutableStateOf<String?>(null)
    private val _translationApiKey = mutableStateOf("")
    private val _translationTarget = mutableStateOf("")
    private val _searchAutoKeyboard = mutableStateOf(true)
    private val _refreshHomeOnReselect = mutableStateOf(true)
    private val _loadingAnimation = mutableStateOf(LOADING_ANIMATION_PULSE)
    private val _skeletonGradient = mutableStateOf(false)
    private val _miniSkipControls = mutableStateOf(false)
    private val _miniNextPrevControls = mutableStateOf(false)
    private val _overlayCaptionsButton = mutableStateOf(false)
    private val _overlayPipButton = mutableStateOf(true)
    private val _overlayLockButton = mutableStateOf(true)
    private val _overlayCommentsButton = mutableStateOf(true)
    private val _musicSleepTimerButton = mutableStateOf(false)
    private val _transcriptLanguage = mutableStateOf("")
    private val _preferredSubtitleLanguage = mutableStateOf("none")
    private val _miniBarButtons =
        mutableStateOf(listOf("PLAY_PAUSE", "NEXT"))
    private val _miniCoverTap = mutableStateOf(MINI_COVER_TAP_OPEN)
    private val _queueSwipeLeft =
        mutableStateOf(QUEUE_SWIPE_PLAY_NEXT)
    private val _queueSwipeRight =
        mutableStateOf(QUEUE_SWIPE_REMOVE)
    private val _miniLongPress = mutableStateOf(MINI_LONG_PRESS_NOTHING)
    private val _miniBarProgress = mutableStateOf(MINI_PROGRESS_NONE)
    private val _libraryPreviews = mutableStateOf(true)
    private val _showHistoryShelf = mutableStateOf(true)
    private val _showPlaylistsShelf = mutableStateOf(true)
    private val _showWatchLaterShelf = mutableStateOf(true)
    private val _showLikedVideosShelf = mutableStateOf(true)
    private val _showLikedMusicShelf = mutableStateOf(true)
    private val _showDownloadsShelf = mutableStateOf(true)
    private val _showSavedShortsShelf = mutableStateOf(true)
    private val _downloadsStorageCard = mutableStateOf(true)
    private val _downloadLocationTree = mutableStateOf("")
    private val _downloadLocationName = mutableStateOf("")
    private val _defaultDownloadQuality = mutableStateOf(DOWNLOAD_QUALITY_DEFAULT)
    private val _defaultDownloadCodec = mutableStateOf(DOWNLOAD_CODEC_AUTO)
    private val _lastDownloadCodec = mutableStateOf("")
    private val _musicDownloadQuality = mutableStateOf(MUSIC_DOWNLOAD_HIGH)
    private val _shortsCaptionChoice = mutableStateOf("")
    private val _shortsPlaybackSpeed = mutableStateOf(1f)
    private val _deepFlowOn = mutableStateOf(false)
    private val _deepFlowActivatedAt = mutableStateOf(0L)
    private val _deepFlowExpireHours = mutableStateOf(4)
    private val _deepFlowSaveHistory = mutableStateOf(false)
    private val _deepFlowScrobble = mutableStateOf(false)
    private val _deepFlowOnSearch = mutableStateOf(false)

    /** The video quality a watch page opens with ("Auto" = best available). */
    val preferredQuality: String get() = _preferredQuality.value

    /** A Short plays again until the finger swipes on. */
    val loopShorts: Boolean get() = _loopShorts.value

    /** Videos and songs the viewer opens go into the Library tab's history. */
    val saveHistory: Boolean get() = _saveHistory.value

    /** The audio stream the Music tab's mini player opens ("Best" / "Data saver"). */
    val musicAudio: String get() = _musicAudio.value

    /** How long the next song fades in over the ending one; Off is the plain change. */
    val crossfade: String get() = _crossfade.value

    /** The music player's own tempo (Flow's Audio Settings, apart from watch). */
    val musicSpeed: Float get() = _musicSpeed.value

    /** The music player's pitch shift in semitones, -12 to 12 (Flow's sheet). */
    val musicPitchSemitones: Float get() = _musicPitchSemitones.value

    /** Loud videos turn down to the same level (Flow's switch, on). */
    val videoNormalizeVolume: Boolean get() = _videoNormalizeVolume.value

    /** Videos play YouTube's DRC copy (Flow's Stable volume, off). */
    val stableVolume: Boolean get() = _stableVolume.value

    /** Parts with no audio are skipped (Flow's Skip Silence, off). */
    val skipSilence: Boolean get() = _skipSilence.value

    /**
     * The audio language videos open in (Flow's Preferred Audio
     * Language): "original" for the video's own track, else a
     * language tag; the original stands when it is not offered.
     */
    val preferredAudioLanguage: String
        get() = _preferredAudioLanguage.value

    /** SponsorBlock segments are skipped (Flow's switch, off). */
    val sponsorBlockEnabled: Boolean get() = _sponsorBlockEnabled.value

    /** DeArrow community titles/thumbnails (Flow's switch, off). */
    val deArrowEnabled: Boolean get() = _deArrowEnabled.value

    /** Return YouTube Dislike counts (Flow's switch, on). */
    val dislikesEnabled: Boolean get() = _dislikesEnabled.value

    /** Hide AiSList AI channels (Flow's switch, off). */
    val aiListBlock: Boolean get() = _aiListBlock.value

    /** Label suspected AI channels (Flow's switch, off). */
    val aiListWarn: Boolean get() = _aiListWarn.value

    /** Hide AiSList AI music artists (Flow's switch, off). */
    val aiMusicBlock: Boolean get() = _aiMusicBlock.value

    /** Services see the song while it plays (Flow's, on). */
    val scrobbleNowPlaying: Boolean
        get() = _scrobbleNowPlaying.value

    /** Likes show as loved tracks (Flow's switch, off). */
    val scrobbleSendLikes: Boolean
        get() = _scrobbleSendLikes.value

    val listenBrainzToken: String get() = _listenBrainzToken.value
    val lastFmApiKey: String get() = _lastFmApiKey.value
    val lastFmSecret: String get() = _lastFmSecret.value
    val lastFmSession: String get() = _lastFmSession.value
    val libreFmSession: String get() = _libreFmSession.value
    val scrobbleWebhook: String get() = _scrobbleWebhook.value
    val aiReportEnabled: Boolean get() = _aiReportEnabled.value
    val aiReportName: String get() = _aiReportName.value

    /** A DeArrow badge on corrected thumbnails (Flow's, off). */
    val deArrowBadge: Boolean get() = _deArrowBadge.value

    /** No submission: show a frame from the video (Flow's, on). */
    val deArrowRandomFrame: Boolean
        get() = _deArrowRandomFrame.value

    /** Never the uploader's thumbnail (Flow's switch, off). */
    val deArrowThumbnailsOnly: Boolean
        get() = _deArrowThumbnailsOnly.value

    /** A message shows when a segment is skipped (Flow's, on). */
    val sponsorBlockSkipNotice: Boolean
        get() = _sponsorBlockSkipNotice.value

    /** The viewer's action per SponsorBlock category, Flow's rows. */
    val sponsorCategoryActions: Map<String, String>
        get() = _sponsorCategoryActions.value

    /** The viewer's seek-bar colour per category, ARGB; absent is
     * the standing colour. */
    val sponsorCategoryColors: Map<String, Int>
        get() = _sponsorCategoryColors.value

    /** Full, Compact or Icon only (Flow's row, Full standing). */
    val sponsorSkipButtonStyle: String
        get() = _sponsorSkipButtonStyle.value

    /** A submit button stands in the player (Flow's Contribute
     * switch, off). */
    val sponsorContribute: Boolean get() = _sponsorContribute.value

    /** The viewer's SponsorBlock user id, once one stands; it links
     * their segment submissions (Flow's row). */
    val sponsorUserId: String? get() = _sponsorUserId.value

    /** Songs level to the loudness target (Flow's switch, on). */
    val musicNormalizeVolume: Boolean get() = _musicNormalizeVolume.value

    /** Offloaded audio decoding where it can stand (Flow's switch, off). */
    val musicAudioOffload: Boolean get() = _musicAudioOffload.value

    /** The full music player shows motion artwork over the poster; off until asked. */
    val animatedArtwork: Boolean get() = _animatedArtwork.value

    /** Where the motion artwork comes from: Apple Music, Spotify Canvas, or both. */
    val artworkSource: String get() = _artworkSource.value

    /** Motion artwork is fetched and played on Wi-Fi only; on until told otherwise. */
    val artworkWifiOnly: Boolean get() = _artworkWifiOnly.value

    /** How sharp an Apple loop may get; Auto sizes it to the space it plays in. */
    val artworkQuality: String get() = _artworkQuality.value

    /** New uploads from followed channels are noted into Notifications. */
    val notifyUploads: Boolean get() = _notifyUploads.value

    /** A finished video moves on to the first related video by itself. */
    val autoplayNext: Boolean get() = _autoplayNext.value

    /** Sleep timer closes the app instead of pausing (Flow, remembered). */
    val sleepCloseApp: Boolean get() = _sleepCloseApp.value

    /** Related videos stand below the player (Flow's switch, on). */
    val showRelatedVideos: Boolean get() = _showRelatedVideos.value

    /** Playlists, Mixes and the Shorts shelf among related videos (Flow's switch, on). */
    val showRelatedCollections: Boolean get() = _showRelatedCollections.value

    /**
     * How related videos stand on the watch page: Compact rows or
     * Full Width stacked cards (Flow's choice, Full Width first).
     */
    val relatedCardStyle: String get() = _relatedCardStyle.value

    /** Timed comments reveal as the video reaches them (Flow's default: on). */
    val timedCommentsFollow: Boolean get() = _timedCommentsFollow.value

    /** Fullscreen letterbox bars glow with the video's own colours (Flow's ambient). */
    val ambientMode: Boolean get() = _ambientMode.value

    /** Flow's Security app lock: ask for the phone's unlock to open. */
    val appLockEnabled: Boolean get() = _appLockEnabled.value
    val appLockDelayMinutes: Int get() = _appLockDelayMinutes.value
    val appLockHideInRecents: Boolean get() = _appLockHideInRecents.value

    /** Flow's Wellbeing: bedtime, break reminder, daily limit. */
    val bedtimeEnabled: Boolean get() = _bedtimeEnabled.value
    val bedtimeStartMinutes: Int get() = _bedtimeStartMinutes.value
    val wakeMinutes: Int get() = _wakeMinutes.value
    val breakReminderEnabled: Boolean get() = _breakReminderEnabled.value
    val breakFrequencyMinutes: Int get() = _breakFrequencyMinutes.value
    val dailyLimitEnabled: Boolean get() = _dailyLimitEnabled.value
    val dailyLimitMinutes: Int get() = _dailyLimitMinutes.value
    val dailyLimitCountMusic: Boolean get() = _dailyLimitCountMusic.value

    /** Flow's Network: the saved proxy and the stream-client pick. */
    val proxyConfig: TubeProxyConfig get() = _proxyConfig.value
    val streamClient: TubeStreamClient get() = _streamClient.value

    /** The page around the small player glows with the video's colours (Flow's ambient glow, off by default). */
    val ambientGlow: Boolean get() = _ambientGlow.value

    /**
     * Quality choices stand one row per resolution with the codecs
     * inside (Flow's grouped selector, off until asked).
     */
    val groupedQualitySelector: Boolean get() = _groupedQualitySelector.value

    /** How much of fullscreen the side panel takes (Flow's preset). */
    val sidePanelWidth: String get() = _sidePanelWidth.value

    /** The preset's share of the window width (Flow's fractions). */
    val sidePanelFraction: Float
        get() = when (_sidePanelWidth.value) {
            SIDE_PANEL_NARROW -> 0.25f
            SIDE_PANEL_SMALL -> 0.33f
            SIDE_PANEL_WIDE -> 0.5f
            else -> 0.42f
        }

    /** The subtitle language the last download saved; blank for none (Flow's rule). */
    val lastDownloadSubtitleLanguage: String get() = _lastDownloadSubtitleLanguage.value

    /**
     * Captions in Shorts (Flow's choice): blank follows the player (off
     * until picked here), "off" keeps them off, anything else is the
     * language code last picked for a reel.
     */
    val shortsCaptionChoice: String get() = _shortsCaptionChoice.value

    /**
     * The reel's own playback speed (Flow keeps it apart from the
     * watch page's): picked in the Shorts More sheet, it stands
     * for every Short until picked again.
     */
    val shortsPlaybackSpeed: Float get() = _shortsPlaybackSpeed.value

    /**
     * Search results stand as thumbnail-left rows instead of stacked
     * cards (Flow's layout toggle; the flag keeps Flow's own name).
     */
    val searchGridMode: Boolean get() = _searchGridMode.value

    /** How many cards a feed row holds: Auto, or a pinned 1, 2 or 3 (Flow). */
    val feedColumns: String get() = _feedColumns.value

    /** Home stands as a grid of cards or a list of rows (Flow, grid first). */
    val homeViewMode: String get() = _homeViewMode.value

    /** A channel's videos stand as grid cards; off is rows (Flow's default). */
    val channelGridView: Boolean get() = _channelGridView.value

    /** Subscriptions stand full-width; off is rows (Flow's default). */
    val subsFullWidthView: Boolean get() = _subsFullWidthView.value

    /** Categories stand as thumbnail-left rows; off is cards. Until the
     * toggle is touched it follows the Home view, as Flow's does. */
    val categoriesListView: Boolean get() = _categoriesListView.value

    /** The content country every innertube call asks as (Flow's region). */
    val trendingRegion: String get() = _trendingRegion.value

    /** The content language choice: "app" or a YouTube hl tag (Flow). */
    val contentLanguage: String get() = _contentLanguage.value

    /** The hl every innertube call asks as, choice resolved. */
    val contentHl: String get() = tubeContentHl(_contentLanguage.value)

    /**
     * Bumped when the content language or country really changes.
     * YouTube answers in the language asked, so a page held from
     * before the switch keeps the old language's titles until it
     * is dropped; held-page memories record the epoch they were
     * loaded under and clear themselves when it has moved.
     */
    val contentEpoch: Int get() = _contentEpoch.value

    /** Titles stand in the video's own language (Flow's switch, off). */
    val originalTitles: Boolean get() = _originalTitles.value

    /** Translate goes to the viewer's own server, not a translator app. */
    val translateWithServer: Boolean get() = _translateWithServer.value

    /** Which kind of server Translate sends text to (Flow's choice). */
    val translationServerType: TubeTranslationServerType
        get() = _translationServerType.value

    /** The viewer's translation server address; null until one is saved. */
    val translationServerUrl: String? get() = _translationServerUrl.value

    /** The LibreTranslate API key, when the server asks for one. */
    val translationApiKey: String get() = _translationApiKey.value

    /** Translate into this language; blank follows the content language. */
    val translationTarget: String get() = _translationTarget.value

    /** The server Translate really sends to, or null for the app hand-off. */
    val translationServerActive: Boolean
        get() = _translateWithServer.value &&
            _translationServerUrl.value?.let(::tubeNormalizeTranslationUrl) != null

    /** Opening Search raises the keyboard by itself (Flow's default: on). */
    val searchAutoKeyboard: Boolean get() = _searchAutoKeyboard.value

    /** Tapping Home at its top refreshes the feed (Flow's default: on). */
    val refreshHomeOnReselect: Boolean get() = _refreshHomeOnReselect.value

    /** How loading placeholders move (Flow's default: Pulse). */
    val loadingAnimation: String get() = _loadingAnimation.value

    /** Loading placeholders wear a gradient tint (Flow's default: off). */
    val skeletonGradient: Boolean get() = _skeletonGradient.value

    /** The video mini shows skip back/forward 10s (Flow's default: off). */
    val miniSkipControls: Boolean get() = _miniSkipControls.value

    /** The video mini shows previous/next (Flow's default: off). */
    val miniNextPrevControls: Boolean get() = _miniNextPrevControls.value

    /** A captions button stands in the fullscreen top row (Flow: off). */
    val overlayCaptionsButton: Boolean get() = _overlayCaptionsButton.value

    /** A PiP button stands in the fullscreen top row (shown, as before). */
    val overlayPipButton: Boolean get() = _overlayPipButton.value

    /** A lock button stands in the fullscreen top row (shown, as before). */
    val overlayLockButton: Boolean get() = _overlayLockButton.value

    /** A comments button stands in the fullscreen foot row (Flow: on). */
    val overlayCommentsButton: Boolean get() = _overlayCommentsButton.value

    /** A sleep timer button stands in the music player (Flow: off). */
    val musicSleepTimerButton: Boolean
        get() = _musicSleepTimerButton.value

    /**
     * Base language of the transcript track picked last (Flow keeps it
     * apart from the subtitle language). Empty: never picked.
     */
    val transcriptLanguage: String
        get() = _transcriptLanguage.value

    /**
     * Caption language the player reaches for, a BCP-47 tag or
     * "none" (Flow). Written whenever a caption track is picked,
     * so a video with no track in it can offer the machine
     * translation instead.
     */
    val preferredSubtitleLanguage: String
        get() = _preferredSubtitleLanguage.value

    /**
     * The music mini player's buttons, in the viewer's order (Flow:
     * up to three of its thirteen, Play/Pause and Next until picked).
     */
    val miniBarButtons: List<String>
        get() = _miniBarButtons.value

    /** What a tap on the music mini player's cover does (Flow). */
    val miniCoverTap: String get() = _miniCoverTap.value

    /** Queue row swipes (Flow defaults: left Play next, right
     * Remove). */
    val queueSwipeLeft: String get() = _queueSwipeLeft.value
    val queueSwipeRight: String get() = _queueSwipeRight.value

    /** What holding the music mini player does (Flow). */
    val miniLongPress: String get() = _miniLongPress.value

    /** How the music mini bar shows progress (Flow: none). */
    val miniBarProgress: String get() = _miniBarProgress.value

    /** Flow's Library previews master switch (default on): off
     *  swaps the shelves for the section list. */
    val libraryPreviews: Boolean get() = _libraryPreviews.value

    /** Library shelves shown or hidden (Flow's library settings). */
    val showHistoryShelf: Boolean get() = _showHistoryShelf.value
    val showPlaylistsShelf: Boolean get() = _showPlaylistsShelf.value
    val showWatchLaterShelf: Boolean get() = _showWatchLaterShelf.value
    val showLikedVideosShelf: Boolean get() = _showLikedVideosShelf.value
    val showLikedMusicShelf: Boolean get() = _showLikedMusicShelf.value
    val showDownloadsShelf: Boolean get() = _showDownloadsShelf.value
    val showSavedShortsShelf: Boolean get() = _showSavedShortsShelf.value

    /** Flow's Storage summary switch: the space card atop Downloads. */
    val downloadsStorageCard: Boolean get() = _downloadsStorageCard.value

    /** The picked download folder's tree; blank means the app's own folder. */
    val downloadLocationTree: String get() = _downloadLocationTree.value

    /** The picked folder's display name, for when its path cannot be read. */
    val downloadLocationName: String get() = _downloadLocationName.value

    /** Quality selected first when downloading (Flow default: 720p). */
    val defaultDownloadQuality: String get() = _defaultDownloadQuality.value

    /** That quality as a height cap; the tallest at or under it opens. */
    val defaultDownloadHeight: Int
        get() = _defaultDownloadQuality.value.removeSuffix("p").toIntOrNull() ?: 720

    /** Codec a download opens in (Flow default: Auto). */
    val defaultDownloadCodec: String get() = _defaultDownloadCodec.value

    /**
     * The codec the last video download actually took (H264, VP9 or
     * AV1); blank until one runs. Under Auto the sheet and playlist
     * batches open in it again, as Flow's Auto promises.
     */
    val lastDownloadCodec: String get() = _lastDownloadCodec.value

    /** Quality songs download in (Flow default: High; no Auto). */
    val musicDownloadQuality: String get() = _musicDownloadQuality.value

    /** Deep Flow is running and its timer has not run out (Flow's mode). */
    val deepFlowActive: Boolean
        get() = TubeDeepFlow.isActive(
            _deepFlowOn.value, _deepFlowActivatedAt.value,
            _deepFlowExpireHours.value, System.currentTimeMillis(),
        )

    /** How long Deep Flow runs before it turns itself off; 0 is never. */
    val deepFlowExpireHours: Int get() = _deepFlowExpireHours.value

    /** Watch history is kept during Deep Flow too (Flow's default: off). */
    val deepFlowSaveHistory: Boolean get() = _deepFlowSaveHistory.value

    /** Listens still scrobble during Deep Flow (Flow's default: off). */
    val deepFlowScrobble: Boolean get() = _deepFlowScrobble.value

    /** A Deep Flow switch leads the Search panel (Flow's default: off). */
    val deepFlowOnSearch: Boolean get() = _deepFlowOnSearch.value

    /** The Deep Flow row's supporting line while it runs, or null. */
    fun deepFlowStatusLine(): String? = TubeDeepFlow.statusLine(
        _deepFlowOn.value, _deepFlowActivatedAt.value,
        _deepFlowExpireHours.value, System.currentTimeMillis(),
    )

    /** A submitted search may join recent searches right now. */
    fun allowsSearchHistory(): Boolean =
        TubeDeepFlow.allowsSearchHistory(saveHistory, deepFlowActive)

    /** An opened video or song may join watch history right now. */
    fun allowsWatchHistory(): Boolean = TubeDeepFlow.allowsWatchHistory(
        saveHistory, deepFlowActive, _deepFlowSaveHistory.value,
    )

    /** A listen may scrobble right now. */
    fun allowsScrobble(): Boolean =
        TubeDeepFlow.allowsScrobble(deepFlowActive, _deepFlowScrobble.value)

    /** Played seconds may teach the recap ledger right now. */
    fun allowsLearning(): Boolean =
        TubeDeepFlow.allowsLearning(saveHistory, deepFlowActive)

    /** The speed a watch page opens at; a pick on the page is kept here. */
    val playbackSpeed: Float get() = _playbackSpeed.value

    /** Own speed presets replace the offered list (Flow's switch, off). */
    val customSpeedsEnabled: Boolean get() = _customSpeedsEnabled.value

    /** The saved presets as typed, comma joined; empty means none yet. */
    val customSpeedPresetsRaw: String get() = _customSpeedPresets.value

    /** The speed picker is a continuous slider, not a list (Flow, off). */
    val speedSliderEnabled: Boolean get() = _speedSliderEnabled.value

    /** The last picked speed opens every video (Flow's switch, off). */
    val rememberPlaybackSpeed: Boolean get() = _rememberPlaybackSpeed.value

    /** Music videos start at Normal whatever would apply (Flow, off). */
    val musicAtNormalSpeed: Boolean get() = _musicAtNormalSpeed.value

    /** Each channel starts at its own last picked speed (Flow, off). */
    val speedPerChannel: Boolean get() = _speedPerChannel.value

    /** The held long-press speed; 0 means the hold does nothing. */
    val longPressPlaybackSpeed: Float get() = _longPressPlaybackSpeed.value

    /** Leaving the app keeps the sound going, with media controls. */
    val backgroundPlay: Boolean get() = _backgroundPlay.value

    /** Home while a video plays shrinks it into the floating window. */
    val pictureInPicture: Boolean get() = _pictureInPicture.value

    /** Locking the phone mid-video shows the whole-screen lock player. */
    val lockScreenPlayer: Boolean get() = _lockScreenPlayer.value

    /** Bottom-bar labels: always, only on the picked tab, or never. */
    val navLabels: String get() = _navLabels.value

    /**
     * Master switch for Shorts as content (Flow's rule): off hides every
     * reel surface and overrides the smaller Shorts switches — surfaces
     * read the effective faces below, never the raw ones. Hiding only:
     * saved Shorts and history stay untouched.
     */
    val shortsContent: Boolean get() = _shortsContent.value

    /** A channel keeps its Shorts tab while the master switch hides Shorts. */
    val channelShortsTabWhenHidden: Boolean get() = _channelShortsTabWhenHidden.value

    /** Search keeps its Shorts chip while the master switch hides Shorts. */
    val searchShortsWhenHidden: Boolean get() = _searchShortsWhenHidden.value

    /** The Shorts tab really stands: master on and its own switch on. */
    val effectiveShortsTab: Boolean
        get() = TubeShortsVisibility.tab(shortsContent, _showShortsTab.value)

    /** The search Shorts chip really stands: master on, or kept while hidden. */
    val effectiveSearchShortsChip: Boolean
        get() = TubeShortsVisibility.kept(shortsContent, _searchShortsWhenHidden.value)

    /** A channel Shorts tab really stands: master on, or kept while hidden. */
    val effectiveChannelShortsTab: Boolean
        get() = TubeShortsVisibility.kept(shortsContent, _channelShortsTabWhenHidden.value)

    /** Shorts rows really leave the Home feed: master off, or hidden there. */
    val effectiveHideShortsInFeed: Boolean
        get() = TubeShortsVisibility.hideInFeed(shortsContent, _hideShortsInFeed.value)

    /** The Saved Shorts shelf really stands: master on and its switch on. */
    val effectiveSavedShortsShelf: Boolean
        get() = TubeShortsVisibility.shelf(shortsContent, _showSavedShortsShelf.value)

    /** Shorts stand among subscription uploads: master and own switch on. */
    val effectiveSubscriptionShowShorts: Boolean
        get() = TubeShortsVisibility.shelf(shortsContent, _subscriptionShowShorts.value)

    /**
     * A Short opens on the watch page instead of the reel: its own
     * switch, or the master switch hiding Shorts (Flow's rule).
     */
    val effectiveDisableShortsPlayer: Boolean
        get() = TubeShortsVisibility.disablePlayer(shortsContent, _disableShortsPlayer.value)

    /** The watch page offers the Shorts player for a short video (Flow, default on). */
    val showShortsPlayerPrompt: Boolean get() = _showShortsPlayerPrompt.value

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

    /** A video leaves Watch Later once it counts as watched (Flow, default off). */
    val removeWatchedFromWatchLater: Boolean
        get() = _removeWatchedFromWatchLater.value

    /** How much of a video counts as watched (Flow, almost finished). */
    val watchedThreshold: String get() = _watchedThreshold.value

    /** History-import rows count as watched (Flow, default off). */
    val countImportedAsWatched: Boolean get() = _countImportedAsWatched.value

    /** How a Short's chrome is drawn (Flow: Default, Simple, Impressive). */
    val shortsUiMode: String get() = _shortsUiMode.value

    /** Subtitle text size on the watch page (Medium = the size it always had). */
    val captionTextSize: String get() = _captionTextSize.value

    /** Subtitle text weight on the watch page (Medium = as it always was). */
    val captionWeight: String get() = _captionWeight.value

    /** Subtitles sit on their dark band, as they always have. */
    val captionBackground: Boolean get() = _captionBackground.value

    val subtitleFontSize: Float get() = _subtitleFontSize.value
    val subtitleTextColor: Long get() = _subtitleTextColor.value
    val subtitleBackgroundColor: Long get() = _subtitleBackgroundColor.value
    val subtitleBackgroundAlpha: Float get() = _subtitleBackgroundAlpha.value
    val subtitleWindowColor: Long get() = _subtitleWindowColor.value
    val subtitleWindowAlpha: Float get() = _subtitleWindowAlpha.value
    val subtitleEdge: String get() = _subtitleEdge.value
    val subtitleEdgeColor: Long get() = _subtitleEdgeColor.value
    val subtitleBold: Boolean get() = _subtitleBold.value
    val subtitleBottomPadding: Float get() = _subtitleBottomPadding.value
    val subtitleFullscreenPadding: Float
        get() = _subtitleFullscreenPadding.value
    val subtitleVerticalPadding: Float get() = _subtitleVerticalPadding.value

    /** How long the watch controls stay up while playing before fading. */
    val controlsAutoHide: String get() = _controlsAutoHide.value

    /** Fullscreen turns the phone landscape, as it always has. */
    val fullscreenLandscape: Boolean get() = _fullscreenLandscape.value

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _preferredQuality.value = sp.getString(K_QUALITY, QUALITY_AUTO) ?: QUALITY_AUTO
        _loopShorts.value = sp.getBoolean(K_LOOP_SHORTS, true)
        _saveHistory.value = sp.getBoolean(K_SAVE_HISTORY, true)
        _musicAudio.value = sp.getString(K_MUSIC_AUDIO, AUDIO_BEST) ?: AUDIO_BEST
        _crossfade.value = sp.getString(K_CROSSFADE, CROSSFADE_OFF)
            ?.takeIf { it in CROSSFADE_OPTIONS } ?: CROSSFADE_OFF
        _musicSpeed.value = sp.getFloat(K_MUSIC_SPEED, 1f)
            .takeIf { it in MIN_SPEED..MAX_SLIDER_SPEED } ?: 1f
        _musicPitchSemitones.value =
            sp.getFloat(K_MUSIC_PITCH, 0f).coerceIn(-12f, 12f)
        _videoNormalizeVolume.value =
            sp.getBoolean(K_VIDEO_NORMALIZE_VOLUME, true)
        _stableVolume.value = sp.getBoolean(K_STABLE_VOLUME, false)
        _skipSilence.value = sp.getBoolean(K_SKIP_SILENCE, false)
        _preferredAudioLanguage.value =
            sp.getString(K_PREFERRED_AUDIO_LANGUAGE, "original")
                ?.takeIf {
                    it == "original" ||
                        it in TUBE_CONTENT_LANGUAGE_TAGS
                } ?: "original"
        _sponsorBlockEnabled.value =
            sp.getBoolean(K_SPONSOR_BLOCK, false)
        _deArrowEnabled.value =
            sp.getBoolean(K_DEARROW, false)
        _dislikesEnabled.value =
            sp.getBoolean(K_DISLIKES, true)
        _aiListBlock.value =
            sp.getBoolean(K_AI_LIST_BLOCK, false)
        _aiListWarn.value =
            sp.getBoolean(K_AI_LIST_WARN, false)
        _aiMusicBlock.value =
            sp.getBoolean(K_AI_MUSIC_BLOCK, false)
        _scrobbleNowPlaying.value =
            sp.getBoolean(K_SCROBBLE_NOW_PLAYING, true)
        _scrobbleSendLikes.value =
            sp.getBoolean(K_SCROBBLE_SEND_LIKES, false)
        _listenBrainzToken.value =
            sp.getString(K_LISTENBRAINZ_TOKEN, "") ?: ""
        _lastFmApiKey.value =
            sp.getString(K_LASTFM_API_KEY, "") ?: ""
        _lastFmSecret.value =
            sp.getString(K_LASTFM_SECRET, "") ?: ""
        _lastFmSession.value =
            sp.getString(K_LASTFM_SESSION, "") ?: ""
        _libreFmSession.value =
            sp.getString(K_LIBREFM_SESSION, "") ?: ""
        _scrobbleWebhook.value =
            sp.getString(K_SCROBBLE_WEBHOOK, "") ?: ""
        _aiReportEnabled.value =
            sp.getBoolean(K_AI_REPORT, false)
        _aiReportName.value =
            sp.getString(K_AI_REPORT_NAME, "") ?: ""
        _deArrowBadge.value =
            sp.getBoolean(K_DEARROW_BADGE, false)
        _deArrowRandomFrame.value =
            sp.getBoolean(K_DEARROW_RANDOM_FRAME, true)
        _deArrowThumbnailsOnly.value =
            sp.getBoolean(K_DEARROW_THUMBNAILS_ONLY, false)
        _sponsorBlockSkipNotice.value =
            sp.getBoolean(K_SPONSOR_BLOCK_NOTICE, true)
        _sponsorCategoryActions.value =
            sp.getString(K_SPONSOR_CATEGORY_ACTIONS, null)
                ?.split(",")
                ?.mapNotNull { pair ->
                    val parts = pair.split("=", limit = 2)
                    if (parts.size == 2 &&
                        parts[0] in TubeSponsorBlock.categories &&
                        parts[1] in TubeSponsorBlock.actionsFor(
                            parts[0],
                        )
                    ) {
                        parts[0] to parts[1]
                    } else {
                        null
                    }
                }
                ?.toMap()
                ?: emptyMap()
        _sponsorCategoryColors.value =
            sp.getString(K_SPONSOR_CATEGORY_COLORS, null)
                ?.split(",")
                ?.mapNotNull { pair ->
                    val parts = pair.split("=", limit = 2)
                    val argb = parts.getOrNull(1)?.toIntOrNull()
                    if (parts.size == 2 &&
                        parts[0] in TubeSponsorBlock.categories &&
                        argb != null
                    ) {
                        parts[0] to argb
                    } else {
                        null
                    }
                }
                ?.toMap()
                ?: emptyMap()
        _sponsorSkipButtonStyle.value =
            sp.getString(K_SPONSOR_SKIP_BUTTON_STYLE, "full")
                ?.takeIf { it in TubeSponsorBlock.skipButtonStyles }
                ?: "full"
        _sponsorContribute.value =
            sp.getBoolean(K_SPONSOR_CONTRIBUTE, false)
        _sponsorUserId.value =
            sp.getString(K_SPONSOR_USER_ID, null)
                ?.takeIf { it.isNotBlank() }
        _musicNormalizeVolume.value =
            sp.getBoolean(K_MUSIC_NORMALIZE_VOLUME, true)
        _musicAudioOffload.value =
            sp.getBoolean(K_MUSIC_AUDIO_OFFLOAD, false)
        _animatedArtwork.value = sp.getBoolean(K_ANIMATED_ARTWORK, false)
        _artworkSource.value = sp.getString(K_ARTWORK_SOURCE, ARTWORK_SOURCE_APPLE)
            ?.takeIf { it in ARTWORK_SOURCE_OPTIONS } ?: ARTWORK_SOURCE_APPLE
        _artworkWifiOnly.value = sp.getBoolean(K_ARTWORK_WIFI_ONLY, true)
        _artworkQuality.value = sp.getString(K_ARTWORK_QUALITY, ARTWORK_QUALITY_AUTO)
            ?.takeIf { it in ARTWORK_QUALITY_OPTIONS } ?: ARTWORK_QUALITY_AUTO
        _notifyUploads.value = sp.getBoolean(K_NOTIFY_UPLOADS, true)
        _autoplayNext.value = sp.getBoolean(K_AUTOPLAY_NEXT, true)
        _sleepCloseApp.value = sp.getBoolean(K_SLEEP_CLOSE_APP, false)
        _showRelatedVideos.value = sp.getBoolean(K_SHOW_RELATED_VIDEOS, true)
        _showRelatedCollections.value = sp.getBoolean(K_SHOW_RELATED_COLLECTIONS, true)
        _relatedCardStyle.value = sp.getString(K_RELATED_CARD_STYLE, RELATED_CARD_FULL_WIDTH)
            ?.takeIf { it in RELATED_CARD_OPTIONS } ?: RELATED_CARD_FULL_WIDTH
        _playbackSpeed.value = sp.getFloat(K_PLAYBACK_SPEED, 1f)
            .takeIf { it in MIN_SPEED..MAX_SPEED } ?: 1f
        _customSpeedsEnabled.value =
            sp.getBoolean(K_CUSTOM_SPEEDS_ENABLED, false)
        _customSpeedPresets.value =
            sp.getString(K_CUSTOM_SPEED_PRESETS, "") ?: ""
        _speedSliderEnabled.value =
            sp.getBoolean(K_SPEED_SLIDER_ENABLED, false)
        _rememberPlaybackSpeed.value =
            sp.getBoolean(K_REMEMBER_PLAYBACK_SPEED, false)
        _musicAtNormalSpeed.value =
            sp.getBoolean(K_MUSIC_AT_NORMAL_SPEED, false)
        _speedPerChannel.value = sp.getBoolean(K_SPEED_PER_CHANNEL, false)
        _longPressPlaybackSpeed.value =
            sp.getFloat(K_LONG_PRESS_SPEED, 2f)
                .let { if (it <= 0f) 0f else it.coerceIn(0.1f, 4f) }
        _channelSpeeds.value = sp.getString(K_CHANNEL_SPEEDS, "") ?: ""
        _backgroundPlay.value = sp.getBoolean(K_BACKGROUND_PLAY, false)
        _pictureInPicture.value = sp.getBoolean(K_PICTURE_IN_PICTURE, true)
        _lockScreenPlayer.value = sp.getBoolean(K_LOCK_SCREEN_PLAYER, false)
        _navLabels.value = sp.getString(K_NAV_LABELS, NAV_LABELS_ALWAYS)
            ?.takeIf { it in NAV_LABEL_OPTIONS } ?: NAV_LABELS_ALWAYS
        _shortsContent.value = sp.getBoolean(K_SHORTS_CONTENT, true)
        _channelShortsTabWhenHidden.value =
            sp.getBoolean(K_CHANNEL_SHORTS_TAB_WHEN_HIDDEN, false)
        _searchShortsWhenHidden.value =
            sp.getBoolean(K_SEARCH_SHORTS_WHEN_HIDDEN, false)
        _subscriptionShowShorts.value =
            sp.getBoolean(K_SUBSCRIPTION_SHOW_SHORTS, true)
        _disableShortsPlayer.value =
            sp.getBoolean(K_DISABLE_SHORTS_PLAYER, false)
        _showShortsPlayerPrompt.value =
            sp.getBoolean(K_SHOW_SHORTS_PLAYER_PROMPT, true)
        _showShortsTab.value = sp.getBoolean(K_SHOW_SHORTS_TAB, true)
        _showMusicTab.value = sp.getBoolean(K_SHOW_MUSIC_TAB, true)
        _hideShortsInFeed.value = sp.getBoolean(K_HIDE_SHORTS_FEED, false)
        _hideLiveInFeed.value = sp.getBoolean(K_HIDE_LIVE_FEED, false)
        _hideWatchedInFeed.value = sp.getBoolean(K_HIDE_WATCHED_FEED, false)
        _removeWatchedFromWatchLater.value =
            sp.getBoolean(K_REMOVE_WATCHED_WATCH_LATER, false)
        _watchedThreshold.value = sp.getString(K_WATCHED_THRESHOLD, null)
            ?.takeIf { it in TubeWatchedLine.OPTIONS }
            ?: TubeWatchedLine.ALMOST_FINISHED
        _countImportedAsWatched.value =
            sp.getBoolean(K_COUNT_IMPORTED_WATCHED, false)
        _shortsUiMode.value = sp.getString(K_SHORTS_UI_MODE, null)
            ?.takeIf { it in SHORTS_UI_OPTIONS } ?: SHORTS_UI_DEFAULT
        _captionTextSize.value = sp.getString(K_CAPTION_TEXT_SIZE, CAPTION_SIZE_MEDIUM)
            ?.takeIf { it in CAPTION_SIZE_OPTIONS } ?: CAPTION_SIZE_MEDIUM
        _captionWeight.value = sp.getString(K_CAPTION_WEIGHT, CAPTION_WEIGHT_MEDIUM)
            ?.takeIf { it in CAPTION_WEIGHT_OPTIONS } ?: CAPTION_WEIGHT_MEDIUM
        _captionBackground.value = sp.getBoolean(K_CAPTION_BACKGROUND, true)
        _subtitleFontSize.value =
            sp.getFloat(K_SUB_FONT_SIZE, 14f).coerceIn(12f, 32f)
        _subtitleTextColor.value =
            sp.getLong(K_SUB_TEXT_COLOR, 0xFFFFFFFFL)
        _subtitleBackgroundColor.value =
            sp.getLong(K_SUB_BG_COLOR, 0xFF000000L)
        _subtitleBackgroundAlpha.value =
            sp.getFloat(K_SUB_BG_ALPHA, 0.65f).coerceIn(0f, 1f)
        _subtitleWindowColor.value =
            sp.getLong(K_SUB_WINDOW_COLOR, 0xFF000000L)
        _subtitleWindowAlpha.value =
            sp.getFloat(K_SUB_WINDOW_ALPHA, 0f).coerceIn(0f, 1f)
        _subtitleEdge.value = sp.getString(K_SUB_EDGE, null)
            ?.takeIf { it in SUBTITLE_EDGE_OPTIONS } ?: SUBTITLE_EDGE_NONE
        _subtitleEdgeColor.value =
            sp.getLong(K_SUB_EDGE_COLOR, 0xFF000000L)
        _subtitleBold.value = sp.getBoolean(K_SUB_BOLD, false)
        _subtitleBottomPadding.value =
            sp.getFloat(K_SUB_BOTTOM, 12f).coerceIn(0f, 300f)
        _subtitleFullscreenPadding.value =
            sp.getFloat(K_SUB_FULLSCREEN, 12f).coerceIn(0f, 300f)
        _subtitleVerticalPadding.value =
            sp.getFloat(K_SUB_VERTICAL, 12f).coerceIn(0f, 300f)
        _controlsAutoHide.value = sp.getString(K_CONTROLS_AUTO_HIDE, CONTROLS_HIDE_DEFAULT)
            ?.takeIf { it in CONTROLS_HIDE_OPTIONS } ?: CONTROLS_HIDE_DEFAULT
        _fullscreenLandscape.value = sp.getBoolean(K_FULLSCREEN_LANDSCAPE, true)
        _timedCommentsFollow.value = sp.getBoolean(K_TIMED_COMMENTS_FOLLOW, true)
        _ambientMode.value = sp.getBoolean(K_AMBIENT_MODE, false)
        _appLockEnabled.value = sp.getBoolean(K_APP_LOCK, false)
        _appLockDelayMinutes.value =
            sp.getInt(K_APP_LOCK_DELAY, 0).takeIf { it in APP_LOCK_DELAYS } ?: 0
        _appLockHideInRecents.value = sp.getBoolean(K_APP_LOCK_HIDE, false)
        _bedtimeEnabled.value = sp.getBoolean(K_BEDTIME, false)
        _bedtimeStartMinutes.value =
            sp.getInt(K_BEDTIME_START, 23 * 60).coerceIn(0, 1439)
        _wakeMinutes.value = sp.getInt(K_WAKE, 7 * 60).coerceIn(0, 1439)
        _breakReminderEnabled.value = sp.getBoolean(K_BREAK, false)
        _breakFrequencyMinutes.value =
            sp.getInt(K_BREAK_FREQ, 30).takeIf { it in BREAK_FREQUENCIES }
                ?: 30
        _dailyLimitEnabled.value = sp.getBoolean(K_DAILY_LIMIT, false)
        _dailyLimitMinutes.value =
            sp.getInt(K_DAILY_LIMIT_MIN, 120)
                .takeIf { it in 15..480 && it % 15 == 0 } ?: 120
        _dailyLimitCountMusic.value =
            sp.getBoolean(K_DAILY_LIMIT_MUSIC, false)
        _proxyConfig.value = TubeProxyConfig(
            enabled = sp.getBoolean(K_PROXY_ENABLED, false),
            type = if (sp.getString(K_PROXY_TYPE, "http") == "socks5") {
                TubeProxyType.SOCKS5
            } else {
                TubeProxyType.HTTP
            },
            host = sp.getString(K_PROXY_HOST, "") ?: "",
            port = sp.getInt(K_PROXY_PORT, 8080),
            username = sp.getString(K_PROXY_USERNAME, "") ?: "",
            password = TubeSecretBox.unseal(
                sp.getString(K_PROXY_PASSWORD, "") ?: "",
            ),
            bypassOnVpn = sp.getBoolean(K_PROXY_BYPASS_VPN, false),
        )
        TubeProxy.update(_proxyConfig.value)
        _streamClient.value =
            TubeStreamClient.fromKey(sp.getString(K_STREAM_CLIENT, null))
        _ambientGlow.value = sp.getBoolean(K_AMBIENT_GLOW, false)
        _groupedQualitySelector.value =
            sp.getBoolean(K_GROUPED_QUALITY_SELECTOR, false)
        _sidePanelWidth.value = sp.getString(K_SIDE_PANEL_WIDTH, SIDE_PANEL_DEFAULT)
            ?.takeIf { it in SIDE_PANEL_OPTIONS } ?: SIDE_PANEL_DEFAULT
        _lastDownloadSubtitleLanguage.value =
            sp.getString(K_LAST_DOWNLOAD_SUBTITLE, "") ?: ""
        _searchGridMode.value = sp.getBoolean(K_SEARCH_GRID_MODE, false)
        _feedColumns.value = sp.getString(K_FEED_COLUMNS, FEED_COLUMNS_AUTO)
            ?.takeIf { it in FEED_COLUMNS_OPTIONS } ?: FEED_COLUMNS_AUTO
        _homeViewMode.value = sp.getString(K_HOME_VIEW_MODE, HOME_VIEW_GRID)
            ?.takeIf { it in HOME_VIEW_OPTIONS } ?: HOME_VIEW_GRID
        _channelGridView.value = sp.getBoolean(K_CHANNEL_GRID_VIEW, false)
        _subsFullWidthView.value = sp.getBoolean(K_SUBS_FULL_WIDTH_VIEW, false)
        _categoriesListView.value = if (sp.contains(K_CATEGORIES_LIST_VIEW)) {
            sp.getBoolean(K_CATEGORIES_LIST_VIEW, false)
        } else {
            _homeViewMode.value == HOME_VIEW_LIST
        }
        _trendingRegion.value =
            tubeNormalizeRegion(sp.getString(K_TRENDING_REGION, "US")) ?: "US"
        _contentLanguage.value = tubeNormalizeContentLanguage(
            sp.getString(K_CONTENT_LANGUAGE, TUBE_CONTENT_LANGUAGE_FOLLOW_APP),
        ) ?: TUBE_CONTENT_LANGUAGE_FOLLOW_APP
        _originalTitles.value = sp.getBoolean(K_ORIGINAL_TITLES, false)
        _translateWithServer.value = sp.getBoolean(K_TRANSLATE_WITH_SERVER, false)
        _translationServerType.value = TubeTranslationServerType.fromKey(
            sp.getString(K_TRANSLATION_SERVER_TYPE, null),
        )
        _translationServerUrl.value =
            sp.getString(K_TRANSLATION_SERVER_URL, null)
                ?.let(::tubeNormalizeTranslationUrl)
        _translationApiKey.value = sp.getString(K_TRANSLATION_API_KEY, "") ?: ""
        _translationTarget.value = sp.getString(K_TRANSLATION_TARGET, "")
            ?.takeIf { tubeNormalizeContentLanguage(it) != null &&
                it != TUBE_CONTENT_LANGUAGE_FOLLOW_APP } ?: ""
        _searchAutoKeyboard.value = sp.getBoolean(K_SEARCH_AUTO_KEYBOARD, true)
        _refreshHomeOnReselect.value =
            sp.getBoolean(K_REFRESH_HOME_ON_RESELECT, true)
        _loadingAnimation.value =
            sp.getString(K_LOADING_ANIMATION, LOADING_ANIMATION_PULSE)
                ?.takeIf { it in LOADING_ANIMATION_OPTIONS }
                ?: LOADING_ANIMATION_PULSE
        _skeletonGradient.value = sp.getBoolean(K_SKELETON_GRADIENT, false)
        _miniSkipControls.value = sp.getBoolean(K_MINI_SKIP_CONTROLS, false)
        _miniNextPrevControls.value =
            sp.getBoolean(K_MINI_NEXT_PREV_CONTROLS, false)
        _overlayCaptionsButton.value =
            sp.getBoolean(K_OVERLAY_CAPTIONS_BUTTON, false)
        _shortsCaptionChoice.value =
            sp.getString(K_SHORTS_CAPTION_CHOICE, "") ?: ""
        _shortsPlaybackSpeed.value =
            sp.getFloat(K_SHORTS_PLAYBACK_SPEED, 1f)
                .takeIf { it in MIN_SPEED..MAX_SPEED } ?: 1f
        _overlayPipButton.value = sp.getBoolean(K_OVERLAY_PIP_BUTTON, true)
        _overlayLockButton.value = sp.getBoolean(K_OVERLAY_LOCK_BUTTON, true)
        _overlayCommentsButton.value =
            sp.getBoolean(K_OVERLAY_COMMENTS_BUTTON, true)
        _musicSleepTimerButton.value =
            sp.getBoolean(K_MUSIC_SLEEP_TIMER_BUTTON, false)
        _transcriptLanguage.value =
            sp.getString(K_TRANSCRIPT_LANGUAGE, "") ?: ""
        _preferredSubtitleLanguage.value =
            sp.getString(K_PREFERRED_SUBTITLE_LANGUAGE, "none")
                ?.takeIf { it.isNotBlank() } ?: "none"
        _miniBarButtons.value = parseMiniBarButtons(
            sp.getString(K_MINI_BAR_BUTTONS, null),
        )
        _miniCoverTap.value = sp.getString(K_MINI_COVER_TAP, null)
            ?.takeIf { it in MINI_COVER_TAP_OPTIONS }
            ?: MINI_COVER_TAP_OPEN
        _queueSwipeLeft.value =
            sp.getString(K_QUEUE_SWIPE_LEFT, null)
                ?.takeIf { it in QUEUE_SWIPE_OPTIONS }
                ?: QUEUE_SWIPE_PLAY_NEXT
        _queueSwipeRight.value =
            sp.getString(K_QUEUE_SWIPE_RIGHT, null)
                ?.takeIf { it in QUEUE_SWIPE_OPTIONS }
                ?: QUEUE_SWIPE_REMOVE
        _miniLongPress.value = sp.getString(K_MINI_LONG_PRESS, null)
            ?.takeIf { it in MINI_LONG_PRESS_OPTIONS }
            ?: MINI_LONG_PRESS_NOTHING
        _miniBarProgress.value = sp.getString(K_MINI_BAR_PROGRESS, null)
            ?.takeIf { it in MINI_PROGRESS_OPTIONS }
            ?: MINI_PROGRESS_NONE
        _libraryPreviews.value =
            sp.getBoolean(K_LIBRARY_PREVIEWS, true)
        _showHistoryShelf.value = sp.getBoolean(K_SHELF_HISTORY, true)
        _showPlaylistsShelf.value = sp.getBoolean(K_SHELF_PLAYLISTS, true)
        _showWatchLaterShelf.value = sp.getBoolean(K_SHELF_WATCH_LATER, true)
        _showLikedVideosShelf.value = sp.getBoolean(K_SHELF_LIKED_VIDEOS, true)
        _showLikedMusicShelf.value = sp.getBoolean(K_SHELF_LIKED_MUSIC, true)
        _showDownloadsShelf.value = sp.getBoolean(K_SHELF_DOWNLOADS, true)
        _showSavedShortsShelf.value = sp.getBoolean(K_SHELF_SAVED_SHORTS, true)
        _downloadsStorageCard.value =
            sp.getBoolean(K_DOWNLOADS_STORAGE_CARD, true)
        _downloadLocationTree.value = sp.getString(K_DOWNLOAD_LOCATION_TREE, "") ?: ""
        _downloadLocationName.value = sp.getString(K_DOWNLOAD_LOCATION_NAME, "") ?: ""
        _defaultDownloadQuality.value =
            sp.getString(K_DEFAULT_DOWNLOAD_QUALITY, DOWNLOAD_QUALITY_DEFAULT)
                ?.takeIf { it in DOWNLOAD_QUALITIES } ?: DOWNLOAD_QUALITY_DEFAULT
        _defaultDownloadCodec.value =
            sp.getString(K_DEFAULT_DOWNLOAD_CODEC, DOWNLOAD_CODEC_AUTO)
                ?.takeIf { it in DOWNLOAD_CODECS } ?: DOWNLOAD_CODEC_AUTO
        _lastDownloadCodec.value =
            sp.getString(K_LAST_DOWNLOAD_CODEC, "")
                ?.takeIf { it in LAST_DOWNLOAD_CODECS } ?: ""
        _musicDownloadQuality.value =
            sp.getString(K_MUSIC_DOWNLOAD_QUALITY, MUSIC_DOWNLOAD_HIGH)
                ?.takeIf { it in MUSIC_DOWNLOAD_QUALITIES } ?: MUSIC_DOWNLOAD_HIGH
        _deepFlowOn.value = sp.getBoolean(K_DEEP_FLOW_ON, false)
        _deepFlowActivatedAt.value = sp.getLong(K_DEEP_FLOW_ACTIVATED_AT, 0L)
        _deepFlowExpireHours.value = sp.getInt(K_DEEP_FLOW_EXPIRE_HOURS, 4)
            .takeIf { it in TubeDeepFlow.DURATIONS } ?: 4
        _deepFlowSaveHistory.value = sp.getBoolean(K_DEEP_FLOW_SAVE_HISTORY, false)
        _deepFlowScrobble.value = sp.getBoolean(K_DEEP_FLOW_SCROBBLE, false)
        _deepFlowOnSearch.value = sp.getBoolean(K_DEEP_FLOW_ON_SEARCH, false)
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

    fun setCrossfade(option: String) {
        if (option !in CROSSFADE_OPTIONS) return
        _crossfade.value = option
        if (::sp.isInitialized) sp.edit().putString(K_CROSSFADE, option).apply()
    }

    /**
     * The music tempo pick; a slider drag passes [persist] false and
     * saves once on release, as Flow's sheet does.
     */
    fun setMusicSpeed(speed: Float, persist: Boolean = true) {
        val held = speed.coerceIn(MIN_SPEED, MAX_SLIDER_SPEED)
        _musicSpeed.value = held
        if (persist && ::sp.isInitialized) {
            sp.edit().putFloat(K_MUSIC_SPEED, held).apply()
        }
    }

    /** The music pitch pick in semitones; drags save on release only. */
    fun setMusicPitch(semitones: Float, persist: Boolean = true) {
        val held = semitones.coerceIn(-12f, 12f)
        _musicPitchSemitones.value = held
        if (persist && ::sp.isInitialized) {
            sp.edit().putFloat(K_MUSIC_PITCH, held).apply()
        }
    }

    fun setVideoNormalizeVolume(on: Boolean) {
        _videoNormalizeVolume.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_VIDEO_NORMALIZE_VOLUME, on).apply()
        }
    }

    fun setStableVolume(on: Boolean) {
        _stableVolume.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_STABLE_VOLUME, on).apply()
        }
    }

    fun setSkipSilence(on: Boolean) {
        _skipSilence.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SKIP_SILENCE, on).apply()
        }
    }

    fun setPreferredAudioLanguage(language: String) {
        if (language != "original" &&
            language !in TUBE_CONTENT_LANGUAGE_TAGS
        ) {
            return
        }
        _preferredAudioLanguage.value = language
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_PREFERRED_AUDIO_LANGUAGE, language)
                .apply()
        }
    }

    fun setScrobbleNowPlaying(on: Boolean) {
        _scrobbleNowPlaying.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SCROBBLE_NOW_PLAYING, on).apply()
        }
    }

    fun setScrobbleSendLikes(on: Boolean) {
        _scrobbleSendLikes.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SCROBBLE_SEND_LIKES, on).apply()
        }
    }

    fun setListenBrainzToken(value: String) {
        _listenBrainzToken.value = value.trim()
        if (::sp.isInitialized) {
            sp.edit().putString(K_LISTENBRAINZ_TOKEN, value.trim())
                .apply()
        }
    }

    fun setLastFmKeys(apiKey: String, secret: String) {
        _lastFmApiKey.value = apiKey.trim()
        _lastFmSecret.value = secret.trim()
        _lastFmSession.value = ""
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_LASTFM_API_KEY, apiKey.trim())
                .putString(K_LASTFM_SECRET, secret.trim())
                .putString(K_LASTFM_SESSION, "")
                .apply()
        }
    }

    fun setLastFmSession(value: String) {
        _lastFmSession.value = value
        if (::sp.isInitialized) {
            sp.edit().putString(K_LASTFM_SESSION, value).apply()
        }
    }

    fun setLibreFmSession(value: String) {
        _libreFmSession.value = value
        if (::sp.isInitialized) {
            sp.edit().putString(K_LIBREFM_SESSION, value).apply()
        }
    }

    fun setScrobbleWebhook(value: String) {
        _scrobbleWebhook.value = value.trim()
        if (::sp.isInitialized) {
            sp.edit().putString(K_SCROBBLE_WEBHOOK, value.trim())
                .apply()
        }
    }

    fun setAiReportEnabled(on: Boolean) {
        _aiReportEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_AI_REPORT, on).apply()
        }
    }

    fun setAiReportName(value: String) {
        _aiReportName.value = value.trim()
        if (::sp.isInitialized) {
            sp.edit().putString(K_AI_REPORT_NAME, value.trim())
                .apply()
        }
    }

    fun setAiListBlock(on: Boolean) {
        _aiListBlock.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_AI_LIST_BLOCK, on).apply()
        }
    }

    fun setAiListWarn(on: Boolean) {
        _aiListWarn.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_AI_LIST_WARN, on).apply()
        }
    }

    fun setAiMusicBlock(on: Boolean) {
        _aiMusicBlock.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_AI_MUSIC_BLOCK, on).apply()
        }
    }

    fun setDislikesEnabled(on: Boolean) {
        _dislikesEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DISLIKES, on).apply()
        }
    }

    fun setDeArrowEnabled(on: Boolean) {
        _deArrowEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DEARROW, on).apply()
        }
    }

    fun setDeArrowBadge(on: Boolean) {
        _deArrowBadge.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DEARROW_BADGE, on).apply()
        }
    }

    fun setDeArrowRandomFrame(on: Boolean) {
        _deArrowRandomFrame.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DEARROW_RANDOM_FRAME, on).apply()
        }
    }

    fun setDeArrowThumbnailsOnly(on: Boolean) {
        _deArrowThumbnailsOnly.value = on
        if (::sp.isInitialized) {
            sp.edit()
                .putBoolean(K_DEARROW_THUMBNAILS_ONLY, on).apply()
        }
    }

    fun setSponsorBlockEnabled(on: Boolean) {
        _sponsorBlockEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SPONSOR_BLOCK, on).apply()
        }
    }

    fun setSponsorBlockSkipNotice(on: Boolean) {
        _sponsorBlockSkipNotice.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SPONSOR_BLOCK_NOTICE, on).apply()
        }
    }

    fun setSponsorCategoryAction(category: String, action: String) {
        if (category !in TubeSponsorBlock.categories ||
            action !in TubeSponsorBlock.actionsFor(category)
        ) {
            return
        }
        val next = _sponsorCategoryActions.value +
            (category to action)
        _sponsorCategoryActions.value = next
        if (::sp.isInitialized) {
            sp.edit().putString(
                K_SPONSOR_CATEGORY_ACTIONS,
                next.entries.joinToString(",") {
                    "${it.key}=${it.value}"
                },
            ).apply()
        }
    }

    /** A null colour goes back to the category's standing one. */
    fun setSponsorCategoryColor(category: String, argb: Int?) {
        if (category !in TubeSponsorBlock.categories) return
        val next = if (argb == null) {
            _sponsorCategoryColors.value - category
        } else {
            _sponsorCategoryColors.value + (category to argb)
        }
        _sponsorCategoryColors.value = next
        if (::sp.isInitialized) {
            sp.edit().putString(
                K_SPONSOR_CATEGORY_COLORS,
                next.entries.joinToString(",") {
                    "${it.key}=${it.value}"
                },
            ).apply()
        }
    }

    fun setSponsorSkipButtonStyle(style: String) {
        if (style !in TubeSponsorBlock.skipButtonStyles) return
        _sponsorSkipButtonStyle.value = style
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_SPONSOR_SKIP_BUTTON_STYLE, style)
                .apply()
        }
    }

    fun setSponsorContribute(on: Boolean) {
        _sponsorContribute.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SPONSOR_CONTRIBUTE, on).apply()
        }
    }

    /** A blank id generates one, as Flow's dialog does on Save. */
    fun setSponsorUserId(id: String) {
        val standing = id.trim().ifBlank { newSponsorUserId() }
        _sponsorUserId.value = standing
        if (::sp.isInitialized) {
            sp.edit().putString(K_SPONSOR_USER_ID, standing).apply()
        }
    }

    /** The standing user id, generating and keeping one if none
     * stands yet (Flow, on submitting). */
    fun sponsorUserIdOrCreate(): String {
        _sponsorUserId.value?.let { return it }
        val standing = newSponsorUserId()
        _sponsorUserId.value = standing
        if (::sp.isInitialized) {
            sp.edit().putString(K_SPONSOR_USER_ID, standing).apply()
        }
        return standing
    }

    private fun newSponsorUserId(): String =
        java.util.UUID.randomUUID().toString().replace("-", "")

    fun setMusicNormalizeVolume(on: Boolean) {
        _musicNormalizeVolume.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_MUSIC_NORMALIZE_VOLUME, on).apply()
        }
    }

    fun setMusicAudioOffload(on: Boolean) {
        _musicAudioOffload.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_MUSIC_AUDIO_OFFLOAD, on).apply()
        }
    }

    /** The crossfade pick in milliseconds; 0 when it is off. */
    fun crossfadeMs(): Long = when (crossfade) {
        CROSSFADE_3S -> 3_000L
        CROSSFADE_5S -> 5_000L
        CROSSFADE_8S -> 8_000L
        else -> 0L
    }

    /** Crossfade paused for this session only; the pick is untouched. */
    val crossfadePaused: Boolean get() = _crossfadePaused.value

    fun toggleCrossfadePause() {
        _crossfadePaused.value = !_crossfadePaused.value
    }

    /** The fade that will actually run: the pick, or 0 while paused. */
    fun crossfadeActiveMs(): Long =
        if (_crossfadePaused.value) 0L else crossfadeMs()

    fun setAnimatedArtwork(on: Boolean) {
        _animatedArtwork.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_ANIMATED_ARTWORK, on).apply()
    }

    fun setArtworkSource(option: String) {
        if (option !in ARTWORK_SOURCE_OPTIONS) return
        _artworkSource.value = option
        if (::sp.isInitialized) sp.edit().putString(K_ARTWORK_SOURCE, option).apply()
    }

    fun setArtworkWifiOnly(on: Boolean) {
        _artworkWifiOnly.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_ARTWORK_WIFI_ONLY, on).apply()
    }

    fun setArtworkQuality(option: String) {
        if (option !in ARTWORK_QUALITY_OPTIONS) return
        _artworkQuality.value = option
        if (::sp.isInitialized) sp.edit().putString(K_ARTWORK_QUALITY, option).apply()
    }

    fun setNotifyUploads(on: Boolean) {
        _notifyUploads.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_NOTIFY_UPLOADS, on).apply()
    }

    fun setAutoplayNext(on: Boolean) {
        _autoplayNext.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_AUTOPLAY_NEXT, on).apply()
    }

    fun setSleepCloseApp(on: Boolean) {
        _sleepCloseApp.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SLEEP_CLOSE_APP, on).apply()
        }
    }

    fun setShowRelatedVideos(on: Boolean) {
        _showRelatedVideos.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHOW_RELATED_VIDEOS, on).apply()
    }

    fun setShowRelatedCollections(on: Boolean) {
        _showRelatedCollections.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SHOW_RELATED_COLLECTIONS, on).apply()
        }
    }

    fun setRelatedCardStyle(option: String) {
        if (option !in RELATED_CARD_OPTIONS) return
        _relatedCardStyle.value = option
        if (::sp.isInitialized) sp.edit().putString(K_RELATED_CARD_STYLE, option).apply()
    }

    fun setTimedCommentsFollow(on: Boolean) {
        _timedCommentsFollow.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_TIMED_COMMENTS_FOLLOW, on).apply()
    }

    /**
     * The Network page's Save: the whole proxy lands at once (a
     * half-typed host never reroutes anything), the password sealed
     * at rest, and the live selector takes it over immediately.
     */
    fun setProxyConfig(config: TubeProxyConfig) {
        val saved = config.copy(
            host = config.host.trim(),
            username = config.username.trim(),
        )
        _proxyConfig.value = saved
        TubeProxy.update(saved)
        if (::sp.isInitialized) {
            sp.edit()
                .putBoolean(K_PROXY_ENABLED, saved.enabled)
                .putString(
                    K_PROXY_TYPE,
                    if (saved.type == TubeProxyType.SOCKS5) "socks5"
                    else "http",
                )
                .putString(K_PROXY_HOST, saved.host)
                .putInt(K_PROXY_PORT, saved.port)
                .putString(K_PROXY_USERNAME, saved.username)
                .putString(
                    K_PROXY_PASSWORD, TubeSecretBox.seal(saved.password),
                )
                .putBoolean(K_PROXY_BYPASS_VPN, saved.bypassOnVpn)
                .apply()
        }
    }

    /** The stream-client pick saves at once, apart from the proxy. */
    fun setStreamClient(client: TubeStreamClient) {
        _streamClient.value = client
        if (::sp.isInitialized) {
            sp.edit().putString(K_STREAM_CLIENT, client.key).apply()
        }
    }

    fun setAmbientMode(on: Boolean) {
        _ambientMode.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_AMBIENT_MODE, on).apply()
    }

    fun setAppLockEnabled(on: Boolean) {
        _appLockEnabled.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_APP_LOCK, on).apply()
    }

    fun setAppLockDelayMinutes(minutes: Int) {
        if (minutes !in APP_LOCK_DELAYS) return
        _appLockDelayMinutes.value = minutes
        if (::sp.isInitialized) sp.edit().putInt(K_APP_LOCK_DELAY, minutes).apply()
    }

    fun setAppLockHideInRecents(on: Boolean) {
        _appLockHideInRecents.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_APP_LOCK_HIDE, on).apply()
    }

    fun setBedtimeEnabled(on: Boolean) {
        _bedtimeEnabled.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_BEDTIME, on).apply()
    }

    fun setBedtimeStartMinutes(minutes: Int) {
        _bedtimeStartMinutes.value = minutes.coerceIn(0, 1439)
        if (::sp.isInitialized) {
            sp.edit().putInt(K_BEDTIME_START, _bedtimeStartMinutes.value).apply()
        }
    }

    fun setWakeMinutes(minutes: Int) {
        _wakeMinutes.value = minutes.coerceIn(0, 1439)
        if (::sp.isInitialized) {
            sp.edit().putInt(K_WAKE, _wakeMinutes.value).apply()
        }
    }

    fun setBreakReminderEnabled(on: Boolean) {
        _breakReminderEnabled.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_BREAK, on).apply()
    }

    fun setBreakFrequencyMinutes(minutes: Int) {
        if (minutes !in BREAK_FREQUENCIES) return
        _breakFrequencyMinutes.value = minutes
        if (::sp.isInitialized) sp.edit().putInt(K_BREAK_FREQ, minutes).apply()
    }

    fun setDailyLimitEnabled(on: Boolean) {
        _dailyLimitEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DAILY_LIMIT, on).apply()
        }
    }

    fun setDailyLimitMinutes(minutes: Int) {
        if (minutes !in 15..480 || minutes % 15 != 0) return
        _dailyLimitMinutes.value = minutes
        if (::sp.isInitialized) {
            sp.edit().putInt(K_DAILY_LIMIT_MIN, minutes).apply()
        }
    }

    fun setDailyLimitCountMusic(on: Boolean) {
        _dailyLimitCountMusic.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DAILY_LIMIT_MUSIC, on).apply()
        }
    }

    fun setAmbientGlow(on: Boolean) {
        _ambientGlow.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_AMBIENT_GLOW, on).apply()
    }

    fun setGroupedQualitySelector(on: Boolean) {
        _groupedQualitySelector.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_GROUPED_QUALITY_SELECTOR, on).apply()
        }
    }

    fun setSidePanelWidth(option: String) {
        if (option !in SIDE_PANEL_OPTIONS) return
        _sidePanelWidth.value = option
        if (::sp.isInitialized) {
            sp.edit().putString(K_SIDE_PANEL_WIDTH, option).apply()
        }
    }

    fun setSearchGridMode(on: Boolean) {
        _searchGridMode.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SEARCH_GRID_MODE, on).apply()
    }

    fun setFeedColumns(option: String) {
        if (option !in FEED_COLUMNS_OPTIONS) return
        _feedColumns.value = option
        if (::sp.isInitialized) sp.edit().putString(K_FEED_COLUMNS, option).apply()
    }

    fun setHomeViewMode(option: String) {
        if (option !in HOME_VIEW_OPTIONS) return
        _homeViewMode.value = option
        if (::sp.isInitialized) sp.edit().putString(K_HOME_VIEW_MODE, option).apply()
    }

    fun setChannelGridView(on: Boolean) {
        _channelGridView.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_CHANNEL_GRID_VIEW, on).apply()
    }

    fun setSubsFullWidthView(on: Boolean) {
        _subsFullWidthView.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SUBS_FULL_WIDTH_VIEW, on).apply()
        }
    }

    fun setCategoriesListView(on: Boolean) {
        _categoriesListView.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_CATEGORIES_LIST_VIEW, on).apply()
        }
    }

    fun setTrendingRegion(code: String) {
        val region = tubeNormalizeRegion(code) ?: return
        if (region != _trendingRegion.value) _contentEpoch.value++
        _trendingRegion.value = region
        if (::sp.isInitialized) {
            sp.edit().putString(K_TRENDING_REGION, region).apply()
        }
    }

    fun setContentLanguage(choice: String) {
        val language = tubeNormalizeContentLanguage(choice) ?: return
        if (tubeContentHl(language) != contentHl) _contentEpoch.value++
        _contentLanguage.value = language
        if (::sp.isInitialized) {
            sp.edit().putString(K_CONTENT_LANGUAGE, language).apply()
        }
    }

    fun setOriginalTitles(on: Boolean) {
        _originalTitles.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_ORIGINAL_TITLES, on).apply()
        }
    }

    fun setTranslateWithServer(on: Boolean) {
        _translateWithServer.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_TRANSLATE_WITH_SERVER, on).apply()
        }
    }

    /**
     * Saves the viewer's translation server and switches Translate to
     * it; an address text must not go to is refused and nothing saves.
     */
    fun saveTranslationServer(
        type: TubeTranslationServerType,
        url: String,
        apiKey: String,
    ): Boolean {
        val normalized = tubeNormalizeTranslationUrl(url) ?: return false
        _translationServerType.value = type
        _translationServerUrl.value = normalized
        _translationApiKey.value =
            if (type == TubeTranslationServerType.LIBRETRANSLATE) apiKey else ""
        _translateWithServer.value = true
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_TRANSLATION_SERVER_TYPE, type.key)
                .putString(K_TRANSLATION_SERVER_URL, normalized)
                .putString(K_TRANSLATION_API_KEY, _translationApiKey.value)
                .putBoolean(K_TRANSLATE_WITH_SERVER, true)
                .apply()
        }
        return true
    }

    /** Blank follows the content language (Flow's Translate to). */
    fun setTranslationTarget(tag: String) {
        val target = tag.trim().takeIf {
            tubeNormalizeContentLanguage(it) != null &&
                it != TUBE_CONTENT_LANGUAGE_FOLLOW_APP
        } ?: ""
        _translationTarget.value = target
        if (::sp.isInitialized) {
            sp.edit().putString(K_TRANSLATION_TARGET, target).apply()
        }
    }

    fun setSearchAutoKeyboard(on: Boolean) {
        _searchAutoKeyboard.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SEARCH_AUTO_KEYBOARD, on).apply()
    }

    fun setRefreshHomeOnReselect(on: Boolean) {
        _refreshHomeOnReselect.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_REFRESH_HOME_ON_RESELECT, on).apply()
        }
    }

    fun setLoadingAnimation(option: String) {
        if (option !in LOADING_ANIMATION_OPTIONS) return
        _loadingAnimation.value = option
        if (::sp.isInitialized) {
            sp.edit().putString(K_LOADING_ANIMATION, option).apply()
        }
    }

    fun setSkeletonGradient(on: Boolean) {
        _skeletonGradient.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SKELETON_GRADIENT, on).apply()
        }
    }

    fun setMiniSkipControls(on: Boolean) {
        _miniSkipControls.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_MINI_SKIP_CONTROLS, on).apply()
    }

    fun setMiniNextPrevControls(on: Boolean) {
        _miniNextPrevControls.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_MINI_NEXT_PREV_CONTROLS, on).apply()
        }
    }

    fun setShortsCaptionChoice(choice: String) {
        _shortsCaptionChoice.value = choice
        if (::sp.isInitialized) {
            sp.edit().putString(K_SHORTS_CAPTION_CHOICE, choice).apply()
        }
    }

    fun setShortsPlaybackSpeed(speed: Float) {
        if (speed !in MIN_SPEED..MAX_SPEED) return
        _shortsPlaybackSpeed.value = speed
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SHORTS_PLAYBACK_SPEED, speed).apply()
        }
    }

    /** Flow's speed words: "Normal" at 1, else "1.5\u00d7" as picked. */
    fun shortsSpeedLabel(speed: Float): String = speedLabel(speed)

    fun setOverlayCaptionsButton(on: Boolean) {
        _overlayCaptionsButton.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_OVERLAY_CAPTIONS_BUTTON, on).apply()
        }
    }

    fun setOverlayPipButton(on: Boolean) {
        _overlayPipButton.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_OVERLAY_PIP_BUTTON, on).apply()
    }

    fun setOverlayLockButton(on: Boolean) {
        _overlayLockButton.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_OVERLAY_LOCK_BUTTON, on).apply()
    }

    fun setOverlayCommentsButton(on: Boolean) {
        _overlayCommentsButton.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_OVERLAY_COMMENTS_BUTTON, on).apply()
        }
    }

    fun setMusicSleepTimerButton(on: Boolean) {
        _musicSleepTimerButton.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_MUSIC_SLEEP_TIMER_BUTTON, on).apply()
        }
    }

    fun setMiniBarButtons(buttons: List<String>) {
        val kept = buttons.filter { it in MINI_BAR_BUTTONS }
            .distinct().take(MAX_MINI_BAR_BUTTONS)
        _miniBarButtons.value = kept
        if (::sp.isInitialized) {
            sp.edit().putString(
                K_MINI_BAR_BUTTONS, kept.joinToString(","),
            ).apply()
        }
    }

    fun setQueueSwipeLeft(action: String) {
        if (action !in QUEUE_SWIPE_OPTIONS) return
        _queueSwipeLeft.value = action
        if (::sp.isInitialized) {
            sp.edit().putString(K_QUEUE_SWIPE_LEFT, action).apply()
        }
    }

    fun setQueueSwipeRight(action: String) {
        if (action !in QUEUE_SWIPE_OPTIONS) return
        _queueSwipeRight.value = action
        if (::sp.isInitialized) {
            sp.edit().putString(K_QUEUE_SWIPE_RIGHT, action).apply()
        }
    }

    fun setMiniCoverTap(tap: String) {
        if (tap !in MINI_COVER_TAP_OPTIONS) return
        _miniCoverTap.value = tap
        if (::sp.isInitialized) {
            sp.edit().putString(K_MINI_COVER_TAP, tap).apply()
        }
    }

    fun setMiniLongPress(press: String) {
        if (press !in MINI_LONG_PRESS_OPTIONS) return
        _miniLongPress.value = press
        if (::sp.isInitialized) {
            sp.edit().putString(K_MINI_LONG_PRESS, press).apply()
        }
    }

    fun setMiniBarProgress(progress: String) {
        if (progress !in MINI_PROGRESS_OPTIONS) return
        _miniBarProgress.value = progress
        if (::sp.isInitialized) {
            sp.edit().putString(K_MINI_BAR_PROGRESS, progress).apply()
        }
    }

    fun setPreferredSubtitleLanguage(language: String) {
        if (language.isBlank()) return
        _preferredSubtitleLanguage.value = language
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_PREFERRED_SUBTITLE_LANGUAGE, language)
                .apply()
        }
    }

    fun setTranscriptLanguage(language: String) {
        val base = language.substringBefore('-').lowercase()
        if (base.isBlank()) return
        _transcriptLanguage.value = base
        if (::sp.isInitialized) {
            sp.edit().putString(K_TRANSCRIPT_LANGUAGE, base).apply()
        }
    }

    fun setLibraryPreviews(on: Boolean) {
        _libraryPreviews.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_LIBRARY_PREVIEWS, on).apply()
        }
    }

    fun setShowHistoryShelf(on: Boolean) {
        _showHistoryShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_HISTORY, on).apply()
    }

    fun setShowPlaylistsShelf(on: Boolean) {
        _showPlaylistsShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_PLAYLISTS, on).apply()
    }

    fun setShowWatchLaterShelf(on: Boolean) {
        _showWatchLaterShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_WATCH_LATER, on).apply()
    }

    fun setShowLikedVideosShelf(on: Boolean) {
        _showLikedVideosShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_LIKED_VIDEOS, on).apply()
    }

    fun setShowLikedMusicShelf(on: Boolean) {
        _showLikedMusicShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_LIKED_MUSIC, on).apply()
    }

    fun setShowDownloadsShelf(on: Boolean) {
        _showDownloadsShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_DOWNLOADS, on).apply()
    }

    fun setShowSavedShortsShelf(on: Boolean) {
        _showSavedShortsShelf.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHELF_SAVED_SHORTS, on).apply()
    }

    fun setDownloadsStorageCard(on: Boolean) {
        _downloadsStorageCard.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DOWNLOADS_STORAGE_CARD, on).apply()
        }
    }

    /** The download folder pick; both blank returns to the app's own folder. */
    fun setDownloadLocation(tree: String, name: String) {
        _downloadLocationTree.value = tree
        _downloadLocationName.value = name
        if (::sp.isInitialized) {
            sp.edit()
                .putString(K_DOWNLOAD_LOCATION_TREE, tree)
                .putString(K_DOWNLOAD_LOCATION_NAME, name)
                .apply()
        }
    }

    fun setDefaultDownloadQuality(quality: String) {
        if (quality !in DOWNLOAD_QUALITIES) return
        _defaultDownloadQuality.value = quality
        if (::sp.isInitialized) {
            sp.edit().putString(K_DEFAULT_DOWNLOAD_QUALITY, quality).apply()
        }
    }

    fun setDefaultDownloadCodec(codec: String) {
        if (codec !in DOWNLOAD_CODECS) return
        _defaultDownloadCodec.value = codec
        if (::sp.isInitialized) {
            sp.edit().putString(K_DEFAULT_DOWNLOAD_CODEC, codec).apply()
        }
    }

    /** A started video download stamps its codec for Auto to reuse. */
    fun setLastDownloadCodec(codec: String) {
        if (codec !in LAST_DOWNLOAD_CODECS) return
        _lastDownloadCodec.value = codec
        if (::sp.isInitialized) {
            sp.edit().putString(K_LAST_DOWNLOAD_CODEC, codec).apply()
        }
    }

    fun setMusicDownloadQuality(quality: String) {
        if (quality !in MUSIC_DOWNLOAD_QUALITIES) return
        _musicDownloadQuality.value = quality
        if (::sp.isInitialized) {
            sp.edit().putString(K_MUSIC_DOWNLOAD_QUALITY, quality).apply()
        }
    }

    /**
     * The audio a song download takes, Flow's rule: High the best,
     * Medium nearest 128 kbps, Low the lightest.
     */
    fun downloadAudioStream(pb: TubePlayback): TubeStream? {
        val pool = pb.preferredAudioPool(false, preferredAudioLanguage)
        return when (musicDownloadQuality) {
            MUSIC_DOWNLOAD_MEDIUM -> pool.minByOrNull {
                kotlin.math.abs(it.bitrate - 128_000)
            }
            MUSIC_DOWNLOAD_LOW -> pool.minByOrNull { it.bitrate }
            else -> pool.maxByOrNull { it.bitrate }
        }
    }

    /** Deep Flow on stamps the start its timer counts from; off clears it. */
    fun setDeepFlow(on: Boolean) {
        _deepFlowOn.value = on
        _deepFlowActivatedAt.value = if (on) System.currentTimeMillis() else 0L
        if (::sp.isInitialized) {
            sp.edit()
                .putBoolean(K_DEEP_FLOW_ON, on)
                .putLong(K_DEEP_FLOW_ACTIVATED_AT, _deepFlowActivatedAt.value)
                .apply()
        }
    }

    fun setDeepFlowExpireHours(hours: Int) {
        if (hours !in TubeDeepFlow.DURATIONS) return
        _deepFlowExpireHours.value = hours
        if (::sp.isInitialized) sp.edit().putInt(K_DEEP_FLOW_EXPIRE_HOURS, hours).apply()
    }

    fun setDeepFlowSaveHistory(on: Boolean) {
        _deepFlowSaveHistory.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_DEEP_FLOW_SAVE_HISTORY, on).apply()
    }

    fun setDeepFlowScrobble(on: Boolean) {
        _deepFlowScrobble.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_DEEP_FLOW_SCROBBLE, on).apply()
    }

    fun setDeepFlowOnSearch(on: Boolean) {
        _deepFlowOnSearch.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_DEEP_FLOW_ON_SEARCH, on).apply()
    }

    fun setLastDownloadSubtitleLanguage(language: String) {
        _lastDownloadSubtitleLanguage.value = language
        if (::sp.isInitialized) {
            sp.edit().putString(K_LAST_DOWNLOAD_SUBTITLE, language).apply()
        }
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

    fun setShortsContent(on: Boolean) {
        _shortsContent.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SHORTS_CONTENT, on).apply()
    }

    fun setChannelShortsTabWhenHidden(on: Boolean) {
        _channelShortsTabWhenHidden.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_CHANNEL_SHORTS_TAB_WHEN_HIDDEN, on).apply()
        }
    }

    fun setSearchShortsWhenHidden(on: Boolean) {
        _searchShortsWhenHidden.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SEARCH_SHORTS_WHEN_HIDDEN, on).apply()
        }
    }

    fun setSubscriptionShowShorts(on: Boolean) {
        _subscriptionShowShorts.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SUBSCRIPTION_SHOW_SHORTS, on).apply()
        }
    }

    fun setDisableShortsPlayer(on: Boolean) {
        _disableShortsPlayer.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_DISABLE_SHORTS_PLAYER, on).apply()
        }
    }

    fun setShowShortsPlayerPrompt(on: Boolean) {
        _showShortsPlayerPrompt.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SHOW_SHORTS_PLAYER_PROMPT, on).apply()
        }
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

    fun setRemoveWatchedFromWatchLater(on: Boolean) {
        _removeWatchedFromWatchLater.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_REMOVE_WATCHED_WATCH_LATER, on).apply()
        }
    }

    fun setWatchedThreshold(option: String) {
        if (option !in TubeWatchedLine.OPTIONS) return
        _watchedThreshold.value = option
        if (::sp.isInitialized) sp.edit().putString(K_WATCHED_THRESHOLD, option).apply()
    }

    fun setShortsUiMode(option: String) {
        if (option !in SHORTS_UI_OPTIONS) return
        _shortsUiMode.value = option
        if (::sp.isInitialized) sp.edit().putString(K_SHORTS_UI_MODE, option).apply()
    }

    fun setCountImportedAsWatched(on: Boolean) {
        _countImportedAsWatched.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_COUNT_IMPORTED_WATCHED, on).apply()
        }
    }

    fun setCaptionTextSize(option: String) {
        if (option !in CAPTION_SIZE_OPTIONS) return
        _captionTextSize.value = option
        if (::sp.isInitialized) sp.edit().putString(K_CAPTION_TEXT_SIZE, option).apply()
    }

    fun setCaptionWeight(option: String) {
        if (option !in CAPTION_WEIGHT_OPTIONS) return
        _captionWeight.value = option
        if (::sp.isInitialized) sp.edit().putString(K_CAPTION_WEIGHT, option).apply()
    }

    fun setCaptionBackground(on: Boolean) {
        _captionBackground.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_CAPTION_BACKGROUND, on).apply()
    }

    fun setSubtitleFontSize(value: Float) {
        _subtitleFontSize.value = value.coerceIn(12f, 32f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_FONT_SIZE, _subtitleFontSize.value).apply()
        }
    }

    fun setSubtitleTextColor(argb: Long) {
        _subtitleTextColor.value = argb
        if (::sp.isInitialized) sp.edit().putLong(K_SUB_TEXT_COLOR, argb).apply()
    }

    fun setSubtitleBackgroundColor(argb: Long) {
        _subtitleBackgroundColor.value = argb
        if (::sp.isInitialized) sp.edit().putLong(K_SUB_BG_COLOR, argb).apply()
    }

    fun setSubtitleBackgroundAlpha(value: Float) {
        _subtitleBackgroundAlpha.value = value.coerceIn(0f, 1f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_BG_ALPHA, _subtitleBackgroundAlpha.value)
                .apply()
        }
    }

    fun setSubtitleWindowColor(argb: Long) {
        _subtitleWindowColor.value = argb
        if (::sp.isInitialized) {
            sp.edit().putLong(K_SUB_WINDOW_COLOR, argb).apply()
        }
    }

    fun setSubtitleWindowAlpha(value: Float) {
        _subtitleWindowAlpha.value = value.coerceIn(0f, 1f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_WINDOW_ALPHA, _subtitleWindowAlpha.value)
                .apply()
        }
    }

    fun setSubtitleEdge(option: String) {
        if (option !in SUBTITLE_EDGE_OPTIONS) return
        _subtitleEdge.value = option
        if (::sp.isInitialized) sp.edit().putString(K_SUB_EDGE, option).apply()
    }

    fun setSubtitleEdgeColor(argb: Long) {
        _subtitleEdgeColor.value = argb
        if (::sp.isInitialized) {
            sp.edit().putLong(K_SUB_EDGE_COLOR, argb).apply()
        }
    }

    fun setSubtitleBold(on: Boolean) {
        _subtitleBold.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_SUB_BOLD, on).apply()
    }

    fun setSubtitleBottomPadding(value: Float) {
        _subtitleBottomPadding.value = value.coerceIn(0f, 300f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_BOTTOM, _subtitleBottomPadding.value)
                .apply()
        }
    }

    fun setSubtitleFullscreenPadding(value: Float) {
        _subtitleFullscreenPadding.value = value.coerceIn(0f, 300f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_FULLSCREEN, _subtitleFullscreenPadding.value)
                .apply()
        }
    }

    fun setSubtitleVerticalPadding(value: Float) {
        _subtitleVerticalPadding.value = value.coerceIn(0f, 300f)
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_SUB_VERTICAL, _subtitleVerticalPadding.value)
                .apply()
        }
    }

    /** Flow's Reset to Default, back to the standing caption look. */
    fun resetSubtitleStyle() {
        setSubtitleFontSize(14f)
        setSubtitleTextColor(0xFFFFFFFFL)
        setSubtitleBackgroundColor(0xFF000000L)
        setSubtitleBackgroundAlpha(0.65f)
        setSubtitleWindowColor(0xFF000000L)
        setSubtitleWindowAlpha(0f)
        setSubtitleEdge(SUBTITLE_EDGE_NONE)
        setSubtitleEdgeColor(0xFF000000L)
        setSubtitleBold(false)
        setSubtitleBottomPadding(12f)
        setSubtitleFullscreenPadding(12f)
        setSubtitleVerticalPadding(12f)
    }

    fun setControlsAutoHide(option: String) {
        if (option !in CONTROLS_HIDE_OPTIONS) return
        _controlsAutoHide.value = option
        if (::sp.isInitialized) sp.edit().putString(K_CONTROLS_AUTO_HIDE, option).apply()
    }

    fun setFullscreenLandscape(on: Boolean) {
        _fullscreenLandscape.value = on
        if (::sp.isInitialized) sp.edit().putBoolean(K_FULLSCREEN_LANDSCAPE, on).apply()
    }

    /** The caption size pick as a scale on the watch page's standing sizes. */
    fun captionFontScale(): Float = when (captionTextSize) {
        CAPTION_SIZE_SMALL -> 0.85f
        CAPTION_SIZE_LARGE -> 1.2f
        CAPTION_SIZE_EXTRA_LARGE -> 1.45f
        else -> 1f
    }

    /** The auto-hide pick in milliseconds, or null when controls never fade. */
    fun controlsAutoHideMs(): Long? = when (controlsAutoHide) {
        CONTROLS_HIDE_2S -> 2_000L
        CONTROLS_HIDE_5S -> 5_000L
        CONTROLS_HIDE_NEVER -> null
        else -> 3_200L
    }

    fun setPlaybackSpeed(speed: Float) {
        if (speed !in MIN_SPEED..MAX_SPEED) return
        _playbackSpeed.value = speed
        if (::sp.isInitialized) sp.edit().putFloat(K_PLAYBACK_SPEED, speed).apply()
    }

    fun setCustomSpeedsEnabled(on: Boolean) {
        _customSpeedsEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_CUSTOM_SPEEDS_ENABLED, on).apply()
        }
    }

    fun setSpeedSliderEnabled(on: Boolean) {
        _speedSliderEnabled.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SPEED_SLIDER_ENABLED, on).apply()
        }
    }

    fun setRememberPlaybackSpeed(on: Boolean) {
        _rememberPlaybackSpeed.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_REMEMBER_PLAYBACK_SPEED, on).apply()
        }
    }

    fun setMusicAtNormalSpeed(on: Boolean) {
        _musicAtNormalSpeed.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_MUSIC_AT_NORMAL_SPEED, on).apply()
        }
    }

    fun setSpeedPerChannel(on: Boolean) {
        _speedPerChannel.value = on
        if (::sp.isInitialized) {
            sp.edit().putBoolean(K_SPEED_PER_CHANNEL, on).apply()
        }
    }

    fun setLongPressPlaybackSpeed(speed: Float) {
        val kept = if (speed <= 0f) 0f else speed.coerceIn(0.1f, 4f)
        _longPressPlaybackSpeed.value = kept
        if (::sp.isInitialized) {
            sp.edit().putFloat(K_LONG_PRESS_SPEED, kept).apply()
        }
    }

    /** The speed saved for one channel, or null when none stands. */
    fun channelPlaybackSpeed(channelId: String?): Float? {
        if (channelId.isNullOrBlank()) return null
        return _channelSpeeds.value.split("\n")
            .firstOrNull { it.startsWith(channelId + "=") }
            ?.substringAfter("=")?.toFloatOrNull()
            ?.takeIf { it in MIN_SPEED..MAX_SPEED }
    }

    /**
     * A speed the viewer picked on the player, kept everywhere the
     * switches ask (Flow's rule): this sitting always, the remembered
     * speed only while Remember is on, the channel's own only while
     * per-channel is on.
     */
    fun saveChosenSpeed(speed: Float, channelId: String?) {
        if (speed !in MIN_SPEED..MAX_SPEED) return
        sessionSpeed = speed
        if (_rememberPlaybackSpeed.value) setPlaybackSpeed(speed)
        if (_speedPerChannel.value && !channelId.isNullOrBlank()) {
            val others = _channelSpeeds.value.split("\n")
                .filter { it.isNotBlank() && !it.startsWith(channelId + "=") }
            val raw = (others + channelId + "=" + speed).joinToString("\n")
            _channelSpeeds.value = raw
            if (::sp.isInitialized) {
                sp.edit().putString(K_CHANNEL_SPEEDS, raw).apply()
            }
        }
    }

    /**
     * The speed a video opens at (Flow's order): the channel's own
     * speed first, then music at Normal, then the remembered speed,
     * else whatever this sitting last played at.
     */
    fun openingSpeed(channelId: String?, category: String?): Float {
        if (_speedPerChannel.value) {
            channelPlaybackSpeed(channelId)?.let { return it }
        }
        if (_musicAtNormalSpeed.value &&
            category.equals("Music", ignoreCase = true)
        ) {
            return 1f
        }
        if (_rememberPlaybackSpeed.value) return _playbackSpeed.value
        return sessionSpeed
    }

    /** Flow's long-press words: Disabled at 0, else the speed label. */
    fun longPressSpeedLabel(speed: Float): String =
        if (speed <= 0f) "Disabled" else speedLabel(speed)

    /** The saved presets, slowest first, each once, usable ones only. */
    fun customSpeedPresetList(): List<Float> = _customSpeedPresets.value
        .split(",")
        .mapNotNull { it.trim().toFloatOrNull() }
        .filter { it in MIN_SPEED..MAX_SPEED }
        .distinct()
        .sorted()

    fun addCustomSpeedPreset(speed: Float) {
        if (speed !in MIN_SPEED..MAX_SPEED) return
        saveCustomSpeedPresets(customSpeedPresetList() + speed)
    }

    fun removeCustomSpeedPreset(speed: Float) {
        saveCustomSpeedPresets(customSpeedPresetList() - speed)
    }

    private fun saveCustomSpeedPresets(presets: List<Float>) {
        val raw = presets.distinct().sorted().joinToString(",")
        _customSpeedPresets.value = raw
        if (::sp.isInitialized) {
            sp.edit().putString(K_CUSTOM_SPEED_PRESETS, raw).apply()
        }
    }

    /** A typed preset, either decimal mark, or null when unusable. */
    fun parseSpeedInput(input: String): Float? = input
        .trim()
        .replace(',', '.')
        .toFloatOrNull()
        ?.takeIf { it in MIN_SPEED..MAX_SPEED }

    /**
     * The speeds every picker offers (Flow's rule): the viewer's own
     * presets while that switch is on and some are saved, else the
     * standing list slowest first.
     */
    fun speedOptions(): List<Float> {
        if (!_customSpeedsEnabled.value) return SPEEDS
        return customSpeedPresetList().ifEmpty { SPEEDS }
    }

    /**
     * The quick chips under the speed slider (Flow's rule): own
     * presets the slider can reach while that switch is on, else the
     * standing six around Normal.
     */
    fun sliderSpeedPresets(): List<Float> =
        if (_customSpeedsEnabled.value) {
            speedOptions().filter { it <= MAX_SLIDER_SPEED }
        } else {
            SLIDER_PRESETS
        }

    /** Flow's speed words: "Normal" at 1, else "1.5\u00d7" as picked. */
    fun speedLabel(speed: Float): String =
        if (speed == 1f) {
            "Normal"
        } else {
            (if (speed == speed.toInt().toFloat()) speed.toInt().toString()
            else speed.toString().trimEnd('0').trimEnd('.')) + "\u00d7"
        }

    /**
     * The stream a watch page opens with for this answer: the first video
     * stream at the preferred height, or null — "Auto" — when the viewer
     * asked for Auto or the answer carries no stream at that height (the
     * watch page then opens the best it has, as it always did).
     */
    fun preferredStream(pb: TubePlayback): TubeStream? {
        if (preferredQuality == QUALITY_AUTO) return null
        // The SDR form of the height first: HDR is a manual pick,
        // never the opening picture (Flow's Auto rule).
        return pb.videoStreams
            .sortedBy { it.isHdr }
            .firstOrNull { it.qualityLabel == preferredQuality }
    }

    /**
     * The audio stream the mini player opens, in the preferred
     * language (else the original): the best, or the lightest
     * when saving data.
     */
    fun preferredAudio(pb: TubePlayback): TubeStream? {
        val pool = pb.preferredAudioPool(false, preferredAudioLanguage)
        return if (musicAudio == AUDIO_DATA_SAVER) {
            pool.minByOrNull { it.bitrate }
        } else {
            pool.maxByOrNull { it.bitrate }
        }
    }

    const val QUALITY_AUTO = "Auto"
    val QUALITIES: List<String> = listOf(QUALITY_AUTO, "1080p", "720p", "480p", "360p")

    const val DOWNLOAD_QUALITY_DEFAULT = "720p"
    val DOWNLOAD_QUALITIES: List<String> = listOf(
        "2160p", "1440p", "1080p", "720p", "480p", "360p", "240p", "144p",
    )

    const val DOWNLOAD_CODEC_AUTO = "Auto"
    val DOWNLOAD_CODECS: List<String> =
        listOf(DOWNLOAD_CODEC_AUTO, "H.264", "VP9", "AV1")

    /** Codec labels as the sheet prints them, for the last-choice stamp. */
    val LAST_DOWNLOAD_CODECS: List<String> = listOf("H264", "VP9", "AV1")

    const val MUSIC_DOWNLOAD_HIGH = "High"
    const val MUSIC_DOWNLOAD_MEDIUM = "Medium"
    const val MUSIC_DOWNLOAD_LOW = "Low"
    val MUSIC_DOWNLOAD_QUALITIES: List<String> =
        listOf(MUSIC_DOWNLOAD_HIGH, MUSIC_DOWNLOAD_MEDIUM, MUSIC_DOWNLOAD_LOW)

    const val AUDIO_BEST = "Best"
    const val AUDIO_DATA_SAVER = "Data saver"
    val AUDIO_OPTIONS: List<String> = listOf(AUDIO_BEST, AUDIO_DATA_SAVER)

    const val CROSSFADE_OFF = "Off"
    const val CROSSFADE_3S = "3 seconds"
    const val CROSSFADE_5S = "5 seconds"
    const val CROSSFADE_8S = "8 seconds"
    val CROSSFADE_OPTIONS: List<String> =
        listOf(CROSSFADE_OFF, CROSSFADE_3S, CROSSFADE_5S, CROSSFADE_8S)

    const val ARTWORK_SOURCE_APPLE = "Apple Music"
    const val ARTWORK_SOURCE_CANVAS = "Spotify Canvas"
    const val ARTWORK_SOURCE_BOTH = "Both"
    val ARTWORK_SOURCE_OPTIONS: List<String> =
        listOf(ARTWORK_SOURCE_APPLE, ARTWORK_SOURCE_CANVAS, ARTWORK_SOURCE_BOTH)

    const val ARTWORK_QUALITY_AUTO = "Auto"
    const val ARTWORK_QUALITY_LOW = "Low"
    const val ARTWORK_QUALITY_MEDIUM = "Medium"
    const val ARTWORK_QUALITY_HIGH = "High"
    val ARTWORK_QUALITY_OPTIONS: List<String> = listOf(
        ARTWORK_QUALITY_AUTO, ARTWORK_QUALITY_LOW,
        ARTWORK_QUALITY_MEDIUM, ARTWORK_QUALITY_HIGH,
    )

    private const val PREF = "mh_tube_settings"
    private const val K_QUALITY = "preferred_quality"
    private const val K_LOOP_SHORTS = "loop_shorts"
    private const val K_SAVE_HISTORY = "save_history"
    private const val K_MUSIC_AUDIO = "music_audio"
    private const val K_CROSSFADE = "crossfade"
    private const val K_MUSIC_SPEED = "music_speed"
    private const val K_MUSIC_PITCH = "music_pitch_semitones"
    private const val K_VIDEO_NORMALIZE_VOLUME = "video_normalize_volume"
    private const val K_STABLE_VOLUME = "stable_volume"
    private const val K_SKIP_SILENCE = "skip_silence"
    private const val K_PREFERRED_AUDIO_LANGUAGE =
        "preferred_audio_language"
    private const val K_SPONSOR_BLOCK = "sponsor_block_enabled"
    private const val K_DEARROW = "dearrow_enabled"
    private const val K_DISLIKES = "rytd_enabled"
    private const val K_AI_LIST_BLOCK = "ai_list_block"
    private const val K_AI_LIST_WARN = "ai_list_warn"
    private const val K_AI_MUSIC_BLOCK = "ai_music_block"
    private const val K_SCROBBLE_NOW_PLAYING = "scrobble_now_playing"
    private const val K_SCROBBLE_SEND_LIKES = "scrobble_send_likes"
    private const val K_LISTENBRAINZ_TOKEN = "listenbrainz_token"
    private const val K_LASTFM_API_KEY = "lastfm_api_key"
    private const val K_LASTFM_SECRET = "lastfm_secret"
    private const val K_LASTFM_SESSION = "lastfm_session"
    private const val K_LIBREFM_SESSION = "librefm_session"
    private const val K_SCROBBLE_WEBHOOK = "scrobble_webhook"
    private const val K_AI_REPORT = "ai_report_enabled"
    private const val K_AI_REPORT_NAME = "ai_report_name"
    private const val K_DEARROW_BADGE = "dearrow_badge"
    private const val K_DEARROW_RANDOM_FRAME = "dearrow_random_frame"
    private const val K_DEARROW_THUMBNAILS_ONLY =
        "dearrow_thumbnails_only"
    private const val K_SPONSOR_BLOCK_NOTICE =
        "sb_skip_notice_enabled"
    private const val K_SPONSOR_CATEGORY_ACTIONS =
        "sb_category_actions"
    private const val K_SPONSOR_CATEGORY_COLORS =
        "sb_category_colors"
    private const val K_SPONSOR_SKIP_BUTTON_STYLE =
        "sb_skip_button_style"
    private const val K_SPONSOR_CONTRIBUTE = "sb_submit_enabled"
    private const val K_SPONSOR_USER_ID = "sb_user_id"
    private const val K_MUSIC_NORMALIZE_VOLUME = "music_normalize_volume"
    private const val K_MUSIC_AUDIO_OFFLOAD = "music_audio_offload"
    private const val K_ANIMATED_ARTWORK = "animated_artwork"
    private const val K_ARTWORK_SOURCE = "artwork_source"
    private const val K_ARTWORK_WIFI_ONLY = "artwork_wifi_only"
    private const val K_ARTWORK_QUALITY = "artwork_quality"
    private const val K_NOTIFY_UPLOADS = "notify_uploads"
    private const val K_AUTOPLAY_NEXT = "autoplay_next"
    private const val K_SLEEP_CLOSE_APP = "sleep_close_app"
    private const val K_SHOW_RELATED_VIDEOS = "show_related_videos"
    private const val K_SHOW_RELATED_COLLECTIONS = "show_related_collections"
    private const val K_RELATED_CARD_STYLE = "related_card_style"
    private const val K_TIMED_COMMENTS_FOLLOW = "timed_comments_follow"
    private const val K_AMBIENT_MODE = "ambient_mode"
    private const val K_APP_LOCK = "app_lock_enabled"
    private const val K_APP_LOCK_DELAY = "app_lock_delay_minutes"
    private const val K_APP_LOCK_HIDE = "app_lock_hide_in_recents"
    private const val K_BEDTIME = "wellbeing_bedtime_enabled"
    private const val K_BEDTIME_START = "wellbeing_bedtime_start"
    private const val K_WAKE = "wellbeing_wake"
    private const val K_BREAK = "wellbeing_break_enabled"
    private const val K_BREAK_FREQ = "wellbeing_break_frequency"
    private const val K_DAILY_LIMIT = "wellbeing_daily_limit_enabled"
    private const val K_DAILY_LIMIT_MIN = "wellbeing_daily_limit_minutes"
    private const val K_DAILY_LIMIT_MUSIC = "wellbeing_daily_limit_music"
    private const val K_PROXY_ENABLED = "network_proxy_enabled"
    private const val K_PROXY_TYPE = "network_proxy_type"
    private const val K_PROXY_HOST = "network_proxy_host"
    private const val K_PROXY_PORT = "network_proxy_port"
    private const val K_PROXY_USERNAME = "network_proxy_username"
    private const val K_PROXY_PASSWORD = "network_proxy_password_sealed"
    private const val K_PROXY_BYPASS_VPN = "network_proxy_bypass_vpn"
    private const val K_STREAM_CLIENT = "network_stream_client"

    /** Flow's Lock after choices, in minutes; 0 is Immediately. */
    val APP_LOCK_DELAYS: List<Int> = listOf(0, 1, 5, 15)

    /** Flow's break-reminder frequencies, in minutes. */
    val BREAK_FREQUENCIES: List<Int> =
        listOf(5, 10, 15, 20, 30, 45, 60, 90, 120)
    private const val K_AMBIENT_GLOW = "ambient_glow"
    private const val K_GROUPED_QUALITY_SELECTOR = "grouped_quality_selector"
    private const val K_SIDE_PANEL_WIDTH = "fullscreen_side_panel_width"

    const val SIDE_PANEL_NARROW = "Narrow"
    const val SIDE_PANEL_SMALL = "Small"
    const val SIDE_PANEL_DEFAULT = "Default"
    const val SIDE_PANEL_WIDE = "Wide"
    val SIDE_PANEL_OPTIONS: List<String> = listOf(
        SIDE_PANEL_NARROW, SIDE_PANEL_SMALL,
        SIDE_PANEL_DEFAULT, SIDE_PANEL_WIDE,
    )
    private const val K_CUSTOM_SPEEDS_ENABLED = "custom_speeds_enabled"
    private const val K_CUSTOM_SPEED_PRESETS = "custom_speed_presets"
    private const val K_SPEED_SLIDER_ENABLED = "speed_slider_enabled"
    private const val K_REMEMBER_PLAYBACK_SPEED = "remember_playback_speed"
    private const val K_MUSIC_AT_NORMAL_SPEED = "music_at_normal_speed"
    private const val K_SPEED_PER_CHANNEL = "speed_per_channel"
    private const val K_LONG_PRESS_SPEED = "long_press_playback_speed"
    private const val K_CHANNEL_SPEEDS = "channel_playback_speeds"
    private const val K_LAST_DOWNLOAD_SUBTITLE = "last_download_subtitle_language"
    private const val K_SEARCH_GRID_MODE = "search_grid_mode"
    private const val K_FEED_COLUMNS = "feed_columns"
    private const val K_HOME_VIEW_MODE = "home_view_mode"
    private const val K_CHANNEL_GRID_VIEW = "channel_grid_view"
    private const val K_SUBS_FULL_WIDTH_VIEW = "subs_full_width_view"
    private const val K_CATEGORIES_LIST_VIEW = "categories_list_view"
    private const val K_TRENDING_REGION = "trending_region"
    private const val K_CONTENT_LANGUAGE = "content_language"
    private const val K_ORIGINAL_TITLES = "original_titles"
    private const val K_TRANSLATE_WITH_SERVER = "translate_with_server"
    private const val K_TRANSLATION_SERVER_TYPE = "translation_server_type"
    private const val K_TRANSLATION_SERVER_URL = "translation_server_url"
    private const val K_TRANSLATION_API_KEY = "translation_api_key"
    private const val K_TRANSLATION_TARGET = "translation_target"
    private const val K_SEARCH_AUTO_KEYBOARD = "search_auto_keyboard"
    private const val K_REFRESH_HOME_ON_RESELECT = "refresh_home_on_reselect"
    private const val K_LOADING_ANIMATION = "loading_animation"
    private const val K_SKELETON_GRADIENT = "skeleton_gradient"
    private const val K_MINI_SKIP_CONTROLS = "mini_skip_controls"
    private const val K_MINI_NEXT_PREV_CONTROLS = "mini_next_prev_controls"
    private const val K_OVERLAY_CAPTIONS_BUTTON = "overlay_captions_button"
    private const val K_SHORTS_CAPTION_CHOICE = "shorts_caption_choice"
    private const val K_SHORTS_PLAYBACK_SPEED = "shorts_playback_speed"
    private const val K_OVERLAY_PIP_BUTTON = "overlay_pip_button"
    private const val K_OVERLAY_LOCK_BUTTON = "overlay_lock_button"
    private const val K_OVERLAY_COMMENTS_BUTTON = "overlay_comments_button"
    private const val K_MUSIC_SLEEP_TIMER_BUTTON =
        "music_sleep_timer_button"
    private const val K_TRANSCRIPT_LANGUAGE = "transcript_language"
    private const val K_PREFERRED_SUBTITLE_LANGUAGE =
        "preferred_subtitle_language"
    private const val K_MINI_BAR_BUTTONS = "mini_bar_buttons"
    private const val K_MINI_COVER_TAP = "mini_cover_tap"
    private const val K_QUEUE_SWIPE_LEFT = "queue_swipe_left"
    private const val K_QUEUE_SWIPE_RIGHT = "queue_swipe_right"
    private const val K_MINI_LONG_PRESS = "mini_long_press"
    private const val K_MINI_BAR_PROGRESS = "mini_bar_progress"

    const val MINI_PROGRESS_NONE = "None"
    const val MINI_PROGRESS_FILL = "Fill"
    const val MINI_PROGRESS_EDGE = "Edge"
    const val MINI_PROGRESS_LINE = "Line"
    const val MINI_PROGRESS_WAVY = "Wavy line"
    val MINI_PROGRESS_OPTIONS = listOf(
        MINI_PROGRESS_NONE, MINI_PROGRESS_FILL, MINI_PROGRESS_EDGE,
        MINI_PROGRESS_LINE, MINI_PROGRESS_WAVY,
    )

    const val QUEUE_SWIPE_PLAY_NEXT = "Play next"
    const val QUEUE_SWIPE_MOVE_TO_END = "Move to end"
    const val QUEUE_SWIPE_REMOVE = "Remove"
    val QUEUE_SWIPE_OPTIONS = listOf(
        QUEUE_SWIPE_PLAY_NEXT, QUEUE_SWIPE_MOVE_TO_END,
        QUEUE_SWIPE_REMOVE,
    )

    const val MINI_COVER_TAP_OPEN = "Open player"
    const val MINI_COVER_TAP_PLAY = "Play or pause"
    val MINI_COVER_TAP_OPTIONS =
        listOf(MINI_COVER_TAP_OPEN, MINI_COVER_TAP_PLAY)
    const val MINI_LONG_PRESS_NOTHING = "Nothing"
    const val MINI_LONG_PRESS_OPTIONS_PICK = "Options"
    const val MINI_LONG_PRESS_LIKE = "Like"
    const val MINI_LONG_PRESS_QUEUE = "Queue"
    val MINI_LONG_PRESS_OPTIONS = listOf(
        MINI_LONG_PRESS_NOTHING, MINI_LONG_PRESS_OPTIONS_PICK,
        MINI_LONG_PRESS_LIKE, MINI_LONG_PRESS_QUEUE,
    )

    /** Flow's thirteen mini-bar buttons, in its list order. */
    val MINI_BAR_BUTTONS = listOf(
        "PREVIOUS", "PLAY_PAUSE", "NEXT", "LIKE", "ADD_TO_PLAYLIST",
        "SHUFFLE", "REPEAT", "QUEUE", "LYRICS", "SLEEP_TIMER",
        "BACK_10", "FORWARD_10", "CLOSE",
    )
    const val MAX_MINI_BAR_BUTTONS = 3
    val DEFAULT_MINI_BAR_BUTTONS = listOf("PLAY_PAUSE", "NEXT")

    /** Stored names back as buttons; nothing stored means defaults. */
    fun parseMiniBarButtons(stored: String?): List<String> =
        stored?.split(',')
            ?.filter { it in MINI_BAR_BUTTONS }
            ?.distinct()?.take(MAX_MINI_BAR_BUTTONS)
            ?: DEFAULT_MINI_BAR_BUTTONS
    private const val K_LIBRARY_PREVIEWS = "library_previews"
    private const val K_SHELF_HISTORY = "shelf_history"
    private const val K_SHELF_PLAYLISTS = "shelf_playlists"
    private const val K_SHELF_WATCH_LATER = "shelf_watch_later"
    private const val K_SHELF_LIKED_VIDEOS = "shelf_liked_videos"
    private const val K_SHELF_LIKED_MUSIC = "shelf_liked_music"
    private const val K_SHELF_DOWNLOADS = "shelf_downloads"
    private const val K_SHELF_SAVED_SHORTS = "shelf_saved_shorts"
    private const val K_DOWNLOADS_STORAGE_CARD = "downloads_storage_card"
    private const val K_DOWNLOAD_LOCATION_TREE = "download_location_tree"
    private const val K_DOWNLOAD_LOCATION_NAME = "download_location_name"
    private const val K_DEFAULT_DOWNLOAD_QUALITY = "default_download_quality"
    private const val K_DEFAULT_DOWNLOAD_CODEC = "default_download_codec"
    private const val K_LAST_DOWNLOAD_CODEC = "last_download_codec"
    private const val K_MUSIC_DOWNLOAD_QUALITY = "music_download_quality"
    private const val K_DEEP_FLOW_ON = "deep_flow_on"
    private const val K_DEEP_FLOW_ACTIVATED_AT = "deep_flow_activated_at"
    private const val K_DEEP_FLOW_EXPIRE_HOURS = "deep_flow_expire_hours"
    private const val K_DEEP_FLOW_SAVE_HISTORY = "deep_flow_save_history"
    private const val K_DEEP_FLOW_SCROBBLE = "deep_flow_scrobble"
    private const val K_DEEP_FLOW_ON_SEARCH = "deep_flow_on_search"
    private const val K_PLAYBACK_SPEED = "playback_speed"
    private const val K_BACKGROUND_PLAY = "background_play"
    private const val K_PICTURE_IN_PICTURE = "picture_in_picture"
    private const val K_LOCK_SCREEN_PLAYER = "lock_screen_player"
    private const val K_NAV_LABELS = "nav_labels"
    private const val K_SHORTS_CONTENT = "shorts_content"
    private const val K_CHANNEL_SHORTS_TAB_WHEN_HIDDEN = "channel_shorts_tab_when_hidden"
    private const val K_SEARCH_SHORTS_WHEN_HIDDEN = "search_shorts_when_hidden"
    private const val K_SUBSCRIPTION_SHOW_SHORTS = "subscription_show_shorts"
    private const val K_DISABLE_SHORTS_PLAYER = "disable_shorts_player"
    private const val K_SHOW_SHORTS_PLAYER_PROMPT = "show_shorts_player_prompt"
    private const val K_SHOW_SHORTS_TAB = "show_shorts_tab"
    private const val K_SHOW_MUSIC_TAB = "show_music_tab"
    private const val K_HIDE_SHORTS_FEED = "hide_shorts_feed"
    private const val K_HIDE_LIVE_FEED = "hide_live_feed"
    private const val K_HIDE_WATCHED_FEED = "hide_watched_feed"
    private const val K_REMOVE_WATCHED_WATCH_LATER =
        "remove_watched_from_watch_later"
    private const val K_WATCHED_THRESHOLD = "watched_threshold"
    private const val K_COUNT_IMPORTED_WATCHED = "count_imported_as_watched"
    private const val K_SHORTS_UI_MODE = "shorts_ui_mode"
    private const val K_CAPTION_TEXT_SIZE = "caption_text_size"
    private const val K_CAPTION_WEIGHT = "caption_weight"
    private const val K_CAPTION_BACKGROUND = "caption_background"
    private const val K_SUB_FONT_SIZE = "subtitle_font_size"
    private const val K_SUB_TEXT_COLOR = "subtitle_text_color"
    private const val K_SUB_BG_COLOR = "subtitle_background_color"
    private const val K_SUB_BG_ALPHA = "subtitle_background_alpha"
    private const val K_SUB_WINDOW_COLOR = "subtitle_window_color"
    private const val K_SUB_WINDOW_ALPHA = "subtitle_window_alpha"
    private const val K_SUB_EDGE = "subtitle_edge"
    private const val K_SUB_EDGE_COLOR = "subtitle_edge_color"
    private const val K_SUB_BOLD = "subtitle_bold"
    private const val K_SUB_BOTTOM = "subtitle_bottom_padding"
    private const val K_SUB_FULLSCREEN = "subtitle_fullscreen_padding"
    private const val K_SUB_VERTICAL = "subtitle_vertical_padding"

    const val SUBTITLE_EDGE_NONE = "None"
    val SUBTITLE_EDGE_OPTIONS: List<String> = listOf(
        SUBTITLE_EDGE_NONE, "Outline", "Drop shadow", "Raised", "Depressed",
    )
    private const val K_CONTROLS_AUTO_HIDE = "controls_auto_hide"
    private const val K_FULLSCREEN_LANDSCAPE = "fullscreen_landscape"

    const val FEED_COLUMNS_AUTO = "Auto"
    val FEED_COLUMNS_OPTIONS: List<String> = listOf(FEED_COLUMNS_AUTO, "1", "2", "3")

    const val RELATED_CARD_COMPACT = "Compact"
    const val RELATED_CARD_FULL_WIDTH = "Full Width"
    val RELATED_CARD_OPTIONS: List<String> =
        listOf(RELATED_CARD_COMPACT, RELATED_CARD_FULL_WIDTH)

    const val HOME_VIEW_GRID = "Grid"
    const val HOME_VIEW_LIST = "List"
    val HOME_VIEW_OPTIONS: List<String> = listOf(HOME_VIEW_GRID, HOME_VIEW_LIST)

    const val LOADING_ANIMATION_PULSE = "Pulse"
    const val LOADING_ANIMATION_SUBTLE = "Subtle pulse"
    const val LOADING_ANIMATION_SHIMMER = "Shimmer"
    val LOADING_ANIMATION_OPTIONS: List<String> = listOf(
        LOADING_ANIMATION_PULSE,
        LOADING_ANIMATION_SUBTLE,
        LOADING_ANIMATION_SHIMMER,
    )

    const val NAV_LABELS_ALWAYS = "Always"
    const val NAV_LABELS_SELECTED = "Selected only"
    const val NAV_LABELS_NEVER = "Never"
    val NAV_LABEL_OPTIONS: List<String> =
        listOf(NAV_LABELS_ALWAYS, NAV_LABELS_SELECTED, NAV_LABELS_NEVER)

    const val SHORTS_UI_DEFAULT = "Default"
    const val SHORTS_UI_SIMPLE = "Simple"
    const val SHORTS_UI_IMPRESSIVE = "Impressive"
    val SHORTS_UI_OPTIONS: List<String> = listOf(
        SHORTS_UI_DEFAULT, SHORTS_UI_SIMPLE, SHORTS_UI_IMPRESSIVE,
    )

    const val CAPTION_SIZE_SMALL = "Small"
    const val CAPTION_SIZE_MEDIUM = "Medium"
    const val CAPTION_SIZE_LARGE = "Large"
    const val CAPTION_SIZE_EXTRA_LARGE = "Extra large"
    val CAPTION_SIZE_OPTIONS: List<String> = listOf(
        CAPTION_SIZE_SMALL, CAPTION_SIZE_MEDIUM,
        CAPTION_SIZE_LARGE, CAPTION_SIZE_EXTRA_LARGE,
    )

    const val CAPTION_WEIGHT_NORMAL = "Normal"
    const val CAPTION_WEIGHT_MEDIUM = "Medium"
    const val CAPTION_WEIGHT_BOLD = "Bold"
    val CAPTION_WEIGHT_OPTIONS: List<String> = listOf(
        CAPTION_WEIGHT_NORMAL, CAPTION_WEIGHT_MEDIUM, CAPTION_WEIGHT_BOLD,
    )

    const val CONTROLS_HIDE_2S = "2 seconds"
    const val CONTROLS_HIDE_DEFAULT = "3.2 seconds"
    const val CONTROLS_HIDE_5S = "5 seconds"
    const val CONTROLS_HIDE_NEVER = "Never"
    val CONTROLS_HIDE_OPTIONS: List<String> = listOf(
        CONTROLS_HIDE_2S, CONTROLS_HIDE_DEFAULT,
        CONTROLS_HIDE_5S, CONTROLS_HIDE_NEVER,
    )

    /** The slowest speed a preset or the slider may name. */
    const val MIN_SPEED = 0.1f

    /** The fastest speed a preset may name. */
    const val MAX_SPEED = 10f

    /** The fastest speed the slider reaches. */
    const val MAX_SLIDER_SPEED = 4f

    /** The speeds the pickers offer (Flow's list), slowest first. */
    val SPEEDS: List<Float> = listOf(
        0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f,
        1.75f, 2f, 2.5f, 3f, 3.5f, 4f,
    )

    /** The speeds the Shorts page offers: the same standing list. */
    val SHORTS_SPEEDS: List<Float> = SPEEDS

    /** The long-press speeds the choice offers (Flow's list). */
    val LONG_PRESS_SPEEDS: List<Float> = listOf(
        0f, 0.3f, 0.5f, 0.75f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f,
    )

    /** The quick chips under the slider while no presets are saved. */
    val SLIDER_PRESETS: List<Float> =
        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
}

/**
 * How the Shorts master switch meets each smaller switch (Flow's rules,
 * pure so they are unit-tested): a surface with its own on/off switch
 * stands only while both are on; a kept surface (search chip, channel
 * tab) stands while the master is on or its keep switch is on; the
 * Home feed hides Shorts while the master is off or its own hide is on.
 */
object TubeShortsVisibility {
    fun tab(master: Boolean, own: Boolean): Boolean = master && own
    fun shelf(master: Boolean, own: Boolean): Boolean = master && own
    fun kept(master: Boolean, keep: Boolean): Boolean = master || keep
    fun hideInFeed(master: Boolean, hide: Boolean): Boolean = !master || hide

    /** The reel player is off while the master hides Shorts, or by its switch. */
    fun disablePlayer(master: Boolean, own: Boolean): Boolean = !master || own

    /**
     * The watch page offers the Shorts player once (Flow's rule): the
     * reel player is not disabled, the suggestion switch is on, the
     * video stands in no playlist queue, and it runs 80 seconds or
     * less. A live stream is never offered the reel.
     */
    fun shortsPrompt(
        durationSeconds: Long,
        inQueue: Boolean,
        disablePlayer: Boolean,
        showPrompt: Boolean,
        isLive: Boolean = false,
    ): Boolean =
        !disablePlayer && showPrompt && !inQueue && !isLive &&
            durationSeconds in 1..80

    /**
     * Search rows carry Shorts while the master is on; with it off only
     * the kept Shorts chip's own results do, never the mixed list or
     * its inline strip (Flow's searchShowsShorts rule).
     */
    fun searchShowsShorts(master: Boolean, keepChip: Boolean, shortsType: Boolean): Boolean =
        master || (keepChip && shortsType)
}


