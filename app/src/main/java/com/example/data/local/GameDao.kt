package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GameDao {
    @Query("SELECT * FROM cached_games WHERE isBookmarked = 1 ORDER BY lastViewedAt DESC")
    fun observeBookmarkedGames(): Flow<List<CachedGameEntity>>

    @Query("SELECT * FROM cached_games ORDER BY lastViewedAt DESC LIMIT 30")
    fun observeRecentGames(): Flow<List<CachedGameEntity>>

    @Query("SELECT * FROM cached_games WHERE id = :id LIMIT 1")
    suspend fun getGameById(id: String): CachedGameEntity?

    @Query("SELECT isBookmarked FROM cached_games WHERE id = :id LIMIT 1")
    fun observeBookmarkState(id: String): Flow<Boolean?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGame(entity: CachedGameEntity)

    @Query("UPDATE cached_games SET isBookmarked = :bookmarked WHERE id = :id")
    suspend fun setBookmarked(id: String, bookmarked: Boolean)

    @Query("UPDATE cached_games SET lastViewedAt = :timestamp WHERE id = :id")
    suspend fun touchLastViewed(id: String, timestamp: Long)

    @Query("SELECT * FROM search_history ORDER BY searchedAt DESC LIMIT 12")
    fun observeSearchHistory(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSearchHistory(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteSearchQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearSearchHistory()

    @Query("SELECT * FROM game_artwork")
    fun observeAllArtwork(): Flow<List<GameArtworkEntity>>

    @Query("SELECT * FROM game_artwork WHERE gameId = :gameId LIMIT 1")
    suspend fun getArtworkById(gameId: String): GameArtworkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtwork(entity: GameArtworkEntity)

    @Query("DELETE FROM game_artwork WHERE source NOT LIKE :versionPrefix || '%'")
    suspend fun deleteOutdatedArtwork(versionPrefix: String)

    @Query("DELETE FROM game_artwork")
    suspend fun deleteAllArtwork()

    @Query("SELECT * FROM search_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCachedSearch(cacheKey: String): CachedSearchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedSearch(entity: CachedSearchEntity)

    @Query("DELETE FROM search_cache")
    suspend fun deleteAllSearchCache()

    @Query("SELECT * FROM cached_guides WHERE gameId = :gameId LIMIT 1")
    suspend fun getCachedGuide(gameId: String): CachedGuideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedGuide(entity: CachedGuideEntity)
}
