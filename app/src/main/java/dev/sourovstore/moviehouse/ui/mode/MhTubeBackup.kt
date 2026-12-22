package dev.sourovstore.moviehouse.ui.mode

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sourovstore.moviehouse.data.TubeAutoBackup
import dev.sourovstore.moviehouse.data.TubeChannel
import dev.sourovstore.moviehouse.data.TubeClient
import dev.sourovstore.moviehouse.data.TubeFollowStore
import dev.sourovstore.moviehouse.data.TubeHistoryStore
import dev.sourovstore.moviehouse.data.TubeWatchHistoryFile
import dev.sourovstore.moviehouse.data.TubeNewPipeRef
import dev.sourovstore.moviehouse.data.TubeNewPipeSubs
import dev.sourovstore.moviehouse.data.TubeSubsFile
import dev.sourovstore.moviehouse.data.TubeLikedSong
import dev.sourovstore.moviehouse.data.TubeMusicSaveStore
import dev.sourovstore.moviehouse.data.TubeSong
import dev.sourovstore.moviehouse.data.TubeTakeoutLikes
import dev.sourovstore.moviehouse.data.TubeRecentSearchStore
import dev.sourovstore.moviehouse.data.TubeTakeoutHtml
import dev.sourovstore.moviehouse.data.TubeTakeoutArchive
import dev.sourovstore.moviehouse.data.TubeLibreTubePlaylists
import dev.sourovstore.moviehouse.data.TubeNewPipeHistory
import dev.sourovstore.moviehouse.data.TubeNewPipePlaylists
import dev.sourovstore.moviehouse.data.TubeMetrolist
import dev.sourovstore.moviehouse.data.TubePlaylistFile
import dev.sourovstore.moviehouse.data.TubeLocalPlaylistItem
import dev.sourovstore.moviehouse.data.TubePlaylistCsv
import dev.sourovstore.moviehouse.data.TubePlaylistStore
import dev.sourovstore.moviehouse.data.TubeBackup
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhSurface
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MH TUBE — BACKUP & RESTORE PAGE (Flow's page, own code)
 * =============================================================================
 * Three tabs in a connected group under the header, as Flow's page
 * stands: Export, Import, Automatic. The rows this page shows are
 * the ones our own file can honour today — the app-data backup
 * (subscriptions, history, playlists, settings and the rest of the
 * Tube stores, secrets never included). Flow's other kinds (master
 * ZIP, engine profiles, other apps' formats) are named gaps in the
 * checkpoint, never dead rows here. A restore asks first, then the
 * stores reload at once. Automatic writes the same file into a
 * picked folder on the chosen rhythm, replacing the previous one.
 */

private val BackupAccent = Color(0xFFE50914)

private enum class BackupTab(val label: String, val icon: ImageVector) {
    EXPORT("Export", Icons.Outlined.FileUpload),
    IMPORT("Import", Icons.Outlined.FileDownload),
    AUTOMATIC("Automatic", Icons.Outlined.Schedule),
}

@Composable
fun TubeBackupPage() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(BackupTab.EXPORT) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember {
        mutableStateOf<Map<String, Map<String, Any>>?>(null)
    }
    var tick by remember { mutableIntStateOf(0) }

    fun say(text: String) {
        message = text
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }

    val exportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(
                            TubeBackup.encode(TubeBackup.snapshot(context), now)
                                .toByteArray(Charsets.UTF_8),
                        )
                    } ?: error("no stream")
                }.isSuccess
            }
            busy = false
            say(
                if (ok) {
                    "Backup saved. Passwords and keys were not included."
                } else {
                    "The backup could not be saved. Try again."
                },
            )
        }
    }

    val importPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                text?.let { TubeBackup.decode(it) }
            }
            busy = false
            if (decoded == null) {
                say("That file is not an MH Tube backup.")
            } else {
                pendingRestore = decoded
            }
        }
    }

    val masterExportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(
                            TubeBackup.encodeMaster(
                                TubeBackup.snapshot(context), now,
                            ),
                        )
                    } ?: error("no stream")
                }.isSuccess
            }
            busy = false
            say(
                if (ok) {
                    "Master backup saved. Passwords and keys " +
                        "were not included."
                } else {
                    "The master backup could not be saved. Try again."
                },
            )
        }
    }

    @Composable
    fun kindExportPicker(kind: String, done: String, failed: String) =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val now = System.currentTimeMillis()
                        context.contentResolver.openOutputStream(uri)
                            ?.use { out ->
                                out.write(
                                    TubeBackup.encodeKind(
                                        TubeBackup.snapshot(context),
                                        kind,
                                        now,
                                    ).toByteArray(Charsets.UTF_8),
                                )
                            } ?: error("no stream")
                    }.isSuccess
                }
                busy = false
                say(if (ok) done else failed)
            }
        }

    val engineExportPicker = kindExportPicker(
        TubeBackup.KIND_ENGINE,
        "Engine profile saved.",
        "The engine profile could not be saved. Try again.",
    )

    val musicExportPicker = kindExportPicker(
        TubeBackup.KIND_MUSIC,
        "Music engine data saved.",
        "The music engine data could not be saved. Try again.",
    )

    val masterImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                }.getOrNull()
                bytes?.let { TubeBackup.decodeMaster(it) }
            }
            busy = false
            if (decoded == null) {
                say("That file is not an MH Tube master backup.")
            } else {
                pendingRestore = decoded
            }
        }
    }

    @Composable
    fun kindImportPicker(kind: String, notOurs: String) =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val decoded = withContext(Dispatchers.IO) {
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                    text?.let { TubeBackup.decodeKind(it, kind) }
                }
                busy = false
                if (decoded == null) {
                    say(notOurs)
                } else {
                    pendingRestore = decoded
                }
            }
        }

    val engineImportPicker = kindImportPicker(
        TubeBackup.KIND_ENGINE,
        "That file is not an MH Tube engine profile.",
    )

    val musicImportPicker = kindImportPicker(
        TubeBackup.KIND_MUSIC,
        "That file is not MH Tube music engine data.",
    )

    val newPipeExportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val skipped = withContext(Dispatchers.IO) {
                runCatching {
                    val info = context.packageManager
                        .getPackageInfo(context.packageName, 0)
                    val export = TubeNewPipeSubs.encode(
                        TubeFollowStore.followedChannels(),
                        appVersion = info.versionName ?: "",
                        appVersionInt = info.longVersionCode.toInt(),
                    )
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?.use { out ->
                            out.write(export.json.toByteArray(Charsets.UTF_8))
                        } ?: error("no stream")
                    export.skipped
                }.getOrNull()
            }
            busy = false
            say(
                when {
                    skipped == null ->
                        "Failed to export NewPipe subscriptions"
                    skipped == 1 ->
                        "Exported, but 1 channel without a channel " +
                            "ID was left out"
                    skipped > 1 ->
                        "Exported, but $skipped channels without a " +
                            "channel ID were left out"
                    else -> "NewPipe subscriptions exported successfully"
                },
            )
        }
    }

    val newPipeImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val entries = text?.let { TubeNewPipeSubs.decode(it) }
                if (entries == null) {
                    null
                } else {
                    // Links are resolved first, five at a time like
                    // Flow; a handle that does not resolve is kept
                    // as @handle, an old /user/ or /c/ link that
                    // does not is dropped.
                    val resolved = supervisorScope {
                        entries.chunked(25).flatMap { batch ->
                            batch.map { entry ->
                                async {
                                    val id = when (val ref = entry.ref) {
                                        is TubeNewPipeRef.Id ->
                                            ref.channelId
                                        is TubeNewPipeRef.Handle ->
                                            TubeClient
                                                .resolveChannelId(ref.url)
                                                ?: "@${ref.handle}"
                                        is TubeNewPipeRef.Legacy ->
                                            TubeClient
                                                .resolveChannelId(ref.url)
                                    }
                                    id?.let {
                                        TubeChannel(
                                            channelId = it,
                                            name = entry.name
                                                .ifBlank { it },
                                            thumbnailUrl = null,
                                            subscriberText = null,
                                            videoCountText = null,
                                        )
                                    }
                                }
                            }.awaitAll().filterNotNull()
                        }
                    }.distinctBy { it.channelId }
                    TubeFollowStore.merge(resolved)
                    resolved.size
                }
            }
            busy = false
            say(
                if (outcome == null) {
                    "That file is not a NewPipe subscriptions file."
                } else {
                    "Imported $outcome subscriptions from NewPipe."
                },
            )
        }
    }

    val historyExportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val json = TubeWatchHistoryFile.encode(
                        TubeHistoryStore.history,
                    )
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } ?: error("no stream")
                }.isSuccess
            }
            busy = false
            say(
                if (ok) {
                    "Watch history exported successfully"
                } else {
                    "Failed to export watch history"
                },
            )
        }
    }

    val historyImportPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val entries = text?.let {
                    TubeWatchHistoryFile.decode(
                        it,
                        System.currentTimeMillis(),
                    )
                }
                entries?.let { TubeHistoryStore.merge(it) }
            }
            busy = false
            say(
                when (outcome) {
                    null -> "No watch history entries found in " +
                        "this file."
                    0 -> "That history is already here. " +
                        "Nothing changed."
                    else -> "Imported $outcome watch history " +
                        "entries."
                },
            )
        }
    }

    val takeoutArchivePicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val parts = withContext(Dispatchers.IO) {
                    val archives = uris.mapNotNull { uri ->
                        runCatching {
                            context.contentResolver.openInputStream(uri)
                                ?.use { it.readBytes() }
                        }.getOrNull()
                    }
                    val found = TubeTakeoutArchive.decode(
                        archives,
                        System.currentTimeMillis(),
                    ) ?: return@withContext null
                    val out = mutableListOf<String>()
                    if (found.subscriptions.isNotEmpty()) {
                        val added = TubeFollowStore.merge(
                            found.subscriptions,
                        )
                        if (added > 0) {
                            out += added.toString() +
                                " subscriptions"
                        }
                    }
                    if (found.history.isNotEmpty()) {
                        val added = TubeHistoryStore.merge(
                            found.history,
                        )
                        if (added > 0) {
                            out += added.toString() +
                                " history entries"
                        }
                    }
                    if (found.searches.isNotEmpty()) {
                        val added = TubeRecentSearchStore.merge(
                            found.searches,
                        )
                        if (added > 0) {
                            out += added.toString() + " searches"
                        }
                    }
                    var lists = 0
                    var videos = 0
                    for (list in found.playlists) {
                        val listId = if (list.watchLater) {
                            TubePlaylistStore.WATCH_LATER_ID
                        } else {
                            TubePlaylistStore.create(list.name)
                                ?.playlistId
                        } ?: break
                        val now = System.currentTimeMillis()
                        val added = TubePlaylistStore.mergeItems(
                            list.videoIds.mapIndexed { index, id ->
                                TubeLocalPlaylistItem(
                                    playlistId = listId,
                                    videoId = id,
                                    title = "Untitled video",
                                    channelName = "",
                                    thumbnailUrl =
                                        "https://i.ytimg.com/vi/" +
                                            id + "/hqdefault.jpg",
                                    addedAt = now + index,
                                )
                            },
                        )
                        if (added > 0) {
                            lists++
                            videos += added
                        }
                    }
                    if (lists > 0) {
                        out += lists.toString() + " playlists (" +
                            videos + " videos)"
                    }
                    if (found.likes.isNotEmpty()) {
                        val videoLikes =
                            found.likes.filterNot { it.isMusic }
                        val musicLikes =
                            found.likes.filter { it.isMusic }
                        val added = TubePlaylistStore.mergeItems(
                            videoLikes.map { like ->
                                TubeLocalPlaylistItem(
                                    playlistId =
                                        TubePlaylistStore
                                            .LIKED_VIDEOS_ID,
                                    videoId = like.videoId,
                                    title = like.title,
                                    channelName = like.channelName,
                                    thumbnailUrl =
                                        "https://i.ytimg.com/vi/" +
                                            like.videoId +
                                            "/hqdefault.jpg",
                                    addedAt = like.likedAt,
                                )
                            },
                        ) + TubeMusicSaveStore.mergeLiked(
                            musicLikes.map { like ->
                                TubeLikedSong(
                                    song = TubeSong(
                                        videoId = like.videoId,
                                        title = like.title,
                                        artist = like.channelName,
                                        album = null,
                                        thumbnailUrl =
                                            "https://i.ytimg.com/vi/" +
                                                like.videoId +
                                                "/hqdefault.jpg",
                                        durationText = null,
                                    ),
                                    likedAt = like.likedAt,
                                )
                            },
                        )
                        if (added > 0) {
                            out += added.toString() + " likes"
                        }
                    }
                    out
                }
                busy = false
                say(
                    when {
                        parts == null ->
                            "No subscriptions, history, " +
                                "playlists or likes found in " +
                                "those files. Pick every ZIP " +
                                "of the Google Takeout export. " +
                                "Nothing changed."
                        parts.isEmpty() ->
                            "That Takeout export is already " +
                                "here. Nothing changed."
                        else -> "Imported from Google " +
                            "Takeout: " +
                            parts.joinToString(", ") + "."
                    },
                )
            }
        }

    val youTubeSubsPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val channels = text?.let {
                    TubeSubsFile.decodeYouTubeCsv(it)
                }
                channels?.takeIf { it.isNotEmpty() }
                    ?.let { TubeFollowStore.merge(it) }
            }
            busy = false
            say(
                when (outcome) {
                    null -> "No subscriptions found in this file."
                    0 -> "Those subscriptions are already here. " +
                        "Nothing changed."
                    else -> "Imported $outcome subscriptions " +
                        "from YouTube."
                },
            )
        }
    }

    val libreTubeSubsPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val channels = text?.let {
                    TubeSubsFile.decodeLibreTube(it)
                }
                channels?.takeIf { it.isNotEmpty() }
                    ?.let { TubeFollowStore.merge(it) }
            }
            busy = false
            say(
                when (outcome) {
                    null -> "That file is not a LibreTube " +
                        "backup file."
                    0 -> "Those subscriptions are already here. " +
                        "Nothing changed."
                    else -> "Imported $outcome subscriptions " +
                        "from LibreTube."
                },
            )
        }
    }

    fun importPlaylistCsv(
        uri: Uri,
        forceWatchLater: Boolean,
        isMusic: Boolean = false,
    ) {
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val displayName = runCatching {
                    context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null, null, null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0)
                        else null
                    }
                }.getOrNull() ?: "Imported Playlist"
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
                val ids = text?.let { TubePlaylistCsv.decode(it) }
                    .orEmpty()
                if (ids.isEmpty()) return@withContext null
                val name = TubePlaylistCsv.playlistName(displayName)
                val watchLater = !isMusic && (forceWatchLater ||
                    TubePlaylistCsv.isWatchLater(displayName, name))
                val listId = if (watchLater) {
                    TubePlaylistStore.WATCH_LATER_ID
                } else {
                    TubePlaylistStore.create(name, isMusic)
                        ?.playlistId
                } ?: return@withContext "" to -1
                val now = System.currentTimeMillis()
                val added = TubePlaylistStore.mergeItems(
                    ids.mapIndexed { index, id ->
                        TubeLocalPlaylistItem(
                            playlistId = listId,
                            videoId = id,
                            title = "Untitled video",
                            channelName = "",
                            thumbnailUrl = "https://i.ytimg.com/vi/" +
                                id + "/hqdefault.jpg",
                            addedAt = now + index,
                        )
                    },
                )
                (if (watchLater) "Watch Later" else name) to added
            }
            busy = false
            say(
                when {
                    outcome == null ->
                        "No videos found in this CSV. Make sure it " +
                            "is a YouTube Takeout playlist CSV file."
                    outcome.second < 0 ->
                        "Your playlists are full. Delete one " +
                            "before importing another."
                    outcome.second == 0 ->
                        "Those videos are already in " +
                            outcome.first + ". Nothing changed."
                    else -> "Imported playlist " + outcome.first +
                        " with " + outcome.second + " videos."
                },
            )
        }
    }

    val playlistCsvPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importPlaylistCsv(uri, forceWatchLater = false)
    }

    val watchLaterCsvPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importPlaylistCsv(uri, forceWatchLater = true)
    }

    val musicPlaylistCsvPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                importPlaylistCsv(
                    uri,
                    forceWatchLater = false,
                    isMusic = true,
                )
            }
        }

    val likesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val bytes = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes() }
                }.getOrNull() ?: return@withContext -1
                val text = if (bytes.size >= 2 &&
                    bytes[0] == 'P'.code.toByte() &&
                    bytes[1] == 'K'.code.toByte()
                ) {
                    var found: String? = null
                    runCatching {
                        java.util.zip.ZipInputStream(
                            java.io.ByteArrayInputStream(bytes),
                        ).use { zip ->
                            var entry = zip.nextEntry
                            while (entry != null && found == null) {
                                if (!entry.isDirectory &&
                                    TubeTakeoutLikes
                                        .isMyActivityEntry(entry.name)
                                ) {
                                    found = zip.readBytes()
                                        .toString(Charsets.UTF_8)
                                } else {
                                    zip.closeEntry()
                                    entry = zip.nextEntry
                                }
                            }
                        }
                    }
                    found
                } else {
                    bytes.toString(Charsets.UTF_8)
                } ?: return@withContext -1
                val likes = TubeTakeoutLikes.decode(text)
                    ?: return@withContext -1
                if (likes.isEmpty()) return@withContext 0
                val videoLikes = likes.filterNot { it.isMusic }
                val musicLikes = likes.filter { it.isMusic }
                val addedVideos = TubePlaylistStore.mergeItems(
                    videoLikes.map { like ->
                        TubeLocalPlaylistItem(
                            playlistId =
                                TubePlaylistStore.LIKED_VIDEOS_ID,
                            videoId = like.videoId,
                            title = like.title,
                            channelName = like.channelName,
                            thumbnailUrl =
                                "https://i.ytimg.com/vi/" +
                                    like.videoId + "/hqdefault.jpg",
                            addedAt = like.likedAt,
                        )
                    },
                )
                val addedMusic = TubeMusicSaveStore.mergeLiked(
                    musicLikes.map { like ->
                        TubeLikedSong(
                            song = TubeSong(
                                videoId = like.videoId,
                                title = like.title,
                                artist = like.channelName,
                                album = null,
                                thumbnailUrl =
                                    "https://i.ytimg.com/vi/" +
                                        like.videoId +
                                        "/hqdefault.jpg",
                                durationText = null,
                            ),
                            likedAt = like.likedAt,
                        )
                    },
                )
                addedVideos + addedMusic
            }
            busy = false
            say(
                when {
                    added < 0 ->
                        "That file could not be read as a " +
                            "My Activity export. Pick its " +
                            "YouTube JSON file, or the ZIP " +
                            "that holds it."
                    added == 0 ->
                        "No new likes found in that file. " +
                            "Nothing changed."
                    else -> "Imported " + added +
                        " liked videos and songs."
                },
            )
        }
    }

    val takeoutHtmlPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val added = withContext(Dispatchers.IO) {
                val text = runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                }.getOrNull() ?: return@withContext -1
                val read = TubeTakeoutHtml.decode(
                    text,
                    System.currentTimeMillis(),
                ) ?: return@withContext -1
                TubeHistoryStore.merge(read.watches) +
                    TubeRecentSearchStore.merge(read.searches)
            }
            busy = false
            say(
                when {
                    added < 0 ->
                        "That file could not be read as a " +
                            "Takeout watch history. Pick " +
                            "watch-history.html from the " +
                            "export."
                    added == 0 ->
                        "No new history found in that " +
                            "file. Nothing changed."
                    else -> "Imported " + added +
                        " watch history entries."
                },
            )
        }
    }

    val libreTubePlaylistsPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { it.readText() }
                    }.getOrNull() ?: return@withContext -1 to 0
                    val lists = TubeLibreTubePlaylists.decode(text)
                        ?: return@withContext -1 to 0
                    var made = 0
                    var added = 0
                    for (list in lists) {
                        val created = TubePlaylistStore
                            .create(list.name) ?: break
                        made++
                        val now = System.currentTimeMillis()
                        added += TubePlaylistStore.mergeItems(
                            list.videos.mapIndexed { index, video ->
                                TubeLocalPlaylistItem(
                                    playlistId = created.playlistId,
                                    videoId = video.videoId,
                                    title = video.title.ifBlank {
                                        "Untitled video"
                                    },
                                    channelName = "",
                                    thumbnailUrl = video.thumbnailUrl
                                        ?: "https://i.ytimg.com/vi/" +
                                        video.videoId +
                                        "/hqdefault.jpg",
                                    addedAt = now + index,
                                )
                            },
                        )
                    }
                    made to added
                }
                busy = false
                say(
                    when {
                        outcome.first < 0 ->
                            "That file is not a LibreTube " +
                                "backup with playlists. " +
                                "Nothing changed."
                        outcome.first == 0 ->
                            "No playlists with videos found " +
                                "in that file, or your " +
                                "playlists are full. " +
                                "Nothing changed."
                        else -> "Imported " + outcome.first +
                            " playlists with " + outcome.second +
                            " videos from LibreTube."
                    },
                )
            }
        }

    val newPipeHistoryPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                    }.getOrNull() ?: return@withContext -1
                    val rows = TubeNewPipeHistory.decode(
                        bytes,
                        context.cacheDir,
                        System.currentTimeMillis(),
                    ) ?: return@withContext -1
                    TubeHistoryStore.merge(rows)
                }
                busy = false
                say(
                    when {
                        added < 0 ->
                            "That file is not a NewPipe " +
                                "backup with watch history. " +
                                "Pick the backup ZIP or " +
                                "newpipe.db. Nothing changed."
                        added == 0 ->
                            "No new watch history found " +
                                "in that file. Nothing changed."
                        else -> "Imported " + added +
                            " videos into your watch " +
                            "history from NewPipe."
                    },
                )
            }
        }

    val newPipePlaylistsPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                    }.getOrNull() ?: return@withContext -1 to 0
                    val lists = TubeNewPipePlaylists.decode(
                        bytes,
                        context.cacheDir,
                        System.currentTimeMillis(),
                    ) ?: return@withContext -1 to 0
                    var made = 0
                    var added = 0
                    for (list in lists) {
                        val created = TubePlaylistStore
                            .create(list.name) ?: break
                        made++
                        val now = System.currentTimeMillis()
                        added += TubePlaylistStore.mergeItems(
                            list.videos.mapIndexed { index, video ->
                                TubeLocalPlaylistItem(
                                    playlistId = created.playlistId,
                                    videoId = video.videoId,
                                    title = video.title.ifBlank {
                                        "Untitled video"
                                    },
                                    channelName = video.channelName,
                                    thumbnailUrl = video.thumbnailUrl
                                        ?: "https://i.ytimg.com/vi/" +
                                        video.videoId +
                                        "/hqdefault.jpg",
                                    addedAt = now + index,
                                )
                            },
                        )
                    }
                    made to added
                }
                busy = false
                say(
                    when {
                        outcome.first < 0 ->
                            "That file is not a NewPipe " +
                                "backup with playlists. " +
                                "Pick the backup ZIP. " +
                                "Nothing changed."
                        outcome.first == 0 ->
                            "No playlists with videos found " +
                                "in that file, or your " +
                                "playlists are full. " +
                                "Nothing changed."
                        else -> "Imported " + outcome.first +
                            " playlists with " + outcome.second +
                            " videos from NewPipe."
                    },
                )
            }
        }

    val metrolistPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                    }.getOrNull() ?: return@withContext -1 to 0
                    val lists = TubeMetrolist.decode(
                        bytes,
                        context.cacheDir,
                        System.currentTimeMillis(),
                    ) ?: return@withContext -1 to 0
                    var made = 0
                    var added = 0
                    for (list in lists) {
                        val created = TubePlaylistStore
                            .create(list.name, isMusic = true)
                            ?: break
                        made++
                        val now = System.currentTimeMillis()
                        added += TubePlaylistStore.mergeItems(
                            list.songs.mapIndexed { index, song ->
                                TubeLocalPlaylistItem(
                                    playlistId = created.playlistId,
                                    videoId = song.videoId,
                                    title = song.title.ifBlank {
                                        "Untitled song"
                                    },
                                    channelName = song.artistNames,
                                    thumbnailUrl = song.thumbnailUrl
                                        ?: "https://i.ytimg.com/vi/" +
                                        song.videoId +
                                        "/hqdefault.jpg",
                                    addedAt = now + index,
                                )
                            },
                        )
                    }
                    made to added
                }
                busy = false
                say(
                    when {
                        outcome.first < 0 ->
                            "That file is not a Metrolist " +
                                "backup with music playlists. " +
                                "Pick the backup ZIP. " +
                                "Nothing changed."
                        outcome.first == 0 ->
                            "No music playlists with songs " +
                                "found in that file, or your " +
                                "playlists are full. " +
                                "Nothing changed."
                        else -> "Imported " + outcome.first +
                            " music playlists with " +
                            outcome.second +
                            " songs from Metrolist. " +
                            "They stand in Music, under " +
                            "Your playlists."
                    },
                )
            }
        }

    val playlistsExportPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/zip"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val count = withContext(Dispatchers.IO) {
                    runCatching {
                        val items = TubePlaylistStore.allItems()
                        fun listEntry(
                            name: String,
                            kind: String,
                            playlistId: String,
                        ): TubePlaylistFile.Entry? {
                            val rows = items
                                .filter { it.playlistId == playlistId }
                                .sortedBy { it.addedAt }
                            if (rows.isEmpty()) return null
                            return TubePlaylistFile.Entry(
                                name = name,
                                kind = kind,
                                isMusic = false,
                                videos = rows.map { row ->
                                    TubePlaylistFile.Video(
                                        videoId = row.videoId,
                                        title = row.title,
                                        channelName = row.channelName,
                                        thumbnailUrl = row.thumbnailUrl,
                                        addedAt = row.addedAt,
                                    )
                                },
                            )
                        }
                        val entries = mutableListOf<TubePlaylistFile.Entry>()
                        listEntry(
                            "Watch later",
                            "watch_later",
                            TubePlaylistStore.WATCH_LATER_ID,
                        )?.let { entries += it }
                        listEntry(
                            "Liked videos",
                            "liked",
                            TubePlaylistStore.LIKED_VIDEOS_ID,
                        )?.let { entries += it }
                        val likedMusic =
                            TubeMusicSaveStore.likedSongsWithTime()
                        if (likedMusic.isNotEmpty()) {
                            entries += TubePlaylistFile.Entry(
                                name = "Liked music",
                                kind = "liked_music",
                                isMusic = true,
                                videos = likedMusic.map { row ->
                                    TubePlaylistFile.Video(
                                        videoId = row.song.videoId,
                                        title = row.song.title,
                                        channelName = row.song.artist,
                                        thumbnailUrl =
                                            row.song.thumbnailUrl,
                                        addedAt = row.likedAt,
                                    )
                                },
                            )
                        }
                        listEntry(
                            "Saved Shorts",
                            "saved_shorts",
                            TubePlaylistStore.SAVED_SHORTS_ID,
                        )?.let { entries += it }
                        for (list in TubePlaylistStore.playlists) {
                            val rows = items
                                .filter { it.playlistId == list.playlistId }
                                .sortedBy { it.addedAt }
                            entries += TubePlaylistFile.Entry(
                                name = list.name,
                                kind = null,
                                isMusic = list.isMusic,
                                videos = rows.map { row ->
                                    TubePlaylistFile.Video(
                                        videoId = row.videoId,
                                        title = row.title,
                                        channelName = row.channelName,
                                        thumbnailUrl = row.thumbnailUrl,
                                        addedAt = row.addedAt,
                                    )
                                },
                            )
                        }
                        context.contentResolver
                            .openOutputStream(uri, "wt")
                            ?.use { out ->
                                out.write(
                                    TubePlaylistFile.encodeArchive(
                                        entries,
                                        System.currentTimeMillis(),
                                    ),
                                )
                            } ?: error("no stream")
                        entries.size
                    }.getOrNull()
                }
                busy = false
                say(
                    when {
                        count == null -> "Couldn't save the playlists"
                        count == 1 -> "Saved 1 playlist"
                        else -> "Saved $count playlists"
                    },
                )
            }
        }

    val playlistsImportPicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            busy = true
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.use { it.readBytes() }
                    }.getOrNull() ?: return@withContext null
                    val entries = TubePlaylistFile.decode(bytes)
                        ?: return@withContext null
                    var made = 0
                    var added = 0
                    val now = System.currentTimeMillis()
                    for (entry in entries) {
                        val fixedId = when (entry.kind) {
                            "watch_later" ->
                                TubePlaylistStore.WATCH_LATER_ID
                            "liked" ->
                                TubePlaylistStore.LIKED_VIDEOS_ID
                            "saved_shorts" ->
                                TubePlaylistStore.SAVED_SHORTS_ID
                            else -> null
                        }
                        when {
                            entry.kind == "liked_music" -> {
                                added += TubeMusicSaveStore.mergeLiked(
                                    entry.videos.mapIndexed { index, video ->
                                        TubeLikedSong(
                                            song = TubeSong(
                                                videoId = video.videoId,
                                                title = video.title
                                                    .ifBlank {
                                                        "Untitled song"
                                                    },
                                                artist = video.channelName,
                                                album = null,
                                                thumbnailUrl =
                                                    video.thumbnailUrl,
                                                durationText = null,
                                            ),
                                            likedAt = video.addedAt
                                                ?: (now - index),
                                        )
                                    },
                                )
                            }
                            fixedId != null -> {
                                added += TubePlaylistStore.mergeItems(
                                    entry.videos.mapIndexed { index, video ->
                                        TubeLocalPlaylistItem(
                                            playlistId = fixedId,
                                            videoId = video.videoId,
                                            title = video.title.ifBlank {
                                                "Untitled video"
                                            },
                                            channelName = video.channelName,
                                            thumbnailUrl =
                                                video.thumbnailUrl,
                                            addedAt = video.addedAt
                                                ?: (now + index),
                                        )
                                    },
                                )
                            }
                            else -> {
                                val created = TubePlaylistStore.create(
                                    entry.name.ifBlank {
                                        "Imported playlist"
                                    },
                                    isMusic = entry.isMusic,
                                ) ?: continue
                                made++
                                added += TubePlaylistStore.mergeItems(
                                    entry.videos.mapIndexed { index, video ->
                                        TubeLocalPlaylistItem(
                                            playlistId = created.playlistId,
                                            videoId = video.videoId,
                                            title = video.title.ifBlank {
                                                "Untitled video"
                                            },
                                            channelName = video.channelName,
                                            thumbnailUrl =
                                                video.thumbnailUrl,
                                            addedAt = video.addedAt
                                                ?: (now + index),
                                        )
                                    },
                                )
                            }
                        }
                    }
                    Pair(made, added)
                }
                busy = false
                say(
                    when {
                        outcome == null ->
                            "That file is not a playlists file " +
                                "Flow or MH Tube saved. " +
                                "Nothing changed."
                        outcome.first == 0 && outcome.second == 0 ->
                            "Those playlists are already here. " +
                                "Nothing changed."
                        else -> "Imported " + outcome.first +
                            " playlists with " + outcome.second +
                            " videos."
                    },
                )
            }
        }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            TubeAutoBackup.onFolderPicked(context, uri)
            tick++
        }
    }

    Column(Modifier.fillMaxWidth()) {
        // Connected tab group, 8dp under the header, as Flow's.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BackupTab.entries.forEach { entry ->
                val selected = entry == tab
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (selected) BackupAccent else MhSurface,
                        )
                        .clickable { tab = entry }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Icon(
                        entry.icon,
                        contentDescription = null,
                        tint = if (selected) Color.White else MhTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        entry.label,
                        color = if (selected) Color.White else MhTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (selected) {
                            FontWeight.Bold
                        } else {
                            FontWeight.Normal
                        },
                    )
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (busy) {
            Text(
                "Working. You can leave this screen.",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        message?.let {
            Text(
                it,
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        when (tab) {
            BackupTab.EXPORT -> {
                BackupGroup("Full backup")
                BackupRow(
                    icon = Icons.Outlined.CloudUpload,
                    title = "Master Backup",
                    body = "App data, the video engine and the " +
                        "music engine in one file",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 16,
                ) {
                    masterExportPicker.launch(
                        "mh_tube_master_backup_" +
                            "${System.currentTimeMillis()}.zip",
                    )
                }
                BackupGroup("Individual exports")
                BackupRow(
                    icon = null,
                    title = "App Data Backup",
                    body = "Export your subscriptions, watch " +
                        "history, playlists, and settings",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    exportPicker.launch(
                        "mh_tube_backup_${System.currentTimeMillis()}.json",
                    )
                }
                BackupRow(
                    icon = null,
                    title = "Export Engine Profile",
                    body = "Back up your AI personality & " +
                        "learning data",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    engineExportPicker.launch(
                        "mh_tube_engine_" +
                            "${System.currentTimeMillis()}.json",
                    )
                }
                BackupRow(
                    icon = null,
                    title = "Export Music Engine Data",
                    body = "Save your music taste profile as a " +
                        "JSON file",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    musicExportPicker.launch(
                        "mh_tube_music_engine_" +
                            "${System.currentTimeMillis()}.json",
                    )
                }
                BackupRow(
                    icon = null,
                    title = "Export subscriptions (NewPipe format)",
                    body = "A NewPipe JSON file. In NewPipe, use " +
                        "Import from previous export.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    newPipeExportPicker.launch(
                        "newpipe_subscriptions.json",
                    )
                }
                BackupRow(
                    icon = null,
                    title = "Watch history",
                    body = "Export as YouTube-history JSON " +
                        "(imports into LibreTube and Flow)",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    historyExportPicker.launch(
                        "mh-tube-watch-history.json",
                    )
                }
                BackupRow(
                    icon = null,
                    title = "Playlists",
                    body = "Your playlists, Watch later, likes " +
                        "and Saved Shorts in one file Flow " +
                        "can import",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    playlistsExportPicker.launch(
                        "mh_tube_playlists_" +
                            "${System.currentTimeMillis()}.zip",
                    )
                }
            }


            BackupTab.IMPORT -> {
                BackupGroup("Restore")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Master Backup",
                    body = "Restore app data, the video engine " +
                        "and the music engine from a single " +
                        "master backup file",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    masterImportPicker.launch(
                        arrayOf(
                            "application/zip",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Engine Data",
                    body = "Restore your taste and learning " +
                        "profile from a backup file",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    engineImportPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Music Engine Data",
                    body = "Restore a music taste profile from " +
                        "a JSON file",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    musicImportPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import MH Tube Backup",
                    body = "Restore subscriptions, history, playlists " +
                        "and settings from a backup file. This " +
                        "phone's passwords and keys are kept.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    importPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
                BackupGroup("Playlists")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import playlists",
                    body = "Import a playlists ZIP or single " +
                        "playlist file saved by Flow or " +
                        "MH Tube. Watch later, likes and " +
                        "Saved Shorts go back into their " +
                        "own lists.",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 16,
                ) {
                    playlistsImportPicker.launch(
                        arrayOf(
                            "application/zip",
                            "application/json",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                }
                BackupGroup("NewPipe")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import from NewPipe",
                    body = "Import subscriptions from a NewPipe " +
                        "export file (JSON).",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    newPipeImportPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import NewPipe History",
                    body = "Import your watch history from a " +
                        "NewPipe backup ZIP or newpipe.db " +
                        "file.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    newPipeHistoryPicker.launch(
                        arrayOf(
                            "application/zip",
                            "application/octet-stream",
                            "application/x-sqlite3",
                            "*/*",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import NewPipe Playlists",
                    body = "Import your NewPipe local " +
                        "playlists from a backup ZIP file.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    newPipePlaylistsPicker.launch(
                        arrayOf(
                            "application/zip",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                }
                BackupGroup("YouTube and Google Takeout")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import from Google Takeout",
                    body = "Subscriptions, history, searches, " +
                        "playlists and likes from Google " +
                        "Takeout. Pick every ZIP of the export.",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    takeoutArchivePicker.launch(
                        arrayOf(
                            "application/zip",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import from YouTube",
                    body = "Import subscriptions from YouTube " +
                        "Takeout (CSV).",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    youTubeSubsPicker.launch(
                        arrayOf(
                            "text/comma-separated-values",
                            "text/csv",
                            "text/plain",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import YouTube Playlist",
                    body = "Import a playlist from YouTube " +
                        "Takeout CSV (Playlist-<name>.csv).",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    playlistCsvPicker.launch(
                        arrayOf(
                            "text/comma-separated-values",
                            "text/csv",
                            "text/plain",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Watch Later",
                    body = "Import a YouTube Takeout CSV straight " +
                        "into your Watch Later list, whatever " +
                        "the file is named.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    watchLaterCsvPicker.launch(
                        arrayOf(
                            "text/comma-separated-values",
                            "text/csv",
                            "text/plain",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import YouTube Music Playlist",
                    body = "Import a music playlist from " +
                        "YouTube Music Takeout CSV. Appears " +
                        "under Music Playlists.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    musicPlaylistCsvPicker.launch(
                        arrayOf(
                            "text/comma-separated-values",
                            "text/csv",
                            "text/plain",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Likes",
                    body = "Import liked videos from a Google " +
                        "Takeout My Activity export (JSON).",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 4,
                ) {
                    likesPicker.launch(
                        arrayOf(
                            "application/json",
                            "application/zip",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Watch History",
                    body = "Import your watch history from " +
                        "YouTube Takeout " +
                        "(watch-history.html).",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    takeoutHtmlPicker.launch(
                        arrayOf(
                            "text/html",
                            "text/plain",
                            "*/*",
                        ),
                    )
                }
                BackupGroup("LibreTube")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import from LibreTube",
                    body = "Import subscriptions from a LibreTube " +
                        "backup file (JSON).",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    libreTubeSubsPicker.launch(
                        arrayOf("application/json"),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import LibreTube Playlists",
                    body = "Import your LibreTube local " +
                        "playlists from a backup JSON file.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    libreTubePlaylistsPicker.launch(
                        arrayOf("application/json"),
                    )
                }
                BackupGroup("Metrolist")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import from Metrolist",
                    body = "Import music playlists from a " +
                        "Metrolist backup file (.zip). " +
                        "Playlists appear in your Music " +
                        "Library.",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 16,
                ) {
                    metrolistPicker.launch(
                        arrayOf("application/zip", "*/*"),
                    )
                }
                BackupGroup("History")
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import Watch History",
                    body = "Import your watch history from a " +
                        "YouTube-history JSON file.",
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    historyImportPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
                BackupRow(
                    icon = Icons.Outlined.FileDownload,
                    title = "Import FreeTube History",
                    body = "Import your watch history from a " +
                        "FreeTube export JSON file.",
                    enabled = !busy,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {
                    historyImportPicker.launch(
                        arrayOf("application/json", "text/plain", "*/*"),
                    )
                }
            }

            BackupTab.AUTOMATIC -> {
                @Suppress("UNUSED_EXPRESSION")
                tick
                BackupGroup("Schedule")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MhCard)
                        .padding(4.dp),
                ) {
                    TubeAutoBackup.Schedule.entries.forEach { entry ->
                        val selected =
                            entry == TubeAutoBackup.schedule(context)
                        Text(
                            entry.label,
                            color = if (selected) {
                                Color.White
                            } else {
                                MhTextPrimary
                            },
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = if (selected) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            },
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) {
                                        BackupAccent
                                    } else {
                                        Color.Transparent
                                    },
                                )
                                .clickable {
                                    TubeAutoBackup.setSchedule(context, entry)
                                    tick++
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                val folder = TubeAutoBackup.folderName(context)
                BackupRow(
                    icon = Icons.Outlined.Folder,
                    title = "Backup Folder",
                    body = folder.ifBlank { "No folder selected" },
                    enabled = !busy,
                    topCorner = 16,
                    bottomCorner = 4,
                ) {
                    folderPicker.launch(null)
                }
                val last = TubeAutoBackup.lastBackup(context)
                BackupRow(
                    icon = Icons.Outlined.History,
                    title = "Last Backup",
                    body = if (last == 0L) {
                        "Never"
                    } else {
                        DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT,
                        ).format(Date(last))
                    },
                    enabled = false,
                    topCorner = 4,
                    bottomCorner = 16,
                ) {}
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                TubeAutoBackup.backUpNow(context)
                            }
                            busy = false
                            tick++
                            say(
                                if (ok) {
                                    "Backup saved to the folder."
                                } else {
                                    "The backup could not be saved. " +
                                        "Check the folder and try again."
                                },
                            )
                        }
                    },
                    enabled = !busy && folder.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BackupAccent,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Icon(
                        Icons.Outlined.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (folder.isBlank()) {
                            "Choose a folder first"
                        } else {
                            "Back Up Now"
                        },
                    )
                }
                Text(
                    "Each backup replaces the previous one in the folder.",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(
                        horizontal = 16.dp, vertical = 10.dp,
                    ),
                )
            }
        }
    }

    pendingRestore?.let { snapshot ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            containerColor = MhCard,
            title = {
                Text(
                    "Restore backup?",
                    color = MhTextPrimary,
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    "Subscriptions, history, playlists and settings " +
                        "on this phone will be replaced by the " +
                        "backup. Passwords and keys on this phone " +
                        "are kept.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestore = null
                        busy = true
                        scope.launch {
                            val written = withContext(Dispatchers.IO) {
                                TubeBackup.restore(context, snapshot)
                            }
                            busy = false
                            say("Backup restored. $written values written.")
                        }
                    },
                ) {
                    Text("Restore", color = BackupAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text("Cancel", color = MhTextSecondary)
                }
            },
        )
    }
}

@Composable
private fun BackupGroup(title: String) {
    Text(
        title,
        color = BackupAccent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(
            start = 32.dp, end = 16.dp, top = 26.dp, bottom = 4.dp,
        ),
    )
}

@Composable
private fun BackupRow(
    icon: ImageVector?,
    title: String,
    body: String,
    enabled: Boolean,
    topCorner: Int = 16,
    bottomCorner: Int = 16,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 2.dp)
            .clip(
                RoundedCornerShape(
                    topStart = topCorner.dp,
                    topEnd = topCorner.dp,
                    bottomStart = bottomCorner.dp,
                    bottomEnd = bottomCorner.dp,
                ),
            )
            .background(MhCard)
            .clickable(enabled = enabled) { onTap() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = MhTextSecondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = MhTextPrimary,
                fontSize = 16.sp,
                lineHeight = 24.sp,
            )
            Text(
                body,
                color = MhTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}
