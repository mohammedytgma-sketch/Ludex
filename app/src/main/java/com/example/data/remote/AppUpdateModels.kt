package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties
import java.io.File

@Keep
@IgnoreExtraProperties
data class AppUpdateInfo(
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val whatsNew: String = "",
    val directApkUrl: String = "",
    val forceUpdate: Boolean = false
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateUiState
    data class Downloading(
        val info: AppUpdateInfo,
        val progress: Float?,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateUiState
    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkFile: File
    ) : AppUpdateUiState
    data class Error(
        val info: AppUpdateInfo?,
        val message: String
    ) : AppUpdateUiState
}
