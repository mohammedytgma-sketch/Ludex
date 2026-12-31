package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.remote.GameDealsService
import com.example.model.DealsUiState
import com.example.model.StoreDeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras

@Composable
fun ProDealsCard(
    isPro: Boolean,
    state: DealsUiState,
    onRetry: () -> Unit,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocalOffer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Best Deals & Store Links",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            PillTag(
                text = if (isPro) "PRO" else "PRO ONLY",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }

        if (!isPro) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onUpgradeClick)
                    .testTag("deals_locked_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Compare Steam, Epic, PlayStation & more",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Upgrade to Ludex Pro for live Steam & Epic pricing and store links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return@Column
        }

        when (state) {
            DealsUiState.Idle,
            DealsUiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Checking Steam, Epic & store links…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is DealsUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onRetry)
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                        )
                    }
                }
            }

            is DealsUiState.Success -> {
                val info = state.info
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_deals_card")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        info.deals.forEachIndexed { index, deal ->
                            StoreDealRow(
                                deal = deal,
                                onClick = {
                                    val safeUrl = GameDealsService.safeStoreUrl(deal.storeUrl)
                                    if (safeUrl != null) {
                                        try {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                                            )
                                        } catch (_: ActivityNotFoundException) {
                                            // Ignore silently when device has no browser
                                        }
                                    }
                                }
                            )
                            if (index < info.deals.lastIndex) {
                                HorizontalDivider(
                                    color = ext.subtleDivider,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }
                        if (info.dealAdvice.isNotBlank()) {
                            HorizontalDivider(color = ext.subtleDivider)
                            Text(
                                text = info.dealAdvice,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class CompactPriceDisplay(
    val compactPrice: String,
    val extraNote: String?
)

private val LeadingPriceRegex = Regex(
    """^(\$[\d,]+(?:\.\d{1,2})?|€[\d,]+(?:\.\d{1,2})?|£[\d,]+(?:\.\d{1,2})?|Free to Play|Free Now|Free|N/A|TBA)\b[\s\-–—·:,]*(.*)$""",
    RegexOption.IGNORE_CASE
)

private fun splitCompactPrice(rawPriceText: String): CompactPriceDisplay {
    val trimmed = rawPriceText.trim()
    if (trimmed.isEmpty()) return CompactPriceDisplay(compactPrice = "Check", extraNote = null)

    // Handle formats like "$39.99 (Regularly discounted to $19.99)"
    val match = LeadingPriceRegex.matchEntire(trimmed)
    if (match != null) {
        val price = match.groupValues[1].trim()
        val remainder = match.groupValues[2]
            .trim()
            .removePrefix("(")
            .removeSuffix(")")
            .trim()
            .ifBlank { null }
        return CompactPriceDisplay(compactPrice = price, extraNote = remainder)
    }

    // Fallback: split on parenthetical note if present
    val parenIndex = trimmed.indexOf('(')
    if (parenIndex > 0) {
        val head = trimmed.substring(0, parenIndex).trim()
        val tail = trimmed.substring(parenIndex)
            .trim()
            .removePrefix("(")
            .removeSuffix(")")
            .trim()
            .ifBlank { null }
        if (head.isNotEmpty() && head.length <= 16) {
            return CompactPriceDisplay(compactPrice = head, extraNote = tail)
        }
    }

    return if (trimmed.length > 14) {
        CompactPriceDisplay(compactPrice = "Check", extraNote = trimmed)
    } else {
        CompactPriceDisplay(compactPrice = trimmed, extraNote = null)
    }
}

@Composable
private fun StoreDealRow(
    deal: StoreDeal,
    onClick: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    val priceDisplay = splitCompactPrice(deal.priceText)
    val subtitleParts = buildList {
        if (deal.platformLabel.isNotBlank()) add(deal.platformLabel.trim())
        if (!priceDisplay.extraNote.isNullOrBlank()) {
            add(priceDisplay.extraNote)
        } else if (deal.dealNote.isNotBlank()) {
            add(deal.dealNote.trim())
        }
    }
    val subtitleText = subtitleParts.joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("store_deal_${deal.storeName.lowercase().replace(' ', '_')}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (deal.storeName == "Steam" || deal.storeName == "Epic Games Store") {
                    Icons.Rounded.Storefront
                } else {
                    Icons.Rounded.SportsEsports
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = deal.storeName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (deal.isLivePrice) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ext.scoreAcclaimBg
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ext.scoreAcclaim,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                if (deal.discountPercent > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "-${deal.discountPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (subtitleText.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.mutedText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.widthIn(max = 108.dp)
        ) {
            Text(
                text = priceDisplay.compactPrice,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!deal.originalPrice.isNullOrBlank()) {
                Text(
                    text = deal.originalPrice,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                    textDecoration = TextDecoration.LineThrough,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = "Open ${deal.storeName}",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
    }
}
