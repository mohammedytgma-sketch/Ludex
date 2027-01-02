package com.example.data.ads

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.startapp.sdk.adsbase.Ad
import com.startapp.sdk.adsbase.StartAppAd
import com.startapp.sdk.adsbase.StartAppSDK
import com.startapp.sdk.adsbase.adlisteners.AdDisplayListener
import com.startapp.sdk.adsbase.adlisteners.AdEventListener
import java.util.concurrent.atomic.AtomicBoolean

enum class RewardedAdState {
    IDLE,
    LOADING,
    SHOWING
}

object StartIoAdManager {
    private const val TAG = "StartIoAdManager"
    const val APP_ID = "200406069"

    private val initialized = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initialize(activity: Activity) {
        if (!initialized.compareAndSet(false, true)) return
        try {
            StartAppAd.disableSplash()
            StartAppSDK.init(activity, APP_ID, true)
            Log.d(TAG, "Start.io SDK initialized (splash disabled).")
        } catch (e: Exception) {
            initialized.set(false)
            Log.e(TAG, "Failed to initialize Start.io SDK", e)
        }
    }

    fun loadAndShowRewardedVideo(
        activity: Activity,
        onStateChanged: (RewardedAdState) -> Unit,
        onRewardEarned: () -> Unit,
        onMessage: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            onStateChanged(RewardedAdState.IDLE)
            return
        }

        // Ensure SDK is initialized even if process was restored directly into a screen.
        initialize(activity)

        val rewardGranted = AtomicBoolean(false)
        val finished = AtomicBoolean(false)

        fun finishToIdle() {
            if (finished.compareAndSet(false, true)) {
                mainHandler.post { onStateChanged(RewardedAdState.IDLE) }
            }
        }

        mainHandler.post {
            onStateChanged(RewardedAdState.LOADING)
            try {
                val rewardedAd = StartAppAd(activity)
                rewardedAd.loadAd(
                    StartAppAd.AdMode.REWARDED_VIDEO,
                    object : AdEventListener {
                        override fun onReceiveAd(ad: Ad) {
                            if (activity.isFinishing || activity.isDestroyed) {
                                finishToIdle()
                                return
                            }
                            mainHandler.post {
                                onStateChanged(RewardedAdState.SHOWING)
                                try {
                                    rewardedAd.setVideoListener {
                                        if (rewardGranted.compareAndSet(false, true)) {
                                            mainHandler.post { onRewardEarned() }
                                        }
                                    }
                                    val shown = rewardedAd.showAd(object : AdDisplayListener {
                                        override fun adHidden(displayedAd: Ad) {
                                            if (!rewardGranted.get()) {
                                                mainHandler.post {
                                                    onMessage("Finish watching the ad to earn 1 free use.")
                                                }
                                            }
                                            finishToIdle()
                                        }

                                        override fun adDisplayed(displayedAd: Ad) {
                                            mainHandler.post { onStateChanged(RewardedAdState.SHOWING) }
                                        }

                                        override fun adClicked(displayedAd: Ad) = Unit

                                        override fun adNotDisplayed(displayedAd: Ad) {
                                            mainHandler.post {
                                                onMessage("Ad could not be displayed right now. Please try again.")
                                            }
                                            finishToIdle()
                                        }
                                    })
                                    if (!shown) {
                                        onMessage("Ad is not ready yet. Please try again in a moment.")
                                        finishToIdle()
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error showing rewarded video", e)
                                    onMessage("Unable to play ad right now. Please try again.")
                                    finishToIdle()
                                }
                            }
                        }

                        override fun onFailedToReceiveAd(ad: Ad?) {
                            val detail = ad?.errorMessage?.takeIf { it.isNotBlank() }
                            Log.w(TAG, "Rewarded video failed to load: ${detail ?: "unknown"}")
                            mainHandler.post {
                                onMessage(
                                    if (detail != null) {
                                        "No ad available right now ($detail)."
                                    } else {
                                        "No ad available right now. Please try again shortly."
                                    }
                                )
                            }
                            finishToIdle()
                        }
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Exception while loading rewarded video", e)
                onMessage("Could not load ad right now. Please try again.")
                finishToIdle()
            }
        }
    }
}
