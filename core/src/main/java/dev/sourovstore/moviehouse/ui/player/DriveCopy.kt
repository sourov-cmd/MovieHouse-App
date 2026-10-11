package dev.sourovstore.moviehouse.ui.player

import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.LibCopy
import dev.sourovstore.moviehouse.data.Perf
import dev.sourovstore.moviehouse.data.PlaySource
import kotlinx.coroutines.delay

/**
 * A DRIVE FILM BECOMES SEEKABLE WITHOUT THE VIEWER DOING ANYTHING (owner, 2026-10-11)
 * ====================================================================================
 * *“এখন প্লার্টফর্মের ভিডিওগুলো টেনে টেনে মানে কাটা-কাটি করে দেখা যায় না কেনো?”* — and, offered three ways
 * out, he chose the one where the app switches to the copy by itself.
 *
 * A Library file that lives on Google Drive is played as Drive's own stream, which ignores Range: it plays
 * from the start to the end and cannot be seeked (a seek would read the film again from byte 0). The moment
 * it is played the gateway asks the file host to copy it onto its own bucket; that copy is an ordinary
 * ranged file, ready in about 10-25 minutes (measured 2026-10-11) and kept 24 hours.
 *
 * So while a Drive stream plays, the app asks the gateway (`/v1/lib/copy/<fid>`) now and then whether the
 * copy is ready, and when it is, the player moves to it at the same second — same file, same picture, now
 * seekable. Until then a seek is refused with a line saying why, instead of throwing the viewer back to 0:00.
 */
object DriveCopy {
    private val DRIVE_ID = Regex("^lib:cf:([A-Za-z0-9_-]{4,64}):d$")

    /** The line a refused seek shows. */
    const val HINT = "Skipping works in a few minutes — the film switches to a skippable copy by itself"

    /** The host's file id behind a Drive stream the gateway handed out, or null for anything else. */
    fun fidOf(s: PlaySource?): String? =
        if (s != null && isUnranged(s.reason)) DRIVE_ID.find(s.id)?.groupValues?.get(1) else null

    /**
     * The waits between two questions, in ms: soon at first (the copy may have been asked for when the title
     * page opened), then further apart, for 45 minutes in all — about 25 questions for a whole film, and the
     * gateway answers repeated questions about one file from its cache.
     */
    fun schedule(): List<Long> {
        val out = mutableListOf(30_000L, 60_000L, 60_000L, 90_000L, 90_000L)
        while (out.sum() + 120_000L <= 45 * 60_000L) out += 120_000L
        return out
    }

    /** The Drive source, now pointing at its ranged copy. Everything the menus show stays the same. */
    fun swapped(drive: PlaySource, copy: LibCopy): PlaySource {
        val fid = fidOf(drive) ?: return drive
        return drive.copy(
            id = "lib:cf:$fid:c",
            provider = drive.provider.removeSuffix(" · Drive"),
            url = copy.url,
            type = copy.type.ifBlank { drive.type },
            mime = copy.mime ?: drive.mime,
            bytes = if (copy.bytes > 0) copy.bytes else drive.bytes,
            headers = copy.headers.ifEmpty { drive.headers },
            mirrors = emptyList(),
            reason = "media",
            ok = true,
            depth = "media",
        )
    }

    /** [list] with the Drive source replaced by its copy (matched by address). */
    fun replaced(list: List<PlaySource>, drive: PlaySource, copy: PlaySource): List<PlaySource> =
        list.map { if (it.url == drive.url) copy else it }

    /**
     * Waits for [drive]'s copy. [active] false stops for good (another source, another title, the screen
     * closed); [hold] true skips a question but keeps waiting (the other screen is asking meanwhile).
     * Null when there is nothing to wait for or 45 minutes went by.
     */
    suspend fun await(
        drive: PlaySource,
        active: () -> Boolean = { true },
        hold: () -> Boolean = { false },
        waits: List<Long> = schedule(),
        ask: suspend (String) -> LibCopy? = { fid -> runCatching { Api.libCopy(fid) }.getOrNull() },
    ): PlaySource? {
        val fid = fidOf(drive) ?: return null
        for (wait in waits) {
            delay(wait)
            if (!active()) return null
            if (hold()) continue
            val r = ask(fid) ?: continue
            Perf.mark("drive.copy fid=$fid ready=${r.ready}")
            if (r.ready && r.url.isNotBlank()) return swapped(drive, r)
        }
        return null
    }
}
