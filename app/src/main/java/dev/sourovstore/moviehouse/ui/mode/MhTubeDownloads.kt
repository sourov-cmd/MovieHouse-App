package dev.sourovstore.moviehouse.ui.mode

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeCaptionTrack
import dev.sourovstore.moviehouse.data.TubeChapter
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubePlayback
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.data.TubeStream
import dev.sourovstore.moviehouse.data.TubeVideo
import dev.sourovstore.moviehouse.download.DownloadMeta
import dev.sourovstore.moviehouse.download.Downloads
import dev.sourovstore.moviehouse.download.TubeDecoderCheck
import dev.sourovstore.moviehouse.download.TubeDownloadLocation
import dev.sourovstore.moviehouse.download.PosterStore
import dev.sourovstore.moviehouse.download.TubeDownloads
import dev.sourovstore.moviehouse.download.sizeText
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * MH TUBE — DOWNLOADS (owner, 2026-12-10 — night queue 1)
 * =============================================================================
 * Saving a video for offline, on the app's own download engine
 * ([TubeDownloads]) — the same cache, service and Wi-Fi-only setting as a
 * MovieHouse film, on the Tube's own shelf in the Library tab.
 *
 * - [TubeDownloadSheet]: the watch page's Download action, arranged as
 *   Flow's download sheet is (header card with folder and free space,
 *   Video tiles, codec row, Audio Track and Subtitles dropdowns,
 *   Audio Only tiles, one red Download button). Every quality is
 *   offered with its estimated
 *   size — muxed files, the taller adaptive pictures (saved with their
 *   companion sound), and the audio-only tracks. One copy per video: a
 *   new download replaces the saved copy.
 * - [TubeDownloadsSection]: the Library tab's Downloads section — every
 *   saved or saving video with the engine's own progress, Pause / Resume /
 *   Delete, and a tap on a finished one opens it on the watch page, which
 *   plays the saved copy without the network. A finished download keeps
 *   for 30 days, renewed by opening the app — the row prints the days
 *   left, the same rule as the MovieHouse shelf.
 */
