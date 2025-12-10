package com.billyrealbad.openalook

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import com.billyrealbad.openalook.privacy.PrivacyProtector
import com.billyrealbad.openalook.ui.BrowserScreen
import com.billyrealbad.openalook.ui.theme.OpenAlookTheme

/**
 * OpenAlook 浏览器主 Activity
 */
class MainActivity : ComponentActivity() {
    
    private lateinit var viewModel: BrowserViewModel
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 保持 edge-to-edge 模式
        WindowCompat.setDecorFitsSystemWindows(window, false)
        
        // 初始化 ViewModel
        viewModel = ViewModelProvider(this)[BrowserViewModel::class.java]
        
        setContent {
            val darkTheme = isSystemInDarkTheme()
            
            // 根据主题设置状态栏样式
            SetupSystemBars(darkTheme)
            
            // 主题自动跟随系统暗黑模式
            OpenAlookTheme(darkTheme = darkTheme) {
                BrowserScreen(
                    viewModel = viewModel,
                    onEnterPip = { enterPipMode() }
                )
            }
        }
        
        // 处理外部链接
        handleIntent()
    }
    
    /**
     * 设置系统栏样式
     */
    @Composable
    private fun SetupSystemBars(darkTheme: Boolean) {
        val statusBarColor = if (darkTheme) Color(0xFF1C1B1F) else Color(0xFFFFFBFE)
        val navigationBarColor = if (darkTheme) Color(0xFF1C1B1F) else Color(0xFFFFFBFE)
        
        SideEffect {
            // 设置状态栏和导航栏颜色
            window.statusBarColor = statusBarColor.toArgb()
            window.navigationBarColor = navigationBarColor.toArgb()
            
            // 设置状态栏图标颜色
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    
    /**
     * 处理外部链接 Intent
     */
    private fun handleIntent() {
        intent?.data?.toString()?.let { url ->
            if (url.startsWith("http://") || url.startsWith("https://")) {
                viewModel.loadUrl(url)
            }
        }
    }
    
    /**
     * 进入画中画模式
     */
    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            
            try {
                enterPictureInPictureMode(params)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    /**
     * 用户按 Home 键时，如果正在播放视频则进入 PIP
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        
        // 如果浮窗视频正在播放，进入 PIP 模式
        if (viewModel.state.value.isFloatingVideoVisible) {
            enterPipMode()
        }
    }
    
    /**
     * PIP 模式状态变化
     */
    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        viewModel.setPipMode(isInPictureInPictureMode)
    }
    
    /**
     * 返回键处理
     */
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            // 如果显示菜单，先关闭菜单
            viewModel.state.value.showMenu -> {
                viewModel.hideMenu()
            }
            // 如果显示标签页概览，先关闭
            viewModel.state.value.showTabsOverview -> {
                viewModel.hideTabsOverview()
            }
            // 如果浮窗视频正在显示，先关闭
            viewModel.state.value.isFloatingVideoVisible -> {
                viewModel.hideFloatingVideo()
            }
            // 如果网页可以返回，执行返回
            viewModel.goBack() -> {
                // 已经在 goBack() 中处理了
            }
            // 否则默认行为
            else -> {
                @Suppress("DEPRECATION")
                super.onBackPressed()
            }
        }
    }
    
    /**
     * Activity 销毁时，如果启用了退出清理则清理数据
     */
    override fun onDestroy() {
        super.onDestroy()
        
        // 检查是否启用了退出时清理数据
        if (isFinishing) {
            PrivacyProtector.getInstance(this).clearDataOnExitIfEnabled()
        }
    }
}
