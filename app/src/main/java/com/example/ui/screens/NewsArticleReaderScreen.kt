package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.remote.NewsReaderUiState
import com.example.data.remote.StudioNewsArticle
import com.example.ui.components.formatNewsTimestamp
import com.example.ui.components.openSafeNewsArticleUrl
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras

@Composable
fun NewsArticleReaderScreen(
    article: StudioNewsArticle,
    readerState: NewsReaderUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LudexThemeExtras.colors
    val textScale = LudexThemeExtras.appearance.textScale.scaleFactor
    val accent = MaterialTheme.colorScheme.primary
    BackHandler { onBack() }

    // Sleek dark editorial reading surface (true #000000 when AMOLED Pitch Black is selected)
    val readerBg = if (ext.isAmoled) Color(0xFF000000) else Color(0xFF0B0E12)
    val cardBg = if (ext.isAmoled) Color(0xFF0A0D11) else Color(0xFF12171E)
    val hairline = Color.White.copy(alpha = if (ext.isAmoled) 0.12f else 0.09f)
    val textPrimary = Color(0xFFF3F5F8)
    val textSecondary = Color(0xFFB4BDCB)
    val textMuted = Color(0xFF7E8999)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(readerBg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
        ) {
            // Minimal dark top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("news_reader_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.news_reader_back_cd),
                        tint = textPrimary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.news_reader_eyebrow),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        letterSpacing = 1.sp
                    )
                    if (readerState is NewsReaderUiState.Success) {
                        Text(
                            text = "·",
                            color = textMuted
                        )
                        Text(
                            text = stringResource(
                                R.string.news_reader_read_time,
                                readerState.content.readTimeMinutes
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = textMuted
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, article.title)
                            putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.articleUrl}")
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, article.title))
                        }
                    },
                    modifier = Modifier.testTag("news_reader_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.news_reader_share_cd),
                        tint = textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 6.dp,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Cover Banner
                item(key = "reader_cover") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                    ) {
                        if (!article.imageUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = remember(context, article.imageUrl) {
                                    ImageRequest.Builder(context)
                                        .data(article.imageUrl)
                                        .crossfade(true)
                                        .build()
                                },
                                contentDescription = article.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                accent.copy(alpha = 0.22f),
                                                cardBg
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = accent.copy(alpha = 0.6f),
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF0B0D10).copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = article.studioBadge.uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Meta + Headline
                item(key = "reader_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = article.sourceName,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = accent
                            )
                            if (article.publishedAtMillis > 0L) {
                                Text(text = "•", color = textMuted)
                                Text(
                                    text = formatNewsTimestamp(article.publishedAtMillis),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = textMuted
                                )
                            }
                        }
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (33f * textScale).sp,
                            color = textPrimary
                        )
                    }
                }

                // Body States
                when (readerState) {
                    NewsReaderUiState.Idle, NewsReaderUiState.Loading -> {
                        item(key = "reader_loading") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = accent,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.news_reader_loading),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textSecondary
                                    )
                                }
                            }
                        }
                        if (article.summary.isNotBlank()) {
                            item(key = "reader_preview_summary") {
                                Text(
                                    text = article.summary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = (27f * textScale).sp,
                                    color = textSecondary
                                )
                            }
                        }
                    }

                    is NewsReaderUiState.Error -> {
                        item(key = "reader_error") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = article.summary.ifBlank { readerState.message },
                                        style = MaterialTheme.typography.bodyLarge,
                                        lineHeight = (26f * textScale).sp,
                                        color = textSecondary
                                    )
                                    Button(
                                        onClick = onRetry,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(stringResource(R.string.news_reader_retry))
                                    }
                                }
                            }
                        }
                    }

                    is NewsReaderUiState.Success -> {
                        val content = readerState.content

                        // Highlighted AI Key Takeaways box (3 bullet points)
                        if (content.keyTakeaways.isNotEmpty()) {
                            item(key = "reader_takeaways") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = accent.copy(alpha = if (ext.isAmoled) 0.11f else 0.08f),
                                    border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("news_reader_takeaways_box")
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.AutoAwesome,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.news_reader_ai_takeaways).uppercase(),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.8.sp,
                                                color = accent
                                            )
                                        }
                                        content.keyTakeaways.forEach { bullet ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(top = 8.dp)
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(accent)
                                                )
                                                Text(
                                                    text = bullet,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    lineHeight = (22f * textScale).sp,
                                                    color = textPrimary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Clean readable paragraphs
                        item(key = "reader_body_divider") {
                            HorizontalDivider(color = hairline)
                        }

                        items(
                            count = content.paragraphs.size,
                            key = { idx -> "reader_para_$idx" }
                        ) { idx ->
                            Text(
                                text = content.paragraphs[idx],
                                style = MaterialTheme.typography.bodyLarge,
                                fontSize = (16.5f * textScale).sp,
                                lineHeight = (27f * textScale).sp,
                                color = Color(0xFFE1E6EE)
                            )
                        }

                        if (content.isAiEnhanced) {
                            item(key = "reader_ai_disclaimer") {
                                Text(
                                    text = stringResource(R.string.news_reader_ai_disclaimer),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textMuted,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Subtle 'View Original Source' link at the very bottom
                item(key = "reader_original_source") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        HorizontalDivider(color = hairline)
                        OutlinedButton(
                            onClick = { openSafeNewsArticleUrl(context, article.articleUrl) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, hairline),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("news_reader_original_source_button")
                        ) {
                            Text(
                                text = stringResource(R.string.news_reader_view_original),
                                style = MaterialTheme.typography.labelLarge,
                                color = textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
