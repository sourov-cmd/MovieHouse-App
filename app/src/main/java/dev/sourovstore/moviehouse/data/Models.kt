package dev.sourovstore.moviehouse.data

import kotlinx.serialization.SerialName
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
    val results: List<Card> = emptyList(),
)

@Serializable
data class AppConfig(
    val minAppVersion: Int = 1,
    val forceUpdate: Boolean = false,
    val resolverHosts: List<String> = emptyList(),
    val announcement: String? = null,
)
