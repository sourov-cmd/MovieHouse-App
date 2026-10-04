package dev.sourovstore.moviehouse.site

import dev.sourovstore.moviehouse.data.SiteDocs
import dev.sourovstore.moviehouse.data.SiteDocs.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The legal pages as the app reads them, against saved copies of the LIVE pages
 * (moviehouse.bond, fetched 2026-10-03). A site edit that changed the shape fails here.
 */
class SiteDocsTest {

    private fun page(name: String): String =
        javaClass.classLoader!!.getResourceAsStream("site/$name.html")!!.bufferedReader().readText()

    private fun titled(name: String, title: String): List<SiteDocs.Block> {
        val b = SiteDocs.parse(page(name))
        assertTrue("$name: too few blocks (${b.size})", b.size > 10)
        assertEquals(Kind.TITLE, b.first().kind)
        assertEquals(title, b.first().text)
        // No tag, no entity, no kicker survives the reduction.
        b.forEach {
            assertFalse("tag in '${it.text}'", it.text.contains('<'))
            assertFalse("entity in '${it.text}'", Regex("&[a-z#0-9]+;").containsMatchIn(it.text))
            assertFalse("kicker leaked", it.text == "Legal" || it.text == "About")
        }
        return b
    }

    @Test fun privacyPolicy() {
        val b = titled("privacy", "Privacy Policy")
        assertEquals(Kind.NOTE, b[1].kind)
        assertTrue(b[1].text.startsWith("Last updated"))
        val h2 = b.filter { it.kind == Kind.H2 }.map { it.text }
        assertTrue(h2.toString(), h2.containsAll(listOf("What we collect", "What we do not do", "Your choices", "Contact")))
        assertTrue(b.any { it.kind == Kind.H3 && it.text == "Account" })
        assertTrue(b.any { it.kind == Kind.LI && it.text.startsWith("No advertising") })
        // A paragraph with an inline link reads as plain words.
        assertTrue(b.any { it.kind == Kind.P && it.text == "support@moviehouse.bond" })
    }

    @Test fun termsOfUse() {
        val b = titled("terms", "Terms of Use")
        val h2 = b.filter { it.kind == Kind.H2 }.map { it.text }
        assertEquals(10, h2.size)
        assertEquals("1. Who may use the Service", h2.first())
        assertEquals("10. Contact", h2.last())
        // The <strong>/<a> inside a list item are folded into its words.
        assertTrue(b.any { it.kind == Kind.LI && it.text.startsWith("copy, modify, decompile") })
    }

    @Test fun copyright() {
        val b = titled("copyright", "Copyright")
        assertTrue(b.any { it.kind == Kind.H2 && it.text == "Sending a notice" })
        assertTrue(b.count { it.kind == Kind.LI } >= 6)
    }

    @Test fun about() {
        val b = titled("about", "About MovieHouse")
        assertTrue(b.any { it.kind == Kind.H2 && it.text == "Where it runs" })
        // <strong>Android phones and tablets</strong> running … → one line of words.
        assertTrue(b.any { it.kind == Kind.LI && it.text.startsWith("Android phones and tablets running Android 7.0") })
    }

    @Test fun noMainMeansNothing() {
        assertEquals(emptyList<SiteDocs.Block>(), SiteDocs.parse("<html><body><p>x</p></body></html>"))
    }

    @Test fun entitiesAndWhitespace() {
        assertEquals("Terms & \"quotes\" — fine", SiteDocs.clean("Terms &amp;\n  <b>\"quotes\"</b> &#8212; fine "))
    }
}
