package dev.sourovstore.moviehouse.player

import dev.sourovstore.moviehouse.data.MbAvailability
import dev.sourovstore.moviehouse.data.MbRegion
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.Settings
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.QualityOption
import dev.sourovstore.moviehouse.ui.player.audioMenuPill
import dev.sourovstore.moviehouse.ui.player.bestOfEdition
import dev.sourovstore.moviehouse.ui.player.qualityLabel
import dev.sourovstore.moviehouse.ui.player.settingsHeightCap
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The four things the owner reported on 2026-09-17 about what the player SAYS.
 * =============================================================================
 *  1. *"সবসময় শুধু 720p এই দেখায়"* — the label was the cap, and on Auto the cap was the
 *     phone's own screen height (720 on his CPH1937), so every title said 720p and every
 *     title really was limited to 720.
 *  2. *"খারাপ কোয়ালিটি দিয়ে ভিডিও চালু হয় ... যতক্ষণ না সে App সেটিংস থেকে কিছু না করবে
 *     ততক্ষণ ভালো কোয়ালিটি দিয়েই ভিডিও চালু হবে"* — so Auto has no ceiling, and the
 *     screen-sized ceiling is a choice with a name.
 *  3. *"Audio দেখাচ্ছে English কিন্তু Video চলতেছে অবশ্য বাংলাতেই"* — a single-track file in
 *     a named edition is that edition's language, whatever the manifest's tag says.
 *  4. *"টাইটেলে যে Audio এর কথা বলা হচ্ছে ... অন্য Audio দিয়ে চালু হচ্ছে"* — a row that
 *     names its language opens on that language's copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QualityAudioTruthTest {

    private fun q(h: Int) = QualityOption(h, "${h}p", 1_000_000)

    private fun track(lang: String, label: String, selected: Boolean = true) =
        AudioOption(group = 0, track = 0, language = lang, label = label, channels = 2, selected = selected)

    private fun src(label: String, url: String) =
        PlaySource(id = url, provider = "Server 1", label = label, type = "mp4", url = url, origin = true)

    @Test
    fun `Auto has no ceiling, whatever this phone's screen is`() {
        Settings.updateStreamQuality("Auto")
        assertEquals(0, settingsHeightCap(720))
        assertEquals(0, settingsHeightCap(1080))
    }

    @Test
    fun `Highest available is not quietly capped to the screen`() {
        Settings.updateStreamQuality("Highest available")
        assertEquals(0, settingsHeightCap(720))
    }

    @Test
    fun `the battery-saving ceiling is a choice with a name`() {
        Settings.updateStreamQuality("Match my screen")
        assertEquals(720, settingsHeightCap(720))
        assertEquals(1080, settingsHeightCap(1080))
        // A screen that reports nothing must never end up capped below what used to work.
        assertEquals(0, settingsHeightCap(0))
    }

    @Test
    fun `Data saver means 480, not the screen`() {
        Settings.updateStreamQuality("Data saver")
        assertEquals(480, settingsHeightCap(1080))
    }

    @Test
    fun `the button says what is being decoded`() {
        val list = listOf(q(1080), q(720), q(480))
        assertEquals("1080p", qualityLabel(list, playingWidth = 1920, playingHeight = 1080))
        assertEquals("480p", qualityLabel(list, playingWidth = 854, playingHeight = 480))
        // A CEILING IS NO LONGER PRINTED (owner, 2026-09-25): the pill is the picture on the
        // screen, so an explicit 720 ceiling with a 720 picture reads 720p because of the
        // picture, and never because of the ceiling. See QualityRungTest for the rest.
        assertEquals("720p", qualityLabel(list, playingWidth = 1280, playingHeight = 720))
        // Before the first frame there is nothing to report.
        assertEquals("Auto", qualityLabel(list, playingWidth = 0, playingHeight = 0))
    }

    @Test
    fun `a single track in the Bengali edition is Bengali, not the manifest's tag`() {
        assertEquals(
            "Audio · Bengali",
            audioMenuPill(emptyList(), listOf(track("eng", "English")), editionName = "Bengali"),
        )
    }

    @Test
    fun `a file with two tagged tracks is never overridden`() {
        val rows = emptyList<dev.sourovstore.moviehouse.ui.player.AudioMenuRow>()
        val two = listOf(track("hin", "Hindi", selected = true), track("eng", "English", selected = false))
        assertEquals("Audio · Hindi", audioMenuPill(rows, two, editionName = "Bengali"))
    }

    @Test
    fun `a row that names its language opens on that language's copy`() {
        val hindi = src("Hindi dub", "https://a/hindi.mp4")
        val telugu = src("Telugu dub", "https://a/telugu.mp4")
        assertEquals(hindi.url, bestOfEdition(listOf(telugu, hindi), "Hindi")?.url)
        // And when that edition has nothing at all, playing the film still beats refusing.
        assertEquals(telugu.url, bestOfEdition(listOf(telugu), "Hindi")?.url)
    }

    @Test
    fun `the country the shorts feed asks for is the catalogue's own spelling`() {
        assertEquals("Bangladesh", MbRegion.countryName(Locale.Builder().setRegion("BD").build()))
        assertEquals("India", MbRegion.countryName(Locale.Builder().setRegion("IN").build()))
        assertEquals("Korea", MbRegion.countryName(Locale.Builder().setRegion("KR").build()))
        assertEquals("", MbRegion.countryName(Locale.Builder().setLanguage("en").build()))
    }

    @Test
    fun `the seasons a series really has read as a range`() {
        MbAvailability.remember("7770042234816577656", listOf(14, 15, 16, 17, 18, 19, 20))
        assertEquals("14-20", MbAvailability.seasonSummary("7770042234816577656"))
        MbAvailability.remember("x", listOf(1, 2, 5))
        assertEquals("1-2, 5", MbAvailability.seasonSummary("x"))
        assertEquals("", MbAvailability.seasonSummary("nothing-known"))
    }
}
