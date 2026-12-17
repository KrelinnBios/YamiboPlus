package org.shirakawatyu.yamibo.novel.ui.page

import java.net.URI
import java.net.URLDecoder
import org.jsoup.Jsoup

internal enum class ManualSignTerminal { SIGNED, ALREADY_SIGNED }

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

    val notices = document.select("#messagetext p, #messagetext, .jump_c p, .jump_c, .showmessage p, .showmessage")
        .map { it.ownText().ifBlank { it.text() }.normalizedSignText() }
    if (notices.any {
            it in setOf(
                "您今天已经打过卡了,请勿重复操作",
                "您今天已經打過卡了,請勿重複操作",
                "您今天已经签到过了,请勿重复操作",
                "您今天已經簽到過了,請勿重複操作"
            )
        }
    ) return ManualSignTerminal.ALREADY_SIGNED
    if (notices.any { it in setOf("打卡成功", "签到成功", "簽到成功", "恭喜您,打卡成功") }) {
        return ManualSignTerminal.SIGNED
    }
    return null
}

private fun String.normalizedSignText(): String =
    filterNot { it.isWhitespace() || it == '\u00a0' }
        .replace('，', ',')
        .trimEnd('。', '！', '.', '!')
