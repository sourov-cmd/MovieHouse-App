package dev.sourovstore.moviehouse.data

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

/**
 * What actually leaves the phone, read off the wire.
 *
 * MovieBox signs a content type of exactly "application/json" for every method and
 * recomputes it from the headers that arrive, so a GET without that header is refused
 * with 407 and the title stays dark. Asserting the header map alone would not have
 * caught the original bug: the map was never the problem, OkHttp was — it attaches
 * Content-Type by itself only when a request carries a body. This test therefore runs
 * the app's own [MovieBoxMobile.call] against a local HTTP server and reads the
 * headers the server received, which is the closest thing to a handset available
 * without one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxWireHeaderTest {

    private fun cfg(host: String) = MovieBoxMobile.Cfg(
        JSONObject(
            """
            {
              "hosts": ["$host"],
              "signKey": "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O",
              "sigVersion": 2,
              "userAgent": "com.community.oneroom/50000 (Linux; U; Android 13; en_US)",
              "clientInfo": {"package_name": "com.community.oneroom", "os": "android"}
            }
            """.trimIndent()
        )
    )

    /** Serves one canned answer and remembers every header of every request. */
    private class Recorder {
        val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val seen = ConcurrentHashMap<String, MutableList<String>>()
        val methods = mutableListOf<String>()

        fun start() {
            server.createContext("/") { ex ->
                methods.add(ex.requestMethod)
                for ((name, values) in ex.requestHeaders) seen[name.lowercase()] = values.toMutableList()
                val body = """{"code":0}""".toByteArray(StandardCharsets.UTF_8)
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }
            server.start()
        }

        fun url() = "http://127.0.0.1:${server.address.port}"
        fun stop() = server.stop(0)
        fun header(name: String): String? = seen[name.lowercase()]?.firstOrNull()
    }

    @Test
    fun `a GET with no body still carries the signed content type`() {
        val r = Recorder()
        r.start()
        try {
            val answer = MovieBoxMobile.call(
                cfg(r.url()),
                r.url(),
                "/wefeed-mobile-bff/subject-api/play-info/v2?subjectId=1&se=0&ep=0",
                "GET",
                null,
            )
            assertEquals(200, answer.code)
            assertEquals("GET", r.methods.single())
            // The one header the bug was about, and it must be bare: a charset changes
            // the string MovieBox signs and is refused just as a missing header is.
            assertEquals("application/json", r.header("Content-Type"))
            assertEquals("application/json", r.header("Accept"))
            // The rest of the contract their API inspects.
            assertTrue(r.header("x-tr-signature")!!.startsWith("1"))
            assertTrue(r.header("x-client-token")!!.contains(","))
            assertTrue(r.header("x-client-info")!!.contains("device_id"))
            assertEquals("0", r.header("x-client-status"))
            assertEquals("com.community.oneroom/50000 (Linux; U; Android 13; en_US)", r.header("User-Agent"))
        } finally {
            r.stop()
        }
    }

    @Test
    fun `a POST carries the same bare content type, never one with a charset`() {
        val r = Recorder()
        r.start()
        try {
            val answer = MovieBoxMobile.call(
                cfg(r.url()),
                r.url(),
                "/wefeed-mobile-bff/subject-api/search",
                "POST",
                """{"keyword":"fight club","page":1,"perPage":10}""",
            )
            assertEquals(200, answer.code)
            assertEquals("POST", r.methods.single())
            assertEquals("application/json", r.header("Content-Type"))
        } finally {
            r.stop()
        }
    }

    @Test
    fun `the call records what answered, so a handset can report it`() {
        val r = Recorder()
        r.start()
        try {
            MovieBoxMobile.call(cfg(r.url()), r.url(), "/x", "GET", null)
            assertEquals(200, MovieBoxMobile.lastHttp)
            assertEquals("127", MovieBoxMobile.lastHost)
        } finally {
            r.stop()
        }
    }
}
