package com.billyrealbad.openalook.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.billyrealbad.openalook.ui.theme.AppAnimation
import com.billyrealbad.openalook.video.VideoPlayerManager
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 播放模式 */
private enum class PlayerMode { MINIMIZED, WIDE, FULLSCREEN }

/**
 * 浮窗视频播放器
 * 支持三种模式：最小化、全宽、全屏
 */
@Composable
fun FloatingVideoPlayer(
    videoPlayerManager: VideoPlayerManager,
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onEnterPip: () -> Unit,
    onCast: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (!isVisible) return

    val density = LocalDensity.current
    val view = LocalView.current
    val playerState by videoPlayerManager.playerState.collectAsState()
    val player = videoPlayerManager.getPlayer()

    // 屏幕尺寸
    val screenWidthPx = view.width.toFloat()
    val screenHeightPx = view.height.toFloat()

    // 状态
    var mode by remember { mutableStateOf(PlayerMode.WIDE) }
    var showControls by remember { mutableStateOf(true) }
    var currentSpeed by remember { mutableFloatStateOf(1.0f) }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }

    // 更新播放进度
    LaunchedEffect(player, playerState.isPlaying) {
        while (true) {
            player?.let {
                currentPosition = it.currentPosition
                duration = it.duration.coerceAtLeast(0L)
            }
            delay(500)
        }
    }

    // 自动隐藏控制栏
    LaunchedEffect(showControls, playerState.isPlaying) {
        if (showControls && playerState.isPlaying) {
            delay(4000)
            showControls = false
        }
    }

    // 返回键处理
    BackHandler(enabled = mode == PlayerMode.FULLSCREEN) { mode = PlayerMode.WIDE }

    // 倍速变更处理
    val onSpeedChange: (Float) -> Unit = { speed ->
        currentSpeed = speed
        player?.setPlaybackSpeed(speed)
    }

    // 根据模式渲染不同播放器
    when (mode) {
        PlayerMode.FULLSCREEN -> {
            FullscreenPlayer(
                player = player,
                playerState = playerState,
                videoPlayerManager = videoPlayerManager,
                currentPosition = currentPosition,
                duration = duration,
                currentSpeed = currentSpeed,
                showControls = showControls,
                onToggleControls = { showControls = !showControls },
                onSpeedChange = onSpeedChange,
                onExitFullscreen = { mode = PlayerMode.WIDE },
                onSeek = { player?.seekTo(it) },
                onPip = onEnterPip,
                onCast = onCast,
                onDismiss = onDismiss,
                modifier = modifier
            )
        }

        PlayerMode.WIDE -> {
            WidePlayer(
                player = player,
                playerState = playerState,
                videoPlayerManager = videoPlayerManager,
                currentSpeed = currentSpeed,
                showControls = showControls,
                onToggleControls = { showControls = !showControls },
                onSpeedChange = onSpeedChange,
                onFullscreen = { mode = PlayerMode.FULLSCREEN },
                onMinimize = { mode = PlayerMode.MINIMIZED },
                onDismiss = onDismiss,
                modifier = modifier
            )
        }

        PlayerMode.MINIMIZED -> {
            MiniPlayer(
                player = player,
                playerState = playerState,
                videoPlayerManager = videoPlayerManager,
                screenWidthPx = screenWidthPx,
                screenHeightPx = screenHeightPx,
                showControls = showControls,
                onToggleControls = { showControls = !showControls },
                onExpand = { mode = PlayerMode.WIDE },
                onDismiss = onDismiss,
                modifier = modifier
            )
        }
    }
}

// ==================== 最小化播放器 ====================

private val MiniPlayerWidth = 180.dp
private val MiniPlayerPadding = 12.dp

