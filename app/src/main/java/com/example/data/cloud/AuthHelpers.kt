package com.example.data.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AuthMode {
    LOGIN,
    CREATE_ACCOUNT
}

enum class AuthProviderKind(val labelEn: String, val labelBn: String) {
    GOOGLE("Google", "Google"),
    PHONE("Phone OTP", "মোবাইল OTP"),
    FACEBOOK("Facebook", "Facebook")
}

object AuthValidation {

    private val BD_LOCAL_REGEX = Regex("^01[3-9]\\d{8}$")
    private val BD_NO_ZERO_REGEX = Regex("^1[3-9]\\d{8}$")
    private val BD_COUNTRY_NO_PLUS_REGEX = Regex("^8801[3-9]\\d{8}$")
    private val E164_REGEX = Regex("^\\+[1-9]\\d{7,14}$")
    private val OTP_REGEX = Regex("^\\d{6}$")
    private val USERNAME_REGEX = Regex("^[a-z0-9._]{3,24}$")

    /**
     * Normalizes Bangladeshi local mobile numbers (e.g., 01712345678, 1712345678, +8801712345678)
     * or valid international E.164 numbers (+countrycode...) for Firebase Phone Auth.
     */
    fun normalizePhoneNumber(rawInput: String, defaultCountryCode: String = "+880"): Result<String> {
        val stripped = rawInput.trim()
            .replace(" ", "")
            .replace("-", "")
            .replace("(", "")
            .replace(")", "")
        if (stripped.isEmpty()) {
            return Result.failure(IllegalArgumentException("মোবাইল নম্বর লিখুন / Enter a phone number."))
        }
        val normalized = when {
            stripped.startsWith("+") -> stripped
            defaultCountryCode == "+880" && BD_LOCAL_REGEX.matches(stripped) -> "+88$stripped"
            defaultCountryCode == "+880" && BD_NO_ZERO_REGEX.matches(stripped) -> "+880$stripped"
            defaultCountryCode == "+880" && BD_COUNTRY_NO_PLUS_REGEX.matches(stripped) -> "+$stripped"
            else -> {
                val digits = stripped.filter { it.isDigit() }
                val cc = if (defaultCountryCode.startsWith("+")) defaultCountryCode else "+$defaultCountryCode"
                "$cc${digits.trimStart('0')}"
            }
        }
        if (normalized.startsWith("+880") && !Regex("^\\+8801[3-9]\\d{8}$").matches(normalized)) {
            return Result.failure(
                IllegalArgumentException("সঠিক বাংলাদেশী নম্বর দিন (যেমন 017XXXXXXXX) / Enter a valid BD number.")
            )
        }
        if (!E164_REGEX.matches(normalized)) {
            return Result.failure(
                IllegalArgumentException("সঠিক আন্তর্জাতিক নম্বর দিন (+8801XXXXXXXXX) / Invalid phone format.")
            )
        }
        return Result.success(normalized)
    }

    fun isValidOtpCode(rawCode: String): Boolean = OTP_REGEX.matches(rawCode.trim())

    fun normalizeUsername(rawInput: String): Result<String> {
        val cleaned = rawInput.trim().removePrefix("@").lowercase(Locale.US)
        if (!USERNAME_REGEX.matches(cleaned)) {
            return Result.failure(
                IllegalArgumentException(
                    "Username ৩-২৪ অক্ষরের হতে হবে (a-z, 0-9, . বা _) / 3-24 chars: lowercase letters, digits, . or _"
                )
            )
        }
        return Result.success("@$cleaned")
    }

    fun isValidDisplayName(rawInput: String): Boolean = rawInput.trim().length in 2..36

    fun detectPrimaryProvider(user: FirebaseUser?): AuthProviderKind {
        val ids = user?.providerData?.map { it.providerId }.orEmpty()
        return when {
            ids.contains("facebook.com") -> AuthProviderKind.FACEBOOK
            ids.contains("phone") -> AuthProviderKind.PHONE
            else -> AuthProviderKind.GOOGLE
        }
    }

