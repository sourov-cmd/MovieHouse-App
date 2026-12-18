package dev.sourovstore.moviehouse.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.offline.Download
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import java.io.File

/**
 * MH TUBE — DOWNLOAD LOCATION (Flow's download-location setting, own code)
 * =============================================================================
 * Flow lets the viewer pick the folder downloads are saved to — a preset, a
 * folder picked with the system picker, or a typed path — and its download
 * sheet shows that folder with the space left there and a Change button
 * that opens the setting. A picked tree is written by copying the finished
 * file into it, because the picker grants a tree, not a plain path.
 *
 * MH Tube's downloads live in the app's own Media3 cache (the same engine
 * as a MovieHouse film), so the same shape fits: no location picked means
 * the cache alone, exactly as before; a picked folder means every finished
 * Tube download is also copied into that folder as a real file (title as
 * the name), while the cache copy stays what offline play opens. Picking a
 * folder copies the downloads already finished, so Change means something
 * at once; each download is copied to a folder once, never duplicated on
 * every launch.
 */
@UnstableApi
object TubeDownloadLocation {

    private const val PREFS = "tube_download_export"
    private const val K_EXPORTED = "exported"

    /** The picked folder's tree, or blank when downloads stay in the app. */
    fun treeUri(): String = TubeSettingsStore.downloadLocationTree

    /**
     * The folder line the sheet and the setting print: the picked folder's
     * place on the phone ("Download/MH Tube"), its name when the place
     * cannot be read from the tree, or the app's own folder by name.
     */
    fun label(context: Context): String {
        val tree = treeUri()
        if (tree.isBlank()) return "App downloads folder"
        return treePath(tree)
            ?: TubeSettingsStore.downloadLocationName.ifBlank { "Chosen folder" }
    }

    /** Space left where the file goes, for the sheet's folder line. */
    fun freeBytes(context: Context): Long {
        val path = treePath(treeUri())?.let {
            File(Environment.getExternalStorageDirectory(), it)
        }
        val dir = path?.takeIf { it.exists() } ?: context.filesDir
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            stat.availableBlocksLong * stat.blockSizeLong
        }.getOrDefault(0L)
    }

    /**
     * The viewer picked a folder with the system picker: keep the grant
     * across restarts, remember it, and copy the downloads already
     * finished into it. Returns false when the grant could not be kept —
     * the caller leaves the old location standing rather than promising
     * a folder the app cannot write to tomorrow.
     */
    fun onPicked(context: Context, uri: Uri): Boolean {
        val kept = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }.isSuccess
        if (!kept) return false
        val name = runCatching {
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null, null, null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull().orEmpty()
        TubeSettingsStore.setDownloadLocation(uri.toString(), name)
        exportAllFinished(context)
        return true
    }

    /** Back to the app's own folder; copies already made stay where they are. */
    fun clear() {
        TubeSettingsStore.setDownloadLocation("", "")
    }

    /** Copies every finished Tube download the picked folder does not hold yet. */
    fun exportAllFinished(context: Context) {
        if (treeUri().isBlank()) return
        Thread {
            runCatching {
                TubeDownloads.all(context)
                    .filter { it.state == Download.STATE_COMPLETED }
                    .forEach { export(context, it) }
            }
        }.start()
    }

    /**
     * One download just finished: copy it into the picked folder, if any.
     * Called from the engine's own completion listener, so it starts its
     * own thread and never holds the engine up.
     */
    fun exportFinished(context: Context, download: Download) {
        if (treeUri().isBlank()) return
        if (TubeDownloadRules.videoIdOf(download.request.id) == null) return
        // An adaptive pair is two cache files; copying the picture alone
        // into the folder would hand the viewer a silent file. It stays
        // in the app until a remux joins the pair into one file.
        if (TubeDownloadRules.isCompanion(download.request.id)) return
        val videoId = TubeDownloadRules.videoIdOf(download.request.id)!!
        if (TubeDownloads.companionFor(context, videoId) != null) return
        Thread { runCatching { export(context, download) } }.start()
    }

    private fun export(context: Context, download: Download) {
        val tree = treeUri()
        if (tree.isBlank()) return
        if (TubeDownloadRules.isCompanion(download.request.id)) return
        val vid = TubeDownloadRules.videoIdOf(download.request.id)
        if (vid != null && TubeDownloads.companionFor(context, vid) != null) return
        val mark = "${download.request.id}@${tree.hashCode()}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val done = prefs.getStringSet(K_EXPORTED, emptySet()).orEmpty()
        if (mark in done) return

        val meta = DownloadMeta.fromBytes(download.request.data)
        val mime = download.request.mimeType?.substringBefore(";")?.trim()
            ?.ifBlank { null } ?: "video/mp4"
        val extension = when {
            mime.contains("webm") -> "webm"
            mime.startsWith("audio") -> "m4a"
            else -> "mp4"
        }
        val baseName = (meta?.title ?: "MH Tube video")
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .trim()
            .ifBlank { "MH Tube video" }
            .take(120)

        val treeUri = Uri.parse(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri),
        )
        val created = DocumentsContract.createDocument(
            context.contentResolver, parent, mime, "$baseName.$extension",
        ) ?: return
        try {
            val source = Downloads.readFactory(offlineOnly = true).createDataSource()
            val spec = DataSpec.Builder()
                .setUri(download.request.uri)
                .setKey(download.request.customCacheKey ?: download.request.id)
                .build()
            source.open(spec)
            try {
                context.contentResolver.openOutputStream(created)?.use { out ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = source.read(buffer, 0, buffer.size)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                    }
                } ?: error("no output stream")
            } finally {
                runCatching { source.close() }
            }
        } catch (e: Exception) {
            // A half-copied file is worse than none: take it back out and
            // leave the mark unset, so a later pick or finish retries.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
            throw e
        }
        prefs.edit().putStringSet(K_EXPORTED, done + mark).apply()
    }

    /**
     * The place on the phone behind a picked tree ("Download/MH Tube" from
     * `primary:Download/MH Tube`), or null when the tree names somewhere
     * that is not a plain storage folder.
     */
    private fun treePath(tree: String): String? {
        if (tree.isBlank()) return null
        val docId = runCatching {
            DocumentsContract.getTreeDocumentId(Uri.parse(tree))
        }.getOrNull() ?: return null
        val relative = docId.substringAfter(":", "").trim('/')
        if (!docId.startsWith("primary:")) {
            return relative.ifBlank { null }
        }
        return relative.ifBlank { "Internal storage" }
    }
}
