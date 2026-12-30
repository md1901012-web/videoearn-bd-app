package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.VideoEarnDatabase
import com.example.data.model.AccountStatus
import com.example.data.model.AppealStatus
import com.example.data.model.AppealTargetType
import com.example.data.model.MediaType
import com.example.data.model.ModerationStatus
import com.example.data.model.UploadErrorCode
import com.example.data.model.UploadStorageMode
import com.example.data.model.VideoVisibility
import com.example.data.moderation.ContentModerationEngine
import com.example.data.prefs.AppPreferences
import com.example.data.remote.RewardBackendClient
import com.example.data.repository.VideoEarnRepository
import com.example.data.security.FraudProtectionEngine
import com.example.data.cloud.CloudVideoPost
import com.example.data.upload.CloudinaryReadiness
import com.example.data.upload.VideoUploadException
import com.example.data.upload.VideoUploadManager
import com.google.firebase.Timestamp
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UploadAndModerationTest {

    private lateinit var context: Context
    private lateinit var db: VideoEarnDatabase
    private lateinit var repo: VideoEarnRepository
    private lateinit var moderation: ContentModerationEngine
    private lateinit var uploadManager: VideoUploadManager
    private lateinit var uid: String

    @Before
    fun setup() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, VideoEarnDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        moderation = ContentModerationEngine()
        repo = VideoEarnRepository(
            dao = db.dao(),
            prefs = AppPreferences(context),
            fraudEngine = FraudProtectionEngine(),
            backendClient = RewardBackendClient(),
            moderationEngine = moderation
        )
        uploadManager = VideoUploadManager(context)
        uid = repo.ensureSeeded()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `cloudinary readiness honestly reports missing credentials when unset`() {
        assertEquals(CloudinaryReadiness.MISSING_BOTH, uploadManager.checkCloudinaryReadiness())
        assertFalse(uploadManager.isCloudinaryConfigured)
    }

    @Test
    fun `moderation engine approves clean content and blocks severe violations`() {
        val clean = moderation.evaluate("Beautiful sunset over Dhaka city!", "sunset.mp4", "video/mp4")
        assertEquals(ModerationStatus.APPROVED, clean.status)

        val cleanBn = moderation.evaluate("আজকে ঢাকা শহরের অসাধারণ দৃশ্য", "dhaka.jpg", "image/jpeg")
        assertEquals(ModerationStatus.APPROVED, cleanBn.status)

        val severeSexual = moderation.evaluate("watch p0rn video now", "clip.mp4", "video/mp4")
        assertEquals(ModerationStatus.BLOCKED, severeSexual.status)
        assertEquals("SEXUAL_CONTENT", severeSexual.category)

        val severeBn = moderation.evaluate("নতুন অশ্লীল ভিডিও দেখুন", "clip.mp4", "video/mp4")
        assertEquals(ModerationStatus.BLOCKED, severeBn.status)

        val severeViolence = moderation.evaluate("real beheading gore clip", "clip.mp4", "video/mp4")
        assertEquals(ModerationStatus.BLOCKED, severeViolence.status)
        assertEquals("VIOLENCE", severeViolence.category)

        val disguisedApk = moderation.evaluate("cool video", "malware.apk", "video/mp4")
        assertEquals(ModerationStatus.BLOCKED, disguisedApk.status)
        assertEquals("UNSAFE_FILE", disguisedApk.category)

        val suspicious = moderation.evaluate("18+ viral link scam check", "post.mp4", "video/mp4")
        assertEquals(ModerationStatus.PENDING_REVIEW, suspicious.status)
    }

    @Test
    fun `upload manager saves real photo and video bytes locally with progress`() = runTest {
        val tempImg = File(context.cacheDir, "sample_test_photo.jpg")
        tempImg.writeBytes(ByteArray(128 * 1024) { (it % 256).toByte() })

        val imgProgress = mutableListOf<Float>()
        val imgResult = uploadManager.uploadMedia(Uri.fromFile(tempImg)) { pct, _, _, mode, type ->
            imgProgress.add(pct)
            assertEquals(UploadStorageMode.LOCAL_DEVICE, mode)
            assertEquals(MediaType.IMAGE, type)
        }
        assertTrue(imgResult.isSuccess)
        val savedImg = imgResult.getOrThrow()
        assertEquals(MediaType.IMAGE, savedImg.mediaType)
        assertEquals(UploadStorageMode.LOCAL_DEVICE, savedImg.mode)
        assertEquals(1f, imgProgress.last(), 0.001f)
        assertTrue(File(Uri.parse(savedImg.mediaUrl).path!!).exists())

        val tempVid = File(context.cacheDir, "sample_test_video.mp4")
        tempVid.writeBytes(ByteArray(256 * 1024) { ((it * 3) % 256).toByte() })
        val vidResult = uploadManager.uploadMedia(Uri.fromFile(tempVid)) { _, _, _, _, _ -> }
        assertTrue(vidResult.isSuccess)
        val savedVid = vidResult.getOrThrow()
        assertEquals(MediaType.VIDEO, savedVid.mediaType)
        assertTrue(File(Uri.parse(savedVid.mediaUrl).path!!).length() == 256L * 1024L)

        tempImg.delete()
        tempVid.delete()
    }

    @Test
    fun `upload manager rejects empty file and unsupported extension`() = runTest {
        val emptyFile = File(context.cacheDir, "empty.mp4").apply { writeBytes(ByteArray(0)) }
        val emptyRes = uploadManager.uploadMedia(Uri.fromFile(emptyFile)) { _, _, _, _, _ -> }
        assertTrue(emptyRes.isFailure)
        val emptyErr = emptyRes.exceptionOrNull() as? VideoUploadException
        assertNotNull(emptyErr)
        assertEquals(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, emptyErr?.code)
        emptyFile.delete()

        val pdfFile = File(context.cacheDir, "notes.pdf").apply { writeBytes(ByteArray(64) { 1 }) }
        val badRes = uploadManager.uploadMedia(Uri.fromFile(pdfFile)) { _, _, _, _, _ -> }
        assertTrue(badRes.isFailure)
        val badErr = badRes.exceptionOrNull() as? VideoUploadException
        assertEquals(UploadErrorCode.UNSUPPORTED_MEDIA_TYPE, badErr?.code)
        pdfFile.delete()
    }

    @Test
    fun `public private and pending review isolation works strictly`() = runTest {
        val publicPhotoId = repo.publishVideo(
            uid = uid,
            caption = "Dhaka morning photo",
            mediaUrl = "file:///tmp/dhaka.jpg",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 0,
            fileSizeBytes = 1024L,
            mediaType = MediaType.IMAGE,
            moderation = moderation.evaluate("Dhaka morning photo", "dhaka.jpg", "image/jpeg")
        ).getOrThrow()

        val privateVidId = repo.publishVideo(
            uid = uid,
            caption = "My private clip",
            mediaUrl = "file:///tmp/private.mp4",
            visibility = VideoVisibility.PRIVATE,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 10,
            fileSizeBytes = 2048L,
            mediaType = MediaType.VIDEO,
            moderation = moderation.evaluate("My private clip", "private.mp4", "video/mp4")
        ).getOrThrow()

        val reviewMod = moderation.evaluate("18+ suspicious gambling ad", "ad.mp4", "video/mp4")
        val reviewId = repo.publishVideo(
            uid = uid,
            caption = "18+ suspicious gambling ad",
            mediaUrl = "file:///tmp/ad.mp4",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 15,
            fileSizeBytes = 4096L,
            mediaType = MediaType.VIDEO,
            moderation = reviewMod
        ).getOrThrow()

        val publicFeedIds = repo.observePublicFeedVideos().first().map { it.id }
        assertTrue(publicPhotoId in publicFeedIds)
        assertFalse(privateVidId in publicFeedIds)
        assertFalse(reviewId in publicFeedIds)

        val reviewQueueIds = repo.observePendingReviewVideos().first().map { it.id }
        assertTrue(reviewId in reviewQueueIds)

        // Admin approves review post -> now visible on public feed
        repo.adminApproveReviewPost(reviewId)
        val updatedPublicFeedIds = repo.observePublicFeedVideos().first().map { it.id }
        assertTrue(reviewId in updatedPublicFeedIds)
        assertFalse(privateVidId in updatedPublicFeedIds)
    }

    @Test
    fun `severe block triggers strike temp suspension appeal restore and permanent ban`() = runTest {
        val severe = moderation.evaluate("explicit porn clip", "bad.mp4", "video/mp4")
        val (updatedUser, blockedPostId) = repo.recordBlockedUploadAttempt(
            uid = uid,
            caption = "explicit porn clip",
            mediaType = MediaType.VIDEO,
            moderation = severe
        )
        assertNotNull(updatedUser)
        assertEquals(1, updatedUser!!.strikeCount)
        assertEquals(AccountStatus.TEMP_SUSPENDED.key, updatedUser.accountStatus)
        assertTrue(repo.getEffectiveAccountStatus(uid) == AccountStatus.TEMP_SUSPENDED)

        // Blocked post must NOT appear in public feed
        val feedIds = repo.observePublicFeedVideos().first().map { it.id }
        assertFalse(blockedPostId in feedIds)

        // Suspended user cannot publish new posts
        val attempt = repo.publishVideo(
            uid = uid,
            caption = "clean post",
            mediaUrl = "file:///tmp/clean.mp4",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 5,
            fileSizeBytes = 1000L
        )
        assertTrue(attempt.isFailure)

        // User submits appeal -> Admin accepts -> account restored
        val appealId = repo.submitAppeal(
            uid = uid,
            targetType = AppealTargetType.ACCOUNT,
            postId = blockedPostId,
            originalReason = severe.reasonEn,
            userMessage = "This was flagged incorrectly, please check again."
        ).getOrThrow()

        repo.adminResolveAppeal(appealId, accept = true, adminNote = "Mistake verified — restored.")
        val restored = repo.observeUser(uid).first()!!
        assertEquals(AccountStatus.ACTIVE.key, restored.accountStatus)
        assertEquals(0, restored.strikeCount)
        assertFalse(restored.isSuspended)
        val appeal = repo.observeUserAppeals(uid).first().first { it.id == appealId }
        assertEquals(AppealStatus.ACCEPTED.key, appeal.status)

        // Admin permanent ban enforcement
        repo.adminSetAccountStatus(uid, AccountStatus.PERMANENTLY_BANNED, "Repeated verified severe violation")
        assertEquals(AccountStatus.PERMANENTLY_BANNED, repo.getEffectiveAccountStatus(uid))
        val bannedPost = repo.publishVideo(
            uid = uid,
            caption = "another post",
            mediaUrl = "file:///tmp/a.mp4",
            visibility = VideoVisibility.PUBLIC,
            storageMode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = 5,
            fileSizeBytes = 1000L
        )
        assertTrue(bannedPost.isFailure)
    }

    @Test
    fun `cloudinary unsigned photo and video uploads stream multipart preset and avoid duplicates in feed`() = runTest {
        val capturedPaths = mutableListOf<String>()
        val capturedBodies = mutableListOf<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val bodyBytes = exchange.requestBody.readBytes()
            capturedPaths += path
            capturedBodies += String(bodyBytes, Charsets.UTF_8)

            val respJson = if (path.endsWith("/image/upload")) {
                """{"secure_url":"https://res.cloudinary.com/demo_cloud/image/upload/v1/dhaka_photo.jpg","bytes":${bodyBytes.size}}"""
            } else {
                """{"secure_url":"https://res.cloudinary.com/demo_cloud/video/upload/v1/dhaka_reel.mp4","duration":18.4,"bytes":${bodyBytes.size}}"""
            }
            val respBytes = respJson.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, respBytes.size.toLong())
            exchange.responseBody.use { it.write(respBytes) }
        }
        server.start()

        val tempImg = File(context.cacheDir, "cloud_photo.jpg").apply {
            writeBytes(ByteArray(40 * 1024) { 0x2A })
        }
        val tempVid = File(context.cacheDir, "cloud_video.mp4").apply {
            writeBytes(ByteArray(80 * 1024) { 0x3B })
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val cloudManager = VideoUploadManager(
                context = context,
                cloudNameOverride = "\"demo_cloud\"",
                uploadPresetOverride = " videoearn_unsigned ",
                cloudinaryBaseUrlOverride = baseUrl
            )
            assertEquals(CloudinaryReadiness.CONFIGURED, cloudManager.checkCloudinaryReadiness())

            // 1. Photo upload
            val photoProgress = mutableListOf<Float>()
            val photoRes = cloudManager.uploadMedia(Uri.fromFile(tempImg)) { pct, _, _, mode, type ->
                photoProgress += pct
                assertEquals(UploadStorageMode.CLOUDINARY_CLOUD, mode)
                assertEquals(MediaType.IMAGE, type)
            }
            assertTrue("Expected photo upload success: ${photoRes.exceptionOrNull()}", photoRes.isSuccess)
            val uploadedPhoto = photoRes.getOrThrow()
            assertEquals("https://res.cloudinary.com/demo_cloud/image/upload/v1/dhaka_photo.jpg", uploadedPhoto.mediaUrl)
            assertEquals(MediaType.IMAGE, uploadedPhoto.mediaType)
            assertEquals(1f, photoProgress.last(), 0.001f)

            // 2. Video upload
            val videoProgress = mutableListOf<Float>()
            val vidRes = cloudManager.uploadMedia(Uri.fromFile(tempVid)) { pct, _, _, mode, type ->
                videoProgress += pct
                assertEquals(UploadStorageMode.CLOUDINARY_CLOUD, mode)
                assertEquals(MediaType.VIDEO, type)
            }
            assertTrue("Expected video upload success: ${vidRes.exceptionOrNull()}", vidRes.isSuccess)
            val uploadedVid = vidRes.getOrThrow()
            assertEquals("https://res.cloudinary.com/demo_cloud/video/upload/v1/dhaka_reel.mp4", uploadedVid.mediaUrl)
            assertEquals(MediaType.VIDEO, uploadedVid.mediaType)
            assertEquals(18, uploadedVid.durationSec)
            assertEquals(1f, videoProgress.last(), 0.001f)

            // Verify real endpoints and unsigned preset (no API secret sent)
            assertEquals("/v1_1/demo_cloud/image/upload", capturedPaths[0])
            assertEquals("/v1_1/demo_cloud/video/upload", capturedPaths[1])
            assertTrue(capturedBodies[0].contains("name=\"upload_preset\""))
            assertTrue(capturedBodies[0].contains("videoearn_unsigned"))
            assertFalse(capturedBodies[0].contains("api_secret"))
            assertTrue(capturedBodies[1].contains("videoearn_unsigned"))

            // 3. Publish to Room & sync matching Firestore CloudVideoPost -> must NOT duplicate on Public Feed
            val vidId = repo.publishVideo(
                uid = uid,
                caption = "Cloud reel",
                mediaUrl = uploadedVid.mediaUrl,
                visibility = VideoVisibility.PUBLIC,
                storageMode = uploadedVid.mode,
                durationSec = uploadedVid.durationSec,
                fileSizeBytes = uploadedVid.fileSizeBytes,
                mediaType = uploadedVid.mediaType,
                title = "Sunset",
                category = "Vlogs",
                posterKey = "${VideoEarnRepository.CLOUD_POST_PREFIX}fs_post_101"
            ).getOrThrow()
            assertTrue(vidId > 0L)

            repo.syncCloudPostsToCache(
                listOf(
                    CloudVideoPost(
                        id = "fs_post_101",
                        userId = uid,
                        creatorName = "Creator BD",
                        creatorHandle = "@creator",
                        title = "Sunset",
                        caption = "Cloud reel",
                        category = "Vlogs",
                        mediaUrl = uploadedVid.mediaUrl,
                        mediaType = MediaType.VIDEO.key,
                        durationSec = 18L,
                        fileSizeBytes = uploadedVid.fileSizeBytes,
                        visibility = VideoVisibility.PUBLIC.key,
                        status = "ACTIVE",
                        moderationStatus = ModerationStatus.APPROVED.key,
                        createdAt = Timestamp.now()
                    )
                )
            )
            val matching = repo.observePublicFeedVideos().first().filter { it.videoUri == uploadedVid.mediaUrl }
            assertEquals(1, matching.size)
            assertEquals(UploadStorageMode.CLOUDINARY_CLOUD.key, matching.first().storageMode)
        } finally {
            tempImg.delete()
            tempVid.delete()
            server.stop(0)
        }
    }

    @Test
    fun `cloudinary http 400 signed preset rejection maps to actionable unsigned guidance`() = runTest {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.readBytes()
            val errJson = """{"error":{"message":"Upload preset must be whitelisted for unsigned uploads."}}""".toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(400, errJson.size.toLong())
            exchange.responseBody.use { it.write(errJson) }
        }
        server.start()

        val tempVid = File(context.cacheDir, "preset_err_vid.mp4").apply {
            writeBytes(ByteArray(32 * 1024) { 0x1F })
        }

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val cloudManager = VideoUploadManager(
                context = context,
                cloudNameOverride = "demo_cloud",
                uploadPresetOverride = "signed_preset_name",
                cloudinaryBaseUrlOverride = baseUrl
            )
            val res = cloudManager.uploadMedia(Uri.fromFile(tempVid)) { _, _, _, _, _ -> }
            assertTrue(res.isFailure)
            val err = res.exceptionOrNull() as? VideoUploadException
            assertNotNull(err)
            assertEquals(UploadErrorCode.CLOUDINARY_CONFIG_INVALID, err?.code)
            assertTrue(err!!.detail.contains("Unsigned"))
            assertTrue(err.detail.contains("signed_preset_name"))
            assertTrue(err.detail.contains("HTTP 400"))
        } finally {
            tempVid.delete()
            server.stop(0)
        }
    }
}
