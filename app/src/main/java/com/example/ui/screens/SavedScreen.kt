package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAddCheck
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SubscriptionConfig
import com.example.model.GameSummary
import com.example.model.SavedFilter
import com.example.ui.components.GameSummaryCard
import com.example.ui.components.ListPickerSheet
import com.example.ui.components.ProHeaderButton
import com.example.ui.components.matchesStatusList
import com.example.ui.theme.LudexThemeExtras

@Composable
fun SavedScreen(
    filter: SavedFilter,
    bookmarkedGames: List<GameSummary>,
    historyGames: List<GameSummary>,
    isPro: Boolean,
    selectedCustomList: String,
    availableCustomLists: List<String>,
    onFilterChange: (SavedFilter) -> Unit,
    onSelectCustomList: (String) -> Unit,
    onAssignList: (String, String) -> Unit,
    onGameClick: (String) -> Unit,
    onRemoveBookmark: (String) -> Unit,
    onExploreClick: () -> Unit,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    var listPickerTarget by remember { mutableStateOf<GameSummary?>(null) }

    val itemsToShow = remember(filter, bookmarkedGames, historyGames, isPro, selectedCustomList) {
        if (filter != SavedFilter.BOOKMARKS) {
            historyGames
        } else if (!isPro || selectedCustomList.equals("All", ignoreCase = true)) {
            bookmarkedGames
        } else {
            bookmarkedGames.filter { matchesStatusList(it.customList, selectedCustomList) }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.saved_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isPro) {
                                stringResource(R.string.pro_saved_unlimited_badge, bookmarkedGames.size)
                            } else {
                                stringResource(
                                    R.string.pro_saved_limit_badge,
                                    bookmarkedGames.size,
                                    SubscriptionConfig.FREE_BOOKMARK_LIMIT
                                )
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!isPro && bookmarkedGames.size >= SubscriptionConfig.FREE_BOOKMARK_LIMIT) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    ProHeaderButton(
                        isPro = isPro,
                        onClick = onUpgradeClick
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))

                // Minimal segmented filter pill bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, ext.hairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SegmentPill(
                            label = stringResource(R.string.saved_tab_bookmarks),
                            count = bookmarkedGames.size,
                            selected = filter == SavedFilter.BOOKMARKS,
                            testTag = "saved_tab_bookmarks",
                            onClick = { onFilterChange(SavedFilter.BOOKMARKS) },
                            modifier = Modifier.weight(1f)
                        )
                        SegmentPill(
                            label = stringResource(R.string.saved_tab_history),
                            count = historyGames.size,
                            selected = filter == SavedFilter.HISTORY,
                            testTag = "saved_tab_history",
                            onClick = { onFilterChange(SavedFilter.HISTORY) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (filter == SavedFilter.BOOKMARKS) {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (isPro) {
                        val chipItems = remember(availableCustomLists) {
                            listOf("All") + availableCustomLists
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(chipItems, key = { "list_chip_$it" }) { listName ->
                                val selected = selectedCustomList.equals(listName, ignoreCase = true)
                                val count = if (listName.equals("All", ignoreCase = true)) {
                                    bookmarkedGames.size
                                } else {
                                    bookmarkedGames.count { matchesStatusList(it.customList, listName) }
                                }
                                val statusIcon = when (listName.lowercase()) {
                                    "playing now" -> Icons.Rounded.PlayArrow
                                    "completed" -> Icons.Rounded.CheckCircle
                                    "wishlist" -> Icons.Rounded.Bookmark
                                    "dropped" -> Icons.Rounded.Cancel
                                    else -> null
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surface
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) MaterialTheme.colorScheme.primary else ext.hairlineBorder
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelectCustomList(listName) }
                                        .testTag("saved_list_filter_${listName.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (statusIcon != null) {
                                            Icon(
                                                imageVector = statusIcon,
                                                contentDescription = null,
                                                tint = if (selected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "$listName · $count",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onUpgradeClick)
                                .testTag("saved_custom_lists_locked_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = "Pro feature",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.saved_pro_lists_locked),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (itemsToShow.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (filter == SavedFilter.BOOKMARKS) {
                                    Icons.Outlined.Bookmarks
                                } else {
                                    Icons.Outlined.History
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    val emptyCustomList = filter == SavedFilter.BOOKMARKS &&
                        isPro && !selectedCustomList.equals("All", ignoreCase = true)
                    Text(
                        text = when {
                            emptyCustomList -> "No games in $selectedCustomList"
                            filter == SavedFilter.BOOKMARKS -> stringResource(R.string.saved_empty_title)
                            else -> stringResource(R.string.discover_section_recent)
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when {
                            emptyCustomList -> "Tap any saved game’s list badge to move it into $selectedCustomList."
                            filter == SavedFilter.BOOKMARKS -> stringResource(R.string.saved_empty_subtitle)
                            else -> stringResource(R.string.saved_history_empty)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                    Button(
                        onClick = {
                            if (emptyCustomList) onSelectCustomList("All") else onExploreClick()
                        },
                        modifier = Modifier.testTag("saved_explore_button")
                    ) {
                        Text(if (emptyCustomList) "Show All Saved" else stringResource(R.string.saved_explore_cta))
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(itemsToShow, key = { "saved_${filter.name}_${it.id}" }) { game ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            GameSummaryCard(
                                game = game,
                                onClick = { onGameClick(game.title) },
                                onRemoveBookmark = if (filter == SavedFilter.BOOKMARKS) {
                                    { onRemoveBookmark(game.id) }
                                } else {
                                    null
                                }
                            )
                            if (filter == SavedFilter.BOOKMARKS && isPro) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Start
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (game.customList.isNotBlank()) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        border = BorderStroke(1.dp, ext.hairlineBorder),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { listPickerTarget = game }
                                            .testTag("saved_assign_list_${game.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PlaylistAddCheck,
                                                contentDescription = "Change list",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = game.customList.ifBlank { "Add to List" },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (game.customList.isNotBlank()) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }
            }
        }
    }

    listPickerTarget?.let { target ->
        ListPickerSheet(
            gameTitle = target.title,
            currentList = target.customList,
            availableLists = availableCustomLists,
            onSelectList = { chosen -> onAssignList(target.id, chosen) },
            onDismiss = { listPickerTarget = null }
        )
    }
}

@Composable
private fun SegmentPill(
    label: String,
    count: Int,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label · $count",
                style = MaterialTheme.typography.labelLarge,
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
