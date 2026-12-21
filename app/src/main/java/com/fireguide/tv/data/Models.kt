package com.fireguide.tv.data

import kotlinx.serialization.Serializable

@Serializable
data class Channel(
    val id: Int,
    val name: String,
    val raw: String,
    val logo: String? = null,
    val epgId: String? = null,
    val cat: String = "",
    val node: String,
)

/** One guide entry. s/e are epoch millis (start/end). */
@Serializable
data class Programme(val s: Long, val e: Long, val t: String, val d: String = "")

@Serializable
data class Movie(
    val id: Int,
    val title: String,
    val year: Int = 0,
    val genres: List<String> = emptyList(),
    val icon: String? = null,
    val added: Long = 0,
    val rating: Double = 0.0,
    val ext: String = "mp4",
    val oscar: Boolean = false,
    val cat: String = "",
    val plot: String = "",
)

@Serializable
data class Series(
    val id: Int,
    val title: String,
    val year: Int = 0,
    val genres: List<String> = emptyList(),
    val cover: String? = null,
    val added: Long = 0,
    val rating: Double = 0.0,
    val network: String = "",
    val plot: String = "",
    val cat: String = "",
)

data class Episode(
    val id: String,
    val season: Int,
    val number: Int,
    val title: String,
    val ext: String,
    val plot: String,
    val image: String?,
)

data class SeriesDetail(val plot: String, val genres: List<String>, val episodes: List<Episode>)

data class MovieInfo(val plot: String, val genres: List<String>, val year: Int, val cast: String, val director: String)

@Serializable
data class AccountInfo(
    val status: String = "",
    val expires: Long = 0,
    val maxConnections: String = "",
    val activeConnections: String = "",
    val trial: Boolean = false,
)

@Serializable
data class Meta(
    val playlistUpdated: Long = 0,
    val epgUpdated: Long = 0,
    val playlistError: String = "",
    val epgError: String = "",
    val channelCount: Int = 0,
    val excludedCount: Int = 0,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val epgChannels: Int = 0,
    val oscarCount: Int = 0,
    val oscarNote: String = "",
    val oscarUpdated: Long = 0,
    val account: AccountInfo? = null,
)

@Serializable
data class UserData(
    val favorites: Set<Int> = emptySet(),
    /** channel id -> taxonomy node id (or LiveTree.HIDDEN) */
    val overrides: Map<Int, String> = emptyMap(),
)

@Serializable
data class RatingInfo(
    val rt: String? = null,
    val imdb: String? = null,
    val checked: Long = 0,
)
