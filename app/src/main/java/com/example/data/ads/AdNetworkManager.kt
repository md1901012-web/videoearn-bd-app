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
 * Classifies AdMob Rewarded Ad unit configuration so debug builds never serve
 * production ads and release builds never fake ad units or silently fall back.
 */
enum class AdUnitMode(val key: String) {
    TEST_UNIT("TEST_UNIT"),
    PRODUCTION_UNIT("PRODUCTION_UNIT"),
    PENDING_SETUP("PENDING_SETUP")
}

object AdUnitPolicy {
    const val GOOGLE_TEST_PUBLISHER_ID = "3940256099942544"
    const val GOOGLE_TEST_REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"
    private val AD_UNIT_REGEX = Regex("^ca-app-pub-(\\d{16})/(\\d{10})$")

    data class Resolution(
        val mode: AdUnitMode,
        val effectiveUnitId: String,
        val isTestUnit: Boolean
    )

    fun classify(rawAdUnitId: String, isDebugBuild: Boolean): Resolution {
        if (isDebugBuild) {
            return Resolution(
                mode = AdUnitMode.TEST_UNIT,
                effectiveUnitId = GOOGLE_TEST_REWARDED_UNIT_ID,
                isTestUnit = true
            )
        }
        val clean = rawAdUnitId.trim()
        val match = AD_UNIT_REGEX.matchEntire(clean)
            ?: return Resolution(
                mode = AdUnitMode.PENDING_SETUP,
                effectiveUnitId = "",
                isTestUnit = false
            )
        val publisherId = match.groupValues[1]
        if (publisherId == GOOGLE_TEST_PUBLISHER_ID) {
            return Resolution(
                mode = AdUnitMode.TEST_UNIT,
                effectiveUnitId = clean,
                isTestUnit = true
            )
        }
        return Resolution(
            mode = AdUnitMode.PRODUCTION_UNIT,
            effectiveUnitId = clean,
            isTestUnit = false
        )
    }
}

/**
 * Integrates the real Google Mobile Ads SDK (RewardedAd) with Server-Side Verification (SSV)
 * metadata so live ad networks can verify every reward server-side.
 *
 * Strictly separates Test Ad Units (debug/preview) from Production Ad Units (release).
 * Fails closed to PENDING_SETUP in release when no valid live ad unit ID is configured.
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

    private val resolution = AdUnitPolicy.classify(
        rawAdUnitId = BuildConfig.ADMOB_REWARDED_AD_UNIT_ID,
        isDebugBuild = BuildConfig.DEBUG
    )
    val adUnitMode: AdUnitMode = resolution.mode
    val adUnitId: String = resolution.effectiveUnitId
    val isUsingTestAdUnit: Boolean = resolution.isTestUnit
    val isPendingSetup: Boolean = resolution.mode == AdUnitMode.PENDING_SETUP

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
        if (isPendingSetup || adUnitId.isBlank()) {
            _adState.value = AdState.Error("AdMob live ad unit is Pending Setup.")
            return
        }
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
        if (isPendingSetup || adUnitId.isBlank()) {
            _adState.value = AdState.Error("AdMob live ad unit is Pending Setup.")
            return
        }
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
        if (isPendingSetup || adUnitId.isBlank()) {
            onUnavailable("Pending Setup: Approved production AdMob unit is not configured.")
            return
        }
        val ad = rewardedAd
        if (ad == null) {
            onUnavailable("Ad is not ready yet. Loading now — please try again shortly.")
            loadRewardedAd(userId, nonce)
            return
        }
        val rewardGrantedOnce = AtomicBoolean(false)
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
        // Only grant points inside Google's official completion callback, at most once per impression.
        ad.show(activity) { rewardItem ->
            if (rewardGrantedOnce.compareAndSet(false, true)) {
                onEarnedReward(rewardItem.amount, rewardItem.type)
            }
        }
    }

    companion object {
        private const val TAG = "AdNetworkManager"
        const val GOOGLE_TEST_REWARDED_UNIT_ID = AdUnitPolicy.GOOGLE_TEST_REWARDED_UNIT_ID
    }
}
