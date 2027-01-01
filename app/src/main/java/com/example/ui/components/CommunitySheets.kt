package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.example.R
import com.example.data.remote.COMMUNITY_CLIP_URL_MAX_LENGTH
import com.example.data.remote.COMMUNITY_COMMENT_MAX_LENGTH
import com.example.data.remote.COMMUNITY_POST_MAX_LENGTH
import com.example.data.remote.CommunityComment
import com.example.data.remote.CommunityMediaHelper
import com.example.data.remote.CommunityPost
import com.example.data.remote.CommunityPostType
import com.example.data.remote.CommunityQuickGameTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.theme.DarkOnPrimary
import com.example.ui.theme.DarkPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LudexThemeExtras
import com.example.ui.theme.ProGoldEnd
import com.example.ui.theme.ProGoldGlow
import com.example.ui.theme.ProGoldStart
import com.example.ui.theme.ProGoldText
import com.google.firebase.Timestamp

@Composable
fun ProGoldBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = ProGoldGlow,
                spotColor = ProGoldGlow
            )
            .background(
                brush = Brush.horizontalGradient(listOf(ProGoldStart, ProGoldEnd)),
                shape = RoundedCornerShape(999.dp)
            )
            .border(
                width = 0.75.dp,
                color = ProGoldStart,
                shape = RoundedCornerShape(999.dp)
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WorkspacePremium,
                contentDescription = null,
                tint = ProGoldText,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = stringResource(R.string.pro_badge_label),
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.5.sp,
                color = ProGoldText
            )
        }
    }
}

