package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.ui.theme.EmeraldPrimaryDark

/**
 * Plays real local or streaming videos via Media3 ExoPlayer when videoUri is present and mediaType is VIDEO.
 * Renders real local or streaming photos sharply via Coil AsyncImage when mediaType is IMAGE.
 * For bundled preview reels without a remote URL, displays the generated high-res vertical poster.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerSurface(
    videoUri: String?,
    posterKey: String,
    isActivePage: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    mediaType: String = "VIDEO"
) {
    if (!videoUri.isNullOrBlank() && mediaType == "IMAGE") {
        AsyncImage(
            model = Uri.parse(videoUri),
            contentDescription = posterKey.ifBlank { "Uploaded photo" },
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize()
        )
    } else if (!videoUri.isNullOrBlank()) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var isAppForeground by remember { mutableStateOf(true) }
        var playbackError by remember(videoUri) { mutableStateOf<String?>(null) }

        val exoPlayer = remember(videoUri) {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
                prepare()
            }
        }
        LaunchedEffect(isActivePage, isPlaying, isAppForeground) {
            exoPlayer.playWhenReady = isActivePage && isPlaying && isAppForeground
        }
        DisposableEffect(lifecycleOwner, exoPlayer) {
            val lifecycleObserver = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                        isAppForeground = false
                        exoPlayer.playWhenReady = false
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        isAppForeground = true
                    }
                    else -> Unit
                }
            }
            val playerListener = object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playbackError = error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "ভিডিও লোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        playbackError = null
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
            exoPlayer.addListener(playerListener)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                exoPlayer.removeListener(playerListener)
                exoPlayer.release()
            }
        }
        Box(modifier = modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player != exoPlayer) view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize()
            )
            if (playbackError != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 32.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = "Playback error",
                            tint = Color(0xFFFF6B6B),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = playbackError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                playbackError = null
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = isActivePage && isPlaying && isAppForeground
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimaryDark,
                                contentColor = Color(0xFF041410)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("video_retry_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("আবার চেষ্টা / Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    } else {
        // Subtle animated Ken Burns motion on the preview poster so feed feels alive
        val infinite = rememberInfiniteTransition(label = "reelMotion")
        val animScale by infinite.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.09f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scale"
        )
        val effectiveScale = if (isActivePage && isPlaying) animScale else 1.0f
        Box(modifier = modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = posterDrawableForKey(posterKey)),
                contentDescription = posterKey,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                    }
            )
        }
    }
}
