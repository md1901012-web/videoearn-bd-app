package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.data.local.VideoEarnDatabase
import com.example.data.model.MediaType
import com.example.data.model.UploadStorageMode
import com.example.data.model.VideoVisibility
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
class Step5AuthUploadSecurityTest {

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
    fun duplicateAccountAndInvalidOtpErrorsAreClearAcrossProviders() {
        val dupMsg = AuthValidation.mapAuthError(
            IllegalStateException("The phone number is already in use by another account."),
            AuthProviderKind.PHONE
        )
        assertTrue(dupMsg.contains("ডুপ্লিকেট") || dupMsg.contains("আগের অ্যাকাউন্টেই"))

        val fbDisabled = AuthValidation.mapAuthError(
            IllegalStateException("OPERATION_NOT_ALLOWED: Facebook disabled"),
            AuthProviderKind.FACEBOOK
        )
        assertTrue(fbDisabled.contains("Facebook"))

        assertTrue(AuthValidation.isValidOtpCode("123456"))
        assertFalse(AuthValidation.isValidOtpCode("12345"))
        assertFalse(AuthValidation.isValidOtpCode("12ab56"))
    }

    @Test
    fun repeatSignInDoesNotDuplicateUserAndPrivateVideosAreIsolatedPerOwner() = runTest {
        val uidA1 = repo.ensureSeededForAuthUser("uid_owner_a", "Owner A", "a@example.com")
        val userBefore = db.dao().getUser(uidA1)!!
        db.dao().updateUser(userBefore.copy(displayName = "Custom Name A", bio = "My real bio"))

        // Repeat login for the exact same UID must keep existing profile intact and never duplicate rows
        val uidA2 = repo.ensureSeededForAuthUser("uid_owner_a", "Different Default", "a@example.com")
        assertEquals(uidA1, uidA2)
        val userAfter = db.dao().getUser(uidA1)!!
        assertEquals("Custom Name A", userAfter.displayName)
        assertEquals("My real bio", userAfter.bio)
        assertEquals(1, db.dao().observeAllUsers().first().count { it.uid == uidA1 })

        val uidB = repo.ensureSeededForAuthUser("uid_viewer_b", "Viewer B", "b@example.com")
        val mod = repo.moderationEngine.evaluate(caption = "", fileName = "clip.mp4", mimeType = "video/mp4")

        // Upload PRIVATE video with empty (optional) caption
        val privateId = repo.publishVideo(
            uid = uidA1,
            caption = "",
            mediaUrl = "file:///tmp/private_clip.mp4",
            visibility = VideoVisibility.PRIVATE,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 10,
            fileSizeBytes = 1024L,
            mediaType = MediaType.VIDEO,
            moderation = mod,
            title = "Private Clip",
            category = "Vlogs"
        ).getOrThrow()

        // Upload PUBLIC video with empty (optional) caption
        val publicId = repo.publishVideo(
            uid = uidA1,
            caption = "",
            mediaUrl = "file:///tmp/public_clip.mp4",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 12,
            fileSizeBytes = 2048L,
            mediaType = MediaType.VIDEO,
            moderation = mod,
            title = "Public Clip",
            category = "Entertainment"
        ).getOrThrow()

        val ownerFeedIds = db.dao().observeFeedVideos(uidA1).first().map { it.id }
        val otherFeedIds = db.dao().observeFeedVideos(uidB).first().map { it.id }

        assertTrue(ownerFeedIds.contains(privateId))
        assertTrue(ownerFeedIds.contains(publicId))
        assertFalse(otherFeedIds.contains(privateId))
        assertTrue(otherFeedIds.contains(publicId))
    }
}
