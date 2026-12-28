package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_games")
data class CachedGameEntity(
    @PrimaryKey val id: String,
    val title: String,
    val releaseDate: String,
    val releaseYear: String,
    val developer: String,
    val primaryGenre: String,
    val genresCsv: String,
    val platformsCsv: String,
    val criticScore: Int?,
    val userScore: Double?,
    val shortSummary: String,
    val dossierJson: String,
    val isBookmarked: Boolean,
    val lastViewedAt: Long,
    val fetchedAt: Long
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long
)

@Entity(tableName = "game_artwork")
data class GameArtworkEntity(
    @PrimaryKey val gameId: String,
    val imageUrl: String?,
    val source: String,
    val fetchedAt: Long
)
