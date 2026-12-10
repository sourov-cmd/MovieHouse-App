package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * APP MODES (owner, 2026-12-09/10 — the next update's mode system)
 * =============================================================================
 * The app gains a Netflix-style mode system: after login a picker opens with
 * animation on a dark, living background; each mode is a big tile with its own
 * logo and name; picking one zooms it open. Every mode carries its OWN design —
 * never a plain shared shell:
 *
 *  - MOVIEHOUSE: the app exactly as it is today. Its design does not change.
 *  - MH_TUBE: a YouTube-watching mode in the Flow app's design, with its own
 *    logo and its own intro animation, so entering it feels like opening a
 *    separate app named MH Tube. The name was the owner's pick (2026-12-09);
 *    "YouTube" itself is Google's brand and is not used as a mode name.
 *
 * This file is the foundation brick only: the mode identities and the persisted
 * current-mode holder, in the same SharedPreferences + Compose-state style as
 * [Settings]. The picker screen, the zoom-open animation, the MH Tube intro and
 * the MH Tube screens themselves land in their own steps on top of this.
 */
enum class AppMode(
    val id: String,
    val displayName: String,
    /** True when entering the mode plays that mode's own intro first. */
    val hasOwnIntro: Boolean,
) {
    MOVIEHOUSE(id = "moviehouse", displayName = "MovieHouse", hasOwnIntro = false),
    MH_TUBE(id = "mh_tube", displayName = "MH Tube", hasOwnIntro = true),
    ;

    companion object {
        fun fromId(id: String?): AppMode = entries.firstOrNull { it.id == id } ?: MOVIEHOUSE
    }
}

/**
 * The mode the user is currently inside, persisted the moment it changes (the
 * [Settings] convention). Until the picker step lands, nothing reads this in a
 * way that can change what existing users see: the default is MOVIEHOUSE and
 * the released app's flow is untouched.
 */
object ModeStore {
    private lateinit var sp: SharedPreferences

    var current: AppMode by mutableStateOf(AppMode.MOVIEHOUSE)
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("moviehouse_modes", Context.MODE_PRIVATE)
        current = AppMode.fromId(sp.getString(K_CURRENT, AppMode.MOVIEHOUSE.id))
    }

    fun select(mode: AppMode) {
        current = mode
        if (::sp.isInitialized) sp.edit().putString(K_CURRENT, mode.id).apply()
    }

    private const val K_CURRENT = "current_mode"
}
