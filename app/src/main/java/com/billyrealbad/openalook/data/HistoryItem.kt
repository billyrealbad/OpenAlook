package com.billyrealbad.openalook.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 历史记录数据模型
 */
@Entity(tableName = "history")
data class HistoryItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val url: String,
    val title: String,
    val favicon: String? = null,
    val visitTime: Long = System.currentTimeMillis()
) {
    /**
     * 获取域名
     */
    fun getDomain(): String {
        return try {
            val uri = android.net.Uri.parse(url)
            uri.host ?: url
        } catch (e: Exception) {
            url
        }
    }
    
    /**
     * 格式化时间显示
     */
    fun getFormattedTime(): String {
        val now = System.currentTimeMillis()
        val diff = now - visitTime
        
        val seconds = diff / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        val days = hours / 24
        
        return when {
            days > 0 -> "${days}天前"
            hours > 0 -> "${hours}小时前"
            minutes > 0 -> "${minutes}分钟前"
            else -> "刚刚"
        }
    }
    
    /**
     * 获取日期分组标签
     */
    fun getDateGroup(): String {
        val now = System.currentTimeMillis()
        val diff = now - visitTime
        val days = diff / (24 * 60 * 60 * 1000)
        
        return when {
            days == 0L -> "今天"
            days == 1L -> "昨天"
            days < 7 -> "本周"
            days < 30 -> "本月"
            else -> "更早"
        }
    }
}

