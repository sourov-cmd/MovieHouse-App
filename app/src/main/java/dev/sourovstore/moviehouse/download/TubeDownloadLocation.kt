package dev.sourovstore.moviehouse.download

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.content.Intent
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.container.MdtaMetadataEntry
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.MediaFormatUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.offline.Download
import androidx.media3.muxer.BufferInfo
import androidx.media3.muxer.Mp4Muxer
import androidx.media3.muxer.SeekableMuxerOutput
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.sourovstore.moviehouse.data.TubeDownloadRules
import dev.sourovstore.moviehouse.data.TubeSettingsStore
import java.util.concurrent.TimeUnit
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.net.URL
import java.nio.ByteBuffer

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
 * the name), while the cache copy stays what offline play opens. An
 * adaptive pair is joined into one MP4 first (Flow remuxes its
 * downloads into one file the same way: H.264/HEVC/VP9/AV1 picture
 * with AAC sound, samples interleaved by time, a failed join leaves
 * no file behind) — copying the picture alone would hand the viewer
 * a silent file. Picking a
 * folder copies the downloads already finished, so Change means something
 * at once; each download is copied to a folder once, never duplicated on
 * every launch.
 */
@UnstableApi
object TubeDownloadLocation {

    private const val PREFS = "tube_download_export"
    private const val K_EXPORTED = "exported"
    private const val K_EXPORTED_URIS = "exported_uris"
    private const val K_RETAG_RESULT = "retag_result"

    private val _retagProgress = mutableStateOf<Pair<Int, Int>?>(null)

    private val _mergingIds = mutableStateOf<Set<String>>(emptySet())

