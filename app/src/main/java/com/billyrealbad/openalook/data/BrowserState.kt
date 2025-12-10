package com.billyrealbad.openalook.data

/**
 * 浏览器全局状态
 */
data class BrowserState(
    val tabs: List<Tab> = listOf(Tab()),
    val currentTabIndex: Int = 0,
    val isAddressBarFocused: Boolean = false,
    val addressBarText: String = "",
    val showTabsOverview: Boolean = false,
    val showMenu: Boolean = false,
    val showHistory: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isAdBlockEnabled: Boolean = true,
    val isPrivacyModeEnabled: Boolean = true,
    val isClearOnExitEnabled: Boolean = false,
    val isBlockThirdPartyCookiesEnabled: Boolean = true,
    val floatingVideoUrl: String? = null,
    val isFloatingVideoVisible: Boolean = false,
    val isPipMode: Boolean = false,
    val historySearchQuery: String = "",
    val showBookmarks: Boolean = false,
    val bookmarkSearchQuery: String = ""
) {
    val currentTab: Tab?
        get() = tabs.getOrNull(currentTabIndex)
    
    val tabCount: Int
        get() = tabs.size
}

/**
 * 浮窗视频状态
 */
data class FloatingVideoState(
    val videoUrl: String = "",
    val isPlaying: Boolean = false,
    val isVisible: Boolean = false,
    val position: Long = 0L,
    val duration: Long = 0L
)

