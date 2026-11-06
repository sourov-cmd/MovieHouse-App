package dev.sourovstore.moviehouse.data

/**
 * WHICH PICTURE A FILM OPENS ON (users via owner, 2026-10-31)
 * =============================================================================
 * *"ভিডিও চালু হতে বেশি সময় নিচ্ছে … ইউজারের ইন্টারনেট অনুযায়ী কোয়ালিটিতে চালু হবে, জোড় করে
 * বেশি কোয়ালিটিতে নয়"*. He is right about the cause. An adaptive (DASH) film opens on the rung
 * the bandwidth meter's first guess allows, and that guess was a fixed 2.5 Mbit/s for every
 * phone — × 0.75 = 1.9 Mbit/s, which is the 1080 rung (≈1.6 Mbit/s). On a 1 Mbit/s line the
 * first 6-second 1080 segment alone takes about ten seconds to arrive, so the film "loads".
 *
 * Now the guess is this phone's own line: the meter's last real estimate, kept separately for
 * Wi-Fi and for mobile data and trusted for three days. A slow line opens on 480/720 and climbs
 * when it can; a fast line opens on 1080 exactly as before. With nothing measured yet, the
 * connection's own advertised rate seeds the guess at half its face value (link rates flatter:
 * a Wi-Fi rate is the negotiated ceiling, not throughput), and only where the system will not
 * say does the old flat 2.5 Mbit/s stay. Only the first seconds change — the quality menu, a chosen quality, Data
 * saver and the Settings ceiling all still win, and non-adaptive MP4 files never read this.
 */
object StartRate {
    const val DEFAULT_BPS = 2_500_000L
    const val MIN_BPS = 600_000L
    const val MAX_BPS = 12_000_000L
    const val TRUST_MS = 3L * 24 * 60 * 60 * 1000

    /** The first guess for a new player, from what this line measured last time. */
    fun initialEstimate(savedBps: Long, savedAtMs: Long, nowMs: Long, linkBps: Long = 0): Long {
        if (savedBps > 0 && savedAtMs > 0) {
            val age = nowMs - savedAtMs
            if (age in 0..TRUST_MS) return savedBps.coerceIn(MIN_BPS, MAX_BPS)
        }
        // Nothing trusted from last time: the connection's own advertised rate, halved,
        // is a better seed than a flat guess that opens a 1 Mbit/s line on the 1080 rung.
        if (linkBps > 0) return (linkBps / 2).coerceIn(MIN_BPS, MAX_BPS)
        return DEFAULT_BPS
    }

    /** Worth keeping: a real measurement, not Media3's own untouched first guess. */
    fun worthSaving(estimateBps: Long, initialBps: Long): Boolean =
        estimateBps > 0 && estimateBps != initialBps
}
