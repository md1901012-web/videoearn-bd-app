package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoEarnDao {

    // User profile
    @Query("SELECT * FROM user_profile WHERE uid = :uid LIMIT 1")
    fun observeUser(uid: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profile WHERE uid = :uid LIMIT 1")
    suspend fun getUser(uid: String): UserProfileEntity?

    @Query("SELECT * FROM user_profile ORDER BY createdAt DESC")
    fun observeAllUsers(): Flow<List<UserProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserProfileEntity)

    @Update
    suspend fun updateUser(user: UserProfileEntity)

    // Creators
    @Query("SELECT * FROM creators ORDER BY displayName ASC")
    fun observeCreators(): Flow<List<CreatorEntity>>

    @Query("SELECT * FROM creators WHERE id = :id LIMIT 1")
    suspend fun getCreator(id: String): CreatorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCreators(creators: List<CreatorEntity>)

    @Update
    suspend fun updateCreator(creator: CreatorEntity)

    @Query("SELECT COUNT(*) FROM creators WHERE isFollowed = 1")
    fun observeFollowingCount(): Flow<Int>

    // Videos
    @Query("SELECT * FROM video_posts WHERE status = 'ACTIVE' AND moderationStatus = 'APPROVED' AND (visibility = 'PUBLIC' OR creatorId = :viewerUid) ORDER BY createdAt DESC")
    fun observeFeedVideos(viewerUid: String): Flow<List<VideoPostEntity>>

    @Query("SELECT * FROM video_posts WHERE status = 'ACTIVE' AND visibility = 'PUBLIC' AND moderationStatus = 'APPROVED' ORDER BY createdAt DESC")
    fun observePublicVideos(): Flow<List<VideoPostEntity>>

    @Query("SELECT * FROM video_posts WHERE moderationStatus = 'PENDING_REVIEW' ORDER BY createdAt DESC")
    fun observePendingReviewVideos(): Flow<List<VideoPostEntity>>

    @Query("SELECT * FROM video_posts ORDER BY createdAt DESC")
    fun observeAllVideos(): Flow<List<VideoPostEntity>>

    @Query("SELECT * FROM video_posts WHERE id = :videoId LIMIT 1")
    suspend fun getVideo(videoId: Long): VideoPostEntity?

    @Query("SELECT * FROM video_posts WHERE posterKey = :posterKey LIMIT 1")
    suspend fun getVideoByPosterKey(posterKey: String): VideoPostEntity?

    @Query("SELECT * FROM video_posts WHERE videoUri = :videoUri ORDER BY id DESC LIMIT 1")
    suspend fun getVideoByUri(videoUri: String): VideoPostEntity?

    @Query("SELECT * FROM video_posts WHERE posterKey LIKE 'cloud:%'")
    suspend fun getCloudCachedVideos(): List<VideoPostEntity>

    @Query("SELECT COUNT(*) FROM video_posts")
    suspend fun getVideoCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoPostEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoPostEntity>)

    @Update
    suspend fun updateVideo(video: VideoPostEntity)

    @Query("DELETE FROM video_posts WHERE id = :videoId")
    suspend fun deleteVideoById(videoId: Long)

    // Comments
    @Query("SELECT * FROM video_comments WHERE videoId = :videoId ORDER BY createdAt DESC")
    fun observeComments(videoId: Long): Flow<List<VideoCommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComment(comment: VideoCommentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertComments(comments: List<VideoCommentEntity>)

    // Wallet Transactions
    @Query("SELECT * FROM wallet_transactions WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeTransactions(userId: String): Flow<List<WalletTransactionEntity>>

    @Query("SELECT COALESCE(SUM(coinsDelta), 0) FROM wallet_transactions WHERE userId = :userId AND dayKey = :dayKey AND coinsDelta > 0 AND type != 'WITHDRAWAL_REFUND' AND type != 'AD_REWARD'")
    fun observeTodayEarnedCoins(userId: String, dayKey: String): Flow<Long>

    @Query("SELECT COALESCE(SUM(coinsDelta), 0) FROM wallet_transactions WHERE userId = :userId AND type = 'AD_REWARD' AND status != 'BLOCKED_FRAUD'")
    fun observeTotalNonCashAdPoints(userId: String): Flow<Long>

    @Query("SELECT COUNT(*) FROM wallet_transactions WHERE referenceId = :referenceId")
    suspend fun countTransactionByReferenceId(referenceId: String): Int

    @Query("SELECT COUNT(*) FROM wallet_transactions WHERE userId = :userId AND dayKey = :dayKey AND type = :type AND status != 'BLOCKED_FRAUD'")
    fun observeTodayRewardCountByType(userId: String, dayKey: String, type: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM wallet_transactions WHERE userId = :userId AND dayKey = :dayKey AND type = :type AND status != 'BLOCKED_FRAUD'")
    suspend fun getTodayRewardCountByType(userId: String, dayKey: String, type: String): Int

    @Query("SELECT MAX(createdAt) FROM wallet_transactions WHERE userId = :userId AND coinsDelta > 0 AND type IN ('VIDEO_REWARD', 'AD_REWARD')")
    suspend fun getLastRewardTimestamp(userId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: WalletTransactionEntity)

    @Query("UPDATE wallet_transactions SET status = :status, description = :description WHERE referenceId = :referenceId AND type = 'WITHDRAWAL_REQUEST'")
    suspend fun updateWithdrawalTransactionStatus(referenceId: String, status: String, description: String)

    // Withdrawals
    @Query("SELECT * FROM withdrawal_requests WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeUserWithdrawals(userId: String): Flow<List<WithdrawalRequestEntity>>

    @Query("SELECT * FROM withdrawal_requests ORDER BY createdAt DESC")
    fun observeAllWithdrawals(): Flow<List<WithdrawalRequestEntity>>

    @Query("SELECT * FROM withdrawal_requests WHERE id = :id LIMIT 1")
    suspend fun getWithdrawal(id: Long): WithdrawalRequestEntity?

    @Query("SELECT COUNT(*) FROM withdrawal_requests WHERE trxId = :trxId AND status = 'APPROVED'")
    suspend fun countApprovedByTrxId(trxId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWithdrawal(req: WithdrawalRequestEntity): Long

    @Update
    suspend fun updateWithdrawal(req: WithdrawalRequestEntity)

    // Reward Config
    @Query("SELECT * FROM reward_config WHERE id = 1 LIMIT 1")
    fun observeRewardConfig(): Flow<RewardConfigEntity?>

    @Query("SELECT * FROM reward_config WHERE id = 1 LIMIT 1")
    suspend fun getRewardConfig(): RewardConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRewardConfig(config: RewardConfigEntity)

    // Fraud Logs
    @Query("SELECT * FROM fraud_logs ORDER BY createdAt DESC LIMIT 100")
    fun observeFraudLogs(): Flow<List<FraudLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFraudLog(log: FraudLogEntity)

    // Watched Rewards
    @Query("SELECT COUNT(*) FROM watched_rewards WHERE userId = :userId AND videoId = :videoId AND dayKey = :dayKey")
    suspend fun countVideoRewardedToday(userId: String, videoId: Long, dayKey: String): Int

    @Query("SELECT videoId FROM watched_rewards WHERE userId = :userId AND dayKey = :dayKey")
    fun observeRewardedVideoIdsToday(userId: String, dayKey: String): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchedReward(record: WatchedRewardEntity)

    // Referrals
    @Query("SELECT * FROM referrals WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeReferrals(userId: String): Flow<List<ReferralRecordEntity>>

    @Query("SELECT COUNT(*) FROM referrals WHERE userId = :userId AND appliedCode = :code")
    suspend fun countAppliedReferralCode(userId: String, code: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReferral(referral: ReferralRecordEntity)

    // Appeals
    @Query("SELECT * FROM content_appeals ORDER BY createdAt DESC")
    fun observeAllAppeals(): Flow<List<ContentAppealEntity>>

    @Query("SELECT * FROM content_appeals WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeUserAppeals(userId: String): Flow<List<ContentAppealEntity>>

    @Query("SELECT * FROM content_appeals WHERE id = :id LIMIT 1")
    suspend fun getAppeal(id: Long): ContentAppealEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAppeal(appeal: ContentAppealEntity): Long

    @Update
    suspend fun updateAppeal(appeal: ContentAppealEntity)
}
