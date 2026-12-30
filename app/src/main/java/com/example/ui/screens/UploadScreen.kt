package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.AppLanguage
import com.example.data.model.AppealTargetType
import com.example.data.model.MediaType
import com.example.data.model.UploadErrorCode
import com.example.data.model.UploadStorageMode
import com.example.data.model.VideoUploadState
import com.example.data.model.VideoVisibility
import com.example.data.upload.VideoUploadManager
import com.example.ui.components.VideoPlayerSurface
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun UploadScreen(
    pickedVideoUri: Uri?,
    pickedMediaType: MediaType,
    uploadState: VideoUploadState,
    onPickVideo: (Uri) -> Unit,
    onPostVideo: (title: String, caption: String, category: String, visibility: VideoVisibility) -> Unit,
    onSubmitAppeal: (AppealTargetType, Long?, String, String) -> Unit,
    onBack: () -> Unit,
    onDoneNavigate: (VideoVisibility) -> Unit,
    onDismissError: () -> Unit,
    isCloudinaryConfigured: Boolean = false,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var title by rememberSaveable(pickedVideoUri?.toString()) { mutableStateOf("") }
    var caption by rememberSaveable(pickedVideoUri?.toString()) { mutableStateOf("") }
    var category by rememberSaveable(pickedVideoUri?.toString()) { mutableStateOf("Entertainment") }
    var visibility by rememberSaveable { mutableStateOf(VideoVisibility.PUBLIC) }
    var showAppealDialog by remember { mutableStateOf(false) }
    var appealTarget by remember { mutableStateOf(AppealTargetType.POST) }
    var appealPostId by remember { mutableStateOf<Long?>(null) }
    var appealReason by remember { mutableStateOf("") }

    val isUploading = uploadState is VideoUploadState.Uploading
    val isSuccess = uploadState is VideoUploadState.Success
    val isTerminalOverlay = isSuccess || uploadState is VideoUploadState.SentForReview || uploadState is VideoUploadState.Blocked

    BackHandler(enabled = !isUploading) {
        if (uploadState is VideoUploadState.Success) {
            onDoneNavigate(uploadState.visibility)
        } else {
            onBack()
        }
    }

    // Zero-permission Android Photo Picker accepting BOTH Photos and Videos
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickVideo(uri)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .imePadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Minimal Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (!isUploading) {
                            if (uploadState is VideoUploadState.Success) {
                                onDoneNavigate(uploadState.visibility)
                            } else {
                                onBack()
                            }
                        }
                    },
                    enabled = !isUploading,
                    modifier = Modifier.testTag("upload_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.cancel,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = strings.createPostTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (pickedVideoUri != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Text(
                            text = if (pickedMediaType == MediaType.IMAGE) strings.photoBadge else strings.videoBadge,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Scrollable Composer Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Photo OR Video Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(310.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xFF0A0F14))
                        .clickable(enabled = !isUploading) {
                            mediaPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        .testTag("upload_video_preview"),
                    contentAlignment = Alignment.Center
                ) {
                    if (pickedVideoUri != null) {
                        VideoPlayerSurface(
                            videoUri = pickedVideoUri.toString(),
                            posterKey = "",
                            isActivePage = !isTerminalOverlay,
                            isPlaying = !isUploading && !isTerminalOverlay,
                            mediaType = pickedMediaType.key,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!isUploading) {
                            Surface(
                                onClick = {
                                    mediaPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(12.dp)
                                    .height(48.dp)
                                    .testTag("upload_change_video_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = strings.changeVideoBtn,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.changeVideoBtn,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VideoLibrary,
                                    contentDescription = strings.tapToSelectVideo,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = strings.tapToSelectVideo,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Honest Cloudinary Cloud Upload Connection Indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_storage_status_row"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isBn = strings.language == AppLanguage.BENGALI
                    Text(
                        text = if (isCloudinaryConfigured) {
                            if (isBn) "Cloudinary ক্লাউড আপলোড প্রস্তুত" else "Cloudinary Cloud Upload Ready"
                        } else {
                            if (isBn) "Pending Setup: Cloudinary সেট নেই (শুধু ফোনে সেভ হবে)"
                            else "Pending Setup: Cloudinary not set (saves locally on this device)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    com.example.ui.components.StatusPill(
                        statusKey = if (isCloudinaryConfigured) "APPROVED" else "PENDING_SETUP"
                    )
                }

                // Optional Video Title Input
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 100) title = it },
                    label = { Text(strings.videoTitleLabel) },
                    placeholder = { Text(strings.optionalCaptionHint) },
                    enabled = !isUploading,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_title_input")
                )

                // Category Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.categoryLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val categories = listOf("Entertainment", "Comedy", "Tech", "Vlogs", "Education", "Music")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.take(3).forEach { cat ->
                            CategoryChip(
                                selected = category == cat,
                                enabled = !isUploading,
                                label = cat,
                                onClick = { category = cat },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.drop(3).forEach { cat ->
                            CategoryChip(
                                selected = category == cat,
                                enabled = !isUploading,
                                label = cat,
                                onClick = { category = cat },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Single Optional Caption Input
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 240) caption = it },
                    label = { Text(strings.videoCaptionLabel) },
                    placeholder = { Text(strings.optionalCaptionHint) },
                    enabled = !isUploading,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_caption_input")
                )

                // Simple Public / Private Selector (Public default)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.visibilityLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VisibilityOptionCard(
                            selected = visibility == VideoVisibility.PUBLIC,
                            enabled = !isUploading,
                            icon = Icons.Filled.Public,
                            title = strings.publicOption,
                            subtitle = strings.publicSubtitle,
                            onClick = { visibility = VideoVisibility.PUBLIC },
                            tag = "visibility_public_option",
                            modifier = Modifier.weight(1f)
                        )
                        VisibilityOptionCard(
                            selected = visibility == VideoVisibility.PRIVATE,
                            enabled = !isUploading,
                            icon = Icons.Filled.Lock,
                            title = strings.privateOption,
                            subtitle = strings.privateSubtitle,
                            onClick = { visibility = VideoVisibility.PRIVATE },
                            tag = "visibility_private_option",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Inline Failure Card with simple reason + solution
                if (uploadState is VideoUploadState.Error) {
                    val (reason, solution) = resolveErrorCopy(uploadState.code, strings)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StatusDanger.copy(alpha = 0.12f)),
                        border = BorderStroke(1.dp, StatusDanger.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("upload_error_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = strings.uploadFailedTitle,
                                    tint = StatusDanger,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = strings.uploadFailedTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StatusDanger
                                )
                            }
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${strings.solutionPrefix} $solution",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uploadState.detail.isNotBlank()) {
                                Text(
                                    text = uploadState.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusDanger.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onDismissError()
                                        mediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text(strings.changeVideoBtn)
                                }
                                Button(
                                    onClick = { onPostVideo(title, caption, category, visibility) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("upload_retry_button")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.retryUploadBtn)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
            }

            // Large Pinned Bottom Post Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Button(
                    onClick = { onPostVideo(title, caption, category, visibility) },
                    enabled = pickedVideoUri != null && !isUploading && !isTerminalOverlay,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("upload_post_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = strings.postVideoBtn,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // Real Progress Overlay
        AnimatedVisibility(
            visible = uploadState is VideoUploadState.Uploading,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val state = uploadState as? VideoUploadState.Uploading
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .clickable(enabled = false) {},
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .testTag("upload_progress_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val pct = ((state?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = strings.uploadingVideo,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (state?.mode == UploadStorageMode.CLOUDINARY_CLOUD)
                                strings.uploadingCloudSub
                            else
                                strings.uploadingLocalSub,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        LinearProgressIndicator(
                            progress = { (state?.progress ?: 0f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50)),
                            strokeCap = StrokeCap.Round
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val bytesInfo = if ((state?.totalBytes ?: 0L) > 0L) {
                                "${VideoUploadManager.formatMb(state?.bytesSent ?: 0L)} / ${VideoUploadManager.formatMb(state?.totalBytes ?: 0L)}"
                            } else {
                                ""
                            }
                            Text(
                                text = bytesInfo,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Success Overlay
        AnimatedVisibility(
            visible = uploadState is VideoUploadState.Success,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val state = uploadState as? VideoUploadState.Success
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .testTag("upload_success_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(StatusSuccess.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = strings.videoPostedSuccessTitle,
                                tint = StatusSuccess,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        Text(
                            text = if (state?.mediaType == MediaType.IMAGE) strings.postPostedSuccessTitle else strings.videoPostedSuccessTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        val detailText = when {
                            state?.visibility == VideoVisibility.PRIVATE -> strings.videoPostedPrivateSub
                            state?.mode == UploadStorageMode.CLOUDINARY_CLOUD -> strings.videoPostedPublicCloudSub
                            else -> strings.videoPostedPublicLocalSub
                        }
                        Text(
                            text = detailText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onDoneNavigate(state?.visibility ?: VideoVisibility.PUBLIC) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("upload_done_button")
                        ) {
                            Text(
                                text = if (state?.visibility == VideoVisibility.PRIVATE)
                                    strings.viewInProfileBtn
                                else
                                    strings.viewInFeedBtn,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }

        // Sent for Admin Review Overlay
        AnimatedVisibility(
            visible = uploadState is VideoUploadState.SentForReview,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val state = uploadState as? VideoUploadState.SentForReview
            val reason = if (strings.language == AppLanguage.BENGALI) state?.reasonBn.orEmpty() else state?.reasonEn.orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .testTag("upload_review_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(StatusWarning.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = strings.sentForReviewTitle,
                                tint = StatusWarning,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Text(
                            text = strings.sentForReviewTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        OutlinedButton(
                            onClick = {
                                appealTarget = AppealTargetType.POST
                                appealPostId = state?.videoId
                                appealReason = state?.reasonEn.orEmpty()
                                showAppealDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(strings.submitAppealBtn)
                        }
                        Button(
                            onClick = { onDoneNavigate(VideoVisibility.PRIVATE) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(strings.viewInProfileBtn)
                        }
                    }
                }
            }
        }

        // Blocked Overlay (Severe Content Violation)
        AnimatedVisibility(
            visible = uploadState is VideoUploadState.Blocked,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val state = uploadState as? VideoUploadState.Blocked
            val reason = if (strings.language == AppLanguage.BENGALI) state?.reasonBn.orEmpty() else state?.reasonEn.orEmpty()
            val statusNotice = when (state?.accountStatus) {
                AccountStatus.PERMANENTLY_BANNED -> strings.statusPermBannedLabel
                AccountStatus.TEMP_SUSPENDED -> strings.statusTempSuspendedLabel
                else -> strings.statusActiveLabel
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.8f)),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .testTag("upload_blocked_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(StatusDanger.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Block,
                                contentDescription = strings.blockedTitle,
                                tint = StatusDanger,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Text(
                            text = strings.blockedTitle,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = StatusDanger,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StatusDanger.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "$statusNotice • Strike #${state?.strikeCount ?: 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = StatusDanger,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                appealTarget = AppealTargetType.ACCOUNT
                                appealPostId = state?.postId
                                appealReason = state?.reasonEn.orEmpty()
                                showAppealDialog = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("upload_appeal_button")
                        ) {
                            Text(strings.submitAppealBtn)
                        }
                        Button(
                            onClick = { onDoneNavigate(VideoVisibility.PRIVATE) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(strings.viewInProfileBtn)
                        }
                    }
                }
            }
        }
    }

    if (showAppealDialog) {
        var appealText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAppealDialog = false },
            title = { Text(strings.appealDialogTitle) },
            text = {
                OutlinedTextField(
                    value = appealText,
                    onValueChange = { if (it.length <= 400) appealText = it },
                    placeholder = { Text(strings.appealMessageHint) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSubmitAppeal(appealTarget, appealPostId, appealReason, appealText)
                        showAppealDialog = false
                    },
                    enabled = appealText.trim().length >= 5
                ) {
                    Text(strings.sendAppealBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAppealDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun CategoryChip(
    selected: Boolean,
    enabled: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.height(48.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor
            )
        }
    }
}

@Composable
private fun VisibilityOptionCard(
    selected: Boolean,
    enabled: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val bgColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .height(82.dp)
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

private fun resolveErrorCopy(
    code: UploadErrorCode,
    strings: com.example.ui.i18n.AppStrings
): Pair<String, String> = when (code) {
    UploadErrorCode.NO_VIDEO_SELECTED -> strings.errNoVideoReason to strings.errNoVideoSolution
    UploadErrorCode.UNSUPPORTED_MEDIA_TYPE -> strings.errUnsupportedReason to strings.errUnsupportedSolution
    UploadErrorCode.FILE_TOO_LARGE -> strings.errTooLargeReason to strings.errTooLargeSolution
    UploadErrorCode.FILE_EMPTY_OR_UNREADABLE -> strings.errUnreadableReason to strings.errUnreadableSolution
    UploadErrorCode.NO_INTERNET -> strings.errNoInternetReason to strings.errNoInternetSolution
    UploadErrorCode.TIMEOUT -> strings.errTimeoutReason to strings.errTimeoutSolution
    UploadErrorCode.CLOUDINARY_CONFIG_INVALID -> strings.errConfigReason to strings.errConfigSolution
    UploadErrorCode.ACCOUNT_TEMP_SUSPENDED -> strings.errTempSuspendedReason to strings.errTempSuspendedSolution
    UploadErrorCode.ACCOUNT_PERMANENTLY_BANNED -> strings.errPermBannedReason to strings.errPermBannedSolution
    UploadErrorCode.SERVER_ERROR, UploadErrorCode.UNKNOWN -> strings.errGenericReason to strings.errGenericSolution
}
