package com.billyrealbad.openalook.browser

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.billyrealbad.openalook.adblock.AdBlocker
import com.billyrealbad.openalook.privacy.PrivacyProtector
import java.io.ByteArrayInputStream

/**
 * 自定义 WebViewClient
 * 处理页面加载、广告拦截、隐私保护、视频检测等
 */
class BrowserWebViewClient(
    private val adBlocker: AdBlocker,
    private val privacyProtector: PrivacyProtector? = null,
    private val onPageStarted: (String, String?) -> Unit,
    private val onPageFinished: (String, String) -> Unit,
    private val onProgressChanged: (Int) -> Unit,
    private val onVideoUrlDetected: ((String) -> Unit)? = null
) : WebViewClient() {
    
    companion object {
        private const val TAG = "BrowserWebViewClient"
        
        // 可直接播放的视频格式（不包括 .ts 片段）
        private val PLAYABLE_VIDEO_EXTENSIONS = listOf(
            ".mp4", ".m3u8", ".webm", ".mkv", ".flv", ".mov", ".3gp"
        )
        
        // 需要过滤的片段格式
        private val SEGMENT_EXTENSIONS = listOf(
            ".ts", ".m4s", ".aac", ".m4a"
        )
    }
    
    // 已检测到的视频 URL（避免重复）
    private val detectedVideoUrls = mutableSetOf<String>()
    
    // 空响应，用于拦截广告
    private val emptyResponse by lazy {
        WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }
    
    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val url = request?.url?.toString() ?: return super.shouldInterceptRequest(view, request)
        
        // 广告拦截
        if (adBlocker.shouldBlock(url)) {
            return emptyResponse
        }
        
        // 隐私保护 - 追踪器拦截
        if (privacyProtector?.isTracker(url) == true) {
            Log.d(TAG, "Tracker blocked: $url")
            return emptyResponse
        }
        
        // 视频检测（只检测可播放的完整视频，不检测片段）
        if (isPlayableVideoUrl(url) && !isVideoSegment(url)) {
            val cleanUrl = cleanVideoUrl(url)
            if (cleanUrl !in detectedVideoUrls) {
                detectedVideoUrls.add(cleanUrl)
                Log.d(TAG, "Playable video detected: $cleanUrl")
                onVideoUrlDetected?.invoke(cleanUrl)
            }
        }
        
        return super.shouldInterceptRequest(view, request)
    }
    
    /**
     * 判断是否是可播放的视频 URL（完整视频，不是片段）
     */
    private fun isPlayableVideoUrl(url: String): Boolean {
        val lowerUrl = url.lowercase()
        return PLAYABLE_VIDEO_EXTENSIONS.any { ext ->
            lowerUrl.contains(ext)
        }
    }
    
    /**
     * 判断是否是视频片段（ts, m4s 等）
     */
    private fun isVideoSegment(url: String): Boolean {
        val lowerUrl = url.lowercase()
        
        // 明确是片段的扩展名
        if (SEGMENT_EXTENSIONS.any { lowerUrl.endsWith(it) || lowerUrl.contains("$it?") }) {
            return true
        }
        
        // URL 中包含片段标识
        if (lowerUrl.contains("/seg") || 
            lowerUrl.contains("/segment") ||
            lowerUrl.contains("/chunk") ||
            lowerUrl.matches(Regex(".*\\d{3,}\\.ts.*"))) { // 如 001.ts, 0001.ts
            return true
        }
        
        return false
    }
    
    /**
     * 清理视频 URL（移除不必要的参数）
     */
    private fun cleanVideoUrl(url: String): String {
        // 保留原始 URL，因为有些参数是鉴权必需的
        return url
    }
    
    /**
     * 清除检测记录（切换页面时调用）
     */
    fun clearDetectedVideos() {
        detectedVideoUrls.clear()
    }
    
    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        // 页面开始加载时清除之前检测到的视频
        detectedVideoUrls.clear()
        url?.let { 
            onPageStarted(it, view?.title)
        }
        
        // 注入隐私保护脚本（需要尽早注入）
        view?.let { privacyProtector?.injectProtectionScripts(it) }
    }
    
    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        url?.let {
            onPageFinished(it, view?.title ?: "")
            
            // 注入广告隐藏 CSS
            if (adBlocker.isEnabled) {
                injectAdBlockCss(view)
            }
            
            // 注入视频检测脚本
            injectVideoDetector(view)
        }
    }
    
    /**
     * 注入广告隐藏 CSS
     */
    private fun injectAdBlockCss(webView: WebView?) {
        val css = adBlocker.getAdHidingCss()
            .replace("\n", "")
            .replace("\"", "\\\"")
        
        val script = """
            (function() {
                var style = document.createElement('style');
                style.type = 'text/css';
                style.innerHTML = "$css";
                document.head.appendChild(style);
            })();
        """.trimIndent()
        
        webView?.evaluateJavascript(script, null)
    }
    
    /**
     * 注入视频检测脚本
     * 检测 video 标签的 src，但只报告可播放的完整视频
     */
    private fun injectVideoDetector(webView: WebView?) {
        val script = """
            (function() {
                console.log('[VideoDetector] Script injected');
                
                // 判断是否是可播放的视频 URL
                function isPlayableVideo(url) {
                    if (!url || url.length === 0) return false;
                    var lower = url.toLowerCase();
                    // 只接受 mp4, m3u8, webm 等，排除 ts 片段
                    if (lower.indexOf('.ts') !== -1 && lower.indexOf('.m3u8') === -1) return false;
                    if (lower.indexOf('.m4s') !== -1) return false;
                    return lower.indexOf('.mp4') !== -1 || 
                           lower.indexOf('.m3u8') !== -1 || 
                           lower.indexOf('.webm') !== -1 ||
                           lower.indexOf('.flv') !== -1;
                }
                
                // 检测视频元素
                function detectVideo(video) {
                    if (!video) return;
                    
                    // 检查 video.src
                    if (video.src && isPlayableVideo(video.src)) {
                        console.log('[VideoDetector] Found video.src:', video.src);
                        window.VideoDetector && window.VideoDetector.onVideoFound(video.src);
                    }
                    
                    // 检查 video.currentSrc
                    if (video.currentSrc && video.currentSrc !== video.src && isPlayableVideo(video.currentSrc)) {
                        console.log('[VideoDetector] Found video.currentSrc:', video.currentSrc);
                        window.VideoDetector && window.VideoDetector.onVideoFound(video.currentSrc);
                    }
                    
                    // 检查 source 标签
                    var sources = video.querySelectorAll('source');
                    sources.forEach(function(source) {
                        if (source.src && isPlayableVideo(source.src)) {
                            console.log('[VideoDetector] Found source.src:', source.src);
                            window.VideoDetector && window.VideoDetector.onVideoFound(source.src);
                        }
                    });
                }
                
                // 扫描所有视频
                function scanVideos() {
                    var videos = document.querySelectorAll('video');
                    videos.forEach(detectVideo);
                }
                
                // 初始扫描
                scanVideos();
                
                // 定期扫描
                setInterval(scanVideos, 3000);
                
                // 监听 DOM 变化
                var observer = new MutationObserver(function(mutations) {
                    mutations.forEach(function(mutation) {
                        mutation.addedNodes.forEach(function(node) {
                            if (node.nodeName === 'VIDEO') {
                                detectVideo(node);
                            }
                            if (node.querySelectorAll) {
                                node.querySelectorAll('video').forEach(detectVideo);
                            }
                        });
                    });
                });
                
                if (document.body) {
                    observer.observe(document.body, { childList: true, subtree: true });
                }
                
                // 监听视频播放事件
                document.addEventListener('play', function(e) {
                    if (e.target.nodeName === 'VIDEO') {
                        detectVideo(e.target);
                    }
                }, true);
                
                // Hook XHR 只检测 m3u8 主文件
                var originalOpen = XMLHttpRequest.prototype.open;
                XMLHttpRequest.prototype.open = function(method, url) {
                    if (url && typeof url === 'string' && isPlayableVideo(url)) {
                        console.log('[VideoDetector] XHR video:', url);
                        window.VideoDetector && window.VideoDetector.onVideoFound(url);
                    }
                    return originalOpen.apply(this, arguments);
                };
                
                // Hook fetch 只检测 m3u8 主文件
                var originalFetch = window.fetch;
                window.fetch = function(url, options) {
                    if (url && typeof url === 'string' && isPlayableVideo(url)) {
                        console.log('[VideoDetector] Fetch video:', url);
                        window.VideoDetector && window.VideoDetector.onVideoFound(url);
                    }
                    return originalFetch.apply(this, arguments);
                };
                
                console.log('[VideoDetector] Setup complete');
            })();
        """.trimIndent()
        
        webView?.evaluateJavascript(script, null)
    }
    
    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val url = request?.url?.toString() ?: return false
        
        // 处理特殊协议
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return true
        }
        
        return false
    }
}
