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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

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
        val exoPlayer = remember(videoUri) {
            ExoPlayer.Builder(context).build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(Uri.parse(videoUri)))
                prepare()
            }
        }
        LaunchedEffect(isActivePage, isPlaying) {
            exoPlayer.playWhenReady = isActivePage && isPlaying
        }
        DisposableEffect(exoPlayer) {
            onDispose { exoPlayer.release() }
        }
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
            modifier = modifier.fillMaxSize()
        )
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
