package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * User settings. Every value is persisted the moment it changes and is also read by the
 * API layer, so a setting like Family Mode is enforced on the server as well as in the UI.
 */
data class HistoryEntry(
    val type: String,
    val id: Int,
    val season: Int?,
    val episode: Int?,
    val title: String,
    val poster: String?,
    val at: Long,
    val positionMs: Long,
    /**
     * Their own subject id when this row came from that library. Without it a history row
     * of such a title cannot be played back at all — its numeric id is a local invention
     * that means nothing to anybody else (see MbRegistry.get).
     */
    val mbId: String? = null,
)

object Settings {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("moviehouse", Context.MODE_PRIVATE)
        Api.init(ctx)   // the gateway cache lives beside the settings: first thing, every process
        familyMode = sp.getBoolean(K_FAMILY, false)          // off by default, the owner's rule
        adultConsent = sp.getBoolean(K_ADULT_OK, false)      // off by default, always
        adultAgeConfirmed = sp.getBoolean(K_ADULT_AGE, false)
        autoplayNext = sp.getBoolean(K_AUTONEXT, true)
        autoplayPreviews = sp.getBoolean(K_AUTOPREV, true)
        wifiOnlyDownloads = sp.getBoolean(K_WIFIDL, true)
        skippedUpdate = sp.getInt(K_SKIPUPD, 0)
        pipWindowWidthDp = sp.getInt(K_PIPW, 0)
        pipWindowHeightDp = sp.getInt(K_PIPH, 0)
        wifiOnlyStreaming = sp.getBoolean(K_WIFIST, false)
        dataSaver = sp.getBoolean(K_DATASAVER, false)
        downloadQuality = sp.getString(K_DLQ, "Standard") ?: "Standard"
        streamQuality = sp.getString(K_STQ, "Auto") ?: "Auto"
        loadProfilePrefs()
        // Off by default from 1.2.9, under a new key so the old default cannot survive an
        // update: growing the picture until the file's own bars leave the screen IS a crop,
        // and a film is played at its own shape here unless the viewer asks otherwise.
        fillScreen = sp.getBoolean(K_FILLSCREEN2, false)
        // Off by default. Switching captions on for everybody, unasked, is what made the
        // film reload a few seconds after it started, and a caption nobody chose is not
        // worth one second of loading to anybody.

        nightMode = sp.getBoolean(K_NIGHT, false)
        eqPreset = sp.getInt(K_EQPRESET, -1)
        eqCustom = sp.getString(K_EQCUSTOM, "") ?: ""
        ambient = sp.getBoolean(K_AMBIENT, false)

