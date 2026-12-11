package dev.sourovstore.moviehouse.data

import kotlinx.serialization.Serializable

/**
 * EPG GUIDE — what is on each Live TV channel now and next.
 * =====================================================================
 * The channel lists the gateway serves today carry no programme data, so
 * [TvChannel.epg] is empty for every channel and the guide says so plainly
 * instead of inventing programme names. The field is optional with an
 * empty default, so today's /v1/live/tv answer decodes unchanged; when a
 * source (or the gateway) starts sending programmes in this shape, the
 * guide lights up with no app change.
 *
 * Times are UTC epoch milliseconds, the same basis as the sports feed
 * ([LiveEvent.startUtc]); the phone renders them in the viewer's zone.
 */
@Serializable
data class TvProgramme(
    val title: String = "",
    val startUtc: Long = 0,
    val endUtc: Long = 0,
    val desc: String = "",
) {
    /** A programme only counts with a name and a real, forward time span. */
    val isValid: Boolean get() = title.isNotBlank() && startUtc > 0L && endUtc > startUtc

    fun isOnAt(now: Long): Boolean = isValid && now >= startUtc && now < endUtc

    /** How far through the programme [now] is, 0..1; 0 outside its span. */
    fun progressAt(now: Long): Float =
        if (!isOnAt(now)) 0f
        else ((now - startUtc).toFloat() / (endUtc - startUtc).toFloat()).coerceIn(0f, 1f)
}

/** One guide row: a channel with the programme on now and the one after it. */
data class EpgRow(
    val channel: TvChannel,
    val now: TvProgramme?,
    val next: TvProgramme?,
    /** 0..1 through [now]; 0 when nothing is on. */
    val progress: Float,
) {
    val hasProgrammeInfo: Boolean get() = now != null || next != null
}

object EpgGuide {

    /** The channel's valid programmes in start order; broken rows dropped. */
    fun programmesOf(channel: TvChannel): List<TvProgramme> =
        channel.epg.filter { it.isValid }.sortedBy { it.startUtc }

    /** The programme on at [now]; on an overlap the one that started last wins. */
    fun nowProgramme(channel: TvChannel, now: Long): TvProgramme? =
        programmesOf(channel).lastOrNull { it.isOnAt(now) }

    /** The first programme starting after [now] (never the one already on). */
    fun nextProgramme(channel: TvChannel, now: Long): TvProgramme? =
        programmesOf(channel).firstOrNull { it.startUtc > now }

    /** Guide rows in the channels' own order — the grid's order, unchanged. */
    fun rows(channels: List<TvChannel>, now: Long): List<EpgRow> = channels.map { ch ->
        val on = nowProgramme(ch, now)
        EpgRow(
            channel = ch,
            now = on,
            next = nextProgramme(ch, now),
            progress = on?.progressAt(now) ?: 0f,
        )
    }

    /** True only when at least one channel actually carries programme data. */
    fun hasAnyProgrammeInfo(channels: List<TvChannel>): Boolean =
        channels.any { ch -> ch.epg.any { it.isValid } }
}
