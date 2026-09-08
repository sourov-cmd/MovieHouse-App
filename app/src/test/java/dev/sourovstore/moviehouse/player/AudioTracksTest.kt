package dev.sourovstore.moviehouse.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import dev.sourovstore.moviehouse.ui.player.AudioLabels
import dev.sourovstore.moviehouse.ui.player.SPEED_STEPS
import dev.sourovstore.moviehouse.ui.player.audioGroups
import dev.sourovstore.moviehouse.ui.player.audioPillLabel
import dev.sourovstore.moviehouse.ui.player.pickAudio
import dev.sourovstore.moviehouse.ui.player.readAudioTracks
import dev.sourovstore.moviehouse.ui.player.speedPillLabel
import dev.sourovstore.moviehouse.ui.player.speedRowLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The audio menu, proven on the shapes real files actually have.
 *
 * The tracks below are the ones the gateway's own 1080p DASH multi-audio manifest and a
 * FebBox 4K REMUX carry: three-letter tags, a `und` tag, an E-AC3 5.1 dub, and two Hindi
 * tracks that would otherwise appear twice under the same name.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioTracksTest {

    private fun fmt(
        id: String,
        language: String?,
        channels: Int = 2,
        codec: String? = "mp4a.40.2",
        label: String? = null,
    ): Format = Format.Builder()
        .setId(id)
        .setSampleMimeType("audio/mp4a-latm")
        .setLanguage(language)
        .setChannelCount(channels)
        .setCodecs(codec)
        .setLabel(label)
        .build()

    private fun audioGroup(vararg formats: Format, selected: Int = -1): Tracks.Group =
        Tracks.Group(
            TrackGroup(*formats),
            false,
            IntArray(formats.size) { C.FORMAT_HANDLED },
            BooleanArray(formats.size) { it == selected },
        )

    private fun videoGroup(): Tracks.Group {
        val v = Format.Builder().setSampleMimeType("video/avc").setWidth(1920).setHeight(1080).build()
        return Tracks.Group(TrackGroup(v), false, intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(true))
    }

    @Test
    fun `every language the file carries is offered, and nothing else`() {
        val tracks = Tracks(
            listOf(
                videoGroup(),
                audioGroup(
                    fmt("a1", "hin"),
                    fmt("a2", "eng"),
                    fmt("a3", "tam"),
                    selected = 0,
                ),
            )
        )
        val out = readAudioTracks(tracks)
        assertEquals(listOf("Hindi", "English", "Tamil"), out.map { it.label })
        // The video group must not leak into the audio menu.
        assertEquals(3, out.size)
        // Group numbering counts audio groups only, so the override lands on the right group.
        assertTrue(out.all { it.group == 0 })
        assertEquals(listOf(0, 1, 2), out.map { it.track })
        assertEquals("Hindi", out.first { it.selected }.label)
        assertEquals("Audio · Hindi", audioPillLabel(out))
    }

    @Test
    fun `a track the handset cannot decode is never offered`() {
        val unsupported = Tracks.Group(
            TrackGroup(fmt("a1", "eng"), fmt("a2", "ben")),
            false,
            intArrayOf(C.FORMAT_HANDLED, C.FORMAT_UNSUPPORTED_TYPE),
            booleanArrayOf(true, false),
        )
        val out = readAudioTracks(Tracks(listOf(unsupported)))
        assertEquals(listOf("English"), out.map { it.label })
    }

    @Test
    fun `two tracks of one language are told apart`() {
        val tracks = Tracks(
            listOf(
                audioGroup(
                    fmt("a1", "hin", channels = 2),
                    fmt("a2", "hin", channels = 6, codec = "ec-3"),
                    fmt("a3", "hin", channels = 8, codec = "ac-3", label = "Commentary"),
                    selected = 0,
                )
            )
        )
        val out = readAudioTracks(tracks)
        assertEquals(
            listOf("Hindi", "Hindi · 5.1 · Dolby", "Hindi · Commentary · 7.1 · Dolby"),
            out.map { it.label },
        )
        // Same language twice: the richer track wins, so "Hindi" is not a coin toss.
        assertEquals(8, pickAudio(out, "hi")!!.channels)
    }

    @Test
    fun `an untagged or multi-language track is called Original, never blank`() {
        val out = readAudioTracks(
            Tracks(listOf(audioGroup(fmt("a1", null), fmt("a2", "und"), fmt("a3", "mul"), selected = 0)))
        )
        assertEquals(listOf("Original", "Original", "Original"), out.map { it.label })
        assertEquals("Original", AudioLabels.display(""))
        assertEquals("Bengali", AudioLabels.display("bn-BD"))
        assertEquals("Bengali", AudioLabels.display("ben"))
        assertEquals("Indonesian", AudioLabels.display("id"))
        assertEquals("Polish", AudioLabels.display("pl"))   // platform fallback
        assertEquals("QQ", AudioLabels.display("qq"))       // nothing known: never blank
    }

    @Test
    fun `the Settings name and the file tag meet in the middle`() {
        assertEquals("bn", AudioLabels.code("Bangla"))
        assertEquals("bn", AudioLabels.code("Bengali"))
        assertEquals("te", AudioLabels.code("Telugu"))
        assertNull(AudioLabels.code("Original"))
        assertNull(AudioLabels.code(null))
        assertTrue(AudioLabels.matches("ben", "bn"))
        assertTrue(AudioLabels.matches("bn-BD", "bn"))
        assertTrue(!AudioLabels.matches("eng", "bn"))
        assertTrue(!AudioLabels.matches(null, "bn"))
    }

    @Test
    fun `a language the file does not have leaves the file's own choice alone`() {
        val out = readAudioTracks(
            Tracks(listOf(audioGroup(fmt("a1", "eng"), fmt("a2", "hin"), selected = 1)))
        )
        assertNull(pickAudio(out, "bn"))       // no Bengali here: force nothing
        assertNull(pickAudio(out, null))       // Original: force nothing
        assertEquals("English", pickAudio(out, "en")!!.label)
    }

    @Test
    fun `audio groups are returned in the order the options counted them`() {
        val tracks = Tracks(
            listOf(
                videoGroup(),
                audioGroup(fmt("a1", "hin"), selected = 0),
                videoGroup(),
                audioGroup(fmt("a2", "ben"), fmt("a3", "tam"), selected = 0),
            )
        )
        val out = readAudioTracks(tracks)
        val groups = audioGroups(tracks)
        assertEquals(listOf(0, 1, 1), out.map { it.group })
        assertEquals(2, groups.size)
        // The pair (group, track) must address exactly the format it was read from.
        out.forEach { o ->
            assertEquals(o.language, groups[o.group].getTrackFormat(o.track).language.orEmpty())
        }
    }

    @Test
    fun `speed reads the way YouTube reads`() {
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f), SPEED_STEPS)
        assertEquals("0.25x", speedRowLabel(0.25f))
        assertEquals("0.5x", speedRowLabel(0.5f))
        assertEquals("Normal", speedRowLabel(1f))
        assertEquals("1.25x", speedRowLabel(1.25f))
        assertEquals("1.5x", speedRowLabel(1.5f))
        assertEquals("2x", speedRowLabel(2f))
        assertEquals("Speed", speedPillLabel(1f))
        assertEquals("1.5x", speedPillLabel(1.5f))
    }
}
