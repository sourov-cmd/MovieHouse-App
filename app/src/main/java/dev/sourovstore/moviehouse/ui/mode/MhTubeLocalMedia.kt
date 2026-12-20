package dev.sourovstore.moviehouse.ui.mode

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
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
 * All files / Folders chips. Filters and file menus are named gaps.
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
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> granted = result.values.any { it } }

    LaunchedEffect(granted) {
        if (granted && files == null) {
            files = withContext(Dispatchers.IO) { scanLocalMedia(context) }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MhTextPrimary,
                )
            }
            Text(
                text = "Local media",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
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
                                .clickable { filter = name }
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
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf("All files" to false, "Folders" to true)
                        .forEach { (name, folders) ->
                            val picked = viewFolders == folders
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (picked) MhTextPrimary else MhCard,
                                    )
                                    .clickable {
                                        viewFolders = folders
                                        openFolderId = null
                                    }
                                    .padding(
                                        horizontal = 14.dp,
                                        vertical = 8.dp,
                                    ),
                            ) {
                                Text(
                                    name,
                                    color = if (picked) {
                                        MhBg
                                    } else {
                                        MhTextPrimary
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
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
                val shown = files.orEmpty().filter {
                    (query.isBlank() ||
                        it.title.contains(query, ignoreCase = true)) &&
                    when (filter) {
                        "Videos" -> it.isVideo
                        "Songs" -> !it.isVideo
                        else -> true
                    }
                }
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
                items(
                    openFolder?.items ?: shown,
                    key = { it.uri.toString() },
                ) { file ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { playing = file }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
    playing?.let { file ->
        TubeLocalPlayer(file = file, onClose = { playing = null })
    }
}

/** In-app local playback (Flow): the file plays here, not outside. */
@androidx.annotation.OptIn(
    androidx.media3.common.util.UnstableApi::class,
)
@Composable
private fun TubeLocalPlayer(file: TubeLocalFile, onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember(file.uri) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
            .apply {
                setMediaItem(
                    androidx.media3.common.MediaItem.fromUri(file.uri),
                )
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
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
        )
        // Flow reads the bucket for both kinds; the columns exist
        // from Android 10, older phones group as one unknown folder.
        if (Build.VERSION.SDK_INT >= 29) {
            projection += MediaStore.MediaColumns.BUCKET_ID
            projection += MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        }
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
    return out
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

