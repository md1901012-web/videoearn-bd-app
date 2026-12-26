package com.example.data.remote

import com.example.BuildConfig
import com.example.data.model.BackendSyncMode
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class VerifyRewardPayload(
    val userId: String,
    val deviceId: String,
    val source: String,
    val referenceId: String,
    val watchDurationSec: Int,
    val videoId: Long? = null
)

@JsonClass(generateAdapter = true)
data class VerifyRewardResponse(
    val verified: Boolean,
    val coinsGranted: Long = 0L,
    val fraudScore: Int = 0,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class PayoutRequestPayload(
    val userId: String,
    val method: String,
    val accountNumber: String,
    val coinsRequested: Long,
    val bdtAmount: Double,
    val referenceId: String
)

@JsonClass(generateAdapter = true)
data class PayoutResponse(
    val accepted: Boolean,
    val status: String,
    val providerReference: String? = null,
    val message: String = ""
)

interface RewardBackendApi {
    @POST("v1/rewards/verify")
    suspend fun verifyReward(@Body payload: VerifyRewardPayload): VerifyRewardResponse

    @POST("v1/payouts/request")
    suspend fun submitPayoutRequest(@Body payload: PayoutRequestPayload): PayoutResponse
}

/**
 * Ready-to-wire HTTP client for server-side reward verification and payout dispatch.
 * Never fabricates server approvals or real money transfers when REWARD_BACKEND_BASE_URL is empty.
 */
class RewardBackendClient {
    val baseUrl: String = BuildConfig.REWARD_BACKEND_BASE_URL.trim()
    val syncMode: BackendSyncMode =
        if (baseUrl.startsWith("https://")) BackendSyncMode.BACKEND_CONFIGURED
        else BackendSyncMode.LOCAL_PREVIEW_ONLY

    val api: RewardBackendApi? by lazy {
        if (syncMode != BackendSyncMode.BACKEND_CONFIGURED) return@lazy null
        val safeBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl(safeBase)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(RewardBackendApi::class.java)
    }
}
