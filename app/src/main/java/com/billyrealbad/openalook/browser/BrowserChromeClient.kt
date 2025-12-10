package com.billyrealbad.openalook.browser

import android.graphics.Bitmap
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebView

/**
 * 自定义 WebChromeClient
 * 处理进度、标题、全屏视频等
 */
class BrowserChromeClient(
    private val onProgressChanged: (Int) -> Unit,
    private val onTitleChanged: (String) -> Unit,
    private val onIconReceived: (Bitmap?) -> Unit,
    private val onShowCustomView: (View) -> Unit,
    private val onHideCustomView: () -> Unit
) : WebChromeClient() {
    
    private var customView: View? = null
    private var customViewCallback: CustomViewCallback? = null
    
    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        onProgressChanged(newProgress)
    }
    
    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        title?.let { onTitleChanged(it) }
    }
    
    override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
        super.onReceivedIcon(view, icon)
        onIconReceived(icon)
    }
    
    /**
     * 全屏视频播放
     */
    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        if (customView != null) {
            callback?.onCustomViewHidden()
            return
        }
        
        customView = view
        customViewCallback = callback
        view?.let { onShowCustomView(it) }
    }
    
    override fun onHideCustomView() {
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        onHideCustomView()
    }
    
    /**
     * 控制台日志（调试用）
     */
    override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
        // 可以在这里记录 JS 控制台日志
        return super.onConsoleMessage(consoleMessage)
    }
    
    /**
     * 检查是否正在显示全屏视图
     */
    fun isShowingCustomView(): Boolean = customView != null
    
    /**
     * 隐藏全屏视图
     */
    fun hideCustomView() {
        customViewCallback?.onCustomViewHidden()
        customView = null
        customViewCallback = null
    }
}

