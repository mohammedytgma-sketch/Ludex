package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.SubscriptionConfig
import com.example.data.local.ThemePreferences
import com.example.data.remote.GumroadLicenseService
import com.example.data.remote.LicenseVerificationResult
import com.example.data.repository.GameRepository
import com.example.model.AppTab
import com.example.model.DealsUiState
import com.example.model.DeepDiveUiState
import com.example.model.DetailUiState
import com.example.model.GameDealsInfo
import com.example.model.GameDeepDiveGuide
import com.example.model.GameDossier
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.QaMessage
import com.example.model.RecommendationsUiState
import com.example.model.SavedFilter
import com.example.model.SearchUiState
import com.example.model.isMobileGame
import com.example.model.normalizeGameId
import com.example.ui.components.DefaultCustomLists
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ThemeMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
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
    private val gumroadLicenseService: GumroadLicenseService = GumroadLicenseService()
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themePreferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DARK)

    val selectedAccentTheme: StateFlow<AccentTheme> = themePreferences.accentTheme
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccentTheme.LIME)

    val isPro: StateFlow<Boolean> = themePreferences.isProCached
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _isUpdatingPro = MutableStateFlow(false)
    val isUpdatingPro: StateFlow<Boolean> = _isUpdatingPro.asStateFlow()

    private val _showPaywallSheet = MutableStateFlow(false)
    val showPaywallSheet: StateFlow<Boolean> = _showPaywallSheet.asStateFlow()

    private val _paywallReason = MutableStateFlow<String?>(null)
    val paywallReason: StateFlow<String?> = _paywallReason.asStateFlow()

    private val _licenseState = MutableStateFlow<LicenseActivationState>(LicenseActivationState.Idle)
    val licenseState: StateFlow<LicenseActivationState> = _licenseState.asStateFlow()

    private val _deepDiveState = MutableStateFlow<DeepDiveUiState>(DeepDiveUiState.Idle)
    val deepDiveState: StateFlow<DeepDiveUiState> = _deepDiveState.asStateFlow()

    private val deepDiveCache = mutableMapOf<String, GameDeepDiveGuide>()

    private val _dealsState = MutableStateFlow<DealsUiState>(DealsUiState.Idle)
    val dealsState: StateFlow<DealsUiState> = _dealsState.asStateFlow()

    private val dealsCache = mutableMapOf<String, GameDealsInfo>()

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
                .filter { it.isNotEmpty() }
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

    private val _discoverPlatformFilter = MutableStateFlow(PlatformFilter.ALL)
    val discoverPlatformFilter: StateFlow<PlatformFilter> = _discoverPlatformFilter.asStateFlow()

    private val _searchPlatformFilter = MutableStateFlow(PlatformFilter.ALL)
    val searchPlatformFilter: StateFlow<PlatformFilter> = _searchPlatformFilter.asStateFlow()

    private val _selectedGameTitle = MutableStateFlow<String?>(null)
    val selectedGameTitle: StateFlow<String?> = _selectedGameTitle.asStateFlow()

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
    private var detailJob: Job? = null
    private var bookmarkObserverJob: Job? = null
    private var qaJob: Job? = null
    private var deepDiveJob: Job? = null
    private var dealsJob: Job? = null
    private var recJob: Job? = null

    init {
        viewModelScope.launch {
            val localTheme = themePreferences.themeMode.first()
            val localAccent = themePreferences.accentTheme.first()
            repository.ensureCloudProfile(localTheme, localAccent)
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
                    AccentTheme.entries.firstOrNull { it.name == profile.accentTheme }?.let { accent ->
                        if (accent != selectedAccentTheme.value) {
                            themePreferences.setAccentTheme(accent)
                        }
                    }
                    if (profile.isPro != isPro.value && !_isUpdatingPro.value) {
                        themePreferences.setProCached(profile.isPro)
                    }
                }
        }
        viewModelScope.launch {
            com.example.data.CuratedCatalog.featuredGames.forEach { game ->
                requestArtwork(game.title)
            }
            com.example.data.CuratedCatalog.mobileGames.forEach { game ->
                requestArtwork(game.title)
            }
        }
        viewModelScope.launch {
            recentGames.collect { list ->
                list.forEach { game -> requestArtwork(game.title) }
            }
        }
    }

    fun requestArtwork(title: String) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        val gameId = normalizeGameId(cleanTitle)
        if (!artworkUrls.value[gameId].isNullOrBlank()) return
        if (!attemptedArtworkIds.add(gameId)) return

        viewModelScope.launch {
            artworkSemaphore.withPermit {
                try {
                    repository.resolveCoverArtwork(cleanTitle)
                } catch (e: CancellationException) {
                    attemptedArtworkIds.remove(gameId)
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Cover art fetch failed for '$cleanTitle': ${e.message}")
                }
            }
        }
    }

    fun clearSyncError() {
        _syncError.value = null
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
                                    loadGameDeals(openDossier.title)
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
            repository.updateCloudAccentTheme(accent).onFailure { error ->
                _syncError.value = error.localizedMessage ?: "Could not sync accent palette."
            }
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

    fun loadGameDeals(gameTitle: String, forceRefresh: Boolean = false) {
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
        dealsJob?.cancel()
        dealsJob = viewModelScope.launch {
            _dealsState.value = DealsUiState.Loading
            try {
                val info = repository.fetchGameDeals(cleanTitle)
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
            openPaywall("Custom lists like Wishlist, Playing, and Completed are included with Ludex Pro.")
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
            _searchState.value = SearchUiState.Idle
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _activeGenreChip.value = null
        _searchState.value = SearchUiState.Idle
    }

    fun openSearchAndFocus() {
        _activeTab.value = AppTab.SEARCH
    }

    fun selectDiscoverPlatformFilter(filter: PlatformFilter) {
        _discoverPlatformFilter.value = filter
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
        }
    }

    fun browseByGenre(genre: String) {
        _activeTab.value = AppTab.SEARCH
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
        searchJob = viewModelScope.launch {
            _searchState.value = SearchUiState.Loading(displayLabel)
            try {
                val results = repository.searchGames(query, platformFilter = platformFilter)
                _searchState.value = SearchUiState.Results(displayLabel, results)
                results.forEach { game -> requestArtwork(game.title) }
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

    fun openGame(title: String, forceRefresh: Boolean = false) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        _selectedGameTitle.value = cleanTitle
        _qaMessages.value = emptyList()
        _qaError.value = null
        qaJob?.cancel()
        _qaLoading.value = false

        val initialId = normalizeGameId(cleanTitle)
        deepDiveJob?.cancel()
        dealsJob?.cancel()
        _deepDiveState.value = deepDiveCache[initialId]?.let { DeepDiveUiState.Success(it) }
            ?: DeepDiveUiState.Idle
        _dealsState.value = dealsCache[initialId]?.let { DealsUiState.Success(it) }
            ?: DealsUiState.Idle
        requestArtwork(cleanTitle)
        observeBookmarkForGame(initialId)

        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailState.value = DetailUiState.Loading(cleanTitle)
            try {
                val dossier = repository.getGameDossier(cleanTitle, forceRefresh = forceRefresh)
                if (dossier.id != initialId) {
                    observeBookmarkForGame(dossier.id)
                }
                _detailState.value = DetailUiState.Success(dossier)
                if (isPro.value) {
                    loadGameDeals(dossier.title)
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
        dealsJob?.cancel()
        bookmarkObserverJob?.cancel()
        _selectedGameTitle.value = null
        _detailState.value = DetailUiState.Idle
        _deepDiveState.value = DeepDiveUiState.Idle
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

    fun askQuestion(rawQuestion: String) {
        val question = rawQuestion.trim()
        val dossier = (_detailState.value as? DetailUiState.Success)?.dossier ?: return
        if (question.isEmpty() || _qaLoading.value) return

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
                    history = priorHistory
                ) { partial ->
                    if (!insertedPlaceholder) {
                        insertedPlaceholder = true
                        _qaMessages.value = _qaMessages.value + QaMessage(
                            id = assistantMsgId,
                            isUser = false,
                            text = partial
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
                        text = fullText
                    )
                } else if (fullText.isBlank()) {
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
        val raw = e.localizedMessage ?: e.message.orEmpty()
        val lower = raw.lowercase()
        return if ("app check" in lower || "attestation" in lower || "403" in lower) {
            "App Check verification was rejected by Firebase AI Logic on this device/build. " +
                "Because enforcement is server-side, sideloaded APKs or emulators without a registered debug token or valid reCAPTCHA key cannot bypass it."
        } else {
            raw.ifBlank { fallback }
        }
    }

    class Factory(
        private val repository: GameRepository,
        private val themePreferences: ThemePreferences,
        private val currentUserDisplayName: String,
        private val currentUserEmail: String = "",
        private val currentUserPhotoUrl: String? = null,
        private val isSignedIn: Boolean = true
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
                    isSignedIn = isSignedIn
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
