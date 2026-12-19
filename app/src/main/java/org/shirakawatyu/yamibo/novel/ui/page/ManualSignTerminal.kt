package org.shirakawatyu.yamibo.novel.ui.page

import java.net.URI
import java.net.URLDecoder
import org.jsoup.Jsoup

internal enum class ManualSignTerminal { SIGNED, ALREADY_SIGNED, CHECK_CREDITS }

private val signSuccess = Regex(
    """^(?:恭喜您?,?)?(?:您)?(?:已[经經]?)?(?:(?:打卡|签到|簽到)成功|成功(?:打卡|签到|簽到))(?:$|[!！。,.;；])"""
)

internal fun isManualSignPluginUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    return runCatching {
        val uri = URI(url)
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.host.equals("bbs.yamibo.com", ignoreCase = true) ||
            uri.rawUserInfo != null || uri.port !in setOf(-1, 443) ||
            uri.rawPath != "/plugin.php"
        ) return false
        val ids = uri.rawQuery.orEmpty().split('&')
            .mapNotNull { parameter ->
                val pair = parameter.split('=', limit = 2)
                if (URLDecoder.decode(pair[0], "UTF-8") == "id") {
                    URLDecoder.decode(pair.getOrElse(1) { "" }, "UTF-8")
                } else {
                    null
                }
            }
        ids.singleOrNull() == "zqlj_sign"
    }.getOrDefault(false)
}

internal fun manualSignTerminal(url: String?, html: String): ManualSignTerminal? {
    if (!isManualSignPluginUrl(url) || html.isBlank()) return null
    val document = Jsoup.parse(html)
    if (document.selectFirst(
            "#challenge-form, .cf-turnstile, form[action*=mod=logging], input[type=password]"
        ) != null
    ) return null
    document.select("#tblist, [hidden], [aria-hidden=true], template").remove()
    val control = document.select(".signbtn a, .signbtn button, .signbtn input")
        .singleOrNull()?.let { it.text().ifBlank { it.attr("value") } }
    val primary = control?.normalizedSignText()
    if (primary in setOf("今日已打卡", "今日已簽到", "今日已签到")) {
        return ManualSignTerminal.ALREADY_SIGNED
    }
    if (primary != null && primary.isNotBlank()) return null

    val messages = document.select("#messagetext, .jump_c, .showmessage")
    val hasReturnLink = messages.select("a").any { "返回" in it.text() }
    // 结果页可能把提示拆在多个标签中，返回链接不是提示正文。
    messages.select("a").remove()
    val notices = (messages + messages.select("p")).map { it.text().normalizedSignText() }
    if (notices.any {
            it in setOf(
                "您今天已经打过卡了,请勿重复操作",
                "您今天已經打過卡了,請勿重複操作",
                "您今天已经签到过了,请勿重复操作",
                "您今天已經簽到過了,請勿重複操作"
            )
        }
    ) return ManualSignTerminal.ALREADY_SIGNED
    if (notices.any { signSuccess.containsMatchIn(it) }) {
        return ManualSignTerminal.SIGNED
    }
    if (hasReturnLink && notices.any { it == "成功" }) return ManualSignTerminal.CHECK_CREDITS
    return null
}

private fun String.normalizedSignText(): String =
    filterNot { it.isWhitespace() || it == '\u00a0' }
        .replace('，', ',')
        .trimEnd('。', '！', '.', '!')
