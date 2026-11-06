package dev.sourovstore.moviehouse.download

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.SubtitleCache
import dev.sourovstore.moviehouse.data.SubtitleTrack
import dev.sourovstore.moviehouse.ui.player.langBase
import dev.sourovstore.moviehouse.ui.player.subtitleTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * SUBTITLES THAT ARE SAVED WITH THE VIDEO (owner, 2026-09-29)
 * =============================================================================
 * *"[reference app] এ যে Subtitle Download করার অপশন দেয় … সেগুলো মনে হয় না যে আমাদের এখানে আছে"*.
 * The reference app's Download sheet lets the viewer tick caption languages, and those
 * captions play later with no network. Ours saved the picture only, so a downloaded film
 * had no subtitles at all once the phone was offline.
 *
 * Now the sheet lists the languages the origin publishes for that exact file, the ticked
 * ones are fetched right after the download is queued (the same gateway-first path the
 * player uses, placeholder rejected, converted to WebVTT), and they are kept in the app's
 * files folder under the download's own id — not the cache, which Android may empty.
 * `index.json` beside them names each file. Removing the download removes its captions.
 */
@UnstableApi
object OfflineSubs {

    data class Saved(val language: String, val label: String, val file: File)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One folder per download id; the id is made file-safe, never shortened into a clash. */
    fun dir(context: Context, id: String): File =
        File(File(context.filesDir, "offline_subs"), id.replace(Regex("[^A-Za-z0-9._-]"), "_"))

    /**
     * Which saved caption an offline playback opens with, as an index into the saved
     * list (or -1 for none). The download's own ticked languages win, in tick order -
     * an explicit choice made for THIS title outranks the app-wide subtitle default,
     * including that default being "Off". With no ticked language (a download from an
     * older build, or a sheet with no caption picker) the app default decides, exactly
     * as it did before the choice was recorded.
     */
    fun openingIndex(
        chosenSubLangs: List<String>,
        savedLanguages: List<String>,
        settingsLanguage: String,
    ): Int {
        if (savedLanguages.isEmpty()) return -1
        for (lang in chosenSubLangs) {
            val i = savedLanguages.indexOfFirst { langBase(it) == langBase(lang) }
            if (i >= 0) return i
        }
        if (settingsLanguage == "Off") return -1
        return savedLanguages.indexOfFirst { langBase(it) == langBase(settingsLanguage) }
    }

    /** The captions saved for this download, in the order they were ticked. */
    fun saved(context: Context, id: String): List<Saved> = runCatching {
        val d = dir(context, id)
        val arr = JSONArray(File(d, "index.json").readText())
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val f = File(d, o.optString("file"))
            if (!f.exists() || f.length() < 50) null
            else Saved(o.optString("language"), o.optString("label"), f)
        }
    }.getOrDefault(emptyList())

    /** As the player's caption list: the tracks, and where each one is on disk. */
    fun tracks(context: Context, id: String?): List<Pair<SubtitleTrack, Uri>> {
        if (id.isNullOrBlank()) return emptyList()
        return saved(context, id).map { s ->
            SubtitleTrack(language = s.language, label = s.label.ifBlank { "Saved with the download" }) to
                Uri.fromFile(s.file)
        }
    }

    /**
     * The download's own media item with its saved captions attached, tagged exactly as the
     * full screen tags them ([subtitleTag]) so choosing one there is plain track selection —
     * also when the full screen adopts the player the small screen started.
     */
    fun attach(context: Context, id: String, item: MediaItem): MediaItem {
        val list = tracks(context, id)
        if (list.isEmpty()) return item
        return item.buildUpon().setSubtitleConfigurations(
            list.mapIndexed { i, (t, uri) ->
                MediaItem.SubtitleConfiguration.Builder(uri)
                    .setMimeType(MimeTypes.TEXT_VTT)
                    .setLanguage(subtitleTag(i, t.language))
                    .build()
            }
        ).build()
    }

    /**
     * Reads the download from the cache (never the network) and a saved caption from its
     * file. The cache factory alone cannot open a file:// address.
     */
    fun readFactory(context: Context): DataSource.Factory =
        DefaultDataSource.Factory(context, Downloads.readFactory(offlineOnly = true))

    /** The languages on offer, one row per language, in the origin's order. */
    fun languagesOf(list: List<SubtitleTrack>): List<SubtitleTrack> =
        list.filter { it.language.isNotBlank() }.distinctBy { langBase(it.language) }

    /**
     * Fetches the ticked languages for one queued download, in the background, so the sheet
     * can close at once. For each language the first caption that really downloads is kept
     * (the first entry of a language is sometimes broken; the next one is not).
     */
    fun fetchLater(
        context: Context, id: String, subjectId: String, resourceId: String,
        se: Int, ep: Int, languages: Set<String>,
    ) {
        if (languages.isEmpty()) return
        val app = context.applicationContext
        scope.launch {
            repeat(3) { attempt ->
                if (attempt > 0) delay(20_000L * attempt)
                val list = MovieBoxClient.captionsForFile(subjectId, resourceId, se, ep)
                if (list.isEmpty()) return@repeat
                if (save(app, id, list, languages) > 0) return@launch
            }
        }
    }

    /** Writes the captions and the index; answers how many languages were saved. */
    internal suspend fun save(context: Context, id: String, list: List<SubtitleTrack>, languages: Set<String>): Int {
        val d = dir(context, id).apply { mkdirs() }
        val index = JSONArray()
        for (lang in languages) {
            val want = langBase(lang)
            for (t in list.filter { langBase(it.language) == want }.take(4)) {
                val uri = runCatching { SubtitleCache.ensure(context, t) }.getOrNull() ?: continue
                val src = File(uri.path ?: continue)
                val name = "$want.vtt"
                runCatching { src.copyTo(File(d, name), overwrite = true) }.getOrNull() ?: continue
                index.put(JSONObject().put("language", t.language).put("label", t.label).put("file", name))
                break
            }
        }
        if (index.length() > 0) File(d, "index.json").writeText(index.toString())
        return index.length()
    }

    fun remove(context: Context, id: String) {
        runCatching { dir(context, id).deleteRecursively() }
    }
}
