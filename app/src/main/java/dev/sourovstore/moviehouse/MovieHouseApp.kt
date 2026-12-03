package dev.sourovstore.moviehouse

import android.app.Application
import android.content.Context
import android.os.Build
import dev.sourovstore.moviehouse.ui.player.Pip
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.crossfade

/**
 * The one image loader the whole app shares, with its caches given a ceiling.
 *
 * Coil was running on its defaults, which means the poster cache had no limit we had
 * chosen: it grows with how much of the catalogue someone browses, and the viewer only
 * ever sees the total in App info. A streaming app should not be the reason a phone runs
 * out of room, so both caches are given a ceiling.
 *
 * The ceilings came down on 2026-09-16 (memory 24 → 20 MB, disk 64 → 40 MB) because the
 * pictures themselves came down: a poster is now fetched at the width it is drawn at, so
 * one costs about 20 KB instead of about 144 KB (see MbImg). Forty megabytes therefore
 * holds roughly seven times as many posters as sixty-four did — the owner's App info
 * screenshot showed 71.48 MB of cache, and the same browsing now fits in a fraction of it.
 */
class MovieHouseApp : Application(), SingletonImageLoader.Factory {

    /**
     * THE FLOATING WINDOW'S OWN BUTTONS BELONG TO THE APP, NOT TO A PAGE
     * =========================================================================
     * MEASURED 2026-09-28 on the lab handset, release 1.2.31 (53), run p3:
     *
     *   window over the app        ⏸ pressed -> the picture froze  (moving 3/3 -> 0/3)
     *   window over the launcher   ⏸ pressed -> nothing happened   (moving 3/3 -> 3/3)
     *
     * The window's three actions (⏪10 · ⏯ · ⏩10) come back as a broadcast, and the only
     * receiver for it was registered by [MainActivity] in `onStart` and **unregistered in
     * `onStop`**. That was harmless while the window was the app itself — an activity in
     * the platform's window is never stopped. It stopped being harmless in 1.2.31, when
     * Back began handing the film to [dev.sourovstore.moviehouse.ui.player.WatchWindowActivity]:
     * the moment the viewer leaves the app the app's own task IS stopped, the receiver is
     * gone with it, and the buttons on the window fall on the floor — exactly where a
     * floating window matters most.
     *
     * The window belongs to the app, so the receiver does too: registered here once, for
     * as long as the process lives, and never unregistered.
     */
    override fun onCreate() {
        super.onCreate()
        // THE CRASH TRAP, WIRED AT LAST (2026-12-03): CrashTrap was written on
        // 2026-11-24 but install()/flush() were never called anywhere, so no
        // phone crash has ever been saved or sent — the Play-press crash of the
        // design-round test build (2026-12-02) left no trace on the server for
        // exactly this reason. Install the handler first, then send home
        // whatever a previous death left behind.
        CrashTrap.install(this)
        CrashTrap.flush(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(Pip.receiver(), Pip.filter(), Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(Pip.receiver(), Pip.filter())
            }
        }
        // Screen off under a floating window with Background play OFF: the film pauses (ScreenOffPause).
        dev.sourovstore.moviehouse.ui.player.ScreenOffPause.install(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(20L * 1024 * 1024)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(40L * 1024 * 1024)
                    .build()
            }
            .build()
}
