package dev.sourovstore.moviehouse.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * MH Tube's automatic backup (Flow's Automatic tab, own code): on the
 * chosen rhythm the app-data file is written into the folder the
 * viewer picked, each backup replacing the previous one there. The
 * schedule and folder are this phone's own, so they stand outside
 * the backup file itself. WorkManager carries the rhythm: battery
 * not low, exponential backoff on failure, a changed schedule
 * replaces the old one, and app start only keeps what stands.
 */
object TubeAutoBackup {

    enum class Schedule(val days: Long, val label: String) {
        NONE(0, "None"),
        DAILY(1, "Daily"),
        WEEKLY(7, "Weekly"),
        MONTHLY(30, "Monthly"),
    }

    private const val PREFS = "mh_tube_backup"
    private const val WORK_NAME = "mh_tube_auto_backup"
    private const val FILE_NAME = "mh_tube_backup.json"
    private const val CHANNEL = "mh_tube_auto_backups"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun schedule(context: Context): Schedule =
        Schedule.entries.firstOrNull {
            it.name == prefs(context).getString("schedule", Schedule.NONE.name)
        } ?: Schedule.NONE

    fun folderTree(context: Context): String =
        prefs(context).getString("folder_tree", "").orEmpty()

    fun folderName(context: Context): String =
        prefs(context).getString("folder_name", "").orEmpty()

    fun lastBackup(context: Context): Long =
        prefs(context).getLong("last_backup", 0L)

    /** The folder's own name, read from its tree id. */
    fun displayName(tree: Uri): String {
        val id = runCatching { DocumentsContract.getTreeDocumentId(tree) }
            .getOrNull().orEmpty()
        val path = id.substringAfter(':', id)
        return path.substringAfterLast('/').ifBlank { "Selected folder" }
    }

    fun onFolderPicked(context: Context, tree: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        prefs(context).edit()
            .putString("folder_tree", tree.toString())
            .putString("folder_name", displayName(tree))
            .apply()
    }

    fun setSchedule(context: Context, schedule: Schedule) {
        if (schedule == schedule(context)) return
        prefs(context).edit().putString("schedule", schedule.name).apply()
        applySchedule(context, replace = true)
    }

    /** App start: keep the standing rhythm, never restart its clock. */
    fun ensureScheduled(context: Context) {
        if (schedule(context) != Schedule.NONE) {
            applySchedule(context, replace = false)
        }
    }

    private fun applySchedule(context: Context, replace: Boolean) {
        val manager = WorkManager.getInstance(context.applicationContext)
        val schedule = schedule(context)
        if (schedule == Schedule.NONE) {
            manager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<TubeAutoBackupWorker>(
            schedule.days, TimeUnit.DAYS,
        )
            .setConstraints(
                Constraints.Builder().setRequiresBatteryNotLow(true).build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        manager.enqueueUniquePeriodicWork(
            WORK_NAME,
            if (replace) {
                ExistingPeriodicWorkPolicy.REPLACE
            } else {
                ExistingPeriodicWorkPolicy.KEEP
            },
            request,
        )
    }

    /**
     * Writes the app-data file into the picked folder now, replacing
     * the previous one. False when no folder stands or the write
     * fails; the last-backup time moves only on a real write.
     */
    fun backUpNow(context: Context): Boolean {
        val treeText = folderTree(context)
        if (treeText.isBlank()) return false
        val tree = Uri.parse(treeText)
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree),
        )
        // The previous backup goes first, so the folder holds one.
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree),
        )
        runCatching {
            resolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                ),
                null, null, null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.getString(1) == FILE_NAME) {
                        val old = DocumentsContract.buildDocumentUriUsingTree(
                            tree, cursor.getString(0),
                        )
                        DocumentsContract.deleteDocument(resolver, old)
                    }
                }
            }
        }
        val created = runCatching {
            DocumentsContract.createDocument(
                resolver, parent, "application/json", FILE_NAME,
            )
        }.getOrNull() ?: return false
        val now = System.currentTimeMillis()
        val written = runCatching {
            resolver.openOutputStream(created)?.use { out ->
                out.write(
                    TubeBackup.encode(TubeBackup.snapshot(context), now)
                        .toByteArray(Charsets.UTF_8),
                )
            } ?: error("no stream")
        }.isSuccess
        if (!written) {
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            return false
        }
        prefs(context).edit().putLong("last_backup", now).apply()
        return true
    }

    internal fun notifyDone(context: Context) {
        val manager =
            context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL, "Automated Backups",
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val note = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle("MH Tube backup saved")
            .setContentText("Your automatic backup is up to date.")
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(7101, note) }
    }
}

/** The rhythm's worker: write the file, say so quietly, retry on failure. */
class TubeAutoBackupWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (TubeAutoBackup.folderTree(applicationContext).isBlank()) {
            return Result.success()
        }
        return if (TubeAutoBackup.backUpNow(applicationContext)) {
            TubeAutoBackup.notifyDone(applicationContext)
            Result.success()
        } else {
            Result.retry()
        }
    }
}
