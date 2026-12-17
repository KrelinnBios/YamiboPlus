package org.shirakawatyu.yamibo.novel.util

import android.content.Context
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.util.forum.ForumBlocklistManager

object AccountSyncManager {
    private var previousAuthHash: Int? = null
    private var isFirstCheck = true
    val authStateFlow = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)

    /**
     * 每次调用时，去 CookieManager 查一下有没有换账号。
     * @param context 上下文
     * @param source 触发来源
     */
    suspend fun syncCookieAndCheckSign(context: Context, source: String = "") {
        val cookieManager = android.webkit.CookieManager.getInstance()
        val currentCookie = cookieManager.getCookie("https://bbs.yamibo.com") ?: ""

        val currentHash = YamiboSession.authenticationCookieValue(currentCookie)?.hashCode()

        if (isFirstCheck) {
            isFirstCheck = false
            previousAuthHash = currentHash
            if (currentHash != null) {
                GlobalData.currentCookie = currentCookie
                authStateFlow.value = currentHash
                ForumBlocklistManager.syncRemote(force = true)
            } else {
                authStateFlow.value = null
                ForumBlocklistManager.clearSyncedUsers()
            }
            return
        }

        if (currentHash != previousAuthHash) {
            previousAuthHash = currentHash
            if (currentHash != null) {
                GlobalData.currentCookie = currentCookie
                authStateFlow.value = currentHash
                CookieUtil.saveCookie(currentCookie)
                ForumBlocklistManager.syncRemote(force = true)
            } else {
                GlobalData.currentCookie = ""
                authStateFlow.value = null
                CookieUtil.saveCookie("")
                ForumBlocklistManager.clearSyncedUsers()
            }
            return
        }

        if (currentHash != null) {
            ForumBlocklistManager.syncRemote()
        }
    }
}
