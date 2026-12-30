package com.example.viewmodel

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.ads.AdNetworkManager
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.data.cloud.CloudVideoPost
import com.example.data.cloud.FirebaseCloudSyncRepository
import com.example.data.local.ContentAppealEntity
import com.example.data.local.CreatorEntity
import com.example.data.local.FraudLogEntity
import com.example.data.local.ReferralRecordEntity
import com.example.data.local.RewardConfigEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.VideoCommentEntity
import com.example.data.local.VideoPostEntity
import com.example.data.local.WalletTransactionEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AdState
import com.example.data.model.AppealTargetType
import com.example.data.model.AppLanguage
import com.example.data.model.BackendSyncMode
import com.example.data.model.MediaType
import com.example.data.model.ModerationStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.ThemeMode
import com.example.data.model.UploadErrorCode
import com.example.data.model.UploadStorageMode
import com.example.data.model.VideoUploadState
import com.example.data.model.VideoVisibility
import com.example.data.model.WalletSummary
import com.example.data.repository.VideoEarnRepository
import com.example.data.upload.CloudinaryReadiness
import com.example.data.upload.VideoUploadException
import com.example.data.upload.VideoUploadManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppTab {
    data object Feed : AppTab
    data object Wallet : AppTab
    data object Upload : AppTab
    data object Referrals : AppTab
    data object Profile : AppTab
}

sealed interface OverlayScreen {
    data object None : OverlayScreen
    data object Withdraw : OverlayScreen
    data object Admin : OverlayScreen
}

data class WithdrawalSubmitFeedback(
    val success: Boolean,
    val message: String,
    val referenceId: String? = null
)

