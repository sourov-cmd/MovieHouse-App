package dev.sourovstore.moviehouse.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.Image
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE FRONT PAGE, DRAWN AT THE EXACT SIZE OF THE OWNER'S OWN PICTURES, AND MEASURED.
 *
 * 720x1560 is what his reference shots are, which is 360x780dp on a 2x screen, so the
 * qualifiers below are his phone. The artwork is real — one of their own posters, pulled from
 * their host into the test resources and handed to Coil so nothing touches the network while
 * the picture is taken. Everything else is the app's own composables, untouched.
 *
 * The test does not stop at writing the file. It reads the PNG back and asserts the two
 * things the owner actually complained about:
 *
 *  1. the poster's own colour reaches the row the clock sits in — the top band of the frame
 *     must not be the page background;
 *  2. the artwork is really on screen at all, rather than a blank billboard.
 *
 * A screenshot nobody measured is a picture; this is a check.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeroScreenshotTest {

    private val railId = "hero-test-shelf"

    private val art =
        "https://pbcdn.aoneroom.com/image/2026/08/13/74335e556c5b62c21f03f87f89603903.webp"

    /** Page background, from the app's own theme: MhBg #121317. */
    private val pageBg = intArrayOf(0x12, 0x13, 0x17)

    /** A picture Coil can hand back without a network: the real poster, drawn as-is. */
    private class HeldImage(private val bmp: Bitmap) : Image {
        override val size: Long get() = bmp.allocationByteCount.toLong()
        override val width: Int get() = bmp.width
        override val height: Int get() = bmp.height
        override val shareable: Boolean get() = true
        override fun draw(canvas: Canvas) {
            canvas.drawBitmap(bmp, 0f, 0f, null)
        }
    }

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        val bytes = javaClass.classLoader!!.getResourceAsStream("hero_art.jpg")!!.use { it.readBytes() }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        check(bmp != null && bmp.width > 0) { "hero_art.jpg did not decode" }
        val answer = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
                SuccessResult(
                    HeldImage(bmp), chain.request, DataSource.MEMORY, null, null, false, false,
                )
        }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ctx).components { add(answer) }.build())
    }

    private fun layout() = MovieBoxClient.Layout(
        rails = listOf(
            MovieBoxClient.Rail(id = railId, title = "Trending Now", subjectType = 1, tab = "home"),
        ),
        tabs = listOf(MovieBoxClient.Tab(id = "home", title = "Home")),
        legacyVisible = true,
        posterTitles = false,
    )

    private fun card() = Card(
        id = 9001,
        type = "movie",
        title = "Garage-er Gangster",
        year = "2026",
        poster = art,
        posterHi = art,
        backdrop = art,
        mbGenres = listOf("Drama"),
    )

    @Test
    fun theHeroReachesTheStatusBarRowAndIsNotBlank() {
        // The shelf's own first page is what the billboard shows; seeding it is what the
        // screen does after its own fetch, and it keeps this shot off the network.
        MbMemory.rememberHome(railId, listOf(card()))
        val out = "build/screenshots/home_hero.png"
        captureRoboImage(out) {
            MovieHouseTheme {
                Box(Modifier.size(360.dp, 780.dp).background(MhBg)) {
                    MbHome(
                        layout = layout(),
                        topInset = 24.dp,
                        bottomInset = 0.dp,
                        onOpen = {},
                        onSearch = {},
                        onNotifications = {},
                        onProfile = {},
                        onScrolling = {},
                    )
                }
            }
        }

        val img = BitmapFactory.decodeFile(File(out).absolutePath)
        check(img != null) { "no screenshot was written to $out" }

        // 1. The status-bar row carries the poster's colour, not the page's.
        val top = band(img, 6, 14)
        val middle = band(img, 150, 260)
        println("MEASURED top=${top.toList()} middle=${middle.toList()} page=${pageBg.toList()}")
        assertTrue(
            "the status-bar row is still the page background ($top) — the poster's colour " +
                "is not reaching the clock row",
            distance(top, pageBg) > 24,
        )

        // 2. The billboard is really drawn.
        assertTrue(
            "the billboard band ($middle) is empty — no artwork was drawn",
            distance(middle, pageBg) > 24,
        )
    }

    /** The mean colour of a horizontal band, a few rows either side of [from]..[to]. */
    private fun band(img: Bitmap, from: Int, to: Int): IntArray {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        for (y in from until minOf(to, img.height)) {
            for (x in 0 until img.width step 3) {
                val p = img.getPixel(x, y)
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
        }
        return intArrayOf((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    private fun distance(a: IntArray, b: IntArray): Int =
        kotlin.math.abs(a[0] - b[0]) + kotlin.math.abs(a[1] - b[1]) + kotlin.math.abs(a[2] - b[2])
}