@Composable
fun CommunityAvatar(
    name: String,
    photoUrl: String?,
    isPro: Boolean,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val initials = remember(name) {
        name.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "P" }
    }
    val borderColor = if (isPro) ProGoldGlow else LudexThemeExtras.colors.hairlineBorder
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(if (isPro) 1.5.dp else 1.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            var state by remember(photoUrl) {
                mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
            }
            val request = remember(context, photoUrl) {
                ImageRequest.Builder(context)
                    .data(photoUrl)
                    .size(120, 120)
                    .crossfade(true)
                    .build()
            }
            if (state !is AsyncImagePainter.State.Success) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            AsyncImage(
                model = request,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                onState = { state = it },
                modifier = Modifier.size(size)
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
fun StarRatingDisplay(
    rating: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        for (i in 1..5) {
            Icon(
                imageVector = if (i <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = null,
                tint = if (i <= rating) ProGoldEnd else LudexThemeExtras.colors.mutedText,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

fun formatCommunityTimestamp(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val diffSec = ((System.currentTimeMillis() - timestamp.toDate().time) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "Just now"
        diffSec < 3600L -> "${diffSec / 60L}m ago"
        diffSec < 86_400L -> "${diffSec / 3600L}h ago"
        diffSec < 604_800L -> "${diffSec / 86_400L}d ago"
        else -> {
            val fmt = java.text.SimpleDateFormat("MMM d", java.util.Locale.US)
            fmt.format(timestamp.toDate())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostSheet(
    editingPost: CommunityPost? = null,
    isPublishing: Boolean,
    errorMessage: String?,
    onPublish: (
        gameTag: String,
        postType: CommunityPostType,
        rating: Int?,
        text: String,
        imageBase64: String?,
        clipUrl: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = editingPost != null

    var selectedType by remember(editingPost?.id) {
        mutableStateOf(
            editingPost?.let { CommunityPostType.fromKey(it.postType) } ?: CommunityPostType.REVIEW
        )
    }
    var gameTag by remember(editingPost?.id) { mutableStateOf(editingPost?.gameTag.orEmpty()) }
    var selectedRating by remember(editingPost?.id) { mutableStateOf(editingPost?.rating) }
    var postText by remember(editingPost?.id) { mutableStateOf(editingPost?.text.orEmpty()) }
    var attachedImageBase64 by remember(editingPost?.id) { mutableStateOf(editingPost?.imageBase64) }
    var attachedImageKb by remember(editingPost?.id) {
        mutableStateOf(
            editingPost?.imageBase64?.let {
                (CommunityMediaHelper.estimateBase64Bytes(it) / 1024).coerceAtLeast(1)
            }
        )
    }
    var isCompressingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var clipUrlText by remember(editingPost?.id) { mutableStateOf(editingPost?.clipUrl.orEmpty()) }

    val genericPhotoError = stringResource(R.string.community_photo_error_generic)
    val handlePickedPhoto: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            photoError = null
            isCompressingPhoto = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    CommunityMediaHelper.compressImageToBase64(context, uri)
                }
                isCompressingPhoto = false
                result.onSuccess { compressed ->
                    attachedImageBase64 = compressed.base64
                    attachedImageKb = (compressed.byteSize / 1024).coerceAtLeast(1)
                }.onFailure { err ->
                    photoError = err.localizedMessage?.takeIf { it.isNotBlank() } ?: genericPhotoError
                }
            }
        }
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handlePickedPhoto
    )
    val fallbackGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedPhoto
    )

    val trimmedClip = clipUrlText.trim()
    val clipValid = CommunityMediaHelper.isValidOptionalClipUrl(trimmedClip)
    val parsedClipPreview = remember(trimmedClip) {
        if (trimmedClip.isNotEmpty()) CommunityMediaHelper.parseClipUrl(trimmedClip) else null
    }
    val previewBitmap = rememberCommunityBitmap(attachedImageBase64)

    val canPublish = !isPublishing &&
        !isCompressingPhoto &&
        gameTag.trim().isNotEmpty() &&
        postText.trim().isNotEmpty() &&
        clipValid

    ModalBottomSheet(
        onDismissRequest = { if (!isPublishing && !isCompressingPhoto) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        if (isEditing) R.string.community_edit_sheet_title
                        else R.string.community_create_sheet_title
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    enabled = !isPublishing && !isCompressingPhoto,
                    modifier = Modifier.testTag("create_post_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.community_cancel)
                    )
                }
            }

            // Post Type chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CommunityPostType.entries) { type ->
                    val selected = type == selectedType
                    Surface(
                        onClick = { selectedType = type },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) DarkPrimary else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (selected) null else BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("create_post_type_${type.key.lowercase()}")
                    ) {
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) DarkOnPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Game Tag input + quick tags
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = gameTag,
                    onValueChange = { if (it.length <= 80) gameTag = it },
                    label = { Text(stringResource(R.string.community_game_tag_label)) },
                    placeholder = { Text(stringResource(R.string.community_game_tag_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ext.hairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_post_game_tag_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CommunityQuickGameTags) { tag ->
                        val active = gameTag.equals(tag, ignoreCase = true)
                        Surface(
                            onClick = { gameTag = tag },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else ext.hairlineBorder
                            ),
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Optional 1-5 star rating
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.community_rating_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (selectedRating != null) {
                        TextButton(
                            onClick = { selectedRating = null },
                            modifier = Modifier.testTag("create_post_clear_rating")
                        ) {
                            Text(stringResource(R.string.community_rating_clear))
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (star in 1..5) {
                        val active = selectedRating != null && star <= selectedRating!!
                        IconButton(
                            onClick = {
                                selectedRating = if (selectedRating == star) null else star
                            },
                            modifier = Modifier.testTag("create_post_star_$star")
                        ) {
                            Icon(
                                imageVector = if (active) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star star rating",
                                tint = if (active) ProGoldEnd else ext.mutedText,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }

            // Text-only body (max 400 chars)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = postText,
                    onValueChange = { if (it.length <= COMMUNITY_POST_MAX_LENGTH) postText = it },
                    label = { Text(stringResource(R.string.community_post_text_label)) },
                    placeholder = { Text(stringResource(R.string.community_post_text_placeholder)) },
                    minLines = 4,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ext.hairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_post_body_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "${postText.length} / $COMMUNITY_POST_MAX_LENGTH",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (postText.length >= COMMUNITY_POST_MAX_LENGTH - 20) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            ext.mutedText
                        }
                    )
                }
            }

            // Photo attachment (Android Photo Picker -> compressed JPEG Base64)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoError = null
                            try {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } catch (_: Exception) {
                                runCatching { fallbackGetContentLauncher.launch("image/*") }
                                    .onFailure { photoError = genericPhotoError }
                            }
                        },
                        enabled = !isPublishing && !isCompressingPhoto,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ext.hairlineBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("create_post_add_photo_button")
                    ) {
                        if (isCompressingPhoto) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.community_compressing_photo),
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (attachedImageBase64 != null) R.string.community_change_photo_cta
                                    else R.string.community_add_photo_cta
                                ),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    if (attachedImageBase64 != null && attachedImageKb != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.community_photo_compressed_badge,
                                    attachedImageKb ?: 0
                                ),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                if (!photoError.isNullOrBlank()) {
                    Text(
                        text = photoError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (attachedImageBase64 != null && previewBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, ext.hairlineBorder, RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    ) {
                        Image(
                            bitmap = remember(previewBitmap) { previewBitmap.asImageBitmap() },
                            contentDescription = stringResource(R.string.community_photo_attached_cd),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                        )
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.68f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    attachedImageBase64 = null
                                    attachedImageKb = null
                                },
                                modifier = Modifier.testTag("create_post_remove_photo_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.community_remove_photo_cd),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Optional Short Clip Link (YouTube Shorts, YouTube, Twitch, Streamable, etc.)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = clipUrlText,
                    onValueChange = { if (it.length <= COMMUNITY_CLIP_URL_MAX_LENGTH) clipUrlText = it },
                    label = { Text(stringResource(R.string.community_clip_url_label)) },
                    placeholder = { Text(stringResource(R.string.community_clip_url_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = if (clipUrlText.isNotEmpty()) {
                        {
                            IconButton(
                                onClick = { clipUrlText = "" },
                                modifier = Modifier.testTag("create_post_clear_clip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.community_clip_clear_cd),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    isError = !clipValid,
                    supportingText = if (!clipValid) {
                        { Text(stringResource(R.string.community_clip_url_invalid)) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ext.hairlineBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_post_clip_url_input")
                )
                if (parsedClipPreview != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${parsedClipPreview.platformLabel} preview ready",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    onPublish(
                        gameTag.trim(),
                        selectedType,
                        selectedRating,
                        postText.trim(),
                        attachedImageBase64?.takeIf { it.isNotBlank() },
                        trimmedClip.takeIf { it.isNotEmpty() && clipValid }
                    )
                },
                enabled = canPublish,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DarkPrimary,
                    contentColor = DarkOnPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_post_publish_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = DarkOnPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isEditing) R.string.community_saving_changes
                            else R.string.community_publishing
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = stringResource(
                            if (isEditing) R.string.community_save_changes_cta
                            else R.string.community_publish_cta
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    post: CommunityPost,
    comments: List<CommunityComment>,
    isLoading: Boolean,
    isSending: Boolean,
    currentUserId: String,
    isAdmin: Boolean,
    onSendComment: (String) -> Unit,
    onRequestDeleteComment: (CommunityComment) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var commentDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${stringResource(R.string.community_comments_title)} (${comments.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("comments_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.community_cancel)
                    )
                }
            }

            // Parent post snippet
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (post.authorIsPro) ProGoldBadge()
                        Text(
                            text = "• ${post.gameTag}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = post.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = ext.subtleDivider, modifier = Modifier.padding(top = 6.dp))

            // Comments list
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 340.dp)
            ) {
                when {
                    isLoading && comments.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    }

                    comments.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.community_comments_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(comments, key = { it.id }) { comment ->
                                CommentItemRow(
                                    comment = comment,
                                    canDelete = isAdmin || (currentUserId.isNotBlank() && comment.authorId == currentUserId),
                                    onDeleteClick = { onRequestDeleteComment(comment) }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = ext.subtleDivider)

            // Comment input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commentDraft,
                    onValueChange = { if (it.length <= COMMUNITY_COMMENT_MAX_LENGTH) commentDraft = it },
                    placeholder = { Text(stringResource(R.string.community_comment_placeholder)) },
                    maxLines = 3,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = ext.hairlineBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input")
                )
                IconButton(
                    onClick = {
                        val text = commentDraft.trim()
                        if (text.isNotEmpty()) {
                            onSendComment(text)
                            commentDraft = ""
                        }
                    },
                    enabled = !isSending && commentDraft.trim().isNotEmpty(),
                    modifier = Modifier.testTag("comment_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.community_comment_send_cd),
                            tint = if (commentDraft.trim().isNotEmpty()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                ext.mutedText
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentItemRow(
    comment: CommunityComment,
    canDelete: Boolean,
    onDeleteClick: () -> Unit
) {
    val ext = LudexThemeExtras.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("comment_item_${comment.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        CommunityAvatar(
            name = comment.authorName,
            photoUrl = comment.authorPhotoUrl,
            isPro = comment.authorIsPro,
            size = 34.dp
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = comment.authorName,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (comment.authorIsPro) {
                    ProGoldBadge()
                }
                Text(
                    text = formatCommunityTimestamp(comment.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.mutedText
                )
            }
            Text(
                text = comment.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (canDelete) {
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.testTag("comment_delete_${comment.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.community_delete_cd),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
