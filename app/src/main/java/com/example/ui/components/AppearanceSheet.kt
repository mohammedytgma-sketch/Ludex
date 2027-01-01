package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewStream
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.CardDensity
import com.example.ui.theme.DarkSurfaceStyle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexAppearance
import com.example.ui.theme.LudexThemeExtras
import com.example.ui.theme.TextScaleOption
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.customAccentPreviewColor
import com.example.ui.theme.toHexRgbString
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeSelectorSheet(
    currentMode: ThemeMode,
    currentAccent: AccentTheme,
    appearance: LudexAppearance,
    isPro: Boolean,
    displayName: String,
    onSelectMode: (ThemeMode) -> Unit,
    onSelectDarkSurface: (DarkSurfaceStyle) -> Unit,
    onSelectAccent: (AccentTheme) -> Unit,
    onPreviewCustomAccent: (Float, Float) -> Unit,
    onCommitCustomAccent: (Float, Float) -> Unit,
    onSelectCardDensity: (CardDensity) -> Unit,
    onSelectTextScale: (TextScaleOption) -> Unit,
    onOpenProModal: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ext = LudexThemeExtras.colors

    var draftHue by remember { mutableFloatStateOf(appearance.customAccentHue) }
    var draftSat by remember { mutableFloatStateOf(appearance.customAccentSaturation) }

    LaunchedEffect(appearance.customAccentHue, appearance.customAccentSaturation) {
        draftHue = appearance.customAccentHue
        draftSat = appearance.customAccentSaturation
    }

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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.theme_sheet_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.theme_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Ludex Pro Status Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isPro) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.58f)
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
                                "All presets & custom color picker unlocked"
                            } else {
                                "Unlock all gaming palettes & custom color picker"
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

            // 1. Theme Mode (Dark / Light / System)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppearanceModeChip(
                    label = stringResource(R.string.theme_dark),
                    icon = Icons.Outlined.DarkMode,
                    selected = currentMode == ThemeMode.DARK,
                    testTag = "theme_option_dark",
                    onClick = { onSelectMode(ThemeMode.DARK) },
                    modifier = Modifier.weight(1f)
                )
                AppearanceModeChip(
                    label = stringResource(R.string.theme_light),
                    icon = Icons.Outlined.LightMode,
                    selected = currentMode == ThemeMode.LIGHT,
                    testTag = "theme_option_light",
                    onClick = { onSelectMode(ThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f)
                )
                AppearanceModeChip(
                    label = stringResource(R.string.theme_system),
                    icon = Icons.Outlined.SettingsBrightness,
                    selected = currentMode == ThemeMode.SYSTEM,
                    testTag = "theme_option_system",
                    onClick = { onSelectMode(ThemeMode.SYSTEM) },
                    modifier = Modifier.weight(1f)
                )
            }

            // 2. Dark Surface Style (Ludex Slate vs AMOLED Pitch Black)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.appearance_dark_surface_title).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.mutedText
                    )
                    if (currentMode == ThemeMode.LIGHT) {
                        Text(
                            text = stringResource(R.string.appearance_dark_surface_light_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DarkSurfaceCard(
                        title = stringResource(R.string.appearance_surface_slate),
                        subtitle = DarkSurfaceStyle.SLATE.subtitle,
                        previewBg = Color(0xFF0B0D10),
                        previewCard = Color(0xFF191D24),
                        selected = appearance.darkSurfaceStyle == DarkSurfaceStyle.SLATE,
                        testTag = "appearance_surface_slate",
                        onClick = { onSelectDarkSurface(DarkSurfaceStyle.SLATE) },
                        modifier = Modifier.weight(1f)
                    )
                    DarkSurfaceCard(
                        title = stringResource(R.string.appearance_surface_amoled),
                        subtitle = DarkSurfaceStyle.AMOLED.subtitle,
                        previewBg = Color(0xFF000000),
                        previewCard = Color(0xFF111419),
                        selected = appearance.darkSurfaceStyle == DarkSurfaceStyle.AMOLED,
                        testTag = "appearance_surface_amoled",
                        onClick = { onSelectDarkSurface(DarkSurfaceStyle.AMOLED) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            HorizontalDivider(color = ext.subtleDivider)

            // 3. Accent Palette (7 presets + Custom) in clean 2x4 grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                val rows = remember { AccentTheme.entries.chunked(4) }
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { accent ->
                            val locked = accent.isProOnly && !isPro
                            val effectiveSelected = if (isPro) {
                                currentAccent == accent
                            } else {
                                accent == AccentTheme.LIME
                            }
                            val swatchColor = when {
                                accent == AccentTheme.CUSTOM -> customAccentPreviewColor(draftHue, draftSat)
                                ext.isDark -> accent.darkPrimary
                                else -> accent.lightPrimary
                            }
                            AccentSwatchTile(
                                accent = accent,
                                swatchColor = swatchColor,
                                selected = effectiveSelected,
                                locked = locked,
                                isDark = ext.isDark,
                                onClick = {
                                    if (locked) {
                                        onDismiss()
                                        onOpenProModal()
                                    } else {
                                        onSelectAccent(accent)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Interactive Custom Color Picker Card (PRO Exclusive)
                CustomColorPickerCard(
                    hue = draftHue,
                    saturation = draftSat,
                    isActive = isPro && currentAccent == AccentTheme.CUSTOM,
                    isPro = isPro,
                    onHueChange = { newHue ->
                        draftHue = newHue
                        onPreviewCustomAccent(newHue, draftSat)
                    },
                    onSaturationChange = { newSat ->
                        draftSat = newSat
                        onPreviewCustomAccent(draftHue, newSat)
                    },
                    onCommit = {
                        onCommitCustomAccent(draftHue, draftSat)
                    },
                    onLockedClick = {
                        onDismiss()
                        onOpenProModal()
                    }
                )
            }

            HorizontalDivider(color = ext.subtleDivider)

            // 4. Display Density (Card Layout)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.appearance_card_layout_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.mutedText
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CardDensityOptionCard(
                        title = stringResource(R.string.appearance_card_comfortable),
                        subtitle = stringResource(R.string.appearance_card_comfortable_sub),
                        icon = Icons.Outlined.ViewAgenda,
                        selected = appearance.cardDensity == CardDensity.COMFORTABLE,
                        testTag = "appearance_density_comfortable",
                        onClick = { onSelectCardDensity(CardDensity.COMFORTABLE) },
                        modifier = Modifier.weight(1f)
                    )
                    CardDensityOptionCard(
                        title = stringResource(R.string.appearance_card_compact),
                        subtitle = stringResource(R.string.appearance_card_compact_sub),
                        icon = Icons.Outlined.ViewStream,
                        selected = appearance.cardDensity == CardDensity.COMPACT,
                        testTag = "appearance_density_compact",
                        onClick = { onSelectCardDensity(CardDensity.COMPACT) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 5. Text Size Selector
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.appearance_text_size_title).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.mutedText
                    )
                    Text(
                        text = "${(appearance.textScale.scaleFactor * 100f).roundToInt()}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextScaleOption.entries.forEach { option ->
                        val selected = appearance.textScale == option
                        val label = when (option) {
                            TextScaleOption.SMALL -> stringResource(R.string.appearance_text_small)
                            TextScaleOption.DEFAULT -> stringResource(R.string.appearance_text_default)
                            TextScaleOption.LARGE -> stringResource(R.string.appearance_text_large)
                        }
                        Surface(
                            onClick = { onSelectTextScale(option) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else ext.hairlineBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("appearance_text_${option.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Aa",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.appearance_text_preview),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = ext.subtleDivider)

            // Account section
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.account_section_title).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.mutedText
                )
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
                        border = BorderStroke(1.dp, ext.hairlineBorder),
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
}

@Composable
private fun AppearanceModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.hairlineBorder
        ),
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DarkSurfaceCard(
    title: String,
    subtitle: String,
    previewBg: Color,
    previewCard: Color,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.hairlineBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Mini surface preview swatch
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(previewBg)
                    .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .padding(horizontal = 4.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(previewCard)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AccentSwatchTile(
    accent: AccentTheme,
    swatchColor: Color,
    selected: Boolean,
    locked: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) swatchColor else ext.hairlineBorder
        ),
        modifier = modifier
            .height(60.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("accent_swatch_${accent.name.lowercase()}")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (accent == AccentTheme.CUSTOM) {
                            Brush.sweepGradient(
                                listOf(
                                    Color.Red,
                                    Color.Yellow,
                                    Color.Green,
                                    Color.Cyan,
                                    Color.Blue,
                                    Color.Magenta,
                                    Color.Red
                                )
                            )
                        } else {
                            Brush.linearGradient(listOf(swatchColor, swatchColor))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Pro palette",
                        tint = Color(0xFF0B0D10),
                        modifier = Modifier.size(11.dp)
                    )
                } else if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = if (accent == AccentTheme.CUSTOM) {
                            Color.White
                        } else if (isDark) {
                            accent.darkOnPrimary
                        } else {
                            accent.lightOnPrimary
                        },
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = accent.shortName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CustomColorPickerCard(
    hue: Float,
    saturation: Float,
    isActive: Boolean,
    isPro: Boolean,
    onHueChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onCommit: () -> Unit,
    onLockedClick: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    val previewColor = remember(hue, saturation) { customAccentPreviewColor(hue, saturation) }
    val hexText = remember(previewColor) { previewColor.toHexRgbString() }
    val hueSpectrum = remember {
        listOf(
            Color.hsv(0f, 1f, 1f),
            Color.hsv(60f, 1f, 1f),
            Color.hsv(120f, 1f, 1f),
            Color.hsv(180f, 1f, 1f),
            Color.hsv(240f, 1f, 1f),
            Color.hsv(300f, 1f, 1f),
            Color.hsv(360f, 1f, 1f)
        )
    }
    val satSpectrum = remember(hue) {
        listOf(
            Color.hsv(hue, 0.2f, 0.96f),
            Color.hsv(hue, 1f, 0.96f)
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) previewColor else ext.hairlineBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (!isPro) Modifier.clickable(onClick = onLockedClick) else Modifier)
            .testTag("appearance_custom_color_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(previewColor)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Colorize,
                            contentDescription = null,
                            tint = Color(0xFF0A0D0E),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.appearance_custom_picker_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!isPro) {
                            Text(
                                text = stringResource(R.string.appearance_custom_picker_locked_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!isPro) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(R.string.pro_badge_label),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            letterSpacing = 0.6.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, ext.hairlineBorder)
                    ) {
                        Text(
                            text = hexText,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Hue slider
            GradientSliderRow(
                label = stringResource(R.string.appearance_hue_label),
                valueLabel = "${hue.roundToInt()}°",
                value = hue,
                valueRange = 0f..360f,
                gradientColors = hueSpectrum,
                enabled = isPro,
                thumbColor = previewColor,
                testTag = "custom_hue_slider",
                onValueChange = onHueChange,
                onValueChangeFinished = onCommit
            )

            // Saturation slider
            GradientSliderRow(
                label = stringResource(R.string.appearance_saturation_label),
                valueLabel = "${(saturation * 100f).roundToInt()}%",
                value = saturation,
                valueRange = 0.2f..1f,
                gradientColors = satSpectrum,
                enabled = isPro,
                thumbColor = previewColor,
                testTag = "custom_saturation_slider",
                onValueChange = onSaturationChange,
                onValueChangeFinished = onCommit
            )
        }
    }
}

@Composable
private fun GradientSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    gradientColors: List<Color>,
    enabled: Boolean,
    thumbColor: Color,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueLabel,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .padding(horizontal = 2.dp)
            ) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = if (enabled) gradientColors else gradientColors.map { it.copy(alpha = 0.35f) }
                    ),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                enabled = enabled,
                colors = SliderDefaults.colors(
                    thumbColor = if (enabled) thumbColor else Color.Gray,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    disabledActiveTrackColor = Color.Transparent,
                    disabledInactiveTrackColor = Color.Transparent,
                    disabledThumbColor = Color.Gray.copy(alpha = 0.7f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag)
            )
        }
    }
}

@Composable
private fun CardDensityOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.hairlineBorder
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
