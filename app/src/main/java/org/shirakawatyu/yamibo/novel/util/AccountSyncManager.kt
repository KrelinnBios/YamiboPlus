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

        val firstCheck = isFirstCheck
        val changedAccount = currentHash != previousAuthHash
        if (firstCheck) {
            isFirstCheck = false
            previousAuthHash = currentHash
            if (currentHash != null) {
                GlobalData.currentCookie = currentCookie
                authStateFlow.value = currentHash
            } else {
                authStateFlow.value = null
            }
        } else if (changedAccount) {
            previousAuthHash = currentHash
            if (currentHash != null) {
                GlobalData.currentCookie = currentCookie
                authStateFlow.value = currentHash
                CookieUtil.saveCookie(currentCookie)
            } else {
                GlobalData.currentCookie = ""
                authStateFlow.value = null
                CookieUtil.saveCookie("")
            }
        }

        // APP_INIT and APP_RESUME both reach this hook after the account has been restored.
        // The status manager reuses today's confirmed local result; only a new day/account
        // or an unsuccessful prior lookup needs a network request. This never performs a sign-in.
        try {
            val status = AutoSignManager.getTodaySignStatus()
            if (status != TodaySignStatus.UNKNOWN) {
                AutoSignManager.getCurrentAccountHash()?.let { account ->
                    org.shirakawatyu.yamibo.novel.repository.SignRepository().warmTodayCalendar(account)
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Failure must not block account or blocklist synchronization.
        }

        if (currentHash != null) {
            ForumBlocklistManager.syncRemote(force = firstCheck || changedAccount)
        } else if (firstCheck || changedAccount) {
            ForumBlocklistManager.clearSyncedUsers()
        }
    }
}
