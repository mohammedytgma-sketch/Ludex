package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.SportsEsports
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.remote.toHeroUrl
import com.example.data.remote.toThumbnailUrl
import com.example.model.normalizeGameId
import kotlinx.coroutines.delay
import com.example.R
import com.example.model.GameReview
import com.example.model.GameSentiment
import com.example.model.GameSummary
import com.example.model.ReviewType
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras
import com.example.ui.theme.ThemeMode

val LocalArtworkUrls = staticCompositionLocalOf<Map<String, String>> { emptyMap() }
val LocalRequestArtwork = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalReportArtworkFailure = staticCompositionLocalOf<(String, String) -> Unit> { { _, _ -> } }

@Composable
fun scoreColorsFor(criticScore: Int?): Pair<Color, Color> {
    val ext = LudexThemeExtras.colors
    return when {
        criticScore == null -> ext.mutedText to MaterialTheme.colorScheme.surfaceContainerHigh
        criticScore >= 85 -> ext.scoreAcclaim to ext.scoreAcclaimBg
        criticScore >= 70 -> ext.scoreGood to ext.scoreGoodBg
        else -> ext.scoreLow to ext.scoreLowBg
    }
}

@Composable
fun ScoreBadge(
    score: Int?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    fontSizeSp: Float = 16f
) {
    val (fg, bg) = scoreColorsFor(score)
    val label = score?.toString() ?: "TBA"
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.28f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (score != null) fontSizeSp.sp else 11.sp,
            maxLines = 1
        )
    }
}

@Composable
fun ScoreTagPill(
    score: Int?,
    modifier: Modifier = Modifier,
    prefix: String = "CRITIC "
) {
    val (fg, bg) = scoreColorsFor(score)
    val label = if (score != null) "$prefix$score" else "${prefix}TBA"
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.25f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
        )
    }
}

private const val LUDEX_IMAGE_USER_AGENT = "LudexGameEncyclopedia/1.0 (Android; contact@ludex.app)"

/**
 * Quietly resolves and pre-decodes lightweight 400px thumbnails into Coil's memory & disk cache
 * for upcoming LazyColumn / LazyRow items so images appear instantaneously as the user scrolls.
 */
