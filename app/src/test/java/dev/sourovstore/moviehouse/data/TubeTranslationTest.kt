package dev.sourovstore.moviehouse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TubeTranslationTest {
    @Test
    fun normalizeUrlTakesHttpsAndLocalHttpOnly() {
        assertEquals(
            "https://translate.example.com/",
            tubeNormalizeTranslationUrl("translate.example.com"),
        )
        assertEquals(
            "https://translate.example.com/",
            tubeNormalizeTranslationUrl("https://translate.example.com"),
        )
        assertEquals(
            "http://192.168.1.5:5000/",
            tubeNormalizeTranslationUrl("http://192.168.1.5:5000"),
        )
        assertEquals(
            "http://localhost:5000/",
            tubeNormalizeTranslationUrl("http://localhost:5000"),
        )
        assertNull(tubeNormalizeTranslationUrl("http://translate.example.com"))
        assertNull(tubeNormalizeTranslationUrl("https://user@translate.example.com"))
        assertNull(tubeNormalizeTranslationUrl("https://translate.example.com/?x=1"))
        assertNull(tubeNormalizeTranslationUrl(""))
        assertNull(tubeNormalizeTranslationUrl("ftp://translate.example.com"))
    }

    @Test
    fun targetCodesFollowEachServer() {
        assertEquals(
            "bn",
            tubeTranslationTargetCode("bn", TubeTranslationServerType.LIBRETRANSLATE),
        )
        assertEquals(
            "zt",
            tubeTranslationTargetCode("zh-TW", TubeTranslationServerType.LIBRETRANSLATE),
        )
        assertEquals(
            "zh_HANT",
            tubeTranslationTargetCode("zh-HK", TubeTranslationServerType.LINGVA),
        )
        assertEquals(
            "he",
            tubeTranslationTargetCode("iw", TubeTranslationServerType.LIBRETRANSLATE),
        )
        assertEquals(
            "iw",
            tubeTranslationTargetCode("iw", TubeTranslationServerType.LINGVA),
        )
        assertEquals(
            "tl",
            tubeTranslationTargetCode("fil", TubeTranslationServerType.LINGVA),
        )
        assertEquals(
            "nb",
            tubeTranslationTargetCode("no", TubeTranslationServerType.LIBRETRANSLATE),
        )
        assertEquals(
            "en",
            tubeTranslationTargetCode("en-GB", TubeTranslationServerType.LINGVA),
        )
    }

    @Test
    fun parseReadsEachServersAnswer() {
        assertEquals(
            "হ্যালো",
            tubeParseTranslation(
                TubeTranslationServerType.LIBRETRANSLATE,
                """{"translatedText":"হ্যালো"}""",
            ),
        )
        assertEquals(
            "হ্যালো",
            tubeParseTranslation(
                TubeTranslationServerType.LINGVA,
                """{"translation":"হ্যালো"}""",
            ),
        )
        assertNull(
            tubeParseTranslation(
                TubeTranslationServerType.LINGVA,
                """{"error":"nope"}""",
            ),
        )
        assertNull(tubeParseTranslation(TubeTranslationServerType.LINGVA, "not json"))
    }

    @Test
    fun lingvaChunksKeepLinesAndStaySmall() {
        val text = (1..200).joinToString("\n") { "line $it of the description" }
        val chunks = tubeLingvaChunks(text)
        assertEquals(text, chunks.joinToString("\n"))
        chunks.forEach { chunk ->
            assertEquals(true, chunk.toByteArray().size <= 2_100)
        }
        assertEquals(listOf("one line"), tubeLingvaChunks("one line"))
        assertEquals(emptyList<String>(), tubeLingvaChunks("  "))
    }

    @Test
    fun titledTextRoundTrips() {
        val joined = tubeTitledText("My title", "First line\nSecond line")
        val split = TubeTranslation("আমার শিরোনাম\n\nপ্রথম লাইন", "example.com")
            .splitTitle()
        assertEquals("My title\n\nFirst line\nSecond line", joined)
        assertEquals("আমার শিরোনাম", split.title)
        assertEquals("প্রথম লাইন", split.body)
        assertEquals("example.com", split.host)
        assertEquals("Only title", tubeTitledText("Only title", ""))
    }
}
