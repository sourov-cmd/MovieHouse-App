package dev.sourovstore.moviehouse.download

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * A DOWNLOAD'S ARTWORK, OFFLINE (owner, 2026-09-17 and again 2026-09-23)
 * =============================================================================
 * *"অফলাইনে ডাউনলোড করা ভিডিওর ব্যানার দেখাচ্ছে না কেনো এটাও ফিক্সড করিয়েন"* — reported twice, so the
 * first fix (write the picture next to the video) was not enough on its own. Two holes are closed
 * here and both are asserted:
 *
 * ১. A download that has no kept picture — an old one, or one whose fetch never finished — is
 *    fetched again the next time the shelf draws it ([PosterStore.needsFetch]), and one that has
 *    its picture is never fetched twice.
 * ২. The picture is drawn from a bitmap decoded by us ([PosterStore.decode]), so no image loader's
 *    cache or network policy sits between a file on this phone and the row that draws it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PosterOfflineTest {

    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun pngBytes(): ByteArray {
        val bmp = Bitmap.createBitmap(324, 486, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.RED)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }

    @Test
    fun `a download with no kept picture and a real url is fetched, one with a picture is not`() {
        assertTrue(PosterStore.needsFetch(stored = false, url = "https://pbcdn.aoneroom.com/image/a.jpg"))
        assertFalse(PosterStore.needsFetch(stored = true, url = "https://pbcdn.aoneroom.com/image/a.jpg"))
    }

    @Test
    fun `nothing is fetched for a download that has no artwork url at all`() {
        assertFalse(PosterStore.needsFetch(stored = false, url = null))
        assertFalse(PosterStore.needsFetch(stored = false, url = ""))
        // A TMDB-style path is not a URL: it cannot be fetched, and pretending otherwise would
        // leave a row waiting for a picture that can never arrive.
        assertFalse(PosterStore.needsFetch(stored = false, url = "/abc123.jpg"))
    }

    @Test
    fun `the kept file is found by the download's own id and decodes to a bitmap`() {
        val id = "mb-dl:6710468887840180800:1:1:480:hin"
        assertNull(PosterStore.stored(ctx, id))
        PosterStore.file(ctx, id).writeBytes(pngBytes())

        val kept = PosterStore.stored(ctx, id)
        assertNotNull(kept)
        val bmp = PosterStore.decode(kept!!)
        assertNotNull(bmp)
        assertEquals(324, bmp!!.width)
        // Decoded once: the same file gives the same bitmap back rather than being read again.
        assertTrue(PosterStore.decode(kept) === bmp)
    }

    @Test
    fun `deleting a download takes its picture with it`() {
        val id = "mb-dl:82258967610676552:1:2:1080:org"
        PosterStore.file(ctx, id).writeBytes(pngBytes())
        assertNotNull(PosterStore.stored(ctx, id))
        PosterStore.forget(ctx, id)
        assertNull(PosterStore.stored(ctx, id))
    }

    @Test
    fun `a file that is not a picture is never drawn as one`() {
        val id = "mb-dl:broken"
        PosterStore.file(ctx, id).writeBytes(ByteArray(2048) { 7 })
        assertNull(PosterStore.decode(PosterStore.stored(ctx, id)!!))
    }
}
