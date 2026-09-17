package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/**
 * THE SHORTS A VIEWER HERE IS SHOWN FIRST (owner, 2026-09-17 and 2026-09-18)
 * =============================================================================
 * *"আমাদের এখনো কিন্তু শর্ট ভিডিওতে অন্য ভাষার শর্টসগুলো আসতেছে এগুলো দেশ অনুযায়ী কাজ করার কথা
 * না বলেন।"*
 *
 * The country filter works and was already being sent; what was still wrong was the order
 * things were asked in, and the two pieces of that order which can be tested without a
 * network are here: the language value their rows carry is normalised the same way whether
 * it arrives as `bn` or as "Bengali", and the ordering that puts a viewer's own language
 * first keeps everything else exactly as the library gave it.
 *
 * The per-country counts these numbers rest on were measured on 2026-09-18 and are written
 * down in MbRegion.
 */
class ClipsOrderTest {

    @Test
    fun `their language field is read in both spellings`() {
        assertEquals("bn", MbRegion.language("bn"))
        assertEquals("bn", MbRegion.language("Bengali"))
        assertEquals("bn", MbRegion.language(" bangla "))
        assertEquals("en", MbRegion.language("English"))
        assertEquals("hi", MbRegion.language("hi"))
        // Nothing published means nothing guessed.
        assertEquals("", MbRegion.language(""))
        assertEquals("", MbRegion.language(null))
        assertEquals("", MbRegion.language("Klingon"))
    }

    @Test
    fun `the viewer's own language comes from the phone`() {
        assertEquals("bn", MbRegion.languageCode(Locale.Builder().setLanguage("bn").setRegion("BD").build()))
        assertEquals("hi", MbRegion.languageCode(Locale.Builder().setLanguage("hi").setRegion("IN").build()))
    }

    @Test
    fun `only the countries measured to hold shorts are read after the local one`() {
        assertEquals(listOf("India", "Pakistan"), MbRegion.neighbours("Bangladesh"))
        assertEquals(listOf("India"), MbRegion.neighbours("Nepal"))
        // Somewhere with no measured neighbour goes straight on to the global section.
        assertEquals(emptyList<String>(), MbRegion.neighbours("United States"))
        assertEquals(emptyList<String>(), MbRegion.neighbours(""))
    }

    @Test
    fun `speakers first keeps every row and every other row's order`() {
        val rows = listOf("hi" to 1, "bn" to 2, "" to 3, "hi" to 4, "Bengali" to 5, "ta" to 6)
        val out = MbRegion.speakersFirst(rows, "bn") { it.first }
        assertEquals(listOf(2, 5, 1, 3, 4, 6), out.map { it.second })
        // Nothing is dropped and nothing is duplicated.
        assertEquals(rows.size, out.size)
        assertEquals(rows.toSet(), out.toSet())
    }

    @Test
    fun `an unknown viewer language changes nothing at all`() {
        val rows = listOf("hi" to 1, "bn" to 2, "en" to 3)
        assertEquals(rows, MbRegion.speakersFirst(rows, "") { it.first })
    }
}