@Composable
fun PrefetchCoverArtwork(titles: List<String>) {
    val artworkUrls = LocalArtworkUrls.current
    val requestArtwork = LocalRequestArtwork.current
    val context = LocalContext.current

    val distinctTitles = remember(titles) {
        titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    val requestedTitles = remember { mutableSetOf<String>() }
    val enqueuedThumbUrls = remember { mutableSetOf<String>() }

    LaunchedEffect(distinctTitles, artworkUrls) {
        // Yield past initial WindowManager SurfaceSyncGroup frame before prefetching.
        delay(250)
        val loader = context.imageLoader
        distinctTitles.forEach { title ->
            val gameId = normalizeGameId(title)
            val rawUrl = artworkUrls[gameId]
            if (rawUrl.isNullOrBlank()) {
                if (requestedTitles.add(gameId)) {
                    requestArtwork(title)
                }
            } else {
                val thumbUrl = toThumbnailUrl(rawUrl)
                if (enqueuedThumbUrls.add(thumbUrl)) {
                    val req = ImageRequest.Builder(context)
                        .data(thumbUrl)
                        .addHeader("User-Agent", LUDEX_IMAGE_USER_AGENT)
                        .memoryCacheKey("thumb400_$thumbUrl")
                        .diskCacheKey(thumbUrl)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(400, 300)
                        .precision(Precision.INEXACT)
                        .build()
                    loader.enqueue(req)
                }
            }
        }
    }
}

@Composable
fun GameCoverArtwork(
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    highRes: Boolean = false,
    badgeContent: @Composable (() -> Unit)? = null
) {
    val artworkUrls = LocalArtworkUrls.current
    val requestArtwork = LocalRequestArtwork.current
    val reportArtworkFailure = LocalReportArtworkFailure.current
    val gameId = normalizeGameId(title)
    val rawImageUrl = artworkUrls[gameId]
    val context = LocalContext.current
    val ext = LudexThemeExtras.colors

    LaunchedEffect(title) {
        requestArtwork(title)
    }

    val baseColor = if (ext.isDark) Color(0xFF0C0F14).copy(alpha = 0.92f) else Color(0xFF171A20).copy(alpha = 0.92f)
    val thumbUrl = remember(rawImageUrl) { rawImageUrl?.let(::toThumbnailUrl) }
    val requestUrl = remember(rawImageUrl, highRes) {
        rawImageUrl?.let { if (highRes) toHeroUrl(it) else toThumbnailUrl(it) }
    }

    val imageRequest = remember(context, requestUrl, thumbUrl, highRes) {
        if (requestUrl.isNullOrBlank()) null else ImageRequest.Builder(context)
            .data(requestUrl)
            .addHeader("User-Agent", LUDEX_IMAGE_USER_AGENT)
            .memoryCacheKey(if (highRes) "hero_$requestUrl" else "thumb400_$requestUrl")
            .apply {
                if (highRes && !thumbUrl.isNullOrBlank()) {
                    placeholderMemoryCacheKey("thumb400_$thumbUrl")
                }
            }
            .diskCacheKey(requestUrl)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(if (highRes) 1080 else 400, if (highRes) 608 else 300)
            .precision(Precision.INEXACT)
            .crossfade(150)
            .build()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(baseColor)
    ) {
        if (imageRequest != null && !rawImageUrl.isNullOrBlank()) {
            var imageState by remember(requestUrl) {
                mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
            }
            var isConfirmedLandscape by remember(requestUrl) { mutableStateOf(false) }

            if (!isConfirmedLandscape) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.12f)
                        .alpha(0.22f)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(16.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
                            } else {
                                Modifier
                            }
                        )
                )
            }

            AsyncImage(
                model = imageRequest,
                contentDescription = title,
                contentScale = if (isConfirmedLandscape) ContentScale.Crop else ContentScale.Fit,
                alignment = if (isConfirmedLandscape) Alignment.TopCenter else Alignment.Center,
                onState = { state ->
                    imageState = state
                    if (state is AsyncImagePainter.State.Success) {
                        val size = state.painter.intrinsicSize
                        val w = if (size.isSpecified && size.width > 0f) {
                            size.width
                        } else {
                            state.result.drawable.intrinsicWidth.toFloat()
                        }
                        val h = if (size.isSpecified && size.height > 0f) {
                            size.height
                        } else {
                            state.result.drawable.intrinsicHeight.toFloat()
                        }
                        isConfirmedLandscape = w > 0f && h > 0f && w > h * 1.15f
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            when (imageState) {
                is AsyncImagePainter.State.Loading -> ShimmerBox(modifier = Modifier.fillMaxSize())
                is AsyncImagePainter.State.Error -> {
                    LaunchedEffect(title, rawImageUrl) {
                        reportArtworkFailure(title, rawImageUrl)
                    }
                    CoverFallbackArt(title = title)
                }
                else -> Unit
            }
        } else {
            CoverFallbackArt(title = title)
        }

        // Crisp outer hairline frame above both layers
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, ext.hairlineBorder.copy(alpha = 0.7f), RoundedCornerShape(cornerRadius))
        )

        if (badgeContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
            ) {
                badgeContent()
            }
        }
    }
}

