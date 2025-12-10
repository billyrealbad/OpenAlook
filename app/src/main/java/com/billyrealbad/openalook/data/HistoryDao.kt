package com.billyrealbad.openalook.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * 历史记录数据访问对象
 */
@Dao
interface HistoryDao {
    
    /**
     * 插入历史记录
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryItem): Long
    
    /**
     * 删除单条历史记录
     */
    @Delete
    suspend fun delete(item: HistoryItem)
    
    /**
     * 根据 ID 删除
     */
    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteById(id: Long)
    
    /**
     * 根据 URL 删除
     */
    @Query("DELETE FROM history WHERE url = :url")
    suspend fun deleteByUrl(url: String)
    
    /**
     * 清空所有历史记录
     */
    @Query("DELETE FROM history")
    suspend fun deleteAll()
    
    /**
     * 获取所有历史记录（按时间倒序）
     */
    @Query("SELECT * FROM history ORDER BY visitTime DESC")
    fun getAllHistory(): Flow<List<HistoryItem>>
    
    /**
     * 获取最近的历史记录（限制数量）
     */
    @Query("SELECT * FROM history ORDER BY visitTime DESC LIMIT :limit")
    fun getRecentHistory(limit: Int): Flow<List<HistoryItem>>
    
    /**
     * 搜索历史记录
     */
    @Query("SELECT * FROM history WHERE title LIKE '%' || :query || '%' OR url LIKE '%' || :query || '%' ORDER BY visitTime DESC")
    fun searchHistory(query: String): Flow<List<HistoryItem>>
    
    /**
     * 获取今天的历史记录
     */
    @Query("SELECT * FROM history WHERE visitTime >= :startOfDay ORDER BY visitTime DESC")
    fun getTodayHistory(startOfDay: Long): Flow<List<HistoryItem>>
    
    /**
     * 检查 URL 是否存在（去重用）
     */
    @Query("SELECT * FROM history WHERE url = :url ORDER BY visitTime DESC LIMIT 1")
    suspend fun getByUrl(url: String): HistoryItem?
    
    /**
     * 更新访问时间（用于去重时更新时间）
     */
    @Query("UPDATE history SET visitTime = :visitTime, title = :title WHERE id = :id")
    suspend fun updateVisitTime(id: Long, visitTime: Long, title: String)
    
    /**
     * 获取历史记录数量
     */
    @Query("SELECT COUNT(*) FROM history")
    suspend fun getCount(): Int
    
    /**
     * 删除指定时间之前的历史记录
     */
    @Query("DELETE FROM history WHERE visitTime < :beforeTime")
    suspend fun deleteOlderThan(beforeTime: Long)
}

