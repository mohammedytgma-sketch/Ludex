package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Build
import androidx.compose.ui.draw.blur
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.remote.ResolvedTrailer
import com.example.data.remote.TrailerLookupService
import com.example.ui.theme.LudexThemeExtras

private fun openExternalYouTubeUrl(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" && uri.scheme != "http") return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        // No browser or YouTube app installed on this device.
    }
}

@Composable
fun OfficialTrailerCard(
    gameTitle: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LudexThemeExtras.colors
    val fallbackSearchUrl = remember(gameTitle) { TrailerLookupService.buildSearchUrl(gameTitle) }

    var resolvedTrailer by remember(gameTitle) {
        mutableStateOf(
            ResolvedTrailer(
                youtubeWatchUrl = fallbackSearchUrl,
                youtubeSearchUrl = fallbackSearchUrl
            )
        )
    }
    var isResolving by remember(gameTitle) { mutableStateOf(true) }
    var isPlayingNative by remember(gameTitle) { mutableStateOf(false) }
    var nativePlaybackFailed by remember(gameTitle) { mutableStateOf(false) }

    LaunchedEffect(gameTitle) {
        isResolving = true
        isPlayingNative = false
        nativePlaybackFailed = false
        resolvedTrailer = TrailerLookupService.resolveOfficialTrailer(gameTitle)
        isResolving = false
    }

    val directVideoUrl = resolvedTrailer.directVideoUrl.takeUnless { nativePlaybackFailed }
    val hasDirectStream = !directVideoUrl.isNullOrBlank()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("official_trailer_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SmartDisplay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.detail_trailer_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isPlayingNative && hasDirectStream) {
                    IconButton(
                        onClick = { isPlayingNative = false },
                        modifier = Modifier.testTag("trailer_close_player_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.detail_trailer_close_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    PillTag(
                        text = when {
                            isResolving -> "CHECKING"
                            hasDirectStream -> "HD STREAM"
                            else -> "YOUTUBE"
                        },
                        containerColor = if (hasDirectStream) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (hasDirectStream) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // 16:9 Native Video Player OR Sleek Clickable Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0B0D10)),
                contentAlignment = Alignment.Center
            ) {
                if (isPlayingNative && directVideoUrl != null) {
                    NativeTrailerVideoPlayer(
                        videoUrl = directVideoUrl,
                        onError = {
                            nativePlaybackFailed = true
                            isPlayingNative = false
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Sleek high-res screenshot/cover trailer preview card
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                enabled = !isResolving,
                                onClick = {
                                    if (hasDirectStream) {
                                        isPlayingNative = true
                                    } else {
                                        openExternalYouTubeUrl(context, resolvedTrailer.youtubeWatchUrl)
                                    }
                                }
                            )
                            .testTag("trailer_preview_card"),
                        contentAlignment = Alignment.Center
                    ) {
                        TrailerPreviewImage(
                            gameTitle = gameTitle,
                            previewImageUrl = resolvedTrailer.previewImageUrl,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color(0xFF0B0D10).copy(alpha = 0.20f),
                                            Color(0xFF0B0D10).copy(alpha = 0.45f),
                                            Color(0xFF0B0D10).copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )

                        // Glowing Play Trigger Button
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(horizontal = 20.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = CircleShape,
                                        ambientColor = MaterialTheme.colorScheme.primary,
                                        spotColor = MaterialTheme.colorScheme.primary
                                    )
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(
                                        width = 2.dp,
                                        color = Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isResolving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(R.string.detail_trailer_play_cd),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            if (!isResolving) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xFF0B0D10).copy(alpha = 0.78f),
                                    border = BorderStroke(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (hasDirectStream) {
                                                stringResource(R.string.detail_trailer_play_in_app)
                                            } else {
                                                stringResource(R.string.detail_trailer_watch_official_yt)
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFFF2F4F7),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!hasDirectStream) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Subtle bottom trailer title caption
                        val caption = resolvedTrailer.trailerName
                            ?.takeIf { it.isNotBlank() }
                            ?: "$gameTitle — Official Trailer"
                        Text(
                            text = caption,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFE4E7EC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // Small optional backup link underneath when streaming directly in-app
            if (hasDirectStream) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { openExternalYouTubeUrl(context, resolvedTrailer.youtubeWatchUrl) }
                            .padding(horizontal = 12.dp)
                            .testTag("open_trailer_youtube_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.detail_trailer_watch_backup),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrailerPreviewImage(
    gameTitle: String,
    previewImageUrl: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (!previewImageUrl.isNullOrBlank()) {
        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.blur(18.dp)
        } else {
            Modifier
        }
        Box(
            modifier = modifier.background(Color(0xFF0C0F14))
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(previewImageUrl)
                    .size(96, 96)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF080A0E).copy(alpha = 0.50f))
            )
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(previewImageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "$gameTitle official trailer preview",
                contentScale = ContentScale.Fit,
                alignment = Alignment.Center,
                loading = {
                    GameCoverArtwork(
                        title = gameTitle,
                        cornerRadius = 14.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                },
                error = {
                    GameCoverArtwork(
                        title = gameTitle,
                        cornerRadius = 14.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        GameCoverArtwork(
            title = gameTitle,
            cornerRadius = 14.dp,
            modifier = modifier
        )
    }
}

@Composable
private fun NativeTrailerVideoPlayer(
    videoUrl: String,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isBuffering by remember(videoUrl) { mutableStateOf(true) }
    var videoViewRef by remember(videoUrl) { mutableStateOf<VideoView?>(null) }

    Box(modifier = modifier.background(Color(0xFF0B0D10))) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val controller = MediaController(ctx)
                    controller.setAnchorView(this)
                    setMediaController(controller)
                    setOnPreparedListener { mediaPlayer ->
                        isBuffering = false
                        mediaPlayer.isLooping = false
                        start()
                    }
                    setOnInfoListener { _, what, _ ->
                        when (what) {
                            android.media.MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                            android.media.MediaPlayer.MEDIA_INFO_BUFFERING_END,
                            android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                        }
                        false
                    }
                    setOnErrorListener { _, _, _ ->
                        isBuffering = false
                        onError()
                        true
                    }
                    setVideoURI(Uri.parse(videoUrl))
                    videoViewRef = this
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("native_trailer_video_view")
        )

        if (isBuffering) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0B0D10).copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.detail_trailer_buffering),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF2F4F7)
                    )
                }
            }
        }
    }

    DisposableEffect(context, videoUrl) {
        onDispose {
            videoViewRef?.stopPlayback()
            videoViewRef = null
        }
    }
}
