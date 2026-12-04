package dev.sourovstore.moviehouse.data

/**
 * A SUBTITLE FILE FROM THE VIEWER'S OWN PHONE, AND ITS TIMING (users via owner, 2026-10-31)
 * =============================================================================
 * *"নিজের Subtitle এড করার সিস্টেম থাকলে বেশি ভালো হতো"*. The viewer picks a .srt, .vtt, .ass
 * or .ssa file from the phone; it is read once, turned into WEBVTT, written beside the other
 * captions in the app's cache and attached exactly like a downloaded one — so it plays with the
 * film, offline too, and nothing is uploaded anywhere.
 *
 * A file made for another release is often a second or two early or late, so the player also
 * offers a timing shift. With a shift the captions are drawn from this file's own cues at
 * (position − shift) — no reload, no rebuffer, and it works both ways (earlier and later), which
 * delaying the player's own cue events could not do.
 *
 * Pure text in, text out: no Android here, so all of it is checked by unit tests.
 */
object LocalSubs {
    /**
     * Larger than any real caption file; refuses a film picked by mistake.
     * 15 MB since fix round 5 (owner, 2026-12-04): a plain caption is ~2 MB at
     * the very most, but anime .ass files with fonts embedded can pass 6 MB —
     * the cap is accident protection, never a wall a real caption can hit.
     */
    const val MAX_BYTES = 15 * 1024 * 1024

    data class TimedCue(val startMs: Long, val endMs: Long, val text: String)

    /** Strict UTF-8 first, then the legacy code pages captions still ship in. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        val utf8 = String(bytes, Charsets.UTF_8)
        if (!utf8.contains('\uFFFD')) return utf8.removePrefix("\uFEFF")
        for (name in listOf("windows-1256", "windows-1251", "windows-1252", "ISO-8859-1")) {
            val cs = runCatching { charset(name) }.getOrNull() ?: continue
            val t = String(bytes, cs)
            if (!t.contains('\uFFFD')) return t
        }
        return utf8
    }

    /** WEBVTT for an SRT, VTT, ASS or SSA text; null when it is not a caption file at all. */
    fun toVtt(raw: String): String? {
        val text = raw.removePrefix("\uFEFF")
        if (looksLikeAss(text)) return assToVtt(text)
        return SubtitleCache.toVtt(text)
    }

    fun looksLikeAss(text: String): Boolean =
        text.contains("[Events]", ignoreCase = true) && text.contains("Dialogue:", ignoreCase = true)

    /** ASS/SSA "Dialogue:" lines → WEBVTT. Style overrides ({\i1}, {\pos(..)}) are dropped, \N is a line break. */
    fun assToVtt(text: String): String? {
        var fields: List<String>? = null
        var inEvents = false
        val out = StringBuilder("WEBVTT\n\n")
        var n = 0
        for (rawLine in text.replace("\r", "").lines()) {
            val line = rawLine.trim()
            if (line.startsWith("[")) { inEvents = line.equals("[Events]", true); continue }
            if (!inEvents) continue
            if (line.startsWith("Format:", true)) {
                fields = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                continue
            }
            if (!line.startsWith("Dialogue:", true)) continue
            val f = fields ?: listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
            val parts = line.substringAfter(':').split(',', limit = f.size)
            if (parts.size < f.size) continue
            val start = assTime(parts[f.indexOf("start").coerceAtLeast(0)].trim()) ?: continue
            val end = assTime(parts[f.indexOf("end").coerceAtLeast(0)].trim()) ?: continue
            val body = parts[f.indexOf("text").takeIf { it >= 0 } ?: (f.size - 1)]
                .replace(Regex("""\{[^}]*\}"""), "")
                .replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ")
                .trim()
            if (body.isEmpty() || end <= start) continue
            out.append(vttTime(start)).append(" --> ").append(vttTime(end)).append('\n').append(body).append("\n\n")
            n++
        }
        return if (n == 0) null else out.toString()
    }

