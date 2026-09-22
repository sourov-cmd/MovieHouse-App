package dev.sourovstore.moviehouse.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media3.common.util.UnstableApi
import dev.sourovstore.moviehouse.MainActivity

/**
 * THE NOTIFICATION THE OWNER MISSED, AND THE PERMISSION NOBODY EVER ASKED FOR
 * =============================================================================
 * *"আর ভাই এখানে ডাউনলোড দিলে আগেরমতো করে নোটিফিকেশনও দেখাচ্ছে না"* (owner, 2026-09-22).
 *
 * Two separate reasons, both fixed here and in [DownloadStarter]:
 *
 * ১. Nothing was downloading at all, so there was no progress to show — that one is
 *    [DownloadStarter.progressiveFile].
 *
 * ২. `POST_NOTIFICATIONS` is declared in the manifest (line 6) and was **never requested at run
 *    time** — a search of the whole of `app/src/main` on 2026-09-22 found not one request. From
 *    Android 13 a permission that is never asked for is never granted, so even the foreground
 *    service's progress line was invisible on every modern phone. [permissionNeeded] is the rule,
 *    and the download sheet asks for it the first time the viewer takes something.
 *
 * And one thing that was missing altogether: the engine's progress notification disappears when the
 * service stops, so a finished download said nothing. Now a download that finishes posts one line
 * that opens the Downloads shelf, and one that has given up says so instead of failing silently.
 */
object DownloadNotices {

    const val CHANNEL_ID = "mh_downloads_done"
    private const val BASE_ID = 5100

    /**
     * Whether the app still has to ask for the notification permission.
     *
     * Below Android 13 the permission does not exist and asking would be a dialog that cannot
     * appear; from 13 it is asked exactly once, when the viewer starts their first download —
     * which is the moment the notification is about to be useful.
     */
    fun permissionNeeded(sdkInt: Int, alreadyGranted: Boolean): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU && !alreadyGranted

    fun granted(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** "Neagley · S1 E3 saved" — what a finished download says. Never a percentage: it is done. */
    fun finishedText(display: String): String =
        (display.ifBlank { "Your download" }) + " is saved on this phone"

    /** What a download that could not finish says, with the reason kept plain. */
    fun failedText(display: String): String =
        (display.ifBlank { "A download" }) + " stopped — open Downloads to resume it"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Downloads finished", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "When a download finishes or stops"
            }
        )
    }

    @UnstableApi
    fun finished(context: Context, id: String, display: String) =
        post(context, id, "Download complete", finishedText(display), done = true)

    @UnstableApi
    fun failed(context: Context, id: String, display: String) =
        post(context, id, "Download stopped", failedText(display), done = false)

    @UnstableApi
    private fun post(context: Context, id: String, title: String, text: String, done: Boolean) {
        if (!granted(context)) return
        ensureChannel(context)
        val open = PendingIntent.getActivity(
            context, id.hashCode(),
            Intent(context, MainActivity::class.java)
                .setAction(DownloadNav.ACTION_OPEN_SHELF)
                .putExtra(DownloadNav.EXTRA_OPEN, DownloadNav.OPEN_DOWNLOADS)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(
                if (done) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(BASE_ID + (id.hashCode() and 0xFF), n)
        }
    }
}
