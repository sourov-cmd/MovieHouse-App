package dev.sourovstore.moviehouse.tv

import android.content.Context

/** TV-only switches (the shared ones live in :core Settings). */
object TvPrefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("mh_tv", Context.MODE_PRIVATE)

    /**
     * Tunneled playback hands audio and video to the TV's own hardware pipeline — smoother
     * 4K/HDR on boxes that implement it well, broken A/V sync on many cheap ones. Off by
     * default for that reason; a viewer with a good box can turn it on.
     */
    fun tunneling(ctx: Context): Boolean = sp(ctx).getBoolean("tunneling", false)
    fun setTunneling(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean("tunneling", on).apply() }
}
