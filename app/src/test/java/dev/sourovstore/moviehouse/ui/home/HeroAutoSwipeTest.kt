package dev.sourovstore.moviehouse.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import coil3.Image
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.support.retryOnHarnessRace
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MovieHouseTheme
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * THE FRONT PAGE CHANGES ON ITS OWN, ON THE CLOCK, WITHOUT A FINGER (owner, 2026-09-20).
 *
 * *"নিজে নিজে Swipe হবে না। হাতে করে Swipe করা যায়"* — manual works, automatic does not.
 * That is a statement about a timer, so it is checked against a timer rather than by
 * looking at a still picture: the hero is drawn and the test then waits past the seven
 * seconds the screen holds a page, on the same clock the screen runs on. If the second
 * title is on screen afterwards, the loop really ran. If the loop were broken — the
 * mistake this app actually shipped, where the effect's own key restarted it on every
 * tick so it waited seven seconds from zero forever — the title would still be the first
 * one and this fails.
 *
 * No network: the artwork is the real poster in the test resources, handed to Coil.
 *
 * The screen is built inside `runComposeUiTest` rather than by a rule, so that
 * [retryOnHarnessRace] can hand a failed attempt a brand new environment: on 2026-09-28 a
 * frame performed on a background dispatcher collided with this test's own measuring and
 * threw `performMeasureAndLayout called during measure layout`, failing a build on main
 * whose identical tree had just passed. Only that collision is retried; a hero that does
 * not move still fails on the first attempt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class HeroAutoSwipeTest {

    private val railId = "hero-swipe-shelf"
    private val art =
        "https://pbcdn.aoneroom.com/image/2026/08/13/74335e556c5b62c21f03f87f89603903.webp"

    private class HeldImage(private val bmp: Bitmap) : Image {
        override val size: Long get() = bmp.allocationByteCount.toLong()
        override val width: Int get() = bmp.width
        override val height: Int get() = bmp.height
        override val shareable: Boolean get() = true
        override fun draw(canvas: Canvas) { canvas.drawBitmap(bmp, 0f, 0f, null) }
    }

    @Before
    fun setUp() {
        Settings.init(ApplicationProvider.getApplicationContext())
        val bytes = javaClass.classLoader!!.getResourceAsStream("hero_art.jpg")!!.use { it.readBytes() }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!
        val answer = object : Interceptor {
            override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
                SuccessResult(HeldImage(bmp), chain.request, DataSource.MEMORY, null, null, false, false)
        }
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ctx).components { add(answer) }.build())
    }

    private fun card(id: Int, title: String) = Card(
        id = id, type = "movie", title = title, year = "2026",
        poster = art, posterHi = art, backdrop = art, mbGenres = listOf("Drama"),
    )

    /** True when the billboard itself is showing this title (the shelf below shows it too). */
    @OptIn(ExperimentalTestApi::class)
    private fun ComposeUiTest.hero(meta: String, title: String): Boolean = runCatching {
        onNode(hasText(title) and hasText(meta)).assertExists()
    }.isSuccess

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun theHeroMovesOnByItself() = retryOnHarnessRace { runComposeUiTest {
        MbMemory.rememberHome(railId, listOf(card(1, "First Frame"), card(2, "Second Frame")))
        // The clock runs in real time here on purpose. Freezing it and stepping it makes an
        // assertion wait for an idle frame that never comes, and the run hangs rather than
        // fails — measured on this machine. Waiting on the real clock is bounded and honest:
        // seven seconds pass, and the page either moved or it did not.
        setContent {
            MovieHouseTheme {
                Box(Modifier.size(360.dp, 780.dp).background(MhBg)) {
                    MbHome(
                        layout = MovieBoxClient.Layout(
                            rails = listOf(
                                MovieBoxClient.Rail(
                                    id = railId, title = "Trending Now", subjectType = 1, tab = "home",
                                ),
                            ),
                            tabs = listOf(MovieBoxClient.Tab(id = "home", title = "Home")),
                            legacyVisible = true,
                            posterTitles = false,
                        ),
                        topInset = 24.dp, bottomInset = 0.dp,
                        onOpen = {}, onSearch = {}, onNotifications = {},
                        onProfile = {}, onScrolling = {},
                    )
                }
            }
        }
        // The billboard's own node is the one carrying BOTH the name and the year-and-genre
        // line beneath it; a shelf's poster below carries the name alone, so matching on the
        // pair targets the hero and nothing else.
        val meta = "2026   ·   Drama"
        waitUntil(timeoutMillis = 5_000) { hero(meta, "First Frame") }

        // Seven seconds is what the screen waits before it moves on by itself. Nothing a
        // finger did: the clock moved and the page followed.
        waitUntil(timeoutMillis = 20_000) { hero(meta, "Second Frame") }
    } }
}

