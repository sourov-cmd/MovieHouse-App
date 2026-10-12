package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The signing contract, checked against answers taken from the live API.
 *
 * MovieBox refuses a wrong signature with 407 "Signature invalid" and says nothing
 * about which part was wrong, so every one of these vectors was produced by a request
 * the live API accepted with 200 on 2026-09-11. If one of them ever fails, the
 * canonical string drifted and MovieBox will be dark on every phone — which is
 * exactly the failure this file exists to catch before a release, not after.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxMobileTest {

    private val key = "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O"
    private val ts = 1789000000000L

    @Test
    fun `query is signed with its parameters sorted by name`() {
        assertEquals(
            "/wefeed-mobile-bff/subject-api/play-info/v2?ep=4&se=3&subjectId=8137378744555162280",
            MovieBoxMobile.sortedTarget(
                "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=8137378744555162280&se=3&ep=4"
            ),
        )
    }

    @Test
    fun `a path without a query is left alone`() {
        assertEquals(
            "/wefeed-mobile-bff/user-api/visitor-login",
            MovieBoxMobile.sortedTarget("/wefeed-mobile-bff/user-api/visitor-login"),
        )
    }

    @Test
    fun `a GET carries an empty body length and an empty body digest`() {
        val c = MovieBoxMobile.canonical(
            "GET", ts, null,
            "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=8137378744555162280&se=3&ep=4",
        )
        assertEquals(
            "GET\napplication/json\napplication/json\n\n1789000000000\n\n" +
                "/wefeed-mobile-bff/subject-api/play-info/v2?ep=4&se=3&subjectId=8137378744555162280",
            c,
        )
        assertEquals("1789000000000|2|65dkVl+a18+18ZlKibxYTg==", MovieBoxMobile.signature(key, c, 2, ts))
    }

    @Test
    fun `a POST carries the byte length and the md5 of the body`() {
        val body = """{"keyword":"Fight Club","page":1,"perPage":20,"subjectType":"All","tabId":"All"}"""
        val c = MovieBoxMobile.canonical("POST", ts, body, "/wefeed-mobile-bff/subject-api/search/v2")
        assertEquals(
            "POST\napplication/json\napplication/json\n80\n1789000000000\n" +
                "19a2ee1ce97d4730c51394b873064ac3\n/wefeed-mobile-bff/subject-api/search/v2",
            c,
        )
        assertEquals("1789000000000|2|Gv3nTiQrS4w9W1Lg6QMtcg==", MovieBoxMobile.signature(key, c, 2, ts))
    }

    @Test
    fun `client token is the timestamp and the md5 of its own digits reversed`() {
        assertEquals("1789000000000,1ec4b13fb110e87c2c863ea5acc25733", MovieBoxMobile.clientToken(ts))
    }

    @Test
    fun `base64 survives a round trip including bytes that are not text`() {
        val raw = ByteArray(256) { it.toByte() }
        assertTrue(MovieBoxMobile.B64.decode(MovieBoxMobile.B64.encode(raw)).contentEquals(raw))
        // The signing key itself is 40 characters with no padding, and must decode to 30 bytes.
        assertEquals(30, MovieBoxMobile.B64.decode(key).size)
    }

    @Test
    fun `the real stream folder is read out of the CloudFront policy`() {
        val cookie = "CloudFront-Policy=eyJTdGF0ZW1lbnQiOlt7IlJlc291cmNlIjoiaHR0cHM6Ly9zYWNkbi5oYWt1" +
            "bmF5bWF0YXRhLmNvbS9kYXNoLzgxMzczNzg3NDQ1NTUxNjIyODBfMF8wXzEwODBfaDI2NV83NDQvKiIsIkNvbmRpdGlvbiI6" +
            "eyJEYXRlTGVzc1RoYW4iOnsiQVdTOkVwb2NoVGltZSI6MTc4OTY3Mjk3OH19fV19;CloudFront-Signature=abc;" +
            "CloudFront-Key-Pair-Id=KMHN1LQ1HEUPL;"
        assertEquals(
            "https://sacdn.hakunaymatata.com/dash/8137378744555162280_0_0_1080_h265_744/",
            MovieBoxMobile.policyFolder(cookie),
        )
    }

    @Test
    fun `policies that end in CloudFront padding still decode`() {
        // Captured live on 2026-09-11. CloudFront writes '=' as '_', so a policy whose
        // length is not a multiple of four ends in '_' or '__'. Reading '_' as '/' — the
        // URL-safe rule — corrupts the tail and the whole title stops playing.
        val one = "CloudFront-Policy=eyJTdGF0ZW1lbnQiOlt7IlJlc291cmNlIjoiaHR0cHM6Ly9zYWNkbi5oYWt1" +
            "bmF5bWF0YXRhLmNvbS9kYXNoLzIzNjYxMjY1MDY2MTIwMDMwNF8xXzFfMTA4MF9oMjY1XzY0OS8qIiwiQ29uZGl0aW9u" +
            "Ijp7IkRhdGVMZXNzVGhhbiI6eyJBV1M6RXBvY2hUaW1lIjoxNzg5Njc3MzE5fX19XX0_;CloudFront-Signature=x;"
        assertEquals(
            "https://sacdn.hakunaymatata.com/dash/236612650661200304_1_1_1080_h265_649/",
            MovieBoxMobile.policyFolder(one),
        )
        val two = "CloudFront-Policy=eyJTdGF0ZW1lbnQiOlt7IlJlc291cmNlIjoiaHR0cHM6Ly9zYWNkbi5oYWt1" +
            "bmF5bWF0YXRhLmNvbS9kYXNoLzU0MDcxOTcxNTgzODQ4Mjk0MTZfMF8wXzcyMF9oMjY1XzUwLyoiLCJDb25kaXRpb24i" +
            "OnsiRGF0ZUxlc3NUaGFuIjp7IkFXUzpFcG9jaFRpbWUiOjE3ODk2NzUyNTR9fX1dfQ__;CloudFront-Signature=x;"
        assertEquals(
            "https://sacdn.hakunaymatata.com/dash/5407197158384829416_0_0_720_h265_50/",
            MovieBoxMobile.policyFolder(two),
        )
    }

    @Test
    fun `the CloudFront alphabet is not the URL-safe alphabet`() {
        // '-' is '+', '_' is '=', '~' is '/'.
        // "PDw~Pj4-" is plain base64 "PDw/Pj4+", which is the six bytes below.
        assertEquals("<<?>>>", String(MovieBoxMobile.cloudFrontDecode("PDw~Pj4-")))
    }

    @Test
    fun `a cookie without a policy yields nothing rather than a guessed url`() {
        assertNull(MovieBoxMobile.policyFolder("CloudFront-Signature=abc;CloudFront-Key-Pair-Id=X;"))
        assertNull(MovieBoxMobile.policyFolder(""))
    }

    @Test
    fun `the notice clip MovieBox hands datacentres is refused`() {
        val cfg = MovieBoxMobile.Cfg(
            JSONObject("""{"hosts":["https://api6.aoneroom.com"],"signKey":"$key",
                "rejectUrlParts":["b164fbfb4347792950bdfbfb563d39d9"]}""")
        )
        assertTrue(
            MovieBoxMobile.isDecoy(
                "https://macdn.aoneroom.com/other/2026/09/04/b164fbfb4347792950bdfbfb563d39d9.mp4", cfg
            )
        )
        assertFalse(MovieBoxMobile.isDecoy("https://macdn.aoneroom.com/other/2026/09/04/real-film.mp4", cfg))
    }

    @Test
    fun `the rotated update-now clip and anything else in their other folder is refused`() {
        // 2026-10-12: MovieBox replaced its notice clip on 2026-10-10 with a 23 s "Update now.
        // Keep watching." clip, listed with a real-looking size and duration for every episode,
        // and it played as Blue Box [Hindi] episode 1 on the owner's phone. Their decoys and
        // promo videos all live under aoneroom.com/other/; real video is on hakunaymatata.com.
        val shipped = JSONObject(
            java.io.File("../core/src/main/assets/mb_recipe.json").takeIf { it.exists() }?.readText()
                ?: java.io.File("core/src/main/assets/mb_recipe.json").readText()
        )
        for (block in listOf("mobile", "tv")) {
            val cfg = MovieBoxMobile.Cfg(shipped.getJSONObject(block))
            assertTrue(MovieBoxMobile.isDecoy(
                "https://macdn.aoneroom.com/other/2026/10/10/80da52722ee7de7a4303290af6783424.mp4", cfg))
            assertTrue(MovieBoxMobile.isDecoy(
                "https://macdn.aoneroom.com/other/2026/09/04/b164fbfb4347792950bdfbfb563d39d9.mp4", cfg))
            assertTrue(MovieBoxMobile.isDecoy(
                "https://macdn.aoneroom.com/other/2026/12/01/0123456789abcdef0123456789abcdef.mp4", cfg))
            assertFalse(MovieBoxMobile.isDecoy(
                "https://bcdn.hakunaymatata.com/resource/7d3c1a0b9e8f.mp4?sign=x&t=1", cfg))
            assertFalse(MovieBoxMobile.isDecoy(
                "https://sbcdn5.hakunaymatata.com/dash/4791488372160299856_1_1_1080_h265_396/index.mpd", cfg))
        }
    }

    @Test
    fun `the best resolution on offer is the one the source is labelled with`() {
        assertEquals(1080, MovieBoxMobile.bestHeight("1080,720,480"))
        assertEquals(720, MovieBoxMobile.bestHeight("480,720"))
        assertNull(MovieBoxMobile.bestHeight(""))
        assertNull(MovieBoxMobile.bestHeight(null))
    }

    @Test
    fun `a recipe without hosts or a key is not usable, so nothing is attempted`() {
        assertFalse(MovieBoxMobile.Cfg(JSONObject("""{"enabled":true,"hosts":[]}""")).usable)
        assertFalse(
            MovieBoxMobile.Cfg(JSONObject("""{"enabled":false,"hosts":["h"],"signKey":"$key"}""")).usable
        )
        assertTrue(MovieBoxMobile.Cfg(JSONObject("""{"hosts":["h"],"signKey":"$key"}""")).usable)
    }

    /**
     * The regression that cost two releases: MovieBox recomputes the signature from
     * the headers that arrive, and OkHttp attaches Content-Type only when a request
     * has a body. Every GET therefore went out unsigned-in-effect and came back 407
     * "Signature invalid" — invisible on a phone, while a probe that sent the header
     * got 200 and streams. Proven against the live API on 2026-09-12 (header -> 200,
     * no header -> 407, "application/json; charset=utf-8" -> 407), so these two
     * assertions stand in for a network call nobody can make from a unit test.
     */
    @Test
    fun `every request carries a bare application-json content type, GET included`() {
        val cfg = MovieBoxMobile.Cfg(JSONObject("""{"hosts":["https://api6.aoneroom.com"],"signKey":"$key",
            "userAgent":"okhttp/4.12.0","clientInfo":{"package_name":"com.community.oneroom"}}"""))
        val h = MovieBoxMobile.headersFor(cfg, ts, "sig", null)

        assertEquals("application/json", h["Content-Type"])
        assertEquals("application/json", h["Accept"])
        // A charset is a different string and earns the same 407 as no header at all.
        assertFalse(h["Content-Type"]!!.contains("charset"))
        // The signature is computed over these very two values, never over others.
        val c = MovieBoxMobile.canonical("GET", ts, null, "/p")
        assertEquals(h["Accept"], c.lines()[1])
        assertEquals(h["Content-Type"], c.lines()[2])
    }

    @Test
    fun `the token rides along only once there is one`() {
        val cfg = MovieBoxMobile.Cfg(JSONObject("""{"hosts":["h"],"signKey":"$key","clientInfo":{}}"""))
        assertNull(MovieBoxMobile.headersFor(cfg, ts, "sig", null)["Authorization"])
        assertNull(MovieBoxMobile.headersFor(cfg, ts, "sig", "")["Authorization"])
        assertEquals("Bearer abc", MovieBoxMobile.headersFor(cfg, ts, "sig", "abc")["Authorization"])
    }

    @Test
    fun `a device id is always sent and never says anything about the viewer`() {
        val cfg = MovieBoxMobile.Cfg(JSONObject("""{"hosts":["h"],"signKey":"$key",
            "clientInfo":{"package_name":"com.community.oneroom"}}"""))
        val info = JSONObject(MovieBoxMobile.headersFor(cfg, ts, "sig", null)["x-client-info"]!!)
        assertEquals(32, info.getString("device_id").length)
    }
}
