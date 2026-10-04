package dev.sourovstore.moviehouse.site

import dev.sourovstore.moviehouse.data.SupportLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportLinksTest {

    @Test fun defaultsAreTheVerifiedChannels() {
        val d = SupportLinks.DEFAULT
        assertEquals("https://t.me/moviehouse_release", d.telegram)
        assertEquals("https://www.facebook.com/moviehousebangladesh", d.facebook)
        assertEquals("https://www.youtube.com/@moviehouse_bd", d.youtube)
        assertEquals("https://www.tiktok.com/@moviehouse_bd", d.tiktok)
        assertEquals("support@moviehouse.bond", d.email)
        assertEquals("mailto:support@moviehouse.bond", d.emailUrl)
        listOf(d.telegram, d.facebook, d.youtube, d.tiktok, d.email, d.website, d.privacy, d.terms, d.copyright)
            .forEach { assertTrue(it, it.isNotBlank()) }
        // The dead pair of 1.2.39 is gone for good.
        listOf(d.telegram, d.facebook).forEach { assertTrue(it, !it.contains("moviehousebdpro")) }
    }

    @Test fun serverOverridesOnlyWhatItNames() {
        val over = SupportLinks(telegram = "https://t.me/other", youtube = "  ", email = "")
        val r = SupportLinks.DEFAULT.overlaid(over)
        assertEquals("https://t.me/other", r.telegram)
        assertEquals(SupportLinks.DEFAULT.youtube, r.youtube)
        assertEquals(SupportLinks.DEFAULT.email, r.email)
        assertEquals(SupportLinks.DEFAULT.facebook, r.facebook)
        assertEquals(SupportLinks.DEFAULT, SupportLinks.DEFAULT.overlaid(null))
    }

    @Test fun handles() {
        val d = SupportLinks.DEFAULT
        assertEquals("t.me/moviehouse_release", d.handle(d.telegram))
        assertEquals("youtube.com/@moviehouse_bd", d.handle(d.youtube))
        assertEquals("moviehouse.bond", d.handle(d.website))
    }
}
