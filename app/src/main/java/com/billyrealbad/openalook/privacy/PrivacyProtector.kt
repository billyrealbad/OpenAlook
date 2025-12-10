package com.billyrealbad.openalook.privacy

import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * 隐私保护模块
 * 
 * 功能：
 * 1. 指纹保护 - 防止 Canvas/WebGL/Audio/Font 指纹追踪
 * 2. WebRTC 阻止 - 防止泄露本地 IP 地址
 * 3. 追踪器阻止 - 阻止常见追踪脚本
 * 4. Do Not Track - 发送 DNT 请求头
 * 5. 设备信息隐藏 - 伪造屏幕分辨率、内存、CPU 等信息
 * 6. 链接追踪移除 - 移除 <a ping="..."> 追踪属性
 */
class PrivacyProtector private constructor(private val context: Context) {
    
    companion object {
        @Volatile
        private var INSTANCE: PrivacyProtector? = null
        
        fun getInstance(context: Context): PrivacyProtector {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PrivacyProtector(context.applicationContext).also { INSTANCE = it }
            }
        }
        
        // 常见追踪器域名
        private val TRACKER_DOMAINS = setOf(
            "google-analytics.com",
            "googletagmanager.com",
            "doubleclick.net",
            "facebook.net",
            "facebook.com/tr",
            "connect.facebook.net",
            "analytics.twitter.com",
            "pixel.twitter.com",
            "t.co/i/adsct",
            "ads.linkedin.com",
            "snap.licdn.com",
            "bat.bing.com",
            "clarity.ms",
            "hotjar.com",
            "mixpanel.com",
            "segment.io",
            "segment.com",
            "amplitude.com",
            "heapanalytics.com",
            "fullstory.com",
            "crazyegg.com",
            "mouseflow.com",
            "luckyorange.com",
            "inspectlet.com",
            "quantserve.com",
            "scorecardresearch.com",
            "outbrain.com",
            "taboola.com",
            "criteo.com",
            "adroll.com",
            "adsrvr.org"
        )
    }
    
    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "privacy_settings")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    // 设置键
    private val KEY_PRIVACY_MODE = booleanPreferencesKey("privacy_mode_enabled")
    private val KEY_FINGERPRINT_PROTECTION = booleanPreferencesKey("fingerprint_protection")
    private val KEY_WEBRTC_BLOCK = booleanPreferencesKey("webrtc_block")
    private val KEY_TRACKER_BLOCK = booleanPreferencesKey("tracker_block")
    private val KEY_DO_NOT_TRACK = booleanPreferencesKey("do_not_track")
    private val KEY_CLEAR_ON_EXIT = booleanPreferencesKey("clear_on_exit")
    private val KEY_BLOCK_COOKIES = booleanPreferencesKey("block_cookies")
    private val KEY_BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_third_party_cookies")
    
    // 当前状态（默认开启）
    var isPrivacyModeEnabled: Boolean = true
        private set
    var isFingerprintProtectionEnabled: Boolean = true
        private set
    var isWebRtcBlockEnabled: Boolean = true
        private set
    var isTrackerBlockEnabled: Boolean = true
        private set
    var isDoNotTrackEnabled: Boolean = true
        private set
    var isClearOnExitEnabled: Boolean = false
        private set
    var isBlockCookiesEnabled: Boolean = false
        private set
    var isBlockThirdPartyCookiesEnabled: Boolean = true
        private set
    
    init {
        // 加载设置
        runBlocking {
            loadSettings()
        }
    }
    
    private suspend fun loadSettings() {
        try {
            val prefs = context.dataStore.data.first()
            isPrivacyModeEnabled = prefs[KEY_PRIVACY_MODE] ?: true
            isFingerprintProtectionEnabled = prefs[KEY_FINGERPRINT_PROTECTION] ?: true
            isWebRtcBlockEnabled = prefs[KEY_WEBRTC_BLOCK] ?: true
            isTrackerBlockEnabled = prefs[KEY_TRACKER_BLOCK] ?: true
            isDoNotTrackEnabled = prefs[KEY_DO_NOT_TRACK] ?: true
            isClearOnExitEnabled = prefs[KEY_CLEAR_ON_EXIT] ?: false
            isBlockCookiesEnabled = prefs[KEY_BLOCK_COOKIES] ?: false
            isBlockThirdPartyCookiesEnabled = prefs[KEY_BLOCK_THIRD_PARTY_COOKIES] ?: true
            
            // 应用 Cookie 设置
            applyCookieSettings()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * 设置隐私模式
     */
    fun setPrivacyMode(enabled: Boolean) {
        isPrivacyModeEnabled = enabled
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_PRIVACY_MODE] = enabled
            }
        }
    }
    
    /**
     * 检查 URL 是否是追踪器
     */
    fun isTracker(url: String): Boolean {
        if (!isPrivacyModeEnabled || !isTrackerBlockEnabled) return false
        
        val lowerUrl = url.lowercase()
        return TRACKER_DOMAINS.any { tracker ->
            lowerUrl.contains(tracker)
        }
    }
    
    /**
     * 注入隐私保护脚本
     * 在页面加载开始时调用
     */
    fun injectProtectionScripts(webView: WebView) {
        if (!isPrivacyModeEnabled) return
        
        // 注入 WebRTC 阻止脚本
        if (isWebRtcBlockEnabled) {
            injectWebRtcBlocker(webView)
        }
        
        // 注入指纹保护脚本
        if (isFingerprintProtectionEnabled) {
            injectFingerprintProtection(webView)
        }
    }
    
    /**
     * 阻止 WebRTC 泄露本地 IP
     */
    private fun injectWebRtcBlocker(webView: WebView) {
        val script = """
            (function() {
                // 阻止 WebRTC 请求，防止泄露本地 IP 地址
                if (window.RTCPeerConnection) {
                    window.RTCPeerConnection = function() {
                        console.log('[Privacy] WebRTC blocked');
                        return null;
                    };
                }
                if (window.webkitRTCPeerConnection) {
                    ['createOffer', 'createAnswer', 'setLocalDescription', 'setRemoteDescription'].forEach(function(method) {
                        webkitRTCPeerConnection.prototype[method] = function() {
                            console.log('[Privacy] WebRTC ' + method + ' blocked');
                            return null;
                        };
                    });
                }
                if (window.mozRTCPeerConnection) {
                    window.mozRTCPeerConnection = function() { return null; };
                }
            })();
        """.trimIndent()
        
        webView.evaluateJavascript(script, null)
    }
    
    /**
     * 注入指纹保护脚本
     * 防止 Canvas/WebGL/Audio/Font 指纹追踪，隐藏设备信息
     */
    private fun injectFingerprintProtection(webView: WebView) {
        // Canvas 指纹防护
        val canvasProtection = """
            (function() {
                const originalToBlob = HTMLCanvasElement.prototype.toBlob;
                const originalToDataURL = HTMLCanvasElement.prototype.toDataURL;
                const originalGetImageData = CanvasRenderingContext2D.prototype.getImageData;
                
                function addNoise(canvas, context) {
                    if (!context) return;
                    try {
                        const shift = {
                            r: Math.floor(Math.random() * 10) - 5,
                            g: Math.floor(Math.random() * 10) - 5,
                            b: Math.floor(Math.random() * 10) - 5,
                            a: Math.floor(Math.random() * 10) - 5
                        };
                        const width = canvas.width;
                        const height = canvas.height;
                        if (width && height && width < 1000 && height < 1000) {
                            const imageData = originalGetImageData.call(context, 0, 0, width, height);
                            for (let i = 0; i < imageData.data.length; i += 4) {
                                imageData.data[i] = Math.max(0, Math.min(255, imageData.data[i] + shift.r));
                                imageData.data[i+1] = Math.max(0, Math.min(255, imageData.data[i+1] + shift.g));
                                imageData.data[i+2] = Math.max(0, Math.min(255, imageData.data[i+2] + shift.b));
                                imageData.data[i+3] = Math.max(0, Math.min(255, imageData.data[i+3] + shift.a));
                            }
                            context.putImageData(imageData, 0, 0);
                        }
                    } catch(e) {}
                }
                
                HTMLCanvasElement.prototype.toBlob = function() {
                    addNoise(this, this.getContext('2d'));
                    return originalToBlob.apply(this, arguments);
                };
                HTMLCanvasElement.prototype.toDataURL = function() {
                    addNoise(this, this.getContext('2d'));
                    return originalToDataURL.apply(this, arguments);
                };
                console.log('[Privacy] Canvas fingerprint protection enabled');
            })();
        """.trimIndent()
        
        // WebGL 指纹防护
        val webglProtection = """
            (function() {
                const getParameterOriginal = WebGLRenderingContext.prototype.getParameter;
                WebGLRenderingContext.prototype.getParameter = function(parameter) {
                    if (parameter === 37445) return 'Google Inc.';
                    if (parameter === 37446) return 'ANGLE (Intel, Intel HD Graphics, OpenGL 4.1)';
                    return getParameterOriginal.call(this, parameter);
                };
                if (window.WebGL2RenderingContext) {
                    const getParameter2Original = WebGL2RenderingContext.prototype.getParameter;
                    WebGL2RenderingContext.prototype.getParameter = function(parameter) {
                        if (parameter === 37445) return 'Google Inc.';
                        if (parameter === 37446) return 'ANGLE (Intel, Intel HD Graphics, OpenGL 4.1)';
                        return getParameter2Original.call(this, parameter);
                    };
                }
                console.log('[Privacy] WebGL fingerprint protection enabled');
            })();
        """.trimIndent()
        
        // Audio 指纹防护
        val audioProtection = """
            (function() {
                const originalCreateAnalyser = AudioContext.prototype.createAnalyser;
                AudioContext.prototype.createAnalyser = function() {
                    const analyser = originalCreateAnalyser.call(this);
                    const originalGetFloatFrequencyData = analyser.getFloatFrequencyData;
                    analyser.getFloatFrequencyData = function(array) {
                        originalGetFloatFrequencyData.call(this, array);
                        for (let i = 0; i < array.length; i++) {
                            array[i] += (Math.random() - 0.5) * 0.1;
                        }
                    };
                    return analyser;
                };
                console.log('[Privacy] Audio fingerprint protection enabled');
            })();
        """.trimIndent()
        
        // Font 指纹防护（参考 FOSS Browser / ilGur Font Fingerprint Defender）
        val fontProtection = """
            (function() {
                var rand = {
                    "noise": function() {
                        var SIGN = Math.random() < Math.random() ? -1 : 1;
                        return Math.floor(Math.random() + SIGN * Math.random());
                    },
                    "sign": function() {
                        var tmp = [-1, -1, -1, -1, -1, -1, +1, -1, -1, -1];
                        return tmp[Math.floor(Math.random() * tmp.length)];
                    }
                };
                Object.defineProperty(HTMLElement.prototype, "offsetHeight", {
                    get: function() {
                        var height = Math.floor(this.getBoundingClientRect().height);
                        var valid = height && rand.sign() === 1;
                        return valid ? height + rand.noise() : height;
                    }
                });
                Object.defineProperty(HTMLElement.prototype, "offsetWidth", {
                    get: function() {
                        var width = Math.floor(this.getBoundingClientRect().width);
                        var valid = width && rand.sign() === 1;
                        return valid ? width + rand.noise() : width;
                    }
                });
                console.log('[Privacy] Font fingerprint protection enabled');
            })();
        """.trimIndent()
        
        // 设备信息隐藏（参考 FOSS Browser / Tor Browser）
        val deviceInfoProtection = """
            (function() {
                // 屏幕分辨率伪造（类似 Tor Browser 默认值）
                Object.defineProperty(window, 'devicePixelRatio', {value: 1});
                Object.defineProperty(window.screen, 'width', {value: 1000});
                Object.defineProperty(window.screen, 'availWidth', {value: 1000});
                Object.defineProperty(window.screen, 'height', {value: 900});
                Object.defineProperty(window.screen, 'availHeight', {value: 900});
                Object.defineProperty(window.screen, 'colorDepth', {value: 24});
                Object.defineProperty(window, 'outerWidth', {value: 1000});
                Object.defineProperty(window, 'outerHeight', {value: 900});
                Object.defineProperty(window, 'innerWidth', {value: 1000});
                Object.defineProperty(window, 'innerHeight', {value: 900});
                
                // 隐藏电池信息
                Object.defineProperty(navigator, 'getBattery', {
                    value: function() {
                        return new Promise(function(resolve) {
                            resolve({
                                charging: true,
                                chargingTime: 0,
                                dischargingTime: Infinity,
                                level: 1.0,
                                addEventListener: function(){}
                            });
                        });
                    }
                });
                
                // 随机化设备内存（2/4/8/16 GB）
                var ram = Math.pow(2, Math.floor(Math.random() * 4) + 1);
                Object.defineProperty(navigator, 'deviceMemory', {value: ram});
                
                // 随机化 CPU 核心数（2/4/8/16）
                var hw = Math.pow(2, Math.floor(Math.random() * 4) + 1);
                Object.defineProperty(navigator, 'hardwareConcurrency', {value: hw});
                
                // 隐藏网络连接信息
                Object.defineProperty(navigator, 'connection', {value: null});
                
                // 隐藏键盘信息
                Object.defineProperty(navigator, 'keyboard', {value: null});
                
                // 阻止 sendBeacon（用于追踪）
                Object.defineProperty(navigator, 'sendBeacon', {value: null});
                
                // 移除链接 ping 追踪属性
                document.querySelectorAll('a[ping]').forEach(function(a) {
                    a.removeAttribute('ping');
                });
                new MutationObserver(function(mutations) {
                    mutations.forEach(function(mutation) {
                        mutation.addedNodes.forEach(function(node) {
                            if (node.nodeType === 1 && node.tagName === 'A' && node.hasAttribute('ping')) {
                                node.removeAttribute('ping');
                            }
                        });
                    });
                }).observe(document.documentElement, {childList: true, subtree: true});
                
                console.log('[Privacy] Device info protection enabled');
            })();
        """.trimIndent()
        
        webView.evaluateJavascript(canvasProtection, null)
        webView.evaluateJavascript(webglProtection, null)
        webView.evaluateJavascript(audioProtection, null)
        webView.evaluateJavascript(fontProtection, null)
        webView.evaluateJavascript(deviceInfoProtection, null)
    }
    
    /**
     * 获取隐私保护状态摘要
     */
    fun getStatusSummary(): String {
        return if (isPrivacyModeEnabled) {
            val features = mutableListOf<String>()
            if (isFingerprintProtectionEnabled) features.add("指纹保护")
            if (isWebRtcBlockEnabled) features.add("WebRTC阻止")
            if (isTrackerBlockEnabled) features.add("追踪器拦截")
            if (isDoNotTrackEnabled) features.add("DNT")
            "已启用: ${features.joinToString(", ")}"
        } else {
            "未启用"
        }
    }
    
    // ==================== Cookie 控制 ====================
    
    /**
     * 设置是否阻止所有 Cookie
     */
    fun setBlockCookies(enabled: Boolean) {
        isBlockCookiesEnabled = enabled
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_BLOCK_COOKIES] = enabled
            }
        }
        applyCookieSettings()
    }
    
    /**
     * 设置是否阻止第三方 Cookie
     */
    fun setBlockThirdPartyCookies(enabled: Boolean) {
        isBlockThirdPartyCookiesEnabled = enabled
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_BLOCK_THIRD_PARTY_COOKIES] = enabled
            }
        }
        applyCookieSettings()
    }
    
    /**
     * 应用 Cookie 设置到 CookieManager
     */
    private fun applyCookieSettings() {
        val cookieManager = CookieManager.getInstance()
        
        // 设置是否接受 Cookie
        cookieManager.setAcceptCookie(!isBlockCookiesEnabled)
        
        // 设置是否接受第三方 Cookie（API 21+）
        if (!isBlockCookiesEnabled) {
            cookieManager.setAcceptThirdPartyCookies(
                null, // 对所有 WebView 生效
                !isBlockThirdPartyCookiesEnabled
            )
        }
    }
    
    /**
     * 为特定 WebView 应用 Cookie 设置
     */
    fun applyCookieSettingsToWebView(webView: WebView) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(!isBlockCookiesEnabled)
        
        if (!isBlockCookiesEnabled) {
            cookieManager.setAcceptThirdPartyCookies(
                webView,
                !isBlockThirdPartyCookiesEnabled
            )
        }
    }
    
    // ==================== 退出时清理数据 ====================
    
    /**
     * 设置退出时是否清理数据
     */
    fun setClearOnExit(enabled: Boolean) {
        isClearOnExitEnabled = enabled
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[KEY_CLEAR_ON_EXIT] = enabled
            }
        }
    }
    
    /**
     * 清理所有浏览数据
     * 应在 Activity.onDestroy 或应用退出时调用
     */
    fun clearBrowsingData() {
        // 清理 Cookie
        clearCookies()
        
        // 清理 WebView 缓存和存储
        clearWebViewData()
    }
    
    /**
     * 清理 Cookie
     */
    fun clearCookies() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies(null)
        cookieManager.flush()
    }
    
    /**
     * 清理 WebView 数据（缓存、LocalStorage、数据库等）
     */
    fun clearWebViewData() {
        // 清理 WebStorage（LocalStorage, SessionStorage, IndexedDB）
        WebStorage.getInstance().deleteAllData()
        
        // 清理缓存目录
        try {
            context.cacheDir?.deleteRecursively()
            
            // 清理 WebView 缓存目录
            val webViewCacheDir = context.getDir("webview", Context.MODE_PRIVATE)
            webViewCacheDir?.deleteRecursively()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * 清理特定 WebView 的数据
     */
    fun clearWebViewCache(webView: WebView) {
        webView.clearCache(true)
        webView.clearHistory()
        webView.clearFormData()
    }
    
    /**
     * 如果启用了退出清理，执行清理操作
     */
    fun clearDataOnExitIfEnabled() {
        if (isClearOnExitEnabled) {
            clearBrowsingData()
        }
    }
}

