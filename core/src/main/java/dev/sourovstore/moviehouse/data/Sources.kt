package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Which libraries this build is allowed to use, as one remembered switch.
 * =============================================================================
 * The owner's decision of 2026-09-16: *"আমরা এখন আগেরগুলো মানে cinemaos, pvrplay ইত্যাদি
 * এইগুলো ব্যাবহারই করবো না এখন এককথায় যা কিছু হবে সব moviebox এর দিয়েই"* — and, in the same
 * breath, *"তবে আগেরগুলোও যেনো হাড়িয়ে না যায়"*: they must be able to come back.
 *
 * So nothing is deleted. Every older path is still compiled into the app and still live in
 * the Worker; this object is the one place that answers "may I use it right now", and the
 * answer comes from the recipe (`sources.legacy`). Flipping that boolean in the Worker
 * brings the previous behaviour back on every phone inside the recipe's own six hours,
 * with no release and nothing for a viewer to install.
 *
 * WHY IT IS REMEMBERED ON DISK
 * -----------------------------------------------------------------------------
 * A screen must not have to wait for a network answer to know which library it belongs to.
 * The search page in particular is opened in the first seconds of a launch, and asking two
 * libraries "just until the recipe lands" is exactly the mixing the owner asked to stop:
 * a TMDB row and an origin row for the same work is how one title's video ended up under
 * another title's name. The flag is therefore read from preferences synchronously, and
 * every recipe read refreshes it.
 *
 * DEFAULT
 * -----------------------------------------------------------------------------
 * `false` — one library — from 1.2.3 on, because that is the state the owner asked for and
 * because this build's own bundled recipe says so. A recipe that carries no `sources` block
 * at all (an older gateway) falls back to `home.legacyVisible`, which itself defaults to
 * true, so an old Worker paired with this app behaves exactly as it did before.
 */
object Sources {

    private const val PREFS = "moviehouse"
    private const val KEY = "sources_legacy"
    private const val KEY_LIBRARY = "sources_library"

    @Volatile private var sp: SharedPreferences? = null

    /** True when the older sources and TMDB may be used. */
    @Volatile
    var legacy: Boolean = false
        private set

    /**
     * True when the MovieHouse Library (the catalog's second source, see [Lib]) may be shown:
     * the recipe's `sources.library`, remembered on disk like [legacy]. Default false, so a
     * build paired with an older Worker shows exactly what it showed before.
     */
    @Volatile
    var library: Boolean = false
        private set

    fun init(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp = p
        legacy = p.getBoolean(KEY, false)
        library = p.getBoolean(KEY_LIBRARY, false)
    }

    /** Pure: the recipe's answer for the Library switch — `sources.library`, otherwise false. */
    fun libraryOf(json: JSONObject?): Boolean =
        json?.optJSONObject("sources")?.optBoolean("library", false) ?: false

    /**
     * Pure: the recipe's answer for this switch. `sources.legacy` when it is there,
     * otherwise the older `home.legacyVisible`, otherwise true.
     */
    fun legacyOf(json: JSONObject?): Boolean {
        val s = json?.optJSONObject("sources")
        if (s != null && s.has("legacy")) return s.optBoolean("legacy", true)
        return MovieBoxClient.legacyVisibleOf(json)
    }

    /** Called on every recipe read, network or disk. Writes only when it changes. */
    fun remember(json: JSONObject?) {
        val lib = libraryOf(json)
        if (lib != library) {
            library = lib
            runCatching { sp?.edit()?.putBoolean(KEY_LIBRARY, lib)?.apply() }
        }
        val v = legacyOf(json)
        if (v == legacy) return
        legacy = v
        runCatching { sp?.edit()?.putBoolean(KEY, v)?.apply() }
    }
}
