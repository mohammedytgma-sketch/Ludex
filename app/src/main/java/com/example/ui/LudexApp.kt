package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.AppTab
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.example.data.ads.RewardedAdState
import com.example.data.remote.AppUpdateUiState
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.LocalArtworkUrls
import com.example.ui.components.LocalReportArtworkFailure
import com.example.ui.components.LocalRequestArtwork
import com.example.ui.components.ProPaywallSheet
import com.example.ui.components.StartIoBannerBar
import com.example.ui.components.ThemeSelectorSheet
import com.example.ui.components.findActivity
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.GameDetailScreen
import com.example.ui.screens.NewsArticleReaderScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SavedScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.LudexAppearance
import com.example.ui.theme.LudexTheme
import com.example.ui.theme.LudexThemeExtras
import com.example.ui.theme.ThemeMode

private data class NavDestination(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TopLevelDestinations = listOf(
    NavDestination(
        tab = AppTab.DISCOVER,
        labelRes = R.string.nav_discover,
        selectedIcon = Icons.Rounded.Explore,
        unselectedIcon = Icons.Outlined.Explore,
        testTag = "nav_discover"
    ),
    NavDestination(
        tab = AppTab.SEARCH,
        labelRes = R.string.nav_search,
        selectedIcon = Icons.Rounded.Search,
        unselectedIcon = Icons.Outlined.Search,
        testTag = "nav_search"
    ),
    NavDestination(
        tab = AppTab.COMMUNITY,
        labelRes = R.string.nav_community,
        selectedIcon = Icons.Rounded.Forum,
        unselectedIcon = Icons.Outlined.Forum,
        testTag = "nav_community"
    ),
    NavDestination(
        tab = AppTab.SAVED,
        labelRes = R.string.nav_saved,
        selectedIcon = Icons.Rounded.Bookmarks,
        unselectedIcon = Icons.Outlined.Bookmarks,
        testTag = "nav_saved"
    ),
    NavDestination(
        tab = AppTab.PROFILE,
        labelRes = R.string.nav_profile,
        selectedIcon = Icons.Rounded.Person,
        unselectedIcon = Icons.Outlined.Person,
        testTag = "nav_profile"
    )
)

@Composable
fun LudexApp(
    viewModel: LudexViewModel,
    onSignOut: () -> Unit
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val savedFilter by viewModel.savedFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val bookmarkedGames by viewModel.bookmarkedGames.collectAsStateWithLifecycle()
    val recentGames by viewModel.recentGames.collectAsStateWithLifecycle()
    val selectedGameTitle by viewModel.selectedGameTitle.collectAsStateWithLifecycle()
    val selectedGamePreview by viewModel.selectedGamePreview.collectAsStateWithLifecycle()
    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
    val isSelectedBookmarked by viewModel.isSelectedBookmarked.collectAsStateWithLifecycle()
    val qaMessages by viewModel.qaMessages.collectAsStateWithLifecycle()
    val qaLoading by viewModel.qaLoading.collectAsStateWithLifecycle()
    val qaError by viewModel.qaError.collectAsStateWithLifecycle()
    val coachRemainingToday by viewModel.aiCoachRemainingToday.collectAsStateWithLifecycle()
    val showThemeSheet by viewModel.showThemeSheet.collectAsStateWithLifecycle()
    val showPaywallSheet by viewModel.showPaywallSheet.collectAsStateWithLifecycle()
    val paywallReason by viewModel.paywallReason.collectAsStateWithLifecycle()
    val licenseState by viewModel.licenseState.collectAsStateWithLifecycle()
    val isPro by viewModel.isPro.collectAsStateWithLifecycle()
    val isUpdatingPro by viewModel.isUpdatingPro.collectAsStateWithLifecycle()
    val selectedAccentTheme by viewModel.selectedAccentTheme.collectAsStateWithLifecycle()
    val deepDiveState by viewModel.deepDiveState.collectAsStateWithLifecycle()
    val deviceOptimizerState by viewModel.deviceOptimizerState.collectAsStateWithLifecycle()
    val offlineSavedGuideIds by viewModel.offlineSavedGuideIds.collectAsStateWithLifecycle()
    val dealsState by viewModel.dealsState.collectAsStateWithLifecycle()
    val selectedCustomList by viewModel.selectedCustomList.collectAsStateWithLifecycle()
    val availableCustomLists by viewModel.availableCustomLists.collectAsStateWithLifecycle()
    val selectedRecVibe by viewModel.selectedRecVibe.collectAsStateWithLifecycle()
    val recommendationsState by viewModel.recommendationsState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    val artworkUrls by viewModel.artworkUrls.collectAsStateWithLifecycle()
    val discoverPlatformFilter by viewModel.discoverPlatformFilter.collectAsStateWithLifecycle()
    val searchPlatformFilter by viewModel.searchPlatformFilter.collectAsStateWithLifecycle()
    val selectedGenreFilter by viewModel.selectedGenreFilter.collectAsStateWithLifecycle()
    val selectedSortOption by viewModel.selectedSortOption.collectAsStateWithLifecycle()
    val autocompleteSuggestions by viewModel.autocompleteSuggestions.collectAsStateWithLifecycle()
    val autocompleteLoading by viewModel.autocompleteLoading.collectAsStateWithLifecycle()
    val discoverExtraGames by viewModel.discoverExtraGames.collectAsStateWithLifecycle()
    val discoverLoadingMore by viewModel.discoverLoadingMore.collectAsStateWithLifecycle()
    val discoverHasMore by viewModel.discoverHasMore.collectAsStateWithLifecycle()
    val discoverLoadMoreError by viewModel.discoverLoadMoreError.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateMessage by viewModel.updateMessage.collectAsStateWithLifecycle()
    val communityFeedState by viewModel.communityFeedState.collectAsStateWithLifecycle()
    val communityFilter by viewModel.communityFilter.collectAsStateWithLifecycle()
    val isPublishingPost by viewModel.isPublishingPost.collectAsStateWithLifecycle()
    val communityPublishError by viewModel.communityPublishError.collectAsStateWithLifecycle()
    val activeCommentsPost by viewModel.activeCommentsPost.collectAsStateWithLifecycle()
    val communityComments by viewModel.communityComments.collectAsStateWithLifecycle()
    val isCommentsLoading by viewModel.isCommentsLoading.collectAsStateWithLifecycle()
    val isSendingComment by viewModel.isSendingComment.collectAsStateWithLifecycle()
    val discoverSubTab by viewModel.discoverSubTab.collectAsStateWithLifecycle()
    val followedStudioKeys by viewModel.followedStudioKeys.collectAsStateWithLifecycle()
    val activeStudioFilterKey by viewModel.activeStudioFilterKey.collectAsStateWithLifecycle()
    val studioNewsState by viewModel.studioNewsState.collectAsStateWithLifecycle()
    val selectedNewsArticle by viewModel.selectedNewsArticle.collectAsStateWithLifecycle()
    val newsReaderState by viewModel.newsReaderState.collectAsStateWithLifecycle()
    val appearance by viewModel.appearance.collectAsStateWithLifecycle()
    val aiCoachAdCredits by viewModel.aiCoachAdCredits.collectAsStateWithLifecycle()
    val fpsOptimizerAdCredits by viewModel.fpsOptimizerAdCredits.collectAsStateWithLifecycle()
    val rewardedAdState by viewModel.rewardedAdState.collectAsStateWithLifecycle()

    val effectiveAccent = if (isPro) selectedAccentTheme else AccentTheme.LIME
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findActivity() }
    val snackbarHostState = remember { SnackbarHostState() }
    val dismissLabel = stringResource(R.string.sync_error_dismiss)

    LaunchedEffect(syncError) {
        val message = syncError ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            actionLabel = dismissLabel,
            duration = SnackbarDuration.Short
        )
        viewModel.clearSyncError()
    }

    LaunchedEffect(updateMessage) {
        val message = updateMessage ?: return@LaunchedEffect
        val duration = if (
            message.length > 45 ||
            message.startsWith("Update check failed", ignoreCase = true) ||
            message.startsWith("Could not publish post", ignoreCase = true) ||
            message.startsWith("Could not update post", ignoreCase = true)
        ) {
            Toast.LENGTH_LONG
        } else {
            Toast.LENGTH_SHORT
        }
        Toast.makeText(context, message, duration).show()
        viewModel.clearUpdateMessage()
    }

    LudexTheme(
        themeMode = themeMode,
        accentTheme = effectiveAccent,
        appearance = appearance
    ) {
        val ext = LudexThemeExtras.colors

        CompositionLocalProvider(
            LocalArtworkUrls provides artworkUrls,
            LocalRequestArtwork provides { title -> viewModel.requestArtwork(title) },
            LocalReportArtworkFailure provides { title, failedUrl ->
                viewModel.reportArtworkLoadFailure(title, failedUrl)
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            AnimatedContent(
                targetState = selectedGameTitle,
                transitionSpec = {
                    if (targetState != null && initialState == null) {
                        (slideInHorizontally(animationSpec = tween(200)) { it / 6 } + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
                    } else if (targetState == null && initialState != null) {
                        fadeIn(tween(150)) togetherWith (slideOutHorizontally(animationSpec = tween(180)) { it / 6 } + fadeOut(tween(120)))
                    } else {
                        fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                    }
                },
                label = "root_screen_transition"
            ) { openTitle ->
                if (openTitle != null) {
                    val activeGameId = (detailState as? com.example.model.DetailUiState.Success)?.dossier?.id
                    val currentCustomList = activeGameId?.let { id ->
                        bookmarkedGames.firstOrNull { it.id == id }?.customList
                    }.orEmpty()
                    GameDetailScreen(
                        titleHint = openTitle,
                        preview = selectedGamePreview,
                        detailState = detailState,
                        isBookmarked = isSelectedBookmarked,
                        isPro = isPro,
                        deepDiveState = deepDiveState,
                        dealsState = dealsState,
                        currentCustomList = currentCustomList,
                        availableCustomLists = availableCustomLists,
                        qaMessages = qaMessages,
                        qaLoading = qaLoading,
                        qaError = qaError,
                        coachRemainingToday = coachRemainingToday,
                        aiCoachAdCredits = aiCoachAdCredits,
                        fpsOptimizerAdCredits = fpsOptimizerAdCredits,
                        isRewardedAdLoading = rewardedAdState != RewardedAdState.IDLE,
                        deviceOptimizerState = deviceOptimizerState,
                        offlineSavedGuideIds = offlineSavedGuideIds,
                        onBack = { viewModel.closeGameDetail() },
                        onRetry = { viewModel.openGame(openTitle, forceRefresh = true) },
                        onRefresh = { viewModel.openGame(openTitle, forceRefresh = true) },
                        onToggleBookmark = { dossier -> viewModel.toggleBookmark(dossier) },
                        onOpenSimilarGame = { similar -> viewModel.openGame(similar) },
                        onGenerateDeepDive = { title -> viewModel.generateDeepDiveGuide(title) },
                        onToggleSaveGuideOffline = { title -> viewModel.toggleSaveGuideOffline(title) },
                        onOptimizeDevice = { device -> viewModel.optimizeForDevice(device) },
                        onWatchAdForCoach = {
                            hostActivity?.let { viewModel.watchAdForAiCoach(it) }
                        },
                        onWatchAdForOptimizer = {
                            hostActivity?.let { viewModel.watchAdForFpsOptimizer(it) }
                        },
                        onRetryDeals = { title -> viewModel.loadGameDeals(title, forceRefresh = true) },
                        onAssignList = { gameId, listName -> viewModel.assignCustomList(gameId, listName) },
                        onUpgradeClick = { viewModel.openPaywall() },
                        onAskQuestion = { q -> viewModel.askQuestion(q) },
                        onRetryLastQuestion = { viewModel.retryLastQaQuestion() },
                        onClearQaChat = { viewModel.clearQaChat() }
                    )
                } else {
                    AnimatedContent(
                        targetState = selectedNewsArticle,
                        transitionSpec = {
                            if (targetState != null && initialState == null) {
                                (slideInHorizontally(animationSpec = tween(200)) { it / 6 } + fadeIn(tween(180))) togetherWith fadeOut(tween(120))
                            } else if (targetState == null && initialState != null) {
                                fadeIn(tween(150)) togetherWith (slideOutHorizontally(animationSpec = tween(180)) { it / 6 } + fadeOut(tween(120)))
                            } else {
                                fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                            }
                        },
                        label = "news_reader_transition"
                    ) { openArticle ->
                        if (openArticle != null) {
                            NewsArticleReaderScreen(
                                article = openArticle,
                                readerState = newsReaderState,
                                onBack = { viewModel.closeNewsArticle() },
                                onRetry = { viewModel.retryNewsArticle() }
                            )
                        } else if (useRail) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                        ) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Spacer(modifier = Modifier.weight(0.2f))
                                TopLevelDestinations.forEach { dest ->
                                    val selected = activeTab == dest.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(dest.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag(dest.testTag)
                                    )
                                }
                                Spacer(modifier = Modifier.weight(1f))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    TabContent(
                                        activeTab = activeTab,
                                        recentGames = recentGames,
                                        bookmarkedGames = bookmarkedGames,
                                        savedFilter = savedFilter,
                                        searchQuery = searchQuery,
                                        searchState = searchState,
                                        recentSearches = recentSearches,
                                        isPro = isPro,
                                        selectedCustomList = selectedCustomList,
                                        availableCustomLists = availableCustomLists,
                                        selectedRecVibe = selectedRecVibe,
                                        recommendationsState = recommendationsState,
                                        discoverPlatformFilter = discoverPlatformFilter,
                                        searchPlatformFilter = searchPlatformFilter,
                                        selectedGenreFilter = selectedGenreFilter,
                                        selectedSortOption = selectedSortOption,
                                        autocompleteSuggestions = autocompleteSuggestions,
                                        autocompleteLoading = autocompleteLoading,
                                        discoverExtraGames = discoverExtraGames,
                                        discoverLoadingMore = discoverLoadingMore,
                                        discoverHasMore = discoverHasMore,
                                        discoverLoadMoreError = discoverLoadMoreError,
                                        themeMode = themeMode,
                                        accentTheme = selectedAccentTheme,
                                        offlineGuideCount = offlineSavedGuideIds.size,
                                        isCheckingForUpdates = updateState is AppUpdateUiState.Checking,
                                        communityFeedState = communityFeedState,
                                        communityFilter = communityFilter,
                                        isPublishingPost = isPublishingPost,
                                        communityPublishError = communityPublishError,
                                        activeCommentsPost = activeCommentsPost,
                                        communityComments = communityComments,
                                        isCommentsLoading = isCommentsLoading,
                                        isSendingComment = isSendingComment,
                                        discoverSubTab = discoverSubTab,
                                        followedStudioKeys = followedStudioKeys,
                                        activeStudioFilterKey = activeStudioFilterKey,
                                        studioNewsState = studioNewsState,
                                        appearance = appearance,
                                        onSignOut = onSignOut,
                                        viewModel = viewModel
                                    )
                                }
                                if (!isPro) {
                                    StartIoBannerBar(isPro = false)
                                }
                            }
                        }
                    } else {
                        Scaffold(
                            containerColor = MaterialTheme.colorScheme.background,
                            contentWindowInsets = WindowInsets.safeDrawing,
                            snackbarHost = {
                                SnackbarHost(hostState = snackbarHostState) { data ->
                                    Snackbar(
                                        snackbarData = data,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        actionColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            bottomBar = {
                                Column {
                                    if (!isPro) {
                                        StartIoBannerBar(isPro = false)
                                    }
                                    HorizontalDivider(color = ext.subtleDivider)
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        windowInsets = WindowInsets.navigationBars,
                                        tonalElevation = 0.dp
                                    ) {
                                        TopLevelDestinations.forEach { dest ->
                                            val selected = activeTab == dest.tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { viewModel.selectTab(dest.tab) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) {
                                                            dest.selectedIcon
                                                        } else {
                                                            dest.unselectedIcon
                                                        },
                                                        contentDescription = stringResource(dest.labelRes)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = stringResource(dest.labelRes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        maxLines = 1
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                                ),
                                                modifier = Modifier.testTag(dest.testTag)
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            TabContent(
                                activeTab = activeTab,
                                recentGames = recentGames,
                                bookmarkedGames = bookmarkedGames,
                                savedFilter = savedFilter,
                                searchQuery = searchQuery,
                                searchState = searchState,
                                recentSearches = recentSearches,
                                isPro = isPro,
                                selectedCustomList = selectedCustomList,
                                availableCustomLists = availableCustomLists,
                                selectedRecVibe = selectedRecVibe,
                                recommendationsState = recommendationsState,
                                discoverPlatformFilter = discoverPlatformFilter,
                                searchPlatformFilter = searchPlatformFilter,
                                selectedGenreFilter = selectedGenreFilter,
                                selectedSortOption = selectedSortOption,
                                autocompleteSuggestions = autocompleteSuggestions,
                                autocompleteLoading = autocompleteLoading,
                                discoverExtraGames = discoverExtraGames,
                                discoverLoadingMore = discoverLoadingMore,
                                discoverHasMore = discoverHasMore,
                                discoverLoadMoreError = discoverLoadMoreError,
                                themeMode = themeMode,
                                accentTheme = selectedAccentTheme,
                                offlineGuideCount = offlineSavedGuideIds.size,
                                isCheckingForUpdates = updateState is AppUpdateUiState.Checking,
                                communityFeedState = communityFeedState,
                                communityFilter = communityFilter,
                                isPublishingPost = isPublishingPost,
                                communityPublishError = communityPublishError,
                                activeCommentsPost = activeCommentsPost,
                                communityComments = communityComments,
                                isCommentsLoading = isCommentsLoading,
                                isSendingComment = isSendingComment,
                                discoverSubTab = discoverSubTab,
                                followedStudioKeys = followedStudioKeys,
                                activeStudioFilterKey = activeStudioFilterKey,
                                studioNewsState = studioNewsState,
                                appearance = appearance,
                                onSignOut = onSignOut,
                                viewModel = viewModel,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                    }
                    }
                }
            }

            if (useRail) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 16.dp)
                )
            }

            if (showThemeSheet) {
                ThemeSelectorSheet(
                    currentMode = themeMode,
                    currentAccent = selectedAccentTheme,
                    appearance = appearance,
                    isPro = isPro,
                    displayName = viewModel.currentUserDisplayName,
                    onSelectMode = { viewModel.setThemeMode(it) },
                    onSelectDarkSurface = { viewModel.setDarkSurfaceStyle(it) },
                    onSelectAccent = { viewModel.selectAccentTheme(it) },
                    onPreviewCustomAccent = { h, s -> viewModel.previewCustomAccent(h, s) },
                    onCommitCustomAccent = { h, s -> viewModel.commitCustomAccent(h, s) },
                    onSelectCardDensity = { viewModel.setCardDensity(it) },
                    onSelectTextScale = { viewModel.setTextScale(it) },
                    onOpenProModal = { viewModel.openPaywall() },
                    onSignOut = onSignOut,
                    onDismiss = { viewModel.setShowThemeSheet(false) }
                )
            }

            if (showPaywallSheet) {
                ProPaywallSheet(
                    isPro = isPro,
                    reasonMessage = paywallReason,
                    isUpdatingPro = isUpdatingPro,
                    licenseState = licenseState,
                    onActivateLicense = { key -> viewModel.activateLicenseKey(key) },
                    onClearLicenseState = { viewModel.clearLicenseStatus() },
                    onDismiss = { viewModel.dismissPaywall() }
                )
            }

            if (updateState !is AppUpdateUiState.Idle && updateState !is AppUpdateUiState.Checking) {
                AppUpdateDialog(
                    state = updateState,
                    onDownloadClick = { info -> viewModel.startUpdateDownload(context, info) },
                    onInstallClick = { _, apkFile -> viewModel.triggerApkInstall(context, apkFile) },
                    onDismiss = { viewModel.dismissUpdateDialog() }
                )
            }
        }
        }
    }
}

