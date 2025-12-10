package com.billyrealbad.openalook.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

/**
 * 视频选择对话框
 * 当检测到多个视频时，让用户选择要播放的视频
 */
@Composable
fun VideoSelectDialog(
    videos: List<String>,
    onVideoSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (videos.isEmpty()) return
    
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                // 标题
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VideoFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "检测到 ${videos.size} 个视频",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                
                // 视频列表
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                ) {
                    itemsIndexed(videos) { index, videoUrl ->
                        VideoItem(
                            index = index + 1,
                            videoUrl = videoUrl,
                            onClick = {
                                onVideoSelected(videoUrl)
                                onDismiss()
                            }
                        )
                        
                        if (index < videos.size - 1) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                }
                
                // 取消按钮
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(top = 8.dp)
                ) {
                    Text("取消")
                }
            }
        }
    }
}

/**
 * 视频列表项
 */
@Composable
private fun VideoItem(
    index: Int,
    videoUrl: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 播放图标
        Icon(
            imageVector = Icons.Outlined.PlayCircle,
            contentDescription = "播放",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp)
        )
        
        Spacer(modifier = Modifier.width(12.dp))
        
        // 视频信息
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "视频 $index",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            
            Text(
                text = getVideoTypeLabel(videoUrl),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            
            Text(
                text = videoUrl.take(60) + if (videoUrl.length > 60) "..." else "",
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
        lowerUrl.contains(".m3u8") -> "HLS 流媒体"
        lowerUrl.contains(".mp4") -> "MP4 视频"
        lowerUrl.contains(".flv") -> "FLV 视频"
        lowerUrl.contains(".ts") -> "TS 片段"
        lowerUrl.contains(".webm") -> "WebM 视频"
        lowerUrl.contains(".mpd") -> "DASH 流媒体"
        else -> "视频"
    }
}

