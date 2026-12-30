package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.cloud.AuthDiagnostics
import com.example.data.cloud.PhoneAuthDiagnosticStatus
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess

@Composable
fun AuthDiagnosticsDialog(
    isBengali: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var copiedNotice by remember { mutableStateOf(false) }
    val snapshot = remember(refreshTick) { AuthDiagnostics.collectSnapshot(context) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10181F),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag("auth_diagnostics_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Auth Diagnostics",
                            tint = EmeraldPrimaryDark,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (isBengali) "Auth ডায়াগনস্টিকস" else "Auth Diagnostics",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = {
                            copiedNotice = false
                            refreshTick += 1
                        },
                        modifier = Modifier.testTag("diagnostics_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Refresh diagnostics",
                            tint = EmeraldPrimaryDark
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticRow(
                        label = "Firebase Initialized",
                        value = if (snapshot.firebaseInitialized) "YES" else "NO (google-services.json missing)",
                        ok = snapshot.firebaseInitialized
                    )
                    DiagnosticRow(
                        label = "Package Name",
                        value = snapshot.packageName,
                        ok = snapshot.packageName == "com.aistudio.videoearnbd.vkrqzm"
                    )
                    DiagnosticRow(
                        label = "App Version",
                        value = "${snapshot.versionName} (${snapshot.versionCode}) • API ${snapshot.androidApi}",
                        ok = true
                    )
                    DiagnosticRow(
                        label = "Firebase Project ID",
                        value = if (snapshot.projectId == "gen-lang-client-0692126933") {
                            snapshot.projectId
                        } else {
                            "${snapshot.projectId} (Expected: gen-lang-client-0692126933)"
                        },
                        ok = snapshot.firebaseInitialized && snapshot.projectId == "gen-lang-client-0692126933"
                    )
                    DiagnosticRow(
                        label = "Web Client ID",
                        value = if (snapshot.webClientIdConfigured) snapshot.webClientIdPreview else "MISSING",
                        ok = snapshot.webClientIdConfigured
                    )
                    DiagnosticRow(
                        label = "Google Play Services",
                        value = snapshot.playServicesStatus,
                        ok = snapshot.playServicesOk
                    )
                    DiagnosticRow(
                        label = "Credential Manager",
                        value = if (snapshot.credentialManagerOk) "Available" else "Unavailable",
                        ok = snapshot.credentialManagerOk
                    )
                    DiagnosticRow(
                        label = "Auth Session",
                        value = snapshot.signedInLabel,
                        ok = snapshot.firebaseInitialized
                    )
                    DiagnosticRow(
                        label = "Phone Auth (OTP & Test Number)",
                        value = snapshot.phoneAuthLabel,
                        ok = snapshot.phoneAuthStatus != PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE &&
                            snapshot.phoneAuthStatus != PhoneAuthDiagnosticStatus.FIREBASE_UNINITIALIZED
                    )
                    val sha1Known = AuthDiagnostics.isKnownApkSha1(snapshot.apkSha1)
                    val signerType = AuthDiagnostics.classifySignerLabel(snapshot.apkSha1)
                    DiagnosticRow(
                        label = "APK Signer SHA-1 ($signerType)",
                        value = if (sha1Known) {
                            snapshot.apkSha1
                        } else {
                            "${snapshot.apkSha1}\nExpected Release: ${AuthDiagnostics.RELEASE_SHA1}\nor Debug: ${AuthDiagnostics.DEBUG_SHA1}"
                        },
                        ok = sha1Known,
                        monospace = true
                    )
                    DiagnosticRow(
                        label = "APK Signer SHA-256",
                        value = snapshot.apkSha256,
                        ok = AuthDiagnostics.isKnownApkSha256(snapshot.apkSha256) ||
                            (snapshot.apkSha256 != "unavailable" && sha1Known),
                        monospace = true
                    )
                    DiagnosticRow(
                        label = "Facebook SDK (Meta Secrets)",
                        value = if (snapshot.facebookConfigured) {
                            "Configured (${snapshot.facebookAppIdPreview})"
                        } else {
                            "Not configured (set FACEBOOK_APP_ID & FACEBOOK_CLIENT_TOKEN)"
                        },
                        ok = snapshot.facebookConfigured
                    )
                    DiagnosticRow(
                        label = "Meta Android Key Hash",
                        value = snapshot.metaKeyHash,
                        ok = snapshot.metaKeyHash != "unavailable",
                        monospace = true
                    )

                    if (snapshot.recentEvents.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
                        Text(
                            text = if (isBengali) "সাম্প্রতিক Auth লগ" else "Recent Auth Events",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = EmeraldPrimaryDark
                        )
                        snapshot.recentEvents.forEach { ev ->
                            val badgeColor = if (ev.success) StatusSuccess else StatusDanger
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF0A1116), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${ev.formattedTime()} • ${ev.provider}/${ev.step}" +
                                        (ev.errorCode?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    color = badgeColor
                                )
                                Text(
                                    text = ev.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                if (copiedNotice) {
                    Text(
                        text = if (isBengali) "রিপোর্ট কপি হয়েছে!" else "Diagnostics report copied!",
                        style = MaterialTheme.typography.labelMedium,
                        color = StatusSuccess
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("diagnostics_close_button")
                    ) {
                        Text(
                            text = if (isBengali) "বন্ধ করুন" else "Close",
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("VideoEarn Auth Diagnostics", snapshot.toCopyableReport()))
                            copiedNotice = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimaryDark,
                            contentColor = Color(0xFF041410)
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("diagnostics_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy report",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isBengali) "রিপোর্ট কপি" else "Copy Report",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticRow(
    label: String,
    value: String,
    ok: Boolean,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A1116), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = if (ok) "OK" else "Issue",
            tint = if (ok) StatusSuccess else StatusDanger,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.62f)
            )
            Text(
                text = value,
                style = if (monospace) {
                    MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                } else {
                    MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium)
                },
                color = Color.White
            )
        }
    }
}
