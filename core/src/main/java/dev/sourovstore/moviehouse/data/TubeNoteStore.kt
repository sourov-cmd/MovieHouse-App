package dev.sourovstore.moviehouse.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * MH TUBE — NOTES (owner, 2026-12-10 — queue step 5, sixteenth screen)
 * =============================================================================
 * The viewer's own notes about a video or a channel — Flow's Notes feature,
 * in our own code: one note per target, the text the viewer wrote plus the
 * subject it is about (title, channel, poster, length), saved with the note
 * so the Notes screen lists it without asking YouTube again.
 *
 * A LOCAL store, in the same SharedPreferences + Compose-state style as
 * [TubeHistoryStore]: MH Tube signs into no YouTube account, so there is
 * no YouTube-side note to read or write. A note's key is its kind + target
 * ("video:<id>" / "channel:<id>"), so a video and a channel that happen to
 * share an id still hold separate notes.
 *
 * Saving blank text deletes the note — an emptied note is the viewer
 * removing it, not an empty note (Flow's rule). A save with no subject
 * keeps the one already stored, so editing the text never drops the
 * poster or the title. The list is capped at [MAX] notes — notes are a
 * working list, not an archive.
 *
 * One stored entry is nine fields joined by [SEP] (a separator no title,
 * channel name or URL carries): kind, target id, text, updated-at epoch
 * millis, title, channel name, channel id, poster URL, length in seconds.
 * The entries are the [notes] state, so the Notes screen recomposes the
 * moment a note is written, edited or deleted.
 */
enum class TubeNoteKind { VIDEO, CHANNEL }

data class TubeNoteSubject(
    val title: String,
    val channelName: String = "",
    val channelId: String = "",
    val thumbnailUrl: String = "",
    val durationSeconds: Long = 0,
)

data class TubeNote(
    val kind: TubeNoteKind,
    val targetId: String,
    val text: String,
    val updatedAt: Long,
    val subject: TubeNoteSubject? = null,
) {
    /** The key this note is stored under — kind + target, so the two kinds never collide. */
    val key: String get() = "${kind.name.lowercase()}:$targetId"
}

object TubeNoteStore {
    private lateinit var sp: SharedPreferences

    /** All notes, newest edit first, as Compose state. */
    var notes: List<TubeNote> by mutableStateOf(emptyList())
        private set

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        notes = read()
    }

    /** The note on one target, if the viewer wrote one. */
    fun noteFor(kind: TubeNoteKind, targetId: String): TubeNote? =
        notes.firstOrNull { it.kind == kind && it.targetId == targetId }

    /**
     * Writes a note; blank text deletes it instead. A save with no
     * subject keeps the one already stored. The edited note moves to the
     * front of the list — the list is newest-edit first.
     */
    fun save(kind: TubeNoteKind, targetId: String, text: String, subject: TubeNoteSubject? = null) {
        if (targetId.isBlank()) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            delete(kind, targetId)
            return
        }
        val kept = noteFor(kind, targetId)
        val note = TubeNote(
            kind = kind,
            targetId = targetId,
            text = trimmed,
            updatedAt = System.currentTimeMillis(),
            subject = subject ?: kept?.subject,
        )
        notes = (listOf(note) + notes.filterNot { it.kind == kind && it.targetId == targetId })
            .take(MAX)
        persist()
    }

    /** Deletes one note, if it exists. */
    fun delete(kind: TubeNoteKind, targetId: String) {
        if (notes.none { it.kind == kind && it.targetId == targetId }) return
        notes = notes.filterNot { it.kind == kind && it.targetId == targetId }
        persist()
    }

    /** Clears every note. */
    fun clear() {
        if (notes.isEmpty()) return
        notes = emptyList()
        persist()
    }

    /**
     * Merges another device's notes in (the Sync screen, queue step 5):
     * one note per target, the newer edit wins — a note this device never
     * had is added, a note both devices edited keeps the newer text and
     * subject. Returns how many notes changed this device — the Sync
     * screen's Done summary.
     */
    fun merge(incoming: List<TubeNote>): Int {
        val before = notes.associateBy { it.key }
        val merged = (notes + incoming.filter { it.targetId.isNotBlank() })
            .groupBy { it.key }
            .mapValues { (_, rows) -> rows.maxBy { it.updatedAt } }
            .values.sortedByDescending { it.updatedAt }.take(MAX)
        val changed = merged.count { n -> before[n.key] != n }
        if (changed == 0) return 0
        notes = merged
        persist()
        return changed
    }

    private fun read(): List<TubeNote> =
        sp.getStringSet(K_ENTRIES, emptySet()).orEmpty()
            .mapNotNull { decode(it) }
            .sortedByDescending { it.updatedAt }
            .take(MAX)

    private fun persist() {
        if (::sp.isInitialized) {
            sp.edit().putStringSet(K_ENTRIES, notes.map { encode(it) }.toSet()).apply()
        }
    }

    private fun encode(n: TubeNote): String =
        listOf(
            n.kind.name,
            n.targetId,
            n.text,
            n.updatedAt.toString(),
            n.subject?.title ?: "",
            n.subject?.channelName ?: "",
            n.subject?.channelId ?: "",
            n.subject?.thumbnailUrl ?: "",
            (n.subject?.durationSeconds ?: 0L).toString(),
        ).joinToString(SEP)

    private fun decode(raw: String): TubeNote? {
        val parts = raw.split(SEP)
        if (parts.size != 9) return null
        val kind = TubeNoteKind.entries.firstOrNull { it.name == parts[0] } ?: return null
        val at = parts[3].toLongOrNull() ?: return null
        val seconds = parts[8].toLongOrNull() ?: 0L
        val subject = if (parts[4].isBlank() && parts[5].isBlank()) null else TubeNoteSubject(
            title = parts[4],
            channelName = parts[5],
            channelId = parts[6],
            thumbnailUrl = parts[7],
            durationSeconds = seconds,
        )
        return TubeNote(
            kind = kind,
            targetId = parts[1],
            text = parts[2],
            updatedAt = at,
            subject = subject,
        )
    }

    private const val PREF = "mh_tube_notes"
    private const val K_ENTRIES = "note_entries"
    private const val MAX = 200
    /** A separator no title, channel name or URL carries, between the fields of one entry. */
    private const val SEP = "\u0001"
}
