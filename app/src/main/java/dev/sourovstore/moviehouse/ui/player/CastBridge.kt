package dev.sourovstore.moviehouse.ui.player

import android.app.Dialog
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.appcompat.view.ContextThemeWrapper
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.DialogFragment
import androidx.mediarouter.app.MediaRouteButton
import androidx.mediarouter.app.MediaRouteChooserDialog
import androidx.mediarouter.app.MediaRouteChooserDialogFragment
import androidx.mediarouter.app.MediaRouteControllerDialog
import androidx.mediarouter.app.MediaRouteControllerDialogFragment
import androidx.mediarouter.app.MediaRouteDialogFactory
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.Session
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.images.WebImage

/**
 * CAST (2026-12-02, the owner's word: "Cast অবশ্যই করবেন")
 * =========================================================
 * The sender half lives here and nowhere else. The framework's own route button picks
 * the device; when a session starts, whatever [PlaybackHost] is playing is handed to
 * the receiver at the same position and the phone's own player pauses. Nothing in the
 * playback flow changes — the bridge only READS the host's public state.
 *
 * Honest limits, measured against how the Default Media Receiver works:
 *  - The receiver fetches the URL itself and cannot send our headers, so a copy whose
 *    only protection is a header will not play there; the signed-folder copies carry
 *    their signing in the path itself.
 *  - Subtitles are local files on the phone; the receiver cannot read them, so a cast
 *    plays without subtitles in this version.
 *  - Downloads are files in the app's own cache, not network addresses — never cast.
 *  - A phone without Google Play services has no Cast at all: every entry point here
 *    is guarded, and the button simply never appears.
 */
object CastBridge {

    /** What the big screen shows as the title: set by whichever screen shows the title. */
    @Volatile var displayTitle: String = ""
    @Volatile var displayPoster: String? = null

    private var appContext: Context? = null
    private var listenerAdded = false

    /** The session object we already loaded into, so a resume never restarts the film. */
    @Volatile private var loadedInto: Session? = null

    private val listener = object : SessionManagerListener<Session> {
        override fun onSessionStarted(session: Session, sessionId: String) = loadCurrent(session)
        override fun onSessionResumed(session: Session, wasSuspended: Boolean) = loadCurrent(session)
        override fun onSessionEnded(session: Session, error: Int) {
            if (loadedInto === session) loadedInto = null
        }
        override fun onSessionStarting(session: Session) {}
        override fun onSessionStartFailed(session: Session, error: Int) {}
        override fun onSessionEnding(session: Session) {}
        override fun onSessionResuming(session: Session, sessionId: String) {}
        override fun onSessionResumeFailed(session: Session, error: Int) {}
        override fun onSessionSuspended(session: Session, reason: Int) {}
    }

    /** True when this phone can cast at all. Guarded: no Play services, no Cast. */
    fun supported(context: Context): Boolean = runCatching {
        CastContext.getSharedInstance(context.applicationContext)
        true
    }.getOrDefault(false)

    /** Register the session listener once, for the app's lifetime. Safe to call often. */
    fun attach(context: Context) {
        if (listenerAdded) return
        runCatching {
            appContext = context.applicationContext
            CastContext.getSharedInstance(context.applicationContext)
                .sessionManager.addSessionManagerListener(listener, Session::class.java)
            listenerAdded = true
        }
    }

