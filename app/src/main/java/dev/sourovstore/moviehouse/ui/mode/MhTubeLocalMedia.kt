package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlaylistRemove
import androidx.compose.material.icons.outlined.QueuePlayNext
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRedDark
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MH TUBE — LOCAL MEDIA (Flow parity, main-chat round 2026-12-19)
 * =============================================================================
 * Flow's Library carries a Local media section: the videos and songs
 * already on the phone, read through MediaStore after the media
 * permissions are granted. This page is that section in our own code:
 * ask for the video and audio permissions together (Flow), scan both
 * collections newest first, list them with their covers, and open a
 * file in-app. Folder grouping follows Flow: bucket folders under
 * All files / Folders chips, Flow's sort and length/quality/
 * portrait/unwatched filters, and the long-press file menu
 * (queue, share, details, hide folder, delete).
 */
data class TubeLocalFile(
    val uri: Uri,
    val title: String,
    val subtitle: String,
    val isVideo: Boolean,
    val durationMs: Long,
    // Flow LocalMediaItem: the MediaStore bucket is the folder.
    val folderId: String = "",
    val folderName: String = "",
    val sizeBytes: Long = 0L,
    val dateAddedMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "",
    val artist: String = "",
    val album: String = "",
    val path: String = "",
    val fileName: String = "",
    val modifiedMs: Long = 0L,
) {
    val folderKey: String get() = folderId.ifBlank { folderName }
}

/** Flow LocalFolder: a bucket of files, newest first inside. */
private data class TubeLocalFolder(
    val id: String,
    val name: String,
    val items: List<TubeLocalFile>,
) {
    val sizeBytes: Long get() = items.sumOf { it.sizeBytes }
}

private fun List<TubeLocalFile>.tubeFolders(): List<TubeLocalFolder> =
    groupBy { it.folderKey }
        .map { (id, items) ->
            TubeLocalFolder(
                id = id,
                name = items.first().folderName,
                items = items.sortedByDescending { it.dateAddedMs },
            )
        }
        .sortedByDescending { it.items.first().dateAddedMs }

private enum class TubeLocalSort(val label: String) {
    DATE_ADDED("Date added"), NAME("Name"), LENGTH("Length"),
    SIZE("Size"), RECENTLY_PLAYED("Recently played"),
}

private enum class TubeLocalLength(val label: String) {
    ANY("Any length"), SHORT("Under 4 min"),
    MEDIUM("4 to 20 min"), LONG("Over 20 min"),
    ;

    fun matches(durationMs: Long): Boolean = when (this) {
        ANY -> true
        SHORT -> durationMs < 4 * 60_000L
        MEDIUM -> durationMs in 4 * 60_000L..20 * 60_000L
        LONG -> durationMs > 20 * 60_000L
    }
}

private enum class TubeLocalQuality(
    val label: String,
    val minShortSide: Int,
    val maxShortSide: Int,
) {
    ANY("Any quality", 0, Int.MAX_VALUE),
    SD("SD", 0, 719), HD("HD", 720, 1079),
    FULL_HD("Full HD", 1080, 2159), UHD("4K", 2160, Int.MAX_VALUE),
    ;

    fun matches(file: TubeLocalFile): Boolean {
        if (this == ANY) return true
        val shortSide = minOf(file.width, file.height)
            .takeIf { it > 0 } ?: return false
        return shortSide in minShortSide..maxShortSide
    }
}

/** Where a file stands with the viewer (Flow WatchState). */
private enum class TubeLocalWatch { NEW, UNWATCHED, IN_PROGRESS, WATCHED }

private const val TUBE_LOCAL_NEW_WINDOW_MS = 7L * 24 * 60 * 60_000L
private const val TUBE_LOCAL_WATCHED_FRACTION = 0.9f

private fun tubeLocalWatchState(
    file: TubeLocalFile,
    fractions: Map<String, Float>,
    lastPlayed: Map<String, Long>,
    nowMs: Long,
): TubeLocalWatch {
    val fraction = fractions[file.uri.toString()]
    return when {
        fraction != null && fraction >= TUBE_LOCAL_WATCHED_FRACTION ->
            TubeLocalWatch.WATCHED
        fraction != null && fraction > 0f -> TubeLocalWatch.IN_PROGRESS
        file.uri.toString() !in lastPlayed &&
            nowMs - file.dateAddedMs in 0..TUBE_LOCAL_NEW_WINDOW_MS ->
            TubeLocalWatch.NEW
        else -> TubeLocalWatch.UNWATCHED
    }
}

