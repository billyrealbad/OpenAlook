package com.billyrealbad.openalook.adblock

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 增强版广告拦截器
 * 参考 FOSS Browser 实现，支持：
 * - 从远程下载 hosts 文件（默认 Steven Black）
 * - 自动更新（每天/每周）
 * - 自定义 hosts URL
 * - EasyList 格式规则
 * - CSS 注入隐藏广告元素
 */
class AdBlocker private constructor(private val context: Context) {
    
    companion object {
        private const val TAG = "AdBlocker"
        
        // 默认 hosts 文件 URL (Steven Black hosts)
        const val DEFAULT_HOSTS_URL = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
        
        // 文件名
        private const val HOSTS_FILE_NAME = "adblock_hosts.txt"
        private const val CUSTOM_RULES_FILE = "adblock_custom_rules.txt"
        
        // DataStore keys
        private val KEY_ENABLED = booleanPreferencesKey("adblock_enabled")
        private val KEY_LAST_UPDATE = longPreferencesKey("adblock_last_update")
        private val KEY_HOSTS_URL = stringPreferencesKey("adblock_hosts_url")
        private val KEY_UPDATE_INTERVAL = longPreferencesKey("adblock_update_interval")
        private val KEY_HOSTS_DATE = stringPreferencesKey("adblock_hosts_date")
        
        // 更新间隔
        const val UPDATE_INTERVAL_DAILY = 24 * 60 * 60 * 1000L  // 1天
        const val UPDATE_INTERVAL_WEEKLY = 7 * 24 * 60 * 60 * 1000L  // 7天
        
        @Volatile
        private var instance: AdBlocker? = null
        
        fun getInstance(context: Context): AdBlocker {
            return instance ?: synchronized(this) {
                instance ?: AdBlocker(context.applicationContext).also { instance = it }
            }
        }
    }
    