    /** "0:01:02.50" → 62500 ms. */
    fun assTime(t: String): Long? {
        val m = Regex("""^(\d+):(\d{1,2}):(\d{1,2})[.,](\d{1,3})$""").find(t) ?: return null
        val (h, mi, s, frac) = m.destructured
        val ms = when (frac.length) { 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.toLong() }
        return ((h.toLong() * 60 + mi.toLong()) * 60 + s.toLong()) * 1000 + ms
    }

    fun vttTime(ms: Long): String {
        val v = ms.coerceAtLeast(0)
        val h = v / 3_600_000; val m = (v / 60_000) % 60; val s = (v / 1000) % 60; val r = v % 1000
        return String.format(java.util.Locale.ROOT, "%02d:%02d:%02d.%03d", h, m, s, r)
    }

    /** "00:01:02.500" or "01:02.500" → ms. */
    fun vttMs(t: String): Long? {
        val m = Regex("""^(?:(\d+):)?(\d{1,2}):(\d{1,2})[.,](\d{1,3})""").find(t.trim()) ?: return null
        val h = m.groupValues[1].ifEmpty { "0" }.toLong()
        val frac = m.groupValues[4]
        val ms = when (frac.length) { 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.toLong() }
        return ((h * 60 + m.groupValues[2].toLong()) * 60 + m.groupValues[3].toLong()) * 1000 + ms
    }

    private val TAGS = Regex("""<[^>]+>""")

    /** The cues of a WEBVTT text, in start order. */
    fun parseVtt(vtt: String): List<TimedCue> {
        val cues = ArrayList<TimedCue>()
        val blocks = vtt.replace("\r", "").split(Regex("\n\\s*\n"))
        for (b in blocks) {
            val lines = b.lines()
            val ti = lines.indexOfFirst { it.contains("-->") }
            if (ti < 0) continue
            val (a, z) = lines[ti].split("-->").let { it[0] to it.getOrElse(1) { "" } }
            val s = vttMs(a) ?: continue
            val e = vttMs(z.trim().substringBefore(' ')) ?: continue
            val text = lines.drop(ti + 1).joinToString("\n").replace(TAGS, "").trim()
            if (text.isNotEmpty() && e > s) cues.add(TimedCue(s, e, text))
        }
        cues.sortBy { it.startMs }
        return cues
    }

    /** Every cue showing at [positionMs], joined by line breaks; "" when none. */
    fun textAt(cues: List<TimedCue>, positionMs: Long): String {
        if (cues.isEmpty() || positionMs < 0) return ""
        // Last cue that starts at or before the position, then walk back over any still showing.
        var lo = 0; var hi = cues.size - 1; var at = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (cues[mid].startMs <= positionMs) { at = mid; lo = mid + 1 } else hi = mid - 1
        }
        if (at < 0) return ""
        val showing = ArrayList<String>(2)
        var i = at
        var looked = 0
        while (i >= 0 && looked < 40) {
            val c = cues[i]
            if (positionMs < c.endMs) showing.add(0, c.text)
            i--; looked++
        }
        return showing.joinToString("\n")
    }

    /** "+1.5 s", "−0.5 s", "0.0 s" — the timing row's label. */
    fun delayLabel(ms: Long): String {
        val s = String.format(java.util.Locale.ROOT, "%.1f", kotlin.math.abs(ms) / 1000.0)
        return when { ms > 0 -> "+$s s"; ms < 0 -> "−$s s"; else -> "0.0 s" }
    }

    /** Is this file name one we read? */
    fun isCaptionName(name: String?): Boolean {
        val n = name?.lowercase() ?: return true   // some pickers give no name: judge by content
        return n.endsWith(".srt") || n.endsWith(".vtt") || n.endsWith(".ass") || n.endsWith(".ssa") || n.endsWith(".txt") || !n.contains('.')
    }
}
