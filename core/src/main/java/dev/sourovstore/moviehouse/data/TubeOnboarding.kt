package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf

/**
 * MH TUBE — ONBOARDING TOPICS (owner, 2026-12-10 — Flow parity, night queue 1)
 * =============================================================================
 * The first entry into MH Tube asks what the viewer enjoys — the step the
 * owner saw in Flow's onboarding (topic sections, pick at least three,
 * a notifications step, Skip) — rebuilt in our own design and code.
 *
 * Honest mapping, stated plainly: MH Tube is a visitor, so there is no
 * YouTube-side taste profile to teach. A picked topic therefore becomes a
 * chip on the Home feed, and that chip loads real videos for the topic's
 * [TubeTopic.query] through the same search door the Search screen uses.
 * Nothing here pretends the picks retrain YouTube's own home feed; the
 * viewer's picks are kept on this device only, like every other Tube list,
 * and can be changed later from the Tube settings.
 */
enum class TubeTopic(
    val label: String,
    val section: String,
    /** What the Home topic chip asks YouTube for, through the search door. */
    val query: String,
) {
    // Gaming first, as deep as the paired Flow screenshot showed it
    // (2026-12-11): the general chip plus the games and corners under it.
    GAMING("Gaming", "Gaming", "gaming videos"),
    MINECRAFT("Minecraft", "Gaming", "Minecraft gameplay"),
    FORTNITE("Fortnite", "Gaming", "Fortnite gameplay"),
    GTA("GTA", "Gaming", "GTA gameplay"),
    CALL_OF_DUTY("Call of Duty", "Gaming", "Call of Duty gameplay"),
    VALORANT("Valorant", "Gaming", "Valorant gameplay"),
    LEAGUE_OF_LEGENDS("League of Legends", "Gaming", "League of Legends gameplay"),
    POKEMON("Pokemon", "Gaming", "Pokemon videos"),
    NINTENDO("Nintendo", "Gaming", "Nintendo games"),
    PLAYSTATION("PlayStation", "Gaming", "PlayStation games"),
    XBOX("Xbox", "Gaming", "Xbox games"),
    PC_GAMING("PC Gaming", "Gaming", "PC gaming"),
    ESPORTS("Esports", "Gaming", "esports tournaments"),
    SPEEDRUNS("Speedruns", "Gaming", "game speedruns"),
    GAME_REVIEWS("Game Reviews", "Gaming", "video game reviews"),
    INDIE_GAMES("Indie Games", "Gaming", "indie games"),
    RETRO_GAMING("Retro Gaming", "Gaming", "retro gaming"),
    MOBILE_GAMES("Mobile Games", "Gaming", "mobile games"),
    ROBLOX("Roblox", "Gaming", "Roblox gameplay"),
    APEX_LEGENDS("Apex Legends", "Gaming", "Apex Legends gameplay"),
    FIFA_GAME("FIFA", "Gaming", "FIFA game gameplay"),

    MOVIES("Movies & trailers", "Entertainment", "movie trailers"),
    COMEDY("Comedy", "Entertainment", "comedy videos"),
    MUSIC("Music", "Entertainment", "music videos"),
    LIVE("Live now", "Entertainment", "live stream"),
    DRAMA_SERIES("Drama & series", "Entertainment", "tv drama series"),
    ANIMATION("Animation", "Entertainment", "animated short films"),
    DOCUMENTARIES("Documentaries", "Entertainment", "documentary films"),
    PODCASTS("Podcasts", "Entertainment", "video podcasts"),
    STAND_UP("Stand-up", "Entertainment", "stand-up comedy specials"),
    KIDS_FAMILY("Kids & family", "Entertainment", "kids family videos"),

    SPORTS("Sports", "Sports", "sports highlights"),
    CRICKET("Cricket", "Sports", "cricket highlights"),
    FOOTBALL("Football", "Sports", "football highlights"),
    TENNIS("Tennis", "Sports", "tennis highlights"),
    BASKETBALL("Basketball", "Sports", "basketball highlights"),
    FORMULA_ONE("Formula 1", "Sports", "Formula 1 highlights"),
    WRESTLING("Wrestling", "Sports", "wrestling matches"),
    BADMINTON("Badminton", "Sports", "badminton matches"),
    OLYMPICS("Olympics", "Sports", "Olympics highlights"),

    NEWS("News", "Learn & keep up", "latest news"),
    LEARNING("Learning", "Learn & keep up", "learn something new"),
    TECH("Technology", "Learn & keep up", "technology reviews"),
    SCIENCE("Science", "Learn & keep up", "science explained"),
    HISTORY("History", "Learn & keep up", "history documentaries"),
    SPACE("Space", "Learn & keep up", "space exploration"),
    BUSINESS("Money & business", "Learn & keep up", "business and finance explained"),
    CODING("Coding", "Learn & keep up", "programming tutorials"),
    AI_TECH("AI & future tech", "Learn & keep up", "artificial intelligence news"),
    LANGUAGES("Languages", "Learn & keep up", "language learning lessons"),

    COOKING("Cooking", "Every day", "cooking recipes"),
    TRAVEL("Travel", "Every day", "travel videos"),
    FASHION("Fashion & beauty", "Every day", "fashion and beauty"),
    FITNESS("Fitness", "Every day", "fitness workouts"),
    DIY("DIY & home", "Every day", "DIY home projects"),
    GARDENING("Gardening", "Every day", "gardening tips"),
    PETS("Pets & animals", "Every day", "pets and animals"),
    CARS("Cars", "Every day", "car reviews"),
    PHOTOGRAPHY("Photography", "Every day", "photography tips"),
    ART("Art & drawing", "Every day", "art and drawing tutorials"),
    BOOKS("Books", "Every day", "book reviews"),
    HEALTH("Health", "Every day", "health and wellness tips"),
}

