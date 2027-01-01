package com.example.data.repository

import android.util.LruCache
import com.example.data.GameJsonCodec
import com.example.data.ai.GeminiGameService
import com.example.data.local.CachedGameEntity
import com.example.data.local.CachedGuideEntity
import com.example.data.local.CachedSearchEntity
import com.example.data.local.GameArtworkEntity
import com.example.data.local.GameDao
import com.example.data.local.SearchHistoryEntity
import com.example.data.remote.FirestoreGameRepository
import com.example.data.remote.FirestoreUserProfile
import com.example.data.remote.GameArtworkService
import com.example.data.remote.GameDealsService
import com.example.model.DeviceOptimizationResult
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

import java.util.Collections

private const val ARTWORK_MISS_TTL_MS = 2L * 60L * 1000L
const val CACHE_VERSION = 5
private const val ARTWORK_SOURCE_VERSION = "cv${CACHE_VERSION}_"
private const val SEARCH_CACHE_TTL_MS = 24L * 60L * 60L * 1000L

class GameRepository(
    private val dao: GameDao,
    private val aiService: GeminiGameService,
    private val cloudRepo: FirestoreGameRepository,
    private val artworkService: GameArtworkService = GameArtworkService(),
    private val dealsService: GameDealsService = GameDealsService()
) {
    private val dossierMemoryCache = LruCache<String, GameDossier>(40)
    private val searchMemoryCache = LruCache<String, Pair<Long, List<GameSummary>>>(40)
    private val autocompleteCache = LruCache<String, List<GameSummary>>(40)
    private val guideMemoryCache = LruCache<String, GameDeepDiveGuide>(30)
    private val deviceOptMemoryCache = LruCache<String, DeviceOptimizationResult>(40)
    private val fallbackArtworkCache = LruCache<String, MutableList<Pair<String, String>>>(120)
    private val failedArtworkUrls: MutableMap<String, MutableSet<String>> =
        Collections.synchronizedMap(mutableMapOf())

    val cloudSavedGames: Flow<List<GameSummary>> = cloudRepo.observeSavedGames()

    val cloudSearchHistory: Flow<List<String>> = cloudRepo.observeSearchHistory()

    val cloudProfile: Flow<FirestoreUserProfile?> = cloudRepo.observeProfile()

    val localRecentGames: Flow<List<GameSummary>> = dao.observeRecentGames().map { list ->
        list.map { it.toSummary() }
    }

    val cachedArtworkUrls: Flow<Map<String, String>> = dao.observeAllArtwork().map { entries ->
        entries.mapNotNull { entry ->
            if (!entry.source.startsWith(ARTWORK_SOURCE_VERSION)) return@mapNotNull null
            entry.imageUrl?.takeIf { it.isNotBlank() }?.let { url -> entry.gameId to url }
        }.toMap()
    }

    suspend fun purgeOutdatedArtworkCache(forceClearAll: Boolean = false) {
        if (forceClearAll) {
            dao.deleteAllArtwork()
            dao.deleteAllSearchCache()
            searchMemoryCache.evictAll()
            autocompleteCache.evictAll()
            dossierMemoryCache.evictAll()
        } else {
            dao.deleteOutdatedArtwork(ARTWORK_SOURCE_VERSION)
        }
        fallbackArtworkCache.evictAll()
        synchronized(failedArtworkUrls) {
            failedArtworkUrls.clear()
        }
    }

    private fun buildSearchCacheKey(query: String, platformFilter: PlatformFilter): String =
        "s3_cv${CACHE_VERSION}::${platformFilter.name}::${query.trim().lowercase()}"

    fun getCachedDossierSync(title: String): GameDossier? =
        dossierMemoryCache.get(normalizeGameId(title))

    fun getCachedSearchSync(query: String, platformFilter: PlatformFilter): List<GameSummary>? {
        val key = buildSearchCacheKey(query, platformFilter)
        val entry = searchMemoryCache.get(key) ?: return null
        return if (System.currentTimeMillis() - entry.first < SEARCH_CACHE_TTL_MS) {
            entry.second
        } else {
            searchMemoryCache.remove(key)
            null
        }
    }

    fun getCachedGuideSync(gameTitle: String): GameDeepDiveGuide? =
        guideMemoryCache.get(normalizeGameId(gameTitle))

    suspend fun getCachedGuide(gameTitle: String): GameDeepDiveGuide? {
        val gameId = normalizeGameId(gameTitle)
        guideMemoryCache.get(gameId)?.let { return it }
        val stored = dao.getCachedGuide(gameId) ?: return null
        return try {
            GameJsonCodec.guideFromJson(stored.guideJson).also {
                guideMemoryCache.put(gameId, it)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun resolveCoverArtwork(title: String, forceRefresh: Boolean = false): String? {
        val gameId = normalizeGameId(title)
        val failedSet = synchronized(failedArtworkUrls) {
            failedArtworkUrls[gameId]?.toSet().orEmpty()
        }
        val cached = dao.getArtworkById(gameId)
        val isCurrentVersion = cached?.source?.startsWith(ARTWORK_SOURCE_VERSION) == true
        if (cached != null && isCurrentVersion) {
            if (!cached.imageUrl.isNullOrBlank() && cached.imageUrl !in failedSet && !forceRefresh) {
                return cached.imageUrl
            }
            if (cached.imageUrl.isNullOrBlank() && !forceRefresh) {
                val age = System.currentTimeMillis() - cached.fetchedAt
                if (age < ARTWORK_MISS_TTL_MS) {
                    return null
                }
            }
        }
        val candidates = artworkService.fetchCoverArtCandidates(title, excludeUrls = failedSet)
        val primary = candidates.firstOrNull()
        if (candidates.size > 1) {
            fallbackArtworkCache.put(
                gameId,
                candidates.drop(1).map { it.imageUrl to it.source }.toMutableList()
            )
        }
        dao.upsertArtwork(
            GameArtworkEntity(
                gameId = gameId,
                imageUrl = primary?.imageUrl,
                source = "$ARTWORK_SOURCE_VERSION${primary?.source ?: "none"}",
                fetchedAt = System.currentTimeMillis()
            )
        )
        return primary?.imageUrl
    }

    /**
     * Marks [failedUrl] as broken for [title] and immediately swaps in the next working
     * fallback candidate (cached alternate URL, Steam appdetails screenshot, or Wikipedia
     * pageimages thumbnail at 600px).
     */
    suspend fun resolveFallbackArtwork(title: String, failedUrl: String): String? {
        val gameId = normalizeGameId(title)
        val failedSnapshot = synchronized(failedArtworkUrls) {
            val set = failedArtworkUrls.getOrPut(gameId) { mutableSetOf() }
            if (failedUrl.isNotBlank()) set.add(failedUrl)
            set.toSet()
        }

        // Fast path: try the next pre-fetched candidate URL without extra API calls
        val queued = fallbackArtworkCache.get(gameId)
        if (queued != null) {
            val next = synchronized(queued) {
                queued.removeAll { it.first in failedSnapshot }
                if (queued.isNotEmpty()) queued.removeAt(0) else null
            }
            if (next != null) {
                dao.upsertArtwork(
                    GameArtworkEntity(
                        gameId = gameId,
                        imageUrl = next.first,
                        source = "$ARTWORK_SOURCE_VERSION${next.second}",
                        fetchedAt = System.currentTimeMillis()
                    )
                )
                return next.first
            }
        }

        // Slow path: query all fallback sources excluding every known broken URL
        val candidates = artworkService.fetchCoverArtCandidates(title, excludeUrls = failedSnapshot)
        val replacement = candidates.firstOrNull()
        if (candidates.size > 1) {
            fallbackArtworkCache.put(
                gameId,
                candidates.drop(1).map { it.imageUrl to it.source }.toMutableList()
            )
        }
        dao.upsertArtwork(
            GameArtworkEntity(
                gameId = gameId,
                imageUrl = replacement?.imageUrl,
                source = "$ARTWORK_SOURCE_VERSION${replacement?.source ?: "none"}",
                fetchedAt = System.currentTimeMillis()
            )
        )
        return replacement?.imageUrl
    }

    /**
     * Resolves a cover art URL for [title] that does not collide with any URL already claimed
     * by another entry in the same search/autocomplete list ([reservedUrls]).
     */
    suspend fun resolveDistinctArtwork(
        title: String,
        reservedUrls: Set<String>
    ): String? {
        val gameId = normalizeGameId(title)
        val failedSet = synchronized(failedArtworkUrls) {
            failedArtworkUrls[gameId]?.toSet().orEmpty()
        }
        val excluded = failedSet + reservedUrls

        // Fast path: keep current cached URL when valid and unique in this list
        val cached = dao.getArtworkById(gameId)
        val isCurrentVersion = cached?.source?.startsWith(ARTWORK_SOURCE_VERSION) == true
        if (cached != null && isCurrentVersion &&
            !cached.imageUrl.isNullOrBlank() &&
            cached.imageUrl !in excluded
        ) {
            return cached.imageUrl
        }

        // Fast path #2: grab the next pre-fetched distinct candidate from memory cache
        val queued = fallbackArtworkCache.get(gameId)
        if (queued != null) {
            val next = synchronized(queued) {
                queued.firstOrNull { it.first !in excluded }
            }
            if (next != null) {
                dao.upsertArtwork(
                    GameArtworkEntity(
                        gameId = gameId,
                        imageUrl = next.first,
                        source = "$ARTWORK_SOURCE_VERSION${next.second}",
                        fetchedAt = System.currentTimeMillis()
                    )
                )
                return next.first
            }
        }

        // Fetch fresh season-specific candidates excluding every reserved/broken URL
        val candidates = artworkService.fetchCoverArtCandidates(title, excludeUrls = excluded)
        val distinct = candidates.firstOrNull()
        if (distinct != null) {
            if (candidates.size > 1) {
                fallbackArtworkCache.put(
                    gameId,
                    candidates.drop(1).map { it.imageUrl to it.source }.toMutableList()
                )
            }
            dao.upsertArtwork(
                GameArtworkEntity(
                    gameId = gameId,
                    imageUrl = distinct.imageUrl,
                    source = "$ARTWORK_SOURCE_VERSION${distinct.source}",
                    fetchedAt = System.currentTimeMillis()
                )
            )
            return distinct.imageUrl
        }

        // Last-resort fallback: if no distinct image exists anywhere, keep existing valid cover
        return if (cached != null && isCurrentVersion && !cached.imageUrl.isNullOrBlank() && cached.imageUrl !in failedSet) {
            cached.imageUrl
        } else {
            resolveCoverArtwork(title)
        }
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

    suspend fun fetchAppVersionConfig(preferServer: Boolean = false): Result<com.example.data.remote.AppUpdateInfo?> =
        cloudRepo.fetchAppVersionConfig(preferServer = preferServer)

    suspend fun fetchDeepDiveGuide(
        gameTitle: String,
        isMobileGame: Boolean = false,
        forceRefresh: Boolean = false
    ): GameDeepDiveGuide {
        val gameId = normalizeGameId(gameTitle)
        if (!forceRefresh) {
            getCachedGuide(gameTitle)?.let { return it }
        }
        val fresh = aiService.fetchDeepDiveGuide(gameTitle, isMobileGame = isMobileGame)
        guideMemoryCache.put(gameId, fresh)
        dao.upsertCachedGuide(
            CachedGuideEntity(
                gameId = gameId,
                guideJson = GameJsonCodec.guideToJson(fresh),
                cachedAt = System.currentTimeMillis()
            )
        )
        return fresh
    }

    suspend fun saveGuideOffline(gameTitle: String, guide: GameDeepDiveGuide) {
        val gameId = normalizeGameId(gameTitle)
        guideMemoryCache.put(gameId, guide)
        dao.upsertCachedGuide(
            CachedGuideEntity(
                gameId = gameId,
                guideJson = GameJsonCodec.guideToJson(guide),
                cachedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun fetchDeviceOptimization(
        gameTitle: String,
        deviceName: String,
        gameGenres: List<String> = emptyList(),
        gamePlatforms: List<String> = emptyList(),
        forceRefresh: Boolean = false
    ): DeviceOptimizationResult {
        val cacheKey = "${normalizeGameId(gameTitle)}::${deviceName.trim().lowercase()}"
        if (!forceRefresh) {
            deviceOptMemoryCache.get(cacheKey)?.let { return it }
        }
        val result = aiService.fetchDeviceOptimization(
            gameTitle = gameTitle,
            deviceName = deviceName,
            gameGenres = gameGenres,
            gamePlatforms = gamePlatforms
        )
        deviceOptMemoryCache.put(cacheKey, result)
        return result
    }

    suspend fun fetchRecommendations(
        favoriteTitles: List<String>,
        vibe: String
    ): List<GameRecommendation> = aiService.fetchRecommendations(favoriteTitles, vibe)

    suspend fun fetchGameDeals(
        gameTitle: String,
        platforms: List<String> = emptyList()
    ): GameDealsInfo = coroutineScope {
        val steamDeferred = async { dealsService.fetchLiveSteamDeal(gameTitle) }
        val epicDeferred = async { dealsService.fetchLiveEpicDeal(gameTitle) }
        val estimatesDeferred = async { aiService.estimateStorePrices(gameTitle) }
        val steamDeal = steamDeferred.await()
        val epicDeal = epicDeferred.await()
        val estimates = estimatesDeferred.await()
        val deals = dealsService.buildStoreLinks(
            title = gameTitle,
            steamDeal = steamDeal,
            epicDeal = epicDeal,
            estimatedSteamPrice = estimates.steamEstimate,
            estimatedEpicPrice = estimates.epicEstimate,
            estimatedPsPrice = estimates.playStationEstimate,
            estimatedXboxPrice = estimates.xboxEstimate,
            estimatedNintendoPrice = estimates.nintendoEstimate,
            platforms = platforms
        )
        GameDealsInfo(
            deals = deals,
            dealAdvice = estimates.dealAdvice
        )
    }

    suspend fun setCustomList(gameId: String, listName: String): Result<Unit> =
        cloudRepo.setCustomList(gameId, listName)

    /**
     * Resolves a dossier using Memory -> Room -> AI network.
     * Cloud sync runs separately via [syncViewedGameToCloud] so cached opens return instantaneously.
     */
    suspend fun getGameDossier(title: String, forceRefresh: Boolean = false): GameDossier {
        val lookupId = normalizeGameId(title)
        if (!forceRefresh) {
            dossierMemoryCache.get(lookupId)?.let { cachedMem ->
                dao.touchLastViewed(cachedMem.id, System.currentTimeMillis())
                return cachedMem.copy(isFromCache = true)
            }
            val cachedDb = dao.getGameById(lookupId)
            if (cachedDb != null) {
                dao.touchLastViewed(cachedDb.id, System.currentTimeMillis())
                return GameJsonCodec.dossierFromJson(
                    jsonString = cachedDb.dossierJson,
                    fetchedAtMillis = cachedDb.fetchedAt,
                    isFromCache = true
                ).also {
                    dossierMemoryCache.put(it.id, it)
                    dossierMemoryCache.put(lookupId, it)
                }
            }
        }
        return fetchAndCache(title, lookupId)
    }

    suspend fun syncViewedGameToCloud(dossier: GameDossier) {
        cloudRepo.upsertSavedGame(dossier = dossier, bookmarkedOverride = null)
    }

    suspend fun hasCachedDossier(title: String): Boolean {
        val lookupId = normalizeGameId(title)
        if (dossierMemoryCache.get(lookupId) != null) return true
        return dao.getGameById(lookupId) != null
    }

    suspend fun prefetchGameDossier(title: String) {
        val lookupId = normalizeGameId(title)
        if (dossierMemoryCache.get(lookupId) != null) return
        val existing = dao.getGameById(lookupId)
        if (existing != null) {
            try {
                val parsed = GameJsonCodec.dossierFromJson(
                    jsonString = existing.dossierJson,
                    fetchedAtMillis = existing.fetchedAt,
                    isFromCache = true
                )
                dossierMemoryCache.put(parsed.id, parsed)
                dossierMemoryCache.put(lookupId, parsed)
            } catch (_: Exception) {
                // Leave corrupt entry to be refreshed on user open
            }
            return
        }
        val fresh = aiService.fetchGameDossier(title)
        val afterFetch = dao.getGameById(fresh.id) ?: dao.getGameById(lookupId)
        dao.upsertGame(
            fresh.toEntity(
                dossierJson = GameJsonCodec.dossierToJson(fresh),
                isBookmarked = afterFetch?.isBookmarked == true,
                viewedAt = afterFetch?.lastViewedAt ?: 0L
            )
        )
        dossierMemoryCache.put(fresh.id, fresh)
        dossierMemoryCache.put(lookupId, fresh)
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
        dossierMemoryCache.put(fresh.id, fresh)
        dossierMemoryCache.put(lookupId, fresh)
        return fresh
    }

    suspend fun fetchAutocompleteSuggestions(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL
    ): List<GameSummary> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val key = buildSearchCacheKey(trimmed, platformFilter)
        autocompleteCache.get(key)?.let { return it }
        val fresh = aiService.fetchAutocompleteSuggestions(trimmed, platformFilter = platformFilter)
        if (fresh.isNotEmpty()) {
            autocompleteCache.put(key, fresh)
        }
        return fresh
    }

    suspend fun searchGames(
        query: String,
        platformFilter: PlatformFilter = PlatformFilter.ALL,
        forceRefresh: Boolean = false,
        page: Int = 1,
        excludeTitles: List<String> = emptyList()
    ): List<GameSummary> {
        val trimmed = query.trim()
        val isDiscover = trimmed.startsWith("discover:", ignoreCase = true)
        val isGenre = trimmed.startsWith("genre:", ignoreCase = true)
        val cacheKey = buildSearchCacheKey(trimmed, platformFilter)
        val now = System.currentTimeMillis()

        if (page == 1 && trimmed.isNotEmpty() && !isGenre && !isDiscover) {
            dao.insertSearchHistory(
                SearchHistoryEntity(query = trimmed, searchedAt = now)
            )
            cloudRepo.recordSearchQuery(trimmed)
        }

        if (page == 1 && !isDiscover && !forceRefresh) {
            getCachedSearchSync(trimmed, platformFilter)?.let { return it }
            val stored = dao.getCachedSearch(cacheKey)
            if (stored != null && (now - stored.cachedAt) < SEARCH_CACHE_TTL_MS) {
                try {
                    val parsed = GameJsonCodec.summariesFromJson(stored.resultsJson)
                    searchMemoryCache.put(cacheKey, stored.cachedAt to parsed)
                    return parsed
                } catch (_: Exception) {
                    // Fall through to fresh fetch on corrupt cache entry
                }
            }
        }

        val fresh = aiService.searchGames(
            query = trimmed,
            platformFilter = platformFilter,
            page = page,
            excludeTitles = excludeTitles
        )
        if (page == 1 && !isDiscover && fresh.isNotEmpty()) {
            searchMemoryCache.put(cacheKey, now to fresh)
            dao.upsertCachedSearch(
                CachedSearchEntity(
                    cacheKey = cacheKey,
                    query = trimmed,
                    platformFilter = platformFilter.name,
                    resultsJson = GameJsonCodec.summariesToJson(fresh),
                    cachedAt = now
                )
            )
        }
        return fresh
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
        dossierMemoryCache.put(dossier.id, dossier)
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
        gameGenres: List<String> = emptyList(),
        gamePlatforms: List<String> = emptyList(),
        releaseYear: String = "",
        isPro: Boolean = false,
        onDelta: (String) -> Unit
    ): String = aiService.askAboutGame(
        gameTitle = gameTitle,
        question = question,
        priorHistory = history,
        gameGenres = gameGenres,
        gamePlatforms = gamePlatforms,
        releaseYear = releaseYear,
        isPro = isPro,
        onDelta = onDelta
    )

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
