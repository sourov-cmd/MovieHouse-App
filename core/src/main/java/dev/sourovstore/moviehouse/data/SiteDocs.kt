package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * THE LEGAL PAGES, READ INSIDE THE APP (owner, 2026-10-03)
 * =============================================================================================
 * Privacy Policy, Terms of Use and Copyright are written once, on moviehouse.bond, and the
 * apps show THAT text — not a second copy that would drift the first time the site is edited.
 * The page is fetched and reduced to its blocks (headings, paragraphs, bullets), then drawn
 * in the app's own type, dark, with no site header or footer: on a TV there may be no
 * browser at all, and on a phone a web page inside the app would look like a web page.
 *
 * The reduction is a pure function over the page's `<main>` ([parse]) and is tested against
 * saved copies of the live pages, so a site edit that changed the shape would fail a test
 * rather than show a half-page.
 */
object SiteDocs {

    enum class Page(val url: String, val title: String) {
        PRIVACY(Site.PRIVACY, "Privacy Policy"),
        TERMS(Site.TERMS, "Terms of Use"),
        COPYRIGHT(Site.COPYRIGHT, "Copyright"),
        ABOUT(Site.ABOUT, "About MovieHouse"),
    }

    enum class Kind { TITLE, NOTE, H2, H3, P, LI }

    data class Block(val kind: Kind, val text: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val cache = HashMap<Page, List<Block>>()

    /** The page's blocks, from memory after the first read; null when it cannot be fetched. */
    suspend fun load(page: Page): List<Block>? {
        synchronized(cache) { cache[page]?.let { return it } }
        val blocks = withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder().url(page.url).header("User-Agent", AppIdentity.userAgent).build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) throw IllegalStateException("HTTP " + res.code)
                    parse(res.body.string())
                }
            }.getOrNull()
        }?.takeIf { it.isNotEmpty() }
        if (blocks != null) synchronized(cache) { cache[page] = blocks }
        return blocks
    }

    private val TAG = Regex("<(h1|h2|h3|p|li)(\\s[^>]*)?>(.*?)</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val ANY_TAG = Regex("<[^>]+>")
    private val WS = Regex("\\s+")

    /** The page's `<main>` reduced to blocks, in order. Empty when there is no `<main>`. */
    fun parse(html: String): List<Block> {
        val start = html.indexOf("<main")
        val end = html.indexOf("</main>", startIndex = if (start < 0) 0 else start)
        if (start < 0 || end < 0) return emptyList()
        val main = html.substring(start, end)
        val out = ArrayList<Block>()
        for (m in TAG.findAll(main)) {
            val tag = m.groupValues[1]
            val attrs = m.groupValues[2]
            val text = clean(m.groupValues[3])
            if (text.isEmpty()) continue
            // The small "Legal" / "About" label above the title is navigation, not content.
            if (tag == "p" && attrs.contains("kicker")) continue
            val kind = when (tag) {
                "h1" -> Kind.TITLE
                "h2" -> Kind.H2
                "h3" -> Kind.H3
                "li" -> Kind.LI
                else -> if (attrs.contains("text-mh-muted") && text.startsWith("Last updated")) Kind.NOTE else Kind.P
            }
            out.add(Block(kind, text))
        }
        return out
    }

    /** Inner tags dropped, entities decoded, whitespace folded. */
    fun clean(inner: String): String = decode(inner.replace(ANY_TAG, "")).replace(WS, " ").trim()

    private fun decode(s: String): String = s
        .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'")
        .replace("&nbsp;", " ").replace("&#160;", " ")
        .replace(Regex("&#(\\d+);")) { it.groupValues[1].toIntOrNull()?.let { c -> String(Character.toChars(c)) } ?: it.value }
        .replace(Regex("&#x([0-9a-fA-F]+);")) { it.groupValues[1].toIntOrNull(16)?.let { c -> String(Character.toChars(c)) } ?: it.value }

    /** Test seam. */
    fun clearForTest() = synchronized(cache) { cache.clear() }
}
