package org.shirakawatyu.yamibo.novel.util

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import org.jsoup.Jsoup
import org.shirakawatyu.yamibo.novel.bean.SignPageData
import org.shirakawatyu.yamibo.novel.global.GlobalData
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.parser.SignPageParser
import org.shirakawatyu.yamibo.novel.repository.SignRepository
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Url
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private interface SignApi {
    @GET
    suspend fun fetchHtml(@Url url: String, @Header("Cache-Control") cacheControl: String = "no-cache"): ResponseBody
}

enum class TodaySignStatus {
    SIGNED,
    NOT_SIGNED,
    UNKNOWN
}

internal fun shouldRemindSign(status: TodaySignStatus?, today: String, lastReminder: String?): Boolean =
    status == TodaySignStatus.NOT_SIGNED && lastReminder != today

/** 页面获取失败时，才查询当前账号的积分流水；未知结果不会持久化成未签到。 */
internal suspend fun resolveTodaySignStatus(
    pluginStatus: TodaySignStatus,
    credits: suspend () -> TodaySignStatus
): TodaySignStatus {
    if (pluginStatus != TodaySignStatus.UNKNOWN) return pluginStatus
    return try {
        credits()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        TodaySignStatus.UNKNOWN
    }
}

internal object TodaySignStatusCache {
    fun encode(date: String, status: TodaySignStatus): String = "$date:${status.name}"

    fun merge(previous: String, today: String, status: TodaySignStatus): TodaySignStatus =
        if (decode(previous, today) == TodaySignStatus.SIGNED) TodaySignStatus.SIGNED else status

    fun decode(value: String, today: String): TodaySignStatus? {
        val parts = value.split(":", limit = 2)
        if (parts.size != 2 || parts[0] != today) return null
        return runCatching { TodaySignStatus.valueOf(parts[1]) }
            .getOrNull()
            ?.takeUnless { it == TodaySignStatus.UNKNOWN }
    }
}

/** 可见签到页解析结果：当日状态 + 页面给出的签到动作地址（可能为相对路径）。 */
internal data class CapturedSignPage(
    val status: TodaySignStatus,
    val actionUrl: String?
)

internal fun parseCapturedSignPage(html: String): CapturedSignPage {
    val document = Jsoup.parse(html)
    // 排行中的“今日已打卡”属于其他用户，不能当成自己的成功提示。
    document.select("#tblist").remove()
    val pageText = document.text()
    val signControlText = document
        .selectFirst(".signbtn a, .signbtn button, .signbtn input")
        ?.let { element ->
            element.text().ifBlank { element.attr("value") }.trim()
        }
        .orEmpty()
    val actionUrl = document.select("a[href*=zqlj_sign], form[action*=zqlj_sign]")
        .asSequence()
        .map { it.attr("href").ifBlank { it.attr("action") } }
        .map(String::trim)
        .firstOrNull { raw -> raw.isNotBlank() && (raw.contains("sign=") || raw.contains("formhash=")) }
    val status = when {
        // 签到页的主按钮是当日状态的权威来源。页面下方的历史记录也可能出现
        // “今日已打卡”，不能让这些旧记录把“点击打卡”误判成已签到。
        signControlText.isNotBlank() && SIGNED_MARKERS.any(signControlText::contains) ->
            TodaySignStatus.SIGNED
        signControlText.isNotBlank() && ("签到" in signControlText || "簽到" in signControlText || "打卡" in signControlText) ->
            TodaySignStatus.NOT_SIGNED
        SIGNED_MARKERS.any(pageText::contains) -> TodaySignStatus.SIGNED
        // 普通论坛导航上的签到插件链接没有个人当天的状态，不得当成未签到。
        actionUrl != null && NOT_SIGNED_MARKERS.any(pageText::contains) -> TodaySignStatus.NOT_SIGNED
        else -> TodaySignStatus.UNKNOWN
    }
    return CapturedSignPage(status, actionUrl)
}

