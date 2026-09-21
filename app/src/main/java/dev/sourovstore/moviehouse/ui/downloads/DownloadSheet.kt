package dev.sourovstore.moviehouse.ui.downloads

import androidx.compose.foundation.background
import dev.sourovstore.moviehouse.data.MbRegistry
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlayCache
import dev.sourovstore.moviehouse.data.PlayResponse
import dev.sourovstore.moviehouse.data.PlaySource
import dev.sourovstore.moviehouse.download.AudioChoice
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.DownloadShelf
import dev.sourovstore.moviehouse.download.DownloadStarter
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.QualityChoice
import dev.sourovstore.moviehouse.download.TransferRate
import dev.sourovstore.moviehouse.download.planBytes
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * Choosing what to download, from what the film really offers.
 * =============================================================================
 * Netflix asks two questions before it starts a download — how good, and in which language —
 * and every answer it offers is one the file can actually deliver. This sheet does the same,
 * and it will not offer a row it has not measured: the qualities and languages here come
 * out of the stream's own tracks, read by the same engine that will do the downloading.
 *
 * When a stream turns out to carry only one quality and one language, there is nothing to
 * ask, so the sheet says what it is and starts. Silence would be better than a menu of one.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadSheet(
    type: String,
    tmdbId: Int,
    title: String,
    year: String?,
    poster: String?,
    runtimeMin: Int?,
    season: Int?,
    episode: Int?,
    episodeTitle: String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Reading what this film offers") }
    var prepared by remember { mutableStateOf<DownloadStarter.Prepared?>(null) }
    var candidates by remember { mutableStateOf<List<PlaySource>>(emptyList()) }
    var candidateIndex by remember { mutableIntStateOf(0) }
    // Once the viewer has picked a server by hand, a later answer must not move it.
    var serverTouched by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf<QualityChoice?>(null) }
    var audio by remember { mutableStateOf<AudioChoice?>(null) }
    var started by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }

    // The helper holds an open loader, so it is released the moment the sheet goes away.
    val close: () -> Unit = { prepared?.release(); prepared = null; onClose() }

    // The measured list is the truth; the cache is only a head start to show.
    // ---------------------------------------------------------------------
    // The owner's report, 2026-09-21: the sheet offered two servers, both carrying one
    // language, on Neagley and on most titles, and only the first would download — and
    // separately, that our app shows languages the other catalogue does not have. Both
    // faults came from one decision: whatever was already cached was used as the whole
    // answer. His screenshot showed what that list was — "Server 1 · Hindi" and
    // "Server 2 · Hindi" are labels our own resolver builds from the title's bracket, not
    // labels the measured catalogue makes (its 58 sources for this title carry ten
    // languages and no bare one). A cached pair of those, taken as the answer, is a sheet
    // that lost nine languages and can advertise one no catalogue measured.
    //
    // So the sheet now shows the cache to fill the first moment, then replaces it with what
    // the gateway measured — the quick call the Play tap already waits on (1.1 s for this
    // title), then the deep pass (13-20 s) — and remembers that measured list. Our own
    // resolver runs only when neither call answers, and its list is never mixed in, because
    // the audio menu has to be the catalogue's own list and nothing else.
    LaunchedEffect(type, tmdbId, season, episode) {
        Downloads.init(context)
        var list = PlayCache.get(type, tmdbId, season, episode)?.sources.orEmpty()
        candidates = downloadOrder(list)
        candidateIndex = preferredIndex(candidates, title)

        fun publish(extra: List<PlaySource>) {
            if (extra.isEmpty()) return
            list = extra
            candidates = downloadOrder(list)
            if (!serverTouched) candidateIndex = preferredIndex(candidates, title)
            runCatching {
                PlayCache.put(type, tmdbId, season, episode, PlayResponse(sources = list))
            }
        }

        if (list.isEmpty()) status = "Looking for a server that can be saved"

        // The catalogue only answers for its own ids. A title that arrived from the other
        // library carries a local negative one and would come back 404, which is how this
        // sheet ended up on two servers instead of ten in the first place.
        val gwId = gatewayIdFor(tmdbId, title, type, year)
        val quick = if (gwId > 0) {
            runCatching { Api.play(type, gwId, season, episode, full = false) }
                .getOrNull()?.sources.orEmpty()
        } else emptyList()
        if (quick.isNotEmpty()) publish(quick)

        val deep = if (gwId > 0) {
            runCatching { Api.play(type, gwId, season, episode, full = true) }
                .getOrNull()?.sources.orEmpty()
        } else emptyList()
        // The deep pass measures every server, so it is used for what it adds to the quick
        // one; the two together are the catalogue's own list.
        if (deep.isNotEmpty()) publish(mergeServerLists(deep, quick))

        // Last resort only, and never joined to a measured answer: this list names editions
        // from the title's bracket, which is how a language no catalogue has reaches a menu.
        if (list.isEmpty()) {
            runCatching {
                MovieBoxClient.resolve(type, title, year, season, episode, startIndex = 1)
            }.getOrNull()?.let { publish(it) }
        }

        if (list.isEmpty()) {
            failure = "No server for this title can be saved right now. Try again in a minute."
        }
    }

    // Open candidates one after another until one really answers. A server that cannot be
    // read is not a film that cannot be downloaded.
    LaunchedEffect(candidates, candidateIndex) {
        val src = candidates.getOrNull(candidateIndex) ?: return@LaunchedEffect
        prepared?.release()
        prepared = null
        // The viewer is told which server is being read and how many there are, because a
        // spinner that says nothing for half a minute reads as a broken app. Twelve seconds
        // is the allowance per server: measured against live sources, one that has not
        // answered by then is a server that is not going to answer, and moving on is faster
        // than waiting on it.
        status = "Reading " + src.provider.ifBlank { "the server" } +
            (if (candidates.size > 1) "  (${candidateIndex + 1} of ${candidates.size})" else "")
        val runtimeSec = (runtimeMin ?: 0) * 60
        val p = DownloadStarter.open(context, src, runtimeSec, timeoutMs = 12_000)
        if (p == null) {
            if (candidateIndex + 1 < candidates.size) candidateIndex += 1
            else failure = "None of the servers answered for a download. Try again in a minute."
            return@LaunchedEffect
        }
        prepared = p
        quality = p.plan.qualities.firstOrNull()
        audio = p.plan.audios.firstOrNull { it.isDefault } ?: p.plan.audios.firstOrNull()
    }

    Dialog(onDismissRequest = close) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF141414))
                .padding(18.dp)
        ) {
            Text("Download", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text(
                if (type == "tv" && season != null && episode != null) "$title · S$season E$episode"
                else title,
                color = MhTextSecondary, fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))

            val p = prepared
            when {
                failure != null -> {
                    Text(failure!!, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(16.dp))
                    SheetButton("Close") { close() }
                }

                started -> {
                    Text(
                        "Saving to this phone. You can leave this page — progress is on the Downloads tab.",
                        color = Color.White, fontSize = 13.sp, lineHeight = 19.sp
                    )
                    Spacer(Modifier.height(16.dp))
                    SheetButton("Done") { close() }
                }

                p == null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(color = MhRed, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(status, color = MhTextSecondary, fontSize = 13.sp)
                    }
                }

                else -> {
                    DownloadChoices(
                        plan = p.plan,
                        quality = quality,
                        audio = audio,
                        servers = candidates.mapIndexed { i, src ->
                            src.provider.ifBlank { "Server ${i + 1}" } +
                                (src.label.takeIf { it.isNotBlank() }?.let { "  ·  $it" } ?: "")
                        },
                        serverIndex = candidateIndex,
                        onQuality = { quality = it },
                        onAudio = { audio = it },
                        onServer = { if (it != candidateIndex) { candidateIndex = it; serverTouched = true } },
                    )

                    Spacer(Modifier.height(14.dp))
                    /*
                     * How big it is, and where that number comes from.
                     * ---------------------------------------------------------------
                     * The owner's report, 2026-09-15: a download from the origin library
                     * does not say how many GB or MB it will be, where the older sources
                     * did. The estimate above is bitrate × duration read out of the
                     * stream's own tracks, and the origin's DASH manifests often declare
                     * no bitrate at all, so it came back null and the line simply said
                     * "Saved on this phone".
                     *
                     * The origin does publish the real size — `size` on its play-info
                     * stream and on every entry of its file list (measured 2026-09-15: a
                     * 1080p HEVC film 2,230,293,520 bytes, its 720p copy 1,487,211,349).
                     * That number is carried on the source as `bytes`, so it is used when
                     * the track estimate has nothing. Their own figure beats our estimate,
                     * and neither is invented: with no size from either, the line still
                     * says nothing rather than a guess.
                     */
                    val src = candidates.getOrNull(candidateIndex)
                    val srcBytes = src?.bytes?.takeIf { it > 0 }
                    val estimate = planBytes(p.plan, quality, audio)
                    val bytes = estimate ?: srcBytes
                    val sizeLine = sizeText(bytes)
                    /*
                     * "About" when the number is for the picture that was chosen, "Up to"
                     * when it is the whole file's size and the chosen rung may be smaller.
                     * An adaptive manifest carries several pictures behind one size, so
                     * saying "about 2.2 GB" for its 480p rung would be a number we know to
                     * be wrong. Their size is still worth showing — it is the ceiling.
                     */
                    val exact = estimate != null ||
                        src?.type?.lowercase() == "mp4" ||
                        (quality?.height ?: 0) >= (src?.height ?: 0)
                    // What it will take, against what this phone actually has left. Read from
                    // the volume the downloads are written to, so the number is this
                    // download's own truth and not a figure about some other storage.
                    val free = remember(quality, audio) { TransferRate.freeBytes(context) }
                    val fits = TransferRate.fitsOnDisk(bytes, free)
                    Text(
                        buildString {
                            append(
                                when {
                                    sizeLine == null -> "Saved on this phone"
                                    exact -> "About $sizeLine on this phone"
                                    else -> "Up to $sizeLine on this phone"
                                }
                            )
                            TransferRate.freeText(free)?.let { append("  ·  ").append(it) }
                        },
                        color = MhTextDim, fontSize = 11.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    // Wi-Fi only stays the default, because nobody should spend their own
                    // data by surprise. But the switch is here, next to the button that
                    // starts the download, and not buried in Settings.
                    DataSwitch(
                        wifiOnly = dev.sourovstore.moviehouse.data.Settings.wifiOnlyDownloads,
                        onChange = { wifiOnly ->
                            dev.sourovstore.moviehouse.data.Settings.updateWifiOnlyDownloads(wifiOnly)
                            runCatching { Downloads.applySettings() }
                        },
                    )
                    if (!fits) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "There is not enough room on this phone for that. Free some space, or " +
                                "pick a smaller size.",
                            color = MhRed, fontSize = 11.sp, lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row {
                        SheetButton("Cancel", primary = false) { close() }
                        Spacer(Modifier.width(10.dp))
                        SheetButton(
                            "Download",
                            enabled = (quality != null || p.plan.qualities.isEmpty()) && fits,
                        ) {
                            val meta = DownloadMeta(
                                title = title,
                                poster = poster,
                                type = type,
                                tmdbId = tmdbId,
                                // Set only for a MovieBox-only title; see DownloadMeta.mbId.
                                mbId = MbRegistry.get(tmdbId)?.subjectId.orEmpty(),
                                season = season,
                                episode = episode,
                                episodeTitle = episodeTitle,
                                sourceId = p.source.id,
                                provider = p.source.provider,
                                sourceType = p.source.type,
                                chosenHeight = quality?.height ?: 0,
                                chosenLang = audio?.lang.orEmpty(),
                                chosenLangLabel = audio?.label.orEmpty(),
                                estimatedBytes = bytes ?: 0,
                                durationSec = p.plan.durationSec,
                                headers = p.source.headers,
                                createdAt = System.currentTimeMillis(),
                            )
                            val id = DownloadStarter.idFor(meta, quality?.height ?: 0, audio?.lang.orEmpty())
                            started = true
                            // The artwork is taken now, while there is a network, and kept
                            // beside the video — see PosterStore.
                            PosterStore.keep(context, id, poster)
                            // Stamped with its owner before the first byte arrives, so the
                            // shelf can be this account's shelf and nobody else's.
                            DownloadShelf.claim(context, id)
                            scope.launch { DownloadStarter.start(context, p, quality, audio, meta, id) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowTitle(t: String) {
    Text(t, color = MhTextDim, fontSize = 11.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun PickRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(16.dp).clip(RoundedCornerShape(8.dp))
                .background(if (on) MhRed else Color(0xFF2E2E2E))
        )
        Spacer(Modifier.width(10.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
    }
}

/**
 * Where the viewer decides whose data pays for this download.
 * Wi-Fi only is the default and stays the default; this is the switch, not a new rule.
 */
@Composable
private fun DataSwitch(wifiOnly: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DataChip("Wi-Fi only", on = wifiOnly) { onChange(true) }
        Spacer(Modifier.width(8.dp))
        DataChip("Wi-Fi or mobile data", on = !wifiOnly) { onChange(false) }
    }
}

@Composable
private fun DataChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) MhRed else Color(0xFF232323))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SheetButton(
    label: String,
    primary: Boolean = true,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    !enabled -> Color(0xFF2A2A2A)
                    primary -> Color.White
                    else -> Color(0xFF2A2A2A)
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = when {
                !enabled -> MhTextDim
                primary -> Color.Black
                else -> Color.White
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * The questions themselves, kept separate from the resolving so they can be looked at — and
 * screenshotted for the What's new page — with real measured tracks and no network at all.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun DownloadChoices(
    plan: dev.sourovstore.moviehouse.download.DownloadPlan,
    quality: QualityChoice?,
    audio: AudioChoice?,
    servers: List<String>,
    serverIndex: Int,
    onQuality: (QualityChoice) -> Unit,
    onAudio: (AudioChoice) -> Unit,
    onServer: (Int) -> Unit,
) {
    Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
        if (plan.qualities.size > 1) {
            RowTitle("Quality")
            plan.qualities.forEach { q ->
                val size = sizeText(q.bytes)
                PickRow(
                    label = q.label + if (size != null) "  ·  about $size" else "",
                    on = quality?.height == q.height,
                ) { onQuality(q) }
            }
        } else {
            val only = plan.qualities.firstOrNull()
            if (only != null) {
                RowTitle("Quality")
                val size = sizeText(only.bytes)
                Text(
                    buildString {
                        append(only.label)
                        if (size != null) append("  ·  about ").append(size)
                        append("  ·  this server offers one size")
                    },
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        if (plan.audios.size > 1) {
            Spacer(Modifier.height(8.dp))
            RowTitle("Audio")
            plan.audios.forEach { a -> PickRow(a.label, on = audio?.label == a.label) { onAudio(a) } }
        } else {
            val one = plan.audios.firstOrNull()
            if (one != null) {
                Spacer(Modifier.height(8.dp))
                RowTitle("Audio")
                Text(
                    one.label + "  ·  the only track this server carries",
                    color = Color.White, fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }

        if (servers.size > 1) {
            Spacer(Modifier.height(10.dp))
            RowTitle("Server")
            servers.forEachIndexed { i, label ->
                PickRow(label = label, on = i == serverIndex) { onServer(i) }
            }
            Text(
                "Different servers carry different languages. Pick one to see what it has.",
                color = MhTextDim, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
