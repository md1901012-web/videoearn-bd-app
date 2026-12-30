package com.example.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ContentAppealEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.VideoPostEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AppealStatus
import com.example.data.model.AppealTargetType
import com.example.data.model.AppLanguage
import com.example.data.model.MediaType
import com.example.data.model.ModerationStatus
import com.example.data.model.ThemeMode
import com.example.data.model.VideoVisibility
import com.example.ui.components.EmptyStateView
import com.example.ui.components.LinkedAccountsCard
import com.example.ui.components.VideoPosterThumbnail
import com.example.ui.components.formatCompactCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun ProfileScreen(
    user: UserProfileEntity?,
    followingCount: Int,
    allVideos: List<VideoPostEntity>,
    userAppeals: List<ContentAppealEntity>,
    language: AppLanguage,
    themeMode: ThemeMode,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onUpdateProfile: (String, String) -> Unit,
    onSubmitAppeal: (AppealTargetType, Long?, String, String) -> Unit,
    onOpenAdmin: () -> Unit,
    isAdminAuthorized: Boolean = false,
    userEmail: String? = null,
    avatarUri: String = "",
    authProviderLabel: String = "",
    isCloudinaryConfigured: Boolean = false,
    onDeleteMyVideo: (Long) -> Unit = {},
    onUpdateProfileFull: ((displayName: String, bio: String, handle: String, pickedAvatarUri: Uri?) -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showAppealDialog by remember { mutableStateOf(false) }
    var appealTargetType by remember { mutableStateOf(AppealTargetType.ACCOUNT) }
    var appealPostId by remember { mutableStateOf<Long?>(null) }
    var appealOriginalReason by remember { mutableStateOf("") }
    var videoPendingDelete by remember { mutableStateOf<VideoPostEntity?>(null) }

    val myVideos = remember(allVideos, user?.uid) {
        allVideos.filter { it.isUserUploaded && it.creatorId == user?.uid }
    }
    val totalLikes = remember(myVideos) { myVideos.sumOf { it.likesCount } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.profileTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        // Profile Header Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clickable { showEditDialog = true },
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarUri.isNotBlank()) {
                        AsyncImage(
                            model = avatarUri,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (user?.displayName ?: "C").take(1).uppercase(),
                                style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Change photo",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = user?.displayName ?: "Creator BD",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = user?.handle ?: "@creator",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (user != null && user.bio.isNotBlank()) {
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!userEmail.isNullOrBlank() || !user?.uid.isNullOrBlank() || authProviderLabel.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            val topInfo = listOfNotNull(
                                authProviderLabel.takeIf { it.isNotBlank() },
                                userEmail?.takeIf { it.isNotBlank() }
                            ).joinToString(" • ")
                            if (topInfo.isNotBlank()) {
                                Text(
                                    text = topInfo,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (user != null && user.uid.isNotBlank()) {
                                Text(
                                    text = "UID: ${user.uid.take(12)}...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Stats Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStat(formatCompactCount(user?.followersCount ?: 0), strings.followersLabel)
                    ProfileStat(formatCompactCount(followingCount), strings.followingLabel)
                    ProfileStat(myVideos.size.toString(), strings.videosLabel)
                    ProfileStat(formatCompactCount(totalLikes), strings.likesLabel)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showEditDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.editProfile)
                    }
                    if (onSignOut != null) {
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusDanger),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (language == AppLanguage.BENGALI) "লগআউট" else "Sign Out")
                        }
                    }
                }
            }
        }

        // Cloud Upload Status Banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isCloudinaryConfigured) StatusSuccess.copy(alpha = 0.12f) else StatusWarning.copy(alpha = 0.12f),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("cloud_upload_status_banner")
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isCloudinaryConfigured) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = if (isCloudinaryConfigured) StatusSuccess else StatusWarning
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCloudinaryConfigured) {
                            if (language == AppLanguage.BENGALI) "ক্লাউড ভিডিও আপলোড চালু" else "Cloud Video Upload Active"
                        } else {
                            if (language == AppLanguage.BENGALI) "ক্লাউড আপলোড সেটআপ বাকি (লোকাল মোড)" else "Local Device Mode (Cloudinary Pending)"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isCloudinaryConfigured) {
                            if (language == AppLanguage.BENGALI)
                                "আপলোড করা ভিডিও Cloudinary ও Firestore দিয়ে সব ফোনে দেখা যাবে।"
                            else
                                "Uploaded videos sync across all users via Cloudinary & Firestore."
                        } else {
                            if (language == AppLanguage.BENGALI)
                                "অন্য ফোনে ভিডিও দেখাতে GitHub Secrets-এ CLOUDINARY_CLOUD_NAME ও CLOUDINARY_UPLOAD_PRESET যুক্ত করুন।"
                            else
                                "Add CLOUDINARY_CLOUD_NAME and CLOUDINARY_UPLOAD_PRESET secrets to share videos across phones."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Linked Accounts (Google, Phone OTP +880, Facebook)
        LinkedAccountsCard(isBengali = language == AppLanguage.BENGALI)

        // Account Safety Status & Appeal Card
        val accountStatus = AccountStatus.entries.firstOrNull { it.key == user?.accountStatus } ?: AccountStatus.ACTIVE
        val statusColor = when (accountStatus) {
            AccountStatus.ACTIVE -> StatusSuccess
            AccountStatus.TEMP_SUSPENDED -> StatusWarning
            AccountStatus.PERMANENTLY_BANNED -> StatusDanger
        }
        val statusLabel = when (accountStatus) {
            AccountStatus.ACTIVE -> strings.statusActiveLabel
            AccountStatus.TEMP_SUSPENDED -> strings.statusTempSuspendedLabel
            AccountStatus.PERMANENTLY_BANNED -> strings.statusPermBannedLabel
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = statusColor.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (accountStatus == AccountStatus.ACTIVE) Icons.Filled.Shield else Icons.Filled.Block,
                        contentDescription = statusLabel,
                        tint = statusColor
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.accountStatusTitle}: $statusLabel",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Strikes: ${user?.strikeCount ?: 0} • Risk score: ${user?.riskScore ?: 0}/100",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (user != null && user.statusReason.isNotBlank()) {
                            Text(
                                text = user.statusReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = statusColor
                            )
                        }
                    }
                }
                if (accountStatus != AccountStatus.ACTIVE) {
                    OutlinedButton(
                        onClick = {
                            appealTargetType = AppealTargetType.ACCOUNT
                            appealPostId = null
                            appealOriginalReason = user?.statusReason.orEmpty()
                            showAppealDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_appeal_button")
                    ) {
                        Text(strings.submitAppealBtn)
                    }
                }
            }
        }

        // User's Recent Appeals
        if (userAppeals.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.myAppealsTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    )
                    userAppeals.take(3).forEach { appeal ->
                        val aColor = when (appeal.status) {
                            AppealStatus.ACCEPTED.key -> StatusSuccess
                            AppealStatus.REJECTED.key -> StatusDanger
                            else -> StatusWarning
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(appeal.targetType, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(appeal.status, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = aColor)
                                }
                                Text(appeal.userMessage, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (appeal.adminNote.isNotBlank()) {
                                    Text(appeal.adminNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Language & Theme Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.languageSetting, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = language == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.label) },
                            modifier = Modifier.testTag("lang_chip_${lang.code}")
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.themeSetting, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = themeMode == ThemeMode.DARK,
                        onClick = { onSelectTheme(ThemeMode.DARK) },
                        label = { Text(strings.themeDark) },
                        modifier = Modifier.testTag("theme_chip_dark")
                    )
                    FilterChip(
                        selected = themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectTheme(ThemeMode.LIGHT) },
                        label = { Text(strings.themeLight) },
                        modifier = Modifier.testTag("theme_chip_light")
                    )
                    FilterChip(
                        selected = themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectTheme(ThemeMode.SYSTEM) },
                        label = { Text(strings.themeSystem) },
                        modifier = Modifier.testTag("theme_chip_system")
                    )
                }
            }
        }

        // Admin Console Entry (strictly hidden unless server-verified Firebase Custom Claim admin == true)
        if (isAdminAuthorized) {
            Card(
                onClick = onOpenAdmin,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_admin_console_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.adminConsoleBtn,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Users, videos, ads, reward rates & payout queue",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }

        // Uploaded Videos Grid
        Text(
            text = strings.myVideos,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        )
        if (myVideos.isEmpty()) {
            EmptyStateView(
                icon = Icons.Filled.VideoLibrary,
                title = strings.noMyVideos,
                subtitle = strings.noVideoPickedHint
            )
        } else {
            myVideos.chunked(2).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { video ->
                        val displayLabel = video.caption.ifBlank { video.title }
                        val isPrivate = video.visibility == VideoVisibility.PRIVATE.key
                        val modStatus = video.moderationStatus
                        val (badgeText, badgeColor, badgeIcon) = when {
                            modStatus == ModerationStatus.BLOCKED.key -> Triple(strings.blockedBadge, StatusDanger.copy(alpha = 0.92f), Icons.Filled.Block)
                            modStatus == ModerationStatus.PENDING_REVIEW.key -> Triple(strings.inReviewBadge, StatusWarning.copy(alpha = 0.92f), Icons.Filled.Shield)
                            isPrivate -> Triple(strings.privateBadge, Color.Black.copy(alpha = 0.72f), Icons.Filled.Lock)
                            else -> Triple(strings.publicBadge, MaterialTheme.colorScheme.primary.copy(alpha = 0.88f), Icons.Filled.Public)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.75f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF0E141B))
                        ) {
                            RealOrPosterThumbnail(
                                videoUri = video.videoUri,
                                mediaType = video.mediaType,
                                posterKey = video.posterKey,
                                contentDescription = displayLabel,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = badgeColor,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = badgeIcon,
                                        contentDescription = badgeText,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                            }
                            // Owner delete control (48.dp minimum interactive target)
                            IconButton(
                                onClick = { videoPendingDelete = video },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .testTag("delete_my_video_${video.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = strings.delete,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            if (modStatus == ModerationStatus.BLOCKED.key || modStatus == ModerationStatus.PENDING_REVIEW.key) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(end = 6.dp, bottom = if (displayLabel.isNotBlank()) 34.dp else 6.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            appealTargetType = AppealTargetType.POST
                                            appealPostId = video.id
                                            appealOriginalReason = video.moderationReason
                                            showAppealDialog = true
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(
                                            text = strings.submitAppealBtn,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                            if (displayLabel.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomStart)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showEditDialog) {
        var nameInput by remember { mutableStateOf(user?.displayName.orEmpty()) }
        var handleInput by remember { mutableStateOf(user?.handle.orEmpty().removePrefix("@")) }
        var bioInput by remember { mutableStateOf(user?.bio.orEmpty()) }
        var pickedAvatarUri by remember { mutableStateOf<Uri?>(null) }
        val avatarPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) pickedAvatarUri = uri
        }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(strings.editProfile) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val previewModel = pickedAvatarUri ?: avatarUri.takeIf { it.isNotBlank() }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clickable {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("edit_avatar_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (previewModel != null) {
                            AsyncImage(
                                model = previewModel,
                                contentDescription = "Profile photo preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = "Pick photo", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (language == AppLanguage.BENGALI) "প্রোফাইল ছবি বদলান" else "Change Photo")
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { if (it.length <= 36) nameInput = it },
                        label = { Text(strings.displayNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { input ->
                            handleInput = input.removePrefix("@").lowercase().filter {
                                it.isLetterOrDigit() || it == '.' || it == '_'
                            }.take(24)
                        },
                        label = { Text(if (language == AppLanguage.BENGALI) "ইউজারনেম (@username)" else "Username") },
                        prefix = { Text("@") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bioInput,
                        onValueChange = { if (it.length <= 160) bioInput = it },
                        label = { Text(strings.bioLabel) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val fullUpdater = onUpdateProfileFull
                    if (fullUpdater != null) {
                        fullUpdater(nameInput, bioInput, handleInput, pickedAvatarUri)
                    } else {
                        onUpdateProfile(nameInput, bioInput)
                    }
                    showEditDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text(strings.cancel) }
            }
        )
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
                        onSubmitAppeal(appealTargetType, appealPostId, appealOriginalReason, appealText)
                        showAppealDialog = false
                    },
                    enabled = appealText.trim().length >= 5
                ) { Text(strings.sendAppealBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showAppealDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    val pendingDelete = videoPendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { videoPendingDelete = null },
            title = {
                Text(if (language == AppLanguage.BENGALI) "ভিডিও মুছে ফেলবেন?" else "Delete this video?")
            },
            text = {
                Text(
                    if (language == AppLanguage.BENGALI)
                        "এই ভিডিওটি আপনার প্রোফাইল এবং ফিড থেকে মুছে ফেলা হবে।"
                    else
                        "This will permanently remove your video from your profile and the feed."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMyVideo(pendingDelete.id)
                        videoPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                    modifier = Modifier.testTag("confirm_delete_video_button")
                ) {
                    Text(strings.delete, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { videoPendingDelete = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RealOrPosterThumbnail(
    videoUri: String?,
    mediaType: String,
    posterKey: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    if (!videoUri.isNullOrBlank() && mediaType == MediaType.IMAGE.key) {
        AsyncImage(
            model = Uri.parse(videoUri),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else if (!videoUri.isNullOrBlank()) {
        val frameBitmap by produceState<Bitmap?>(initialValue = null, videoUri) {
            value = withContext(Dispatchers.IO) {
                val retriever = MediaMetadataRetriever()
                try {
                    val uri = Uri.parse(videoUri)
                    if (uri.scheme == "http" || uri.scheme == "https") {
                        retriever.setDataSource(videoUri, emptyMap())
                    } else {
                        retriever.setDataSource(context, uri)
                    }
                    retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    null
                } finally {
                    try {
                        retriever.release()
                    } catch (_: Exception) {
                        // ignore
                    }
                }
            }
        }
        val bmp = frameBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier
            )
        } else {
            Box(
                modifier = modifier.background(Color(0xFF121B22)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(36.dp)
                )
            }
        }
    } else if (posterKey.isNotBlank()) {
        VideoPosterThumbnail(
            posterKey = posterKey,
            contentDescription = contentDescription,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(Color(0xFF121B22)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
