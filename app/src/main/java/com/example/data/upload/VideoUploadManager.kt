package com.example.data.upload

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.BuildConfig
import com.example.data.model.MediaType
import com.example.data.model.UploadErrorCode
import com.example.data.model.UploadStorageMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.math.roundToInt

data class VideoUploadResult(
    val mediaUrl: String,
    val mediaType: MediaType,
    val mode: UploadStorageMode,
    val durationSec: Int,
    val fileSizeBytes: Long,
    val fileName: String
)

enum class CloudinaryReadiness {
    CONFIGURED,
    MISSING_BOTH,
    MISSING_CLOUD_NAME,
    MISSING_UPLOAD_PRESET
}

data class MediaInspection(
    val mediaType: MediaType,
    val mimeType: String,
    val fileName: String?,
    val fileSizeBytes: Long
)

class VideoUploadException(
    val code: UploadErrorCode,
    val detail: String = ""
) : Exception(detail.ifBlank { code.name })

/**
 * Handles real photo & video validation, metadata extraction, and upload with live byte progress.
 *
 * - Supports both images (max 15 MB) and videos (max 100 MB).
 * - When free-tier unsigned Cloudinary credentials (CLOUDINARY_CLOUD_NAME and
 *   CLOUDINARY_UPLOAD_PRESET) are configured in BuildConfig via AI Studio Secrets, uploads
 *   directly to Cloudinary over HTTPS (/image/upload or /video/upload).
 * - When Cloudinary is not configured yet, never fakes a cloud upload: copies the real
 *   selected media bytes into persistent app-internal storage (filesDir/uploaded_media/) so
 *   playback survives app restarts, and transparently reports UploadStorageMode.LOCAL_DEVICE.
 */
