package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import android.view.Window

/**
 * THE PLAYER'S BRIGHTNESS IS REMEMBERED (owner, 2026-10-31)
 * =============================================================================
 * *"ভিডিও চালু করে ব্রাইটনেস … বাড়িয়ে বা কমিয়ে যেখানে রাখা হয় … বের হয়ে আবার ঢুকলেও আগেরমতো হয়ে
 * যায়"*. What the big players do (MX Player, VLC, YouTube): the brightness set with the swipe belongs
 * to the PLAYER — the next film, and the next app start, open at that same brightness — while the rest
 * of the app and the phone go back to the phone's own brightness the moment the player closes.
 * Volume needs nothing: it is the phone's own stream volume and already stays where it was put.
 *
 * Stored as the window brightness (0.01..1); "never set" means the phone's own brightness is used.
 */
object PlayerBrightness {
    private const val PREFS = "player_prefs"
    private const val KEY = "brightness"

    /** Pure: what to put on the window for a stored value (null = leave the phone's brightness). */
    fun windowValue(stored: Float): Float? = if (stored in 0.01f..1f) stored else null

    fun stored(context: Context): Float =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY, -1f)

    /** The viewer moved the brightness in a player: keep it for the next film. */
    fun keep(context: Context, value: Float) {
        if (value !in 0.01f..1f) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(KEY, value).apply()
    }

    /** A player opened: bring back the brightness the viewer last chose in a player. */
    fun applyTo(window: Window?, context: Context) {
        val w = window ?: return
        val v = windowValue(stored(context)) ?: return
        runCatching { w.attributes = w.attributes.apply { screenBrightness = v } }
    }
}