    fun mapAuthError(error: Throwable, provider: AuthProviderKind): String {
        val msg = error.message.orEmpty()
        val code = (error as? FirebaseAuthException)?.errorCode.orEmpty()
        return when {
            code == "ERROR_OPERATION_NOT_ALLOWED" ||
                msg.contains("OPERATION_NOT_ALLOWED", ignoreCase = true) ||
                msg.contains("not allowed", ignoreCase = true) ||
                msg.contains("disabled", ignoreCase = true) -> {
                if (provider == AuthProviderKind.PHONE) {
                    "Firebase Console-এ Phone OTP চালু নেই। Console → Authentication → Sign-in method → Phone → Enable করুন।"
                } else if (provider == AuthProviderKind.FACEBOOK) {
                    "Firebase Console-এ Facebook Login চালু নেই। Meta App ID ও Secret দিয়ে Console → Authentication → Sign-in method → Facebook → Enable করুন।"
                } else {
                    "এই লগইন পদ্ধতিটি Firebase Console-এ চালু নেই।"
                }
            }
            code == "ERROR_PROVIDER_ALREADY_LINKED" ->
                "এই লগইন পদ্ধতিটি ইতিমধ্যেই আপনার অ্যাকাউন্টে যুক্ত আছে।"
            code == "ERROR_CREDENTIAL_ALREADY_IN_USE" ||
                msg.contains("already in use", ignoreCase = true) ||
                msg.contains("already associated with a different", ignoreCase = true) ->
                "এই মোবাইল নম্বর/অ্যাকাউন্টটি ইতিমধ্যেই অন্য একটি VideoEarn BD অ্যাকাউন্টের সাথে যুক্ত আছে। ডুপ্লিকেট অ্যাকাউন্ট এড়াতে আগের অ্যাকাউন্টেই লগইন করুন।"
            error is FirebaseAuthUserCollisionException ||
                code == "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
                "এই ইমেইল/নম্বর ইতিমধ্যেই অন্য একটি পদ্ধতিতে যুক্ত আছে। আগের পদ্ধতিতে লগইন করে Profile → লিঙ্কড অ্যাকাউন্ট থেকে যুক্ত করুন।"
            msg.contains("BILLING_NOT_ENABLED", ignoreCase = true) ||
                code == "ERROR_BILLING_NOT_ENABLED" ->
                "Firebase Spark ফ্রি প্ল্যানে আসল মোবাইল নম্বরে SMS OTP পাঠানো যায় না। পরীক্ষার জন্য Firebase Console → Authentication → Phone → Phone numbers for testing-এ যুক্ত Test Number ও Test Code ব্যবহার করুন।"
            code == "ERROR_INVALID_PHONE_NUMBER" ||
                msg.contains("INVALID_PHONE_NUMBER", ignoreCase = true) ||
                msg.contains("format of the phone number", ignoreCase = true) ->
                "মোবাইল নম্বর ফরম্যাট সঠিক নয়। বাংলাদেশী নম্বরের জন্য 017XXXXXXXX বা +88017XXXXXXXX দিন।"
            code == "ERROR_INVALID_VERIFICATION_CODE" ||
                msg.contains("verification code", ignoreCase = true) ->
                "ভুল OTP কোড। SMS-এর ৬ সংখ্যার সঠিক কোড দিন।"
            code == "ERROR_SESSION_EXPIRED" || msg.contains("expired", ignoreCase = true) ->
                "OTP কোডের মেয়াদ শেষ হয়েছে। আবার 'Resend OTP' চাপুন।"
            error is FirebaseAuthInvalidCredentialsException ->
                if (provider == AuthProviderKind.PHONE) {
                    "নম্বর বা OTP কোড সঠিক নয়। দয়া করে যাচাই করে আবার চেষ্টা করুন।"
                } else {
                    "লগইন তথ্য সঠিক নয়। আবার চেষ্টা করুন।"
                }
            error is FirebaseTooManyRequestsException || code == "ERROR_TOO_MANY_REQUESTS" ->
                "অনেকবার চেষ্টা করা হয়েছে। কিছুক্ষণ পরে আবার চেষ্টা করুন।"
            msg.contains("quota", ignoreCase = true) || code == "ERROR_QUOTA_EXCEEDED" ->
                "আজকের SMS OTP কোটা শেষ হয়েছে। Firebase Billing বা Test Number চেক করুন।"
            error is FirebaseNetworkException || msg.contains("network", ignoreCase = true) ->
                "ইন্টারনেট সংযোগ পাওয়া যায়নি। Wi-Fi বা মোবাইল ডেটা চালু করে আবার চেষ্টা করুন।"
            error is NoCredentialException ||
                msg.contains("no credential", ignoreCase = true) ||
                msg.contains("no account", ignoreCase = true) ->
                "এই ডিভাইসে কোনো Google অ্যাকাউন্ট পাওয়া যায়নি। নিচের 'Browser দিয়ে Google লগইন' বাটনটি চেষ্টা করুন অথবা ফোনে Gmail যোগ করুন।"
            code == "ERROR_APP_NOT_AUTHORIZED" ||
                msg.contains("17028", ignoreCase = false) ||
                msg.contains("17499", ignoreCase = false) ||
                msg.contains("APP_NOT_AUTHORIZED", ignoreCase = true) ->
                "এই APK-এর SHA-1/SHA-256 বা Package Name Firebase Console-এ নিবন্ধিত নেই। gen-lang-client-0692126933 প্রজেক্টে SHA-1 ও SHA-256 যোগ করে আবার চেষ্টা করুন।"
            msg.contains("[16]", ignoreCase = false) ||
                msg.contains("Account reauth failed", ignoreCase = true) ->
                "Google Play Services যাচাই ব্যর্থ ([16] Account reauth failed)। APK-এর SHA-1 Firebase Console-এর OAuth Client-এ যুক্ত নেই অথবা সঠিক google-services.json ব্যবহৃত হয়নি। আপাতত নিচের 'Browser দিয়ে Google লগইন করুন' বাটনটি ব্যবহার করুন।"
            msg.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                msg.contains("10:", ignoreCase = false) ||
                msg.contains("28444", ignoreCase = false) ||
                msg.contains("17093", ignoreCase = false) ||
                msg.contains("INVALID_APP_CREDENTIAL", ignoreCase = true) ||
                msg.contains("reauth", ignoreCase = true) ||
                msg.contains("captcha", ignoreCase = true) ||
                msg.contains("app credential", ignoreCase = true) ||
                msg.contains("SHA", ignoreCase = true) ->
                "Google/Play Services যাচাই (SHA-1/SHA-256) ব্যর্থ হয়েছে। নিচের 'Browser দিয়ে Google লগইন' বাটন দিয়ে চেষ্টা করুন অথবা Firebase Console-এ APK-এর SHA-1 ও SHA-256 যাচাই করুন।"
            msg.contains("cancel", ignoreCase = true) || msg.contains("canceled", ignoreCase = true) ->
                "লগইন বাতিল হয়েছে। আবার চেষ্টা করুন অথবা নিচের 'Browser দিয়ে Google লগইন' ব্যবহার করুন।"
            else -> error.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Authentication failed. Please try again."
        }
    }
}