    /** Downloads whose picture and sound are being joined right now. */
    val mergingIds: Set<String> get() = _mergingIds.value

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
        val videoId = TubeDownloadRules.videoIdOf(download.request.id) ?: return
        // Whichever half of an adaptive pair finishes last starts the
        // export; export() itself waits until both halves stand.
        val main = if (TubeDownloadRules.isCompanion(download.request.id)) {
            TubeDownloads.forVideo(context, videoId)
                .firstOrNull { !TubeDownloadRules.isCompanion(it.request.id) }
                ?: return
        } else {
            download
        }
        Thread { runCatching { export(context, main) } }.start()
    }

    private fun export(context: Context, download: Download) {
        val tree = treeUri()
        if (tree.isBlank()) return
        if (TubeDownloadRules.isCompanion(download.request.id)) return
        if (download.state != Download.STATE_COMPLETED) return
        val vid = TubeDownloadRules.videoIdOf(download.request.id)
        val companion = vid?.let { TubeDownloads.companionFor(context, it) }
        // An adaptive pair exports only when both halves are in; the
        // half that finishes last calls exportFinished again.
        if (companion != null && companion.state != Download.STATE_COMPLETED) return
        val mark = "${download.request.id}@${tree.hashCode()}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val done = prefs.getStringSet(K_EXPORTED, emptySet()).orEmpty()
        if (mark in done) return

        val meta = DownloadMeta.fromBytes(download.request.data)
        // A joined pair is always one MP4, whatever the halves were.
        val mime = if (companion != null) {
            "video/mp4"
        } else {
            download.request.mimeType?.substringBefore(";")?.trim()
                ?.ifBlank { null } ?: "video/mp4"
        }
        val extension = when {
            companion != null -> "mp4"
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
            if (companion == null && extension == "webm") {
                context.contentResolver.openOutputStream(created)?.use { out ->
                    copyCacheTo(context, download) { buffer, read ->
                        out.write(buffer, 0, read)
                    }
                } ?: error("no output stream")
            } else if (companion == null) {
                val work = File(
                    context.cacheDir,
                    "tube-tag/" + download.request.id.hashCode().toUInt().toString(16),
                ).apply { mkdirs() }
                try {
                    val plain = File(work, "plain.$extension")
                    val tagged = File(work, "tagged.$extension")
                    FileOutputStream(plain).use { out ->
                        copyCacheTo(context, download) { buffer, read ->
                            out.write(buffer, 0, read)
                        }
                    }
                    val handOver = if (tagFile(plain, tagged, meta, vid, mime)) {
                        tagged
                    } else {
                        plain
                    }
                    context.contentResolver.openOutputStream(created)?.use { out ->
                        handOver.inputStream().use { it.copyTo(out) }
                    } ?: error("no output stream")
                } finally {
                    work.deleteRecursively()
                }
            } else {
                // Join the pair in the cache dir first, prove the joined
                // file holds picture and sound, only then hand it over.
                val work = File(
                    context.cacheDir,
                    "tube-remux/" + download.request.id.hashCode().toUInt().toString(16),
                ).apply { mkdirs() }
                try {
                    val picture = File(work, "picture.part")
                    val sound = File(work, "sound.part")
                    val joined = File(work, "joined.mp4")
                    FileOutputStream(picture).use { out ->
                        copyCacheTo(context, download) { buffer, read ->
                            out.write(buffer, 0, read)
                        }
                    }
                    FileOutputStream(sound).use { out ->
                        copyCacheTo(context, companion) { buffer, read ->
                            out.write(buffer, 0, read)
                        }
                    }
                    _mergingIds.value =
                        _mergingIds.value + download.request.id
                    try {
                        remuxPair(picture, sound, joined, meta, vid)
                    } finally {
                        _mergingIds.value =
                            _mergingIds.value - download.request.id
                    }
                    val tagged = File(work, "tagged.mp4")
                    val handOver = if (tagFile(joined, tagged, meta, vid, mime)) {
                        tagged
                    } else {
                        joined
                    }
                    context.contentResolver.openOutputStream(created)?.use { out ->
                        handOver.inputStream().use { it.copyTo(out) }
                    } ?: error("no output stream")
                } finally {
                    work.deleteRecursively()
                }
            }
        } catch (e: Exception) {
            // A half-copied file is worse than none: take it back out and
            // leave the mark unset, so a later pick or finish retries.
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
            throw e
        }
        val uris = prefs.getStringSet(K_EXPORTED_URIS, emptySet()).orEmpty()
        prefs.edit()
            .putStringSet(K_EXPORTED, done + mark)
            .putStringSet(K_EXPORTED_URIS, uris + "$mark\n$created")
            .apply()
    }

    /** Streams one finished download out of the cache, chunk by chunk. */
    private fun copyCacheTo(
        context: Context,
        download: Download,
        write: (ByteArray, Int) -> Unit,
    ) {
        val source = Downloads.readFactory(offlineOnly = true).createDataSource()
        val spec = DataSpec.Builder()
            .setUri(download.request.uri)
            .setKey(download.request.customCacheKey ?: download.request.id)
            .build()
        source.open(spec)
        try {
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = source.read(buffer, 0, buffer.size)
                if (read == -1) break
                write(buffer, read)
            }
        } finally {
            runCatching { source.close() }
        }
    }

    /**
     * Joins an adaptive picture and its companion sound into one MP4,
     * samples interleaved by time. Only the codecs MP4 honestly holds
     * are taken — H.264, HEVC, VP9 or AV1 picture with AAC sound, the
     * same line Flow's remuxer draws; an Opus companion from an older
     * download refuses here and the pair stays in the app rather than
     * landing in the folder as a broken file. Throws on any failure,
     * and the joined file must prove it holds both tracks before the
     * caller copies it out.
     */
    private fun remuxPair(
        picture: File,
        sound: File,
        joined: File,
        meta: DownloadMeta?,
        videoId: String?,
    ) {
        class Half(val file: File, val video: Boolean) {
            val extractor = MediaExtractor()
            var track = C.INDEX_UNSET
            var done = false
            lateinit var format: MediaFormat
        }
        val halves = listOf(Half(picture, true), Half(sound, false))
        try {
            for (half in halves) {
                check(half.file.isFile && half.file.length() > 0) { "missing half" }
                half.extractor.setDataSource(half.file.absolutePath)
                val prefix = if (half.video) "video/" else "audio/"
                val index = (0 until half.extractor.trackCount).firstOrNull {
                    half.extractor.getTrackFormat(it)
                        .getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
                } ?: error("no $prefix track")
                half.format = half.extractor.getTrackFormat(index)
                val mime = half.format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (half.video) {
                    check(
                        mime in setOf(
                            MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265,
                            MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_AV1,
                        ),
                    ) { "picture codec $mime cannot go into MP4" }
                } else {
                    check(mime == MimeTypes.AUDIO_AAC) {
                        "sound codec $mime is not AAC"
                    }
                }
                half.extractor.selectTrack(index)
                half.extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }
            var samples = 0L
            FileOutputStream(joined).use { stream ->
                val muxer = Mp4Muxer.Builder(SeekableMuxerOutput.of(stream))
                    .setAttemptStreamableOutputEnabled(true)
                    .build()
                var closed = false
                try {
                    for (half in halves) {
                        half.track = muxer.addTrack(
                            MediaFormatUtil.createFormatFromMediaFormat(half.format),
                        )
                    }
                    // The file says what it is, in our own namespace:
                    // title, channel, video id and poster url ride in
                    // mdta entries, as Flow's remuxer writes its tags.
                    val tags = listOfNotNull(
                        meta?.title?.takeIf { it.isNotBlank() }
                            ?.let { "title" to it },
                        meta?.tubeChannel?.takeIf { it.isNotBlank() }
                            ?.let { "channelName" to it },
                        (meta?.tubeVideoId?.takeIf { it.isNotBlank() }
                            ?: videoId)?.let { "videoId" to it },
                        meta?.poster?.takeIf { it.isNotBlank() }
                            ?.let { "thumbnailUrl" to it },
                    )
                    for ((field, value) in tags) {
                        muxer.addMetadataEntry(
                            MdtaMetadataEntry(
                                "dev.sourovstore.moviehouse.$field",
                                value.toByteArray(Charsets.UTF_8),
                                MdtaMetadataEntry.TYPE_INDICATOR_STRING,
                            ),
                        )
                    }
                    var buffer = ByteBuffer.allocateDirect(1 shl 20)
                    while (true) {
                        var next: Half? = null
                        var timeUs = Long.MAX_VALUE
                        for (half in halves) {
                            if (half.done) continue
                            val sampleTime = half.extractor.sampleTime
                            if (sampleTime < 0) {
                                half.done = true
                            } else if (next == null || sampleTime < timeUs) {
                                next = half
                                timeUs = sampleTime
                            }
                        }
                        val half = next ?: break
                        val needed = if (
                            android.os.Build.VERSION.SDK_INT >=
                            android.os.Build.VERSION_CODES.P
                        ) {
                            half.extractor.sampleSize
                        } else {
                            8L shl 20
                        }
                        if (needed > buffer.capacity()) {
                            buffer = ByteBuffer.allocateDirect(
                                (needed + needed / 4).toInt(),
                            )
                        }
                        buffer.clear()
                        val size = half.extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            half.done = true
                            continue
                        }
                        buffer.position(0).limit(size)
                        val flags = if (
                            half.extractor.sampleFlags and
                            MediaExtractor.SAMPLE_FLAG_SYNC != 0
                        ) {
                            C.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        muxer.writeSampleData(
                            half.track, buffer, BufferInfo(timeUs, size, flags),
                        )
                        samples++
                        half.extractor.advance()
                    }
                    check(samples > 0) { "no samples joined" }
                    muxer.close()
                    closed = true
                } finally {
                    if (!closed) runCatching { muxer.close() }
                }
            }
            // Prove the joined file really holds picture and sound
            // before it is handed to the viewer's folder.
            check(joined.isFile && joined.length() > 0) { "joined file empty" }
            val probe = MediaExtractor()
            try {
                probe.setDataSource(joined.absolutePath)
                val mimes = (0 until probe.trackCount).map {
                    probe.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                }
                check(mimes.any { it.startsWith("video/") }) { "joined has no picture" }
                check(mimes.any { it.startsWith("audio/") }) { "joined has no sound" }
            } finally {
                probe.release()
            }
        } finally {
            halves.forEach { runCatching { it.extractor.release() } }
        }
    }

    /**
     * Embeds title, channel, our own fields and the cover into an MP4/M4A
     * export (Flow embeds the same kinds of atoms; ours carry our
     * namespace). False keeps the plain file: tagging never loses a
     * download.
     */
    private fun tagFile(
        plain: File,
        tagged: File,
        meta: DownloadMeta?,
        videoId: String?,
        mime: String,
    ): Boolean {
        val custom = listOfNotNull(
            meta?.title?.takeIf { it.isNotBlank() }?.let { "title" to it },
            meta?.tubeChannel?.takeIf { it.isNotBlank() }
                ?.let { "channelName" to it },
            (meta?.tubeVideoId?.takeIf { it.isNotBlank() } ?: videoId)
                ?.let { "videoId" to it },
            meta?.poster?.takeIf { it.isNotBlank() }
                ?.let { "thumbnailUrl" to it },
            meta?.tubeCollectionId?.takeIf { it.isNotBlank() }
                ?.let { "playlistId" to it },
            meta?.tubeChannelId?.takeIf { it.isNotBlank() }
                ?.let { "channelId" to it },
            meta?.tubeDescription?.takeIf { it.isNotBlank() }
                ?.let { "description" to it },
            (meta?.tubeVideoId?.takeIf { it.isNotBlank() } ?: videoId)
                ?.let {
                    "sourceUrl" to
                        "https://www.youtube.com/watch?v=" + it
                },
            meta?.tubeViewCount?.takeIf { it > 0 }
                ?.let { "viewCount" to it.toString() },
            meta?.tubeChapters?.takeIf { it.isNotBlank() }
                ?.let { "chapters" to it },
        ).toMap()
        return TubeMp4Tags.tag(
            plain,
            tagged,
            TubeMp4Tags.Fields(
                title = meta?.title?.takeIf { it.isNotBlank() },
                artist = meta?.tubeChannel?.takeIf { it.isNotBlank() },
                album = meta?.tubeAlbum?.takeIf { it.isNotBlank() },
                lyrics = meta?.tubeLyrics?.takeIf { it.isNotBlank() },
                custom = custom,
                cover = coverJpeg(meta?.poster, music = mime.startsWith("audio")),
                description = meta?.tubeDescription
                    ?.takeIf { it.isNotBlank() },
                sourceUrl = (meta?.tubeVideoId
                    ?.takeIf { it.isNotBlank() } ?: videoId)?.let {
                    "https://www.youtube.com/watch?v=" + it
                },
            ),
        )
    }

    /**
     * The cover JPEG: a centre-cropped square up to 1200 for music, the
     * thumbnail's own shape up to a 1280 long edge for video, quality 90
     * then 75 until it fits the atom's size line — Flow's measures.
     */
    private fun coverJpeg(url: String?, music: Boolean): ByteArray? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            val bytes = URL(url).openStream().use { it.readBytes() }
            val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return null
            val shaped = if (music) {
                val side = minOf(source.width, source.height, 1200)
                ThumbnailUtils.extractThumbnail(source, side, side)
            } else {
                val longest = maxOf(source.width, source.height)
                if (longest <= 1280) {
                    source
                } else {
                    val scale = 1280f / longest
                    Bitmap.createScaledBitmap(
                        source,
                        (source.width * scale).toInt().coerceAtLeast(1),
                        (source.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                }
            }
            listOf(90, 75).firstNotNullOfOrNull { quality ->
                val out = ByteArrayOutputStream()
                shaped.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray().takeIf { it.size <= TubeMp4Tags.MAX_COVER_BYTES }
            }
        }.getOrNull()
    }

    /**
     * Tags for older downloads (Flow's one pass, own code): exports made
     * before tag embedding carry no title, channel or cover in the file.
     * Once per install a background pass walks the finished downloads,
     * finds each exported MP4/M4A in the picked folder — by the document
     * recorded at export, or by its exact file name when the export
     * predates that record and the name matches one file only — tags a
     * copy beside the cache, proves the copy still plays, and only then
     * writes it back over the document, so an interrupted pass never
     * leaves a broken file. A download whose channel is not known yet is
     * left for a later attempt; the last attempt tags it with what the
     * row has. WebM exports are skipped, as Flow skips every format its
     * tag writer does not own.
     */
    fun scheduleRetagOnce(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(K_RETAG_RESULT)) return
        val work = OneTimeWorkRequestBuilder<TubeRetagWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .setRequiresStorageNotLow(true)
                    .build(),
            )
            .setInitialDelay(1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "mh_tube_download_retag", ExistingWorkPolicy.KEEP, work,
        )
    }

    /** The Settings line: waiting, adding tags n of m, or the result. */
    fun retagStatusLabel(context: Context): String {
        _retagProgress.value?.let { (done, total) ->
            if (total > 0) return "Adding tags, $done of $total"
        }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(K_RETAG_RESULT, null)
            ?.split(",")?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 2 }
        return if (saved != null) {
            "${saved[0]} tagged, ${saved[1]} skipped"
        } else {
            "Waiting to start"
        }
    }

    /** One pass; true when finished for good, false to retry later. */
    fun runRetagPass(context: Context, acceptPartial: Boolean): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.contains(K_RETAG_RESULT)) return true
        val tree = treeUri()
        var tagged = 0
        var skipped = 0
        var deferred = 0
        if (tree.isNotBlank()) {
            val candidates = TubeDownloads.all(context).filter { download ->
                if (download.state != Download.STATE_COMPLETED) return@filter false
                if (TubeDownloadRules.isCompanion(download.request.id)) {
                    return@filter false
                }
                val vid = TubeDownloadRules.videoIdOf(download.request.id)
                val companion = vid?.let {
                    TubeDownloads.companionFor(context, it)
                }
                if (companion != null &&
                    companion.state != Download.STATE_COMPLETED
                ) {
                    return@filter false
                }
                val mime = download.request.mimeType
                    ?.substringBefore(";")?.trim().orEmpty()
                companion != null || !mime.contains("webm")
            }
            candidates.forEachIndexed { index, download ->
                _retagProgress.value = index to candidates.size
                when (retagOne(context, tree, download, acceptPartial)) {
                    RetagOutcome.TAGGED -> tagged++
                    RetagOutcome.SKIPPED -> skipped++
                    RetagOutcome.DEFERRED -> deferred++
                    RetagOutcome.ALREADY -> Unit
                }
                _retagProgress.value = (index + 1) to candidates.size
            }
        }
        _retagProgress.value = null
        if (deferred > 0 && !acceptPartial) return false
        prefs.edit().putString(K_RETAG_RESULT, "$tagged,$skipped").apply()
        return true
    }

    private enum class RetagOutcome { TAGGED, SKIPPED, DEFERRED, ALREADY }

    private fun retagOne(
        context: Context,
        tree: String,
        download: Download,
        acceptPartial: Boolean,
    ): RetagOutcome {
        val meta = DownloadMeta.fromBytes(download.request.data)
        val vid = TubeDownloadRules.videoIdOf(download.request.id)
        val companion = vid?.let { TubeDownloads.companionFor(context, it) }
        val mime = if (companion != null) {
            "video/mp4"
        } else {
            download.request.mimeType?.substringBefore(";")?.trim()
                ?.ifBlank { null } ?: "video/mp4"
        }
        val extension = when {
            companion != null -> "mp4"
            mime.startsWith("audio") -> "m4a"
            else -> "mp4"
        }
        val uri = exportedUri(context, tree, download)
            ?: namedDocument(context, tree, meta, extension)
            ?: return RetagOutcome.SKIPPED
        val work = File(
            context.cacheDir,
            "tube-retag/" + download.request.id.hashCode().toUInt()
                .toString(16),
        ).apply { mkdirs() }
        try {
            val plain = File(work, "plain.$extension")
            val size = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    plain.outputStream().use { input.copyTo(it) }
                } ?: return RetagOutcome.SKIPPED
                plain.length()
            }.getOrElse { return RetagOutcome.SKIPPED }
            if (size <= 0L) return RetagOutcome.SKIPPED
            if (TubeMp4Tags.hasOurTags(plain)) return RetagOutcome.ALREADY
            val music = mime.startsWith("audio")
            if (!music && meta?.tubeChannel.isNullOrBlank() &&
                !acceptPartial
            ) {
                return RetagOutcome.DEFERRED
            }
            if (work.usableSpace < size * 2) return RetagOutcome.SKIPPED
            val taggedFile = File(work, "tagged.$extension")
            if (!tagFile(plain, taggedFile, meta, vid, mime)) {
                return RetagOutcome.SKIPPED
            }
            if (!playable(taggedFile, expectVideo = !music, meta)) {
                return RetagOutcome.SKIPPED
            }
            val written = runCatching {
                context.contentResolver.openOutputStream(uri, "wt")
                    ?.use { out ->
                        taggedFile.inputStream().use { it.copyTo(out) }
                    } ?: error("no output stream")
            }.isSuccess
            return if (written) RetagOutcome.TAGGED else RetagOutcome.SKIPPED
        } finally {
            work.deleteRecursively()
        }
    }

    /** The document recorded when this download was exported, if any. */
    private fun exportedUri(
        context: Context,
        tree: String,
        download: Download,
    ): Uri? {
        val mark = "${download.request.id}@${tree.hashCode()}"
        val entry = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(K_EXPORTED_URIS, emptySet()).orEmpty()
            .firstOrNull { it.startsWith("$mark\n") } ?: return null
        return runCatching {
            Uri.parse(entry.substringAfter("\n"))
        }.getOrNull()
    }

    /**
     * An export from before documents were recorded, found by the exact
     * name the export gave it; an ambiguous name is left alone rather
     * than tagging the wrong file.
     */
    private fun namedDocument(
        context: Context,
        tree: String,
        meta: DownloadMeta?,
        extension: String,
    ): Uri? {
        val baseName = (meta?.title ?: "MH Tube video")
            .replace(Regex("[\\\\/:*?\"<>|]"), " ")
            .trim()
            .ifBlank { "MH Tube video" }
            .take(120)
        val wanted = "$baseName.$extension"
        val treeUri = Uri.parse(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            treeUri, DocumentsContract.getTreeDocumentId(treeUri),
        )
        val matches = mutableListOf<Uri>()
        runCatching {
            context.contentResolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null, null, null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == wanted) {
                        matches += DocumentsContract
                            .buildDocumentUriUsingTree(
                                treeUri, cursor.getString(0),
                            )
                    }
                }
            }
        }
        return matches.singleOrNull()
    }

    /** The tagged copy still opens, holds its tracks and its length. */
    private fun playable(
        file: File,
        expectVideo: Boolean,
        meta: DownloadMeta?,
    ): Boolean {
        val probe = MediaExtractor()
        return try {
            probe.setDataSource(file.absolutePath)
            val formats = (0 until probe.trackCount).map {
                probe.getTrackFormat(it)
            }
            val mimes = formats.map {
                it.getString(MediaFormat.KEY_MIME).orEmpty()
            }
            if (expectVideo && mimes.none { it.startsWith("video/") }) {
                return false
            }
            if (mimes.none { it.startsWith("audio/") }) return false
            val expectedSec = meta?.durationSec ?: 0
            if (expectedSec > 0) {
                val durationUs = formats.mapNotNull {
                    if (it.containsKey(MediaFormat.KEY_DURATION)) {
                        it.getLong(MediaFormat.KEY_DURATION)
                    } else {
                        null
                    }
                }.maxOrNull() ?: return false
                val toleranceUs = maxOf(5_000_000L, expectedSec * 100_000L)
                if (kotlin.math.abs(durationUs - expectedSec * 1_000_000L) >
                    toleranceUs
                ) {
                    return false
                }
            }
            true
        } catch (e: Exception) {
            false
        } finally {
            runCatching { probe.release() }
        }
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

/**
 * Runs the older-downloads tag pass once per install, in the
 * background, on any network and never while the battery or storage
 * is low; downloads left for a later try are retried, and the last
 * attempt tags them with what their rows hold.
 */
@UnstableApi
class TubeRetagWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TubeSettingsStore.init(applicationContext)
        val lastAttempt = runAttemptCount >= MAX_ATTEMPTS - 1
        return if (TubeDownloadLocation.runRetagPass(
                applicationContext, acceptPartial = lastAttempt,
            )
        ) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        private const val MAX_ATTEMPTS = 4
    }
}
