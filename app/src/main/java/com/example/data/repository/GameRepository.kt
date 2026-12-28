package com.example.data.repository

import com.example.data.GameJsonCodec
import com.example.data.ai.GeminiGameService
import com.example.data.local.CachedGameEntity
import com.example.data.local.GameArtworkEntity
import com.example.data.local.GameDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.remote.FirestoreGameRepository
import com.example.data.remote.FirestoreUserProfile
import com.example.data.remote.GameArtworkService
import com.example.data.remote.GameDealsService
import com.example.model.GameDealsInfo
import com.example.model.GameDeepDiveGuide
import com.example.model.GameDossier
import com.example.model.GameRecommendation
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.normalizeGameId
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val ARTWORK_MISS_TTL_MS = 24L * 60L * 60L * 1000L

class GameRepository(
    private val dao: GameDao,
    private val aiService: GeminiGameService,
    private val cloudRepo: FirestoreGameRepository,
    private val artworkService: GameArtworkService = GameArtworkService(),
    private val dealsService: GameDealsService = GameDealsService()
) {
    val cloudSavedGames: Flow<List<GameSummary>> = cloudRepo.observeSavedGames()

    val cloudSearchHistory: Flow<List<String>> = cloudRepo.observeSearchHistory()

    val cloudProfile: Flow<FirestoreUserProfile?> = cloudRepo.observeProfile()

    val localRecentGames: Flow<List<GameSummary>> = dao.observeRecentGames().map { list ->
        list.map { it.toSummary() }
    }

    val cachedArtworkUrls: Flow<Map<String, String>> = dao.observeAllArtwork().map { entries ->
        entries.mapNotNull { entry ->
            entry.imageUrl?.takeIf { it.isNotBlank() }?.let { url -> entry.gameId to url }
        }.toMap()
    }

    suspend fun resolveCoverArtwork(title: String): String? {
        val gameId = normalizeGameId(title)
        val cached = dao.getArtworkById(gameId)
        if (cached != null) {
            if (!cached.imageUrl.isNullOrBlank()) {
                return cached.imageUrl
            }
            val age = System.currentTimeMillis() - cached.fetchedAt
            if (age < ARTWORK_MISS_TTL_MS) {
                return null
            }
        }
        val resolved = artworkService.fetchCoverArt(title)
        dao.upsertArtwork(
            GameArtworkEntity(
                gameId = gameId,
                imageUrl = resolved?.imageUrl,
                source = resolved?.source ?: "none",
                fetchedAt = System.currentTimeMillis()
            )
        )
        return resolved?.imageUrl
    }

    suspend fun ensureCloudProfile(
        defaultTheme: ThemeMode,
        defaultAccent: AccentTheme = AccentTheme.LIME
    ): Result<Unit> = cloudRepo.ensureUserProfile(defaultTheme, defaultAccent)

    suspend fun updateCloudThemeMode(mode: ThemeMode): Result<Unit> =
        cloudRepo.updateThemeMode(mode)

    suspend fun updateCloudIsPro(isPro: Boolean): Result<Unit> =
        cloudRepo.updateIsPro(isPro)

    suspend fun updateCloudAccentTheme(accent: AccentTheme): Result<Unit> =
        cloudRepo.updateAccentTheme(accent)

    suspend fun fetchDeepDiveGuide(
        gameTitle: String,
        isMobileGame: Boolean = false
    ): GameDeepDiveGuide = aiService.fetchDeepDiveGuide(gameTitle, isMobileGame = isMobileGame)

    suspend fun fetchRecommendations(
        favoriteTitles: List<String>,
        vibe: String
    ): List<GameRecommendation> = aiService.fetchRecommendations(favoriteTitles, vibe)

    suspend fun fetchGameDeals(gameTitle: String): GameDealsInfo = coroutineScope {
        val steamDeferred = async { dealsService.fetchLiveSteamDeal(gameTitle) }
        val estimatesDeferred = async { aiService.estimateStorePrices(gameTitle) }
        val steamDeal = steamDeferred.await()
        val estimates = estimatesDeferred.await()
        val deals = dealsService.buildStoreLinks(
            title = gameTitle,
            steamDeal = steamDeal,
            estimatedSteamPrice = estimates.steamEstimate,
            estimatedPsPrice = estimates.playStationEstimate,
            estimatedXboxPrice = estimates.xboxEstimate
        )
        GameDealsInfo(
            deals = deals,
            dealAdvice = estimates.dealAdvice
        )
    }

    suspend fun setCustomList(gameId: String, listName: String): Result<Unit> =
        cloudRepo.setCustomList(gameId, listName)

    suspend fun getGameDossier(title: String, forceRefresh: Boolean = false): GameDossier {
        val lookupId = normalizeGameId(title)
        val dossier = if (!forceRefresh) {
            val cached = dao.getGameById(lookupId)
            if (cached != null) {
                dao.touchLastViewed(cached.id, System.currentTimeMillis())
                GameJsonCodec.dossierFromJson(
                    jsonString = cached.dossierJson,
                    fetchedAtMillis = cached.fetchedAt,
                    isFromCache = true
                )
            } else {
                fetchAndCache(title, lookupId)
            }
        } else {
            fetchAndCache(title, lookupId)
        }

        // Sync viewed game metadata to Cloud Firestore (preserves existing bookmark flag)
        cloudRepo.upsertSavedGame(dossier = dossier, bookmarkedOverride = null)
        return dossier
    }

    private suspend fun fetchAndCache(title: String, lookupId: String): GameDossier {
        val fresh = aiService.fetchGameDossier(title)
        val existing = dao.getGameById(fresh.id) ?: dao.getGameById(lookupId)
        val keepBookmarked = existing?.isBookmarked == true
        dao.upsertGame(
            fresh.toEntity(
                dossierJson = GameJsonCodec.dossierToJson(fresh),
                isBookmarked = keepBookmarked,
                viewedAt = System.currentTimeMillis()
            )
        )
        return fresh
    }

    suspend fun searchGames(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL
    ): List<GameSummary> {
        val trimmed = query.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("genre:", ignoreCase = true)) {
            dao.insertSearchHistory(
                SearchHistoryEntity(query = trimmed, searchedAt = System.currentTimeMillis())
            )
            cloudRepo.recordSearchQuery(trimmed)
        }
        return aiService.searchGames(trimmed, platformFilter = platformFilter)
    }

    suspend fun setBookmark(dossier: GameDossier, bookmarked: Boolean): Result<Boolean> {
        val existing = dao.getGameById(dossier.id)
        if (existing != null) {
            dao.setBookmarked(dossier.id, bookmarked)
        } else {
            dao.upsertGame(
                dossier.toEntity(
                    dossierJson = GameJsonCodec.dossierToJson(dossier),
                    isBookmarked = bookmarked,
                    viewedAt = System.currentTimeMillis()
                )
            )
        }
        return cloudRepo.upsertSavedGame(dossier = dossier, bookmarkedOverride = bookmarked)
    }

    suspend fun removeBookmarkById(id: String): Result<Unit> {
        dao.setBookmarked(id, false)
        return cloudRepo.setBookmarked(id, false)
    }

    suspend fun deleteSearchQuery(query: String): Result<Unit> {
        dao.deleteSearchQuery(query)
        return cloudRepo.deleteSearchQuery(query)
    }

    suspend fun clearSearchHistory(): Result<Unit> {
        dao.clearSearchHistory()
        return cloudRepo.clearSearchHistory()
    }

    suspend fun askAboutGame(
        gameTitle: String,
        question: String,
        history: List<Pair<Boolean, String>>,
        onDelta: (String) -> Unit
    ): String = aiService.askAboutGame(gameTitle, question, history, onDelta)

    private fun CachedGameEntity.toSummary(): GameSummary = GameSummary(
        id = id,
        title = title,
        releaseDate = releaseDate,
        releaseYear = releaseYear,
        developer = developer,
        primaryGenre = primaryGenre,
        genres = genresCsv.split("|").filter { it.isNotBlank() },
        platforms = platformsCsv.split("|").filter { it.isNotBlank() },
        criticScore = criticScore,
        userScore = userScore,
        shortSummary = shortSummary,
        isBookmarked = isBookmarked,
        isCached = true
    )

    private fun GameDossier.toEntity(
        dossierJson: String,
        isBookmarked: Boolean,
        viewedAt: Long
    ): CachedGameEntity = CachedGameEntity(
        id = id,
        title = title,
        releaseDate = releaseDate,
        releaseYear = releaseYear,
        developer = developer,
        primaryGenre = genres.firstOrNull() ?: "Game",
        genresCsv = genres.joinToString("|"),
        platformsCsv = platforms.joinToString("|"),
        criticScore = criticScore,
        userScore = userScore,
        shortSummary = tagline.ifBlank { overview.take(140) },
        dossierJson = dossierJson,
        isBookmarked = isBookmarked,
        lastViewedAt = viewedAt,
        fetchedAt = fetchedAtMillis
    )
}
