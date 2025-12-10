package com.billyrealbad.openalook.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * 历史记录仓库
 * 封装数据访问逻辑
 */
class HistoryRepository private constructor(context: Context) {
    
    private val historyDao = AppDatabase.getInstance(context).historyDao()
    
    companion object {
        @Volatile
        private var INSTANCE: HistoryRepository? = null
        
        // 最大历史记录数量（超过后自动清理旧记录）
        private const val MAX_HISTORY_COUNT = 5000
        
        // 历史记录保留天数
        private const val HISTORY_RETENTION_DAYS = 90L
        
        fun getInstance(context: Context): HistoryRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: HistoryRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
    
    /**
     * 添加历史记录
     * 如果 URL 已存在，只更新访问时间
     */
    suspend fun addHistory(url: String, title: String, favicon: String? = null) {
        withContext(Dispatchers.IO) {
            // 跳过一些不需要记录的 URL
            if (shouldSkipUrl(url)) return@withContext
            
            val existingItem = historyDao.getByUrl(url)
            if (existingItem != null) {
                // URL 已存在，更新访问时间和标题
                historyDao.updateVisitTime(existingItem.id, System.currentTimeMillis(), title)
            } else {
                // 插入新记录
                historyDao.insert(
                    HistoryItem(
                        url = url,
                        title = title.ifBlank { url },
                        favicon = favicon
                    )
                )
                
                // 检查是否需要清理旧记录
                cleanupIfNeeded()
            }
        }
    }
    
    /**
     * 检查是否应该跳过记录该 URL
     */
    private fun shouldSkipUrl(url: String): Boolean {
        val skipPatterns = listOf(
            "about:blank",
            "chrome://",
            "file://",
            "data:",
            "javascript:"
        )
        return skipPatterns.any { url.startsWith(it) }
    }
    
    /**
     * 清理过期的历史记录
     */
    private suspend fun cleanupIfNeeded() {
        val count = historyDao.getCount()
        if (count > MAX_HISTORY_COUNT) {
            // 删除超过保留天数的记录
            val cutoffTime = System.currentTimeMillis() - (HISTORY_RETENTION_DAYS * 24 * 60 * 60 * 1000)
            historyDao.deleteOlderThan(cutoffTime)
        }
    }
    
    /**
     * 获取所有历史记录
     */
    fun getAllHistory(): Flow<List<HistoryItem>> {
        return historyDao.getAllHistory()
    }
    
    /**
     * 获取最近的历史记录
     */
    fun getRecentHistory(limit: Int = 100): Flow<List<HistoryItem>> {
        return historyDao.getRecentHistory(limit)
    }
    
    /**
     * 搜索历史记录
     */
    fun searchHistory(query: String): Flow<List<HistoryItem>> {
        return historyDao.searchHistory(query)
    }
    
    /**
     * 删除单条历史记录
     */
    suspend fun deleteHistory(item: HistoryItem) {
        withContext(Dispatchers.IO) {
            historyDao.delete(item)
        }
    }
    
    /**
     * 根据 ID 删除
     */
    suspend fun deleteHistoryById(id: Long) {
        withContext(Dispatchers.IO) {
            historyDao.deleteById(id)
        }
    }
    
    /**
     * 清空所有历史记录
     */
    suspend fun clearAllHistory() {
        withContext(Dispatchers.IO) {
            historyDao.deleteAll()
        }
    }
    
    /**
     * 获取历史记录数量
     */
    suspend fun getHistoryCount(): Int {
        return withContext(Dispatchers.IO) {
            historyDao.getCount()
        }
    }
}

