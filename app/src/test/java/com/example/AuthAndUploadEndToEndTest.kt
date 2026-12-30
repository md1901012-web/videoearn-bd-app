package com.example

import android.content.Context
import android.net.Uri
import androidx.credentials.exceptions.NoCredentialException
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
import com.example.data.upload.VideoUploadManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthAndUploadEndToEndTest {

    private lateinit var context: Context
    private lateinit var db: VideoEarnDatabase
    private lateinit var repo: VideoEarnRepository
    private lateinit var uploadManager: VideoUploadManager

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
        uploadManager = VideoUploadManager(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun mapsNoCredentialAndDeveloperErrorWithBrowserFallbackGuidance() {
        val noCredMsg = AuthValidation.mapAuthError(
            NoCredentialException("No credentials available"),
            AuthProviderKind.GOOGLE
        )
        assertTrue(noCredMsg.contains("Browser দিয়ে Google লগইন"))

        val devErrMsg = AuthValidation.mapAuthError(
            IllegalStateException("DEVELOPER_ERROR (28444): SHA-1 mismatch"),
            AuthProviderKind.GOOGLE
        )
        assertTrue(devErrMsg.contains("SHA-1"))
        assertTrue(devErrMsg.contains("Browser দিয়ে Google লগইন"))
    }

    @Test
    fun authenticatedUserUploadsRealMp4AndSeesItFirstInFeed() = runTest {
        val uid = repo.ensureSeededForAuthUser(
            firebaseUid = "firebase_uid_real_test_01",
            displayName = "Noyon Khan",
            email = "noyonkhan01888q@gmail.com"
        )
        val sampleMp4 = File(context.cacheDir, "real_gallery_sample.mp4").apply {
            // Minimal MP4 ftyp header bytes + payload so file is genuinely non-empty
            writeBytes(
                byteArrayOf(
                    0x00, 0x00, 0x00, 0x18,
                    'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(),
                    'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
                    0x00, 0x00, 0x00, 0x00,
                    'm'.code.toByte(), 'p'.code.toByte(), '4'.code.toByte(), '2'.code.toByte(),
                    'i'.code.toByte(), 's'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte()
                ) + ByteArray(1024) { 0x11 }
            )
        }
        try {
            val uploadResult = uploadManager.uploadMedia(Uri.fromFile(sampleMp4)) { _, _, _, _, _ -> }
            assertTrue("Expected real upload to succeed: ${uploadResult.exceptionOrNull()}", uploadResult.isSuccess)
            val uploaded = uploadResult.getOrThrow()
            assertEquals(MediaType.VIDEO, uploaded.mediaType)
            assertEquals(UploadStorageMode.LOCAL_DEVICE, uploaded.mode)
            assertTrue(uploaded.fileSizeBytes > 1000L)
            assertTrue(uploaded.mediaUrl.startsWith("file://"))

            val postResult = repo.publishVideo(
                uid = uid,
                title = "Dhaka Sunset Test Reel",
                caption = "Real uploaded test video from gallery",
                category = "Vlogs",
                mediaUrl = uploaded.mediaUrl,
                visibility = VideoVisibility.PUBLIC,
                storageMode = uploaded.mode,
                durationSec = 12,
                fileSizeBytes = uploaded.fileSizeBytes,
                mediaType = uploaded.mediaType
            )
            assertTrue(postResult.isSuccess)

            val feed = repo.observePublicFeedVideos().first()
            assertTrue(feed.isNotEmpty())
            assertEquals("Dhaka Sunset Test Reel", feed.first().title)
            assertEquals(uploaded.mediaUrl, feed.first().videoUri)
            assertEquals(uid, feed.first().creatorId)
        } finally {
            sampleMp4.delete()
        }
    }

    @Test
    fun unauthenticatedUidCannotPublishVideo() = runTest {
        val result = repo.publishVideo(
            uid = "unauthenticated_unknown_uid",
            caption = "Should fail",
            mediaUrl = "file:///tmp/fake.mp4",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 5,
            fileSizeBytes = 100L
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun facebookLoginDoesNotCrashAndReportsSdkSetupMessage() = runTest {
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty()) {
            com.google.firebase.FirebaseApp.initializeApp(
                context,
                com.google.firebase.FirebaseOptions.Builder()
                    .setProjectId("gen-lang-client-0692126933")
                    .setApplicationId("1:123456789012:android:testapp001")
                    .setApiKey("AIzaSyTestDummyKeyForUnitTestOnly12345678")
                    .build()
            )
        }
        var reportedError: String? = null
        com.example.data.cloud.signInWithFacebookOAuth(
            context = context,
            scope = this,
            onAuthSuccess = { error("Should not succeed without Meta SDK") },
            onAuthError = { reportedError = it }
        )
        assertTrue(!reportedError.isNullOrBlank())
        assertTrue(reportedError!!.contains("Meta Facebook Android SDK"))
    }
}
