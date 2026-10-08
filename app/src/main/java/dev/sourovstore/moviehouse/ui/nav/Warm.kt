package dev.sourovstore.moviehouse.ui.nav

import dev.sourovstore.moviehouse.data.Api
import dev.sourovstore.moviehouse.data.Card
import dev.sourovstore.moviehouse.data.MovieBoxClient
import dev.sourovstore.moviehouse.data.PlayCache
import dev.sourovstore.moviehouse.data.PlayResponse
import dev.sourovstore.moviehouse.data.SourceRace
import dev.sourovstore.moviehouse.data.isMovieBox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Resolving starts on the tap itself, so the servers are being measured while the detail
 * page is still painting. Moved out of MainActivity unchanged (1.2.34) because the watch page
 * now lives in its own activity ([dev.sourovstore.moviehouse.ui.player.WatchActivity]) and
 * both of them open titles.
 */
internal fun warm(scope: CoroutineScope, c: Card) {
    val sn = if (c.type == "tv") 1 else null
    // A card from the extra catalogue has no TMDB id, so /v1/play has nothing to look up
    // and its servers can only be resolved on the handset.
    if (c.isMovieBox) {
        val ep = if (c.type == "tv") 1 else null
        if (PlayCache.get(c.type, c.id, sn, ep) != null) return
        scope.launch {
            val mb = runCatching {
                MovieBoxClient.resolve(
                    c.type, c.title, c.year, sn, ep, startIndex = 1,
                    knownSubjectId = c.mbId, knownDetailPath = c.mbPath,
                )
            }.getOrNull().orEmpty()
            if (mb.isNotEmpty()) {
                val raced = runCatching { SourceRace.order(mb, want = SourceRace.wantedEdition(c.title)) }.getOrNull() ?: mb
                PlayCache.put(c.type, c.id, sn, ep, PlayResponse(sources = raced))
            }
        }
        return
    }
    val ep = if (c.type == "tv") 1 else null
    if (PlayCache.get(c.type, c.id, sn, ep) != null) return
    // A MovieHouse Library title: the gateway's files plus its embeds opened here, on this
    // network (see LibEmbed) — a list with unopened embeds in it must never reach the cache.
    if (dev.sourovstore.moviehouse.data.Lib.isLib(c.id)) {
        scope.launch {
            val answer = runCatching { Api.play(c.type, c.id, sn, ep) }.getOrNull() ?: return@launch
            if (answer.sources.isEmpty()) return@launch
            val all = dev.sourovstore.moviehouse.data.LibEmbed.resolveAll(answer.sources)
            if (all.isNotEmpty()) PlayCache.put(c.type, c.id, sn, ep, PlayResponse(sources = all, resolvedAt = System.currentTimeMillis(), ttlMs = 40 * 60_000L))
        }
        return
    }
    scope.launch {
        runCatching { Api.play(c.type, c.id, sn, ep) }
            .onSuccess { PlayCache.put(c.type, c.id, sn, ep, it) }
        runCatching { Api.play(c.type, c.id, sn, ep, full = true) }
            .onSuccess { if (it.sources.isNotEmpty()) PlayCache.put(c.type, c.id, sn, ep, it) }
    }
}
