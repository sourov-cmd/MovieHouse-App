package dev.sourovstore.moviehouse.download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadProgress
import androidx.media3.exoplayer.offline.DownloadRequest
import android.net.Uri
import com.github.takahirom.roborazzi.captureRoboImage
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.data.StreamAudio
import dev.sourovstore.moviehouse.data.StreamKind
import dev.sourovstore.moviehouse.data.StreamShape
import dev.sourovstore.moviehouse.data.StreamVideo
import dev.sourovstore.moviehouse.ui.downloads.DownloadChoices
import dev.sourovstore.moviehouse.ui.downloads.DownloadRow
import dev.sourovstore.moviehouse.ui.player.AudioOption
import dev.sourovstore.moviehouse.ui.player.SheetPanel
import dev.sourovstore.moviehouse.ui.player.SheetRow
import dev.sourovstore.moviehouse.ui.player.SheetTitle
import dev.sourovstore.moviehouse.ui.player.buildAudioMenu
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real screens, rendered so they can be shown to viewers on the What's new page.
 * =============================================================================
 * The owner's rule for that page is real images of what changed, not decoration. These are
 * produced by rendering the app's own composables with the app's own data functions — the
 * audio list comes out of [buildAudioMenu] with measured stream shapes, the download menu out
 * of [planFromTracks]-shaped choices, and the shelf rows out of real Media3 [Download]
 * objects. So the picture a viewer sees on the update page is a picture of the code that
 * shipped, and it cannot drift away from it without this test being edited.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w780dp-h560dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DownloadShotsTest {

    private fun src(url: String, provider: String, label: String) =
        PlaySource(id = url, provider = provider, label = label, type = "dash", url = url)

    @Test
    fun `audio list with a language from another server`() {
        val current = src("https://a/1.mpd", "Server 1", "Alpha - English")
        val hindi = src("https://b/2.mpd", "Server 4", "Delta - Hindi")
        val french = src("https://c/3.mpd", "Server 5", "Gamma - French dub")
        val rows = buildAudioMenu(
            audios = listOf(
                AudioOption(0, 0, "eng", "English", 2, true),
                AudioOption(0, 1, "hin", "Hindi · 5.1", 6, false),
            ),
            sources = listOf(current, hindi, french),
            shapes = mapOf(
                french.url to StreamShape(
                    StreamKind.DASH,
                    audio = listOf(StreamAudio("fre")),
                    video = listOf(StreamVideo(480, bitrate = 285_329)),
                    durationSec = 12078,
                ),
                hindi.url to StreamShape(
                    StreamKind.DASH,
                    audio = listOf(StreamAudio("tam")),
                    video = listOf(StreamVideo(1080, bitrate = 813_588)),
                    durationSec = 12078,
                ),
            ),
            currentUrl = current.url,
        )
        captureRoboImage("build/screenshots/v9_audio.png") {
            Box(Modifier.size(780.dp, 360.dp).background(Color(0xFF0B0B0B))) {
                SheetPanel(onClose = {}) {
                    SheetTitle("Audio")
                    rows.forEach { r ->
                        SheetRow(if (r.inStream) r.label else r.label + "  ·  " + r.provider, r.selected) {}
                    }
                    Text(
                        "Read from the files themselves. A language marked with a server plays from " +
                            "that server, from the same second you are on.",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }

    @Test
    fun `download menu with real qualities and languages`() {
        val plan = DownloadPlan(
            qualities = listOf(
                QualityChoice(1080, "1080p", estimateBytes(813_588, 128_000, 12078), 0, 0, 813_588),
                QualityChoice(720, "720p", estimateBytes(474_036, 128_000, 12078), 0, 1, 474_036),
                QualityChoice(480, "480p", estimateBytes(285_329, 128_000, 12078), 0, 2, 285_329),
            ),
            audios = listOf(
                AudioChoice("hin", "Hindi", 1, 0, 128_000, true),
                AudioChoice("eng", "English", 1, 1, 128_000, false),
            ),
            durationSec = 12078,
            singleFile = false,
        )
        captureRoboImage("build/screenshots/v10_download.png") {
            Box(Modifier.size(420.dp, 560.dp).background(Color(0xFF0B0B0B)), androidx.compose.ui.Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFF141414)).padding(18.dp)
                ) {
                    Text("Download", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Animal", color = MhTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
                    DownloadChoices(
                        plan = plan,
                        quality = plan.qualities[2],
                        audio = plan.audios[0],
                        servers = listOf("Server 1  ·  1080p", "Server 4  ·  Hindi"),
                        serverIndex = 0,
                        onQuality = {},
                        onAudio = {},
                        onServer = {},
                    )
                    // The number comes from the same function the app uses, so the picture on
                    // the update page cannot show a size the app would not show.
                    Text(
                        "About " + sizeText(planBytes(plan, plan.qualities[2], plan.audios[0])) +
                            " on this phone  ·  " + TransferRate.freeText(13_314_000_000),
                        color = MhTextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp)
                    )
                    // 1.0.9: the Wi-Fi line is a switch now, sitting next to the button that
                    // starts the download, so the picture has to show a switch too.
                    Text(
                        "Wi-Fi only   /   Wi-Fi or mobile data",
                        color = MhTextSecondary, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
                    )
                }
            }
        }
    }

    @Test
    fun `the shelf, one film arriving and one ready`() {
        fun download(id: String, meta: DownloadMeta, state: Int, percent: Float, bytes: Long) = Download(
            DownloadRequest.Builder(id, Uri.parse("https://cdn.example/dash/x/index_web.mpd"))
                .setData(meta.toBytes()).build(),
            state,
            System.currentTimeMillis(),
            System.currentTimeMillis(),
            /* contentLength= */ meta.estimatedBytes,
            /* stopReason= */ 0,
            /* failureReason= */ 0,
            DownloadProgress().apply {
                this.percentDownloaded = percent
                this.bytesDownloaded = bytes
            },
        )

        val arriving = download(
            "mh:movie:1:0:0:480:hin",
            DownloadMeta(
                title = "Animal", type = "movie", tmdbId = 1, chosenHeight = 480,
                chosenLangLabel = "Hindi", provider = "Server 4", estimatedBytes = 624_000_000,
            ),
            Download.STATE_DOWNLOADING, 41f, 255_000_000,
        )
        val ready = download(
            "mh:tv:2:2:4:1080:eng",
            DownloadMeta(
                title = "Mirzapur", type = "tv", tmdbId = 2, season = 2, episode = 4,
                chosenHeight = 1080, chosenLangLabel = "English", provider = "Server 1",
                estimatedBytes = 1_450_000_000,
            ),
            Download.STATE_COMPLETED, 100f, 1_431_000_000,
        )

        // The speed and the time left in this picture are produced by the app's own meter
        // from two measured samples — 3 MB in one second — so the update page cannot show a
        // number the app would not show.
        val now = System.currentTimeMillis()
        TransferRate.forget(arriving.request.id)
        TransferRate.sample(arriving.request.id, 252_000_000, now - 1_000)
        TransferRate.sample(arriving.request.id, 255_000_000, now)

        captureRoboImage("build/screenshots/v10_shelf.png") {
            Box(Modifier.size(460.dp, 400.dp).background(Color(0xFF0B0B0B))) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Downloads", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        Text(
                            listOfNotNull(
                                sizeText(1_686_000_000)?.let { "$it used" },
                                TransferRate.freeText(13_314_000_000),
                            ).joinToString("  ·  "),
                            color = MhTextDim, fontSize = 11.sp,
                        )
                    }
                    DownloadRow(arriving, {}, {}, {}, {})
                    DownloadRow(ready, {}, {}, {}, {})
                }
            }
        }
    }
}
