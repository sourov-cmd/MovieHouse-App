package dev.sourovstore.moviehouse.data

import android.app.ActivityManager
import android.content.Context

/**
 * HOW MANY BYTES THE FILM BUFFER MAY HOLD ON THIS PHONE (2026-12-11)
 * -----------------------------------------------------------------------------------------
 * The post-1.2.71 crash records carry OutOfMemoryError rows from the playback thread on
 * phones whose whole heap is 128–256 MB, dying on allocations of 32–152 bytes with under
 * 1% of the heap free after GC. The film players were the one unbounded consumer: both
 * asked Media3 to prioritise TIME over size (60 s on the watch page, 240 s fullscreen)
 * with no byte ceiling at all, so on a fast line a high-bitrate copy buffered minutes of
 * video into the Java heap until nothing was left — 240 s at 20 Mbit/s is 600 MB, several
 * times those phones' entire heap. The TV app already sizes this from the box
 * (MemoryProfile: bytes win over time); the phone never got the same ceiling.
 *
 * The ceiling is a quarter of the heap the system grants this app (`memoryClass`), held
 * between 24 MB and 96 MB: a 128 MB phone buffers at most 32 MB of film (about 25 s at
 * 10 Mbit/s, still far past the rebuffer threshold), a 256 MB phone 64 MB, and no phone
 * holds more than the TV's HIGH tier. The measured buffer DURATIONS are untouched — on a
 * low-bitrate copy the player still reads as far ahead in seconds as it always did; bytes
 * only stop it sooner when the copy is heavy. The back buffer shrinks on a small heap for
 * the same reason (the TV's LOW rule): -10 s stays instant, -30 s may refetch.
 */
object PlayerBufferBudget {

    /** Hard byte ceiling for one film player's buffer, from the granted heap. */
    fun targetBytes(heapMb: Int): Int {
        val quarter = (heapMb.coerceAtLeast(0) / 4) shl 20
        return quarter.coerceIn(24 shl 20, 96 shl 20)
    }

    /** How much played video stays behind the play head. Small on a small heap. */
    fun backBufferMs(heapMb: Int): Int = if (heapMb <= 128) 10_000 else 30_000

    /** This phone's granted heap in MB; a middle value if the system will not say. */
    fun heapMb(context: Context): Int = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.memoryClass
    }.getOrDefault(192).takeIf { it > 0 } ?: 192
}
