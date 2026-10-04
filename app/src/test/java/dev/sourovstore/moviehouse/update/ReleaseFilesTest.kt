package dev.sourovstore.moviehouse.update

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties

/**
 * রিলিজের আসল ফাইলগুলো — version.properties আর release/whatsnew.json — মিলে আছে কি না।
 *
 * এই টেস্টটা কাগজের নিয়ম নয়, পাহারা: ভার্সন বাড়িয়ে "কী কী নতুন" লিখতে ভুলে গেলে
 * CI-ই আটকে দেয়, তাই ইউজার কখনো ফাঁকা আপডেট-পাতা দেখবে না।
 */
class ReleaseFilesTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** টেস্ট কোথা থেকে চলছে তার উপর নির্ভর না করে ফাইলটা খুঁজে বের করা। */
    private fun repoFile(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, name)
            if (f.isFile) return f
            dir = dir.parentFile
        }
        throw AssertionError("$name not found from " + File("").absolutePath)
    }

    private val versionCode: Int
        get() = Properties().apply { repoFile("version.properties").inputStream().use { load(it) } }
            .getProperty("versionCode").trim().toInt()

    private val versionName: String
        get() = Properties().apply { repoFile("version.properties").inputStream().use { load(it) } }
            .getProperty("versionName").trim()

    private val doc: WhatsNewDoc
        get() = json.decodeFromString(repoFile("release/whatsnew.json").readText())

    @Test
    fun `whatsnew json is valid and describes the version being built`() {
        val d = doc
        val r = pickRelease(d, versionCode)
        assertNotNull("release/whatsnew.json has no entry for versionCode $versionCode", r)
        assertEquals(versionCode, r!!.versionCode)
        assertEquals("versionName differs between the two files", versionName, r.versionName)
    }

    @Test
    fun `every point says something, and every picture resolves to a url`() {
        val d = doc
        assertTrue("no releases listed", d.releases.isNotEmpty())
        d.releases.forEach { rel ->
            assertTrue("release ${rel.versionCode} has no highlights", rel.highlights.isNotEmpty())
            rel.highlights.forEach { h ->
                assertTrue("empty title in release ${rel.versionCode}", h.title.isNotBlank())
                assertTrue("empty body for '${h.title}'", h.body.isNotBlank())
                if (!h.shot.isNullOrBlank()) {
                    val url = shotUrlFor(d, h)
                    assertNotNull("'${h.title}' names a picture that cannot be turned into a url", url)
                    assertTrue("picture url is not https: $url", url!!.startsWith("https://"))
                }
            }
        }
    }

    @Test
    fun `support links are the owner's own channels`() {
        val d = doc
        assertEquals("https://t.me/moviehouse_release", d.support.telegram)
        assertEquals("https://www.facebook.com/moviehousebangladesh", d.support.facebook)
        assertEquals("https://www.youtube.com/@moviehouse_bd", d.support.youtube)
        assertEquals("https://www.tiktok.com/@moviehouse_bd", d.support.tiktok)
        assertEquals("support@moviehouse.bond", d.support.email)
        assertEquals("https://moviehouse.bond", d.support.website)
    }

    @Test
    fun `releases are listed newest first, so the newest is easy to find`() {
        val codes = doc.releases.map { it.versionCode }
        assertEquals(codes.sortedDescending(), codes)
    }
}