@OptIn(UnstableApi::class)
@Composable
private fun MiniPlayer(
    player: Player?,
    playerState: VideoPlayerManager.PlayerState,
    videoPlayerManager: VideoPlayerManager,
    screenWidthPx: Float,
    screenHeightPx: Float,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 64.dp
    
    // 容器尺寸
    val containerWidth = MiniPlayerWidth + MiniPlayerPadding * 2
    val containerWidthPx = with(density) { containerWidth.toPx() }
    val containerHeightPx = with(density) { (MiniPlayerWidth * 9f / 16f + MiniPlayerPadding * 2).toPx() }
    val bottomInsetPx = with(density) { bottomInset.toPx() }
    
    // 内部管理位置状态
    var offsetX by remember { mutableFloatStateOf(screenWidthPx - containerWidthPx) }
    var offsetY by remember { mutableFloatStateOf(screenHeightPx - containerHeightPx - bottomInsetPx) }

    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .width(containerWidth)
            .zIndex(50f)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val maxX = screenWidthPx - containerWidthPx
                    val maxY = screenHeightPx - containerHeightPx
                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxY)
                }
            }
    ) {
        Surface(
            modifier = Modifier
                .padding(MiniPlayerPadding)
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(10.dp),
            color = Color.Black,
            shadowElevation = 8.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onToggleControls() },
                            onDoubleTap = { onExpand() }
                        )
                    }
            ) {
                VideoContent(player)

                if (playerState.isLoading && !playerState.hasError) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp).align(Alignment.Center),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                }

                if (playerState.hasError) {
                    ErrorOverlay(playerState.errorMessage) { videoPlayerManager.retry() }
                }

                if (!playerState.hasError) {
                    AnimatedVisibility(
                        visible = showControls,
                        enter = AppAnimation.fadeIn,
                        exit = AppAnimation.fadeOut,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.4f))
                        ) {
                            // 播放/暂停
                            IconButton(
                                onClick = { videoPlayerManager.togglePlayPause() },
                                modifier = Modifier.align(Alignment.Center).size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            // 关闭
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.align(Alignment.TopEnd).size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Close, "关闭", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 全宽播放器 ====================

// 统一倍速选项
private val speedOptions = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

@OptIn(UnstableApi::class)
@Composable
private fun WidePlayer(
    player: Player?,
    playerState: VideoPlayerManager.PlayerState,
    videoPlayerManager: VideoPlayerManager,
    currentSpeed: Float,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onFullscreen: () -> Unit,
    onMinimize: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 增加/减少倍速
    val increaseSpeed = {
        val currentIndex = speedOptions.indexOf(currentSpeed)
        if (currentIndex < speedOptions.lastIndex) {
            onSpeedChange(speedOptions[currentIndex + 1])
        }
    }
    val decreaseSpeed = {
        val currentIndex = speedOptions.indexOf(currentSpeed)
        if (currentIndex > 0) {
            onSpeedChange(speedOptions[currentIndex - 1])
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .zIndex(50f),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(12.dp),
            color = Color.Black,
            shadowElevation = 8.dp
        ) {
            var dragOffsetY by remember { mutableFloatStateOf(0f) }
            
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onToggleControls() },
                            onDoubleTap = { onFullscreen() }
                        )
                    }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                // 下滑超过 50px 触发最小化
                                if (dragOffsetY > 50f) {
                                    onMinimize()
                                }
                                dragOffsetY = 0f
                            },
                            onDragCancel = { dragOffsetY = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                dragOffsetY += dragAmount
                            }
                        )
                    }
            ) {
                VideoContent(player)

                if (playerState.isLoading && !playerState.hasError) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp).align(Alignment.Center),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                }

                if (playerState.hasError) {
                    ErrorOverlay(playerState.errorMessage) { videoPlayerManager.retry() }
                }

                if (!playerState.hasError) {
                    AnimatedVisibility(
                        visible = showControls,
                        enter = AppAnimation.fadeIn,
                        exit = AppAnimation.fadeOut,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.4f))
                        ) {
                            // 顶部：倍速控制 + 关闭
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.TopCenter)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 左侧：- 速度 +
                                SpeedAdjuster(
                                    speed = currentSpeed,
                                    onDecrease = decreaseSpeed,
                                    onIncrease = increaseSpeed
                                )
                                // 右侧：关闭
                                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                                    Icon(Icons.Rounded.Close, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }

                            // 中间：后退 + 播放/暂停 + 前进
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ControlButton(Icons.Rounded.Replay10) {
                                    player?.seekTo((player.currentPosition - 10000).coerceAtLeast(0))
                                }
                                PlayPauseButton(
                                    isPlaying = playerState.isPlaying,
                                    onClick = { videoPlayerManager.togglePlayPause() },
                                    size = 56.dp
                                )
                                ControlButton(Icons.Rounded.Forward10) {
                                    player?.seekTo(player.currentPosition + 10000)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==================== 全屏播放器 ====================

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenPlayer(
    player: Player?,
    playerState: VideoPlayerManager.PlayerState,
    videoPlayerManager: VideoPlayerManager,
    currentPosition: Long,
    duration: Long,
    currentSpeed: Float,
    showControls: Boolean,
    onToggleControls: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onExitFullscreen: () -> Unit,
    onSeek: (Long) -> Unit,
    onPip: () -> Unit,
    onCast: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 增加/减少倍速
    val increaseSpeed = {
        val currentIndex = speedOptions.indexOf(currentSpeed)
        if (currentIndex < speedOptions.lastIndex) {
            onSpeedChange(speedOptions[currentIndex + 1])
        }
    }
    val decreaseSpeed = {
        val currentIndex = speedOptions.indexOf(currentSpeed)
        if (currentIndex > 0) {
            onSpeedChange(speedOptions[currentIndex - 1])
        }
    }

    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .zIndex(100f)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleControls() })
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragOffsetY > 50f) {
                            onExitFullscreen()
                        }
                        dragOffsetY = 0f
                    },
                    onDragCancel = { dragOffsetY = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        dragOffsetY += dragAmount
                    }
                )
            }
    ) {
        VideoContent(player)

        // 加载指示器
        if (playerState.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(48.dp).align(Alignment.Center),
                color = Color.White,
                strokeWidth = 3.dp
            )
        }

        // 控制层
        AnimatedVisibility(
            visible = showControls,
            enter = AppAnimation.fadeIn,
            exit = AppAnimation.fadeOut,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 顶部渐变遮罩
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.7f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // 底部渐变遮罩
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.8f)
                                )
                            )
                        )
                )

                // 顶部工具栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 左侧：倍速调节
                    SpeedAdjuster(
                        speed = currentSpeed,
                        onDecrease = decreaseSpeed,
                        onIncrease = increaseSpeed
                    )
                    
                    // 右侧：功能按钮
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(onClick = onCast) {
                            Icon(Icons.Rounded.Cast, "投屏", tint = Color.White)
                        }
                        IconButton(onClick = onPip) {
                            Icon(Icons.Rounded.PictureInPicture, "画中画", tint = Color.White)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "关闭", tint = Color.White)
                        }
                    }
                }

                // 中间播放控制
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 后退 10s
                    IconButton(
                        onClick = { player?.seekTo((player.currentPosition - 10000).coerceAtLeast(0)) },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Replay10,
                            "后退10秒",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    
                    // 播放/暂停
                    Surface(
                        onClick = { videoPlayerManager.togglePlayPause() },
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.15f),
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    
                    // 前进 10s
                    IconButton(
                        onClick = { player?.seekTo(player.currentPosition + 10000) },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Forward10,
                            "前进10秒",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                // 底部进度区域
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    // 时间显示
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatTime(currentPosition),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = formatTime(duration),
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 13.sp
                        )
                    }
                    
                    // 自定义进度条
                    VideoProgressBar(
                        progress = if (duration > 0) currentPosition.toFloat() / duration else 0f,
                        onSeek = { onSeek((it * duration).toLong()) }
                    )
                }
            }
        }
    }
}