tailrec fun Context?.findHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findHostActivity()
    else -> null
}

fun isFirebaseInitialized(context: Context): Boolean {
    return try {
        FirebaseApp.getApps(context.applicationContext).isNotEmpty()
    } catch (_: Throwable) {
        false
    }
}

private const val MISSING_FIREBASE_CONFIG_MSG =
    "Firebase কনফিগারেশন (app/google-services.json) এই বিল্ডে যুক্ত নেই। GitHub Secrets-এ GOOGLE_SERVICES_JSON যোগ করে আবার APK বিল্ড করুন।"

fun attemptAutoGoogleSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
): Job? {
    if (credentialManager == null || !isFirebaseInitialized(context)) {
        onUnauthenticated()
        return null
    }
    val currentUser = try {
        Firebase.auth.currentUser
    } catch (_: Throwable) {
        onUnauthenticated()
        return null
    }
    if (currentUser != null) {
        onAuthSuccess()
        return null
    }
    val activity = context.findHostActivity() ?: run {
        onUnauthenticated()
        return null
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return null
    }
    if (clientId.isBlank()) {
        onUnauthenticated()
        return null
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    return scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            onUnauthenticated()
        }
    }
}

fun signInWithGoogleCredentialManager(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: (isNewUser: Boolean) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (diagnosticHint: String?) -> Unit = {}
) {
    val activity = context.findHostActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    if (!isFirebaseInitialized(context)) {
        onAuthError(MISSING_FIREBASE_CONFIG_MSG)
        return
    }
    if (credentialManager == null) {
        onAuthError("এই ডিভাইসে Google Credential Manager চালু নেই। নিচের 'Browser দিয়ে Google লগইন' বাটনটি ব্যবহার করুন।")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    if (clientId.isBlank()) {
        onAuthError("Firebase google-services.json সেট করা নেই। GitHub Secrets-এ GOOGLE_SERVICES_JSON যোগ করে আবার Build করুন।")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val isNew = result.additionalUserInfo?.isNewUser ?: false
                AuthDiagnostics.recordEvent(
                    provider = "GOOGLE",
                    step = "NATIVE_SIGN_IN",
                    success = true,
                    message = "Signed in (isNew=$isNew)"
                )
                onAuthSuccess(isNew)
            } else {
                AuthDiagnostics.recordEvent(
                    provider = "GOOGLE",
                    step = "NATIVE_SIGN_IN",
                    success = false,
                    message = "Unexpected credential type: ${cred.type}"
                )
                onAuthError("Unexpected credential type returned by Google.")
            }
        } catch (e: GetCredentialCancellationException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            val diag = AuthDiagnostics.shortLine(context)
            Log.w("Auth", "Google Sign-In flow cancelled (type=${e.type}): $raw | $diag", e)
            AuthDiagnostics.recordEvent(
                provider = "GOOGLE",
                step = "NATIVE_SIGN_IN",
                success = false,
                errorCode = "CANCELLED/${e.type}",
                message = raw.ifBlank { "Cancelled by user or Play Services" }
            )
            val isReauthError = raw.contains("[16]", ignoreCase = false) ||
                raw.contains("Account reauth failed", ignoreCase = true)
            val isConfigError = raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                raw.contains("28444", ignoreCase = false) ||
                raw.contains("10:", ignoreCase = false) ||
                raw.contains("reauth", ignoreCase = true) ||
                raw.contains("SHA", ignoreCase = true)
            val hint = when {
                isReauthError ->
                    "Google Play Services যাচাই ব্যর্থ ([16] Account reauth failed)। সঠিক Firebase google-services.json ও SHA-1/SHA-256 মিলিয়ে নিন, অথবা নিচের 'Browser দিয়ে Google লগইন করুন' বাটনটি ব্যবহার করুন।\n[$diag]"
                isConfigError ->
                    "Google Play Services কনফিগারেশন ত্রুটি ($raw)। নিচের 'Browser দিয়ে Google লগইন' বাটনটি ব্যবহার করুন।\n[$diag]"
                else -> null
            }
            onAuthCancelled(hint)
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credential available on device: ${e.message}", e)
            AuthDiagnostics.recordEvent(
                provider = "GOOGLE",
                step = "NATIVE_SIGN_IN",
                success = false,
                errorCode = "NO_CREDENTIAL",
                message = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            )
            onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
        } catch (e: GetCredentialException) {
            val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
            val diag = AuthDiagnostics.shortLine(context)
            Log.e("Auth", "Credential Manager error (type=${e.type}): $raw | $diag", e)
            AuthDiagnostics.recordEvent(
                provider = "GOOGLE",
                step = "NATIVE_SIGN_IN",
                success = false,
                errorCode = e.type,
                message = raw.ifBlank { e.javaClass.simpleName }
            )
            val baseMsg = AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE)
            val includeDiag = raw.contains("[16]", ignoreCase = false) ||
                raw.contains("reauth", ignoreCase = true) ||
                raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                raw.contains("SHA", ignoreCase = true)
            onAuthError(if (includeDiag) "$baseMsg\n[$diag]" else baseMsg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val diag = AuthDiagnostics.shortLine(context)
            Log.e("Auth", "Google Sign-In failed | $diag", e)
            AuthDiagnostics.recordEvent(
                provider = "GOOGLE",
                step = "NATIVE_SIGN_IN",
                success = false,
                errorCode = (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName,
                message = e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName }
            )
            onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
        }
    }
}

