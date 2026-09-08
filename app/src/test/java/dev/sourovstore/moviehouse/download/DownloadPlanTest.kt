package dev.sourovstore.moviehouse.download

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The download menu, built from tracks rather than from hope.
 *
 * Every row a viewer can tap carries the exact group and track index it came from, and those
 * two numbers are what [DownloadStarter] turns into a track selection override. That is the
 * whole guarantee behind "the quality you pick is the quality you get", so it is tested here
 * with real Media3 track objects: if the indices ever stop lining up with the formats, this
 * fails before anybody ships it.
 */
// Media3's TrackGroup reaches into android.text.TextUtils in its constructor, so these run
// on Robolectric — the tracks are real Media3 objects, which is the point of the test.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadPlanTest {

    private fun video(height: Int, bitrate: Int) = Format.Builder()
        .setSampleMimeType(MimeTypes.VIDEO_H264)
        .setWidth(height * 16 / 9)
        .setHeight(height)
        .setAverageBitrate(bitrate)
        .build()

    private fun audio(lang: String, channels: Int = 2, bitrate: Int = 128_000, label: String? = null) =
        Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_AAC)
            .setLanguage(lang)
            .setChannelCount(channels)
            .setAverageBitrate(bitrate)
            .setLabel(label)
            .build()

    private fun group(vararg formats: Format, selected: Int = -1): Tracks.Group {
        val tg = TrackGroup(*formats)
        val support = IntArray(formats.size) { C.FORMAT_HANDLED }
        val picked = BooleanArray(formats.size) { it == selected }
        return Tracks.Group(tg, false, support, picked)
    }

    @Test
    fun `every real picture size becomes one row, biggest first`() {
        val tracks = Tracks(
            listOf(
                group(video(1080, 4_000_000), video(720, 2_000_000), video(480, 900_000), selected = 0),
                group(audio("hin"), selected = 0),
            )
        )
        val plan = planFromTracks(tracks, durationSec = 7200)
        assertEquals(listOf("1080p", "720p", "480p"), plan.qualities.map { it.label })
        // The indices are what the download will be pinned to.
        assertEquals(0, plan.qualities[0].groupIndex)
        assertEquals(0, plan.qualities[0].trackIndex)
        assertEquals(2, plan.qualities[2].trackIndex)
        assertEquals(1, plan.audios[0].groupIndex)
        assertEquals("Hindi", plan.audios[0].label)
        assertFalse(plan.singleFile)
    }

    @Test
    fun `two audio tracks in one file are both offered, with their real names`() {
        val tracks = Tracks(
            listOf(
                group(video(720, 2_000_000), selected = 0),
                group(audio("hi", channels = 6), audio("en"), selected = 0),
            )
        )
        val plan = planFromTracks(tracks, durationSec = 3600)
        assertEquals(listOf("Hindi · 5.1", "English"), plan.audios.map { it.label })
        assertTrue(plan.audios[0].isDefault)
        assertFalse(plan.audios[1].isDefault)
        assertEquals(1, plan.audios[1].trackIndex)
    }

    @Test
    fun `one size and one language means there is nothing to ask`() {
        val tracks = Tracks(listOf(group(video(480, 800_000), selected = 0), group(audio("eng"), selected = 0)))
        assertTrue(planFromTracks(tracks, 5400).singleFile)
    }

    @Test
    fun `a size is the file's own arithmetic, and absent when the duration is not known`() {
        // 900 kbps video + 128 kbps audio over an hour.
        val bytes = estimateBytes(900_000, 128_000, 3600)!!
        assertEquals(((900_000L + 128_000L) / 8.0 * 3600).toLong(), bytes)
        assertEquals("441 MB", sizeText(bytes))
        assertNull(estimateBytes(900_000, 128_000, 0))
        assertNull(estimateBytes(null, 128_000, 3600))
        assertNull(sizeText(0))
        assertNull(sizeText(null))
        assertEquals("1.9 GB", sizeText(2_000_000_000))
    }

    @Test
    fun `a track this handset cannot decode is never offered`() {
        val tg = TrackGroup(video(2160, 20_000_000), video(1080, 4_000_000))
        val unsupported = Tracks.Group(
            tg, false,
            intArrayOf(C.FORMAT_UNSUPPORTED_TYPE, C.FORMAT_HANDLED),
            booleanArrayOf(false, true),
        )
        val plan = planFromTracks(Tracks(listOf(unsupported, group(audio("hin"), selected = 0))), 7200)
        assertEquals(listOf("1080p"), plan.qualities.map { it.label })
    }

    @Test
    fun `a download is filed under the film, its quality and its language`() {
        val meta = DownloadMeta(type = "tv", tmdbId = 1399, season = 2, episode = 4)
        assertEquals("mh:tv:1399:2:4:720:hin", DownloadStarter.idFor(meta, 720, "hin"))
        assertEquals("mh:tv:1399:2:4:0:def", DownloadStarter.idFor(meta, 0, ""))
    }

    @Test
    fun `metadata survives the round trip through the download request`() {
        val meta = DownloadMeta(
            title = "Animal", type = "movie", tmdbId = 843527, chosenHeight = 1080,
            chosenLang = "hin", chosenLangLabel = "Hindi", provider = "Server 4",
            estimatedBytes = 1_234_567, durationSec = 12078,
            headers = mapOf("X-MB-Token" to "Edge-Cache-Cookie=..."),
        )
        val back = DownloadMeta.fromBytes(meta.toBytes())!!
        assertEquals(meta, back)
        assertEquals("Animal", back.display)
        assertEquals("Hindi", back.chosenLangLabel)
        // Junk must never crash the shelf.
        assertNull(DownloadMeta.fromBytes("not json".toByteArray()))
        assertNull(DownloadMeta.fromBytes(null))
    }

    @Test
    fun `an episode says which episode it is`() {
        val meta = DownloadMeta(title = "Mirzapur", type = "tv", season = 2, episode = 4)
        assertEquals("Mirzapur · S2 E4", meta.display)
    }
}
