package org.shirakawatyu.yamibo.novel.repository

import java.util.concurrent.ConcurrentHashMap
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.collect
import org.shirakawatyu.yamibo.novel.util.TodaySignStatus
import org.shirakawatyu.yamibo.novel.global.GlobalData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import org.shirakawatyu.yamibo.novel.bean.SignPageData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.parser.SignPageParser
import org.shirakawatyu.yamibo.novel.util.AutoSignManager
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Url

internal interface SignPageApi {
    @GET
    suspend fun fetch(
        @Url url: String,
        @Header("Cache-Control") cacheControl: String = "no-cache"
    ): ResponseBody
}

class SignRepository internal constructor(
    private val api: SignPageApi = YamiboRetrofit.getInstance().create(SignPageApi::class.java)
) {
    companion object {
        private const val SIGN_URL = "https://bbs.yamibo.com/plugin.php?id=zqlj_sign"
        const val MANUAL_SIGN_URL = "$SIGN_URL&mobile=2"
        private const val CREDIT_LOG = "https://bbs.yamibo.com/home.php?mod=spacecp&ac=credit&op=log&mobile=2"
        private data class CapturedDetails(val date: String, val data: SignPageData)
        private val calendarWarmMutex = Mutex()
        private val capturedDetailsByAccount = ConcurrentHashMap<String, CapturedDetails>()

        internal fun rememberCapturedDetails(accountHash: String?, data: SignPageData, date: String) {
            if (accountHash == null) return
            capturedDetailsByAccount[accountHash] = CapturedDetails(date, data)
        }

        internal fun getCapturedDetails(accountHash: String?, date: String): SignPageData? =
            accountHash?.let { capturedDetailsByAccount[it] }?.takeIf { it.date == date }?.data

        internal fun clearCapturedDetails() {
            capturedDetailsByAccount.clear()
        }
    }

    internal suspend fun warmTodayCalendar(account: String): SignCalendarSnapshot? = calendarWarmMutex.withLock {
        val date = AutoSignManager.getServerTodayPublic()
        val today = date.replace("-", "").toInt()
        val year = today / 10000
        val month = today / 100 % 100
        if (account != AutoSignManager.getCurrentAccountHash()) return@withLock null
        getCachedSnapshot(account, today)?.takeIf { it.covers(year, month) }?.let { return@withLock it }
        val dates = mutableSetOf<Int>()
        getCapturedDetails(account, date)?.takeIf { it.year == year && it.month == month }
            ?.calendar?.filterNotNull()?.filter { it.signed }?.forEach { dates.add(year * 10000 + month * 100 + it.day) }
        signedDates(year, month).collect { dates.addAll(it.filter { day -> day <= today }) }
        if (account != AutoSignManager.getCurrentAccountHash() || date != AutoSignManager.getServerTodayPublic()) return@withLock null
        if (today in dates) AutoSignManager.saveTodaySignStatus(account, date, TodaySignStatus.SIGNED)
        if (AutoSignManager.getCachedTodaySignStatus(account, date) == TodaySignStatus.SIGNED) dates.add(today)
        val snapshot = SignCalendarSnapshot(today, year * 100 + month, dates.filter { it <= today }.toSet())
        storeSnapshot(account, snapshot)
        snapshot
    }

    private fun snapshotKey(account: String) = stringPreferencesKey("sign_calendar_v1_$account")

    internal suspend fun getCachedSnapshot(account: String, date: Int): SignCalendarSnapshot? =
        GlobalData.dataStore?.data?.first()?.get(snapshotKey(account))
            ?.let { SignCalendarSnapshot.decode(it, date) }

    internal suspend fun storeSnapshot(account: String, snapshot: SignCalendarSnapshot) {
        if (account != AutoSignManager.getCurrentAccountHash() ||
            snapshot.today != AutoSignManager.getServerTodayPublic().replace("-", "").toInt()) return
        GlobalData.dataStore?.edit { preferences ->
            if (account != AutoSignManager.getCurrentAccountHash() ||
                snapshot.today != AutoSignManager.getServerTodayPublic().replace("-", "").toInt()) return@edit
            val key = snapshotKey(account)
            val previous = preferences[key]?.let { SignCalendarSnapshot.decode(it, snapshot.today) }
            preferences[key] = (previous?.merge(snapshot) ?: snapshot).encode()
        }
    }

    /**
     * 签到插件不可读取时，通过当前账号的正常积分流水只读核对当天状态。
     * 只有确认当天的打卡记录，或成功读完整个当天区间，才返回已/未打卡。
     * 请求/解析失败、分页不完整或超出上限，由调用方保留 UNKNOWN。
     */
    internal suspend fun getTodayStatusFromCredits(
        today: Int,
        isCurrent: () -> Boolean = { true }
    ): TodaySignStatus {
        for (page in 1..8) {
            if (!isCurrent()) return TodaySignStatus.UNKNOWN
            val credits = withContext(Dispatchers.IO) {
                SignPageParser.parseCredits(api.fetch("$CREDIT_LOG&page=$page").string(), page)
            }
            if (!isCurrent()) return TodaySignStatus.UNKNOWN
            if (today in credits.signedDates) return TodaySignStatus.SIGNED
            val oldest = credits.oldestDate
            if (oldest != null && oldest < today) return TodaySignStatus.NOT_SIGNED
            // 空流水可能是登录过期或页面缺失；没有实际记录时不推断未打卡。
            if (oldest == null) return TodaySignStatus.UNKNOWN
            if (!credits.hasMore) {
                return if (oldest == today) TodaySignStatus.NOT_SIGNED else TodaySignStatus.UNKNOWN
            }
        }
        return TodaySignStatus.UNKNOWN
    }

    // 积分流水按时间倒序。逐页交付，后续页失败时仍能显示已经确认的日期。
    fun signedDates(year: Int, month: Int) = flow {
        val firstDay = year * 10000 + month * 100 + 1
        var page = 1
        while (true) {
            val credits = withContext(Dispatchers.IO) {
                val html = api.fetch("$CREDIT_LOG&page=$page").string()
                SignPageParser.parseCredits(html, page)
            }
            emit(credits.signedDates)
            val oldest = credits.oldestDate ?: break
            if (!credits.hasMore || oldest < firstDay) break
            page++
        }
    }

    suspend fun getDetails(year: Int, month: Int): SignPageData = withContext(Dispatchers.IO) {
        val account = AutoSignManager.getCurrentAccountHash()
        val date = AutoSignManager.getServerTodayPublic()
        val current = date.take(7).replace("-", "").toInt()
        val url = if (year * 100 + month == current) SIGN_URL else "$SIGN_URL&y=$year&m=$month"
        val html = api.fetch(url).string()
        val details = SignPageParser.parse(html)
        if (account != null && account == AutoSignManager.getCurrentAccountHash() && date == AutoSignManager.getServerTodayPublic()) {
            rememberCapturedDetails(account, details, date)
            if (year * 100 + month == current) AutoSignManager.captureSignPageHtml(html)
        }
        details
    }
}
