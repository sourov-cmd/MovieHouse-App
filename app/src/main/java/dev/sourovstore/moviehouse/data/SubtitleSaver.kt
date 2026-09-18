package dev.sourovstore.moviehouse.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Saving a caption onto the phone, where a file manager and any other video player can
 * find it.
 *
 * The reference app offers this from inside its subtitle panel and we did not, which the
 * owner reported on 2026-09-18 (“Moviebox এ Subtitle Download করা যায় কিন্তু আমাদের যায় না”).
 * Everything needed was already here — the caption is fetched and repaired by
 * [SubtitleCache] before it is ever shown to the player — so this only writes that same
 * text out to public storage under a name that says what it is.
 *
 * Written as SubRip (.srt), not WebVTT: .srt is what every phone player, every TV box and
 * every desktop player opens without being asked twice, and it is what the caption sites
 * themselves publish. The conversion is the reverse of the one [SubtitleCache.toVtt] does.
 */
object SubtitleSaver {

    /** Where the last save landed, as a human-readable location for the note in the UI. */
    const val FOLDER = "Download/MovieHouse"

    /**
     * A file name that says what the caption belongs to.
     *
     * `Lenin [Hindi]` + Bengali -> `Lenin [Hindi].Bengali.srt`; a series carries its
     * season and episode (`Money Heist.S01E04.Bengali.srt`). Characters that no file
     * system likes are replaced, never dropped silently, so two captions of the same film
     * in different languages can never collapse onto one name.
     */
    fun subtitleFileName(
        title: String,
        season: Int?,
        episode: Int?,
        language: String,
        label: String = "",
    ): String {
        val base = safe(title).ifBlank { "Subtitle" }
        val ep = if (season != null && episode != null && episode > 0)
            ".S" + pad(season) + "E" + pad(episode) else ""
        // The resolvers are not consistent about case: one episode came back with both
        // `Arabic` and `arabic` on 2026-09-18. A saved file is named the same way whichever
        // spelling it arrived in.
        val lang = pretty(safe(language)).ifBlank { "Unknown" }
        // The release name tells two English captions of the same film apart. Only a short
        // tail of it is used: these names run to sixty characters and more.
        val tail = safe(label).take(24).trim('.', ' ', '-', '_')
        val mark = if (tail.isBlank() || tail.equals(lang, true)) "" else ".$tail"
        return base + ep + "." + lang + mark + ".srt"
    }

    private fun pad(n: Int) = if (n < 10) "0$n" else n.toString()

    /** `english` and `ENGLISH` both become `English`. */
    private fun pretty(s: String): String =
        s.split(" ").filter { it.isNotBlank() }
            .joinToString(" ") { w -> w.lowercase().replaceFirstChar { c -> c.uppercase() } }

    private fun safe(s: String): String {
        val cleaned = s.trim().map { c ->
            when {
                c in "\\/:*?\"<>|\n\r\t" -> ' '
                c.code < 0x20 -> ' '
                else -> c
            }
        }.joinToString("")
        return cleaned.replace(Regex(" {2,}"), " ").trim().take(80)
    }

    /**
     * WebVTT back to SubRip.
     *
     * Cue times become `00:00:01,000`, the header and any `NOTE`/`STYLE` block go, cues are
     * numbered from one, and the inline tags VTT allows (`<c.yellow>`, `<i>` is kept
     * because .srt understands it) are stripped where .srt would show them as text.
     */
    fun vttToSrt(vtt: String): String {
        val text = vtt.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val out = StringBuilder()
        var index = 0
        var i = 0
        val lines = text.split("\n")
        while (i < lines.size) {
            val line = lines[i]
            if (!line.contains("-->")) { i += 1; continue }
            // A cue's own name sits on the line before its timing; .srt has no room for it.
            val timing = line.substringBefore("//").trim()
            val from = timing.substringBefore("-->").trim().substringBefore(" ")
            val to = timing.substringAfter("-->").trim().substringBefore(" ")
            if (from.isBlank() || to.isBlank()) { i += 1; continue }
            val body = StringBuilder()
            i += 1
            while (i < lines.size && lines[i].isNotBlank() && !lines[i].contains("-->")) {
                body.append(cueText(lines[i])).append("\n")
                i += 1
            }
            if (body.isBlank()) continue
            index += 1
            out.append(index).append("\n")
                .append(srtTime(from)).append(" --> ").append(srtTime(to)).append("\n")
                .append(body.toString().trimEnd()).append("\n\n")
        }
        return out.toString().trimEnd() + "\n"
    }

    /** `00:01.000` and `1:02:03.500` both become `hh:mm:ss,mmm`. */
    internal fun srtTime(t: String): String {
        val cleaned = t.trim().replace(',', '.')
        val parts = cleaned.split(":")
        val secs = parts.lastOrNull()?.substringBefore(".") ?: "00"
        val millis = parts.lastOrNull()?.substringAfter(".", "000")?.take(3)?.padEnd(3, '0') ?: "000"
        val mins = if (parts.size >= 2) parts[parts.size - 2] else "00"
        val hours = if (parts.size >= 3) parts[parts.size - 3] else "0"
        return two(hours) + ":" + two(mins) + ":" + two(secs) + "," + millis
    }

    private fun two(s: String): String {
        val n = s.filter { it.isDigit() }.toIntOrNull() ?: 0
        return if (n < 10) "0$n" else n.toString()
    }

    private val VTT_TAGS = Regex("</?(c|v|lang|ruby|rt)[^>]*>", RegexOption.IGNORE_CASE)

    private fun cueText(line: String) = line.replace(VTT_TAGS, "")

    /**
     * Fetch [sub] if it is not already on disk and write it to the phone's Downloads
     * folder. Returns the name it was saved under, or null when the caption itself could
     * not be had — a save is never reported that did not happen.
     */
    suspend fun saveToDownloads(
        context: Context,
        sub: SubtitleTrack,
        title: String,
        season: Int?,
        episode: Int?,
    ): String? = withContext(Dispatchers.IO) {
        val uri = SubtitleCache.ensure(context, sub) ?: return@withContext null
        val vtt = runCatching { File(uri.path ?: return@withContext null).readText() }.getOrNull()
            ?: return@withContext null
        val srt = vttToSrt(vtt)
        if (srt.length < 40) return@withContext null
        val name = subtitleFileName(title, season, episode, sub.language, sub.label)

        // Android 10 and up: MediaStore owns Downloads, and writing there needs no
        // permission at all. Below that the public folder is a plain path — and if that
        // write is refused (no legacy storage permission), the app's own external folder is
        // used, which is still reachable from a file manager.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/x-subrip")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MovieHouse")
            }
            val resolver = context.contentResolver
            val target = runCatching {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return@withContext null
            val ok = runCatching {
                resolver.openOutputStream(target)?.use { it.write(srt.toByteArray()) } != null
            }.getOrDefault(false)
            if (!ok) { runCatching { resolver.delete(target, null, null) }; return@withContext null }
            return@withContext name
        }

        val legacy = runCatching {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "MovieHouse",
            )
            dir.mkdirs()
            File(dir, name).writeText(srt)
            name
        }.getOrNull()
        if (legacy != null) return@withContext legacy
        runCatching {
            val dir = File(context.getExternalFilesDir(null), "Subtitles").apply { mkdirs() }
            File(dir, name).writeText(srt)
            name
        }.getOrNull()
    }
}
