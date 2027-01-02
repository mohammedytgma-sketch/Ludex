package com.example.ui

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.CURRENT_APP_VERSION
import com.example.data.SubscriptionConfig
import com.example.data.ads.RewardedAdState
import com.example.data.ads.StartIoAdManager
import com.example.data.local.ThemePreferences
import com.example.data.remote.ApkInstallResult
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.AppUpdateService
import com.example.data.remote.AppUpdateUiState
import com.example.data.remote.COMMUNITY_ADMIN_EMAIL
import com.example.data.remote.CommunityComment
import com.example.data.remote.CommunityFeedUiState
import com.example.data.remote.CommunityFilter
import com.example.data.remote.CommunityPost
import com.example.data.remote.CommunityPostType
import com.example.data.remote.DiscoverSubTab
import com.example.data.remote.FirestoreCommunityRepository
import com.example.data.remote.GumroadLicenseService
import com.example.data.remote.LicenseVerificationResult
import com.example.data.remote.NewsReaderUiState
import com.example.data.remote.StudioCatalog
import com.example.data.remote.StudioFollowItem
import com.example.data.remote.StudioNewsArticle
import com.example.data.remote.StudioNewsService
import com.example.data.remote.StudioNewsUiState
import com.example.data.repository.GameRepository
import java.io.File
import com.example.model.AppTab
import com.example.model.DealsUiState
import com.example.model.DeepDiveUiState
import com.example.model.DetailUiState
import com.example.model.DeviceOptimizerUiState
import com.example.model.GameDealsInfo
import com.example.model.GameDeepDiveGuide
import com.example.model.GameDossier
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.QaMessage
import com.example.model.RecommendationsUiState
import com.example.model.SavedFilter
import com.example.model.SearchSortOption
import com.example.model.SearchUiState
import com.example.model.applyGenreAndSort
import com.example.model.isMobileGame
import com.example.model.normalizeGameId
import com.example.ui.components.DefaultCustomLists
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.CardDensity
import com.example.ui.theme.DarkSurfaceStyle
import com.example.ui.theme.LudexAppearance
import com.example.ui.theme.TextScaleOption
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Collections
import java.util.UUID

private const val TAG = "LudexViewModel"
private const val LOAD_MORE_BATCH_SIZE = 10
private const val MAX_LOAD_MORE_REFILL_ATTEMPTS = 2
private const val SHORT_EXCLUDE_LIMIT = 25

sealed interface LicenseActivationState {
    data object Idle : LicenseActivationState
    data object Verifying : LicenseActivationState
    data class Success(val message: String) : LicenseActivationState
    data class Error(val message: String) : LicenseActivationState
}

