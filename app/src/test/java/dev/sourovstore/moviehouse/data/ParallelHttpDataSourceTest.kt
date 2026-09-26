package dev.sourovstore.moviehouse.data

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * THE CDN THAT PACES ONE CONNECTION — PROVED AGAINST A SERVER THAT DOES THE SAME
 * =============================================================================================
 * Measured on MovieBox's own DASH host on 2026-09-26: one request gets ~64 KB/s whatever is
 * asked of it, two get 135, four get 475. Their 1080p Representation needs 119 KB/s, so one
 * connection can never carry it — which is why 1.2.26, the first build that could read their
 * signed DASH folder, buffered where 1.2.25 had simply never tried.
 *
 * These tests stand a server up that behaves the same way — a fixed number of bytes per tick,
 * per connection — and hold [ParallelHttpDataSource] to two things at once: the bytes it
 * returns are exactly the bytes of the file, and it beats that pacing by a wide margin.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ParallelHttpDataSourceTest {

    private lateinit var server: ServerSocket
    private val running = AtomicBoolean(true)
    private val requests = AtomicInteger(0)
    private var port = 0

    /** 1 MB of pseudo-random but perfectly reproducible bytes. */
    private val body = ByteArray(1_048_576) { i -> ((i * 31 + (i shr 7) * 17) and 0xFF).toByte() }

    /** Bytes per 10 ms, per connection: the pacing under test (~800 KB/s a connection). */
    private val paceBytes = 8 * 1024
    private val paceMillis = 10L

    @Before
    fun start() {
        requests.set(0)
        running.set(true)
        server = ServerSocket(0)
        port = server.localPort
        Thread {
            while (running.get()) {
                val socket = try { server.accept() } catch (_: Throwable) { break }
                Thread { serve(socket) }.apply { isDaemon = true }.start()
            }
        }.apply { isDaemon = true }.start()
    }

    @After
    fun stop() {
        running.set(false)
        runCatching { server.close() }
    }

    /** One request, answered the way a paced CDN answers it. */
    private fun serve(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val request = reader.readLine() ?: return
            val path = request.split(" ").getOrNull(1) ?: return
            var range: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) range = line.substringAfter(":").trim()
            }
            requests.incrementAndGet()
            val out = s.getOutputStream()
            if (path.startsWith("/gone")) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                return
            }
            val honourRange = !path.startsWith("/norange")
            var from = 0
            var to = body.size - 1
            val ranged = honourRange && range != null && range.startsWith("bytes=")
            if (ranged) {
                val parts = range!!.removePrefix("bytes=").split("-")
                from = parts[0].toIntOrNull() ?: 0
                to = parts.getOrNull(1)?.toIntOrNull()?.coerceAtMost(body.size - 1) ?: (body.size - 1)
            }
            if (from > to || from >= body.size) {
                out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                return
            }
            val slice = body.copyOfRange(from, to + 1)
            val header = StringBuilder()
            if (ranged) {
                header.append("HTTP/1.1 206 Partial Content\r\n")
                header.append("Content-Range: bytes $from-$to/${body.size}\r\n")
            } else {
                header.append("HTTP/1.1 200 OK\r\n")
            }
            header.append("Content-Length: ${slice.size}\r\n")
            header.append("Content-Type: video/mp4\r\n")
            header.append("Connection: close\r\n\r\n")
            out.write(header.toString().toByteArray())
            var sent = 0
            while (sent < slice.size && running.get()) {
                val n = minOf(paceBytes, slice.size - sent)
                out.write(slice, sent, n)
                out.flush()
                sent += n
                Thread.sleep(paceMillis)
            }
        }
    }

    private fun children(): HttpDataSource.Factory =
        DefaultHttpDataSource.Factory().setConnectTimeoutMs(8_000).setReadTimeoutMs(20_000)

    private fun source(parallel: Int, chunk: Int = 128 * 1024) = ParallelHttpDataSource(
        children(), chunk, parallel, chunk.toLong(),
    )

    private fun uri(path: String) = Uri.parse("http://127.0.0.1:$port$path")

    private fun readAll(source: ParallelHttpDataSource, spec: DataSpec): ByteArray {
        val out = ByteArrayOutputStream()
        source.open(spec)
        try {
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = source.read(buf, 0, buf.size)
                if (n == C.RESULT_END_OF_INPUT) break
                out.write(buf, 0, n)
            }
        } finally {
            source.close()
        }
        return out.toByteArray()
    }

    // ------------------------------------------------------------------ the bytes are right

    @Test
    fun `a split read returns exactly the bytes of the file`() {
        val got = readAll(source(parallel = 6), DataSpec(uri("/film.m4s")))
        assertEquals(body.size, got.size)
        assertArrayEquals(body, got)
    }

    @Test
    fun `a split read from the middle of the file is still exact`() {
        val from = 300_001L
        val got = readAll(source(parallel = 6), DataSpec.Builder().setUri(uri("/film.m4s")).setPosition(from).build())
        assertArrayEquals(body.copyOfRange(from.toInt(), body.size), got)
    }

    @Test
    fun `a length the caller asked for is the length it gets`() {
        val spec = DataSpec.Builder().setUri(uri("/film.m4s")).setPosition(1000).setLength(500_000).build()
        val got = readAll(source(parallel = 4), spec)
        assertEquals(500_000, got.size)
        assertArrayEquals(body.copyOfRange(1000, 501_000), got)
    }

    @Test
    fun `open reports the length of what will be read`() {
        val source = source(parallel = 4)
        val length = source.open(DataSpec(uri("/film.m4s")))
        source.close()
        assertEquals(body.size.toLong(), length)
    }

    // ------------------------------------------------------------------ and no extra sockets

    @Test
    fun `a read too small to split costs exactly one request`() {
        requests.set(0)
        val spec = DataSpec.Builder().setUri(uri("/film.m4s")).setPosition(0).setLength(50_000).build()
        val got = readAll(source(parallel = 6), spec)
        assertArrayEquals(body.copyOfRange(0, 50_000), got)
        assertEquals(1, requests.get())
    }

    @Test
    fun `a server that ignores ranges is read correctly on one connection`() {
        val got = readAll(source(parallel = 6), DataSpec(uri("/norange.m4s")))
        assertArrayEquals(body, got)
    }

    @Test(expected = HttpDataSource.InvalidResponseCodeException::class)
    fun `a refusal is passed on, not swallowed`() {
        readAll(source(parallel = 6), DataSpec(uri("/gone.m4s")))
    }

    // ------------------------------------------------------------------ and it beats the pacing

    /**
     * The whole point, stated as a number: the same file, the same paced server, one
     * connection against six. Their CDN paces at ~64 KB/s per request and their 1080p rung
     * needs 119 KB/s; this is the mechanism that closes that gap.
     */
    @Test
    fun `six connections beat one on a server that paces each of them`() {
        val oneStart = System.nanoTime()
        val one = readAll(source(parallel = 1), DataSpec(uri("/film.m4s")))
        val oneMs = (System.nanoTime() - oneStart) / 1_000_000

        val manyStart = System.nanoTime()
        val many = readAll(source(parallel = 6), DataSpec(uri("/film.m4s")))
        val manyMs = (System.nanoTime() - manyStart) / 1_000_000

        assertArrayEquals(body, one)
        assertArrayEquals(body, many)
        println("paced server: one connection ${oneMs}ms · six connections ${manyMs}ms")
        assertTrue(
            "six connections ($manyMs ms) should be well ahead of one ($oneMs ms)",
            manyMs * 2 < oneMs,
        )
    }

    // ------------------------------------------------------------------ housekeeping

    @Test
    fun `closing half way through stops the workers`() {
        val source = source(parallel = 6)
        source.open(DataSpec(uri("/film.m4s")))
        val buf = ByteArray(4096)
        source.read(buf, 0, buf.size)
        source.close()
        // Nothing may be left running that could still call back into a closed source.
        val settled = requests.get()
        Thread.sleep(300)
        assertTrue("no new requests after close", requests.get() <= settled + 6)
    }

    @Test
    fun `the total length is read out of Content-Range`() {
        assertEquals(
            8_661_500L,
            ParallelHttpDataSource.totalFromContentRange(
                mapOf("content-range" to listOf("bytes 0-191999/8661500")),
            ),
        )
        assertEquals(
            null,
            ParallelHttpDataSource.totalFromContentRange(mapOf("Content-Length" to listOf("12"))),
        )
    }
}
