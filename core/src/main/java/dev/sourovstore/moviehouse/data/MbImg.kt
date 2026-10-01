package dev.sourovstore.moviehouse.data

/**
 * Ask the picture host for the size we are actually going to draw.
 * =============================================================================
 * The owner's report, 2026-09-16: *"App এ ঢুকলে পোস্টারগুলো লোড হতেই যে সময় নেয় এভাবে ইউজার
 * ব্যাবহার করতেই চাইবে না"* — and, on a slow connection, the page barely fills at all. He is
 * right, and this file is the whole cause and the whole cure.
 *
 * WHAT WAS MEASURED (2026-09-16, live, on the Indian tab's first thirty posters)
 * -----------------------------------------------------------------------------
 * Every catalogue row states its own cover's `size`, and those covers are masters: 130 KB
 * to 330 KB each, some of them 1080×1609. We were downloading them untouched to draw a
 * 108 dp card. Thirty posters cost **4,435,586 bytes** and 1,560 ms of wall time.
 *
 * Their picture host is Alibaba OSS, and it resizes on demand. Measured, in this order —
 * `imageMogr2` (Qiniu), `imageView2`, and a plain `?w=` are all **ignored** and return the
 * master; only the OSS spelling is honoured:
 *
 *     ?x-oss-process=image/resize,w_324/format,webp/quality,q_82
 *
 * The same thirty posters then cost **615,584 bytes** and 320 ms — 7.2× fewer bytes for a
 * card that is 324 px wide on a 3× phone. Their own banners (3840×2160, ~1 MB each) come
 * down 3.5× at `w_1080/q_84`. The first request for a size the host has never made takes
 * about three seconds while it generates it, and every phone afterwards gets it from their
 * edge — which is why the widths here are a short fixed list rather than the exact pixel
 * width of whatever screen asked, so all our viewers share the same few variants.
 *
 * RULES
 *  - Only their own hosts are touched. A TMDB or a legacy-source URL is returned unchanged,
 *    because appending an OSS instruction to a host that does not know it can only break a
 *    picture that works today. (The older sources come back with one recipe flag — see
 *    Sources.legacy — so their images must keep working.)
 *  - A URL that already carries an `x-oss-process` is left alone.
 *  - Anything unexpected returns the original URL. A picture must never be lost to this.
 */
object MbImg {

    /**
     * Their picture host, and only theirs.
     *
     * Measured 2026-09-16 across five of their tab pages and a search page — 2,915 image
     * URLs — every single one is on `pbcdn.aoneroom.com` (covers, banners) or
     * `pacdn.aoneroom.com` (avatars). Both honour the OSS instruction: a 1,058,660-byte
     * banner came back as 7,464 bytes of webp, a 151,141-byte avatar as 7,312. Nothing
     * else is listed here, because a host that was not measured must not be guessed at.
     */
    private val HOSTS = listOf("aoneroom.com")

    /**
     * The widths we ever ask for. Kept few and fixed on purpose: a variant is generated
     * once per width for everybody, so five widths stay warm and a hundred would not.
     */
    private val RUNGS = intArrayOf(180, 240, 324, 480, 720, 1080, 1440)

    fun own(url: String?): Boolean {
        val u = url ?: return false
        val host = host(u) ?: return false
        return HOSTS.any { host == it || host.endsWith(".$it") }
    }

    private fun host(url: String): String? {
        val at = url.indexOf("://")
        if (at < 0) return null
        val rest = url.substring(at + 3)
        val end = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val h = if (end < 0) rest else rest.substring(0, end)
        return h.substringAfter('@').substringBefore(':').lowercase().ifBlank { null }
    }

    /** The rung at or above [want], so a card is never drawn from fewer pixels than it has. */
    fun rung(want: Int): Int = RUNGS.firstOrNull { it >= want } ?: RUNGS.last()

    /**
     * [url] asked for at [width] device pixels, webp, at [quality].
     *
     * Returns [url] untouched when it is not one of theirs, is already processed, or is
     * blank — the caller can always pass whatever it has.
     */
    fun sized(url: String?, width: Int, quality: Int = 82): String? {
        val u = url?.takeIf { it.isNotBlank() } ?: return url
        if (!own(u)) return u
        if (u.contains("x-oss-process")) return u
        // A gif cover animates; resizing it to webp would freeze it.
        if (u.substringBefore('?').endsWith(".gif", ignoreCase = true)) return u
        val w = rung(width)
        val sep = if (u.contains('?')) '&' else '?'
        return u + sep + "x-oss-process=image/resize,w_" + w +
            "/format,webp/quality,q_" + quality.coerceIn(60, 95)
    }

    /** A poster on a shelf or a grid: 108–124 dp on a phone, so 324 px covers 3× screens. */
    fun poster(url: String?): String? = sized(url, 324)

    /** A poster drawn large — the detail page's own artwork, a hero's portrait fallback. */
    fun posterBig(url: String?): String? = sized(url, 720, 84)

    /** A thumbnail: history rows, download rows, notifications, a clip's title card. */
    fun thumb(url: String?): String? = sized(url, 180)

    /** A full-width picture: the billboard, a detail backdrop, a clip's own cover. */
    fun wide(url: String?): String? = sized(url, 1080, 84)
}
