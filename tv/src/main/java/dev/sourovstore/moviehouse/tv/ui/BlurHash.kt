package dev.sourovstore.moviehouse.tv.ui

import android.graphics.Bitmap
import android.util.LruCache
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.withSign

/**
 * TV copy of the phone's ui/common/BlurHash.kt (kept byte-for-byte in its logic so both apps
 * decode their `cover.thumbnail` the same way; the phone file stays untouched).
 *
 * The picture that is there before the picture arrives.
 * =============================================================================
 * Every catalogue row they publish carries a `cover.thumbnail` — 54 characters that are a
 * 5×5 BlurHash of that poster (verified 2026-09-16 by decoding three of them and looking
 * at the result: a recognisable blurred poster every time, matching the real cover). Their
 * own app is what that field is for, and it is why their grid never shows grey boxes.
 *
 * Ours showed grey boxes, because nothing in the app read the field. Now a card draws the
 * hash immediately — no network, sub-millisecond — and the real poster crossfades over it.
 * That is the whole of the owner's *"ভালো ফিল পাওয়া যাচ্ছে না"* on a slow connection: the page
 * is complete and coloured at once instead of being a grid of holes for a second or two.
 *
 * Decoded at 16×24 (the aspect of a poster) and scaled up by the view: a BlurHash holds no
 * more detail than that, so decoding bigger costs cycles and shows nothing extra. Results
 * are cached — a shelf redraws constantly while scrolling and the same hashes come back.
 */
object BlurHash {

    private const val ALPHABET =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz#$%*+,-.:;=?@[]^_{|}~"

    /** Small: 24 posters on screen at once, each bitmap 16×24 px (1.5 KB). */
    private val cache = LruCache<String, Bitmap>(96)

    /** True when [hash] is the right shape to decode; nothing else is attempted. */
    fun valid(hash: String?): Boolean {
        val h = hash ?: return false
        if (h.length < 6) return false
        if (h.any { it !in ALPHABET }) return false
        val size = value(h.substring(0, 1))
        val nx = size % 9 + 1
        val ny = size / 9 + 1
        return h.length == 4 + 2 * nx * ny
    }

    /**
     * [hash] as a tiny bitmap, or null when it is not a hash we can read.
     *
     * Never throws: a malformed hash is a missing placeholder, not a crash on a home shelf.
     */
    fun bitmap(hash: String?, width: Int = 16, height: Int = 24): Bitmap? {
        val h = hash?.takeIf { valid(it) } ?: return null
        val key = h + ":" + width + "x" + height
        cache.get(key)?.let { return it }
        val made = runCatching { decode(h, width, height) }.getOrNull() ?: return null
        cache.put(key, made)
        return made
    }

    /**
     * THE HASH'S OWN AVERAGE COLOUR — THE FLAT GROUND THEIR BAND IS MADE OF
     * ==========================================================================
     * THE OWNER, 2026-09-21: *“হিরো পোস্টার এখনো ঠিক নাই … পোস্টার REPEAT হয়”*.
     *
     * Measured on his own frames at 720x1560 (the numbers, not an opinion):
     *
     *   MOVIEBOX's band above the artwork — 3 to 19 unique colours across the whole
     *   row, column std 0.07-0.43, high-frequency energy 0.00: a FLAT ground. Its mean
     *   (119.7, 97.0, 74.3) tracks its own artwork's mean (119.7, 90.6, 59), so the
     *   ground is a tint OF the picture — not the picture.
     *
     *   OURS — 106 to 571 unique colours in the same row, column std up to 42.8: the
     *   artwork again. ncc(our band, our art) = +0.47, i.e. the band IS the picture
     *   drawn a second time. That is the repeat he is looking at.
     *
     * A BlurHash's DC term (characters 2..6) is exactly the average colour of the
     * image it was made from, so the flat ground needs no network call and no second
     * decode: it is already in the hash the row shipped with.
     *
     * Returns null for a hash we cannot read, and then the caller uses a plain ground.
     */
    fun averageArgb(hash: String?): Int? {
        val h = hash?.takeIf { valid(it) } ?: return null
        val dc = value(h.substring(2, 6))
        val r = linear(srgb(dc shr 16 and 255))
        val g = linear(srgb(dc shr 8 and 255))
        val b = linear(srgb(dc and 255))
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun value(s: String): Int {
        var v = 0
        for (c in s) v = v * 83 + ALPHABET.indexOf(c)
        return v
    }

    private fun decode(hash: String, width: Int, height: Int): Bitmap {
        val size = value(hash.substring(0, 1))
        val nx = size % 9 + 1
        val ny = size / 9 + 1
        val maxAc = (value(hash.substring(1, 2)) + 1) / 166f
        val colors = Array(nx * ny) { i ->
            if (i == 0) {
                val dc = value(hash.substring(2, 6))
                floatArrayOf(srgb(dc shr 16 and 255), srgb(dc shr 8 and 255), srgb(dc and 255))
            } else {
                val v = value(hash.substring(4 + i * 2, 6 + i * 2))
                floatArrayOf(
                    ac((v / (19 * 19)) / 18f, maxAc),
                    ac(((v / 19) % 19) / 18f, maxAc),
                    ac((v % 19) / 18f, maxAc),
                )
            }
        }
        val pixels = IntArray(width * height)
        // The cosine of each axis is the same for every row/column, so both are computed once.
        val cosX = Array(nx) { i -> FloatArray(width) { x -> cos(PI * x * i / width).toFloat() } }
        val cosY = Array(ny) { j -> FloatArray(height) { y -> cos(PI * y * j / height).toFloat() } }
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0f; var g = 0f; var b = 0f
                for (j in 0 until ny) {
                    for (i in 0 until nx) {
                        val basis = cosX[i][x] * cosY[j][y]
                        val c = colors[i + j * nx]
                        r += c[0] * basis; g += c[1] * basis; b += c[2] * basis
                    }
                }
                pixels[y * width + x] =
                    (0xFF shl 24) or (linear(r) shl 16) or (linear(g) shl 8) or linear(b)
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun ac(v: Float, maxAc: Float): Float {
        val x = v * 2f - 1f
        return (abs(x).pow(2f).withSign(x)) * maxAc
    }

    private fun srgb(v: Int): Float {
        val x = v / 255f
        return if (x <= 0.04045f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)
    }

    private fun linear(v: Float): Int {
        val x = v.coerceIn(0f, 1f)
        val out = if (x <= 0.0031308f) x * 12.92f * 255f + 0.5f
        else (1.055f * x.pow(1f / 2.4f) - 0.055f) * 255f + 0.5f
        return out.toInt().coerceIn(0, 255)
    }
}
