package com.billyrealbad.openalook

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.billyrealbad.openalook.adblock.AdBlocker
import com.billyrealbad.openalook.data.BookmarkItem
import com.billyrealbad.openalook.data.BookmarkRepository
import com.billyrealbad.openalook.data.BrowserState
import com.billyrealbad.openalook.data.HistoryItem
import com.billyrealbad.openalook.data.HistoryRepository
import com.billyrealbad.openalook.data.Tab
import com.billyrealbad.openalook.privacy.PrivacyProtector
import com.billyrealbad.openalook.video.VideoPlayerManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 浏览器 ViewModel
 * 管理所有浏览器状态
 */
class BrowserViewModel(application: Application) : AndroidViewModel(application) {
    
    private val _state = MutableStateFlow(BrowserState())
    val state: StateFlow<BrowserState> = _state.asStateFlow()
    
    val adBlocker: AdBlocker = AdBlocker.getInstance(application)
    
    // 隐私保护模块
    val privacyProtector: PrivacyProtector = PrivacyProtector.getInstance(application)
    
    // 视频播放器管理器（独立于 UI 生命周期）
    val videoPlayerManager: VideoPlayerManager = VideoPlayerManager.getInstance(application)
    
    // 历史记录仓库
    private val historyRepository: HistoryRepository = HistoryRepository.getInstance(application)
    
    // 历史记录列表
    private val _historyList = MutableStateFlow<List<HistoryItem>>(emptyList())
    val historyList: StateFlow<List<HistoryItem>> = _historyList.asStateFlow()
    
    // 书签仓库
    private val bookmarkRepository: BookmarkRepository = BookmarkRepository(application)
    
    // 书签列表
    private val _bookmarkList = MutableStateFlow<List<BookmarkItem>>(emptyList())
    val bookmarkList: StateFlow<List<BookmarkItem>> = _bookmarkList.asStateFlow()
    
    // 当前页面是否已收藏
    private val _isCurrentPageBookmarked = MutableStateFlow(false)
    val isCurrentPageBookmarked: StateFlow<Boolean> = _isCurrentPageBookmarked.asStateFlow()
    
    // 每个 Tab 检测到的视频 URL（tabId -> videoUrls）
    private val _tabVideosMap = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    
    // 当前 Tab 的视频列表（自动根据当前 tab 切换）
    val detectedVideos: StateFlow<List<String>> = combine(
        _state.map { it.currentTab?.id },
        _tabVideosMap
    ) { currentTabId, videosMap ->
        currentTabId?.let { videosMap[it] } ?: emptyList()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    
    // URL 加载事件（用于通知 WebView 加载新 URL）
    private val _loadUrlEvent = MutableSharedFlow<Pair<String, String>>() // tabId to url
    val loadUrlEvent: SharedFlow<Pair<String, String>> = _loadUrlEvent.asSharedFlow()
    
    // WebView 引用管理（独立于 Tab 状态）
    private val webViews = mutableMapOf<String, WebView>()
    
    init {
        // 初始化第一个标签页
        if (_state.value.tabs.isEmpty()) {
            addNewTab()
        }
        
        // 收集历史记录
        viewModelScope.launch {
            historyRepository.getAllHistory().collect { history ->
                _historyList.value = history
            }
        }
        
        // 收集书签列表
        viewModelScope.launch {
            bookmarkRepository.getAllBookmarks().collect { bookmarks ->
                _bookmarkList.value = bookmarks
            }
        }
    }
    
    /**
     * 加载 URL
     */
    fun loadUrl(url: String) {
        val processedUrl = processUrl(url)
        val currentTab = _state.value.currentTab ?: return
        
        // 清除当前 tab 的视频列表（新页面）
        clearVideosForTab(currentTab.id)
        
        // 更新状态
        updateCurrentTab { it.copy(url = processedUrl, isLoading = true) }
        
        // 清除地址栏焦点
        _state.update { it.copy(isAddressBarFocused = false) }
        
        // 发送加载事件，让 WebView 实际加载
        viewModelScope.launch {
            _loadUrlEvent.emit(currentTab.id to processedUrl)
        }
        
        // 同时直接调用 WebView 加载（双重保险）
        webViews[currentTab.id]?.loadUrl(processedUrl)
    }
    
    /**
     * 处理输入的 URL（添加协议、处理搜索等）
     */
    private fun processUrl(input: String): String {
        val trimmed = input.trim()
        
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> {
                // Google 搜索，需要 URL 编码
                val encodedQuery = java.net.URLEncoder.encode(trimmed, "UTF-8")
                "https://www.google.com/search?q=$encodedQuery"
            }
        }
    }
    
