package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CreatorEntity
import com.example.data.local.RewardConfigEntity
import com.example.data.local.VideoCommentEntity
import com.example.data.local.VideoPostEntity
import com.example.ui.components.CoinPill
import com.example.ui.components.EmptyStateView
import com.example.ui.components.VideoPlayerSurface
import com.example.ui.components.formatCompactCount
import com.example.ui.components.formatTimestamp
import com.example.ui.i18n.LocalAppStrings
import com.example.ui.theme.EmeraldPrimaryDark
import com.example.ui.theme.GoldSecondaryDark
import com.example.ui.theme.ShaplaTertiaryDark
import com.example.ui.theme.VideoScrimDark
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    videos: List<VideoPostEntity>,
    creators: List<CreatorEntity>,
    rewardedIdsToday: Set<Long>,
    totalCoins: Long,
    rewardConfig: RewardConfigEntity,
    activeComments: List<VideoCommentEntity>,
    activeCommentVideoId: Long?,
    onToggleLike: (Long) -> Unit,
    onToggleFollow: (String) -> Unit,
    onOpenComments: (Long) -> Unit,
    onCloseComments: () -> Unit,
    onPostComment: (Long, String) -> Unit,
    onShareVideo: (Long) -> Unit,
    onRegisterView: (Long) -> Unit,
    onClaimVideoReward: (Long, Int) -> Unit,
    onWatchAdClicked: (Activity) -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenWallet: () -> Unit,
    currentUserId: String? = null,
    followedCloudIds: Set<String> = emptySet(),
    cloudSyncError: String? = null,
    onRetryCloudSync: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showFollowingOnly by remember { mutableStateOf(false) }

    val followedIds = remember(creators, followedCloudIds) {
        creators.filter { it.isFollowed }.map { it.id }.toSet() + followedCloudIds
    }
    val displayVideos = remember(videos, showFollowingOnly, followedIds) {
        if (showFollowingOnly) videos.filter { it.creatorId in followedIds } else videos
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VideoScrimDark)
    ) {
        if (displayVideos.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.Filled.VideoLibrary,
                    title = strings.emptyFeedTitle,
                    subtitle = strings.emptyFeedSubtitle
                )
            }
        } else {
            val pagerState = rememberPagerState(pageCount = { displayVideos.size })
            VerticalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("video_vertical_pager")
            ) { page ->
                val video = displayVideos[page]
                val isCurrentPage = pagerState.currentPage == page
                val isFollowed = video.creatorId in followedIds
                val alreadyRewarded = video.id in rewardedIdsToday

                FeedVideoPage(
                    video = video,
                    isActivePage = isCurrentPage,
                    isFollowed = isFollowed,
                    isOwnVideo = currentUserId != null && video.creatorId == currentUserId,
                    alreadyRewarded = alreadyRewarded,
                    requiredWatchSec = rewardConfig.videoWatchSeconds,
                    onToggleLike = { onToggleLike(video.id) },
                    onToggleFollow = { onToggleFollow(video.creatorId) },
                    onOpenComments = { onOpenComments(video.id) },
                    onShare = {
                        onShareVideo(video.id)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "${video.title.ifBlank { video.caption.ifBlank { "Short Video" } }} — ${video.creatorHandle}\nWatch on VideoEarn BD!"
                            )
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share video"))
                    },
                    onRegisterView = { onRegisterView(video.id) },
                    onClaimReward = { watchedSec -> onClaimVideoReward(video.id, watchedSec) },
                    onWatchAdBoost = {
                        (context as? Activity)?.let(onWatchAdClicked)
                    }
                )
            }
        }

        // Top Floating Header Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // For You / Following Toggle
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FeedTabText(
                        text = strings.forYou,
                        selected = !showFollowingOnly,
                        onClick = { showFollowingOnly = false }
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                    FeedTabText(
                        text = strings.following,
                        selected = showFollowingOnly,
                        onClick = { showFollowingOnly = true }
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CoinPill(
                        coins = totalCoins,
                        darkOverlay = true,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable { onOpenWallet() }
                            .testTag("feed_coin_pill")
                    )
                    IconButton(
                        onClick = onToggleLanguage,
                        modifier = Modifier.testTag("feed_language_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = "Switch Language",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (!cloudSyncError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF2B1215).copy(alpha = 0.92f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feed_cloud_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = cloudSyncError,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFB4AB),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        androidx.compose.material3.TextButton(
                            onClick = onRetryCloudSync,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("feed_cloud_retry_button")
                        ) {
                            Text(
                                text = "Retry",
                                color = EmeraldPrimaryDark,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (activeCommentVideoId != null) {
        CommentsBottomSheet(
            comments = activeComments,
            onDismiss = onCloseComments,
            onPost = { text -> onPostComment(activeCommentVideoId, text) }
        )
    }
}

@Composable
private fun FeedTabText(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = if (selected) 16.sp else 14.sp
            ),
            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f)
        )
        Spacer(Modifier.height(3.dp))
        if (selected) {
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(EmeraldPrimaryDark)
            )
        }
    }
}

