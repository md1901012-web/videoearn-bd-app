package com.example.data.model

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা")
}

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light")
}

enum class PaymentMethod(
    val id: String,
    val displayName: String,
    val bengaliName: String,
    val colorHex: Long,
    val hintDigits: String
) {
    BKASH("BKASH", "bKash", "বিকাশ", 0xFFE2136E, "01XXXXXXXXX"),
    NAGAD("NAGAD", "Nagad", "নগদ", 0xFFF26522, "01XXXXXXXXX"),
    ROCKET("ROCKET", "Rocket", "রকেট", 0xFF8C3494, "01XXXXXXXXXX")
}

enum class TransactionType(val key: String) {
    VIDEO_REWARD("VIDEO_REWARD"),
    AD_REWARD("AD_REWARD"),
    DAILY_BONUS("DAILY_BONUS"),
    REFERRAL_BONUS("REFERRAL_BONUS"),
    WITHDRAWAL_REQUEST("WITHDRAWAL_REQUEST"),
    WITHDRAWAL_REFUND("WITHDRAWAL_REFUND"),
    ADMIN_ADJUSTMENT("ADMIN_ADJUSTMENT")
}

enum class TransactionStatus(val key: String) {
    RECORDED_LOCAL("RECORDED_LOCAL"),
    PENDING_VERIFICATION("PENDING_VERIFICATION"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED"),
    BLOCKED_FRAUD("BLOCKED_FRAUD")
}

enum class WithdrawalStatus(val key: String) {
    PENDING_SETUP("PENDING_SETUP"),
    PENDING_VERIFICATION("PENDING_VERIFICATION"),
    APPROVED("APPROVED"),
    REJECTED("REJECTED")
}

enum class FraudSeverity(val key: String) {
    LOW("LOW"),
    MEDIUM("MEDIUM"),
    HIGH("HIGH")
}

enum class VideoStatus(val key: String) {
    ACTIVE("ACTIVE"),
    HIDDEN("HIDDEN")
}

enum class VideoVisibility(val key: String) {
    PUBLIC("PUBLIC"),
    PRIVATE("PRIVATE")
}

enum class MediaType(val key: String) {
    VIDEO("VIDEO"),
    IMAGE("IMAGE")
}

enum class ModerationStatus(val key: String) {
    APPROVED("APPROVED"),
    PENDING_REVIEW("PENDING_REVIEW"),
    BLOCKED("BLOCKED")
}

enum class AccountStatus(val key: String) {
    ACTIVE("ACTIVE"),
    TEMP_SUSPENDED("TEMP_SUSPENDED"),
    PERMANENTLY_BANNED("PERMANENTLY_BANNED")
}

enum class AppealStatus(val key: String) {
    PENDING("PENDING"),
    ACCEPTED("ACCEPTED"),
    REJECTED("REJECTED")
}

enum class AppealTargetType(val key: String) {
    POST("POST"),
    ACCOUNT("ACCOUNT")
}

enum class UploadStorageMode(val key: String) {
    CLOUDINARY_CLOUD("CLOUDINARY_CLOUD"),
    LOCAL_DEVICE("LOCAL_DEVICE")
}

enum class UploadErrorCode {
    NO_VIDEO_SELECTED,
    UNSUPPORTED_MEDIA_TYPE,
    FILE_TOO_LARGE,
    FILE_EMPTY_OR_UNREADABLE,
    NO_INTERNET,
    TIMEOUT,
    CLOUDINARY_CONFIG_INVALID,
    ACCOUNT_TEMP_SUSPENDED,
    ACCOUNT_PERMANENTLY_BANNED,
    SERVER_ERROR,
    UNKNOWN
}

sealed interface VideoUploadState {
    data object Idle : VideoUploadState
    data class Uploading(
        val progress: Float,
        val bytesSent: Long,
        val totalBytes: Long,
        val mode: UploadStorageMode,
        val mediaType: MediaType = MediaType.VIDEO
    ) : VideoUploadState
    data class Success(
        val videoId: Long,
        val visibility: VideoVisibility,
        val mode: UploadStorageMode,
        val mediaType: MediaType = MediaType.VIDEO
    ) : VideoUploadState
    data class SentForReview(
        val videoId: Long,
        val category: String,
        val reasonEn: String,
        val reasonBn: String
    ) : VideoUploadState
    data class Blocked(
        val category: String,
        val reasonEn: String,
        val reasonBn: String,
        val strikeCount: Int,
        val accountStatus: AccountStatus,
        val postId: Long? = null
    ) : VideoUploadState
    data class Error(
        val code: UploadErrorCode,
        val detail: String = ""
    ) : VideoUploadState
}

enum class BackendSyncMode {
    LOCAL_PREVIEW_ONLY,
    BACKEND_CONFIGURED
}

sealed interface AdState {
    data object Idle : AdState
    data object Loading : AdState
    data object Ready : AdState
    data object Showing : AdState
    data class Error(val message: String) : AdState
}

data class RewardClaimOutcome(
    val granted: Boolean,
    val coinsEarned: Long = 0L,
    val messageEn: String,
    val messageBn: String,
    val fraudFlagged: Boolean = false
)

data class WalletSummary(
    val totalCoins: Long = 0L,
    val pendingCoins: Long = 0L,
    val todayCoins: Long = 0L,
    val lifetimeEarnedCoins: Long = 0L,
    val coinsPerBdt: Int = 100,
    val minWithdrawalBdt: Int = 50,
    val todayVideosRewarded: Int = 0,
    val dailyVideoCap: Int = 15,
    val todayAdsRewarded: Int = 0,
    val dailyAdCap: Int = 10,
    val streakDays: Int = 0,
    val canClaimDailyBonus: Boolean = true
) {
    val totalBdt: Double get() = totalCoins.toDouble() / coinsPerBdt.coerceAtLeast(1)
    val todayBdt: Double get() = todayCoins.toDouble() / coinsPerBdt.coerceAtLeast(1)
    val pendingBdt: Double get() = pendingCoins.toDouble() / coinsPerBdt.coerceAtLeast(1)
    val lifetimeBdt: Double get() = lifetimeEarnedCoins.toDouble() / coinsPerBdt.coerceAtLeast(1)
    val minWithdrawalCoins: Long get() = minWithdrawalBdt.toLong() * coinsPerBdt.coerceAtLeast(1)
    val progressToMinWithdrawal: Float
        get() = if (minWithdrawalCoins <= 0L) 1f else (totalCoins.toFloat() / minWithdrawalCoins.toFloat()).coerceIn(0f, 1f)
}

enum class LedgerPool(val key: String) {
    VIEWER_NON_CASH("VIEWER_NON_CASH"),
    CREATOR_BDT("CREATOR_BDT"),
    OWNER_BDT("OWNER_BDT")
}

data class EarningsLedgerEntry(
    val txId: String,
    val pool: LedgerPool,
    val amountLabel: String,
    val currency: String,
    val cashConvertible: Boolean,
    val status: String,
    val sourceType: String,
    val createdAt: Long
)

data class SeparatedEarningsSummary(
    val viewerNonCashPoints: Long = 0L,
    val creatorAvailablePaisa: Long = 0L,
    val creatorPendingPaisa: Long = 0L,
    val creatorMode: String = "PENDING_SETUP",
    val ownerVerifiedRevenuePaisa: Long = 0L,
    val ownerCreatorPoolPaisa: Long = 0L,
    val ownerNetPaisa: Long = 0L,
    val ownerMode: String = "PENDING_SETUP"
) {
    val creatorAvailableBdt: Double get() = creatorAvailablePaisa.toDouble() / 100.0
    val creatorPendingBdt: Double get() = creatorPendingPaisa.toDouble() / 100.0
    val ownerVerifiedRevenueBdt: Double get() = ownerVerifiedRevenuePaisa.toDouble() / 100.0
    val ownerCreatorPoolBdt: Double get() = ownerCreatorPoolPaisa.toDouble() / 100.0
    val ownerNetBdt: Double get() = ownerNetPaisa.toDouble() / 100.0
}

