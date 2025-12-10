package com.billyrealbad.openalook.ui.theme

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing

/**
 * 统一的动画配置
 * 确保全局动画效果一致
 */
object AppAnimation {
    
    // ==================== 动画时长 ====================
    
    /** 快速动画 - 用于小元素的显示/隐藏 */
    const val DURATION_FAST = 150
    
    /** 标准动画 - 用于一般的过渡效果 */
    const val DURATION_NORMAL = 200
    
    /** 慢速动画 - 用于大面积的页面切换 */
    const val DURATION_SLOW = 300
    
    /** 退出动画时长（比进入稍快） */
    const val DURATION_EXIT_FAST = 100
    const val DURATION_EXIT_NORMAL = 150
    
    // ==================== 进入动画 ====================
    
    /** 淡入 */
    val fadeIn: EnterTransition
        get() = fadeIn(tween(DURATION_FAST, easing = LinearOutSlowInEasing))
    
    /** 淡入 + 从下方滑入（用于底部弹窗） */
    val slideInFromBottom: EnterTransition
        get() = fadeIn(tween(DURATION_NORMAL, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(DURATION_NORMAL, easing = FastOutSlowInEasing)) { it / 4 }
    
    /** 淡入 + 从上方滑入（用于顶部弹窗） */
    val slideInFromTop: EnterTransition
        get() = fadeIn(tween(DURATION_NORMAL, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(DURATION_NORMAL, easing = FastOutSlowInEasing)) { -it / 4 }
    
    /** 展开 + 淡入（用于列表展开） */
    val expandIn: EnterTransition
        get() = expandVertically(tween(DURATION_NORMAL, easing = FastOutSlowInEasing)) +
                fadeIn(tween(DURATION_NORMAL, easing = FastOutSlowInEasing))
    
    // ==================== 退出动画 ====================
    
    /** 淡出 */
    val fadeOut: ExitTransition
        get() = fadeOut(tween(DURATION_EXIT_FAST, easing = FastOutSlowInEasing))
    
    /** 淡出 + 向下滑出（用于底部弹窗） */
    val slideOutToBottom: ExitTransition
        get() = fadeOut(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing)) { it / 4 }
    
    /** 淡出 + 向上滑出（用于顶部弹窗） */
    val slideOutToTop: ExitTransition
        get() = fadeOut(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing)) { -it / 4 }
    
    /** 收缩 + 淡出（用于列表收起） */
    val shrinkOut: ExitTransition
        get() = shrinkVertically(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing)) +
                fadeOut(tween(DURATION_EXIT_NORMAL, easing = FastOutSlowInEasing))
    
    // ==================== tween 配置（供 animateXxxAsState 使用） ====================
    
    /** 快速 tween */
    fun <T> tweenFast() = tween<T>(DURATION_FAST, easing = FastOutSlowInEasing)
    
    /** 标准 tween */
    fun <T> tweenNormal() = tween<T>(DURATION_NORMAL, easing = FastOutSlowInEasing)
    
    /** 慢速 tween */
    fun <T> tweenSlow() = tween<T>(DURATION_SLOW, easing = FastOutSlowInEasing)
}

