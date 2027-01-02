package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DealsUiState
import com.example.model.DeepDiveUiState
import com.example.model.DetailUiState
import com.example.model.DeviceOptimizerUiState
import com.example.model.GameDossier
import com.example.model.GameSummary
import com.example.model.QaMessage
import com.example.model.ReviewType
import com.example.model.isMobileGame
import com.example.ui.components.AiGameCoachCard
import com.example.ui.components.DeviceOptimizerCard
import com.example.ui.components.GameCoverArtwork
import com.example.ui.components.ListPickerSheet
import com.example.ui.components.OfficialTrailerCard
import com.example.ui.components.PillTag
import com.example.ui.components.ProDealsCard
import com.example.ui.components.ProDeepDiveSection
import com.example.ui.components.ReviewQuoteCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SentimentBar
import com.example.ui.components.ShimmerBox
import com.example.ui.components.scoreColorsFor
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras

private enum class ReviewFilter { ALL, CRITIC, PLAYER }
private enum class DetailTab { OVERVIEW, PRO_GUIDE }

@Composable
fun GameDetailScreen(
    titleHint: String,
    detailState: DetailUiState,
    isBookmarked: Boolean,
    isPro: Boolean,
    deepDiveState: DeepDiveUiState,
    dealsState: DealsUiState,
    preview: GameSummary? = null,
    currentCustomList: String,
    availableCustomLists: List<String>,
    qaMessages: List<QaMessage>,
    qaLoading: Boolean,
    qaError: String?,
    coachRemainingToday: Int = 3,
    aiCoachAdCredits: Int = 0,
    fpsOptimizerAdCredits: Int = 0,
    isRewardedAdLoading: Boolean = false,
    deviceOptimizerState: DeviceOptimizerUiState = DeviceOptimizerUiState.Idle,
    offlineSavedGuideIds: Set<String> = emptySet(),
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onToggleBookmark: (GameDossier) -> Unit,
    onOpenSimilarGame: (String) -> Unit,
    onGenerateDeepDive: (String) -> Unit,
    onToggleSaveGuideOffline: (String) -> Unit = {},
    onOptimizeDevice: (String) -> Unit = {},
    onWatchAdForCoach: () -> Unit = {},
    onWatchAdForOptimizer: () -> Unit = {},
    onRetryDeals: (String) -> Unit,
    onAssignList: (String, String) -> Unit,
    onUpgradeClick: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onRetryLastQuestion: () -> Unit = {},
    onClearQaChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val ext = LudexThemeExtras.colors
    val dossier = (detailState as? DetailUiState.Success)?.dossier

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Minimal persistent top app bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.detail_back_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = dossier?.title ?: titleHint,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                if (dossier != null) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("detail_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.detail_refresh_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            val summary = buildString {
                                append(dossier.title)
                                append(" (${dossier.releaseYear}) — ")
                                append(dossier.developer)
                                if (dossier.criticScore != null) {
                                    append("\nCritic Score: ${dossier.criticScore}/100")
                                }
                                if (dossier.userScore != null) {
                                    append(" | Player Score: ${"%.1f".format(dossier.userScore)}/10")
                                }
                                append("\nRelease: ${dossier.releaseDate}")
                                if (dossier.tagline.isNotBlank()) {
                                    append("\n\n${dossier.tagline}")
                                }
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, dossier.title)
                                putExtra(Intent.EXTRA_TEXT, summary)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, dossier.title)
                            )
                        },
                        modifier = Modifier.testTag("detail_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.detail_share_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { onToggleBookmark(dossier) },
                        modifier = Modifier.testTag("detail_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = if (isBookmarked) {
                                stringResource(R.string.detail_bookmark_remove_cd)
                            } else {
                                stringResource(R.string.detail_bookmark_add_cd)
                            },
                            tint = if (isBookmarked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = ext.subtleDivider)

            when (detailState) {
                DetailUiState.Idle,
                is DetailUiState.Loading -> {
                    DetailProgressivePreview(
                        titleHint = titleHint,
                        preview = preview
                    )
                }

                is DetailUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.search_error_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = detailState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.testTag("detail_retry_button")
                        ) {
                            Text(stringResource(R.string.detail_error_action))
                        }
                    }
                }

                is DetailUiState.Success -> {
                    DetailContent(
                        dossier = detailState.dossier,
                        isBookmarked = isBookmarked,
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
                        isRewardedAdLoading = isRewardedAdLoading,
                        deviceOptimizerState = deviceOptimizerState,
                        isGuideSavedOffline = detailState.dossier.id in offlineSavedGuideIds,
                        onOpenSimilarGame = onOpenSimilarGame,
                        onGenerateDeepDive = { onGenerateDeepDive(detailState.dossier.title) },
                        onToggleSaveGuideOffline = { onToggleSaveGuideOffline(detailState.dossier.title) },
                        onOptimizeDevice = onOptimizeDevice,
                        onWatchAdForCoach = onWatchAdForCoach,
                        onWatchAdForOptimizer = onWatchAdForOptimizer,
                        onRetryDeals = { onRetryDeals(detailState.dossier.title) },
                        onAssignList = { listName -> onAssignList(detailState.dossier.id, listName) },
                        onUpgradeClick = onUpgradeClick,
                        onAskQuestion = onAskQuestion,
                        onRetryLastQuestion = onRetryLastQuestion,
                        onClearQaChat = onClearQaChat
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailProgressivePreview(
    titleHint: String,
    preview: GameSummary?
) {
    val displayTitle = preview?.title?.takeIf { it.isNotBlank() } ?: titleHint
    val subtitleText = preview?.let {
        listOf(it.developer, it.releaseYear)
            .filter { part -> part.isNotBlank() }
            .joinToString("  ·  ")
    }.orEmpty()
    val (criticFg, criticBg) = scoreColorsFor(preview?.criticScore)
    val criticDescriptor = when {
        preview?.criticScore == null -> stringResource(R.string.detail_score_tbd)
        preview.criticScore >= 85 -> stringResource(R.string.detail_score_acclaim)
        preview.criticScore >= 75 -> stringResource(R.string.detail_score_favorable)
        preview.criticScore >= 60 -> stringResource(R.string.detail_score_mixed)
        else -> stringResource(R.string.detail_score_low)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top half renders immediately at 0ms from Discover / Search card metadata
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (preview != null && preview.primaryGenre.isNotBlank()) {
                        PillTag(
                            text = preview.primaryGenre.uppercase(),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        ShimmerBox(modifier = Modifier.width(84.dp).height(24.dp))
                    }
                    if (preview != null && preview.isMobileGame()) {
                        PillTag(
                            text = "MOBILE",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (subtitleText.isNotBlank()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ShimmerBox(modifier = Modifier.fillMaxWidth(0.48f).height(14.dp))
                }

                if (preview != null && preview.shortSummary.isNotBlank()) {
                    Text(
                        text = preview.shortSummary,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Instant 16:9 full-res official hero artwork (opens at 0ms using cached thumbnail placeholder)
            GameCoverArtwork(
                title = displayTitle,
                cornerRadius = 16.dp,
                highRes = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )

            // Instant telemetry row using known ratings/metadata
            if (preview != null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryScoreCard(
                            label = stringResource(R.string.detail_critic_score),
                            value = preview.criticScore?.toString() ?: "TBA",
                            suffix = if (preview.criticScore != null) "/100" else "",
                            caption = criticDescriptor,
                            accent = criticFg,
                            background = criticBg,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryScoreCard(
                            label = stringResource(R.string.detail_user_score),
                            value = preview.userScore?.let { "%.1f".format(it) } ?: "TBA",
                            suffix = if (preview.userScore != null) "/10" else "",
                            caption = if (preview.userScore != null) "Community Rating" else "Awaiting Launch",
                            accent = MaterialTheme.colorScheme.secondary,
                            background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryInfoCard(
                            label = stringResource(R.string.detail_release_date),
                            value = preview.releaseDate.ifBlank { preview.releaseYear },
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryInfoCard(
                            label = stringResource(R.string.detail_section_platforms),
                            value = preview.platforms.take(2).joinToString(" / ").ifBlank { "Multi-platform" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShimmerBox(modifier = Modifier.weight(1f).height(92.dp))
                    ShimmerBox(modifier = Modifier.weight(1f).height(92.dp))
                }
            }

            // Bottom half only: lightweight shimmer placeholders while full AI dossier finishes
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Loading full dossier, reviews & trailer…",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ShimmerBox(modifier = Modifier.fillMaxWidth().height(14.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.92f).height(14.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.76f).height(14.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ShimmerBox(modifier = Modifier.weight(1f).height(88.dp))
                    ShimmerBox(modifier = Modifier.weight(1f).height(88.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(
    dossier: GameDossier,
    isBookmarked: Boolean,
    isPro: Boolean,
    deepDiveState: DeepDiveUiState,
    dealsState: DealsUiState,
    currentCustomList: String,
    availableCustomLists: List<String>,
    qaMessages: List<QaMessage>,
    qaLoading: Boolean,
    qaError: String?,
    coachRemainingToday: Int,
    aiCoachAdCredits: Int,
    fpsOptimizerAdCredits: Int,
    isRewardedAdLoading: Boolean,
    deviceOptimizerState: DeviceOptimizerUiState,
    isGuideSavedOffline: Boolean,
    onOpenSimilarGame: (String) -> Unit,
    onGenerateDeepDive: () -> Unit,
    onToggleSaveGuideOffline: () -> Unit,
    onOptimizeDevice: (String) -> Unit,
    onWatchAdForCoach: () -> Unit,
    onWatchAdForOptimizer: () -> Unit,
    onRetryDeals: () -> Unit,
    onAssignList: (String) -> Unit,
    onUpgradeClick: () -> Unit,
    onAskQuestion: (String) -> Unit,
    onRetryLastQuestion: () -> Unit,
    onClearQaChat: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    var selectedTab by rememberSaveable(dossier.id) { mutableStateOf(DetailTab.OVERVIEW) }
    var showListPicker by remember(dossier.id) { mutableStateOf(false) }
    var reviewFilter by rememberSaveable(dossier.id) { mutableStateOf(ReviewFilter.ALL) }

    val filteredReviews = remember(dossier.reviews, reviewFilter) {
        when (reviewFilter) {
            ReviewFilter.ALL -> dossier.reviews
            ReviewFilter.CRITIC -> dossier.reviews.filter { it.type == ReviewType.CRITIC }
            ReviewFilter.PLAYER -> dossier.reviews.filter { it.type == ReviewType.PLAYER }
        }
    }

    val (criticFg, criticBg) = scoreColorsFor(dossier.criticScore)
    val criticDescriptor = when {
        dossier.criticScore == null -> stringResource(R.string.detail_score_tbd)
        dossier.criticScore >= 85 -> stringResource(R.string.detail_score_acclaim)
        dossier.criticScore >= 75 -> stringResource(R.string.detail_score_favorable)
        dossier.criticScore >= 60 -> stringResource(R.string.detail_score_mixed)
        else -> stringResource(R.string.detail_score_low)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 2-Tab Bar: Overview | Pro Guide
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 820.dp)
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DetailTabPill(
                        label = "Overview",
                        selected = selectedTab == DetailTab.OVERVIEW,
                        showLock = false,
                        showProSparkle = false,
                        testTag = "detail_tab_overview",
                        onClick = { selectedTab = DetailTab.OVERVIEW },
                        modifier = Modifier.weight(1f)
                    )
                    DetailTabPill(
                        label = "Pro Guide",
                        selected = selectedTab == DetailTab.PRO_GUIDE,
                        showLock = !isPro,
                        showProSparkle = isPro,
                        testTag = "detail_tab_pro_guide",
                        onClick = { selectedTab = DetailTab.PRO_GUIDE },
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = ext.subtleDivider)
            }
        }

        if (selectedTab == DetailTab.PRO_GUIDE) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = dossier.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (dossier.isMobileGame()) {
                                    "Pro tips, best loadouts, sensitivity settings & lore summary"
                                } else {
                                    "AI-generated tips, best builds, boss strategies & lore summary"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    item {
                        ProDeepDiveSection(
                            isPro = isPro,
                            gameTitle = dossier.title,
                            state = deepDiveState,
                            onGenerateClick = onGenerateDeepDive,
                            onUpgradeClick = onUpgradeClick,
                            isMobile = dossier.isMobileGame(),
                            isSavedOffline = isGuideSavedOffline,
                            onToggleSaveOffline = onToggleSaveGuideOffline
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 820.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    // Editorial Header
                    item {
                        Column {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                        PillTag(
                            text = (dossier.genres.firstOrNull() ?: "GAME").uppercase(),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (dossier.isFromCache) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, ext.hairlineBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.detail_cached_badge).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (isGuideSavedOffline) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.pro_guide_saved_offline).uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (isBookmarked) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isPro && currentCustomList.isNotBlank()) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                border = BorderStroke(1.dp, ext.hairlineBorder),
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (isPro) showListPicker = true else onUpgradeClick()
                                    }
                                    .testTag("detail_list_picker_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isPro) {
                                            Icons.Rounded.PlaylistAddCheck
                                        } else {
                                            Icons.Rounded.Lock
                                        },
                                        contentDescription = "Assign custom list",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isPro) {
                                            currentCustomList.ifBlank { "Add to List" }
                                        } else {
                                            "Lists · PRO"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = dossier.title,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${dossier.developer}  ·  ${dossier.releaseDate}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (dossier.tagline.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = dossier.tagline,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 4-Tile Telemetry Score & Date Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryScoreCard(
                            label = stringResource(R.string.detail_critic_score),
                            value = dossier.criticScore?.toString() ?: "TBA",
                            suffix = if (dossier.criticScore != null) "/100" else "",
                            caption = criticDescriptor,
                            accent = criticFg,
                            background = criticBg,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryScoreCard(
                            label = stringResource(R.string.detail_user_score),
                            value = dossier.userScore?.let { "%.1f".format(it) } ?: "TBA",
                            suffix = if (dossier.userScore != null) "/10" else "",
                            caption = if (dossier.userScore != null) "Community Rating" else "Awaiting Launch",
                            accent = MaterialTheme.colorScheme.secondary,
                            background = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TelemetryInfoCard(
                            label = stringResource(R.string.detail_release_date),
                            value = dossier.releaseDate,
                            modifier = Modifier.weight(1f)
                        )
                        TelemetryInfoCard(
                            label = stringResource(R.string.detail_playtime),
                            value = dossier.playtimeHours,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Official Trailer Player Card
            item {
                OfficialTrailerCard(gameTitle = dossier.title)
            }

            // Best Deals & Store Links (Ludex Pro)
            item {
                ProDealsCard(
                    isPro = isPro,
                    state = dealsState,
                    onRetry = onRetryDeals,
                    onUpgradeClick = onUpgradeClick
                )
            }

            // Overview
            if (dossier.overview.isNotBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = stringResource(R.string.detail_section_overview))
                        Text(
                            text = dossier.overview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Flagship Ask AI Game Coach interactive chat
            item {
                AiGameCoachCard(
                    dossier = dossier,
                    isPro = isPro,
                    remainingQuestions = coachRemainingToday,
                    adCredits = aiCoachAdCredits,
                    isAdLoading = isRewardedAdLoading,
                    qaMessages = qaMessages,
                    qaLoading = qaLoading,
                    qaError = qaError,
                    onAskQuestion = onAskQuestion,
                    onRetryLastQuestion = onRetryLastQuestion,
                    onClearChat = onClearQaChat,
                    onUpgradeClick = onUpgradeClick,
                    onWatchAdClick = onWatchAdForCoach
                )
            }

            // Device FPS & Graphics Settings Optimizer (Ludex Pro Exclusive or 1 Free Ad Use)
            item {
                DeviceOptimizerCard(
                    dossier = dossier,
                    isPro = isPro,
                    adCredits = fpsOptimizerAdCredits,
                    isAdLoading = isRewardedAdLoading,
                    state = deviceOptimizerState,
                    onOptimize = onOptimizeDevice,
                    onUpgradeClick = onUpgradeClick,
                    onWatchAdClick = onWatchAdForOptimizer
                )
            }

            // Platforms chips
            if (dossier.platforms.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = stringResource(R.string.detail_section_platforms))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dossier.platforms.forEach { platform ->
                                PillTag(
                                    text = platform,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    outlined = true
                                )
                            }
                        }
                    }
                }
            }

            // Precision Metadata Table
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = stringResource(R.string.detail_section_info))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, ext.hairlineBorder)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            MetaRow(stringResource(R.string.detail_label_developer), dossier.developer)
                            MetaDivider()
                            MetaRow(stringResource(R.string.detail_label_publisher), dossier.publisher)
                            MetaDivider()
                            MetaRow(
                                stringResource(R.string.detail_label_genres),
                                dossier.genres.joinToString(", ").ifBlank { "—" }
                            )
                            MetaDivider()
                            MetaRow(
                                stringResource(R.string.detail_label_modes),
                                dossier.modes.joinToString(", ").ifBlank { "—" }
                            )
                            MetaDivider()
                            MetaRow(stringResource(R.string.detail_label_age_rating), dossier.ageRating)
                            MetaDivider()
                            MetaRow(stringResource(R.string.detail_label_engine), dossier.seriesOrEngine)
                        }
                    }
                }
            }

            // Highlights & Drawbacks
            if (dossier.highlights.isNotEmpty() || dossier.drawbacks.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(title = stringResource(R.string.detail_section_verdict))
                        if (dossier.highlights.isNotEmpty()) {
                            VerdictCard(
                                title = stringResource(R.string.detail_pros_label),
                                items = dossier.highlights,
                                positive = true
                            )
                        }
                        if (dossier.drawbacks.isNotEmpty()) {
                            VerdictCard(
                                title = stringResource(R.string.detail_cons_label),
                                items = dossier.drawbacks,
                                positive = false
                            )
                        }
                    }
                }
            }

            // Sentiment Distribution Bar
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = stringResource(R.string.detail_section_reviews))
                    SentimentBar(sentiment = dossier.sentiment)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReviewFilterChip(
                            label = "All",
                            selected = reviewFilter == ReviewFilter.ALL,
                            onClick = { reviewFilter = ReviewFilter.ALL },
                            testTag = "review_filter_all"
                        )
                        ReviewFilterChip(
                            label = "Critics",
                            selected = reviewFilter == ReviewFilter.CRITIC,
                            onClick = { reviewFilter = ReviewFilter.CRITIC },
                            testTag = "review_filter_critic"
                        )
                        ReviewFilterChip(
                            label = "Players",
                            selected = reviewFilter == ReviewFilter.PLAYER,
                            onClick = { reviewFilter = ReviewFilter.PLAYER },
                            testTag = "review_filter_player"
                        )
                    }
                }
            }

            // Filtered review cards
            items(filteredReviews) { review ->
                ReviewQuoteCard(review = review)
            }

            // Similar Games Jump Chips
            if (dossier.similarGames.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionHeader(title = stringResource(R.string.detail_section_similar))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            dossier.similarGames.forEach { similar ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, ext.hairlineBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenSimilarGame(similar) }
                                        .testTag("similar_game_${similar.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = similar,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }


            // Transparent source disclosure
            item {
                Text(
                    text = stringResource(R.string.detail_ai_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
                }
            }
        }
    }

    if (showListPicker) {
        ListPickerSheet(
            gameTitle = dossier.title,
            currentList = currentCustomList,
            availableLists = availableCustomLists,
            onSelectList = onAssignList,
            onDismiss = { showListPicker = false }
        )
    }
}

@Composable
private fun DetailTabPill(
    label: String,
    selected: Boolean,
    showLock: Boolean,
    showProSparkle: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else ext.hairlineBorder
        ),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showLock) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "Pro locked",
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            } else if (showProSparkle) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TelemetryScoreCard(
    label: String,
    value: String,
    suffix: String,
    caption: String,
    accent: Color,
    background: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.9f)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = accent,
                maxLines = 1
            )
            if (suffix.isNotEmpty()) {
                Text(
                    text = suffix,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent.copy(alpha = 0.7f),
                    modifier = Modifier.padding(start = 2.dp, bottom = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TelemetryInfoCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = ext.mutedText
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = LudexThemeExtras.colors.mutedText,
            modifier = Modifier.width(116.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetaDivider() {
    HorizontalDivider(
        color = LudexThemeExtras.colors.subtleDivider,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun VerdictCard(
    title: String,
    items: List<String>,
    positive: Boolean
) {
    val ext = LudexThemeExtras.colors
    val accent = if (positive) ext.scoreAcclaim else ext.scoreLow
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (positive) {
                        Icons.Rounded.CheckCircleOutline
                    } else {
                        Icons.Rounded.RemoveCircleOutline
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }
            items.forEach { line ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.85f))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ReviewFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val ext = LudexThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (selected) null else BorderStroke(1.dp, ext.hairlineBorder),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}
