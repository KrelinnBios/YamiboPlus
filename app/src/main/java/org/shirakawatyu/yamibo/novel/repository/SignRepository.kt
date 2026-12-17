package org.shirakawatyu.yamibo.novel.repository

import java.util.concurrent.ConcurrentHashMap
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
        private val capturedDetailsByAccount = ConcurrentHashMap<Int, SignPageData>()

        internal fun rememberCapturedDetails(accountHash: Int?, data: SignPageData) {
            if (accountHash == null) return
            capturedDetailsByAccount[accountHash] = data
        }

        internal fun getCapturedDetails(accountHash: Int?): SignPageData? =
            accountHash?.let { capturedDetailsByAccount[it] }

        internal fun clearCapturedDetails() {
            capturedDetailsByAccount.clear()
        }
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
        val current = AutoSignManager.getServerTodayPublic().take(7).replace("-", "").toInt()
        val url = if (year * 100 + month == current) SIGN_URL else "$SIGN_URL&y=$year&m=$month"
        val html = api.fetch(url).string()
        val details = SignPageParser.parse(html)
        if (account != null && account == AutoSignManager.getCurrentAccountHash()) {
            rememberCapturedDetails(account, details)
            AutoSignManager.captureSignPageHtml(html)
        }
        details
    }
}
