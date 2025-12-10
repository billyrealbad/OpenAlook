package com.billyrealbad.openalook.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.billyrealbad.openalook.BrowserViewModel
import com.billyrealbad.openalook.browser.BrowserChromeClient
import com.billyrealbad.openalook.browser.BrowserWebViewClient
import com.billyrealbad.openalook.browser.VideoJsInterface
import com.billyrealbad.openalook.data.Tab
import com.billyrealbad.openalook.ui.components.*
import com.billyrealbad.openalook.video.VideoPlayerManager

private const val TAG = "BrowserScreen"

/**
 * 浏览器主界面
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    onEnterPip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.state.collectAsState()
    val detectedVideos by viewModel.detectedVideos.collectAsState()
    val historyList by viewModel.historyList.collectAsState()
    val bookmarkList by viewModel.bookmarkList.collectAsState()
    val isCurrentPageBookmarked by viewModel.isCurrentPageBookmarked.collectAsState()
    val context = LocalContext.current
    
    // 视频选择对话框状态
    var showVideoSelectDialog by remember { mutableStateOf(false) }
    
    // 返回键处理
    BackHandler(enabled = true) {
        when {
            showVideoSelectDialog -> showVideoSelectDialog = false
            state.showBookmarks -> viewModel.hideBookmarks()
            state.showHistory -> viewModel.hideHistory()
            state.showMenu -> viewModel.hideMenu()
            state.showTabsOverview -> viewModel.hideTabsOverview()
            state.isFloatingVideoVisible -> viewModel.hideFloatingVideo()
            state.currentTab?.canGoBack == true -> viewModel.goBack()
        }
    }
    
    // 显示检测到视频的提示
    LaunchedEffect(detectedVideos.size) {
        if (detectedVideos.isNotEmpty()) {
            Log.d(TAG, "Detected ${detectedVideos.size} videos: $detectedVideos")
        }
    }
    
    // PIP 模式：只显示视频播放器
    if (state.isPipMode) {
        PipVideoPlayer(videoPlayerManager = viewModel.videoPlayerManager)
        return
    }
    
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 地址栏
            AddressBar(
                currentUrl = state.currentTab?.url ?: "",
                currentTitle = state.currentTab?.title ?: "",
                isLoading = state.currentTab?.isLoading ?: false,
                progress = state.currentTab?.progress ?: 0,
                isFocused = state.isAddressBarFocused,
                inputText = state.addressBarText,
                onInputChange = { viewModel.updateAddressBarText(it) },
                onFocusChange = { viewModel.setAddressBarFocused(it) },
                onSubmit = { url ->
                    Log.d(TAG, "Address bar submitted: $url")
                    viewModel.loadUrl(url)
                },
                onRefresh = { viewModel.refresh() },
                onStopLoading = { viewModel.stopLoading() },
                modifier = Modifier.statusBarsPadding()
            )
            
            // WebView 内容区域 - 使用 FrameLayout 容器管理多个 WebView
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                WebViewManager(
                    tabs = state.tabs,
                    currentTabIndex = state.currentTabIndex,
                    viewModel = viewModel,
                    isDesktopMode = state.isDesktopMode
                )
            }
            
            // 底部工具栏
            BottomToolbar(
                canGoBack = state.currentTab?.canGoBack ?: false,
                canGoForward = state.currentTab?.canGoForward ?: false,
                tabCount = state.tabCount,
                onBack = { viewModel.goBack() },
                onForward = { viewModel.goForward() },
                onHome = { viewModel.loadUrl("https://www.google.com") },
                onTabs = { viewModel.toggleTabsOverview() },
                onMenu = { viewModel.toggleMenu() }
            )
        }
        
        // 标签页概览
        TabsOverview(
            tabs = state.tabs,
            currentTabIndex = state.currentTabIndex,
            isVisible = state.showTabsOverview,
            onTabClick = { viewModel.switchToTab(it) },
            onTabClose = { viewModel.closeTab(it) },
            onAddTab = { viewModel.addNewTab() },
            onCloseAll = { viewModel.closeAllTabs() },
            onDismiss = { viewModel.hideTabsOverview() }
        )
        
        // 菜单 - 使用 HorizontalPager 分页滑动
        BrowserMenu(
            isVisible = state.showMenu,
            isDesktopMode = state.isDesktopMode,
            isAdBlockEnabled = state.isAdBlockEnabled,
            isPrivacyModeEnabled = state.isPrivacyModeEnabled,
            isCurrentPageBookmarked = isCurrentPageBookmarked,
            onDismiss = { viewModel.hideMenu() },
            onShare = { shareUrl(context, state.currentTab?.url ?: "") },
            onCopyLink = { copyToClipboard(context, state.currentTab?.url ?: "") },
            onDesktopMode = { viewModel.toggleDesktopMode() },
            onAdBlock = { viewModel.toggleAdBlock() },
            onPrivacyMode = { viewModel.togglePrivacyMode() },
            onAddBookmark = { viewModel.toggleCurrentPageBookmark() },
            onBookmark = { viewModel.showBookmarks() },
            onHistory = { viewModel.showHistory() },
            onDownloads = { Toast.makeText(context, "下载功能开发中", Toast.LENGTH_SHORT).show() },
            onSettings = { Toast.makeText(context, "设置功能开发中", Toast.LENGTH_SHORT).show() }
        )
        
        // 历史记录页面 - 使用与 TabsOverview 一致的动画
        HistoryScreen(
            historyList = historyList,
            isVisible = state.showHistory,
            onNavigateBack = { viewModel.hideHistory() },
            onHistoryClick = { item -> viewModel.openFromHistory(item) },
            onDeleteHistory = { item -> viewModel.deleteHistory(item) },
            onClearAllHistory = { viewModel.clearAllHistory() },
            onSearchQueryChange = { query -> viewModel.searchHistory(query) }
        )
        
        // 书签页面 - 使用与历史记录一致的设计
        BookmarkScreen(
            bookmarkList = bookmarkList,
            isVisible = state.showBookmarks,
            onNavigateBack = { viewModel.hideBookmarks() },
            onBookmarkClick = { item -> viewModel.openFromBookmark(item) },
            onDeleteBookmark = { item -> viewModel.deleteBookmark(item) },
            onClearAllBookmarks = { viewModel.clearAllBookmarks() },
            onSearchQueryChange = { query -> viewModel.searchBookmarks(query) }
        )
        
        // 悬浮视频按钮（检测到视频时显示，视频播放中也保持显示）
        FloatingVideoButton(
            videoCount = detectedVideos.size,
            videos = detectedVideos,
            onVideoSelected = { videoUrl ->
                viewModel.showFloatingVideo(videoUrl)
            }
        )
        
        // 浮窗视频播放器（使用 VideoPlayerManager，独立于 UI 生命周期）
        FloatingVideoPlayer(
            videoPlayerManager = viewModel.videoPlayerManager,
            isVisible = state.isFloatingVideoVisible,
            onDismiss = { viewModel.hideFloatingVideo() },
            onEnterPip = onEnterPip
        )
        
        // 视频选择对话框（备用，现在使用悬浮按钮）
        if (showVideoSelectDialog && detectedVideos.isNotEmpty()) {
            VideoSelectDialog(
                videos = detectedVideos,
                onVideoSelected = { videoUrl ->
                    viewModel.showFloatingVideo(videoUrl)
                },
                onDismiss = { showVideoSelectDialog = false }
            )
        }
    }
}

/**
 * WebView 管理器
 * 管理多个 WebView 实例，支持 Tab 切换
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewManager(
    tabs: List<Tab>,
    currentTabIndex: Int,
    viewModel: BrowserViewModel,
    isDesktopMode: Boolean
) {
    val context = LocalContext.current
    
    // 监听 URL 加载事件
    LaunchedEffect(Unit) {
        viewModel.loadUrlEvent.collect { (tabId, url) ->
            Log.d(TAG, "Load URL event: tabId=$tabId, url=$url")
            viewModel.getWebView(tabId)?.loadUrl(url)
        }
    }
    
    // 使用 AndroidView 包装 FrameLayout，管理所有 WebView
    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { container ->
            // 确保每个 tab 都有对应的 WebView
            tabs.forEachIndexed { index, tab ->
                var webView = viewModel.getWebView(tab.id)
                
                if (webView == null) {
                    // 创建新的 WebView
                    webView = createWebView(
                        context = context,
                        tab = tab,
                        viewModel = viewModel,
                        isDesktopMode = isDesktopMode
                    )
                    viewModel.registerWebView(tab.id, webView)
                    
                    // 添加到容器
                    container.addView(webView)
                    
                    // 加载初始 URL
                    webView.loadUrl(tab.url)
                    Log.d(TAG, "Created WebView for tab ${tab.id}, loading ${tab.url}")
                }
                
                // 确保 WebView 在容器中
                if (webView.parent != container) {
                    (webView.parent as? ViewGroup)?.removeView(webView)
                    container.addView(webView)
                }
                
                // 控制可见性：只显示当前 tab 的 WebView
                webView.visibility = if (index == currentTabIndex) {
                    android.view.View.VISIBLE
                } else {
                    android.view.View.GONE
                }
            }
            
            // 移除不再需要的 WebView（已关闭的 tab）
            val tabIds = tabs.map { it.id }.toSet()
            for (i in container.childCount - 1 downTo 0) {
                val child = container.getChildAt(i)
                if (child is WebView && child.tag !in tabIds) {
                    container.removeViewAt(i)
                }
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

/**
 * 创建配置好的 WebView
 */
