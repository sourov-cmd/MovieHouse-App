package dev.sourovstore.moviehouse.tvlink

import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Sign in on TV (2026-10-05): the code rules, which links open the page, and the QR reader
 * itself — a QR drawn the way the TV draws it (same zxing encoder, same error level), turned
 * into camera luminance bytes with padded rows, must come back as the TV's link.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TvLinkTest {
    @Test fun codesAreNormalisedLikeTheServer() {
        assertEquals("ABCD2345", TvLink.normalize("abcd-2345"))
        assertEquals("ABCD2345", TvLink.normalize(" ABCD 2345 "))
        assertEquals("", TvLink.normalize("ABCD234"))     // 7
        assertEquals("", TvLink.normalize("ABCD23450"))   // 9
        assertEquals("", TvLink.normalize("ABCD2340"))    // 0 is not in the alphabet
        assertEquals("", TvLink.normalize("ABCD234I"))    // nor I
        assertEquals("", TvLink.normalize(null))
    }

    @Test fun onlyOurLinksOpenThePage() {
        assertEquals("NA79BVDB", TvLink.parse(Uri.parse("https://account.sourovstore.dev/link?c=NA79BVDB")))
        assertEquals("NA79BVDB", TvLink.parse(Uri.parse("https://ACCOUNT.sourovstore.dev/link/?c=na79-bvdb")))
        assertEquals("NA79BVDB", TvLink.parse(Uri.parse("moviehouse://link?c=NA79BVDB")))
        assertNull(TvLink.parse(Uri.parse("https://account.sourovstore.dev/download")))
        assertNull(TvLink.parse(Uri.parse("https://evil.example/link?c=NA79BVDB")))
        assertNull(TvLink.parse(Uri.parse("https://share.sourovstore.dev/t/movie/1")))
        assertNull(TvLink.parse(Uri.parse("https://account.sourovstore.dev/link")))
        assertNull(TvLink.parse(null))
    }

    @Test fun aScanIsOurLinkOrTheBareCodeAndNothingElse() {
        assertEquals("NA79BVDB", TvLink.fromScan("https://account.sourovstore.dev/link?c=NA79BVDB"))
        assertEquals("NA79BVDB", TvLink.fromScan("NA79 BVDB"))
        assertEquals("", TvLink.fromScan("https://example.com/?c=NA79BVDB"))
        assertEquals("", TvLink.fromScan("WIFI:S:home;P:secret;;"))
        assertEquals("", TvLink.fromScan(""))
        assertEquals("", TvLink.fromScan(null))
    }

    @Test fun theReaderReadsTheTvsOwnQr() {
        val url = "https://account.sourovstore.dev/link?c=NA79BVDB"
        val size = 320
        val m = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size, mapOf(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M,
        ))
        // A camera frame: the QR in a 640 × 480 grey picture, rows padded to a stride of 704.
        val w = 640; val h = 480; val stride = 704
        val data = ByteArray(stride * h) { 0x80.toByte() }
        val ox = (w - size) / 2; val oy = (h - size) / 2
        for (y in 0 until size) for (x in 0 until size)
            data[(oy + y) * stride + ox + x] = if (m.get(x, y)) 0x10.toByte() else 0xF0.toByte()
        val reader = MultiFormatReader().apply {
            setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
        }
        assertEquals(url, decodeLuminance(reader, data, stride, w, h))
        assertEquals("NA79BVDB", TvLink.fromScan(decodeLuminance(reader, data, stride, w, h)))
        // The same bytes through the camera path: a frame object as CameraX hands it over
        // (Y plane first, padded rows) — the reader must see the link.
        val frame = object : androidx.camera.core.ImageProxy {
            override fun close() {}
            override fun getCropRect() = android.graphics.Rect(0, 0, w, h)
            override fun setCropRect(rect: android.graphics.Rect?) {}
            override fun getFormat() = android.graphics.ImageFormat.YUV_420_888
            override fun getHeight() = h
            override fun getWidth() = w
            override fun getPlanes(): Array<androidx.camera.core.ImageProxy.PlaneProxy> = arrayOf(object : androidx.camera.core.ImageProxy.PlaneProxy {
                override fun getRowStride() = stride
                override fun getPixelStride() = 1
                override fun getBuffer(): java.nio.ByteBuffer = java.nio.ByteBuffer.wrap(data)
            })
            override fun getImageInfo(): androidx.camera.core.ImageInfo = throw UnsupportedOperationException()
            override fun getImage(): android.media.Image? = null
        }
        assertEquals(url, decode(reader, frame))
        // A frame with nothing on it is simply null, never an exception.
        assertNull(decodeLuminance(reader, ByteArray(stride * h) { 0x80.toByte() }, stride, w, h))
        assertNull(decodeLuminance(reader, ByteArray(0), stride, w, h))
    }
}
