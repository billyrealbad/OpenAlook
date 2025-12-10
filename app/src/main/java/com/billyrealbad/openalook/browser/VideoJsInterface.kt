package com.billyrealbad.openalook.browser

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.JavascriptInterface

/**
 * JavaScript 接口
 * 用于网页与 Android 通信
 */
class VideoJsInterface(
    private val onVideoDetected: (String) -> Unit
) {
    companion object {
        const val JS_INTERFACE_NAME = "VideoDetector"
        private const val TAG = "VideoJsInterface"
        
        // 可播放的视频格式
        private val PLAYABLE_EXTENSIONS = listOf(".mp4", ".m3u8", ".webm", ".flv", ".mkv")
        
        // 片段格式（需要过滤）
        private val SEGMENT_EXTENSIONS = listOf(".ts", ".m4s", ".aac")
    }
    
    private val detectedUrls = mutableSetOf<String>()
    private val mainHandler = Handler(Looper.getMainLooper())
    
    /**
     * 网页调用此方法报告发现的视频
     */
    @JavascriptInterface
    fun onVideoFound(videoUrl: String) {
        Log.d(TAG, "Video found: $videoUrl")
        
        // 过滤无效 URL
        if (videoUrl.isBlank() || videoUrl.startsWith("data:") || videoUrl.startsWith("blob:")) {
            Log.d(TAG, "Filtered: invalid URL format")
            return
        }
        
        // 过滤片段文件
        val lowerUrl = videoUrl.lowercase()
        if (isSegmentFile(lowerUrl)) {
            Log.d(TAG, "Filtered: segment file")
            return
        }
        
        // 检查是否是可播放的视频
        if (!isPlayableVideo(lowerUrl)) {
            Log.d(TAG, "Filtered: not playable video")
            return
        }
        
        // 避免重复检测
        if (detectedUrls.add(videoUrl)) {
            Log.d(TAG, "New playable video detected: $videoUrl")
            mainHandler.post {
                onVideoDetected(videoUrl)
            }
        }
    }
    
    /**
     * 判断是否是视频片段
     */
    private fun isSegmentFile(url: String): Boolean {
        // 检查扩展名
        if (SEGMENT_EXTENSIONS.any { url.endsWith(it) || url.contains("$it?") }) {
            return true
        }
        
        // 检查常见片段 URL 模式
        if (url.matches(Regex(".*\\d{3,}\\.ts.*"))) { // 001.ts, 0001.ts 等
            return true
        }
        
        if (url.contains("/seg") || url.contains("/segment") || url.contains("/chunk")) {
            return true
        }
        
        return false
    }
    
    /**
     * 判断是否是可播放的视频
     */
    private fun isPlayableVideo(url: String): Boolean {
        return PLAYABLE_EXTENSIONS.any { url.contains(it) }
    }
    
    /**
     * 网页调用此方法报告视频开始播放
     */
    @JavascriptInterface
    fun onVideoPlay(videoUrl: String) {
        Log.d(TAG, "Video playing: $videoUrl")
        onVideoFound(videoUrl)
    }
    
    /**
     * 清除检测记录
     */
    fun clearDetectedUrls() {
        detectedUrls.clear()
    }
    
    /**
     * 获取检测到的视频数量
     */
    fun getDetectedCount(): Int = detectedUrls.size
}
