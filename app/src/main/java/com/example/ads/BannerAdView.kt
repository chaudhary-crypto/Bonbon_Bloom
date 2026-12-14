package com.example.ads

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.payment.PlayBillingManager
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

@Composable
fun BannerAdView(
    modifier: Modifier = Modifier,
    adUnitId: String? = null
) {
    val context = LocalContext.current
    val isInEditMode = LocalInspectionMode.current
    val hasRemovedAds by PlayBillingManager.hasRemovedAds.collectAsState()
    val isTestAdsMode by AdManager.isTestAdsMode.collectAsState()
    val canRequestAds by ConsentManager.canRequestAdsState.collectAsState()
    val isSdkReady by ConsentManager.isMobileAdsSdkReady.collectAsState()

    // If player purchased Remove Ads, do not display or load banners
    if (hasRemovedAds) {
        Box(modifier = Modifier.size(0.dp))
        return
    }

    // In production mode, require UMP consent. In test ads mode, allow test ads directly!
    if (!isTestAdsMode && !canRequestAds) {
        Box(modifier = Modifier.size(0.dp))
        return
    }

    val effectiveAdUnit = adUnitId ?: AdManager.currentBannerAdUnitId

    if (isInEditMode) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(50.dp)
                .background(Color(0xFFEEEEEE), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text("Google AdMob Banner (Preview)", fontSize = 12.sp, color = Color.Gray)
        }
        return
    }

    // Ensure MobileAds SDK is initialized before constructing/loading the AdView
    LaunchedEffect(isTestAdsMode, canRequestAds) {
        ConsentManager.initializeMobileAds(context)
    }

    var isAdLoaded by remember(effectiveAdUnit) { mutableStateOf(false) }
    var adLoadFailed by remember(effectiveAdUnit) { mutableStateOf(false) }
    var retryCount by remember(effectiveAdUnit) { mutableIntStateOf(0) }
    var adViewRef by remember(effectiveAdUnit) { mutableStateOf<AdView?>(null) }

    DisposableEffect(effectiveAdUnit) {
        onDispose {
            try {
                adViewRef?.destroy()
                adViewRef = null
            } catch (_: Throwable) {}
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF212121).copy(alpha = 0.04f))
            .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (isSdkReady) {
            key(effectiveAdUnit) {
                AndroidView(
                    factory = { ctx ->
                        val container = android.widget.FrameLayout(ctx)
                        fun loadAdIntoContainer(unitId: String) {
                            try {
                                adViewRef?.destroy()
                                container.removeAllViews()
                                val adView = AdView(ctx).apply {
                                    setAdSize(AdSize.BANNER)
                                    this.adUnitId = unitId
                                    setOnPaidEventListener { adValue ->
                                        AdManager.logAdImpressionRevenue(ctx, adValue, "banner", unitId)
                                    }
                                    adListener = object : AdListener() {
                                        override fun onAdLoaded() {
                                            isAdLoaded = true
                                            adLoadFailed = false
                                            retryCount = 0
                                            Log.d("BannerAdView", "Banner ad loaded successfully ($unitId)")
                                        }

                                        override fun onAdFailedToLoad(error: LoadAdError) {
                                            Log.w("BannerAdView", "Banner ad failed [$unitId - ${error.code}]: ${error.message}")
                                            if ((AdManager.supportsTestAdsMode || isTestAdsMode) && unitId != AdManager.TEST_BANNER_AD_UNIT_ID) {
                                                Log.i("BannerAdView", "Switching to Google Test Banner...")
                                                container.post {
                                                    loadAdIntoContainer(AdManager.TEST_BANNER_AD_UNIT_ID)
                                                }
                                            } else if (retryCount < 3) {
                                                retryCount++
                                                val delayMs = 4_000L * retryCount
                                                container.postDelayed({
                                                    if (container.isAttachedToWindow) {
                                                        loadAdIntoContainer(unitId)
                                                    }
                                                }, delayMs)
                                            } else {
                                                isAdLoaded = false
                                                adLoadFailed = true
                                            }
                                        }
                                    }
                                }
                                adViewRef = adView
                                container.addView(adView)
                                adView.loadAd(AdRequest.Builder().build())
                            } catch (e: Throwable) {
                                Log.w("BannerAdView", "Error loading banner: ${e.message}")
                                adLoadFailed = true
                            }
                        }

                        loadAdIntoContainer(effectiveAdUnit)
                        container
                    },
                    update = { /* keyed by effectiveAdUnit */ },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Subtle placeholder shown while banner is requesting or if offline
        if (!isAdLoaded && !adLoadFailed) {
            Text(
                text = if (isTestAdsMode) "Loading Google Test Banner..." else "Sponsored • Google Ads",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray
            )
        } else if (adLoadFailed) {
            Text(
                text = "Bonbon Bloom • Ad Space",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Color.LightGray
            )
        }
    }
}
