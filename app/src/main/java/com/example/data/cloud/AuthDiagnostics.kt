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
