package dev.sourovstore.moviehouse.data

import kotlinx.coroutines.runBlocking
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
 * A REFUSED TOKEN MUST MINT ITS OWN REPLACEMENT, PROVED ON A SOCKET.
 *
 * The owner's report was that clips still did not play, and the measured cause on the live
 * origin was that a stale visitor token is answered with HTTP 401, 401 is not one of the
 * statuses the host rotation retries, so the ask came back empty and nothing anywhere said
 * why. This runs the app's real [MovieBoxMobile.shorts] against a local server that behaves
 * exactly like that: the first ask with the first token is refused 401, and the ask is only
 * answered if a fresh token is minted and the request repeated.
 *
 * It is deliberately end-to-end: it asserts the sequence of requests that actually arrived,
 * including the Authorization header on the second attempt, so "it heals itself" is a fact
 * about the wire rather than a reading of the code.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MovieBoxTokenHealTest {

    /**
     * One subject, one clip. The first token is refused with 401; every later token is served.
     */
    private class Origin {
        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val seen = CopyOnWriteArrayList<String>()
        val served = CountDownLatch(1)
        @Volatile var logins = 0
        @Volatile var shortsAsks = 0

        private val worker = Thread {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { s ->
                        val reader = BufferedReader(
                            InputStreamReader(s.getInputStream(), StandardCharsets.ISO_8859_1)
                        )
                        var line: String? = reader.readLine()
                        val requestLine = line.orEmpty()
                        var length = 0
                        var auth = ""
                        while (true) {
                            val header = line
                            if (header.isNullOrEmpty()) break
                            if (header.lowercase().startsWith("authorization:")) {
                                auth = header.substringAfter(':').trim()
                            }
                            if (header.lowercase().startsWith("content-length:")) {
                                length = header.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                            line = reader.readLine()
                        }
                        var read = 0
                        while (read < length) {
                            if (reader.read() < 0) break
                            read++
                        }
                        seen.add("$requestLine | auth=$auth")
                        val (status, body) = when {
                            requestLine.contains("visitor-login") -> {
                                logins++
                                "200 OK" to """{"code":0,"data":{"token":"T$logins"}}"""
                            }
                            requestLine.contains("shorts/mini-list") -> {
                                shortsAsks++
                                // The stale token is refused the way their handset refuses it.
                                if (auth == "Bearer T1") "401 Unauthorized" to """{"code":401}"""
                                else "200 OK" to CLIP_ANSWER
                            }
                            else -> "404 Not Found" to """{"code":404}"""
                        }
                        s.getOutputStream().apply {
                            write(
                                (
                                    "HTTP/1.1 $status\r\n" +
                                        "Content-Type: application/json\r\n" +
                                        "Content-Length: ${body.toByteArray().size}\r\n" +
                                        "Connection: close\r\n\r\n" + body
                                    ).toByteArray(StandardCharsets.ISO_8859_1)
                            )
                            flush()
                        }
                        served.countDown()
                    }
                } catch (_: Exception) {
                    // The socket closing at the end of the test lands here.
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
    }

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

    @Test
    fun `a refused token is replaced and the clips still arrive`() {
        val o = Origin()
        o.start()
        try {
            val clips = runBlocking {
                MovieBoxMobile.shorts(cfg(o.url()), "6136683573744664016", 1, 10)
            }
            assertTrue(o.served.await(10, TimeUnit.SECONDS))
            assertTrue("the clip must come back despite the refusal, got ${clips.size}", clips.size == 1)
            assertTrue("the ask must be repeated once, never looped, got ${o.shortsAsks}", o.shortsAsks == 2)
            assertTrue("a fresh token must be minted, logins=${o.logins}", o.logins >= 2)
            // The first ask carried the dead token, the second the minted one.
            val asks = o.seen.filter { it.contains("shorts/mini-list") }
            assertTrue(asks[0].contains("auth=Bearer T1"))
            assertTrue(asks[1].contains("auth=Bearer T2"))
            assertEquals("no clip without a stream", "https://v.example/clip.mp4", clips[0].url)
        } finally {
            o.stop()
        }
    }

    private companion object {
        const val CLIP_ANSWER = """
        {"code":0,"data":{"items":[
          {"miniId":"m1","subjectId":"6136683573744664016","se":1,"ep":1,
           "video":{"videoAddress":{"url":"https://v.example/clip.mp4","duration":125,
                                    "width":720,"height":1280},
                    "cover":{"url":"https://c.example/cover.jpg"},
                    "addressList":[]}}
        ]}}
        """
    }
}
