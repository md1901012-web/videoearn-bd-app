package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AuthDiagnostics
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.data.cloud.PhoneAuthDiagnosticStatus
import com.example.ui.screens.buildAuthFooterStatusText
import com.example.data.local.RewardConfigEntity
import com.example.data.local.VideoEarnDatabase
import com.example.data.model.AccountStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.WithdrawalStatus
import com.example.data.moderation.ContentModerationEngine
import com.example.data.prefs.AppPreferences
import com.example.data.remote.RewardBackendClient
import com.example.data.repository.VideoEarnRepository
import com.example.data.security.FraudProtectionEngine
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditSecurityAndFinanceTest {

    private lateinit var context: Context
    private lateinit var db: VideoEarnDatabase
    private lateinit var repo: VideoEarnRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VideoEarnDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = VideoEarnRepository(
            dao = db.dao(),
            prefs = AppPreferences(context),
            fraudEngine = FraudProtectionEngine(),
            backendClient = RewardBackendClient(),
            moderationEngine = ContentModerationEngine()
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun recognizesBothReleaseAndDebugCertificates() {
        assertTrue(AuthDiagnostics.isKnownApkSha1(AuthDiagnostics.RELEASE_SHA1))
        assertTrue(AuthDiagnostics.isKnownApkSha1(AuthDiagnostics.DEBUG_SHA1))
        assertFalse(AuthDiagnostics.isKnownApkSha1("AA:BB:CC"))

        assertTrue(AuthDiagnostics.isKnownApkSha256(AuthDiagnostics.RELEASE_SHA256))
        assertTrue(AuthDiagnostics.isKnownApkSha256(AuthDiagnostics.DEBUG_SHA256))

        assertEquals("Release Certificate", AuthDiagnostics.classifySignerLabel(AuthDiagnostics.RELEASE_SHA1))
        assertEquals("Debug Certificate", AuthDiagnostics.classifySignerLabel(AuthDiagnostics.DEBUG_SHA1))
        assertEquals("Unrecognized Certificate", AuthDiagnostics.classifySignerLabel("00:11:22"))
    }

    @Test
    fun mapsBillingNotEnabledAndInvalidPhoneToHelpfulGuidance() {
        val billingMsg = AuthValidation.mapAuthError(
            IllegalStateException("BILLING_NOT_ENABLED: An internal error has occurred."),
            AuthProviderKind.PHONE
        )
        assertTrue(billingMsg.contains("Test Number"))
        assertTrue(billingMsg.contains("Spark"))

        val invalidPhoneMsg = AuthValidation.mapAuthError(
            IllegalStateException("ERROR_INVALID_PHONE_NUMBER: Invalid format"),
            AuthProviderKind.PHONE
        )
        assertTrue(invalidPhoneMsg.contains("017XXXXXXXX"))
    }

    private fun buildServerBackedRepo(
        serverCoins: Long = 10_000L,
        failNetwork: Boolean = false
    ): VideoEarnRepository {
        var remaining = serverCoins
        val lock = Any()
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
            ): com.example.data.remote.PayoutResponse {
                if (failNetwork) throw java.io.IOException("Server unreachable")
                synchronized(lock) {
                    if (payload.coinsRequested > remaining) {
                        return com.example.data.remote.PayoutResponse(
                            accepted = false,
                            status = "REJECTED",
                            message = "Insufficient server wallet balance."
                        )
                    }
                    remaining -= payload.coinsRequested
                    return com.example.data.remote.PayoutResponse(
                        accepted = true,
                        duplicate = false,
                        status = WithdrawalStatus.PENDING_SETUP.key,
                        payoutMode = "PENDING_SETUP",
                        providerReference = payload.referenceId,
                        message = "Saved on server as Pending Setup (no real payout sent)."
                    )
                }
            }
        }
        return VideoEarnRepository(
            dao = db.dao(),
            prefs = AppPreferences(context),
            fraudEngine = FraudProtectionEngine(),
            backendClient = RewardBackendClient(injectedApi = fakeApi),
            moderationEngine = ContentModerationEngine()
        )
    }

    @Test
    fun localPreviewOnlyAndNetworkFailureNeverDeductCoinsOrFakeSuccess() = runTest {
        val uid = repo.ensureSeededForAuthUser("uid_no_backend", "No Backend", "nb@example.com")
        val user = db.dao().getUser(uid)!!
        db.dao().updateUser(user.copy(coinsBalance = 10_000L))

        // Default RewardBackendClient has no HTTPS backend URL -> must fail closed
        val localAttempt = repo.requestWithdrawal(uid, PaymentMethod.BKASH, "01712345678", 50.0)
        assertTrue(localAttempt.isFailure)
        assertTrue(localAttempt.exceptionOrNull()?.message.orEmpty().contains("Pending Setup"))
        assertEquals(10_000L, db.dao().getUser(uid)?.coinsBalance)
        assertEquals(0L, db.dao().getUser(uid)?.pendingCoins)
        assertTrue(db.dao().observeUserWithdrawals(uid).first().isEmpty())

        // Network failure must also fail closed (no silent LOCAL_QUEUE_OFFLINE deduction)
        val offlineRepo = buildServerBackedRepo(serverCoins = 10_000L, failNetwork = true)
        val netFail = offlineRepo.requestWithdrawal(
            uid = uid,
            method = PaymentMethod.NAGAD,
            rawAccountNumber = "01812345678",
            bdtAmountInput = 50.0,
            idempotencyKey = "wd-net-fail-0001",
            bearerIdToken = "valid-token"
        )
        assertTrue(netFail.isFailure)
        assertEquals(10_000L, db.dao().getUser(uid)?.coinsBalance)
        assertEquals(0L, db.dao().getUser(uid)?.pendingCoins)
    }

    @Test
    fun roundsDecimalBdtAccuratelyAndRejectsNonFiniteAmounts() = runTest {
        val serverRepo = buildServerBackedRepo(serverCoins = 10_000L)
        val uid = serverRepo.ensureSeededForAuthUser("uid_precision", "Noyon", "noyon@example.com")
        val user = db.dao().getUser(uid)!!
        db.dao().updateUser(user.copy(coinsBalance = 10_000L))

        // 50.1 * 100 can evaluate to 5009.999999999999 in IEEE-754; must round to 5010 coins, not truncate to 5009
        val res = serverRepo.requestWithdrawal(
            uid, PaymentMethod.BKASH, "01712345678", 50.1,
            idempotencyKey = "wd-prec-0001", bearerIdToken = "token"
        )
        assertTrue(res.isSuccess)
        assertEquals(5010L, res.getOrThrow().coinsRequested)
        assertEquals(WithdrawalStatus.PENDING_SETUP.key, res.getOrThrow().status)

        // Reject NaN and Infinity
        assertTrue(serverRepo.requestWithdrawal(uid, PaymentMethod.NAGAD, "01812345678", Double.NaN, "k1", "token").isFailure)
        assertTrue(serverRepo.requestWithdrawal(uid, PaymentMethod.NAGAD, "01812345678", Double.POSITIVE_INFINITY, "k2", "token").isFailure)
        assertTrue(serverRepo.requestWithdrawal(uid, PaymentMethod.ROCKET, "01912345678", 49.99, "k3", "token").isFailure)
    }

    @Test
    fun concurrentWithdrawalsAreSerializedAndCannotDoubleSpendBalance() = runTest {
        val serverRepo = buildServerBackedRepo(serverCoins = 6_000L)
        val uid = serverRepo.ensureSeededForAuthUser("uid_race", "Race Tester", "race@example.com")
        val user = db.dao().getUser(uid)!!
        db.dao().updateUser(user.copy(coinsBalance = 6_000L))

        val attempts = listOf(
            async { serverRepo.requestWithdrawal(uid, PaymentMethod.BKASH, "01712345678", 50.0, "wd-race-0001", "token") },
            async { serverRepo.requestWithdrawal(uid, PaymentMethod.NAGAD, "01812345678", 50.0, "wd-race-0002", "token") }
        ).awaitAll()

        assertEquals(1, attempts.count { it.isSuccess })
        assertEquals(1, attempts.count { it.isFailure })
        val updated = db.dao().getUser(uid)!!
        assertEquals(1_000L, updated.coinsBalance)
        assertEquals(5_000L, updated.pendingCoins)
    }

    @Test
    fun adminApprovalEnforcesValidUniqueTrxIdAndRejectRefundsCoins() = runTest {
        val serverRepo = buildServerBackedRepo(serverCoins = 12_000L)
        val uid = serverRepo.ensureSeededForAuthUser("uid_trx", "Payout User", "payout@example.com")
        val user = db.dao().getUser(uid)!!
        db.dao().updateUser(user.copy(coinsBalance = 12_000L))

        val req1 = serverRepo.requestWithdrawal(uid, PaymentMethod.BKASH, "01712345678", 50.0, "wd-trx-0001", "token").getOrThrow()
        val req2 = serverRepo.requestWithdrawal(uid, PaymentMethod.NAGAD, "01812345678", 50.0, "wd-trx-0002", "token").getOrThrow()

        // Blank or invalid TrxID must fail approval
        assertTrue(serverRepo.adminReviewWithdrawal(req1.id, approve = true, note = "", trxId = "").isFailure)
        assertTrue(serverRepo.adminReviewWithdrawal(req1.id, approve = true, note = "", trxId = "12").isFailure)

        // Valid TrxID approves cleanly
        assertTrue(serverRepo.adminReviewWithdrawal(req1.id, approve = true, note = "Sent via bKash Agent", trxId = "bgd9a82k1p").isSuccess)
        val approvedReq1 = db.dao().getWithdrawal(req1.id)!!
        assertEquals(WithdrawalStatus.APPROVED.key, approvedReq1.status)
        assertEquals("BGD9A82K1P", approvedReq1.trxId)

        // Duplicate TrxID must be blocked on req2
        assertTrue(serverRepo.adminReviewWithdrawal(req2.id, approve = true, note = "", trxId = "BGD9A82K1P").isFailure)

        // Rejecting req2 refunds 5000 coins back to user balance
        assertTrue(serverRepo.adminReviewWithdrawal(req2.id, approve = false, note = "Wrong number", trxId = "").isSuccess)
        val rejectedReq2 = db.dao().getWithdrawal(req2.id)!!
        assertEquals(WithdrawalStatus.REJECTED.key, rejectedReq2.status)
        val finalUser = db.dao().getUser(uid)!!
        assertEquals(7_000L, finalUser.coinsBalance)
        assertEquals(0L, finalUser.pendingCoins)
    }

    @Test
    fun expiredTempSuspensionAutoRestoresAndPermBanBlocksAllClaims() = runTest {
        val uid = repo.ensureSeededForAuthUser("uid_status", "Status User", "status@example.com")
        val initial = db.dao().getUser(uid)!!

        // Expired temp suspension must auto-restore to ACTIVE
        db.dao().updateUser(
            initial.copy(
                accountStatus = AccountStatus.TEMP_SUSPENDED.key,
                isSuspended = true,
                suspendedUntilMs = System.currentTimeMillis() - 5_000L
            )
        )
        assertEquals(AccountStatus.ACTIVE, repo.getEffectiveAccountStatus(uid))
        assertTrue(repo.claimDailyLoginBonus(uid).granted)

        // Permanent ban blocks daily bonus & withdrawals
        repo.adminSetAccountStatus(uid, AccountStatus.PERMANENTLY_BANNED, "Severe abuse")
        assertEquals(AccountStatus.PERMANENTLY_BANNED, repo.getEffectiveAccountStatus(uid))
        assertFalse(repo.claimRewardedAd(uid, "AD-001", isTestAd = true).granted)
        assertTrue(repo.requestWithdrawal(uid, PaymentMethod.BKASH, "01712345678", 50.0).isFailure)
    }

    @Test
    fun clampsOutOfRangeAdminRewardConfigAndRunsMigration3To4() = runTest {
        repo.ensureSeeded()
        repo.adminUpdateRewardConfig(
            RewardConfigEntity(
                coinsPerBdt = 0,
                minWithdrawalBdt = -50,
                videoWatchSeconds = 1,
                videoRewardCoins = 99_999,
                dailyVideoRewardCap = 0
            )
        )
        val saved = repo.observeRewardConfig().first()!!
        assertEquals(1, saved.coinsPerBdt)
        assertEquals(10, saved.minWithdrawalBdt)
        assertEquals(5, saved.videoWatchSeconds)
        assertEquals(1000, saved.videoRewardCoins)
        assertEquals(1, saved.dailyVideoRewardCap)

        // Verify Room MIGRATION_3_4 executes cleanly on a v3 withdrawal_requests table
        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE withdrawal_requests (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                userId TEXT NOT NULL,
                                userHandle TEXT NOT NULL,
                                method TEXT NOT NULL,
                                accountNumber TEXT NOT NULL,
                                coinsRequested INTEGER NOT NULL,
                                bdtAmount REAL NOT NULL,
                                status TEXT NOT NULL,
                                adminNote TEXT NOT NULL,
                                referenceId TEXT NOT NULL,
                                verificationMode TEXT NOT NULL,
                                createdAt INTEGER NOT NULL,
                                updatedAt INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO withdrawal_requests (userId, userHandle, method, accountNumber, coinsRequested, bdtAmount, status, adminNote, referenceId, verificationMode, createdAt, updatedAt) VALUES ('u1', '@u1', 'BKASH', '01712345678', 5000, 50.0, 'PENDING_VERIFICATION', '', 'WD-1', 'LOCAL_QUEUE', 1, 1)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val rawDb = it.writableDatabase
            VideoEarnDatabase.MIGRATION_3_4.migrate(rawDb)
            rawDb.query("SELECT trxId, referenceId FROM withdrawal_requests WHERE userId = 'u1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("", c.getString(0))
                assertEquals("WD-1", c.getString(1))
            }
        }
    }

    @Test
    fun phoneDiagnosticsAndFooterNeverFalselyWarnConsoleEnableWhenReady() {
        AuthDiagnostics.clearEventsForTesting()

        val (initialStatus, initialLabel) = AuthDiagnostics.evaluatePhoneAuthStatus(
            firebaseInitialized = true,
            projectId = "gen-lang-client-0692126933"
        )
        assertEquals(PhoneAuthDiagnosticStatus.READY_UNVERIFIED, initialStatus)
        assertTrue(initialLabel.contains("gen-lang-client-0692126933"))

        val readyFooterBn = buildAuthFooterStatusText(
            isBengali = true,
            isFirebaseConfigured = true,
            isFacebookConfigured = false,
            phoneStatus = initialStatus
        )
        assertFalse(readyFooterBn.contains("Phone Console-এ Enable করুন"))
        assertTrue(readyFooterBn.contains("Test Number"))

        val readyFooterEn = buildAuthFooterStatusText(
            isBengali = false,
            isFirebaseConfigured = true,
            isFacebookConfigured = false,
            phoneStatus = initialStatus
        )
        assertFalse(readyFooterEn.contains("enable Phone in Console"))

        // If Firebase reports OPERATION_NOT_ALLOWED, status switches to DISABLED_IN_CONSOLE
        AuthDiagnostics.recordEvent(
            provider = "PHONE",
            step = "SEND_OTP",
            success = false,
            message = "This operation is not allowed.",
            errorCode = "ERROR_OPERATION_NOT_ALLOWED"
        )
        val (disabledStatus, _) = AuthDiagnostics.evaluatePhoneAuthStatus(
            firebaseInitialized = true,
            projectId = "gen-lang-client-0692126933"
        )
        assertEquals(PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE, disabledStatus)
        val disabledFooterBn = buildAuthFooterStatusText(
            isBengali = true,
            isFirebaseConfigured = true,
            isFacebookConfigured = false,
            phoneStatus = disabledStatus
        )
        assertTrue(disabledFooterBn.contains("Console-এ Enable করুন"))

        // Once Phone OTP or Test Number succeeds, status becomes VERIFIED_ACTIVE
        AuthDiagnostics.recordEvent(
            provider = "PHONE",
            step = "VERIFY_OTP",
            success = true,
            message = "OTP verified"
        )
        val (verifiedStatus, _) = AuthDiagnostics.evaluatePhoneAuthStatus(
            firebaseInitialized = true,
            projectId = "gen-lang-client-0692126933"
        )
        assertEquals(PhoneAuthDiagnosticStatus.VERIFIED_ACTIVE, verifiedStatus)
        AuthDiagnostics.clearEventsForTesting()
    }

    @Test
    fun firebaseTestPhoneNumbersNormalizeCorrectlyForBdAndInternationalFormats() {
        assertEquals("+8801712345678", AuthValidation.normalizePhoneNumber("+8801712345678").getOrNull())
        assertEquals("+8801712345678", AuthValidation.normalizePhoneNumber("01712345678").getOrNull())
        assertEquals("+16505553434", AuthValidation.normalizePhoneNumber("+1 650-555-3434").getOrNull())
        assertEquals("+447911123456", AuthValidation.normalizePhoneNumber("+44 7911 123456").getOrNull())
    }
}
