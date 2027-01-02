package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SubscriptionConfig
import com.example.model.GameDossier
import com.example.model.QaMessage
import com.example.model.isMobileGame
import com.example.ui.theme.LudexThemeExtras

@Composable
fun AiGameCoachCard(
    dossier: GameDossier,
    isPro: Boolean,
    remainingQuestions: Int,
    dailyLimit: Int = SubscriptionConfig.FREE_AI_COACH_DAILY_LIMIT,
    qaMessages: List<QaMessage>,
    qaLoading: Boolean,
    qaError: String?,
    onAskQuestion: (String) -> Unit,
    onRetryLastQuestion: () -> Unit,
    onClearChat: () -> Unit,
    onUpgradeClick: () -> Unit,
    adCredits: Int = 0,
    isAdLoading: Boolean = false,
    onWatchAdClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    val focusManager = LocalFocusManager.current
    var questionDraft by rememberSaveable(dossier.id) { mutableStateOf("") }
    val isLimitReached = !isPro && remainingQuestions <= 0 && adCredits <= 0

    val quickPrompts = remember(dossier.id, dossier.genres, dossier.platforms) {
        buildCoachQuickPrompts(dossier)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isPro) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_game_coach_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Flagship gradient header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer.copy(
                                    alpha = if (ext.isDark) 0.36f else 0.55f
                                ),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.detail_section_ask),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.detail_ask_subtitle, dossier.title),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CoachQuotaBadge(
                        isPro = isPro,
                        remaining = remainingQuestions,
                        adCredits = adCredits,
                        dailyLimit = dailyLimit,
                        onClick = { if (!isPro) onUpgradeClick() }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Quick suggestion chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEachIndexed { idx, promptText ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !qaLoading) {
                                    focusManager.clearFocus()
                                    if (isLimitReached) {
                                        onUpgradeClick()
                                    } else {
                                        onAskQuestion(promptText)
                                    }
                                }
                                .testTag("coach_quick_prompt_$idx")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLimitReached) {
                                        Icons.Rounded.Lock
                                    } else {
                                        Icons.Rounded.Bolt
                                    },
                                    contentDescription = null,
                                    tint = if (isLimitReached) {
                                        ext.mutedText
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = promptText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Conversation header with clear action when messages exist
                if (qaMessages.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPro) "Priority Coaching Thread" else "Coaching Thread",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        IconButton(
                            onClick = onClearChat,
                            enabled = !qaLoading,
                            modifier = Modifier.testTag("coach_clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.detail_ask_clear_cd),
                                tint = ext.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.detail_coach_empty_hint, dossier.title),
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.mutedText
                    )
                }

                // Interactive chat messages
                qaMessages.forEach { msg ->
                    CoachMessageBubble(msg = msg)
                }

                // Streaming / Thinking indicator
                AnimatedVisibility(
                    visible = qaLoading && (qaMessages.isEmpty() || qaMessages.last().isUser)
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isPro) {
                                stringResource(R.string.detail_coach_thinking_pro)
                            } else {
                                stringResource(R.string.detail_coach_thinking, dossier.title)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Real error banner with Retry
                if (qaError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = qaError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onRetryLastQuestion,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("coach_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.detail_coach_retry))
                            }
                        }
                    }
                }

                // Ad credit ready hint when daily limit is hit but user earned a rewarded use
                AnimatedVisibility(visible = !isPro && remainingQuestions <= 0 && adCredits > 0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("coach_ad_credit_ready_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.ads_coach_credit_ready_hint, adCredits),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                // Free daily limit reached upsell card with rewarded video option
                AnimatedVisibility(visible = isLimitReached) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(
                            alpha = if (ext.isDark) 0.25f else 0.45f
                        ),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("coach_limit_reached_banner")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.detail_coach_limit_title, dailyLimit),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = stringResource(R.string.detail_coach_limit_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onWatchAdClick,
                                enabled = !isAdLoading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("coach_watch_ad_button")
                            ) {
                                if (isAdLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.ads_loading_ad),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayCircleOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.ads_watch_short_ad_cta),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Button(
                                onClick = onUpgradeClick,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("coach_upgrade_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.detail_coach_upgrade_cta),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Input row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = questionDraft,
                        onValueChange = { questionDraft = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.detail_ask_placeholder, dossier.title),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (isLimitReached) {
                                    focusManager.clearFocus()
                                    onUpgradeClick()
                                } else if (questionDraft.isNotBlank() && !qaLoading) {
                                    val q = questionDraft
                                    questionDraft = ""
                                    focusManager.clearFocus()
                                    onAskQuestion(q)
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = ext.hairlineBorder,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_ask_input")
                    )
                    Surface(
                        shape = CircleShape,
                        color = when {
                            isLimitReached -> MaterialTheme.colorScheme.primary
                            questionDraft.isNotBlank() && !qaLoading -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(enabled = !qaLoading && (isLimitReached || questionDraft.isNotBlank())) {
                                focusManager.clearFocus()
                                if (isLimitReached) {
                                    onUpgradeClick()
                                } else {
                                    val q = questionDraft
                                    questionDraft = ""
                                    onAskQuestion(q)
                                }
                            }
                            .testTag("detail_ask_send_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isLimitReached) {
                                    Icons.Rounded.Lock
                                } else {
                                    Icons.AutoMirrored.Rounded.Send
                                },
                                contentDescription = stringResource(R.string.detail_ask_send_cd),
                                tint = when {
                                    isLimitReached -> MaterialTheme.colorScheme.onPrimary
                                    questionDraft.isNotBlank() && !qaLoading -> MaterialTheme.colorScheme.onPrimary
                                    else -> ext.mutedText
                                },
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CoachQuotaBadge(
    isPro: Boolean,
    remaining: Int,
    adCredits: Int,
    dailyLimit: Int,
    onClick: () -> Unit
) {
    val hasAdCredit = !isPro && remaining <= 0 && adCredits > 0
    val containerColor = when {
        isPro || hasAdCredit -> MaterialTheme.colorScheme.primaryContainer
        remaining <= 0 -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        isPro || hasAdCredit -> MaterialTheme.colorScheme.onPrimaryContainer
        remaining <= 0 -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val borderColor = when {
        isPro || hasAdCredit -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        remaining <= 0 -> MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
        else -> LudexThemeExtras.colors.hairlineBorder
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = !isPro, onClick = onClick)
            .testTag("coach_quota_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isPro) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
            } else if (hasAdCredit) {
                Icon(
                    imageVector = Icons.Rounded.PlayCircleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = when {
                    isPro -> stringResource(R.string.detail_coach_pro_unlimited)
                    hasAdCredit -> if (adCredits == 1) {
                        stringResource(R.string.ads_credit_ready_badge)
                    } else {
                        stringResource(R.string.ads_credits_ready_badge, adCredits)
                    }
                    else -> stringResource(R.string.detail_coach_free_remaining, remaining.coerceAtLeast(0), dailyLimit)
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun CoachMessageBubble(msg: QaMessage) {
    val ext = LudexThemeExtras.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = if (msg.isUser) {
                RoundedCornerShape(topStart = 16.dp, topEnd = 4.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
            } else {
                RoundedCornerShape(topStart = 4.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 16.dp)
            },
            color = if (msg.isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = if (msg.isUser) null else BorderStroke(1.dp, ext.hairlineBorder),
            modifier = Modifier.widthIn(max = 540.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!msg.isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "AI Coach",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (msg.isPriority) {
                            Spacer(modifier = Modifier.height(1.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = stringResource(R.string.detail_coach_priority_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (msg.isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
        }
    }
}

private fun buildCoachQuickPrompts(dossier: GameDossier): List<String> {
    val genreText = dossier.genres.joinToString(" ").lowercase()
    val isMobile = dossier.isMobileGame()
    val isRacing = "racing" in genreText || "driving" in genreText || "motorsport" in genreText
    val isSports = "sport" in genreText || "football" in genreText || "soccer" in genreText
    val isShooter = "shooter" in genreText || "fps" in genreText || "battle royale" in genreText

    return when {
        isRacing -> listOf(
            "Best starter car & upgrades?",
            "Best tuning for grip & speed?",
            if (isMobile) "Best mobile settings for 60fps?" else "Best graphics settings for 60fps?",
            "Fastest way to earn credits?"
        )

        isSports -> listOf(
            "Best beginner tactics & setup?",
            "Best formation or playstyle?",
            "Best graphics settings for 60fps?",
            "How to improve fast?"
        )

        isShooter && isMobile -> listOf(
            "Best beginner loadout?",
            "Best sensitivity & HUD layout?",
            "Best graphics settings for 60fps?",
            "Tips to win more gunfights?"
        )

        isShooter -> listOf(
            "Best beginner loadout?",
            "Best graphics settings for 60fps?",
            "Tips to climb ranked fast?",
            "Best controller/mouse settings?"
        )

        else -> listOf(
            "Best beginner build?",
            "How to beat the final boss?",
            "Best graphics settings for 60fps?",
            "Early game tips to avoid mistakes?"
        )
    }
}
