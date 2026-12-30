package com.example.data.cloud

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.CredentialManager
import com.example.R
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

data class AuthDiagnosticEvent(
    val timestampMs: Long,
    val provider: String,
    val step: String,
    val success: Boolean,
    val errorCode: String? = null,
    val message: String
) {
    fun formattedTime(): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        return fmt.format(Date(timestampMs))
    }
}

enum class PhoneAuthDiagnosticStatus {
    READY_UNVERIFIED,
    VERIFIED_ACTIVE,
    BILLING_TEST_NUMBER_ONLY,
    DISABLED_IN_CONSOLE,
    FIREBASE_UNINITIALIZED
}

data class AuthDiagnosticsSnapshot(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val androidApi: Int,
    val firebaseInitialized: Boolean,
    val projectId: String,
    val applicationId: String,
    val firestoreDatabaseId: String,
    val webClientIdConfigured: Boolean,
    val webClientIdPreview: String,
    val apkSha1: String,
    val apkSha256: String,
    val playServicesStatus: String,
    val playServicesOk: Boolean,
    val credentialManagerOk: Boolean,
    val facebookConfigured: Boolean,
    val facebookAppIdPreview: String,
    val metaKeyHash: String,
    val phoneAuthStatus: PhoneAuthDiagnosticStatus,
    val phoneAuthLabel: String,
    val signedInLabel: String,
    val recentEvents: List<AuthDiagnosticEvent>
) {
    fun toCopyableReport(): String = buildString {
        appendLine("VideoEarn BD — Firebase Auth Diagnostics")
        appendLine("Package: $packageName")
        appendLine("Version: $versionName ($versionCode) | API $androidApi")
        appendLine("Firebase Initialized: $firebaseInitialized")
        appendLine("Project ID: $projectId")
        appendLine("Firebase App ID: $applicationId")
        appendLine("Firestore DB ID: $firestoreDatabaseId")
        appendLine("Web Client ID: ${if (webClientIdConfigured) webClientIdPreview else "MISSING"}")
        appendLine("APK SHA-1: $apkSha1")
        appendLine("APK SHA-256: $apkSha256")
        appendLine("Google Play Services: $playServicesStatus")
        appendLine("Credential Manager: ${if (credentialManagerOk) "Available" else "Unavailable"}")
        appendLine("Facebook SDK: ${if (facebookConfigured) "Configured ($facebookAppIdPreview)" else "NOT CONFIGURED (set FACEBOOK_APP_ID & FACEBOOK_CLIENT_TOKEN)"}")
        appendLine("Meta Key Hash: $metaKeyHash")
        appendLine("Phone Auth (OTP / Test Number): $phoneAuthLabel")
        appendLine("Current Auth User: $signedInLabel")
        if (recentEvents.isNotEmpty()) {
            appendLine("--- Recent Auth Events ---")
            recentEvents.forEach { ev ->
                val tag = if (ev.success) "OK" else "ERR"
                val codePart = ev.errorCode?.takeIf { it.isNotBlank() }?.let { " [$it]" }.orEmpty()
                appendLine("${ev.formattedTime()} [$tag] ${ev.provider}/${ev.step}$codePart: ${ev.message}")
            }
        }
    }
}

object AuthDiagnostics {
    const val DEBUG_SHA1 = "9F:55:23:4E:56:D1:79:1C:88:DE:6A:2A:28:E5:64:AC:30:31:D5:02"
    const val DEBUG_SHA256 = "16:7E:76:B3:8B:14:73:47:7E:0E:F7:E8:40:C6:63:5E:5A:A4:CB:67:A4:B1:11:E5:20:36:F4:70:F3:3A:2C:5C"
    const val RELEASE_SHA1 = "43:DC:A4:1E:B2:B2:53:AE:89:02:BB:43:5A:48:F8:38:F8:F4:2B:47"
    const val RELEASE_SHA256 = "96:4D:35:E1:92:DF:AC:FA:72:FE:5E:24:9C:24:0E:65:4F:2E:75:A7:44:A2:35:66:82:13:D0:6B:43:E3:6C:54"

    fun isKnownApkSha1(sha1: String): Boolean =
        sha1.equals(RELEASE_SHA1, ignoreCase = true) || sha1.equals(DEBUG_SHA1, ignoreCase = true)

