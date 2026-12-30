package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.data.cloud.AuthDiagnostics
import com.example.data.cloud.AuthMode
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.data.cloud.FacebookAuthHelper
import com.example.data.cloud.PhoneAuthDiagnosticStatus
import com.example.data.cloud.attemptAutoGoogleSignIn
import com.example.data.cloud.signInWithFacebookOAuth
import com.example.data.cloud.signInWithGoogleCredentialManager
import com.example.data.cloud.signInWithGoogleOAuthFallback
import com.example.data.cloud.startPhoneOtpVerification
import com.example.data.cloud.verifyPhoneOtpCode
import com.example.ui.components.AuthDiagnosticsDialog
import com.example.ui.components.OtpCodeInput
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.ShaplaTertiaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

private sealed interface AuthStep {
    data object ChooseProvider : AuthStep
    data object PhoneInput : AuthStep
    data class OtpVerify(
        val phoneE164: String,
        val verificationId: String,
        val resendToken: PhoneAuthProvider.ForceResendingToken
    ) : AuthStep
}

private val FacebookBlue = Color(0xFF1877F2)

@Composable
fun AuthScreen(
    onAuthSuccess: (isNewUser: Boolean, authMode: AuthMode) -> Unit,
    isFirebaseConfigured: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        try {
            CredentialManager.create(context)
        } catch (_: Throwable) {
            null
        }
    }

    var isBengali by remember { mutableStateOf(true) }
    var authMode by remember { mutableStateOf(AuthMode.LOGIN) }
    var step by remember { mutableStateOf<AuthStep>(AuthStep.ChooseProvider) }
    var loadingProvider by remember { mutableStateOf<AuthProviderKind?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showGoogleOAuthFallback by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var autoSignInJob by remember { mutableStateOf<Job?>(null) }

    var phoneInput by remember { mutableStateOf("") }
    var otpInput by remember { mutableStateOf("") }
    var resendCooldownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(isFirebaseConfigured) {
        if (isFirebaseConfigured) {
            autoSignInJob = attemptAutoGoogleSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { onAuthSuccess(false, AuthMode.LOGIN) },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    LaunchedEffect(resendCooldownSec) {
        if (resendCooldownSec > 0) {
            delay(1000L)
            resendCooldownSec -= 1
        }
    }

    BackHandler(enabled = step != AuthStep.ChooseProvider) {
        errorMessage = null
        infoMessage = null
        step = if (step is AuthStep.OtpVerify) AuthStep.PhoneInput else AuthStep.ChooseProvider
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF061613), Color(0xFF080C10), Color(0xFF0E090D))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Language Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step != AuthStep.ChooseProvider) {
                IconButton(
                    onClick = {
                        errorMessage = null
                        infoMessage = null
                        step = if (step is AuthStep.OtpVerify) AuthStep.PhoneInput else AuthStep.ChooseProvider
                    },
                    modifier = Modifier.testTag("auth_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { showDiagnostics = true },
                    modifier = Modifier.testTag("auth_diagnostics_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = if (isBengali) "Auth ডায়াগনস্টিকস" else "Auth diagnostics",
                        tint = EmeraldPrimaryDark
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.1f),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { isBengali = !isBengali }
                        .testTag("auth_lang_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = EmeraldPrimaryDark,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isBengali) "বাংলা / EN" else "EN / বাংলা",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }
        }

        if (showDiagnostics) {
            AuthDiagnosticsDialog(
                isBengali = isBengali,
                onDismiss = { showDiagnostics = false }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .padding(top = 42.dp)
                .widthIn(max = 460.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // TikTok-inspired dual-glow app emblem
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimaryDark.copy(alpha = 0.18f))
                        .border(2.dp, EmeraldPrimaryDark.copy(alpha = 0.78f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "VideoEarn BD",
                        tint = EmeraldPrimaryDark,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "VideoEarn BD",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
                Text(
                    text = if (isBengali) {
                        if (authMode == AuthMode.LOGIN) "আপনার অ্যাকাউন্টে লগইন করুন" else "নতুন ক্রিয়েটর অ্যাকাউন্ট খুলুন"
                    } else {
                        if (authMode == AuthMode.LOGIN) "Log in to continue watching & earning" else "Create your free VideoEarn BD account"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center
                )
            }

            // Separate Login / Create Account Segmented Toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141C23),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AuthModeTab(
                        label = if (isBengali) "লগইন" else "Log In",
                        selected = authMode == AuthMode.LOGIN,
                        tag = "auth_mode_login",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authMode = AuthMode.LOGIN
                            errorMessage = null
                            infoMessage = null
                        }
                    )
                    AuthModeTab(
                        label = if (isBengali) "নতুন অ্যাকাউন্ট" else "Create Account",
                        selected = authMode == AuthMode.CREATE_ACCOUNT,
                        tag = "auth_mode_signup",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            authMode = AuthMode.CREATE_ACCOUNT
                            errorMessage = null
                            infoMessage = null
                        }
                    )
                }
            }

            if (!isFirebaseConfigured) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = GoldSecondaryDark.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_missing_firebase_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Configuration missing",
                            tint = GoldSecondaryDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isBengali)
                                "এই APK-এ Firebase কনফিগারেশন (app/google-services.json) যুক্ত নেই। রিয়েল লগইন চালু করতে GitHub Secrets-এ GOOGLE_SERVICES_JSON যোগ করে আবার APK বিল্ড করুন।"
                            else
                                "Firebase config (app/google-services.json) is missing in this APK build. Add GOOGLE_SERVICES_JSON to GitHub Secrets and rebuild to enable real sign-in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Status / Error banners
            if (errorMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusDanger.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_error_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = "Error",
                                tint = StatusDanger,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (showGoogleOAuthFallback) {
                            OutlinedButton(
                                onClick = {
                                    autoSignInJob?.cancel()
                                    autoSignInJob = null
                                    errorMessage = null
                                    infoMessage = null
                                    loadingProvider = AuthProviderKind.GOOGLE
                                    signInWithGoogleOAuthFallback(
                                        context = context,
                                        scope = scope,
                                        onAuthSuccess = { isNew ->
                                            loadingProvider = null
                                            showGoogleOAuthFallback = false
                                            onAuthSuccess(isNew, authMode)
                                        },
                                        onAuthError = { msg ->
                                            loadingProvider = null
                                            errorMessage = msg
                                        }
                                    )
                                },
                                enabled = loadingProvider == null,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = EmeraldPrimaryDark
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("google_oauth_fallback_button")
                            ) {
                                Text(
                                    text = if (isBengali)
                                        "Browser দিয়ে Google লগইন করুন"
                                    else
                                        "Try Google Sign-In via Browser",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }
                }
            }

            if (infoMessage != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusSuccess.copy(alpha = 0.15f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = StatusSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = infoMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            AnimatedContent(targetState = step, label = "authStepTransition") { currentStep ->
                when (currentStep) {
                    is AuthStep.ChooseProvider -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF10181F)),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val actionPrefix = if (authMode == AuthMode.LOGIN) {
                                    if (isBengali) "লগইন করুন:" else "Continue with:"
                                } else {
                                    if (isBengali) "অ্যাকাউন্ট খুলুন:" else "Sign up with:"
                                }
                                Text(
                                    text = actionPrefix,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White.copy(alpha = 0.72f)
                                )

                                // 1. Google / Gmail Sign-In (ACTIVE / Provisioned)
                                ProviderActionButton(
                                    title = if (isBengali) {
                                        if (authMode == AuthMode.LOGIN) "Gmail / Google দিয়ে লগইন" else "Gmail / Google দিয়ে অ্যাকাউন্ট খুলুন"
                                    } else {
                                        if (authMode == AuthMode.LOGIN) "Continue with Google / Gmail" else "Sign up with Google / Gmail"
                                    },
                                    badgeText = if (isBengali) "সক্রিয়" else "Ready",
                                    badgeColor = StatusSuccess,
                                    containerColor = EmeraldPrimaryDark,
                                    contentColor = Color(0xFF041410),
                                    icon = Icons.Filled.AccountCircle,
                                    isLoading = loadingProvider == AuthProviderKind.GOOGLE,
                                    enabled = loadingProvider == null,
                                    tag = "google_sign_in_button",
                                    onClick = {
                                        autoSignInJob?.cancel()
                                        autoSignInJob = null
                                        errorMessage = null
                                        infoMessage = null
                                        showGoogleOAuthFallback = false
                                        loadingProvider = AuthProviderKind.GOOGLE
                                        signInWithGoogleCredentialManager(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = { isNew ->
                                                loadingProvider = null
                                                showGoogleOAuthFallback = false
                                                onAuthSuccess(isNew, authMode)
                                            },
                                            onAuthError = { msg ->
                                                loadingProvider = null
                                                showGoogleOAuthFallback = isFirebaseConfigured
                                                errorMessage = msg
                                            },
                                            scope = scope,
                                            onAuthCancelled = { diagnosticHint ->
                                                loadingProvider = null
                                                showGoogleOAuthFallback = isFirebaseConfigured
                                                errorMessage = diagnosticHint ?: if (isBengali) {
                                                    "Google লগইন বাতিল হয়েছে। আবার চেষ্টা করুন অথবা নিচের 'Browser দিয়ে Google লগইন করুন' বাটনটি চাপুন।"
                                                } else {
                                                    "Google sign-in was cancelled. Tap again or try 'Google Sign-In via Browser' below."
                                                }
                                            }
                                        )
                                    }
                                )

                                // 2. Mobile Number OTP (REAL Firebase Phone Auth & Console Test Numbers)
                                val (phoneDiagStatus, _) = remember(isFirebaseConfigured, loadingProvider, errorMessage) {
                                    AuthDiagnostics.evaluatePhoneAuthStatus(
                                        firebaseInitialized = isFirebaseConfigured,
                                        projectId = "gen-lang-client-0692126933"
                                    )
                                }
                                ProviderActionButton(
                                    title = if (isBengali) {
                                        if (authMode == AuthMode.LOGIN) "মোবাইল নম্বর (OTP) লগইন" else "মোবাইল নম্বর দিয়ে অ্যাকাউন্ট"
                                    } else {
                                        if (authMode == AuthMode.LOGIN) "Continue with Phone (OTP)" else "Sign up with Phone (OTP)"
                                    },
                                    badgeText = when (phoneDiagStatus) {
                                        PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE ->
                                            if (isBengali) "Console বন্ধ" else "Disabled"
                                        PhoneAuthDiagnosticStatus.FIREBASE_UNINITIALIZED ->
                                            if (isBengali) "কনফিগ নেই" else "Missing"
                                        else -> "OTP / Test"
                                    },
                                    badgeColor = when (phoneDiagStatus) {
                                        PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE,
                                        PhoneAuthDiagnosticStatus.FIREBASE_UNINITIALIZED -> StatusDanger
                                        else -> StatusSuccess
                                    },
                                    containerColor = Color(0xFF1A252E),
                                    contentColor = Color.White,
                                    icon = Icons.Filled.PhoneAndroid,
                                    isLoading = false,
                                    enabled = loadingProvider == null,
                                    tag = "phone_sign_in_button",
                                    onClick = {
                                        autoSignInJob?.cancel()
                                        autoSignInJob = null
                                        errorMessage = null
                                        infoMessage = null
                                        showGoogleOAuthFallback = false
                                        step = AuthStep.PhoneInput
                                    }
                                )

                                // 3. Facebook Login (REAL Meta Facebook Android SDK, activated when Secrets are configured)
                                val isFacebookReady = remember { FacebookAuthHelper.isConfigured() }
                                ProviderActionButton(
                                    title = if (isBengali) {
                                        if (authMode == AuthMode.LOGIN) "Facebook দিয়ে লগইন" else "Facebook দিয়ে অ্যাকাউন্ট খুলুন"
                                    } else {
                                        if (authMode == AuthMode.LOGIN) "Continue with Facebook" else "Sign up with Facebook"
                                    },
                                    badgeText = if (isFacebookReady) {
                                        if (isBengali) "চালু" else "OAuth"
                                    } else {
                                        if (isBengali) "সেটআপ বাকি" else "Setup Needed"
                                    },
                                    badgeColor = if (isFacebookReady) StatusSuccess else GoldSecondaryDark,
                                    containerColor = if (isFacebookReady) FacebookBlue else FacebookBlue.copy(alpha = 0.78f),
                                    contentColor = Color.White,
                                    icon = Icons.Filled.Public,
                                    isLoading = loadingProvider == AuthProviderKind.FACEBOOK,
                                    enabled = loadingProvider == null,
                                    tag = "facebook_sign_in_button",
                                    onClick = {
                                        autoSignInJob?.cancel()
                                        autoSignInJob = null
                                        errorMessage = null
                                        infoMessage = null
                                        showGoogleOAuthFallback = false
                                        loadingProvider = AuthProviderKind.FACEBOOK
                                        signInWithFacebookOAuth(
                                            context = context,
                                            scope = scope,
                                            onAuthSuccess = { isNew ->
                                                loadingProvider = null
                                                onAuthSuccess(isNew, authMode)
                                            },
                                            onAuthError = { msg ->
                                                loadingProvider = null
                                                errorMessage = msg
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    is AuthStep.PhoneInput -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF10181F)),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Sms,
                                        contentDescription = null,
                                        tint = EmeraldPrimaryDark
                                    )
                                    Text(
                                        text = if (isBengali) "মোবাইল নম্বর যাচাই (OTP)" else "Mobile Number Verification",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = if (isBengali)
                                        "আপনার মোবাইল নম্বর (যেমন 017XXXXXXXX) অথবা Firebase Console-এ যুক্ত Test Number (+880... বা +1...) লিখুন।"
                                    else
                                        "Enter your mobile number (e.g. 017XXXXXXXX) or a Firebase Console Test Number (+880... or +1...).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.72f)
                                )

                                val showBdPrefix = !phoneInput.trimStart().startsWith("+") &&
                                    !phoneInput.trimStart().startsWith("880")
                                OutlinedTextField(
                                    value = phoneInput,
                                    onValueChange = { if (it.length <= 24) phoneInput = it },
                                    label = { Text(if (isBengali) "মোবাইল বা Test নম্বর (017... / +880...)" else "Phone or Test number (017... / +880...)") },
                                    prefix = if (showBdPrefix) {
                                        { Text("🇧🇩 +880 ", color = EmeraldPrimaryDark, fontWeight = FontWeight.Bold) }
                                    } else {
                                        null
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    colors = authTextFieldColors(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("phone_number_input")
                                )

                                Button(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        val normalized = AuthValidation.normalizePhoneNumber(phoneInput).getOrElse { err ->
                                            errorMessage = err.message
                                            return@Button
                                        }
                                        loadingProvider = AuthProviderKind.PHONE
                                        startPhoneOtpVerification(
                                            context = context,
                                            phoneNumberE164 = normalized,
                                            resendToken = null,
                                            scope = scope,
                                            onCodeSent = { verificationId, token ->
                                                loadingProvider = null
                                                otpInput = ""
                                                resendCooldownSec = 60
                                                infoMessage = if (isBengali)
                                                    "$normalized নম্বরে OTP সেশন প্রস্তুত। SMS বা Console-এর ৬ সংখ্যার Test Code দিন।"
                                                else
                                                    "OTP ready for $normalized. Enter the 6-digit SMS or Test Code."
                                                step = AuthStep.OtpVerify(normalized, verificationId, token)
                                            },
                                            onAutoVerifiedSuccess = { isNew ->
                                                loadingProvider = null
                                                onAuthSuccess(isNew, authMode)
                                            },
                                            onVerificationFailed = { msg ->
                                                loadingProvider = null
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = loadingProvider == null && phoneInput.trim().length >= 9,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldPrimaryDark,
                                        contentColor = Color(0xFF041410)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("send_otp_button")
                                ) {
                                    if (loadingProvider == AuthProviderKind.PHONE) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color(0xFF041410),
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(if (isBengali) "OTP পাঠানো হচ্ছে..." else "Sending OTP...")
                                    } else {
                                        Text(
                                            text = if (isBengali) "OTP কোড পাঠান" else "Send OTP Code",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    is AuthStep.OtpVerify -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF10181F)),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(
                                    text = if (isBengali) "৬ সংখ্যার OTP কোড দিন" else "Enter 6-digit OTP Code",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                Text(
                                    text = if (isBengali)
                                        "SMS পাঠানো হয়েছে: ${currentStep.phoneE164}"
                                    else
                                        "Sent via SMS to ${currentStep.phoneE164}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldPrimaryDark
                                )
                                OtpCodeInput(
                                    otp = otpInput,
                                    onOtpChange = { otpInput = it },
                                    enabled = loadingProvider == null,
                                    isError = !errorMessage.isNullOrBlank(),
                                    accentColor = EmeraldPrimaryDark,
                                    boxContainerColor = Color(0xFF0A1116),
                                    digitColor = Color.White,
                                    contentDesc = if (isBengali) "৬ সংখ্যার OTP কোড বক্স" else "6-digit OTP verification code"
                                )
                                Text(
                                    text = if (isBengali)
                                        "SMS থেকে ৬ সংখ্যার কোড কপি করে পেস্ট করলেও সব বক্সে বসে যাবে।"
                                    else
                                        "You can type digits or paste the full 6-digit SMS code.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.62f)
                                )
                                Button(
                                    onClick = {
                                        errorMessage = null
                                        loadingProvider = AuthProviderKind.PHONE
                                        verifyPhoneOtpCode(
                                            verificationId = currentStep.verificationId,
                                            otpCode = otpInput,
                                            scope = scope,
                                            onAuthSuccess = { isNew ->
                                                loadingProvider = null
                                                onAuthSuccess(isNew, authMode)
                                            },
                                            onAuthError = { msg ->
                                                loadingProvider = null
                                                errorMessage = msg
                                            }
                                        )
                                    },
                                    enabled = loadingProvider == null && otpInput.length == 6,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldPrimaryDark,
                                        contentColor = Color(0xFF041410)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("verify_otp_button")
                                ) {
                                    if (loadingProvider == AuthProviderKind.PHONE) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color(0xFF041410),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Text(
                                            text = if (isBengali) "যাচাই ও লগইন করুন" else "Verify & Continue",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            otpInput = ""
                                            errorMessage = null
                                            step = AuthStep.PhoneInput
                                        },
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(
                                            text = if (isBengali) "নম্বর বদলান" else "Change number",
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            errorMessage = null
                                            loadingProvider = AuthProviderKind.PHONE
                                            startPhoneOtpVerification(
                                                context = context,
                                                phoneNumberE164 = currentStep.phoneE164,
                                                resendToken = currentStep.resendToken,
                                                scope = scope,
                                                onCodeSent = { newId, newToken ->
                                                    loadingProvider = null
                                                    resendCooldownSec = 60
                                                    infoMessage = if (isBengali) "নতুন OTP পাঠানো হয়েছে।" else "New OTP sent."
                                                    step = AuthStep.OtpVerify(currentStep.phoneE164, newId, newToken)
                                                },
                                                onAutoVerifiedSuccess = { isNew ->
                                                    loadingProvider = null
                                                    onAuthSuccess(isNew, authMode)
                                                },
                                                onVerificationFailed = { msg ->
                                                    loadingProvider = null
                                                    errorMessage = msg
                                                }
                                            )
                                        },
                                        enabled = resendCooldownSec == 0 && loadingProvider == null,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("resend_otp_button")
                                    ) {
                                        Text(
                                            text = if (resendCooldownSec > 0) {
                                                if (isBengali) "আবার পাঠান (${resendCooldownSec}s)" else "Resend (${resendCooldownSec}s)"
                                            } else {
                                                if (isBengali) "আবার OTP পাঠান" else "Resend OTP"
                                            },
                                            color = if (resendCooldownSec == 0) EmeraldPrimaryDark else Color.White.copy(alpha = 0.5f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Security / Honesty Footer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF10181F).copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Security,
                        contentDescription = null,
                        tint = GoldSecondaryDark,
                        modifier = Modifier.size(18.dp)
                    )
                    val isFbConfiguredFooter = remember { FacebookAuthHelper.isConfigured() }
                    val (footerPhoneStatus, _) = remember(isFirebaseConfigured, loadingProvider, errorMessage) {
                        AuthDiagnostics.evaluatePhoneAuthStatus(
                            firebaseInitialized = isFirebaseConfigured,
                            projectId = "gen-lang-client-0692126933"
                        )
                    }
                    Text(
                        text = buildAuthFooterStatusText(
                            isBengali = isBengali,
                            isFirebaseConfigured = isFirebaseConfigured,
                            isFacebookConfigured = isFbConfiguredFooter,
                            phoneStatus = footerPhoneStatus
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.testTag("auth_footer_status_text")
                    )
                }
            }

            // Bottom quick link mirroring TikTok
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (authMode == AuthMode.LOGIN) {
                        if (isBengali) "অ্যাকাউন্ট নেই?" else "Don't have an account?"
                    } else {
                        if (isBengali) "ইতিমধ্যেই অ্যাকাউন্ট আছে?" else "Already have an account?"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f)
                )
                TextButton(
                    onClick = {
                        authMode = if (authMode == AuthMode.LOGIN) AuthMode.CREATE_ACCOUNT else AuthMode.LOGIN
                        errorMessage = null
                        infoMessage = null
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        text = if (authMode == AuthMode.LOGIN) {
                            if (isBengali) "নতুন অ্যাকাউন্ট খুলুন" else "Sign up"
                        } else {
                            if (isBengali) "লগইন করুন" else "Log in"
                        },
                        color = ShaplaTertiaryDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthModeTab(
    label: String,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) EmeraldPrimaryDark else Color.Transparent,
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) Color(0xFF041410) else Color.White.copy(alpha = 0.74f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ProviderActionButton(
    title: String,
    badgeText: String,
    badgeColor: Color,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector,
    isLoading: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.55f),
            disabledContentColor = contentColor.copy(alpha = 0.75f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .testTag(tag)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = contentColor,
                strokeWidth = 2.5.dp
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Processing...",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = badgeColor.copy(alpha = 0.22f)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (containerColor == EmeraldPrimaryDark) Color(0xFF041410) else badgeColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun authTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = EmeraldPrimaryDark,
    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
    focusedLabelColor = EmeraldPrimaryDark,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    cursorColor = EmeraldPrimaryDark
)

internal fun buildAuthFooterStatusText(
    isBengali: Boolean,
    isFirebaseConfigured: Boolean,
    isFacebookConfigured: Boolean,
    phoneStatus: PhoneAuthDiagnosticStatus
): String {
    if (!isFirebaseConfigured) {
        return if (isBengali) {
            "Firebase কনফিগারেশন (google-services.json) অনুপস্থিত। লগইন চালু করতে সঠিক JSON যুক্ত করুন।"
        } else {
            "Firebase config (google-services.json) missing. Add valid config to enable sign-in."
        }
    }
    val phonePart = when (phoneStatus) {
        PhoneAuthDiagnosticStatus.DISABLED_IN_CONSOLE -> if (isBengali) {
            "Google সক্রিয়; Phone OTP Console-এ Enable করুন।"
        } else {
            "Google active; enable Phone OTP in Firebase Console."
        }
        PhoneAuthDiagnosticStatus.BILLING_TEST_NUMBER_ONLY -> if (isBengali) {
            "Google ও Phone OTP (Console Test Number সহ) সক্রিয়।"
        } else {
            "Google & Phone OTP active (use Console Test Number on Spark plan)."
        }
        else -> if (isBengali) {
            "Google ও Phone OTP (Test Number সহ) সক্রিয়।"
        } else {
            "Google & Phone OTP (including Test Numbers) active."
        }
    }
    val fbPart = if (isFacebookConfigured) {
        if (isBengali) "Facebook OAuth যুক্ত।" else "Facebook OAuth configured."
    } else {
        if (isBengali) "Facebook-এর জন্য Meta App ID/Client Token বাকি।" else "Facebook needs Meta App ID/Client Token."
    }
    return if (isBengali) {
        "নিরাপদ Firebase Auth • কোনো Demo/ভুয়া লগইন নেই। $phonePart $fbPart"
    } else {
        "Secured by Firebase Auth. No fake/demo login. $phonePart $fbPart"
    }
}