enum class AdminAccessStatus { CHECKING, DENIED, AUTHORIZED }

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: VideoEarnRepository,
    private val adManager: AdNetworkManager,
    private val uploadManager: VideoUploadManager,
    private val cloudSync: FirebaseCloudSyncRepository? = null,
    val authUid: String? = null,
    val authDisplayName: String? = null,
    val authEmail: String? = null,
    val authPhoneNumber: String? = null,
    val authPhotoUrl: String? = null,
    val authProvider: AuthProviderKind = AuthProviderKind.GOOGLE,
    private val adminClaimVerifier: (suspend (forceRefresh: Boolean) -> Result<Boolean>)? = null
) : ViewModel() {

    private val _adminAccessStatus = MutableStateFlow(AdminAccessStatus.DENIED)
    val adminAccessStatus: StateFlow<AdminAccessStatus> = _adminAccessStatus.asStateFlow()
    val isAdminAuthorized: StateFlow<Boolean> = _adminAccessStatus
        .map { it == AdminAccessStatus.AUTHORIZED }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _activeUid = MutableStateFlow<String?>(null)
    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()
    private var cloudPostsObserverJob: Job? = null
    private var cloudFollowingObserverJob: Job? = null
    private val viewedVideoIdsThisSession = mutableSetOf<Long>()

    private val _needsProfileSetup = MutableStateFlow(false)
    val needsProfileSetup: StateFlow<Boolean> = _needsProfileSetup.asStateFlow()

    private val _isProfileSaving = MutableStateFlow(false)
    val isProfileSaving: StateFlow<Boolean> = _isProfileSaving.asStateFlow()

    private val _profileSaveError = MutableStateFlow<String?>(null)
    val profileSaveError: StateFlow<String?> = _profileSaveError.asStateFlow()

    fun clearProfileSaveError() {
        _profileSaveError.value = null
    }

    private val _followedCloudIds = MutableStateFlow<Set<String>>(emptySet())
    val followedCloudIds: StateFlow<Set<String>> = _followedCloudIds.asStateFlow()

    private val _selectedTab = MutableStateFlow<AppTab>(AppTab.Feed)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _overlayScreen = MutableStateFlow<OverlayScreen>(OverlayScreen.None)
    val overlayScreen: StateFlow<OverlayScreen> = _overlayScreen.asStateFlow()

    private val _activeCommentVideoId = MutableStateFlow<Long?>(null)
    val activeCommentVideoId: StateFlow<Long?> = _activeCommentVideoId.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _withdrawalFeedback = MutableStateFlow<WithdrawalSubmitFeedback?>(null)
    val withdrawalFeedback: StateFlow<WithdrawalSubmitFeedback?> = _withdrawalFeedback.asStateFlow()

    private val _pickedUploadVideoUri = MutableStateFlow<Uri?>(null)
    val pickedUploadVideoUri: StateFlow<Uri?> = _pickedUploadVideoUri.asStateFlow()

    private val _pickedMediaType = MutableStateFlow(MediaType.VIDEO)
    val pickedMediaType: StateFlow<MediaType> = _pickedMediaType.asStateFlow()

    private val _uploadState = MutableStateFlow<VideoUploadState>(VideoUploadState.Idle)
    val uploadState: StateFlow<VideoUploadState> = _uploadState.asStateFlow()

    val isCloudinaryConfigured: Boolean get() = uploadManager.isCloudinaryConfigured
    val cloudinaryReadiness: CloudinaryReadiness get() = uploadManager.checkCloudinaryReadiness()
    val adState: StateFlow<AdState> = adManager.adState
    val isUsingTestAdUnit: Boolean = adManager.isUsingTestAdUnit
    val backendSyncMode: BackendSyncMode = repository.backendSyncMode

    val language: StateFlow<AppLanguage> = repository.prefs.language
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.ENGLISH)

    val themeMode: StateFlow<ThemeMode> = repository.prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.DARK)

    val userProfile: StateFlow<UserProfileEntity?> = _activeUid
        .filterNotNull()
        .flatMapLatest { repository.observeUser(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val profileAvatarUri: StateFlow<String> = _activeUid
        .filterNotNull()
        .flatMapLatest { uid ->
            repository.prefs.observeAvatarUri(uid).map { local ->
                local.ifBlank { authPhotoUrl.orEmpty() }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), authPhotoUrl.orEmpty())

    val rewardConfig: StateFlow<RewardConfigEntity> = repository.observeRewardConfig()
        .combine(_activeUid) { cfg, _ -> cfg ?: RewardConfigEntity() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), RewardConfigEntity())

    val activeVideos: StateFlow<List<VideoPostEntity>> = repository.observePublicFeedVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allVideos: StateFlow<List<VideoPostEntity>> = repository.observeAllVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingReviewVideos: StateFlow<List<VideoPostEntity>> = repository.observePendingReviewVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allAppeals: StateFlow<List<ContentAppealEntity>> = repository.observeAllAppeals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userAppeals: StateFlow<List<ContentAppealEntity>> = _activeUid
        .filterNotNull()
        .flatMapLatest { repository.observeUserAppeals(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val creators: StateFlow<List<CreatorEntity>> = repository.observeCreators()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val followingCount: StateFlow<Int> = combine(
        repository.observeFollowingCount(),
        _followedCloudIds
    ) { localCount, cloudIds ->
        localCount + cloudIds.size
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val transactions: StateFlow<List<WalletTransactionEntity>> = _activeUid
        .filterNotNull()
        .flatMapLatest { repository.observeTransactions(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userWithdrawals: StateFlow<List<WithdrawalRequestEntity>> = _activeUid
        .filterNotNull()
        .flatMapLatest { repository.observeUserWithdrawals(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allWithdrawals: StateFlow<List<WithdrawalRequestEntity>> = repository.observeAllWithdrawals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val allUsers: StateFlow<List<UserProfileEntity>> = repository.observeAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val fraudLogs: StateFlow<List<FraudLogEntity>> = repository.observeFraudLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val referrals: StateFlow<List<ReferralRecordEntity>> = _activeUid
        .filterNotNull()
        .flatMapLatest { repository.observeReferrals(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val rewardedVideoIdsToday: StateFlow<Set<Long>> = _activeUid
        .filterNotNull()
        .flatMapLatest { uid ->
            repository.observeRewardedVideoIdsToday(uid)
        }
        .combine(_activeUid) { list, _ -> list.toSet() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptySet())

    val activeComments: StateFlow<List<VideoCommentEntity>> = _activeCommentVideoId
        .flatMapLatest { id ->
            if (id == null) {
                MutableStateFlow(emptyList())
            } else {
                flow {
                    val video = repository.getVideo(id)
                    val cloudId = video?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
                    if (cloudId != null && cloudSync != null) {
                        cloudSync.observeComments(cloudId)
                            .map { list ->
                                list.mapIndexed { idx, c ->
                                    VideoCommentEntity(
                                        id = (c.id.hashCode().toLong() and 0x7FFFFFFFL) + idx + 1L,
                                        videoId = id,
                                        authorName = c.authorName.ifBlank { "Creator BD" },
                                        authorHandle = c.authorHandle.ifBlank { "@creator" },
                                        text = c.text,
                                        createdAt = c.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                                    )
                                }
                            }
                            .catch { error ->
                                val fsErr = extractFirestoreException(error)
                                if (fsErr == null && error is CancellationException) throw error
                                emit(emptyList())
                            }
                            .collect { emit(it) }
                    } else {
                        repository.observeComments(id).collect { emit(it) }
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val walletSummary: StateFlow<WalletSummary> = combine(
        userProfile,
        rewardConfig,
        _activeUid.filterNotNull().flatMapLatest { repository.observeTodayEarnedCoins(it) },
        _activeUid.filterNotNull().flatMapLatest { repository.observeTodayVideoRewardsCount(it) },
        _activeUid.filterNotNull().flatMapLatest { repository.observeTodayAdRewardsCount(it) }
    ) { user, config, todayCoins, todayVideos, todayAds ->
        val todayKey = repository.fraudEngine.todayKey()
        WalletSummary(
            totalCoins = user?.coinsBalance ?: 0L,
            pendingCoins = user?.pendingCoins ?: 0L,
            todayCoins = todayCoins,
            lifetimeEarnedCoins = user?.lifetimeEarnedCoins ?: 0L,
            coinsPerBdt = config.coinsPerBdt,
            minWithdrawalBdt = config.minWithdrawalBdt,
            todayVideosRewarded = todayVideos,
            dailyVideoCap = config.dailyVideoRewardCap,
            todayAdsRewarded = todayAds,
            dailyAdCap = config.dailyAdRewardCap,
            streakDays = user?.streakDays ?: 0,
            canClaimDailyBonus = user?.lastLoginBonusDay != todayKey
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), WalletSummary())

    val isAdUnitPendingSetup: Boolean get() = adManager.isPendingSetup

    val separatedEarnings: StateFlow<com.example.data.model.SeparatedEarningsSummary> =
        _activeUid.filterNotNull()
            .flatMapLatest { repository.observeTotalNonCashAdPoints(it) }
            .map { nonCashPts ->
                com.example.data.model.SeparatedEarningsSummary(
                    viewerNonCashPoints = nonCashPts,
                    creatorAvailablePaisa = 0L,
                    creatorPendingPaisa = 0L,
                    creatorMode = "PENDING_SETUP",
                    ownerVerifiedRevenuePaisa = 0L,
                    ownerCreatorPoolPaisa = 0L,
                    ownerNetPaisa = 0L,
                    ownerMode = "PENDING_SETUP"
                )
            }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                com.example.data.model.SeparatedEarningsSummary()
            )

    init {
        refreshAdminAccess(forceRefresh = false)
        viewModelScope.launch {
            val contactHint = authEmail?.takeIf { it.isNotBlank() } ?: authPhoneNumber.orEmpty()
            val uid = if (!authUid.isNullOrBlank()) {
                repository.ensureSeededForAuthUser(
                    firebaseUid = authUid,
                    displayName = authDisplayName.orEmpty(),
                    email = contactHint
                )
            } else {
                repository.ensureSeeded()
            }
            _activeUid.value = uid
            val setupDoneLocal = repository.prefs.isProfileSetupComplete(uid)
            val nonce = repository.fraudEngine.generateReferenceId("AD")
            adManager.loadRewardedAd(uid, nonce)

            val sync = cloudSync
            if (sync != null && !authUid.isNullOrBlank()) {
                val upsertResult = sync.upsertSignedInUser(
                    displayName = authDisplayName.orEmpty().ifBlank { "Creator BD" },
                    handle = buildHandle(contactHint, authUid),
                    avatarUrl = authPhotoUrl.orEmpty()
                )
                upsertResult.onSuccess { existedAlready ->
                    if (existedAlready) {
                        // Hydrate returning user's custom name, handle, bio & HTTPS photo across devices
                        sync.fetchUserProfile(authUid).onSuccess { cloudUser ->
                            if (cloudUser != null) {
                                repository.updateProfile(
                                    uid = uid,
                                    displayName = cloudUser.username.ifBlank { authDisplayName.orEmpty().ifBlank { "Creator BD" } },
                                    bio = cloudUser.bio,
                                    handle = cloudUser.handle.takeIf { it.isNotBlank() }
                                )
                                if (cloudUser.avatarUrl.startsWith("https://")) {
                                    repository.prefs.setAvatarUri(uid, cloudUser.avatarUrl)
                                }
                            }
                        }
                        if (!setupDoneLocal) {
                            repository.prefs.setProfileSetupComplete(uid, true)
                        }
                        _needsProfileSetup.value = false
                    } else {
                        _needsProfileSetup.value = !setupDoneLocal
                    }
                }.onFailure { err ->
                    _cloudSyncError.value = err.localizedMessage ?: "Cloud profile sync unavailable."
                    _needsProfileSetup.value = false
                }
                startCloudObservers(sync)
            }
        }
    }

    private fun buildHandle(contact: String?, uid: String): String {
        val raw = contact.orEmpty()
        val base = if (raw.contains("@")) {
            raw.substringBefore("@")
        } else {
            val digits = raw.filter { it.isDigit() }
            if (digits.length >= 4) "user_${digits.takeLast(4)}" else "creator_${uid.takeLast(4)}"
        }
            .lowercase()
            .filter { it.isLetterOrDigit() || it == '.' || it == '_' }
            .take(18)
            .ifBlank { "creator_${uid.takeLast(4)}" }
        return "@$base"
    }

    private fun extractFirestoreException(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    fun retryCloudSync() {
        val sync = cloudSync ?: return
        _cloudSyncError.value = null
        startCloudObservers(sync)
    }

    private fun startCloudObservers(sync: FirebaseCloudSyncRepository) {
        cloudPostsObserverJob?.cancel()
        cloudFollowingObserverJob?.cancel()
        cloudPostsObserverJob = viewModelScope.launch {
            combine(
                sync.observePublicPosts(),
                sync.observeMyPosts()
            ) { publicPosts, myPosts ->
                val merged = LinkedHashMap<String, CloudVideoPost>()
                for (post in publicPosts) if (post.id.isNotBlank()) merged[post.id] = post
                for (post in myPosts) if (post.id.isNotBlank()) merged[post.id] = post
                merged.values.toList()
            }
                .catch { error ->
                    val fsErr = extractFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                    _cloudSyncError.value = fsErr?.message ?: error.localizedMessage ?: "Cloud feed offline."
                }
                .collect { posts ->
                    _cloudSyncError.value = null
                    repository.syncCloudPostsToCache(posts)
                }
        }
        cloudFollowingObserverJob = viewModelScope.launch {
            sync.observeFollowingIds()
                .catch { error ->
                    val fsErr = extractFirestoreException(error)
                    if (fsErr == null && error is CancellationException) throw error
                }
                .collect { ids ->
                    _followedCloudIds.value = ids
                }
        }
    }

    fun selectTab(tab: AppTab) {
        _overlayScreen.value = OverlayScreen.None
        _selectedTab.value = tab
    }

    fun openWithdrawScreen() {
        _withdrawalFeedback.value = null
        _overlayScreen.value = OverlayScreen.Withdraw
    }

    /**
     * Checks server-signed Firebase ID token custom claim `admin == true`.
     * Fails closed whenever unauthenticated, offline without verifier, or claim is missing.
     * Local Room DB `user_profile.role` is NEVER consulted for authorization.
     */
    fun refreshAdminAccess(forceRefresh: Boolean = true, onVerified: ((Boolean) -> Unit)? = null) {
        viewModelScope.launch {
            val verifier = adminClaimVerifier ?: cloudSync?.let { sync ->
                { force: Boolean -> sync.verifyAdminCustomClaim(force) }
            }
            if (verifier == null || authUid.isNullOrBlank()) {
                _adminAccessStatus.value = AdminAccessStatus.DENIED
                if (_overlayScreen.value is OverlayScreen.Admin) {
                    _overlayScreen.value = OverlayScreen.None
                }
                onVerified?.invoke(false)
                return@launch
            }
            _adminAccessStatus.value = AdminAccessStatus.CHECKING
            val authorized = verifier(forceRefresh).getOrDefault(false)
            _adminAccessStatus.value = if (authorized) AdminAccessStatus.AUTHORIZED else AdminAccessStatus.DENIED
            if (!authorized && _overlayScreen.value is OverlayScreen.Admin) {
                _overlayScreen.value = OverlayScreen.None
            }
            onVerified?.invoke(authorized)
        }
    }

    private fun requireVerifiedAdmin(): Boolean {
        if (_adminAccessStatus.value == AdminAccessStatus.AUTHORIZED) return true
        _overlayScreen.value = OverlayScreen.None
        emitToast(
            if (language.value == AppLanguage.BENGALI)
                "অ্যাক্সেস নিষিদ্ধ: শুধুমাত্র সার্ভার-যাচাইকৃত Admin এই কাজটি করতে পারবেন।"
            else "Access denied: server-verified Admin claim required."
        )
        return false
    }

    fun openAdminConsole() {
        if (_adminAccessStatus.value != AdminAccessStatus.AUTHORIZED) {
            emitToast(
                if (language.value == AppLanguage.BENGALI)
                    "অ্যাক্সেস নিষিদ্ধ: Admin অনুমতি নেই।"
                else "Access denied: Admin privileges required."
            )
            return
        }
        refreshAdminAccess(forceRefresh = true) { verified ->
            if (verified) {
                _overlayScreen.value = OverlayScreen.Admin
            } else {
                _overlayScreen.value = OverlayScreen.None
                emitToast(
                    if (language.value == AppLanguage.BENGALI)
                        "অ্যাক্সেস বাতিল: Firebase Admin ক্লেইম যাচাই ব্যর্থ হয়েছে।"
                    else "Access denied: Firebase Admin claim verification failed."
                )
            }
        }
    }

    fun closeOverlay() {
        _overlayScreen.value = OverlayScreen.None
    }

    fun clearWithdrawalFeedback() {
        _withdrawalFeedback.value = null
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { repository.prefs.setLanguage(lang) }
    }

    fun toggleLanguage() {
        val next = if (language.value == AppLanguage.ENGLISH) AppLanguage.BENGALI else AppLanguage.ENGLISH
        setLanguage(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.prefs.setThemeMode(mode) }
    }

    fun openComments(videoId: Long) {
        _activeCommentVideoId.value = videoId
    }

    fun closeComments() {
        _activeCommentVideoId.value = null
    }

    fun toggleLike(videoId: Long) {
        viewModelScope.launch {
            val video = repository.getVideo(videoId)
            val cloudId = video?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
            if (cloudId != null && cloudSync != null) {
                cloudSync.toggleLike(cloudId)
                    .onSuccess { nowLiked ->
                        // Optimistically reflect local heart state while Firestore snapshot updates count
                        if (video.isLiked != nowLiked) {
                            repository.toggleLike(videoId)
                        }
                    }
                    .onFailure { emitToast("Cloud like failed: ${it.localizedMessage ?: "Try again"}") }
            } else {
                repository.toggleLike(videoId)
            }
        }
    }

    fun recordShare(videoId: Long) {
        viewModelScope.launch {
            repository.incrementShare(videoId)
            val cloudId = repository.getVideo(videoId)?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
            if (cloudId != null && cloudSync != null) {
                cloudSync.incrementShare(cloudId)
            }
        }
    }

    fun recordView(videoId: Long) {
        if (!viewedVideoIdsThisSession.add(videoId)) return
        viewModelScope.launch {
            repository.registerView(videoId)
            val cloudId = repository.getVideo(videoId)?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
            if (cloudId != null && cloudSync != null) {
                cloudSync.incrementView(cloudId)
            }
        }
    }

    fun toggleFollow(creatorId: String) {
        viewModelScope.launch {
            if (cloudSync != null && creatorId.isNotBlank() && creatorId != authUid && !creatorId.startsWith("cr_")) {
                cloudSync.toggleFollow(creatorId)
                    .onFailure { emitToast("Could not update follow status.") }
            } else {
                repository.toggleFollow(creatorId)
            }
        }
    }

    fun addComment(videoId: Long, text: String) {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            val video = repository.getVideo(videoId)
            val cloudId = video?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
            if (cloudId != null && cloudSync != null) {
                val user = userProfile.value
                cloudSync.addComment(
                    postId = cloudId,
                    authorName = user?.displayName ?: authDisplayName.orEmpty().ifBlank { "Creator BD" },
                    authorHandle = user?.handle ?: buildHandle(authEmail?.takeIf { it.isNotBlank() } ?: authPhoneNumber, uid),
                    text = text
                ).onFailure { emitToast(it.localizedMessage ?: "Failed to post comment") }
            } else {
                repository.addComment(uid, videoId, text)
                    .onFailure { emitToast(it.localizedMessage ?: "Failed to post comment") }
            }
        }
    }

    fun claimVideoReward(videoId: Long, watchedSeconds: Int) {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            val outcome = repository.claimVideoReward(uid, videoId, watchedSeconds)
            emitToast(if (language.value == AppLanguage.BENGALI) outcome.messageBn else outcome.messageEn)
        }
    }

    fun claimDailyBonus() {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            val outcome = repository.claimDailyLoginBonus(uid)
            emitToast(if (language.value == AppLanguage.BENGALI) outcome.messageBn else outcome.messageEn)
        }
    }

    fun watchRewardedAd(activity: Activity) {
        val uid = _activeUid.value ?: return
        if (!rewardConfig.value.adsEnabled) {
            emitToast(
                if (language.value == AppLanguage.BENGALI) "অ্যাডমিন বর্তমানে বিজ্ঞাপন বন্ধ রেখেছেন।"
                else "Rewarded ads are currently paused by admin."
            )
            return
        }
        val nonce = repository.fraudEngine.generateReferenceId("AD")
        adManager.showRewardedAd(
            activity = activity,
            userId = uid,
            nonce = nonce,
            onEarnedReward = { _, _ ->
                viewModelScope.launch {
                    val outcome = repository.claimRewardedAd(
                        uid = uid,
                        adNonce = nonce,
                        isTestAd = adManager.isUsingTestAdUnit,
                        adCompleted = true
                    )
                    emitToast(if (language.value == AppLanguage.BENGALI) outcome.messageBn else outcome.messageEn)
                }
            },
            onDismissed = {},
            onUnavailable = { message ->
                emitToast(message)
            }
        )
    }

    fun reloadRewardedAd() {
        val uid = _activeUid.value ?: return
        adManager.loadRewardedAd(uid, repository.fraudEngine.generateReferenceId("AD"))
    }

    private var cachedCloudUpload: Pair<String, com.example.data.upload.VideoUploadResult>? = null

    fun openUploadWithVideo(uri: Uri) {
        if (cachedCloudUpload?.first != uri.toString()) cachedCloudUpload = null
        _pickedUploadVideoUri.value = uri
        _pickedMediaType.value = detectMediaTypeSafe(uri)
        _uploadState.value = VideoUploadState.Idle
        _overlayScreen.value = OverlayScreen.None
        _selectedTab.value = AppTab.Upload
    }

    fun updatePickedVideo(uri: Uri) {
        if (cachedCloudUpload?.first != uri.toString()) cachedCloudUpload = null
        _pickedUploadVideoUri.value = uri
        _pickedMediaType.value = detectMediaTypeSafe(uri)
        _uploadState.value = VideoUploadState.Idle
    }

    private fun detectMediaTypeSafe(uri: Uri): MediaType {
        return uploadManager.inspectMedia(uri).getOrNull()?.mediaType ?: MediaType.VIDEO
    }

    fun cancelUploadComposer() {
        if (_uploadState.value !is VideoUploadState.Uploading) {
            cachedCloudUpload = null
            _pickedUploadVideoUri.value = null
            _uploadState.value = VideoUploadState.Idle
            _selectedTab.value = AppTab.Feed
        }
    }

    fun resetUploadState() {
        _uploadState.value = VideoUploadState.Idle
    }

    fun finishUploadAndNavigate(visibility: VideoVisibility) {
        cachedCloudUpload = null
        _pickedUploadVideoUri.value = null
        _uploadState.value = VideoUploadState.Idle
        _selectedTab.value = if (visibility == VideoVisibility.PUBLIC) AppTab.Feed else AppTab.Profile
    }

    fun uploadAndPostVideo(title: String, caption: String, category: String, visibility: VideoVisibility) {
        if (cloudSync != null && authUid.isNullOrBlank()) {
            emitToast(
                if (language.value == AppLanguage.BENGALI)
                    "ভিডিও আপলোড করতে আগে অ্যাকাউন্টে লগইন করুন।"
                else
                    "Please sign in before uploading videos."
            )
            return
        }
        val uid = _activeUid.value ?: return
        val uri = _pickedUploadVideoUri.value
        if (uri == null) {
            _uploadState.value = VideoUploadState.Error(UploadErrorCode.NO_VIDEO_SELECTED)
            return
        }
        if (_uploadState.value is VideoUploadState.Uploading) return

        viewModelScope.launch {
            // 1. Check account status (auto-restores expired temporary suspension)
            when (repository.getEffectiveAccountStatus(uid)) {
                AccountStatus.PERMANENTLY_BANNED -> {
                    _uploadState.value = VideoUploadState.Error(UploadErrorCode.ACCOUNT_PERMANENTLY_BANNED)
                    return@launch
                }
                AccountStatus.TEMP_SUSPENDED -> {
                    _uploadState.value = VideoUploadState.Error(UploadErrorCode.ACCOUNT_TEMP_SUSPENDED)
                    return@launch
                }
                AccountStatus.ACTIVE -> Unit
            }

            // 2. Validate media file (image or video, MIME, size)
            val inspection = uploadManager.inspectMedia(uri).getOrElse { err ->
                val uploadErr = err as? VideoUploadException
                _uploadState.value = VideoUploadState.Error(
                    code = uploadErr?.code ?: UploadErrorCode.FILE_EMPTY_OR_UNREADABLE,
                    detail = uploadErr?.detail ?: err.localizedMessage.orEmpty()
                )
                return@launch
            }
            _pickedMediaType.value = inspection.mediaType

            // 3. Run real content safety screening before uploading or publishing
            val moderation = repository.moderationEngine.evaluate(
                caption = caption,
                fileName = inspection.fileName,
                mimeType = inspection.mimeType
            )
            if (moderation.status == ModerationStatus.BLOCKED) {
                val (updatedUser, postId) = repository.recordBlockedUploadAttempt(
                    uid = uid,
                    caption = caption,
                    mediaType = inspection.mediaType,
                    moderation = moderation
                )
                val status = AccountStatus.entries.firstOrNull { it.key == updatedUser?.accountStatus }
                    ?: AccountStatus.TEMP_SUSPENDED
                _uploadState.value = VideoUploadState.Blocked(
                    category = moderation.category,
                    reasonEn = moderation.reasonEn,
                    reasonBn = moderation.reasonBn,
                    strikeCount = updatedUser?.strikeCount ?: 1,
                    accountStatus = status,
                    postId = postId.takeIf { it > 0L }
                )
                return@launch
            }

            val initialMode = if (uploadManager.isCloudinaryConfigured) {
                UploadStorageMode.CLOUDINARY_CLOUD
            } else {
                UploadStorageMode.LOCAL_DEVICE
            }
            _uploadState.value = VideoUploadState.Uploading(
                progress = 0f,
                bytesSent = 0L,
                totalBytes = inspection.fileSizeBytes.coerceAtLeast(0L),
                mode = initialMode,
                mediaType = inspection.mediaType
            )

            // 4. Perform real byte upload / persistent local save with progress
            // Reuse already-uploaded Cloudinary URL if a previous Firestore publish retry failed
            val cachedForUri = cachedCloudUpload?.takeIf { it.first == uri.toString() }?.second
            val uploadOutcome = if (cachedForUri != null) {
                Result.success(cachedForUri)
            } else {
                uploadManager.uploadMedia(uri) { progress, bytesSent, totalBytes, mode, mediaType ->
                    _uploadState.value = VideoUploadState.Uploading(
                        progress = progress,
                        bytesSent = bytesSent,
                        totalBytes = totalBytes,
                        mode = mode,
                        mediaType = mediaType
                    )
                }.also { res ->
                    val uploaded = res.getOrNull()
                    if (uploaded != null &&
                        uploaded.mode == UploadStorageMode.CLOUDINARY_CLOUD &&
                        uploaded.mediaUrl.startsWith("https://")
                    ) {
                        cachedCloudUpload = uri.toString() to uploaded
                    }
                }
            }
            uploadOutcome
                .onSuccess { result ->
                    var resolvedPosterKey = ""
                    if (result.mode == UploadStorageMode.CLOUDINARY_CLOUD &&
                        result.mediaUrl.startsWith("https://") &&
                        cloudSync != null &&
                        !authUid.isNullOrBlank()
                    ) {
                        val profile = userProfile.value
                        val cloudPublishOutcome = cloudSync.publishCloudPost(
                            creatorName = profile?.displayName ?: authDisplayName.orEmpty().ifBlank { "Creator BD" },
                            creatorHandle = profile?.handle ?: buildHandle(authEmail?.takeIf { it.isNotBlank() } ?: authPhoneNumber, uid),
                            creatorAvatar = profileAvatarUri.value.takeIf { it.startsWith("https://") }.orEmpty(),
                            title = title,
                            caption = caption,
                            category = category,
                            mediaUrl = result.mediaUrl,
                            mediaType = result.mediaType.key,
                            visibility = visibility.key,
                            moderationStatus = moderation.status.key,
                            durationSec = result.durationSec,
                            fileSizeBytes = result.fileSizeBytes
                        )
                        val cloudPostId = cloudPublishOutcome.getOrElse { err ->
                            _cloudSyncError.value = err.localizedMessage ?: "Cloud feed publish failed."
                            val errMsg = err.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: "Firestore feed publish failed."
                            _uploadState.value = VideoUploadState.Error(
                                code = UploadErrorCode.SERVER_ERROR,
                                detail = "Uploaded media to Cloudinary, but failed to publish to feed: $errMsg"
                            )
                            return@launch
                        }
                        resolvedPosterKey = "${VideoEarnRepository.CLOUD_POST_PREFIX}$cloudPostId"
                    }

                    repository.publishVideo(
                        uid = uid,
                        caption = caption,
                        mediaUrl = result.mediaUrl,
                        visibility = visibility,
                        storageMode = result.mode,
                        durationSec = result.durationSec,
                        fileSizeBytes = result.fileSizeBytes,
                        mediaType = result.mediaType,
                        moderation = moderation,
                        title = title,
                        category = category,
                        posterKey = resolvedPosterKey
                    ).onSuccess { videoId ->
                        cachedCloudUpload = null
                        if (moderation.status == ModerationStatus.PENDING_REVIEW) {
                            _uploadState.value = VideoUploadState.SentForReview(
                                videoId = videoId,
                                category = moderation.category,
                                reasonEn = moderation.reasonEn,
                                reasonBn = moderation.reasonBn
                            )
                        } else {
                            _uploadState.value = VideoUploadState.Success(
                                videoId = videoId,
                                visibility = visibility,
                                mode = result.mode,
                                mediaType = result.mediaType
                            )
                        }
                    }.onFailure { err ->
                        _uploadState.value = VideoUploadState.Error(
                            code = UploadErrorCode.UNKNOWN,
                            detail = err.localizedMessage.orEmpty()
                        )
                    }
                }
                .onFailure { err ->
                    val uploadErr = err as? VideoUploadException
                    _uploadState.value = VideoUploadState.Error(
                        code = uploadErr?.code ?: UploadErrorCode.UNKNOWN,
                        detail = uploadErr?.detail ?: err.localizedMessage.orEmpty()
                    )
                }
        }
    }

    fun submitAppeal(
        targetType: AppealTargetType,
        postId: Long?,
        originalReason: String,
        message: String
    ) {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            repository.submitAppeal(uid, targetType, postId, originalReason, message)
                .onSuccess {
                    emitToast(
                        if (language.value == AppLanguage.BENGALI) "আপনার আপিল সফলভাবে Admin-এর কাছে পাঠানো হয়েছে।"
                        else "Appeal submitted for Admin review."
                    )
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to submit appeal") }
        }
    }

    fun applyReferralCode(code: String) {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            val outcome = repository.applyReferralCode(uid, code)
            emitToast(if (language.value == AppLanguage.BENGALI) outcome.messageBn else outcome.messageEn)
        }
    }

    private val _isWithdrawalSubmitting = MutableStateFlow(false)
    val isWithdrawalSubmitting: StateFlow<Boolean> = _isWithdrawalSubmitting.asStateFlow()

    fun submitWithdrawal(method: PaymentMethod, accountNumber: String, amountBdt: Double) {
        val uid = _activeUid.value ?: return
        if (_isWithdrawalSubmitting.value) return
        _isWithdrawalSubmitting.value = true
        val idempotencyKey = "wd-${java.util.UUID.randomUUID()}"
        viewModelScope.launch {
            try {
                val bearerToken = cloudSync?.fetchIdToken().orEmpty()
                repository.requestWithdrawal(
                    uid = uid,
                    method = method,
                    rawAccountNumber = accountNumber,
                    bdtAmountInput = amountBdt,
                    idempotencyKey = idempotencyKey,
                    bearerIdToken = bearerToken
                )
                    .onSuccess { req ->
                        val msg = if (req.status == com.example.data.model.WithdrawalStatus.PENDING_SETUP.key) {
                            if (language.value == AppLanguage.BENGALI)
                                "অনুরোধ ${req.referenceId} 'Pending Setup' হিসেবে সার্ভারে সংরক্ষিত হয়েছে (এখনো টাকা পাঠানো হয়নি)।"
                            else
                                "Request ${req.referenceId} saved on server as Pending Setup (no money sent yet)."
                        } else {
                            if (language.value == AppLanguage.BENGALI)
                                "অনুরোধ ${req.referenceId} 'যাচাই অপেক্ষমাণ' হিসেবে সার্ভারে জমা হয়েছে।"
                            else
                                "Request ${req.referenceId} saved on server as Pending Verification."
                        }
                        _withdrawalFeedback.value = WithdrawalSubmitFeedback(true, msg, req.referenceId)
                        emitToast(msg)
                    }
                    .onFailure { err ->
                        val msg = err.localizedMessage ?: "Unable to submit request."
                        _withdrawalFeedback.value = WithdrawalSubmitFeedback(false, msg)
                        emitToast(msg)
                    }
            } finally {
                _isWithdrawalSubmitting.value = false
            }
        }
    }

    fun completeProfileSetup(
        displayName: String,
        handle: String,
        bio: String,
        pickedAvatarUri: Uri?,
        onDone: () -> Unit = {}
    ) {
        updateProfileInternal(
            displayName = displayName,
            bio = bio,
            handle = handle,
            pickedAvatarUri = pickedAvatarUri,
            markSetupComplete = true,
            onDone = onDone
        )
    }

    fun skipProfileSetup(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val uid = _activeUid.value ?: run {
                val contactHint = authEmail?.takeIf { it.isNotBlank() } ?: authPhoneNumber.orEmpty()
                if (!authUid.isNullOrBlank()) {
                    repository.ensureSeededForAuthUser(
                        firebaseUid = authUid,
                        displayName = authDisplayName.orEmpty(),
                        email = contactHint
                    ).also { _activeUid.value = it }
                } else {
                    repository.ensureSeeded().also { _activeUid.value = it }
                }
            }
            try {
                repository.prefs.setProfileSetupComplete(uid, true)
            } catch (_: Throwable) {
                // Non-fatal: still let user proceed into the app.
            }
            _profileSaveError.value = null
            _needsProfileSetup.value = false
            onDone()
        }
    }

    fun updateProfile(
        displayName: String,
        bio: String,
        handle: String? = null,
        pickedAvatarUri: Uri? = null
    ) {
        updateProfileInternal(
            displayName = displayName,
            bio = bio,
            handle = handle,
            pickedAvatarUri = pickedAvatarUri,
            markSetupComplete = false,
            onDone = {}
        )
    }

    private fun updateProfileInternal(
        displayName: String,
        bio: String,
        handle: String?,
        pickedAvatarUri: Uri?,
        markSetupComplete: Boolean,
        onDone: () -> Unit
    ) {
        _profileSaveError.value = null
        val cleanHandle = if (!handle.isNullOrBlank()) {
            AuthValidation.normalizeUsername(handle).getOrElse { err ->
                val msg = err.message ?: if (language.value == AppLanguage.BENGALI) {
                    "সঠিক ইউজারনেম দিন।"
                } else {
                    "Invalid username."
                }
                _profileSaveError.value = msg
                emitToast(msg)
                return
            }
        } else {
            null
        }
        viewModelScope.launch {
            _isProfileSaving.value = true
            try {
                val uid = _activeUid.value ?: runCatching {
                    val contactHint = authEmail?.takeIf { it.isNotBlank() } ?: authPhoneNumber.orEmpty()
                    if (!authUid.isNullOrBlank()) {
                        repository.ensureSeededForAuthUser(
                            firebaseUid = authUid,
                            displayName = authDisplayName.orEmpty(),
                            email = contactHint
                        )
                    } else {
                        repository.ensureSeeded()
                    }
                }.getOrElse { err ->
                    val msg = err.localizedMessage ?: if (language.value == AppLanguage.BENGALI) {
                        "অ্যাকাউন্ট প্রস্তুত হচ্ছে, একটু পর আবার চেষ্টা করুন।"
                    } else {
                        "Account is still initializing. Please try again."
                    }
                    _profileSaveError.value = msg
                    emitToast(msg)
                    return@launch
                }.also { _activeUid.value = it }

                var resolvedLocalAvatar: String? = null
                var resolvedCloudAvatar: String? = null
                if (pickedAvatarUri != null) {
                    uploadManager.uploadMedia(pickedAvatarUri) { _, _, _, _, _ -> }
                        .onSuccess { uploaded ->
                            resolvedLocalAvatar = uploaded.mediaUrl
                            if (uploaded.mode == UploadStorageMode.CLOUDINARY_CLOUD && uploaded.mediaUrl.startsWith("https://")) {
                                resolvedCloudAvatar = uploaded.mediaUrl
                            }
                        }
                        .onFailure {
                            emitToast(
                                if (language.value == AppLanguage.BENGALI) "প্রোফাইল ছবি সেভ করা যায়নি।"
                                else "Could not save profile photo."
                            )
                        }
                }
                if (resolvedLocalAvatar != null) {
                    runCatching { repository.prefs.setAvatarUri(uid, resolvedLocalAvatar) }
                }
                repository.updateProfile(uid, displayName, bio, cleanHandle)
                    .onSuccess {
                        var cloudSyncFailedMsg: String? = null
                        if (cloudSync != null && !authUid.isNullOrBlank()) {
                            cloudSync.updateCloudProfile(
                                displayName = displayName,
                                bio = bio,
                                handle = cleanHandle,
                                avatarUrl = resolvedCloudAvatar
                            ).onFailure { err ->
                                cloudSyncFailedMsg = err.localizedMessage
                            }
                        }
                        if (markSetupComplete) {
                            runCatching { repository.prefs.setProfileSetupComplete(uid, true) }
                            _needsProfileSetup.value = false
                        }
                        val savedMsg = when {
                            cloudSyncFailedMsg != null -> {
                                if (language.value == AppLanguage.BENGALI)
                                    "প্রোফাইল ফোনে সেভ হয়েছে, কিন্তু ক্লাউড সিঙ্কে সমস্যা হয়েছে: $cloudSyncFailedMsg"
                                else
                                    "Profile saved on device, cloud sync failed: $cloudSyncFailedMsg"
                            }
                            resolvedLocalAvatar != null && resolvedCloudAvatar == null -> {
                                if (language.value == AppLanguage.BENGALI)
                                    "প্রোফাইল আপডেট হয়েছে! (ছবিটি আপাতত শুধু এই ফোনে দেখাবে)"
                                else
                                    "Profile saved! (Photo stored locally until Cloudinary is set up)"
                            }
                            else -> {
                                if (language.value == AppLanguage.BENGALI) "প্রোফাইল আপডেট হয়েছে!" else "Profile updated!"
                            }
                        }
                        emitToast(savedMsg)
                        onDone()
                    }
                    .onFailure { err ->
                        val msg = err.localizedMessage ?: if (language.value == AppLanguage.BENGALI) {
                            "প্রোফাইল সংরক্ষণ করা যায়নি।"
                        } else {
                            "Could not save profile."
                        }
                        _profileSaveError.value = msg
                        emitToast(msg)
                    }
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: if (language.value == AppLanguage.BENGALI) {
                    "প্রোফাইল সংরক্ষণের সময় সমস্যা হয়েছে।"
                } else {
                    "Unexpected error while saving profile."
                }
                _profileSaveError.value = msg
                emitToast(msg)
            } finally {
                _isProfileSaving.value = false
            }
        }
    }

    fun deleteMyVideo(videoId: Long) {
        val uid = _activeUid.value ?: return
        viewModelScope.launch {
            repository.deleteOwnVideo(uid, videoId)
                .onSuccess { cloudPostId ->
                    if (cloudPostId != null && cloudSync != null) {
                        cloudSync.deleteCloudPost(cloudPostId)
                            .onFailure { err ->
                                emitToast(
                                    if (language.value == AppLanguage.BENGALI)
                                        "লোকাল থেকে মুছেছে, কিন্তু ক্লাউড থেকে মুছতে সমস্যা: ${err.localizedMessage ?: ""}"
                                    else
                                        "Removed locally, cloud delete failed: ${err.localizedMessage ?: ""}"
                                )
                                return@launch
                            }
                    }
                    emitToast(
                        if (language.value == AppLanguage.BENGALI) "ভিডিও সফলভাবে মুছে ফেলা হয়েছে।"
                        else "Video deleted."
                    )
                }
                .onFailure { err ->
                    emitToast(err.localizedMessage ?: "Could not delete video.")
                }
        }
    }

    // Admin actions (strictly guarded by server-verified Firebase Custom Claim `admin == true`)
    fun adminApproveWithdrawal(id: Long, trxId: String, note: String = "") {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminReviewWithdrawal(id, true, note, trxId)
                .onSuccess {
                    emitToast(
                        if (language.value == AppLanguage.BENGALI) "TrxID (${trxId.trim().uppercase()}) যাচাইসহ উত্তোলন অনুমোদিত হয়েছে!"
                        else "Withdrawal approved with TrxID ${trxId.trim().uppercase()}."
                    )
                }
                .onFailure { err ->
                    emitToast(err.localizedMessage ?: "Failed to approve withdrawal.")
                }
        }
    }

    fun adminRejectWithdrawal(id: Long, note: String = "") {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminReviewWithdrawal(id, false, note, "")
                .onSuccess {
                    emitToast(
                        if (language.value == AppLanguage.BENGALI) "উত্তোলন বাতিল করে কয়েন ফেরত দেওয়া হয়েছে।"
                        else "Withdrawal rejected and coins refunded."
                    )
                }
                .onFailure { err ->
                    emitToast(err.localizedMessage ?: "Failed to reject withdrawal.")
                }
        }
    }

    fun adminToggleVideoReward(videoId: Long) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch { repository.adminToggleVideoRewardEligibility(videoId) }
    }

    fun adminToggleVideoVisibility(videoId: Long) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch { repository.adminToggleVideoStatus(videoId) }
    }

    fun adminDeleteVideo(videoId: Long) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            val cloudId = repository.getVideo(videoId)?.let { VideoEarnRepository.extractCloudPostId(it.posterKey) }
            repository.adminDeleteVideo(videoId)
            if (cloudId != null && cloudSync != null) {
                cloudSync.deleteCloudPost(cloudId)
            }
        }
    }

    fun adminToggleUserSuspension(uid: String) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch { repository.adminToggleUserSuspension(uid) }
    }

    fun adminSetUserAccountStatus(uid: String, status: AccountStatus, reason: String) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminSetAccountStatus(uid, status, reason)
            emitToast(
                if (language.value == AppLanguage.BENGALI) "অ্যাকাউন্ট স্ট্যাটাস আপডেট হয়েছে।"
                else "Account status updated."
            )
        }
    }

    fun adminApproveReviewPost(videoId: Long) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminApproveReviewPost(videoId)
            emitToast(
                if (language.value == AppLanguage.BENGALI) "পোস্ট অনুমোদিত হয়েছে!"
                else "Post approved!"
            )
        }
    }

    fun adminBlockReviewPost(videoId: Long, reason: String) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminBlockReviewPost(videoId, reason)
            emitToast(
                if (language.value == AppLanguage.BENGALI) "পোস্ট ব্লক ও স্ট্রাইক যুক্ত হয়েছে।"
                else "Post blocked and strike applied."
            )
        }
    }

    fun adminResolveAppeal(appealId: Long, accept: Boolean, note: String) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminResolveAppeal(appealId, accept, note)
            emitToast(
                if (language.value == AppLanguage.BENGALI) "আপিল নিষ্পত্তি হয়েছে।"
                else "Appeal decision saved."
            )
        }
    }

    fun adminSaveConfig(config: RewardConfigEntity) {
        if (!requireVerifiedAdmin()) return
        viewModelScope.launch {
            repository.adminUpdateRewardConfig(config)
            emitToast(
                if (language.value == AppLanguage.BENGALI) "রিওয়ার্ড ও অ্যাড নিয়ম সংরক্ষিত হয়েছে!"
                else "Reward rates & ad settings saved!"
            )
        }
    }

    fun emitToast(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    class Factory(
        private val repository: VideoEarnRepository,
        private val adManager: AdNetworkManager,
        private val uploadManager: VideoUploadManager,
        private val cloudSync: FirebaseCloudSyncRepository? = null,
        private val authUid: String? = null,
        private val authDisplayName: String? = null,
        private val authEmail: String? = null,
        private val authPhoneNumber: String? = null,
        private val authPhotoUrl: String? = null,
        private val authProvider: AuthProviderKind = AuthProviderKind.GOOGLE
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(
                repository = repository,
                adManager = adManager,
                uploadManager = uploadManager,
                cloudSync = cloudSync,
                authUid = authUid,
                authDisplayName = authDisplayName,
                authEmail = authEmail,
                authPhoneNumber = authPhoneNumber,
                authPhotoUrl = authPhotoUrl,
                authProvider = authProvider
            ) as T
        }
    }
}
