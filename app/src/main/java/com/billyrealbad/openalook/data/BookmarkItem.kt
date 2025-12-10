package com.billyrealbad.openalook.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 书签数据模型
 */
@Entity(tableName = "bookmarks")
data class BookmarkItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun getDomain(): String {
        return try {
            val host = URL(url).host
            host.removePrefix("www.")
        } catch (e: Exception) {
            url
        }
    }

    fun getFormattedDate(): String {
        val sdf = SimpleDateFormat("MM-dd", Locale.getDefault())
        return sdf.format(Date(createdAt))
    }
}

