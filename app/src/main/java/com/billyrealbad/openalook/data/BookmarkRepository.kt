package com.billyrealbad.openalook.data

import android.app.Application
import kotlinx.coroutines.flow.Flow

/**
 * 书签仓库
 */
class BookmarkRepository(application: Application) {
    
    private val bookmarkDao: BookmarkDao
    
    init {
        val database = AppDatabase.getInstance(application)
        bookmarkDao = database.bookmarkDao()
    }
    
    fun getAllBookmarks(): Flow<List<BookmarkItem>> = bookmarkDao.getAllBookmarks()
    
    fun searchBookmarks(query: String): Flow<List<BookmarkItem>> = bookmarkDao.searchBookmarks(query)
    
    suspend fun addBookmark(bookmark: BookmarkItem) {
        bookmarkDao.insertBookmark(bookmark)
    }
    
    suspend fun deleteBookmark(bookmark: BookmarkItem) {
        bookmarkDao.deleteBookmark(bookmark)
    }
    
    suspend fun clearAllBookmarks() {
        bookmarkDao.clearAllBookmarks()
    }
    
    suspend fun isBookmarked(url: String): Boolean {
        return bookmarkDao.isBookmarked(url)
    }
    
    suspend fun toggleBookmark(url: String, title: String): Boolean {
        val isCurrentlyBookmarked = bookmarkDao.isBookmarked(url)
        if (isCurrentlyBookmarked) {
            bookmarkDao.deleteByUrl(url)
        } else {
            bookmarkDao.insertBookmark(BookmarkItem(url = url, title = title))
        }
        return !isCurrentlyBookmarked
    }
}

