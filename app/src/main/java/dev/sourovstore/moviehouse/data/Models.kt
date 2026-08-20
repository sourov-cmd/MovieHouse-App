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
    val rating: Int? = null,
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
data class HomeFeed(
    val hero: List<Card> = emptyList(),
    val rows: List<Row> = emptyList(),
)

@Serializable
data class SearchResponse(
    val query: String = "",
    val page: Int = 1,
    val totalPages: Int = 1,
    val results: List<Card> = emptyList(),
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
data class CastMember(val name: String = "", val character: String = "", val photo: String? = null)

@Serializable
data class CrewMember(val name: String = "", val job: String = "")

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
data class TitleDetail(
    val id: Int,
    val type: String = "movie",
    val title: String = "",
    val originalTitle: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    val year: String? = null,
    val releaseDate: String? = null,
    val runtime: Int? = null,
    val rating: Int? = null,
    val voteCount: Int? = null,
    val certification: String? = null,
    val status: String? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val companies: List<Named> = emptyList(),
    val budget: Long? = null,
    val revenue: Long? = null,
    val keywords: List<String> = emptyList(),
    val collection: Collection? = null,
    val imdbId: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val trailer: String? = null,
    val seasons: List<SeasonRef> = emptyList(),
    val numberOfSeasons: Int? = null,
    val numberOfEpisodes: Int? = null,
    val cast: List<CastMember> = emptyList(),
    val crew: List<CrewMember> = emptyList(),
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
    val rating: Int? = null,
)

@Serializable
data class SeasonDetail(
    val season: Int = 1,
    val name: String = "",
    val overview: String? = null,
    val episodes: List<Episode> = emptyList(),
)
