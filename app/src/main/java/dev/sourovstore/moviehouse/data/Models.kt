package dev.sourovstore.moviehouse.data

import kotlinx.serialization.Serializable

@Serializable
data class Card(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val year: String? = null,
    val poster: String? = null,
    val posterHi: String? = null,
    val backdrop: String? = null,
    /** Real TMDB score out of 10. Null when nobody has voted. Never a made-up figure. */
    val score: Double? = null,
    val votes: Int? = null,
    val adult: Boolean = false,
    val overview: String? = null,
)

@Serializable
data class Row(
    val id: String,
    val title: String,
    val numbered: Boolean = false,
    val items: List<Card> = emptyList(),
)

@Serializable
data class RowRef(val id: String, val title: String, val numbered: Boolean = false)

@Serializable
data class HomeFeed(
    val hero: List<Card> = emptyList(),
    val rows: List<Row> = emptyList(),
    val more: List<RowRef> = emptyList(),
)

@Serializable
data class SearchResponse(
    val query: String = "",
    val corrected: String? = null,
    val page: Int = 1,
    val totalPages: Int = 1,
    val results: List<Card> = emptyList(),
)

@Serializable
data class BrowseResponse(
    val type: String = "movie",
    val page: Int = 1,
    val totalPages: Int = 1,
    val items: List<Card> = emptyList(),
)

@Serializable
data class Genre(val id: Int, val name: String)

@Serializable
data class GenreList(val movie: List<Genre> = emptyList(), val tv: List<Genre> = emptyList())

@Serializable
data class PlanFeatures(
    val streamQuality: String = "max",
    val downloadQuality: String = "480p",
    val ads: Boolean = true,
    val background: Boolean = false,
    val pip: Boolean = false,
    val devices: Int = 1,
)

@Serializable
data class AppConfig(
    val minAppVersion: Int = 1,
    val forceUpdate: Boolean = false,
    val resolverHosts: List<String> = emptyList(),
    val announcement: String? = null,
)

@Serializable
data class Named(val name: String = "", val logo: String? = null)

@Serializable
data class CastMember(
    val name: String = "",
    val character: String = "",
    val episodes: Int? = null,
    val photo: String? = null,
)

@Serializable
data class CrewGroup(val job: String = "", val names: List<String> = emptyList())

@Serializable
data class SeasonRef(
    val number: Int = 1,
    val name: String = "",
    val episodes: Int = 0,
    val air: String? = null,
    val poster: String? = null,
)

@Serializable
data class Collection(val id: Int = 0, val name: String = "")

@Serializable
data class VideoRef(val name: String = "", val type: String = "", val key: String = "")

@Serializable
data class TitleDetail(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val originalTitle: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    val year: String? = null,
    val releaseDate: String? = null,
    val lastAirDate: String? = null,
    val runtime: Int? = null,
    val score: Double? = null,
    val votes: Int? = null,
    val popularity: Int? = null,
    val certification: String? = null,
    val adult: Boolean = false,
    val status: String? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val companies: List<Named> = emptyList(),
    val networks: List<String> = emptyList(),
    val budget: Long? = null,
    val revenue: Long? = null,
    val keywords: List<String> = emptyList(),
    val collection: Collection? = null,
    val imdbId: String? = null,
    val homepage: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val trailer: String? = null,
    val videos: List<VideoRef> = emptyList(),
    val watchOn: List<String> = emptyList(),
    val seasons: List<SeasonRef> = emptyList(),
    val numberOfSeasons: Int? = null,
    val numberOfEpisodes: Int? = null,
    val cast: List<CastMember> = emptyList(),
    val crew: List<CrewGroup> = emptyList(),
    val recommendations: List<Card> = emptyList(),
    val similar: List<Card> = emptyList(),
)

@Serializable
data class Episode(
    val number: Int = 1,
    val name: String = "",
    val overview: String? = null,
    val air: String? = null,
    val runtime: Int? = null,
    val still: String? = null,
    val score: Double? = null,
)

@Serializable
data class SeasonDetail(
    val season: Int = 1,
    val name: String = "",
    val overview: String? = null,
    val episodes: List<Episode> = emptyList(),
)

@Serializable
data class PlaySource(
    val id: String = "",
    val provider: String = "",
    val label: String = "",
    val quality: String = "Auto",
    val type: String = "hls",
    val url: String = "",
    val headers: Map<String, String> = emptyMap(),
    val mirrors: List<String> = emptyList(),
    val verified: Boolean = false,
    val latencyMs: Int? = null,
    /** Null when it was never contacted, true when the CDN really answered. */
    val ok: Boolean? = null,
    val ttfbMs: Int? = null,
    /** What the gateway measured the bytes to be, so the player never has to guess. */
    val mime: String? = null,
    val codec: String? = null,
    /** How deep the check went: segment and media mean real video bytes arrived. */
    val depth: String? = null,
)

@Serializable
data class PlayResponse(
    val type: String = "movie",
    val id: Int = 0,
    val season: Int? = null,
    val episode: Int? = null,
    val title: String = "",
    val year: String? = null,
    val certification: String? = null,
    val count: Int = 0,
    val working: Int = 0,
    val sources: List<PlaySource> = emptyList(),
    val error: String? = null,
)

@Serializable
data class SubtitleTrack(
    val language: String = "",
    val label: String = "",
    val hearingImpaired: Boolean = false,
    val url: String = "",
)

@Serializable
data class SubtitleList(val count: Int = 0, val subtitles: List<SubtitleTrack> = emptyList())
