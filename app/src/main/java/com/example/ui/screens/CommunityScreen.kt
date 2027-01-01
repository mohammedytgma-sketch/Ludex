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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideogameAsset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.remote.CommunityComment
import com.example.data.remote.CommunityFeedUiState
import com.example.data.remote.CommunityFilter
import com.example.data.remote.CommunityPost
import com.example.data.remote.CommunityPostType
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.CommunityAvatar
import com.example.ui.components.CommunityClipPreviewCard
import com.example.ui.components.CommunityImageViewerDialog
import com.example.ui.components.CommunityPostImage
import com.example.ui.components.CreatePostSheet
import com.example.ui.components.ProGoldBadge
import com.example.ui.components.StarRatingDisplay
import com.example.ui.components.formatCommunityTimestamp
import com.example.ui.components.openSafeHttpsClipUrl
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras

@Composable
fun CommunityScreen(
    feedState: CommunityFeedUiState,
    selectedFilter: CommunityFilter,
    currentUserId: String,
    isAdmin: Boolean,
    isPublishing: Boolean,
    publishError: String?,
    activeCommentsPost: CommunityPost?,
    comments: List<CommunityComment>,
    isCommentsLoading: Boolean,
    isSendingComment: Boolean,
    onSelectFilter: (CommunityFilter) -> Unit,
    onCreatePost: (
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String?,
        clipUrl: String?
    ) -> Unit,
    onUpdatePost: (
        postId: String,
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String?,
        clipUrl: String?
    ) -> Unit,
    onClearPublishError: () -> Unit,
    onToggleLike: (String) -> Unit,
    onOpenComments: (CommunityPost) -> Unit,
    onCloseComments: () -> Unit,
    onSendComment: (String) -> Unit,
    onDeletePost: (String) -> Unit,
    onDeleteComment: (postId: String, commentId: String) -> Unit,
    onGameTagClick: (String) -> Unit,
    onRetryFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LudexThemeExtras.colors
    val context = LocalContext.current
    var showCreateSheet by remember { mutableStateOf(false) }
    var editingPost by remember { mutableStateOf<CommunityPost?>(null) }
    var fullscreenImageBase64 by remember { mutableStateOf<String?>(null) }
    var pendingDeletePost by remember { mutableStateOf<CommunityPost?>(null) }
    var pendingDeleteComment by remember { mutableStateOf<CommunityComment?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.community_title),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        if (isAdmin) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.community_admin_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.community_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CommunityFilter.entries) { filter ->
                        val selected = filter == selectedFilter
                        Surface(
                            onClick = { onSelectFilter(filter) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            border = if (selected) null else BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("community_filter_${filter.name.lowercase()}")
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }

            // Feed Content
            when (feedState) {
                CommunityFeedUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                is CommunityFeedUiState.Error -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, ext.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = feedState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Button(
                                    onClick = onRetryFeed,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("community_retry_button")
                                ) {
                                    Text(stringResource(R.string.search_retry))
                                }
                            }
                        }
                    }
                }

                is CommunityFeedUiState.Success -> {
                    val filteredPosts = if (selectedFilter.postTypeKey == null) {
                        feedState.posts
                    } else {
                        feedState.posts.filter {
                            it.postType.equals(selectedFilter.postTypeKey, ignoreCase = true)
                        }
                    }
                    if (filteredPosts.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, ext.hairlineBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 40.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Forum,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.community_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.community_empty_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Button(
                                        onClick = {
                                            onClearPublishError()
                                            showCreateSheet = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("community_empty_cta")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.community_empty_cta),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        items(filteredPosts, key = { it.id }) { post ->
                            val isAuthor = currentUserId.isNotBlank() && post.authorId == currentUserId
                            CommunityPostCard(
                                post = post,
                                isLikedByMe = currentUserId.isNotBlank() && currentUserId in post.likedBy,
                                canEdit = isAuthor,
                                canDelete = isAdmin || isAuthor,
                                onLikeClick = { onToggleLike(post.id) },
                                onCommentsClick = { onOpenComments(post) },
                                onEditClick = {
                                    onClearPublishError()
                                    editingPost = post
                                },
                                onDeleteClick = { pendingDeletePost = post },
                                onGameTagClick = { onGameTagClick(post.gameTag) },
                                onImageClick = { b64 -> fullscreenImageBase64 = b64 },
                                onOpenClip = { url -> openSafeHttpsClipUrl(context, url) }
                            )
                        }
                    }
                }
            }
        }

        // Floating '+' Create Post button
        FloatingActionButton(
            onClick = {
                onClearPublishError()
                showCreateSheet = true
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .size(56.dp)
                .testTag("community_fab_create_post")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.community_create_post_cd),
                modifier = Modifier.size(26.dp)
            )
        }
    }

    if (showCreateSheet || editingPost != null) {
        val targetPost = editingPost
        CreatePostSheet(
            editingPost = targetPost,
            isPublishing = isPublishing,
            errorMessage = publishError,
            onPublish = { gameTag, postType, rating, text, imageBase64, clipUrl ->
                if (targetPost != null) {
                    onUpdatePost(targetPost.id, gameTag, postType, rating, text, imageBase64, clipUrl)
                } else {
                    onCreatePost(gameTag, postType, rating, text, imageBase64, clipUrl)
                }
                showCreateSheet = false
                editingPost = null
            },
            onDismiss = {
                showCreateSheet = false
                editingPost = null
            }
        )
    }

    fullscreenImageBase64?.let { b64 ->
        CommunityImageViewerDialog(
            base64 = b64,
            onDismiss = { fullscreenImageBase64 = null }
        )
    }

    if (activeCommentsPost != null) {
        CommentsBottomSheet(
            post = activeCommentsPost,
            comments = comments,
            isLoading = isCommentsLoading,
            isSending = isSendingComment,
            currentUserId = currentUserId,
            isAdmin = isAdmin,
            onSendComment = onSendComment,
            onRequestDeleteComment = { pendingDeleteComment = it },
            onDismiss = onCloseComments
        )
    }

    pendingDeletePost?.let { post ->
        AlertDialog(
            onDismissRequest = { pendingDeletePost = null },
            title = { Text(stringResource(R.string.community_delete_post_title)) },
            text = { Text(stringResource(R.string.community_delete_post_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePost(post.id)
                        pendingDeletePost = null
                    },
                    modifier = Modifier.testTag("confirm_delete_post_button")
                ) {
                    Text(
                        text = stringResource(R.string.community_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePost = null }) {
                    Text(stringResource(R.string.community_cancel))
                }
            }
        )
    }

    pendingDeleteComment?.let { comment ->
        AlertDialog(
            onDismissRequest = { pendingDeleteComment = null },
            title = { Text(stringResource(R.string.community_delete_comment_title)) },
            text = { Text(stringResource(R.string.community_delete_comment_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteComment(comment.postId, comment.id)
                        pendingDeleteComment = null
                    },
                    modifier = Modifier.testTag("confirm_delete_comment_button")
                ) {
                    Text(
                        text = stringResource(R.string.community_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteComment = null }) {
                    Text(stringResource(R.string.community_cancel))
                }
            }
        )
    }
}

@Composable
private fun CommunityPostCard(
    post: CommunityPost,
    isLikedByMe: Boolean,
    canEdit: Boolean,
    canDelete: Boolean,
    onLikeClick: () -> Unit,
    onCommentsClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onGameTagClick: () -> Unit,
    onImageClick: (String) -> Unit,
    onOpenClip: (String) -> Unit
) {
    val ext = LudexThemeExtras.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_post_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Author Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CommunityAvatar(
                    name = post.authorName,
                    photoUrl = post.authorPhotoUrl,
                    isPro = post.authorIsPro,
                    size = 42.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (post.authorIsPro) {
                            ProGoldBadge()
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.postType,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        Text(
                            text = formatCommunityTimestamp(post.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.mutedText
                        )
                        if (post.edited) {
                            Text(
                                text = "• ${stringResource(R.string.community_edited_label)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.mutedText
                            )
                        }
                    }
                }
                if (canEdit || canDelete) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (canEdit) {
                            IconButton(
                                onClick = onEditClick,
                                modifier = Modifier.testTag("post_edit_${post.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = stringResource(R.string.community_edit_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        if (canDelete) {
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier.testTag("post_delete_${post.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.community_delete_cd),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Game Tag Pill + Optional Star Rating
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onGameTagClick)
                        .testTag("post_game_tag_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideogameAsset,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = post.gameTag,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                post.rating?.takeIf { it in 1..5 }?.let { stars ->
                    StarRatingDisplay(rating = stars)
                }
            }

            // Post Text
            Text(
                text = post.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Attached Compressed Photo
            post.imageBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
                CommunityPostImage(
                    base64 = b64,
                    contentDescription = "${post.gameTag} photo by ${post.authorName}",
                    onClick = { onImageClick(b64) }
                )
            }

            // Optional Short Clip Preview Card
            post.clipUrl?.takeIf { it.isNotBlank() }?.let { url ->
                CommunityClipPreviewCard(
                    clipUrl = url,
                    onOpenClip = onOpenClip
                )
            }

            HorizontalDivider(color = ext.subtleDivider)

            // Action Row: Like + Comments
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onLikeClick,
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLikedByMe) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("post_like_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isLikedByMe) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = stringResource(R.string.community_like_cd),
                            tint = if (isLikedByMe) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = post.likeCount.toString(),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isLikedByMe) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                Surface(
                    onClick = onCommentsClick,
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("post_comments_${post.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = stringResource(R.string.community_comment_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = post.commentCount.toString(),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
