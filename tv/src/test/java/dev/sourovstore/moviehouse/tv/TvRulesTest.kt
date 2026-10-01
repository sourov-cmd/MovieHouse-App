package dev.sourovstore.moviehouse.tv

import dev.sourovstore.moviehouse.data.AppIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TvRulesTest {

    /** gateway/worker.js: APP_UA and appVersion(), copied verbatim. */
    private val appUa = Regex("^MovieHouse-Android/[0-9]")
    private val appVersion = Regex("^MovieHouse-Android/(\\d+)\\.(\\d+)\\.(\\d+)")

    @Test fun tvUserAgentPassesTheLiveGatewayGate() {
        AppIdentity.init("tv", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        val ua = AppIdentity.userAgent
        assertTrue(ua, appUa.containsMatchIn(ua))
        // The recipe version the gateway reads is the shared code's (the phone line), so the TV
        // gets exactly the shelves the phone of the same code gets.
        val m = appVersion.find(ua)!!
        assertEquals(AppIdentity.apiVersionName, m.groupValues.drop(1).joinToString("."))
        assertTrue(ua.endsWith(" TV/" + BuildConfig.VERSION_NAME))
        assertEquals("tv", AppIdentity.extraHeaders()["X-App-Variant"])
    }

    @Test fun memoryTiers() {
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(1024, 192, false))
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(2048, 128, false))
        assertEquals(MemoryProfile.Tier.LOW, MemoryProfile.classify(4096, 256, true))
        assertEquals(MemoryProfile.Tier.NORMAL, MemoryProfile.classify(2048, 192, false))
        assertEquals(MemoryProfile.Tier.HIGH, MemoryProfile.classify(4096, 256, false))
    }

    @Test fun aOneGigBoxNeverBuffersMoreThan24Mb() {
        val p = MemoryProfile(MemoryProfile.Tier.LOW, 1024, 128, true)
        assertEquals(24 shl 20, p.videoBufferBytes)
        assertTrue(p.imageMemoryBytes <= (128L shl 20) / 5)
        assertFalse(p.heroCrossfade)
    }

    @Test fun installsOnBoxesWithoutLeanbackAndShowsOnBothLaunchers() {
        val m = File("src/main/AndroidManifest.xml").readText()
        assertTrue(m.contains("android.software.leanback\" android:required=\"false\""))
        assertTrue(m.contains("android.hardware.touchscreen\" android:required=\"false\""))
        assertTrue(m.contains("android.intent.category.LEANBACK_LAUNCHER"))
        assertTrue(m.contains("android.intent.category.LAUNCHER"))
        assertTrue(m.contains("android:banner=\"@drawable/tv_banner\""))
    }

    /** Found on the lab TV: a bare HTTP data source cannot open the file:// caption copies. */
    @Test fun captionsAreOpenedThroughDefaultDataSource() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/player/TvPlayback.kt").readText()
        assertTrue(src.contains("DefaultDataSource.Factory(ctx, streamFactory("))
        assertFalse(src.contains("DefaultMediaSourceFactory(streamFactory("))
    }

    /** Found on the lab TV: their search refuses perPage above 20 (HTTP 400 LIMIT_EXCEED). */
    @Test fun searchNeverAsksForMoreThanTheOriginAllows() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/SearchScreen.kt").readText()
        Regex("catalogueSearch\\(([^)]*)\\)").findAll(src).forEach { m ->
            assertTrue(m.value, m.groupValues[1].contains("PER_PAGE_MAX"))
        }
        assertTrue(src.contains("catalogueSearch("))
    }

    /** Lab 2026-10-01: a 480P preference opened the Hindi copy while Original was chosen. */
    @Test fun qualityNeverChangesTheLanguageEdition() {
        val src = listOf(
            dev.sourovstore.moviehouse.data.PlaySource(label = "Hindi", url = "h"),
            dev.sourovstore.moviehouse.data.PlaySource(label = "Original Audio", url = "o"),
            dev.sourovstore.moviehouse.data.PlaySource(label = "Spanish (Latin America) dub", url = "s"),
        )
        assertEquals(listOf("o"), dev.sourovstore.moviehouse.tv.player.editionPool(src, null).map { it.url })
        assertEquals(listOf("o"), dev.sourovstore.moviehouse.tv.player.editionPool(src, "Original").map { it.url })
        assertEquals(listOf("h"), dev.sourovstore.moviehouse.tv.player.editionPool(src, "Hindi").map { it.url })
        // A title with one unlabeled edition keeps every copy.
        val plain = listOf(dev.sourovstore.moviehouse.data.PlaySource(url = "a"), dev.sourovstore.moviehouse.data.PlaySource(url = "b"))
        assertEquals(plain, dev.sourovstore.moviehouse.tv.player.editionPool(plain, null))
        // The page offers the episode history says, not the one a Continue-watching card carried.
        val page = File("src/main/java/dev/sourovstore/moviehouse/tv/ui/DetailScreen.kt").readText()
        assertTrue(page.contains("(lastWatchedEpisode(card, season) ?: startEpisode"))
    }

    /** Lab 2026-10-01: S1E3 had no Subtitles button; the phone also asks sibling editions. */
    @Test fun captionsAreGatheredLikeThePhone() {
        val src = File("src/main/java/dev/sourovstore/moviehouse/tv/player/TvPlayback.kt").readText()
        assertTrue(src.contains("gatherCaptions(first, shaped)"))
        assertTrue(src.contains("tried.size >= 3"))
        assertTrue(src.contains("Api.subtitles(type, subsId, season, episode)"))
    }
}