private fun localMediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= 34 -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    )
    Build.VERSION.SDK_INT >= 33 -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TubeLocalMediaPage(onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            localMediaPermissions().any {
                ContextCompat.checkSelfPermission(context, it) ==
                    PackageManager.PERMISSION_GRANTED
            },
        )
    }
    var files by remember { mutableStateOf<List<TubeLocalFile>?>(null) }
    // Pull-to-refresh (Flow LocalMediaContent: the box wraps the list,
    // isRefreshing is the repository's own flag, onRefresh rescans).
    // The old list stays on screen while the rescan runs.
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("All") }
    // Flow LocalView: a tab lists every file or its folders.
    var viewFolders by remember { mutableStateOf(false) }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<TubeLocalFile?>(null) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(TubeLocalSort.DATE_ADDED) }
    var length by remember { mutableStateOf(TubeLocalLength.ANY) }
    var quality by remember { mutableStateOf(TubeLocalQuality.ANY) }
    var portraitOnly by remember { mutableStateOf(false) }
    var unwatchedOnly by remember { mutableStateOf(false) }
    var menuFile by remember { mutableStateOf<TubeLocalFile?>(null) }
    var queueOpen by remember { mutableStateOf(false) }
    var localQueue by remember {
        mutableStateOf<List<TubeLocalFile>>(emptyList())
    }
    // Files already left this session, last one nearest, so
    // Previous can walk back like Flow's queue transport.
    var localHistory by remember {
        mutableStateOf<List<TubeLocalFile>>(emptyList())
    }
    // The kept queue is read back after the first scan; until
    // then nothing is saved, so an empty start cannot wipe it.
    var queueRestored by remember { mutableStateOf(false) }
    val queueRows = remember {
        mutableStateListOf<TubeLocalFile>()
    }
    val queueKeys = remember { mutableStateListOf<String>() }
    val queueListState = rememberLazyListState()
    val queueHaptics = LocalHapticFeedback.current
    val queueReorderState =
        rememberReorderableLazyListState(queueListState) {
                from, to ->
            val fromIndex = from.index
            val toIndex = to.index
            if (fromIndex in queueRows.indices &&
                toIndex in queueRows.indices &&
                fromIndex != toIndex
            ) {
                queueRows.add(
                    toIndex,
                    queueRows.removeAt(fromIndex),
                )
                queueKeys.add(
                    toIndex,
                    queueKeys.removeAt(fromIndex),
                )
                localQueue = queueRows.toList()
            }
        }
    fun syncQueueRows() {
        if (queueRows.toList() != localQueue) {
            queueRows.clear()
            queueRows.addAll(localQueue)
            queueKeys.clear()
            val seen = mutableMapOf<String, Int>()
            queueKeys.addAll(localQueue.map { file ->
                val baseKey = file.uri.toString()
                val occurrence = seen[baseKey] ?: 0
                seen[baseKey] = occurrence + 1
                baseKey + "#" + occurrence
            })
        }
    }
    LaunchedEffect(queueOpen, localQueue) {
        if (queueOpen &&
            !queueReorderState.isAnyItemDragging
        ) {
            syncQueueRows()
        }
    }
    val localPrefs = remember {
        context.getSharedPreferences(
            "mh_tube_local_media",
            android.content.Context.MODE_PRIVATE,
        )
    }
    var localRepeat by remember {
        mutableStateOf(
            localPrefs.getString("local_repeat", "OFF")
                ?: "OFF",
        )
    }
    var playNonce by remember { mutableStateOf(0) }
    // Flow videosAsGrid: null follows the window (list on a phone,
    // grid on wider); the top-bar toggle writes the choice.
    var videosAsGridPref by remember {
        mutableStateOf<Boolean?>(
            if (localPrefs.contains("videos_as_grid")) {
                localPrefs.getBoolean("videos_as_grid", false)
            } else {
                null
            },
        )
    }
    val wideWindow =
        androidx.compose.ui.platform.LocalConfiguration.current
            .screenWidthDp >= 600
    val asGrid = filter == "Videos" &&
        (videosAsGridPref ?: wideWindow)
    var hiddenFolders by remember {
        mutableStateOf(
            localPrefs.getStringSet("hidden_folders", emptySet())
                .orEmpty().toSet(),
        )
    }
    var lastPlayed by remember {
        mutableStateOf(
            localPrefs.all.entries
                .filter { it.key.startsWith("last_") }
                .mapNotNull { entry ->
                    (entry.value as? Long)?.let {
                        entry.key.removePrefix("last_") to it
                    }
                }.toMap(),
        )
    }
    var fractions by remember {
        mutableStateOf(
            localPrefs.all.entries
                .filter { it.key.startsWith("frac_") }
                .mapNotNull { entry ->
                    (entry.value as? Float)?.let {
                        entry.key.removePrefix("frac_") to it
                    }
                }.toMap(),
        )
    }
    // Flow selection mode: checklist button, count title, select-all,
    // checkbox rows, floating toolbar (queue, share, delete).
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var shownIds by remember { mutableStateOf<List<String>>(emptyList()) }
    fun exitSelection() {
        selectionMode = false
        selectedIds = emptySet()
    }
    BackHandler(enabled = selectionMode) { exitSelection() }
    var pendingDelete by remember {
        mutableStateOf<List<TubeLocalFile>>(emptyList())
    }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val pending = pendingDelete
        pendingDelete = emptyList()
        if (result.resultCode == Activity.RESULT_OK &&
            pending.isNotEmpty()
        ) {
            // Android 10 consent only grants access; delete now. A
            // trashed file (Android 11+) is already gone, so the same
            // call harmlessly removes nothing there.
            if (Build.VERSION.SDK_INT < 30) {
                pending.forEach { file ->
                    runCatching {
                        context.contentResolver.delete(file.uri, null, null)
                    }
                }
            }
            val gone = pending.map { it.uri }.toSet()
            files = files.orEmpty().filterNot { it.uri in gone }
            localQueue = localQueue.filterNot { it.uri in gone }
            if (playing?.uri in gone) playing = null
            exitSelection()
        }
    }
    fun deleteFiles(targets: List<TubeLocalFile>) {
        if (targets.isEmpty()) return
        when {
            Build.VERSION.SDK_INT >= 30 -> {
                pendingDelete = targets
                deleteLauncher.launch(
                    IntentSenderRequest.Builder(
                        MediaStore.createTrashRequest(
                            context.contentResolver,
                            targets.map { it.uri },
                            true,
                        ).intentSender,
                    ).build(),
                )
            }
            Build.VERSION.SDK_INT >= 29 -> {
                val needsConsent = mutableListOf<TubeLocalFile>()
                var consent: IntentSenderRequest? = null
                targets.forEach { file ->
                    try {
                        if (context.contentResolver.delete(
                                file.uri, null, null,
                            ) > 0
                        ) {
                            files = files.orEmpty()
                                .filterNot { it.uri == file.uri }
                        }
                    } catch (e: RecoverableSecurityException) {
                        needsConsent += file
                        if (consent == null) {
                            consent = IntentSenderRequest.Builder(
                                e.userAction.actionIntent.intentSender,
                            ).build()
                        }
                    }
                }
                if (consent != null) {
                    pendingDelete = needsConsent
                    deleteLauncher.launch(consent)
                } else {
                    exitSelection()
                }
            }
            else -> {
                targets.forEach { file ->
                    if (context.contentResolver.delete(
                            file.uri, null, null,
                        ) > 0
                    ) {
                        files = files.orEmpty()
                            .filterNot { it.uri == file.uri }
                    }
                }
                exitSelection()
            }
        }
    }
    fun markPlayed(file: TubeLocalFile) {
        val now = System.currentTimeMillis()
        lastPlayed = lastPlayed + (file.uri.toString() to now)
        localPrefs.edit()
            .putLong("last_" + file.uri.toString(), now).apply()
    }
    fun openLocal(file: TubeLocalFile) {
        val leaving = playing
        if (leaving != null && leaving.uri != file.uri) {
            localHistory = localHistory + leaving
        }
        markPlayed(file)
        playing = file
    }
    fun markFraction(file: TubeLocalFile, fraction: Float) {
        val kept = fraction.coerceIn(0f, 1f)
        fractions = fractions + (file.uri.toString() to kept)
        localPrefs.edit()
            .putFloat("frac_" + file.uri.toString(), kept).apply()
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> granted = result.values.any { it } }

    LaunchedEffect(granted) {
        if (granted && files == null) {
            val scanned = withContext(Dispatchers.IO) {
                scanLocalMedia(context)
            }
            files = scanned
            // Flow keeps the queue across visits: the kept file
            // order is matched against the scan, and a file that
            // is gone simply does not come back.
            val byUri = scanned.associateBy { it.uri.toString() }
            localQueue = localPrefs
                .getString("local_queue_uris", "")
                .orEmpty()
                .split("\n")
                .mapNotNull { byUri[it] }
            queueRestored = true
        }
    }
    LaunchedEffect(localQueue, queueRestored) {
        if (queueRestored) {
            localPrefs.edit()
                .putString(
                    "local_queue_uris",
                    localQueue.joinToString("\n") {
                        it.uri.toString()
                    },
                ).apply()
        }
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
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { if (selectionMode) exitSelection() else onBack() },
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MhTextPrimary,
                )
            }
            Text(
                text = if (selectionMode) {
                    selectedIds.size.toString() + " selected"
                } else {
                    "Local media"
                },
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (selectionMode) {
                IconButton(onClick = {
                    selectedIds =
                        if (selectedIds.containsAll(shownIds) &&
                            shownIds.isNotEmpty()
                        ) {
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
            } else if (granted && !files.isNullOrEmpty()) {
                if (filter == "Videos") {
                    IconButton(onClick = {
                        videosAsGridPref = !asGrid
                        localPrefs.edit().putBoolean(
                            "videos_as_grid", !asGrid,
                        ).apply()
                    }) {
                        Icon(
                            if (asGrid) {
                                Icons.AutoMirrored.Outlined.ViewList
                            } else {
                                Icons.Outlined.GridView
                            },
                            contentDescription = if (asGrid) {
                                "Show as list"
                            } else {
                                "Show as grid"
                            },
                            tint = MhTextPrimary,
                        )
                    }
                }
                if (localQueue.isNotEmpty() ||
                    playing != null
                ) {
                    IconButton(onClick = {
                        syncQueueRows()
                        queueOpen = true
                    }) {
                        Icon(
                            Icons.AutoMirrored.Outlined.PlaylistPlay,
                            contentDescription =
                                "Queue, " + localQueue.size +
                                    " waiting",
                            tint = MhTextPrimary,
                        )
                    }
                }
                IconButton(onClick = { selectionMode = true }) {
                    Icon(
                        Icons.Filled.Checklist,
                        contentDescription = "Select",
                        tint = MhTextPrimary,
                    )
                }
            }
        }
        when {
            !granted -> Column(
                Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Allow access to the videos and songs " +
                        "on this phone to see them here.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { launcher.launch(localMediaPermissions()) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MhTubeAccent,
                    ),
                ) {
                    Text("Allow access", color = MhTextPrimary)
                }
            }
            files == null -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MhTubeAccent)
            }
            files.isNullOrEmpty() -> Box(
                Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No videos or songs found on this phone.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            }
            else -> Column(Modifier.fillMaxSize()) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search local media") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("All", "Videos", "Songs").forEach { name ->
                        val picked = filter == name
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (picked) MhTextPrimary else MhCard)
                                .clickable {
                                    exitSelection()
                                    filter = name
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                name,
                                color = if (picked) MhBg else MhTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TubeFlowFilterChip(
                        label = "All files",
                        selected = !viewFolders,
                        onClick = {
                            viewFolders = false
                            openFolderId = null
                        },
                    )
                    TubeFlowFilterChip(
                        label = "Folders",
                        selected = viewFolders,
                        onClick = {
                            viewFolders = true
                            openFolderId = null
                        },
                    )
                    TubeLocalChoiceChip(
                        options = TubeLocalSort.entries,
                        selected = sort,
                        default = TubeLocalSort.DATE_ADDED,
                        label = { it.label },
                        onSelected = { sort = it },
                    )
                    TubeLocalChoiceChip(
                        options = TubeLocalLength.entries,
                        selected = length,
                        default = TubeLocalLength.ANY,
                        label = { it.label },
                        onSelected = { length = it },
                    )
                    if (filter != "Songs") {
                        TubeLocalChoiceChip(
                            options = TubeLocalQuality.entries,
                            selected = quality,
                            default = TubeLocalQuality.ANY,
                            label = { it.label },
                            onSelected = { quality = it },
                        )
                        TubeFlowFilterChip(
                            label = "Unwatched",
                            selected = unwatchedOnly,
                            onClick = {
                                unwatchedOnly = !unwatchedOnly
                            },
                        )
                        TubeFlowFilterChip(
                            label = "Portrait",
                            selected = portraitOnly,
                            onClick = {
                                portraitOnly = !portraitOnly
                            },
                        )
                    }
                }
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = {
                        if (!refreshing) {
                            refreshing = true
                            scope.launch {
                                files = withContext(Dispatchers.IO) {
                                    scanLocalMedia(context)
                                }
                                refreshing = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                ) {
                val words = query.lowercase()
                    .split(Regex("\\s+")).filter { it.isNotBlank() }
                val shown = files.orEmpty().filter { file ->
                    file.folderKey !in hiddenFolders &&
                        words.all { word ->
                            word in listOf(
                                file.title, file.subtitle,
                                file.folderName, file.artist,
                                file.album,
                            ).joinToString(" ").lowercase()
                        } &&
                        when (filter) {
                            "Videos" -> file.isVideo
                            "Songs" -> !file.isVideo
                            else -> true
                        } &&
                        length.matches(file.durationMs) &&
                        (!file.isVideo || quality.matches(file)) &&
                        (!portraitOnly ||
                            (file.isVideo && file.height > file.width)) &&
                        (!unwatchedOnly ||
                            tubeLocalWatchState(
                                file, fractions, lastPlayed,
                                System.currentTimeMillis(),
                            ).let {
                                it == TubeLocalWatch.NEW ||
                                    it == TubeLocalWatch.UNWATCHED
                            })
                }.sortedWith(
                    when (sort) {
                        TubeLocalSort.DATE_ADDED ->
                            compareByDescending { it.dateAddedMs }
                        TubeLocalSort.NAME ->
                            compareBy(String.CASE_INSENSITIVE_ORDER) {
                                it.title
                            }
                        TubeLocalSort.LENGTH ->
                            compareByDescending { it.durationMs }
                        TubeLocalSort.SIZE ->
                            compareByDescending { it.sizeBytes }
                        TubeLocalSort.RECENTLY_PLAYED ->
                            compareByDescending<TubeLocalFile> {
                                lastPlayed[it.uri.toString()] ?: 0L
                            }.thenByDescending { it.dateAddedMs }
                    },
                )
                LaunchedEffect(shown) {
                    shownIds = shown.map { it.uri.toString() }
                }
                val nowMs = System.currentTimeMillis()
                // Flow continueWatching: started, not finished, most
                // recently played first; lane only on the Videos tab
                // with no folder open, no search, no filter standing.
                val continueItems = files.orEmpty().filter { file ->
                    file.isVideo && file.folderKey !in hiddenFolders &&
                        tubeLocalWatchState(
                            file, fractions, lastPlayed, nowMs,
                        ) == TubeLocalWatch.IN_PROGRESS
                }.sortedByDescending {
                    lastPlayed[it.uri.toString()] ?: 0L
                }
                val showLane = filter == "Videos" &&
                    openFolderId == null && query.isBlank() &&
                    length == TubeLocalLength.ANY &&
                    quality == TubeLocalQuality.ANY &&
                    !portraitOnly && !unwatchedOnly
                val folders = shown.tubeFolders()
                val openFolder = openFolderId?.let { id ->
                    folders.firstOrNull { it.id == id }
                }
                // Flow listsFolders: Folders view, none open, no search.
                val listsFolders = viewFolders && openFolder == null &&
                    query.isBlank()
                LazyColumn(Modifier.fillMaxSize()) {
                if (listsFolders) {
                    itemsIndexed(
                        folders,
                        key = { _, folder -> "folder_" + folder.id },
                    ) { index, folder ->
                        // Flow folder row: 12dp inset, segmented gap
                        // 2dp, first/last corners 16dp, middle 4dp.
                        val top = if (index == 0) 16.dp else 4.dp
                        val bottom = if (index == folders.lastIndex) {
                            16.dp
                        } else {
                            4.dp
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = if (index == 0) 8.dp else 2.dp,
                                )
                                .clip(
                                    RoundedCornerShape(
                                        topStart = top,
                                        topEnd = top,
                                        bottomStart = bottom,
                                        bottomEnd = bottom,
                                    ),
                                )
                                .background(MhCard)
                                .clickable { openFolderId = folder.id }
                                .padding(
                                    horizontal = 16.dp,
                                    vertical = 14.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = MhTextPrimary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = folder.name.ifBlank {
                                        "Unknown folder"
                                    },
                                    color = MhTextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when (filter) {
                                        "Videos" -> folder.items.size
                                            .toString() + " videos"
                                        "Songs" -> folder.items.size
                                            .toString() + " songs"
                                        else -> folder.items.size
                                            .toString() + " files"
                                    } + "  \u00b7  " +
                                        android.text.format.Formatter
                                            .formatShortFileSize(
                                                context,
                                                folder.sizeBytes,
                                            ),
                                    color = MhTextSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                } else {
                if (openFolder != null) {
                    item(key = "open_folder") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { openFolderId = null }
                                .padding(
                                    horizontal = 16.dp,
                                    vertical = 10.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to folders",
                                tint = MhTextPrimary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = openFolder.name.ifBlank {
                                    "Unknown folder"
                                },
                                color = MhTextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                if (showLane && continueItems.isNotEmpty() &&
                    openFolder == null
                ) {
                    item(key = "continue") {
                        Column {
                            Text(
                                text = "Continue watching",
                                color = MhTubeAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(
                                    start = 16.dp, top = 12.dp,
                                    bottom = 8.dp,
                                ),
                            )
                            LazyRow(
                                contentPadding = androidx.compose
                                    .foundation.layout.PaddingValues(
                                        horizontal = 16.dp,
                                    ),
                                horizontalArrangement =
                                    Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    continueItems,
                                    key = { it.uri.toString() },
                                ) { file ->
                                    Column(
                                        Modifier
                                            .width(200.dp)
                                            .combinedClickable(
                                                onClick = {
                                                    openLocal(file)
                                                },
                                                onLongClick = {
                                                    menuFile = file
                                                },
                                            ),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(16f / 9f)
                                                .clip(
                                                    RoundedCornerShape(12.dp),
                                                )
                                                .background(MhCard),
                                            contentAlignment =
                                                Alignment.Center,
                                        ) {
                                            AsyncImage(
                                                model = file.uri,
                                                contentDescription = null,
                                                modifier =
                                                    Modifier.fillMaxSize(),
                                            )
                                            val fraction = fractions[
                                                file.uri.toString()
                                            ] ?: 0f
                                            if (fraction > 0f) {
                                                Box(
                                                    Modifier
                                                        .align(
                                                            Alignment
                                                                .BottomStart,
                                                        )
                                                        .fillMaxWidth(
                                                            fraction
                                                                .coerceIn(
                                                                    0f, 1f,
                                                                ),
                                                        )
                                                        .height(3.dp)
                                                        .background(
                                                            MhTubeAccent,
                                                        ),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = file.title,
                                            color = MhTextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = file.subtitle,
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
                val listed = openFolder?.items ?: shown
                if (listed.isNotEmpty()) {
                    item(key = "summary") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 16.dp, end = 16.dp,
                                    top = 8.dp, bottom = 4.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement =
                                Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = listed.size.toString() + when {
                                    filter == "Videos" ->
                                        if (listed.size == 1) {
                                            " video"
                                        } else {
                                            " videos"
                                        }
                                    filter == "Songs" ->
                                        if (listed.size == 1) {
                                            " song"
                                        } else {
                                            " songs"
                                        }
                                    else ->
                                        if (listed.size == 1) {
                                            " file"
                                        } else {
                                            " files"
                                        }
                                },
                                color = MhTubeAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalIconButton(onClick = {
                                val shuffled = listed.shuffled()
                                localQueue = shuffled.drop(1)
                                openLocal(shuffled.first())
                            }) {
                                Icon(
                                    Icons.Filled.Shuffle,
                                    contentDescription = "Shuffle",
                                )
                            }
                            FilledTonalIconButton(onClick = {
                                localQueue = listed.drop(1)
                                openLocal(listed.first())
                            }) {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = "Play all",
                                )
                            }
                        }
                    }
                }
                if (asGrid) {
                    items(
                        listed.chunked(2),
                        key = { pair ->
                            "grid_" + pair.first().uri.toString()
                        },
                    ) { pair ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 16.dp, end = 16.dp,
                                    bottom = 12.dp,
                                ),
                            horizontalArrangement =
                                Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { file ->
                                val selected =
                                    file.uri.toString() in selectedIds
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .background(
                                            if (selected) {
                                                MhCard
                                            } else {
                                                Color.Transparent
                                            },
                                        )
                                        .combinedClickable(
                                            onClick = {
                                                if (selectionMode) {
                                                    val id = file.uri
                                                        .toString()
                                                    selectedIds =
                                                        if (id in
                                                            selectedIds
                                                        ) {
                                                            selectedIds - id
                                                        } else {
                                                            selectedIds + id
                                                        }
                                                } else {
                                                    openLocal(file)
                                                }
                                            },
                                            onLongClick =
                                                if (selectionMode) {
                                                    null
                                                } else {
                                                    { menuFile = file }
                                                },
                                        ),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(
                                                RoundedCornerShape(12.dp),
                                            )
                                            .background(MhCard),
                                        contentAlignment =
                                            Alignment.Center,
                                    ) {
                                        AsyncImage(
                                            model = file.uri,
                                            contentDescription = null,
                                            modifier =
                                                Modifier.fillMaxSize(),
                                        )
                                        if (selectionMode) {
                                            Checkbox(
                                                checked = selected,
                                                onCheckedChange = {
                                                    val id = file.uri
                                                        .toString()
                                                    selectedIds =
                                                        if (id in
                                                            selectedIds
                                                        ) {
                                                            selectedIds - id
                                                        } else {
                                                            selectedIds + id
                                                        }
                                                },
                                                modifier = Modifier.align(
                                                    Alignment.TopEnd,
                                                ),
                                            )
                                        }
                                        if (tubeLocalWatchState(
                                                file, fractions,
                                                lastPlayed,
                                                System
                                                    .currentTimeMillis(),
                                            ) == TubeLocalWatch.NEW
                                        ) {
                                            Box(
                                                Modifier
                                                    .align(
                                                        Alignment.TopStart,
                                                    )
                                                    .padding(6.dp)
                                                    .clip(
                                                        RoundedCornerShape(
                                                            4.dp,
                                                        ),
                                                    )
                                                    .background(
                                                        MhTubeAccent,
                                                    )
                                                    .padding(
                                                        horizontal = 6.dp,
                                                        vertical = 1.dp,
                                                    ),
                                            ) {
                                                Text(
                                                    text = "New",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight =
                                                        FontWeight.Medium,
                                                )
                                            }
                                        }
                                        val fraction = fractions[
                                            file.uri.toString()
                                        ] ?: 0f
                                        if (fraction > 0f) {
                                            Box(
                                                Modifier
                                                    .align(
                                                        Alignment
                                                            .BottomStart,
                                                    )
                                                    .fillMaxWidth(
                                                        fraction
                                                            .coerceIn(
                                                                0f, 1f,
                                                            ),
                                                    )
                                                    .height(3.dp)
                                                    .background(
                                                        MhTubeAccent,
                                                    ),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = file.title,
                                        color = MhTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = file.subtitle,
                                        color = MhTextSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                items(
                    listed,
                    key = { it.uri.toString() },
                ) { file ->
                    val selected = file.uri.toString() in selectedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(
                                if (selected) MhCard else Color.Transparent,
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) {
                                        val id = file.uri.toString()
                                        selectedIds =
                                            if (id in selectedIds) {
                                                selectedIds - id
                                            } else {
                                                selectedIds + id
                                            }
                                    } else {
                                        openLocal(file)
                                    }
                                },
                                onLongClick = if (selectionMode) {
                                    null
                                } else {
                                    { menuFile = file }
                                },
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selectionMode) {
                            Checkbox(
                                checked = selected,
                                onCheckedChange = {
                                    val id = file.uri.toString()
                                    selectedIds =
                                        if (id in selectedIds) {
                                            selectedIds - id
                                        } else {
                                            selectedIds + id
                                        }
                                },
                            )
                        }
                        Box(
                            Modifier
                                .size(width = 72.dp, height = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MhCard),
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = file.uri,
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Icon(
                                if (file.isVideo) {
                                    Icons.Filled.Movie
                                } else {
                                    Icons.Filled.MusicNote
                                },
                                contentDescription = null,
                                tint = MhTextSecondary,
                            )
                            // Flow NewBadge: primary surface, extra-small
                            // shape, 6dp inset, label-small text.
                            if (file.isVideo &&
                                tubeLocalWatchState(
                                    file, fractions, lastPlayed,
                                    System.currentTimeMillis(),
                                ) == TubeLocalWatch.NEW
                            ) {
                                Box(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MhTubeAccent)
                                        .padding(
                                            horizontal = 6.dp,
                                            vertical = 1.dp,
                                        ),
                                ) {
                                    Text(
                                        text = "New",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                            val fraction =
                                fractions[file.uri.toString()] ?: 0f
                            if (file.isVideo && fraction > 0f) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth(
                                            fraction.coerceIn(0f, 1f),
                                        )
                                        .height(3.dp)
                                        .background(MhTubeAccent),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = file.title,
                                color = MhTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = file.subtitle,
                                color = MhTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    HorizontalDivider(color = MhCard)
                }
                }
                }
                }
                }
            }
        }
    }
    // Flow floating selection toolbar: inverse surface, summary,
    // queue, share and delete; only while something is selected.
    AnimatedVisibility(
        visible = selectionMode && selectedIds.isNotEmpty(),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 16.dp),
    ) {
        val chosen = files.orEmpty()
            .filter { it.uri.toString() in selectedIds }
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedIds.size.toString() + " selected",
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            IconButton(onClick = {
                localQueue = localQueue + chosen
                Toast.makeText(
                    context, "Added to queue", Toast.LENGTH_SHORT,
                ).show()
                exitSelection()
            }) {
                Icon(
                    Icons.Outlined.QueuePlayNext,
                    contentDescription = "Add to queue",
                    tint = Color.Black,
                )
            }
            IconButton(onClick = {
                val mime = when {
                    chosen.all { it.isVideo } -> "video/*"
                    chosen.none { it.isVideo } -> "audio/*"
                    else -> "*/*"
                }
                val share = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mime
                    putParcelableArrayListExtra(
                        Intent.EXTRA_STREAM,
                        ArrayList(chosen.map { it.uri }),
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(share, "Share"),
                )
            }) {
                Icon(
                    Icons.Outlined.Share,
                    contentDescription = "Share",
                    tint = Color.Black,
                )
            }
            IconButton(onClick = { deleteFiles(chosen) }) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Delete",
                    tint = Color.Black,
                )
            }
        }
    }
    }
    if (queueOpen) {
        ModalBottomSheet(
            onDismissRequest = { queueOpen = false },
            sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            ),
            containerColor = MhSurface,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Row(
                    Modifier.padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "UP NEXT",
                            color = MhTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                        Text(
                            text = localQueue.size.toString() +
                                if (localQueue.size == 1) {
                                    " track"
                                } else {
                                    " tracks"
                                },
                            color = MhTextSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (localQueue.size > 1) {
                        FilledTonalIconButton(
                            onClick = {
                                localQueue = localQueue.shuffled()
                            },
                            modifier = Modifier.size(
                                width = 52.dp,
                                height = 42.dp,
                            ),
                            shape = RoundedCornerShape(
                                topStart = 21.dp,
                                bottomStart = 21.dp,
                                topEnd = 6.dp,
                                bottomEnd = 6.dp,
                            ),
                        ) {
                            Icon(
                                Icons.Filled.Shuffle,
                                contentDescription = "Shuffle queue",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = {
                            localRepeat = when (localRepeat) {
                                "OFF" -> "ALL"
                                "ALL" -> "ONE"
                                else -> "OFF"
                            }
                            localPrefs.edit()
                                .putString(
                                    "local_repeat",
                                    localRepeat,
                                ).apply()
                        },
                        modifier = Modifier.size(
                            width = 52.dp,
                            height = 42.dp,
                        ),
                        shape = RoundedCornerShape(
                            topStart = 6.dp,
                            bottomStart = 6.dp,
                            topEnd = 21.dp,
                            bottomEnd = 21.dp,
                        ),
                    ) {
                        Icon(
                            if (localRepeat == "ONE") {
                                Icons.Filled.RepeatOne
                            } else {
                                Icons.Filled.Repeat
                            },
                            contentDescription = "Repeat " +
                                localRepeat.lowercase(),
                            tint = if (localRepeat == "OFF") {
                                MhTextSecondary
                            } else {
                                MhTubeAccent
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (localQueue.isNotEmpty()) {
                        Text(
                            text = "Clear",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable { localQueue = emptyList() }
                                .padding(8.dp),
                        )
                    }
                }
                playing?.let { current ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp))
                            .background(MhCard)
                            .padding(
                                horizontal = 10.dp,
                                vertical = 8.dp,
                            ),
                        verticalAlignment =
                            Alignment.CenterVertically,
                    ) {
                        val localQueueWave =
                            rememberInfiniteTransition(
                                label = "localQueueWave",
                            )
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MhSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                horizontalArrangement =
                                    Arrangement.spacedBy(1.5.dp),
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                repeat(3) { barIndex ->
                                    val barHeight by
                                        localQueueWave.animateFloat(
                                            initialValue = 6f,
                                            targetValue = 16f,
                                            animationSpec =
                                                infiniteRepeatable(
                                                    animation = tween(
                                                        durationMillis = 350,
                                                        easing =
                                                            FastOutSlowInEasing,
                                                    ),
                                                    repeatMode =
                                                        RepeatMode.Reverse,
                                                    initialStartOffset =
                                                        StartOffset(
                                                            120 * barIndex,
                                                        ),
                                                ),
                                            label = "localQueueBar",
                                        )
                                    Box(
                                        Modifier
                                            .width(2.5.dp)
                                            .height(barHeight.dp)
                                            .clip(
                                                RoundedCornerShape(
                                                    1.25.dp,
                                                ),
                                            )
                                            .background(MhTubeAccent),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Now playing",
                                color = MhTextSecondary,
                                fontSize = 12.sp,
                            )
                            Text(
                                text = current.title,
                                color = MhTubeAccent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (localQueue.isEmpty()) {
                    Text(
                        text = "Nothing waiting to play.",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                LazyColumn(
                    state = queueListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    itemsIndexed(
                        queueRows,
                        key = { index, _ ->
                            queueKeys.getOrNull(index) ?: index
                        },
                    ) { index, queued ->
                        ReorderableItem(
                            state = queueReorderState,
                            key = queueKeys.getOrNull(index)
                                ?: index,
                        ) { isDragging ->
                            val queueScale by
                                animateFloatAsState(
                                    targetValue = if (isDragging) {
                                        1.02f
                                    } else {
                                        1f
                                    },
                                    animationSpec = spring(
                                        dampingRatio =
                                            Spring.DampingRatioNoBouncy,
                                        stiffness =
                                            Spring.StiffnessMediumLow,
                                    ),
                                    label = "localQueueRowLift",
                                )
                            val applyQueueSwipe: (String) -> Boolean =
                                { action ->
                                    if (index in localQueue.indices) {
                                        val rest = localQueue
                                            .filterIndexed { at, _ ->
                                                at != index
                                            }
                                        localQueue = when (action) {
                                            TubeSettingsStore
                                                .QUEUE_SWIPE_PLAY_NEXT ->
                                                listOf(queued) + rest
                                            TubeSettingsStore
                                                .QUEUE_SWIPE_MOVE_TO_END ->
                                                rest + queued
                                            else -> rest
                                        }
                                    }
                                    action == TubeSettingsStore
                                        .QUEUE_SWIPE_REMOVE
                                }
                            val queueSwipeState =
                                rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        when (value) {
                                            SwipeToDismissBoxValue
                                                .EndToStart ->
                                                applyQueueSwipe(
                                                    TubeSettingsStore
                                                        .queueSwipeLeft,
                                                )
                                            SwipeToDismissBoxValue
                                                .StartToEnd ->
                                                applyQueueSwipe(
                                                    TubeSettingsStore
                                                        .queueSwipeRight,
                                                )
                                            else -> false
                                        }
                                    },
                                )
                            SwipeToDismissBox(
                                state = queueSwipeState,
                                backgroundContent = {
                                    val towardsLeft =
                                        queueSwipeState
                                            .dismissDirection ==
                                            SwipeToDismissBoxValue
                                                .EndToStart
                                    val shownQueueAction =
                                        if (towardsLeft) {
                                            TubeSettingsStore
                                                .queueSwipeLeft
                                        } else {
                                            TubeSettingsStore
                                                .queueSwipeRight
                                        }
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .background(
                                                when (shownQueueAction) {
                                                    TubeSettingsStore
                                                        .QUEUE_SWIPE_REMOVE ->
                                                        MhRedDark
                                                    TubeSettingsStore
                                                        .QUEUE_SWIPE_MOVE_TO_END ->
                                                        MhSurface
                                                    else -> MhTubeAccent
                                                },
                                            )
                                            .padding(
                                                horizontal = 24.dp,
                                            ),
                                        contentAlignment =
                                            if (towardsLeft) {
                                                Alignment.CenterEnd
                                            } else {
                                                Alignment.CenterStart
                                            },
                                    ) {
                                        Icon(
                                            when (shownQueueAction) {
                                                TubeSettingsStore
                                                    .QUEUE_SWIPE_REMOVE ->
                                                    Icons.Outlined
                                                        .PlaylistRemove
                                                TubeSettingsStore
                                                    .QUEUE_SWIPE_MOVE_TO_END ->
                                                    Icons.AutoMirrored
                                                        .Outlined
                                                        .QueueMusic
                                                else -> Icons.AutoMirrored
                                                    .Outlined
                                                    .PlaylistPlay
                                            },
                                            contentDescription =
                                                if (
                                                    shownQueueAction ==
                                                    TubeSettingsStore
                                                        .QUEUE_SWIPE_REMOVE
                                                ) {
                                                    "Remove from queue"
                                                } else {
                                                    shownQueueAction
                                                },
                                            tint = Color.White,
                                        )
                                    }
                                },
                            ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .background(MhBg)
                                    .graphicsLayer {
                                        scaleX = queueScale
                                        scaleY = queueScale
                                    }
                                    .longPressDraggableHandle(
                                        onDragStarted = {
                                            queueHaptics
                                                .performHapticFeedback(
                                                    HapticFeedbackType
                                                        .LongPress,
                                                )
                                        },
                                        onDragStopped = {
                                            queueHaptics
                                                .performHapticFeedback(
                                                    HapticFeedbackType
                                                        .GestureEnd,
                                                )
                                        },
                                    )
                                    .clickable {
                                localQueue =
                                    localQueue.drop(index + 1)
                                queueOpen = false
                                openLocal(queued)
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = (index + 1).toString(),
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.width(32.dp),
                        )
                        Icon(
                            if (queued.isVideo) {
                                Icons.Filled.Movie
                            } else {
                                Icons.Filled.MusicNote
                            },
                            contentDescription = null,
                            tint = MhTextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = queued.title,
                                color = MhTextPrimary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (queued.subtitle.isNotBlank()) {
                                Text(
                                    text = queued.subtitle,
                                    color = MhTextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                localQueue = localQueue.toMutableList()
                                    .also { rows ->
                                        val held = rows[index - 1]
                                        rows[index - 1] = rows[index]
                                        rows[index] = held
                                    }
                            },
                            enabled = index > 0,
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowUp,
                                contentDescription =
                                    "Move up in queue",
                                tint = if (index > 0) {
                                    MhTextSecondary
                                } else {
                                    MhTextSecondary.copy(alpha = 0.3f)
                                },
                            )
                        }
                        IconButton(
                            onClick = {
                                localQueue = localQueue.toMutableList()
                                    .also { rows ->
                                        val held = rows[index + 1]
                                        rows[index + 1] = rows[index]
                                        rows[index] = held
                                    }
                            },
                            enabled = index < localQueue.lastIndex,
                        ) {
                            Icon(
                                Icons.Filled.KeyboardArrowDown,
                                contentDescription =
                                    "Move down in queue",
                                tint = if (
                                    index < localQueue.lastIndex
                                ) {
                                    MhTextSecondary
                                } else {
                                    MhTextSecondary.copy(alpha = 0.3f)
                                },
                            )
                        }
                        IconButton(onClick = {
                            localQueue = localQueue.filterIndexed {
                                at, _ -> at != index
                            }
                        }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription =
                                    "Remove from queue",
                                tint = MhTextSecondary,
                            )
                        }
                            }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    menuFile?.let { file ->
        TubeLocalFileMenu(
            file = file,
            onDismiss = { menuFile = null },
            onPlayNext = {
                localQueue = listOf(file) + localQueue
                Toast.makeText(
                    context, "Will play next", Toast.LENGTH_SHORT,
                ).show()
                menuFile = null
            },
            onAddToQueue = {
                localQueue = localQueue + file
                Toast.makeText(
                    context, "Added to queue", Toast.LENGTH_SHORT,
                ).show()
                menuFile = null
            },
            onShare = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = if (file.isVideo) "video/*" else "audio/*"
                    putExtra(Intent.EXTRA_STREAM, file.uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(share, file.title),
                )
                menuFile = null
            },
            onHideFolder = {
                hiddenFolders = hiddenFolders + file.folderKey
                localPrefs.edit().putStringSet(
                    "hidden_folders", hiddenFolders,
                ).apply()
                if (openFolderId == file.folderKey) {
                    openFolderId = null
                }
                Toast.makeText(
                    context,
                    file.folderName + " hidden",
                    Toast.LENGTH_SHORT,
                ).show()
                menuFile = null
            },
            onDelete = {
                menuFile = null
                deleteFiles(listOf(file))
            },
        )
    }
    playing?.let { file ->
        TubeLocalPlayer(
            file = file,
            startFraction = fractions[file.uri.toString()] ?: 0f,
            onProgress = { markFraction(file, it) },
            onClose = { playing = null },
            onEnded = {
                if (localRepeat == "ALL") {
                    val next = localQueue.firstOrNull()
                    if (next != null) {
                        localQueue =
                            localQueue.drop(1) + file
                        openLocal(next)
                    } else {
                        playNonce += 1
                    }
                } else {
                    val next = localQueue.firstOrNull()
                    if (next != null) {
                        localQueue = localQueue.drop(1)
                        openLocal(next)
                    }
                }
            },
            repeatOne = localRepeat == "ONE",
            restartNonce = playNonce,
            upNextTitle = localQueue.firstOrNull()?.title,
            onSkipNext = {
                val next = localQueue.firstOrNull()
                if (next != null) {
                    localQueue = localQueue.drop(1)
                    openLocal(next)
                }
            },
            previousTitle = localHistory.lastOrNull()?.title,
            onSkipPrevious = {
                val previous = localHistory.lastOrNull()
                if (previous != null) {
                    localHistory = localHistory.dropLast(1)
                    localQueue = listOf(file) + localQueue
                    markPlayed(previous)
                    playing = previous
                }
            },
        )
    }
}

/** Flow FlowSortChip: selected label, highlighted off-default. */
@Composable
private fun <T> TubeLocalChoiceChip(
    options: List<T>,
    selected: T,
    default: T,
    label: (T) -> String,
    onSelected: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TubeFlowFilterChip(
            label = label(selected),
            selected = selected != default,
            onClick = { open = true },
            trailingIcon = {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    trailingIcon = if (option == selected) {
                        {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onSelected(option)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TubeLocalFileMenu(
    file: TubeLocalFile,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onShare: () -> Unit,
    onHideFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var details by remember(file.uri) { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
        ),
        containerColor = MhSurface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (details) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { details = false }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MhTextPrimary,
                        )
                    }
                    Text(
                        text = "Details",
                        color = MhTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                TubeLocalDetails(file)
            } else {
                Text(
                    text = file.title,
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOf(
                        file.folderName,
                        Formatter.formatShortFileSize(
                            context, file.sizeBytes,
                        ),
                    ).filter { it.isNotBlank() }
                        .joinToString("  \u00b7  "),
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    TubeLocalPrimaryAction(
                        Icons.Outlined.QueuePlayNext,
                        "Play next",
                        onPlayNext,
                    )
                    TubeLocalPrimaryAction(
                        Icons.AutoMirrored.Outlined.PlaylistPlay,
                        "Add to queue",
                        onAddToQueue,
                    )
                    TubeLocalPrimaryAction(
                        Icons.Outlined.Share, "Share", onShare,
                    )
                }
                Spacer(Modifier.height(8.dp))
                TubeLocalMenuRow(
                    Icons.Outlined.Info, "Details", null,
                ) { details = true }
                if (file.folderName.isNotBlank()) {
                    TubeLocalMenuRow(
                        Icons.Outlined.FolderOff,
                        "Hide this folder",
                        file.folderName,
                    ) { onHideFolder() }
                }
                TubeLocalMenuRow(
                    Icons.Outlined.Delete,
                    "Delete",
                    if (Build.VERSION.SDK_INT >= 30) {
                        "Moves it to the trash for 30 days"
                    } else {
                        "Deletes it from this device"
                    },
                ) { onDelete() }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TubeLocalPrimaryAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MhCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(label, color = MhTextPrimary, fontSize = 12.sp)
    }
}

@Composable
private fun TubeLocalMenuRow(
    icon: ImageVector,
    title: String,
    supporting: String?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MhTextPrimary)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = MhTextPrimary, fontSize = 15.sp)
            if (supporting != null) {
                Text(
                    supporting,
                    color = MhTextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun TubeLocalDetails(file: TubeLocalFile) {
    val context = LocalContext.current
    val track by produceState(
        Triple<String?, Int?, Long?>(null, null, null),
        file.uri,
    ) {
        value = withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, file.uri, null)
                val formats = (0 until extractor.trackCount)
                    .map(extractor::getTrackFormat)
                val main = formats.firstOrNull {
                    it.getString(MediaFormat.KEY_MIME)
                        ?.startsWith("video/") == true
                } ?: formats.firstOrNull {
                    it.getString(MediaFormat.KEY_MIME)
                        ?.startsWith("audio/") == true
                }
                fun number(key: String): Number? {
                    if (main == null || !main.containsKey(key)) {
                        return null
                    }
                    return runCatching { main.getInteger(key) }
                        .getOrNull()
                        ?: runCatching { main.getFloat(key) }
                            .getOrNull()
                }
                Triple(
                    main?.getString(MediaFormat.KEY_MIME)
                        ?.substringAfter('/'),
                    number(MediaFormat.KEY_FRAME_RATE)?.toInt(),
                    number(MediaFormat.KEY_BIT_RATE)?.toLong()
                        ?.let { it / 1_000L },
                )
            } catch (_: Exception) {
                Triple<String?, Int?, Long?>(null, null, null)
            } finally {
                extractor.release()
            }
        }
    }
    val lines = listOfNotNull(
        "Title" to file.title,
        "Folder" to file.path.ifBlank { file.folderName }
            .takeIf { it.isNotBlank() },
        if (file.width > 0 && file.height > 0) {
            "Resolution" to (file.width.toString() + " \u00d7 " +
                file.height.toString())
        } else {
            null
        },
        "Duration" to formatLocalDuration(file.durationMs)
            .takeIf { it.isNotBlank() },
        "File Size" to Formatter.formatShortFileSize(
            context, file.sizeBytes,
        ),
        "Mime Type" to file.mimeType.takeIf { it.isNotBlank() },
        "Codec" to track.first,
        "Frame rate" to track.second?.let { it.toString() + " fps" },
        "Bitrate" to track.third?.let { it.toString() + " kbps" },
        if (!file.isVideo) {
            "Artist" to file.artist.takeIf { it.isNotBlank() }
        } else {
            null
        },
        if (!file.isVideo) {
            "Album" to file.album.takeIf { it.isNotBlank() }
        } else {
            null
        },
    ).mapNotNull { (label, value) -> value?.let { label to it } }
    lines.forEach { (label, value) ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
        ) {
            Text(
                label,
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                value,
                color = MhTextPrimary,
                fontSize = 13.sp,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}

/** In-app local playback (Flow): the file plays here, not outside. */
@androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
)
@Composable
private fun TubeLocalPlayer(
    file: TubeLocalFile,
    startFraction: Float = 0f,
    onProgress: (Float) -> Unit = {},
    onClose: () -> Unit,
    onEnded: () -> Unit = {},
    repeatOne: Boolean = false,
    restartNonce: Int = 0,
    upNextTitle: String? = null,
    onSkipNext: () -> Unit = {},
    previousTitle: String? = null,
    onSkipPrevious: () -> Unit = {},
) {
    val context = LocalContext.current
    val player = remember(file.uri, restartNonce) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
            .apply {
                setMediaItem(
                    androidx.media3.common.MediaItem.fromUri(file.uri),
                )
                // Resume where the viewer left off, unless the file
                // already stands watched (Flow's 90% line).
                if (startFraction > 0f &&
                    startFraction < TUBE_LOCAL_WATCHED_FRACTION &&
                    file.durationMs > 0L
                ) {
                    seekTo((file.durationMs * startFraction).toLong())
                }
                prepare()
                playWhenReady = true
            }
    }
    LaunchedEffect(player, repeatOne) {
        player.repeatMode = if (repeatOne) {
            androidx.media3.common.Player.REPEAT_MODE_ONE
        } else {
            androidx.media3.common.Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(player) {
        val listener = object :
            androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state ==
                    androidx.media3.common.Player.STATE_ENDED
                ) {
                    onProgress(1f)
                    onEnded()
                }
            }
        }
        player.addListener(listener)
        onDispose {
            val duration = player.duration
            if (duration > 0L) {
                onProgress(
                    player.currentPosition.toFloat() / duration.toFloat(),
                )
            }
            player.removeListener(listener)
            player.release()
        }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MhBg)
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = file.title,
                    color = MhTextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "Close",
                        tint = MhTextPrimary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (file.isVideo) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { ctx ->
                        android.view.SurfaceView(ctx).also { sv ->
                            player.setVideoSurfaceView(sv)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f),
                )
                Spacer(Modifier.height(12.dp))
            }
            if (previousTitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onSkipPrevious) {
                        Icon(
                            Icons.Filled.SkipPrevious,
                            contentDescription = "Skip to previous",
                            tint = MhTextPrimary,
                        )
                    }
                    Text(
                        text = "Previous: " + previousTitle,
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            if (upNextTitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Up next: " + upNextTitle,
                        color = MhTextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onSkipNext) {
                        Icon(
                            Icons.Filled.SkipNext,
                            contentDescription = "Skip to next",
                            tint = MhTextPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            var playingNow by remember { mutableStateOf(true) }
            Button(
                onClick = {
                    playingNow = !playingNow
                    player.playWhenReady = playingNow
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MhTubeAccent,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (playingNow) "Pause" else "Play",
                    color = MhTextPrimary,
                )
            }
        }
    }
}

private fun scanLocalMedia(
    context: android.content.Context,
): List<TubeLocalFile> {
    val out = mutableListOf<TubeLocalFile>()
    fun scan(
        collection: Uri,
        isVideo: Boolean,
        subtitleColumn: String?,
    ) {
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.TITLE,
            MediaStore.MediaColumns.DURATION,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.MIME_TYPE,
        )
        if (isVideo) {
            projection += MediaStore.MediaColumns.WIDTH
            projection += MediaStore.MediaColumns.HEIGHT
            if (Build.VERSION.SDK_INT >= 29) {
                projection += MediaStore.Video.Media.ORIENTATION
            }
        }
        // Flow reads the bucket for both kinds; the columns exist
        // from Android 10, older phones group as one unknown folder.
        if (Build.VERSION.SDK_INT >= 29) {
            projection += MediaStore.MediaColumns.BUCKET_ID
            projection += MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        }
        if (Build.VERSION.SDK_INT >= 29) {
            projection += MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION")
            projection += MediaStore.MediaColumns.DATA
        }
        if (!isVideo) projection += MediaStore.Audio.Media.ALBUM
        if (subtitleColumn != null) projection += subtitleColumn
        runCatching {
            context.contentResolver.query(
                collection,
                projection.toTypedArray(),
                null,
                null,
                MediaStore.MediaColumns.DATE_MODIFIED + " DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(
                    MediaStore.MediaColumns._ID,
                )
                val nameCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.DISPLAY_NAME,
                )
                val titleCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.TITLE,
                )
                val durCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.DURATION,
                )
                val subCol = subtitleColumn?.let {
                    cursor.getColumnIndex(it)
                } ?: -1
                val addedCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.DATE_ADDED,
                )
                val modifiedCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.DATE_MODIFIED,
                )
                val sizeCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.SIZE,
                )
                val bucketCol = if (Build.VERSION.SDK_INT >= 29) {
                    cursor.getColumnIndex(
                        MediaStore.MediaColumns.BUCKET_ID,
                    )
                } else {
                    -1
                }
                val mimeCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.MIME_TYPE,
                )
                val widthCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.WIDTH,
                )
                val heightCol = cursor.getColumnIndex(
                    MediaStore.MediaColumns.HEIGHT,
                )
                val albumCol = if (isVideo) {
                    -1
                } else {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                }
                val orientationCol = if (isVideo &&
                    Build.VERSION.SDK_INT >= 29
                ) {
                    cursor.getColumnIndex(
                        MediaStore.Video.Media.ORIENTATION,
                    )
                } else {
                    -1
                }
                val pathCol = cursor.getColumnIndex(
                    if (Build.VERSION.SDK_INT >= 29) {
                        MediaStore.MediaColumns.RELATIVE_PATH
                    } else {
                        @Suppress("DEPRECATION")
                        MediaStore.MediaColumns.DATA
                    },
                )
                val bucketNameCol = if (Build.VERSION.SDK_INT >= 29) {
                    cursor.getColumnIndex(
                        MediaStore.MediaColumns.BUCKET_DISPLAY_NAME,
                    )
                } else {
                    -1
                }
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val title = listOf(titleCol, nameCol)
                        .firstOrNull { it >= 0 && !cursor.isNull(it) }
                        ?.let { cursor.getString(it) }
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val duration = if (durCol >= 0) {
                        cursor.getLong(durCol)
                    } else {
                        0L
                    }
                    val sub = if (subCol >= 0 && !cursor.isNull(subCol)) {
                        cursor.getString(subCol).orEmpty()
                    } else {
                        ""
                    }
                    val rawWidth = if (widthCol >= 0 &&
                        !cursor.isNull(widthCol)
                    ) {
                        cursor.getInt(widthCol)
                    } else {
                        0
                    }
                    val rawHeight = if (heightCol >= 0 &&
                        !cursor.isNull(heightCol)
                    ) {
                        cursor.getInt(heightCol)
                    } else {
                        0
                    }
                    val orientation = if (orientationCol >= 0 &&
                        !cursor.isNull(orientationCol)
                    ) {
                        cursor.getInt(orientationCol)
                    } else {
                        0
                    }
                    val rotated = orientation == 90 ||
                        orientation == 270
                    out += TubeLocalFile(
                        uri = ContentUris.withAppendedId(collection, id),
                        title = title,
                        subtitle = listOf(
                            sub,
                            formatLocalDuration(duration),
                        ).filter { it.isNotBlank() }.joinToString("  ·  "),
                        isVideo = isVideo,
                        durationMs = duration,
                        folderId = if (bucketCol >= 0 &&
                            !cursor.isNull(bucketCol)
                        ) {
                            cursor.getString(bucketCol).orEmpty()
                        } else {
                            ""
                        },
                        folderName = if (bucketNameCol >= 0 &&
                            !cursor.isNull(bucketNameCol)
                        ) {
                            cursor.getString(bucketNameCol).orEmpty()
                        } else {
                            ""
                        },
                        sizeBytes = if (sizeCol >= 0) {
                            cursor.getLong(sizeCol)
                        } else {
                            0L
                        },
                        dateAddedMs = if (addedCol >= 0) {
                            cursor.getLong(addedCol) * 1000L
                        } else {
                            0L
                        },
                        width = if (rotated) rawHeight else rawWidth,
                        height = if (rotated) rawWidth else rawHeight,
                        mimeType = if (mimeCol >= 0 &&
                            !cursor.isNull(mimeCol)
                        ) {
                            cursor.getString(mimeCol).orEmpty()
                        } else {
                            ""
                        },
                        artist = if (!isVideo) sub else "",
                        album = if (albumCol >= 0 &&
                            !cursor.isNull(albumCol)
                        ) {
                            cursor.getString(albumCol).orEmpty()
                        } else {
                            ""
                        },
                        fileName = if (nameCol >= 0 &&
                            !cursor.isNull(nameCol)
                        ) {
                            cursor.getString(nameCol).orEmpty()
                        } else {
                            ""
                        },
                        modifiedMs = if (modifiedCol >= 0) {
                            cursor.getLong(modifiedCol) * 1000L
                        } else {
                            0L
                        },
                        path = if (pathCol >= 0 &&
                            !cursor.isNull(pathCol)
                        ) {
                            cursor.getString(pathCol).orEmpty()
                        } else {
                            ""
                        },
                    )
                }
            }
        }
    }
    scan(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        isVideo = true,
        subtitleColumn = MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
    )
    scan(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        isVideo = false,
        subtitleColumn = MediaStore.Audio.Media.ARTIST,
    )
    return applyEmbeddedTags(context, out)
}


/**
 * The file's own embedded words over MediaStore's copy (Flow
 * LocalEmbeddedTags): Matroska/WebM title, artist and album are read
 * once and kept on disk keyed by modified:size, damaged-looking
 * MediaStore text is read first, and reads for gone files are
 * forgotten. Other containers keep MediaStore's text for now.
 */
private fun applyEmbeddedTags(
    context: android.content.Context,
    files: List<TubeLocalFile>,
): List<TubeLocalFile> {
    fun isMatroska(file: TubeLocalFile): Boolean {
        val mime = file.mimeType.lowercase()
        val name = file.fileName.lowercase()
        return mime.contains("matroska") || mime.contains("webm") ||
            name.endsWith(".mkv") || name.endsWith(".webm") ||
            name.endsWith(".mka")
    }
    fun stamp(file: TubeLocalFile): String =
        "${file.modifiedMs}:${file.sizeBytes}"
    fun damaged(file: TubeLocalFile): Boolean =
        listOf(file.title, file.artist, file.album).any { field ->
            field.any { it == '?' || it == '\uFFFD' }
        }
    val cacheFile = java.io.File(
        context.filesDir,
        "tube_local_embedded_tags.tsv",
    )
    val cache = mutableMapOf<String, Pair<String, TubeEmbeddedText>>()
    runCatching {
        if (cacheFile.isFile) {
            cacheFile.readLines().forEach { line ->
                val parts = line.split("\t")
                if (parts.size == 5) {
                    fun decode(value: String): String? =
                        value.takeIf { it.isNotEmpty() }?.let {
                            String(
                                android.util.Base64.decode(
                                    it,
                                    android.util.Base64.NO_WRAP,
                                ),
                                Charsets.UTF_8,
                            )
                        }
                    cache[parts[0]] = parts[1] to TubeEmbeddedText(
                        decode(parts[2]),
                        decode(parts[3]),
                        decode(parts[4]),
                    )
                }
            }
        }
    }
    val targets = files.filter { isMatroska(it) }
        .sortedByDescending { damaged(it) }
    var changed = false
    for (file in targets) {
        val key = file.uri.toString()
        if (cache[key]?.first == stamp(file)) continue
        val read = runCatching {
            context.contentResolver.openFileDescriptor(file.uri, "r")
                ?.use { descriptor ->
                    java.io.FileInputStream(descriptor.fileDescriptor)
                        .channel.use { TubeMatroskaTags.read(it) }
                }
        }.getOrNull() ?: TubeEmbeddedText()
        cache[key] = stamp(file) to read
        changed = true
    }
    val present = files.mapTo(HashSet()) { it.uri.toString() }
    if (cache.keys.retainAll(present)) changed = true
    if (changed) {
        runCatching {
            fun encode(value: String?): String =
                value?.let {
                    android.util.Base64.encodeToString(
                        it.toByteArray(Charsets.UTF_8),
                        android.util.Base64.NO_WRAP,
                    )
                }.orEmpty()
            cacheFile.writeText(
                cache.entries.joinToString("\n") { (key, entry) ->
                    listOf(
                        key,
                        entry.first,
                        encode(entry.second.title),
                        encode(entry.second.artist),
                        encode(entry.second.album),
                    ).joinToString("\t")
                },
            )
        }
    }
    return files.map { file ->
        val embedded = cache[file.uri.toString()]
            ?.takeIf { it.first == stamp(file) }?.second
            ?: return@map file
        val artist = embedded.artist ?: file.artist
        file.copy(
            title = embedded.title ?: file.title,
            artist = artist,
            album = embedded.album ?: file.album,
            subtitle = if (file.isVideo) {
                file.subtitle
            } else {
                listOf(artist, formatLocalDuration(file.durationMs))
                    .filter { it.isNotBlank() }.joinToString("  ·  ")
            },
        )
    }
}

private fun formatLocalDuration(ms: Long): String {
    if (ms <= 0) return ""
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

