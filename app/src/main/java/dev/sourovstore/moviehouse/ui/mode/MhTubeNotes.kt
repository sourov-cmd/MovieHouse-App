package dev.sourovstore.moviehouse.ui.mode

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import dev.sourovstore.moviehouse.data.TubeNote
import dev.sourovstore.moviehouse.data.TubeNoteKind
import dev.sourovstore.moviehouse.data.TubeNoteMoments
import dev.sourovstore.moviehouse.data.TubeNoteStore
import dev.sourovstore.moviehouse.ui.theme.MhBg
import dev.sourovstore.moviehouse.ui.theme.MhCard
import dev.sourovstore.moviehouse.ui.theme.MhRed
import dev.sourovstore.moviehouse.ui.theme.MhTextPrimary
import dev.sourovstore.moviehouse.ui.theme.MhTextSecondary

/**
 * MH TUBE — NOTES (owner, 2026-12-10 — queue step 5, sixteenth screen)
 * =============================================================================
 * The viewer's own notes about a video or a channel — Flow's Notes feature,
 * in our own code: one note per target ([TubeNoteStore]), the text plus the
 * subject it is about, saved with the note so the list shows without
 * asking YouTube again. Notes are written on the watch page (with the
 * current play position) and on a channel page, and read here.
 *
 * The list: search across the note text, its title and its channel; filter
 * All / Videos / Channels; sort Recent / Oldest / Title. A tap opens the
 * note: its subject (a tap opens the video or the channel), the full text,
 * and the times it mentions as tappable moments — a tap opens the watch
 * page at that position. Edit opens the editor; Delete asks twice (the
 * settings screen's second-tap pattern); Share sends title + link + text
 * through the system share sheet.
 *
 * Deliberately NOT here yet: a custom drag order (Flow sorts Custom by
 * hand-placed position; this app has no reorderable list, and hand-rolling
 * drag-and-drop is its own piece). Deleting is from the detail only — the
 * list has no swipe or long-press, so nothing is wiped by a stray touch.
 * The scroll place survives leaving the screen ([TubeNotesMemory], the Home
 * feed's shape).
 */
private enum class TubeNotesFilter { ALL, VIDEOS, CHANNELS }
private enum class TubeNotesSort { RECENT, OLDEST, TITLE }

private fun TubeNotesFilter.label(): String = when (this) {
    TubeNotesFilter.ALL -> "All"
    TubeNotesFilter.VIDEOS -> "Videos"
    TubeNotesFilter.CHANNELS -> "Channels"
}

private fun TubeNotesSort.label(): String = when (this) {
    TubeNotesSort.RECENT -> "Recent"
    TubeNotesSort.OLDEST -> "Oldest"
    TubeNotesSort.TITLE -> "Title"
}

internal object TubeNotesMemory {
    var scrollIndex: Int = 0
    var scrollOffset: Int = 0
}

@Composable
fun TubeNotesScreen(
    topInset: Dp,
    onBack: () -> Unit,
    onOpenVideo: (videoId: String, title: String, startPositionMs: Long) -> Unit = { _, _, _ -> },
    onOpenChannel: (channelId: String, name: String) -> Unit = { _, _ -> },
) {
    val notes = TubeNoteStore.notes
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(TubeNotesFilter.ALL) }
    var sort by remember { mutableStateOf(TubeNotesSort.RECENT) }
    var openKey by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<TubeNote?>(null) }
    var deleteArmed by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val openNote = notes.firstOrNull { it.key == openKey }
    // The note went away (deleted elsewhere) while its detail was open:
    // back to the list, as an effect — not a write during composition. A
    // newly opened note's Delete always starts unarmed, never carrying the
    // armed state of the note before it.
    LaunchedEffect(openKey, notes) {
        deleteArmed = false
        if (openKey != null && notes.none { it.key == openKey }) {
            openKey = null
        }
    }

    BackHandler(enabled = openNote != null) {
        openKey = null
        deleteArmed = false
    }

    if (editing != null) {
        val note = editing!!
        TubeNoteEditorDialog(
            title = note.subject?.title?.takeIf { it.isNotBlank() } ?: note.targetId,
            initialText = note.text,
            currentPositionMs = null,
            onSave = { text ->
                TubeNoteStore.save(note.kind, note.targetId, text)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MhBg),
    ) {
        // Top row: back, then the title and the count.
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (openNote != null) {
                    openKey = null
                    deleteArmed = false
                } else {
                    onBack()
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = MhTextPrimary, modifier = Modifier.size(22.dp))
            }
            Text(
                text = if (openNote != null) "Note" else "Notes",
                color = MhTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (openNote == null && notes.isNotEmpty()) {
                Text(
                    text = "${notes.size} notes",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }

        if (openNote != null) {
            TubeNoteDetail(
                note = openNote,
                deleteArmed = deleteArmed,
                onDeleteArm = { deleteArmed = true },
                onDelete = {
                    TubeNoteStore.delete(openNote.kind, openNote.targetId)
                    openKey = null
                    deleteArmed = false
                },
                onEdit = { editing = openNote },
                onShare = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, tubeNoteShareText(openNote))
                    }
                    context.startActivity(Intent.createChooser(share, "Share note"))
                },
                onOpenVideo = onOpenVideo,
                onOpenChannel = onOpenChannel,
            )
        } else {
            TubeNotesList(
                notes = visibleNotes(notes, query, filter, sort),
                query = query,
                onQueryChange = { query = it },
                filter = filter,
                onFilterChange = { filter = it },
                sort = sort,
                onSortChange = { sort = it },
                hasAnyNotes = notes.isNotEmpty(),
                onOpen = { openKey = it.key },
            )
        }
    }
}

