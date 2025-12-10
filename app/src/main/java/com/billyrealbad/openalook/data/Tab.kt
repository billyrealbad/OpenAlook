package com.billyrealbad.openalook.data

import android.graphics.Bitmap
import java.util.UUID

/**
 * 标签页数据模型
 * WebView 引用现在由 ViewModel 统一管理
 */
data class Tab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "https://www.google.com",
    val title: String = "新标签页",
    val favicon: String? = null,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val snapshot: Bitmap? = null  // 网页快照
)
