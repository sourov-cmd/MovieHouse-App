package dev.sourovstore.moviehouse.download

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Tapping the download notification opens the download shelf.
 * =============================================================================
 * The owner's complaint, word for word (2026-09-10): *"ডাউনলোড হওয়ার সময় যে উপরে ফোনের
 * নোটিফিকেশনের ওই যায়গায় দেখায় সেখানে ক্লিক করলে সরাসরি Download এর অপশনে নিয়ে যায় না কেনো?"*
 *
 * He is right, and the reason was plain: the notification's [android.app.PendingIntent] was a
 * bare `Intent(this, MainActivity::class.java)` with nothing in it, so Android simply brought
 * the app back to whatever screen it had been left on. Every other platform takes you to the
 * download that the notification is about.
 *
 * The intent now carries one thing — "open the shelf" — and MainActivity reads it both when it
 * is started cold and when it is already running (`onNewIntent`, which is why the activity is
 * `singleTop`: without that, a second copy of the app would be started instead).
 *
 * The decision itself is [wantsShelf], a pure function with no Android in it, so it is tested
 * for real (`DownloadNavTest`) rather than trusted.
 */
object DownloadNav {

    /** The action the notification's intent carries. */
    const val ACTION_OPEN_SHELF = "dev.sourovstore.moviehouse.action.OPEN_DOWNLOADS"

    /** The extra, for the case where an action is not what survives. */
    const val EXTRA_OPEN = "mh_open"
    const val OPEN_DOWNLOADS = "downloads"

    /**
     * True when this intent means "show me my downloads". Either signal is enough: some
     * launchers and some OEM notification shades hand the activity the action without the
     * extras, and a task resumed from Recents can arrive with the extras and no action.
     */
    fun wantsShelf(action: String?, extra: String?): Boolean =
        action == ACTION_OPEN_SHELF || extra == OPEN_DOWNLOADS

    /**
     * Set the moment such an intent arrives; the UI consumes it once and puts it back to
     * false, so returning to the app later does not drag the viewer to the shelf again.
     */
    var openShelf by mutableStateOf(false)
}