@Composable
private fun CoverFallbackArt(title: String) {
    val initials = title
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() && it.first().isLetterOrDigit() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "GX" }
    val ext = LudexThemeExtras.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = if (ext.isDark) {
                        listOf(Color(0xFF1A2029), Color(0xFF11151B))
                    } else {
                        listOf(Color(0xFFE9E9E3), Color(0xFFDDDBD4))
                    }
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = initials,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PillTag(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    outlined: Boolean = false
) {
    val border = if (outlined) BorderStroke(1.dp, LudexThemeExtras.colors.hairlineBorder) else null
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GameSummaryCard(
    game: GameSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemoveBookmark: (() -> Unit)? = null
) {
    val ext = LudexThemeExtras.colors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("game_card_${game.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            GameCoverArtwork(
                title = game.title,
                cornerRadius = 12.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                badgeContent = if (game.isCached && onRemoveBookmark == null) {
                    {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color(0xFF0B0D10).copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = stringResource(R.string.detail_cached_badge),
                                    tint = Color(0xFFB8F35B),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "SAVED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFF2F4F7)
                                )
                            }
                        }
                    }
                } else {
                    null
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onRemoveBookmark != null) {
                        IconButton(
                            onClick = onRemoveBookmark,
                            modifier = Modifier.testTag("remove_bookmark_${game.id}")
                        ) {
                            Icon(
                                imageVector = if (game.isBookmarked) {
                                    Icons.Rounded.Bookmark
                                } else {
                                    Icons.Outlined.BookmarkBorder
                                },
                                contentDescription = stringResource(R.string.saved_remove_cd),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (game.shortSummary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = game.shortSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 2.dp)
                ) {
                    ScoreTagPill(score = game.criticScore, prefix = "")
                    PillTag(
                        text = game.primaryGenre.uppercase(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        outlined = true
                    )
                    if (game.userScore != null) {
                        PillTag(
                            text = "USER ${"%.1f".format(game.userScore)}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    if (game.platforms.isNotEmpty()) {
                        Text(
                            text = game.platforms.take(2).joinToString(" / "),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SentimentBar(
    sentiment: GameSentiment,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    val pos = sentiment.positivePercent.coerceAtLeast(0)
    val mix = sentiment.mixedPercent.coerceAtLeast(0)
    val neg = sentiment.negativePercent.coerceAtLeast(0)
    val hasData = (pos + mix + neg) > 0

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.detail_rating_distribution),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PillTag(
                    text = sentiment.consensusLabel.uppercase(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            if (hasData) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (pos > 0) {
                        Box(
                            modifier = Modifier
                                .weight(pos.toFloat())
                                .height(10.dp)
                                .background(ext.scoreAcclaim)
                        )
                    }
                    if (mix > 0) {
                        Box(
                            modifier = Modifier
                                .weight(mix.toFloat())
                                .height(10.dp)
                                .background(ext.scoreGood)
                        )
                    }
                    if (neg > 0) {
                        Box(
                            modifier = Modifier
                                .weight(neg.toFloat())
                                .height(10.dp)
                                .background(ext.scoreLow)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SentimentLegendItem(
                        color = ext.scoreAcclaim,
                        label = stringResource(R.string.detail_sentiment_positive),
                        percent = pos
                    )
                    SentimentLegendItem(
                        color = ext.scoreGood,
                        label = stringResource(R.string.detail_sentiment_mixed),
                        percent = mix
                    )
                    SentimentLegendItem(
                        color = ext.scoreLow,
                        label = stringResource(R.string.detail_sentiment_negative),
                        percent = neg
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.detail_score_tbd),
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText
                )
            }
        }
    }
}

@Composable
private fun SentimentLegendItem(
    color: Color,
    label: String,
    percent: Int
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "$label ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "$percent%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ReviewQuoteCard(
    review: GameReview,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    val (scoreFg, scoreBg) = scoreColorsFor(review.numericScore.takeIf { it > 0 })
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (review.type == ReviewType.CRITIC) {
                            Icons.Rounded.Verified
                        } else {
                            Icons.Rounded.Person
                        },
                        contentDescription = null,
                        tint = if (review.type == ReviewType.CRITIC) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.secondary
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = review.source,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOf(
                            if (review.type == ReviewType.CRITIC) {
                                stringResource(R.string.detail_critic_badge)
                            } else {
                                stringResource(R.string.detail_player_badge)
                            },
                            review.date
                        ).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.mutedText
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scoreBg,
                    border = BorderStroke(1.dp, scoreFg.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = review.score,
                        style = MaterialTheme.typography.labelMedium,
                        color = scoreFg,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
            if (review.headline.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = review.headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (review.excerpt.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = review.excerpt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingActionLabel: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (trailingActionLabel != null && onTrailingClick != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = trailingActionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier
) {
    val base = MaterialTheme.colorScheme.surfaceContainer
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress = transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(base)
            .drawWithCache {
                val bandWidth = (size.width * 0.65f).coerceAtLeast(160f)
                val shimmerBrush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, highlight, Color.Transparent),
                    start = Offset.Zero,
                    end = Offset(bandWidth, bandWidth * 0.55f)
                )
                onDrawBehind {
                    val shiftX = progress.value * (size.width + bandWidth) - bandWidth
                    withTransform({ translate(left = shiftX, top = 0f) }) {
                        drawRect(
                            brush = shimmerBrush,
                            topLeft = Offset.Zero,
                            size = size.copy(width = bandWidth)
                        )
                    }
                }
            }
    )
}

@Composable
fun GameCardSkeleton(
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(20.dp)
                )
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.38f)
                        .height(13.dp)
                )
                ShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(12.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    ShimmerBox(modifier = Modifier.width(42.dp).height(22.dp))
                    ShimmerBox(modifier = Modifier.width(72.dp).height(22.dp))
                    ShimmerBox(modifier = Modifier.width(64.dp).height(22.dp))
                }
            }
        }
    }
}

@Composable
fun CompactCardSkeleton(
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        modifier = modifier.width(248.dp),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            )
            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.70f).height(18.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
                ShimmerBox(modifier = Modifier.fillMaxWidth(0.92f).height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShimmerBox(modifier = Modifier.width(40.dp).height(20.dp))
                    ShimmerBox(modifier = Modifier.width(68.dp).height(20.dp))
                }
            }
        }
    }
}