    // DataStore
    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "adblock_settings")
    
    // 使用 ConcurrentHashMap 保证线程安全
    private val blockedHosts = ConcurrentHashMap.newKeySet<String>()
    
    // 白名单域名
    private val whitelistDomains = mutableSetOf<String>()
    
    // 协程作用域
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // 状态流
    private val _stats = MutableStateFlow(AdBlockStats())
    val stats: StateFlow<AdBlockStats> = _stats.asStateFlow()
    
    // 状态
    var isEnabled: Boolean = true
        private set
    
    private var _isLoading: Boolean = false
    val isLoading: Boolean get() = _isLoading
    
    private var _hostsDate: String = ""
    val hostsDate: String get() = _hostsDate
    
    init {
        // 初始化
        scope.launch {
            loadSettings()
            loadHosts()
            checkAndUpdate()
            updateStats()
        }
    }
    
    /**
     * 加载设置
     */
    private suspend fun loadSettings() {
        context.dataStore.data.first().let { prefs ->
            isEnabled = prefs[KEY_ENABLED] ?: true
            _hostsDate = prefs[KEY_HOSTS_DATE] ?: ""
        }
    }
    
    /**
     * 加载 hosts 文件
     */
    private suspend fun loadHosts() {
        _isLoading = true
        
        try {
            val hostsFile = File(context.filesDir, HOSTS_FILE_NAME)
            
            if (!hostsFile.exists()) {
                // 首次运行，复制内置 hosts 并尝试下载最新
                copyDefaultHosts()
                // 异步下载最新规则
                scope.launch { downloadHosts() }
            }
            
            // 加载 hosts 文件
            if (hostsFile.exists()) {
                withContext(Dispatchers.IO) {
                    hostsFile.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            parseLine(line)
                        }
                    }
                }
                Log.d(TAG, "Loaded ${blockedHosts.size} blocked hosts")
            }
            
            // 加载自定义规则
            loadCustomRules()
            
        } catch (e: Exception) {
            Log.e(TAG, "Error loading hosts", e)
        } finally {
            _isLoading = false
            updateStats()
        }
    }
    
    /**
     * 加载自定义规则
     */
    private fun loadCustomRules() {
        try {
            val customFile = File(context.filesDir, CUSTOM_RULES_FILE)
            if (customFile.exists()) {
                customFile.bufferedReader().useLines { lines ->
                    lines.forEach { parseLine(it) }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading custom rules", e)
        }
    }
    
    /**
     * 解析 hosts 文件行
     */
    private fun parseLine(line: String) {
        val trimmed = line.trim()
        
        // 跳过注释和空行
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            // 检查是否是日期行
            if (trimmed.contains("Date:")) {
                _hostsDate = trimmed.substringAfter("Date:").trim()
            }
            return
        }
        
        // 处理 hosts 格式: 0.0.0.0 domain.com 或 127.0.0.1 domain.com
        val parts = trimmed.split(Regex("\\s+"))
        if (parts.size >= 2) {
            val ip = parts[0]
            if (ip == "0.0.0.0" || ip == "127.0.0.1") {
                val domain = parts[1].lowercase()
                if (domain != "localhost" && domain.isNotEmpty() && domain != "local") {
                    blockedHosts.add(domain)
                }
            }
        } else if (!trimmed.contains(" ") && trimmed.contains(".")) {
            // 纯域名格式
            blockedHosts.add(trimmed.lowercase())
        }
    }
    
    /**
     * 复制默认 hosts（内置的基础规则）
     */
    private suspend fun copyDefaultHosts() {
        try {
            val assetManager = context.assets
            val files = assetManager.list("") ?: emptyArray()
            
            if (files.contains("hosts.txt")) {
                withContext(Dispatchers.IO) {
                    assetManager.open("hosts.txt").use { input ->
                        File(context.filesDir, HOSTS_FILE_NAME).outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
                Log.d(TAG, "Copied default hosts from assets")
            } else {
                // 如果没有内置 hosts，创建一个基础的
                createBasicHosts()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error copying default hosts", e)
            createBasicHosts()
        }
    }
    
    /**
     * 创建空的 hosts 文件（仅作为 assets 复制失败时的备用）
     * 实际规则从 assets/hosts.txt 复制或从网络下载
     */
    private fun createBasicHosts() {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val placeholder = """
            # OpenAlook AdBlock Hosts
            # Date: ${dateFormat.format(Date())}
            # 请等待自动下载完整规则，或检查网络连接
        """.trimIndent()
        
        File(context.filesDir, HOSTS_FILE_NAME).writeText(placeholder)
        _hostsDate = dateFormat.format(Date())
    }
    
    /**
     * 检查并更新 hosts
     * 默认每周自动更新一次
     */
    private suspend fun checkAndUpdate() {
        val prefs = context.dataStore.data.first()
        val lastUpdate = prefs[KEY_LAST_UPDATE] ?: 0L
        val updateInterval = prefs[KEY_UPDATE_INTERVAL] ?: UPDATE_INTERVAL_WEEKLY  // 默认每周更新
        val currentTime = System.currentTimeMillis()
        
        // 检查是否需要更新
        if (currentTime - lastUpdate > updateInterval || _hostsDate.isEmpty()) {
            Log.d(TAG, "Hosts need update, last update: ${Date(lastUpdate)}")
            downloadHosts()
        }
    }
    
    /**
     * 异步下载 hosts 文件
     */
    fun downloadHostsAsync() {
        scope.launch {
            downloadHosts()
        }
    }
    
    /**
     * 下载 hosts 文件
     */
    suspend fun downloadHosts(): Boolean {
        val prefs = context.dataStore.data.first()
        val hostsUrl = prefs[KEY_HOSTS_URL] ?: DEFAULT_HOSTS_URL
        
        Log.d(TAG, "Downloading hosts from: $hostsUrl")
        _isLoading = true
        updateStats()
        
        return try {
            val success = withContext(Dispatchers.IO) {
                downloadHostsInternal(hostsUrl)
            }
            
            if (success) {
                // 更新最后更新时间
                context.dataStore.edit { prefs ->
                    prefs[KEY_LAST_UPDATE] = System.currentTimeMillis()
                    prefs[KEY_HOSTS_DATE] = _hostsDate
                }
                
                // 重新加载 hosts
                blockedHosts.clear()
                loadHosts()
                
                Log.d(TAG, "Hosts updated successfully, total: ${blockedHosts.size}")
            }
            
            success
        } catch (e: Exception) {
            Log.e(TAG, "Error downloading hosts", e)
            false
        } finally {
            _isLoading = false
            updateStats()
        }
    }
    
    /**
     * 实际下载逻辑
     */
    private fun downloadHostsInternal(urlString: String): Boolean {
        var connection: HttpURLConnection? = null
        
        return try {
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.requestMethod = "GET"
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val tempFile = File(context.filesDir, "hosts_temp.txt")
                val hostsFile = File(context.filesDir, HOSTS_FILE_NAME)
                
                // 下载到临时文件
                connection.inputStream.buffered().use { input ->
                    tempFile.outputStream().buffered().use { output ->
                        input.copyTo(output)
                    }
                }
                
                // 验证下载的文件
                if (tempFile.length() > 1000) {  // 至少 1KB
                    // 替换旧文件
                    if (hostsFile.exists()) hostsFile.delete()
                    tempFile.renameTo(hostsFile)
                    
                    // 提取日期信息
                    hostsFile.bufferedReader().useLines { lines ->
                        lines.take(50).forEach { line ->
                            if (line.contains("Date:")) {
                                _hostsDate = line.substringAfter("Date:").trim()
                            }
                        }
                    }
                    
                    Log.d(TAG, "Downloaded hosts from $urlString, size: ${hostsFile.length()}")
                    true
                } else {
                    tempFile.delete()
                    Log.w(TAG, "Downloaded file too small from $urlString")
                    false
                }
            } else {
                Log.w(TAG, "HTTP error ${connection.responseCode} from $urlString")
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Download failed from $urlString", e)
            false
        } finally {
            connection?.disconnect()
        }
    }
    
    /**
     * 检查 URL 是否应该被拦截
     */
    fun shouldBlock(url: String): Boolean {
        if (!isEnabled) return false
        
        return try {
            val uri = Uri.parse(url)
            val host = uri.host?.lowercase() ?: return false
            
            // 检查白名单
            if (whitelistDomains.any { host.endsWith(it) || host == it }) {
                return false
            }
            
            // 检查域名（完全匹配或子域名匹配）
            if (isHostBlocked(host)) {
                Log.d(TAG, "Blocked: $host")
                return true
            }
            
            false
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * 检查域名是否在黑名单中（支持子域名匹配）
     */
    private fun isHostBlocked(host: String): Boolean {
        // 完全匹配
        if (blockedHosts.contains(host)) return true
        
        // 移除 www 前缀后检查
        val withoutWww = if (host.startsWith("www.")) host.substring(4) else host
        if (blockedHosts.contains(withoutWww)) return true
        
        // 检查父域名（如 ads.example.com 匹配 example.com 规则）
        var domain = host
        while (domain.contains('.')) {
            domain = domain.substringAfter('.')
            if (blockedHosts.contains(domain)) return true
        }
        
        return false
    }
    
    /**
     * 设置启用状态
     */
    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_ENABLED] = enabled
            }
            updateStats()
        }
    }
    
    /**
     * 设置 hosts URL
     */
    fun setHostsUrl(url: String) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_HOSTS_URL] = url
            }
        }
    }
    
    /**
     * 设置更新间隔
     */
    fun setUpdateInterval(interval: Long) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_UPDATE_INTERVAL] = interval
            }
        }
    }
    
    /**
     * 获取 hosts URL
     */
    suspend fun getHostsUrl(): String {
        return context.dataStore.data.first()[KEY_HOSTS_URL] ?: DEFAULT_HOSTS_URL
    }
    
    /**
     * 添加白名单域名
     */
    fun addToWhitelist(domain: String) {
        whitelistDomains.add(domain.lowercase())
    }
    
    /**
     * 从白名单移除
     */
    fun removeFromWhitelist(domain: String) {
        whitelistDomains.remove(domain.lowercase())
    }
    
    /**
     * 添加自定义规则
     */
    fun addCustomRule(rule: String) {
        parseLine(rule)
        updateStats()
        
        // 持久化保存
        scope.launch(Dispatchers.IO) {
            File(context.filesDir, CUSTOM_RULES_FILE).appendText("$rule\n")
        }
    }
    
    /**
     * 获取用于注入网页的 CSS（隐藏广告元素）
     */
    fun getAdHidingCss(): String {
        return """
            /* 隐藏常见广告元素 */
            [class*="ad-"], [class*="ads-"], [class*="advert"],
            [class*="banner"], [class*="sponsor"], [class*="promoted"],
            [id*="ad-"], [id*="ads-"], [id*="advert"],
            [id*="banner"], [id*="sponsor"],
            div[data-ad], iframe[src*="ads"], iframe[src*="doubleclick"],
            ins.adsbygoogle, .adsbygoogle,
            /* 国内网站常见广告 */
            .guanggao, .gg-box, .ad-box, .adBox,
            #guanggao, #gg-box, #ad-box, #adBox,
            .baidu-ad, .qq-ad, .taobao-ad,
            /* 视频网站广告 */
            .video-ad, .pause-ad, .player-ad,
            [class*="video-ad"], [class*="pause-ad"] {
                display: none !important;
                visibility: hidden !important;
                height: 0 !important;
                width: 0 !important;
                overflow: hidden !important;
            }
        """.trimIndent()
    }
    
    /**
     * 更新统计信息
     */
    private fun updateStats() {
        _stats.value = AdBlockStats(
            hostsCount = blockedHosts.size,
            whitelistCount = whitelistDomains.size,
            lastUpdate = _hostsDate,
            isEnabled = isEnabled,
            isLoading = _isLoading
        )
    }
    
    /**
     * 获取统计信息
     */
    fun getStats(): AdBlockStats = _stats.value
    
    /**
     * 强制更新
     */
    fun forceUpdate() {
        downloadHostsAsync()
    }
    
    /**
     * 释放资源
     */
    fun release() {
        scope.cancel()
    }
}

/**
 * 广告拦截统计信息
 */
data class AdBlockStats(
    val hostsCount: Int = 0,
    val keywordsCount: Int = 0,
    val whitelistCount: Int = 0,
    val lastUpdate: String = "",
    val isEnabled: Boolean = true,
    val isLoading: Boolean = false
)