/**
 * The watch page's Download sheet, arranged as Flow's download sheet is
 * (its code read 2026-12-18, own code here): a header card with the
 * video and the folder its file goes to with the space left there, the
 * Video qualities as tiles three across (quality, approximate size,
 * HD/2K/4K badge), a codec row when the chosen height comes in more
 * than one codec, an Audio Track dropdown when the video carries
 * more than one track (it opens on the Preferred Audio Language's
 * track, else the original, and the companion sound an adaptive
 * picture downloads with is that track's), a Subtitles dropdown
 * (Off or one of the video's tracks; the language chosen last time
 * opens selected, Flow's rule), the Audio Only tracks as tiles two
 * across (the original and the preferred track first, the rest
 * behind Flow's All languages), and one full-width red Download
 * button naming the choice.
 *
 * Every height the answer offers is listed, Flow's way: a muxed file
 * stands alone, a taller adaptive picture is saved with its companion
 * sound (the size on its tile counts both), and offline play merges
 * the pair. The folder line names where the file
 * goes — the app's own folder, or the folder picked in Settings >
 * Downloads — with the space left there and Flow's Change button,
 * which opens the system folder picker right here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubeDownloadSheet(
    playback: TubePlayback,
    // The mime type of the picture actually playing, when the caller
    // has a player: Flow's Auto codec falls back to it.
    playingCodecMime: String? = null,
    // In the wide layout the sheet stands in the supporting pane
    // itself, Flow's side panel, instead of rising over the page.
    inPane: Boolean = false,
    // The watch page's chapters for the file's chapters tag.
    chapters: List<TubeChapter> = emptyList(),
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val revision = Downloads.revision
    val existing = remember(revision, playback.videoId) {
        TubeDownloads.forVideo(context, playback.videoId)
    }
    // One tile per height, tallest first — muxed and adaptive alike; a
    // height may come in more than one codec, which the codec row under
    // the tiles then chooses. An adaptive tile's size counts its
    // companion sound too.
    val byHeight = remember(playback.videoId) {
        playback.videoStreams
            .groupBy { it.height }
            .mapValues { (_, same) ->
                // Flow's ladder puts SDR before HDR at a height, so
                // the sheet opens on the SDR form unless picked.
                same.sortedWith(
                    compareBy<TubeStream> { it.isHdr }
                        .thenByDescending { it.bitrate },
                )
            }
            .entries.sortedByDescending { it.key }
    }
    // Which of the sheet's formats this device plays smoothly, by
    // itag, asked off the main thread like Flow; null until the
    // decoders answer, and nothing is marked before then.
    val smoothItags by produceState<Set<Int>?>(null, playback.videoId) {
        value = withContext(Dispatchers.Default) {
            playback.videoStreams
                .filter { TubeDecoderCheck.playsSmoothly(context, it) }
                .map { it.itag }
                .toSet()
        }
    }
    fun playsSmoothly(stream: TubeStream): Boolean =
        smoothItags == null || stream.itag in smoothItags!!
    // The tracks a video download can pair with, Flow's order: the
    // original first, then the dubs by their printed name. The row
    // opens on the Preferred Audio Language's track when the video
    // carries it, else the original — the same pick the engine
    // makes when no sheet stands in front of it.
    val audioTracks = remember(playback.videoId) {
        playback.audioTracks(stable = false)
            .sortedWith(
                compareByDescending<dev.sourovstore.moviehouse.data.TubeAudioTrack> {
                    it.isOriginal
                }.thenBy { it.label.orEmpty().lowercase() },
            )
    }
    // The track the sheet opens on — also the one whose Audio Only
    // tiles stand before All languages, as Flow keeps them.
    val openingAudioTrackKey = remember(playback.videoId) {
        playback.preferredAudioTrack(
            stable = false,
            preferredLanguage = TubeSettingsStore.preferredAudioLanguage,
        )?.key ?: audioTracks.firstOrNull { it.isOriginal }?.key
            ?: audioTracks.firstOrNull()?.key
    }
    var videoAudioTrackKey by remember(playback.videoId) {
        mutableStateOf(openingAudioTrackKey)
    }
    val companion = remember(playback.videoId, videoAudioTrackKey) {
        TubeDownloads.companionStream(playback, videoAudioTrackKey)
    }
    val companionBytes = companion?.let {
        TubeDownloadRules.estimateBytes(it.bitrate, playback.lengthSeconds)
    } ?: 0L
    fun tileBytes(stream: TubeStream): Long? =
        TubeDownloadRules.estimateBytes(stream.bitrate, playback.lengthSeconds)
            ?.plus(if (stream.isMuxed) 0L else companionBytes)
    // Flow's audio ladder: the original track first, then the dubs
    // by language, each highest bitrate first — a bitrate-first
    // list would open on whichever dub sorted first.
    val audioStreams = remember(playback.videoId) {
        playback.audioStreams.sortedWith(
            compareByDescending<TubeStream> { it.isOriginalAudio }
                .thenBy { it.audioTrackLanguage.orEmpty().lowercase() }
                .thenByDescending { it.bitrate },
        )
    }
    var allLanguages by remember(playback.videoId) { mutableStateOf(false) }
    // Opens on the tallest height up to the Download quality setting
    // (Flow's preselect; 720p until changed) — taller heights are one
    // tap away, not a surprise download.
    val openingHeight = byHeight.firstOrNull {
        it.key <= TubeSettingsStore.defaultDownloadHeight
    }?.key ?: byHeight.lastOrNull()?.key
    var chosenHeight by remember(playback.videoId) {
        mutableStateOf(openingHeight)
    }
    // And in the codec Flow's chain picks for that height: the
    // Default Download Codec, then (Auto's promise) the codec the
    // last download took, then the codec of the picture actually
    // playing; the first of those the height offers stands, else
    // the height's own first stream.
    fun openingCodec(streams: List<TubeStream>): String? {
        // Left to choose, the pick keeps to what this device plays
        // smoothly when any of the height's formats do, as Flow's
        // sheet chooses; a codec picked by hand is never overridden.
        val smoothOffered = streams.filter { playsSmoothly(it) }
            .map { tubeCodecLabel(it) }.distinct()
        val offered = smoothOffered.ifEmpty {
            streams.map { tubeCodecLabel(it) }.distinct()
        }
        val candidates = listOfNotNull(
            TubeSettingsStore.defaultDownloadCodec
                .takeIf { it != TubeSettingsStore.DOWNLOAD_CODEC_AUTO }
                ?.replace("H.264", "H264"),
            TubeSettingsStore.lastDownloadCodec.takeIf { it.isNotBlank() },
            playingCodecMime?.takeIf { it.isNotBlank() }
                ?.let { tubeCodecLabelFromMime(it) },
        )
        return candidates.firstOrNull { it in offered }
            ?: offered.firstOrNull()
    }
    var manualCodec by remember(playback.videoId) {
        mutableStateOf<String?>(null)
    }
    var chosenAudio by remember(playback.videoId) { mutableStateOf<TubeStream?>(null) }
    var subtitleChoice by remember(playback.videoId) {
        mutableStateOf<TubeCaptionTrack?>(
            playback.captions.firstOrNull {
                it.languageCode == TubeSettingsStore.lastDownloadSubtitleLanguage &&
                    TubeSettingsStore.lastDownloadSubtitleLanguage.isNotBlank()
            },
        )
    }
    var refused by remember { mutableStateOf(false) }
    // Flow's Change button: the system folder picker, grant kept, and
    // the folder line below follows the pick at once.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) TubeDownloadLocation.onPicked(context, uri)
    }

    val heightStreams = byHeight.firstOrNull { it.key == chosenHeight }?.value.orEmpty()
    val chosenCodec = manualCodec ?: openingCodec(heightStreams)
    val codecs = heightStreams.map { tubeCodecLabel(it) }.distinct()
    val videoStream = heightStreams.firstOrNull { tubeCodecLabel(it) == chosenCodec }
        ?: heightStreams.firstOrNull()
    val audioOnly = chosenAudio
        ?: audioStreams.firstOrNull().takeIf { byHeight.isEmpty() }
    val chosen = audioOnly ?: videoStream
    val choiceLabel = when {
        audioOnly != null -> tubeAudioTitle(audioOnly)
        videoStream != null -> listOfNotNull(
            tubeQualityLabel(videoStream),
            sizeText(tileBytes(videoStream))?.let { "~$it" },
        ).joinToString(" · ")
        else -> ""
    }

    val content: @Composable () -> Unit = {
        Column(if (inPane) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Download",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = MhTextPrimary)
            }
        }
        HorizontalDivider(color = MhTextSecondary.copy(alpha = 0.2f))
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(top = 12.dp, bottom = 16.dp),
        ) {
            // Header card: the video, and the folder with the space left.
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MhCard)
                    .padding(top = 12.dp, bottom = 4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!playback.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = playback.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(96.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MhBg),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            // Original titles (Flow): the sheet header
                            // names the video as the watch page does.
                            rememberTubeDisplayTitle(
                                playback.videoId, playback.title,
                            ),
                            color = MhTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playback.channelName.isNotBlank()) {
                            Text(
                                playback.channelName,
                                color = MhTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                // The folder the file goes to, the space left there,
                // and Change — Flow's header-card folder row.
                val folderLabel = TubeDownloadLocation.label(context)
                val free = remember(folderLabel) {
                    TubeDownloadLocation.freeBytes(context)
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = MhTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "$folderLabel · " +
                            "${Formatter.formatShortFileSize(context, free)} free",
                        color = MhTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { folderPicker.launch(null) }) {
                        Text("Change", color = MhTubeAccent, fontSize = 13.sp)
                    }
                }
            }

            if (byHeight.isEmpty() && audioStreams.isEmpty()) {
                Text(
                    "No download streams available",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                if (existing.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MhTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            "Replaces the copy you already downloaded",
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                if (byHeight.isNotEmpty()) {
                    TubeDownloadSectionHeader("Video")
                    TubeDownloadTileGrid(byHeight, columns = 3) { (height, streams), modifier ->
                        // The tile sizes the codec it would download
                        // (Flow's tileOption): the picked codec on
                        // the chosen height, the chain's pick on
                        // every other height.
                        val tileCodec = if (height == chosenHeight) {
                            chosenCodec
                        } else {
                            openingCodec(streams)
                        }
                        val stream = streams.firstOrNull {
                            tubeCodecLabel(it) == tileCodec
                        } ?: streams.first()
                        val size = sizeText(tileBytes(stream))
                        // Flow's warning when none of this height's
                        // formats plays smoothly here.
                        val stutters = smoothItags != null &&
                            streams.none { playsSmoothly(it) }
                        TubeDownloadTile(
                            title = tubeQualityLabel(stream),
                            detail = listOfNotNull(
                                size?.let { "~$it" },
                                "May stutter here".takeIf { stutters },
                            ).joinToString(" \u00b7 ").ifEmpty { null },
                            badge = when {
                                height >= 2160 -> "4K"
                                height >= 1440 -> "2K"
                                height >= 1080 -> "HD"
                                else -> null
                            },
                            checked = audioOnly == null && height == chosenHeight,
                            onClick = {
                                chosenHeight = height
                                chosenAudio = null
                                manualCodec = null
                            },
                            modifier = modifier,
                        )
                    }
                    if (audioOnly == null && codecs.size > 1 && videoStream != null) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            codecs.forEach { codec ->
                                TubeDownloadTile(
                                    title = codec,
                                    detail = null,
                                    badge = null,
                                    checked = tubeCodecLabel(videoStream) == codec,
                                    onClick = { manualCodec = codec },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (audioOnly == null && audioTracks.size > 1) {
                        TubeDownloadDropdown(
                            label = "Audio Track",
                            value = audioTracks
                                .firstOrNull { it.key == videoAudioTrackKey }
                                ?.let { tubeDownloadTrackLabel(it) }.orEmpty(),
                            options = audioTracks.map { track ->
                                tubeDownloadTrackLabel(track) to {
                                    videoAudioTrackKey = track.key
                                }
                            },
                            modifier = Modifier.padding(
                                start = 16.dp, end = 16.dp, top = 12.dp,
                            ),
                        )
                    }
                    if (audioOnly == null && playback.captions.isNotEmpty()) {
                        TubeDownloadDropdown(
                            label = "Subtitles",
                            value = subtitleChoice?.pickerLabel ?: "Off",
                            options = listOf("Off" to { subtitleChoice = null }) +
                                playback.captions.map { track ->
                                    track.pickerLabel to { subtitleChoice = track }
                                },
                            modifier = Modifier.padding(
                                start = 16.dp, end = 16.dp, top = 12.dp,
                            ),
                        )
                    }
                }

                if (audioStreams.isNotEmpty()) {
                    TubeDownloadSectionHeader("Audio Only")
                    // Before All languages, Flow shows the original
                    // track's tiles and the preferred track's; a
                    // tile picked from the full list stays shown.
                    val primaryAudio = audioStreams.filter {
                        it.isOriginalAudio ||
                            it.audioTrackKey == openingAudioTrackKey
                    }.ifEmpty { audioStreams }
                    val shownAudio = if (allLanguages) {
                        audioStreams
                    } else {
                        (primaryAudio + listOfNotNull(chosenAudio)).distinct()
                    }
                    TubeDownloadTileGrid(shownAudio, columns = 2) { stream, modifier ->
                        val size = sizeText(
                            TubeDownloadRules.estimateBytes(
                                stream.bitrate, playback.lengthSeconds,
                            ),
                        )
                        TubeDownloadTile(
                            title = tubeAudioTitle(stream),
                            detail = listOfNotNull(
                                size?.let { "~$it" },
                                stream.audioTrackLanguage,
                                "Dubbed".takeUnless { stream.isOriginalAudio },
                            ).joinToString(" \u00b7 ").ifEmpty { null },
                            badge = null,
                            checked = stream == audioOnly,
                            onClick = { chosenAudio = stream },
                            modifier = modifier,
                        )
                    }
                    if (shownAudio.size < audioStreams.size) {
                        TextButton(
                            onClick = { allLanguages = true },
                            modifier = Modifier.padding(start = 4.dp),
                        ) {
                            Text("All languages", color = MhTubeAccent)
                        }
                    }
                }

                if (refused) {
                    Text(
                        "The download could not be started. Try again.",
                        color = MhTubeAccent,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                Button(
                    onClick = {
                        val stream = chosen
                        if (stream != null &&
                            TubeDownloads.start(
                                context, playback, stream,
                                companionPick = companion,
                                chapters = chapters,
                            ) != null
                        ) {
                            if (stream.isAudioOnly || subtitleChoice == null) {
                                TubeDownloads.clearSubtitle(context, playback.videoId)
                            } else {
                                TubeDownloads.startSubtitleSave(
                                    context, playback.videoId, subtitleChoice!!,
                                )
                            }
                            if (playback.captions.isNotEmpty()) {
                                TubeSettingsStore.setLastDownloadSubtitleLanguage(
                                    subtitleChoice?.languageCode.orEmpty(),
                                )
                            }
                            if (!stream.isAudioOnly) {
                                TubeSettingsStore.setLastDownloadCodec(
                                    tubeCodecLabel(stream)
                                        .removeSuffix(" HDR"),
                                )
                            }
                            onDismiss()
                        } else {
                            refused = true
                        }
                    },
                    enabled = chosen != null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MhTubeAccent,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                        .height(52.dp),
                ) {
                    Icon(
                        Icons.Outlined.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (choiceLabel.isBlank()) "Download" else "Download $choiceLabel",
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        }
    }
    if (inPane) {
        content()
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MhBg,
        ) { content() }
    }
}

/** Flow's section header: small, semibold, accent coloured. */
@Composable
private fun TubeDownloadSectionHeader(text: String) {
    Text(
        text,
        color = MhTubeAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}

/** Equal tiles in rows; a short last row keeps the tile width. */
@Composable
private fun <T> TubeDownloadTileGrid(
    items: List<T>,
    columns: Int,
    tile: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item -> tile(item, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One choice tile: the checked one fills with the accent colour. */
@Composable
private fun TubeDownloadTile(
    title: String,
    detail: String?,
    badge: String?,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(if (checked) 28.dp else 12.dp))
            .background(if (checked) MhTubeAccent else MhCard)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                title,
                color = if (checked) Color.White else MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (badge != null) {
                Text(
                    badge,
                    color = if (checked) MhTubeAccent else MhTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (checked) Color.White else MhBg)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        if (detail != null) {
            Text(
                detail,
                color = if (checked) Color.White.copy(alpha = 0.85f) else MhTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One read-only dropdown row of the sheet (Subtitles). */
@Composable
private fun TubeDownloadDropdown(
    label: String,
    value: String,
    options: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            trailingIcon = {
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = MhTextPrimary,
                unfocusedTextColor = MhTextPrimary,
                focusedBorderColor = MhTextSecondary,
                unfocusedBorderColor = MhTextSecondary.copy(alpha = 0.5f),
                focusedLabelColor = MhTextSecondary,
                unfocusedLabelColor = MhTextSecondary,
                focusedTrailingIconColor = MhTextSecondary,
                unfocusedTrailingIconColor = MhTextSecondary,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .matchParentSize()
                .clickable { expanded = true },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (optionLabel, onSelect) ->
                DropdownMenuItem(
                    text = { Text(optionLabel, color = MhTextPrimary, fontSize = 15.sp) },
                    onClick = {
                        onSelect()
                        expanded = false
                    },
                )
            }
        }
    }
}

/** The quality as Flow prints it, HDR named when the form is HDR. */
private fun tubeQualityLabel(stream: TubeStream): String =
    stream.qualityDisplayLabel

/**
 * The codec option a stream is, as Flow lists them: codec and HDR
 * together ("VP9", "VP9 HDR"), so each form is picked by name.
 */
private fun tubeCodecLabel(stream: TubeStream): String =
    tubeCodecLabelFromMime(stream.mimeType) +
        if (stream.isHdr) " HDR" else ""

private fun tubeCodecLabelFromMime(mimeType: String): String {
    val mime = mimeType.lowercase()
    return when {
        "av01" in mime -> "AV1"
        "vp9" in mime || "vp09" in mime -> "VP9"
        "avc1" in mime || "mp4v" in mime -> "H264"
        else -> mimeType.substringBefore(";").substringAfter("/")
            .uppercase().ifBlank { "MP4" }
    }
}

/** An audio tile's title: format and bitrate, as Flow prints them. */
/**
 * The Audio Track row's words, as Flow prints them: YouTube's own
 * track name (which already says original on the original), else
 * the language with the original named, else the original word
 * alone when nothing names the track.
 */
private fun tubeDownloadTrackLabel(
    track: dev.sourovstore.moviehouse.data.TubeAudioTrack,
): String {
    val label = track.label?.takeIf { it.isNotBlank() }
        ?: track.language?.takeIf { it.isNotBlank() }
        ?: return if (track.isOriginal) "Original" else "Audio Track"
    return if (track.isOriginal &&
        !label.contains("original", ignoreCase = true)
    ) {
        "$label \u00b7 original"
    } else {
        label
    }
}

private fun tubeAudioTitle(stream: TubeStream): String {
    val mime = stream.mimeType.lowercase()
    val format = when {
        "opus" in mime -> "Opus"
        "mp4a" in mime || "audio/mp4" in mime -> "M4A"
        "webm" in mime -> "WebM"
        else -> "Audio"
    }
    val kbps = if (stream.bitrate > 0) stream.bitrate / 1000 else 0
    return if (kbps > 0) "$format $kbps kbps" else format
}

/** The Library tab's Downloads section: the Tube's own shelf. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubeDownloadsSection(
    onOpenVideo: (video: TubeVideo) -> Unit,
) {
    val context = LocalContext.current
    val revision = Downloads.revision
    // The engine reports changes, but a transfer in flight also needs a
    // ticking clock for its percentage — the MovieHouse shelf's shape.
    var tick by remember { mutableIntStateOf(0) }
    val downloads = remember(revision, tick) { TubeDownloads.all(context) }
    val active = downloads.any {
        it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED
    }
    LaunchedEffect(active) {
        while (active) {
            delay(1000)
            tick++
        }
    }
    var deleteTarget by remember { mutableStateOf<Download?>(null) }

    deleteTarget?.let { target ->
        val meta = DownloadMeta.fromBytes(target.request.data)
        val deleteTitle = rememberTubeDisplayTitle(
            meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                ?: TubeDownloadRules.videoIdOf(target.request.id).orEmpty(),
            meta?.title.orEmpty(),
        )
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete download?", color = MhTextPrimary) },
            text = {
                Text(
                    "\"$deleteTitle\" will be removed from this phone.",
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TubeDownloads.remove(context, target)
                    deleteTarget = null
                }) { Text("Delete", color = MhTubeAccent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Keep", color = MhTextPrimary)
                }
            },
            containerColor = MhCard,
        )
    }

    if (downloads.isEmpty()) {
        // The empty shelf card every other Library shelf uses, so
        // Downloads does not stand as bare text among cards
        // (b54a9b19 Library photo).
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MhCard),
        ) {
            Text(
                text = "No downloads yet",
                color = MhTextSecondary,
                fontSize = 14.sp,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }
    downloads.forEach { download ->
        TubeDownloadRow(
            download = download,
            onOpen = {
                val meta = DownloadMeta.fromBytes(download.request.data)
                val videoId = meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                    ?: TubeDownloadRules.videoIdOf(download.request.id)
                if (videoId != null) {
                    onOpenVideo(
                        TubeVideo(
                            videoId = videoId,
                            title = meta?.title.orEmpty(),
                            channelName = meta?.tubeChannel.orEmpty(),
                            channelId = null,
                            thumbnailUrl = meta?.poster,
                            durationText = null,
                            viewCountText = null,
                            publishedText = null,
                        ),
                    )
                }
            },
            onPause = { TubeDownloads.pause(context, download) },
            onResume = { TubeDownloads.resume(context, download) },
            onDelete = { deleteTarget = download },
        )
    }
}

/** One saved or saving video: poster, title, the engine's own state, its actions. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TubeDownloadRow(
    download: Download,
    onOpen: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelected: () -> Unit = {},
) {
    val context = LocalContext.current
    val meta = DownloadMeta.fromBytes(download.request.data)
    val done = download.state == Download.STATE_COMPLETED
    Column(
        Modifier
            .fillMaxWidth()
            .background(if (selected) MhCard else Color.Transparent)
            .clickable(enabled = done) {
                if (selectionMode) onToggleSelected() else onOpen()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Flow's row in selection mode leads with a checkbox; only
            // finished downloads are selectable there.
            if (selectionMode && done) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggleSelected() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = MhTubeAccent,
                        uncheckedColor = MhTextSecondary,
                        checkmarkColor = Color.White,
                    ),
                )
            }
            Box(
                Modifier
                    .width(120.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard),
            ) {
                // The poster kept beside the download first, so the row has
                // its picture offline; the saved URL is the fallback.
                val art: Any? = PosterStore.stored(context, download.request.id)
                    ?: meta?.poster?.takeIf { it.isNotBlank() }
                if (art != null) {
                    AsyncImage(
                        model = art,
                        contentDescription = meta?.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    // Original titles (Flow): a stored download row
                    // follows the switch like a history card does.
                    text = rememberTubeDisplayTitle(
                        meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                            ?: TubeDownloadRules.videoIdOf(download.request.id)
                                .orEmpty(),
                        meta?.title?.ifBlank { null } ?: "Downloaded video",
                    ),
                    color = MhTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val merging = download.request.id in
                    TubeDownloadLocation.mergingIds
                val sub = listOfNotNull(
                    meta?.tubeChannel?.takeIf { it.isNotBlank() },
                    if (merging) {
                        "Merging audio & video…"
                    } else {
                        TubeDownloads.stateText(download)
                    },
                ).joinToString(" • ")
                Text(
                    text = sub,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (download.request.id in TubeDownloadLocation.mergingIds) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                color = MhTubeAccent,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (download.state == Download.STATE_DOWNLOADING ||
            download.state == Download.STATE_QUEUED
        ) {
            val pct = download.percentDownloaded
            Spacer(Modifier.height(6.dp))
            if (!pct.isNaN() && pct >= 0f) {
                LinearProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    color = MhTubeAccent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(
                    color = MhTubeAccent,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (!selectionMode) Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            when (download.state) {
                Download.STATE_DOWNLOADING, Download.STATE_QUEUED ->
                    TextButton(onClick = onPause) {
                        Text("Pause", color = MhTextPrimary, fontSize = 13.sp)
                    }
                Download.STATE_STOPPED, Download.STATE_FAILED ->
                    TextButton(onClick = onResume) {
                        Text("Resume", color = MhTubeAccent, fontSize = 13.sp)
                    }
            }
            TextButton(onClick = onDelete) {
                Text("Delete", color = MhTextSecondary, fontSize = 13.sp)
            }
        }
    }
}


/**
 * A finished download that deletes when swiped toward its end edge,
 * arranged as Flow's download rows are (its code read 2026-12-20, own
 * code here): start-to-end never dismisses, the red ground with the
 * delete mark stands behind the row while it moves, selection mode
 * turns the gesture off, and TalkBack gets Delete as a custom action
 * because a swipe is not reachable from a screen reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeDownloadSwipeDelete(
    enabled: Boolean,
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        content()
        return
    }
    // Not saveable: a download brought back by Undo must not return
    // already swiped away and delete itself again.
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Delete") {
                        onDelete()
                        true
                    },
                )
            },
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(MhRedDark)
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
            }
        },
    ) {
        // The row draws no ground of its own, so the page colour keeps
        // the red ground hidden under it until it moves.
        Box(Modifier.background(MhBg)) { content() }
    }
}

/** How the Downloads page orders its rows (Flow's DownloadSort). */
private enum class TubeDownloadSort(val label: String) {
    NEWEST("Newest"), OLDEST("Oldest"), LARGEST("Largest"),
    TITLE("Title"), CHANNEL("Channel"),
}

/**
 * The Downloads page of its own, arranged as Flow's DownloadsScreen is
 * (its code read 2026-12-19, own code here): back arrow and title, a
 * "Search downloads" field, the Videos/Music switch under it, the sort
 * chip at the right (Newest, Oldest, Largest, Title, Channel), the
 * storage card (space in MH Tube, space free, the share bar, the
 * Videos/Music split), pull-to-refresh rescanning the engine, then the
 * rows themselves with progress, Pause / Resume / Delete. Audio-only
 * downloads stand under Music, picture downloads under Videos, as
 * Flow splits its lists. Search matches title and channel, Flow's
 * filter. Selection mode is Flow's (checklist, select-all, checkbox
 * rows, floating delete toolbar). A finished row swipes toward its
 * end edge to delete, Flow's way: no confirm, an Undo snackbar, and
 * the file only goes when that snackbar closes without Undo (or the
 * page leaves). Playlists taken with Download all stand as one item
 * in Flow's collections shelf above the rows. Gap named in the
 * checkpoint: no recovery card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TubeDownloadsPage(
    onBack: () -> Unit,
    onOpenVideo: (video: TubeVideo) -> Unit,
) {
    val context = LocalContext.current
    val revision = Downloads.revision
    var tick by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val downloads = remember(revision, tick) { TubeDownloads.all(context) }
    val active = downloads.any {
        it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED
    }
    LaunchedEffect(active) {
        while (active) {
            delay(1000)
            tick++
        }
    }
    var query by remember { mutableStateOf("") }
    var musicKind by remember { mutableStateOf(false) }
    val sortPrefs = remember {
        context.getSharedPreferences("tube_downloads_page", 0)
    }
    var sort by remember {
        mutableStateOf(
            TubeDownloadSort.entries.firstOrNull {
                it.name == sortPrefs.getString("sort", null)
            } ?: TubeDownloadSort.NEWEST,
        )
    }
    var sortOpen by remember { mutableStateOf(false) }
    var recoveryDismissed by remember { mutableStateOf(false) }
    val recoveryLauncher = androidx.activity.compose
        .rememberLauncherForActivityResult(
            androidx.activity.result.contract
                .ActivityResultContracts
                .RequestMultiplePermissions(),
        ) { granted ->
            if (granted.values.any { it }) tick++
        }
    var deleteTarget by remember { mutableStateOf<Download?>(null) }
    // Flow's selection mode: checklist button, "N selected" title,
    // select-all toggle, checkbox rows, floating delete toolbar.
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deleteSelected by remember { mutableStateOf(false) }
    // Flow's swipe delete: the row hides at once, the file goes only
    // when the Undo snackbar closes without Undo, a newer swipe
    // commits the older one, and leaving the page commits the rest.
    var pendingSwipe by remember { mutableStateOf<List<Download>>(emptyList()) }
    // Flow's collections shelf: playlists downloaded as one item stand
    // above the loose downloads; a tap opens the collection's own list
    // here, a long press offers to remove it (files deleted, or only
    // the grouping kept-files hides until a fresh download stands).
    var openCollectionId by remember { mutableStateOf<String?>(null) }
    var removeCollectionId by remember { mutableStateOf<String?>(null) }
    val collectionPrefs = remember {
        context.getSharedPreferences("tube_download_collections", 0)
    }
    var hiddenCollections by remember {
        mutableStateOf(
            collectionPrefs.all.mapValues { (_, v) -> (v as? Long) ?: 0L },
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val latestPending by rememberUpdatedState(pendingSwipe)
    DisposableEffect(Unit) {
        onDispose {
            latestPending.forEach { TubeDownloads.remove(context, it) }
        }
    }
    fun swipeDelete(download: Download) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        pendingSwipe = pendingSwipe + download
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Download deleted",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long,
            )
            pendingSwipe = pendingSwipe.filterNot {
                it.request.id == download.request.id
            }
            if (result != SnackbarResult.ActionPerformed) {
                TubeDownloads.remove(context, download)
            }
        }
    }
    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }
    androidx.activity.compose.BackHandler {
        when {
            selectionMode -> exitSelection()
            openCollectionId != null -> openCollectionId = null
            else -> onBack()
        }
    }

    fun metaOf(download: Download) = DownloadMeta.fromBytes(download.request.data)
    fun isMusic(download: Download): Boolean =
        download.request.mimeType?.startsWith("audio") == true
    val shown = downloads
        .filter { download ->
            pendingSwipe.none { it.request.id == download.request.id }
        }
        .filter { isMusic(it) == musicKind }
        .filter { download ->
            val needle = query.trim()
            needle.isEmpty() ||
                metaOf(download)?.title?.contains(needle, ignoreCase = true) == true ||
                metaOf(download)?.tubeChannel?.contains(needle, ignoreCase = true) == true
        }
        .sortedWith(
            when (sort) {
                TubeDownloadSort.NEWEST ->
                    compareByDescending { metaOf(it)?.createdAt ?: 0L }
                TubeDownloadSort.OLDEST ->
                    compareBy { metaOf(it)?.createdAt ?: 0L }
                TubeDownloadSort.LARGEST ->
                    compareByDescending { it.bytesDownloaded }
                TubeDownloadSort.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) {
                    metaOf(it)?.title.orEmpty()
                }
                TubeDownloadSort.CHANNEL -> compareBy(String.CASE_INSENSITIVE_ORDER) {
                    metaOf(it)?.tubeChannel.orEmpty()
                }
            },
        )
    val shownIds = shown
        .filter { it.state == Download.STATE_COMPLETED }
        .map { it.request.id }
    // One card per playlist taken with Download all, from the members'
    // own meta; complete when every wanted video stands finished.
    val collections = downloads
        .filter { download ->
            isMusic(download) == musicKind &&
                pendingSwipe.none { it.request.id == download.request.id }
        }
        .mapNotNull { download ->
            val meta = metaOf(download)
            val id = meta?.tubeCollectionId?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            if (meta.createdAt <= (hiddenCollections[id] ?: 0L)) {
                return@mapNotNull null
            }
            id to download
        }
        .groupBy({ it.first }, { it.second })
        .map { (id, members) ->
            val metas = members.mapNotNull { metaOf(it) }
            TubeDownloadCollection(
                id = id,
                title = metas.firstOrNull { it.tubeCollectionTitle.isNotBlank() }
                    ?.tubeCollectionTitle ?: "Playlist",
                total = metas.maxOfOrNull { it.tubeCollectionTotal } ?: members.size,
                downloaded = members.count {
                    it.state == Download.STATE_COMPLETED
                },
                bytes = members.sumOf { it.bytesDownloaded },
                cover = metas.firstNotNullOfOrNull {
                    it.poster?.takeIf { poster -> poster.isNotBlank() }
                },
                members = members,
            )
        }
        .sortedBy { it.title.lowercase() }
    val openCollection = collections.firstOrNull { it.id == openCollectionId }
    val videoBytes = downloads.filter { !isMusic(it) }.sumOf { it.bytesDownloaded }
    val musicBytes = downloads.filter { isMusic(it) }.sumOf { it.bytesDownloaded }
    val freeBytes = remember(tick) {
        runCatching {
            android.os.StatFs(context.filesDir.absolutePath).availableBytes
        }.getOrDefault(0L)
    }

    deleteTarget?.let { target ->
        val meta = metaOf(target)
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete download?", color = MhTextPrimary) },
            text = {
                Text(
                    "\"${meta?.title.orEmpty()}\" will be removed from this phone.",
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    TubeDownloads.remove(context, target)
                    deleteTarget = null
                }) { Text("Delete", color = MhTubeAccent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Keep", color = MhTextPrimary)
                }
            },
            containerColor = MhCard,
        )
    }

    if (deleteSelected) {
        val count = selectedIds.size
        AlertDialog(
            onDismissRequest = { deleteSelected = false },
            title = { Text("Delete download?", color = MhTextPrimary) },
            text = {
                Text(
                    if (count == 1) {
                        "Delete 1 download from this device?"
                    } else {
                        "Delete $count downloads from this device?"
                    },
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    downloads
                        .filter { it.request.id in selectedIds }
                        .forEach { TubeDownloads.remove(context, it) }
                    deleteSelected = false
                    exitSelection()
                }) { Text("Delete", color = MhTubeAccent) }
            },
            dismissButton = {
                TextButton(onClick = { deleteSelected = false }) {
                    Text("Cancel", color = MhTextPrimary)
                }
            },
            containerColor = MhCard,
        )
    }

    collections.firstOrNull { it.id == removeCollectionId }?.let { collection ->
        AlertDialog(
            onDismissRequest = { removeCollectionId = null },
            title = { Text("Remove ${collection.title}?", color = MhTextPrimary) },
            text = {
                Text(
                    "Its downloads are deleted too, unless another " +
                        "downloaded playlist holds them.",
                    color = MhTextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    collection.members.forEach { TubeDownloads.remove(context, it) }
                    if (openCollectionId == collection.id) openCollectionId = null
                    removeCollectionId = null
                }) { Text("Delete downloads", color = MhTubeAccent) }
            },
            dismissButton = {
                TextButton(onClick = {
                    val now = System.currentTimeMillis()
                    collectionPrefs.edit().putLong(collection.id, now).apply()
                    hiddenCollections = hiddenCollections + (collection.id to now)
                    if (openCollectionId == collection.id) openCollectionId = null
                    removeCollectionId = null
                }) { Text("Keep files", color = MhTextPrimary) }
            },
            containerColor = MhCard,
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = MhTextPrimary,
                modifier = Modifier
                    .clickable {
                        when {
                            selectionMode -> exitSelection()
                            openCollectionId != null -> openCollectionId = null
                            else -> onBack()
                        }
                    }
                    .padding(8.dp),
            )
            Text(
                text = when {
                    selectionMode -> "${selectedIds.size} selected"
                    openCollection != null -> openCollection.title
                    else -> "Downloads"
                },
                color = MhTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (selectionMode) {
                IconButton(onClick = {
                    selectedIds = if (selectedIds.size == shownIds.size) {
                        emptySet()
                    } else {
                        shownIds.toSet()
                    }
                }) {
                    Icon(
                        Icons.Filled.SelectAll,
                        contentDescription = "Select all",
                        tint = MhTextPrimary,
                    )
                }
            } else if (shownIds.isNotEmpty()) {
                IconButton(onClick = { selectionMode = true }) {
                    Icon(
                        Icons.Filled.Checklist,
                        contentDescription = "Select",
                        tint = MhTextPrimary,
                    )
                }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search downloads") },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(false to "Videos", true to "Music").forEach { (kind, label) ->
                val selected = musicKind == kind
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) MhTubeAccent else MhCard)
                        .clickable {
                            exitSelection()
                            musicKind = kind
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.width(8.dp))
            }
            Spacer(Modifier.weight(1f))
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MhCard)
                        .clickable { sortOpen = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = sort.label,
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = "Sort downloads",
                        tint = MhTextSecondary,
                    )
                }
                DropdownMenu(
                    expanded = sortOpen,
                    onDismissRequest = { sortOpen = false },
                ) {
                    TubeDownloadSort.entries.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.label) },
                            onClick = {
                                sort = option
                                sortPrefs.edit()
                                    .putString("sort", option.name)
                                    .apply()
                                sortOpen = false
                            },
                        )
                    }
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                refreshing = true
                tick++
                refreshing = false
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                if (TubeSettingsStore.downloadsStorageCard) item {
                    // Flow's storage card: used, free, the share bar,
                    // the Videos/Music split.
                    val used = videoBytes + musicBytes
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MhCard)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = Formatter.formatShortFileSize(context, used) +
                                    " in MH Tube",
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            if (freeBytes > 0L) {
                                Text(
                                    text = Formatter.formatShortFileSize(
                                        context, freeBytes,
                                    ) + " free",
                                    color = MhTextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = {
                                used.toFloat() /
                                    (used + freeBytes).coerceAtLeast(1L).toFloat()
                            },
                            color = MhTubeAccent,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = "Videos " +
                                Formatter.formatShortFileSize(context, videoBytes) +
                                " \u00B7 Music " +
                                Formatter.formatShortFileSize(context, musicBytes),
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (openCollection == null && collections.isNotEmpty()) {
                    item(key = "collections") {
                        TubeCollectionsShelf(
                            collections = collections,
                            onOpen = { openCollectionId = it.id },
                            onRemove = { removeCollectionId = it.id },
                        )
                    }
                }
                if (downloads.isEmpty() && !recoveryDismissed) {
                    item(key = "recovery") {
                        // Flow's recovery card: offered on an empty
                        // Downloads page, 16dp padding, 12dp gaps.
                        Column(
                            Modifier
                                .padding(horizontal = 16.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MhCard)
                                .padding(16.dp),
                            verticalArrangement =
                                Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                verticalAlignment =
                                    Alignment.CenterVertically,
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MhTubeAccent,
                                )
                                Text(
                                    text = "Find downloads from an " +
                                        "earlier install",
                                    color = MhTextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = "To list the files an earlier " +
                                    "install saved on this phone, " +
                                    "allow access to videos and audio.",
                                color = MhTextSecondary,
                                fontSize = 14.sp,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement =
                                    Arrangement.spacedBy(
                                        12.dp, Alignment.End,
                                    ),
                            ) {
                                TextButton(
                                    onClick = {
                                        recoveryDismissed = true
                                    },
                                ) {
                                    Text(
                                        "Not now",
                                        color = MhTubeAccent,
                                    )
                                }
                                Button(onClick = {
                                    recoveryLauncher.launch(
                                        arrayOf(
                                            android.Manifest.permission
                                                .READ_MEDIA_VIDEO,
                                            android.Manifest.permission
                                                .READ_MEDIA_AUDIO,
                                        ),
                                    )
                                }) {
                                    Text("Allow access")
                                }
                            }
                        }
                    }
                }
                if (shown.isEmpty()) {
                    item {
                        Text(
                            text = when {
                                query.isNotBlank() ->
                                    "No downloads match your search."
                                musicKind ->
                                    "Songs you download will collect here."
                                else ->
                                    "No downloads yet \u2014 tap Download on a " +
                                        "video to save it for offline."
                            },
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(
                                horizontal = 16.dp, vertical = 16.dp,
                            ),
                        )
                    }
                }
                items(
                    openCollection?.members ?: shown,
                    key = { it.request.id },
                ) { download ->
                  TubeDownloadSwipeDelete(
                    enabled = !selectionMode &&
                        download.state == Download.STATE_COMPLETED,
                    onDelete = { swipeDelete(download) },
                  ) {
                    TubeDownloadRow(
                        download = download,
                        onOpen = {
                            val meta = metaOf(download)
                            val videoId = meta?.tubeVideoId
                                ?.takeIf { it.isNotBlank() }
                                ?: TubeDownloadRules.videoIdOf(download.request.id)
                            if (videoId != null) {
                                onOpenVideo(
                                    TubeVideo(
                                        videoId = videoId,
                                        title = meta?.title.orEmpty(),
                                        channelName = meta?.tubeChannel.orEmpty(),
                                        channelId = null,
                                        thumbnailUrl = meta?.poster,
                                        durationText = null,
                                        viewCountText = null,
                                        publishedText = null,
                                    ),
                                )
                            }
                        },
                        onPause = { TubeDownloads.pause(context, download) },
                        onResume = { TubeDownloads.resume(context, download) },
                        onDelete = { deleteTarget = download },
                        selectionMode = selectionMode,
                        selected = download.request.id in selectedIds,
                        onToggleSelected = {
                            val id = download.request.id
                            selectedIds = if (id in selectedIds) {
                                selectedIds - id
                            } else {
                                selectedIds + id
                            }
                        },
                    )
                  }
                }
            }
        }
    }
    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 16.dp),
    )
    // Flow's floating selection toolbar: inverse surface, summary,
    // delete action, shown only while something is selected.
    AnimatedVisibility(
        visible = selectionMode && selectedIds.isNotEmpty(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 16.dp),
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${selectedIds.size} selected",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            IconButton(onClick = { deleteSelected = true }) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Delete",
                    tint = Color.Black,
                )
            }
        }
    }
    }
}

/** One playlist taken with Download all, as the shelf stands it. */
@androidx.annotation.OptIn(UnstableApi::class)
private data class TubeDownloadCollection(
    val id: String,
    val title: String,
    val total: Int,
    val downloaded: Int,
    val bytes: Long,
    val cover: String?,
    val members: List<Download>,
) {
    val isComplete: Boolean get() = total > 0 && downloaded >= total
}

/**
 * The playlists downloaded as one item, above the loose downloads of
 * the same tab, arranged as Flow's collections shelf is (its code read
 * 2026-12-20, own code here): FolderOpen header with no chevron, square
 * cards whose artwork is the shelf card's 16:9 height, a finished
 * collection prints its size and wears the offline badge, an unfinished
 * one prints "N of M downloaded". A tap opens the collection, a long
 * press offers to remove it.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TubeCollectionsShelf(
    collections: List<TubeDownloadCollection>,
    onOpen: (TubeDownloadCollection) -> Unit,
    onRemove: (TubeDownloadCollection) -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Outlined.FolderOpen,
                contentDescription = null,
                tint = MhTubeAccent,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Playlists and albums",
                color = MhTextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(collections, key = { it.id }) { collection ->
                Column(
                    Modifier
                        .width(123.75.dp)
                        .combinedClickable(
                            onClick = { onOpen(collection) },
                            onLongClick = { onRemove(collection) },
                        )
                        .padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(123.75.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MhCard),
                    ) {
                        if (!collection.cover.isNullOrBlank()) {
                            AsyncImage(
                                model = collection.cover,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (collection.isComplete) {
                            Icon(
                                Icons.Rounded.OfflinePin,
                                contentDescription = "Downloaded",
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = collection.title,
                            color = MhTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (collection.isComplete) {
                                Formatter.formatShortFileSize(
                                    context, collection.bytes,
                                )
                            } else {
                                "${collection.downloaded} of " +
                                    "${collection.total} downloaded"
                            },
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

