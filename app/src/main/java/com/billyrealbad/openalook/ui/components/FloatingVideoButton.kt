package com.billyrealbad.openalook.ui.components

import androidx.compose.animation.*
import com.billyrealbad.openalook.ui.theme.AppAnimation
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex

/**
 * 悬浮视频按钮
 * 固定在右下角，显示检测到的视频数量，点击展开视频列表
 */
@Composable
fun FloatingVideoButton(
    videoCount: Int,
    videos: List<String>,
    onVideoSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // 不显示当没有视频时
    if (videoCount == 0) return
    
    // 是否展开列表
    var isExpanded by remember { mutableStateOf(false) }
    
    // 固定在右下角，zIndex 设置为较低值，不遮挡菜单
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(10f),
        contentAlignment = Alignment.BottomEnd
    ) {
        Column(
            modifier = Modifier
                .padding(end = 16.dp, bottom = 100.dp), // 底部留出工具栏空间
            horizontalAlignment = Alignment.End
        ) {
            // 展开的视频列表（在按钮上方）
            AnimatedVisibility(
                visible = isExpanded,
                enter = AppAnimation.expandIn,
                exit = AppAnimation.shrinkOut
            ) {
                VideoListPopup(
                    videos = videos,
                    onVideoSelected = { videoUrl ->
                        isExpanded = false
                        onVideoSelected(videoUrl)
                    },
                    onDismiss = { isExpanded = false },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            
            // 悬浮按钮
            Surface(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(8.dp, CircleShape)
                    .clickable { isExpanded = !isExpanded },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Outlined.Close else Icons.Outlined.PlayCircle,
                        contentDescription = "视频",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

/**
 * 视频列表弹窗
 */
@Composable
private fun VideoListPopup(
    videos: List<String>,
    onVideoSelected: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(260.dp)
            .heightIn(max = 300.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        tonalElevation = 4.dp
    ) {
        Column {
            // 视频列表
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(6.dp)
            ) {
                itemsIndexed(videos) { index, videoUrl ->
                    VideoListItem(
                        index = index + 1,
                        videoUrl = videoUrl,
                        onClick = { onVideoSelected(videoUrl) }
                    )
                    
                    if (index < videos.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 视频列表项
 * 遵循 M3 列表项最小高度 (48dp) 规范
 */
@Composable
private fun VideoListItem(
    index: Int,
    videoUrl: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 播放图标
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.width(12.dp))
        
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "视频 $index",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = getVideoTypeLabel(videoUrl),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            
            Text(
                text = videoUrl
                    .substringAfterLast("/")
                    .substringBefore("?")
                    .take(35),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * 获取视频类型标签
 */
private fun getVideoTypeLabel(url: String): String {
    val lowerUrl = url.lowercase()
    return when {
        lowerUrl.contains(".m3u8") -> "HLS"
        lowerUrl.contains(".mp4") -> "MP4"
        lowerUrl.contains(".flv") -> "FLV"
        lowerUrl.contains(".webm") -> "WebM"
        lowerUrl.contains(".mkv") -> "MKV"
        lowerUrl.contains(".mpd") -> "DASH"
        else -> "视频"
    }
}