/** The topic catalogue's pure rules — no Android, checked by plain tests. */
object TubeTopics {

    /** The first run asks for at least this many picks (Skip stays open). */
    const val MIN_PICKS = 3

    /**
     * The first run's steps, one progress segment each (the paired Flow
     * screenshot's five bars, 2026-12-11): topics, playback, Home feed,
     * history, notifications. Every segment is a real step on screen —
     * the bars never promise a step that is not there.
     */
    const val STEPS = 5

    /** Segments filled on [step] (0-based), clamped to the bar's length. */
    fun filledSegments(step: Int): Int = (step + 1).coerceIn(1, STEPS)

    /** The sections in their shown order, each with its topics in order. */
    val sections: List<Pair<String, List<TubeTopic>>> =
        TubeTopic.entries.groupBy { it.section }.entries.map { it.key to it.value }

    /**
     * Whether the topics step may move on: the first run needs [MIN_PICKS]
     * picks, while editing later from Settings may save any number —
     * including none, which simply takes the topic chips off Home.
     */
    fun canContinue(pickedCount: Int, editing: Boolean): Boolean =
        editing || pickedCount >= MIN_PICKS

    /** Stored topic names back to topics; a name this build does not know is dropped. */
    fun decode(names: kotlin.collections.Collection<String>): Set<TubeTopic> =
        names.mapNotNull { name -> TubeTopic.entries.firstOrNull { it.name == name } }.toSet()

    /** The picked topics in catalogue order, however they were picked. */
    fun inOrder(picked: Set<TubeTopic>): List<TubeTopic> =
        TubeTopic.entries.filter { it in picked }
}

/**
 * Whether onboarding has been through, and the topics picked in it —
 * SharedPreferences + Compose state, the [TubeSettingsStore] pattern.
 * [complete] is the only way in: finishing the steps and skipping both
 * land here, so the first-run flow shows exactly once.
 */
object TubeOnboardingStore {
    private lateinit var sp: SharedPreferences

    private val _done = mutableStateOf(false)
    private val _topics = mutableStateOf<Set<TubeTopic>>(emptySet())

    /** The first-run flow has been finished or skipped on this device. */
    val done: Boolean get() = _done.value

    /** The viewer's picked topics; empty when onboarding was skipped. */
    val topics: Set<TubeTopic> get() = _topics.value

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _done.value = sp.getBoolean(K_DONE, false)
        _topics.value = TubeTopics.decode(sp.getStringSet(K_TOPICS, emptySet()) ?: emptySet())
    }

    /** Finish (or re-save from Settings) with [picked]; onboarding does not show again. */
    fun complete(picked: Set<TubeTopic>) {
        _topics.value = picked
        _done.value = true
        if (::sp.isInitialized) {
            sp.edit()
                .putBoolean(K_DONE, true)
                .putStringSet(K_TOPICS, picked.map { it.name }.toSet())
                .apply()
        }
    }

    /** Skip the first run: no topics, and it does not show again. */
    fun skip() = complete(emptySet())

    private const val PREF = "mh_tube_onboarding"
    private const val K_DONE = "done"
    private const val K_TOPICS = "topics"
}
