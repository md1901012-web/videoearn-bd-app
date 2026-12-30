package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.PaymentMethod
import com.example.data.model.TransactionStatus
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatBdt(amount: Double): String = "৳" + String.format(Locale.US, "%.2f", amount)

fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

fun formatTimestamp(millis: Long): String {
    val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
    return sdf.format(Date(millis))
}

fun posterDrawableForKey(key: String): Int = when (key) {
    "dhaka_sunset" -> R.drawable.img_video_dhaka_sunset
    "street_food" -> R.drawable.img_video_street_food
    "sundarbans" -> R.drawable.img_video_sundarbans
    else -> R.drawable.img_video_dhaka_sunset
}

@Composable
fun CoinPill(
    coins: Long,
    modifier: Modifier = Modifier,
    darkOverlay: Boolean = false
) {
    val bg = if (darkOverlay) Color.Black.copy(alpha = 0.56f) else MaterialTheme.colorScheme.secondaryContainer
    val border = if (darkOverlay) GoldSecondaryDark.copy(alpha = 0.55f) else Color.Transparent
    val fg = if (darkOverlay) Color.White else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = modifier.border(1.dp, border, RoundedCornerShape(50)),
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MonetizationOn,
                contentDescription = null,
                tint = GoldSecondaryDark,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = coins.toString(),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = fg
            )
        }
    }
}

@Composable
fun StatusPill(statusKey: String, modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val (label, color) = when (statusKey) {
        TransactionStatus.RECORDED_LOCAL.key -> strings.statusLocal to StatusInfo
        TransactionStatus.PENDING_VERIFICATION.key -> strings.statusPending to StatusWarning
        com.example.data.model.WithdrawalStatus.PENDING_SETUP.key -> (
            if (strings.language == com.example.data.model.AppLanguage.BENGALI) "সেটআপ অপেক্ষমাণ"
            else "Pending Setup"
        ) to StatusWarning
        "TEST_UNIT" -> (
            if (strings.language == com.example.data.model.AppLanguage.BENGALI) "টেস্ট অ্যাড"
            else "Test Ad"
        ) to StatusInfo
        "SSV_ACTIVE" -> (
            if (strings.language == com.example.data.model.AppLanguage.BENGALI) "SSV সক্রিয়"
            else "SSV Active"
        ) to StatusSuccess
        TransactionStatus.APPROVED.key -> strings.statusApproved to StatusSuccess
        TransactionStatus.REJECTED.key -> strings.statusRejected to StatusDanger
        TransactionStatus.BLOCKED_FRAUD.key -> strings.statusBlocked to StatusDanger
        else -> statusKey to StatusInfo
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.16f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ProviderBadge(method: PaymentMethod, modifier: Modifier = Modifier) {
    val brandColor = Color(method.colorHex)
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(brandColor.copy(alpha = 0.16f))
            .border(1.5.dp, brandColor.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = method.displayName.take(1).uppercase(),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = brandColor
        )
    }
}

@Composable
fun BackendNoticeBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun VideoPosterThumbnail(
    posterKey: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = posterDrawableForKey(posterKey)),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
