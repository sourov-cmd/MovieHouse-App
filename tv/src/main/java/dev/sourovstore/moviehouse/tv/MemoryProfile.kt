package dev.sourovstore.moviehouse.tv

import android.app.ActivityManager
import android.content.Context

/**
 * HOW MUCH THIS BOX CAN AFFORD (2026-10-01, owner: "স্মার্ট টিভিতে সাধারণত প্রসেসর দুর্বল হয়
 * এবং ১-২ জিবি র‍্যাম থাকে")
 * -----------------------------------------------------------------------------------------
 * The owner is right about the market: most TVs and boxes here have 1–2 GB of RAM, of which
 * the app is allowed a heap of 96–256 MB (`memoryClass`). The two things that eat memory in
 * a streaming app are decoded posters and the video buffer, so both are sized from the box's
 * real numbers, read once at start-up, instead of from a phone's defaults:
 *
 *  - LOW   (≤ 1.5 GB RAM, or the system says low-RAM, or heap ≤ 128 MB)
 *  - NORMAL (≤ 3 GB)
 *  - HIGH  (more)
 *
 * Every number below is a ceiling, never a target: Coil and ExoPlayer only use what they need.
 * Media3's own default video buffer is 2000 × 64 KB = 128 MB when sized by bytes, which on a
 * 1 GB box is enough to get the process killed in the middle of a film; that is why
 * [videoBufferBytes] exists at all.
 */
data class MemoryProfile(
    val tier: Tier,
    val totalRamMb: Long,
    val heapMb: Int,
    val lowRamFlag: Boolean,
) {
    enum class Tier { LOW, NORMAL, HIGH }

    /** Decoded-poster cache in RAM (Coil). Hardware bitmaps keep the pixels off the Java heap. */
    val imageMemoryBytes: Long
        get() = when (tier) {
            Tier.LOW -> 16L shl 20
            Tier.NORMAL -> 32L shl 20
            Tier.HIGH -> 64L shl 20
        }.coerceAtMost(heapMb.toLong() * (1L shl 20) / 5)

    /** Posters on disk: a second visit to a shelf costs no network and no waiting. */
    val imageDiskBytes: Long
        get() = when (tier) {
            Tier.LOW -> 80L shl 20
            Tier.NORMAL -> 160L shl 20
            Tier.HIGH -> 250L shl 20
        }

    /** The hard byte ceiling for the video buffer (see the note above). */
    val videoBufferBytes: Int
        get() = when (tier) {
            Tier.LOW -> 24 shl 20
            Tier.NORMAL -> 48 shl 20
            Tier.HIGH -> 96 shl 20
        }

    /** How far ahead the player reads, in ms (min, max). */
    val bufferMinMs: Int get() = if (tier == Tier.LOW) 15_000 else 20_000
    val bufferMaxMs: Int get() = when (tier) { Tier.LOW -> 30_000; Tier.NORMAL -> 50_000; Tier.HIGH -> 60_000 }

    /** Kept behind the play head so a -10 s press is instant. Small on a small box. */
    val backBufferMs: Int get() = if (tier == Tier.LOW) 10_000 else 30_000

    /** How many items one shelf keeps loaded before it stops asking for more pages. */
    val maxItemsPerShelf: Int get() = if (tier == Tier.LOW) 120 else 300

    /** The big background picture behind the focused card is a luxury on a weak box. */
    val heroCrossfade: Boolean get() = tier != Tier.LOW

    fun describe(): String = "tier=$tier ram=${totalRamMb}MB heap=${heapMb}MB lowRam=$lowRamFlag " +
        "img=${imageMemoryBytes shr 20}MB disk=${imageDiskBytes shr 20}MB video=${videoBufferBytes shr 20}MB"

    companion object {
        @Volatile var current: MemoryProfile = MemoryProfile(Tier.NORMAL, 2048, 192, false)
            private set

        fun init(ctx: Context): MemoryProfile {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val totalMb = mi.totalMem shr 20
            val heap = am.memoryClass
            val low = am.isLowRamDevice
            val tier = classify(totalMb, heap, low)
            return MemoryProfile(tier, totalMb, heap, low).also { current = it }
        }

        fun classify(totalRamMb: Long, heapMb: Int, lowRamFlag: Boolean): Tier = when {
            lowRamFlag || totalRamMb <= 1536 || heapMb <= 128 -> Tier.LOW
            totalRamMb <= 3072 -> Tier.NORMAL
            else -> Tier.HIGH
        }
    }
}
