package dev.sourovstore.moviehouse.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * MH TUBE — PLAYLISTS FILE (Flow's kind, own code)
 * =============================================================================
 * Flow saves every playlist of the viewer's own, Watch later, liked
 * videos, liked music and Saved Shorts into one ZIP, one JSON file
 * per list inside it. Each file says format "flow-playlist", version
 * 1, when it was exported, the list's name (and, for Flow's own
 * lists, a kind — watch_later / liked / liked_music / saved_shorts —
 * so an import adds to that list instead of making a new one), and
 * every video with the metadata a list row needs, in the list's own
 * order. Only well-formed YouTube ids travel; a device file's id
 * names nothing on another phone.
 *
 * This reads and writes that same shape, so a file saved here opens
 * in Flow and a file saved in Flow opens here. A single playlist
 * JSON (not zipped) reads too, as Flow reads it. A file of another
 * kind, or written by a newer format version, is refused (null) so
 * the caller can say so plainly. Inside a ZIP, entries that are not
 * playlist files are skipped, as Flow skips them.
 */
object TubePlaylistFile {

    data class Video(
        val videoId: String,
        val title: String,
        val channelName: String,
        val thumbnailUrl: String?,
        val addedAt: Long?,
    )

    data class Entry(
        val name: String,
        /** watch_later / liked / liked_music / saved_shorts, or null. */
        val kind: String?,
        val isMusic: Boolean,
        val videos: List<Video>,
    )

    private const val FORMAT = "flow-playlist"
    private const val VERSION = 1
    private const val MAX_FILE_NAME_LENGTH = 80
    private val videoIdPattern = Regex("^[A-Za-z0-9_-]{11}$")
    private val unsafeFileNameChars = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val zipSignature = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    /** The whole library as one ZIP, one JSON file per list, in order. */
    fun encodeArchive(entries: List<Entry>, exportedAt: Long): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            val taken = HashSet<String>()
            for (entry in entries) {
                zip.putNextEntry(
                    ZipEntry(uniqueName(fileName(entry.name), taken)),
                )
                zip.write(
                    encode(entry, exportedAt).toByteArray(Charsets.UTF_8),
                )
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** One list as its playlist JSON, defaults left out like Flow's. */
    fun encode(entry: Entry, exportedAt: Long): String {
        val root = buildJsonObject {
            put("format", FORMAT)
            put("version", VERSION)
            put("exportedAt", exportedAt)
            put(
                "playlist",
                buildJsonObject {
                    put("name", entry.name)
                    if (entry.isMusic) put("isMusic", true)
                    entry.kind?.let { put("kind", it) }
                },
            )
            put(
                "videos",
                buildJsonArray {
                    for (video in entry.videos) {
                        if (!videoIdPattern.matches(video.videoId)) continue
                        add(
                            buildJsonObject {
                                put("id", video.videoId)
                                if (video.title.isNotEmpty()) {
                                    put("title", video.title)
                                }
                                if (video.channelName.isNotEmpty()) {
                                    put("channelName", video.channelName)
                                }
                                video.thumbnailUrl
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.let { put("thumbnailUrl", it) }
                                if (entry.isMusic) put("isMusic", true)
                                video.addedAt?.let { put("addedAt", it) }
                            },
                        )
                    }
                },
            )
        }
        return Json { prettyPrint = true }.encodeToString(
            JsonObject.serializer(),
            root,
        )
    }

    /**
     * Every playlist file in [bytes]: each JSON entry of a ZIP in
     * order, or the whole file when it is not a ZIP. Null when
     * nothing in it is a playlist file this version can read.
     */
    fun decode(bytes: ByteArray): List<Entry>? {
        if (bytes.size < zipSignature.size ||
            !bytes.copyOfRange(0, zipSignature.size)
                .contentEquals(zipSignature)
        ) {
            val entry = decodeText(bytes.toString(Charsets.UTF_8))
                ?: return null
            return listOf(entry)
        }
        val out = mutableListOf<Entry>()
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                var item = zip.nextEntry
                while (item != null) {
                    if (!item.isDirectory &&
                        item.name.endsWith(".json", ignoreCase = true)
                    ) {
                        val text = zip.readBytes()
                            .toString(Charsets.UTF_8)
                        decodeText(text)?.let { out += it }
                    }
                    zip.closeEntry()
                    item = zip.nextEntry
                }
            }
        }.getOrElse { return null }
        return out.takeIf { it.isNotEmpty() }
    }

    private fun decodeText(text: String): Entry? {
        val root = runCatching {
            Json.parseToJsonElement(text) as? JsonObject
        }.getOrNull() ?: return null
        if (field(root, "format") != FORMAT) return null
        val version = (root["version"] as? JsonPrimitive)
            ?.contentOrNull?.toIntOrNull() ?: return null
        if (version > VERSION) return null
        val header = root["playlist"] as? JsonObject ?: return null
        val kind = field(header, "kind").takeIf {
            it in setOf(
                "watch_later",
                "liked",
                "liked_music",
                "saved_shorts",
            )
        }
        val rows = root["videos"] as? JsonArray ?: return null
        val seen = mutableSetOf<String>()
        val videos = mutableListOf<Video>()
        for (row in rows) {
            val video = row as? JsonObject ?: continue
            val id = field(video, "id").trim()
            if (!videoIdPattern.matches(id) || !seen.add(id)) continue
            videos += Video(
                videoId = id,
                title = field(video, "title"),
                channelName = field(video, "channelName"),
                thumbnailUrl = field(video, "thumbnailUrl")
                    .takeIf { it.isNotBlank() }
                    ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                addedAt = (video["addedAt"] as? JsonPrimitive)
                    ?.contentOrNull?.toLongOrNull(),
            )
        }
        return Entry(
            name = field(header, "name"),
            kind = kind,
            isMusic = (header["isMusic"] as? JsonPrimitive)
                ?.contentOrNull == "true",
            videos = videos,
        )
    }

    /** A name for the saved file that every file system accepts. */
    fun fileName(playlistName: String): String {
        val base = playlistName
            .replace(unsafeFileNameChars, "_")
            .trim()
            .take(MAX_FILE_NAME_LENGTH)
            .trim()
        return "${base.ifEmpty { FORMAT }}.json"
    }

    private fun uniqueName(name: String, taken: MutableSet<String>): String {
        val stem = name.removeSuffix(".json")
        var candidate = name
        var copy = 2
        // Case-insensitive: unpacked on a phone or Windows, "Mix"
        // and "mix" would overwrite each other.
        while (!taken.add(candidate.lowercase())) {
            candidate = "$stem (${copy++}).json"
        }
        return candidate
    }

    private fun field(obj: JsonObject, key: String): String =
        (obj[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
}
