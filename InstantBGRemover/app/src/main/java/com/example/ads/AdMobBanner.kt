package com.example.ads

import android.content.Context
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds

object AdMobConfig {
    // Official Google AdMob test banner ID for debug builds to avoid invalid-traffic policy issues.
    private const val TEST_BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    private const val PRODUCTION_AD_UNIT_ID = "ca-app-pub-7340339641899605/9836511779"

    val activeBannerUnitId: String
        get() = if (BuildConfig.DEBUG) TEST_BANNER_AD_UNIT_ID else PRODUCTION_AD_UNIT_ID

    fun initializeSafely(context: Context) {
        runCatching {
            MobileAds.initialize(context.applicationContext) { status ->
                Log.d("AdMobConfig", "MobileAds initialized: ${status.adapterStatusMap.keys}")
            }
        }.onFailure { err ->
            Log.w("AdMobConfig", "MobileAds initialization skipped or failed", err)
        }
    }
}

@Composable
fun NonIntrusiveAdBanner(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var adLoaded by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .testTag("ad_banner_container"),
        contentAlignment = Alignment.Center,
    ) {
        val widthDp = maxWidth.value.toInt().coerceIn(320, 468)
        val adView = remember(widthDp) {
            runCatching {
                AdView(context).apply {
                    setAdSize(
                        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                            context,
                            widthDp,
                        ),
                    )
                    adUnitId = AdMobConfig.activeBannerUnitId
                    adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            adLoaded = true
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            adLoaded = false
                            Log.d("AdMobBanner", "Ad failed to load gracefully: ${error.message}")
                        }
                    }
                    loadAd(AdRequest.Builder().build())
                }
            }.getOrNull()
        }

        DisposableEffect(adView) {
            onDispose {
                runCatching { adView?.destroy() }
            }
        }

        AnimatedVisibility(visible = adLoaded && adView != null) {
            if (adView != null) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AndroidView(factory = { adView })
                }
            }
        }
    }
}
