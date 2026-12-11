package dev.sourovstore.moviehouse.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Scheduler
import dev.sourovstore.moviehouse.MainActivity
import dev.sourovstore.moviehouse.R

/**
 * The service that keeps a download moving when the viewer leaves the app.
 * =============================================================================
 * Android will not let an app transfer gigabytes from a screen that is no longer there, so
 * a download without a foreground service is a download that stops the moment the viewer
 * presses home. The notification is the price of that, and it is also the honest place to
 * show progress: one line, the real percentage, straight from the engine.
 *
 * [PlatformScheduler] is what makes "Wi-Fi only" mean something after the app is closed: the
 * system wakes the service when the conditions the viewer asked for are met again, instead
 * of the transfer waiting for the next time somebody opens MovieHouse.
 */
@UnstableApi
class MhDownloadService : DownloadService(
    FOREGROUND_ID,
    DownloadService.DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    CHANNEL_ID,
    R.string.downloads_channel_name,
    0,
) {

    /*
     * A REFUSED FOREGROUND START MUST NOT CRASH THE SERVICE (crash backlog,
     * 2026-12-11). Media3's onStartCommand calls startForeground itself; when
     * Android refuses that — the service woken by the scheduler or a restart
     * while the app is in the background, the dataSync restrictions on
     * Android 14+ — the refusal is an IllegalStateException
     * (ForegroundServiceStartNotAllowedException) thrown inside the service,
     * where no caller can catch it, and the whole app dies with it. Catching
     * it here and stopping leaves every download queued in the manager's own
     * index: nothing is lost, and the next foreground open starts the service
     * where Android allows it (Downloads.resumeAll).
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int =
        try {
            super.onStartCommand(intent, flags, startId)
        } catch (e: IllegalStateException) {
            stopSelf(startId)
            START_NOT_STICKY
        }

    override fun getDownloadManager(): DownloadManager {
        Downloads.init(this)
        ensureChannel(this)
        return Downloads.manager
    }

    override fun getScheduler(): Scheduler? =
        runCatching { PlatformScheduler(this, JOB_ID) }.getOrNull()

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification {
        ensureChannel(this)
        val active = downloads.filter { it.state == Download.STATE_DOWNLOADING }
        val percent = active.mapNotNull { d ->
            d.percentDownloaded.takeIf { it >= 0f && !it.isNaN() }
        }.let { if (it.isEmpty()) null else it.average().toInt() }

        val text = when {
            notMetRequirements != 0 && ready(downloads) ->
                "Waiting for Wi-Fi"
            active.isEmpty() && downloads.any { it.state == Download.STATE_QUEUED } ->
                "Queued"
            active.isEmpty() -> "Finishing up"
            active.size == 1 -> nameOf(active.first())
            else -> "${active.size} downloads"
        }

        // Tapping this goes to the shelf, which is where the download the viewer is being
        // told about actually lives. `singleTop` + CLEAR_TOP means the app is not started a
        // second time: the running one is brought forward and given this intent.
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .setAction(DownloadNav.ACTION_OPEN_SHELF)
                .putExtra(DownloadNav.EXTRA_OPEN, DownloadNav.OPEN_DOWNLOADS)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (percent != null) "Downloading · $percent%" else "MovieHouse downloads")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .apply { if (percent != null) setProgress(100, percent, false) }
            .build()
    }

    private fun ready(downloads: List<Download>): Boolean =
        downloads.any { it.state == Download.STATE_QUEUED || it.state == Download.STATE_DOWNLOADING }

    private fun nameOf(d: Download): String =
        DownloadMeta.fromBytes(d.request.data)?.display ?: "MovieHouse"

    companion object {
        private const val FOREGROUND_ID = 4711
        private const val JOB_ID = 4712
        const val CHANNEL_ID = "mh_downloads"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) != null) return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Progress while MovieHouse saves something for offline"
                    setShowBadge(false)
                }
            )
        }
    }
}