    private fun loadCurrent(session: Session) {
        if (loadedInto === session) return
        runCatching {
            val s = PlaybackHost.chosen ?: return
            if (s.url.isBlank() || s.id.startsWith("download:")) return
            val castSession = session as? CastSession ?: return
            val client = castSession.remoteMediaClient ?: return
            val ctx = appContext ?: return
            val mime = containerLadder(s.type, s.mime).firstOrNull { !it.isNullOrBlank() }
                ?: when {
                    s.type.contains("dash", ignoreCase = true) ||
                        s.type.contains("mpd", ignoreCase = true) -> "application/dash+xml"
                    s.type.contains("mp4", ignoreCase = true) -> "video/mp4"
                    else -> "application/x-mpegURL"
                }
            val meta = MediaMetadata(
                if (PlaybackHost.target?.type == "tv") MediaMetadata.MEDIA_TYPE_TV_SHOW
                else MediaMetadata.MEDIA_TYPE_MOVIE
            )
            val title = displayTitle.ifBlank { s.label }
            if (title.isNotBlank()) meta.putString(MediaMetadata.KEY_TITLE, title)
            displayPoster?.takeIf { it.isNotBlank() }?.let {
                meta.addImage(WebImage(Uri.parse(it)))
            }
            val info = MediaInfo.Builder(s.url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(mime)
                .setMetadata(meta)
                .build()
            val player = PlaybackHost.player(ctx)
            client.load(
                MediaLoadRequestData.Builder()
                    .setMediaInfo(info)
                    .setCurrentTime(player.currentPosition)
                    .setAutoplay(true)
                    .build()
            )
            loadedInto = session
            player.pause()
        }
    }
}

/**
 * The framework's own cast button — it carries the official glyph, the connecting
 * animation and the device chooser — drawn at [size]. Renders nothing at all on a
 * phone where Cast cannot run, so callers never need their own guard.
 */
@Composable
fun CastButton(modifier: Modifier = Modifier, size: Dp = 30.dp) {
    val context = LocalContext.current
    val ok = remember(context) { CastBridge.supported(context) }
    if (!ok) return
    AndroidView(
        factory = { ctx ->
            CastBridge.attach(ctx)
            // NOTE (the Play-press crash, 2026-12-03): this button's constructor
            // reads the host theme's colorPrimary and crashes if it is missing —
            // the fix lives in themes.xml (Theme.MovieHouse now sets an opaque
            // colorPrimary), NOT in a wrapper here: mediarouter's own theme
            // helper interrogates the context BEFORE any wrapper theme applies,
            // so wrapping the context cannot cure it (proven on the owner's
            // phone — the wrapper build crashed identically).
            MediaRouteButton(ctx).apply {
                runCatching { CastButtonFactory.setUpMediaRouteButton(ctx, this) }
                // The chooser and controller dialogs are AppCompat dialogs, and
                // the host activity's theme carries no AppCompat attrs — left
                // alone they die on open (owner's phone, 2026-12-03 16:42 +06,
                // D1-verified). Hand them a themed context of their own.
                runCatching { dialogFactory = CastDialogFactory }
            }
        },
        modifier = modifier.size(size),
    )
}

/**
 * THE CAST DIALOGS' OWN THEME (owner's phone, 2026-12-03 16:42 +06, D1-verified)
 * -----------------------------------------------------------------------------
 * The FragmentActivity fix let the tap through to the chooser, and the chooser
 * itself then crashed one layer deeper: `IllegalStateException: You need to use
 * a Theme.AppCompat theme (or descendant) with this activity` inside the
 * dialog's setContentView. The button's constructor reads colorPrimary from the
 * host theme (fixed in themes.xml); the DIALOG reads a whole AppCompat theme
 * from the context it is built with — and that context is the activity, whose
 * theme is a framework Material theme with no AppCompat attrs. Wrapping the
 * BUTTON's context cannot reach the dialog (proven twice already); the factory
 * is the one place the dialog's context can be chosen. Both dialogs get the
 * treatment: the chooser (pick a device) and the controller (stop/disconnect
 * while already casting) are the same AppCompat dialog under the hood, and the
 * controller would crash identically the first time it opened.
 */
private object CastDialogFactory : MediaRouteDialogFactory() {
    override fun onCreateChooserDialogFragment(): DialogFragment = ThemedChooserFragment()
    override fun onCreateControllerDialogFragment(): DialogFragment = ThemedControllerFragment()
}

private class ThemedChooserFragment : MediaRouteChooserDialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val themed = ContextThemeWrapper(requireContext(), dev.sourovstore.moviehouse.R.style.Theme_CastDialog)
        return MediaRouteChooserDialog(themed).apply { setRouteSelector(routeSelector) }
    }
}

private class ThemedControllerFragment : MediaRouteControllerDialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val themed = ContextThemeWrapper(requireContext(), dev.sourovstore.moviehouse.R.style.Theme_CastDialog)
        return MediaRouteControllerDialog(themed).apply { setRouteSelector(routeSelector) }
    }
}
