package dev.sourovstore.moviehouse.site

import dev.sourovstore.moviehouse.data.Platforms
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** The compiled fallback IS the published file, field for field. */
    @Test fun fallbackMatchesThePublishedFile() {
        val text = javaClass.classLoader!!.getResourceAsStream("site/platforms.json")!!.bufferedReader().readText()
        val published = json.decodeFromString<Platforms.Catalog>(text)
        assertEquals(published, Platforms.FALLBACK)
    }

    @Test fun thePhoneDoesNotAdvertiseThePhoneAndTheTvNotTheTv() {
        val all = Platforms.FALLBACK.platforms
        val onPhone = Platforms.visible(all, "android")
        val onTv = Platforms.visible(all, "tv")
        assertTrue(onPhone.none { it.id == "android" })
        assertTrue(onPhone.any { it.id == "tv" })
        assertTrue(onTv.none { it.id == "tv" })
        assertTrue(onTv.any { it.id == "android" })
        // Available first, then the rest in the file's order.
        assertEquals("tv", onPhone.first().id)
        assertEquals(listOf("ios", "windows", "macos", "linux", "web"), onPhone.drop(1).map { it.id })
        assertEquals(7, all.size)
    }

    @Test fun everyPlatformIsComplete() {
        Platforms.FALLBACK.platforms.forEach { p ->
            assertTrue(p.id, p.id.isNotBlank() && p.name.isNotBlank() && p.app.isNotBlank() && p.icon.isNotBlank())
            assertTrue(p.id, p.status == "available" || p.status == "soon")
            if (p.available) {
                assertTrue(p.id, p.image.startsWith("https://moviehouse.bond/app/img/"))
                assertTrue(p.id, p.download.startsWith("https://moviehouse.bond/api/dl?app="))
                assertTrue(p.id, p.install.size == 3 && p.latest.isNotBlank() && p.frame.isNotBlank())
            }
        }
    }

    @Test fun versionLineComesFromTheSite() {
        val tv = Platforms.FALLBACK.platforms.first { it.id == "tv" }
        Platforms.setForTest(l = null)
        assertNull(Platforms.versionLine(tv))
        Platforms.setForTest(l = Platforms.Latest(ok = true, tv = Platforms.AppLatest(4, "1.2.1", "", 4_039_911)))
        assertEquals("1.2.1 · 3.9 MB", Platforms.versionLine(tv))
        Platforms.setForTest(l = Platforms.Latest(ok = true, tv = Platforms.AppLatest(5, "1.3.0", "", 12_345_678)))
        assertEquals("1.3.0 · 11 MB", Platforms.versionLine(tv))
        val ios = Platforms.FALLBACK.platforms.first { it.id == "ios" }
        assertNull(Platforms.versionLine(ios))
    }

    @Test fun theServerFileCanFlipAPlatformOn() {
        val text = """{"version":2,"platforms":[{"id":"web","name":"Web browser","app":"moviehouse.cyou","status":"available","icon":"globe","image":"https://moviehouse.bond/app/img/web-home.webp","frame":"desktop"}]}"""
        val c = json.decodeFromString<Platforms.Catalog>(text)
        assertEquals(1, c.platforms.size)
        assertTrue(c.platforms[0].available)
        assertEquals("desktop", c.platforms[0].frame)
    }
}