@Composable
private fun FeedVideoPage(
    video: VideoPostEntity,
    isActivePage: Boolean,
    isFollowed: Boolean,
    isOwnVideo: Boolean,
    alreadyRewarded: Boolean,
    requiredWatchSec: Int,
    onToggleLike: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenComments: () -> Unit,
    onShare: () -> Unit,
    onRegisterView: () -> Unit,
    onClaimReward: (Int) -> Unit,
    onWatchAdBoost: () -> Unit
) {
    val strings = LocalAppStrings.current
    var isPlaying by remember(video.id) { mutableStateOf(true) }
    var watchedSeconds by remember(video.id) { mutableIntStateOf(0) }
    var hasRegisteredView by remember(video.id) { mutableStateOf(false) }
    var claimedThisSession by remember(video.id, alreadyRewarded) { mutableStateOf(alreadyRewarded) }

    LaunchedEffect(video.id, isActivePage) {
        if (isActivePage) {
            isPlaying = true
            if (!hasRegisteredView) {
                hasRegisteredView = true
                onRegisterView()
            }
        }
    }

    LaunchedEffect(video.id, requiredWatchSec, isActivePage, isPlaying, claimedThisSession, video.isEligibleForReward) {
        if (!isActivePage || !isPlaying || claimedThisSession || !video.isEligibleForReward) return@LaunchedEffect
        while (watchedSeconds < requiredWatchSec) {
            delay(1000L)
            watchedSeconds += 1
        }
        claimedThisSession = true
        onClaimReward(watchedSeconds)
    }

    val progress by animateFloatAsState(
        targetValue = if (claimedThisSession) 1f else (watchedSeconds.toFloat() / requiredWatchSec.coerceAtLeast(1)),
        label = "watchProgress"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { isPlaying = !isPlaying }
    ) {
        VideoPlayerSurface(
            videoUri = video.videoUri,
            posterKey = video.posterKey,
            isActivePage = isActivePage,
            isPlaying = isPlaying,
            mediaType = video.mediaType,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle Top & Bottom Cinematic Gradient Scrims
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                    )
                )
        )

        // Center Pause Indicator
        AnimatedVisibility(
            visible = !isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = strings.pausedTapToResume,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = strings.pausedTapToResume,
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Right-side Creator Action Rail
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Circular Watch-to-Earn Progress Ring
            if (video.isEligibleForReward) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .border(1.dp, GoldSecondaryDark.copy(alpha = 0.35f), CircleShape)
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(50.dp),
                        color = if (claimedThisSession) EmeraldPrimaryDark else GoldSecondaryDark,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeWidth = 3.5.dp,
                        strokeCap = StrokeCap.Round
                    )
                    if (claimedThisSession) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = strings.earnedTodayTag,
                            tint = EmeraldPrimaryDark,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "+${video.rewardCoins}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = GoldSecondaryDark
                            )
                            Text(
                                text = "${(requiredWatchSec - watchedSeconds).coerceAtLeast(0)}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // Creator Avatar + Follow Button
            Box(contentAlignment = Alignment.BottomCenter) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(EmeraldPrimaryDark.copy(alpha = 0.85f))
                        .border(2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = video.creatorName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFF002D22)
                    )
                }
                if (!isFollowed && !isOwnVideo) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(ShaplaTertiaryDark)
                            .clickable(onClick = onToggleFollow)
                            .testTag("follow_creator_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = strings.follow,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            ActionRailButton(
                icon = if (video.isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                tint = if (video.isLiked) ShaplaTertiaryDark else Color.White,
                label = formatCompactCount(video.likesCount),
                contentDescription = "Like video",
                onClick = onToggleLike,
                tag = "like_video_button"
            )
            ActionRailButton(
                icon = Icons.AutoMirrored.Filled.Comment,
                tint = Color.White,
                label = formatCompactCount(video.commentsCount),
                contentDescription = strings.comments,
                onClick = onOpenComments,
                tag = "comment_video_button"
            )
            ActionRailButton(
                icon = Icons.Filled.Share,
                tint = Color.White,
                label = formatCompactCount(video.sharesCount),
                contentDescription = "Share video",
                onClick = onShare,
                tag = "share_video_button"
            )
            ActionRailButton(
                icon = Icons.Filled.MonetizationOn,
                tint = GoldSecondaryDark,
                label = strings.watchAdBoost,
                contentDescription = strings.watchAdEarn,
                onClick = onWatchAdBoost,
                tag = "feed_watch_ad_button"
            )
        }

        // Bottom-left Video Details
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.76f)
                .padding(start = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = video.creatorHandle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                if (!isOwnVideo) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isFollowed) EmeraldPrimaryDark.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.18f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clickable(onClick = onToggleFollow)
                    ) {
                        Text(
                            text = if (isFollowed) strings.followingBtn else strings.follow,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isFollowed) EmeraldPrimaryDark else Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            if (video.title.isNotBlank()) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (video.caption.isNotBlank()) {
                Text(
                    text = video.caption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (video.hashtags.isNotBlank()) {
                Text(
                    text = video.hashtags,
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldPrimaryDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (video.videoUri.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayCircleOutline,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = strings.localCatalogNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionRailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.testTag(tag)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(30.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentsBottomSheet(
    comments: List<VideoCommentEntity>,
    onDismiss: () -> Unit,
    onPost: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var input by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "${strings.comments} (${comments.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(12.dp))
            if (comments.isEmpty()) {
                Text(
                    text = strings.noCommentsYet,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(comments, key = { it.id }) { comment ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = comment.authorName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = formatTimestamp(comment.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = comment.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(strings.addCommentHint) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input")
                )
                Button(
                    onClick = {
                        if (input.isNotBlank()) {
                            onPost(input)
                            input = ""
                        }
                    },
                    enabled = input.isNotBlank(),
                    modifier = Modifier.testTag("comment_post_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = strings.post,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
