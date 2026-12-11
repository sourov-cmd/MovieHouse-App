package dev.sourovstore.moviehouse.tv

import android.app.Application
import android.content.ComponentCallbacks2
import android.util.Log
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.request.allowRgb565
import coil3.request.crossfade
import dev.sourovstore.moviehouse.account.Account
import dev.sourovstore.moviehouse.account.CodeGuard
import dev.sourovstore.moviehouse.account.PendingCode
import dev.sourovstore.moviehouse.data.AppIdentity
import dev.sourovstore.moviehouse.data.ClipTaste
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.MyList
import dev.sourovstore.moviehouse.data.ProfileStore
import dev.sourovstore.moviehouse.data.Settings

/**
 * The TV app's process. Everything shared is initialised here, once, before any screen
 * exists — the phone does the same in MainActivity, but a TV activity can be recreated by a
 * resolution or HDMI change and the shared state must not be read before it is set.
 */
class TvApp : Application(), SingletonImageLoader.Factory {

    private var loader: ImageLoader? = null

    override fun onCreate() {
        super.onCreate()
        // The crash trap, wired on TV too (2026-12-03): a TV crash must reach the
        // server exactly like a phone crash does — the owner has no TV, so a TV
        // stack in the diag store is the only eyes on a TV-only fault.
        dev.sourovstore.moviehouse.CrashTrap.install(this)
        dev.sourovstore.moviehouse.CrashTrap.flush(this)
        // Identity first: every request after this line says it comes from the TV build.
        AppIdentity.init("tv", BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        val mem = MemoryProfile.init(this)
        Log.i("MHTV", "memory " + mem.describe())
        // Profiles first (owner, 2026-12-10; TV parity 2026-12-11): which
        // profile is active decides the data scope Settings loads under.
        // Main is the default, so a TV that never switches runs as released.
        ProfileStore.init(this)
        Settings.init(this)
        MovieBoxClient.init(this)
        ClipTaste.init(this)
        Account.init(this)
        // Who is on the TV and for how long (the Admin Panel's active users; owner, 2026-10-08).
        dev.sourovstore.moviehouse.account.Presence.install(this)
        MyList.init(this)
        CodeGuard.init(this)
        PendingCode.init(this)
        Connectivity.init(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val mem = MemoryProfile.current
        return ImageLoader.Builder(context)
            .crossfade(mem.heroCrossfade)
            // API 24–25 boxes have no hardware bitmaps; there a poster in 16-bit colour is half
            // the memory and looks the same on a TV. From API 26 Coil uses hardware bitmaps,
            // whose pixels are not on the Java heap at all.
            .allowRgb565(mem.tier == MemoryProfile.Tier.LOW)
            .memoryCache { MemoryCache.Builder().maxSizeBytes(mem.imageMemoryBytes).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(mem.imageDiskBytes)
                    .build()
            }
            .build()
            .also { loader = it }
    }

    /** The system is short of memory: give the posters back before it has to kill us. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val cache = loader?.memoryCache ?: return
        @Suppress("DEPRECATION")
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> cache.clear()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(cache.maxSize / 2)
        }
        Log.i("MHTV", "trimMemory level=$level cache=${cache.size shr 20}MB")
    }

    override fun onLowMemory() {
        super.onLowMemory()
        loader?.memoryCache?.clear()
    }
}