@Composable
fun ProHeaderButton(
    isPro: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isPro) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        border = if (isPro) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
        } else null,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag("header_upgrade_pro_button")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = if (isPro) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isPro) {
                        stringResource(R.string.pro_badge_label)
                    } else {
                        stringResource(R.string.pro_header_cta)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isPro) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onPrimary
                    },
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelectorSheet(
    currentMode: ThemeMode,
    currentAccent: AccentTheme,
    isPro: Boolean,
    displayName: String,
    onSelectMode: (ThemeMode) -> Unit,
    onSelectAccent: (AccentTheme) -> Unit,
    onOpenProModal: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LudexThemeExtras.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = stringResource(R.string.theme_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.theme_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Ludex Pro Membership Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isPro) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (isPro) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else ext.hairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onDismiss()
                        onOpenProModal()
                    }
                    .testTag("settings_upgrade_pro_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WorkspacePremium,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPro) {
                                stringResource(R.string.pro_active_label)
                            } else {
                                stringResource(R.string.pro_upgrade_cta)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isPro) {
                                "Unlimited saves, lore & AI picks unlocked"
                            } else {
                                "Unlimited saves, lore guides, AI picks & themes"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isPro) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ) {
                        Text(
                            text = if (isPro) {
                                stringResource(R.string.pro_manage_cta)
                            } else {
                                stringResource(R.string.pro_badge_label)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isPro) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onPrimary
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            ThemeOptionRow(
                label = stringResource(R.string.theme_dark),
                icon = Icons.Outlined.DarkMode,
                selected = currentMode == ThemeMode.DARK,
                testTag = "theme_option_dark",
                onClick = {
                    onSelectMode(ThemeMode.DARK)
                    onDismiss()
                }
            )
            HorizontalDivider(color = ext.subtleDivider)
            ThemeOptionRow(
                label = stringResource(R.string.theme_light),
                icon = Icons.Outlined.LightMode,
                selected = currentMode == ThemeMode.LIGHT,
                testTag = "theme_option_light",
                onClick = {
                    onSelectMode(ThemeMode.LIGHT)
                    onDismiss()
                }
            )
            HorizontalDivider(color = ext.subtleDivider)
            ThemeOptionRow(
                label = stringResource(R.string.theme_system),
                icon = Icons.Outlined.SettingsBrightness,
                selected = currentMode == ThemeMode.SYSTEM,
                testTag = "theme_option_system",
                onClick = {
                    onSelectMode(ThemeMode.SYSTEM)
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(18.dp))
            HorizontalDivider(color = ext.hairlineBorder)
            Spacer(modifier = Modifier.height(16.dp))

            // Custom Accent Palettes (1 Free + 3 Pro)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.pro_accent_section_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.mutedText
                )
                if (!isPro) {
                    Text(
                        text = "PRO UNLOCKS ALL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentTheme.entries.forEach { accent ->
                    val locked = accent.isProOnly && !isPro
                    val effectiveSelected = if (isPro) {
                        currentAccent == accent
                    } else {
                        accent == AccentTheme.LIME
                    }
                    val swatchColor = if (ext.isDark) accent.darkPrimary else accent.lightPrimary
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (effectiveSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (effectiveSelected) 1.5.dp else 1.dp,
                            color = if (effectiveSelected) swatchColor else ext.hairlineBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                if (locked) {
                                    onDismiss()
                                }
                                onSelectAccent(accent)
                            }
                            .testTag("accent_swatch_${accent.name.lowercase()}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (locked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Pro palette",
                                        tint = Color(0xFF0B0D10),
                                        modifier = Modifier.size(11.dp)
                                    )
                                } else if (effectiveSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = if (ext.isDark) accent.darkOnPrimary else accent.lightOnPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = accent.displayName.substringAfter(" "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = ext.hairlineBorder)
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.account_section_title).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = ext.mutedText
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.account_synced_badge),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, LudexThemeExtras.colors.hairlineBorder),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onDismiss()
                            onSignOut()
                        }
                        .testTag("sign_out_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.account_sign_out),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
