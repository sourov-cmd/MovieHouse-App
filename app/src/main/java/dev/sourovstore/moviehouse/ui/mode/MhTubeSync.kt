package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import dev.sourovstore.moviehouse.data.TubeSyncBackup
import dev.sourovstore.moviehouse.data.TubeSyncCodec
import dev.sourovstore.moviehouse.data.TubeSyncPlan
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhTextDim
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * MH TUBE — SYNC (owner, 2026-12-10 — queue step 5, sync screen)
 * =============================================================================
 * Flow's SyncScreen pairs two devices over the same Wi-Fi with a QR code —
 * a live LAN session with a 6-digit check on both screens. That live
 * pairing is the section at the bottom of this screen
 * ([TubeLanSyncSection], 2026-12-11); above it stays the copy that works
 * anywhere — one file, sent through the system share sheet and merged in
 * from the file picker.
 *
 * SEND: the whole Tube backup ([TubeSyncCodec.snapshot]) is written to
 * the cache folder as mh-tube-sync.json and shared as a file attachment
 * through the app's own FileProvider (the updater's provider, with a
 * cache path added for this file — res/xml/file_paths.xml). The file
 * holds only the viewer's own Tube lists; no account, no password.
 *
 * RECEIVE: the file picker opens a copy, the codec reads it, and the
 * screen shows what it would change — per collection, counts only — and
 * merges only on the viewer's tap (Flow's consent step, in our own shape).
 * A file that is not a Tube sync copy says so plainly and merges nothing.
 * Settings, the equalizer pick and notifications are not in the file and
 * never change here — the screen says so, so nothing is silently left
 * behind. The merge rules live in [TubeSyncCodec] and the stores.
 */