class VideoUploadManager(
    private val context: Context,
    private val cloudNameOverride: String? = null,
    private val uploadPresetOverride: String? = null,
    private val cloudinaryBaseUrlOverride: String = DEFAULT_CLOUDINARY_BASE_URL
) {

    private val cloudName: String = (cloudNameOverride ?: BuildConfig.CLOUDINARY_CLOUD_NAME)
        .trim()
        .trim('"', '\'')
    private val uploadPreset: String = (uploadPresetOverride ?: BuildConfig.CLOUDINARY_UPLOAD_PRESET)
        .trim()
        .trim('"', '\'')
    private val cloudinaryBaseUrl: String = cloudinaryBaseUrlOverride.trim().trimEnd('/')

    val isCloudinaryConfigured: Boolean
        get() = cloudName.isNotBlank() && uploadPreset.isNotBlank()

    fun checkCloudinaryReadiness(): CloudinaryReadiness = when {
        cloudName.isBlank() && uploadPreset.isBlank() -> CloudinaryReadiness.MISSING_BOTH
        cloudName.isBlank() -> CloudinaryReadiness.MISSING_CLOUD_NAME
        uploadPreset.isBlank() -> CloudinaryReadiness.MISSING_UPLOAD_PRESET
        else -> CloudinaryReadiness.CONFIGURED
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(180, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .build()
    }

    fun inspectMedia(uri: Uri): Result<MediaInspection> {
        return try {
            val mimeType = context.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()
            val fileName = resolveDisplayName(uri)
            val ext = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase(Locale.US).orEmpty()

            val mediaType = when {
                mimeType.startsWith("image/") -> MediaType.IMAGE
                mimeType.startsWith("video/") -> MediaType.VIDEO
                ext in IMAGE_EXTENSIONS -> MediaType.IMAGE
                ext in VIDEO_EXTENSIONS -> MediaType.VIDEO
                else -> return Result.failure(
                    VideoUploadException(
                        UploadErrorCode.UNSUPPORTED_MEDIA_TYPE,
                        "MIME: ${mimeType.ifBlank { "unknown" }}"
                    )
                )
            }
            val resolvedMime = when {
                mimeType.startsWith("image/") || mimeType.startsWith("video/") -> mimeType
                mediaType == MediaType.IMAGE -> "image/jpeg"
                else -> "video/mp4"
            }
            val size = resolveFileSize(uri)
            if (size == 0L) {
                return Result.failure(
                    VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, "Selected file is empty")
                )
            }
            val limit = if (mediaType == MediaType.IMAGE) MAX_IMAGE_SIZE_BYTES else MAX_VIDEO_SIZE_BYTES
            if (size > limit) {
                return Result.failure(
                    VideoUploadException(UploadErrorCode.FILE_TOO_LARGE, "Size: ${formatMb(size)}")
                )
            }
            Result.success(MediaInspection(mediaType, resolvedMime, fileName, size))
        } catch (e: SecurityException) {
            Result.failure(VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, e.localizedMessage.orEmpty()))
        } catch (e: Exception) {
            Result.failure(VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, e.localizedMessage.orEmpty()))
        }
    }

    suspend fun uploadMedia(
        mediaUri: Uri,
        onProgress: (progress: Float, bytesSent: Long, totalBytes: Long, mode: UploadStorageMode, mediaType: MediaType) -> Unit
    ): Result<VideoUploadResult> = withContext(Dispatchers.IO) {
        try {
            val inspection = inspectMedia(mediaUri).getOrElse { return@withContext Result.failure(it) }
            val durationSec = if (inspection.mediaType == MediaType.VIDEO) {
                extractDurationSeconds(mediaUri)
            } else {
                0
            }
            val defaultName = if (inspection.mediaType == MediaType.IMAGE) {
                "photo_${System.currentTimeMillis()}.jpg"
            } else {
                "video_${System.currentTimeMillis()}.mp4"
            }
            val safeFileName = inspection.fileName?.takeIf { it.isNotBlank() } ?: defaultName

            if (isCloudinaryConfigured) {
                val result = uploadToCloudinary(
                    uri = mediaUri,
                    inspection = inspection,
                    fileName = safeFileName,
                    fallbackDurationSec = durationSec,
                    onProgress = onProgress
                )
                Result.success(result)
            } else {
                val result = saveLocallyPersistently(
                    uri = mediaUri,
                    inspection = inspection,
                    fileName = safeFileName,
                    durationSec = durationSec,
                    onProgress = onProgress
                )
                Result.success(result)
            }
        } catch (e: VideoUploadException) {
            Result.failure(e)
        } catch (e: UnknownHostException) {
            Result.failure(VideoUploadException(UploadErrorCode.NO_INTERNET, e.localizedMessage.orEmpty()))
        } catch (e: ConnectException) {
            Result.failure(VideoUploadException(UploadErrorCode.NO_INTERNET, e.localizedMessage.orEmpty()))
        } catch (e: SocketTimeoutException) {
            Result.failure(VideoUploadException(UploadErrorCode.TIMEOUT, e.localizedMessage.orEmpty()))
        } catch (e: InterruptedIOException) {
            Result.failure(VideoUploadException(UploadErrorCode.TIMEOUT, e.localizedMessage.orEmpty()))
        } catch (e: SSLException) {
            Result.failure(VideoUploadException(UploadErrorCode.NO_INTERNET, e.localizedMessage.orEmpty()))
        } catch (e: SecurityException) {
            Result.failure(VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, e.localizedMessage.orEmpty()))
        } catch (e: IOException) {
            Result.failure(VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, e.localizedMessage.orEmpty()))
        } catch (e: Exception) {
            Result.failure(VideoUploadException(UploadErrorCode.UNKNOWN, e.localizedMessage.orEmpty()))
        }
    }

    private fun uploadToCloudinary(
        uri: Uri,
        inspection: MediaInspection,
        fileName: String,
        fallbackDurationSec: Int,
        onProgress: (Float, Long, Long, UploadStorageMode, MediaType) -> Unit
    ): VideoUploadResult {
        if (cloudName.any { it.isWhitespace() || it == '/' } || cloudName.contains("cloudinary.com", ignoreCase = true)) {
            throw VideoUploadException(
                code = UploadErrorCode.CLOUDINARY_CONFIG_INVALID,
                detail = "CLOUDINARY_CLOUD_NAME সঠিক নয় ('$cloudName')। শুধু Cloud Name দিন, সম্পূর্ণ URL নয়।"
            )
        }
        val resourceSegment = if (inspection.mediaType == MediaType.IMAGE) "image" else "video"
        val endpoint = "$cloudinaryBaseUrl/v1_1/$cloudName/$resourceSegment/upload"
        val maxBytes = if (inspection.mediaType == MediaType.IMAGE) MAX_IMAGE_SIZE_BYTES else MAX_VIDEO_SIZE_BYTES
        val mediaTypeObj = inspection.mimeType.toMediaTypeOrNull()
        val safeUploadFileName = fileName.replace(Regex("[\\r\\n\"]"), "_").ifBlank { "media_upload" }

        var actualBytesSent = 0L
        val countingFileBody = object : RequestBody() {
            override fun contentType() = mediaTypeObj
            override fun contentLength(): Long = if (inspection.fileSizeBytes > 0L) inspection.fileSizeBytes else -1L
            override fun isOneShot(): Boolean = true

            override fun writeTo(sink: BufferedSink) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, "Cannot open media stream")
                val buffer = ByteArray(BUFFER_SIZE)
                var totalRead = 0L
                var lastEmitTime = 0L
                input.use { stream ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        totalRead += read
                        if (totalRead > maxBytes) {
                            throw VideoUploadException(UploadErrorCode.FILE_TOO_LARGE, "Exceeded size limit")
                        }
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_THROTTLE_MS) {
                            lastEmitTime = now
                            val denom = if (inspection.fileSizeBytes > 0L) inspection.fileSizeBytes else totalRead.coerceAtLeast(1L)
                            val pct = (totalRead.toFloat() / denom.toFloat()).coerceIn(0f, 0.96f)
                            onProgress(pct, totalRead, inspection.fileSizeBytes.coerceAtLeast(totalRead), UploadStorageMode.CLOUDINARY_CLOUD, inspection.mediaType)
                        }
                    }
                }
                if (totalRead <= 0L) {
                    throw VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, "Empty media stream")
                }
                actualBytesSent = totalRead
                onProgress(0.97f, totalRead, inspection.fileSizeBytes.coerceAtLeast(totalRead), UploadStorageMode.CLOUDINARY_CLOUD, inspection.mediaType)
            }
        }

        val multipartBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", uploadPreset)
            .addFormDataPart("file", safeUploadFileName, countingFileBody)
            .build()

        val request = Request.Builder()
            .url(endpoint)
            .post(multipartBody)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiMsg = try {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
                } catch (_: Exception) {
                    ""
                }
                val code = when (response.code) {
                    400, 401, 403, 404 -> UploadErrorCode.CLOUDINARY_CONFIG_INVALID
                    413 -> UploadErrorCode.FILE_TOO_LARGE
                    else -> UploadErrorCode.SERVER_ERROR
                }
                val detailMsg = when {
                    apiMsg.contains("whitelisted for unsigned", ignoreCase = true) ||
                        apiMsg.contains("unsigned", ignoreCase = true) ->
                        "HTTP ${response.code}: Cloudinary-তে '$uploadPreset' preset-টির Signing Mode 'Unsigned' করা নেই। Dashboard → Settings → Upload → Upload presets থেকে Signing Mode = Unsigned করে Save করুন। ($apiMsg)"
                    apiMsg.contains("upload preset not found", ignoreCase = true) ->
                        "HTTP ${response.code}: '$uploadPreset' নামের কোনো Upload Preset Cloudinary-তে পাওয়া যায়নি। ($apiMsg)"
                    apiMsg.isNotBlank() -> "HTTP ${response.code}: $apiMsg"
                    else -> "HTTP ${response.code}"
                }
                throw VideoUploadException(
                    code = code,
                    detail = detailMsg
                )
            }

            val json = JSONObject(rawBody)
            val secureUrl = json.optString("secure_url")
            if (!secureUrl.startsWith("https://")) {
                throw VideoUploadException(UploadErrorCode.SERVER_ERROR, "Missing HTTPS secure_url in response")
            }
            val serverDuration = json.optDouble("duration", 0.0).roundToInt()
            val serverBytes = json.optLong("bytes", actualBytesSent)
            val finalDuration = if (fallbackDurationSec > 0) fallbackDurationSec else serverDuration.coerceAtLeast(0)
            onProgress(1f, serverBytes, serverBytes, UploadStorageMode.CLOUDINARY_CLOUD, inspection.mediaType)

            return VideoUploadResult(
                mediaUrl = secureUrl,
                mediaType = inspection.mediaType,
                mode = UploadStorageMode.CLOUDINARY_CLOUD,
                durationSec = finalDuration,
                fileSizeBytes = serverBytes,
                fileName = fileName
            )
        }
    }

    private fun saveLocallyPersistently(
        uri: Uri,
        inspection: MediaInspection,
        fileName: String,
        durationSec: Int,
        onProgress: (Float, Long, Long, UploadStorageMode, MediaType) -> Unit
    ): VideoUploadResult {
        val dir = File(context.filesDir, UPLOAD_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val ext = when {
            inspection.mediaType == MediaType.IMAGE && inspection.mimeType.contains("png") -> "png"
            inspection.mediaType == MediaType.IMAGE && inspection.mimeType.contains("webp") -> "webp"
            inspection.mediaType == MediaType.IMAGE -> "jpg"
            else -> "mp4"
        }
        val prefix = if (inspection.mediaType == MediaType.IMAGE) "img" else "vid"
        val destFile = File(dir, "${prefix}_${UUID.randomUUID()}.$ext")
        val maxBytes = if (inspection.mediaType == MediaType.IMAGE) MAX_IMAGE_SIZE_BYTES else MAX_VIDEO_SIZE_BYTES
        val input = context.contentResolver.openInputStream(uri)
            ?: throw VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, "Unable to read picked file")

        var totalCopied = 0L
        var lastEmitTime = 0L
        val buffer = ByteArray(BUFFER_SIZE)
        try {
            input.use { stream ->
                FileOutputStream(destFile).use { out ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        totalCopied += read
                        if (totalCopied > maxBytes) {
                            throw VideoUploadException(UploadErrorCode.FILE_TOO_LARGE, "Exceeded size limit")
                        }
                        out.write(buffer, 0, read)
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= PROGRESS_THROTTLE_MS) {
                            lastEmitTime = now
                            val denom = if (inspection.fileSizeBytes > 0L) inspection.fileSizeBytes else totalCopied.coerceAtLeast(1L)
                            val pct = (totalCopied.toFloat() / denom.toFloat()).coerceIn(0f, 0.98f)
                            onProgress(pct, totalCopied, inspection.fileSizeBytes.coerceAtLeast(totalCopied), UploadStorageMode.LOCAL_DEVICE, inspection.mediaType)
                        }
                    }
                    out.flush()
                }
            }
        } catch (e: Exception) {
            if (destFile.exists()) destFile.delete()
            throw e
        }

        if (!destFile.exists() || totalCopied <= 0L) {
            if (destFile.exists()) destFile.delete()
            throw VideoUploadException(UploadErrorCode.FILE_EMPTY_OR_UNREADABLE, "Saved file is empty")
        }

        onProgress(1f, totalCopied, totalCopied, UploadStorageMode.LOCAL_DEVICE, inspection.mediaType)
        return VideoUploadResult(
            mediaUrl = Uri.fromFile(destFile).toString(),
            mediaType = inspection.mediaType,
            mode = UploadStorageMode.LOCAL_DEVICE,
            durationSec = durationSec,
            fileSizeBytes = totalCopied,
            fileName = fileName
        )
    }

    private fun resolveFileSize(uri: Uri): Long {
        if (uri.scheme == "file") {
            val f = uri.path?.let { File(it) }
            if (f != null && f.exists()) return f.length()
        }
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val size = cursor.getLong(idx)
                        if (size >= 0L) return size
                    }
                }
            }
        } catch (_: Exception) {
            // Fall through to AssetFileDescriptor
        }
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.lastPathSegment
        }
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractDurationSeconds(uri: Uri): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).toInt().coerceAtLeast(0)
        } catch (_: Exception) {
            0
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // ignore
            }
        }
    }

    companion object {
        const val DEFAULT_CLOUDINARY_BASE_URL = "https://api.cloudinary.com"
        const val MAX_IMAGE_SIZE_BYTES = 15L * 1024L * 1024L // 15 MB
        const val MAX_VIDEO_SIZE_BYTES = 100L * 1024L * 1024L // 100 MB
        private const val UPLOAD_DIR_NAME = "uploaded_media"
        private const val BUFFER_SIZE = 64 * 1024
        private const val PROGRESS_THROTTLE_MS = 80L
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mov", "mkv", "webm", "3gp", "avi", "m4v")

        fun formatMb(bytes: Long): String {
            val mb = bytes.toDouble() / (1024.0 * 1024.0)
            return "%.1f MB".format(Locale.US, mb)
        }
    }
}
