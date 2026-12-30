package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.cloud.AccountLinkingHelper
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.data.cloud.FacebookAuthHelper
import com.example.data.cloud.startPhoneOtpVerification
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.delay

/**
 * Lets a signed-in user link Google, Phone OTP (+880), and Facebook to the same
 * Firebase UID so duplicate accounts are never created.
 */
@Composable
fun LinkedAccountsCard(
    isBengali: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }

    var refreshKey by remember { mutableIntStateOf(0) }
    val linkedProviders = remember(refreshKey) { AccountLinkingHelper.getLinkedProviders(context) }
    val linkedEmail = remember(refreshKey) { AccountLinkingHelper.getLinkedEmail(context) }
    val linkedPhone = remember(refreshKey) { AccountLinkingHelper.getLinkedPhoneNumber(context) }
    val isFacebookReady = remember { FacebookAuthHelper.isConfigured() }

    var busyProvider by remember { mutableStateOf<AuthProviderKind?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }

    var showPhoneLinkDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("linked_accounts_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Link,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = if (isBengali) "লিঙ্কড অ্যাকাউন্ট" else "Linked Accounts",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isBengali)
                            "একই অ্যাকাউন্টে Gmail, মোবাইল ও Facebook যুক্ত রাখলে ডুপ্লিকেট অ্যাকাউন্ট তৈরি হবে না।"
                        else
                            "Link Gmail, Phone, and Facebook to the same account to avoid duplicates.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = (if (statusIsError) StatusDanger else StatusSuccess).copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusIsError) StatusDanger else StatusSuccess,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            LinkedProviderRow(
                icon = Icons.Filled.AccountCircle,
                label = if (isBengali) "Google / Gmail" else "Google / Gmail",
                subtitle = if (linkedProviders.contains(AuthProviderKind.GOOGLE)) {
                    linkedEmail ?: if (isBengali) "যুক্ত আছে" else "Connected"
                } else {
                    if (isBengali) "যুক্ত নয়" else "Not linked"
                },
                connected = linkedProviders.contains(AuthProviderKind.GOOGLE),
                busy = busyProvider == AuthProviderKind.GOOGLE,
                actionLabel = if (isBengali) "যুক্ত করুন" else "Link",
                connectedLabel = if (isBengali) "যুক্ত" else "Linked",
                enabled = busyProvider == null,
                testTag = "link_google_button",
                onClick = {
                    statusMessage = null
                    busyProvider = AuthProviderKind.GOOGLE
                    AccountLinkingHelper.linkGoogleToCurrentUser(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onSuccess = {
                            busyProvider = null
                            statusIsError = false
                            statusMessage = if (isBengali) "Google অ্যাকাউন্ট সফলভাবে যুক্ত হয়েছে।" else "Google account linked."
                            refreshKey += 1
                        },
                        onError = { err ->
                            busyProvider = null
                            statusIsError = true
                            statusMessage = err
                        }
                    )
                }
            )

            LinkedProviderRow(
                icon = Icons.Filled.PhoneAndroid,
                label = if (isBengali) "মোবাইল নম্বর (OTP)" else "Phone Number (OTP)",
                subtitle = if (linkedProviders.contains(AuthProviderKind.PHONE)) {
                    linkedPhone ?: if (isBengali) "যুক্ত আছে" else "Connected"
                } else {
                    if (isBengali) "বাংলাদেশ +880 নম্বর যুক্ত করুন" else "Link BD +880 number"
                },
                connected = linkedProviders.contains(AuthProviderKind.PHONE),
                busy = busyProvider == AuthProviderKind.PHONE,
                actionLabel = if (isBengali) "যুক্ত করুন" else "Link",
                connectedLabel = if (isBengali) "যুক্ত" else "Linked",
                enabled = busyProvider == null,
                testTag = "link_phone_button",
                onClick = {
                    statusMessage = null
                    showPhoneLinkDialog = true
                }
            )

            LinkedProviderRow(
                icon = Icons.Filled.Public,
                label = "Facebook",
                subtitle = when {
                    linkedProviders.contains(AuthProviderKind.FACEBOOK) ->
                        if (isBengali) "যুক্ত আছে" else "Connected"
                    !isFacebookReady ->
                        if (isBengali) "Meta App ID / Client Token সেটআপ বাকি" else "Meta secrets not configured"
                    else ->
                        if (isBengali) "যুক্ত নয়" else "Not linked"
                },
                connected = linkedProviders.contains(AuthProviderKind.FACEBOOK),
                busy = busyProvider == AuthProviderKind.FACEBOOK,
                actionLabel = if (isBengali) {
                    if (isFacebookReady) "যুক্ত করুন" else "সেটআপ"
                } else {
                    if (isFacebookReady) "Link" else "Setup"
                },
                connectedLabel = if (isBengali) "যুক্ত" else "Linked",
                enabled = busyProvider == null,
                isWarning = !linkedProviders.contains(AuthProviderKind.FACEBOOK) && !isFacebookReady,
                testTag = "link_facebook_button",
                onClick = {
                    statusMessage = null
                    busyProvider = AuthProviderKind.FACEBOOK
                    FacebookAuthHelper.signInOrLinkWithFacebook(
                        context = context,
                        scope = scope,
                        linkToCurrentUser = true,
                        onAuthSuccess = {
                            busyProvider = null
                            statusIsError = false
                            statusMessage = if (isBengali) "Facebook অ্যাকাউন্ট সফলভাবে যুক্ত হয়েছে।" else "Facebook linked."
                            refreshKey += 1
                        },
                        onAuthError = { err ->
                            busyProvider = null
                            statusIsError = true
                            statusMessage = err
                        }
                    )
                }
            )
        }
    }

    if (showPhoneLinkDialog) {
        LinkPhoneOtpDialog(
            isBengali = isBengali,
            onDismiss = { showPhoneLinkDialog = false },
            onLinked = {
                showPhoneLinkDialog = false
                statusIsError = false
                statusMessage = if (isBengali) "মোবাইল নম্বর সফলভাবে আপনার অ্যাকাউন্টে যুক্ত হয়েছে।" else "Phone number linked."
                refreshKey += 1
            }
        )
    }
}

