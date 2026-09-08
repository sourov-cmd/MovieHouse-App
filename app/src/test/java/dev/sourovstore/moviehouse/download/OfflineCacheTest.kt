package dev.sourovstore.moviehouse.download

import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceUtil
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Random

/**
 * A download, then the same bytes played back with the source switched off.
 * =============================================================================
 * This is the byte path a real download takes, run for real: Media3's [CacheWriter] pulls the
 * film into a [SimpleCache] exactly as the download engine does, and then a read-only
 * [CacheDataSource] reads it back **with the upstream removed entirely**. If that read
 * succeeds, the film genuinely lives on the phone; if it ever stops succeeding, "Ready to
 * watch offline" would be a lie, and this fails instead of shipping.
 *
 * It also pins the two things a viewer feels: progress is the engine's own count of bytes
 * written, and an interrupted transfer continues from where it stopped — which is what keeps a
 * 2 GB film possible on a signature that dies every few minutes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineCacheTest {

    private lateinit var cacheDir: File
    private lateinit var cache: SimpleCache
    private val payload = ByteArray(400_000).also { Random(7).nextBytes(it) }
    private val uri: Uri = Uri.parse("https://cdn.example/dash/film_480/chunk-stream2-00001.m4s")

    /** Remembers where each read started, which is how "resumed" is proved rather than assumed. */
    private class RecordingSource(data: ByteArray, val opens: MutableList<Long>) : DataSource {
        private val inner = ByteArrayDataSource(data)
        override fun addTransferListener(l: androidx.media3.datasource.TransferListener) =
            inner.addTransferListener(l)

        override fun open(dataSpec: DataSpec): Long {
            opens.add(dataSpec.position)
            return inner.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            inner.read(buffer, offset, length)

        override fun getUri(): Uri? = inner.uri
        override fun close() = inner.close()
    }

    private val opens = ArrayList<Long>()

    @Before
    fun setUp() {
        cacheDir = File.createTempFile("mh-cache", "").let { f -> f.delete(); f.mkdirs(); f }
        cache = SimpleCache(
            cacheDir,
            NoOpCacheEvictor(),
            StandaloneDatabaseProvider(ApplicationProvider.getApplicationContext()),
        )
    }

    @After
    fun tearDown() {
        cache.release()
        cacheDir.deleteRecursively()
    }

    private fun writerFor(spec: DataSpec, listener: CacheWriter.ProgressListener?): CacheWriter {
        val source = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory { RecordingSource(payload, opens) }
            .createDataSource()
        return CacheWriter(source, spec, null, listener)
    }

    @Test
    fun `a download writes every byte and reads back with no upstream at all`() {
        val key = "mh:movie:1:0:0:480:hin"
        val progress = ArrayList<Long>()
        writerFor(DataSpec.Builder().setUri(uri).setKey(key).build()) { _, bytesCached, _ ->
            progress.add(bytesCached)
        }.cache()

        assertEquals(payload.size.toLong(), cache.getCachedBytes(key, 0, payload.size.toLong()))
        assertTrue("progress has to be reported while writing", progress.isNotEmpty())
        assertEquals(payload.size.toLong(), progress.last())

        // Offline for real: no upstream factory, so anything not on disk cannot be fetched.
        val read = CacheDataSource.Factory()
            .setCache(cache)
            .setCacheWriteDataSinkFactory(null)
            .setUpstreamDataSourceFactory(null)
            .createDataSource()
        read.open(DataSpec.Builder().setUri(uri).setKey(key).build())
        val back = DataSourceUtil.readToEnd(read)
        read.close()
        assertArrayEquals(payload, back)
    }

    @Test
    fun `an interrupted download carries on from the byte it reached`() {
        val key = "mh:movie:2:0:0:480:hin"
        // First pass stops after 100 kB, the way a dead signature or a lost connection stops a
        // real transfer.
        writerFor(DataSpec.Builder().setUri(uri).setKey(key).setLength(100_000).build(), null).cache()
        assertEquals(100_000L, cache.getCachedBytes(key, 0, payload.size.toLong()))

        opens.clear()
        writerFor(DataSpec.Builder().setUri(uri).setKey(key).build(), null).cache()
        assertEquals(payload.size.toLong(), cache.getCachedBytes(key, 0, payload.size.toLong()))
        // The second pass asked only for the tail: it opened at byte 100,000, not at zero.
        assertEquals(listOf(100_000L), opens)
    }

    @Test
    fun `two qualities of one film are separate copies, never the same bytes`() {
        val hd = "mh:movie:3:0:0:1080:hin"
        val sd = "mh:movie:3:0:0:480:hin"
        writerFor(DataSpec.Builder().setUri(uri).setKey(hd).setLength(50_000).build(), null).cache()
        assertEquals(50_000L, cache.getCachedBytes(hd, 0, payload.size.toLong()))
        assertEquals(0L, cache.getCachedBytes(sd, 0, payload.size.toLong()))
        assertTrue(cache.keys.contains(hd))
        assertTrue(!cache.keys.contains(sd))
    }
}
