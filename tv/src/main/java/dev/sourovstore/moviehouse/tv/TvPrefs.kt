package dev.sourovstore.moviehouse.tv

import android.content.Context
import java.security.MessageDigest
import java.security.SecureRandom

/** TV-only switches (the shared ones live in :core Settings). */
object TvPrefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("mh_tv", Context.MODE_PRIVATE)

    /**
     * Tunneled playback hands audio and video to the TV's own hardware pipeline — smoother
     * 4K/HDR on boxes that implement it well, broken A/V sync on many cheap ones. Off by
     * default for that reason; a viewer with a good box can turn it on.
     */
    fun tunneling(ctx: Context): Boolean = sp(ctx).getBoolean("tunneling", false)
    fun setTunneling(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("tunneling", on).apply() }

    /**
     * THE MIDNIGHT (18+) PIN — the TV's fourth lock (v1.1)
     * --------------------------------------------------------------------------------------
     * The phone's three locks (Family Mode off, the 18+ switch, the age confirmation) are kept
     * as they are. A TV is a shared screen in a living room, so the TV adds a 4-digit PIN that
     * is set when 18+ is turned on and asked once per app session before Midnight opens.
     * Stored only as a salted SHA-256, never as the digits. Signing out clears it (and with it
     * the 18+ switch), which is also the way back for a forgotten PIN.
     */
    fun hasPin(ctx: Context): Boolean = !sp(ctx).getString("pin_hash", null).isNullOrBlank()

    fun setPin(ctx: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        sp(ctx).edit().putString("pin_salt", salt).putString("pin_hash", hash(salt, pin)).apply()
    }

    fun pinMatches(ctx: Context, pin: String): Boolean {
        val salt = sp(ctx).getString("pin_salt", null) ?: return false
        val want = sp(ctx).getString("pin_hash", null) ?: return false
        return MessageDigest.isEqual(hash(salt, pin).toByteArray(), want.toByteArray())
    }

    fun clearPin(ctx: Context) { sp(ctx).edit().remove("pin_salt").remove("pin_hash").apply() }

    internal fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + ":" + pin).toByteArray())
            .joinToString("") { "%02x".format(it) }

    /** Unlocked for this process only: a restart of the app asks again. */
    @Volatile var midnightUnlocked: Boolean = false

    /** Picture mode of the player (v1.2): "Fit" (whole picture), "Fill" (zoom), "Stretch". */
    fun picture(ctx: Context): String = sp(ctx).getString("picture", "Fit")?.takeIf { it in PICTURES } ?: "Fit"
    fun setPicture(ctx: Context, mode: String) { if (mode in PICTURES) sp(ctx).edit().putString("picture", mode).apply() }
    val PICTURES = listOf("Fit", "Fill", "Stretch")

    /** The newest version whose "What's new" the viewer has already seen. */
    fun whatsNewSeen(ctx: Context): Int = sp(ctx).getInt("whatsnew_seen", 0)
    fun setWhatsNewSeen(ctx: Context, code: Int) { sp(ctx).edit().putInt("whatsnew_seen", code).apply() }
}
