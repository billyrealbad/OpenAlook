package com.billyrealbad.openalook.video

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 视频播放器管理器
 * 独立管理 ExoPlayer，不受 UI 组件生命周期影响
 */
@OptIn(UnstableApi::class)
class VideoPlayerManager(context: Context) {
    
    companion object {
        private const val TAG = "VideoPlayerManager"
        
        @Volatile
        private var instance: VideoPlayerManager? = null
        
        fun getInstance(context: Context): VideoPlayerManager {
            return instance ?: synchronized(this) {
                instance ?: VideoPlayerManager(context.applicationContext).also { instance = it }
            }
        }
    }
    
    // 播放状态
    data class PlayerState(
        val isPlaying: Boolean = false,
        val isLoading: Boolean = false,
        val hasError: Boolean = false,
        val errorMessage: String = "",
        val videoUrl: String = "",
        val pageUrl: String = ""
    )
    
    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()
    
    private var exoPlayer: ExoPlayer? = null
    private var httpDataSourceFactory: DefaultHttpDataSource.Factory? = null
    private val appContext = context.applicationContext
    
    /**
     * 获取 ExoPlayer 实例
     */
    fun getPlayer(): ExoPlayer? = exoPlayer
    
    /**
     * 播放视频
     */
    fun playVideo(videoUrl: String, pageUrl: String = "") {
        Log.d(TAG, "playVideo: $videoUrl, pageUrl: $pageUrl")
        
        if (videoUrl.isBlank()) return
        
        // 计算 Referer
        val referer = try {
            val uri = Uri.parse(if (pageUrl.isNotBlank()) pageUrl else videoUrl)
            "${uri.scheme}://${uri.host}/"
        } catch (e: Exception) { "" }
        
        // 创建/更新 DataSource
        httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to referer,
                    "Origin" to referer.trimEnd('/'),
                    "Accept" to "*/*",
                    "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8"
                )
            )
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
            .setAllowCrossProtocolRedirects(true)
        
        // 创建或复用 ExoPlayer
        if (exoPlayer == null) {
            exoPlayer = ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(DefaultMediaSourceFactory(httpDataSourceFactory!!))
                .build().apply {
                    playWhenReady = true
                    repeatMode = Player.REPEAT_MODE_OFF
                    addListener(playerListener)
                }
        }
        
        // 更新状态
        _playerState.value = PlayerState(
            isLoading = true,
            videoUrl = videoUrl,
            pageUrl = pageUrl
        )
        
        try {
            val mediaItem = MediaItem.Builder().setUri(videoUrl).build()
            
            val mediaSource = if (videoUrl.lowercase().contains(".m3u8")) {
                HlsMediaSource.Factory(httpDataSourceFactory!!).createMediaSource(mediaItem)
            } else {
                ProgressiveMediaSource.Factory(httpDataSourceFactory!!).createMediaSource(mediaItem)
            }
            
            exoPlayer?.setMediaSource(mediaSource)
            exoPlayer?.prepare()
            exoPlayer?.play()
            
        } catch (e: Exception) {
            Log.e(TAG, "Error loading video", e)
            _playerState.value = _playerState.value.copy(
                hasError = true,
                isLoading = false,
                errorMessage = e.message ?: "加载失败"
            )
        }
    }
    
    /**
     * 暂停
     */
    fun pause() {
        exoPlayer?.pause()
    }
    
    /**
     * 继续播放
     */
    fun play() {
        exoPlayer?.play()
    }
    
    /**
     * 切换播放/暂停
     */
    fun togglePlayPause() {
        exoPlayer?.let {
            if (it.isPlaying) it.pause() else it.play()
        }
    }
    
    /**
     * 停止播放
     */
    fun stop() {
        exoPlayer?.stop()
        _playerState.value = PlayerState()
    }
    
    /**
     * 重试播放
     */
    fun retry() {
        val state = _playerState.value
        if (state.videoUrl.isNotBlank()) {
            _playerState.value = state.copy(hasError = false, isLoading = true)
            exoPlayer?.prepare()
            exoPlayer?.play()
        }
    }
    
    /**
     * 释放资源
     */
    fun release() {
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.release()
        exoPlayer = null
        _playerState.value = PlayerState()
    }
    
    /**
     * 播放器监听器
     */
    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.value = _playerState.value.copy(isPlaying = isPlaying)
        }
        
        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _playerState.value = _playerState.value.copy(isLoading = true)
                }
                Player.STATE_READY -> {
                    _playerState.value = _playerState.value.copy(isLoading = false, hasError = false)
                }
                Player.STATE_ENDED -> {
                    _playerState.value = _playerState.value.copy(isLoading = false)
                }
                Player.STATE_IDLE -> {}
            }
        }
        
        override fun onPlayerError(error: PlaybackException) {
            Log.e(TAG, "Player error: ${error.message}", error)
            val errorMsg = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED -> "网络连接失败"
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "连接超时"
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "服务器拒绝访问"
                else -> "播放失败"
            }
            _playerState.value = _playerState.value.copy(
                hasError = true,
                isLoading = false,
                errorMessage = errorMsg
            )
        }
    }
}