/**
 * Fallback REAL Google Sign-In via Firebase Auth's built-in OAuthProvider("google.com") flow.
 * Uses the exact same provisioned Google provider in Firebase Auth — useful on emulators or
 * devices where Credential Manager returns GetCredentialCancellationException or NoCredentialException.
 */
fun signInWithGoogleOAuthFallback(
    context: Context,
    scope: CoroutineScope,
    onAuthSuccess: (isNewUser: Boolean) -> Unit,
    onAuthError: (String) -> Unit
) {
    val activity = context.findHostActivity() ?: run {
        onAuthError("Unable to launch Google OAuth without an Activity context.")
        return
    }
    if (!isFirebaseInitialized(context)) {
        AuthDiagnostics.recordEvent("GOOGLE", "BROWSER_OAUTH", false, "Firebase uninitialized", "NO_FIREBASE")
        onAuthError(MISSING_FIREBASE_CONFIG_MSG)
        return
    }
    val provider = try {
        OAuthProvider.newBuilder("google.com").apply {
            scopes = listOf("email", "profile")
            addCustomParameter("prompt", "select_account")
        }.build()
    } catch (e: Exception) {
        Log.e("Auth", "Google OAuthProvider not supported via builder", e)
        AuthDiagnostics.recordEvent("GOOGLE", "BROWSER_OAUTH", false, e.message.orEmpty(), e.javaClass.simpleName)
        onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
        return
    }
    scope.launch {
        try {
            val pending = Firebase.auth.pendingAuthResult
            val result = if (pending != null && (!pending.isComplete || pending.isSuccessful)) {
                pending.await()
            } else {
                Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            }
            val isNew = result.additionalUserInfo?.isNewUser ?: false
            AuthDiagnostics.recordEvent("GOOGLE", "BROWSER_OAUTH", true, "Signed in via browser (isNew=$isNew)")
            onAuthSuccess(isNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Browser OAuth fallback failed", e)
            AuthDiagnostics.recordEvent(
                provider = "GOOGLE",
                step = "BROWSER_OAUTH",
                success = false,
                errorCode = (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName,
                message = e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName }
            )
            onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
        }
    }
}

/**
 * Initiates REAL Firebase Phone Auth SMS OTP verification.
 * Requires Phone Sign-In enabled in Firebase Console -> Authentication -> Sign-in method -> Phone.
 */
fun startPhoneOtpVerification(
    context: Context,
    phoneNumberE164: String,
    resendToken: PhoneAuthProvider.ForceResendingToken?,
    scope: CoroutineScope,
    onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
    onAutoVerifiedSuccess: (isNewUser: Boolean) -> Unit,
    onVerificationFailed: (String) -> Unit,
    linkToCurrentUser: Boolean = false
) {
    val activity = context.findHostActivity() ?: run {
        onVerificationFailed("Unable to launch Phone Verification without an Activity context.")
        return
    }
    if (!isFirebaseInitialized(context)) {
        onVerificationFailed(MISSING_FIREBASE_CONFIG_MSG)
        return
    }
    val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
        override fun onVerificationCompleted(credential: PhoneAuthCredential) {
            scope.launch {
                try {
                    val result = if (linkToCurrentUser) {
                        val currentUser = Firebase.auth.currentUser
                            ?: throw IllegalStateException("No signed-in user to link.")
                        currentUser.linkWithCredential(credential).await()
                    } else {
                        Firebase.auth.signInWithCredential(credential).await()
                    }
                    val isNew = result.additionalUserInfo?.isNewUser ?: false
                    AuthDiagnostics.recordEvent(
                        "PHONE",
                        if (linkToCurrentUser) "AUTO_LINK" else "AUTO_VERIFY",
                        true,
                        if (linkToCurrentUser) "Auto-linked phone" else "Auto-verified (isNew=$isNew)"
                    )
                    onAutoVerifiedSuccess(isNew)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("Auth", "Auto phone credential operation failed", e)
                    AuthDiagnostics.recordEvent(
                        "PHONE",
                        if (linkToCurrentUser) "AUTO_LINK" else "AUTO_VERIFY",
                        false,
                        e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName },
                        (e as? FirebaseAuthException)?.errorCode
                    )
                    onVerificationFailed(AuthValidation.mapAuthError(e, AuthProviderKind.PHONE))
                }
            }
        }

        override fun onVerificationFailed(e: FirebaseException) {
            Log.e("Auth", "Phone OTP verification failed", e)
            AuthDiagnostics.recordEvent(
                "PHONE",
                "SEND_OTP",
                false,
                e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName },
                (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName
            )
            onVerificationFailed(AuthValidation.mapAuthError(e, AuthProviderKind.PHONE))
        }

        override fun onCodeSent(
            verificationId: String,
            token: PhoneAuthProvider.ForceResendingToken
        ) {
            AuthDiagnostics.recordEvent("PHONE", "SEND_OTP", true, "OTP SMS dispatched")
            onCodeSent(verificationId, token)
        }
    }

    try {
        val builder = PhoneAuthOptions.newBuilder(Firebase.auth)
            .setPhoneNumber(phoneNumberE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (resendToken != null) {
            builder.setForceResendingToken(resendToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    } catch (e: Throwable) {
        Log.e("Auth", "verifyPhoneNumber threw synchronously", e)
        AuthDiagnostics.recordEvent("PHONE", "SEND_OTP", false, e.localizedMessage.orEmpty(), e.javaClass.simpleName)
        onVerificationFailed(AuthValidation.mapAuthError(e, AuthProviderKind.PHONE))
    }
}

fun verifyPhoneOtpCode(
    verificationId: String,
    otpCode: String,
    scope: CoroutineScope,
    onAuthSuccess: (isNewUser: Boolean) -> Unit,
    onAuthError: (String) -> Unit
) {
    if (verificationId.isBlank()) {
        onAuthError("OTP সেশন পাওয়া যায়নি। দয়া করে আবার 'OTP কোড পাঠান' চাপুন।")
        return
    }
    if (!AuthValidation.isValidOtpCode(otpCode)) {
        onAuthError("৬ সংখ্যার সঠিক OTP কোড লিখুন / Enter the 6-digit OTP code.")
        return
    }
    scope.launch {
        try {
            val credential = PhoneAuthProvider.getCredential(verificationId, otpCode.trim())
            val result = Firebase.auth.signInWithCredential(credential).await()
            val isNew = result.additionalUserInfo?.isNewUser ?: false
            AuthDiagnostics.recordEvent("PHONE", "VERIFY_OTP", true, "OTP verified (isNew=$isNew)")
            onAuthSuccess(isNew)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e("Auth", "OTP code sign-in failed", e)
            AuthDiagnostics.recordEvent(
                "PHONE",
                "VERIFY_OTP",
                false,
                e.localizedMessage.orEmpty().ifBlank { e.javaClass.simpleName },
                (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName
            )
            onAuthError(AuthValidation.mapAuthError(e, AuthProviderKind.PHONE))
        }
    }
}

/**
 * Initiates REAL Facebook Login via Meta Facebook Android SDK when configured in Secrets.
 * Never crashes or fabricates fake credentials when FACEBOOK_APP_ID / FACEBOOK_CLIENT_TOKEN are unset.
 */
fun signInWithFacebookOAuth(
    context: Context,
    scope: CoroutineScope,
    onAuthSuccess: (isNewUser: Boolean) -> Unit,
    onAuthError: (String) -> Unit
) {
    FacebookAuthHelper.signInOrLinkWithFacebook(
        context = context,
        scope = scope,
        linkToCurrentUser = false,
        onAuthSuccess = onAuthSuccess,
        onAuthError = onAuthError
    )
}

fun signOutFromFirebase(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                try {
                    Firebase.auth.signOut()
                } catch (e: Exception) {
                    Log.w("Auth", "Firebase signOut skipped: ${e.message}")
                }
                onSignOutComplete()
            }
        }
    }
}