@SuppressLint("SetJavaScriptEnabled")
private fun createWebView(
    context: Context,
    tab: Tab,
    viewModel: BrowserViewModel,
    isDesktopMode: Boolean
): WebView {
    return WebView(context).apply {
        tag = tab.id  // 用于标识
        
        layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        
        // 配置 WebView
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportMultipleWindows(false)
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            
            // 桌面模式
            if (isDesktopMode) {
                userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            }
        }
        
        // 应用 Cookie 设置
        viewModel.privacyProtector.applyCookieSettingsToWebView(this)
        
        // 视频检测回调（关联到当前 tab）
        val tabId = tab.id
        val videoJsInterface = VideoJsInterface { videoUrl ->
            Log.d(TAG, "Video detected for tab $tabId: $videoUrl")
            viewModel.onVideoDetected(tabId, videoUrl)
        }
        
        // 设置 WebViewClient
        webViewClient = BrowserWebViewClient(
            adBlocker = viewModel.adBlocker,
            privacyProtector = viewModel.privacyProtector,
            onPageStarted = { url, title ->
                Log.d(TAG, "Page started: $url")
                viewModel.onPageStarted(tabId, url, title)
            },
            onPageFinished = { url, title ->
                Log.d(TAG, "Page finished: $url")
                viewModel.onPageFinished(tabId, url, title)
                viewModel.updateNavigationState(tabId, canGoBack(), canGoForward())
            },
            onProgressChanged = { progress ->
                viewModel.onProgressChanged(tabId, progress)
            },
            onVideoUrlDetected = { videoUrl ->
                Log.d(TAG, "Video URL from network for tab $tabId: $videoUrl")
                viewModel.onVideoDetected(tabId, videoUrl)
            }
        )
        
        // 设置 WebChromeClient
        webChromeClient = BrowserChromeClient(
            onProgressChanged = { progress ->
                viewModel.onProgressChanged(tab.id, progress)
            },
            onTitleChanged = { title ->
                viewModel.updateTab(tab.id) { it.copy(title = title) }
            },
            onIconReceived = { /* 处理 favicon */ },
            onShowCustomView = { /* 全屏视频 */ },
            onHideCustomView = { /* 退出全屏 */ }
        )
        
        // 添加 JS 接口
        addJavascriptInterface(videoJsInterface, VideoJsInterface.JS_INTERFACE_NAME)
    }
}

/**
 * 分享 URL
 */
private fun shareUrl(context: Context, url: String) {
    if (url.isBlank()) return
    
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, url)
    }
    context.startActivity(Intent.createChooser(intent, "分享链接"))
}

/**
 * 复制到剪贴板
 */
private fun copyToClipboard(context: Context, text: String) {
    if (text.isBlank()) return
    
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("url", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "已复制到剪贴板", Toast.LENGTH_SHORT).show()
}

/**
 * PIP 模式下的全屏视频播放器
 * 在画中画模式时，只显示视频内容
 */
@OptIn(UnstableApi::class)
@Composable
private fun PipVideoPlayer(videoPlayerManager: VideoPlayerManager) {
    val player = videoPlayerManager.getPlayer()
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false  // PIP 模式不显示控制器
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view -> view.player = player },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
