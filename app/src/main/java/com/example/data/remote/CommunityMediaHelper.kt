package com.example.data.remote

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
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

    private const val MAX_SOURCE_IMAGE_BYTES = 25 * 1024 * 1024 // 25 MB safety cap
    private const val TEMP_PREFIX = "ludex_upload_"
    private const val TEMP_SUFFIX = ".img"

    private val bitmapCache = LruCache<String, Bitmap>(24)

    fun compressImageToBase64(
        context: Context,
        uri: Uri,
        maxWidth: Int = COMMUNITY_IMAGE_MAX_WIDTH,
        maxHeight: Int = 1080,
        targetMaxBytes: Int = COMMUNITY_IMAGE_TARGET_BYTES
    ): Result<CompressedImageResult> = runCatching {
        val resolver = context.contentResolver
        var tempFile: File? = null
        var working: Bitmap? = null

        try {
            // 1. Copy fragile content:// stream ONCE into a local temp file so repeated reads,
            //    EXIF parsing, cloud-backed providers, and HEIC decoders never exhaust the stream.
            tempFile = try {
                copyUriToTempFile(context, resolver, uri)
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (_: Exception) {
                null
            }

            // 2. Decode with resilient multi-engine fallback:
            //    - ImageDecoder (API 28+): natively handles HEIC, HEIF, AVIF, WebP, PNG, JPEG, GIF
            //      and applies EXIF orientation automatically.
            //    - BitmapFactory: broad fallback for pre-28 or edge-case files.
            //    - Direct ContentResolver ImageDecoder / JPEG-transcoded stream fallback.
            working = decodeBitmapResilient(
                resolver = resolver,
                uri = uri,
                tempFile = tempFile,
                maxWidth = maxWidth,
                maxHeight = maxHeight
            ) ?: throw IllegalStateException(
                "Could not open selected photo. Try choosing a JPEG, PNG, or WebP image."
            )

            // 3. Ensure target bounds (in case decoder returned larger dimensions)
            val scaled = scaleDownIfNeeded(working, maxWidth, maxHeight)
            if (scaled !== working) {
                working.recycle()
                working = scaled
            }

            // 4. Flatten any transparency onto Ludex dark surface before JPEG encoding
            val flattened = flattenForJpeg(working)
            if (flattened !== working) {
                working.recycle()
                working = flattened
            }

            // 5. Compress JPEG iteratively until lightweight (~70-100 KB)
            var bytes = compressJpegWithinBudget(working, targetMaxBytes)

            // Fallback: if an unusually detailed photo still exceeds budget, scale down once more
            if (bytes.size > targetMaxBytes + 25_000) {
                val smaller = scaleDownIfNeeded(working, 560, 840)
                if (smaller !== working) {
                    working.recycle()
                    working = smaller
                }
                bytes = compressJpegWithinBudget(working, targetMaxBytes, minQuality = 28)
            }

            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (base64.length > COMMUNITY_IMAGE_BASE64_MAX_LENGTH) {
                throw IllegalArgumentException(
                    "Image is too large after compression. Please choose another photo."
                )
            }

            CompressedImageResult(
                base64 = base64,
                byteSize = bytes.size,
                width = working.width,
                height = working.height
            )
        } finally {
            if (working != null && !working.isRecycled) {
                working.recycle()
            }
            tempFile?.let { file ->
                runCatching { file.delete() }
            }
        }
    }

    private fun copyUriToTempFile(
        context: Context,
        resolver: ContentResolver,
        uri: Uri
    ): File? {
        val stream = openBestInputStream(resolver, uri) ?: return null
        val target = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, context.cacheDir)
        return try {
            var totalRead = 0L
            stream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (read == 0) continue
                        totalRead += read
                        if (totalRead > MAX_SOURCE_IMAGE_BYTES) {
                            throw IllegalArgumentException("Selected photo is too large (over 25 MB).")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            if (totalRead <= 0L) {
                target.delete()
                null
            } else {
                target
            }
        } catch (e: Exception) {
            runCatching { target.delete() }
            throw e
        }
    }

    private fun openBestInputStream(
        resolver: ContentResolver,
        uri: Uri,
        preferredMime: String = "image/*"
    ): InputStream? {
        // Strategy 1: Standard openInputStream (works for most Photo Picker & MediaStore URIs)
        runCatching { resolver.openInputStream(uri) }.getOrNull()?.let { return it }

        // Strategy 2: AssetFileDescriptor (handles some OEM galleries & provider pipes)
        runCatching { resolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }
            .getOrNull()?.let { return it }

        // Strategy 3: TypedAssetFileDescriptor (handles virtual/cloud providers that require MIME hint)
        runCatching { resolver.openTypedAssetFileDescriptor(uri, preferredMime, null)?.createInputStream() }
            .getOrNull()?.let { return it }

        // Strategy 4: ParcelFileDescriptor
        runCatching {
            val pfd = resolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }.getOrNull()?.let { return it }

        // Strategy 5: Direct file:// fallback
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists() && file.canRead()) {
                    return runCatching { file.inputStream() }.getOrNull()
                }
            }
        }

        return null
    }

    private fun decodeBitmapResilient(
        resolver: ContentResolver,
        uri: Uri,
        tempFile: File?,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        // Engine 1: ImageDecoder from cached temp file (API 28+ — supports HEIC, HEIF, AVIF, WebP, auto-EXIF)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && tempFile != null && tempFile.exists()) {
            decodeWithImageDecoder(
                source = ImageDecoder.createSource(tempFile),
                maxWidth = maxWidth * 2,
                maxHeight = maxHeight * 2
            )?.let { return it }
        }

        // Engine 2: BitmapFactory from cached temp file with sample sizing + EXIF rotation
        if (tempFile != null && tempFile.exists()) {
            decodeFileWithBitmapFactory(tempFile, maxWidth, maxHeight)?.let { return it }
        }

        // Engine 3: ImageDecoder directly from ContentResolver URI (API 28+ — handles special virtual URIs)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                decodeWithImageDecoder(
                    source = ImageDecoder.createSource(resolver, uri),
                    maxWidth = maxWidth * 2,
                    maxHeight = maxHeight * 2
                )
            }.getOrNull()?.let { return it }
        }

        // Engine 4: Request JPEG-transcoded typed stream from provider (helpful for cloud HEIC)
        runCatching {
            openBestInputStream(resolver, uri, preferredMime = "image/jpeg")?.use { stream ->
                val bytes = readBytesCapped(stream, MAX_SOURCE_IMAGE_BYTES)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                val sampleSize = computeInSampleSize(
                    srcWidth = bounds.outWidth,
                    srcHeight = bounds.outHeight,
                    reqWidth = maxWidth * 2,
                    reqHeight = maxHeight * 2
                )
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                )
            }
        }.getOrNull()?.let { return it }

        return null
    }

    private fun decodeWithImageDecoder(
        source: ImageDecoder.Source,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        return runCatching {
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = true
                val srcW = info.size.width
                val srcH = info.size.height
                if (srcW > 0 && srcH > 0) {
                    val ratio = minOf(
                        1f,
                        maxWidth.toFloat() / srcW.toFloat(),
                        maxHeight.toFloat() / srcH.toFloat()
                    )
                    if (ratio < 1f) {
                        decoder.setTargetSize(
                            (srcW * ratio).roundToInt().coerceAtLeast(1),
                            (srcH * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }
        }.getOrNull()
    }

    private fun decodeFileWithBitmapFactory(
        file: File,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sampleSize = computeInSampleSize(
            srcWidth = bounds.outWidth,
            srcHeight = bounds.outHeight,
            reqWidth = maxWidth * 2,
            reqHeight = maxHeight * 2
        )

        val decoded = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        ) ?: return null

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifOrientation(decoded, orientation)
        if (rotated !== decoded) {
            decoded.recycle()
        }
        return rotated
    }

    private fun readBytesCapped(stream: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Selected photo is too large (over 25 MB).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun flattenForJpeg(bitmap: Bitmap): Bitmap {
        if (!bitmap.hasAlpha()) return bitmap
        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(18, 22, 28))
        canvas.drawBitmap(bitmap, 0f, 0f, null)
        return out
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
