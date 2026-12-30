package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ContentAppealEntity
import com.example.data.local.FraudLogEntity
import com.example.data.local.RewardConfigEntity
import com.example.data.local.UserProfileEntity
import com.example.data.local.VideoPostEntity
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.model.AccountStatus
import com.example.data.model.AppealStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.SeparatedEarningsSummary
import com.example.data.model.WithdrawalStatus
import com.example.ui.components.BackendNoticeBanner
import com.example.ui.components.ProviderBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBdt
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

private enum class AdminTab { OVERVIEW, REVENUE, REVIEW, PAYOUTS, VIDEOS, USERS, CONFIG }

@Composable
fun AdminDashboardScreen(
    users: List<UserProfileEntity>,
    videos: List<VideoPostEntity>,
    pendingReviewVideos: List<VideoPostEntity>,
    appeals: List<ContentAppealEntity>,
    withdrawals: List<WithdrawalRequestEntity>,
    fraudLogs: List<FraudLogEntity>,
    config: RewardConfigEntity,
    onBack: () -> Unit,
    onApproveWithdrawal: (Long, String, String) -> Unit,
    onRejectWithdrawal: (Long, String) -> Unit,
    onToggleVideoReward: (Long) -> Unit,
    onToggleVideoVisibility: (Long) -> Unit,
    onDeleteVideo: (Long) -> Unit,
    onApproveReviewPost: (Long) -> Unit,
    onBlockReviewPost: (Long, String) -> Unit,
    onResolveAppeal: (Long, Boolean, String) -> Unit,
    onSetUserAccountStatus: (String, AccountStatus, String) -> Unit,
    onToggleUserSuspension: (String) -> Unit,
    onSaveConfig: (RewardConfigEntity) -> Unit,
    isAdminAuthorized: Boolean = false,
    separatedEarnings: SeparatedEarningsSummary = SeparatedEarningsSummary(),
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    if (!isAdminAuthorized) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = StatusDanger,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (strings.language == com.example.data.model.AppLanguage.BENGALI)
                    "অ্যাক্সেস নিষিদ্ধ / Admin যাচাই ব্যর্থ"
                else "Access Denied — Admin Verification Required",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (strings.language == com.example.data.model.AppLanguage.BENGALI)
                    "শুধুমাত্র Firebase Server-verified Admin (Custom Claim admin=true) এই প্যানেল ব্যবহার করতে পারবেন।"
                else "Only accounts with a server-verified Firebase Custom Claim (admin=true) may access this console.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("admin_access_denied_message")
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onBack,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("admin_denied_back_button")
            ) {
                Text(if (strings.language == com.example.data.model.AppLanguage.BENGALI) "ফিরে যান" else "Go Back")
            }
        }
        return
    }
    var activeTab by remember { mutableStateOf(AdminTab.OVERVIEW) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = strings.adminTitle,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        }

        // Tab Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = activeTab == AdminTab.OVERVIEW,
                    onClick = { activeTab = AdminTab.OVERVIEW },
                    label = { Text(strings.adminOverview) }
                )
            }
            item {
                FilterChip(
                    selected = activeTab == AdminTab.REVENUE,
                    onClick = { activeTab = AdminTab.REVENUE },
                    label = {
                        Text(
                            if (strings.language == com.example.data.model.AppLanguage.BENGALI)
                                "মালিকের আয় (AdMob)"
                            else "Owner Revenue"
                        )
                    },
                    modifier = Modifier.testTag("admin_owner_revenue_tab")
                )
            }
            item {
                val pendingTotal = pendingReviewVideos.size + appeals.count { it.status == AppealStatus.PENDING.key }
                FilterChip(
                    selected = activeTab == AdminTab.REVIEW,
                    onClick = { activeTab = AdminTab.REVIEW },
                    label = { Text("${strings.adminReviewTab} ($pendingTotal)") },
                    modifier = Modifier.testTag("admin_review_tab")
                )
            }
            item {
                FilterChip(
                    selected = activeTab == AdminTab.PAYOUTS,
                    onClick = { activeTab = AdminTab.PAYOUTS },
                    label = { Text("${strings.adminWithdrawals} (${withdrawals.count { it.status == WithdrawalStatus.PENDING_VERIFICATION.key }})") }
                )
            }
            item {
                FilterChip(
                    selected = activeTab == AdminTab.VIDEOS,
                    onClick = { activeTab = AdminTab.VIDEOS },
                    label = { Text(strings.adminVideos) }
                )
            }
            item {
                FilterChip(
                    selected = activeTab == AdminTab.USERS,
                    onClick = { activeTab = AdminTab.USERS },
                    label = { Text(strings.adminUsers) }
                )
            }
            item {
                FilterChip(
                    selected = activeTab == AdminTab.CONFIG,
                    onClick = { activeTab = AdminTab.CONFIG },
                    label = { Text(strings.adminConfig) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (activeTab) {
            AdminTab.OVERVIEW -> AdminOverviewTab(users, videos, withdrawals, fraudLogs)
            AdminTab.REVENUE -> AdminOwnerRevenueTab(separatedEarnings)
            AdminTab.REVIEW -> AdminReviewTab(
                pendingPosts = pendingReviewVideos,
                appeals = appeals,
                onApprovePost = onApproveReviewPost,
                onBlockPost = onBlockReviewPost,
                onResolveAppeal = onResolveAppeal
            )
            AdminTab.PAYOUTS -> AdminWithdrawalsTab(withdrawals, onApproveWithdrawal, onRejectWithdrawal)
            AdminTab.VIDEOS -> AdminVideosTab(videos, onToggleVideoReward, onToggleVideoVisibility, onDeleteVideo)
            AdminTab.USERS -> AdminUsersTab(users, onSetUserAccountStatus, onToggleUserSuspension)
            AdminTab.CONFIG -> AdminConfigTab(config, onSaveConfig)
        }
    }
}

@Composable
private fun AdminReviewTab(
    pendingPosts: List<VideoPostEntity>,
    appeals: List<ContentAppealEntity>,
    onApprovePost: (Long) -> Unit,
    onBlockPost: (Long, String) -> Unit,
    onResolveAppeal: (Long, Boolean, String) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BackendNoticeBanner(
                text = "Local safety screener checks captions, filenames & file types. For automated nudity/violence pixel detection inside photos & videos, connect a live cloud vision moderation API."
            )
        }
        item {
            Text(
                text = "${strings.pendingPostsSection} (${pendingPosts.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        if (pendingPosts.isEmpty()) {
            item {
                Text("No posts waiting for review.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(pendingPosts, key = { "rev_${it.id}" }) { post ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${post.creatorHandle} • ${post.mediaType} • ${post.visibility}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = StatusWarning
                        )
                        if (post.caption.isNotBlank()) {
                            Text(post.caption, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (post.moderationReason.isNotBlank()) {
                            Text(post.moderationReason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onApprovePost(post.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(strings.approve, color = Color.Black) }
                            OutlinedButton(
                                onClick = { onBlockPost(post.id, "Violated content safety policy") },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(strings.blockAndStrike, color = StatusDanger) }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${strings.pendingAppealsSection} (${appeals.count { it.status == AppealStatus.PENDING.key }})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }
        if (appeals.isEmpty()) {
            item {
                Text("No appeals submitted yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(appeals, key = { "app_${it.id}" }) { appeal ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${appeal.userHandle} • ${appeal.targetType}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            val c = when (appeal.status) {
                                AppealStatus.ACCEPTED.key -> StatusSuccess
                                AppealStatus.REJECTED.key -> StatusDanger
                                else -> StatusWarning
                            }
                            Text(appeal.status, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c)
                        }
                        Text("Flag: ${appeal.originalReason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(appeal.userMessage, style = MaterialTheme.typography.bodyMedium)
                        if (appeal.status == AppealStatus.PENDING.key) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onResolveAppeal(appeal.id, true, "Accepted after manual review.") },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(strings.acceptAppeal, color = Color.Black) }
                                OutlinedButton(
                                    onClick = { onResolveAppeal(appeal.id, false, "Decision upheld after review.") },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) { Text(strings.rejectAppeal, color = StatusDanger) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOverviewTab(
    users: List<UserProfileEntity>,
    videos: List<VideoPostEntity>,
    withdrawals: List<WithdrawalRequestEntity>,
    fraudLogs: List<FraudLogEntity>
) {
    val strings = LocalAppStrings.current
    val pendingCount = withdrawals.count { it.status == WithdrawalStatus.PENDING_VERIFICATION.key }
    val totalCoins = users.sumOf { it.coinsBalance }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BackendNoticeBanner(
                text = "Local admin console. For production role-based access control, connect Firebase Auth & server-side rules."
            )
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard("Users", users.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                AdminKpiCard("Videos", videos.size.toString(), GoldSecondaryDark, Modifier.weight(1f))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminKpiCard("Pending Payouts", pendingCount.toString(), StatusWarning, Modifier.weight(1f))
                AdminKpiCard("Issued Coins", totalCoins.toString(), StatusSuccess, Modifier.weight(1f))
            }
        }
        item {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Security, contentDescription = null, tint = StatusDanger)
                Text(strings.fraudAlerts, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (fraudLogs.isEmpty()) {
            item {
                Text(
                    text = "No suspicious activity flagged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(fraudLogs, key = { it.id }) { log ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.eventType, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = StatusDanger)
                            Text("Risk ${log.riskScore}", style = MaterialTheme.typography.labelSmall, color = StatusWarning)
                        }
                        Text(log.detail, style = MaterialTheme.typography.bodySmall)
                        Text(formatTimestamp(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminWithdrawalsTab(
    withdrawals: List<WithdrawalRequestEntity>,
    onApprove: (Long, String, String) -> Unit,
    onReject: (Long, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var pendingApproveReq by remember { mutableStateOf<WithdrawalRequestEntity?>(null) }
    var pendingRejectReq by remember { mutableStateOf<WithdrawalRequestEntity?>(null) }
    var trxInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }
    var rejectReasonInput by remember { mutableStateOf("") }
    val trxRegex = remember { Regex("^[A-Z0-9_-]{6,24}$") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            BackendNoticeBanner(
                text = "Approve requires a valid 6-24 char bKash/Nagad/Rocket TrxID so users can verify payouts in their wallet history."
            )
        }
        if (withdrawals.isEmpty()) {
            item {
                Text("No withdrawal requests yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(withdrawals, key = { it.id }) { req ->
            val method = PaymentMethod.entries.firstOrNull { it.id == req.method } ?: PaymentMethod.BKASH
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProviderBadge(method = method)
                        Column(Modifier.weight(1f)) {
                            Text("${req.userHandle} • ${method.displayName}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text("${req.accountNumber} • ${req.referenceId}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(formatBdt(req.bdtAmount), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    }
                    if (req.trxId.isNotBlank()) {
                        Text(
                            text = "TrxID: ${req.trxId}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = StatusSuccess
                        )
                    }
                    if (req.adminNote.isNotBlank()) {
                        Text(
                            text = req.adminNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(statusKey = req.status)
                    if (req.status == WithdrawalStatus.PENDING_VERIFICATION.key ||
                        req.status == WithdrawalStatus.PENDING_SETUP.key
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    trxInput = ""
                                    noteInput = ""
                                    pendingApproveReq = req
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_approve_withdrawal_${req.id}")
                            ) { Text(strings.approve, color = Color.Black) }
                            OutlinedButton(
                                onClick = {
                                    rejectReasonInput = ""
                                    pendingRejectReq = req
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("admin_reject_withdrawal_${req.id}")
                            ) { Text(strings.rejectRefund, color = StatusDanger) }
                        }
                    }
                }
            }
        }
    }

    val approveTarget = pendingApproveReq
    if (approveTarget != null) {
        val cleanTrx = trxInput.trim().uppercase()
        val isTrxValid = trxRegex.matches(cleanTrx)
        AlertDialog(
            onDismissRequest = { pendingApproveReq = null },
            title = { Text("TrxID যাচাই ও অনুমোদন / Verify TrxID") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${approveTarget.method} • ${approveTarget.accountNumber} • ${formatBdt(approveTarget.bdtAmount)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = trxInput,
                        onValueChange = { if (it.length <= 24) trxInput = it.uppercase() },
                        label = { Text("Payment TrxID (6-24 chars)") },
                        placeholder = { Text("e.g. BGD9A82K1P") },
                        singleLine = true,
                        isError = trxInput.isNotBlank() && !isTrxValid,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_trx_id_input")
                    )
                    if (trxInput.isNotBlank() && !isTrxValid) {
                        Text(
                            text = "৬-২৪ অক্ষরের ইংরেজি বর্ণ/সংখ্যা দিন।",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusDanger
                        )
                    }
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { if (it.length <= 160) noteInput = it },
                        label = { Text("Admin Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApprove(approveTarget.id, cleanTrx, noteInput.trim())
                        pendingApproveReq = null
                    },
                    enabled = isTrxValid,
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSuccess),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("admin_confirm_trx_approve")
                ) {
                    Text(strings.approve, color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingApproveReq = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }

    val rejectTarget = pendingRejectReq
    if (rejectTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingRejectReq = null },
            title = { Text("উত্তোলন বাতিল ও রিফান্ড / Reject & Refund") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${rejectTarget.method} • ${rejectTarget.accountNumber} • ${formatBdt(rejectTarget.bdtAmount)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = rejectReasonInput,
                        onValueChange = { if (it.length <= 160) rejectReasonInput = it },
                        label = { Text("Reason (optional)") },
                        placeholder = { Text("e.g. Invalid wallet account") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReject(rejectTarget.id, rejectReasonInput.trim())
                        pendingRejectReq = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(strings.rejectRefund, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingRejectReq = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun AdminVideosTab(
    videos: List<VideoPostEntity>,
    onToggleReward: (Long) -> Unit,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(videos, key = { it.id }) { video ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            val displayTitle = video.title.ifBlank { video.caption.ifBlank { "Post #${video.id}" } }
                            val storageTag = if (video.storageMode == "CLOUDINARY_CLOUD") "Cloud" else "Local"
                            Text(displayTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "${video.creatorHandle} • ${video.mediaType} • ${video.visibility} • ${video.moderationStatus} • $storageTag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onToggleVisibility(video.id) }) {
                            Icon(
                                imageVector = if (video.status == "ACTIVE") Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = "Toggle visibility"
                            )
                        }
                        IconButton(onClick = { onDelete(video.id) }) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.delete, tint = StatusDanger)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(if (video.isEligibleForReward) "${strings.rewardActive} (+${video.rewardCoins})" else strings.rewardPaused, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = video.isEligibleForReward, onCheckedChange = { onToggleReward(video.id) })
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    users: List<UserProfileEntity>,
    onSetStatus: (String, AccountStatus, String) -> Unit,
    onToggleSuspend: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(users, key = { it.uid }) { user ->
            val st = AccountStatus.entries.firstOrNull { it.key == user.accountStatus } ?: AccountStatus.ACTIVE
            val stColor = when (st) {
                AccountStatus.ACTIVE -> StatusSuccess
                AccountStatus.TEMP_SUSPENDED -> StatusWarning
                AccountStatus.PERMANENTLY_BANNED -> StatusDanger
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${user.displayName} (${user.handle})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "Balance: ${user.coinsBalance} coins • Strikes: ${user.strikeCount} • Risk: ${user.riskScore}/100",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(st.key, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = stColor)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (st != AccountStatus.ACTIVE) {
                            OutlinedButton(
                                onClick = { onSetStatus(user.uid, AccountStatus.ACTIVE, "") },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(strings.unsuspend, color = StatusSuccess) }
                        } else {
                            OutlinedButton(
                                onClick = { onSetStatus(user.uid, AccountStatus.TEMP_SUSPENDED, "Temporarily suspended by Admin") },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(strings.tempSuspend24h, color = StatusWarning) }
                        }
                        if (st != AccountStatus.PERMANENTLY_BANNED) {
                            OutlinedButton(
                                onClick = { onSetStatus(user.uid, AccountStatus.PERMANENTLY_BANNED, "Permanently banned after Admin review") },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) { Text(strings.permBan, color = StatusDanger) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminConfigTab(
    config: RewardConfigEntity,
    onSave: (RewardConfigEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    var coinsPerBdt by remember(config) { mutableStateOf(config.coinsPerBdt.toString()) }
    var minWithdrawalBdt by remember(config) { mutableStateOf(config.minWithdrawalBdt.toString()) }
    var watchSeconds by remember(config) { mutableStateOf(config.videoWatchSeconds.toString()) }
    var videoReward by remember(config) { mutableStateOf(config.videoRewardCoins.toString()) }
    var adReward by remember(config) { mutableStateOf(config.adRewardCoins.toString()) }
    var dailyLoginBase by remember(config) { mutableStateOf(config.dailyLoginBaseCoins.toString()) }
    var referralReward by remember(config) { mutableStateOf(config.referralRewardCoins.toString()) }
    var videoCap by remember(config) { mutableStateOf(config.dailyVideoRewardCap.toString()) }
    var adCap by remember(config) { mutableStateOf(config.dailyAdRewardCap.toString()) }
    var cooldown by remember(config) { mutableStateOf(config.rewardCooldownSeconds.toString()) }
    var adsEnabled by remember(config) { mutableStateOf(config.adsEnabled) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { NumberField("Coins per ৳1 BDT", coinsPerBdt) { coinsPerBdt = it } }
        item { NumberField("Minimum Withdrawal (BDT)", minWithdrawalBdt) { minWithdrawalBdt = it } }
        item { NumberField("Required Watch Duration (sec)", watchSeconds) { watchSeconds = it } }
        item { NumberField("Reward Coins per Video", videoReward) { videoReward = it } }
        item { NumberField("Reward Coins per Ad", adReward) { adReward = it } }
        item { NumberField("Daily Login Base Coins", dailyLoginBase) { dailyLoginBase = it } }
        item { NumberField("Referral Bonus Coins", referralReward) { referralReward = it } }
        item { NumberField("Daily Video Reward Cap", videoCap) { videoCap = it } }
        item { NumberField("Daily Ad Reward Cap", adCap) { adCap = it } }
        item { NumberField("Reward Cooldown (sec)", cooldown) { cooldown = it } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Rewarded Ads Enabled", style = MaterialTheme.typography.titleSmall)
                Switch(checked = adsEnabled, onCheckedChange = { adsEnabled = it })
            }
        }
        item {
            Button(
                onClick = {
                    onSave(
                        config.copy(
                            coinsPerBdt = coinsPerBdt.toIntOrNull()?.coerceIn(1, 10_000) ?: config.coinsPerBdt,
                            minWithdrawalBdt = minWithdrawalBdt.toIntOrNull()?.coerceIn(10, 50_000) ?: config.minWithdrawalBdt,
                            videoWatchSeconds = watchSeconds.toIntOrNull()?.coerceIn(5, 120) ?: config.videoWatchSeconds,
                            videoRewardCoins = videoReward.toIntOrNull()?.coerceIn(1, 1000) ?: config.videoRewardCoins,
                            adRewardCoins = adReward.toIntOrNull()?.coerceIn(1, 1000) ?: config.adRewardCoins,
                            dailyLoginBaseCoins = dailyLoginBase.toIntOrNull()?.coerceIn(1, 1000) ?: config.dailyLoginBaseCoins,
                            referralRewardCoins = referralReward.toIntOrNull()?.coerceIn(1, 5000) ?: config.referralRewardCoins,
                            dailyVideoRewardCap = videoCap.toIntOrNull()?.coerceIn(1, 500) ?: config.dailyVideoRewardCap,
                            dailyAdRewardCap = adCap.toIntOrNull()?.coerceIn(1, 200) ?: config.dailyAdRewardCap,
                            rewardCooldownSeconds = cooldown.toIntOrNull()?.coerceIn(3, 600) ?: config.rewardCooldownSeconds,
                            adsEnabled = adsEnabled
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("admin_save_config_button")
            ) { Text(strings.saveSettings) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun AdminKpiCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = accent)
        }
    }
}

@Composable
private fun AdminOwnerRevenueTab(separatedEarnings: SeparatedEarningsSummary) {
    val strings = LocalAppStrings.current
    val isBn = strings.language == com.example.data.model.AppLanguage.BENGALI
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("admin_owner_revenue_view")
    ) {
        item {
            BackendNoticeBanner(
                text = if (isBn)
                    "AdMob Reporting API সংযুক্ত না থাকা পর্যন্ত প্রকৃত বিজ্ঞাপন আয় Pending Setup অবস্থায় থাকবে। কোনো কাল্পনিক আয় বা ভুয়া প্রফিট দেখানো হয় না।"
                else
                    "Verified AdMob revenue remains Pending Setup until the live AdMob Reporting API is connected server-side. No fictional revenue or profit is displayed."
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdminKpiCard(
                    label = if (isBn) "যাচাইকৃত AdMob আয়" else "Verified AdMob Revenue",
                    value = formatBdt(separatedEarnings.ownerVerifiedRevenueBdt),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                AdminKpiCard(
                    label = if (isBn) "ক্রিয়েটর পুল (BDT)" else "Creator Pool (BDT)",
                    value = formatBdt(separatedEarnings.ownerCreatorPoolBdt),
                    accent = StatusWarning,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            AdminKpiCard(
                label = if (isBn) "অ্যাপ মালিকের নিট প্রফিট (BDT)" else "Owner Net Profit (BDT)",
                value = formatBdt(separatedEarnings.ownerNetBdt),
                accent = StatusSuccess,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBn) "AdMob রিপোর্টিং সংযোগের অবস্থা" else "AdMob Reporting API Status",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        StatusPill(statusKey = separatedEarnings.ownerMode)
                    }
                    Text(
                        text = if (isBn)
                            "প্রতিটি সেটেলমেন্ট ব্যাচ সার্ভার-সাইড থেকে পয়সা (integer paisa) হিসাবে যাচাই হবে: Verified Revenue = Owner Net + Creator Pool।"
                        else
                            "Each settlement batch reconciles in exact integer paisa server-side: Verified Revenue = Owner Net + Creator Pool.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (isBn)
                            "ভিউয়ার Non-Cash পয়েন্ট, ক্রিয়েটর BDT আয় এবং মালিকের BDT আয় তিনটি সম্পূর্ণ আলাদা Firestore লেজারে সংরক্ষিত।"
                        else
                            "Viewer Non-Cash points, Creator BDT earnings, and Owner BDT revenue are isolated in separate Firestore ledgers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { c -> c.isDigit() }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth()
    )
}
