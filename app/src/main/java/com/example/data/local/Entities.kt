package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val uid: String,
    val displayName: String,
    val handle: String,
    val bio: String,
    val referralCode: String,
    val referredByCode: String? = null,
    val coinsBalance: Long = 0L,
    val pendingCoins: Long = 0L,
    val lifetimeEarnedCoins: Long = 0L,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val role: String = "USER",
    val streakDays: Int = 0,
    val lastLoginBonusDay: String = "",
    val isSuspended: Boolean = false,
    val strikeCount: Int = 0,
    val accountStatus: String = "ACTIVE",
    val suspendedUntilMs: Long = 0L,
    val statusReason: String = "",
    val riskScore: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "creators")
data class CreatorEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val handle: String,
    val bio: String,
    val avatarColorHex: Long,
    val followersCount: Int,
    val isFollowed: Boolean = false
)

@Entity(tableName = "video_posts")
data class VideoPostEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val creatorId: String,
    val creatorName: String,
    val creatorHandle: String,
    val title: String,
    val caption: String,
    val hashtags: String,
    val category: String,
    val durationSec: Int,
    val videoUri: String? = null,
    val posterKey: String,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val sharesCount: Int = 0,
    val viewsCount: Int = 0,
    val isLiked: Boolean = false,
    val isEligibleForReward: Boolean = true,
    val rewardCoins: Int = 10,
    val status: String = "ACTIVE",
    val visibility: String = "PUBLIC",
    val mediaType: String = "VIDEO",
    val moderationStatus: String = "APPROVED",
    val moderationReason: String = "",
    val moderationCategory: String = "",
    val storageMode: String = "LOCAL_DEVICE",
    val fileSizeBytes: Long = 0L,
    val isUserUploaded: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "video_comments")
data class VideoCommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val videoId: Long,
    val authorName: String,
    val authorHandle: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "wallet_transactions")
data class WalletTransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val type: String,
    val sourceLabel: String,
    val coinsDelta: Long,
    val bdtEquivalent: Double,
    val description: String,
    val status: String,
    val referenceId: String,
    val fraudScore: Int = 0,
    val dayKey: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "withdrawal_requests")
data class WithdrawalRequestEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val userHandle: String,
    val method: String,
    val accountNumber: String,
    val coinsRequested: Long,
    val bdtAmount: Double,
    val status: String,
    val adminNote: String = "",
    val trxId: String = "",
    val referenceId: String,
    val verificationMode: String = "LOCAL_QUEUE",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "reward_config")
data class RewardConfigEntity(
    @PrimaryKey val id: Int = 1,
    val coinsPerBdt: Int = 100,
    val minWithdrawalBdt: Int = 50,
    val videoWatchSeconds: Int = 10,
    val videoRewardCoins: Int = 10,
    val adRewardCoins: Int = 25,
    val dailyLoginBaseCoins: Int = 15,
    val referralRewardCoins: Int = 50,
    val dailyVideoRewardCap: Int = 15,
    val dailyAdRewardCap: Int = 10,
    val rewardCooldownSeconds: Int = 12,
    val adsEnabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "fraud_logs")
data class FraudLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val eventType: String,
    val severity: String,
    val detail: String,
    val riskScore: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "watched_rewards")
data class WatchedRewardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val videoId: Long,
    val dayKey: String,
    val watchDurationSec: Int,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "referrals")
data class ReferralRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val appliedCode: String,
    val rewardCoins: Long,
    val status: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "content_appeals")
data class ContentAppealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: String,
    val userHandle: String,
    val targetType: String, // POST or ACCOUNT
    val postId: Long? = null,
    val originalReason: String,
    val userMessage: String,
    val status: String = "PENDING", // PENDING, ACCEPTED, REJECTED
    val adminNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
