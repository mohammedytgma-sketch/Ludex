package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.ui.theme.LudexThemeExtras
import com.startapp.sdk.ads.banner.Banner
import com.startapp.sdk.ads.banner.BannerListener

@Composable
fun StartIoBannerBar(
    isPro: Boolean,
    modifier: Modifier = Modifier
) {
    if (isPro) return

    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val ext = LudexThemeExtras.colors
    val bannerCd = stringResource(R.string.ads_banner_cd)
    var adLoaded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .semantics { contentDescription = bannerCd }
            .testTag("startio_banner_bar")
    ) {
        AnimatedVisibility(
            visible = adLoaded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            HorizontalDivider(color = ext.subtleDivider)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (adLoaded) 52.dp else 1.dp),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    val container = FrameLayout(ctx).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT
                        )
                    }
                    try {
                        val hostCtx = activity ?: ctx
                        val banner = Banner(
                            hostCtx,
                            object : BannerListener {
                                override fun onReceiveAd(bannerView: View) {
                                    adLoaded = true
                                }

                                override fun onFailedToReceiveAd(bannerView: View?) {
                                    adLoaded = false
                                }

                                override fun onImpression(bannerView: View?) = Unit
                                override fun onClick(bannerView: View?) = Unit
                            }
                        )
                        val lp = FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.WRAP_CONTENT,
                            Gravity.CENTER
                        )
                        container.addView(banner, lp)
                        banner.showBanner()
                    } catch (e: Exception) {
                        Log.w("StartIoBannerBar", "Unable to create Start.io banner", e)
                        adLoaded = false
                    }
                    container
                },
                onRelease = { container ->
                    try {
                        val child = container.getChildAt(0) as? Banner
                        child?.hideBanner()
                        container.removeAllViews()
                    } catch (_: Exception) {
                        // Safe cleanup on release
                    }
                }
            )
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