private val SIGNED_MARKERS = listOf(
    "今日已签到", "今日已簽到", "今日已打卡",
    "今天已签到", "今天已簽到", "今天已打卡",
    "已经签到", "已經簽到", "已经打过卡了", "已經打過卡了",
    "已完成签到", "已完成簽到", "已签到", "已簽到", "已打卡"
)
private val NOT_SIGNED_MARKERS = listOf("立即签到", "立即簽到", "我要签到", "我要簽到")

/** 简化版的挑战页识别：CF Turnstile / nox 中间件响应体里常见的标记。 */
internal fun looksLikeChallengePage(body: String): Boolean {
    val normalized = body.lowercase(Locale.ROOT)
    return normalized.contains("cf-chl-") ||
            normalized.contains("challenge-platform") ||
            normalized.contains("cloudflare") ||
            normalized.contains("turnstile") ||
            normalized.contains("just a moment") ||
            normalized.contains("__noxexpire") ||
            normalized.contains("gangplank_")
}

/**
 * 只读签到状态管理：
 * 签到页由 Cloudflare 人机验证保护，打卡仅在应用内可见网页由用户手动完成。
 * 这里仅负责从可见页面 HTML 捕获并缓存当日签到状态及全站记录快照，供“我的”与签到页展示。
 */
object AutoSignManager {
    private const val BASE_URL = "https://bbs.yamibo.com/"
    internal data class ScopedSignStatus(val account: String, val date: String, val status: TodaySignStatus) {
        fun statusFor(accountHash: String?, today: String): TodaySignStatus? =
            status.takeIf { accountHash == account && today == date }
    }
    private val _todaySignStatus = MutableStateFlow<ScopedSignStatus?>(null)
    internal val todaySignStatus = _todaySignStatus.asStateFlow()

