package com.example.data.repository

import com.example.data.cloud.CloudVideoPost
import com.example.data.local.ContentAppealEntity
import com.example.data.local.CreatorEntity
import com.example.data.local.FraudLogEntity
import com.example.data.local.ReferralRecordEntity
import com.example.data.local.RewardConfigEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.VideoCommentEntity
import com.example.data.local.VideoEarnDao
import com.example.data.local.VideoPostEntity
import com.example.data.local.WalletTransactionEntity
import com.example.data.local.WatchedRewardEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AppealStatus
import com.example.data.model.AppealTargetType
import com.example.data.model.BackendSyncMode
import com.example.data.model.FraudSeverity
import com.example.data.model.MediaType
import com.example.data.model.ModerationStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.RewardClaimOutcome
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UploadStorageMode
import com.example.data.model.VideoStatus
import com.example.data.model.VideoVisibility
import com.example.data.model.WithdrawalStatus
import com.example.data.moderation.ContentModerationEngine
import com.example.data.moderation.ModerationResult
import com.example.data.prefs.AppPreferences
import com.example.data.remote.PayoutRequestPayload
import com.example.data.remote.RewardBackendClient
import com.example.data.remote.VerifyRewardPayload
import com.example.data.security.FraudProtectionEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToLong

class VideoEarnRepository(
    private val dao: VideoEarnDao,
    val prefs: AppPreferences,
    val fraudEngine: FraudProtectionEngine,
    val backendClient: RewardBackendClient,
    val moderationEngine: ContentModerationEngine = ContentModerationEngine()
) {
    private val walletMutex = Mutex()
    val backendSyncMode: BackendSyncMode get() = backendClient.syncMode

    suspend fun ensureSeeded(): String {
        val uid = prefs.getOrCreateActiveUid()
        if (dao.getRewardConfig() == null) {
            dao.upsertRewardConfig(RewardConfigEntity())
        }
        val existingUser = dao.getUser(uid)
        if (existingUser == null) {
            val code = fraudEngine.generateReferralCode("BD")
            // ZERO fake balance: every new user starts at 0 coins / ৳0.00 BDT
            dao.upsertUser(
                UserProfileEntity(
                    uid = uid,
                    displayName = "Creator BD",
                    handle = "@creator_${uid.takeLast(4)}",
                    bio = "Watching & sharing short stories from Bangladesh.",
                    referralCode = code,
                    coinsBalance = 0L,
                    pendingCoins = 0L,
                    lifetimeEarnedCoins = 0L,
                    followersCount = 0,
                    followingCount = 0,
                    role = "USER"
                )
            )
        }
        if (dao.getVideoCount() == 0) {
            val creators = listOf(
                CreatorEntity(
                    id = "cr_dhaka",
                    displayName = "Dhaka Clicks",
                    handle = "@dhakaclicks",
                    bio = "Cityscapes & golden hour reels from Dhaka.",
                    avatarColorHex = 0xFF00896B,
                    followersCount = 12400
                ),
                CreatorEntity(
                    id = "cr_food",
                    displayName = "Fuchka Diary",
                    handle = "@fuchka.diary",
                    bio = "Authentic Bangladeshi street food & recipes.",
                    avatarColorHex = 0xFFF26522,
                    followersCount = 28900
                ),
                CreatorEntity(
                    id = "cr_travel",
                    displayName = "Sundarban Lens",
                    handle = "@sundarban.lens",
                    bio = "Exploring rivers, mangroves & heritage trails.",
                    avatarColorHex = 0xFF1E88E5,
                    followersCount = 19750
                )
            )
            dao.upsertCreators(creators)

            val now = System.currentTimeMillis()
            val v1Id = dao.insertVideo(
                VideoPostEntity(
                    creatorId = "cr_dhaka",
                    creatorName = "Dhaka Clicks",
                    creatorHandle = "@dhakaclicks",
                    title = "Hatirjheel Golden Hour Reflections",
                    caption = "When the evening lights sweep across Dhaka's skyline — shot right after monsoon rain.",
                    hashtags = "#Dhaka #Hatirjheel #Bangladesh #GoldenHour",
                    category = "City",
                    durationSec = 24,
                    videoUri = null,
                    posterKey = "dhaka_sunset",
                    likesCount = 1842,
                    commentsCount = 2,
                    sharesCount = 214,
                    viewsCount = 19400,
                    rewardCoins = 10,
                    createdAt = now - 60_000L
                )
            )
            val v2Id = dao.insertVideo(
                VideoPostEntity(
                    creatorId = "cr_food",
                    creatorName = "Fuchka Diary",
                    creatorHandle = "@fuchka.diary",
                    title = "Old Dhaka Crispy Fuchka & Tok",
                    caption = "Extra tamarind, fresh green chili, roasted jeera masala — the ultimate evening bite!",
                    hashtags = "#StreetFoodBD #Fuchka #OldDhaka #Foodie",
                    category = "Food",
                    durationSec = 18,
                    videoUri = null,
                    posterKey = "street_food",
                    likesCount = 3420,
                    commentsCount = 1,
                    sharesCount = 418,
                    viewsCount = 38200,
                    rewardCoins = 12,
                    createdAt = now - 120_000L
                )
            )
            val v3Id = dao.insertVideo(
                VideoPostEntity(
                    creatorId = "cr_travel",
                    creatorName = "Sundarban Lens",
                    creatorHandle = "@sundarban.lens",
                    title = "Morning Mist in the Sundarbans",
                    caption = "Drifting quietly through emerald mangrove waterways as sunrise breaks through the fog.",
                    hashtags = "#Sundarbans #TravelBD #Nature #IncredibleBD",
                    category = "Travel",
                    durationSec = 29,
                    videoUri = null,
                    posterKey = "sundarbans",
                    likesCount = 2690,
                    commentsCount = 1,
                    sharesCount = 310,
                    viewsCount = 27100,
                    rewardCoins = 15,
                    createdAt = now - 180_000L
                )
            )
            dao.insertComments(
                listOf(
                    VideoCommentEntity(videoId = v1Id, authorName = "Rafiul Islam", authorHandle = "@rafi.bd", text = "Hatirjheel looks stunning at sunset!"),
                    VideoCommentEntity(videoId = v1Id, authorName = "Nusrat Jahan", authorHandle = "@nusrat.vlogs", text = "অসাধারণ ফ্রেম! ঢাকার সেরা দৃশ্য।"),
                    VideoCommentEntity(videoId = v2Id, authorName = "Tanvir Ahmed", authorHandle = "@tanvir.eats", text = "That tok looks dangerously delicious."),
                    VideoCommentEntity(videoId = v3Id, authorName = "Sadia Karim", authorHandle = "@sadia.travels", text = "Adding Sundarbans to my winter trip list!")
                )
            )
        }
        return uid
    }

    suspend fun ensureSeededForAuthUser(
        firebaseUid: String,
        displayName: String,
        email: String
    ): String {
        val cleanUid = firebaseUid.trim()
        if (cleanUid.isEmpty()) return ensureSeeded()
        if (dao.getRewardConfig() == null) {
            dao.upsertRewardConfig(RewardConfigEntity())
        }
        val safeName = displayName.trim().ifBlank { "Creator BD" }.take(36)
        val rawHandleBase = if (email.contains("@")) {
            email.substringBefore("@")
        } else {
            val digits = email.filter { it.isDigit() }
            if (digits.length >= 4) "user_${digits.takeLast(4)}" else "creator_${cleanUid.takeLast(4)}"
        }
            .lowercase(Locale.US)
            .filter { it.isLetterOrDigit() || it == '.' || it == '_' }
            .take(18)
        val handleBase = if (rawHandleBase.length >= 3) rawHandleBase else "creator_${cleanUid.takeLast(4)}"
        val existingUser = dao.getUser(cleanUid)
        if (existingUser == null) {
            val code = fraudEngine.generateReferralCode("BD")
            // ZERO fake balance: every new Firebase account starts at 0 coins / ৳0.00 BDT
            dao.upsertUser(
                UserProfileEntity(
                    uid = cleanUid,
                    displayName = safeName,
                    handle = "@$handleBase",
                    bio = "Watching & sharing short stories from Bangladesh.",
                    referralCode = code,
                    coinsBalance = 0L,
                    pendingCoins = 0L,
                    lifetimeEarnedCoins = 0L,
                    followersCount = 0,
                    followingCount = 0,
                    role = "USER"
                )
            )
        }
        if (dao.getVideoCount() == 0) {
            // Seed sample catalog once so a brand-new install still has preview reels alongside real cloud videos
            val creators = listOf(
                CreatorEntity(
                    id = "cr_dhaka",
                    displayName = "Dhaka Clicks",
                    handle = "@dhakaclicks",
                    bio = "Cityscapes & golden hour reels from Dhaka.",
                    avatarColorHex = 0xFF00896B,
                    followersCount = 12400
                ),
                CreatorEntity(
                    id = "cr_food",
                    displayName = "Fuchka Diary",
                    handle = "@fuchka.diary",
                    bio = "Authentic Bangladeshi street food & recipes.",
                    avatarColorHex = 0xFFF26522,
                    followersCount = 28900
                ),
                CreatorEntity(
                    id = "cr_travel",
                    displayName = "Sundarban Lens",
                    handle = "@sundarban.lens",
                    bio = "Exploring rivers, mangroves & heritage trails.",
                    avatarColorHex = 0xFF1E88E5,
                    followersCount = 19750
                )
            )
            dao.upsertCreators(creators)
        }
        return cleanUid
    }

    suspend fun getVideo(videoId: Long): VideoPostEntity? = dao.getVideo(videoId)

    suspend fun attachCloudPostId(videoId: Long, cloudPostId: String) {
        if (cloudPostId.isBlank()) return
        val key = "$CLOUD_POST_PREFIX$cloudPostId"
        val existingByKey = dao.getVideoByPosterKey(key)
        val video = dao.getVideo(videoId) ?: return
        if (existingByKey != null && existingByKey.id != video.id) {
            dao.deleteVideoById(video.id)
            return
        }
        dao.updateVideo(video.copy(posterKey = key))
    }

    suspend fun deleteOwnVideo(uid: String, videoId: Long): Result<String?> {
        val video = dao.getVideo(videoId)
            ?: return Result.failure(IllegalStateException("Video not found."))
        if (video.creatorId != uid) {
            return Result.failure(IllegalStateException("You can only delete your own videos."))
        }
        val cloudPostId = extractCloudPostId(video.posterKey)
        dao.deleteVideoById(videoId)
        return Result.success(cloudPostId)
    }

    suspend fun syncCloudPostsToCache(cloudPosts: List<CloudVideoPost>) {
        val config = dao.getRewardConfig() ?: RewardConfigEntity()
        val seenKeys = mutableSetOf<String>()
        for (post in cloudPosts) {
            if (post.id.isBlank() || !post.mediaUrl.startsWith("https://")) continue
            val key = "$CLOUD_POST_PREFIX${post.id}"
            seenKeys += key
            val existing = dao.getVideoByPosterKey(key)
                ?: dao.getVideoByUri(post.mediaUrl)?.takeIf { it.posterKey.isBlank() || it.posterKey == key }
            val createdMs = post.createdAt?.toDate()?.time ?: existing?.createdAt ?: System.currentTimeMillis()
            val isPublicApproved = post.visibility == VideoVisibility.PUBLIC.key &&
                post.status == VideoStatus.ACTIVE.key &&
                post.moderationStatus == ModerationStatus.APPROVED.key
            val entity = VideoPostEntity(
                id = existing?.id ?: 0L,
                creatorId = post.userId,
                creatorName = post.creatorName.ifBlank { "Creator BD" },
                creatorHandle = post.creatorHandle.ifBlank { "@creator" },
                title = post.title,
                caption = post.caption,
                hashtags = existing?.hashtags.orEmpty(),
                category = post.category.ifBlank { "General" },
                durationSec = post.durationSec.toInt().coerceAtLeast(0),
                videoUri = post.mediaUrl,
                posterKey = key,
                likesCount = post.likeCount.toInt().coerceAtLeast(0),
                commentsCount = post.commentCount.toInt().coerceAtLeast(0),
                sharesCount = post.shareCount.toInt().coerceAtLeast(0),
                viewsCount = post.viewCount.toInt().coerceAtLeast(0),
                isLiked = existing?.isLiked ?: false,
                isEligibleForReward = isPublicApproved && post.mediaType == MediaType.VIDEO.key,
                rewardCoins = if (isPublicApproved && post.mediaType == MediaType.VIDEO.key) config.videoRewardCoins else 0,
                status = post.status,
                visibility = post.visibility,
                mediaType = post.mediaType,
                moderationStatus = post.moderationStatus,
                moderationReason = existing?.moderationReason.orEmpty(),
                moderationCategory = existing?.moderationCategory.orEmpty(),
                storageMode = UploadStorageMode.CLOUDINARY_CLOUD.key,
                fileSizeBytes = post.fileSizeBytes.coerceAtLeast(0L),
                isUserUploaded = true,
                createdAt = createdMs
            )
            if (existing == null) {
                dao.insertVideo(entity)
            } else {
                dao.updateVideo(entity)
            }
        }
        // Prune cloud-cached entries that were deleted remotely in Firestore
        val cachedCloud = dao.getCloudCachedVideos()
        for (cached in cachedCloud) {
            if (cached.posterKey !in seenKeys) {
                dao.deleteVideoById(cached.id)
            }
        }
    }

    fun observeUser(uid: String): Flow<UserProfileEntity?> = dao.observeUser(uid)
    fun observeAllUsers(): Flow<List<UserProfileEntity>> = dao.observeAllUsers()
    fun observeCreators(): Flow<List<CreatorEntity>> = dao.observeCreators()
    fun observeFollowingCount(): Flow<Int> = dao.observeFollowingCount()
    fun observePublicFeedVideos(): Flow<List<VideoPostEntity>> = dao.observePublicVideos()
    fun observePendingReviewVideos(): Flow<List<VideoPostEntity>> = dao.observePendingReviewVideos()
    fun observeAllVideos(): Flow<List<VideoPostEntity>> = dao.observeAllVideos()
    fun observeAllAppeals(): Flow<List<ContentAppealEntity>> = dao.observeAllAppeals()
    fun observeUserAppeals(uid: String): Flow<List<ContentAppealEntity>> = dao.observeUserAppeals(uid)
    fun observeComments(videoId: Long): Flow<List<VideoCommentEntity>> = dao.observeComments(videoId)
    fun observeTransactions(uid: String): Flow<List<WalletTransactionEntity>> = dao.observeTransactions(uid)
    fun observeUserWithdrawals(uid: String): Flow<List<WithdrawalRequestEntity>> = dao.observeUserWithdrawals(uid)
    fun observeAllWithdrawals(): Flow<List<WithdrawalRequestEntity>> = dao.observeAllWithdrawals()
    fun observeRewardConfig(): Flow<RewardConfigEntity?> = dao.observeRewardConfig()
    fun observeFraudLogs(): Flow<List<FraudLogEntity>> = dao.observeFraudLogs()
    fun observeReferrals(uid: String): Flow<List<ReferralRecordEntity>> = dao.observeReferrals(uid)

    fun observeTodayEarnedCoins(uid: String): Flow<Long> =
        dao.observeTodayEarnedCoins(uid, fraudEngine.todayKey())

    fun observeTodayVideoRewardsCount(uid: String): Flow<Int> =
        dao.observeTodayRewardCountByType(uid, fraudEngine.todayKey(), TransactionType.VIDEO_REWARD.key)

    fun observeTodayAdRewardsCount(uid: String): Flow<Int> =
        dao.observeTodayRewardCountByType(uid, fraudEngine.todayKey(), TransactionType.AD_REWARD.key)

    fun observeRewardedVideoIdsToday(uid: String): Flow<List<Long>> =
        dao.observeRewardedVideoIdsToday(uid, fraudEngine.todayKey())

    suspend fun toggleLike(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        val nextLiked = !video.isLiked
        val nextLikes = (video.likesCount + if (nextLiked) 1 else -1).coerceAtLeast(0)
        dao.updateVideo(video.copy(isLiked = nextLiked, likesCount = nextLikes))
    }

    suspend fun incrementShare(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        dao.updateVideo(video.copy(sharesCount = video.sharesCount + 1))
    }

    suspend fun registerView(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        dao.updateVideo(video.copy(viewsCount = video.viewsCount + 1))
    }

    suspend fun toggleFollow(creatorId: String) {
        val creator = dao.getCreator(creatorId) ?: return
        val next = !creator.isFollowed
        dao.updateCreator(
            creator.copy(
                isFollowed = next,
                followersCount = (creator.followersCount + if (next) 1 else -1).coerceAtLeast(0)
            )
        )
    }

    suspend fun addComment(uid: String, videoId: Long, text: String): Result<Unit> {
        val clean = text.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Comment cannot be empty"))
        val user = dao.getUser(uid) ?: return Result.failure(IllegalStateException("Profile missing"))
        val video = dao.getVideo(videoId) ?: return Result.failure(IllegalStateException("Video missing"))
        dao.insertComment(
            VideoCommentEntity(
                videoId = videoId,
                authorName = user.displayName,
                authorHandle = user.handle,
                text = clean.take(280)
            )
        )
        dao.updateVideo(video.copy(commentsCount = video.commentsCount + 1))
        return Result.success(Unit)
    }

    suspend fun getEffectiveAccountStatus(uid: String): AccountStatus {
        val user = dao.getUser(uid) ?: return AccountStatus.ACTIVE
        val current = AccountStatus.entries.firstOrNull { it.key == user.accountStatus } ?: AccountStatus.ACTIVE
        if (current == AccountStatus.TEMP_SUSPENDED && user.suspendedUntilMs > 0L && System.currentTimeMillis() >= user.suspendedUntilMs) {
            dao.updateUser(
                user.copy(
                    accountStatus = AccountStatus.ACTIVE.key,
                    isSuspended = false,
                    suspendedUntilMs = 0L,
                    statusReason = ""
                )
            )
            return AccountStatus.ACTIVE
        }
        if (current == AccountStatus.ACTIVE && user.isSuspended) {
            return AccountStatus.TEMP_SUSPENDED
        }
        return current
    }

    suspend fun recordBlockedUploadAttempt(
        uid: String,
        caption: String,
        mediaType: MediaType,
        moderation: ModerationResult
    ): Pair<UserProfileEntity?, Long> {
        val user = dao.getUser(uid) ?: return null to 0L
        val nextStrikes = user.strikeCount + 1
        val nextStatus = when {
            user.accountStatus == AccountStatus.PERMANENTLY_BANNED.key -> AccountStatus.PERMANENTLY_BANNED
            else -> AccountStatus.TEMP_SUSPENDED
        }
        val suspendedUntil = if (nextStatus == AccountStatus.TEMP_SUSPENDED) {
            System.currentTimeMillis() + TEMP_SUSPENSION_MS
        } else {
            0L
        }
        val updatedUser = user.copy(
            strikeCount = nextStrikes,
            accountStatus = nextStatus.key,
            isSuspended = true,
            suspendedUntilMs = suspendedUntil,
            statusReason = moderation.reasonEn,
            riskScore = (user.riskScore + 30).coerceAtMost(100)
        )
        dao.updateUser(updatedUser)
        val postId = dao.insertVideo(
            VideoPostEntity(
                creatorId = uid,
                creatorName = user.displayName,
                creatorHandle = user.handle,
                title = "",
                caption = caption.trim().take(240),
                hashtags = "",
                category = "",
                durationSec = 0,
                videoUri = null,
                posterKey = "",
                likesCount = 0,
                commentsCount = 0,
                sharesCount = 0,
                viewsCount = 0,
                isEligibleForReward = false,
                rewardCoins = 0,
                status = VideoStatus.HIDDEN.key,
                visibility = VideoVisibility.PRIVATE.key,
                mediaType = mediaType.key,
                moderationStatus = ModerationStatus.BLOCKED.key,
                moderationReason = moderation.reasonEn,
                moderationCategory = moderation.category,
                storageMode = UploadStorageMode.LOCAL_DEVICE.key,
                fileSizeBytes = 0L,
                isUserUploaded = true
            )
        )
        logFraud(
            uid = uid,
            eventType = "MODERATION_${moderation.category}",
            severity = FraudSeverity.HIGH,
            detail = "Blocked upload (${moderation.matchedRule}). Strike #$nextStrikes.",
            riskScore = updatedUser.riskScore
        )
        return updatedUser to postId
    }

    suspend fun publishVideo(
        uid: String,
        caption: String,
        mediaUrl: String,
        visibility: VideoVisibility,
        storageMode: UploadStorageMode,
        durationSec: Int,
        fileSizeBytes: Long,
        mediaType: MediaType = MediaType.VIDEO,
        moderation: ModerationResult = ModerationResult(ModerationStatus.APPROVED),
        title: String = "",
        category: String = "General",
        posterKey: String = ""
    ): Result<Long> {
        val cleanMediaUrl = mediaUrl.trim()
        if (cleanMediaUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("Please select a real photo or video first."))
        }
        val user = dao.getUser(uid) ?: return Result.failure(IllegalStateException("Profile missing"))
        val effectiveStatus = getEffectiveAccountStatus(uid)
        if (effectiveStatus != AccountStatus.ACTIVE) {
            return Result.failure(IllegalStateException("Account is currently restricted from posting."))
        }
        if (posterKey.isNotBlank()) {
            val alreadySynced = dao.getVideoByPosterKey(posterKey)
            if (alreadySynced != null) {
                return Result.success(alreadySynced.id)
            }
        }
        val config = dao.getRewardConfig() ?: RewardConfigEntity()
        val cleanTitle = title.trim().take(100)
        val cleanCaption = caption.trim().take(240)
        val cleanCategory = category.trim().take(50).ifBlank { "General" }
        val isPublic = visibility == VideoVisibility.PUBLIC
        val isApproved = moderation.status == ModerationStatus.APPROVED
        val entityStatus = if (moderation.status == ModerationStatus.BLOCKED) {
            VideoStatus.HIDDEN.key
        } else {
            VideoStatus.ACTIVE.key
        }
        val id = dao.insertVideo(
            VideoPostEntity(
                creatorId = uid,
                creatorName = user.displayName,
                creatorHandle = user.handle,
                title = cleanTitle,
                caption = cleanCaption,
                hashtags = "",
                category = cleanCategory,
                durationSec = durationSec.coerceAtLeast(0),
                videoUri = cleanMediaUrl,
                posterKey = posterKey,
                likesCount = 0,
                commentsCount = 0,
                sharesCount = 0,
                viewsCount = if (isPublic && isApproved) 1 else 0,
                isEligibleForReward = isPublic && isApproved && mediaType == MediaType.VIDEO,
                rewardCoins = if (isPublic && isApproved && mediaType == MediaType.VIDEO) config.videoRewardCoins else 0,
                status = entityStatus,
                visibility = visibility.key,
                mediaType = mediaType.key,
                moderationStatus = moderation.status.key,
                moderationReason = moderation.reasonEn,
                moderationCategory = moderation.category,
                storageMode = storageMode.key,
                fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
                isUserUploaded = true
            )
        )
        if (moderation.status == ModerationStatus.PENDING_REVIEW) {
            logFraud(
                uid = uid,
                eventType = "CONTENT_REVIEW_QUEUE",
                severity = FraudSeverity.MEDIUM,
                detail = "Post #$id held for Admin Review (${moderation.matchedRule}).",
                riskScore = user.riskScore
            )
        }
        return Result.success(id)
    }

    suspend fun submitAppeal(
        uid: String,
        targetType: AppealTargetType,
        postId: Long?,
        originalReason: String,
        userMessage: String
    ): Result<Long> {
        val cleanMsg = userMessage.trim()
        if (cleanMsg.length < 5) {
            return Result.failure(IllegalArgumentException("Please write a short reason for your appeal."))
        }
        val user = dao.getUser(uid) ?: return Result.failure(IllegalStateException("Profile missing"))
        val appealId = dao.insertAppeal(
            ContentAppealEntity(
                userId = uid,
                userHandle = user.handle,
                targetType = targetType.key,
                postId = postId,
                originalReason = originalReason.ifBlank { "Safety moderation decision" }.take(240),
                userMessage = cleanMsg.take(400),
                status = AppealStatus.PENDING.key
            )
        )
        return Result.success(appealId)
    }

    suspend fun updateProfile(
        uid: String,
        displayName: String,
        bio: String,
        handle: String? = null
    ): Result<Unit> {
        val cleanName = displayName.trim()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Name must be at least 2 characters."))
        }
        val user = dao.getUser(uid) ?: return Result.failure(IllegalStateException("Profile missing"))
        val nextHandle = if (!handle.isNullOrBlank()) {
            val formatted = if (handle.trim().startsWith("@")) handle.trim() else "@${handle.trim()}"
            formatted.lowercase(Locale.US).take(26)
        } else {
            user.handle
        }
        dao.updateUser(
            user.copy(
                displayName = cleanName.take(36),
                bio = bio.trim().take(160),
                handle = nextHandle
            )
        )
        return Result.success(Unit)
    }

    suspend fun claimVideoReward(uid: String, videoId: Long, watchedSeconds: Int): RewardClaimOutcome =
        walletMutex.withLock {
            val effectiveStatus = getEffectiveAccountStatus(uid)
            val user = dao.getUser(uid) ?: return@withLock RewardClaimOutcome(false, 0, "Profile unavailable.", "প্রোফাইল পাওয়া যায়নি।")
            if (effectiveStatus != AccountStatus.ACTIVE) {
                return@withLock RewardClaimOutcome(
                    false,
                    0,
                    "Account restricted (${effectiveStatus.key}).",
                    "আপনার অ্যাকাউন্ট বর্তমানে স্থগিত (${effectiveStatus.key})।",
                    true
                )
            }
            val video = dao.getVideo(videoId) ?: return@withLock RewardClaimOutcome(false, 0, "Video not found.", "ভিডিও পাওয়া যায়নি।")
            if (!video.isEligibleForReward ||
                video.status != VideoStatus.ACTIVE.key ||
                video.visibility != VideoVisibility.PUBLIC.key ||
                video.moderationStatus != ModerationStatus.APPROVED.key
            ) {
                return@withLock RewardClaimOutcome(false, 0, "Video is not eligible for coins.", "এই ভিডিওটি কয়েন রিওয়ার্ডের জন্য প্রযোজ্য নয়।")
            }

            val config = dao.getRewardConfig() ?: RewardConfigEntity()
            val dayKey = fraudEngine.todayKey()

            // 1. Velocity / bot check
            val velocity = fraudEngine.checkRewardVelocity()
            if (!velocity.allowed) {
                logFraud(uid, velocity.eventType, FraudSeverity.HIGH, velocity.reasonEn, velocity.riskScore)
                return@withLock RewardClaimOutcome(false, 0, velocity.reasonEn, velocity.reasonBn, true)
            }

            // 2. Duplicate video reward today
            if (dao.countVideoRewardedToday(uid, videoId, dayKey) > 0) {
                return@withLock RewardClaimOutcome(false, 0, "Already earned coins for this video today.", "আজ এই ভিডিও থেকে কয়েন নেওয়া হয়েছে।")
            }

            // 3. Minimum watch dwell check
            val dwell = fraudEngine.validateWatchDuration(watchedSeconds, config.videoWatchSeconds)
            if (!dwell.allowed) {
                logFraud(uid, dwell.eventType, FraudSeverity.MEDIUM, dwell.reasonEn, dwell.riskScore)
                return@withLock RewardClaimOutcome(false, 0, dwell.reasonEn, dwell.reasonBn, true)
            }

            // 4. Daily video reward cap
            val todayCount = dao.getTodayRewardCountByType(uid, dayKey, TransactionType.VIDEO_REWARD.key)
            if (todayCount >= config.dailyVideoRewardCap) {
                return@withLock RewardClaimOutcome(
                    false,
                    0,
                    "Daily video reward cap (${config.dailyVideoRewardCap}) reached.",
                    "দৈনিক ভিডিও রিওয়ার্ডের সীমা (${config.dailyVideoRewardCap}) শেষ।"
                )
            }

            // 5. Cooldown check
            val lastTs = dao.getLastRewardTimestamp(uid)
            val cooldown = fraudEngine.validateCooldown(lastTs, config.rewardCooldownSeconds)
            if (!cooldown.allowed) {
                logFraud(uid, cooldown.eventType, FraudSeverity.LOW, cooldown.reasonEn, cooldown.riskScore)
                return@withLock RewardClaimOutcome(false, 0, cooldown.reasonEn, cooldown.reasonBn, true)
            }

            val referenceId = fraudEngine.generateReferenceId("VID")
            val rewardCoins = video.rewardCoins.coerceAtLeast(1).toLong()
            val status = verifyWithOptionalBackend(uid, "VIDEO_WATCH", referenceId, watchedSeconds, videoId)
            val bdt = rewardCoins.toDouble() / config.coinsPerBdt.coerceAtLeast(1)

            dao.insertWatchedReward(
                WatchedRewardEntity(
                    userId = uid,
                    videoId = videoId,
                    dayKey = dayKey,
                    watchDurationSec = watchedSeconds
                )
            )
            dao.updateUser(
                user.copy(
                    coinsBalance = user.coinsBalance + rewardCoins,
                    lifetimeEarnedCoins = user.lifetimeEarnedCoins + rewardCoins,
                    riskScore = (user.riskScore + velocity.riskScore).coerceAtMost(100)
                )
            )
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = uid,
                    type = TransactionType.VIDEO_REWARD.key,
                    sourceLabel = video.title.ifBlank { video.caption.ifBlank { "Video #${video.id}" } }.take(36),
                    coinsDelta = rewardCoins,
                    bdtEquivalent = bdt,
                    description = "Verified ${watchedSeconds}s watch reward",
                    status = status.key,
                    referenceId = referenceId,
                    fraudScore = velocity.riskScore,
                    dayKey = dayKey
                )
            )
            RewardClaimOutcome(
                granted = true,
                coinsEarned = rewardCoins,
                messageEn = "+$rewardCoins coins earned from watching!",
                messageBn = "ভিডিও দেখে +$rewardCoins কয়েন অর্জিত হয়েছে!"
            )
        }

    fun observeTotalNonCashAdPoints(uid: String): Flow<Long> = dao.observeTotalNonCashAdPoints(uid)

    suspend fun claimRewardedAd(
        uid: String,
        adNonce: String,
        isTestAd: Boolean,
        adCompleted: Boolean = true
    ): RewardClaimOutcome =
        walletMutex.withLock {
            if (!adCompleted) {
                return@withLock RewardClaimOutcome(
                    granted = false,
                    coinsEarned = 0,
                    messageEn = "Watch the full ad to receive non-cash in-app points.",
                    messageBn = "Non-Cash পয়েন্ট পেতে সম্পূর্ণ বিজ্ঞাপনটি দেখুন।"
                )
            }
            val cleanNonce = adNonce.trim()
            if (cleanNonce.isBlank()) {
                return@withLock RewardClaimOutcome(
                    granted = false,
                    coinsEarned = 0,
                    messageEn = "Invalid ad verification token.",
                    messageBn = "অবৈধ বিজ্ঞাপন যাচাইকরণ টোকেন।"
                )
            }
            if (dao.countTransactionByReferenceId(cleanNonce) > 0) {
                logFraud(uid, "DUPLICATE_AD_REWARD", FraudSeverity.MEDIUM, "Blocked duplicate adNonce: $cleanNonce", 50)
                return@withLock RewardClaimOutcome(
                    granted = false,
                    coinsEarned = 0,
                    messageEn = "This ad reward was already claimed.",
                    messageBn = "এই বিজ্ঞাপনের রিওয়ার্ড ইতিমধ্যেই নেওয়া হয়েছে।",
                    fraudFlagged = true
                )
            }
            val effectiveStatus = getEffectiveAccountStatus(uid)
            dao.getUser(uid) ?: return@withLock RewardClaimOutcome(false, 0, "Profile unavailable.", "প্রোফাইল পাওয়া যায়নি।")
            if (effectiveStatus != AccountStatus.ACTIVE) {
                return@withLock RewardClaimOutcome(false, 0, "Account suspended.", "অ্যাকাউন্ট স্থগিত করা হয়েছে।", true)
            }
            val config = dao.getRewardConfig() ?: RewardConfigEntity()
            if (!config.adsEnabled) {
                return@withLock RewardClaimOutcome(false, 0, "Rewarded ads are currently paused by admin.", "অ্যাডমিন বর্তমানে বিজ্ঞাপন বন্ধ রেখেছেন।")
            }
            val dayKey = fraudEngine.todayKey()
            val velocity = fraudEngine.checkRewardVelocity()
            if (!velocity.allowed) {
                logFraud(uid, velocity.eventType, FraudSeverity.HIGH, velocity.reasonEn, velocity.riskScore)
                return@withLock RewardClaimOutcome(false, 0, velocity.reasonEn, velocity.reasonBn, true)
            }
            val todayAds = dao.getTodayRewardCountByType(uid, dayKey, TransactionType.AD_REWARD.key)
            if (todayAds >= config.dailyAdRewardCap) {
                return@withLock RewardClaimOutcome(
                    false,
                    0,
                    "Daily ad reward cap (${config.dailyAdRewardCap}) reached.",
                    "দৈনিক বিজ্ঞাপন রিওয়ার্ড সীমা (${config.dailyAdRewardCap}) শেষ।"
                )
            }

            // Google AdMob Policy Compliance: Rewarded Ads grant ONLY Non-Cash In-App Points.
            // NEVER credit cash-convertible BDT balances or bKash/Nagad/Rocket withdrawal balance.
            val rewardPoints = config.adRewardCoins.coerceAtLeast(1).toLong()
            val status = if (backendSyncMode == BackendSyncMode.BACKEND_CONFIGURED) {
                TransactionStatus.PENDING_VERIFICATION
            } else {
                TransactionStatus.RECORDED_LOCAL
            }
            val label = if (isTestAd) "Non-Cash Ad Points (Test Unit)" else "Non-Cash Ad Points (SSV Pending)"
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = uid,
                    type = TransactionType.AD_REWARD.key,
                    sourceLabel = label,
                    coinsDelta = rewardPoints,
                    bdtEquivalent = 0.0,
                    description = if (isTestAd) {
                        "Test AdMob callback — non-cash preview points (zero real revenue, NOT cash-convertible)"
                    } else {
                        "AdMob SSV pending — non-cash in-app points only (NOT cash-convertible)"
                    },
                    status = status.key,
                    referenceId = cleanNonce,
                    fraudScore = velocity.riskScore,
                    dayKey = dayKey
                )
            )
            RewardClaimOutcome(
                granted = true,
                coinsEarned = rewardPoints,
                messageEn = "+$rewardPoints non-cash in-app points recorded (${if (isTestAd) "test ad unit, no real revenue" else "awaiting server SSV"}).",
                messageBn = "+$rewardPoints Non-Cash ইন-অ্যাপ পয়েন্ট যুক্ত হয়েছে (${if (isTestAd) "টেস্ট অ্যাড, কোনো বাস্তব আয় নয়" else "সার্ভার SSV অপেক্ষমাণ"})।"
            )
        }

    suspend fun claimDailyLoginBonus(uid: String): RewardClaimOutcome =
        walletMutex.withLock {
            val effectiveStatus = getEffectiveAccountStatus(uid)
            val user = dao.getUser(uid) ?: return@withLock RewardClaimOutcome(false, 0, "Profile unavailable.", "প্রোফাইল পাওয়া যায়নি।")
            if (effectiveStatus != AccountStatus.ACTIVE) {
                return@withLock RewardClaimOutcome(false, 0, "Account suspended.", "অ্যাকাউন্ট স্থগিত করা হয়েছে।", true)
            }
            val today = fraudEngine.todayKey()
            if (user.lastLoginBonusDay == today) {
                return@withLock RewardClaimOutcome(false, 0, "Daily bonus already claimed today.", "আজকের ডেইলি বোনাস ইতিমধ্যেই নেওয়া হয়েছে।")
            }
            val config = dao.getRewardConfig() ?: RewardConfigEntity()
            val yesterday = yesterdayKey()
            val nextStreak = if (user.lastLoginBonusDay == yesterday) (user.streakDays % 7) + 1 else 1
            val streakMultiplierBonus = (nextStreak - 1) * 5
            val coins = (config.dailyLoginBaseCoins + streakMultiplierBonus).toLong()
            val bdt = coins.toDouble() / config.coinsPerBdt.coerceAtLeast(1)
            val ref = fraudEngine.generateReferenceId("DAY")

            dao.updateUser(
                user.copy(
                    coinsBalance = user.coinsBalance + coins,
                    lifetimeEarnedCoins = user.lifetimeEarnedCoins + coins,
                    streakDays = nextStreak,
                    lastLoginBonusDay = today
                )
            )
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = uid,
                    type = TransactionType.DAILY_BONUS.key,
                    sourceLabel = "Day $nextStreak Login Bonus",
                    coinsDelta = coins,
                    bdtEquivalent = bdt,
                    description = "Daily check-in streak reward",
                    status = if (backendSyncMode == BackendSyncMode.BACKEND_CONFIGURED) TransactionStatus.PENDING_VERIFICATION.key else TransactionStatus.RECORDED_LOCAL.key,
                    referenceId = ref,
                    dayKey = today
                )
            )
            RewardClaimOutcome(
                granted = true,
                coinsEarned = coins,
                messageEn = "Day $nextStreak streak! +$coins coins added.",
                messageBn = "দিন $nextStreak বোনাস! +$coins কয়েন যুক্ত হয়েছে।"
            )
        }

    suspend fun applyReferralCode(uid: String, rawCode: String): RewardClaimOutcome =
        walletMutex.withLock {
            val effectiveStatus = getEffectiveAccountStatus(uid)
            val user = dao.getUser(uid) ?: return@withLock RewardClaimOutcome(false, 0, "Profile unavailable.", "প্রোফাইল পাওয়া যায়নি।")
            if (effectiveStatus != AccountStatus.ACTIVE) {
                return@withLock RewardClaimOutcome(false, 0, "Account suspended.", "অ্যাকাউন্ট স্থগিত করা হয়েছে।", true)
            }
            if (user.referredByCode != null) {
                return@withLock RewardClaimOutcome(false, 0, "A referral code has already been applied to your account.", "আপনার অ্যাকাউন্টে ইতিমধ্যেই রেফারেল কোড ব্যবহার করা হয়েছে।")
            }
            val check = fraudEngine.validateReferralCode(rawCode, user.referralCode)
            if (!check.allowed) {
                logFraud(uid, check.eventType, FraudSeverity.MEDIUM, check.reasonEn, check.riskScore)
                return@withLock RewardClaimOutcome(false, 0, check.reasonEn, check.reasonBn, true)
            }
            val code = rawCode.trim().uppercase()
            if (dao.countAppliedReferralCode(uid, code) > 0) {
                return@withLock RewardClaimOutcome(false, 0, "Referral code already recorded.", "এই রেফারেল কোড ইতিমধ্যে যুক্ত আছে।")
            }
            val config = dao.getRewardConfig() ?: RewardConfigEntity()
            val coins = config.referralRewardCoins.toLong()
            val bdt = coins.toDouble() / config.coinsPerBdt.coerceAtLeast(1)
            val ref = fraudEngine.generateReferenceId("REF")
            val dayKey = fraudEngine.todayKey()

            dao.updateUser(
                user.copy(
                    referredByCode = code,
                    coinsBalance = user.coinsBalance + coins,
                    lifetimeEarnedCoins = user.lifetimeEarnedCoins + coins
                )
            )
            dao.insertReferral(
                ReferralRecordEntity(
                    userId = uid,
                    appliedCode = code,
                    rewardCoins = coins,
                    status = if (backendSyncMode == BackendSyncMode.BACKEND_CONFIGURED) "PENDING_VERIFICATION" else "LOCAL_RECORDED"
                )
            )
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = uid,
                    type = TransactionType.REFERRAL_BONUS.key,
                    sourceLabel = "Referral: $code",
                    coinsDelta = coins,
                    bdtEquivalent = bdt,
                    description = "Welcome bonus (requires server check for live payout)",
                    status = TransactionStatus.PENDING_VERIFICATION.key,
                    referenceId = ref,
                    dayKey = dayKey
                )
            )
            RewardClaimOutcome(
                granted = true,
                coinsEarned = coins,
                messageEn = "Referral code $code applied! +$coins coins pending verification.",
                messageBn = "রেফারেল কোড $code গৃহীত! +$coins কয়েন যাচাইয়ের অপেক্ষায়।"
            )
        }

    suspend fun requestWithdrawal(
        uid: String,
        method: PaymentMethod,
        rawAccountNumber: String,
        bdtAmountInput: Double,
        idempotencyKey: String = "",
        bearerIdToken: String = ""
    ): Result<WithdrawalRequestEntity> = walletMutex.withLock {
        val effectiveStatus = getEffectiveAccountStatus(uid)
        val user = dao.getUser(uid) ?: return@withLock Result.failure(IllegalStateException("User not found"))
        if (effectiveStatus != AccountStatus.ACTIVE) {
            return@withLock Result.failure(IllegalStateException("Your account is restricted and cannot withdraw."))
        }
        if (!bdtAmountInput.isFinite() || bdtAmountInput <= 0.0) {
            return@withLock Result.failure(IllegalArgumentException("Enter a valid withdrawal amount."))
        }
        val config = dao.getRewardConfig() ?: RewardConfigEntity()
        if (!fraudEngine.validateBangladeshiWalletNumber(method.id, rawAccountNumber)) {
            return@withLock Result.failure(IllegalArgumentException("Enter a valid ${method.displayName} number (e.g. ${method.hintDigits})."))
        }
        val coinsPerBdt = config.coinsPerBdt.coerceAtLeast(1)
        val minCoinsRequired = config.minWithdrawalBdt.toLong() * coinsPerBdt
        val safeBdtAmount = ((bdtAmountInput * 100.0).roundToLong()) / 100.0
        val coinsNeeded = (safeBdtAmount * coinsPerBdt).roundToLong()
        if (safeBdtAmount < config.minWithdrawalBdt.toDouble() || coinsNeeded < minCoinsRequired) {
            return@withLock Result.failure(IllegalArgumentException("Minimum withdrawal is ৳${config.minWithdrawalBdt} BDT."))
        }

        // ZERO FAKE PAYOUTS: Local Room SQLite is NEVER authoritative for real money withdrawals.
        // Without a live HTTPS backend & verified Merchant API, fail closed without deducting coins.
        val api = backendClient.api
            ?: return@withLock Result.failure(
                IllegalStateException(
                    "Pending Setup: Live payout backend and ${method.displayName} Merchant API are not connected yet. No coins were deducted."
                )
            )
        if (bearerIdToken.isBlank()) {
            return@withLock Result.failure(
                IllegalStateException("Valid Firebase sign-in token is required to submit a withdrawal to the server.")
            )
        }
        val safeIdempotencyKey = idempotencyKey.trim().ifBlank {
            "wd-${java.util.UUID.randomUUID()}"
        }

        val cleanAccount = rawAccountNumber.filter { it.isDigit() }
        val ref = fraudEngine.generateReferenceId("WD")
        val dayKey = fraudEngine.todayKey()

        val serverRes = try {
            api.submitPayoutRequest(
                payload = PayoutRequestPayload(
                    userId = uid,
                    method = method.id,
                    accountNumber = cleanAccount,
                    coinsRequested = coinsNeeded,
                    bdtAmount = safeBdtAmount,
                    referenceId = ref,
                    idempotencyKey = safeIdempotencyKey
                ),
                bearerToken = "Bearer $bearerIdToken",
                idempotencyKey = safeIdempotencyKey
            )
        } catch (e: Exception) {
            return@withLock Result.failure(
                IllegalStateException("Server withdrawal failed (${e.localizedMessage ?: "network error"}). No local coins were deducted.")
            )
        }
        if (!serverRes.accepted) {
            return@withLock Result.failure(
                IllegalStateException(serverRes.message.ifBlank { "Server rejected the withdrawal request." })
            )
        }

        val resolvedRef = serverRes.providerReference?.takeIf { it.isNotBlank() } ?: ref
        val resolvedStatus = when (serverRes.status.uppercase(Locale.US)) {
            WithdrawalStatus.PENDING_SETUP.key -> WithdrawalStatus.PENDING_SETUP.key
            WithdrawalStatus.PENDING_VERIFICATION.key -> WithdrawalStatus.PENDING_VERIFICATION.key
            else -> WithdrawalStatus.PENDING_SETUP.key
        }
        val resolvedMode = serverRes.payoutMode.ifBlank { "PENDING_SETUP" }

        val request = WithdrawalRequestEntity(
            userId = uid,
            userHandle = user.handle,
            method = method.id,
            accountNumber = cleanAccount,
            coinsRequested = coinsNeeded,
            bdtAmount = safeBdtAmount,
            status = resolvedStatus,
            adminNote = serverRes.message.ifBlank {
                "Saved on server ($resolvedStatus) — no payout has been sent yet."
            },
            trxId = "",
            referenceId = resolvedRef,
            verificationMode = resolvedMode
        )
        val reqId = dao.insertWithdrawal(request)
        if (!serverRes.duplicate) {
            dao.updateUser(
                user.copy(
                    coinsBalance = (user.coinsBalance - coinsNeeded).coerceAtLeast(0L),
                    pendingCoins = user.pendingCoins + coinsNeeded
                )
            )
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = uid,
                    type = TransactionType.WITHDRAWAL_REQUEST.key,
                    sourceLabel = "${method.displayName} ••••${cleanAccount.takeLast(4)}",
                    coinsDelta = -coinsNeeded,
                    bdtEquivalent = safeBdtAmount,
                    description = request.adminNote,
                    status = resolvedStatus,
                    referenceId = resolvedRef,
                    dayKey = dayKey
                )
            )
        }
        Result.success(request.copy(id = reqId))
    }

    // --- Admin Actions ---

    suspend fun adminReviewWithdrawal(
        withdrawalId: Long,
        approve: Boolean,
        note: String,
        trxId: String = ""
    ): Result<Unit> = walletMutex.withLock {
        val req = dao.getWithdrawal(withdrawalId)
            ?: return@withLock Result.failure(IllegalStateException("Withdrawal request not found."))
        if (req.status != WithdrawalStatus.PENDING_VERIFICATION.key &&
            req.status != WithdrawalStatus.PENDING_SETUP.key
        ) {
            return@withLock Result.failure(IllegalStateException("Withdrawal already processed."))
        }
        val user = dao.getUser(req.userId)
            ?: return@withLock Result.failure(IllegalStateException("User not found."))
        val cleanTrx = trxId.trim().uppercase()
        if (approve) {
            if (!fraudEngine.validateTrxId(cleanTrx)) {
                return@withLock Result.failure(
                    IllegalArgumentException("অনুমোদনের জন্য ৬-২৪ অক্ষরের সঠিক TrxID লিখুন। / Enter a valid 6-24 character TrxID.")
                )
            }
            if (dao.countApprovedByTrxId(cleanTrx) > 0) {
                return@withLock Result.failure(
                    IllegalArgumentException("এই TrxID ইতিমধ্যেই অন্য একটি উত্তোলনে ব্যবহৃত হয়েছে। / Duplicate TrxID.")
                )
            }
        }
        val nextStatus = if (approve) WithdrawalStatus.APPROVED.key else WithdrawalStatus.REJECTED.key
        dao.updateWithdrawal(
            req.copy(
                status = nextStatus,
                trxId = if (approve) cleanTrx else "",
                adminNote = note.trim().take(200).ifBlank {
                    if (approve) "TrxID $cleanTrx verified in admin console."
                    else "Rejected — coins refunded to wallet."
                },
                updatedAt = System.currentTimeMillis()
            )
        )
        if (approve) {
            dao.updateUser(
                user.copy(pendingCoins = (user.pendingCoins - req.coinsRequested).coerceAtLeast(0L))
            )
            dao.updateWithdrawalTransactionStatus(
                referenceId = req.referenceId,
                status = TransactionStatus.APPROVED.key,
                description = "Withdrawal approved (TrxID: $cleanTrx)"
            )
        } else {
            dao.updateUser(
                user.copy(
                    coinsBalance = user.coinsBalance + req.coinsRequested,
                    pendingCoins = (user.pendingCoins - req.coinsRequested).coerceAtLeast(0L)
                )
            )
            dao.updateWithdrawalTransactionStatus(
                referenceId = req.referenceId,
                status = TransactionStatus.REJECTED.key,
                description = "Withdrawal rejected — coins refunded"
            )
            dao.insertTransaction(
                WalletTransactionEntity(
                    userId = req.userId,
                    type = TransactionType.WITHDRAWAL_REFUND.key,
                    sourceLabel = "Refund ${req.referenceId}",
                    coinsDelta = req.coinsRequested,
                    bdtEquivalent = req.bdtAmount,
                    description = "Withdrawal rejected — coins refunded",
                    status = TransactionStatus.REJECTED.key,
                    referenceId = fraudEngine.generateReferenceId("RFD"),
                    dayKey = fraudEngine.todayKey()
                )
            )
        }
        Result.success(Unit)
    }

    suspend fun adminToggleVideoRewardEligibility(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        dao.updateVideo(video.copy(isEligibleForReward = !video.isEligibleForReward))
    }

    suspend fun adminToggleVideoStatus(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        val next = if (video.status == VideoStatus.ACTIVE.key) VideoStatus.HIDDEN.key else VideoStatus.ACTIVE.key
        dao.updateVideo(video.copy(status = next))
    }

    suspend fun adminDeleteVideo(videoId: Long) {
        dao.deleteVideoById(videoId)
    }

    suspend fun adminApproveReviewPost(videoId: Long) {
        val video = dao.getVideo(videoId) ?: return
        val config = dao.getRewardConfig() ?: RewardConfigEntity()
        val isPublic = video.visibility == VideoVisibility.PUBLIC.key
        dao.updateVideo(
            video.copy(
                moderationStatus = ModerationStatus.APPROVED.key,
                moderationReason = "",
                status = VideoStatus.ACTIVE.key,
                isEligibleForReward = isPublic && video.mediaType == MediaType.VIDEO.key,
                rewardCoins = if (isPublic && video.mediaType == MediaType.VIDEO.key) config.videoRewardCoins else 0
            )
        )
    }

    suspend fun adminBlockReviewPost(videoId: Long, reason: String) {
        val video = dao.getVideo(videoId) ?: return
        dao.updateVideo(
            video.copy(
                moderationStatus = ModerationStatus.BLOCKED.key,
                moderationReason = reason.ifBlank { "Rejected by Admin safety review" },
                status = VideoStatus.HIDDEN.key,
                isEligibleForReward = false
            )
        )
        val creator = dao.getUser(video.creatorId) ?: return
        val nextStrikes = creator.strikeCount + 1
        val nextStatus = if (creator.accountStatus == AccountStatus.PERMANENTLY_BANNED.key) {
            AccountStatus.PERMANENTLY_BANNED
        } else {
            AccountStatus.TEMP_SUSPENDED
        }
        dao.updateUser(
            creator.copy(
                strikeCount = nextStrikes,
                accountStatus = nextStatus.key,
                isSuspended = true,
                suspendedUntilMs = if (nextStatus == AccountStatus.TEMP_SUSPENDED) System.currentTimeMillis() + TEMP_SUSPENSION_MS else 0L,
                statusReason = reason.ifBlank { "Content rejected by Admin review" }
            )
        )
    }

    suspend fun adminResolveAppeal(appealId: Long, accept: Boolean, adminNote: String) {
        val appeal = dao.getAppeal(appealId) ?: return
        if (appeal.status != AppealStatus.PENDING.key) return
        val nextAppealStatus = if (accept) AppealStatus.ACCEPTED.key else AppealStatus.REJECTED.key
        dao.updateAppeal(
            appeal.copy(
                status = nextAppealStatus,
                adminNote = adminNote.ifBlank {
                    if (accept) "Appeal accepted — restored." else "Appeal rejected after review."
                },
                updatedAt = System.currentTimeMillis()
            )
        )
        if (accept) {
            appeal.postId?.let { pid ->
                val post = dao.getVideo(pid)
                if (post != null && !post.videoUri.isNullOrBlank()) {
                    adminApproveReviewPost(pid)
                } else if (post != null) {
                    dao.updateVideo(post.copy(moderationStatus = ModerationStatus.APPROVED.key, moderationReason = ""))
                }
            }
            val user = dao.getUser(appeal.userId) ?: return
            dao.updateUser(
                user.copy(
                    accountStatus = AccountStatus.ACTIVE.key,
                    isSuspended = false,
                    suspendedUntilMs = 0L,
                    statusReason = "",
                    strikeCount = (user.strikeCount - 1).coerceAtLeast(0)
                )
            )
        }
    }

    suspend fun adminSetAccountStatus(uid: String, target: AccountStatus, reason: String) {
        val user = dao.getUser(uid) ?: return
        val suspended = target != AccountStatus.ACTIVE
        val until = if (target == AccountStatus.TEMP_SUSPENDED) System.currentTimeMillis() + TEMP_SUSPENSION_MS else 0L
        dao.updateUser(
            user.copy(
                accountStatus = target.key,
                isSuspended = suspended,
                suspendedUntilMs = until,
                statusReason = if (suspended) reason.ifBlank { "Updated by Admin" } else ""
            )
        )
    }

    suspend fun adminToggleUserSuspension(uid: String) {
        val user = dao.getUser(uid) ?: return
        val next = if (user.isSuspended) AccountStatus.ACTIVE else AccountStatus.TEMP_SUSPENDED
        adminSetAccountStatus(uid, next, if (next == AccountStatus.TEMP_SUSPENDED) "Temporarily suspended by Admin" else "")
    }

    suspend fun adminUpdateRewardConfig(config: RewardConfigEntity) {
        dao.upsertRewardConfig(
            config.copy(
                id = 1,
                coinsPerBdt = config.coinsPerBdt.coerceIn(1, 10_000),
                minWithdrawalBdt = config.minWithdrawalBdt.coerceIn(10, 50_000),
                videoWatchSeconds = config.videoWatchSeconds.coerceIn(5, 120),
                videoRewardCoins = config.videoRewardCoins.coerceIn(1, 1000),
                adRewardCoins = config.adRewardCoins.coerceIn(1, 1000),
                dailyLoginBaseCoins = config.dailyLoginBaseCoins.coerceIn(1, 1000),
                referralRewardCoins = config.referralRewardCoins.coerceIn(1, 5000),
                dailyVideoRewardCap = config.dailyVideoRewardCap.coerceIn(1, 500),
                dailyAdRewardCap = config.dailyAdRewardCap.coerceIn(1, 200),
                rewardCooldownSeconds = config.rewardCooldownSeconds.coerceIn(3, 600),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun verifyWithOptionalBackend(
        uid: String,
        source: String,
        refId: String,
        watchSec: Int,
        videoId: Long?
    ): TransactionStatus {
        val api = backendClient.api ?: return TransactionStatus.RECORDED_LOCAL
        return try {
            val deviceId = prefs.getOrCreateDeviceInstallId()
            val response = api.verifyReward(
                VerifyRewardPayload(
                    userId = uid,
                    deviceId = deviceId,
                    source = source,
                    referenceId = refId,
                    watchDurationSec = watchSec,
                    videoId = videoId
                )
            )
            if (response.verified) TransactionStatus.APPROVED else TransactionStatus.BLOCKED_FRAUD
        } catch (_: Exception) {
            TransactionStatus.PENDING_VERIFICATION
        }
    }

    private suspend fun logFraud(
        uid: String,
        eventType: String,
        severity: FraudSeverity,
        detail: String,
        riskScore: Int
    ) {
        dao.insertFraudLog(
            FraudLogEntity(
                userId = uid,
                eventType = eventType,
                severity = severity.key,
                detail = detail,
                riskScore = riskScore
            )
        )
    }

    private fun yesterdayKey(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    companion object {
        const val TEMP_SUSPENSION_MS = 24L * 60L * 60L * 1000L // 24 hours
        const val CLOUD_POST_PREFIX = "cloud:"

        fun extractCloudPostId(posterKey: String): String? =
            if (posterKey.startsWith(CLOUD_POST_PREFIX)) {
                posterKey.removePrefix(CLOUD_POST_PREFIX).takeIf { it.isNotBlank() }
            } else {
                null
            }
    }
}