@Composable
private fun LinkedProviderRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    connected: Boolean,
    busy: Boolean,
    actionLabel: String,
    connectedLabel: String,
    enabled: Boolean,
    testTag: String,
    isWarning: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                connected -> StatusSuccess
                isWarning -> StatusWarning
                else -> MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (connected) {
            Surface(
                shape = RoundedCornerShape(50),
                color = StatusSuccess.copy(alpha = 0.16f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = connectedLabel,
                        tint = StatusSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = connectedLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = StatusSuccess
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag)
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkPhoneOtpDialog(
    isBengali: Boolean,
    onDismiss: () -> Unit,
    onLinked: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var phoneInput by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }
    var normalizedPhone by remember { mutableStateOf("") }
    var verificationId by remember { mutableStateOf("") }
    var resendToken by remember { mutableStateOf<PhoneAuthProvider.ForceResendingToken?>(null) }
    var otpSent by remember { mutableStateOf(false) }
    var cooldownSec by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(cooldownSec) {
        if (cooldownSec > 0) {
            delay(1000L)
            cooldownSec -= 1
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(if (isBengali) "মোবাইল নম্বর যুক্ত করুন" else "Link Phone Number")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!otpSent) {
                    Text(
                        text = if (isBengali)
                            "আপনার বাংলাদেশী মোবাইল নম্বর (+880) দিন। SMS-এ ৬ সংখ্যার OTP পাঠানো হবে।"
                        else
                            "Enter your Bangladesh (+880) mobile number to receive a 6-digit SMS OTP.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val showBdLinkPrefix = !phoneInput.trimStart().startsWith("+") &&
                        !phoneInput.trimStart().startsWith("880")
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { if (it.length <= 24) phoneInput = it },
                        label = { Text(if (isBengali) "যেমন 017XXXXXXXX বা +880..." else "e.g. 017XXXXXXXX or +880...") },
                        prefix = if (showBdLinkPrefix) {
                            { Text("+880 ", fontWeight = FontWeight.Bold) }
                        } else {
                            null
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_phone_number_input")
                    )
                } else {
                    Text(
                        text = if (isBengali)
                            "$normalizedPhone নম্বরে পাঠানো ৬ সংখ্যার OTP দিন:"
                        else
                            "Enter the 6-digit OTP sent to $normalizedPhone:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OtpCodeInput(
                        otp = otpInput,
                        onOtpChange = { otpInput = it },
                        enabled = !busy,
                        isError = !dialogError.isNullOrBlank(),
                        accentColor = EmeraldPrimaryDark,
                        boxContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        digitColor = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = {
                                otpSent = false
                                otpInput = ""
                                dialogError = null
                            },
                            enabled = !busy,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(if (isBengali) "নম্বর বদলান" else "Change")
                        }
                        TextButton(
                            onClick = {
                                dialogError = null
                                busy = true
                                startPhoneOtpVerification(
                                    context = context,
                                    phoneNumberE164 = normalizedPhone,
                                    resendToken = resendToken,
                                    scope = scope,
                                    onCodeSent = { newId, newToken ->
                                        busy = false
                                        verificationId = newId
                                        resendToken = newToken
                                        cooldownSec = 60
                                    },
                                    onAutoVerifiedSuccess = {
                                        busy = false
                                        onLinked()
                                    },
                                    onVerificationFailed = { msg ->
                                        busy = false
                                        dialogError = msg
                                    },
                                    linkToCurrentUser = true
                                )
                            },
                            enabled = !busy && cooldownSec == 0,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                if (cooldownSec > 0) "${cooldownSec}s" else if (isBengali) "আবার পাঠান" else "Resend"
                            )
                        }
                    }
                }
                if (!dialogError.isNullOrBlank()) {
                    Text(
                        text = dialogError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = StatusDanger
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    dialogError = null
                    if (!otpSent) {
                        val norm = AuthValidation.normalizePhoneNumber(phoneInput).getOrElse { err ->
                            dialogError = err.message
                            return@Button
                        }
                        normalizedPhone = norm
                        busy = true
                        startPhoneOtpVerification(
                            context = context,
                            phoneNumberE164 = norm,
                            resendToken = null,
                            scope = scope,
                            onCodeSent = { id, token ->
                                busy = false
                                otpInput = ""
                                verificationId = id
                                resendToken = token
                                otpSent = true
                                cooldownSec = 60
                            },
                            onAutoVerifiedSuccess = {
                                busy = false
                                onLinked()
                            },
                            onVerificationFailed = { msg ->
                                busy = false
                                dialogError = msg
                            },
                            linkToCurrentUser = true
                        )
                    } else {
                        busy = true
                        AccountLinkingHelper.linkPhoneOtpCodeToCurrentUser(
                            verificationId = verificationId,
                            otpCode = otpInput,
                            scope = scope,
                            onSuccess = {
                                busy = false
                                onLinked()
                            },
                            onError = { msg ->
                                busy = false
                                dialogError = msg
                            }
                        )
                    }
                },
                enabled = !busy && if (!otpSent) phoneInput.trim().length >= 9 else otpInput.length == 6,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimaryDark,
                    contentColor = Color(0xFF041410)
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("link_phone_confirm_button")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color(0xFF041410),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = if (!otpSent) {
                        if (isBengali) "OTP পাঠান" else "Send OTP"
                    } else {
                        if (isBengali) "যাচাই ও যুক্ত" else "Verify & Link"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (isBengali) "বাতিল" else "Cancel")
            }
        }
    )
}
