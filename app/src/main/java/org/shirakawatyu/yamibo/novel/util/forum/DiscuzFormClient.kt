package org.shirakawatyu.yamibo.novel.util.forum

import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.FormElement
import org.shirakawatyu.yamibo.novel.global.YamiboRetrofit
import org.shirakawatyu.yamibo.novel.util.YamiboSession
import java.io.IOException

data class DiscuzForm(
    val action: String,
    val fields: List<Pair<String, String>>,
    val choices: Map<String, List<Pair<String, String>>> = emptyMap(),
    val checkboxes: Map<String, String> = emptyMap(),
    val uploadTicket: UploadTicket? = null
) {
    operator fun get(name: String): String? =
        fields.firstOrNull { it.first == name }?.second

    fun with(
        values: Map<String, String?>,
        repeated: List<Pair<String, String>> = emptyList()
    ): DiscuzForm {
        val overriddenNames = values.keys + repeated.map { it.first }
        val kept = fields.filter { it.first !in overriddenNames }
        val replaced = values.mapNotNull { (name, value) -> value?.let { name to it } }
        return copy(fields = kept + replaced + repeated)
    }
}

object DiscuzFormClient {
    private const val ORIGIN = "https://bbs.yamibo.com"
    internal const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    fun unwrapCdata(raw: String): String =
        if ("<![CDATA[" in raw) raw.substringAfter("<![CDATA[").substringBeforeLast("]]>") else raw

    fun desktopUrl(url: String): String =
        url.toHttpUrlOrNull()
            ?.newBuilder()
            ?.setQueryParameter("mobile", "no")
            ?.build()
            ?.toString()
            ?: url

    fun parseForm(
        html: String,
        baseUrl: String,
        markerSelector: String = "form"
    ): DiscuzForm {
        val unwrapped = unwrapCdata(html)
        val doc = Jsoup.parse(unwrapped, baseUrl.ifBlank { "$ORIGIN/" })
        val form = doc.select("form")
            .firstOrNull { markerSelector == "form" || it.selectFirst(markerSelector) != null }
            as? FormElement
            ?: run {
                val msg = doc.selectFirst("#messagetext, .showmessage, .alert_error, .jump_c")
                    ?.let { it.selectFirst("p")?.text()?.takeIf(String::isNotBlank) ?: it.text() }
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
                throw IllegalStateException(msg ?: "操作表单加载失败，请刷新后重试")
            }

        val ignored = form.select("input[type=submit], input[type=file], button")
            .map { it.attr("name") }
            .filter(String::isNotBlank)
            .toSet()
        val textAreas = form.select("textarea[name]").associate { it.attr("name") to it.wholeText() }
        val fields = form.formData()
            .filter { it.key() !in ignored }
            .map { it.key() to (textAreas[it.key()] ?: it.value()) }
        val choices = form.select("select[name]").associate { select ->
            select.attr("name") to select.select("option").map { option ->
                option.attr("value") to option.text().trim()
            }
        }
        val action = desktopUrl(form.absUrl("action").ifBlank { baseUrl })
        val checkboxes = form.select("input[type=checkbox][name][value]:not([disabled])")
            .groupBy { it.attr("name") }
            .mapNotNull { (name, inputs) -> inputs.singleOrNull()?.let { name to it.attr("value") } }
            .toMap()
        val uploadTicket = runCatching { ForumImageUploader.parseUploadTicket(unwrapped) }.getOrNull()
        return DiscuzForm(
            action = action,
            fields = fields,
            choices = choices,
            checkboxes = checkboxes,
            uploadTicket = uploadTicket
        )
    }

    internal fun checkActionError(html: String) {
        Regex("""errorhandle_\w*\(\s*'((?:[^'\\]|\\.)*)'""")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?.let { rawMsg ->
                val clean = Jsoup.parse(rawMsg).text().trim()
                throw IllegalStateException(clean.ifBlank { "提交失败，请稍后重试" })
            }
    }

