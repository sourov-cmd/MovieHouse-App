package dev.sourovstore.moviehouse.download

import android.content.Context
import android.os.StatFs

/**
 * Speed, time left, and how much room this phone actually has.
 * =============================================================================
 * Media3 reports bytes written and a percentage, and nothing else — no speed, no estimate.
 * The big platforms show both, so the shelf works them out here from two things it can
 * measure: the bytes that arrived, and the clock. Nothing is modelled or assumed.
 *
 * The rule that governs this file is the owner's: never state a number that is not real. So
 *  - speed is a smoothed average of measured byte deltas, and is absent until two samples
 *    exist rather than printed as zero,
 *  - the time left is that speed divided into the bytes still missing, and is absent when
 *    the total size is unknown, because an estimate over an unknown total is a guess,
 *  - free space is read from the filesystem the downloads are actually written to, not from
 *    external storage, which can be a different volume with different room.
 */
object TransferRate {

    private const val ALPHA = 0.35
    private const val MIN_GAP_MS = 400L

    private class Sample(var bytes: Long, var atMs: Long, var bps: Double)

    private val samples = HashMap<String, Sample>()

    /**
     * Feed in what the engine reports; get back bytes per second, or null while it is not
     * yet knowable. Called once a second by the shelf, per download in flight.
     */
    @Synchronized
    fun sample(id: String, bytes: Long, nowMs: Long): Double? {
        val prev = samples[id]
        if (prev == null || bytes < prev.bytes) {
            samples[id] = Sample(bytes, nowMs, 0.0)
            return null
        }
        val dt = nowMs - prev.atMs
        if (dt < MIN_GAP_MS) return prev.bps.takeIf { it > 0 }
        val instant = (bytes - prev.bytes) * 1000.0 / dt
        val smoothed = if (prev.bps <= 0.0) instant else prev.bps * (1 - ALPHA) + instant * ALPHA
        prev.bytes = bytes
        prev.atMs = nowMs
        prev.bps = smoothed
        return smoothed.takeIf { it > 0 }
    }

    @Synchronized
    fun forget(id: String) { samples.remove(id) }

    /** "2.4 MB/s", "740 KB/s". Null when there is nothing measured to say. */
    fun rateText(bps: Double?): String? {
        val v = bps ?: return null
        if (v < 1024) return null
        val kb = v / 1024.0
        return if (kb >= 1024) String.format(java.util.Locale.ROOT, "%.1f MB/s", kb / 1024.0)
        else String.format(java.util.Locale.ROOT, "%.0f KB/s", kb)
    }

    /** "about 6 min left", "about 1 h 20 min left". Null when the total is not known. */
    fun etaText(remainingBytes: Long, bps: Double?): String? {
        val v = bps ?: return null
        if (v < 1024 || remainingBytes <= 0) return null
        val secs = (remainingBytes / v).toLong()
        if (secs < 45) return "less than a minute left"
        val mins = ((secs + 30) / 60).toInt()
        if (mins < 60) return "about $mins min left"
        val h = mins / 60
        val m = mins % 60
        return if (m == 0) "about $h h left" else "about $h h $m min left"
    }

    /** How many bytes the volume the downloads live on still has. 0 when unreadable. */
    fun freeBytes(context: Context): Long = runCatching {
        val fs = StatFs(context.filesDir.absolutePath)
        fs.availableBlocksLong * fs.blockSizeLong
    }.getOrDefault(0L)

    /**
     * Enough room for this download plus the breathing space Android itself needs. A phone
     * filled to the last byte misbehaves in ways a viewer would blame on us.
     */
    const val HEADROOM_BYTES = 300L * 1024 * 1024

    fun fitsOnDisk(needBytes: Long?, freeBytes: Long): Boolean {
        if (freeBytes <= 0) return true
        val need = needBytes ?: return freeBytes > HEADROOM_BYTES
        return need + HEADROOM_BYTES <= freeBytes
    }

    /** "12.4 GB free" — the phrase the sheet and the shelf both use. */
    fun freeText(freeBytes: Long): String? = sizeText(freeBytes)?.let { "$it free" }
}