    private val captureScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getServerTodayPublic(): String = getServerToday()
    private fun getServerToday(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).apply {
            timeZone = TimeZone.getTimeZone("GMT+08:00")
        }
        return sdf.format(Date())
    }

    internal fun getCurrentAccountHash(): String? {
        val token = YamiboSession.authenticationCookieValue(GlobalData.currentCookie) ?: return null
        return MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    // 旧版可能把普通导航页误认为未签到。升级后首次启动用新证据重新核对一次。
    private fun getSignStatusKey(hash: String) = stringPreferencesKey("sign_status_v3_$hash")

    internal suspend fun getCachedTodaySignStatus(hash: String, today: String): TodaySignStatus? {
        val rawStatus = GlobalData.dataStore?.data?.first()?.get(getSignStatusKey(hash))
        return rawStatus?.let { TodaySignStatusCache.decode(it, today) }
    }

    internal suspend fun saveTodaySignStatus(hash: String, date: String, status: TodaySignStatus) {
        if (status == TodaySignStatus.UNKNOWN || hash != getCurrentAccountHash() || date != getServerToday()) return
        val key = getSignStatusKey(hash)
        // 积分流水和网页可先后返回，迟到的未签到页面不能覆盖当天已确认的打卡。
        GlobalData.dataStore?.edit {
            if (hash != getCurrentAccountHash() || date != getServerToday()) return@edit
            val confirmed = TodaySignStatusCache.merge(it[key].orEmpty(), date, status)
            it[key] = TodaySignStatusCache.encode(date, confirmed)
        }
        if (hash == getCurrentAccountHash() && date == getServerToday()) {
            _todaySignStatus.value = ScopedSignStatus(hash, date, getCachedTodaySignStatus(hash, date) ?: status)
        }
    }

    /**
     * 可见签到页加载完成后把页面 HTML 交给这里做只读解析与快照保存；
     * 挑战页直接忽略，真实签到页则更新当日状态和全站最近打卡快照。
     */
    fun captureSignPageHtml(html: String) {
        if (html.isBlank()) return
        if (looksLikeChallengePage(html)) return
        if (!html.contains("zqlj_sign") &&
            !html.contains("签到") && !html.contains("簽到") &&
            !html.contains("打卡")
        ) {
            return
        }
        val accountHash = getCurrentAccountHash() ?: return
        val date = getServerToday()
        val snapshot = html
        captureScope.launch {
            val captured = parseCapturedSignPage(snapshot)
            val details = runCatching { SignPageParser.parse(snapshot) }.getOrNull()
            if (accountHash != getCurrentAccountHash() || date != getServerToday()) return@launch
            if (captured.status != TodaySignStatus.UNKNOWN) {
                saveTodaySignStatus(accountHash, date, captured.status)
            }
            if (details != null) {
                SignRepository.rememberCapturedDetails(accountHash, details, date)
            }
        }
    }

    internal fun isCurrentUnsigned(status: ScopedSignStatus?): Boolean =
        status?.statusFor(getCurrentAccountHash(), getServerToday()) == TodaySignStatus.NOT_SIGNED

    internal suspend fun claimReminder(status: ScopedSignStatus): Boolean {
        if (!isCurrentUnsigned(status)) return false
        val key = stringPreferencesKey("sign_reminder_v1_${status.account}")
        var claimed = false
        GlobalData.dataStore?.edit { preferences ->
            val cached = TodaySignStatusCache.decode(
                preferences[getSignStatusKey(status.account)].orEmpty(), status.date
            )
            if (isCurrentUnsigned(status) && shouldRemindSign(cached, status.date, preferences[key])) {
                preferences[key] = status.date
                claimed = true
            }
        }
        return claimed
    }

    private val todayStatusMutex = Mutex()

    suspend fun getTodaySignStatus(forceRefresh: Boolean = false): TodaySignStatus =
        todayStatusMutex.withLock { loadTodaySignStatus(forceRefresh) }

    private suspend fun loadTodaySignStatus(forceRefresh: Boolean): TodaySignStatus = withContext(Dispatchers.IO) {
        val accountHash = getCurrentAccountHash() ?: run {
            _todaySignStatus.value = null
            return@withContext TodaySignStatus.UNKNOWN
        }
        val today = getServerToday()
        val cached = getCachedTodaySignStatus(accountHash, today)
        if (!forceRefresh) {
            cached?.let {
                if (accountHash != getCurrentAccountHash() || today != getServerToday()) return@withContext TodaySignStatus.UNKNOWN
                _todaySignStatus.value = ScopedSignStatus(accountHash, today, it)
                return@withContext it
            }
        }

        val pluginStatus = try {
            val html = YamiboRetrofit.getInstance()
                .create(SignApi::class.java)
                .fetchHtml("${BASE_URL}plugin.php?id=zqlj_sign")
                .string()
            if (looksLikeChallengePage(html)) {
                TodaySignStatus.UNKNOWN
            } else {
                runCatching { SignPageParser.parse(html) }.getOrNull()?.let { details ->
                    if (accountHash == getCurrentAccountHash() && today == getServerToday()) {
                        SignRepository.rememberCapturedDetails(accountHash, details, today)
                    }
                }
                parseCapturedSignPage(html).status
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            TodaySignStatus.UNKNOWN
        }

        if (accountHash != getCurrentAccountHash() || today != getServerToday()) return@withContext TodaySignStatus.UNKNOWN
        val status = resolveTodaySignStatus(pluginStatus) {
            SignRepository().getTodayStatusFromCredits(today.replace("-", "").toInt()) {
                accountHash == getCurrentAccountHash() && today == getServerToday()
            }
        }
        if (accountHash != getCurrentAccountHash() || today != getServerToday()) return@withContext TodaySignStatus.UNKNOWN
        saveTodaySignStatus(accountHash, today, status)
        if (accountHash != getCurrentAccountHash() || today != getServerToday()) return@withContext TodaySignStatus.UNKNOWN
        (getCachedTodaySignStatus(accountHash, today) ?: status).also { _todaySignStatus.value = ScopedSignStatus(accountHash, today, it) }
    }
}
