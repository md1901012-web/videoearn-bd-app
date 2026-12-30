package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.WithdrawalRequestEntity
import com.example.data.model.AppLanguage
import com.example.data.model.PaymentMethod
import com.example.data.model.WalletSummary
import com.example.ui.components.BackendNoticeBanner
import com.example.ui.components.ProviderBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBdt
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.viewmodel.WithdrawalSubmitFeedback
import kotlin.math.roundToLong

import com.example.data.model.BackendSyncMode

@Composable
fun WithdrawScreen(
    summary: WalletSummary,
    withdrawals: List<WithdrawalRequestEntity>,
    feedback: WithdrawalSubmitFeedback?,
    onBack: () -> Unit,
    onSubmit: (PaymentMethod, String, Double) -> Unit,
    onClearFeedback: () -> Unit,
    backendSyncMode: BackendSyncMode = BackendSyncMode.LOCAL_PREVIEW_ONLY,
    isSubmitting: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val isBackendReady = backendSyncMode == BackendSyncMode.BACKEND_CONFIGURED

    val strings = LocalAppStrings.current
    var selectedMethod by remember { mutableStateOf(PaymentMethod.BKASH) }
    var accountNumber by remember { mutableStateOf("") }
    var amountInput by remember { mutableStateOf("") }

    LaunchedEffect(feedback) {
        if (feedback?.success == true) {
            accountNumber = ""
            amountInput = ""
        }
    }

    val parsedBdt = amountInput.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    val coinsRequired = if (parsedBdt > 0.0) (parsedBdt * summary.coinsPerBdt).roundToLong() else 0L
    val digitsOnly = accountNumber.filter { it.isDigit() }
    val validAccount = when (selectedMethod) {
        PaymentMethod.BKASH, PaymentMethod.NAGAD -> digitsOnly.matches(Regex("^01[3-9]\\d{8}$"))
        PaymentMethod.ROCKET -> digitsOnly.matches(Regex("^01[3-9]\\d{8,9}$"))
    }
    val meetsMinimum = parsedBdt >= summary.minWithdrawalBdt.toDouble()
    val hasSufficientBalance = coinsRequired in 1..summary.totalCoins

    val validationError = when {
        accountNumber.isNotBlank() && !validAccount -> strings.invalidAccountError
        amountInput.isNotBlank() && !meetsMinimum -> "${strings.belowMinError} (৳${summary.minWithdrawalBdt})"
        amountInput.isNotBlank() && !hasSufficientBalance -> strings.insufficientBalanceError
        else -> null
    }

    val quickAmounts = listOf(50, 100, 200, 500)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("withdraw_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = strings.withdrawTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Balance Summary Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(18.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = strings.availableLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatBdt(summary.totalBdt),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${summary.totalCoins} ${strings.totalCoins}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${strings.minLimitNotice}: ৳${summary.minWithdrawalBdt}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        BackendNoticeBanner(
            text = if (!isBackendReady) {
                if (strings.language == AppLanguage.BENGALI)
                    "Pending Setup — আসল সার্ভার ও bKash/Nagad/Rocket Merchant API এখনো সংযুক্ত নয়। Local Room ব্যালেন্স আসল টাকা নয়; কোনো ভুয়া পেমেন্ট পাঠানো হবে না।"
                else
                    "Pending Setup — Live server and bKash/Nagad/Rocket Merchant APIs are not connected yet. Local Room balance is not real money; no fake payout will be shown."
            } else {
                strings.pendingVerificationNote
            }
        )
        Text(
            text = if (strings.language == AppLanguage.BENGALI)
                "Google AdMob নীতিমালা অনুযায়ী বিজ্ঞাপন দেখে পাওয়া Non-Cash পয়েন্ট bKash, Nagad বা Rocket-এ উত্তোলনযোগ্য নয়।"
            else
                "Per Google AdMob policy, Non-Cash points earned from Rewarded Ads cannot be withdrawn to bKash, Nagad, or Rocket.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("withdraw_admob_non_cash_notice")
        )

        // Feedback Banner
        if (feedback != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = (if (feedback.success) StatusSuccess else StatusDanger).copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (feedback.success) Icons.Filled.CheckCircle else Icons.Filled.Security,
                        contentDescription = null,
                        tint = if (feedback.success) StatusSuccess else StatusDanger
                    )
                    Column {
                        Text(
                            text = if (feedback.success) strings.withdrawalSubmittedTitle else "Validation Error",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = feedback.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Provider Selector (bKash / Nagad / Rocket)
        Text(
            text = strings.selectProvider,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PaymentMethod.entries.forEach { method ->
                val isSelected = selectedMethod == method
                val accent = Color(method.colorHex)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) accent.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surface
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            selectedMethod = method
                            onClearFeedback()
                        }
                        .padding(vertical = 14.dp, horizontal = 8.dp)
                        .testTag("provider_${method.id.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProviderBadge(method = method)
                    Text(
                        text = if (strings.language == AppLanguage.BENGALI) method.bengaliName else method.displayName,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Account Number Input
        OutlinedTextField(
            value = accountNumber,
            onValueChange = {
                accountNumber = it.filter { ch -> ch.isDigit() }.take(12)
                onClearFeedback()
            },
            label = { Text("${selectedMethod.displayName} ${strings.accountNumberLabel}") },
            placeholder = { Text(selectedMethod.hintDigits) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            isError = accountNumber.isNotBlank() && !validAccount,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("withdraw_account_input")
        )

        // Amount Input (BDT)
        OutlinedTextField(
            value = amountInput,
            onValueChange = {
                amountInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(8)
                onClearFeedback()
            },
            label = { Text(strings.amountBdtLabel) },
            placeholder = { Text("${summary.minWithdrawalBdt}") },
            prefix = { Text("৳ ") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            isError = amountInput.isNotBlank() && (!meetsMinimum || !hasSufficientBalance),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("withdraw_amount_input")
        )

        // Quick Preset Chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickAmounts.forEach { preset ->
                FilterChip(
                    selected = amountInput == preset.toString(),
                    onClick = {
                        amountInput = preset.toString()
                        onClearFeedback()
                    },
                    label = { Text("৳$preset") }
                )
            }
        }

        // Coin Deduction Preview
        if (parsedBdt > 0) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.coinsToDeduct,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$coinsRequired ${strings.totalCoins}",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (validationError != null) {
            Text(
                text = validationError,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = StatusDanger,
                modifier = Modifier.testTag("withdraw_validation_error")
            )
        }

        Button(
            onClick = {
                onSubmit(selectedMethod, digitsOnly, parsedBdt)
            },
            enabled = isBackendReady && !isSubmitting && validAccount && meetsMinimum && hasSufficientBalance,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("withdraw_submit_button")
        ) {
            Text(
                text = when {
                    !isBackendReady -> if (strings.language == AppLanguage.BENGALI) "Pending Setup (সার্ভার সংযুক্ত নয়)" else "Pending Setup (Backend Required)"
                    isSubmitting -> if (strings.language == AppLanguage.BENGALI) "জমা হচ্ছে..." else "Submitting..."
                    else -> strings.submitWithdrawal
                },
                style = MaterialTheme.typography.labelLarge
            )
        }

        // Recent Withdrawal Requests
        if (withdrawals.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.pendingPayout,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            withdrawals.forEach { req ->
                val method = PaymentMethod.entries.firstOrNull { it.id == req.method } ?: PaymentMethod.BKASH
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProviderBadge(method = method)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${method.displayName} ••••${req.accountNumber.takeLast(4)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "${req.referenceId} • ${formatTimestamp(req.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (req.trxId.isNotBlank()) {
                                Text(
                                    text = "TrxID: ${req.trxId}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = StatusSuccess
                                )
                            }
                            if (req.adminNote.isNotBlank()) {
                                Text(
                                    text = req.adminNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            StatusPill(statusKey = req.status)
                        }
                        Text(
                            text = formatBdt(req.bdtAmount),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
