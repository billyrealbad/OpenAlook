package com.billyrealbad.openalook.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Material 3 标准尺寸
private val IconSize = 24.dp      // M3 标准图标尺寸
private val ButtonSize = 48.dp    // M3 最小触摸目标

/**
 * 底部工具栏
 * 遵循 Material Design 3 规范
 */
@Composable
fun BottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 后退
            ToolbarIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                contentDescription = "后退",
                enabled = canGoBack,
                onClick = onBack
            )
            
            // 前进
            ToolbarIconButton(
                icon = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = "前进",
                enabled = canGoForward,
                onClick = onForward
            )

            // 菜单
            ToolbarIconButton(
                icon = Icons.Outlined.MoreHoriz,
                contentDescription = "菜单",
                onClick = onMenu
            )
            
            // 标签页
            TabCountButton(
                count = tabCount,
                onClick = onTabs
            )

            // 主页
            ToolbarIconButton(
                icon = Icons.Outlined.Home,
                contentDescription = "主页",
                onClick = onHome
            )
        }
    }
}

/**
 * 工具栏图标按钮
 * 使用 Material 3 IconButton 组件
 */
@Composable
private fun ToolbarIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(ButtonSize)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(IconSize),
            tint = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            }
        )
    }
}

/**
 * 标签页计数按钮
 * 遵循 M3 触摸目标规范
 */
@Composable
private fun TabCountButton(
    count: Int,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(ButtonSize)
    ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .border(
                        width = 1.8.dp,
                        color = MaterialTheme.colorScheme.onSurface,
                        shape = RoundedCornerShape(4.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (count > 99) "99" else count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (count > 9) 9.sp else 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }

    }
}
