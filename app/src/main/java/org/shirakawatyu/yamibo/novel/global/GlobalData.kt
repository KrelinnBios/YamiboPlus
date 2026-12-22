package org.shirakawatyu.yamibo.novel.global

import android.content.Context
import org.shirakawatyu.yamibo.novel.bean.forum.MessageUnreadStatus
import android.util.DisplayMetrics
import android.webkit.WebChromeClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.shirakawatyu.yamibo.novel.ui.theme.InterfaceFontSize
import org.shirakawatyu.yamibo.novel.module.YamiboWebViewClient
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboAppTheme
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemePreference
import org.shirakawatyu.yamibo.novel.ui.theme.YamiboThemeStateHolder
import org.shirakawatyu.yamibo.novel.util.CookieUtil
import org.shirakawatyu.yamibo.novel.util.LanguageModeUtil

class GlobalData {

    companion object {
        val webViewClient = YamiboWebViewClient()
        val webChromeClient = WebChromeClient()
        var dataStore: DataStore<Preferences>? = null
        var applicationContext: Context? = null
        var displayMetrics: DisplayMetrics? = null
        var currentCookie: String = ""
        /** 每次退出登录递增，用于让常驻 WebView 丢弃其进程内旧 Cookie 缓存。 */
        @Volatile var sessionGeneration: Long = 0L
        // 当前登录用户 uid，用于屏蔽功能排除自己发布的帖子/楼层。登录后本地持久化。
        var currentUid by mutableStateOf("")
        // 主页资料与论坛 JSON 共用一份未读状态，避免慢请求覆盖更新的已读结果。
        private var unreadAccount by mutableStateOf<Pair<String, Long>?>(null)
        private var unreadStatus by mutableStateOf(MessageUnreadStatus())
        private var lastPmRequest = Long.MIN_VALUE
        private var lastNoticeRequest = Long.MIN_VALUE
        private val badgeIsCurrent: Boolean
            get() = unreadAccount == (currentUid to sessionGeneration) && currentUid.isNotBlank() && currentUid != "0"
        internal val hasNewPrivateMessage: Boolean
            get() = badgeIsCurrent && unreadStatus.privateMessage == true
        internal val hasNewNotice: Boolean
            get() = badgeIsCurrent && unreadStatus.notice == true
        internal val hasNewMessage: Boolean
            get() = hasNewPrivateMessage || hasNewNotice

        @Synchronized
        internal fun updateMessageBadge(
            uid: String,
            unread: MessageUnreadStatus,
            generation: Long = sessionGeneration,
            requestedAt: Long = System.nanoTime()
        ) {
            if (generation != sessionGeneration || uid != currentUid) return
            if (unreadAccount != (uid to generation)) {
                lastPmRequest = Long.MIN_VALUE
                lastNoticeRequest = Long.MIN_VALUE
                unreadStatus = MessageUnreadStatus()
                unreadAccount = uid to generation
            }
            var next = unreadStatus
            if (unread.privateMessage != null && requestedAt >= lastPmRequest) {
                lastPmRequest = requestedAt
                next = next.copy(privateMessage = unread.privateMessage)
            }
            if (unread.notice != null && requestedAt >= lastNoticeRequest) {
                lastNoticeRequest = requestedAt
                next = next.copy(notice = unread.notice)
            }
            unreadStatus = next
        }

        // 当前登录用户名和头像
        var currentUserName by mutableStateOf("")
        var currentUserAvatar by mutableStateOf<String?>(null)
        // 当前登录用户的 CSRF formhash，用于原生评分/点评提交；登录后由 profile 接口刷新。
        @Volatile var currentFormHash: String = ""
        var isAppInitialized by mutableStateOf(false)
        val cookieFlow: Flow<String> by lazy {
            CookieUtil.getCookieFlow()
        }
        var tempMangaUrls: List<String> = emptyList()
        var tempMangaIndex: Int = 0
        var tempHtml: String = ""
        var tempTitle: String = ""

        val webProgress = MutableStateFlow(0)
        val homePageRoute = MutableStateFlow("BBSPage")
        internal val interfaceFontSize = MutableStateFlow(InterfaceFontSize.DEFAULT)
        val isDarkMode = YamiboThemeStateHolder.isDarkMode
        val appTheme = YamiboThemeStateHolder.appTheme
        val themePreference = YamiboThemeStateHolder.themePreference
        val themeMode = YamiboThemeStateHolder.themeMode
        val themePalette = YamiboThemeStateHolder.themePalette
        val pureBlackMode = YamiboThemeStateHolder.pureBlackMode
        val darkModeTheme = MutableStateFlow(0)
        val lightModeTheme = MutableStateFlow(0)
        val isCustomDnsEnabled = MutableStateFlow(false)
        val isAutoVersionUpdateEnabled = MutableStateFlow(true)
        val isAutoClearCacheEnabled = MutableStateFlow(true)
        val isDnsOptimizationEnabled = MutableStateFlow(true)
        val dnsOptimizationMode = MutableStateFlow("auto")
        val customDnsUrl = MutableStateFlow("")
        val languageMode = MutableStateFlow(LanguageModeUtil.SIMPLIFIED)

        val pendingClipboardUrl = MutableStateFlow<String?>(null)
        var lastClipboardUrl: String? = null
        val pendingDeepLinkUrl = MutableStateFlow<String?>(null)

        fun applyThemePreference(
            preference: YamiboThemePreference,
            systemDark: Boolean
        ): YamiboAppTheme = YamiboThemeStateHolder.applyThemePreference(preference, systemDark)
    }
}
