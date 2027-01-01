package com.example.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

private const val TAG = "AppUpdateService"
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000
private const val MAX_REDIRECTS = 5
private const val BUFFER_SIZE_BYTES = 16 * 1024
private const val PROGRESS_INTERVAL_MS = 80L
private const val UPDATES_DIR_NAME = "updates"

sealed interface ApkInstallResult {
    data object Launched : ApkInstallResult
    data object PermissionSettingsOpened : ApkInstallResult
    data class Failed(val message: String) : ApkInstallResult
}

class AppUpdateService {

    suspend fun downloadApk(
        context: Context,
        apkUrl: String,
        versionCode: Int,
        onProgress: (progress: Float?, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val cleanUrl = apkUrl.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalArgumentException("Update download URL must use HTTPS.")
            )
        }

        val updatesDir = File(context.cacheDir, UPDATES_DIR_NAME)
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        // Remove stale APK files from previous update attempts
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".apk")) {
                file.delete()
            }
        }

        val targetFile = File(updatesDir, "ludex-update-$versionCode.apk")
        var connection: HttpURLConnection? = null

        try {
            connection = openFollowingRedirects(cleanUrl)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Download failed (HTTP $statusCode).")
                )
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: -1L
            var downloadedBytes = 0L
            var lastEmitTime = 0L

            onProgress(if (totalBytes > 0L) 0f else null, 0L, totalBytes)

            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_INTERVAL_MS || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                            lastEmitTime = now
                            val fraction = if (totalBytes > 0L) {
                                (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            onProgress(fraction, downloadedBytes, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloadedBytes <= 0L || !targetFile.exists() || targetFile.length() == 0L) {
                targetFile.delete()
                return@withContext Result.failure(
                    IllegalStateException("Downloaded APK file was empty.")
                )
            }

            onProgress(1f, downloadedBytes, if (totalBytes > 0L) totalBytes else downloadedBytes)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            if (targetFile.exists()) targetFile.delete()
            throw e
        } catch (e: Exception) {
            if (targetFile.exists()) targetFile.delete()
            Log.e(TAG, "APK download failed: ${e.message}", e)
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openFollowingRedirects(startUrl: String): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                throw IllegalArgumentException("Redirected download URL must use HTTPS.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "LudexUpdater/1.0 (Android)")
                setRequestProperty("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
            }
            val code = conn.responseCode
            if (code in setOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Server redirected without a target URL.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading update.")
    }

    fun installApk(context: Context, apkFile: File): ApkInstallResult {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkInstallResult.Failed("Update file not found. Please download again.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            return try {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                ApkInstallResult.PermissionSettingsOpened
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open install permission settings: ${e.message}", e)
                ApkInstallResult.Failed("Enable 'Install unknown apps' for Ludex in Settings, then try again.")
            }
        }

        return try {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            ApkInstallResult.Launched
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch APK installer: ${e.message}", e)
            ApkInstallResult.Failed(e.localizedMessage ?: "Could not open the Android installer.")
        }
    }
}
