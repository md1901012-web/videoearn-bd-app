package com.example.data.cloud

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import android.util.Log
import androidx.activity.result.ActivityResultRegistryOwner
import com.example.BuildConfig
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/**
 * Real Meta Facebook Login SDK integration wired safely via BuildConfig secrets.
 *
 * Startup safety:
 * - AndroidManifest.xml removes FacebookInitProvider and disables AutoInitEnabled.
 * - FacebookSdk is ONLY initialized here at click-time when BOTH FACEBOOK_APP_ID
 *   and FACEBOOK_CLIENT_TOKEN are non-empty real values provided via Secrets.
 */
object FacebookAuthHelper {

    private const val TAG = "FacebookAuth"

    fun isConfigured(): Boolean {
        val appId = BuildConfig.FACEBOOK_APP_ID.trim()
        val clientToken = BuildConfig.FACEBOOK_CLIENT_TOKEN.trim()
        return appId.isNotEmpty() && appId.all { it.isDigit() } && clientToken.isNotEmpty()
    }

    fun maskedAppIdPreview(): String {
        val appId = BuildConfig.FACEBOOK_APP_ID.trim()
        return when {
            appId.isEmpty() -> "MISSING"
            appId.length <= 6 -> appId
            else -> "${appId.take(4)}...${appId.takeLast(4)}"
        }
    }

    /**
     * Computes the Base64 SHA-1 Android Key Hash of the currently running APK signer
     * (paste directly into Meta Developer Console -> Android Platform -> Key Hashes).
     */
    @Suppress("DEPRECATION")
    fun computeAndroidKeyHash(context: Context): String {
        return try {
            val appCtx = context.applicationContext
            val pm = appCtx.packageManager
            val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(appCtx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo
                val certs = if (si?.hasMultipleSigners() == true) {
                    si.apkContentsSigners
                } else {
                    si?.signingCertificateHistory
                }
                certs?.firstOrNull()?.toByteArray()
            } else {
                pm.getPackageInfo(appCtx.packageName, PackageManager.GET_SIGNATURES)
                    .signatures?.firstOrNull()?.toByteArray()
            } ?: return "unavailable"

            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            Base64.encodeToString(digest, Base64.NO_WRAP)
        } catch (_: Throwable) {
            "unavailable"
        }
    }

    @Suppress("DEPRECATION")
    private fun ensureSdkInitialized(context: Context): Boolean {
        if (!isConfigured()) return false
        return try {
            val appCtx = context.applicationContext
            FacebookSdk.setApplicationId(BuildConfig.FACEBOOK_APP_ID.trim())
            FacebookSdk.setClientToken(BuildConfig.FACEBOOK_CLIENT_TOKEN.trim())
            FacebookSdk.setAutoLogAppEventsEnabled(false)
            FacebookSdk.setAdvertiserIDCollectionEnabled(false)
            if (!FacebookSdk.isInitialized()) {
                FacebookSdk.sdkInitialize(appCtx)
                FacebookSdk.fullyInitialize()
            }
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to initialize Facebook SDK", t)
            AuthDiagnostics.recordEvent(
                provider = "FACEBOOK",
                step = "SDK_INIT",
                success = false,
                errorCode = t.javaClass.simpleName,
                message = t.localizedMessage.orEmpty().ifBlank { "SDK init failed" }
            )
            false
        }
    }