    /**
     * 添加新标签页
     */
    fun addNewTab(url: String = "https://www.google.com") {
        val newTab = Tab(
            id = UUID.randomUUID().toString(),
            url = url,
            title = "新标签页"
        )
        
        _state.update { state ->
            state.copy(
                tabs = state.tabs + newTab,
                currentTabIndex = state.tabs.size,
                showTabsOverview = false
            )
        }
    }
    
    /**
     * 关闭标签页
     */
    fun closeTab(tabId: String) {
        // 清除该 tab 的视频列表
        clearVideosForTab(tabId)
        
        _state.update { state ->
            val tabIndex = state.tabs.indexOfFirst { it.id == tabId }
            if (tabIndex == -1) return@update state
            
            // 销毁并移除 WebView
            webViews[tabId]?.destroy()
            webViews.remove(tabId)
            
            val newTabs = state.tabs.filterIndexed { index, _ -> index != tabIndex }
            
            // 如果关闭的是最后一个标签，添加新标签
            if (newTabs.isEmpty()) {
                return@update state.copy(
                    tabs = listOf(Tab()),
                    currentTabIndex = 0
                )
            }
            
            // 调整当前标签索引
            val newIndex = when {
                tabIndex < state.currentTabIndex -> state.currentTabIndex - 1
                tabIndex == state.currentTabIndex && tabIndex >= newTabs.size -> newTabs.size - 1
                else -> state.currentTabIndex.coerceAtMost(newTabs.size - 1)
            }
            
            state.copy(
                tabs = newTabs,
                currentTabIndex = newIndex
            )
        }
    }
    
    /**
     * 关闭所有标签页
     */
    fun closeAllTabs() {
        // 清除所有视频列表
        _tabVideosMap.value = emptyMap()
        
        // 销毁所有 WebView
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        
        // 创建一个新的空标签页
        _state.update { state ->
            state.copy(
                tabs = listOf(Tab()),
                currentTabIndex = 0,
                showTabsOverview = false
            )
        }
    }
    
    /**
     * 切换标签页
     */
    fun switchToTab(index: Int) {
        _state.update { state ->
            if (index in state.tabs.indices) {
                state.copy(
                    currentTabIndex = index,
                    showTabsOverview = false
                )
            } else {
                state
            }
        }
    }
    
    /**
     * 切换标签页（通过 ID）
     */
    fun switchToTab(tabId: String) {
        val index = _state.value.tabs.indexOfFirst { it.id == tabId }
        if (index != -1) {
            switchToTab(index)
        }
    }
    
    /**
     * 更新当前标签页
     */
    private fun updateCurrentTab(update: (Tab) -> Tab) {
        _state.update { state ->
            val currentIndex = state.currentTabIndex
            if (currentIndex in state.tabs.indices) {
                val updatedTabs = state.tabs.toMutableList()
                updatedTabs[currentIndex] = update(updatedTabs[currentIndex])
                state.copy(tabs = updatedTabs)
            } else {
                state
            }
        }
    }
    
    /**
     * 更新标签页信息
     */
    fun updateTab(tabId: String, update: (Tab) -> Tab) {
        _state.update { state ->
            val index = state.tabs.indexOfFirst { it.id == tabId }
            if (index != -1) {
                val updatedTabs = state.tabs.toMutableList()
                updatedTabs[index] = update(updatedTabs[index])
                state.copy(tabs = updatedTabs)
            } else {
                state
            }
        }
    }
    
    /**
     * 页面开始加载 - 清除该 tab 的视频列表
     */
    fun onPageStarted(tabId: String, url: String, title: String?) {
        // 新页面开始加载，清除之前的视频
        clearVideosForTab(tabId)
        
        updateTab(tabId) { tab ->
            tab.copy(
                url = url,
                title = title ?: tab.title,
                isLoading = true,
                progress = 0
            )
        }
    }
    
