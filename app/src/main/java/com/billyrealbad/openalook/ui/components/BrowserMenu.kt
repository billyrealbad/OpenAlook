package com.billyrealbad.openalook.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * 浏览器菜单
 * 使用 HorizontalPager 实现分页左右滑动
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowserMenu(
    isVisible: Boolean,
    isDesktopMode: Boolean,
    isAdBlockEnabled: Boolean,
    isPrivacyModeEnabled: Boolean,
    isCurrentPageBookmarked: Boolean,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDesktopMode: () -> Unit,
    onAdBlock: () -> Unit,
    onPrivacyMode: () -> Unit,
    onAddBookmark: () -> Unit,
    onBookmark: () -> Unit,
    onHistory: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit
) {
    if (!isVisible) return
    
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true
    )
    
    // 分页状态
    val pagerState = rememberPagerState(pageCount = { 2 })
    
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            // 分页内容 - 固定高度避免切换时抖动
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)  // 两行按钮的固定高度
            ) { page ->
                when (page) {
                    0 -> MenuPage1(
                        isDesktopMode = isDesktopMode,
                        isAdBlockEnabled = isAdBlockEnabled,
                        isPrivacyModeEnabled = isPrivacyModeEnabled,
                        isCurrentPageBookmarked = isCurrentPageBookmarked,
                        onShare = onShare,
                        onCopyLink = onCopyLink,
                        onDesktopMode = onDesktopMode,
                        onAdBlock = onAdBlock,
                        onPrivacyMode = onPrivacyMode,
                        onAddBookmark = onAddBookmark,
                        onBookmark = onBookmark,
                        onHistory = onHistory,
                        onDismiss = onDismiss
                    )
                    1 -> MenuPage2(
                        onDownloads = onDownloads,
                        onSettings = onSettings,
                        onDismiss = onDismiss
                    )
                }
            }
            
            // 分页指示器
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                repeat(2) { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (pagerState.currentPage == index)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                            )
                    )
                }
            }
        }
    }
}

/**
 * 菜单第一页 - 常用功能
 */
@Composable
private fun MenuPage1(
    isDesktopMode: Boolean,
    isAdBlockEnabled: Boolean,
    isPrivacyModeEnabled: Boolean,
    isCurrentPageBookmarked: Boolean,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onDesktopMode: () -> Unit,
    onAdBlock: () -> Unit,
    onPrivacyMode: () -> Unit,
    onAddBookmark: () -> Unit,
    onBookmark: () -> Unit,
    onHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        // 第一行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MenuButton(Icons.Outlined.Share, "分享") {
                onShare(); onDismiss()
            }
            MenuButton(Icons.Outlined.ContentCopy, "复制链接") {
                onCopyLink(); onDismiss()
            }
            MenuButton(
                Icons.Outlined.DesktopWindows,
                "桌面版",
                isToggled = isDesktopMode
            ) {
                onDesktopMode(); onDismiss()
            }
            MenuButton(
                Icons.Outlined.Shield,
                "广告拦截",
                isToggled = isAdBlockEnabled
            ) {
                onAdBlock(); onDismiss()
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // 第二行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MenuButton(
                Icons.Outlined.Security,
                "隐私保护",
                isToggled = isPrivacyModeEnabled
            ) {
                onPrivacyMode(); onDismiss()
            }
            MenuButton(
                if (isCurrentPageBookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                if (isCurrentPageBookmarked) "已收藏" else "收藏",
                isToggled = isCurrentPageBookmarked
            ) {
                onAddBookmark(); onDismiss()
            }
            MenuButton(Icons.Outlined.Bookmarks, "书签") {
                onBookmark(); onDismiss()
            }
            MenuButton(Icons.Outlined.History, "历史") {
                onHistory(); onDismiss()
            }
        }
    }
}

/**
 * 菜单第二页 - 更多功能
 */
@Composable
private fun MenuPage2(
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        // 第一行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MenuButton(Icons.Outlined.Download, "下载") {
                onDownloads(); onDismiss()
            }
            MenuButton(Icons.Outlined.Settings, "设置") {
                onSettings(); onDismiss()
            }
            // 占位 - 保持和第一页一样的4列布局
            MenuButtonPlaceholder()
            MenuButtonPlaceholder()
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // 第二行 - 占位保持两行布局
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            MenuButtonPlaceholder()
            MenuButtonPlaceholder()
            MenuButtonPlaceholder()
            MenuButtonPlaceholder()
        }
    }
}

/**
 * 菜单按钮占位 - 保持布局一致（高度与 MenuButton 完全相同）
 */
@Composable
private fun MenuButtonPlaceholder() {
    Column(
        modifier = Modifier.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 图标占位
        Spacer(modifier = Modifier.size(48.dp))
        // 间距
        Spacer(modifier = Modifier.height(4.dp))
        // 文字占位
        Text(
            text = "",
            style = MaterialTheme.typography.labelSmall
        )
    }
}

/**
 * 菜单按钮
 */
@Composable
private fun MenuButton(
    icon: ImageVector,
    label: String,
    isToggled: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(48.dp),
            shape = RoundedCornerShape(12.dp),
            color = if (isToggled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    modifier = Modifier.size(24.dp),
                    tint = if (isToggled) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
        
        Spacer(modifier = Modifier.height(4.dp))
        
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
