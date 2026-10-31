package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import dev.sourovstore.moviehouse.data.Connectivity
import dev.sourovstore.moviehouse.data.StartRate

/**
 * One bandwidth meter for the whole app (see [StartRate]).
 *
 * Both players (the page/floating one and the full screen one) used to build a fresh meter, so
 * every film forgot what the line had just measured and opened on the same fixed guess. They
 * now share this one: what one player measured, the next one starts from, and the last real
 * estimate is kept on the phone (per Wi-Fi / mobile data) for the next app start.
 */
@OptIn(UnstableApi::class)
object LineSpeed {
    private const val PREFS = "line_speed"
    private var meter: DefaultBandwidthMeter? = null
    private var initial = StartRate.DEFAULT_BPS
    private var app: Context? = null

    private fun kind() = if (Connectivity.metered) "cell" else "wifi"

    @Synchronized
    fun meter(context: Context): DefaultBandwidthMeter {
        meter?.let { return it }
        val ctx = context.applicationContext
        app = ctx
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val k = kind()
        initial = StartRate.initialEstimate(p.getLong("bps_$k", 0L), p.getLong("at_$k", 0L), System.currentTimeMillis())
        dev.sourovstore.moviehouse.data.Perf.mark("linespeed.initial $k=${initial}bps")
        return DefaultBandwidthMeter.Builder(ctx)
            .setInitialBitrateEstimate(initial)
            .build()
            .also { meter = it }
    }

    /** Keep the meter's current estimate for the next start. Cheap; safe to call often. */
    fun save() {
        val m = meter ?: return
        val ctx = app ?: return
        runCatching {
            val e = m.bitrateEstimate
            if (!StartRate.worthSaving(e, initial)) return
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("bps_" + kind(), e)
                .putLong("at_" + kind(), System.currentTimeMillis())
                .apply()
        }
    }
}
