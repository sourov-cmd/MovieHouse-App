package dev.sourovstore.moviehouse.data

import android.content.Context
import java.io.File

/**
 * THE VIEWER'S OWN SUBTITLE FONT (owner, fix round 5, 2026-12-04)
 * =============================================================================
 * One font file, picked from the phone (.ttf / .otf), copied into the app's own
 * files folder and kept until the viewer removes it or the app is uninstalled —
 * the same "set once, stays" rule as every other subtitle style setting. The
 * subtitle font setting itself stays a plain string in [Settings]; "Custom"
 * simply means "the file kept here".
 *
 * The size cap is accident protection only (50 MB, the owner's delegated call):
 * the picker reads the file into memory, so a film picked by mistake must never
 * be allowed to hang the app — while no real single font a phone can load comes
 * anywhere near the cap. Validity is judged by the font's own first four bytes,
 * never by its name: a TrueType/OpenType signature or nothing. Font collections
 * (.ttc) and web fonts (.woff / .woff2) carry signatures Android's typeface
 * machinery cannot load, so they are refused up front with a note in the UI,
 * never a crash.
 */
object CustomFont {

    const val MAX_BYTES = 50 * 1024 * 1024

    private const val FILE_NAME = "subtitle-custom.font"

    /** The kept font file, or null when the viewer has never added one. */
    fun file(context: Context): File? {
        val f = File(File(context.filesDir, "fonts"), FILE_NAME)
        return if (f.exists() && f.length() > 0) f else null
    }

    /** True when [bytes] begin with a loadable font signature. */
    fun looksLikeFont(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        val b = bytes
        // TrueType: 00 01 00 00 or "true"; OpenType/CFF: "OTTO".
        if (b[0] == 0.toByte() && b[1] == 1.toByte() && b[2] == 0.toByte() && b[3] == 0.toByte()) return true
        val sig = String(bytes, 0, 4, Charsets.US_ASCII)
        return sig == "true" || sig == "OTTO"
    }

    /** Keep [bytes] as the custom font. False (and nothing kept) when not a font. */
    fun save(context: Context, bytes: ByteArray): Boolean {
        if (bytes.size > MAX_BYTES || !looksLikeFont(bytes)) return false
        return runCatching {
            val dir = File(context.filesDir, "fonts").apply { mkdirs() }
            File(dir, FILE_NAME).writeBytes(bytes)
            true
        }.getOrDefault(false)
    }

    /** Forget the custom font (the file goes; the setting is the caller's to reset). */
    fun clear(context: Context) {
        runCatching { file(context)?.delete() }
    }
}
