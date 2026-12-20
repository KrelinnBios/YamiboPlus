package org.shirakawatyu.yamibo.novel.util.forum

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.Jsoup

internal class ForumReplyPinForm(
    val action: String,
    val source: String,
    val fields: List<Pair<String, String>>,
    val options: Set<String>,
    val account: String,
    val session: Long,
    val isPinned: Boolean
) {
    fun submission(pin: Boolean): List<Pair<String, String>> {
        val value = if (pin) "1" else "0"
        require(value in options) { "论坛未开放这项操作" }
        return fields + listOf("stickreply" to value, "sendreasonpm" to "0")
    }
}

internal fun parseForumReplyPinForm(
    html: String, source: String, tid: String, fid: String, pid: String,
    account: String, session: Long, isPinned: Boolean = false
): ForumReplyPinForm {
    fun trustedAction(url: String): Boolean = url.toHttpUrlOrNull()?.let {
        it.scheme == "https" && it.host == "bbs.yamibo.com" && it.port == 443 &&
            it.encodedPath == "/forum.php" && it.queryParameter("mod") == "topicadmin" &&
            it.queryParameter("action") == "stickreply"
    } == true
    require(trustedAction(source)) { "论坛未返回楼层置顶表单" }
    val doc = Jsoup.parse(DiscuzFormClient.unwrapCdata(html), source)
    val form = doc.select("form[method=post]").firstOrNull {
        trustedAction(it.absUrl("action")) && it.selectFirst("input[name=stickreply]") != null
    } ?: error("论坛未开放这条回复的置顶操作")
    val parsed = DiscuzFormClient.parseForm(form.outerHtml(), source, "input[name=stickreply]")
    val fields = parsed.fields
    val action = parsed.action.toHttpUrlOrNull()
    fun field(name: String) = fields.filter { it.first == name }.map { it.second }.singleOrNull()
    val options = form.select("input[type=radio][name=stickreply]:not([disabled])")
        .map { it.attr("value") }.filter { it == "1" || it == "0" }.toSet()
    require(trustedAction(parsed.action) && action?.queryParameter("modsubmit") == "yes" &&
        action.queryParameterNames.all { it in setOf("mod", "action", "modsubmit", "infloat", "modclick", "mobile", "inajax", "handlekey") } &&
        field("tid") == tid && field("fid") == fid && field("topiclist[]") == pid &&
        !field("formhash").isNullOrBlank() && options.isNotEmpty()
    ) { "论坛返回的置顶表单与当前楼层不符" }
    return ForumReplyPinForm(
        parsed.action, source,
        fields.filter { it.first in setOf("tid", "fid", "topiclist[]", "formhash", "page", "handlekey") },
        options, account, session, isPinned
    )
}

/** Discuz renders all visible pinned reply copies on the unfiltered first page. */
internal fun pinnedReplyIdsFromFirstPage(html: String): Set<String> =
    pinnedReplyIds(Jsoup.parse(html))

internal fun pinnedReplyIds(document: org.jsoup.nodes.Document): Set<String> =
    document.select("a[id^=postnum]").mapNotNull { anchor ->
        val id = anchor.id().removePrefix("postnum").takeIf { (it.toLongOrNull() ?: 0) > 0 }
            ?: return@mapNotNull null
        val isPinned = anchor.selectFirst("img[src*=settop], .fico-stickreply, .fico-poststick") != null ||
            anchor.select("[title], [alt]").any {
                val labels = setOf("置顶回复", "置頂回覆", "回复置顶", "回覆置頂", "回帖置顶", "回帖置頂")
                it.attr("title").trim() in labels || it.attr("alt").trim() in labels
            }
        id.takeIf { isPinned }
    }.toSet()