    fun isKnownApkSha256(sha256: String): Boolean =
        sha256.equals(RELEASE_SHA256, ignoreCase = true) || sha256.equals(DEBUG_SHA256, ignoreCase = true)

    fun classifySignerLabel(sha1: String): String = when {
        sha1.equals(RELEASE_SHA1, ignoreCase = true) -> "Release Certificate"
        sha1.equals(DEBUG_SHA1, ignoreCase = true) -> "Debug Certificate"
        else -> "Unrecognized Certificate"
    }

    private const val MAX_EVENTS = 10
    private val lock = Any()
    private val events = ArrayDeque<AuthDiagnosticEvent>()

    fun recordEvent(
        provider: String,
        step: String,
        success: Boolean,
        message: String,
        errorCode: String? = null
    ) {
        val entry = AuthDiagnosticEvent(
            timestampMs = System.currentTimeMillis(),
            provider = provider,
            step = step,
            success = success,
            errorCode = errorCode,
            message = message.trim().take(280)
        )
        synchronized(lock) {
            events.addFirst(entry)
            while (events.size > MAX_EVENTS) {
                events.removeLast()
            }
        }
    }

    fun clearEventsForTesting() {
        synchronized(lock) {
            events.clear()
        }
    }

    fun evaluatePhoneAuthStatus(
        firebaseInitialized: Boolean,
        projectId: String,
        recentEvents: List<AuthDiagnosticEvent>? = null
    ): Pair<PhoneAuthDiagnosticStatus, String> {
        if (!firebaseInitialized) {
            return PhoneAuthDiagnosticStatus.FIREBASE_UNINITIALIZED to
                "Firebase not initialized (google-services.json missing)"
        }
        val phoneEvents = (recentEvents ?: synchronized(lock) { events.toList() })
            .filter { it.provider.equals("PHONE", ignoreCase = true) }

        val latestPhoneEvent = phoneEvents.firstOrNull()
        if (latestPhoneEvent != null) {
            val errCode = latestPhoneEvent.errorCode.orEmpty()
            val errMsg = latestPhoneEvent.message
            when {
                !latestPhoneEvent.success && (
                    errCode.equals("ERROR_OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                        errMsg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                        errMsg.contains("not allowed", ignoreCase = true)
                    ) -> {
                    return PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE to
                        "Disabled in Firebase Console (Enable Authentication -> Sign-in method -> Phone)"
                }
                !latestPhoneEvent.success && (
                    errCode.equals("ERROR_BILLING_NOT_ENABLED", ignoreCase = true) ||
                        errMsg.contains("BILLING_NOT_ENABLED", ignoreCase = true)
                    ) -> {
                    return PhoneAuthDiagnosticStatus.BILLING_TEST_NUMBER_ONLY to
                        "Enabled in Console (Spark Plan: use Console Test Number & 6-digit Test Code)"
                }
                latestPhoneEvent.success -> {
                    return PhoneAuthDiagnosticStatus.VERIFIED_ACTIVE to
                        "Active & Verified (OTP / Test Number accepted by Firebase)"
                }
            }
        }

        return PhoneAuthDiagnosticStatus.READY_UNVERIFIED to
            "Connected to $projectId (Console-enabled & Test Numbers supported; verified on OTP send)"
    }

    fun shortLine(context: Context): String {
        val snap = collectSnapshot(context)
        return "pkg=${snap.packageName} | project=${snap.projectId} | SHA-1=${snap.apkSha1}"
    }

    fun collectSnapshot(context: Context): AuthDiagnosticsSnapshot {
        val appCtx = context.applicationContext
        val pkg = appCtx.packageName

        val (versionName, versionCode) = try {
            val info = appCtx.packageManager.getPackageInfo(pkg, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            (info.versionName ?: "unknown") to code
        } catch (_: Throwable) {
            "unknown" to 0L
        }

        val firebaseReady = isFirebaseInitialized(appCtx)
        val projectId = if (firebaseReady) {
            runCatching { FirebaseApp.getInstance().options.projectId.orEmpty().ifBlank { "missing" } }
                .getOrDefault("error")
        } else {
            "uninitialized"
        }
        val appId = if (firebaseReady) {
            runCatching { FirebaseApp.getInstance().options.applicationId.orEmpty().ifBlank { "missing" } }
                .getOrDefault("error")
        } else {
            "uninitialized"
        }
        val dbId = runCatching { appCtx.getString(R.string.firestore_database_id) }.getOrDefault("missing")
        val rawWebClientId = runCatching { appCtx.getString(R.string.default_web_client_id) }.getOrDefault("")
        val webClientConfigured = rawWebClientId.isNotBlank()
        val webClientPreview = if (rawWebClientId.length > 26) {
            "${rawWebClientId.take(14)}...${rawWebClientId.takeLast(24)}"
        } else {
            rawWebClientId
        }

        val (sha1, sha256) = readSigningFingerprints(appCtx, pkg)
        val (gmsOk, gmsLabel) = readPlayServicesStatus(appCtx)
        val credMgrOk = runCatching { CredentialManager.create(appCtx); true }.getOrDefault(false)

        val signedInLabel = if (firebaseReady) {
            runCatching {
                val user = Firebase.auth.currentUser
                if (user == null) {
                    "Not signed in"
                } else {
                    val providers = user.providerData
                        .map { it.providerId }
                        .filter { it != "firebase" }
                        .joinToString(",")
                        .ifBlank { "firebase" }
                    "Signed in (${user.uid.take(6)}... via $providers)"
                }
            }.getOrDefault("Unavailable")
        } else {
            "Firebase not initialized"
        }

        val recent = synchronized(lock) { events.toList() }
        val fbConfigured = FacebookAuthHelper.isConfigured()
        val fbAppIdPreview = FacebookAuthHelper.maskedAppIdPreview()
        val metaKeyHash = FacebookAuthHelper.computeAndroidKeyHash(appCtx)
        val (phoneStatus, phoneLabel) = evaluatePhoneAuthStatus(
            firebaseInitialized = firebaseReady,
            projectId = projectId,
            recentEvents = recent
        )

        return AuthDiagnosticsSnapshot(
            packageName = pkg,
            versionName = versionName,
            versionCode = versionCode,
            androidApi = Build.VERSION.SDK_INT,
            firebaseInitialized = firebaseReady,
            projectId = projectId,
            applicationId = appId,
            firestoreDatabaseId = dbId,
            webClientIdConfigured = webClientConfigured,
            webClientIdPreview = webClientPreview,
            apkSha1 = sha1,
            apkSha256 = sha256,
            playServicesStatus = gmsLabel,
            playServicesOk = gmsOk,
            credentialManagerOk = credMgrOk,
            facebookConfigured = fbConfigured,
            facebookAppIdPreview = fbAppIdPreview,
            metaKeyHash = metaKeyHash,
            phoneAuthStatus = phoneStatus,
            phoneAuthLabel = phoneLabel,
            signedInLabel = signedInLabel,
            recentEvents = recent
        )
    }

    @Suppress("DEPRECATION")
    private fun readSigningFingerprints(context: Context, pkg: String): Pair<String, String> {
        return try {
            val pm = context.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo
                val certs = if (si?.hasMultipleSigners() == true) si.apkContentsSigners else si?.signingCertificateHistory
                certs?.firstOrNull()?.toByteArray()
            } else {
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) {
                "unavailable" to "unavailable"
            } else {
                digestHex("SHA-1", certBytes) to digestHex("SHA-256", certBytes)
            }
        } catch (_: Throwable) {
            "unavailable" to "unavailable"
        }
    }

    private fun digestHex(algorithm: String, bytes: ByteArray): String =
        MessageDigest.getInstance(algorithm).digest(bytes).joinToString(":") { "%02X".format(it) }

    private fun readPlayServicesStatus(context: Context): Pair<Boolean, String> {
        return try {
            val availability = GoogleApiAvailability.getInstance()
            val code = availability.isGooglePlayServicesAvailable(context)
            when (code) {
                ConnectionResult.SUCCESS -> true to "AVAILABLE"
                ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> false to "UPDATE_REQUIRED ($code)"
                ConnectionResult.SERVICE_DISABLED -> false to "DISABLED ($code)"
                ConnectionResult.SERVICE_MISSING -> false to "MISSING ($code)"
                ConnectionResult.SERVICE_INVALID -> false to "INVALID ($code)"
                else -> false to "UNAVAILABLE ($code)"
            }
        } catch (t: Throwable) {
            false to "UNKNOWN (${t.javaClass.simpleName})"
        }
    }
}