        // The fullscreen bars take the glow's old value the first time: a viewer
        // who had Ambient on keeps the picture they had, now split in two.
        ambientBars = if (sp.contains(K_AMBIENTBARS)) sp.getBoolean(K_AMBIENTBARS, false) else ambient
        stats = sp.getBoolean(K_STATS, false)
        feedbackPromptAt = sp.getLong(K_FBPROMPT, 0L)
        background = sp.getBoolean(K_BG, false)
        pip = sp.getBoolean(K_PIP, true)
        notifyNewEpisodes = sp.getBoolean(K_NEWEP, true)
        notifyRecommendations = sp.getBoolean(K_NREC, true)
        notifyOffers = sp.getBoolean(K_NOFF, false)
        smartDownloads = sp.getBoolean(K_SMARTDL, true)
        deleteWatched = sp.getBoolean(K_DELWATCH, false)
        doubleTapSeconds = sp.getInt(K_DTSEC, 10)
        holdSpeed = sp.getString(K_HOLDSPEED, "2x") ?: "2x"
        playbackSpeed = sp.getFloat(K_PLAYSPEED, 1f)
        gesturesEnabled = sp.getBoolean(K_GESTURES, true)
        coachDone = sp.getBoolean(K_COACH, false)
        inlineCoachDone = sp.getBoolean(K_COACH_INLINE, false)
        clipsCoachDone = sp.getBoolean(K_COACH_CLIPS, false)
        widgetOffered = sp.getBoolean(K_WIDGET, false)
        keepHistory = sp.getBoolean(K_HISTORY, true)
    }

    /**
     * (Re)reads the active profile's language and subtitle preferences.
     * Called from [init] and again whenever a profile is entered, so the
     * app under a profile speaks that profile's choices.
     */
    fun loadProfilePrefs() {
        if (!::sp.isInitialized) return
        preferredAudio = sp.getString(scoped(K_AUDIO), "Original") ?: "Original"
        audioLanguage = sp.getString(scoped(K_AUDIOLANG), "") ?: ""
        subtitlePick = sp.getString(scoped(K_SUBPICK), "") ?: ""
        // Off by default: switching captions on for everybody, unasked, is
        // what made the film reload a few seconds after it started.
        subtitleLanguage = sp.getString(scoped(K_SUBS), "Off") ?: "Off"
        subtitleSize = sp.getString(scoped(K_SUBSIZE), "Medium") ?: "Medium"
        subtitleColor = sp.getString(scoped(K_SUBCOLOR), "White") ?: "White"
        subtitleBg = sp.getBoolean(scoped(K_SUBBG), true)
        subtitleBold = sp.getBoolean(scoped(K_SUBBOLD), false)
        subtitleBgColor = sp.getString(scoped(K_SUBBGCOLOR), "#000000") ?: "#000000"
        subtitleTextOpacity = sp.getInt(scoped(K_SUBTEXTOP), 100)
        subtitleBgOpacity = sp.getInt(scoped(K_SUBBGOP), 55)
        subtitleWindowColor = sp.getString(scoped(K_SUBWINCOLOR), "None") ?: "None"
        subtitleWindowOpacity = sp.getInt(scoped(K_SUBWINOP), 50)
        subtitleEdge = sp.getString(scoped(K_SUBEDGE), "Outline") ?: "Outline"
        subtitleEdgeColor = sp.getString(scoped(K_SUBEDGECOLOR), "#000000") ?: "#000000"
        subtitlePosition = sp.getString(scoped(K_SUBPOS), "Bottom") ?: "Bottom"
        subtitleFont = sp.getString(scoped(K_SUBFONT), "Default") ?: "Default"
    }

    private const val K_FAMILY = "family_mode"
    private const val K_ADULT_OK = "adult_consent"
    private const val K_ADULT_AGE = "adult_age_confirmed"
    private const val K_AUTONEXT = "autoplay_next"
    private const val K_AUTOPREV = "autoplay_previews"
    private const val K_WIFIDL = "wifi_only_downloads"
    private const val K_SKIPUPD = "skipped_update"
    private const val K_WIFIST = "wifi_only_streaming"
    private const val K_DATASAVER = "data_saver"
    private const val K_DLQ = "download_quality"
    private const val K_STQ = "stream_quality"
    private const val K_AUDIO = "preferred_audio"
    private const val K_AUDIOLANG = "audio_language"
    private const val K_SUBPICK = "subtitle_pick"
    private const val K_FILLSCREEN2 = "fill_screen_v2"
    private const val K_SUBS = "subtitle_language"
    private const val K_SUBSIZE = "subtitle_size"
    private const val K_SUBCOLOR = "subtitle_color"
    private const val K_SUBBG = "subtitle_bg"
    private const val K_SUBBOLD = "subtitle_bold"
    private const val K_SUBBGCOLOR = "subtitle_bg_color"
    private const val K_SUBTEXTOP = "subtitle_text_opacity"
    private const val K_SUBBGOP = "subtitle_bg_opacity"
    private const val K_SUBWINCOLOR = "subtitle_window_color"
    private const val K_SUBWINOP = "subtitle_window_opacity"
    private const val K_SUBEDGE = "subtitle_edge"
    private const val K_SUBEDGECOLOR = "subtitle_edge_color"
    private const val K_SUBPOS = "subtitle_position"
    private const val K_SUBFONT = "subtitle_font"
    private const val K_AMBIENTBARS = "ambient_bars"
    private const val K_STATS = "stats_overlay"
    private const val K_NIGHT = "night_mode"
    private const val K_EQPRESET = "eq_preset"
    private const val K_EQCUSTOM = "eq_custom_bands"
    private const val K_AMBIENT = "ambient_mode"
    private const val K_FBPROMPT = "feedback_prompt_at"
    private const val K_BG = "background_play"
    private const val K_PIP = "pip"
    private const val K_PIPW = "pip_w_dp"
    private const val K_PIPH = "pip_h_dp"
    private const val K_NEWEP = "notify_new_episodes"
    private const val K_NREC = "notify_recommendations"
    private const val K_NOFF = "notify_offers"
    private const val K_SMARTDL = "smart_downloads"
    private const val K_DELWATCH = "delete_watched"
    private const val K_DTSEC = "double_tap_seconds"
    private const val K_HOLDSPEED = "hold_speed"
    private const val K_PLAYSPEED = "playback_speed"
    private const val K_GESTURES = "gestures_enabled"
    private const val K_COACH = "coach_done"
    private const val K_COACH_INLINE = "coach_inline_done"
    private const val K_COACH_CLIPS = "coach_clips_done"
    private const val K_WIDGET = "widget_offered_v1"
    private const val K_HISTORY = "keep_history"
    private const val K_RECENTQ = "recent_searches_v1"
    private const val K_CLIPREACT = "clip_reactions"
    private const val K_ASKED = "asked_for"

    /*
     * PROFILES (owner, 2026-12-10): language and subtitle-appearance
     * preferences are per profile, Netflix-style. MAIN's scope key is
     * empty, so the main profile keeps today's exact keys; other profiles
     * get prefixed keys. [loadProfilePrefs] re-reads them on profile entry.
     */
    private fun scoped(k: String) = ProfileStore.activeScopeKey() + k

    private fun put(k: String, v: Boolean) { if (::sp.isInitialized) sp.edit().putBoolean(k, v).apply() }
    private fun put(k: String, v: String) { if (::sp.isInitialized) sp.edit().putString(k, v).apply() }
    private fun put(k: String, v: Int) { if (::sp.isInitialized) sp.edit().putInt(k, v).apply() }

    var familyMode by mutableStateOf(false); private set

    /**
     * What the catalogue actually obeys: the viewer's own family-mode
     * switch, OR the Kids profile being active (owner, 2026-12-10 — in
     * Kids, adult material must not show). The settings toggle still
     * edits the base switch; Kids forces it on without touching it.
     */
    val familyModeEffective: Boolean
        get() = familyMode || ProfileStore.active?.kind == ProfileKind.KIDS

    /**
     * Whether this account has asked to see 18+ material on the front page.
     * =========================================================================
     * The owner's requirement, 2026-09-14: their 18+ categories belong on the home page
     * like every other category — *"18+ এরগুলো অবশ্যই Homepage এ দেখানোর জন্য সেই একাউন্ট
     * থেকে পার্মিশন আমাদের নিয়েই করতে হবে নাহলে হুট করে 18+ গুলো দেখালে কেমন হয়ে যায়"*.
     * Nobody may open the app one morning and find pornography on the front page.
     *
     * Three locks, and all three must be open (see [adultOnHome]):
     *
     *  1. Family Mode off. It is the outermost lock and it overrides everything; with it
     *     on, no further question is even asked.
     *  2. This switch on. It is off for everyone, always, until the viewer turns it on in
     *     Settings themselves.
     *  3. [adultAgeConfirmed] — a one-time confirmation shown the first time the switch is
     *     touched, so turning it on is a deliberate act and not a mis-tap.
     *
     * Nothing here changes what the 18+ category itself contains or who may open it. It
     * decides one thing only: whether those rows are drawn on the home page unasked.
     */
    var adultConsent by mutableStateOf(false); private set
    var adultAgeConfirmed by mutableStateOf(false); private set
    var autoplayNext by mutableStateOf(true); private set
    var autoplayPreviews by mutableStateOf(true); private set
    var wifiOnlyDownloads by mutableStateOf(true); private set

    /** The newest version the viewer said "Later" to, so the card is not shown twice. */
    var skippedUpdate by mutableStateOf(0); private set
    var wifiOnlyStreaming by mutableStateOf(false); private set
    var dataSaver by mutableStateOf(false); private set
    var downloadQuality by mutableStateOf("Standard"); private set
    var streamQuality by mutableStateOf("Auto"); private set
    var preferredAudio by mutableStateOf("Original"); private set
    /**
     * The audio language the viewer last picked inside the player, as a language code.
     * Kept apart from [preferredAudio] on purpose: this one follows the viewer from server
     * to server and from film to film, while [preferredAudio] stays the setting they chose.
     */
    var audioLanguage by mutableStateOf(""); private set

    /**
     * The subtitle language the viewer last picked inside the player, as a base code -
     * or "Off" when the pick was Off. The subtitle twin of [audioLanguage]: a pick is an
     * act, so it follows the viewer from the full screen to the small player and PiP and
     * on to the next film, where [subtitleLanguage] stays the default they set once
     * (2026-11-06: until this was kept, the choice lived and died inside one screen, so
     * captions enabled in the full screen were simply gone everywhere else).
     */
    var subtitlePick by mutableStateOf(""); private set
    /**
     * Remove black bars that are part of the file itself (R-P2).
     *
     * Off from 1.2.9, and under a new key so that the old default cannot survive an
     * update. Removing bars means growing the picture until they leave the screen, which
     * is a crop — and the owner's rule, set on 2026-09-18, is that a film plays at its own
     * shape and nothing is ever cut off or stretched unless the viewer asks for it. The
     * switch is still in Settings for whoever wants it.
     */
    var fillScreen by mutableStateOf(false); private set
    var subtitleLanguage by mutableStateOf("Off"); private set
    var subtitleSize by mutableStateOf("Medium"); private set
    /**
     * How the captions LOOK, chosen in the player's subtitle Appearance page (owner
     * design round, 2026-12-02: preset colours PLUS a custom colour, a background box
     * and a bold switch, all with a live preview — and, like every setting here, kept:
     * what the viewer turns on is remembered, never reset by leaving the film).
     * [subtitleColor] holds a preset name from [SubtitleColors.PRESETS] or a custom
     * "#RRGGBB". The background box defaults ON because the full screen has always
     * drawn one; the switch lets the viewer take it off.
     */
    var subtitleColor by mutableStateOf("White"); private set
    var subtitleBg by mutableStateOf(true); private set
    var subtitleBold by mutableStateOf(false); private set
    /** The caption background box's own colour (preset name or hex); black until chosen. */
    var subtitleBgColor by mutableStateOf("#000000"); private set
    /** Caption text opacity, percent. 100 = solid, as captions have always been. */
    var subtitleTextOpacity by mutableStateOf(100); private set
    /** Background box opacity, percent. 55 = the box's long-standing strength. */
    var subtitleBgOpacity by mutableStateOf(55); private set
    /** The window band's colour (preset name or hex), or "None" for no band. */
    var subtitleWindowColor by mutableStateOf("None"); private set
    /** Window band opacity, percent. */
    var subtitleWindowOpacity by mutableStateOf(50); private set
    /**
     * The caption edge (owner, fix round 3): how the letters stand off the
     * picture — None, Outline, Drop shadow, Raised, Depressed or Glow.
     * Outline is the default because that is what captions have always worn.
     */
    var subtitleEdge by mutableStateOf("Outline"); private set
    /** The edge's own colour (preset name or hex); black until chosen. */
    var subtitleEdgeColor by mutableStateOf("#000000"); private set
    /** Where the captions sit, stored as a 0..100 slider value (was Bottom/Raised/High; see [subtitlePositionPct]). */
    var subtitlePosition by mutableStateOf("Bottom"); private set
    /** The caption face: Default, Sans, Serif or Monospace. */
    var subtitleFont by mutableStateOf("Default"); private set
    /**
     * The FULLSCREEN letterbox fill (owner, fix round 3): the same blurred
     * poster wash, but on the bars above and below the picture — a separate
     * switch from the watch page's glow, because the two live in different
     * places and the viewer may want one without the other.
     */
    var ambientBars by mutableStateOf(false); private set
    /** "Stats for nerds": the small readout over the fullscreen picture. */
    var stats by mutableStateOf(false); private set
    /**
     * The player's comfort extras (owner design round, 2026-12-02), kept like every
     * setting here: [nightMode] warms the picture with a soft wash after dark, on the
     * full screen and the small picture alike; [eqPreset] is the equaliser pick: the
     * device's own preset index, -1 for off, or -2 for the viewer's own mix, whose
     * band levels (millibels, comma-joined, in band order) live in [eqCustom]. The
     * equaliser itself is the phone's, applied to the player's sound while it plays.
     */
    var nightMode by mutableStateOf(false); private set
    var eqPreset by mutableIntStateOf(-1); private set
    var eqCustom by mutableStateOf(""); private set
    /**
     * Ambient glow: the watch page washes the title's own poster colours softly
     * around the small picture (the origin's BlurHash, faded into the page). The
     * full screen has no margins to glow into, so this belongs to the page alone.
     */
    var ambient by mutableStateOf(false); private set
    /**
     * When the viewer was last ASKED for feedback (epoch ms, 0 = never). The asking
     * is rationed (owner design round, 2026-12-02): once on a first real watch, then
     * at most once a month — and sending feedback from My Space stamps it too, so
     * nobody is asked right after they have just written.
     */
    var feedbackPromptAt by mutableLongStateOf(0L); private set
    var background by mutableStateOf(false); private set
    var pip by mutableStateOf(true); private set
    var notifyNewEpisodes by mutableStateOf(true); private set
    var notifyRecommendations by mutableStateOf(true); private set
    var notifyOffers by mutableStateOf(false); private set
    var smartDownloads by mutableStateOf(true); private set
    var deleteWatched by mutableStateOf(false); private set
    var doubleTapSeconds by mutableIntStateOf(10); private set
    var holdSpeed by mutableStateOf("2x"); private set
    /** The speed the viewer chose in the player, kept for the next film (R-P1). */
    var playbackSpeed by mutableFloatStateOf(1f); private set
    var gesturesEnabled by mutableStateOf(true); private set
    var coachDone by mutableStateOf(false); private set
    /**
     * The gesture tour on the SMALL picture, where every film starts (owner, 2026-09-29:
     * *“প্রথমে যেহেতু ছোটো পর্দায় ভিডিও চালু হয় তাই ছোটো পর্দায় মনে হয় দেখানো উচিৎ”*).
     */
    var inlineCoachDone by mutableStateOf(false); private set
    /** Whether Clips has shown its one-time "swipe up for the next video" hand (round 5). */
    var clipsCoachDone by mutableStateOf(false); private set
    /**
     * Whether the home-screen widget has already been offered. The offer is made once, on
     * the first open, and never again however it was answered — an invitation that returns
     * every launch is an advertisement.
     */
    var widgetOffered by mutableStateOf(false); private set
    var keepHistory by mutableStateOf(true); private set

    fun updateFamilyMode(v: Boolean) { familyMode = v; put(K_FAMILY, v) }

    /**
     * Turning the 18+ switch on is only accepted together with the age confirmation;
     * turning it off needs nothing and takes effect at once.
     */
    fun updateAdultConsent(v: Boolean, ageConfirmed: Boolean = false) {
        if (v && !(ageConfirmed || adultAgeConfirmed)) return
        if (v && ageConfirmed && !adultAgeConfirmed) {
            adultAgeConfirmed = true; put(K_ADULT_AGE, true)
        }
        adultConsent = v
        put(K_ADULT_OK, v)
    }
    fun updateAutoplayNext(v: Boolean) { autoplayNext = v; put(K_AUTONEXT, v) }
    fun updateAutoplayPreviews(v: Boolean) { autoplayPreviews = v; put(K_AUTOPREV, v) }
    fun updateWifiOnlyDownloads(v: Boolean) { wifiOnlyDownloads = v; put(K_WIFIDL, v) }
    fun updateSkippedUpdate(v: Int) { skippedUpdate = v; sp.edit().putInt(K_SKIPUPD, v).apply() }
    fun updateWifiOnlyStreaming(v: Boolean) { wifiOnlyStreaming = v; put(K_WIFIST, v) }
    fun updateDataSaver(v: Boolean) { dataSaver = v; put(K_DATASAVER, v) }
    fun updateDownloadQuality(v: String) { downloadQuality = v; put(K_DLQ, v) }
    fun updateStreamQuality(v: String) { streamQuality = v; put(K_STQ, v) }
    fun updatePreferredAudio(v: String) { preferredAudio = v; put(scoped(K_AUDIO), v) }
    fun updateAudioLanguage(v: String) { audioLanguage = v; put(scoped(K_AUDIOLANG), v) }
    fun updateSubtitlePick(v: String) { subtitlePick = v; put(scoped(K_SUBPICK), v) }
    fun updateFillScreen(v: Boolean) { fillScreen = v; put(K_FILLSCREEN2, v) }
    fun updateSubtitleLanguage(v: String) { subtitleLanguage = v; put(scoped(K_SUBS), v) }
    fun updateSubtitleSize(v: String) { subtitleSize = v; put(scoped(K_SUBSIZE), v) }
    fun updateSubtitleColor(v: String) { subtitleColor = v; put(scoped(K_SUBCOLOR), v) }
    fun updateSubtitleBg(v: Boolean) { subtitleBg = v; put(scoped(K_SUBBG), v) }
    fun updateSubtitleBold(v: Boolean) { subtitleBold = v; put(scoped(K_SUBBOLD), v) }
    fun updateSubtitleBgColor(v: String) { subtitleBgColor = v; put(scoped(K_SUBBGCOLOR), v) }
    fun updateSubtitleTextOpacity(v: Int) { subtitleTextOpacity = v; put(scoped(K_SUBTEXTOP), v) }
    fun updateSubtitleBgOpacity(v: Int) { subtitleBgOpacity = v; put(scoped(K_SUBBGOP), v) }
    fun updateSubtitleWindowColor(v: String) { subtitleWindowColor = v; put(scoped(K_SUBWINCOLOR), v) }
    fun updateSubtitleWindowOpacity(v: Int) { subtitleWindowOpacity = v; put(scoped(K_SUBWINOP), v) }
    fun updateSubtitleEdge(v: String) { subtitleEdge = v; put(scoped(K_SUBEDGE), v) }
    fun updateSubtitleEdgeColor(v: String) { subtitleEdgeColor = v; put(scoped(K_SUBEDGECOLOR), v) }
    fun updateSubtitlePosition(v: String) { subtitlePosition = v; put(scoped(K_SUBPOS), v) }

    /**
     * The caption lift as a 0..100 slider value (owner, fix round 4: the three
     * fixed steps became a slider, placed anywhere like the progress bar). The
     * stored string is the number itself; the old names still read — Bottom 0,
     * Raised about halfway (its 56dp of the old 120dp top), High the top — so a
     * choice made before the slider survives it.
     */
    val subtitlePositionPct: Int
        get() = when (subtitlePosition) {
            "Raised" -> 47
            "High" -> 100
            else -> subtitlePosition.toIntOrNull()?.coerceIn(0, 100) ?: 0
        }

    fun updateSubtitlePositionPct(v: Int) = updateSubtitlePosition(v.coerceIn(0, 100).toString())
    fun updateSubtitleFont(v: String) { subtitleFont = v; put(scoped(K_SUBFONT), v) }

    /**
     * Bumped whenever the custom font file is saved or removed (fix round 5), so
     * every caption on screen re-resolves its typeface in the same moment. Not
     * persisted: a cold start re-reads the file from disk anyway.
     */
    var customFontStamp by mutableStateOf(0); private set
    fun bumpCustomFontStamp() { customFontStamp++ }
    fun updateAmbientBars(v: Boolean) { ambientBars = v; put(K_AMBIENTBARS, v) }
    fun updateStats(v: Boolean) { stats = v; put(K_STATS, v) }

    /**
     * Put the whole caption look back to how it shipped (owner, fix round 3):
     * every style field to its default, in one place, so the Appearance page's
     * "Reset all subtitle styling" cannot leave one behind.
     */
    fun resetSubtitleStyle() {
        updateSubtitleSize("Medium")
        updateSubtitleColor("White")
        updateSubtitleBg(true)
        updateSubtitleBold(false)
        updateSubtitleBgColor("#000000")
        updateSubtitleTextOpacity(100)
        updateSubtitleBgOpacity(55)
        updateSubtitleWindowColor("None")
        updateSubtitleWindowOpacity(50)
        updateSubtitleEdge("Outline")
        updateSubtitleEdgeColor("#000000")
        updateSubtitlePosition("Bottom")
        updateSubtitleFont("Default")
    }
    fun updateNightMode(v: Boolean) { nightMode = v; put(K_NIGHT, v) }
    fun updateEqPreset(v: Int) { eqPreset = v; sp.edit().putInt(K_EQPRESET, v).apply() }
    fun updateEqCustom(v: String) { eqCustom = v; sp.edit().putString(K_EQCUSTOM, v).apply() }
    fun updateAmbient(v: Boolean) { ambient = v; put(K_AMBIENT, v) }
    fun updateFeedbackPromptAt(v: Long) { feedbackPromptAt = v; sp.edit().putLong(K_FBPROMPT, v).apply() }
    fun updateBackground(v: Boolean) { background = v; put(K_BG, v) }
    fun updatePip(v: Boolean) { pip = v; put(K_PIP, v) }

    /**
     * The size, in dp, of the platform's own floating window on THIS phone.
     *
     * Written the first time a film is ever put into the system window, and read by the
     * in-app floating window so the two are the same object to the viewer rather than two
     * windows of different sizes (owner, 2026-09-26). 0 until it has been seen once.
     */
    var pipWindowWidthDp: Int = 0
        private set
    var pipWindowHeightDp: Int = 0
        private set

    fun rememberPipWindow(widthDp: Int, heightDp: Int) {
        if (widthDp <= 0 || heightDp <= 0) return
        pipWindowWidthDp = widthDp
        pipWindowHeightDp = heightDp
        put(K_PIPW, widthDp)
        put(K_PIPH, heightDp)
    }
    fun updateNotifyNewEpisodes(v: Boolean) { notifyNewEpisodes = v; put(K_NEWEP, v) }
    fun updateNotifyRecommendations(v: Boolean) { notifyRecommendations = v; put(K_NREC, v) }
    fun updateNotifyOffers(v: Boolean) { notifyOffers = v; put(K_NOFF, v) }
    fun updateSmartDownloads(v: Boolean) { smartDownloads = v; put(K_SMARTDL, v) }
    fun updateDeleteWatched(v: Boolean) { deleteWatched = v; put(K_DELWATCH, v) }
    fun updateDoubleTapSeconds(v: Int) { doubleTapSeconds = v; put(K_DTSEC, v) }
    fun updateHoldSpeed(v: String) { holdSpeed = v; put(K_HOLDSPEED, v) }
    fun updatePlaybackSpeed(v: Float) { playbackSpeed = v; if (::sp.isInitialized) sp.edit().putFloat(K_PLAYSPEED, v).apply() }
    fun updateGesturesEnabled(v: Boolean) { gesturesEnabled = v; put(K_GESTURES, v) }
    fun markCoachDone() { coachDone = true; put(K_COACH, true) }
    fun markInlineCoachDone() { inlineCoachDone = true; put(K_COACH_INLINE, true) }
    fun markClipsCoachDone() { clipsCoachDone = true; put(K_COACH_CLIPS, true) }
    fun markWidgetOffered() { widgetOffered = true; put(K_WIDGET, true) }
    fun updateKeepHistory(v: Boolean) { keepHistory = v; put(K_HISTORY, v) }

    /**
     * Watch history lives on the device, in the user's own storage. It costs the project
     * nothing and never leaves the phone until there is an account to sync it to.
     */
    fun recordHistory(
        type: String, id: Int, title: String, poster: String?, season: Int?, episode: Int?,
        /** Their subject id, when the title came from that library. */
        mbId: String? = null,
    ) {
        if (!::sp.isInitialized || !keepHistory) return
        val key = "$type:$id:${season ?: 0}:${episode ?: 0}"
        val existing = sp.getString(kHistList(), "") ?: ""
        // A fifth field, appended: a line written by an older build has four and still
        // reads, which is why this is added at the end and not in the middle.
        val line = listOf(
            key, title.replace("|", " "), poster ?: "", System.currentTimeMillis().toString(),
            mbId.orEmpty().replace("|", ""),
        ).joinToString("|")
        val kept = existing.split("\n").filter { it.isNotBlank() && !it.startsWith("$key|") }
        val out = (listOf(line) + kept).take(200).joinToString("\n")
        val ed = sp.edit().putString(kHistList(), out)
        // Watched again after being removed: the removal is over, or a late retry of it on the
        // server would delete this new viewing.
        val gone = historyGone()
        if (key in gone) ed.putString(kHistGone(), encodeGone(gone - key))
        ed.apply()
    }

    fun history(): List<HistoryEntry> {
        if (!::sp.isInitialized) return emptyList()
        return (sp.getString(kHistList(), "") ?: "").split("\n").mapNotNull { row ->
            val p = row.split("|")
            if (p.size < 4) return@mapNotNull null
            val k = p[0].split(":")
            if (k.size < 4) return@mapNotNull null
            HistoryEntry(
                type = k[0], id = k[1].toIntOrNull() ?: return@mapNotNull null,
                season = k[2].toIntOrNull()?.takeIf { it > 0 },
                episode = k[3].toIntOrNull()?.takeIf { it > 0 },
                title = p[1], poster = p[2].ifBlank { null },
                at = p[3].toLongOrNull() ?: 0L,
                positionMs = sp.getLong(
                    progressKey(
                        k[0], k[1].toIntOrNull() ?: 0,
                        k[2].toIntOrNull()?.takeIf { it > 0 }, k[3].toIntOrNull()?.takeIf { it > 0 },
                        p.getOrNull(4)?.ifBlank { null },
                    ),
                    0L,
                ),
                mbId = p.getOrNull(4)?.ifBlank { null },
            )
        }
    }

    fun clearHistory() {
        if (!::sp.isInitialized) return
        // Every row that is gone is remembered as gone (see [removeHistory]), so that the
        // account's copy — if clearing it on the server fails right now — cannot bring them back.
        val gone = historyGone().toMutableMap()
        val now = System.currentTimeMillis()
        for (h in history()) gone[historyKey(h)] = now
        sp.edit().remove(kHistList()).putString(kHistGone(), encodeGone(gone)).apply()
    }

    /** The row's identity, the same string the server keys on. */
    fun historyKey(h: HistoryEntry) = "${h.type}:${h.id}:${h.season ?: 0}:${h.episode ?: 0}"

    /*
     * ONE ROW OUT OF THE HISTORY (owner, 2026-10-08: "একজন ইউজার আমাকে বলেছে … যেনো আমরা
     * আমাদের Watch History Delete ও করে দিতে পারি")
     * -------------------------------------------------------------------------
     * Removing a row forgets the title's resume position too — otherwise its page would still
     * say "Resume at 1h 05m" for something the viewer asked us to forget. The removal is also
     * written down as a tombstone (key → when), because the account keeps a copy on the server:
     * HistorySync deletes it there, and until that has succeeded a pull must not put the row
     * back. A tombstone is only ever beaten by a row that is newer than it, i.e. the title was
     * watched again after it was removed.
     */
    fun removeHistory(h: HistoryEntry) { takeOutHistory(h) }

    /** What [removeHistory] threw away, enough to put it back exactly ([undoHistory]). */
    class Removed internal constructor(internal val line: String, internal val position: Long, internal val duration: Long)

    /**
     * Like [removeHistory], but hands back the row so a mistaken tap can be undone (the ×
     * has no confirmation; a 4-second "Undo" is the safety). Null when the row was not there.
     */
    fun takeOutHistory(h: HistoryEntry): Removed? {
        if (!::sp.isInitialized) return null
        val key = historyKey(h)
        val lines = (sp.getString(kHistList(), "") ?: "").split("\n").filter { it.isNotBlank() }
        val line = lines.firstOrNull { it.startsWith("$key|") }
        val kept = lines.filter { !it.startsWith("$key|") }
        val gone = historyGone().toMutableMap()
        gone[key] = System.currentTimeMillis()
        val pk = progressKey(h.type, h.id, h.season, h.episode, h.mbId)
        val removed = line?.let { Removed(it, sp.getLong(pk, 0L), sp.getLong("dur_$pk", 0L)) }
        sp.edit()
            .putString(kHistList(), kept.joinToString("\n"))
            .putString(kHistGone(), encodeGone(gone))
            .remove(pk).remove("dur_$pk")
            .apply()
        return removed
    }

    /** Puts a [takeOutHistory] row back where it was (by its time), with its resume point; the local tombstone goes. */
    fun undoHistory(h: HistoryEntry, r: Removed) {
        if (!::sp.isInitialized) return
        val key = historyKey(h)
        val lines = (sp.getString(kHistList(), "") ?: "").split("\n").filter { it.isNotBlank() && !it.startsWith("$key|") }
        val at = r.line.split("|").getOrNull(3)?.toLongOrNull() ?: 0L
        val out = ArrayList<String>(lines.size + 1)
        var placed = false
        for (l in lines) {
            if (!placed && (l.split("|").getOrNull(3)?.toLongOrNull() ?: 0L) <= at) { out.add(r.line); placed = true }
            out.add(l)
        }
        if (!placed) out.add(r.line)
        val pk = progressKey(h.type, h.id, h.season, h.episode, h.mbId)
        val ed = sp.edit().putString(kHistList(), out.take(200).joinToString("\n"))
        if (r.duration > 0) ed.putLong(pk, r.position).putLong("dur_$pk", r.duration)
        val gone = historyGone()
        if (key in gone) ed.putString(kHistGone(), encodeGone(gone - key))
        ed.apply()
    }

    /**
     * Removals that happened on another device (the server's tombstones; owner, 2026-10-08:
     * "এক ডিভাইসে মুছলে সব ডিভাইসে মুছবে"). A local row older than its tombstone — or older
     * than a "clear all" — goes, with its resume position; a row watched again since stays.
     * Returns the keys that were dropped. Pure on its inputs apart from the store write.
     */
    fun applyRemoteRemovals(removed: Map<String, Long>, clearedAt: Long): List<String> {
        if (!::sp.isInitialized || (removed.isEmpty() && clearedAt <= 0)) return emptyList()
        val lines = (sp.getString(kHistList(), "") ?: "").split("\n").filter { it.isNotBlank() }
        val dropped = ArrayList<String>()
        val kept = ArrayList<String>(lines.size)
        val ed = sp.edit()
        for (l in lines) {
            val p = l.split("|")
            val key = p[0]
            val at = p.getOrNull(3)?.toLongOrNull() ?: 0L
            val buried = at <= clearedAt || at <= (removed[key] ?: Long.MIN_VALUE)
            if (!buried) { kept.add(l); continue }
            val k = key.split(":")
            if (k.size >= 4) {
                val pk = progressKey(
                    k[0], k[1].toIntOrNull() ?: 0, k[2].toIntOrNull()?.takeIf { it > 0 },
                    k[3].toIntOrNull()?.takeIf { it > 0 }, p.getOrNull(4)?.ifBlank { null },
                )
                ed.remove(pk).remove("dur_$pk")
            }
            dropped.add(key)
        }
        if (dropped.isEmpty()) return emptyList()
        // The server already knows these are gone: no local tombstone needs to chase it.
        val gone = historyGone()
        if (dropped.any { it in gone }) ed.putString(kHistGone(), encodeGone(gone - dropped.toSet()))
        ed.putString(kHistList(), kept.joinToString("\n")).apply()
        return dropped
    }

    /** Rows removed on this device that the server may still hold: key → removed at. */
    fun historyGone(): Map<String, Long> =
        if (!::sp.isInitialized) emptyMap() else parseGone(sp.getString(kHistGone(), "") ?: "")

    /** The server has forgotten these rows too; the tombstones have done their work. */
    fun forgetHistoryGone(keys: kotlin.collections.Collection<String>) {
        if (!::sp.isInitialized || keys.isEmpty()) return
        val gone = historyGone().toMutableMap()
        for (k in keys) gone.remove(k)
        if (gone.isEmpty()) sp.edit().remove(kHistGone()).apply()
        else sp.edit().putString(kHistGone(), encodeGone(gone)).apply()
    }

    fun parseGone(raw: String): Map<String, Long> =
        raw.split("\n").mapNotNull { l ->
            val i = l.lastIndexOf('|')
            if (i <= 0) null else (l.substring(i + 1).toLongOrNull()?.let { l.substring(0, i) to it })
        }.toMap()

    fun encodeGone(m: Map<String, Long>): String =
        // The newest 300, so the list can never grow without bound.
        m.entries.sortedByDescending { it.value }.take(300).joinToString("\n") { "${it.key}|${it.value}" }

    /**
     * Pure: which of the server's rows may land on this device. A row whose key carries a
     * tombstone stays out unless the row is newer than the removal (watched again elsewhere).
     */
    fun notRemoved(rows: List<HistoryEntry>, gone: Map<String, Long>): List<HistoryEntry> =
        if (gone.isEmpty()) rows else rows.filter { r -> (gone[historyKey(r)] ?: Long.MIN_VALUE) < r.at }

    /**
     * HistorySync-এর "শেষ যা সার্ভারে পাঠানো হয়েছে" ছাপের তালিকা (২০২৬-১০-০৬)। রূপটা
     * HistorySync-ই জানে; এখানে শুধু রাখা আর ফেরত দেওয়া। ইতিহাসের মতোই অ্যাপের নিজের
     * ডেটার সাথে মুছে যায়।
     */
    fun historyPushedRaw(): String = if (::sp.isInitialized) sp.getString(kHistPushed(), "") ?: "" else ""

    fun setHistoryPushedRaw(raw: String) {
        if (!::sp.isInitialized) return
        if (raw.isEmpty()) sp.edit().remove(kHistPushed()).apply()
        else sp.edit().putString(kHistPushed(), raw).apply()
    }

    /**
     * Their identity for a local id, kept so a history row still plays after a restart.
     * Four fields, tab separated, under one key per id — small, and thrown away with the
     * app's own data like everything else here.
     */
    fun rememberMbIdentity(id: Int, subjectId: String, detailPath: String, title: String, year: String?) {
        if (!::sp.isInitialized || subjectId.isBlank()) return
        val line = listOf(subjectId, detailPath, title.replace("\t", " "), year.orEmpty()).joinToString("\t")
        sp.edit().putString(K_MBID + id, line).apply()
    }

    fun mbIdentity(id: Int): MbRegistry.Entry? {
        if (!::sp.isInitialized) return null
        val p = (sp.getString(K_MBID + id, "") ?: "").split("\t")
        if (p.size < 2 || p[0].isBlank() || p[1].isBlank()) return null
        return MbRegistry.Entry(p[0], p[1], p.getOrNull(2).orEmpty(), p.getOrNull(3)?.ifBlank { null })
    }

    private const val K_MBID = "mbident_"
    /*
     * PROFILES (owner, 2026-12-10): history, its tombstones and the sync
     * watermark are per profile. MAIN's scope key is empty, so the main
     * profile keeps today's exact keys; other profiles get prefixed keys
     * and their history can never leak into another profile's.
     */
    private fun kHistList() = ProfileStore.activeScopeKey() + "history_v1"
    private fun kHistPushed() = ProfileStore.activeScopeKey() + "history_pushed_v1"
    private fun kHistGone() = ProfileStore.activeScopeKey() + "history_gone_v1"

    /**
     * Wipes one profile's history keys (profile deletion, or the Guest
     * profile cleaning up on exit). Resume positions of that profile go
     * too; MAIN's keys are never touched by another profile's wipe.
     */
    fun wipeProfileHistory(scopeKey: String) {
        if (!::sp.isInitialized || scopeKey.isEmpty()) return
        val ed = sp.edit()
        for (key in sp.all.keys) {
            if (key.startsWith(scopeKey)) ed.remove(key)
        }
        ed.apply()
    }

    /**
     * Where this exact title was left.
     *
     * [mbId] is MovieBox's own subject id and, when present, it — not the numeric id —
     * names the key. This is not a nicety. A MovieBox card has no TMDB id, so the app
     * hands it a local one, and up to 1.1.8 that local id was derived from the shelf and
     * the page the card arrived on. Two different films could therefore be given the same
     * id on two different days, and the second one opened at the first one's position: a
     * title nobody had ever watched started in the middle. Keyed on the subject id that
     * can no longer happen, and a resume position now follows the title itself.
     */
    fun progressKey(type: String, id: Int, season: Int?, episode: Int?, mbId: String? = null) =
        ProfileStore.activeScopeKey() + "pos_" + type + "_" + (if (!mbId.isNullOrBlank()) "mb" + mbId else id.toString()) +
            (if (season != null) "_s" + season + "e" + episode else "")

    fun saveProgress(
        type: String, id: Int, season: Int?, episode: Int?, ms: Long, durationMs: Long,
        mbId: String? = null,
    ) {
        if (!::sp.isInitialized || durationMs <= 0) return
        // Finished means finished: do not offer to resume the last few seconds.
        val v = if (ms > durationMs - 15_000) 0L else ms
        sp.edit()
            .putLong(progressKey(type, id, season, episode, mbId), v)
            // How long the thing is, kept next to where it was left. Only the account sync
            // needs it (a position without a length says nothing on another phone), and it
            // is one number per title.
            .putLong("dur_" + progressKey(type, id, season, episode, mbId), durationMs)
            .apply()
    }

    fun loadDuration(type: String, id: Int, season: Int?, episode: Int?, mbId: String? = null): Long =
        if (::sp.isInitialized) sp.getLong("dur_" + progressKey(type, id, season, episode, mbId), 0L) else 0L

    /**
     * অ্যাকাউন্ট থেকে আসা ইতিহাস এই ফোনের ইতিহাসে মেশানো।
     * -------------------------------------------------------------------------
     * মালিকের চাওয়া, ২০২৬-০৯-১৫: ইতিহাস যেন অ্যাকাউন্টের হয়, বড় প্লাটফর্মগুলোর মতো।
     * মেশানোর নিয়ম একটাই — যেটা নতুন, সেটাই থাকে। তাই দুই ফোনে একই অ্যাকাউন্ট চললেও
     * কারো দেখা হারায় না, আর সার্ভারের পুরনো সারি এই ফোনের নতুন সারি মুছে দিতে পারে না।
     *
     * ফেরত দেয় কতগুলো সারি সত্যিই বদলাল — শূন্য হলে ইউআই আর নতুন করে আঁকে না।
     */
    fun mergeRemoteHistory(remote: List<HistoryEntry>): Int {
        if (!::sp.isInitialized || remote.isEmpty()) return 0
        val rows = notRemoved(remote, historyGone())
        if (rows.isEmpty()) return 0
        val lines = (sp.getString(kHistList(), "") ?: "").split("\n").filter { it.isNotBlank() }
        val byKey = linkedMapOf<String, Pair<String, Long>>()   // key -> (line, at)
        for (l in lines) {
            val key = l.substringBefore("|")
            val at = l.split("|").getOrNull(3)?.toLongOrNull() ?: 0L
            byKey[key] = l to at
        }
        var changed = 0
        val ed = sp.edit()
        for (r in rows) {
            val key = "${r.type}:${r.id}:${r.season ?: 0}:${r.episode ?: 0}"
            val mine = byKey[key]
            if (mine != null && mine.second >= r.at) continue
            byKey[key] = listOf(
                key, r.title.replace("|", " "), r.poster.orEmpty(), r.at.toString(),
                r.mbId.orEmpty().replace("|", ""),
            ).joinToString("|") to r.at
            // অবস্থানও নেওয়া হয়, কিন্তু শুধু এগিয়ে: অন্য ফোনে যদি কম দেখা হয়ে থাকে তবে
            // এই ফোনের এগিয়ে থাকা জায়গা পিছিয়ে যাবে না।
            val pk = progressKey(r.type, r.id, r.season, r.episode, r.mbId)
            if (r.positionMs > sp.getLong(pk, 0L)) ed.putLong(pk, r.positionMs)
            changed++
        }
        if (changed == 0) return 0
        val out = byKey.values.sortedByDescending { it.second }.take(200).map { it.first }
        ed.putString(kHistList(), out.joinToString("\n")).apply()
        return changed
    }

    fun loadProgress(type: String, id: Int, season: Int?, episode: Int?, mbId: String? = null): Long =
        if (::sp.isInitialized) sp.getLong(progressKey(type, id, season, episode, mbId), 0L) else 0L

    /** True when this item must be hidden or blurred for the current user. */
    /**
     * The last few things this person searched for, on their own device and nowhere else.
     * Eight of them, newest first, and searching the same thing twice moves it up rather
     * than adding it again.
     */
    private const val RECENT_MAX = 8

    fun recentSearches(): List<String> =
        if (!::sp.isInitialized) emptyList()
        else (sp.getString(K_RECENTQ, "") ?: "").split("\n").filter { it.isNotBlank() }.take(RECENT_MAX)

    fun rememberSearch(q: String) {
        if (!::sp.isInitialized) return
        val term = q.trim()
        if (term.length < 2) return
        val kept = recentSearches().filter { !it.equals(term, ignoreCase = true) }
        sp.edit().putString(K_RECENTQ, (listOf(term) + kept).take(RECENT_MAX).joinToString("\n")).apply()
    }

    fun clearRecentSearches() {
        if (::sp.isInitialized) sp.edit().remove(K_RECENTQ).apply()
    }

    /**
     * Which clips this phone has reacted to, and with which reaction.
     *
     * The counts are the gateway's; which one is *yours* is nobody else's business, so it
     * stays here. Two hundred entries, oldest dropped — a feed is endless and this must not
     * grow without a ceiling.
     */
    private const val CLIP_REACT_MAX = 200

    private fun clipReactList(): List<String> =
        if (!::sp.isInitialized) emptyList()
        else (sp.getString(K_CLIPREACT, "") ?: "").split("\n").filter { it.isNotBlank() }

    fun clipReaction(miniId: String): String? =
        clipReactList().firstOrNull { it.startsWith("$miniId\t") }?.substringAfter("\t")

    fun setClipReaction(miniId: String, kind: String?) {
        if (!::sp.isInitialized) return
        val kept = clipReactList().filter { !it.startsWith("$miniId\t") }
        val out = if (kind == null) kept else listOf("$miniId\t$kind") + kept
        sp.edit().putString(K_CLIPREACT, out.take(CLIP_REACT_MAX).joinToString("\n")).apply()
    }

    /**
     * Which titles this phone has asked for on a Coming Soon page.
     *
     * The count belongs to the gateway — one phone, one ask, and the number on screen is
     * always the book's own. What is kept here is only whether the button on *this* phone
     * should read "Requested", so it still reads that after the app is closed and opened
     * again. Two hundred entries, oldest dropped.
     */
    private const val ASKED_MAX = 200

    private fun askedList(): List<String> =
        if (!::sp.isInitialized) emptyList()
        else (sp.getString(K_ASKED, "") ?: "").split("\n").filter { it.isNotBlank() }

    fun askedFor(subjectId: String): Boolean = askedList().contains(subjectId)

    /**
     * Bumped on every new ask. A search row or a card that reads it beside [askedFor]
     * redraws as "Requested" the moment the page behind it is asked, instead of keeping
     * the word it was first drawn with (seen on the emulator, 2026-10-08).
     */
    var askedTick by mutableIntStateOf(0); private set

    fun markAsked(subjectId: String) {
        if (!::sp.isInitialized || subjectId.isBlank() || askedFor(subjectId)) return
        val out = listOf(subjectId) + askedList()
        sp.edit().putString(K_ASKED, out.take(ASKED_MAX).joinToString("\n")).apply()
        askedTick++
    }

    /*
     * WHAT WAS ASKED FOR, SO THE PHONE CAN SAY WHEN IT ARRIVES (owner, 2026-10-08)
     * ---------------------------------------------------------------------------
     * The id alone cannot become a notification; the title and poster the viewer saw are
     * kept beside it, as one JSON object per line. Read by RequestedTitles (the notifier),
     * which removes an entry once it has been announced or once it is a year old.
     */
    private const val K_ASKED_DETAIL = "asked_detail"

    class Asked(val subjectId: String, val title: String, val poster: String?, val type: String, val year: String?, val at: Long)

    fun markAsked(subjectId: String, title: String, poster: String?, type: String, year: String?) {
        markAsked(subjectId)
        if (!::sp.isInitialized || subjectId.isBlank()) return
        val keep = askedDetails().filter { it.subjectId != subjectId }
        val o = org.json.JSONObject().put("id", subjectId).put("t", title).put("p", poster ?: "")
            .put("k", type).put("y", year ?: "").put("at", System.currentTimeMillis())
        val lines = listOf(o.toString()) + keep.map { asJson(it) }
        sp.edit().putString(K_ASKED_DETAIL, lines.take(ASKED_MAX).joinToString("\n")).apply()
    }

    fun askedDetails(): List<Asked> =
        if (!::sp.isInitialized) emptyList()
        else (sp.getString(K_ASKED_DETAIL, "") ?: "").split("\n").filter { it.isNotBlank() }
            .mapNotNull { runCatching { fromJson(it) }.getOrNull() }

    /** Forget one ask (it was announced, or it is stale). The "Requested" button state stays. */
    fun forgetAskedDetail(subjectId: String) {
        if (!::sp.isInitialized) return
        val keep = askedDetails().filter { it.subjectId != subjectId }
        sp.edit().putString(K_ASKED_DETAIL, keep.joinToString("\n") { asJson(it) }).apply()
    }

    private fun asJson(a: Asked): String = org.json.JSONObject().put("id", a.subjectId).put("t", a.title)
        .put("p", a.poster ?: "").put("k", a.type).put("y", a.year ?: "").put("at", a.at).toString()

    private fun fromJson(s: String): Asked {
        val o = org.json.JSONObject(s)
        return Asked(
            subjectId = o.getString("id"), title = o.optString("t"),
            poster = o.optString("p").ifBlank { null }, type = o.optString("k").ifBlank { "movie" },
            year = o.optString("y").ifBlank { null }, at = o.optLong("at"),
        )
    }

    fun blocked(adult: Boolean) = familyModeEffective && adult

    /**
     * May an 18+ row be drawn on the home page? All three locks, in order.
     *
     * Read by the home page and by nothing else. Deliberately a single function so the
     * rule cannot drift apart between two screens.
     */
    fun adultOnHome(): Boolean = !familyModeEffective && adultConsent && adultAgeConfirmed

    /**
     * What Family Mode hides. Adult titles, obviously — and MovieBox titles nobody has
     * rated, because MovieBox files some pornography under ordinary genres with its kid
     * flag clear (measured 2026-09-12), so an unrated MovieBox row is an unknown, not a
     * safe one. With Family Mode off this returns false for everything: the mode is the
     * only thing that hides a title.
     */
    fun hidden(adult: Boolean, mature: Boolean, unrated: Boolean) =
        familyModeEffective && (adult || mature || unrated)

    // The same list the gateway uses, so a title can never be adult on one side and not on
    // the other. Regional forms included: R18 and M18 (Singapore), MA15+ and R18+
    // (Australia), 21 (Malaysia), AO (US games-style rating some TMDB entries carry).
    private val ADULT_CERTS = setOf(
        "R", "NC-17", "X", "AO", "TV-MA", "18", "18+", "A", "R18", "R18+", "M18", "MA15+", "21",
    )
    fun isAdultCert(cert: String?) = cert != null && ADULT_CERTS.contains(cert.uppercase())
}
