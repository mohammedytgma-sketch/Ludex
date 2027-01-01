package com.example.data.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.net.URI
import kotlin.math.max
import kotlin.math.roundToInt

data class CompressedImageResult(
    val base64: String,
    val byteSize: Int,
    val width: Int,
    val height: Int
)

data class ClipPreviewInfo(
    val safeUrl: String,
    val platformLabel: String,
    val hostLabel: String,
    val youtubeVideoId: String? = null,
    val thumbnailUrl: String? = null,
    val isShort: Boolean = false
)

object CommunityMediaHelper {

    private val bitmapCache = LruCache<String, Bitmap>(24)

    fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxWidth: Int = COMMUNITY_IMAGE_MAX_WIDTH,
        maxHeight: Int = 1080,
        targetMaxBytes: Int = COMMUNITY_IMAGE_TARGET_BYTES
    ): Result<CompressedImageResult> = runCatching {
        val resolver = context.contentResolver

        // 1. Read bounds only to compute a memory-safe sample size
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        } ?: throw IllegalStateException("Could not open selected photo.")

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw IllegalArgumentException("Selected file is not a valid image.")
        }

        val sampleSize = computeInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            reqWidth = maxWidth * 2,
            reqHeight = maxHeight * 2
        )

        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(
                stream,
                null,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
            )
        } ?: throw IllegalStateException("Failed to decode selected photo.")

        var working: Bitmap = decoded
        try {
            // 2. Apply EXIF orientation if present
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val rotated = applyExifOrientation(working, orientation)
            if (rotated !== working) {
                working.recycle()
                working = rotated
            }

            // 3. Scale down to maxWidth (and cap height for extreme vertical screenshots)
            val scaled = scaleDownIfNeeded(working, maxWidth, maxHeight)
            if (scaled !== working) {
                working.recycle()
                working = scaled
            }

            // 4. Compress JPEG iteratively until lightweight (~70-100 KB)
            var bytes = compressJpegWithinBudget(working, targetMaxBytes)

            // Fallback: if an unusually detailed photo still exceeds budget, scale down once more
            if (bytes.size > targetMaxBytes + 25_000) {
                val smaller = scaleDownIfNeeded(working, 560, 840)
                if (smaller !== working) {
                    working.recycle()
                    working = smaller
                }
                bytes = compressJpegWithinBudget(working, targetMaxBytes, minQuality = 30)
            }

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (base64.length > COMMUNITY_IMAGE_BASE64_MAX_LENGTH) {
                throw IllegalArgumentException("Image is too large after compression. Please choose another photo.")
            }

            CompressedImageResult(
                base64 = base64,
                byteSize = bytes.size,
                width = working.width,
                height = working.height
            )
        } finally {
            if (!working.isRecycled) {
                working.recycle()
            }
        }
    }

    fun decodeBase64BitmapCached(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        val cacheKey = "${base64.length}:${base64.take(24)}:${base64.takeLast(24)}"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
        }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
            bitmapCache.put(cacheKey, bitmap)
            bitmap
        }.getOrNull()
    }

    fun estimateBase64Bytes(base64: String?): Int {
        if (base64.isNullOrBlank()) return 0
        val padding = when {
            base64.endsWith("==") -> 2
            base64.endsWith("=") -> 1
            else -> 0
        }
        return ((base64.length * 3L) / 4L - padding).coerceAtLeast(0L).toInt()
    }

    fun parseClipUrl(rawUrl: String?): ClipPreviewInfo? {
        val cleaned = rawUrl?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned.length > COMMUNITY_CLIP_URL_MAX_LENGTH) return null
        if (!cleaned.startsWith("https://", ignoreCase = true)) return null

        val uri = runCatching { URI(cleaned) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return null
        if (scheme != "https" || host.isBlank() || '.' !in host) return null

        val youtubeInfo = extractYouTubeVideoId(uri, host)
        if (youtubeInfo != null) {
            val (videoId, isShort) = youtubeInfo
            return ClipPreviewInfo(
                safeUrl = cleaned,
                platformLabel = if (isShort) "YouTube Shorts" else "YouTube",
                hostLabel = host,
                youtubeVideoId = videoId,
                thumbnailUrl = "https://img.youtube.com/vi/$videoId/hqdefault.jpg",
                isShort = isShort
            )
        }

        val platformLabel = when {
            host == "twitch.tv" || host.endsWith(".twitch.tv") -> "Twitch Clip"
            host == "streamable.com" || host.endsWith(".streamable.com") -> "Streamable"
            host == "medal.tv" || host.endsWith(".medal.tv") -> "Medal Clip"
            host == "kick.com" || host.endsWith(".kick.com") -> "Kick Clip"
            host == "tiktok.com" || host.endsWith(".tiktok.com") -> "TikTok"
            host == "x.com" || host == "twitter.com" -> "X Clip"
            host == "instagram.com" || host.endsWith(".instagram.com") -> "Instagram Reel"
            else -> "Video Clip"
        }

        return ClipPreviewInfo(
            safeUrl = cleaned,
            platformLabel = platformLabel,
            hostLabel = host,
            isShort = platformLabel in setOf("TikTok", "Instagram Reel")
        )
    }

    fun isValidOptionalClipUrl(rawUrl: String): Boolean {
        val cleaned = rawUrl.trim()
        if (cleaned.isEmpty()) return true
        return parseClipUrl(cleaned) != null
    }

    private fun extractYouTubeVideoId(uri: URI, normalizedHost: String): Pair<String, Boolean>? {
        val path = uri.path.orEmpty()
        val idRegex = Regex("^[a-zA-Z0-9_-]{6,15}$")

        if (normalizedHost == "youtu.be") {
            val id = path.trim('/').substringBefore('/')
            return if (idRegex.matches(id)) id to false else null
        }

        val isYouTube = normalizedHost == "youtube.com" ||
            normalizedHost == "m.youtube.com" ||
            normalizedHost == "youtube-nocookie.com"
        if (!isYouTube) return null

        val segments = path.trim('/').split('/').filter { it.isNotBlank() }
        if (segments.size >= 2) {
            when (segments[0].lowercase()) {
                "shorts" -> if (idRegex.matches(segments[1])) return segments[1] to true
                "embed", "live", "v" -> if (idRegex.matches(segments[1])) return segments[1] to false
            }
        }

        val query = uri.rawQuery.orEmpty()
        val vParam = query.split('&')
            .firstOrNull { it.startsWith("v=") }
            ?.substringAfter("v=")
            ?.substringBefore('&')
        if (vParam != null && idRegex.matches(vParam)) {
            return vParam to false
        }
        return null
    }

    private fun computeInSampleSize(
        srcWidth: Int,
        srcHeight: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            val halfHeight = srcHeight / 2
            val halfWidth = srcWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val widthRatio = maxWidth.toFloat() / bitmap.width.toFloat()
        val heightRatio = maxHeight.toFloat() / bitmap.height.toFloat()
        val scale = minOf(1f, widthRatio, heightRatio)
        if (scale >= 1f) return bitmap
        val targetW = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun compressJpegWithinBudget(
        bitmap: Bitmap,
        targetMaxBytes: Int,
        minQuality: Int = 34
    ): ByteArray {
        val stream = ByteArrayOutputStream()
        var quality = 82
        var result: ByteArray
        while (true) {
            stream.reset()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            result = stream.toByteArray()
            if (result.size <= targetMaxBytes || quality <= minQuality) {
                return result
            }
            quality = (quality - 8).coerceAtLeast(minQuality)
        }
    }
}
