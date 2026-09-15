package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences

/**
 * What the viewer has set up inside Clips, kept on the phone.
 * =============================================================================
 * The origin's shorts player remembers three things between clips: the picture size the
 * viewer picked, the speed they picked, and which shorts they bookmarked. Ours remembers
 * exactly the same three, in the app's own preferences file, and nothing is sent anywhere.
 *
 * The quality is a *preference*, not a promise: a clip that has no 1080p file simply plays
 * its best (the picker only ever offers sizes the clip really publishes — measured
 * 2026-09-16, `addressList` per clip), and the preference waits for the next clip that has
 * it. That is also how a phone that once picked 1080p behaves on a clip that stops at 720.
 */
object ClipPrefs {
    private const val K_QUALITY = "clips_quality_v1"
    private const val K_SPEED = "clips_speed_v1"
    private const val K_SAVED = "clips_saved_v1"
    private const val SAVED_MAX = 500

    private lateinit var sp: SharedPreferences

    /** Preferred picture height in lines. 720 to start with — the origin's own default. */
    var qualityH: Int = 720
        private set

    var speed: Float = 1f
        private set

    private val savedIds = linkedSetOf<String>()

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("moviehouse", Context.MODE_PRIVATE)
        qualityH = sp.getInt(K_QUALITY, 720)
        speed = sp.getFloat(K_SPEED, 1f)
        savedIds.clear()
        sp.getString(K_SAVED, "").orEmpty().split('\n').forEach {
            if (it.isNotBlank()) savedIds.add(it)
        }
    }

    fun updateQuality(h: Int) {
        qualityH = h
        if (::sp.isInitialized) sp.edit().putInt(K_QUALITY, h).apply()
    }

    fun updateSpeed(s: Float) {
        speed = s
        if (::sp.isInitialized) sp.edit().putFloat(K_SPEED, s).apply()
    }

    fun isSaved(subjectId: String): Boolean = subjectId in savedIds

    /** Toggles the bookmark. Returns the new state. */
    fun toggleSaved(subjectId: String): Boolean {
        val nowSaved = if (subjectId in savedIds) { savedIds.remove(subjectId); false }
        else { savedIds.add(subjectId); true }
        while (savedIds.size > SAVED_MAX) savedIds.remove(savedIds.first())
        if (::sp.isInitialized) sp.edit().putString(K_SAVED, savedIds.joinToString("\n")).apply()
        return nowSaved
    }
}
