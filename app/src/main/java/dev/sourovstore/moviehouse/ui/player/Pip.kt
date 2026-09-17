package dev.sourovstore.moviehouse.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Picture in picture: the floating window the reference player has, made real.
 * =============================================================================
 * Settings has offered a "Picture in picture" switch since 1.1.x and **nothing in the app
 * ever read it** — there was no PiP code at all, and the manifest did not declare support,
 * so the switch could not have worked whatever it was set to. A control that does nothing
 * is the kind of thing this app is not allowed to have, and the owner's 2026-09-17 note
 * about the player looking and feeling premium is the other half of the reason it is
 * implemented here rather than the switch being deleted.
 *
 * Kept deliberately small: whether the device can do it, how to ask for it, and whether we
 * are in it. [active] is set from the activity's own callback, so the player can take its
 * controls away in the small window — the platform draws no chrome of its own, and a play
 * button the size of a fingernail over a two-inch video is not a premium detail.
 */
object Pip {

    /** True while the app is showing in the floating window. */
    var active by mutableStateOf(false)
        internal set

    /** Whether this device offers PiP at all (a TV box or an old handset may not). */
    fun supported(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    /**
     * Ask the platform to shrink the app into the floating window, at the video's own
     * shape. Returns false when it cannot be done, and then nothing happens at all —
     * the caller has already checked [supported], so this is the platform refusing.
     */
    fun enter(context: Context, aspect: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val activity = context as? Activity ?: return false
        // Android refuses anything outside about 0.42..2.39, and a refusal is an exception,
        // so the video's shape is clamped into what the platform will accept.
        val safe = aspect.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.5f, 2.35f) ?: (16f / 9f)
        val num = (safe * 1000f).toInt().coerceAtLeast(1)
        return runCatching {
            activity.enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational(num, 1000)).build()
            )
        }.getOrDefault(false)
    }
}
