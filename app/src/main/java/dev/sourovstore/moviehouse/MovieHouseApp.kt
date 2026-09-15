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
 * out of room, so memory is held to 24 MB and the disk cache to 64 MB. Posters are small and re-fetching one costs a few kilobytes, while a full cache
 * costs the viewer storage they cannot see us using.
 */
class MovieHouseApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        // Before any UI exists: the first frame of home reads the recipe's last-known
        // copy from disk, and the download service resolves sources with no activity.
        dev.sourovstore.moviehouse.data.MovieBoxClient.init(applicationContext)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizeBytes(24L * 1024 * 1024)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .build()
}
