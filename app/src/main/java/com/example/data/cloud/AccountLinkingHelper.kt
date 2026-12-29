package com.example.data.cloud

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Real Firebase Auth account linking helpers so a single VideoEarn BD user
 * can link Google, Phone OTP (+880), and Facebook without creating duplicate accounts.
 */
object AccountLinkingHelper {

    private const val TAG = "AccountLinking"

    fun getLinkedProviders(context: Context): Set<AuthProviderKind> {
        if (!isFirebaseInitialized(context)) return emptySet()
        return try {
            val user = Firebase.auth.currentUser ?: return emptySet()
            val ids = user.providerData.map { it.providerId }.toSet()
            buildSet {
                if (ids.contains("google.com")) add(AuthProviderKind.GOOGLE)
                if (ids.contains("phone")) add(AuthProviderKind.PHONE)
                if (ids.contains("facebook.com")) add(AuthProviderKind.FACEBOOK)
            }
        } catch (_: Throwable) {
            emptySet()
        }
    }

    fun getLinkedPhoneNumber(context: Context): String? {
        if (!isFirebaseInitialized(context)) return null
        return runCatching { Firebase.auth.currentUser?.phoneNumber?.takeIf { it.isNotBlank() } }.getOrNull()
    }

    fun getLinkedEmail(context: Context): String? {
        if (!isFirebaseInitialized(context)) return null
        return runCatching {
            val user = Firebase.auth.currentUser ?: return null
            user.email?.takeIf { it.isNotBlank() }
                ?: user.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email
        }.getOrNull()
    }

    fun linkGoogleToCurrentUser(
        context: Context,
        credentialManager: CredentialManager?,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findHostActivity() ?: run {
            onError("Google লিঙ্ক করার জন্য Activity পাওয়া যায়নি।")
            return
        }
        if (!isFirebaseInitialized(context)) {
            onError("Firebase কনফিগারেশন যুক্ত নেই।")
            return
        }
        val currentUser = Firebase.auth.currentUser ?: run {
            onError("আগে লগইন করুন।")
            return
        }
        if (credentialManager == null) {
            linkGoogleViaBrowserFallback(context, scope, onSuccess, onError)
            return
        }
        val clientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrDefault("")
        if (clientId.isBlank()) {
            onError("default_web_client_id পাওয়া যায়নি। সঠিক google-services.json নিশ্চিত করুন।")
            return
        }

        val option = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    currentUser.linkWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    AuthDiagnostics.recordEvent("GOOGLE", "LINK", true, "Google account linked")
                    onSuccess()
                } else {
                    onError("অপ্রত্যাশিত Google credential পাওয়া গেছে।")
                }
            } catch (e: GetCredentialCancellationException) {
                val raw = e.errorMessage?.toString().orEmpty().ifBlank { e.message.orEmpty() }
                if (raw.contains("[16]", false) || raw.contains("reauth", true) || raw.contains("DEVELOPER_ERROR", true)) {
                    AuthDiagnostics.recordEvent("GOOGLE", "LINK", false, raw, "FALLBACK_BROWSER")
                    linkGoogleViaBrowserFallback(context, scope, onSuccess, onError)
                } else {
                    onError("Google লিঙ্কিং বাতিল হয়েছে।")
                }
            } catch (e: GetCredentialException) {
                AuthDiagnostics.recordEvent("GOOGLE", "LINK", false, e.message.orEmpty(), e.type)
                linkGoogleViaBrowserFallback(context, scope, onSuccess, onError)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Google link failed", e)
                AuthDiagnostics.recordEvent(
                    "GOOGLE",
                    "LINK",
                    false,
                    e.localizedMessage.orEmpty(),
                    (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName
                )
                onError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
            }
        }
    }

    private fun linkGoogleViaBrowserFallback(
        context: Context,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findHostActivity() ?: run {
            onError("Google Browser লিঙ্ক করার জন্য Activity পাওয়া যায়নি।")
            return
        }
        val currentUser = Firebase.auth.currentUser ?: run {
            onError("আগে লগইন করুন।")
            return
        }
        val provider = OAuthProvider.newBuilder("google.com").apply {
            scopes = listOf("email", "profile")
            addCustomParameter("prompt", "select_account")
        }.build()
        scope.launch {
            try {
                currentUser.startActivityForLinkWithProvider(activity, provider).await()
                AuthDiagnostics.recordEvent("GOOGLE", "LINK_BROWSER", true, "Google linked via browser OAuth")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Google browser link failed", e)
                AuthDiagnostics.recordEvent(
                    "GOOGLE",
                    "LINK_BROWSER",
                    false,
                    e.localizedMessage.orEmpty(),
                    (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName
                )
                onError(AuthValidation.mapAuthError(e, AuthProviderKind.GOOGLE))
            }
        }
    }

    fun linkPhoneOtpCodeToCurrentUser(
        verificationId: String,
        otpCode: String,
        scope: CoroutineScope,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (verificationId.isBlank()) {
            onError("OTP সেশন পাওয়া যায়নি। আবার 'OTP পাঠান' চাপুন।")
            return
        }
        if (!AuthValidation.isValidOtpCode(otpCode)) {
            onError("৬ সংখ্যার সঠিক OTP কোড লিখুন।")
            return
        }
        val currentUser = Firebase.auth.currentUser ?: run {
            onError("আগে লগইন করুন।")
            return
        }
        scope.launch {
            try {
                val credential = PhoneAuthProvider.getCredential(verificationId, otpCode.trim())
                currentUser.linkWithCredential(credential).await()
                AuthDiagnostics.recordEvent("PHONE", "LINK_OTP", true, "Phone OTP linked to current account")
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.e(TAG, "Phone OTP link failed", e)
                AuthDiagnostics.recordEvent(
                    "PHONE",
                    "LINK_OTP",
                    false,
                    e.localizedMessage.orEmpty(),
                    (e as? FirebaseAuthException)?.errorCode ?: e.javaClass.simpleName
                )
                onError(AuthValidation.mapAuthError(e, AuthProviderKind.PHONE))
            }
        }
    }
}
