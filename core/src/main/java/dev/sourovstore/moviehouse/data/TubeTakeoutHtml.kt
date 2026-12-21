package dev.sourovstore.moviehouse.data

import java.net.URLDecoder

/**
 * MH Tube — Google Takeout watch-history.html, read the way Flow reads
 * it (its Takeout HTML reader, rebuilt in our own code): every activity
 * entry sits in an outer-cell block whatever language the archive is
 * in, so entries are split on that markup, never on words. A watch
 * link names the video and title; the channel link after it, inside
 * the same entry and before the next watch link, names the channel.
 * An entry whose caption carries two or more link-less detail blocks
 * is an ad ("From Google Ads" and its kin, in any language) and is
 * skipped. Search links give their query back. The file carries no
 * date we can read in every language, so entries keep Takeout's
 * newest-first order, stamped down from the import moment.
 */
object TubeTakeoutHtml {

    data class Read(
        val watches: List<TubeHistoryEntry>,
        val searches: List<String>,
    )

    private val watchLink = Regex(
        """href="https://(www|music)\.youtube\.com/watch\?v=([\w-]{10,12})"[^>]*?>([^<]+)</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val channelLink = Regex(
        """href="https://(?:www|music)\.youtube\.com/channel/([^"&\s]+)"[^>]*?>([^<]+)</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val searchLink = Regex(
        """href="(https://(?:www|music)\.youtube\.com/(?:results|search)\?[^"]+)"""",
        RegexOption.IGNORE_CASE,
    )
    private val caption = Regex(
        """mdl-typography--caption">(.*?)</div>""",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** Null when the text is not a Takeout activity page at all. */
    fun decode(html: String, now: Long): Read? {
        if ("content-cell" !in html && watchLink.find(html) == null) {
            return null
        }
        val watches = mutableListOf<TubeHistoryEntry>()
        val searches = mutableListOf<String>()
        for (entry in entries(html)) {
            val links = watchLink.findAll(entry).toList()
            if (links.isEmpty() || !isAd(entry)) {
                val channels = channelLink.findAll(entry).toList()
                links.forEachIndexed { index, match ->
                    val end = links.getOrNull(index + 1)?.range?.first
                        ?: entry.length
                    val channel = channels.firstOrNull {
                        it.range.first > match.range.last &&
                            it.range.first < end &&
                            it.range.first - match.range.last < 2_000
                    }
                    val videoId = match.groupValues[2].trim()
                    watches += TubeHistoryEntry(
                        videoId = videoId,
                        title = match.groupValues[3].trim().unescaped(),
                        channelName = channel?.groupValues?.get(2)
                            ?.trim()?.unescaped().orEmpty(),
                        thumbnailUrl = "https://i.ytimg.com/vi/" +
                            videoId + "/hqdefault.jpg",
                        watchedAt = now - watches.size,
                    )
                }
            }
            for (match in searchLink.findAll(entry)) {
                searchQuery(match.groupValues[1].unescaped())
                    ?.let { searches += it }
            }
        }
        return Read(watches, searches)
    }

    private fun entries(html: String): List<String> {
        val starts = mutableListOf<Int>()
        var at = html.indexOf(ENTRY_START)
        while (at >= 0) {
            starts += at
            at = html.indexOf(ENTRY_START, at + ENTRY_START.length)
        }
        if (starts.isEmpty()) return listOf(html)
        val out = mutableListOf<String>()
        if (starts.first() > 0) out += html.substring(0, starts.first())
        starts.forEachIndexed { index, start ->
            val end = starts.getOrNull(index + 1) ?: html.length
            out += html.substring(start, end)
        }
        return out
    }

    private fun isAd(entry: String): Boolean {
        val body = caption.find(entry)?.groupValues?.get(1) ?: return false
        return body.split("<b>").drop(1).count { "<a " !in it } >= 2
    }

    private fun searchQuery(url: String): String? {
        val music = url.contains("://music.youtube.com/", ignoreCase = true)
        val key = when {
            music && "/search?" in url -> "q"
            !music && "/results?" in url -> "search_query"
            else -> return null
        }
        val raw = url.substringAfter('?', "")
            .split('&')
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=') ?: return null
        return runCatching {
            URLDecoder.decode(raw, Charsets.UTF_8.name())
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun String.unescaped(): String =
        replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'")
            .replace("&amp;", "&")

    private const val ENTRY_START = "<div class=\"outer-cell"
}