    fun signInOrLinkWithFacebook(
        context: Context,
        scope: CoroutineScope,
        linkToCurrentUser: Boolean,
        onAuthSuccess: (isNewUser: Boolean) -> Unit,
        onAuthError: (String) -> Unit
    ) {
        val step = if (linkToCurrentUser) "LINK" else "SIGN_IN"
        if (!isFirebaseInitialized(context)) {
            AuthDiagnostics.recordEvent("FACEBOOK", step, false, "Firebase uninitialized", "NO_FIREBASE")
            onAuthError(
                "Firebase কনফিগারেশন (app/google-services.json) এই বিল্ডে যুক্ত নেই। GitHub Secrets-এ GOOGLE_SERVICES_JSON যোগ করুন।"
            )
            return
        }
        if (!isConfigured()) {
            val keyHash = computeAndroidKeyHash(context)
            AuthDiagnostics.recordEvent(
                provider = "FACEBOOK",
                step = step,
                success = false,
                errorCode = "MISSING_META_SECRETS",
                message = "FACEBOOK_APP_ID / FACEBOOK_CLIENT_TOKEN not set in Secrets (KeyHash=$keyHash)"
            )
            onAuthError(
                "Meta Facebook Android SDK এখনো সক্রিয় হয়নি কারণ Meta App ID ও Client Token এই বিল্ডে সেট করা নেই। Meta Developer Console থেকে App ID ও Client Token নিয়ে AI Studio/GitHub Secrets-এ FACEBOOK_APP_ID এবং FACEBOOK_CLIENT_TOKEN যোগ করে নতুন APK বিল্ড করুন। Key Hash: $keyHash"
            )
            return
        }
        if (linkToCurrentUser && Firebase.auth.currentUser == null) {
            onAuthError("আগে যেকোনো একটি অ্যাকাউন্টে লগইন করুন।")
            return
        }

        val activity = context.findHostActivity()
        val registryOwner = activity as? ActivityResultRegistryOwner
        if (activity == null || registryOwner == null) {
            onAuthError("Facebook লগইন চালু করার জন্য একটি বৈধ Activity পাওয়া যায়নি।")
            return
        }

        if (!ensureSdkInitialized(context)) {
            onAuthError("Meta Facebook SDK চালু করতে সমস্যা হয়েছে। App ID ও Client Token যাচাই করুন।")
            return
        }

        val callbackManager = CallbackManager.Factory.create()
        val loginManager = LoginManager.getInstance()

        loginManager.registerCallback(
            callbackManager,
            object : FacebookCallback<LoginResult> {
                override fun onSuccess(result: LoginResult) {
                    loginManager.unregisterCallback(callbackManager)
                    val accessToken = result.accessToken.token
                    scope.launch {
                        try {
                            val credential = FacebookAuthProvider.getCredential(accessToken)
                            val authResult = if (linkToCurrentUser) {
                                val currentUser = Firebase.auth.currentUser
                                    ?: throw IllegalStateException("No signed-in user to link.")
                                currentUser.linkWithCredential(credential).await()
                            } else {
                                Firebase.auth.signInWithCredential(credential).await()
                            }
                            val isNew = authResult.additionalUserInfo?.isNewUser ?: false
                            AuthDiagnostics.recordEvent(
                                provider = "FACEBOOK",
                                step = step,
                                success = true,
                                message = if (linkToCurrentUser) {
                                    "Facebook linked successfully"
                                } else {
                                    "Signed in via Facebook (isNew=$isNew)"
                                }
                            )
                            onAuthSuccess(isNew)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            Log.e(TAG, "Firebase Facebook credential exchange failed", e)
                            AuthDiagnostics.recordEvent(
                                provider = "FACEBOOK",
                                step = step,
                                success = false,
                                errorCode = (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName,
                                message = e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName }
                            )
                            onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.FACEBOOK))
                        }
                    }
                }

                override fun onCancel() {
                    loginManager.unregisterCallback(callbackManager)
                    AuthDiagnostics.recordEvent(
                        provider = "FACEBOOK",
                        step = step,
                        success = false,
                        errorCode = "CANCELLED",
                        message = "User cancelled Facebook login"
                    )
                    onAuthError("Facebook লগইন বাতিল হয়েছে। আবার চেষ্টা করুন।")
                }

                override fun onError(error: FacebookException) {
                    loginManager.unregisterCallback(callbackManager)
                    Log.e(TAG, "Facebook SDK login error", error)
                    AuthDiagnostics.recordEvent(
                        provider = "FACEBOOK",
                        step = step,
                        success = false,
                        errorCode = error.javaClass.simpleName,
                        message = error.localizedMessage.orEmpty().ifBlank { "Facebook SDK error" }
                    )
                    onAuthError(
                        "Facebook লগইন ব্যর্থ হয়েছে (${error.localizedMessage ?: "SDK error"})। Meta Console-এ Package Name ও Key Hash মিলিয়ে নিন এবং Facebook Provider চালু আছে কি না যাচাই করুন।"
                    )
                }
            }
        )

        try {
            loginManager.logIn(
                registryOwner,
                callbackManager,
                listOf("email", "public_profile")
            )
        } catch (t: Throwable) {
            loginManager.unregisterCallback(callbackManager)
            Log.e(TAG, "Failed to launch Facebook Login sheet", t)
            AuthDiagnostics.recordEvent(
                provider = "FACEBOOK",
                step = step,
                success = false,
                errorCode = t.javaClass.simpleName,
                message = t.localizedMessage.orEmpty().ifBlank { "Launch error" }
            )
            onAuthError("Facebook লগইন স্ক্রিন খোলা যায়নি। Meta App সেটিংস ও ইন্টারনেট সংযোগ যাচাই করুন।")
        }
    }
}