class LudexViewModel(
    private val repository: GameRepository,
    private val themePreferences: ThemePreferences,
    val currentUserDisplayName: String,
    val currentUserEmail: String = "",
    val currentUserPhotoUrl: String? = null,
    val isSignedIn: Boolean = true,
    val currentUserId: String = "",
    private val communityRepository: FirestoreCommunityRepository? = null,
    private val studioNewsService: StudioNewsService? = null,
    private val gumroadLicenseService: GumroadLicenseService = GumroadLicenseService(),
    private val appUpdateService: AppUpdateService = AppUpdateService(),
    private val onClearImageCache: () -> Unit = {}
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val selectedAccentTheme: StateFlow<AccentTheme> = themePreferences.accentTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccentTheme.LIME)

    private val _previewCustomAccent = MutableStateFlow<Pair<Float, Float>?>(null)

    val appearance: StateFlow<LudexAppearance> = kotlinx.coroutines.flow.combine(
        themePreferences.darkSurfaceStyle,
        themePreferences.cardDensity,
        themePreferences.textScale,
        themePreferences.customAccentHue,
        themePreferences.customAccentSaturation
    ) { surface, density, textScale, hue, sat ->
        LudexAppearance(
            darkSurfaceStyle = surface,
            cardDensity = density,
            textScale = textScale,
            customAccentHue = hue,
            customAccentSaturation = sat
        )
    }.let { base ->
        kotlinx.coroutines.flow.combine(base, _previewCustomAccent) { prefs, preview ->
            if (preview != null) {
                prefs.copy(
                    customAccentHue = preview.first.coerceIn(0f, 360f),
                    customAccentSaturation = preview.second.coerceIn(0.2f, 1f)
                )
            } else {
                prefs
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LudexAppearance())

    val isPro: StateFlow<Boolean> = themePreferences.isProCached
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val aiCoachUsedToday: StateFlow<Int> = themePreferences.aiCoachUsedToday
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val aiCoachRemainingToday: StateFlow<Int> = kotlinx.coroutines.flow.combine(
        isPro,
        aiCoachUsedToday
    ) { pro, used ->
        if (pro) Int.MAX_VALUE else (SubscriptionConfig.FREE_AI_COACH_DAILY_LIMIT - used).coerceAtLeast(0)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SubscriptionConfig.FREE_AI_COACH_DAILY_LIMIT)

    val aiCoachAdCredits: StateFlow<Int> = themePreferences.aiCoachAdCredits
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val fpsOptimizerAdCredits: StateFlow<Int> = themePreferences.fpsOptimizerAdCredits
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _rewardedAdState = MutableStateFlow(RewardedAdState.IDLE)
    val rewardedAdState: StateFlow<RewardedAdState> = _rewardedAdState.asStateFlow()

    private val _isUpdatingPro = MutableStateFlow(false)
    val isUpdatingPro: StateFlow<Boolean> = _isUpdatingPro.asStateFlow()

    private val _showPaywallSheet = MutableStateFlow(false)
    val showPaywallSheet: StateFlow<Boolean> = _showPaywallSheet.asStateFlow()

    private val _paywallReason = MutableStateFlow<String?>(null)
    val paywallReason: StateFlow<String?> = _paywallReason.asStateFlow()

    private val _licenseState = MutableStateFlow<LicenseActivationState>(LicenseActivationState.Idle)
    val licenseState: StateFlow<LicenseActivationState> = _licenseState.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateUiState>(AppUpdateUiState.Idle)
    val updateState: StateFlow<AppUpdateUiState> = _updateState.asStateFlow()

    private val _updateMessage = MutableStateFlow<String?>(null)
    val updateMessage: StateFlow<String?> = _updateMessage.asStateFlow()

    val isCommunityAdmin: Boolean
        get() = currentUserEmail.trim().equals(COMMUNITY_ADMIN_EMAIL, ignoreCase = true)

    private val _communityFeedState =
        MutableStateFlow<CommunityFeedUiState>(CommunityFeedUiState.Loading)
    val communityFeedState: StateFlow<CommunityFeedUiState> = _communityFeedState.asStateFlow()

    private val _communityFilter = MutableStateFlow(CommunityFilter.ALL)
    val communityFilter: StateFlow<CommunityFilter> = _communityFilter.asStateFlow()

    private val _isPublishingPost = MutableStateFlow(false)
    val isPublishingPost: StateFlow<Boolean> = _isPublishingPost.asStateFlow()

    private val _communityPublishError = MutableStateFlow<String?>(null)
    val communityPublishError: StateFlow<String?> = _communityPublishError.asStateFlow()

    private val _activeCommentsPost = MutableStateFlow<CommunityPost?>(null)
    val activeCommentsPost: StateFlow<CommunityPost?> = _activeCommentsPost.asStateFlow()

    private val _communityComments = MutableStateFlow<List<CommunityComment>>(emptyList())
    val communityComments: StateFlow<List<CommunityComment>> = _communityComments.asStateFlow()

    private val _isCommentsLoading = MutableStateFlow(false)
    val isCommentsLoading: StateFlow<Boolean> = _isCommentsLoading.asStateFlow()

    private val _isSendingComment = MutableStateFlow(false)
    val isSendingComment: StateFlow<Boolean> = _isSendingComment.asStateFlow()

    private val _discoverSubTab = MutableStateFlow(DiscoverSubTab.EXPLORE_GAMES)
    val discoverSubTab: StateFlow<DiscoverSubTab> = _discoverSubTab.asStateFlow()

    val followedStudioKeys: StateFlow<Set<String>> = themePreferences.followedStudioKeys
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ThemePreferences.DEFAULT_FOLLOWED_STUDIOS
        )

    private val _activeStudioFilterKey = MutableStateFlow<String?>(null)
    val activeStudioFilterKey: StateFlow<String?> = _activeStudioFilterKey.asStateFlow()

    private val _studioNewsState = MutableStateFlow<StudioNewsUiState>(StudioNewsUiState.Idle)
    val studioNewsState: StateFlow<StudioNewsUiState> = _studioNewsState.asStateFlow()

    private val _selectedNewsArticle = MutableStateFlow<StudioNewsArticle?>(null)
    val selectedNewsArticle: StateFlow<StudioNewsArticle?> = _selectedNewsArticle.asStateFlow()

    private val _newsReaderState = MutableStateFlow<NewsReaderUiState>(NewsReaderUiState.Idle)
    val newsReaderState: StateFlow<NewsReaderUiState> = _newsReaderState.asStateFlow()

    private val _deepDiveState = MutableStateFlow<DeepDiveUiState>(DeepDiveUiState.Idle)
    val deepDiveState: StateFlow<DeepDiveUiState> = _deepDiveState.asStateFlow()

    private val deepDiveCache = mutableMapOf<String, GameDeepDiveGuide>()

    private val _dealsState = MutableStateFlow<DealsUiState>(DealsUiState.Idle)
    val dealsState: StateFlow<DealsUiState> = _dealsState.asStateFlow()

    private val dealsCache = mutableMapOf<String, GameDealsInfo>()

    val offlineSavedGuideIds: StateFlow<Set<String>> = themePreferences.offlineSavedGuideIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _deviceOptimizerState = MutableStateFlow<DeviceOptimizerUiState>(DeviceOptimizerUiState.Idle)
    val deviceOptimizerState: StateFlow<DeviceOptimizerUiState> = _deviceOptimizerState.asStateFlow()

    private val _selectedCustomList = MutableStateFlow("All")
    val selectedCustomList: StateFlow<String> = _selectedCustomList.asStateFlow()

    private val _selectedRecVibe = MutableStateFlow("Any")
    val selectedRecVibe: StateFlow<String> = _selectedRecVibe.asStateFlow()

    private val _recommendationsState =
        MutableStateFlow<RecommendationsUiState>(RecommendationsUiState.Idle)
    val recommendationsState: StateFlow<RecommendationsUiState> = _recommendationsState.asStateFlow()

    val artworkUrls: StateFlow<Map<String, String>> = repository.cachedArtworkUrls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val artworkSemaphore = Semaphore(4)
    private val attemptedArtworkIds: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())
    private val reportedFailedArtworkKeys: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())
    private val artworkFallbackAttempts: MutableMap<String, Int> =
        Collections.synchronizedMap(mutableMapOf())
    private val cachePurgeCompleted = MutableStateFlow(false)

    private val dossierPrefetchSemaphore = Semaphore(1)
    private val prefetchedDossierIds: MutableSet<String> =
        Collections.synchronizedSet(mutableSetOf())

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    val recentGames: StateFlow<List<GameSummary>> = repository.cloudSavedGames
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            _syncError.value = rootError.message ?: "Failed to sync library from cloud."
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bookmarkedGames: StateFlow<List<GameSummary>> = recentGames
        .map { list -> list.filter { it.isBookmarked } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val availableCustomLists: StateFlow<List<String>> = bookmarkedGames
        .map { list ->
            (DefaultCustomLists + list.map { it.customList })
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals("playing", ignoreCase = true) }
                .distinctBy { it.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultCustomLists)

    val recentSearches: StateFlow<List<String>> = repository.cloudSearchHistory
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            _syncError.value = rootError.message ?: "Failed to sync search history."
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeTab = MutableStateFlow(AppTab.DISCOVER)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _savedFilter = MutableStateFlow(SavedFilter.BOOKMARKS)
    val savedFilter: StateFlow<SavedFilter> = _savedFilter.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _activeGenreChip = MutableStateFlow<String?>(null)
    val activeGenreChip: StateFlow<String?> = _activeGenreChip.asStateFlow()

    private val _searchState = MutableStateFlow<SearchUiState>(SearchUiState.Idle)
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _autocompleteSuggestions = MutableStateFlow<List<GameSummary>>(emptyList())
    val autocompleteSuggestions: StateFlow<List<GameSummary>> = _autocompleteSuggestions.asStateFlow()

    private val _autocompleteLoading = MutableStateFlow(false)
    val autocompleteLoading: StateFlow<Boolean> = _autocompleteLoading.asStateFlow()

    private val discoverPageByFilter = mutableMapOf<PlatformFilter, Int>()
    private val discoverExtraByFilter = mutableMapOf<PlatformFilter, List<GameSummary>>()
    private val discoverHasMoreByFilter = mutableMapOf<PlatformFilter, Boolean>()

    private val _discoverExtraGames = MutableStateFlow<List<GameSummary>>(emptyList())
    val discoverExtraGames: StateFlow<List<GameSummary>> = _discoverExtraGames.asStateFlow()

    private val _discoverLoadingMore = MutableStateFlow(false)
    val discoverLoadingMore: StateFlow<Boolean> = _discoverLoadingMore.asStateFlow()

    private val _discoverHasMore = MutableStateFlow(true)
    val discoverHasMore: StateFlow<Boolean> = _discoverHasMore.asStateFlow()

    private val _discoverLoadMoreError = MutableStateFlow<String?>(null)
    val discoverLoadMoreError: StateFlow<String?> = _discoverLoadMoreError.asStateFlow()

    private val _discoverPlatformFilter = MutableStateFlow(PlatformFilter.ALL)
    val discoverPlatformFilter: StateFlow<PlatformFilter> = _discoverPlatformFilter.asStateFlow()

    private val _searchPlatformFilter = MutableStateFlow(PlatformFilter.ALL)
    val searchPlatformFilter: StateFlow<PlatformFilter> = _searchPlatformFilter.asStateFlow()

    private val _selectedGenreFilter = MutableStateFlow("All")
    val selectedGenreFilter: StateFlow<String> = _selectedGenreFilter.asStateFlow()

    private val _selectedSortOption = MutableStateFlow(SearchSortOption.RELEASE_DATE)
    val selectedSortOption: StateFlow<SearchSortOption> = _selectedSortOption.asStateFlow()

    private var rawSearchResults: List<GameSummary> = emptyList()

    private val _selectedGameTitle = MutableStateFlow<String?>(null)
    val selectedGameTitle: StateFlow<String?> = _selectedGameTitle.asStateFlow()

    private val _selectedGamePreview = MutableStateFlow<GameSummary?>(null)
    val selectedGamePreview: StateFlow<GameSummary?> = _selectedGamePreview.asStateFlow()

    private val _detailState = MutableStateFlow<DetailUiState>(DetailUiState.Idle)
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _isSelectedBookmarked = MutableStateFlow(false)
    val isSelectedBookmarked: StateFlow<Boolean> = _isSelectedBookmarked.asStateFlow()

    private val _qaMessages = MutableStateFlow<List<QaMessage>>(emptyList())
    val qaMessages: StateFlow<List<QaMessage>> = _qaMessages.asStateFlow()

    private val _qaLoading = MutableStateFlow(false)
    val qaLoading: StateFlow<Boolean> = _qaLoading.asStateFlow()

    private val _qaError = MutableStateFlow<String?>(null)
    val qaError: StateFlow<String?> = _qaError.asStateFlow()

    private val _showThemeSheet = MutableStateFlow(false)
    val showThemeSheet: StateFlow<Boolean> = _showThemeSheet.asStateFlow()

    private var searchJob: Job? = null
    private var loadMoreSearchJob: Job? = null
    private var autocompleteJob: Job? = null
    private var searchArtworkDedupJob: Job? = null
    private var autocompleteArtworkDedupJob: Job? = null
    private var discoverMoreJob: Job? = null
    private var lastSearchRawQuery: String? = null
    private var detailJob: Job? = null
    private var bookmarkObserverJob: Job? = null
    private var qaJob: Job? = null
    private var deepDiveJob: Job? = null
    private var deviceOptJob: Job? = null
    private var dealsJob: Job? = null
    private var recJob: Job? = null
    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var communityFeedJob: Job? = null
    private var communityCommentsJob: Job? = null
    private var studioNewsJob: Job? = null
    private var newsReaderJob: Job? = null

    init {
        viewModelScope.launch {
            val localTheme = themePreferences.themeMode.first()
            val localAccent = themePreferences.accentTheme.first()
            val cloudSafeAccent = if (localAccent.isCloudSynced) localAccent else AccentTheme.LIME
            repository.ensureCloudProfile(localTheme, cloudSafeAccent)
                .onFailure { error ->
                    _syncError.value = error.localizedMessage ?: "Failed to initialize cloud profile."
                }
        }
        viewModelScope.launch {
            repository.cloudProfile
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Profile observer error: ${error.message}")
                }
                .collect { profile ->
                    if (profile == null) return@collect
                    ThemeMode.entries.firstOrNull { it.name == profile.themeMode }?.let { mode ->
                        if (mode != themeMode.value) {
                            themePreferences.setThemeMode(mode)
                        }
                    }
                    // Keep locally persisted new palettes / CUSTOM HSV color authoritative on this device
                    val currentLocalAccent = themePreferences.accentTheme.first()
                    if (currentLocalAccent.isCloudSynced) {
                        AccentTheme.entries.firstOrNull { it.name == profile.accentTheme }?.let { accent ->
                            if (accent != currentLocalAccent) {
                                themePreferences.setAccentTheme(accent)
                            }
                        }
                    }
                    if (profile.isPro != isPro.value && !_isUpdatingPro.value) {
                        themePreferences.setProCached(profile.isPro)
                    }
                }
        }
        viewModelScope.launch {
            delay(450)
            val lastVersion = themePreferences.getLastAppliedCacheVersion()
            val shouldForceClear = lastVersion < com.example.data.repository.CACHE_VERSION
            repository.purgeOutdatedArtworkCache(forceClearAll = shouldForceClear)
            if (shouldForceClear) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    onClearImageCache()
                }
                reportedFailedArtworkKeys.clear()
                artworkFallbackAttempts.clear()
                themePreferences.setLastAppliedCacheVersion(com.example.data.repository.CACHE_VERSION)
            }
            attemptedArtworkIds.clear()
            cachePurgeCompleted.value = true
            com.example.data.CuratedCatalog.featuredGames.forEach { game ->
                requestArtwork(game.title, forceRetryMiss = shouldForceClear)
            }
            com.example.data.CuratedCatalog.mobileGames.forEach { game ->
                requestArtwork(game.title, forceRetryMiss = shouldForceClear)
            }
            if (shouldForceClear) {
                recentGames.value.forEach { game ->
                    requestArtwork(game.title, forceRetryMiss = true)
                }
            }
        }
        viewModelScope.launch {
            cachePurgeCompleted.first { it }
            recentGames.collect { list ->
                list.forEach { game -> requestArtwork(game.title) }
            }
        }
        viewModelScope.launch {
            delay(1_500)
            prefetchDiscoverTopGames(_discoverPlatformFilter.value)
        }
        viewModelScope.launch {
            delay(900)
            checkForUpdates(isManual = false)
        }
        observeCommunityFeed()
    }

    fun selectDiscoverSubTab(tab: DiscoverSubTab) {
        _discoverSubTab.value = tab
        if (tab == DiscoverSubTab.STUDIO_NEWS && _studioNewsState.value is StudioNewsUiState.Idle) {
            refreshStudioNews(forceRefresh = false)
        }
    }

    fun selectStudioFilter(key: String?) {
        _activeStudioFilterKey.value = key
    }

    fun toggleFollowStudio(item: StudioFollowItem) {
        viewModelScope.launch {
            val current = followedStudioKeys.value.toMutableSet()
            val removing = item.key in current
            if (removing) {
                current.remove(item.key)
                if (_activeStudioFilterKey.value == item.key) {
                    _activeStudioFilterKey.value = null
                }
            } else {
                if (!isPro.value && current.size >= SubscriptionConfig.FREE_STUDIO_FOLLOW_LIMIT) {
                    openPaywall(
                        "Free plans can follow up to ${SubscriptionConfig.FREE_STUDIO_FOLLOW_LIMIT} studios or games. Upgrade to Ludex Pro for unlimited follows."
                    )
                    return@launch
                }
                current.add(item.key)
            }
            themePreferences.setFollowedStudioKeys(current)
            refreshStudioNews(forceRefresh = false, keysOverride = current)
        }
    }

    fun refreshStudioNews(
        forceRefresh: Boolean = true,
        keysOverride: Set<String>? = null
    ) {
        val service = studioNewsService
        if (service == null) {
            _studioNewsState.value = StudioNewsUiState.Error("Studio news is unavailable right now.")
            return
        }
        val activeKeys = keysOverride ?: followedStudioKeys.value
        val followedItems = StudioCatalog.resolveFollowItems(activeKeys)

        studioNewsJob?.cancel()
        studioNewsJob = viewModelScope.launch {
            if (followedItems.isEmpty()) {
                _studioNewsState.value = StudioNewsUiState.Success(
                    articles = emptyList(),
                    lastUpdatedMillis = System.currentTimeMillis(),
                    isFromCache = false
                )
                return@launch
            }

            if (!forceRefresh) {
                service.loadCachedIfFresh(activeKeys)?.let { cached ->
                    _studioNewsState.value = StudioNewsUiState.Success(
                        articles = cached.articles,
                        lastUpdatedMillis = cached.cachedAtMillis,
                        isFromCache = true
                    )
                    return@launch
                }
            }

            val current = _studioNewsState.value
            if (current is StudioNewsUiState.Success && current.articles.isNotEmpty()) {
                _studioNewsState.value = current.copy(isRefreshing = true, warningMessage = null)
            } else {
                _studioNewsState.value = StudioNewsUiState.Loading
            }

            val result = service.fetchNewsForFollowed(
                followedItems = followedItems,
                forceRefresh = forceRefresh
            )
            result.onSuccess { fetched ->
                _studioNewsState.value = StudioNewsUiState.Success(
                    articles = fetched.articles,
                    lastUpdatedMillis = fetched.cachedAtMillis,
                    isFromCache = fetched.isFromCache
                )
            }.onFailure { err ->
                val message = err.localizedMessage ?: "Could not load studio news."
                if (current is StudioNewsUiState.Success && current.articles.isNotEmpty()) {
                    _studioNewsState.value = current.copy(
                        isRefreshing = false,
                        warningMessage = message
                    )
                } else {
                    _studioNewsState.value = StudioNewsUiState.Error(message)
                }
            }
        }
    }

    fun openNewsArticle(article: StudioNewsArticle) {
        _selectedNewsArticle.value = article
        newsReaderJob?.cancel()
        val service = studioNewsService
        if (service == null) {
            _newsReaderState.value = NewsReaderUiState.Error("Article reader is unavailable right now.")
            return
        }
        _newsReaderState.value = NewsReaderUiState.Loading
        newsReaderJob = viewModelScope.launch {
            val result = service.fetchArticleReaderContent(article)
            result.onSuccess { content ->
                _newsReaderState.value = NewsReaderUiState.Success(content)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _newsReaderState.value = NewsReaderUiState.Error(
                    err.localizedMessage ?: "Could not load full article."
                )
            }
        }
    }

    fun retryNewsArticle() {
        val current = _selectedNewsArticle.value ?: return
        openNewsArticle(current)
    }

    fun closeNewsArticle() {
        newsReaderJob?.cancel()
        newsReaderJob = null
        _selectedNewsArticle.value = null
        _newsReaderState.value = NewsReaderUiState.Idle
    }

    fun observeCommunityFeed() {
        val repo = communityRepository
        if (repo == null) {
            _communityFeedState.value = CommunityFeedUiState.Error("Community is unavailable right now.")
            return
        }
        communityFeedJob?.cancel()
        communityFeedJob = viewModelScope.launch {
            _communityFeedState.value = CommunityFeedUiState.Loading
            repo.observePosts()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val detail = when {
                        firestoreError != null ->
                            "[${firestoreError.code.name}] ${firestoreError.message ?: "Failed to load community feed."}"
                        else -> error.localizedMessage ?: "Failed to load community feed."
                    }
                    Log.w(TAG, "Community feed listener failed: $detail", error)
                    _communityFeedState.value = CommunityFeedUiState.Error(detail)
                }
                .collect { posts ->
                    _communityFeedState.value = CommunityFeedUiState.Success(posts)
                    val openPostId = _activeCommentsPost.value?.id
                    if (openPostId != null) {
                        val updated = posts.firstOrNull { it.id == openPostId }
                        if (updated != null) {
                            _activeCommentsPost.value = updated
                        }
                    }
                }
        }
    }

    fun selectCommunityFilter(filter: CommunityFilter) {
        _communityFilter.value = filter
    }

    fun clearCommunityPublishError() {
        _communityPublishError.value = null
    }

    fun createCommunityPost(
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String? = null,
        clipUrl: String? = null
    ) {
        val repo = communityRepository ?: return
        if (_isPublishingPost.value) return
        viewModelScope.launch {
            _isPublishingPost.value = true
            _communityPublishError.value = null
            val result = repo.createPost(
                authorName = currentUserDisplayName,
                authorPhotoUrl = currentUserPhotoUrl,
                authorIsPro = isPro.value,
                gameTag = gameTag,
                postType = postType,
                rating = rating,
                text = text,
                imageBase64 = imageBase64,
                clipUrl = clipUrl
            )
            _isPublishingPost.value = false
            result.onSuccess {
                _updateMessage.value = "Post published!"
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Failed to publish post."
                _communityPublishError.value = message
                _updateMessage.value = "Could not publish post: $message"
            }
        }
    }

    fun updateCommunityPost(
        postId: String,
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String? = null,
        clipUrl: String? = null
    ) {
        val repo = communityRepository ?: return
        if (_isPublishingPost.value) return
        viewModelScope.launch {
            _isPublishingPost.value = true
            _communityPublishError.value = null
            val result = repo.updatePost(
                postId = postId,
                gameTag = gameTag,
                postType = postType,
                rating = rating,
                text = text,
                imageBase64 = imageBase64,
                clipUrl = clipUrl
            )
            _isPublishingPost.value = false
            result.onSuccess {
                _updateMessage.value = "Post updated!"
            }.onFailure { error ->
                val message = error.localizedMessage ?: "Failed to update post."
                _communityPublishError.value = message
                _updateMessage.value = "Could not update post: $message"
            }
        }
    }

    fun togglePostLike(postId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.toggleLike(postId).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not update like."
            }
        }
    }

    fun openComments(post: CommunityPost) {
        val repo = communityRepository ?: return
        _activeCommentsPost.value = post
        _communityComments.value = emptyList()
        _isCommentsLoading.value = true
        communityCommentsJob?.cancel()
        communityCommentsJob = viewModelScope.launch {
            repo.observeComments(post.id)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    _isCommentsLoading.value = false
                    _syncError.value = firestoreError?.message ?: error.localizedMessage ?: "Failed to load comments."
                }
                .collect { comments ->
                    _communityComments.value = comments
                    _isCommentsLoading.value = false
                }
        }
    }

    fun closeComments() {
        communityCommentsJob?.cancel()
        communityCommentsJob = null
        _activeCommentsPost.value = null
        _communityComments.value = emptyList()
        _isCommentsLoading.value = false
    }

    fun sendComment(text: String) {
        val repo = communityRepository ?: return
        val post = _activeCommentsPost.value ?: return
        if (_isSendingComment.value) return
        viewModelScope.launch {
            _isSendingComment.value = true
            val result = repo.addComment(
                postId = post.id,
                authorName = currentUserDisplayName,
                authorPhotoUrl = currentUserPhotoUrl,
                authorIsPro = isPro.value,
                text = text
            )
            _isSendingComment.value = false
            result.onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not post comment."
            }
        }
    }

    fun deleteCommunityPost(postId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deletePost(postId)
                .onSuccess {
                    if (_activeCommentsPost.value?.id == postId) {
                        closeComments()
                    }
                    _updateMessage.value = "Post deleted."
                }
                .onFailure { error ->
                    _syncError.value = error.localizedMessage ?: "Could not delete post."
                }
        }
    }

    fun deleteCommunityComment(postId: String, commentId: String) {
        val repo = communityRepository ?: return
        viewModelScope.launch {
            repo.deleteComment(postId, commentId)
                .onSuccess {
                    _updateMessage.value = "Comment deleted."
                }
                .onFailure { error ->
                    _syncError.value = error.localizedMessage ?: "Could not delete comment."
                }
        }
    }

    private fun prefetchDiscoverTopGames(filter: PlatformFilter) {
        val topTitles = when (filter) {
            PlatformFilter.MOBILE -> com.example.data.CuratedCatalog.mobileGames.take(3).map { it.title }
            PlatformFilter.ALL, PlatformFilter.PC_CONSOLE ->
                com.example.data.CuratedCatalog.featuredGames.take(3).map { it.title }
        }
        prefetchGameDossiers(topTitles)
    }

    fun prefetchGameDossiers(titles: List<String>) {
        val candidates = titles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { normalizeGameId(it) }
            .take(3)
        if (candidates.isEmpty()) return

        viewModelScope.launch {
            for (title in candidates) {
                val gameId = normalizeGameId(title)
                if (repository.getCachedDossierSync(title) != null) continue
                if (!prefetchedDossierIds.add(gameId)) continue
                dossierPrefetchSemaphore.withPermit {
                    try {
                        if (!repository.hasCachedDossier(title)) {
                            repository.prefetchGameDossier(title)
                        } else {
                            // Warm into memory cache so tapping opens in 0ms
                            repository.prefetchGameDossier(title)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Allow retry later if transient prefetch failed
                        prefetchedDossierIds.remove(gameId)
                        Log.d(TAG, "Background prefetch skipped for $title: ${e.message}")
                    }
                }
            }
        }
    }

    private fun resolvePreviewSummary(title: String): GameSummary? {
        val targetId = normalizeGameId(title)
        val searchItems = (_searchState.value as? SearchUiState.Results)?.items.orEmpty()
        val recItems = (_recommendationsState.value as? RecommendationsUiState.Success)
            ?.items?.map { it.summary }.orEmpty()
        val pools = sequenceOf(
            _autocompleteSuggestions.value,
            searchItems,
            _discoverExtraGames.value,
            recItems,
            recentGames.value,
            com.example.data.CuratedCatalog.featuredGames,
            com.example.data.CuratedCatalog.mobileGames
        )
        for (pool in pools) {
            pool.firstOrNull { normalizeGameId(it.title) == targetId }?.let { return it }
        }
        return null
    }

    fun requestArtwork(title: String, forceRetryMiss: Boolean = false) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val gameId = normalizeGameId(cleanTitle)
        if (!forceRetryMiss && !artworkUrls.value[gameId].isNullOrBlank()) return
        if (forceRetryMiss) {
            attemptedArtworkIds.remove(gameId)
        }
        if (!attemptedArtworkIds.add(gameId)) return

        viewModelScope.launch {
            artworkSemaphore.withPermit {
                try {
                    repository.resolveCoverArtwork(cleanTitle, forceRefresh = forceRetryMiss)
                } catch (e: CancellationException) {
                    attemptedArtworkIds.remove(gameId)
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Cover art fetch failed for '$cleanTitle': ${e.message}")
                }
            }
        }
    }

    fun reportArtworkLoadFailure(title: String, failedUrl: String) {
        val cleanTitle = title.trim()
        val cleanUrl = failedUrl.trim()
        if (cleanTitle.isEmpty() || cleanUrl.isEmpty()) return
        val gameId = normalizeGameId(cleanTitle)
        val failKey = "$gameId::$cleanUrl"
        if (!reportedFailedArtworkKeys.add(failKey)) return

        val attempts = synchronized(artworkFallbackAttempts) {
            val next = (artworkFallbackAttempts[gameId] ?: 0) + 1
            if (next > 5) return
            artworkFallbackAttempts[gameId] = next
            next
        }

        viewModelScope.launch {
            artworkSemaphore.withPermit {
                try {
                    val replacement = repository.resolveFallbackArtwork(cleanTitle, cleanUrl)
                    Log.d(TAG, "Artwork fallback #$attempts for '$cleanTitle' -> ${replacement ?: "none"}")
                } catch (e: CancellationException) {
                    reportedFailedArtworkKeys.remove(failKey)
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Artwork fallback failed for '$cleanTitle': ${e.message}")
                }
            }
        }
    }

    fun clearSyncError() {
        _syncError.value = null
    }

    fun clearUpdateMessage() {
        _updateMessage.value = null
    }

    fun checkForUpdates(isManual: Boolean) {
        val currentState = _updateState.value
        if (currentState is AppUpdateUiState.Downloading) return
        if (currentState is AppUpdateUiState.Checking) return

        updateCheckJob?.cancel()
        updateCheckJob = viewModelScope.launch {
            if (isManual) {
                _updateState.value = AppUpdateUiState.Checking
            }
            val result = repository.fetchAppVersionConfig(preferServer = isManual)
            result.onSuccess { info ->
                if (info != null && info.latestVersionCode > CURRENT_APP_VERSION) {
                    _updateState.value = AppUpdateUiState.UpdateAvailable(info)
                } else {
                    _updateState.value = AppUpdateUiState.Idle
                    if (isManual) {
                        _updateMessage.value = "You are on the latest version!"
                    }
                }
            }.onFailure { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                val detail = when {
                    firestoreError != null ->
                        "[${firestoreError.code.name}] ${firestoreError.message ?: firestoreError.localizedMessage.orEmpty()}".trim()
                    !error.localizedMessage.isNullOrBlank() -> error.localizedMessage!!
                    !error.message.isNullOrBlank() -> error.message!!
                    else -> error::class.java.simpleName
                }
                Log.w(TAG, "Update check failed: $detail", error)
                _updateState.value = AppUpdateUiState.Idle
                if (isManual) {
                    _updateMessage.value = "Update check failed: $detail"
                }
            }
        }
    }

    fun startUpdateDownload(context: Context, info: AppUpdateInfo) {
        val appContext = context.applicationContext
        if (info.directApkUrl.isBlank() || !info.directApkUrl.trim().startsWith("https://", ignoreCase = true)) {
            _updateState.value = AppUpdateUiState.Error(
                info = info,
                message = "Update link is missing or invalid. Please check back later."
            )
            return
        }
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            _updateState.value = AppUpdateUiState.Downloading(
                info = info,
                progress = 0f,
                bytesDownloaded = 0L,
                totalBytes = -1L
            )
            val result = appUpdateService.downloadApk(
                context = appContext,
                apkUrl = info.directApkUrl,
                versionCode = info.latestVersionCode
            ) { progress, downloaded, total ->
                _updateState.value = AppUpdateUiState.Downloading(
                    info = info,
                    progress = progress,
                    bytesDownloaded = downloaded,
                    totalBytes = total
                )
            }
            result.onSuccess { apkFile ->
                _updateState.value = AppUpdateUiState.ReadyToInstall(info = info, apkFile = apkFile)
                triggerApkInstall(appContext, apkFile)
            }.onFailure { error ->
                _updateState.value = AppUpdateUiState.Error(
                    info = info,
                    message = error.localizedMessage ?: "Failed to download the update."
                )
            }
        }
    }

    fun triggerApkInstall(context: Context, apkFile: File) {
        when (val result = appUpdateService.installApk(context.applicationContext, apkFile)) {
            ApkInstallResult.Launched -> Unit
            ApkInstallResult.PermissionSettingsOpened -> {
                _updateMessage.value = "Allow “Install unknown apps” for Ludex, then tap Install Update."
            }
            is ApkInstallResult.Failed -> {
                val info = (_updateState.value as? AppUpdateUiState.ReadyToInstall)?.info
                _updateState.value = AppUpdateUiState.Error(info = info, message = result.message)
            }
        }
    }

    fun dismissUpdateDialog() {
        val current = _updateState.value
        val forceUpdate = when (current) {
            is AppUpdateUiState.UpdateAvailable -> current.info.forceUpdate
            is AppUpdateUiState.Downloading -> current.info.forceUpdate
            is AppUpdateUiState.ReadyToInstall -> current.info.forceUpdate
            is AppUpdateUiState.Error -> current.info?.forceUpdate == true
            AppUpdateUiState.Idle, AppUpdateUiState.Checking -> false
        }
        if (forceUpdate) return
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _updateState.value = AppUpdateUiState.Idle
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
    }

    fun selectSavedFilter(filter: SavedFilter) {
        _savedFilter.value = filter
    }

    fun setShowThemeSheet(show: Boolean) {
        _showThemeSheet.value = show
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
            repository.updateCloudThemeMode(mode).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not sync theme preference."
            }
        }
    }

    fun openPaywall(reason: String? = null) {
        _paywallReason.value = reason
        _showPaywallSheet.value = true
    }

    fun dismissPaywall() {
        _showPaywallSheet.value = false
        _paywallReason.value = null
        _licenseState.value = LicenseActivationState.Idle
    }

    fun clearLicenseStatus() {
        if (_licenseState.value !is LicenseActivationState.Verifying) {
            _licenseState.value = LicenseActivationState.Idle
        }
    }

    fun activateLicenseKey(rawKey: String) {
        if (_licenseState.value is LicenseActivationState.Verifying || _isUpdatingPro.value) return
        viewModelScope.launch {
            _licenseState.value = LicenseActivationState.Verifying
            when (val result = gumroadLicenseService.verifyLicenseKey(rawKey)) {
                is LicenseVerificationResult.Valid -> {
                    val previous = isPro.value
                    _isUpdatingPro.value = true
                    try {
                        themePreferences.setProCached(true)
                        repository.updateCloudIsPro(true)
                            .onSuccess {
                                _licenseState.value = LicenseActivationState.Success(
                                    "Verified! ${result.productName} is now active on your account."
                                )
                                (_detailState.value as? DetailUiState.Success)?.dossier?.let { openDossier ->
                                    loadGameDeals(openDossier.title, platforms = openDossier.platforms)
                                }
                            }
                            .onFailure { error ->
                                themePreferences.setProCached(previous)
                                _licenseState.value = LicenseActivationState.Error(
                                    error.localizedMessage ?: "License verified, but failed to save Pro status. Please retry."
                                )
                            }
                    } finally {
                        _isUpdatingPro.value = false
                    }
                }

                is LicenseVerificationResult.Invalid -> {
                    _licenseState.value = LicenseActivationState.Error(result.message)
                }

                is LicenseVerificationResult.NetworkError -> {
                    _licenseState.value = LicenseActivationState.Error(result.message)
                }
            }
        }
    }

    fun selectAccentTheme(accent: AccentTheme) {
        if (accent.isProOnly && !isPro.value) {
            openPaywall("Custom accent palettes like ${accent.displayName} are included with Ludex Pro.")
            return
        }
        viewModelScope.launch {
            themePreferences.setAccentTheme(accent)
            if (accent.isCloudSynced) {
                repository.updateCloudAccentTheme(accent).onFailure { error ->
                    _syncError.value = error.localizedMessage ?: "Could not sync accent palette."
                }
            }
        }
    }

    fun previewCustomAccent(hue: Float, saturation: Float) {
        if (!isPro.value) return
        _previewCustomAccent.value = hue.coerceIn(0f, 360f) to saturation.coerceIn(0.2f, 1f)
    }

    fun commitCustomAccent(hue: Float, saturation: Float) {
        if (!isPro.value) {
            openPaywall("The custom color picker is included with Ludex Pro.")
            return
        }
        val safeHue = hue.coerceIn(0f, 360f)
        val safeSat = saturation.coerceIn(0.2f, 1f)
        viewModelScope.launch {
            themePreferences.setCustomAccentColor(safeHue, safeSat)
            _previewCustomAccent.value = null
        }
    }

    fun setDarkSurfaceStyle(style: DarkSurfaceStyle) {
        viewModelScope.launch {
            themePreferences.setDarkSurfaceStyle(style)
        }
    }

    fun setCardDensity(density: CardDensity) {
        viewModelScope.launch {
            themePreferences.setCardDensity(density)
        }
    }

    fun setTextScale(scale: TextScaleOption) {
        viewModelScope.launch {
            themePreferences.setTextScale(scale)
        }
    }

    fun selectRecVibe(vibe: String) {
        _selectedRecVibe.value = vibe
    }

    fun generateRecommendations(vibeOverride: String? = null) {
        if (!isPro.value) {
            openPaywall("AI game recommendations are included with Ludex Pro.")
            return
        }
        val vibe = vibeOverride ?: _selectedRecVibe.value
        _selectedRecVibe.value = vibe
        recJob?.cancel()
        recJob = viewModelScope.launch {
            _recommendationsState.value = RecommendationsUiState.Loading
            try {
                val seedTitles = (bookmarkedGames.value.map { it.title } +
                    recentGames.value.map { it.title }).distinct().take(8)
                val items = repository.fetchRecommendations(seedTitles, vibe)
                _recommendationsState.value = RecommendationsUiState.Success(vibe, items)
                items.forEach { requestArtwork(it.summary.title) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Recommendations timed out", e)
                _recommendationsState.value = RecommendationsUiState.Error(
                    "Recommendations timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Recommendations failed", e)
                _recommendationsState.value = RecommendationsUiState.Error(
                    formatAiError(e, "Unable to generate recommendations right now.")
                )
            }
        }
    }

    fun generateDeepDiveGuide(gameTitle: String, isMobileGame: Boolean = false) {
        if (!isPro.value) {
            openPaywall("Deep-dive lore & strategy guides are included with Ludex Pro.")
            return
        }
        val gameId = normalizeGameId(gameTitle)
        deepDiveCache[gameId]?.let { cached ->
            _deepDiveState.value = DeepDiveUiState.Success(cached)
            return
        }
        repository.getCachedGuideSync(gameTitle)?.let { memGuide ->
            deepDiveCache[gameId] = memGuide
            _deepDiveState.value = DeepDiveUiState.Success(memGuide)
            return
        }
        deepDiveJob?.cancel()
        deepDiveJob = viewModelScope.launch {
            _deepDiveState.value = DeepDiveUiState.Loading
            try {
                val resolvedIsMobile = isMobileGame ||
                    ((_detailState.value as? DetailUiState.Success)?.dossier?.isMobileGame() == true)
                val guide = repository.fetchDeepDiveGuide(gameTitle, isMobileGame = resolvedIsMobile)
                deepDiveCache[gameId] = guide
                _deepDiveState.value = DeepDiveUiState.Success(guide)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Deep-dive guide timed out for $gameTitle", e)
                _deepDiveState.value = DeepDiveUiState.Error(
                    "Deep-dive guide timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep-dive guide failed for $gameTitle", e)
                _deepDiveState.value = DeepDiveUiState.Error(
                    formatAiError(e, "Unable to generate deep-dive guide right now.")
                )
            }
        }
    }

    fun toggleSaveGuideOffline(gameTitle: String) {
        if (!isPro.value) {
            openPaywall("Save full AI guides offline for zero-internet access with Ludex Pro.")
            return
        }
        val cleanTitle = gameTitle.trim()
        if (cleanTitle.isEmpty()) return
        val gameId = normalizeGameId(cleanTitle)
        val currentlySaved = gameId in offlineSavedGuideIds.value
        viewModelScope.launch {
            if (currentlySaved) {
                themePreferences.setGuideSavedOffline(gameId, false)
            } else {
                val guide = (_deepDiveState.value as? DeepDiveUiState.Success)?.guide
                    ?: deepDiveCache[gameId]
                    ?: repository.getCachedGuideSync(cleanTitle)
                    ?: repository.getCachedGuide(cleanTitle)
                if (guide != null) {
                    repository.saveGuideOffline(cleanTitle, guide)
                    themePreferences.setGuideSavedOffline(gameId, true)
                } else {
                    _syncError.value = "Generate the AI guide first before saving it offline."
                }
            }
        }
    }

    fun watchAdForAiCoach(activity: Activity) {
        if (isPro.value || _rewardedAdState.value != RewardedAdState.IDLE) return
        StartIoAdManager.loadAndShowRewardedVideo(
            activity = activity,
            onStateChanged = { state -> _rewardedAdState.value = state },
            onRewardEarned = {
                viewModelScope.launch {
                    themePreferences.grantAiCoachAdCredit()
                    _updateMessage.value = "Unlocked 1 free AI Game Coach question!"
                }
            },
            onMessage = { msg -> _updateMessage.value = msg }
        )
    }

    fun watchAdForFpsOptimizer(activity: Activity) {
        if (isPro.value || _rewardedAdState.value != RewardedAdState.IDLE) return
        StartIoAdManager.loadAndShowRewardedVideo(
            activity = activity,
            onStateChanged = { state -> _rewardedAdState.value = state },
            onRewardEarned = {
                viewModelScope.launch {
                    themePreferences.grantFpsOptimizerAdCredit()
                    _updateMessage.value = "Unlocked 1 free FPS Optimizer run!"
                }
            },
            onMessage = { msg -> _updateMessage.value = msg }
        )
    }

    fun optimizeForDevice(deviceName: String) {
        val currentIsPro = isPro.value
        val useAdCredit = !currentIsPro && fpsOptimizerAdCredits.value > 0
        if (!currentIsPro && !useAdCredit) {
            openPaywall("Device FPS & graphics settings optimization is exclusive to Ludex Pro. Watch a short ad for 1 free use or upgrade.")
            return
        }
        val cleanDevice = deviceName.trim()
        val dossier = (_detailState.value as? DetailUiState.Success)?.dossier ?: return
        if (cleanDevice.isEmpty()) return

        deviceOptJob?.cancel()
        deviceOptJob = viewModelScope.launch {
            _deviceOptimizerState.value = DeviceOptimizerUiState.Loading
            try {
                val result = repository.fetchDeviceOptimization(
                    gameTitle = dossier.title,
                    deviceName = cleanDevice,
                    gameGenres = dossier.genres,
                    gamePlatforms = dossier.platforms
                )
                if (useAdCredit) {
                    themePreferences.consumeFpsOptimizerAdCredit()
                }
                _deviceOptimizerState.value = DeviceOptimizerUiState.Success(result)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Device optimization timed out for ${dossier.title} on $cleanDevice", e)
                _deviceOptimizerState.value = DeviceOptimizerUiState.Error(
                    "Settings optimization timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Device optimization failed for ${dossier.title} on $cleanDevice", e)
                _deviceOptimizerState.value = DeviceOptimizerUiState.Error(
                    formatAiError(e, "Unable to optimize settings for $cleanDevice right now.")
                )
            }
        }
    }

    fun loadGameDeals(
        gameTitle: String,
        forceRefresh: Boolean = false,
        platforms: List<String> = emptyList()
    ) {
        if (!isPro.value) return
        val cleanTitle = gameTitle.trim()
        if (cleanTitle.isEmpty()) return
        val gameId = normalizeGameId(cleanTitle)
        if (!forceRefresh) {
            dealsCache[gameId]?.let { cached ->
                _dealsState.value = DealsUiState.Success(cached)
                return
            }
        }
        val resolvedPlatforms = platforms.ifEmpty {
            (_detailState.value as? DetailUiState.Success)
                ?.dossier
                ?.takeIf { normalizeGameId(it.title) == gameId || it.id == gameId }
                ?.platforms
                ?: emptyList()
        }
        dealsJob?.cancel()
        dealsJob = viewModelScope.launch {
            _dealsState.value = DealsUiState.Loading
            try {
                val info = repository.fetchGameDeals(cleanTitle, resolvedPlatforms)
                dealsCache[gameId] = info
                _dealsState.value = DealsUiState.Success(info)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Deals lookup timed out for $cleanTitle", e)
                _dealsState.value = DealsUiState.Error("Store price lookup timed out. Tap to retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deals lookup failed for $cleanTitle", e)
                _dealsState.value = DealsUiState.Error(
                    e.localizedMessage ?: "Unable to fetch store prices right now."
                )
            }
        }
    }

    fun selectCustomList(listName: String) {
        _selectedCustomList.value = listName.ifBlank { "All" }
    }

    fun assignCustomList(gameId: String, listName: String) {
        if (!isPro.value) {
            openPaywall("Organize games into Playing Now, Completed, Wishlist, and Dropped lists with Ludex Pro.")
            return
        }
        viewModelScope.launch {
            repository.setCustomList(gameId, listName).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not update custom list."
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        if (query.isBlank() && _activeGenreChip.value == null) {
            searchJob?.cancel()
            loadMoreSearchJob?.cancel()
            dismissAutocomplete()
            lastSearchRawQuery = null
            _searchState.value = SearchUiState.Idle
            return
        }
        triggerAutocomplete(query, _searchPlatformFilter.value)
    }

    fun dismissAutocomplete() {
        autocompleteJob?.cancel()
        _autocompleteSuggestions.value = emptyList()
        _autocompleteLoading.value = false
    }

    private fun triggerAutocomplete(rawQuery: String, filter: PlatformFilter) {
        autocompleteJob?.cancel()
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) {
            _autocompleteSuggestions.value = emptyList()
            _autocompleteLoading.value = false
            return
        }
        val localMatches = findLocalAutocompleteMatches(trimmed, filter)
            .applyGenreAndSort("All", SearchSortOption.RELEASE_DATE, relevanceQuery = trimmed)
        _autocompleteSuggestions.value = localMatches.take(6)
        ensureUniqueArtworkForList(localMatches.take(6).map { it.title }, isAutocomplete = true)

        autocompleteJob = viewModelScope.launch {
            _autocompleteLoading.value = true
            try {
                delay(300)
                val remoteMatches = repository.fetchAutocompleteSuggestions(trimmed, filter)
                val merged = (remoteMatches + localMatches)
                    .distinctBy { normalizeGameId(it.title) }
                    .applyGenreAndSort("All", SearchSortOption.RELEASE_DATE, relevanceQuery = trimmed)
                    .take(6)
                if (_searchQuery.value.trim().equals(trimmed, ignoreCase = true) &&
                    _searchPlatformFilter.value == filter
                ) {
                    _autocompleteSuggestions.value = merged
                    ensureUniqueArtworkForList(merged.map { it.title }, isAutocomplete = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Autocomplete lookup failed for '$trimmed': ${e.message}")
            } finally {
                _autocompleteLoading.value = false
            }
        }
    }

    /**
     * Resolves artwork sequentially in display order so the top (newest/active) entry claims
     * the primary official artwork first and every subsequent entry in the same search or
     * autocomplete list receives a distinct image URL instead of repeating the same thumbnail.
     */
    private fun ensureUniqueArtworkForList(titles: List<String>, isAutocomplete: Boolean) {
        val cleanTitles = titles
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { normalizeGameId(it) }
        if (cleanTitles.isEmpty()) return

        val job = viewModelScope.launch {
            val reservedUrls = mutableSetOf<String>()
            for (title in cleanTitles) {
                val gameId = normalizeGameId(title)
                attemptedArtworkIds.add(gameId)
                try {
                    val resolved = repository.resolveDistinctArtwork(title, reservedUrls)
                    if (!resolved.isNullOrBlank()) {
                        reservedUrls.add(resolved)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Distinct cover art lookup failed for '$title': ${e.message}")
                }
            }
        }

        if (isAutocomplete) {
            autocompleteArtworkDedupJob?.cancel()
            autocompleteArtworkDedupJob = job
        } else {
            searchArtworkDedupJob?.cancel()
            searchArtworkDedupJob = job
        }
    }

    private fun findLocalAutocompleteMatches(
        query: String,
        filter: PlatformFilter
    ): List<GameSummary> {
        val needle = query.lowercase()
        val pool = (com.example.data.CuratedCatalog.featuredGames +
            com.example.data.CuratedCatalog.mobileGames +
            recentGames.value)
            .distinctBy { normalizeGameId(it.title) }
            .filter { game ->
                when (filter) {
                    PlatformFilter.ALL -> true
                    PlatformFilter.PC_CONSOLE -> !game.isMobileGame()
                    PlatformFilter.MOBILE -> game.isMobileGame()
                }
            }
        val prefixMatches = pool.filter { it.title.lowercase().startsWith(needle) }
        val containsMatches = pool.filter { game ->
            val lowerTitle = game.title.lowercase()
            !lowerTitle.startsWith(needle) && (
                needle in lowerTitle ||
                    needle in game.developer.lowercase() ||
                    needle in game.primaryGenre.lowercase() ||
                    buildAcronym(game.title).startsWith(needle)
                )
        }
        return (prefixMatches + containsMatches).take(6)
    }

    private fun buildAcronym(title: String): String =
        title.split(Regex("[\\s:\\-]+"))
            .mapNotNull { it.firstOrNull()?.lowercaseChar() }
            .joinToString("")

    fun applySearchFilters(genre: String, sort: SearchSortOption) {
        val cleanGenre = genre.ifBlank { "All" }
        _selectedGenreFilter.value = cleanGenre
        _selectedSortOption.value = sort
        val currentState = _searchState.value
        val activeQuery = _searchQuery.value.trim()

        if (currentState is SearchUiState.Results && rawSearchResults.isNotEmpty()) {
            val filtered = rawSearchResults.applyGenreAndSort(
                genreFilter = cleanGenre,
                sortOption = sort,
                relevanceQuery = lastSearchRawQuery ?: currentState.query
            )
            if (filtered.isNotEmpty() || cleanGenre.equals("All", ignoreCase = true)) {
                _searchState.value = currentState.copy(items = filtered)
                return
            }
        }

        if (!cleanGenre.equals("All", ignoreCase = true)) {
            _activeGenreChip.value = cleanGenre
            _searchQuery.value = cleanGenre
            runSearch("genre:$cleanGenre", displayLabel = cleanGenre, platformFilter = _searchPlatformFilter.value)
        } else if (activeQuery.isEmpty()) {
            _activeGenreChip.value = null
            rawSearchResults = emptyList()
            _searchState.value = SearchUiState.Idle
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        loadMoreSearchJob?.cancel()
        searchArtworkDedupJob?.cancel()
        autocompleteArtworkDedupJob?.cancel()
        dismissAutocomplete()
        lastSearchRawQuery = null
        rawSearchResults = emptyList()
        _searchQuery.value = ""
        _activeGenreChip.value = null
        _searchState.value = SearchUiState.Idle
    }

    fun openSearchAndFocus() {
        _activeTab.value = AppTab.SEARCH
    }

    fun selectDiscoverPlatformFilter(filter: PlatformFilter) {
        if (_discoverPlatformFilter.value == filter) return
        _discoverPlatformFilter.value = filter
        discoverMoreJob?.cancel()
        _discoverLoadingMore.value = false
        _discoverLoadMoreError.value = null
        _discoverExtraGames.value = discoverExtraByFilter[filter].orEmpty()
        _discoverHasMore.value = discoverHasMoreByFilter[filter] ?: true
        prefetchDiscoverTopGames(filter)
    }

    fun loadMoreDiscoverGames() {
        if (_discoverLoadingMore.value) return
        val filter = _discoverPlatformFilter.value
        if (discoverHasMoreByFilter[filter] == false) return
        val baseList = when (filter) {
            PlatformFilter.MOBILE -> com.example.data.CuratedCatalog.mobileGames
            PlatformFilter.ALL, PlatformFilter.PC_CONSOLE -> com.example.data.CuratedCatalog.featuredGames
        }
        val currentExtras = discoverExtraByFilter[filter].orEmpty()
        val alreadyShown = baseList + currentExtras
        val alreadyIds = alreadyShown.map { normalizeGameId(it.title) }.toSet()
        val nextPage = (discoverPageByFilter[filter] ?: 1) + 1

        discoverMoreJob?.cancel()
        _discoverLoadingMore.value = true
        _discoverLoadMoreError.value = null
        discoverMoreJob = viewModelScope.launch {
            val accumulated = mutableListOf<GameSummary>()
            val seenIds = alreadyIds.toMutableSet()
            val excludePool = alreadyShown.map { it.title }.toMutableList()
            var attempt = 0
            try {
                while (accumulated.size < LOAD_MORE_BATCH_SIZE && attempt < MAX_LOAD_MORE_REFILL_ATTEMPTS) {
                    val shortExcludes = excludePool.takeLast(SHORT_EXCLUDE_LIMIT)
                    val fetched = try {
                        repository.searchGames(
                            query = "discover:",
                            platformFilter = filter,
                            forceRefresh = true,
                            page = nextPage + attempt,
                            excludeTitles = shortExcludes
                        )
                    } catch (e: CancellationException) {
                        if (accumulated.isNotEmpty() && e is TimeoutCancellationException) break
                        throw e
                    } catch (e: Exception) {
                        if (accumulated.isNotEmpty()) break
                        throw e
                    }
                    val uniqueNew = fetched
                        .distinctBy { normalizeGameId(it.title) }
                        .filter { seenIds.add(normalizeGameId(it.title)) }
                    attempt++
                    if (uniqueNew.isEmpty()) break
                    accumulated.addAll(uniqueNew)
                    excludePool.addAll(uniqueNew.map { it.title })
                }
                val added = accumulated.take(LOAD_MORE_BATCH_SIZE)
                val updatedExtras = currentExtras + added
                val resolvedPage = nextPage + (attempt - 1).coerceAtLeast(0)
                val hasMore = true
                discoverPageByFilter[filter] = resolvedPage
                discoverExtraByFilter[filter] = updatedExtras
                discoverHasMoreByFilter[filter] = hasMore
                if (_discoverPlatformFilter.value == filter) {
                    _discoverExtraGames.value = updatedExtras
                    _discoverHasMore.value = hasMore
                    if (added.isEmpty()) {
                        _discoverLoadMoreError.value = "No new titles returned. Tap to try again."
                    }
                }
                Log.d(TAG, "Discover loadMore page=$resolvedPage filter=$filter added=${added.size}")
                added.forEach { requestArtwork(it.title) }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Load more discover timed out", e)
                if (_discoverPlatformFilter.value == filter) {
                    _discoverLoadMoreError.value = "Request timed out. Tap to retry."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Load more discover failed", e)
                if (_discoverPlatformFilter.value == filter) {
                    _discoverLoadMoreError.value = formatAiError(e, "Could not load more games.")
                }
            } finally {
                if (_discoverPlatformFilter.value == filter) {
                    _discoverLoadingMore.value = false
                }
            }
        }
    }

    fun selectSearchPlatformFilter(filter: PlatformFilter) {
        _searchPlatformFilter.value = filter
        val activeGenre = _activeGenreChip.value
        val currentQuery = _searchQuery.value.trim()
        if (_searchState.value is SearchUiState.Results || _searchState.value is SearchUiState.Error) {
            if (activeGenre != null) {
                runSearch("genre:$activeGenre", displayLabel = activeGenre, platformFilter = filter)
            } else if (currentQuery.isNotEmpty()) {
                runSearch(currentQuery, displayLabel = currentQuery, platformFilter = filter)
            }
        } else if (currentQuery.length >= 2) {
            triggerAutocomplete(currentQuery, filter)
        }
    }

    fun browseByGenre(genre: String) {
        _activeTab.value = AppTab.SEARCH
        dismissAutocomplete()
        _searchQuery.value = genre
        _activeGenreChip.value = genre
        val filter = if (genre.equals("Mobile", ignoreCase = true)) {
            PlatformFilter.MOBILE.also { _searchPlatformFilter.value = it }
        } else {
            _searchPlatformFilter.value
        }
        runSearch("genre:$genre", displayLabel = genre, platformFilter = filter)
    }

    fun submitSearch(rawQuery: String = _searchQuery.value) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        dismissAutocomplete()
        _searchQuery.value = trimmed
        _activeGenreChip.value = null
        runSearch(trimmed, displayLabel = trimmed, platformFilter = _searchPlatformFilter.value)
    }

    private fun runSearch(
        query: String,
        displayLabel: String,
        platformFilter: PlatformFilter = _searchPlatformFilter.value
    ) {
        searchJob?.cancel()
        loadMoreSearchJob?.cancel()
        dismissAutocomplete()
        lastSearchRawQuery = query
        val memHit = repository.getCachedSearchSync(query, platformFilter)
        if (memHit != null) {
            rawSearchResults = memHit
            val displayItems = memHit.applyGenreAndSort(
                genreFilter = _selectedGenreFilter.value,
                sortOption = _selectedSortOption.value,
                relevanceQuery = query
            )
            _searchState.value = SearchUiState.Results(
                query = displayLabel,
                items = displayItems,
                page = 1,
                isLoadingMore = false,
                hasMore = memHit.isNotEmpty(),
                loadMoreError = null
            )
            ensureUniqueArtworkForList(displayItems.map { it.title }, isAutocomplete = false)
            viewModelScope.launch {
                delay(400)
                prefetchGameDossiers(displayItems.take(3).map { it.title })
            }
            return
        }
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading(displayLabel)
            try {
                val results = repository.searchGames(
                    query = query,
                    platformFilter = platformFilter,
                    page = 1
                )
                rawSearchResults = results
                val displayItems = results.applyGenreAndSort(
                    genreFilter = _selectedGenreFilter.value,
                    sortOption = _selectedSortOption.value,
                    relevanceQuery = query
                )
                _searchState.value = SearchUiState.Results(
                    query = displayLabel,
                    items = displayItems,
                    page = 1,
                    isLoadingMore = false,
                    hasMore = results.isNotEmpty(),
                    loadMoreError = null
                )
                ensureUniqueArtworkForList(displayItems.map { it.title }, isAutocomplete = false)
                viewModelScope.launch {
                    delay(400)
                    prefetchGameDossiers(displayItems.take(3).map { it.title })
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Search timed out for $query", e)
                _searchState.value = SearchUiState.Error(
                    displayLabel,
                    "Lookup timed out. Please check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Search failed for $query", e)
                _searchState.value = SearchUiState.Error(
                    displayLabel,
                    formatAiError(e, "Unable to fetch games right now.")
                )
            }
        }
    }

    fun loadMoreSearchResults() {
        val current = _searchState.value as? SearchUiState.Results ?: return
        if (current.isLoadingMore || !current.hasMore) return
        val rawQuery = lastSearchRawQuery ?: current.query
        val filter = _searchPlatformFilter.value
        val nextPage = current.page + 1
        val alreadyPool = if (rawSearchResults.isNotEmpty()) rawSearchResults else current.items
        val alreadyIds = alreadyPool.map { normalizeGameId(it.title) }.toSet()

        loadMoreSearchJob?.cancel()
        _searchState.value = current.copy(isLoadingMore = true, loadMoreError = null)
        loadMoreSearchJob = viewModelScope.launch {
            val accumulated = mutableListOf<GameSummary>()
            val seenIds = alreadyIds.toMutableSet()
            val excludePool = alreadyPool.map { it.title }.toMutableList()
            var attempt = 0
            try {
                while (accumulated.size < LOAD_MORE_BATCH_SIZE && attempt < MAX_LOAD_MORE_REFILL_ATTEMPTS) {
                    val shortExcludes = excludePool.takeLast(SHORT_EXCLUDE_LIMIT)
                    val fetched = try {
                        repository.searchGames(
                            query = rawQuery,
                            platformFilter = filter,
                            forceRefresh = true,
                            page = nextPage + attempt,
                            excludeTitles = shortExcludes
                        )
                    } catch (e: CancellationException) {
                        if (accumulated.isNotEmpty() && e is TimeoutCancellationException) break
                        throw e
                    } catch (e: Exception) {
                        if (accumulated.isNotEmpty()) break
                        throw e
                    }
                    val uniqueNew = fetched
                        .distinctBy { normalizeGameId(it.title) }
                        .filter { seenIds.add(normalizeGameId(it.title)) }
                    attempt++
                    if (uniqueNew.isEmpty()) break
                    accumulated.addAll(uniqueNew)
                    excludePool.addAll(uniqueNew.map { it.title })
                }
                val added = accumulated.take(LOAD_MORE_BATCH_SIZE)
                val resolvedPage = nextPage + (attempt - 1).coerceAtLeast(0)
                val latest = _searchState.value as? SearchUiState.Results ?: return@launch
                if (latest.query == current.query) {
                    val combinedRaw = alreadyPool + added
                    rawSearchResults = combinedRaw
                    val displayItems = combinedRaw.applyGenreAndSort(
                        genreFilter = _selectedGenreFilter.value,
                        sortOption = _selectedSortOption.value,
                        relevanceQuery = rawQuery
                    )
                    _searchState.value = latest.copy(
                        items = displayItems,
                        page = resolvedPage,
                        isLoadingMore = false,
                        hasMore = added.isNotEmpty(),
                        loadMoreError = null
                    )
                    ensureUniqueArtworkForList(displayItems.map { it.title }, isAutocomplete = false)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Load more search timed out for $rawQuery", e)
                val latest = _searchState.value as? SearchUiState.Results ?: return@launch
                if (latest.query == current.query) {
                    _searchState.value = latest.copy(
                        isLoadingMore = false,
                        loadMoreError = "Request timed out. Tap to retry."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Load more search failed for $rawQuery", e)
                val latest = _searchState.value as? SearchUiState.Results ?: return@launch
                if (latest.query == current.query) {
                    _searchState.value = latest.copy(
                        isLoadingMore = false,
                        loadMoreError = formatAiError(e, "Could not load more games.")
                    )
                }
            }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch {
            repository.deleteSearchQuery(query).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Failed to delete search item."
            }
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            repository.clearSearchHistory().onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Failed to clear search history."
            }
        }
    }

    fun openGame(title: String, forceRefresh: Boolean = false, preview: GameSummary? = null) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        dismissAutocomplete()
        _selectedGameTitle.value = cleanTitle
        _selectedGamePreview.value = preview ?: resolvePreviewSummary(cleanTitle)
        _qaMessages.value = emptyList()
        _qaError.value = null
        qaJob?.cancel()
        _qaLoading.value = false

        val initialId = normalizeGameId(cleanTitle)
        deepDiveJob?.cancel()
        deviceOptJob?.cancel()
        dealsJob?.cancel()
        _deviceOptimizerState.value = DeviceOptimizerUiState.Idle

        val memGuide = deepDiveCache[initialId] ?: repository.getCachedGuideSync(cleanTitle)
        if (memGuide != null) {
            deepDiveCache[initialId] = memGuide
            _deepDiveState.value = DeepDiveUiState.Success(memGuide)
        } else {
            _deepDiveState.value = DeepDiveUiState.Idle
            viewModelScope.launch {
                val diskGuide = repository.getCachedGuide(cleanTitle)
                if (diskGuide != null && normalizeGameId(_selectedGameTitle.value.orEmpty()) == initialId) {
                    deepDiveCache[initialId] = diskGuide
                    if (_deepDiveState.value is DeepDiveUiState.Idle) {
                        _deepDiveState.value = DeepDiveUiState.Success(diskGuide)
                    }
                }
            }
        }

        _dealsState.value = dealsCache[initialId]?.let { DealsUiState.Success(it) }
            ?: DealsUiState.Idle
        requestArtwork(cleanTitle, forceRetryMiss = true)
        observeBookmarkForGame(initialId)

        detailJob?.cancel()

        // Fast-path: display in-memory cached dossier on frame 0 with zero shimmer flicker
        if (!forceRefresh) {
            val memDossier = repository.getCachedDossierSync(cleanTitle)
            if (memDossier != null) {
                if (memDossier.id != initialId) {
                    observeBookmarkForGame(memDossier.id)
                }
                _detailState.value = DetailUiState.Success(memDossier.copy(isFromCache = true))
                if (isPro.value) {
                    loadGameDeals(memDossier.title, platforms = memDossier.platforms)
                }
                viewModelScope.launch {
                    try {
                        repository.getGameDossier(cleanTitle, forceRefresh = false)
                        repository.syncViewedGameToCloud(memDossier)
                    } catch (_: Exception) {
                        // Background touch/sync failure should never disrupt instant cached view
                    }
                }
                return
            }
        }

        detailJob = viewModelScope.launch {
            _detailState.value = DetailUiState.Loading(cleanTitle)
            try {
                val dossier = repository.getGameDossier(cleanTitle, forceRefresh = forceRefresh)
                if (dossier.id != initialId) {
                    observeBookmarkForGame(dossier.id)
                }
                _detailState.value = DetailUiState.Success(dossier)
                if (isPro.value) {
                    loadGameDeals(dossier.title, platforms = dossier.platforms)
                }
                // Sync to Firestore asynchronously without blocking detail rendering
                viewModelScope.launch {
                    try {
                        repository.syncViewedGameToCloud(dossier)
                    } catch (_: Exception) {
                        // Best-effort background sync
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Dossier timed out for $cleanTitle", e)
                _detailState.value = DetailUiState.Error(
                    cleanTitle,
                    "Request timed out while compiling $cleanTitle. Tap Retry to try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Dossier failed for $cleanTitle", e)
                _detailState.value = DetailUiState.Error(
                    cleanTitle,
                    formatAiError(e, "Could not load details for $cleanTitle.")
                )
            }
        }
    }

    private fun observeBookmarkForGame(gameId: String) {
        bookmarkObserverJob?.cancel()
        bookmarkObserverJob = viewModelScope.launch {
            bookmarkedGames.collect { list ->
                _isSelectedBookmarked.value = list.any { it.id == gameId }
            }
        }
    }

    fun closeGameDetail() {
        detailJob?.cancel()
        qaJob?.cancel()
        deepDiveJob?.cancel()
        deviceOptJob?.cancel()
        dealsJob?.cancel()
        bookmarkObserverJob?.cancel()
        _selectedGameTitle.value = null
        _selectedGamePreview.value = null
        _detailState.value = DetailUiState.Idle
        _deepDiveState.value = DeepDiveUiState.Idle
        _deviceOptimizerState.value = DeviceOptimizerUiState.Idle
        _dealsState.value = DealsUiState.Idle
        _qaMessages.value = emptyList()
        _qaError.value = null
        _qaLoading.value = false
    }

    fun toggleBookmark(dossier: GameDossier) {
        val targetState = !_isSelectedBookmarked.value
        val alreadyBookmarked = bookmarkedGames.value.any { it.id == dossier.id }
        if (targetState && !isPro.value && !alreadyBookmarked &&
            bookmarkedGames.value.size >= SubscriptionConfig.FREE_BOOKMARK_LIMIT
        ) {
            openPaywall(
                "Free plans include up to ${SubscriptionConfig.FREE_BOOKMARK_LIMIT} bookmarked games. Upgrade to Ludex Pro for unlimited saved games."
            )
            return
        }
        _isSelectedBookmarked.value = targetState
        viewModelScope.launch {
            repository.setBookmark(dossier, targetState)
                .onSuccess { confirmed ->
                    _isSelectedBookmarked.value = confirmed
                }
                .onFailure { error ->
                    _isSelectedBookmarked.value = !targetState
                    _syncError.value = error.localizedMessage ?: "Could not update bookmark."
                }
        }
    }

    fun removeBookmarkById(id: String) {
        viewModelScope.launch {
            repository.removeBookmarkById(id).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not remove bookmark."
            }
        }
    }

    fun clearQaChat() {
        qaJob?.cancel()
        _qaMessages.value = emptyList()
        _qaError.value = null
        _qaLoading.value = false
    }

    fun retryLastQaQuestion() {
        val lastUserQuestion = _qaMessages.value.lastOrNull { it.isUser }?.text ?: return
        if (_qaLoading.value) return
        // Remove trailing unanswered user message so retry doesn't duplicate it
        val trimmed = if (_qaMessages.value.lastOrNull()?.isUser == true) {
            _qaMessages.value.dropLast(1)
        } else {
            _qaMessages.value
        }
        _qaMessages.value = trimmed
        askQuestion(lastUserQuestion)
    }

    fun askQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        val dossier = (_detailState.value as? DetailUiState.Success)?.dossier ?: return
        if (question.isEmpty() || _qaLoading.value) return

        val currentIsPro = isPro.value
        val overDailyLimit = !currentIsPro && aiCoachUsedToday.value >= SubscriptionConfig.FREE_AI_COACH_DAILY_LIMIT
        val useAdCredit = overDailyLimit && aiCoachAdCredits.value > 0
        if (overDailyLimit && !useAdCredit) {
            openPaywall(
                "You've used all ${SubscriptionConfig.FREE_AI_COACH_DAILY_LIMIT} free AI Game Coach questions for today. " +
                    "Watch a short ad for 1 free use or upgrade to Ludex Pro for unlimited questions."
            )
            return
        }

        val priorHistory = _qaMessages.value.map { it.isUser to it.text }
        val userMsg = QaMessage(id = UUID.randomUUID().toString(), isUser = true, text = question)
        val assistantMsgId = UUID.randomUUID().toString()

        _qaError.value = null
        _qaLoading.value = true
        _qaMessages.value = _qaMessages.value + userMsg

        qaJob?.cancel()
        qaJob = viewModelScope.launch {
            try {
                var insertedPlaceholder = false
                val fullText = repository.askAboutGame(
                    gameTitle = dossier.title,
                    question = question,
                    history = priorHistory,
                    gameGenres = dossier.genres,
                    gamePlatforms = dossier.platforms,
                    releaseYear = dossier.releaseYear,
                    isPro = currentIsPro
                ) { partial ->
                    if (!insertedPlaceholder) {
                        insertedPlaceholder = true
                        _qaMessages.value = _qaMessages.value + QaMessage(
                            id = assistantMsgId,
                            isUser = false,
                            text = partial,
                            isPriority = currentIsPro
                        )
                    } else {
                        _qaMessages.value = _qaMessages.value.map { msg ->
                            if (msg.id == assistantMsgId) msg.copy(text = partial) else msg
                        }
                    }
                }
                if (!insertedPlaceholder && fullText.isNotBlank()) {
                    _qaMessages.value = _qaMessages.value + QaMessage(
                        id = assistantMsgId,
                        isUser = false,
                        text = fullText,
                        isPriority = currentIsPro
                    )
                }
                if (fullText.isNotBlank()) {
                    // Only consume quota or ad credit once an answer actually succeeds
                    if (!currentIsPro) {
                        if (useAdCredit) {
                            themePreferences.consumeAiCoachAdCredit()
                        } else {
                            themePreferences.recordAiCoachQuestionAsked()
                        }
                    }
                } else {
                    _qaError.value = "Received an empty answer. Please rephrase your question."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Q&A timed out", e)
                _qaError.value = "Answer timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Q&A failed", e)
                _qaError.value = formatAiError(e, "Failed to answer question.")
            } finally {
                _qaLoading.value = false
            }
        }
    }

    private fun formatAiError(e: Exception, fallback: String): String {
        val raw = (e.localizedMessage ?: e.message).orEmpty().trim()
        val causeMsg = (e.cause?.localizedMessage ?: e.cause?.message).orEmpty().trim()
        val combined = "$raw $causeMsg".lowercase()
        return when {
            "app check" in combined || "attestation" in combined || "403" in combined ->
                "App Check verification was rejected by Firebase AI Logic on this device/build. " +
                    "Because enforcement is server-side, sideloaded APKs or emulators without a registered debug token or valid reCAPTCHA key cannot bypass it."

            raw.equals("Something unexpected happened", ignoreCase = true) && causeMsg.isNotBlank() ->
                causeMsg

            causeMsg.isNotBlank() && raw.isBlank() ->
                causeMsg

            raw.isNotBlank() ->
                if (causeMsg.isNotBlank() && causeMsg != raw && "unexpected" in raw.lowercase()) {
                    "$raw: $causeMsg"
                } else {
                    raw
                }

            else -> fallback
        }
    }

    class Factory(
        private val repository: GameRepository,
        private val themePreferences: ThemePreferences,
        private val currentUserDisplayName: String,
        private val currentUserEmail: String = "",
        private val currentUserPhotoUrl: String? = null,
        private val currentUserId: String = "",
        private val communityRepository: FirestoreCommunityRepository? = null,
        private val studioNewsService: StudioNewsService? = null,
        private val isSignedIn: Boolean = true,
        private val onClearImageCache: () -> Unit = {}
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(LudexViewModel::class.java)) {
                return LudexViewModel(
                    repository = repository,
                    themePreferences = themePreferences,
                    currentUserDisplayName = currentUserDisplayName,
                    currentUserEmail = currentUserEmail,
                    currentUserPhotoUrl = currentUserPhotoUrl,
                    currentUserId = currentUserId,
                    communityRepository = communityRepository,
                    studioNewsService = studioNewsService,
                    isSignedIn = isSignedIn,
                    onClearImageCache = onClearImageCache
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