    /**
     * 页面加载完成
     */
    fun onPageFinished(tabId: String, url: String, title: String) {
        updateTab(tabId) { t ->
            t.copy(
                url = url,
                title = title.ifBlank { url },
                isLoading = false,
                progress = 100
            )
        }
        
        // 保存历史记录
        viewModelScope.launch {
            historyRepository.addHistory(url, title.ifBlank { url })
        }
        
        // 检查当前页面是否已收藏
        checkCurrentPageBookmarked()
    }
    
    /**
     * 捕获 WebView 快照
     * 使用 Canvas.draw() 并添加空白检测，避免空白快照覆盖有效快照
     */
    fun captureSnapshot(tabId: String) {
        val webView = webViews[tabId] ?: return
        
        try {
            val width = webView.width
            val height = webView.height
            
            if (width <= 0 || height <= 0) return
            
            // 创建缩小的快照以节省内存（1/4 尺寸）
            val scale = 0.25f
            val scaledWidth = (width * scale).toInt().coerceAtLeast(1)
            val scaledHeight = (height * scale).toInt().coerceAtLeast(1)
            
            val bitmap = Bitmap.createBitmap(scaledWidth, scaledHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            webView.draw(canvas)
            
                updateTab(tabId) { tab ->
                    tab.snapshot?.recycle()
                    tab.copy(snapshot = bitmap)
                }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * 更新加载进度
     */
    fun onProgressChanged(tabId: String, progress: Int) {
        updateTab(tabId) { tab ->
            tab.copy(
                progress = progress,
                isLoading = progress < 100
            )
        }
    }
    
    /**
     * 更新导航状态
     */
    fun updateNavigationState(tabId: String, canGoBack: Boolean, canGoForward: Boolean) {
        updateTab(tabId) { tab ->
            tab.copy(canGoBack = canGoBack, canGoForward = canGoForward)
        }
    }
    
    /**
     * 注册 WebView
     */
    fun registerWebView(tabId: String, webView: WebView) {
        webViews[tabId] = webView
    }
    
    /**
     * 获取 WebView
     */
    fun getWebView(tabId: String): WebView? = webViews[tabId]
    
    /**
     * 返回上一页
     */
    fun goBack(): Boolean {
        val tabId = _state.value.currentTab?.id ?: return false
        val webView = webViews[tabId]
        return if (webView?.canGoBack() == true) {
            webView.goBack()
            true
        } else {
            false
        }
    }
    
    /**
     * 前进
     */
    fun goForward(): Boolean {
        val tabId = _state.value.currentTab?.id ?: return false
        val webView = webViews[tabId]
        return if (webView?.canGoForward() == true) {
            webView.goForward()
            true
        } else {
            false
        }
    }
    
    /**
     * 刷新页面
     */
    fun refresh() {
        val tabId = _state.value.currentTab?.id ?: return
        // 刷新时清除视频列表
        clearVideosForTab(tabId)
        webViews[tabId]?.reload()
    }
    
    /**
     * 停止加载
     */
    fun stopLoading() {
        val tabId = _state.value.currentTab?.id ?: return
        webViews[tabId]?.stopLoading()
        updateCurrentTab { it.copy(isLoading = false) }
    }
    
    /**
     * 显示/隐藏标签页概览
     */
    fun toggleTabsOverview() {
        // 打开 tab 概览前，只捕获当前 tab 的快照
        if (!_state.value.showTabsOverview) {
            _state.value.currentTab?.id?.let { tabId ->
                captureSnapshot(tabId)
            }
        }
        _state.update { it.copy(showTabsOverview = !it.showTabsOverview) }
    }
    
    /**
     * 隐藏标签页概览
     */
    fun hideTabsOverview() {
        _state.update { it.copy(showTabsOverview = false) }
    }
    
    /**
     * 显示/隐藏菜单
     */
    fun toggleMenu() {
        _state.update { it.copy(showMenu = !it.showMenu) }
    }
    
    /**
     * 隐藏菜单
     */
    fun hideMenu() {
        _state.update { it.copy(showMenu = false) }
    }
    
    /**
     * 切换桌面模式
     */
    fun toggleDesktopMode() {
        val newDesktopMode = !_state.value.isDesktopMode
        _state.update { it.copy(isDesktopMode = newDesktopMode) }
        
        // 更新所有 WebView 的 User-Agent
        val userAgent = if (newDesktopMode) {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        } else {
            null // 使用默认移动端 User-Agent
        }
        
        webViews.values.forEach { webView ->
            webView.settings.userAgentString = userAgent
        }
        
        refresh()
    }
    
    /**
     * 切换广告拦截
     */
    fun toggleAdBlock() {
        val newState = !adBlocker.isEnabled
        adBlocker.setEnabled(newState)
        _state.update { it.copy(isAdBlockEnabled = newState) }
        
        // 刷新页面以应用新设置
        refresh()
    }
    
    /**
     * 切换隐私保护模式
     */
    fun togglePrivacyMode() {
        val newState = !privacyProtector.isPrivacyModeEnabled
        privacyProtector.setPrivacyMode(newState)
        _state.update { it.copy(isPrivacyModeEnabled = newState) }
        
        // 刷新页面以应用新设置
        refresh()
    }
    
    /**
     * 切换退出时清理数据
     */
    fun toggleClearOnExit() {
        val newState = !privacyProtector.isClearOnExitEnabled
        privacyProtector.setClearOnExit(newState)
    }
    
    /**
     * 切换阻止第三方 Cookie
     */
    fun toggleBlockThirdPartyCookies() {
        val newState = !privacyProtector.isBlockThirdPartyCookiesEnabled
        privacyProtector.setBlockThirdPartyCookies(newState)
        
        // 更新所有 WebView 的 Cookie 设置
        webViews.values.forEach { webView ->
            privacyProtector.applyCookieSettingsToWebView(webView)
        }
        
        // 刷新页面
        refresh()
    }
    
    /**
     * 手动清理浏览数据
     */
    fun clearBrowsingData() {
        // 清理所有 WebView 的缓存
        webViews.values.forEach { webView ->
            privacyProtector.clearWebViewCache(webView)
        }
        
        // 清理全局数据
        privacyProtector.clearBrowsingData()
    }
    
    /**
     * 设置地址栏焦点状态
     */
    fun setAddressBarFocused(focused: Boolean) {
        _state.update { state ->
            state.copy(
                isAddressBarFocused = focused,
                addressBarText = if (focused) state.currentTab?.url ?: "" else ""
            )
        }
    }
    
    /**
     * 更新地址栏文本
     */
    fun updateAddressBarText(text: String) {
        _state.update { it.copy(addressBarText = text) }
    }
    
    /**
     * 视频被检测到（关联到特定 tab）
     */
    fun onVideoDetected(tabId: String, videoUrl: String) {
        viewModelScope.launch {
            _tabVideosMap.update { currentMap ->
                val currentList = currentMap[tabId] ?: emptyList()
                if (videoUrl in currentList) {
                    currentMap
                } else {
                    currentMap + (tabId to (currentList + videoUrl))
                }
            }
        }
    }
    
    /**
     * 视频被检测到（当前 tab）
     */
    fun onVideoDetected(videoUrl: String) {
        val tabId = _state.value.currentTab?.id ?: return
        onVideoDetected(tabId, videoUrl)
    }
    
    /**
     * 清除特定 tab 的视频列表
     */
    private fun clearVideosForTab(tabId: String) {
        _tabVideosMap.update { currentMap ->
            currentMap - tabId
        }
    }
    
    /**
     * 显示浮窗视频并开始播放
     */
    fun showFloatingVideo(videoUrl: String) {
        val pageUrl = _state.value.currentTab?.url ?: ""
        val tabId = _state.value.currentTab?.id ?: return
        
        _state.update { 
            it.copy(
                floatingVideoUrl = videoUrl,
                isFloatingVideoVisible = true
            )
        }
        
        // 使用 VideoPlayerManager 播放
        videoPlayerManager.playVideo(videoUrl, pageUrl)
        
        // 暂停网页内的视频
        pauseWebVideos(tabId)
    }
    
    /**
     * 暂停网页内的所有视频
     */
    private fun pauseWebVideos(tabId: String) {
        val webView = webViews[tabId] ?: return
        
        val js = """
            (function() {
                var videos = document.querySelectorAll('video');
                videos.forEach(function(video) {
                    video.pause();
                });
            })();
        """.trimIndent()
        
        webView.evaluateJavascript(js, null)
    }
    
    /**
     * 隐藏浮窗视频
     */
    fun hideFloatingVideo() {
        videoPlayerManager.stop()
        _state.update { 
            it.copy(
                isFloatingVideoVisible = false,
                floatingVideoUrl = null
            )
        }
    }
    
    /**
     * 设置 PIP 模式
     */
    fun setPipMode(enabled: Boolean) {
        _state.update { it.copy(isPipMode = enabled) }
    }
    
    /**
     * 清除当前 tab 检测到的视频
     */
    fun clearDetectedVideos() {
        val tabId = _state.value.currentTab?.id ?: return
        clearVideosForTab(tabId)
    }
    
    // ==================== 历史记录功能 ====================
    
    /**
     * 显示历史记录页面
     */
    fun showHistory() {
        _state.update { it.copy(showHistory = true, showMenu = false) }
    }
    
    /**
     * 隐藏历史记录页面
     */
    fun hideHistory() {
        _state.update { it.copy(showHistory = false, historySearchQuery = "") }
    }
    
    /**
     * 搜索历史记录
     */
    fun searchHistory(query: String) {
        _state.update { it.copy(historySearchQuery = query) }
        viewModelScope.launch {
            if (query.isBlank()) {
                historyRepository.getAllHistory().collect { history ->
                    _historyList.value = history
                }
            } else {
                historyRepository.searchHistory(query).collect { history ->
                    _historyList.value = history
                }
            }
        }
    }
    
    /**
     * 从历史记录打开 URL
     */
    fun openFromHistory(item: HistoryItem) {
        hideHistory()
        loadUrl(item.url)
    }
    
    /**
     * 删除单条历史记录
     */
    fun deleteHistory(item: HistoryItem) {
        viewModelScope.launch {
            historyRepository.deleteHistory(item)
        }
    }
    
    /**
     * 清空所有历史记录
     */
    fun clearAllHistory() {
        viewModelScope.launch {
            historyRepository.clearAllHistory()
        }
    }
    
    // ==================== 书签功能 ====================
    
    /**
     * 显示书签页面
     */
    fun showBookmarks() {
        _state.update { it.copy(showBookmarks = true, showMenu = false) }
    }
    
    /**
     * 隐藏书签页面
     */
    fun hideBookmarks() {
        _state.update { it.copy(showBookmarks = false, bookmarkSearchQuery = "") }
    }
    
    /**
     * 搜索书签
     */
    fun searchBookmarks(query: String) {
        _state.update { it.copy(bookmarkSearchQuery = query) }
        viewModelScope.launch {
            if (query.isBlank()) {
                bookmarkRepository.getAllBookmarks().collect { bookmarks ->
                    _bookmarkList.value = bookmarks
                }
            } else {
                bookmarkRepository.searchBookmarks(query).collect { bookmarks ->
                    _bookmarkList.value = bookmarks
                }
            }
        }
    }
    
    /**
     * 从书签打开 URL
     */
    fun openFromBookmark(item: BookmarkItem) {
        hideBookmarks()
        loadUrl(item.url)
    }
    
    /**
     * 删除单条书签
     */
    fun deleteBookmark(item: BookmarkItem) {
        viewModelScope.launch {
            bookmarkRepository.deleteBookmark(item)
            // 更新当前页面的收藏状态
            checkCurrentPageBookmarked()
        }
    }
    
    /**
     * 清空所有书签
     */
    fun clearAllBookmarks() {
        viewModelScope.launch {
            bookmarkRepository.clearAllBookmarks()
            _isCurrentPageBookmarked.value = false
        }
    }
    
    /**
     * 切换当前页面的收藏状态
     */
    fun toggleCurrentPageBookmark() {
        val currentTab = _state.value.currentTab ?: return
        val url = currentTab.url
        val title = currentTab.title
        
        viewModelScope.launch {
            val isNowBookmarked = bookmarkRepository.toggleBookmark(url, title)
            _isCurrentPageBookmarked.value = isNowBookmarked
        }
    }
    
    /**
     * 检查当前页面是否已收藏
     */
    fun checkCurrentPageBookmarked() {
        val url = _state.value.currentTab?.url ?: return
        viewModelScope.launch {
            _isCurrentPageBookmarked.value = bookmarkRepository.isBookmarked(url)
        }
    }
    
    override fun onCleared() {
        super.onCleared()
        // 销毁所有 WebView
        webViews.values.forEach { it.destroy() }
        webViews.clear()
        // 释放视频播放器
        videoPlayerManager.release()
    }
}