/** The notes the page shows: the chosen kind, matching every word of [query], in [sort] order. */
private fun visibleNotes(
    notes: List<TubeNote>,
    query: String,
    filter: TubeNotesFilter,
    sort: TubeNotesSort,
): List<TubeNote> {
    val ofKind = when (filter) {
        TubeNotesFilter.ALL -> notes
        TubeNotesFilter.VIDEOS -> notes.filter { it.kind == TubeNoteKind.VIDEO }
        TubeNotesFilter.CHANNELS -> notes.filter { it.kind == TubeNoteKind.CHANNEL }
    }
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val matching = if (words.isEmpty()) {
        ofKind
    } else {
        ofKind.filter { note ->
            val hay = listOfNotNull(note.text, note.subject?.title, note.subject?.channelName)
                .joinToString(" ").lowercase()
            words.all { it in hay }
        }
    }
    return when (sort) {
        TubeNotesSort.RECENT -> matching.sortedByDescending { it.updatedAt }
        TubeNotesSort.OLDEST -> matching.sortedBy { it.updatedAt }
        TubeNotesSort.TITLE -> matching.sortedBy {
            (it.subject?.title ?: it.text).lowercase()
        }
    }
}

/** Search + filters + the list itself. */
@Composable
private fun TubeNotesList(
    notes: List<TubeNote>,
    query: String,
    onQueryChange: (String) -> Unit,
    filter: TubeNotesFilter,
    onFilterChange: (TubeNotesFilter) -> Unit,
    sort: TubeNotesSort,
    onSortChange: (TubeNotesSort) -> Unit,
    hasAnyNotes: Boolean,
    onOpen: (TubeNote) -> Unit,
) {
    // Where the list stood, so leaving the screen lands back on the same row.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = TubeNotesMemory.scrollIndex,
        initialFirstVisibleItemScrollOffset = TubeNotesMemory.scrollOffset,
    )
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        TubeNotesMemory.scrollIndex = listState.firstVisibleItemIndex
        TubeNotesMemory.scrollOffset = listState.firstVisibleItemScrollOffset
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            // The search field — the Tube search page's own shape.
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MhCard)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search notes",
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    cursorBrush = SolidColor(MhTubeAccent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (hasAnyNotes) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    TubeNotesFilter.entries.forEach { entry ->
                        TubeNotesChip(
                            label = entry.label(),
                            selected = filter == entry,
                            onPick = { onFilterChange(entry) },
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    TubeNotesSort.entries.forEach { entry ->
                        TubeNotesChip(
                            label = entry.label(),
                            selected = sort == entry,
                            onPick = { onSortChange(entry) },
                        )
                    }
                }
            }
        }
        if (notes.isEmpty()) {
            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                ) {
                    Text(
                        text = if (hasAnyNotes) "No notes match" else "No notes yet",
                        color = MhTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (hasAnyNotes) {
                            "Try different words, or another filter."
                        } else {
                            "Write one from a video or a channel page — tap Note there."
                        },
                        color = MhTextSecondary,
                        fontSize = 14.sp,
                    )
                }
            }
        } else {
            items(notes, key = { it.key }) { note ->
                TubeNoteRow(note) { onOpen(note) }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}

/** One chip in the filter / sort rows — the watch page's quality-chip shape. */
@Composable
private fun TubeNotesChip(label: String, selected: Boolean, onPick: () -> Unit) {
    Box(
        Modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MhTubeAccent else MhCard)
            .clickable { onPick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else MhTextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

/** One note in the list: its subject's poster, title, channel and first line. */
@Composable
private fun TubeNoteRow(note: TubeNote, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(if (note.kind == TubeNoteKind.CHANNEL) CircleShape else RoundedCornerShape(8.dp))
                .background(MhCard),
        ) {
            val poster = note.subject?.thumbnailUrl
            if (!poster.isNullOrBlank()) {
                AsyncImage(
                    model = poster,
                    contentDescription = note.subject?.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = note.subject?.title?.takeIf { it.isNotBlank() } ?: note.targetId,
                color = MhTextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = note.text.lineSequence().firstOrNull().orEmpty(),
                color = MhTextSecondary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = listOfNotNull(
                    if (note.kind == TubeNoteKind.CHANNEL) "Channel" else note.subject?.channelName?.takeIf { it.isNotBlank() },
                    formatEditedAt(note.updatedAt),
                ).joinToString(" • "),
                color = MhTextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One open note: its subject, the full text, its moments, and Edit / Delete / Share. */
@Composable
private fun TubeNoteDetail(
    note: TubeNote,
    deleteArmed: Boolean,
    onDeleteArm: () -> Unit,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onOpenVideo: (videoId: String, title: String, startPositionMs: Long) -> Unit,
    onOpenChannel: (channelId: String, name: String) -> Unit,
) {
    val subject = note.subject
    val durationMs = (subject?.durationSeconds ?: 0L) * 1000L
    val moments = remember(note.text, durationMs) {
        TubeNoteMoments.timeline(note.text, durationMs)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        // The subject: poster + title, a tap opens the video or the channel.
        if (subject != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (note.kind == TubeNoteKind.VIDEO) {
                            onOpenVideo(note.targetId, subject.title, 0L)
                        } else {
                            onOpenChannel(note.targetId, subject.title)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(if (note.kind == TubeNoteKind.CHANNEL) CircleShape else RoundedCornerShape(8.dp))
                        .background(MhCard),
                ) {
                    if (!subject.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = subject.thumbnailUrl,
                            contentDescription = subject.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = subject.title,
                        color = MhTextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subject.channelName.isNotBlank() && note.kind == TubeNoteKind.VIDEO) {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = subject.channelName,
                            color = MhTextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = note.text,
            color = MhTextPrimary,
            fontSize = 15.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = formatEditedAt(note.updatedAt),
            color = MhTextSecondary,
            fontSize = 12.sp,
        )

        // The times this note mentions: a tap opens the watch page there.
        // Channel notes have no video to jump into, so no moments list.
        if (note.kind == TubeNoteKind.VIDEO && moments.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text(
                text = "Moments in this note",
                color = MhTextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            moments.forEach { moment ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            onOpenVideo(note.targetId, subject?.title ?: "", moment.positionMs)
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = TubeNoteMoments.format(moment.positionMs),
                        color = MhTubeAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(72.dp),
                    )
                    Text(
                        text = moment.label.ifBlank { "Jump to this point" },
                        color = MhTextPrimary,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth()) {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = MhTubeAccent),
                modifier = Modifier.weight(1f),
            ) {
                Text("Edit", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onShare,
                colors = ButtonDefaults.buttonColors(containerColor = MhCard),
                modifier = Modifier.weight(1f),
            ) {
                Text("Share", color = MhTextPrimary, fontSize = 14.sp)
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { if (deleteArmed) onDelete() else onDeleteArm() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (deleteArmed) MhRed else MhCard,
                ),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = if (deleteArmed) "Sure?" else "Delete",
                    color = if (deleteArmed) Color.White else MhTextPrimary,
                    fontSize = 14.sp,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/**
 * The editor, shared by the watch page, the channel page and this screen's
 * own Edit button. [currentPositionMs] is the play position when the note
 * is written on the watch page — "Add current time" appends it at the end
 * of the text, on its own line, ready for its description. Null everywhere
 * else: a channel note and an edit from this screen have no position to add.
 * Saving blank text deletes the note; the line under the field says so.
 */
@Composable
fun TubeNoteEditorDialog(
    title: String,
    initialText: String,
    currentPositionMs: Long?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MhCard,
        title = { Text("Note on $title", color = MhTextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MhBg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "Write your note…",
                            color = MhTextSecondary,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        cursorBrush = SolidColor(MhTubeAccent),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (currentPositionMs != null) {
                    Button(
                        onClick = {
                            text = TubeNoteMoments.insertAtEnd(text, currentPositionMs)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MhBg),
                    ) {
                        Text(
                            text = "Add current time (${TubeNoteMoments.format(currentPositionMs)})",
                            color = MhTextPrimary,
                            fontSize = 13.sp,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = "Clear the text to delete this note.",
                    color = MhTextSecondary,
                    fontSize = 13.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text("Save", color = MhTubeAccent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MhTextSecondary)
            }
        },
    )
}

/** A note as plain text to send: its title and link, then the note itself. */
private fun tubeNoteShareText(note: TubeNote): String {
    val link = when (note.kind) {
        TubeNoteKind.VIDEO -> "https://www.youtube.com/watch?v=${note.targetId}"
        TubeNoteKind.CHANNEL -> "https://www.youtube.com/channel/${note.targetId}"
    }
    return listOfNotNull(note.subject?.title, link, note.text).joinToString("\n")
}

/** "Edited 5m ago" — relative, from the stored updated-at time. */
private fun formatEditedAt(updatedAt: Long): String {
    val minutes = (System.currentTimeMillis() - updatedAt).coerceAtLeast(0) / 60_000
    return when {
        minutes < 1 -> "Edited just now"
        minutes < 60 -> "Edited ${minutes}m ago"
        minutes < 60 * 24 -> "Edited ${minutes / 60}h ago"
        minutes < 60 * 24 * 2 -> "Edited yesterday"
        else -> "Edited ${minutes / (60 * 24)}d ago"
    }
}
