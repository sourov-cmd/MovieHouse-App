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
import dev.sourovstore.moviehouse.ui.home.HeroFrame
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

    /**
     * The synthetic 16:9 artwork: a 1152x648 frame with a 4%-wide colour border on each
     * edge — RED on the left, BLUE on the right, GREEN across the top, YELLOW along the
     * bottom. The billboard slot used to be 302 dp tall (AR 1.19) for this 1.78 picture, so
     * the red and the blue edges were exactly what got cut off; with the slot at 16:9 both
     * are on screen, and this test proves it by finding those four colours.
     */
    private var wide: Bitmap? = null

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
        val wideBytes =
            javaClass.classLoader!!.getResourceAsStream("hero_art_wide.png")!!.use { it.readBytes() }
        wide = BitmapFactory.decodeByteArray(wideBytes, 0, wideBytes.size)
        check(wide != null && wide!!.width > 0) { "hero_art_wide.png did not decode" }
        val hero = HeldImage(wide!!)
        val answer = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
                // The billboard draws the wide artwork; the small poster beside the name and
                // every card keeps the real one. Both are already in memory.
                val wants = chain.request.data.toString()
                val held = if (wants.contains("wide-art")) hero else HeldImage(bmp)
                return SuccessResult(
                    held, chain.request, DataSource.MEMORY, null, null, false, false,
                )
            }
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

    /** The billboard's own picture is the synthetic 16:9 frame with its four coloured edges. */
    private val wideArt = "https://pbcdn.aoneroom.com/image/wide-art.webp"

    private fun card() = Card(
        id = 9001,
        type = "movie",
        title = "Garage-er Gangster",
        year = "2026",
        poster = art,
        posterHi = art,
        backdrop = wideArt,
        // Every real catalogue card carries its cover's BlurHash (their `cover.thumbnail`),
        // and the band behind the bar is drawn from that hash's average — a card without
        // one cannot exist on a real shelf, and without it this fixture's band can only
        // ever be the plain ground. This hash is the synthetic artwork's own, computed
        // from hero_art_wide.png itself (its average is RGB 127,128,117).
        blur = "LIF={s;uz};uB7a|fQa|*5WrW-Wr",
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

        // 1. THE WHOLE ARTWORK, BOTH EDGES INCLUDED (owner, 2026-09-20).
        //
        // The synthetic frame is red along its left edge, blue along its right, green across
        // its top and yellow along its bottom, 4% wide each. The old 302 dp slot was AR 1.19
        // against this 1.78 picture: it kept 67.1% of the width and threw the red and the
        // blue edges away, which is the crop the owner kept reporting. Both edges on screen
        // means nothing is cut.
        //
        // The artwork's height is its own shape over the page's width — 360 dp / (16/9) =
        // 202.5 dp = 405 px at 2x, the very band measured in his own screenshots.
        val artTop = artworkTopRow(img)
        println("MEASURED artwork top row = $artTop px, page bg = ${pageBg.toList()}")
        assertTrue(
            "no row of the frame carried the artwork's own left and right edges together — " +
                "the billboard was not drawn at all",
            artTop >= 0,
        )

        val artH = (img.width / HeroFrame.ART_AR).toInt()
        // The edges are read from the MIDDLE of the artwork, where the billboard's own dark
        // gradient is not over the picture: a colour averaged through that gradient is a
        // colour nobody sees.
        val rows = (artTop + artH * 30 / 100) until (artTop + artH * 70 / 100)
        val red = colourAt(img, 6, rows)
        val blue = colourAt(img, img.width - 7, rows)
        println("MEASURED red-left=${red.toList()} blue-right=${blue.toList()} rows=$rows artH=$artH")

        assertTrue(
            "the artwork's LEFT edge (red) is not on screen — the picture is still cut on " +
                "the left ($red)",
            isRed(red),
        )
        assertTrue(
            "the artwork's RIGHT edge (blue) is not on screen — the picture is still cut on " +
                "the right ($blue)",
            isBlue(blue),
        )

        // 2. THE BAND BEHIND THE BAR IS THE PICTURE, BLURRED — AND THE SHARP PICTURE IS NOT
        //    UNDER THE BAR (owner, 2026-09-20).
        //
        // Both halves of his own instruction, and they pull in opposite directions:
        //
        //   * *"top bar (status/time/battery + tabs + search) must be BLURRED-poster style
        //     like the original"* — so the band the bar sits on must carry the artwork's own
        //     colour, not the page background. Measured on his own screenshots of theirs, the
        //     strip's hue matched the billboard's exactly (delta 0 degrees) while ours was a
        //     flat dark ground (delta 301 degrees);
        //   * and the earlier complaint that the bar and the tabs were sitting ON the
        //     artwork still holds — so the SHARP picture must begin below them.
        //
        // Pixels per dp, straight off the frame: the shot is a 360 dp-wide screen, so px/dp
        // is its own width over 360. (A Bitmap's `density` is 320 DPI here — a DPI, not a
        // scale factor — and multiplying dp by it is how this assertion first read 24,960.)
        val pxPerDp = img.width / 360f
        val stripBottom = (HeroFrame.TOP_STRIP_DP * pxPerDp).toInt()
        println("MEASURED strip bottom row $stripBottom px, artwork top $artTop px")

        // 2a. the band carries the picture.
        val bandColour = band(img, 0, stripBottom)
        println("MEASURED band=$bandColour page=${pageBg.toList()}")
        assertTrue(
            "the band behind the bar ($bandColour) is the page background — the poster was " +
                "not blurred into it",
            distance(bandColour, pageBg) > 24,
        )

        // 2b. and the sharp picture starts below it.
        assertTrue(
            "the sharp artwork starts at row $artTop but the bar and the tab strip reach row " +
                "$stripBottom — the artwork is being drawn behind them",
            artTop >= stripBottom - 3,
        )

        // 3. The billboard is really drawn, not a blank band.
        val middle = band(img, artTop + artH * 60 / 100, artTop + artH * 90 / 100)
        println("MEASURED middle=${middle.toList()} page=${pageBg.toList()}")
        assertTrue(
            "the billboard band ($middle) is empty — no artwork was drawn",
            distance(middle, pageBg) > 24,
        )
    }

    /**
     * The artwork's first row, found from the picture itself: the synthetic frame is red on
     * its left 4% and blue on its right 4%, so the first row that carries BOTH is the
     * artwork's own first row. Nothing about the bar's colours is assumed, and nothing that
     * is only red (the wordmark) or only blue can be mistaken for it.
     */
    private fun artworkTopRow(img: Bitmap): Int {
        for (y in 0 until img.height) {
            val l = pixelAt(img, 6, y)
            val r = pixelAt(img, img.width - 7, y)
            if (isRed(l) && isBlue(r)) return y
        }
        return -1
    }

    private fun pixelAt(img: Bitmap, x: Int, y: Int): IntArray {
        val p = img.getPixel(x.coerceIn(0, img.width - 1), y.coerceIn(0, img.height - 1))
        return intArrayOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
    }

    /**
     * Red-dominant, whatever the gradient over it has done to the brightness.
     *
     * The threshold is high on purpose. Since 2026-09-20 the band behind the bar carries the
     * SAME picture, blurred, so a generous threshold finds the blur's washed-out red at row 0
     * and calls that the artwork's top — which is how this test first failed. A blur averages
     * the edge colour with its neighbours, so only the sharp frame reaches a saturated edge;
     * the artwork's own top row is the first one that does.
     */
    private fun isRed(c: IntArray) =
        c[0] >= 150 && c[0] > c[1] + 60 && c[0] > c[2] + 60

    /** Blue-dominant, likewise. */
    private fun isBlue(c: IntArray) =
        c[2] >= 150 && c[2] > c[0] + 60 && c[2] > c[1] + 60

    /** Whether a mean colour is the given colour, allowing for the scrim over it. */
    private fun isNear(c: IntArray, r: Int, g: Int, b: Int): Boolean =
        c[0] > r - 90 && c[1] > g - 90 && c[2] > b - 90 &&
            (if (r == 0xFF) c[0] > c[1] + 40 && c[0] > c[2] + 40 else true) &&
            (if (b == 0xFF) c[2] > c[0] + 40 && c[2] > c[1] + 40 else true) &&
            (if (g == 0xFF) c[1] > c[0] + 40 && c[1] > c[2] + 40 else true)

    /** The mean colour down a single column, across the artwork's rows. */
    private fun colourAt(img: Bitmap, x: Int, rows: IntRange): IntArray {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        for (y in rows) {
            if (x < 0 || x >= img.width) continue
            val p = img.getPixel(x, y)
            r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
        }
        return if (n == 0L) intArrayOf(0, 0, 0)
        else intArrayOf((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

    private fun colourAtBandRows(img: Bitmap, from: Int, to: Int): IntArray {
        var r = 0L; var g = 0L; var b = 0L; var n = 0L
        for (y in from until minOf(to, img.height)) {
            for (x in 0 until img.width step 2) {
                val p = img.getPixel(x, y)
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
        }
        return if (n == 0L) intArrayOf(0, 0, 0)
        else intArrayOf((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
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