    fun requireActionSuccess(
        body: String,
        postedUrl: String,
        finalUrl: String,
        isAjax: Boolean = "inajax=1" in postedUrl
    ) {
        val html = unwrapCdata(body)
        checkActionError(html)
        if ("succeedhandle_" in html || "reload=\"1\"" in html || "parent.show_success(" in html) {
            return
        }
        Regex("""parent\.show_error\([^,]*,\s*['"]([^'"]*)""")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?.let { rawMsg ->
                throw IllegalStateException(rawMsg.ifBlank { "有一项资料不符合要求，未能保存" })
            }

        val doc = Jsoup.parse(html, "$ORIGIN/")
        val noticeEl = doc.selectFirst("#messagetext, .jump_c, .showmessage, .alert_error")
        val failKeywords = listOf("抱歉", "对不起", "失败", "不能", "无法", "错误", "尚未登录", "请先登录", "权限不足")
        val successKeywords = listOf("成功", "感谢", "完成", "审核")

        if (isAjax) {
            val notice = doc.clone().apply { select("script, style").remove() }.text().trim()
            val failed = failKeywords.any { it in notice }
            if (failed || successKeywords.none { it in notice }) {
                throw IllegalStateException(notice.take(120).ifBlank { "论坛没有确认操作结果，请刷新后重试" })
            }
            return
        }

        if (noticeEl == null) {
            if (finalUrl == postedUrl) {
                throw IllegalStateException("论坛没有确认操作结果，请刷新看看是否已经生效")
            }
            return
        }
        val text = noticeEl.selectFirst("p")?.text().orEmpty().ifBlank { noticeEl.text() }.trim()
        if (failKeywords.any { it in text } || successKeywords.none { it in text }) {
            throw IllegalStateException(text.ifBlank { "提交失败，请稍后重试" })
        }
    }

    fun fetchDesktopHtml(
        url: String,
        referer: String = "$ORIGIN/",
        onCallCreated: ((Call) -> Unit)? = null
    ): Pair<String, String> {
        val target = desktopUrl(url)
        val parsed = target.toHttpUrlOrNull() ?: throw IOException("链接无效")
        requireTrustedHost(parsed.host)
        val cookie = YamiboSession.desktopCookie(YamiboSession.cookieFor(target))
        val request = Request.Builder()
            .url(parsed)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", referer)
            .apply { if (cookie.isNotBlank()) header("Cookie", cookie) }
            .get()
            .build()
        val call = YamiboRetrofit.okHttpClient.newCall(request)
        onCallCreated?.invoke(call)
        return call.execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("论坛请求失败：HTTP ${response.code}")
            }
            storeDesktopSafeCookies(response.request.url.toString(), response.headers("Set-Cookie"))
            response.body?.string().orEmpty() to response.request.url.toString()
        }
    }

    fun submitDesktopForm(
        url: String,
        fields: List<Pair<String, String>>,
        referer: String = "$ORIGIN/"
    ): Pair<String, String> {
        val target = desktopUrl(url)
        val parsed = target.toHttpUrlOrNull() ?: throw IOException("链接无效")
        requireTrustedHost(parsed.host)
        val cookie = YamiboSession.desktopCookie(YamiboSession.cookieFor(target))
        val body = FormBody.Builder(Charsets.UTF_8).apply {
            fields.forEach { (name, value) -> add(name, value) }
        }.build()
        val request = Request.Builder()
            .url(parsed)
            .cacheControl(CacheControl.FORCE_NETWORK)
            .header("User-Agent", DESKTOP_UA)
            .header("Referer", referer)
            .apply { if (cookie.isNotBlank()) header("Cookie", cookie) }
            .post(body)
            .build()
        val submitClient = YamiboRetrofit.okHttpClient.newBuilder()
            .retryOnConnectionFailure(false)
            .addNetworkInterceptor { chain ->
                val targetUrl = chain.request().url
                if (targetUrl.scheme != parsed.scheme || targetUrl.host != parsed.host || targetUrl.port != parsed.port) {
                    throw IOException("表单跳转地址已改变，请先核对操作结果")
                }
                chain.proceed(chain.request()).also { response ->
                    // 部分登录流程在 302 响应中写入会话，最终页面未必重复下发。
                    if (response.isRedirect && targetUrl.encodedPath == "/member.php" &&
                        targetUrl.queryParameter("action") == "login") {
                        storeDesktopSafeCookies(targetUrl.toString(), response.headers("Set-Cookie"))
                    }
                }
            }
            .build()
        return submitClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("表单提交失败：HTTP ${response.code}")
            }
            storeDesktopSafeCookies(response.request.url.toString(), response.headers("Set-Cookie"))
            response.body?.string().orEmpty() to response.request.url.toString()
        }
    }

    internal fun storeDesktopSafeCookies(url: String, headers: List<String>) {
        val filtered = headers.filterNot { header ->
            val name = header.substringBefore('=').trim()
            name.equals("mobile", ignoreCase = true) || name.endsWith("_mobile", ignoreCase = true)
        }
        YamiboSession.storeSetCookies(url, filtered)
    }

    private fun requireTrustedHost(host: String) {
        if (!host.equals("yamibo.com", ignoreCase = true) &&
            !host.endsWith(".yamibo.com", ignoreCase = true)
        ) {
            throw IOException("拒绝向非论坛域名发送凭据：$host")
        }
    }
}
