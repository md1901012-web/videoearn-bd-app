package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldPrimaryDark

/**
 * 6 separate OTP digit input boxes backed by a single BasicTextField so SMS autofill,
 * copy-paste of a full 6-digit code, backspace, and TalkBack all work seamlessly.
 */
@Composable
fun OtpCodeInput(
    otp: String,
    onOtpChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    digitCount: Int = 6,
    enabled: Boolean = true,
    isError: Boolean = false,
    accentColor: Color = EmeraldPrimaryDark,
    boxContainerColor: Color = Color(0xFF0A1116),
    digitColor: Color = Color.White,
    contentDesc: String = "6-digit OTP verification code"
) {
    var isFocused by remember { mutableStateOf(false) }

    BasicTextField(
        value = otp,
        onValueChange = { raw ->
            val sanitized = raw.filter { it.isDigit() }.take(digitCount)
            onOtpChange(sanitized)
        },
        enabled = enabled,
        singleLine = true,
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
            .semantics { contentDescription = contentDesc }
            .testTag("otp_code_input"),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(digitCount) { index ->
                    val char = otp.getOrNull(index)?.toString().orEmpty()
                    val isCurrentSlot = isFocused && (
                        (otp.length == index) || (otp.length == digitCount && index == digitCount - 1)
                    )
                    val borderColor = when {
                        isError -> Color(0xFFEF5350)
                        isCurrentSlot -> accentColor
                        char.isNotEmpty() -> accentColor.copy(alpha = 0.65f)
                        else -> Color.White.copy(alpha = 0.24f)
                    }
                    val borderWidth = if (isCurrentSlot || isError) 2.dp else 1.2.dp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(boxContainerColor)
                            .border(
                                width = borderWidth,
                                color = borderColor,
                                shape = RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (char.isNotEmpty()) {
                            Text(
                                text = char,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = digitColor,
                                textAlign = TextAlign.Center
                            )
                        } else if (isCurrentSlot) {
                            Text(
                                text = "|",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Light
                                ),
                                color = accentColor,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    )
}