@Composable
fun TubeSyncScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // What this device holds — the stores' Compose state, so the counts
    // move the moment a merge lands.
    val onDevice = TubeSyncCodec.snapshot()

    // The picked copy and what it would change; null until a file is read.
    var incoming by remember { mutableStateOf<TubeSyncBackup?>(null) }
    var plan by remember { mutableStateOf<TubeSyncPlan?>(null) }
    var applied by remember { mutableStateOf<TubeSyncPlan?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }

    fun readPicked(uri: android.net.Uri) {
        scope.launch {
            busy = true
            error = null
            incoming = null
            plan = null
            applied = null
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader().use { it?.readText() }
                }.getOrNull()
            }
            val backup = text?.let { TubeSyncCodec.decode(it) }
            if (backup == null) {
                error = "That file is not an MH Tube sync copy."
            } else {
                incoming = backup
                plan = TubeSyncCodec.plan(backup, TubeSyncCodec.snapshot())
            }
            busy = false
        }
    }

    val pickCopy = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) readPicked(uri)
    }

    fun sendCopy() {
        scope.launch {
            busy = true
            error = null
            sent = false
            val prepared = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "tube-sync").apply { mkdirs() }
                    val file = File(dir, "mh-tube-sync.json")
                    file.writeText(TubeSyncCodec.encode(TubeSyncCodec.snapshot()))
                    FileProvider.getUriForFile(
                        context,
                        context.packageName + ".updates",
                        file,
                    )
                }.getOrNull()
            }
            busy = false
            if (prepared == null) {
                error = "The copy could not be prepared. Try again."
                return@launch
            }
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, prepared)
                putExtra(
                    Intent.EXTRA_SUBJECT,
                    "MH Tube sync copy",
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(share, "Send sync copy"))
            sent = true
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg)
            .verticalScroll(rememberScrollState()),
    ) {
        // Top bar: back, then the page's name — the settings screen's shape.
        Row(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(24.dp))
            }
            Text(
                text = "Sync",
                color = MhTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        TubeSyncSection("On this device")
        TubeSyncCountRow("Channels you follow", onDevice.follows.size)
        TubeSyncCountRow("Liked Shorts", onDevice.likes.size)
        TubeSyncCountRow("Watch history", onDevice.history.size)
        TubeSyncCountRow("Playlists", onDevice.playlists.size)
        TubeSyncCountRow("Videos saved in playlists", onDevice.playlistItems.size)
        TubeSyncCountRow("Notes", onDevice.notes.size)
        TubeSyncCountRow("Watch-time sessions", onDevice.sessions.size)
        TubeSyncCountRow("Liked and disliked videos", onDevice.reactions.size)
        TubeSyncCountRow("Liked songs", onDevice.likedSongs.size)
        TubeSyncCountRow("Saved albums and playlists", onDevice.savedCollections.size)
        TubeSyncCountRow("Hidden videos", onDevice.hiddenVideos.size)
        TubeSyncCountRow("Hidden channels", onDevice.hiddenChannels.size)
        TubeSyncCountRow("Recent searches", onDevice.recentSearches.size)
        TubeSyncCountRow("Recognized songs", onDevice.recognitionHistory.size)
        Text(
            text = "Settings, the equalizer pick and notifications stay on " +
                "this device — they are not part of a sync copy.",
            color = MhTextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        TubeSyncSection("Send to another device")
        Text(
            text = "Make a copy of everything above and send it to your other " +
                "device — by message, mail, or any app that takes a file. " +
                "The copy holds only your MH Tube lists; no account, no password.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        TubeSyncButton(
            text = "Send a copy",
            enabled = !busy,
            onTap = { sendCopy() },
        )
        if (sent) {
            Text(
                text = "Copy sent — open it on the other device from this " +
                    "same screen, under Receive.",
                color = MhTextSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        TubeSyncSection("Receive from another device")
        Text(
            text = "Open a copy sent from your other device. Nothing is " +
                "changed until you tap Merge below — you see first what " +
                "would arrive.",
            color = MhTextSecondary,
            fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        TubeSyncButton(
            text = "Choose a sync copy",
            enabled = !busy,
            onTap = { pickCopy.launch(arrayOf("application/json", "text/plain")) },
        )
        if (busy) {
            CircularProgressIndicator(
                color = MhTubeAccent,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
        }
        error?.let {
            Text(
                text = it,
                color = Color(0xFFFF6B6B),
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        val shownPlan = plan
        if (incoming != null && shownPlan != null) {
            if (shownPlan.isEmpty) {
                Text(
                    text = "Nothing new — this device already has everything " +
                        "in that copy.",
                    color = MhTextSecondary,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    text = "This copy would add:",
                    color = MhTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                )
                TubeSyncPlanRows(shownPlan)
                TubeSyncButton(
                    text = "Merge into this device",
                    enabled = !busy,
                    onTap = {
                        applied = TubeSyncCodec.apply(incoming!!)
                        incoming = null
                        plan = null
                    },
                )
            }
        }
        applied?.let { done ->
            Text(
                text = "Merged.",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp),
            )
            TubeSyncPlanRows(done)
        }

        TubeLanSyncSection()
        TubePlayOnReceiverSection()
        Spacer(Modifier.height(24.dp))
    }
}

/** A section's heading, in the settings screen's dim small style. */
@Composable
internal fun TubeSyncSection(title: String) {
    Text(
        text = title,
        color = MhTextDim,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

/** One count of what this device holds. */
@Composable
private fun TubeSyncCountRow(title: String, count: Int) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, color = MhTextPrimary, fontSize = 16.sp)
        Spacer(Modifier.weight(1f))
        Text(text = "$count", color = MhTextSecondary, fontSize = 14.sp)
    }
}

/** One per-collection count of a plan — only rows that change something. */
@Composable
internal fun TubeSyncPlanRows(plan: TubeSyncPlan) {
    if (plan.follows > 0) TubeSyncCountRow("Follows", plan.follows)
    if (plan.likes > 0) TubeSyncCountRow("Liked Shorts", plan.likes)
    if (plan.history > 0) TubeSyncCountRow("History videos", plan.history)
    if (plan.playlists > 0) TubeSyncCountRow("Playlists", plan.playlists)
    if (plan.playlistItems > 0) TubeSyncCountRow("Videos in playlists", plan.playlistItems)
    if (plan.notes > 0) TubeSyncCountRow("Notes", plan.notes)
    if (plan.sessions > 0) TubeSyncCountRow("Watch-time sessions", plan.sessions)
    if (plan.reactions > 0) TubeSyncCountRow("Liked and disliked videos", plan.reactions)
    if (plan.likedSongs > 0) TubeSyncCountRow("Liked songs", plan.likedSongs)
    if (plan.savedCollections > 0) {
        TubeSyncCountRow("Saved albums and playlists", plan.savedCollections)
    }
    if (plan.hiddenVideos > 0) TubeSyncCountRow("Hidden videos", plan.hiddenVideos)
    if (plan.hiddenChannels > 0) TubeSyncCountRow("Hidden channels", plan.hiddenChannels)
    if (plan.recentSearches > 0) TubeSyncCountRow("Recent searches", plan.recentSearches)
    if (plan.recognitionHistory > 0) {
        TubeSyncCountRow("Recognized songs", plan.recognitionHistory)
    }
}

/** A full-width action button, in the Tube's blue. */
@Composable
internal fun TubeSyncButton(text: String, enabled: Boolean, onTap: () -> Unit) {
    Button(
        onClick = onTap,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = MhTubeAccent,
            contentColor = Color.White,
            disabledContainerColor = MhTubeAccent.copy(alpha = 0.4f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text = text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