@Composable
private fun TabContent(
    activeTab: AppTab,
    recentGames: List<com.example.model.GameSummary>,
    bookmarkedGames: List<com.example.model.GameSummary>,
    savedFilter: com.example.model.SavedFilter,
    searchQuery: String,
    searchState: com.example.model.SearchUiState,
    recentSearches: List<String>,
    isPro: Boolean,
    selectedCustomList: String,
    availableCustomLists: List<String>,
    selectedRecVibe: String,
    recommendationsState: com.example.model.RecommendationsUiState,
    discoverPlatformFilter: com.example.model.PlatformFilter,
    searchPlatformFilter: com.example.model.PlatformFilter,
    selectedGenreFilter: String,
    selectedSortOption: com.example.model.SearchSortOption,
    autocompleteSuggestions: List<com.example.model.GameSummary>,
    autocompleteLoading: Boolean,
    discoverExtraGames: List<com.example.model.GameSummary>,
    discoverLoadingMore: Boolean,
    discoverHasMore: Boolean,
    discoverLoadMoreError: String?,
    themeMode: ThemeMode,
    accentTheme: AccentTheme,
    offlineGuideCount: Int,
    isCheckingForUpdates: Boolean,
    communityFeedState: com.example.data.remote.CommunityFeedUiState,
    communityFilter: com.example.data.remote.CommunityFilter,
    isPublishingPost: Boolean,
    communityPublishError: String?,
    activeCommentsPost: com.example.data.remote.CommunityPost?,
    communityComments: List<com.example.data.remote.CommunityComment>,
    isCommentsLoading: Boolean,
    isSendingComment: Boolean,
    discoverSubTab: com.example.data.remote.DiscoverSubTab,
    followedStudioKeys: Set<String>,
    activeStudioFilterKey: String?,
    studioNewsState: com.example.data.remote.StudioNewsUiState,
    appearance: LudexAppearance,
    onSignOut: () -> Unit,
    viewModel: LudexViewModel,
    modifier: Modifier = Modifier
) {
    val savedSeedTitles = remember(bookmarkedGames, recentGames) {
        (bookmarkedGames.map { it.title } + recentGames.map { it.title }).distinct().take(5)
    }
    AnimatedContent(
        targetState = activeTab,
        transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
        label = "tab_content_transition",
        modifier = modifier
    ) { tab ->
        when (tab) {
            AppTab.DISCOVER -> DiscoverScreen(
                recentGames = recentGames,
                isPro = isPro,
                selectedRecVibe = selectedRecVibe,
                recommendationsState = recommendationsState,
                platformFilter = discoverPlatformFilter,
                onSelectPlatformFilter = { viewModel.selectDiscoverPlatformFilter(it) },
                savedSeedTitles = savedSeedTitles,
                extraGames = discoverExtraGames,
                isLoadingMore = discoverLoadingMore,
                hasMore = discoverHasMore,
                loadMoreError = discoverLoadMoreError,
                onShowMoreClick = { viewModel.loadMoreDiscoverGames() },
                onSearchClick = { viewModel.openSearchAndFocus() },
                onGameClick = { title -> viewModel.openGame(title) },
                onGenreClick = { genre -> viewModel.browseByGenre(genre) },
                onThemeButtonClick = { viewModel.setShowThemeSheet(true) },
                onUpgradeClick = { viewModel.openPaywall() },
                onSelectRecVibe = { viewModel.selectRecVibe(it) },
                onGenerateRecommendations = { viewModel.generateRecommendations() },
                discoverSubTab = discoverSubTab,
                onSelectSubTab = { viewModel.selectDiscoverSubTab(it) },
                followedStudioKeys = followedStudioKeys,
                activeStudioFilterKey = activeStudioFilterKey,
                studioNewsState = studioNewsState,
                bookmarkedGames = bookmarkedGames,
                onSelectStudioFilter = { viewModel.selectStudioFilter(it) },
                onToggleFollowStudio = { viewModel.toggleFollowStudio(it) },
                onRefreshStudioNews = { viewModel.refreshStudioNews(forceRefresh = true) },
                onOpenNewsArticle = { article -> viewModel.openNewsArticle(article) }
            )

            AppTab.SEARCH -> SearchScreen(
                query = searchQuery,
                searchState = searchState,
                recentSearches = recentSearches,
                platformFilter = searchPlatformFilter,
                selectedGenre = selectedGenreFilter,
                selectedSort = selectedSortOption,
                onApplyFilters = { genre, sort -> viewModel.applySearchFilters(genre, sort) },
                autocompleteSuggestions = autocompleteSuggestions,
                autocompleteLoading = autocompleteLoading,
                onSuggestionClick = { game -> viewModel.openGame(game.title, preview = game) },
                onLoadMoreClick = { viewModel.loadMoreSearchResults() },
                onSelectPlatformFilter = { viewModel.selectSearchPlatformFilter(it) },
                onQueryChange = { viewModel.updateSearchQuery(it) },
                onSubmitSearch = { viewModel.submitSearch(it) },
                onClearSearch = { viewModel.clearSearch() },
                onDirectLookup = { viewModel.openGame(it) },
                onGameClick = { viewModel.openGame(it) },
                onDeleteHistoryItem = { viewModel.deleteSearchHistoryItem(it) },
                onClearHistory = { viewModel.clearSearchHistory() }
            )

            AppTab.COMMUNITY -> CommunityScreen(
                feedState = communityFeedState,
                selectedFilter = communityFilter,
                currentUserId = viewModel.currentUserId,
                isAdmin = viewModel.isCommunityAdmin,
                isPublishing = isPublishingPost,
                publishError = communityPublishError,
                activeCommentsPost = activeCommentsPost,
                comments = communityComments,
                isCommentsLoading = isCommentsLoading,
                isSendingComment = isSendingComment,
                onSelectFilter = { viewModel.selectCommunityFilter(it) },
                onCreatePost = { gameTag, postType, rating, text, imageBase64, clipUrl ->
                    viewModel.createCommunityPost(
                        gameTag = gameTag,
                        postType = postType,
                        rating = rating,
                        text = text,
                        imageBase64 = imageBase64,
                        clipUrl = clipUrl
                    )
                },
                onUpdatePost = { postId, gameTag, postType, rating, text, imageBase64, clipUrl ->
                    viewModel.updateCommunityPost(
                        postId = postId,
                        gameTag = gameTag,
                        postType = postType,
                        rating = rating,
                        text = text,
                        imageBase64 = imageBase64,
                        clipUrl = clipUrl
                    )
                },
                onClearPublishError = { viewModel.clearCommunityPublishError() },
                onToggleLike = { postId -> viewModel.togglePostLike(postId) },
                onOpenComments = { post -> viewModel.openComments(post) },
                onCloseComments = { viewModel.closeComments() },
                onSendComment = { text -> viewModel.sendComment(text) },
                onDeletePost = { postId -> viewModel.deleteCommunityPost(postId) },
                onDeleteComment = { postId, commentId ->
                    viewModel.deleteCommunityComment(postId, commentId)
                },
                onGameTagClick = { tag -> viewModel.openGame(tag) },
                onRetryFeed = { viewModel.observeCommunityFeed() }
            )

            AppTab.SAVED -> SavedScreen(
                filter = savedFilter,
                bookmarkedGames = bookmarkedGames,
                historyGames = recentGames,
                isPro = isPro,
                selectedCustomList = selectedCustomList,
                availableCustomLists = availableCustomLists,
                onFilterChange = { viewModel.selectSavedFilter(it) },
                onSelectCustomList = { viewModel.selectCustomList(it) },
                onAssignList = { gameId, listName -> viewModel.assignCustomList(gameId, listName) },
                onGameClick = { viewModel.openGame(it) },
                onRemoveBookmark = { id -> viewModel.removeBookmarkById(id) },
                onExploreClick = { viewModel.selectTab(AppTab.DISCOVER) },
                onUpgradeClick = { viewModel.openPaywall() }
            )

            AppTab.PROFILE -> ProfileScreen(
                isSignedIn = viewModel.isSignedIn,
                displayName = viewModel.currentUserDisplayName,
                email = viewModel.currentUserEmail,
                photoUrl = viewModel.currentUserPhotoUrl,
                isPro = isPro,
                bookmarkedGames = bookmarkedGames,
                historyGames = recentGames,
                availableCustomLists = availableCustomLists,
                themeMode = themeMode,
                accentTheme = accentTheme,
                onSelectThemeMode = { viewModel.setThemeMode(it) },
                onOpenThemeSheet = { viewModel.setShowThemeSheet(true) },
                onOpenProModal = { viewModel.openPaywall() },
                onOpenSavedTab = {
                    viewModel.selectSavedFilter(com.example.model.SavedFilter.BOOKMARKS)
                    viewModel.selectCustomList("All")
                    viewModel.selectTab(AppTab.SAVED)
                },
                onOpenSavedList = { listName ->
                    viewModel.selectSavedFilter(com.example.model.SavedFilter.BOOKMARKS)
                    viewModel.selectCustomList(listName)
                    viewModel.selectTab(AppTab.SAVED)
                },
                onOpenHistoryTab = {
                    viewModel.selectSavedFilter(com.example.model.SavedFilter.HISTORY)
                    viewModel.selectTab(AppTab.SAVED)
                },
                offlineGuideCount = offlineGuideCount,
                isCheckingForUpdates = isCheckingForUpdates,
                onCheckForUpdates = { viewModel.checkForUpdates(isManual = true) },
                appearance = appearance,
                onSignOut = onSignOut
            )
        }
    }
}
