package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.AuthProviderKind
import com.example.data.cloud.AuthValidation
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.StatusDanger

@Composable
fun ProfileSetupScreen(
    uid: String,
    provider: AuthProviderKind,
    contactLabel: String,
    initialName: String,
    initialUsername: String,
    initialPhotoUrl: String,
    isCloudinaryConfigured: Boolean,
    isSaving: Boolean,
    saveError: String? = null,
    onClearSaveError: () -> Unit = {},
    onSaveProfile: (name: String, username: String, bio: String, pickedAvatarUri: Uri?) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var displayName by remember(uid) { mutableStateOf(initialName) }
    var username by remember(uid) { mutableStateOf(initialUsername.removePrefix("@")) }
    var nameEdited by remember(uid) { mutableStateOf(false) }
    var usernameEdited by remember(uid) { mutableStateOf(false) }
    var bio by remember(uid) { mutableStateOf("") }
    var pickedAvatarUri by remember(uid) { mutableStateOf<Uri?>(null) }
    var validationError by remember(uid) { mutableStateOf<String?>(null) }

    LaunchedEffect(initialName) {
        if (!nameEdited && initialName.isNotBlank()) {
            displayName = initialName
        }
    }
    LaunchedEffect(initialUsername) {
        if (!usernameEdited && initialUsername.isNotBlank()) {
            username = initialUsername.removePrefix("@")
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedAvatarUri = uri
            validationError = null
            onClearSaveError()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF061613), Color(0xFF080C10), Color(0xFF0B1014))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .widthIn(max = 460.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.videoearn_official_logo),
                contentDescription = "VideoEarn BD Official Logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("profile_setup_official_logo")
            )
            Text(
                text = "প্রোফাইল সেটআপ / Setup Profile",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Text(
                text = "আপনার ছবি, নাম ও ইউজারনেম সেট করে VideoEarn BD শুরু করুন।",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )

            // Profile Photo Picker
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .clickable {
                        try {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        } catch (_: Throwable) {
                            validationError = "ফোনের গ্যালারি খোলা যায়নি। আবার চেষ্টা করুন।"
                        }
                    }
                    .testTag("setup_pick_avatar_button"),
                contentAlignment = Alignment.Center
            ) {
                val previewModel = pickedAvatarUri ?: initialPhotoUrl.takeIf { it.isNotBlank() }
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "Profile photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .border(2.5.dp, EmeraldPrimaryDark, CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFF152229))
                            .border(2.dp, EmeraldPrimaryDark.copy(alpha = 0.7f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = "Default avatar",
                            tint = EmeraldPrimaryDark,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.BottomEnd)
                        .clip(CircleShape)
                        .background(EmeraldPrimaryDark)
                        .border(2.dp, Color(0xFF080C10), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Pick photo",
                        tint = Color(0xFF041410),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = if (isCloudinaryConfigured)
                    "ছবি নির্বাচন করুন (ক্লাউডে সিঙ্ক হবে)"
                else
                    "ছবি নির্বাচন করুন (আপাতত এই ফোনে সংরক্ষিত হবে)",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldPrimaryDark.copy(alpha = 0.9f)
            )

            // Account identity pill
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF10181F),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${provider.labelBn} • ${contactLabel.ifBlank { "Verified Account" }}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White
                    )
                    Text(
                        text = "User ID: $uid",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1
                    )
                }
            }

            val activeError = validationError ?: saveError
            if (activeError != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StatusDanger.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = StatusDanger)
                        Text(
                            text = activeError,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                }
            }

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
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            if (it.length <= 36) {
                                nameEdited = true
                                displayName = it
                                validationError = null
                                onClearSaveError()
                            }
                        },
                        label = { Text("আপনার নাম / Display Name") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = EmeraldPrimaryDark) },
                        colors = setupTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_name_input")
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { input ->
                            usernameEdited = true
                            username = input.removePrefix("@").lowercase().filter {
                                it.isLetterOrDigit() || it == '.' || it == '_'
                            }.take(24)
                            validationError = null
                            onClearSaveError()
                        },
                        label = { Text("ইউজারনেম / Username") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null, tint = EmeraldPrimaryDark) },
                        supportingText = {
                            Text(
                                text = "ছোট হাতের ইংরেজি অক্ষর, সংখ্যা, . বা _ (৩-২৪ অক্ষর)",
                                color = Color.White.copy(alpha = 0.55f)
                            )
                        },
                        colors = setupTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_username_input")
                    )

                    OutlinedTextField(
                        value = bio,
                        onValueChange = {
                            if (it.length <= 160) {
                                bio = it
                                validationError = null
                                onClearSaveError()
                            }
                        },
                        label = { Text("সংক্ষিপ্ত পরিচিতি / Bio (ঐচ্ছিক)") },
                        minLines = 2,
                        colors = setupTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_bio_input")
                    )
                }
            }

            Button(
                onClick = {
                    validationError = null
                    onClearSaveError()
                    if (!AuthValidation.isValidDisplayName(displayName)) {
                        validationError = "নাম কমপক্ষে ২ অক্ষরের হতে হবে / Name must be 2–36 characters."
                        return@Button
                    }
                    val normalizedHandle = AuthValidation.normalizeUsername(username).getOrElse { err ->
                        validationError = err.message
                        return@Button
                    }
                    onSaveProfile(displayName.trim(), normalizedHandle, bio.trim(), pickedAvatarUri)
                },
                enabled = !isSaving,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldPrimaryDark,
                    contentColor = Color(0xFF041410)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("setup_save_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color(0xFF041410),
                        strokeWidth = 2.5.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("সংরক্ষণ হচ্ছে...")
                } else {
                    Text(
                        text = "Save & Start Watching",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            TextButton(
                onClick = onSkip,
                enabled = !isSaving,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("setup_skip_button")
            ) {
                Text(
                    text = "পরে সেট করব / Skip for now",
                    color = Color.White.copy(alpha = 0.68f)
                )
            }
        }
    }
}

@Composable
private fun setupTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = EmeraldPrimaryDark,
    unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
    focusedLabelColor = EmeraldPrimaryDark,
    unfocusedLabelColor = Color.White.copy(alpha = 0.65f),
    cursorColor = EmeraldPrimaryDark
)
