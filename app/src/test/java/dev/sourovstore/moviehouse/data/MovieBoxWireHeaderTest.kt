package dev.sourovstore.moviehouse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * What actually leaves the phone, read off the wire.
 *
 * MovieBox signs a content type of exactly "application/json" for every method and
 * recomputes it from the headers that arrive, so a GET without that header is refused
 * with 407 and the title stays dark. Asserting the header map alone would not have
 * caught the original bug: the map was never wrong, OkHttp was — it attaches
 * Content-Type by itself only when a request carries a body, and a header set by hand
 * on a bodyless request is easy to assume rather than check. This test therefore runs
 * the app's own [MovieBoxMobile.call] against a socket on localhost and reads the
 * request bytes that arrived, which is the closest thing to a handset available
 * without one.
 *
 * A hand-rolled server is used because `com.sun.net.httpserver` is not on the Android
 * unit-test compile classpath (verified: CI run 34646795442 failed on exactly that).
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

    /** One canned answer, and every request line remembered exactly as it arrived. */
    private class Recorder {
        private val socket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val received = CopyOnWriteArrayList<String>()
        val arrived = CountDownLatch(1)

        private val worker = Thread {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { s ->
                        val reader = BufferedReader(
                            InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1)
                        )
                        var line: String? = reader.readLine()
                        var length = 0
                        while (true) {
                            val header = line
                            if (header.isNullOrEmpty()) break
                            received.add(header)
                            if (header.lowercase().startsWith("content-length:")) {
                                length = header.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                            line = reader.readLine()
                        }
                        // Drain the body so the client is never writing into a closed socket.
                        var read = 0
                        while (read < length) {
                            if (reader.read() < 0) break
                            read++
                        }
                        val body = """{"code":0}"""
                        s.getOutputStream().apply {
                            write(
                                (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: application/json\r\n" +
                                        "Content-Length: ${body.length}\r\n" +
                                        "Connection: close\r\n\r\n" +
                                        body
                                    ).toByteArray(StandardCharsets.ISO_8859_1)
                            )
                            flush()
                        }
                        arrived.countDown()
                    }
                } catch (_: Exception) {
                    // The socket closing at the end of a test lands here; nothing to do.
                }
            }
        }

        fun start() {
            worker.isDaemon = true
            worker.start()
        }

        fun url() = "http://127.0.0.1:${socket.localPort}"

        fun stop() {
            runCatching { socket.close() }
        }

        fun requestLine(): String = received.first()

        fun header(name: String): String? = received
            .firstOrNull { it.lowercase().startsWith(name.lowercase() + ":") }
            ?.substringAfter(':')
            ?.trim()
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
            assertTrue(r.arrived.await(10, TimeUnit.SECONDS))
            assertTrue(r.requestLine().startsWith("GET /wefeed-mobile-bff/subject-api/play-info/v2"))
            // The one header the bug was about, and it must be bare: a charset changes
            // the string MovieBox signs and is refused just as a missing header is.
            assertEquals("application/json", r.header("Content-Type"))
            assertEquals("application/json", r.header("Accept"))
            // The rest of the contract their API inspects.
            assertTrue(r.header("x-tr-signature")!!.contains("|2|"))
            assertTrue(r.header("x-client-token")!!.contains(","))
            assertTrue(r.header("x-client-info")!!.contains("device_id"))
            assertEquals("0", r.header("x-client-status"))
            assertEquals(
                "com.community.oneroom/50000 (Linux; U; Android 13; en_US)",
                r.header("User-Agent"),
            )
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
            assertTrue(r.arrived.await(10, TimeUnit.SECONDS))
            assertTrue(r.requestLine().startsWith("POST /wefeed-mobile-bff/subject-api/search"))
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