/**
 * 视频进度条 - Material 3 风格
 */
@Composable
private fun VideoProgressBar(
    progress: Float,
    onSeek: (Float) -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(progress) }
    
    val displayProgress = if (isDragging) dragProgress else progress
    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 8.dp else 4.dp,
        label = "trackHeight"
    )
    
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val newProgress = (offset.x / size.width).coerceIn(0f, 1f)
                    onSeek(newProgress)
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { isDragging = true },
                    onDragEnd = {
                        onSeek(dragProgress)
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                    onDrag = { change, _ ->
                        change.consume()
                        dragProgress = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                )
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = maxWidth
        
        // 背景轨道
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.3f))
        )
        
        // 已播放轨道
        Box(
            modifier = Modifier
                .width(trackWidth * displayProgress)
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(Color.White)
        )
        
        // 拖动指示器 (仅拖动时显示)
        if (isDragging) {
            Box(
                modifier = Modifier
                    .offset(x = trackWidth * displayProgress - 8.dp)
                    .size(16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White)
            )
        }
    }
}

// ==================== 通用组件 ====================

@OptIn(UnstableApi::class)
@Composable
private fun VideoContent(player: Player?) {
    if (player != null) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit, size: Dp = 48.dp) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.2f),
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "暂停" else "播放",
                tint = Color.White,
                modifier = Modifier.size(size * 0.6f)
            )
        }
    }
}

@Composable
private fun ControlButton(icon: ImageVector, size: Dp = 40.dp, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(size)) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size * 0.7f))
    }
}

/**
 * 倍速调节器 - Material 3 风格
 */
@Composable
private fun SpeedAdjuster(
    speed: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit
) {
    val canDecrease = speed > speedOptions.first()
    val canIncrease = speed < speedOptions.last()

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.15f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(36.dp)
        ) {
            // 减速按钮
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(enabled = canDecrease, onClick = onDecrease),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Remove,
                    contentDescription = "减速",
                    tint = if (canDecrease) Color.White else Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // 速度显示
            Text(
                text = speed.toString(),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.widthIn(min = 48.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            // 加速按钮
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clickable(enabled = canIncrease, onClick = onIncrease),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "加速",
                    tint = if (canIncrease) Color.White else Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ErrorOverlay(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.9f))
            .clickable(onClick = onRetry),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.Error, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(8.dp))
        Text(message, color = Color.White, fontSize = 13.sp)
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) String.format("%d:%02d:%02d", hours, minutes, seconds)
    else String.format("%02d:%02d", minutes, seconds)
}
