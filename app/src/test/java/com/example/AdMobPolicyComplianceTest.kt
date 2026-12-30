package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ads.AdUnitMode
import com.example.data.ads.AdUnitPolicy
import com.example.data.local.VideoEarnDatabase
import com.example.data.model.TransactionType
import com.example.data.moderation.ContentModerationEngine
import com.example.data.prefs.AppPreferences
import com.example.data.remote.RewardBackendClient
import com.example.data.repository.VideoEarnRepository
import com.example.data.security.FraudProtectionEngine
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
class AdMobPolicyComplianceTest {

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
    fun adUnitPolicyStrictlySeparatesDebugTestAndReleaseProductionAndPendingSetup() {
        // Debug builds ALWAYS force Google's public test unit even if a live ID is supplied
        val debugWithProd = AdUnitPolicy.classify(
            rawAdUnitId = "ca-app-pub-1234567890123456/1111111111",
            isDebugBuild = true
        )
        assertEquals(AdUnitMode.TEST_UNIT, debugWithProd.mode)
        assertTrue(debugWithProd.isTestUnit)
        assertEquals(AdUnitPolicy.GOOGLE_TEST_REWARDED_UNIT_ID, debugWithProd.effectiveUnitId)

        // Release builds with blank or invalid unit fail closed to PENDING_SETUP
        assertEquals(AdUnitMode.PENDING_SETUP, AdUnitPolicy.classify("", isDebugBuild = false).mode)
        assertEquals(AdUnitMode.PENDING_SETUP, AdUnitPolicy.classify("invalid-id", isDebugBuild = false).mode)
        assertEquals("", AdUnitPolicy.classify("", isDebugBuild = false).effectiveUnitId)

        // Release build with Google test unit stays marked TEST_UNIT
        val releaseTest = AdUnitPolicy.classify(AdUnitPolicy.GOOGLE_TEST_REWARDED_UNIT_ID, isDebugBuild = false)
        assertEquals(AdUnitMode.TEST_UNIT, releaseTest.mode)
        assertTrue(releaseTest.isTestUnit)

        // Release build with valid live unit activates PRODUCTION_UNIT
        val releaseProd = AdUnitPolicy.classify("ca-app-pub-1234567890123456/9876543210", isDebugBuild = false)
        assertEquals(AdUnitMode.PRODUCTION_UNIT, releaseProd.mode)
        assertFalse(releaseProd.isTestUnit)
    }

    @Test
    fun incompleteAdAndBlankNonceAndDuplicateNonceAreBlocked() = runTest {
        val uid = repo.ensureSeededForAuthUser("uid_ad_guard", "Viewer", "viewer@example.com")

        // Incomplete ad (dismissed early) must NEVER grant points
        val incomplete = repo.claimRewardedAd(uid, "AD-EARLY-1", isTestAd = true, adCompleted = false)
        assertFalse(incomplete.granted)
        assertEquals(0L, db.dao().observeTotalNonCashAdPoints(uid).first())

        // Blank verification nonce must be rejected
        val blank = repo.claimRewardedAd(uid, "   ", isTestAd = true, adCompleted = true)
        assertFalse(blank.granted)

        // First valid completion succeeds ONLY as non-cash points (bdtEquivalent == 0.0, cash coinsBalance untouched!)
        val first = repo.claimRewardedAd(uid, "AD-VALID-001", isTestAd = true, adCompleted = true)
        assertTrue(first.granted)
        assertTrue(first.coinsEarned > 0L)
        assertEquals(0L, db.dao().getUser(uid)?.coinsBalance)
        assertEquals(0L, db.dao().getUser(uid)?.lifetimeEarnedCoins)
        assertEquals(first.coinsEarned, db.dao().observeTotalNonCashAdPoints(uid).first())

        val tx = db.dao().observeTransactions(uid).first().first { it.type == TransactionType.AD_REWARD.key }
        assertEquals(0.0, tx.bdtEquivalent, 0.0001)
        assertEquals(0L, db.dao().observeTodayEarnedCoins(uid, repo.fraudEngine.todayKey()).first())

        // Duplicate nonce replay MUST be blocked & flagged
        val duplicate = repo.claimRewardedAd(uid, "AD-VALID-001", isTestAd = true, adCompleted = true)
        assertFalse(duplicate.granted)
        assertTrue(duplicate.fraudFlagged)
        assertEquals(first.coinsEarned, db.dao().observeTotalNonCashAdPoints(uid).first())
    }
}
