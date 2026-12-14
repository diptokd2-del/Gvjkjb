package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface RewardedAdState {
    data object Idle : RewardedAdState
    data object Loading : RewardedAdState
    data object Ready : RewardedAdState
    data class Unavailable(val reason: String) : RewardedAdState
}

class AdMobManager {
    private var rewardedAd: RewardedAd? = null
    private var isInitialized = false
    private var activeAdUnitId: String = ""

    private val _adState = MutableStateFlow<RewardedAdState>(RewardedAdState.Idle)
    val adState: StateFlow<RewardedAdState> = _adState.asStateFlow()

    fun initialize(context: Context) {
        if (isInitialized) return
        isInitialized = true
        try {
            MobileAds.initialize(context.applicationContext) { status ->
                Log.d(TAG, "MobileAds initialized: ${status.adapterStatusMap.keys}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "MobileAds initialization failed", e)
        }
    }

    fun loadRewardedAd(context: Context, adUnitId: String) {
        if (adUnitId.isBlank()) return
        initialize(context)
        if (_adState.value is RewardedAdState.Loading && activeAdUnitId == adUnitId) return
        if (rewardedAd != null && activeAdUnitId == adUnitId) {
            _adState.value = RewardedAdState.Ready
            return
        }

        activeAdUnitId = adUnitId
        _adState.value = RewardedAdState.Loading

        val request = AdRequest.Builder().build()
        RewardedAd.load(
            context.applicationContext,
            adUnitId,
            request,
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    _adState.value = RewardedAdState.Ready
                    Log.d(TAG, "RewardedAd loaded for $adUnitId")
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    rewardedAd = null
                    _adState.value = RewardedAdState.Unavailable(
                        loadAdError.message.ifBlank { "Ad inventory unavailable right now." }
                    )
                    Log.w(TAG, "RewardedAd failed to load: ${loadAdError.message}")
                }
            }
        )
    }

    fun showRewardedAd(
        context: Context,
        adUnitId: String,
        onUserEarnedReward: () -> Unit,
        onAdNotReady: (String) -> Unit
    ) {
        val activity = context.findHostActivity()
        if (activity == null) {
            onAdNotReady("Unable to show ad without an active screen.")
            return
        }

        val currentAd = rewardedAd
        if (currentAd == null) {
            onAdNotReady("অ্যাড লোড হচ্ছে... অনুগ্রহ করে কিছুক্ষণ পর আবার চেষ্টা করুন।")
            loadRewardedAd(context, adUnitId)
            return
        }

        var rewardEarned = false
        currentAd.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                rewardedAd = null
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _adState.value = RewardedAdState.Unavailable(adError.message)
                onAdNotReady("Ad failed to display: ${adError.message}")
                loadRewardedAd(context, adUnitId)
            }

            override fun onAdDismissedFullScreenContent() {
                loadRewardedAd(context, adUnitId)
                if (!rewardEarned) {
                    Log.d(TAG, "Ad dismissed before reward threshold.")
                }
            }
        }

        currentAd.show(activity) {
            rewardEarned = true
            onUserEarnedReward()
        }
    }

    private tailrec fun Context?.findHostActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findHostActivity()
        else -> null
    }

    companion object {
        private const val TAG = "AdMobManager"
    }
}

@Composable
fun AdMobBannerCard(
    bannerAdUnitId: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val unitId by remember(bannerAdUnitId) {
        mutableStateOf(bannerAdUnitId.ifBlank { "ca-app-pub-3940256099942544/6300978111" })
    }

    val adView = remember(unitId) {
        AdView(context).apply {
            setAdSize(AdSize.BANNER)
            adUnitId = unitId
            loadAd(AdRequest.Builder().build())
        }
    }

    DisposableEffect(adView) {
        onDispose {
            adView.destroy()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        contentAlignment = Alignment.Center
    ) {
        AndroidView(
            factory = { adView }
        )
    }
}
