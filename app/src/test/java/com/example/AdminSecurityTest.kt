package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ads.AdNetworkManager
import com.example.data.local.RewardConfigEntity
import com.example.data.local.VideoEarnDatabase
import com.example.data.model.AccountStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.TransactionType
import com.example.data.model.WithdrawalStatus
import com.example.data.moderation.ContentModerationEngine
import com.example.data.prefs.AppPreferences
import com.example.data.remote.RewardBackendClient
import com.example.data.repository.VideoEarnRepository
import com.example.data.security.FraudProtectionEngine
import com.example.data.upload.VideoUploadManager
import com.example.viewmodel.AdminAccessStatus
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.OverlayScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdminSecurityTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: VideoEarnDatabase
    private lateinit var repo: VideoEarnRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VideoEarnDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
        val fakeApi = object : com.example.data.remote.RewardBackendApi {
            override suspend fun getMyWallet(bearerToken: String) =
                com.example.data.remote.WalletMeResponse(ok = true)

            override suspend fun verifyReward(
                payload: com.example.data.remote.VerifyRewardPayload,
                bearerToken: String
            ) = com.example.data.remote.VerifyRewardResponse(verified = false)

            override suspend fun submitPayoutRequest(
                payload: com.example.data.remote.PayoutRequestPayload,
                bearerToken: String,
                idempotencyKey: String
            ) = com.example.data.remote.PayoutResponse(
                accepted = true,
                duplicate = false,
                status = com.example.data.model.WithdrawalStatus.PENDING_VERIFICATION.key,
                payoutMode = "MANUAL_VERIFIED_QUEUE",
                providerReference = payload.referenceId,
                message = "Queued on test server."
            )
        }
        repo = VideoEarnRepository(
            dao = db.dao(),
            prefs = AppPreferences(context),
            fraudEngine = FraudProtectionEngine(),
            backendClient = RewardBackendClient(injectedApi = fakeApi),
            moderationEngine = ContentModerationEngine()
        )
    }

    @After
    fun teardown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun buildVm(
        authUid: String?,
        verifier: (suspend (Boolean) -> Result<Boolean>)?
    ): MainViewModel = MainViewModel(
        repository = repo,
        adManager = AdNetworkManager(context),
        uploadManager = VideoUploadManager(context),
        cloudSync = null,
        authUid = authUid,
        authDisplayName = "Test User",
        authEmail = "user@example.com",
        adminClaimVerifier = verifier
    )

    @Test
    fun seededAndFirebaseUsersNeverGetLocalAdminRole() = runTest(testDispatcher) {
        val localUid = repo.ensureSeeded()
        val firebaseUid = repo.ensureSeededForAuthUser("fb_user_1", "Normal User", "u@example.com")
        assertEquals("USER", db.dao().getUser(localUid)?.role)
        assertEquals("USER", db.dao().getUser(firebaseUid)?.role)
    }

    @Test
    fun localRoomRoleEscalationDoesNotGrantAdminAccessOrActions() = runTest(testDispatcher) {
        val uid = repo.ensureSeededForAuthUser("normal_uid_1", "Tamper User", "tamper@example.com")
        val user = db.dao().getUser(uid)!!
        // Simulate attacker tampering with local Room DB role field
        db.dao().updateUser(user.copy(role = "ADMIN", coinsBalance = 10_000L))
        val wd = repo.requestWithdrawal(
            uid = uid,
            method = PaymentMethod.BKASH,
            rawAccountNumber = "01712345678",
            bdtAmountInput = 50.0,
            idempotencyKey = "test-idemp-key-001",
            bearerIdToken = "test-firebase-id-token"
        ).getOrThrow()

        val vm = buildVm(authUid = "normal_uid_1") { Result.success(false) }
        advanceUntilIdle()

        assertEquals(AdminAccessStatus.DENIED, vm.adminAccessStatus.value)
        assertFalse(vm.isAdminAuthorized.value)

        // Attempt to open Admin Console directly
        vm.openAdminConsole()
        advanceUntilIdle()
        assertEquals(OverlayScreen.None, vm.overlayScreen.value)

        // Attempt to invoke admin mutations directly
        vm.adminApproveWithdrawal(wd.id, "BGD9A82K1P", "Fake approve")
        vm.adminSaveConfig(RewardConfigEntity(coinsPerBdt = 1))
        vm.adminSetUserAccountStatus(uid, AccountStatus.PERMANENTLY_BANNED, "Evil")
        advanceUntilIdle()

        // Confirm zero database changes occurred
        assertEquals(WithdrawalStatus.PENDING_VERIFICATION.key, db.dao().getWithdrawal(wd.id)?.status)
        assertEquals(100, db.dao().getRewardConfig()?.coinsPerBdt)
        assertEquals(AccountStatus.ACTIVE.key, db.dao().getUser(uid)?.accountStatus)
    }

    @Test
    fun missingVerifierOrUnauthenticatedUserFailsClosed() = runTest(testDispatcher) {
        val vm = buildVm(authUid = null, verifier = { Result.success(true) })
        advanceUntilIdle()
        assertFalse(vm.isAdminAuthorized.value)
        vm.openAdminConsole()
        advanceUntilIdle()
        assertEquals(OverlayScreen.None, vm.overlayScreen.value)
    }

    @Test
    fun verifiedAdminClaimAllowsConsoleAndUpdatesTransactionStatus() = runTest(testDispatcher) {
        var claimState = Result.success(true)
        var forceRefreshCalls = 0
        val uid = repo.ensureSeededForAuthUser("owner_uid_1", "Owner", "owner@example.com")
        db.dao().updateUser(db.dao().getUser(uid)!!.copy(coinsBalance = 10_000L))
        val wd = repo.requestWithdrawal(
            uid = uid,
            method = PaymentMethod.BKASH,
            rawAccountNumber = "01712345678",
            bdtAmountInput = 50.0,
            idempotencyKey = "test-idemp-key-002",
            bearerIdToken = "test-owner-id-token"
        ).getOrThrow()

        val vm = buildVm(authUid = "owner_uid_1") { force ->
            if (force) forceRefreshCalls++
            claimState
        }
        advanceUntilIdle()

        assertTrue(vm.isAdminAuthorized.value)
        vm.openAdminConsole()
        advanceUntilIdle()
        assertTrue(forceRefreshCalls >= 1)
        assertEquals(OverlayScreen.Admin, vm.overlayScreen.value)

        // Approve withdrawal and verify original WITHDRAWAL_REQUEST transaction row updates too
        vm.adminApproveWithdrawal(wd.id, "BGD9A82K1P", "Verified manual payout")
        advanceUntilIdle()
        assertEquals(WithdrawalStatus.APPROVED.key, db.dao().getWithdrawal(wd.id)?.status)
        val txs = db.dao().observeTransactions(uid).first()
        val reqTx = txs.first { it.type == TransactionType.WITHDRAWAL_REQUEST.key && it.referenceId == wd.referenceId }
        assertEquals("APPROVED", reqTx.status)
        assertTrue(reqTx.description.contains("BGD9A82K1P"))

        // Revoking claim or token refresh error immediately closes Admin Console
        claimState = Result.failure(IllegalStateException("Network revoked"))
        vm.refreshAdminAccess(forceRefresh = true)
        advanceUntilIdle()
        assertFalse(vm.isAdminAuthorized.value)
        assertEquals(OverlayScreen.None, vm.overlayScreen.value)
    }
}
