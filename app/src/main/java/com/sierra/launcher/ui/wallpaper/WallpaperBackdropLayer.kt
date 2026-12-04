package com.sierra.launcher.ui.wallpaper

import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.gif.AnimatedImageDecoder
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.sierra.launcher.domain.engine.ResolvedMenuSlot
import com.sierra.launcher.domain.wallpaper.ResolvedWallpaper
import com.sierra.launcher.ui.theme.ZunePalettes
import java.io.File
import kotlin.math.abs

@Composable
fun WallpaperBackdropLayer(
    menus: List<ResolvedMenuSlot>,
    pagerState: PagerState,
    onSystemWallpaperRequiredChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (menus.isEmpty()) {
        Box(modifier = modifier.fillMaxSize().background(Color.Black))
        return
    }

    val context = LocalContext.current
    val animatedImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                add(AnimatedImageDecoder.Factory())
            }
            .build()
    }

    val menuCount = menus.size
    val currentPage = pagerState.currentPage
    val rawOffset = pagerState.currentPageOffsetFraction

    val currentIndex = currentPage.mod(menuCount)
    val neighborIndex = when {
        menuCount <= 1 -> currentIndex
        rawOffset > 0.001f -> (currentPage + 1).mod(menuCount)
        rawOffset < -0.001f -> (currentPage - 1).mod(menuCount)
        else -> currentIndex
    }
    val blendFraction = abs(rawOffset).coerceIn(0f, 1f)

    val primaryWallpaper = menus[currentIndex].resolvedWallpaper
    val secondaryWallpaper = menus[neighborIndex].resolvedWallpaper

    val needsSystemWallpaper = primaryWallpaper is ResolvedWallpaper.SystemWallpaper ||
        (blendFraction > 0.01f && secondaryWallpaper is ResolvedWallpaper.SystemWallpaper)

    LaunchedEffect(needsSystemWallpaper) {
        onSystemWallpaperRequiredChange(needsSystemWallpaper)
    }

    // Check if adjacent menus share the exact same still image -> render single Zune parallax canvas!
    val sharedStillImage = primaryWallpaper as? ResolvedWallpaper.StillImage
    val isSharedStillParallax = sharedStillImage != null &&
        secondaryWallpaper is ResolvedWallpaper.StillImage &&
        sharedStillImage.filePath == secondaryWallpaper.filePath &&
        menuCount > 1

    Box(modifier = modifier.fillMaxSize()) {
        if (isSharedStillParallax) {
            val continuousPos = (currentIndex + rawOffset) / menuCount.toFloat()
            SingleWallpaperSurface(
                wallpaper = primaryWallpaper,
                imageLoader = animatedImageLoader,
                isActiveForPlayback = true,
                parallaxFraction = continuousPos,
                modifier = Modifier.fillMaxSize()
            )
        } else if (primaryWallpaper == secondaryWallpaper || blendFraction < 0.005f) {
            SingleWallpaperSurface(
                wallpaper = primaryWallpaper,
                imageLoader = animatedImageLoader,
                isActiveForPlayback = true,
                parallaxFraction = null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SingleWallpaperSurface(
                wallpaper = primaryWallpaper,
                imageLoader = animatedImageLoader,
                isActiveForPlayback = true,
                parallaxFraction = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - blendFraction }
            )
            SingleWallpaperSurface(
                wallpaper = secondaryWallpaper,
                imageLoader = animatedImageLoader,
                isActiveForPlayback = blendFraction > 0.05f,
                parallaxFraction = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = blendFraction }
            )
        }
    }
}

@Composable
private fun SingleWallpaperSurface(
    wallpaper: ResolvedWallpaper,
    imageLoader: ImageLoader,
    isActiveForPlayback: Boolean,
    parallaxFraction: Float?,
    modifier: Modifier = Modifier
) {
    when (wallpaper) {
        ResolvedWallpaper.PureOledBlack -> {
            Box(modifier = modifier.background(Color.Black))
        }

        is ResolvedWallpaper.ThemeObsidian -> {
            val palette = ZunePalettes.forPreset(wallpaper.themePreset)
            Box(modifier = modifier.background(palette.background)) {
                if (!palette.isMinimalOled) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    palette.primaryAccent.copy(alpha = 0.14f),
                                    palette.secondaryAccent.copy(alpha = 0.06f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.12f, size.height * 0.92f),
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                }
            }
        }

        is ResolvedWallpaper.SolidColor -> {
            Box(modifier = modifier.background(Color(wallpaper.colorArgb)))
        }

        is ResolvedWallpaper.SystemWallpaper -> {
            Box(
                modifier = modifier.background(
                    Color(0xFF07070A).copy(alpha = wallpaper.scrimAlpha)
                )
            )
        }

        is ResolvedWallpaper.StillImage -> {
            val context = LocalContext.current
            Box(modifier = modifier.background(Color.Black)) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(wallpaper.filePath))
                        .crossfade(false)
                        .build(),
                    imageLoader = imageLoader,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (parallaxFraction != null) {
                                Modifier.graphicsLayer {
                                    scaleX = 1.16f
                                    scaleY = 1.16f
                                    translationX = (0.5f - parallaxFraction) * size.width * 0.12f
                                }
                            } else {
                                Modifier
                            }
                        )
                        .then(
                            if (wallpaper.blurRadiusDp > 0.5f) {
                                Modifier.blur(wallpaper.blurRadiusDp.dp)
                            } else {
                                Modifier
                            }
                        )
                )
                if (wallpaper.scrimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF07070A).copy(alpha = wallpaper.scrimAlpha))
                    )
                }
            }
        }

        is ResolvedWallpaper.AnimatedImage -> {
            val context = LocalContext.current
            Box(modifier = modifier.background(Color.Black)) {
                if (isActiveForPlayback) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(wallpaper.filePath))
                            .crossfade(false)
                            .build(),
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (wallpaper.blurRadiusDp > 0.5f) {
                                    Modifier.blur(wallpaper.blurRadiusDp.dp)
                                } else {
                                    Modifier
                                }
                            )
                    )
                }
                if (wallpaper.scrimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF07070A).copy(alpha = wallpaper.scrimAlpha))
                    )
                }
            }
        }

        is ResolvedWallpaper.VideoLoop -> {
            Box(modifier = modifier.background(Color.Black)) {
                LoopingVideoWallpaperSurface(
                    filePath = wallpaper.filePath,
                    shouldPlay = isActiveForPlayback,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (wallpaper.blurRadiusDp > 0.5f) {
                                Modifier.blur(wallpaper.blurRadiusDp.dp)
                            } else {
                                Modifier
                            }
                        )
                )
                if (wallpaper.scrimAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF07070A).copy(alpha = wallpaper.scrimAlpha))
                    )
                }
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun LoopingVideoWallpaperSurface(
    filePath: String,
    shouldPlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        }
    }

    LaunchedEffect(filePath) {
        val file = File(filePath)
        if (file.exists()) {
            exoPlayer.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            exoPlayer.prepare()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(shouldPlay, isLifecycleResumed) {
        if (shouldPlay && isLifecycleResumed) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                isOpaque = false
                exoPlayer.setVideoTextureView(this)
            }
        },
        update = { view ->
            exoPlayer.setVideoTextureView(view)
        },
        modifier = modifier
    )
}
