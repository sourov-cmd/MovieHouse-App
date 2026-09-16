package dev.sourovstore.moviehouse

import android.app.Application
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
