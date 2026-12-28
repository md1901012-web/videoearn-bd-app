package com.example.data.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.AdState
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.ads.rewarded.ServerSideVerificationOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Integrates the real Google Mobile Ads SDK (RewardedAd) with Server-Side Verification (SSV)
 * metadata so live ad networks can verify every reward server-side.
 *
 * Defaults to Google's official public test ad unit ID when no production ID is configured.
 */
class AdNetworkManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _adState = MutableStateFlow<AdState>(AdState.Idle)
    val adState: StateFlow<AdState> = _adState.asStateFlow()

    private var rewardedAd: RewardedAd? = null
    private val initializing = AtomicBoolean(false)
    @Volatile
    private var sdkReady = false
    @Volatile
    private var pendingLoadRequest: Pair<String, String>? = null

    val adUnitId: String = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID
    val isUsingTestAdUnit: Boolean = adUnitId == GOOGLE_TEST_REWARDED_UNIT_ID

    fun initialize() {
        if (sdkReady || !initializing.compareAndSet(false, true)) return
        scope.launch {
            try {
                MobileAds.initialize(context.applicationContext) {
                    sdkReady = true
                    Log.d(TAG, "Google Mobile Ads SDK initialized (testUnit=$isUsingTestAdUnit)")
                    val pending = pendingLoadRequest
                    pendingLoadRequest = null
                    if (pending != null) {
                        scope.launch(Dispatchers.Main) {
                            performLoadRewardedAd(pending.first, pending.second)
                        }
                    }
                }
            } catch (e: Exception) {
                initializing.set(false)
                Log.w(TAG, "MobileAds initialization deferred: ${e.message}")
            }
        }
    }

    fun loadRewardedAd(userId: String, nonce: String) {
        if (_adState.value is AdState.Loading || rewardedAd != null) return
        if (!sdkReady) {
            pendingLoadRequest = userId to nonce
            initialize()
            return
        }
        scope.launch(Dispatchers.Main) {
            performLoadRewardedAd(userId, nonce)
        }
    }

    private fun performLoadRewardedAd(userId: String, nonce: String) {
        if (_adState.value is AdState.Loading || rewardedAd != null) return
        _adState.value = AdState.Loading
        val request = AdRequest.Builder().build()
        try {
            RewardedAd.load(
                context,
                adUnitId,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        val ssvOptions = ServerSideVerificationOptions.Builder()
                            .setUserId(userId)
                            .setCustomData(nonce)
                            .build()
                        ad.setServerSideVerificationOptions(ssvOptions)
                        rewardedAd = ad
                        _adState.value = AdState.Ready
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        rewardedAd = null
                        Log.w(TAG, "Rewarded ad failed to load: ${loadAdError.message}")
                        _adState.value = AdState.Error(loadAdError.message)
                    }
                }
            )
        } catch (e: Throwable) {
            rewardedAd = null
            Log.w(TAG, "RewardedAd.load unavailable: ${e.message}")
            _adState.value = AdState.Error(e.localizedMessage ?: "Ad SDK unavailable")
        }
    }

    fun showRewardedAd(
        activity: Activity,
        userId: String,
        nonce: String,
        onEarnedReward: (amount: Int, type: String) -> Unit,
        onDismissed: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            onUnavailable("Ad is not ready yet. Loading now — please try again shortly.")
            loadRewardedAd(userId, nonce)
            return
        }
        val ssvOptions = ServerSideVerificationOptions.Builder()
            .setUserId(userId)
            .setCustomData(nonce)
            .build()
        ad.setServerSideVerificationOptions(ssvOptions)
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _adState.value = AdState.Showing
            }

            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _adState.value = AdState.Idle
                onDismissed()
                loadRewardedAd(userId, nonce)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _adState.value = AdState.Error(adError.message)
                onUnavailable(adError.message)
            }
        }
        ad.show(activity) { rewardItem ->
            onEarnedReward(rewardItem.amount, rewardItem.type)
        }
    }

    companion object {
        private const val TAG = "AdNetworkManager"
        const val GOOGLE_TEST_REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    }
}
