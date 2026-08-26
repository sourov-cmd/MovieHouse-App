package dev.sourovstore.moviehouse.ui.common

/**
 * Playback clock: `m:ss`, widening to `h:mm:ss` past the hour. [withHours] off keeps the
 * compact two-field form the inline player uses, where minutes simply keep counting up.
 */
fun clockTime(ms: Long, withHours: Boolean = true): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    return if (withHours && h > 0) String.format("%d:%02d:%02d", h, (t % 3600) / 60, t % 60)
    else String.format("%d:%02d", t / 60, t % 60)
}

/** Coarse runtime for lists: `1h 5m`, or `5m` under the hour. */
fun coarseDuration(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    val m = (t % 3600) / 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}
