package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.RewardConfigEntity
import com.example.data.local.WalletTransactionEntity
import com.example.data.model.AdState
import com.example.data.model.BackendSyncMode
import com.example.data.model.AppLanguage
import com.example.data.model.PaymentMethod
import com.example.data.model.SeparatedEarningsSummary
import com.example.data.model.TransactionType
import com.example.data.model.WalletSummary
import com.example.ui.components.BackendNoticeBanner
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBdt
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess

private enum class TxFilter { ALL, EARNED, BONUS, WITHDRAW }

@Composable
fun WalletScreen(
    summary: WalletSummary,
    config: RewardConfigEntity,
    transactions: List<WalletTransactionEntity>,
    adState: AdState,
    isUsingTestAdUnit: Boolean,
    backendSyncMode: BackendSyncMode,
    onOpenWithdraw: () -> Unit,
    onClaimDailyBonus: () -> Unit,
    onWatchRewardedAd: (Activity) -> Unit,
    onReloadAd: () -> Unit,
    modifier: Modifier = Modifier,
    separatedEarnings: SeparatedEarningsSummary = SeparatedEarningsSummary(viewerNonCashPoints = summary.totalCoins),
    isAdUnitPendingSetup: Boolean = false
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var filter by remember { mutableStateOf(TxFilter.ALL) }

    val filteredTx = remember(transactions, filter) {
        when (filter) {
            TxFilter.ALL -> transactions
            TxFilter.EARNED -> transactions.filter {
                it.type == TransactionType.VIDEO_REWARD.key || it.type == TransactionType.AD_REWARD.key
            }
            TxFilter.BONUS -> transactions.filter {
                it.type == TransactionType.DAILY_BONUS.key || it.type == TransactionType.REFERRAL_BONUS.key
            }
            TxFilter.WITHDRAW -> transactions.filter {
                it.type == TransactionType.WITHDRAWAL_REQUEST.key || it.type == TransactionType.WITHDRAWAL_REFUND.key
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.walletTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CurrencyExchange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${summary.coinsPerBdt} = ৳1",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Honest Local Verification Notice Banner
        if (backendSyncMode == BackendSyncMode.LOCAL_PREVIEW_ONLY) {
            item {
                BackendNoticeBanner(text = strings.backendPreviewBanner)
            }
        }

        // Hero Balance Card with Generated Fintech Artwork
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, EmeraldPrimaryDark.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_wallet_hero),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF061E1A).copy(alpha = 0.92f),
                                    Color(0xFF061E1A).copy(alpha = 0.65f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = strings.totalBalanceBdt,
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Text(
                        text = formatBdt(summary.totalBdt),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White,
                        modifier = Modifier.testTag("wallet_bdt_balance")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MonetizationOn,
                            contentDescription = null,
                            tint = GoldSecondaryDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${summary.totalCoins} ${strings.totalCoins}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = GoldSecondaryDark,
                            modifier = Modifier.testTag("wallet_coins_balance")
                        )
                    }

                    // Daily Conversion Summary Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HeroMetricTile(
                            label = strings.todayEarnings,
                            value = "${summary.todayCoins} (${formatBdt(summary.todayBdt)})",
                            modifier = Modifier.weight(1f)
                        )
                        HeroMetricTile(
                            label = strings.pendingPayout,
                            value = formatBdt(summary.pendingBdt),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Withdraw Button + Provider Dots
                    Button(
                        onClick = onOpenWithdraw,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimaryDark,
                            contentColor = Color(0xFF002E23)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("wallet_withdraw_button")
                    ) {
                        Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.withdrawNow,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PaymentMethod.entries.forEach { method ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(method.colorHex))
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = method.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Separated Viewer & Creator Earnings Ledgers (Owner AdMob revenue stays Admin-only)
        item {
            val isBn = strings.language == AppLanguage.BENGALI
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("separated_ledgers_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isBn) "আলাদা আর্নিংস লেজার" else "Separated Earnings Ledgers",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    // Viewer Ledger (Non-Cash In-App Points per AdMob Policy)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(12.dp)
                            .testTag("viewer_ledger_row"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn) "ভিউয়ার লেজার (Non-Cash পয়েন্ট)" else "Viewer Ledger (Non-Cash Points)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${separatedEarnings.viewerNonCashPoints} pts",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = GoldSecondaryDark
                            )
                        }
                        Text(
                            text = if (isBn)
                                "Google AdMob নীতিমালা অনুযায়ী এই রিওয়ার্ড শুধু অ্যাপের ভেতরে ব্যবহারের জন্য (bKash/Nagad/Rocket ক্যাশে রূপান্তরযোগ্য নয়)।"
                            else
                                "In-app non-cash reward points only (not convertible to bKash/Nagad/Rocket cash per AdMob policy).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Creator Ledger (BDT Video Earnings — Pending Setup until live backend settlement)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(12.dp)
                            .testTag("creator_ledger_row"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn) "ক্রিয়েটর লেজার (ভিডিও আয় — BDT)" else "Creator Ledger (Video Earnings — BDT)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatBdt(separatedEarnings.creatorAvailableBdt),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isBn)
                                    "পেন্ডিং সেটেলমেন্ট: ${formatBdt(separatedEarnings.creatorPendingBdt)}"
                                else
                                    "Pending settlement: ${formatBdt(separatedEarnings.creatorPendingBdt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusPill(statusKey = separatedEarnings.creatorMode)
                        }
                    }

                    Text(
                        text = if (isBn)
                            "অ্যাপ মালিকের প্রকৃত AdMob বিজ্ঞাপন আয় শুধুমাত্র যাচাইকৃত Admin ড্যাশবোর্ডে সীমাবদ্ধ।"
                        else
                            "App Owner AdMob revenue is strictly restricted to the verified Admin Console.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Daily Coin-to-BDT Conversion & Payout Progress Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.dailyProgressTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "${(summary.progressToMinWithdrawal * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { summary.progressToMinWithdrawal },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50)),
                        strokeCap = StrokeCap.Round
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${summary.totalCoins} / ${summary.minWithdrawalCoins} ${strings.totalCoins}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${strings.minWithdrawTarget}: ৳${summary.minWithdrawalBdt}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    // Video & Ad Daily Caps
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CapMiniCard(
                            title = strings.navFeed,
                            value = "${summary.todayVideosRewarded}/${summary.dailyVideoCap}",
                            sub = "+${config.videoRewardCoins} coins/vid",
                            modifier = Modifier.weight(1f)
                        )
                        CapMiniCard(
                            title = strings.watchAdBoost,
                            value = "${summary.todayAdsRewarded}/${summary.dailyAdCap}",
                            sub = "+${config.adRewardCoins} pts (non-cash)",
                            modifier = Modifier.weight(1f)
                        )
                        CapMiniCard(
                            title = strings.lifetimeEarned,
                            value = formatBdt(summary.lifetimeBdt),
                            sub = "${summary.lifetimeEarnedCoins} coins",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Daily Login Bonus Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                tint = GoldSecondaryDark
                            )
                            Text(
                                text = strings.dailyBonusTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Text(
                            text = "${summary.streakDays}/7 ${strings.dayStreak}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        (1..7).forEach { day ->
                            val claimed = day <= summary.streakDays
                            val bonus = config.dailyLoginBaseCoins + (day - 1) * 5
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (claimed) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    )
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "D$day",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (claimed) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "+$bonus",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (claimed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onClaimDailyBonus,
                        enabled = summary.canClaimDailyBonus,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("claim_daily_bonus_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = if (summary.canClaimDailyBonus) Icons.Filled.AddCircle else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (summary.canClaimDailyBonus) strings.claimBonus else strings.bonusClaimed)
                    }
                }
            }
        }

        // Rewarded Video Ads Card (Real Google Mobile Ads SDK)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val isBn = strings.language == AppLanguage.BENGALI
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.rewardedAdsTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        IconButton(onClick = onReloadAd) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Reload ad",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isBn)
                                "শুধু Non-Cash ইন-অ্যাপ পয়েন্ট (bKash/Nagad/Rocket ক্যাশ নয়)।"
                            else
                                "Non-Cash in-app points only (never redeemable for cash/MFS).",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admob_non_cash_policy_notice")
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusPill(
                            statusKey = when {
                                isAdUnitPendingSetup -> "PENDING_SETUP"
                                isUsingTestAdUnit -> "TEST_UNIT"
                                else -> "SSV_ACTIVE"
                            }
                        )
                    }
                    if (isAdUnitPendingSetup) {
                        Text(
                            text = if (isBn)
                                "Pending Setup: অনুমোদিত প্রোডাকশন AdMob অ্যাড ইউনিট এখনো সেট করা হয়নি। কোনো ভুয়া বিজ্ঞাপন বা ভুয়া আয় দেখানো হয় না।"
                            else
                                "Pending Setup: Approved production AdMob ad unit is not configured yet. No fake ads or fake revenue are shown.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusDanger
                        )
                    } else if (isUsingTestAdUnit) {
                        Text(
                            text = strings.adTestNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { (context as? Activity)?.let(onWatchRewardedAd) },
                        enabled = config.adsEnabled && !isAdUnitPendingSetup && adState !is AdState.Loading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldSecondaryDark,
                            contentColor = Color(0xFF3A2800)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("wallet_watch_ad_button")
                    ) {
                        if (adState is AdState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = Color(0xFF3A2800)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(strings.adLoading)
                        } else {
                            Icon(Icons.Filled.MonetizationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${strings.watchAdEarn} (+${config.adRewardCoins} pts)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                    if (adState is AdState.Error) {
                        Text(
                            text = adState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusDanger
                        )
                    }
                }
            }
        }

        // Transaction History Header + Filters
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = strings.transactionHistory,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filter == TxFilter.ALL,
                        onClick = { filter = TxFilter.ALL },
                        label = { Text(strings.filterAll) }
                    )
                }
                item {
                    FilterChip(
                        selected = filter == TxFilter.EARNED,
                        onClick = { filter = TxFilter.EARNED },
                        label = { Text(strings.filterEarned) }
                    )
                }
                item {
                    FilterChip(
                        selected = filter == TxFilter.BONUS,
                        onClick = { filter = TxFilter.BONUS },
                        label = { Text(strings.filterBonus) }
                    )
                }
                item {
                    FilterChip(
                        selected = filter == TxFilter.WITHDRAW,
                        onClick = { filter = TxFilter.WITHDRAW },
                        label = { Text(strings.filterWithdraw) }
                    )
                }
            }
        }

        if (filteredTx.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = strings.noTransactions,
                    subtitle = strings.noTransactionsSub
                )
            }
        } else {
            items(filteredTx, key = { it.id }) { tx ->
                TransactionRow(tx = tx)
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun HeroMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CapMiniCard(title: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(10.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}

@Composable
private fun TransactionRow(tx: WalletTransactionEntity) {
    val isPositive = tx.coinsDelta >= 0
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = tx.sourceLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tx.referenceId} • ${formatTimestamp(tx.createdAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                StatusPill(statusKey = tx.status)
            }
            Spacer(Modifier.width(10.dp))
            val isNonCashAd = tx.type == TransactionType.AD_REWARD.key
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (isPositive) "+" else "") + tx.coinsDelta.toString() + if (isNonCashAd) " pts" else "",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (isPositive) StatusSuccess else StatusDanger
                )
                Text(
                    text = if (isNonCashAd) "Non-Cash" else formatBdt(tx.bdtEquivalent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
