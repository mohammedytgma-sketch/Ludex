package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.CuratedCatalog
import com.example.data.remote.DiscoverSubTab
import com.example.data.remote.StudioCatalog
import com.example.data.remote.StudioFollowItem
import com.example.data.remote.StudioNewsArticle
import com.example.data.remote.StudioNewsUiState
import com.example.model.GameSummary
import com.example.model.PlatformFilter
import com.example.model.RecommendationsUiState
import com.example.model.SearchSortOption
import com.example.model.applyGenreAndSort
import com.example.model.isMobileGame
import com.example.model.normalizeGameId
import com.example.ui.components.DiscoverTopSwitcher
import com.example.ui.components.FollowStudiosSheet
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.GameSummaryCard
import com.example.ui.components.PillTag
import com.example.ui.components.PlatformFilterBar
import com.example.ui.components.PrefetchCoverArtwork
import com.example.ui.components.ProHeaderButton
import com.example.ui.components.ProRecommendationsSection
import com.example.ui.components.ScoreTagPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.StudioFollowingChipBar
import com.example.ui.components.StudioNewsArticleCard
import com.example.ui.components.StudioNewsHeaderRow
import com.example.ui.theme.LudexThemeExtras

@Composable
fun DiscoverScreen(
    recentGames: List<GameSummary>,
    isPro: Boolean,
    selectedRecVibe: String,
    recommendationsState: RecommendationsUiState,
    onSearchClick: () -> Unit,
    onGameClick: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onThemeButtonClick: () -> Unit,
    onUpgradeClick: () -> Unit,
    onSelectRecVibe: (String) -> Unit,
    onGenerateRecommendations: () -> Unit,
    platformFilter: PlatformFilter = PlatformFilter.ALL,
    onSelectPlatformFilter: (PlatformFilter) -> Unit = {},
    savedSeedTitles: List<String> = emptyList(),
    extraGames: List<GameSummary> = emptyList(),
    isLoadingMore: Boolean = false,
    hasMore: Boolean = true,
    loadMoreError: String? = null,
    onShowMoreClick: () -> Unit = {},
    discoverSubTab: DiscoverSubTab = DiscoverSubTab.EXPLORE_GAMES,
    onSelectSubTab: (DiscoverSubTab) -> Unit = {},
    followedStudioKeys: Set<String> = emptySet(),
    activeStudioFilterKey: String? = null,
    studioNewsState: StudioNewsUiState = StudioNewsUiState.Idle,
    bookmarkedGames: List<GameSummary> = emptyList(),
    onSelectStudioFilter: (String?) -> Unit = {},
    onToggleFollowStudio: (StudioFollowItem) -> Unit = {},
    onRefreshStudioNews: () -> Unit = {},
    onOpenNewsArticle: (StudioNewsArticle) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    var showFollowSheet by remember { mutableStateOf(false) }
    val followedItems = remember(followedStudioKeys) {
        StudioCatalog.resolveFollowItems(followedStudioKeys)
    }
    val filteredRecent = when (platformFilter) {
        PlatformFilter.ALL -> recentGames
        PlatformFilter.PC_CONSOLE -> recentGames.filter { !it.isMobileGame() }
        PlatformFilter.MOBILE -> recentGames.filter { it.isMobileGame() }
    }
    val featured = when (platformFilter) {
        PlatformFilter.MOBILE -> CuratedCatalog.mobileGames.take(6)
        PlatformFilter.ALL, PlatformFilter.PC_CONSOLE -> CuratedCatalog.featuredGames.take(5)
    }
    val mobileHits = CuratedCatalog.mobileGames.take(6)
    val topRated = remember(platformFilter, extraGames) {
        val base = when (platformFilter) {
            PlatformFilter.MOBILE -> CuratedCatalog.mobileGames
            PlatformFilter.ALL, PlatformFilter.PC_CONSOLE -> CuratedCatalog.featuredGames
        }.applyGenreAndSort("All", SearchSortOption.MOST_POPULAR)
        (base + extraGames).distinctBy { normalizeGameId(it.title) }
    }

    val listState = rememberLazyListState()
    val headerSectionCount = remember(filteredRecent.isNotEmpty(), platformFilter) {
        var count = 5 // hero + featured + recommendations + genres + section header
        if (filteredRecent.isNotEmpty()) count += 1
        if (platformFilter == PlatformFilter.ALL) count += 1
        count
    }
    val upcomingTitles by remember(topRated, featured, mobileHits, headerSectionCount) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val nextTopStart = (lastVisible - headerSectionCount + 1).coerceAtLeast(0)
            val nextTopTitles = topRated
                .drop(nextTopStart)
                .take(6)
                .map { it.title }
            val carouselTitles = (featured.take(5) + mobileHits.take(4)).map { it.title }
            (carouselTitles + nextTopTitles).distinct()
        }
    }
    PrefetchCoverArtwork(titles = upcomingTitles)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    // Minimal top brand bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ProHeaderButton(
                                isPro = isPro,
                                onClick = onUpgradeClick
                            )
                            IconButton(
                                onClick = onThemeButtonClick,
                                modifier = Modifier.testTag("discover_theme_button")
                            ) {
                                Icon(
                                    imageVector = if (ext.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = stringResource(R.string.theme_toggle_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Clean top switcher between Explore Games and Studio News
                    DiscoverTopSwitcher(
                        selectedTab = discoverSubTab,
                        onSelectTab = onSelectSubTab
                    )

                    if (discoverSubTab == DiscoverSubTab.EXPLORE_GAMES) {
                        Spacer(modifier = Modifier.height(14.dp))
                        // Editorial Hero Banner with generated artwork
                        HeroBannerCard(onSearchClick = onSearchClick)
                        Spacer(modifier = Modifier.height(14.dp))
                        PlatformFilterBar(
                            selected = platformFilter,
                            onSelect = onSelectPlatformFilter,
                            tagPrefix = "discover_filter"
                        )
                    }
                }
            }

            if (discoverSubTab == DiscoverSubTab.STUDIO_NEWS) {
                item(key = "studio_following_bar") {
                    StudioFollowingChipBar(
                        followedItems = followedItems,
                        activeFilterKey = activeStudioFilterKey,
                        isPro = isPro,
                        onSelectFilterKey = onSelectStudioFilter,
                        onOpenFollowManager = { showFollowSheet = true }
                    )
                }

                item(key = "studio_news_header") {
                    StudioNewsHeaderRow(
                        state = studioNewsState,
                        onRefreshClick = onRefreshStudioNews
                    )
                }

                if (followedItems.isEmpty()) {
                    item(key = "studio_news_empty_follows") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 36.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = stringResource(R.string.studio_news_empty_follows_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = stringResource(R.string.studio_news_empty_follows_body),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = { showFollowSheet = true },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("studio_news_empty_follow_cta")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.studio_news_follow_button),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    when (studioNewsState) {
                        StudioNewsUiState.Idle, StudioNewsUiState.Loading -> {
                            item(key = "studio_news_loading") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 56.dp, horizontal = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = stringResource(R.string.studio_news_loading),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        is StudioNewsUiState.Error -> {
                            item(key = "studio_news_error") {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ext.hairlineBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = studioNewsState.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Button(
                                            onClick = onRefreshStudioNews,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Text(stringResource(R.string.search_retry))
                                        }
                                    }
                                }
                            }
                        }

                        is StudioNewsUiState.Success -> {
                            val filteredArticles = if (activeStudioFilterKey == null) {
                                studioNewsState.articles
                            } else {
                                studioNewsState.articles.filter { it.studioKey == activeStudioFilterKey }
                            }
                            if (!studioNewsState.warningMessage.isNullOrBlank()) {
                                item(key = "studio_news_warning") {
                                    Text(
                                        text = studioNewsState.warningMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                            if (filteredArticles.isEmpty()) {
                                item(key = "studio_news_no_matches") {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, ext.hairlineBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.studio_news_no_matches_title),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = stringResource(R.string.studio_news_no_matches_body),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(filteredArticles, key = { "news_${it.id}" }) { article ->
                                    StudioNewsArticleCard(
                                        article = article,
                                        onOpenArticle = { onOpenNewsArticle(article) },
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {

            // Recent lookups strip (only if user has already viewed games)
            if (filteredRecent.isNotEmpty()) {
                item {
                    Column {
                        SectionHeader(
                            title = stringResource(R.string.discover_section_recent),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredRecent.take(8), key = { "recent_${it.id}" }) { game ->
                                CompactFeaturedCard(
                                    game = game,
                                    onClick = { onGameClick(game.title) },
                                    showOfflineDot = true,
                                    showMobileTag = platformFilter == PlatformFilter.ALL
                                )
                            }
                        }
                    }
                }
            }

            // Featured picks horizontal carousel
            item {
                Column {
                    SectionHeader(
                        title = if (platformFilter == PlatformFilter.MOBILE) {
                            "Featured Mobile Hits"
                        } else {
                            stringResource(R.string.discover_section_curated)
                        },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(featured, key = { "feat_${platformFilter.name}_${it.id}" }) { game ->
                            CompactFeaturedCard(
                                game = game,
                                onClick = { onGameClick(game.title) },
                                showOfflineDot = false,
                                showMobileTag = platformFilter == PlatformFilter.ALL
                            )
                        }
                    }
                }
            }

            // Dedicated Mobile Hits carousel in All mode
            if (platformFilter == PlatformFilter.ALL) {
                item {
                    Column {
                        SectionHeader(
                            title = "Mobile Hits (iOS & Android)",
                            trailingActionLabel = "See All",
                            onTrailingClick = { onSelectPlatformFilter(PlatformFilter.MOBILE) },
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(mobileHits, key = { "mobile_hit_${it.id}" }) { game ->
                                CompactFeaturedCard(
                                    game = game,
                                    onClick = { onGameClick(game.title) },
                                    showOfflineDot = false,
                                    showMobileTag = true
                                )
                            }
                        }
                    }
                }
            }

            // Ludex Pro AI Game Recommendations
            item {
                ProRecommendationsSection(
                    isPro = isPro,
                    selectedVibe = selectedRecVibe,
                    state = recommendationsState,
                    onSelectVibe = onSelectRecVibe,
                    onGenerateClick = onGenerateRecommendations,
                    onUpgradeClick = onUpgradeClick,
                    onGameClick = onGameClick,
                    seedTitles = savedSeedTitles
                )
            }

            // Editorial Genre Cards using generated artwork
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    SectionHeader(title = stringResource(R.string.discover_section_genres))
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        GenreArtCard(
                            drawableRes = R.drawable.img_cat_rpg,
                            title = stringResource(R.string.discover_genre_rpg_title),
                            subtitle = stringResource(R.string.discover_genre_rpg_sub),
                            testTag = "genre_card_rpg",
                            onClick = { onGenreClick("Action RPG") },
                            modifier = Modifier.weight(1f)
                        )
                        GenreArtCard(
                            drawableRes = R.drawable.img_cat_scifi,
                            title = stringResource(R.string.discover_genre_scifi_title),
                            subtitle = stringResource(R.string.discover_genre_scifi_sub),
                            testTag = "genre_card_scifi",
                            onClick = { onGenreClick("Sci-Fi Indie") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CuratedCatalog.quickGenres) { genre ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ext.hairlineBorder),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onGenreClick(genre) }
                                    .testTag("genre_chip_${genre.lowercase().replace(" ", "_")}")
                            ) {
                                Text(
                                    text = genre,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Critically Acclaimed / Top Mobile vertical list
            item {
                SectionHeader(
                    title = if (platformFilter == PlatformFilter.MOBILE) {
                        "Top Mobile Games"
                    } else {
                        stringResource(R.string.discover_section_top_rated)
                    },
                    trailingActionLabel = stringResource(R.string.nav_search),
                    onTrailingClick = onSearchClick,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            items(topRated, key = { "top_${platformFilter.name}_${it.id}" }) { game ->
                GameSummaryCard(
                    game = game,
                    onClick = { onGameClick(game.title) },
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }

            if (hasMore || isLoadingMore || loadMoreError != null) {
                item(key = "discover_show_more_${platformFilter.name}") {
                    ShowMoreGamesFooter(
                        isLoading = isLoadingMore,
                        errorMessage = loadMoreError,
                        onClick = onShowMoreClick,
                        testTag = "discover_show_more_button",
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
            } // end EXPLORE_GAMES branch
        }
    }

    if (showFollowSheet) {
        FollowStudiosSheet(
            followedKeys = followedStudioKeys,
            bookmarkedGames = bookmarkedGames,
            recentGames = recentGames,
            isPro = isPro,
            onToggleFollow = onToggleFollowStudio,
            onDismiss = { showFollowSheet = false }
        )
    }
}

@Composable
private fun HeroBannerCard(
    onSearchClick: () -> Unit
) {
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_hero_discover)
    } else {
        null
    }
    val heroRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.img_hero_discover)
            .size(800, 520)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    val ext = LudexThemeExtras.colors

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10.5f)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0B0D10))
    ) {
        AsyncImage(
            model = heroRequest,
            contentDescription = stringResource(R.string.discover_hero_title),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0B0D10).copy(alpha = 0.28f),
                            Color(0xFF0B0D10).copy(alpha = 0.68f),
                            Color(0xFF0B0D10).copy(alpha = 0.94f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            PillTag(
                text = stringResource(R.string.discover_eyebrow),
                containerColor = Color(0xFF0B0D10).copy(alpha = 0.65f),
                contentColor = Color(0xFFB8F35B),
                outlined = false
            )
            Column {
                Text(
                    text = stringResource(R.string.discover_hero_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color(0xFFF2F4F7),
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.discover_hero_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB5BDC9),
                    maxLines = 2
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onSearchClick)
                        .testTag("discover_search_cta"),
                    shape = RoundedCornerShape(14.dp),
                    color = if (ext.isDark) Color(0xFF1A1F26).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (ext.isDark) Color(0xFFB8F35B) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.discover_search_cta),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactFeaturedCard(
    game: GameSummary,
    onClick: () -> Unit,
    showOfflineDot: Boolean,
    showMobileTag: Boolean = false
) {
    val ext = LudexThemeExtras.colors
    val showMobileBadge = showMobileTag && game.isMobileGame()
    Surface(
        modifier = Modifier
            .width(228.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("featured_card_${game.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            GameCoverArtwork(
                title = game.title,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                badgeContent = if (showOfflineDot || showMobileBadge) {
                    {
                        PillTag(
                            text = if (showOfflineDot) "CACHED" else "MOBILE",
                            containerColor = Color(0xFF0B0D10).copy(alpha = 0.78f),
                            contentColor = if (showOfflineDot) {
                                Color(0xFFB8F35B)
                            } else {
                                Color(0xFFF2F4F7)
                            }
                        )
                    }
                } else {
                    null
                }
            )
            Spacer(modifier = Modifier.height(11.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${game.developer}  ·  ${game.releaseYear}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScoreTagPill(score = game.criticScore, prefix = "")
                    Text(
                        text = game.primaryGenre.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.discover_view_details),
                        tint = ext.mutedText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreArtCard(
    drawableRes: Int,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(drawableRes)
    } else {
        null
    }
    val artRequest = remember(context, drawableRes) {
        ImageRequest.Builder(context)
            .data(drawableRes)
            .size(480, 360)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .build()
    }
    Box(
        modifier = modifier
            .aspectRatio(4f / 3f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        AsyncImage(
            model = artRequest,
            contentDescription = title,
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xFF0B0D10).copy(alpha = 0.88f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = Color(0xFFF2F4F7),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB5BDC9),
                maxLines = 1
            )
        }
    }
}
