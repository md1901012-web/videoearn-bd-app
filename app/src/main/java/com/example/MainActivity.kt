package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.cloud.AuthMode
import com.example.data.cloud.AuthValidation
import com.example.data.model.AppLanguage
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.i18n.stringsFor
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.ReferralScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.screens.WithdrawScreen
import com.example.data.cloud.signOutFromFirebase
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.ShaplaTertiaryDark
import com.example.ui.theme.VideoEarnTheme
import com.example.viewmodel.AppTab
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.OverlayScreen
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.crash.CrashHandler.install(this)
        com.example.crash.CrashHandler.recordStep(this, "MAIN_ONCREATE_START")

        val app = application as? VideoEarnApp
        val pendingReport = app?.startupFailureReport
            ?: com.example.crash.CrashHandler.getPendingReportIfAny(this)
        if (pendingReport != null) {
            com.example.crash.CrashDiagnosticUi.attachTo(
                activity = this,
                report = pendingReport,
                onClearAndRestart = {
                    com.example.crash.CrashHandler.clearPendingReport(this)
                    recreate()
                }
            )
            return
        }
        if (app == null) {
            val report = "VideoEarnApp instance is null. Application class was: ${application?.javaClass?.name}"
            com.example.crash.CrashDiagnosticUi.attachTo(
                activity = this,
                report = report,
                onClearAndRestart = {
                    com.example.crash.CrashHandler.clearPendingReport(this)
                    recreate()
                }
            )
            return
        }

        try {
            enableEdgeToEdge()
            com.example.crash.CrashHandler.recordStep(this, "MAIN_EDGE_TO_EDGE_OK")
        } catch (t: Throwable) {
            com.example.crash.CrashHandler.recordStep(this, "MAIN_EDGE_TO_EDGE_SKIPPED: ${t.javaClass.simpleName}")
        }

        com.example.crash.CrashHandler.recordStep(this, "MAIN_SET_CONTENT_START")
        setContent {
            val scope = rememberCoroutineScope()
            val context = LocalContext.current
            val firebaseReady = remember(context) {
                val ready = com.example.data.cloud.isFirebaseInitialized(context)
                com.example.crash.CrashHandler.recordStep(context, "MAIN_FIREBASE_READY=$ready")
                ready
            }
            val auth = remember(firebaseReady) {
                val instance = if (firebaseReady) {
                    try {
                        Firebase.auth
                    } catch (t: Throwable) {
                        com.example.crash.CrashHandler.recordStep(context, "MAIN_FIREBASE_AUTH_ERR: ${t.javaClass.simpleName}")
                        null
                    }
                } else {
                    null
                }
                com.example.crash.CrashHandler.recordStep(context, "MAIN_AUTH_NON_NULL=${instance != null}")
                instance
            }
            var currentUser by remember(auth) { mutableStateOf(auth?.currentUser) }
            var forceProfileSetup by remember { mutableStateOf(false) }
            val credentialManager = remember(context) {
                val cm = try {
                    CredentialManager.create(context)
                } catch (t: Throwable) {
                    com.example.crash.CrashHandler.recordStep(context, "MAIN_CRED_MGR_ERR: ${t.javaClass.simpleName}")
                    null
                }
                com.example.crash.CrashHandler.recordStep(context, "MAIN_CRED_MGR_NON_NULL=${cm != null}")
                cm
            }

            DisposableEffect(auth) {
                if (auth == null) {
                    onDispose {}
                } else {
                    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                        currentUser = firebaseAuth.currentUser
                    }
                    auth.addAuthStateListener(listener)
                    onDispose { auth.removeAuthStateListener(listener) }
                }
            }

            val signedInUser = currentUser
            LaunchedEffect(signedInUser?.uid) {
                com.example.crash.CrashHandler.markStartupComplete(context)
            }
            if (signedInUser == null) {
                VideoEarnTheme(isBengali = true) {
                    AuthScreen(
                        isFirebaseConfigured = firebaseReady,
                        onAuthSuccess = { isNewUser, authMode ->
                            forceProfileSetup = isNewUser || authMode == AuthMode.CREATE_ACCOUNT
                            currentUser = auth?.currentUser
                        }
                    )
                }
            } else {
                key(signedInUser.uid) {
                    val provider = remember(signedInUser.uid) {
                        AuthValidation.detectPrimaryProvider(signedInUser)
                    }
                    val vm: MainViewModel = viewModel(
                        key = signedInUser.uid,
                        factory = MainViewModel.Factory(
                            repository = app.repository,
                            adManager = app.adManager,
                            uploadManager = app.uploadManager,
                            cloudSync = app.cloudSync,
                            authUid = signedInUser.uid,
                            authDisplayName = signedInUser.displayName,
                            authEmail = signedInUser.email,
                            authPhoneNumber = signedInUser.phoneNumber,
                            authPhotoUrl = signedInUser.photoUrl?.toString(),
                            authProvider = provider
                        )
                    )
                    val needsProfileSetup by vm.needsProfileSetup.collectAsStateWithLifecycle()
                    val isProfileSaving by vm.isProfileSaving.collectAsStateWithLifecycle()
                    val profileSaveError by vm.profileSaveError.collectAsStateWithLifecycle()
                    val userProfile by vm.userProfile.collectAsStateWithLifecycle()
                    val avatarUri by vm.profileAvatarUri.collectAsStateWithLifecycle()

                    if (needsProfileSetup || forceProfileSetup) {
                        VideoEarnTheme(isBengali = true) {
                            ProfileSetupScreen(
                                uid = signedInUser.uid,
                                provider = provider,
                                contactLabel = signedInUser.email?.takeIf { it.isNotBlank() }
                                    ?: signedInUser.phoneNumber.orEmpty(),
                                initialName = userProfile?.displayName
                                    ?: signedInUser.displayName.orEmpty().ifBlank { "Creator BD" },
                                initialUsername = userProfile?.handle
                                    ?: "creator_${signedInUser.uid.takeLast(4)}",
                                initialPhotoUrl = avatarUri,
                                isCloudinaryConfigured = vm.isCloudinaryConfigured,
                                isSaving = isProfileSaving,
                                saveError = profileSaveError,
                                onClearSaveError = { vm.clearProfileSaveError() },
                                onSaveProfile = { name, username, bio, pickedAvatarUri ->
                                    vm.completeProfileSetup(
                                        displayName = name,
                                        handle = username,
                                        bio = bio,
                                        pickedAvatarUri = pickedAvatarUri,
                                        onDone = { forceProfileSetup = false }
                                    )
                                },
                                onSkip = {
                                    vm.skipProfileSetup { forceProfileSetup = false }
                                }
                            )
                        }
                    } else {
                        VideoEarnRoot(
                            vm = vm,
                            onSignOut = {
                                forceProfileSetup = false
                                signOutFromFirebase(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = { currentUser = null }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoEarnRoot(
    vm: MainViewModel,
    onSignOut: () -> Unit
) {
    val language by vm.language.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val overlay by vm.overlayScreen.collectAsStateWithLifecycle()

    val user by vm.userProfile.collectAsStateWithLifecycle()
    val avatarUri by vm.profileAvatarUri.collectAsStateWithLifecycle()
    val rewardConfig by vm.rewardConfig.collectAsStateWithLifecycle()
    val activeVideos by vm.activeVideos.collectAsStateWithLifecycle()
    val allVideos by vm.allVideos.collectAsStateWithLifecycle()
    val pendingReviewVideos by vm.pendingReviewVideos.collectAsStateWithLifecycle()
    val allAppeals by vm.allAppeals.collectAsStateWithLifecycle()
    val userAppeals by vm.userAppeals.collectAsStateWithLifecycle()
    val creators by vm.creators.collectAsStateWithLifecycle()
    val followedCloudIds by vm.followedCloudIds.collectAsStateWithLifecycle()
    val followingCount by vm.followingCount.collectAsStateWithLifecycle()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val userWithdrawals by vm.userWithdrawals.collectAsStateWithLifecycle()
    val allWithdrawals by vm.allWithdrawals.collectAsStateWithLifecycle()
    val allUsers by vm.allUsers.collectAsStateWithLifecycle()
    val fraudLogs by vm.fraudLogs.collectAsStateWithLifecycle()
    val referrals by vm.referrals.collectAsStateWithLifecycle()
    val rewardedIdsToday by vm.rewardedVideoIdsToday.collectAsStateWithLifecycle()
    val activeComments by vm.activeComments.collectAsStateWithLifecycle()
    val activeCommentVideoId by vm.activeCommentVideoId.collectAsStateWithLifecycle()
    val walletSummary by vm.walletSummary.collectAsStateWithLifecycle()
    val separatedEarnings by vm.separatedEarnings.collectAsStateWithLifecycle()
    val adState by vm.adState.collectAsStateWithLifecycle()
    val withdrawalFeedback by vm.withdrawalFeedback.collectAsStateWithLifecycle()
    val pickedUploadVideoUri by vm.pickedUploadVideoUri.collectAsStateWithLifecycle()
    val pickedMediaType by vm.pickedMediaType.collectAsStateWithLifecycle()
    val uploadState by vm.uploadState.collectAsStateWithLifecycle()
    val cloudSyncError by vm.cloudSyncError.collectAsStateWithLifecycle()
    val isAdminAuthorized by vm.isAdminAuthorized.collectAsStateWithLifecycle()
    val isWithdrawalSubmitting by vm.isWithdrawalSubmitting.collectAsStateWithLifecycle()

    val strings = remember(language) { stringsFor(language) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Tapping the big centered (+) button directly opens Android's zero-permission Gallery picker (photos & videos)
    val createVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            vm.openUploadWithVideo(uri)
        }
    }

    LaunchedEffect(Unit) {
        vm.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    VideoEarnTheme(
        themeMode = themeMode,
        isBengali = language == AppLanguage.BENGALI
    ) {
        CompositionLocalProvider(LocalAppStrings provides strings) {
            val showBottomBar = overlay is OverlayScreen.None && selectedTab !is AppTab.Upload
            val isFeedTab = selectedTab is AppTab.Feed && overlay is OverlayScreen.None

            Scaffold(
                containerColor = if (isFeedTab) Color(0xFF070A0E) else MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        VideoEarnBottomBar(
                            selectedTab = selectedTab,
                            isFeedTab = isFeedTab,
                            onSelectTab = { vm.selectTab(it) },
                            onCreateClick = {
                                createVideoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (overlay) {
                        is OverlayScreen.Withdraw -> WithdrawScreen(
                            summary = walletSummary,
                            withdrawals = userWithdrawals,
                            feedback = withdrawalFeedback,
                            onBack = { vm.closeOverlay() },
                            onSubmit = { method, account, amount ->
                                vm.submitWithdrawal(method, account, amount)
                            },
                            onClearFeedback = { vm.clearWithdrawalFeedback() },
                            backendSyncMode = vm.backendSyncMode,
                            isSubmitting = isWithdrawalSubmitting
                        )
                        is OverlayScreen.Admin -> AdminDashboardScreen(
                            users = allUsers,
                            videos = allVideos,
                            pendingReviewVideos = pendingReviewVideos,
                            appeals = allAppeals,
                            withdrawals = allWithdrawals,
                            fraudLogs = fraudLogs,
                            config = rewardConfig,
                            onBack = { vm.closeOverlay() },
                            onApproveWithdrawal = { id, trxId, note -> vm.adminApproveWithdrawal(id, trxId, note) },
                            onRejectWithdrawal = { id, note -> vm.adminRejectWithdrawal(id, note) },
                            onToggleVideoReward = { vm.adminToggleVideoReward(it) },
                            onToggleVideoVisibility = { vm.adminToggleVideoVisibility(it) },
                            onDeleteVideo = { vm.adminDeleteVideo(it) },
                            onApproveReviewPost = { vm.adminApproveReviewPost(it) },
                            onBlockReviewPost = { id, reason -> vm.adminBlockReviewPost(id, reason) },
                            onResolveAppeal = { id, accept, note -> vm.adminResolveAppeal(id, accept, note) },
                            onSetUserAccountStatus = { uid, status, reason -> vm.adminSetUserAccountStatus(uid, status, reason) },
                            onToggleUserSuspension = { vm.adminToggleUserSuspension(it) },
                            onSaveConfig = { vm.adminSaveConfig(it) },
                            isAdminAuthorized = isAdminAuthorized
                        )
                        is OverlayScreen.None -> Crossfade(targetState = selectedTab, label = "tabCrossfade") { tab ->
                            when (tab) {
                                is AppTab.Feed -> FeedScreen(
                                    videos = activeVideos,
                                    creators = creators,
                                    rewardedIdsToday = rewardedIdsToday,
                                    totalCoins = walletSummary.totalCoins,
                                    rewardConfig = rewardConfig,
                                    activeComments = activeComments,
                                    activeCommentVideoId = activeCommentVideoId,
                                    onToggleLike = { vm.toggleLike(it) },
                                    onToggleFollow = { vm.toggleFollow(it) },
                                    onOpenComments = { vm.openComments(it) },
                                    onCloseComments = { vm.closeComments() },
                                    onPostComment = { id, text -> vm.addComment(id, text) },
                                    onShareVideo = { vm.recordShare(it) },
                                    onRegisterView = { vm.recordView(it) },
                                    onClaimVideoReward = { id, sec -> vm.claimVideoReward(id, sec) },
                                    onWatchAdClicked = { activity -> vm.watchRewardedAd(activity) },
                                    onToggleLanguage = { vm.toggleLanguage() },
                                    onOpenWallet = { vm.selectTab(AppTab.Wallet) },
                                    currentUserId = vm.authUid,
                                    followedCloudIds = followedCloudIds,
                                    cloudSyncError = cloudSyncError,
                                    onRetryCloudSync = { vm.retryCloudSync() }
                                )
                                is AppTab.Wallet -> WalletScreen(
                                    summary = walletSummary,
                                    config = rewardConfig,
                                    transactions = transactions,
                                    adState = adState,
                                    isUsingTestAdUnit = vm.isUsingTestAdUnit,
                                    backendSyncMode = vm.backendSyncMode,
                                    onOpenWithdraw = { vm.openWithdrawScreen() },
                                    onClaimDailyBonus = { vm.claimDailyBonus() },
                                    onWatchRewardedAd = { activity -> vm.watchRewardedAd(activity) },
                                    onReloadAd = { vm.reloadRewardedAd() },
                                    separatedEarnings = separatedEarnings,
                                    isAdUnitPendingSetup = vm.isAdUnitPendingSetup
                                )
                                is AppTab.Upload -> UploadScreen(
                                    pickedVideoUri = pickedUploadVideoUri,
                                    pickedMediaType = pickedMediaType,
                                    uploadState = uploadState,
                                    onPickVideo = { uri -> vm.updatePickedVideo(uri) },
                                    onPostVideo = { title, caption, category, visibility ->
                                        vm.uploadAndPostVideo(title, caption, category, visibility)
                                    },
                                    onSubmitAppeal = { target, postId, reason, message ->
                                        vm.submitAppeal(target, postId, reason, message)
                                    },
                                    onBack = { vm.cancelUploadComposer() },
                                    onDoneNavigate = { visibility -> vm.finishUploadAndNavigate(visibility) },
                                    onDismissError = { vm.resetUploadState() },
                                    isCloudinaryConfigured = vm.isCloudinaryConfigured
                                )
                                is AppTab.Referrals -> ReferralScreen(
                                    user = user,
                                    config = rewardConfig,
                                    referrals = referrals,
                                    onApplyCode = { vm.applyReferralCode(it) },
                                    onToast = { vm.emitToast(it) }
                                )
                                is AppTab.Profile -> ProfileScreen(
                                    user = user,
                                    followingCount = followingCount,
                                    allVideos = allVideos,
                                    userAppeals = userAppeals,
                                    language = language,
                                    themeMode = themeMode,
                                    onSelectLanguage = { vm.setLanguage(it) },
                                    onSelectTheme = { vm.setThemeMode(it) },
                                    onUpdateProfile = { name, bio -> vm.updateProfile(name, bio) },
                                    onSubmitAppeal = { target, postId, reason, message ->
                                        vm.submitAppeal(target, postId, reason, message)
                                    },
                                    onOpenAdmin = { vm.openAdminConsole() },
                                    isAdminAuthorized = isAdminAuthorized,
                                    userEmail = vm.authEmail?.takeIf { it.isNotBlank() } ?: vm.authPhoneNumber,
                                    avatarUri = avatarUri,
                                    authProviderLabel = if (language == AppLanguage.BENGALI) vm.authProvider.labelBn else vm.authProvider.labelEn,
                                    isCloudinaryConfigured = vm.isCloudinaryConfigured,
                                    onDeleteMyVideo = { videoId -> vm.deleteMyVideo(videoId) },
                                    onUpdateProfileFull = { name, bio, handle, pickedAvatar ->
                                        vm.updateProfile(name, bio, handle, pickedAvatar)
                                    },
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoEarnBottomBar(
    selectedTab: AppTab,
    isFeedTab: Boolean,
    onSelectTab: (AppTab) -> Unit,
    onCreateClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val containerColor = if (isFeedTab) Color(0xFF0B0F14) else MaterialTheme.colorScheme.surface
    val activeColor = if (isFeedTab) EmeraldPrimaryDark else MaterialTheme.colorScheme.primary
    val inactiveColor = if (isFeedTab) Color.White.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = containerColor,
        tonalElevation = if (isFeedTab) 0.dp else 4.dp,
        shadowElevation = if (isFeedTab) 0.dp else 6.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .height(66.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            BottomNavTabItem(
                selected = selectedTab is AppTab.Feed,
                icon = if (selectedTab is AppTab.Feed) Icons.Filled.PlayArrow else Icons.Outlined.PlayArrow,
                label = strings.navFeed,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                tag = "nav_feed",
                onClick = { onSelectTab(AppTab.Feed) }
            )
            BottomNavTabItem(
                selected = selectedTab is AppTab.Wallet,
                icon = if (selectedTab is AppTab.Wallet) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet,
                label = strings.navWallet,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                tag = "nav_wallet",
                onClick = { onSelectTab(AppTab.Wallet) }
            )

            // Prominent TikTok-style Centered (+) Create Button -> opens phone Gallery directly
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .minimumInteractiveComponentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCreateClick
                    )
                    .testTag("nav_upload"),
                contentAlignment = Alignment.Center
            ) {
                // Dual-accent backplate (emerald left, rose right) for crisp TikTok-style pop
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(38.dp)
                        .offset(x = (-3).dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(EmeraldPrimaryDark)
                )
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(38.dp)
                        .offset(x = 3.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ShaplaTertiaryDark)
                )
                Box(
                    modifier = Modifier
                        .width(52.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White, GoldSecondaryDark.copy(alpha = 0.2f).let { Color(0xFFF6FBF9) })
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = strings.navUpload,
                        tint = Color(0xFF0A1412),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            BottomNavTabItem(
                selected = selectedTab is AppTab.Referrals,
                icon = if (selectedTab is AppTab.Referrals) Icons.Filled.CardGiftcard else Icons.Outlined.CardGiftcard,
                label = strings.navRefer,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                tag = "nav_refer",
                onClick = { onSelectTab(AppTab.Referrals) }
            )
            BottomNavTabItem(
                selected = selectedTab is AppTab.Profile,
                icon = if (selectedTab is AppTab.Profile) Icons.Filled.Person else Icons.Outlined.Person,
                label = strings.navProfile,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
                tag = "nav_profile",
                onClick = { onSelectTab(AppTab.Profile) }
            )
        }
    }
}

@Composable
private fun RowScope.BottomNavTabItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    activeColor: Color,
    inactiveColor: Color,
    tag: String,
    onClick: () -> Unit
) {
    val tint = if (selected) activeColor else inactiveColor
    Column(
        modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
